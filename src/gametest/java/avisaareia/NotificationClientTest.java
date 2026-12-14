package avisaareia;

import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.scores.ScoreHolder;
import org.lwjgl.glfw.GLFW;

/** Dois casos reais: automina que para sozinha e combate preso com teclas ativas. */
public final class NotificationClientTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		if (!Boolean.getBoolean("avisaareia.notificationTest")) return;
		var notices = new CopyOnWriteArrayList<AutomationWatchdog.Alert>();
		var original = context.computeOnClient(client -> AvisaAreia.watchdog().sink(notices::add));
		try (var world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("difficulty peaceful"); server.runCommand("gamemode creative @p");
			server.runCommand("gamerule minecraft:spawn_mobs false"); server.runCommand("time set noon");
			server.runCommand("forceload add -16 -16 64 16"); context.waitTicks(20);
			server.runCommand("fill -8 63 -10 64 63 10 bedrock");
			server.runCommand("fill -8 64 -10 32 67 10 stone");
			server.runCommand("fill -8 64 -10 5 67 10 air");
			server.runCommand("give @p netherite_pickaxe[enchantments={\"minecraft:efficiency\":5},unbreakable={}]");
			server.runCommand("effect give @p haste infinite 255 true");
			server.runCommand("tp @p 2.5 64 0.5 -90 0");
			server.runCommand("attribute @p minecraft:movement_speed base set 0");
			world.getClientWorld().waitForChunksRender(); context.waitTicks(5);
			server.runCommand("gamemode survival @p"); context.waitTicks(3);
			context.runOnClient(client -> {
				client.player.getInventory().setSelectedSlot(0); client.options.pauseOnLostFocus = true;
				client.mouseHandler.releaseMouse();
				GLFW.glfwSetWindowAttrib(client.getWindow().handle(), GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
				GLFW.glfwShowWindow(client.getWindow().handle());
			});
			context.waitTicks(3);
			context.runOnClient(client -> { GLFW.glfwIconifyWindow(client.getWindow().handle()); client.setWindowActive(false); });
			context.waitTicks(4);
			check(context.computeOnClient(client -> GLFW.glfwGetWindowAttrib(client.getWindow().handle(), GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE), "Windows confirmou minimização real");
			context.runOnClient(client -> ((avisaareia.gametest.mixin.BackgroundWindowAccessor) (Object) client.getWindow()).avisaareiaTest$setIconified(true));
			long start = System.nanoTime();
			context.runOnClient(client -> AvisaAreia.autoMiner().start()); context.waitTicks(3);
			check(context.computeOnClient(client -> AvisaAreia.autoMiner().isActive() && client.getFramerateLimitTracker().getFramerateLimit() == 60), "automina minimizada mantém 60 FPS");
			context.waitFor(client -> !AvisaAreia.autoMiner().isActive(), 200);
			check(context.computeOnClient(client -> AvisaAreia.autoMiner().lastStopReason().contains("sem avanço")), "replicou automina parada por falta de avanço");
			context.waitFor(client -> !notices.isEmpty(), 500);
			check((System.nanoTime() - start) / 1e9 >= 18, "respeitou o intervalo antes do aviso");
			check(notices.size() == 1 && notices.getFirst().title().contains("Automina") && notices.getFirst().message().contains("sem avanço") && notices.getFirst().sound(), "aviso sonoro identifica automina e causa da parada");
			context.waitTicks(80); check(notices.size() == 1, "não repetiu o aviso enquanto continuou preso");
			context.runOnClient(client -> { client.setScreen(null); client.options.pauseOnLostFocus = false; });
			server.runCommand("fill -8 64 -10 32 67 10 air");
			server.runCommand("clear @p"); server.runCommand("give @p netherite_sword[unbreakable={}]");
			server.runCommand("difficulty easy"); server.runCommand("tp @p 2.5 64 0.5 -90 0");
			server.runCommand("summon zombie 5.2 64 0.5 {NoAI:1b,Invulnerable:1b,Silent:1b,PersistenceRequired:1b}");
			server.runCommand("scoreboard objectives add notification dummy SAQUE"); server.runCommand("scoreboard objectives setdisplay sidebar notification");
			server.runOnServer(s -> {
				var board = s.getScoreboard(); var objective = board.getObjective("notification");
				board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("Cidade: Ilha Kraken"), objective).set(2);
				board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("Mobs restantes: 1"), objective).set(1);
			});
			context.waitTicks(5);
			context.runOnClient(client -> { client.player.getInventory().setSelectedSlot(0); AvisaAreia.autoSaque().start(); });
			int attempted = 0;
			for (int tick = 0; tick < 500 && notices.size() < 2; tick++) {
				context.waitTick();
				if (context.computeOnClient(client -> client.options.keyUp.isDown() || client.options.keyDown.isDown() || client.options.keyLeft.isDown() || client.options.keyRight.isDown())) attempted++;
			}
			check(notices.size() == 2 && attempted > 40 && context.computeOnClient(client -> AvisaAreia.autoSaque().isActive()), "avisou mesmo com automação ativa e teclas tentando mover");
			check(notices.getLast().title().contains("Saque") && notices.getLast().message().contains("mesmo local") && notices.getLast().message().contains("Instância:"), "aviso identifica modo e instância presa");
			context.runOnClient(client -> AvisaAreia.autoSaque().stop("interrompido por você"));
			context.waitTicks(430); check(notices.size() == 2, "parada manual não gerou notificação");
			server.runCommand("scoreboard objectives setdisplay sidebar");
			context.waitTicks(3);
			context.runOnClient(client -> AvisaAreia.raidLoop().start());
			context.waitFor(client -> !AvisaAreia.raidLoop().isActive(), 400);
			context.waitFor(client -> notices.size() == 3, 500);
			check(notices.getLast().message().contains("opção esperada"), "avisou quando o ciclo falhou antes de iniciar o primeiro combate");
			AvisaAreia.LOGGER.info("[gametest notificações] avisos={} tentativasDeMovimento={}", notices.size(), attempted);
		} finally {
			context.runOnClient(client -> {
				AvisaAreia.autoMiner().stop("interrompida por você"); AvisaAreia.autoSaque().stop("interrompido por você");
				AvisaAreia.watchdog().sink(original);
				GLFW.glfwRestoreWindow(client.getWindow().handle()); GLFW.glfwHideWindow(client.getWindow().handle());
				((avisaareia.gametest.mixin.BackgroundWindowAccessor) (Object) client.getWindow()).avisaareiaTest$setIconified(false);
				client.setWindowActive(true);
			});
		}
	}
	private static void check(boolean result, String message) { if (!result) throw new AssertionError(message); AvisaAreia.LOGGER.info("[gametest notificações] ok: {}", message); }
}
