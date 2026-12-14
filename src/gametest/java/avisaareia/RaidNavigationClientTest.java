package avisaareia;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.world.scores.ScoreHolder;
import org.lwjgl.glfw.GLFW;

/** Retorno ao baú em piso decorado, folhas verticais e recuperação sem avanço. */
public final class RaidNavigationClientTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		if ((Boolean.getBoolean("avisaareia.raidReplay") && !Boolean.getBoolean("avisaareia.includeRaidRegression")) || Boolean.getBoolean("avisaareia.benchmark") || Boolean.getBoolean("avisaareia.loopOnly") || Boolean.getBoolean("avisaareia.combatOnly") || Integer.getInteger("avisaareia.combatUntil", 5) < 5) return;
		try (var world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("difficulty easy"); server.runCommand("gamemode creative @p");
			server.runCommand("time set midnight"); server.runCommand("gamerule minecraft:spawn_mobs false");
			server.runCommand("forceload add -16 -16 48 16"); context.waitTicks(20);
			server.runCommand("fill -4 47 -8 36 47 8 bedrock");
			server.runCommand("give @p netherite_sword[enchantments={\"minecraft:sharpness\":5},unbreakable={}]");
			server.runCommand("effect give @p strength infinite 10 true");
			server.runCommand("effect give @p saturation infinite 0 true");
			server.runCommand("scoreboard objectives add navigation dummy SAQUE");
			server.runCommand("scoreboard objectives setdisplay sidebar navigation");
			String[] facing = {"east", "west", "north", "south", "east", "west"};
			for (int scenario = 0; scenario < facing.length; scenario++) {
				context.runOnClient(client -> { AvisaAreia.raidLoop().stop("preparação da rota"); AvisaAreia.autoSaque().stop("preparação da rota"); });
				server.runCommand("gamemode creative @p"); server.runCommand("kill @e[type=!player]");
				server.runCommand("fill -4 48 -8 36 52 8 air");
				server.runCommand("fill 20 48 -2 22 48 2 oak_trapdoor[open=false,half=bottom]");
				if (scenario != 4) server.runCommand("fill 18 48 -3 18 49 3 oak_trapdoor[open=true,facing=" + facing[scenario] + "]");
				server.runCommand("setblock 16 48 2 barrel");
				server.runCommand("setblock 24 48 -1 oak_fence");
				server.runCommand("setblock 32 48 -3 chest");
				server.runCommand("scoreboard players reset * navigation");
				score(server, "Cidade: Ilha Kraken", 4); score(server, "Mobs restantes: 1", 3);
				server.runCommand("tp @p 10.5 48 0.5 -90 0");
				server.runCommand("attribute @p minecraft:movement_speed base set 0.1");
				server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().setHealth(20));
				world.getClientWorld().waitForChunksRender(); context.waitTicks(3);
				server.runCommand("gamemode survival @p");
				server.runCommand("summon zombie 13.5 48 0.5 {NoAI:1b,Health:2.0f,Silent:1b,PersistenceRequired:1b}"); context.waitTicks(3);
				context.runOnClient(client -> { client.player.getInventory().setSelectedSlot(0); AvisaAreia.autoSaque().start(); });
				context.waitFor(client -> client.level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, client.player.getBoundingBox().inflate(8), e -> AutoSaque.enemy(e) && e.isAlive()).isEmpty(), 120);
				score(server, "Mobs restantes: 1", null); score(server, "Mobs restantes: 0", 3);
				if (scenario == 5) {
					context.waitFor(client -> client.player.getX() > 14 || !AvisaAreia.autoSaque().isActive(), 160);
					server.runCommand("attribute @p minecraft:movement_speed base set 0"); context.waitTicks(50);
					check(context.computeOnClient(client -> AvisaAreia.autoSaque().isActive() && AvisaAreia.autoSaque().routeRecoveries() > 0), "recalculou e tentou saída após ficar sem avanço");
					server.runCommand("attribute @p minecraft:movement_speed base set 0.1");
				}
				context.waitFor(client -> !AvisaAreia.autoSaque().isActive(), 500);
				check(context.computeOnClient(client -> AvisaAreia.autoSaque().lastStopReason().contains("baú aberto") && client.player.isAlive() && client.player.getY() >= 48),
					"retornou e abriu o baú com trapdoors: cenário=" + scenario + " orientação=" + facing[scenario] + " motivo=" + context.computeOnClient(client -> AvisaAreia.autoSaque().lastStopReason()));
				check(context.computeOnClient(client -> client.level.getBlockState(new net.minecraft.core.BlockPos(20, 48, 0)).is(net.minecraft.world.level.block.Blocks.OAK_TRAPDOOR)), "preservou a decoração do piso");
				context.takeScreenshot("saque-trapdoor-" + scenario);
				context.runOnClient(client -> { client.player.closeContainer(); client.setScreen(null); }); context.waitTicks(3);
			}
			travel(context, server, world);
		}
	}
	private static void travel(ClientGameTestContext context, TestServerContext server, net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext world) {
		for (int scenario = 0; scenario < 2; scenario++) {
			server.runCommand("gamemode creative @p"); server.runCommand("kill @e[type=!player]");
			server.runCommand("fill -4 48 -8 36 56 8 air");
			server.runCommand("scoreboard players reset * navigation");
			score(server, "Cidade: Ilha Kraken", 4); score(server, "Siga o caminho!", 3);
			if (scenario == 0) {
				server.runCommand("fill 6 48 -2 11 52 2 stone_bricks");
				for (int x = 12; x <= 16; x++) server.runCommand("fill " + x + " " + (63 - x) + " -2 " + x + " " + (63 - x) + " 2 stone_brick_stairs[facing=west]");
				server.runCommand("tp @p 10.5 53 0.5 -90 0");
			} else server.runCommand("tp @p 10.5 48 -5.5 -60 0");
			world.getClientWorld().waitForChunksRender(); context.waitTicks(4);
			server.runCommand("gamemode survival @p");
			context.runOnClient(client -> { client.player.getInventory().setSelectedSlot(0); AvisaAreia.autoSaque().start(); });
			int backward = 0, jumps = 0, forward = 0, elapsed = 0; double maxYawError = 0, maxPitch = 0;
			while (elapsed++ < 140 && context.computeOnClient(client -> AvisaAreia.autoSaque().isActive() && client.player.getX() < 22)) {
				context.waitTick();
				boolean[] keys = context.computeOnClient(client -> new boolean[] {client.options.keyDown.isDown(), client.options.keyJump.isDown(), client.options.keyUp.isDown()});
				if (keys[0]) backward++; if (keys[1]) jumps++; if (keys[2]) forward++;
				final int which = scenario;
				maxYawError = Math.max(maxYawError, context.computeOnClient(client -> (double) Math.abs(net.minecraft.util.Mth.wrapDegrees(client.player.getYRot() - (which == 0 ? -90 : -60)))));
				maxPitch = Math.max(maxPitch, context.computeOnClient(client -> (double) Math.abs(client.player.getXRot())));
			}
			check(context.computeOnClient(client -> AvisaAreia.autoSaque().isActive() && client.player.getX() >= 22 && client.player.getY() >= 48), "avanço contínuo no percurso " + scenario);
			check(backward == 0 && jumps == 0 && forward > elapsed * .75 && maxYawError < 35 && maxPitch < 15,
				"percurso suave " + scenario + ": ticks=" + elapsed + " frente=" + forward + " ré=" + backward + " saltos=" + jumps + " desvioYaw=" + maxYawError + " pitch=" + maxPitch);
			context.takeScreenshot("saque-caminhada-" + scenario);
			context.runOnClient(client -> AvisaAreia.autoSaque().stop("fim do percurso"));
		}
	}
	private static void score(TestServerContext server, String name, Integer value) {
		server.runOnServer(s -> { var board = s.getScoreboard(); var holder = ScoreHolder.forNameOnly(name); var objective = board.getObjective("navigation");
			if (value == null) board.resetSinglePlayerScore(holder, objective); else board.getOrCreatePlayerScore(holder, objective).set(value); });
	}
	private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); AvisaAreia.LOGGER.info("[gametest rota] ok: {}", message); }
}
