package avisaareia.gametest;

import avisaareia.AvisaAreia;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import org.lwjgl.glfw.GLFW;

/** Exercita coleta fora do eixo, fila de alvos, areia alta, cancelamento e perigos. */
public final class SandCollectionClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (Boolean.getBoolean("avisaareia.benchmark") || Boolean.getBoolean("avisaareia.raidOnly")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			server.runCommand("difficulty peaceful");
			server.runCommand("gamemode creative @p");
			server.runCommand("time set noon");
			server.runCommand("forceload add -16 -32 48 32");
			context.waitTicks(20);
			server.runCommand("fill -4 63 -12 44 63 12 bedrock");
			server.runCommand("fill -4 68 -12 44 68 12 bedrock");
			server.runCommand("give @p netherite_pickaxe[enchantments={\"minecraft:efficiency\":5},unbreakable={}]");
			server.runCommand("effect give @p haste infinite 255 true");
			server.runCommand("effect give @p saturation infinite 0 true");
			server.runCommand("effect give @p night_vision infinite 0 true");
			reset(context, server, world);
			context.runOnClient(client -> AvisaAreia.autoMiner().start());
			server.runCommand("setblock 13 64 5 sand");
			server.runCommand("setblock 13 65 5 sand");
			server.runCommand("setblock 15 64 -4 sand");
			server.runCommand("setblock 11 67 -5 sand");
			context.waitFor(client -> client.player.getInventory().countItem(Items.SAND) >= 4 || !AvisaAreia.autoMiner().isActive(), 1600);
			check(context.computeOnClient(client -> AvisaAreia.autoMiner().isActive()
				&& client.player.getInventory().countItem(Items.SAND) >= 4),
				"coletou quatro areias em três colunas, inclusive acima da cabeça: " + context.computeOnClient(client -> AvisaAreia.autoMiner().status()));
			context.waitFor(client -> !AvisaAreia.autoMiner().isCollecting() || !AvisaAreia.autoMiner().isActive(), 200);
			double resumeX = context.computeOnClient(client -> client.player.getX());
			context.waitFor(client -> client.player.getX() > resumeX + 3 || !AvisaAreia.autoMiner().isActive(), 200);
			check(context.computeOnClient(client -> AvisaAreia.autoMiner().isActive() && client.player.getX() > resumeX + 3),
				"retomou o avanço na direção inicial depois da coleta");
			BlockPos secondVein = context.computeOnClient(client -> client.player.blockPosition().offset(5, 0, 2));
			server.runOnServer(s -> {
				s.overworld().setBlock(secondVein, Blocks.SAND.defaultBlockState(), 3);
				s.overworld().setBlock(secondVein.above(), Blocks.SAND.defaultBlockState(), 3);
			});
			context.waitFor(client -> client.player.getInventory().countItem(Items.SAND) >= 6 || !AvisaAreia.autoMiner().isActive(), 500);
			check(context.computeOnClient(client -> AvisaAreia.autoMiner().isActive()
				&& client.player.getInventory().countItem(Items.SAND) >= 6), "encontrou e coletou um segundo veio sem apertar G novamente");
			context.waitFor(client -> !AvisaAreia.autoMiner().isCollecting() || !AvisaAreia.autoMiner().isActive(), 200);
			check(context.computeOnClient(client -> AvisaAreia.autoMiner().isActive()), "continuou ligada após o segundo ciclo");
			check(server.computeOnServer(s -> {
				for (BlockPos pos : BlockPos.betweenClosed(-4, 63, -12, 44, 63, 12)) {
					if (!s.overworld().getBlockState(pos).is(Blocks.BEDROCK)) return false;
				}
				return true;
			}), "piso permaneceu inteiro durante a coleta");
			context.takeScreenshot("coleta-1-multiplos-alvos-e-retomada");

			reset(context, server, world);
			context.runOnClient(client -> AvisaAreia.autoMiner().start());
			server.runCommand("setblock 13 64 5 sand");
			context.waitFor(client -> AvisaAreia.autoMiner().isCollecting(), 40);
			context.getInput().pressKey(GLFW.GLFW_KEY_G);
			check(context.computeOnClient(client -> !AvisaAreia.autoMiner().isActive()), "G cancelou durante a coleta");
			assertReleased(context);

			reset(context, server, world);
			server.runOnServer(s -> {
				var inventory = s.getPlayerList().getPlayers().getFirst().getInventory();
				for (int slot = 1; slot < 36; slot++) inventory.setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
			});
			context.waitTicks(3);
			context.runOnClient(client -> AvisaAreia.autoMiner().start());
			server.runCommand("setblock 4 64 2 sand");
			context.waitFor(client -> !AvisaAreia.autoMiner().isActive(), 300);
			check(context.computeOnClient(client -> AvisaAreia.autoMiner().lastStopReason().contains("inventário cheio")), "parou quando não havia espaço para areia");
			assertReleased(context);

			reset(context, server, world);
			server.runCommand("fill -4 64 -12 44 67 12 air");
			server.runCommand("fill 6 63 -12 6 63 12 air");
			context.waitTicks(3);
			context.runOnClient(client -> AvisaAreia.autoMiner().start());
			server.runCommand("setblock 10 64 0 sand");
			context.waitFor(client -> !AvisaAreia.autoMiner().isActive(), 100);
			check(context.computeOnClient(client -> client.player.getX() < 5.7 && Math.abs(client.player.getY() - 64) < .1
				&& AvisaAreia.autoMiner().lastStopReason().contains("caminho seguro")), "não atravessou a vala para alcançar areia");
			assertReleased(context);
			context.takeScreenshot("coleta-2-respeitou-a-vala");
		}
	}

	private static void reset(ClientGameTestContext context, TestServerContext server, TestSingleplayerContext world) {
		context.runOnClient(client -> AvisaAreia.autoMiner().stop("preparação do teste de coleta"));
		server.runCommand("gamemode creative @p");
		server.runCommand("tp @p -2.5 64 0.5 -90 0");
		server.runCommand("kill @e[type=minecraft:falling_block]");
		server.runCommand("kill @e[type=minecraft:item]");
		server.runCommand("fill -4 64 -12 44 67 12 stone");
		server.runCommand("fill -4 64 -12 5 67 12 air");
		server.runCommand("clear @p sand");
		server.runCommand("clear @p cobblestone");
		server.runCommand("tp @p 2.5 64 0.5 -90 0");
		world.getClientWorld().waitForChunksRender();
		context.waitTicks(5);
		server.runCommand("gamemode survival @p");
		context.waitTicks(3);
		context.runOnClient(client -> {
			client.player.getInventory().setSelectedSlot(0);
			client.options.autoJump().set(false);
		});
	}

	private static void assertReleased(ClientGameTestContext context) {
		check(context.computeOnClient(client -> !client.options.keyUp.isDown() && !client.options.keyLeft.isDown()
			&& !client.options.keyRight.isDown() && !client.options.keyAttack.isDown()), "liberou os controles");
	}

	private static void check(boolean condition, String message) {
		if (!condition) throw new AssertionError(message);
		AvisaAreia.LOGGER.info("[gametest coleta] ok: {}", message);
	}
}
