package avisaareia;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import org.lwjgl.glfw.GLFW;

/** Reproduz a borda Z=1500, com piso Y=0, e exercita os demais lados e cantos. */
public final class BorderMiningClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (Boolean.getBoolean("avisaareia.benchmark") || Boolean.getBoolean("avisaareia.raidOnly")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("difficulty peaceful");
			server.runCommand("gamemode creative @p");
			server.runCommand("forceload add 112 1440 176 1520");
			context.waitTicks(20);
			server.runCommand("fill 120 0 1455 170 0 1505 bedrock");
			server.runCommand("fill 120 5 1455 170 5 1505 bedrock");
			server.runCommand("tp @p 145 1 1480");
			server.runCommand("worldborder center 145.0 1480.0");
			server.runCommand("worldborder set 40");
			server.runCommand("give @p netherite_pickaxe[enchantments={\"minecraft:efficiency\":5},unbreakable={}]");
			server.runCommand("effect give @p haste infinite 255 true");
			server.runCommand("effect give @p saturation infinite 0 true");
			server.runCommand("effect give @p night_vision infinite 0 true");
			for (double[] sample : new double[][] {
				{145, 1490, 0}, {155, 1480, -90}, {145, 1470, 180}, {135, 1480, 90},
				{164.7, 1499.7, 0}, {145.33, 1499.7, 0}}) {
				context.runOnClient(client -> AvisaAreia.autoMiner().stop("preparação do teste da borda"));
				server.runCommand("gamemode creative @p");
				server.runCommand("kill @e[type=minecraft:item]");
				server.runCommand("fill 120 1 1455 170 4 1505 stone");
				BlockPos start = BlockPos.containing(sample[0], 1, sample[1]);
				server.runOnServer(s -> {
					for (BlockPos pos : BlockPos.betweenClosed(start.offset(-1, 0, -1), start.offset(1, 3, 1))) {
						s.overworld().setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
					}
				});
				server.runCommand(String.format(java.util.Locale.ROOT, "tp @p %.3f 1 %.3f %.1f 0", sample[0], sample[1], sample[2]));
				world.getClientWorld().waitForChunksRender();
				context.waitTicks(5);
				server.runCommand("gamemode survival @p");
				context.waitTicks(3);
				check(context.computeOnClient(client -> Math.abs(client.level.getWorldBorder().getMaxZ() - 1500) < .01), "cliente recebeu a borda real em Z=1500");
				context.runOnClient(client -> {
					client.player.getInventory().setSelectedSlot(0);
					client.options.autoJump().set(false);
					AvisaAreia.autoMiner().start();
				});
				float previousYaw = (float) sample[2];
				boolean completed = false;
				for (int tick = 0; tick < 500; tick++) {
					context.waitTick();
					check(context.computeOnClient(client -> AvisaAreia.autoMiner().isActive()), "continuou ativa na borda: " + context.computeOnClient(client -> AvisaAreia.autoMiner().status()));
					check(context.computeOnClient(client -> client.player.getBoundingBox().minX >= 124.99
						&& client.player.getBoundingBox().maxX <= 165.01 && client.player.getBoundingBox().minZ >= 1459.99
						&& client.player.getBoundingBox().maxZ <= 1500.01 && Math.abs(client.player.getY() - 1) < .1), "corpo permaneceu dentro da mina e no piso");
					float yaw = context.computeOnClient(client -> client.player.getYRot());
					check(Math.abs(Mth.wrapDegrees(yaw - previousYaw)) < 12, "giro da borda permaneceu suave");
					previousYaw = yaw;
					if (context.computeOnClient(client -> AvisaAreia.autoMiner().borderTurnCount() > 0 && !AvisaAreia.autoMiner().isBorderDetouring())) {
						completed = true;
						break;
					}
				}
				check(completed, "concluiu mudança de faixa sem ficar presa na borda");
				check(context.computeOnClient(client -> client.level.getWorldBorder().getDistanceToBorder(client.player) > 3), "afastou-se da borda para o interior");
				AvisaAreia.LOGGER.info("[gametest borda] caso x={} z={} yaw={} concluiu; posição={}", sample[0], sample[1], sample[2],
					context.computeOnClient(client -> client.player.position().toString()));
			}
			// A coleta continua funcionando depois de mudar a direção principal.
			server.runOnServer(s -> {
				var player = s.getPlayerList().getPlayers().getFirst();
				s.overworld().setBlock(player.blockPosition().north(3), Blocks.SAND.defaultBlockState(), 3);
			});
			context.waitFor(client -> client.player.getInventory().countItem(Items.SAND) > 0 || !AvisaAreia.autoMiner().isActive(), 300);
			check(context.computeOnClient(client -> AvisaAreia.autoMiner().isActive() && client.player.getInventory().countItem(Items.SAND) > 0), "coletou areia após o desvio da borda");
			context.getInput().pressKey(GLFW.GLFW_KEY_G);
			check(context.computeOnClient(client -> !AvisaAreia.autoMiner().isActive()
				&& !client.options.keyUp.isDown() && !client.options.keyAttack.isDown()), "G parou e liberou controles após desvio/coleta");
			context.takeScreenshot("borda-1-retornou-ao-interior");
		}
	}

	private static void check(boolean condition, String description) {
		if (!condition) throw new AssertionError(description);
	}
}
