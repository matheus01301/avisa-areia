package avisaareia.gametest;

import avisaareia.AvisaAreia;
import java.util.stream.StreamSupport;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import org.lwjgl.glfw.GLFW;

/** Exercita quebra vanilla, navegação, areia e interrupções em uma mina separada. */
public final class AutoMinerClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (Boolean.getBoolean("avisaareia.benchmark") || Boolean.getBoolean("avisaareia.raidOnly")) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			server.runCommand("difficulty peaceful");
			server.runCommand("gamemode creative @p");
			server.runCommand("time set noon");
			server.runCommand("tp @p 3000 100 3000");
			context.waitTicks(40);
			server.runCommand("forceload add -16 -16 32 16");
			server.runCommand("fill -2 62 -4 26 67 4 bedrock");
			server.runCommand("fill 0 63 -2 24 63 2 stone");
			server.runCommand("fill 0 66 -2 24 66 2 stone");
			server.runCommand("fill 0 64 -2 24 65 2 stone");
			server.runCommand("fill 0 64 -2 5 65 2 air");
			server.runCommand("setblock 16 64 0 sand");
			server.runCommand("give @p netherite_pickaxe[enchantments={\"minecraft:efficiency\":5}]");
			server.runCommand("effect give @p saturation infinite 0 true");
			server.runCommand("effect give @p haste infinite 255 true");
			server.runCommand("effect give @p night_vision infinite 0 true");
			server.runCommand("tp @p 2.5 64 0.5 -90 0");
			world.getClientWorld().waitForChunksRender();
			context.waitTicks(30);
			server.runCommand("gamemode survival @p");
			context.waitTicks(5);
			context.runOnClient(client -> {
				client.player.getInventory().setSelectedSlot(0);
				client.options.autoJump().set(false);
				AvisaAreia.autoMiner().start();
			});
			check(context.computeOnClient(client -> AvisaAreia.autoMiner().isActive()), "modo iniciou sem areia exposta");
			context.waitTicks(4);
			check(context.computeOnClient(client -> client.options.keyUp.isDown()), "avanço mantido enquanto minera");
			context.waitFor(client -> client.player.getMainHandItem().getDamageValue() > 0, 100);
			check(context.computeOnClient(client -> client.player.getMainHandItem().getDamageValue() > 0),
				"mineração normal em sobrevivência consumiu durabilidade");
			context.waitFor(client -> client.player.getX() > 3.6 || !AvisaAreia.autoMiner().isActive(), 800);
			check(context.computeOnClient(client -> client.player.getX() > 3.6),
				"andou pelo espaço aberto; estado: " + context.computeOnClient(client -> AvisaAreia.autoMiner().status()));
			context.waitFor(client -> client.player.getInventory().countItem(Blocks.SAND.asItem()) > 0 || !AvisaAreia.autoMiner().isActive(), 1600);
			check(context.computeOnClient(client -> AvisaAreia.autoMiner().isActive()
				&& client.player.getInventory().countItem(Blocks.SAND.asItem()) > 0),
				"quebrou e recolheu a areia sem desligar; estado: " + context.computeOnClient(client -> AvisaAreia.autoMiner().status()));
			check(context.computeOnClient(client -> !client.level.getBlockState(new BlockPos(16, 64, 0)).is(Blocks.SAND)),
				"areia encontrada foi minerada");
			context.waitFor(client -> !AvisaAreia.autoMiner().isCollecting() || !AvisaAreia.autoMiner().isActive(), 200);
			check(context.computeOnClient(client -> AvisaAreia.autoMiner().isActive()), "retomou a busca automaticamente");
			context.runOnClient(client -> AvisaAreia.autoMiner().stop("fim do teste de coleta"));
			assertReleased(context);
			check(context.computeOnClient(client -> StreamSupport.stream(
				BlockPos.betweenClosed(0, 63, -2, 24, 63, 2).spliterator(), false)
				.allMatch(pos -> client.level.getBlockState(pos).is(Blocks.STONE))), "piso de pedra preservado");
			check(context.computeOnClient(client -> StreamSupport.stream(
				BlockPos.betweenClosed(0, 66, -2, 24, 66, 2).spliterator(), false)
				.allMatch(pos -> client.level.getBlockState(pos).is(Blocks.STONE))), "teto de pedra preservado");
			context.takeScreenshot("automina-1-coletou-a-areia");
			server.runCommand("clear @p sand");
			context.waitTicks(5);

			resetRoom(context, server);
			context.getInput().pressKey(GLFW.GLFW_KEY_G);
			check(context.computeOnClient(client -> AvisaAreia.autoMiner().isActive()), "G iniciou a automina");
			context.getInput().pressKey(GLFW.GLFW_KEY_G);
			check(context.computeOnClient(client -> !AvisaAreia.autoMiner().isActive()), "G interrompeu a automina");
			assertReleased(context);

			context.runOnClient(client -> {
				client.mouseHandler.grabMouse();
				AvisaAreia.autoMiner().start();
			});
			context.getInput().moveCursor(80, 0);
			context.waitTick();
			context.getInput().moveCursor(80, 0);
			context.waitTicks(2);
			check(context.computeOnClient(client -> !AvisaAreia.autoMiner().isActive()
				&& AvisaAreia.autoMiner().lastStopReason().contains("manual")), "mover o mouse interrompeu");
			assertReleased(context);

			context.runOnClient(client -> AvisaAreia.autoMiner().start());
			context.getInput().holdKey(options -> options.keyLeft);
			context.waitTicks(2);
			check(context.computeOnClient(client -> !AvisaAreia.autoMiner().isActive()
				&& AvisaAreia.autoMiner().lastStopReason().contains("manual")), "movimento manual interrompeu");
			context.getInput().releaseKey(options -> options.keyLeft);
			context.waitTicks(5);

			context.runOnClient(client -> AvisaAreia.autoMiner().start());
			context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
			context.waitTick();
			check(context.computeOnClient(client -> !AvisaAreia.autoMiner().isActive()
				&& AvisaAreia.autoMiner().lastStopReason().contains("menu")), "inventário aberto interrompeu");
			assertReleased(context);
			context.setScreen(() -> null);

			context.runOnClient(client -> {
				client.player.getMainHandItem().setDamageValue(client.player.getMainHandItem().getMaxDamage() - 1);
				AvisaAreia.autoMiner().start();
			});
			context.waitTick();
			check(context.computeOnClient(client -> !AvisaAreia.autoMiner().isActive()
				&& AvisaAreia.autoMiner().lastStopReason().contains("durabilidade")), "protegeu picareta quase quebrada");
			context.runOnClient(client -> client.player.getMainHandItem().setDamageValue(0));

			resetRoom(context, server);
			context.getInput().pressKey(GLFW.GLFW_KEY_N);
			check(context.computeOnClient(client -> !AvisaAreia.isEnabled()), "avisos desligados antes do teste de parada");
			context.runOnClient(client -> AvisaAreia.autoMiner().start());
			server.runCommand("setblock 4 64 2 sand");
			context.waitTicks(2);
			check(context.computeOnClient(client -> AvisaAreia.autoMiner().isActive()), "areia iniciou coleta sem interromper a automina");
			check(context.computeOnClient(client -> !AvisaAreia.isEnabled() && AvisaAreia.highlighted().isEmpty()),
				"automina manteve a coleta sem reativar os avisos");
			context.runOnClient(client -> AvisaAreia.autoMiner().stop("fim do teste com avisos desligados"));
			assertReleased(context);
			server.runCommand("setblock 4 64 2 air");
			context.waitTicks(3);
			context.getInput().pressKey(GLFW.GLFW_KEY_N);

			context.runOnClient(client -> AvisaAreia.autoMiner().start());
			server.runCommand("give @p sand");
			context.waitTicks(3);
			check(context.computeOnClient(client -> AvisaAreia.autoMiner().isActive()),
				"entrada de areia no inventário não interrompeu a busca");
			context.runOnClient(client -> AvisaAreia.autoMiner().stop("fim do teste de inventário"));
			assertReleased(context);
			server.runCommand("clear @p sand");
			context.waitTicks(3);

			context.runOnClient(client -> AvisaAreia.autoMiner().start());
			check(context.computeOnClient(client -> AvisaAreia.autoMiner().isActive()), "modo ativo antes da perda de foco");
			int unfocusedDamage = context.computeOnClient(client -> client.player.getMainHandItem().getDamageValue());
			context.runOnClient(client -> {
				client.mouseHandler.releaseMouse();
				client.setWindowActive(false);
			});
			context.waitTicks(40);
			check(context.computeOnClient(client -> AvisaAreia.autoMiner().isActive()
				&& !client.mouseHandler.isMouseGrabbed()
				&& client.player.getMainHandItem().getDamageValue() > unfocusedDamage), "continuou minerando sem foco e sem mouse capturado");
			context.runOnClient(client -> AvisaAreia.autoMiner().stop("fim do teste sem foco"));
			assertReleased(context);
			context.runOnClient(client -> {
				client.setWindowActive(true);
				client.mouseHandler.grabMouse();
			});
			context.waitTicks(2);

			// Duas plataformas separadas por uma vala: nenhum passo pode atravessá-la.
			server.runCommand("fill 0 64 -2 24 65 2 air");
			server.runCommand("fill 4 63 -2 5 63 2 air");
			server.runCommand("fill 6 64 -2 7 65 2 stone");
			server.runCommand("tp @p 2.5 64 0.5 -90 0");
			context.waitTicks(10);
			context.runOnClient(client -> AvisaAreia.autoMiner().start());
			context.waitFor(client -> !AvisaAreia.autoMiner().isActive(), 600);
			check(context.computeOnClient(client -> client.player.getX() < 3.7 && Math.abs(client.player.getY() - 64) < 0.1),
				"não atravessou a vala nem caiu");
			assertReleased(context);
			context.takeScreenshot("automina-2-respeitou-a-vala");
			continuousMining(context, server, world);
		}
	}

	private static void continuousMining(ClientGameTestContext context, TestServerContext server, TestSingleplayerContext world) {
		server.runCommand("gamemode creative @p");
		server.runCommand("tp @p 3000 100 3000");
		context.waitTicks(10);
		server.runCommand("forceload add 80 -32 160 32");
		context.waitTicks(5);
		server.runCommand("fill 94 62 -26 145 67 25 bedrock");
		server.runCommand("fill 96 63 -24 143 63 23 stone");
		server.runCommand("fill 96 66 -24 143 66 23 stone");
		server.runCommand("fill 96 64 -24 143 65 23 stone");
		server.runCommand("fill 96 64 -24 102 65 23 air");
		// Sobras em alturas diferentes, como as deixadas pelas habilidades da picareta.
		server.runCommand("fill 103 65 -2 108 65 2 air");
		server.runCommand("fill 104 64 3 108 64 7 air");
		// Pedra próxima atrás/lado não deve desviar a escavação para um círculo.
		server.runCommand("fill 98 64 -4 99 65 -3 stone");
		server.runCommand("fill 98 64 4 100 65 5 stone");
		server.runCommand("tp @p 100.5 64 0.5 -90 0");
		world.getClientWorld().waitForChunksRender();
		context.waitTicks(20);
		server.runCommand("gamemode survival @p");
		context.waitTicks(5);
		int initialDamage = context.computeOnClient(client -> client.player.getMainHandItem().getDamageValue());
		context.runOnClient(client -> AvisaAreia.autoMiner().start());
		int forward = 0;
		int lateral = 0;
		int material = 0;
		int backwards = 0;
		double previousX = 100.5;
		double maxTurn = 0;
		for (int tick = 0; tick < 320; tick++) {
			context.waitTick();
			int mask = context.computeOnClient(client -> {
				if (!AvisaAreia.autoMiner().isActive()) throw new AssertionError("Modo parou na frente irregular: " + AvisaAreia.autoMiner().status());
				if (client.options.keyLeft.isDown() && client.options.keyRight.isDown()) throw new AssertionError("Laterais se anulam");
				int bits = client.options.keyUp.isDown() ? 1 : 0;
				if (client.options.keyLeft.isDown() || client.options.keyRight.isDown()) bits |= 2;
				if (client.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit
					&& hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
					&& hit.getBlockPos().getY() >= 64 && hit.getBlockPos().getY() <= 65
					&& client.level.getBlockState(hit.getBlockPos()).is(Blocks.STONE)) bits |= 4;
				return bits;
			});
			if ((mask & 1) != 0) forward++;
			if ((mask & 2) != 0) lateral++;
			if ((mask & 4) != 0) material++;
			double currentX = context.computeOnClient(client -> client.player.getX());
			if (currentX < previousX - 0.02) backwards++;
			previousX = currentX;
			maxTurn = Math.max(maxTurn, context.computeOnClient(client ->
				(double) Math.abs(net.minecraft.util.Mth.wrapDegrees(client.player.getYRot() + 90))));
		}
		int damage = context.computeOnClient(client -> client.player.getMainHandItem().getDamageValue()) - initialDamage;
		double distance = context.computeOnClient(client -> Math.sqrt(
			Math.pow(client.player.getX() - 100.5, 2) + Math.pow(client.player.getZ() - 0.5, 2)));
		double advance = context.computeOnClient(client -> client.player.getX() - 100.5);
		AvisaAreia.LOGGER.info("[gametest ritmo] W {}/320, lateral {}/320, mira na pedra {}/320, quebras {}, deslocamento {}, avanço {}, recuos {}, giro máximo {}",
			forward, lateral, material, damage, distance, advance, backwards, maxTurn);
		check(forward >= 240, "avanço contínuo em pelo menos 75% dos ticks; veio " + forward);
		check(lateral >= 60, "correções laterais presentes; veio " + lateral);
		check(material >= 64, "mira acompanha a frente de pedra; veio " + material);
		check(damage >= 20 && advance >= 10, "limpou a frente e avançou na direção inicial; quebras " + damage + ", avanço " + advance);
		check(advance >= distance * 0.8 && backwards <= 16, "trajeto progride para a frente em vez de circular");
		check(maxTurn < 65, "câmera varreu sem perseguir blocos atrás; giro máximo " + maxTurn);
		context.takeScreenshot("automina-3-frente-irregular");
		context.runOnClient(client -> AvisaAreia.autoMiner().stop("fim do teste de ritmo"));
		assertReleased(context);
		check(context.computeOnClient(client -> StreamSupport.stream(BlockPos.betweenClosed(96, 63, -24, 143, 63, 23)
			.spliterator(), false).allMatch(pos -> client.level.getBlockState(pos).is(Blocks.STONE))), "piso preservado com movimento lateral");
		check(context.computeOnClient(client -> StreamSupport.stream(BlockPos.betweenClosed(96, 66, -24, 143, 66, 23)
			.spliterator(), false).allMatch(pos -> client.level.getBlockState(pos).is(Blocks.STONE))), "teto preservado com mira adaptativa");
	}

	private static void resetRoom(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("fill 0 64 -2 24 65 2 stone");
		server.runCommand("fill 0 64 -2 5 65 2 air");
		server.runCommand("tp @p 2.5 64 0.5 -90 0");
		context.waitTicks(10);
	}

	private static void assertReleased(ClientGameTestContext context) {
		check(context.computeOnClient(client -> !client.options.keyUp.isDown() && !client.options.keyAttack.isDown()
			&& !client.options.keyLeft.isDown() && !client.options.keyRight.isDown()),
			"teclas de andar, deslocar e atacar foram liberadas");
	}

	private static void check(boolean ok, String what) {
		if (!ok) {
			throw new AssertionError("Falhou: " + what);
		}
		AvisaAreia.LOGGER.info("[gametest automina] ok: {}", what);
	}
}
