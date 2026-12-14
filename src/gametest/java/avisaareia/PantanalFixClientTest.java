package avisaareia;

import java.util.Properties;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.phys.AABB;

/** Entrada com 11 blocos de desnivel, hitbox invisivel e deposito sem titulo. */
public final class PantanalFixClientTest implements FabricClientGameTest {
	private boolean enabled = true, mobSpawned, rewardSpawned;
	private int prepared, collected;
	@Override public void runTest(ClientGameTestContext context) {
		if (!Boolean.getBoolean("avisaareia.pantanalFixTest")) return;
		var scenario = new RaidLoopClientTest.Scenario(); scenario.expected = RaidDifficulty.EASY; scenario.expectedIsland = RaidIsland.PANTANAL;
		CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
			dispatcher.register(Commands.literal("saque").executes(command -> { if (enabled) { scenario.commands++; scenario.menu(command.getSource().getPlayerOrException(), 0); } return 1; }));
			dispatcher.register(Commands.literal("spawn").executes(command -> { if (enabled) { scenario.spawned++; var p = command.getSource().getPlayerOrException(); p.teleportTo(2.5, 48, .5); scenario.lines(p, "RANKUP"); } return 1; }));
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (!enabled || server.getPlayerList().getPlayers().isEmpty()) return;
			if (scenario.pending != null && --scenario.delay <= 0) { var action = scenario.pending; scenario.pending = null; action.run(); }
			var p = server.getPlayerList().getPlayers().getFirst(); var world = server.overworld();
			if (scenario.joins > prepared) {
				prepared = scenario.joins; mobSpawned = rewardSpawned = false;
				for (var e : world.getEntitiesOfClass(LivingEntity.class, new AABB(-4, 40, -8, 48, 74, 8), e -> e instanceof net.minecraft.world.entity.monster.Enemy)) e.discard();
				p.teleportTo(world, 10.5, 59, .5, java.util.Set.of(), -90, 0, false);
				scenario.lines(p, "Cidade: Ilha Pantanal", "Siga o caminho!", "Onda 1/13");
			}
			if (prepared == 0 || scenario.spawned > 0) return;
			if (!mobSpawned && p.getX() >= 23 && p.getY() <= 48.1) {
				mobSpawned = true; scenario.lines(p, "Cidade: Ilha Pantanal", "Mobs restantes: 1", "Onda 1/13");
				var mob = new net.minecraft.world.entity.monster.zombie.Zombie(EntityType.ZOMBIE, world); mob.setNoAi(true); mob.setPos(27.5, 48, .5); mob.setHealth(2); world.addFreshEntity(mob);
			}
			if (mobSpawned && !rewardSpawned && world.getEntitiesOfClass(LivingEntity.class, new AABB(22, 46, -6, 44, 54, 6), AutoSaque::enemy).stream().noneMatch(e -> e.isAlive())) {
				rewardSpawned = true; scenario.lines(p, "Cidade: Ilha Pantanal", "Mobs restantes: 0", "Colete a recompensa!", "Onda 1/13");
				var slime = new Slime(EntityType.SLIME, world); slime.setNoAi(true); slime.setInvisible(true); slime.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.INVISIBILITY, 6000, 0, false, false)); slime.setInvulnerable(true); slime.setSize(2, true); slime.setPos(32.5, 48, .5); slime.addTag("pantanal_reward"); world.addFreshEntity(slime);
				AvisaAreia.LOGGER.info("[gametest pantanal] bau com hitbox invisivel criado");
				var text = new Display.TextDisplay(EntityType.TEXT_DISPLAY, world); text.setPos(32.5, 50.2, .5); text.setText(Component.literal("Baú de Recompensas")); world.addFreshEntity(text);
			}
		});
		UseEntityCallback.EVENT.register((p, world, hand, entity, hit) -> {
			if (!enabled || world.isClientSide() || !entity.getTags().contains("pantanal_reward")) return InteractionResult.PASS;
			collected++; entity.discard(); ((net.minecraft.server.level.ServerPlayer) p).sendSystemMessage(Component.literal(" Colete em /saque na seção de Recompensas."));
			scenario.lines((net.minecraft.server.level.ServerPlayer) p, "Cidade: Ilha Pantanal", "Siga o caminho!", "Onda 2/13");
			return InteractionResult.SUCCESS;
		});
		var properties = new Properties(); properties.setProperty("online-mode", "false");
		try (var server = context.worldBuilder().createServer(properties); var connection = server.connect()) {
			server.runCommand("gamerule minecraft:spawn_mobs false"); server.runCommand("time set midnight"); server.runCommand("difficulty easy");
			server.runCommand("forceload add -16 -16 48 16"); context.waitTicks(20);
			server.runCommand("fill -4 47 -8 46 47 8 bedrock"); server.runCommand("fill -4 48 -8 46 73 8 air");
			server.runCommand("fill 6 48 -2 11 58 2 stone_bricks");
			for (int x = 12; x <= 21; x++) server.runCommand("fill " + x + " " + (69 - x) + " -2 " + x + " " + (69 - x) + " 2 oak_stairs[facing=west]");
			server.runCommand("scoreboard objectives add loop dummy SAQUE"); server.runCommand("scoreboard objectives setdisplay sidebar loop");
			server.runCommand("give @p netherite_sword[enchantments={\"minecraft:sharpness\":5},unbreakable={}]"); server.runCommand("tp @p 2.5 48 0.5 -90 0");
			server.runOnServer(s -> scenario.lines(s.getPlayerList().getPlayers().getFirst(), "RANKUP")); context.waitTicks(10);
			context.runOnClient(client -> { AvisaAreia.setRaidIsland("Pantanal"); try { AvisaAreia.raidOptions().select(RaidDifficulty.EASY); } catch (Exception e) { throw new RuntimeException(e); } client.options.pauseOnLostFocus = false; AvisaAreia.raidLoop().start(); });
			context.waitFor(client -> prepared > 0 && (client.player.getX() >= 23 || !AvisaAreia.raidLoop().isActive()), 700);
			check(context.computeOnClient(client -> AvisaAreia.raidLoop().isActive() && client.player.getX() >= 23 && client.player.getY() < 49), "desceu 11 blocos por degraus antes de qualquer mob aparecer");
			context.waitFor(client -> collected > 0 || !AvisaAreia.raidLoop().isActive(), 500);
			check(collected == 1, "interagiu com slime invisivel do bau sem trata-lo como monstro");
			context.waitFor(client -> scenario.joins >= 2 || !AvisaAreia.raidLoop().isActive(), 500);
			check(scenario.joins == 2 && scenario.spawned == 1 && context.computeOnClient(client -> AvisaAreia.raidLoop().isActive()), "deposito da recompensa disparou spawn e entrada na proxima rodada");
			check(context.computeOnClient(client -> AvisaAreia.raidRewards().totals().containsKey(RaidRewards.STORED_UNKNOWN)), "registrou recompensa armazenada sem inventar tipo de item");
		} finally { enabled = scenario.enabled = false; context.runOnClient(client -> { AvisaAreia.raidLoop().stop("interrompido pelo teste"); AvisaAreia.autoSaque().stop("interrompido pelo teste"); AvisaAreia.setRaidIsland("Kraken"); try { AvisaAreia.raidOptions().select(RaidDifficulty.HARD); } catch (Exception e) { throw new RuntimeException(e); } }); }
	}
	private static void check(boolean value, String text) { if (!value) throw new AssertionError(text); AvisaAreia.LOGGER.info("[gametest pantanal] ok: {}", text); }
}
