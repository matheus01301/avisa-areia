package avisaareia;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.scores.ScoreHolder;

/** Chat realmente recebido, captura GPU e pacotes de teleporte reais. */
public final class AttentionClientTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		if (!Boolean.getBoolean("avisaareia.attentionTest")) return;
		var notifications = new AtomicInteger();
		var previous = context.computeOnClient(client -> AvisaAreia.attention().windowsForTest((title, message) -> notifications.incrementAndGet()));
		var properties = new java.util.Properties(); properties.setProperty("online-mode", "false");
		try (var server = context.worldBuilder().createServer(properties); var connection = server.connect()) {
			server.runCommand("gamerule minecraft:spawn_mobs false"); server.runCommand("difficulty peaceful");
			server.runCommand("gamemode creative @p"); server.runCommand("forceload add -16 -16 112 16"); context.waitTicks(20);
			server.runCommand("fill -4 64 -8 108 64 8 bedrock"); server.runCommand("fill -4 65 -8 108 69 8 air");
			server.runCommand("fill 5 65 -8 108 68 8 stone");
			server.runCommand("tp @p 2.5 65 0.5 -90 0");
			server.runCommand("give @p netherite_pickaxe[unbreakable={}]"); context.waitTicks(10);
			context.runOnClient(client -> { client.options.pauseOnLostFocus = true; client.setWindowActive(false); client.mouseHandler.releaseMouse(); client.player.getInventory().setSelectedSlot(0); AvisaAreia.discord().start(true); });
			context.waitFor(client -> Files.isDirectory(AvisaAreia.discord().directory().resolve("commands")), 100);
			context.runOnClient(client -> { client.setScreen(null); AvisaAreia.autoMiner().start(); });
			check(context.computeOnClient(client -> AvisaAreia.autoMiner().isActive()), "automina iniciou sem foco e sem mouse capturado");
			server.runOnServer(s -> {
				var player = s.getPlayerList().getPlayers().getFirst(); String nick = player.getName().getString();
				player.sendSystemMessage(Component.literal("\nRelatório do Saque\n Cidade: Ilha Kraken (Difícil)\n Mortes totais: 3\n Recompensas encontradas: 0\n Ranking de abates\n " + nick + " ▷ 5 abates\n Clique AQUI para ver o replay."));
				player.displayClientMessage(Component.literal(nick), true);
				player.sendSystemMessage(Component.translatable("chat.type.advancement.task", player.getDisplayName(), Component.literal("Teste")));
				player.sendSystemMessage(Component.translatable("death.attack.genericKill", player.getDisplayName()));
			});
			context.waitTicks(4);
			check(context.computeOnClient(client -> !AvisaAreia.attention().isPaused()), "relatorio automatico e actionbar com nick nao pausaram");
			server.runOnServer(s -> { var player = s.getPlayerList().getPlayers().getFirst(); player.sendSystemMessage(Component.literal("[MOD] Pessoa: @" + player.getName().getString() + ", esta ai?")); });
			context.waitFor(client -> AvisaAreia.attention().isPaused(), 100);
			check(context.computeOnClient(client -> !AvisaAreia.isAutomationActive() && !client.options.keyAttack.isDown() && !client.options.keyUp.isDown()), "mencao ao nick atual parou ataque, caminhada e todas as automacoes");
			check(notifications.get() == 1, "acionou notificacao do Windows uma vez");
			context.waitFor(client -> {
				var path = AvisaAreia.discord().directory().resolve("last-alert.json");
				if (!Files.exists(path)) return false;
				var notice = notice();
				return notice.has("image") && !notice.get("image").getAsString().isBlank()
					&& Files.exists(client.gameDirectory.toPath().resolve(notice.get("image").getAsString()));
			}, 200);
			check(context.computeOnClient(client -> {
				var notice = notice();
				var path = client.gameDirectory.toPath().resolve(notice.get("image").getAsString());
				try { byte[] bytes = Files.readAllBytes(path); return bytes.length > 1000 && bytes[0] == (byte) 0x89 && bytes[1] == 'P'; }
				catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
			}), "captura PNG do proprio Minecraft ficou pronta sem depender da janela ativa");
			check(context.computeOnClient(client -> { var reloaded = new AttentionGuard(); reloaded.load(); return reloaded.isPaused() && reloaded.state().mode().equals("areia"); }), "pausa persistiu em disco para sobreviver ao reinicio");
			context.runOnClient(client -> { AvisaAreia.autoMiner().start(); AvisaAreia.autoSaque().start(); AvisaAreia.raidLoop().start(); AvisaAreia.rejoin().start(client); });
			check(context.computeOnClient(client -> !AvisaAreia.isAutomationActive()), "H G comandos locais e rejoin nao contornam o bloqueio");
			for (String action : new String[] {"iniciar", "rejoin"}) check(!reply(context, action, false), "Discord recusou " + action + " durante a pausa");
			check(!reply(context, "retomar", true) && context.computeOnClient(client -> AvisaAreia.attention().isPaused()), "retomada expirada nao libera o bloqueio");
			server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().sendSystemMessage(Component.literal("[De Pessoa] responda")));
			context.waitTicks(65);
			check(notifications.get() == 1 && context.computeOnClient(client -> AvisaAreia.attention().isPaused()), "nao houve retomada automatica nem repeticao de alerta");
			check(reply(context, "retomar", false) && context.computeOnClient(client -> AvisaAreia.autoMiner().isActive()), "somente a retomada valida pelo Discord liberou e retomou a automina");
			context.waitTicks(75);
			server.runOnServer(s -> { var p = s.getPlayerList().getPlayers().getFirst(); p.teleportTo(p.getX() + 9, p.getY(), p.getZ()); });
			context.waitFor(client -> AvisaAreia.attention().isPaused(), 100);
			check(context.computeOnClient(client -> AvisaAreia.attention().state().reason().contains("Deslocamento") && !AvisaAreia.isAutomationActive()), "teleporte horizontal real inesperado acionou a pausa");
			server.runCommand("clear @p"); server.runCommand("give @p netherite_sword[unbreakable={}]"); context.waitTicks(4);
			check(reply(context, "retomar", false), "retomada liberou a pausa sem minerar com espada");
			context.runOnClient(client -> AvisaAreia.autoMiner().stop("interrompido pelo teste"));
			server.runCommand("fill -4 65 -8 108 69 8 air"); server.runCommand("tp @p 2.5 65 0.5 -90 0");
			server.runCommand("scoreboard objectives add attention dummy SAQUE"); server.runCommand("scoreboard objectives setdisplay sidebar attention");
			server.runCommand("difficulty easy"); server.runCommand("gamemode survival @p");
			server.runCommand("summon zombie 4.2 65 0.5 {NoAI:1b,Invulnerable:1b,Silent:1b,PersistenceRequired:1b}");
			server.runOnServer(s -> { var board = s.getScoreboard(); var objective = board.getObjective("attention"); board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("Cidade: Ilha Kraken"), objective).set(2); board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("Mobs restantes: 1"), objective).set(1); });
			context.waitTicks(10); context.runOnClient(client -> { client.setScreen(null); AvisaAreia.autoSaque().start(); }); context.waitTicks(75);
			check(context.computeOnClient(client -> AvisaAreia.autoSaque().isActive()), "combate ativo antes do impulso vertical");
			server.runOnServer(s -> { var p = s.getPlayerList().getPlayers().getFirst(); p.teleportTo(p.getX(), p.getY() + 5, p.getZ()); }); context.waitTicks(8);
			check(context.computeOnClient(client -> !AvisaAreia.attention().isPaused() && AvisaAreia.autoSaque().isActive()), "lancamento vertical conhecido dos zumbis nao bloqueou o combate");
			context.runOnClient(client -> { AvisaAreia.autoSaque().stop("interrompido pelo teste"); AvisaAreia.raidLoop().start(); });
			server.runCommand("tp @p 30.5 65 0.5"); context.waitTicks(2);
			check(context.computeOnClient(client -> !AvisaAreia.attention().isPaused()), "teleporte durante entrada esperada no Saque foi preservado");
		} finally {
			context.runOnClient(client -> { if (AvisaAreia.attention().isPaused()) AvisaAreia.attention().resume(client); AvisaAreia.autoMiner().stop("interrompido pelo teste"); AvisaAreia.raidLoop().stop("interrompido pelo teste"); AvisaAreia.autoSaque().stop("interrompido pelo teste"); AvisaAreia.attention().windowsForTest(previous); client.setWindowActive(true); });
		}
	}
	private static boolean reply(ClientGameTestContext context, String action, boolean expired) { return RaidLoopClientTest.remoteReply(context, RaidLoopClientTest.remote(context, action, expired, null)).get("ok").getAsBoolean(); }
	private static com.google.gson.JsonObject notice() { try { return JsonParser.parseString(Files.readString(AvisaAreia.discord().directory().resolve("last-alert.json"))).getAsJsonObject(); } catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); } }
	private static void check(boolean result, String message) { if (!result) throw new AssertionError(message); AvisaAreia.LOGGER.info("[gametest atencao] ok: {}", message); }
}
