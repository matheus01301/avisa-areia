"""One Discord bot per Windows user, serving multiple local Minecraft clients."""
import argparse
import asyncio
import json
import logging
import os
from pathlib import Path
import sys
import time

try:
    from .core import Config, Instance, OutcomeTail, RewardTracker, atomic_json, gains_text, read_json, status_text
except ImportError:
    from core import Config, Instance, OutcomeTail, RewardTracker, atomic_json, gains_text, read_json, status_text


def build_bot(config, directory):
    import aiohttp
    import discord
    from discord import app_commands

    instances = {name: Instance(name, path) for name, path in config.instances.items()}
    choices = [app_commands.Choice(name=name, value=name) for name in instances]
    guild = discord.Object(id=config.guild_id)

    class RestrictedTree(app_commands.CommandTree):
        async def interaction_check(self, interaction):
            if config.permits(interaction.user.id, interaction.guild_id, interaction.channel_id):
                return True
            await interaction.response.send_message("Comando restrito aos usuários e ao canal configurados.", ephemeral=True)
            return False

    class Bot(discord.Client):
        def __init__(self):
            intents = discord.Intents.none(); intents.guilds = True
            super().__init__(intents=intents, allowed_mentions=discord.AllowedMentions.none())
            self.tree = RestrictedTree(self)
            self.reporter = None
            self.tracker = RewardTracker(read_json(directory / "report-state.json"))
            self.notice_ids = {}
            self.pending_images = {}
            self.tails = {key: OutcomeTail(instance.root / "avisa-areia/saque/resultados.jsonl") for key, instance in instances.items()}

        async def setup_hook(self):
            commands = [command.to_dict(self.tree) for command in self.tree.get_commands(guild=guild)]
            application = self.application_id or (await self.application_info()).id
            # Upsert our names; do not delete other application commands.
            async with aiohttp.ClientSession(headers={"Authorization": "Bot " + config.token, "User-Agent": "AvisaAreiaBot/1.0"}) as session:
                for payload in commands:
                    url = f"https://discord.com/api/v10/applications/{application}/guilds/{config.guild_id}/commands"
                    for attempt in range(4):
                        async with session.post(url, json=payload) as response:
                            if response.status == 429:
                                wait = float((await response.json()).get("retry_after", 2)); await asyncio.sleep(min(30, wait)); continue
                            if response.status not in (200, 201):
                                raise RuntimeError(f"Discord recusou registrar os comandos (HTTP {response.status}).")
                            break
                    else:
                        raise RuntimeError("Discord pediu muitas tentativas; tente iniciar o bot mais tarde.")

        async def on_ready(self):
            if self.reporter is None:
                self.reporter = asyncio.create_task(self.report_loop())
                (directory / "autostart.enabled").touch()
                logging.info("Bot conectado; comandos registrados para o servidor configurado.")

        async def report_loop(self):
            channel = self.get_channel(config.channel_id) or await self.fetch_channel(config.channel_id)
            if getattr(getattr(channel, "guild", None), "id", None) != config.guild_id:
                logging.error("O canal configurado pertence a outro servidor."); return
            for name, instance in instances.items():
                current = instance.status()
                notice = instance.notice()
                self.notice_ids[name] = notice.get("id") if isinstance(notice, dict) and not (current or {}).get("attentionPaused") else None
            await channel.send("Avisa Areia conectado. Comandos: `/saque iniciar`, `/saque parar`, `/saque status`, `/ganhos`, `/servidor rejoin`, `/servidor desconectar` e `/controle retomar`. Escolha a instância no comando. Use `/controle status` para conferir contas e pausas.")
            for instance in instances.values():
                current = instance.status()
                if instance.fresh(current) and current.get("source") == "legacy":
                    await channel.send(status_text(instance, current))
                    await channel.send(gains_text(instance, current))
            logging.info("Canal de relatórios conectado.")
            while not self.is_closed():
                if (directory / "stop-request").exists():
                    (directory / "stop-request").unlink(missing_ok=True)
                    await self.close(); return
                try:
                    for name, instance in instances.items():
                        status = await asyncio.to_thread(instance.status)
                        change = self.tracker.changes(name, status, time.monotonic())
                        if change:
                            key, value, delta, empty = change
                            lines = [f"**Ganhos · {name} · {status.get('player', '')}**"]
                            lines += [f"+{count}× {label}" for label, count in delta.items()]
                            if empty: lines.append(f"Baú sem prêmio: +{empty}")
                            await channel.send("\n".join(lines)[:1850])
                            self.tracker.commit(key, value)
                        notice = await asyncio.to_thread(instance.notice)
                        if isinstance(notice, dict) and notice.get("id") != self.notice_ids.get(name):
                            await channel.send(f"**Alerta · {name}**\n{notice.get('title', '')}\n{notice.get('message', '')}"[:1850])
                            self.notice_ids[name] = notice.get("id")
                            if notice.get("image"):
                                self.pending_images[notice["id"]] = (name, notice, time.monotonic() + 30)
                        for outcome in await asyncio.to_thread(self.tails[name].read):
                            await channel.send(f"**Derrota · {name}** · Dificuldade: {outcome.get('difficulty', '?')} · A rodada terminou em derrota.")
                    for notice_id, (name, notice, deadline) in list(self.pending_images.items()):
                        path = await asyncio.to_thread(instances[name].notice_image, notice)
                        if path:
                            try:
                                await channel.send(f"**Captura do alerta · {name}**\n{notice.get('title', '')}"[:500], file=discord.File(path))
                            except discord.Forbidden:
                                await channel.send(f"**{name}**: permita Anexar arquivos para o bot neste canal. A captura ficou salva no perfil Minecraft.")
                            self.pending_images.pop(notice_id, None)
                        elif time.monotonic() >= deadline:
                            await channel.send(f"**{name}**: captura do jogo indisponível para este alerta; a mensagem do contato foi enviada acima.")
                            self.pending_images.pop(notice_id, None)
                    await asyncio.to_thread(atomic_json, directory / "report-state.json", self.tracker.saved)
                except (OSError, discord.HTTPException, ValueError) as error:
                    logging.warning("Relatório pendente (%s); nova tentativa automática.", type(error).__name__)
                await asyncio.sleep(2)

    bot = Bot()
    group = app_commands.Group(name="saque", description="Controla o Saque no Minecraft aberto")

    async def action(interaction, instance, command, value=None):
        await interaction.response.defer(ephemeral=True, thinking=True)
        try:
            if instance not in instances:
                raise ValueError("Instância não configurada.")
            ok, message = await instances[instance].command(command, value=value)
            await interaction.followup.send(f"**{instance}**: {message}", ephemeral=True)
        except (ValueError, TimeoutError, OSError) as error:
            await interaction.followup.send(str(error), ephemeral=True)

    @group.command(name="iniciar", description="Inicia o ciclo de Saque na instância escolhida")
    @app_commands.choices(instancia=choices)
    async def start(interaction: discord.Interaction, instancia: str):
        await action(interaction, instancia, "iniciar")

    @group.command(name="parar", description="Para o Saque na instância escolhida")
    @app_commands.choices(instancia=choices)
    async def stop(interaction: discord.Interaction, instancia: str):
        await action(interaction, instancia, "parar")

    @group.command(name="ilha", description="Salva a ilha do Saque sem iniciar a partida")
    @app_commands.choices(instancia=choices)
    @app_commands.describe(nome="Nome mostrado no menu, por exemplo Pantanal ou Kraken")
    async def select_island(interaction: discord.Interaction, instancia: str, nome: str):
        await action(interaction, instancia, "ilha", value=nome)

    @group.command(name="status", description="Mostra o estado das instâncias")
    @app_commands.choices(instancia=choices)
    async def status(interaction: discord.Interaction, instancia: str | None = None):
        selected = [instances[instancia]] if instancia else list(instances.values())
        await interaction.response.send_message("\n\n".join(status_text(item, item.status()) for item in selected)[:1900], ephemeral=True)

    @bot.tree.command(name="ganhos", description="Mostra o histórico de recompensas das contas", guild=guild)
    @app_commands.choices(instancia=choices)
    async def gains(interaction: discord.Interaction, instancia: str | None = None):
        await interaction.response.defer(ephemeral=True)
        for item in ([instances[instancia]] if instancia else instances.values()):
            await interaction.followup.send(gains_text(item, item.status()), ephemeral=True)

    bot.tree.add_command(group, guild=guild)

    server_group = app_commands.Group(name="servidor", description="Reconecta o Minecraft aberto ao RankUP")

    @server_group.command(name="rejoin", description="Reconecta, faz login, seleciona RankUP e retoma o Saque")
    @app_commands.choices(instancia=choices)
    async def rejoin(interaction: discord.Interaction, instancia: str):
        await action(interaction, instancia, "rejoin")

    @server_group.command(name="desconectar", description="Para as automações e desconecta sem fechar o Minecraft")
    @app_commands.choices(instancia=choices)
    async def disconnect(interaction: discord.Interaction, instancia: str):
        await action(interaction, instancia, "desconectar")

    @server_group.command(name="status", description="Mostra a conexão e a etapa atual do rejoin")
    @app_commands.choices(instancia=choices)
    async def server_status(interaction: discord.Interaction, instancia: str | None = None):
        selected = [instances[instancia]] if instancia else list(instances.values())
        await interaction.response.send_message("\n\n".join(status_text(item, item.status()) for item in selected)[:1900], ephemeral=True)

    bot.tree.add_command(server_group, guild=guild)

    control_group = app_commands.Group(name="controle", description="Revisa pausas por contato no chat ou deslocamento")

    @control_group.command(name="retomar", description="Libera a pausa de contato e tenta retomar a automação anterior")
    @app_commands.choices(instancia=choices)
    async def resume(interaction: discord.Interaction, instancia: str):
        await action(interaction, instancia, "retomar")

    @control_group.command(name="status", description="Mostra pausas e o estado atual das instâncias")
    @app_commands.choices(instancia=choices)
    async def control_status(interaction: discord.Interaction, instancia: str | None = None):
        selected = [instances[instancia]] if instancia else list(instances.values())
        await interaction.response.send_message("\n\n".join(status_text(item, item.status()) for item in selected)[:1900], ephemeral=True)

    bot.tree.add_command(control_group, guild=guild)

    @bot.tree.error
    async def command_error(interaction, error):
        logging.error("Falha em um comando (%s).", type(error).__name__)
        message = "Não foi possível executar o comando. Verifique o Minecraft e o log local do bot."
        if interaction.response.is_done(): await interaction.followup.send(message, ephemeral=True)
        else: await interaction.response.send_message(message, ephemeral=True)

    return bot


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--config", type=Path, default=Path(os.environ["APPDATA"]) / "AvisaAreiaDiscord/config.json")
    parser.add_argument("--check-config", action="store_true")
    args = parser.parse_args()
    directory = args.config.parent; directory.mkdir(parents=True, exist_ok=True)
    logging.basicConfig(filename=directory / "bot.log", level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s", encoding="utf-8")
    try:
        config = Config.load(args.config)
    except ValueError as error:
        print(str(error)); return 2
    if args.check_config:
        print("Configuração preenchida; token não exibido."); return 0
    # Hold a Windows byte lock for the lifetime of this process.
    import msvcrt
    lock_path = directory / "bot.lock"
    lock = lock_path.open("a+b")
    if lock_path.stat().st_size == 0: lock.write(b"0"); lock.flush()
    lock.seek(0)
    try: msvcrt.locking(lock.fileno(), msvcrt.LK_NBLCK, 1)
    except OSError:
        print("O bot já está em execução."); return 0
    (directory / "stop-request").unlink(missing_ok=True)
    atomic_json(directory / "runtime.json", {"pid": os.getpid(), "started": time.time()})
    try:
        bot = build_bot(config, directory)
        bot.run(config.token, log_handler=None)
    except Exception as error:
        logging.error("Bot interrompido (%s). Verifique token, permissões e conexão.", type(error).__name__)
        print("O bot não conectou. Confira bot.log e os dados locais; o token não foi exibido."); return 1
    finally:
        lock.close()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
