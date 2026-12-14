"""Local protocol and reporting. No Discord token is written to instance files."""
from __future__ import annotations

import asyncio
from collections import Counter
from dataclasses import dataclass, field
import json
import re
from pathlib import Path
import time
import uuid

try:
    from .legacy import LegacyStatus
except ImportError:
    from legacy import LegacyStatus


def read_json(path: Path):
    try:
        return json.loads(path.read_text(encoding="utf-8-sig"))
    except (OSError, ValueError):
        return None


def atomic_json(path: Path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    temporary = path.with_name(path.name + "." + uuid.uuid4().hex + ".tmp")
    try:
        temporary.write_text(json.dumps(value, ensure_ascii=False), encoding="utf-8")
        temporary.replace(path)
    finally:
        temporary.unlink(missing_ok=True)


@dataclass
class Config:
    token: str = field(repr=False)
    guild_id: int
    channel_id: int
    allowed_user_ids: frozenset[int]
    instances: dict[str, Path]

    @classmethod
    def load(cls, path: Path):
        data = read_json(path)
        if not isinstance(data, dict):
            raise ValueError("O arquivo config.json não é válido.")
        missing = [key for key in ("token", "guild_id", "channel_id", "allowed_user_ids", "instances") if not data.get(key)]
        if missing:
            raise ValueError("Preencha no config.json: " + ", ".join(missing))
        try:
            guild = int(data["guild_id"]); channel = int(data["channel_id"])
            users = frozenset(int(value) for value in data["allowed_user_ids"])
        except (ValueError, TypeError):
            raise ValueError("Os IDs devem ser números copiados do Discord.") from None
        if guild <= 0 or channel <= 0 or not users or any(value <= 0 for value in users):
            raise ValueError("IDs e usuários autorizados não podem ficar vazios.")
        instances = {str(key): Path(value) for key, value in data["instances"].items()}
        if len(instances) > 25 or any(not path.is_absolute() for path in instances.values()):
            raise ValueError("Use caminhos absolutos para as instâncias.")
        return cls(str(data["token"]).strip(), guild, channel, users, instances)

    def permits(self, user: int, guild: int | None, channel: int | None):
        return user in self.allowed_user_ids and guild == self.guild_id and channel == self.channel_id


class Instance:
    def __init__(self, name: str, root: Path):
        self.name = name
        self.root = root
        self.directory = root / "avisa-areia/discord"
        self.legacy = LegacyStatus(name, root)

    def status(self):
        value = read_json(self.directory / "status.json")
        if isinstance(value, dict) and self.fresh(value): return value
        return self.legacy.status() or (value if isinstance(value, dict) else None)

    def notice(self):
        value = read_json(self.directory / "last-alert.json")
        return value if isinstance(value, dict) else self.legacy.last_notice

    def notice_image(self, notice):
        relative = notice.get("image", "")
        if not isinstance(relative, str) or not re.fullmatch(r"screenshots/avisa-atencao-[a-f0-9-]{36}\.png", relative):
            return None
        try:
            path = (self.root / relative).resolve(strict=True)
            if not path.is_relative_to(self.root.resolve() / "screenshots") or not path.is_file() or not 8 <= path.stat().st_size <= 8 * 1024 * 1024:
                return None
            with path.open("rb") as source:
                if source.read(8) != b"\x89PNG\r\n\x1a\n": return None
            return path
        except OSError:
            return None

    @staticmethod
    def fresh(status, now=None):
        now = time.time() * 1000 if now is None else now
        return bool(status and isinstance(status.get("heartbeat"), (int, float)) and -5000 <= now - status["heartbeat"] < 12000)

    async def command(self, action: str, timeout=13, value=None):
        if action not in {"iniciar", "parar", "status", "rejoin", "desconectar", "retomar", "ilha"}:
            raise ValueError("Comando não permitido.")
        if action == "ilha":
            if not isinstance(value, str) or not 1 <= len(value) <= 64 or not re.fullmatch(r"[\w .'-]+", value, re.UNICODE) or not value.strip():
                raise ValueError("Informe o nome da ilha do menu, como Pantanal ou Kraken.")
        elif value is not None:
            raise ValueError("Este comando não aceita argumentos.")
        status = await asyncio.to_thread(self.status)
        if status and status.get("source") == "legacy":
            raise ValueError("Monitoramento ativo sem reiniciar. Iniciar/parar pelo Discord ficará disponível depois da atualização do mod no próximo reinício; o jogo atual não será alterado.")
        if not self.fresh(status):
            raise ValueError("Minecraft fechado, sem a integração ligada ou sem responder.")
        request_id = str(uuid.uuid4()); now = int(time.time() * 1000)
        request = dict(id=request_id, bootId=status["bootId"], action=action, issuedAt=now, expiresAt=now + 10000)
        if action == "ilha": request["value"] = value
        path = self.directory / "commands" / (request_id + ".json")
        response_path = self.directory / "replies" / (request_id + ".json")
        await asyncio.to_thread(atomic_json, path, request)
        try:
            deadline = time.monotonic() + timeout
            while time.monotonic() < deadline:
                reply = await asyncio.to_thread(read_json, response_path)
                if isinstance(reply, dict) and reply.get("id") == request_id:
                    return bool(reply.get("ok")), str(reply.get("message", "Sem descrição."))
                await asyncio.sleep(.2)
            raise TimeoutError("O Minecraft não respondeu; o pedido expirou. Não foi confirmado como executado.")
        finally:
            await asyncio.to_thread(path.unlink, missing_ok=True)
            await asyncio.to_thread(response_path.unlink, missing_ok=True)


class RewardTracker:
    """Wait for title/subtitle replacement before reporting a chest once."""
    def __init__(self, saved=None):
        self.saved = saved or {}
        self.pending = {}

    @staticmethod
    def value(status):
        return {"totals": dict(status.get("rewardTotals", {})), "empty": int(status.get("emptyRewards", 0))}

    def changes(self, name, status, now):
        if not status or not status.get("connected"):
            return None
        key = name + "/" + status.get("player", "") + "/" + status.get("server", "")
        current = self.value(status)
        if key not in self.saved:
            self.saved[key] = current
            return None
        if current == self.saved[key]:
            self.pending.pop(key, None)
            return None
        previous = self.pending.get(key)
        if previous is None or previous[0] != current:
            self.pending[key] = (current, now)
            return None
        if now - previous[1] < 4.5:
            return None
        delta = Counter(current["totals"]) - Counter(self.saved[key]["totals"])
        empty = max(0, current["empty"] - self.saved[key]["empty"])
        if not delta and not empty:
            self.commit(key, current)
            return None
        return key, current, delta, empty

    def commit(self, key, value):
        self.saved[key] = value; self.pending.pop(key, None)


class OutcomeTail:
    def __init__(self, path: Path):
        self.path = path
        self.offset = path.stat().st_size if path.exists() else 0

    def read(self):
        if not self.path.exists():
            return []
        if self.path.stat().st_size < self.offset:
            self.offset = 0
        result = []
        with self.path.open("rb") as source:
            source.seek(self.offset)
            while line := source.readline():
                if not line.endswith(b"\n"):
                    break
                self.offset = source.tell()
                try:
                    value = json.loads(line)
                except (ValueError, UnicodeError):
                    continue
                if value.get("result") == "derrota":
                    result.append(value)
        return result


def status_text(instance: Instance, status):
    if not instance.fresh(status):
        return f"**{instance.name}**: Minecraft fechado ou sem responder."
    player = status.get("player") or "sem jogador"
    if status.get("source") == "legacy":
        age = max(0, int(time.time() - status.get("logUpdated", time.time())))
        return (f"**{instance.name} · {player}**\n{status.get('status', 'Aguardando registros.')}\n"
                f"Monitoramento por registros, sem reiniciar o jogo. Último registro: {age}s atrás.\nComandos de iniciar/parar aguardam o próximo reinício.")
    connection = "Conectado" if status.get("connected") else "Desconectado"
    return (f"**{instance.name} · {player}**\n{connection} · Nick monitorado: {status.get('player') or 'aguardando conexão'}\n{status.get('status', 'Sem estado')}\n"
            f"{status.get('rejoinStatus', '')}\n"
            f"Ilha: {status.get('island', 'Ilha Kraken')} · Dificuldade: {status.get('difficulty', '?')} · Ciclos: {status.get('rounds', 0)} · Derrotas nesta ativação: {status.get('defeats', 0)}")


def gains_text(instance: Instance, status):
    if not status:
        return f"**{instance.name}**: ainda sem dados do mod."
    lines = [f"**{instance.name} · {status.get('player') or 'última conta'}**",
             f"Baús com recompensa: {status.get('rewards', 0)} · Sem prêmio: {status.get('emptyRewards', 0)}",
             f"Areias registradas {'no histórico local' if status.get('source') == 'legacy' else 'nesta sessão'}: {status.get('sand', 0)}"]
    for label, count in status.get("rewardTotals", {}).items():
        lines.append(f"{count}× {label}")
    if not instance.fresh(status):
        lines.append("Dados da última atualização; Minecraft sem resposta recente.")
    return "\n".join(lines)[:1850]
