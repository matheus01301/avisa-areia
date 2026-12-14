package avisaareia.gametest;

import avisaareia.AvisaAreia;
import avisaareia.gametest.mixin.BackgroundWindowAccessor;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.level.block.Blocks;
import org.lwjgl.glfw.GLFW;

/** Minimiza a janela real do cliente de teste e verifica quebra, coleta e retorno. */
public final class BackgroundMiningClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (Boolean.getBoolean("avisaareia.benchmark") || Boolean.getBoolean("avisaareia.raidOnly")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("difficulty peaceful");
			server.runCommand("gamemode creative @p");
			server.runCommand("time set noon");
			server.runCommand("forceload add -16 -16 64 16");
			context.waitTicks(20);
			server.runCommand("fill -4 63 -6 64 63 6 bedrock");
			server.runCommand("fill -4 68 -6 64 68 6 bedrock");
			server.runCommand("fill -4 64 -6 64 67 6 stone");
			server.runCommand("fill -4 64 -6 5 67 6 air");
			server.runCommand("give @p netherite_pickaxe[enchantments={\"minecraft:efficiency\":5}]");
			server.runCommand("effect give @p haste infinite 255 true");
			server.runCommand("effect give @p saturation infinite 0 true");
			server.runCommand("effect give @p night_vision infinite 0 true");
			server.runCommand("tp @p 2.5 64 0.5 -90 0");
			world.getClientWorld().waitForChunksRender();
			context.waitTicks(5);
			server.runCommand("gamemode survival @p");
			context.waitTicks(3);
			context.runOnClient(client -> {
				client.player.getInventory().setSelectedSlot(0);
				client.options.autoJump().set(false);
				client.options.pauseOnLostFocus = true;
				AvisaAreia.autoMiner().start();
			});
			try {
				context.runOnClient(client -> {
					client.mouseHandler.releaseMouse();
					// O harness cria uma janela oculta. Uma janela visível é necessária
					// para o Windows processar a minimização real.
					GLFW.glfwSetWindowAttrib(client.getWindow().handle(), GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
					GLFW.glfwShowWindow(client.getWindow().handle());
				});
				context.waitTicks(3);
				context.runOnClient(client -> {
					GLFW.glfwIconifyWindow(client.getWindow().handle());
					client.setWindowActive(false);
				});
				context.waitTicks(5);
				check(context.computeOnClient(client -> GLFW.glfwGetWindowAttrib(client.getWindow().handle(), GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE),
					"Windows/GLFW confirmou a minimização real");
				context.runOnClient(client -> {
					// Fabric Client GameTest cancela onIconify. Copia o valor nativo,
					// preservando a verificação de que a janela realmente minimizou.
					((BackgroundWindowAccessor) (Object) client.getWindow()).avisaareiaTest$setIconified(
						GLFW.glfwGetWindowAttrib(client.getWindow().handle(), GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE);
				});
				check(context.computeOnClient(client -> client.getWindow().isIconified()), "janela de teste realmente minimizada");
				check(context.computeOnClient(client -> !client.mouseHandler.isMouseGrabbed() && client.screen == null
					&& !client.isPaused() && client.getFramerateLimitTracker().getFramerateLimit() == 60), "cursor livre e jogo sem pausa automática a 60 FPS");
				context.getInput().moveCursor(80, 20);
				context.waitTicks(2);
				check(context.computeOnClient(client -> AvisaAreia.autoMiner().isActive()), "movimento de cursor fora de foco não interrompeu a automina");
				int initialDamage = context.computeOnClient(client -> client.player.getMainHandItem().getDamageValue());
				double initialX = context.computeOnClient(client -> client.player.getX());
				context.waitTicks(80);
				check(context.computeOnClient(client -> client.getWindow().isIconified() && AvisaAreia.autoMiner().isActive()
					&& client.player.getMainHandItem().getDamageValue() > initialDamage && client.player.getX() > initialX + 1), "quebrou blocos e avançou com a janela minimizada");
				server.runOnServer(s -> {
					var player = s.getPlayerList().getPlayers().getFirst();
					s.overworld().setBlock(player.blockPosition().offset(4, 0, 2), Blocks.SAND.defaultBlockState(), 3);
				});
				context.waitFor(client -> client.player.getInventory().countItem(Blocks.SAND.asItem()) > 0 || !AvisaAreia.autoMiner().isActive(), 400);
				check(context.computeOnClient(client -> client.getWindow().isIconified() && AvisaAreia.autoMiner().isActive()
					&& client.player.getInventory().countItem(Blocks.SAND.asItem()) > 0), "coletou areia enquanto minimizado");
				context.waitFor(client -> !AvisaAreia.autoMiner().isCollecting() || !AvisaAreia.autoMiner().isActive(), 200);
				check(context.computeOnClient(client -> AvisaAreia.autoMiner().isActive()), "retomou a busca em segundo plano");
				context.runOnClient(client -> AvisaAreia.autoMiner().stop("fim do teste minimizado"));
				check(context.computeOnClient(client -> client.getFramerateLimitTracker().getFramerateLimit() == 10
					&& !client.options.keyUp.isDown() && !client.options.keyAttack.isDown()), "ao parar, restaurou limite normal minimizado e liberou controles");
			} finally {
				context.runOnClient(client -> {
					GLFW.glfwRestoreWindow(client.getWindow().handle());
					GLFW.glfwHideWindow(client.getWindow().handle());
					((BackgroundWindowAccessor) (Object) client.getWindow()).avisaareiaTest$setIconified(false);
					client.setWindowActive(true);
				});
			}
			context.waitTicks(5);
			context.runOnClient(client -> AvisaAreia.autoMiner().start());
			context.getInput().holdKey(options -> options.keyLeft);
			context.waitTicks(2);
			check(context.computeOnClient(client -> !AvisaAreia.autoMiner().isActive()), "controles manuais voltaram a interromper após restaurar");
			context.getInput().releaseKey(options -> options.keyLeft);
			context.waitTicks(3);
			context.runOnClient(client -> AvisaAreia.autoMiner().start());
			context.setScreen(() -> new InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
			context.waitTick();
			check(context.computeOnClient(client -> !AvisaAreia.autoMiner().isActive()), "abrir menu continuou interrompendo a automina");
			context.setScreen(() -> null);
		}
	}

	private static void check(boolean condition, String description) {
		if (!condition) throw new AssertionError(description);
		AvisaAreia.LOGGER.info("[gametest segundo plano] ok: {}", description);
	}
}
