package avisaareia;

import java.nio.file.Files;
import java.util.Properties;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Selecao por RPC e menu, troca de mapa, inimigo diferente e rota entre teias. */
public final class IslandClientTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		if (!Boolean.getBoolean("avisaareia.islandTest")) return;
		var scenario = new RaidLoopClientTest.Scenario(); scenario.expected = RaidDifficulty.EASY; scenario.expectedIsland = RaidIsland.PANTANAL;
		CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
			dispatcher.register(Commands.literal("saque").executes(command -> { if (scenario.enabled) { scenario.commands++; scenario.menu(command.getSource().getPlayerOrException(), 0); } return 1; }));
			dispatcher.register(Commands.literal("spawn").executes(command -> { if (scenario.enabled) { scenario.spawned++; var p = command.getSource().getPlayerOrException(); p.teleportTo(2.5, 65, .5); scenario.lines(p, "RANKUP"); } return 1; }));
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> { if (scenario.enabled && scenario.pending != null && --scenario.delay <= 0) { var action = scenario.pending; scenario.pending = null; action.run(); } });
		var properties = new Properties(); properties.setProperty("online-mode", "false");
		try (var server = context.worldBuilder().createServer(properties); var connection = server.connect()) {
			server.runCommand("gamerule minecraft:spawn_mobs false"); server.runCommand("difficulty easy");
			server.runCommand("forceload add -16 -16 32 16"); context.waitTicks(20);
			server.runCommand("fill -4 64 -8 26 64 8 bedrock"); server.runCommand("fill -4 65 -8 26 69 8 air");
			server.runCommand("scoreboard objectives add loop dummy SAQUE"); server.runCommand("scoreboard objectives setdisplay sidebar loop");
			server.runCommand("tp @p 2.5 65 0.5 -90 0"); server.runCommand("give @p netherite_sword[enchantments={\"minecraft:sharpness\":5},unbreakable={}]");
			server.runOnServer(s -> scenario.lines(s.getPlayerList().getPlayers().getFirst(), "RANKUP"));
			context.waitTicks(10);
			context.runOnClient(client -> { AvisaAreia.discord().start(true); try { AvisaAreia.raidOptions().select(RaidDifficulty.EASY); } catch (Exception error) { throw new RuntimeException(error); } client.options.pauseOnLostFocus = false; });
			context.waitFor(client -> Files.isDirectory(AvisaAreia.discord().directory().resolve("commands")), 100);
			select(context, "Pantanal");
			check(context.computeOnClient(client -> AvisaAreia.raidOptions().island().equals(RaidIsland.PANTANAL) && !AvisaAreia.raidLoop().isActive()), "Discord salvou Pantanal sem iniciar uma partida");
			context.runOnClient(client -> AvisaAreia.raidLoop().start());
			context.waitFor(client -> AvisaAreia.autoSaque().isActive() || !AvisaAreia.raidLoop().isActive(), 500);
			check(scenario.joins == 1 && scenario.selectedIsland.equals(RaidIsland.PANTANAL) && context.computeOnClient(client -> AvisaAreia.autoSaque().isActive()), "menu escolheu Pantanal e iniciou na dificuldade configurada");
			context.waitFor(client -> client.level.getEntitiesOfClass(LivingEntity.class, new AABB(8, 63, -4, 20, 69, 4), AutoSaque::enemy).stream().noneMatch(e -> e.isAlive()), 200);
			check(context.computeOnClient(client -> !AvisaAreia.attention().isPaused()), "reconheceu e combateu esqueleto na ilha Pantanal sem pausa falsa");
			context.runOnClient(client -> AvisaAreia.raidLoop().stop("interrompido pelo teste"));
			server.runCommand("fill 4 65 -1 5 66 1 cobweb"); server.runCommand("tp @p 2.5 65 0.5 -90 0"); context.waitTicks(5);
			context.runOnClient(client -> {
				check(RaidNavigation.surface(client, 4, 0, 65) == null, "planejador rejeitou piso ocupado por teia");
				check(!RaidNavigation.traversable(client, new Vec3(2.5, 65, .5), new Vec3(8.5, 65, .5)), "atalho direto nao atravessa a teia");
				check(RaidNavigation.traversable(client, new Vec3(4.5, 65, .5), new Vec3(3.5, 65, .5)), "jogador ja preso pode sair da teia");
			});
			server.runOnServer(s -> { for (var e : s.overworld().getEntitiesOfClass(LivingEntity.class, new AABB(-4, 63, -8, 26, 70, 8), AutoSaque::enemy)) e.discard(); });
			server.runCommand("summon skeleton 13.5 65 0.5 {NoAI:1b,Health:2f,PersistenceRequired:1b,Silent:1b}"); server.runCommand("time set midnight");
			server.runOnServer(s -> scenario.lines(s.getPlayerList().getPlayers().getFirst(), "Cidade: Ilha Pantanal", "Mobs restantes: 1")); context.waitTicks(5);
			context.runOnClient(client -> AvisaAreia.autoSaque().start()); boolean touched = false; boolean cleared = false;
			for (int tick = 0; tick < 400; tick++) {
				context.waitTick(); touched |= context.computeOnClient(client -> client.level.getBlockState(client.player.blockPosition()).is(Blocks.COBWEB));
				cleared = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(LivingEntity.class, new AABB(8, 63, -4, 20, 69, 4), AutoSaque::enemy).stream().noneMatch(e -> e.isAlive()));
				if (cleared || !context.computeOnClient(client -> AvisaAreia.autoSaque().isActive())) break;
			}
			check(cleared && !touched, "caminhou ao redor da barreira de teias e alcancou o inimigo");
			select(context, "Kraken"); scenario.expectedIsland = RaidIsland.KRAKEN;
			context.runOnClient(client -> AvisaAreia.raidLoop().start());
			context.waitFor(client -> scenario.joins >= 2 || !AvisaAreia.raidLoop().isActive(), 500);
			check(scenario.spawned >= 1 && scenario.joins == 2 && scenario.selectedIsland.equals(RaidIsland.KRAKEN), "troca de Pantanal para Kraken saiu da ilha antiga e selecionou a nova");
			select(context, "Pantanal"); int before = scenario.joins;
			server.runOnServer(s -> scenario.menu(s.getPlayerList().getPlayers().getFirst(), 2)); context.waitTicks(5);
			context.runOnClient(client -> AvisaAreia.raidLoop().start()); context.waitFor(client -> !AvisaAreia.raidLoop().isActive(), 100);
			check(scenario.joins == before, "menu da ilha errada foi recusado antes de iniciar");
			context.runOnClient(client -> { client.player.closeContainer(); client.setScreen(null); });
		} finally {
			scenario.enabled = false;
			context.runOnClient(client -> { AvisaAreia.raidLoop().stop("interrompido pelo teste"); AvisaAreia.autoSaque().stop("interrompido pelo teste"); AvisaAreia.setRaidIsland("Kraken"); try { AvisaAreia.raidOptions().select(RaidDifficulty.HARD); } catch (Exception error) { throw new RuntimeException(error); } });
		}
	}
	private static void select(ClientGameTestContext context, String value) {
		String id = java.util.UUID.randomUUID().toString(); long now = System.currentTimeMillis();
		context.runOnClient(client -> { try { Files.writeString(AvisaAreia.discord().directory().resolve("commands").resolve(id + ".json"), new com.google.gson.Gson().toJson(new DiscordProtocol.Request(id, AvisaAreia.discord().bootId(), "ilha", now, now + 10000, value))); } catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); } });
		check(RaidLoopClientTest.remoteReply(context, id).get("ok").getAsBoolean(), "RPC confirmou ilha " + value);
	}
	private static void check(boolean value, String description) { if (!value) throw new AssertionError(description); AvisaAreia.LOGGER.info("[gametest ilhas] ok: {}", description); }
}
