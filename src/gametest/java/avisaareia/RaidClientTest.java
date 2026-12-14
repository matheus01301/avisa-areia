package avisaareia;

import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.lwjgl.glfw.GLFW;

/** Simula a primeira área, baú comum e recompensa baseada em entidade/interação. */
public final class RaidClientTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		if ((Boolean.getBoolean("avisaareia.raidReplay") && !Boolean.getBoolean("avisaareia.includeRaidRegression")) || Boolean.getBoolean("avisaareia.benchmark") || Boolean.getBoolean("avisaareia.loopOnly") || Boolean.getBoolean("avisaareia.navigationOnly")) return;
		context.runOnClient(client -> {
			check(AutoSaque.enemyType(EntityType.ZOMBIE) && AutoSaque.enemyType(EntityType.HUSK)
				&& AutoSaque.enemyType(EntityType.DROWNED) && AutoSaque.enemyType(EntityType.SILVERFISH)
				&& !AutoSaque.enemyType(EntityType.PLAYER) && !AutoSaque.enemyType(EntityType.COW)
				&& !AutoSaque.enemyType(EntityType.ARMOR_STAND), "alvos limitados aos mobs do Saque");
		});
		AtomicInteger clicks = new AtomicInteger();
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (!level.isClientSide() && entity.getTags().contains("saque_test_reward")) {
				clicks.incrementAndGet();
				((ServerPlayer) player).connection.send(new ClientboundSetTitleTextPacket(Component.literal("Recompensa!")));
				entity.discard();
				return InteractionResult.SUCCESS;
			}
			return InteractionResult.PASS;
		});
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("difficulty easy");
			server.runCommand("gamemode creative @p");
			server.runCommand("time set midnight");
			server.runCommand("gamerule minecraft:spawn_mobs false");
			server.runCommand("forceload add -16 -16 48 16");
			context.waitTicks(20);
			server.runCommand("fill -3 63 -8 35 63 8 bedrock");
			server.runCommand("fill 6 64 -8 35 64 8 stone");
			server.runCommand("fill -3 69 -8 35 69 8 bedrock");
			server.runCommand("give @p netherite_sword[enchantments={\"minecraft:sharpness\":5},unbreakable={}]");
			server.runCommand("effect give @p strength infinite 10 true");
			server.runCommand("effect give @p saturation infinite 0 true");
			server.runCommand("effect give @p night_vision infinite 0 true");
			server.runCommand("scoreboard objectives add saque dummy \"SAQUE\"");
			server.runCommand("scoreboard objectives setdisplay sidebar saque");
			if (Integer.getInteger("avisaareia.combatFrom", -1) >= 0) { activeCombats(context, server, world); return; }
			reset(context, server, world, 2.5, 64);
			score(server, "Siga o caminho!", 3);
			context.waitTicks(3);
			context.runOnClient(client -> AvisaAreia.autoSaque().start());
			check(context.computeOnClient(client -> AvisaAreia.autoSaque().isActive()), "combate iniciou o Saque pelo placar");
			context.waitFor(client -> client.player.getX() > 10 || !AvisaAreia.autoSaque().isActive(), 300);
			check(context.computeOnClient(client -> AvisaAreia.autoSaque().isActive() && client.player.getX() > 10 && client.player.getY() > 64.8),
				"percorreu o caminho e subiu o degrau: " + context.computeOnClient(client -> AvisaAreia.autoSaque().status()));
			spawnWave(server);
			context.waitTicks(3);
			context.waitFor(client -> noEnemies(client) || !AvisaAreia.autoSaque().isActive(), 400);
			check(context.computeOnClient(client -> AvisaAreia.autoSaque().isActive() && noEnemies(client)), "derrotou zumbis e silverfish");
			score(server, "Mobs restantes: 0", 2);
			score(server, "Mobs restantes: 3", null);
			server.runCommand("setblock 17 65 0 chest");
			context.waitFor(client -> !AvisaAreia.autoSaque().isActive(), 300);
			check(context.computeOnClient(client -> AvisaAreia.autoSaque().lastStopReason().contains("baú aberto")),
				"abriu baú depois do combate: " + context.computeOnClient(client -> AvisaAreia.autoSaque().status()));
			context.takeScreenshot("saque-1-bau-aberto");
			context.runOnClient(client -> { client.player.closeContainer(); client.setScreen(null); });
			context.waitTicks(3);

			reset(context, server, world, 10.5, 65);
			spawnWave(server);
			context.waitTicks(3);
			context.runOnClient(client -> AvisaAreia.autoSaque().start());
			context.waitFor(client -> noEnemies(client) || !AvisaAreia.autoSaque().isActive(), 400);
			check(context.computeOnClient(client -> AvisaAreia.autoSaque().isActive() && noEnemies(client)), "segundo combate concluído");
			score(server, "Mobs restantes: 3", null);
			score(server, "Siga o caminho!", 3);
			server.runOnServer(s -> {
				var level = s.overworld();
				var label = new Display.TextDisplay(EntityType.TEXT_DISPLAY, level);
				label.setPos(16.5, 67, .5);
				label.setText(Component.literal("Colete a recompensa!"));
				level.addFreshEntity(label);
			});
			server.runCommand("summon interaction 16.5 65 0.5 {width:1.0f,height:1.0f,Tags:[\"saque_test_reward\"]}");
			context.waitFor(client -> !AvisaAreia.autoSaque().isActive(), 300);
			check(context.computeOnClient(client -> AvisaAreia.autoSaque().lastStopReason().contains("recompensa confirmada")),
				"clicou na recompensa de entidade e confirmou o título: " + context.computeOnClient(client -> AvisaAreia.autoSaque().status()));
			check(clicks.get() == 1, "uma interação de recompensa foi recebida");

			reset(context, server, world, 2.5, 64);
			score(server, "Siga o caminho!", 3);
			context.waitTicks(3);
			context.runOnClient(client -> AvisaAreia.autoSaque().start());
			context.getInput().holdKey(options -> options.keyLeft);
			context.waitTicks(2);
			check(context.computeOnClient(client -> !AvisaAreia.autoSaque().isActive()), "controle manual interrompeu");
			context.getInput().releaseKey(options -> options.keyLeft);
			context.waitTicks(3);
			context.runOnClient(client -> AvisaAreia.autoSaque().start());
			server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().setHealth(18));
			context.waitTicks(5);
			check(context.computeOnClient(client -> AvisaAreia.autoSaque().isActive()), "dano normal não interrompe o combate");
			server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().setHealth(5));
			context.waitTicks(5);
			check(context.computeOnClient(client -> AvisaAreia.autoSaque().isActive()), "vida baixa mantém o controle para retirar o jogador");
			context.getInput().pressKey(GLFW.GLFW_KEY_H);
			check(context.computeOnClient(client -> !AvisaAreia.autoSaque().isActive()), "H interrompe também com vida baixa");
			assertReleased(context);

			reset(context, server, world, 2.5, 64);
			score(server, "Siga o caminho!", 3);
			server.runCommand("fill 6 63 -8 8 64 8 air");
			context.waitTicks(3);
			context.runOnClient(client -> AvisaAreia.autoSaque().start());
			context.waitTicks(100);
			check(context.computeOnClient(client -> client.player.isAlive() && client.player.getX() < 5.8 && client.player.getY() > 63.8), "não atravessou uma vala");
			context.runOnClient(client -> AvisaAreia.autoSaque().stop("fim do teste"));
			assertReleased(context);
			knownRewardScenarios(context, server, world, clicks);
			stragglerScenarios(context, server, world);
			activeCombats(context, server, world);
		}
	}

	private static void stragglerScenarios(ClientGameTestContext context, TestServerContext server, TestSingleplayerContext world) {
		server.runCommand("forceload add -32 -32 80 32");
		for (int scenario = 0; scenario < 4; scenario++) {
			reset(context, server, world, 10.5, 65);
			server.runCommand("fill -18 64 -24 70 64 24 bedrock");
			server.runCommand("fill -18 65 -24 70 68 24 air");
			score(server, "Onda: 1", 3);
			score(server, "Mobs restantes: 2", 2);
			server.runCommand("summon zombie 13.5 65 0.5 {NoAI:1b,Health:2.0f,Silent:1b,PersistenceRequired:1b}");
			context.waitTicks(4);
			int before = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getStats().getValue(net.minecraft.stats.Stats.CUSTOM, net.minecraft.stats.Stats.MOB_KILLS));
			context.runOnClient(client -> AvisaAreia.autoSaque().start());
			context.waitFor(client -> client.level.getEntitiesOfClass(LivingEntity.class, client.player.getBoundingBox().inflate(6), e -> AutoSaque.enemy(e) && e.isAlive()).isEmpty(), 160);
			score(server, "Mobs restantes: 2", null);
			score(server, "Mobs restantes: 1", 2);
			// Um marcador não deve sobrepor o contador positivo.
			server.runOnServer(s -> {
				var display = new Display.TextDisplay(EntityType.TEXT_DISPLAY, s.overworld());
				display.setPos(18, 67, 0); display.setText(Component.literal("Colete a recompensa!")); s.overworld().addFreshEntity(display);
			});
			if (scenario == 0) {
				server.runCommand("fill 25 65 -10 26 68 10 stone_bricks");
				server.runCommand("summon silverfish 54.5 65 0.5 {NoAI:1b,Health:2.0f,Silent:1b,PersistenceRequired:1b}");
			} else if (scenario == 1) {
				server.runCommand("fill 16 65 -8 17 68 8 stone_bricks");
				server.runCommand("summon zombie 19.5 65 0.5 {NoAI:1b,Health:2.0f,Silent:1b,PersistenceRequired:1b}");
			} else if (scenario == 2) {
				context.waitTicks(15);
				check(context.computeOnClient(client -> AvisaAreia.autoSaque().isActive() && client.screen == null), "contador um impediu coleta prematura mesmo com marcador");
				context.waitFor(client -> RaidNavigation.horizontal(client.player.position(), new net.minecraft.world.phys.Vec3(10.5, 65, .5)) > 5 || !AvisaAreia.autoSaque().isActive(), 200);
				check(context.computeOnClient(client -> AvisaAreia.autoSaque().isActive() && client.screen == null), "patrulhou sem mob carregado e sem abrir o baú");
				var position = context.computeOnClient(client -> client.player.position());
				server.runCommand("summon silverfish " + (position.x + 6) + " 65 " + position.z + " {NoAI:1b,Health:2.0f,Silent:1b,PersistenceRequired:1b}");
			} else {
				server.runCommand("summon silverfish 47.5 65 0.5 {NoAI:1b,Health:2.0f,Silent:1b,PersistenceRequired:1b,Tags:[\"search_memory\"]}");
				context.waitFor(client -> !client.level.getEntitiesOfClass(LivingEntity.class,
					new AABB(40, 64, -2, 50, 68, 3), e -> e.getType() == EntityType.SILVERFISH).isEmpty(), 40);
				context.waitTicks(3);
				context.runOnClient(client -> {
					var hidden = client.level.getEntitiesOfClass(LivingEntity.class, new AABB(40, 64, -2, 50, 68, 3), e -> e.getType() == EntityType.SILVERFISH).getFirst();
					client.level.removeEntity(hidden.getId(), Entity.RemovalReason.UNLOADED_TO_CHUNK);
				});
				context.waitFor(client -> client.player.getX() > 28 || !AvisaAreia.autoSaque().isActive(), 240);
				check(context.computeOnClient(client -> AvisaAreia.autoSaque().isActive() && client.player.getX() > 28 && client.screen == null), "seguiu a última posição conhecida após descarregar a entidade");
				server.runCommand("kill @e[tag=search_memory]");
				server.runCommand("summon silverfish 47.5 65 0.5 {NoAI:1b,Health:2.0f,Silent:1b,PersistenceRequired:1b}");
			}
			context.waitTicks(4);
			context.waitFor(client -> client.level.getEntitiesOfClass(LivingEntity.class,
				new AABB(-20, 60, -26, 72, 72, 26), e -> AutoSaque.enemy(e) && e.isAlive()).isEmpty() || !AvisaAreia.autoSaque().isActive(), 800);
			int credited = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getStats().getValue(net.minecraft.stats.Stats.CUSTOM, net.minecraft.stats.Stats.MOB_KILLS)) - before;
			check(context.computeOnClient(client -> AvisaAreia.autoSaque().isActive() && client.screen == null) && credited == 2,
				"encontrou e derrotou o último mob: cenário=" + scenario + " abates=" + credited + " estado=" + context.computeOnClient(client -> AvisaAreia.autoSaque().status()));
			score(server, "Mobs restantes: 1", null);
			score(server, "Mobs restantes: 0", 2);
			server.runCommand("kill @e[type=text_display]");
			server.runCommand("setblock 10 65 4 chest");
			context.waitFor(client -> !AvisaAreia.autoSaque().isActive(), 500);
			check(context.computeOnClient(client -> AvisaAreia.autoSaque().lastStopReason().contains("baú aberto")), "só abriu a recompensa depois do contador zero, cenário=" + scenario);
			context.takeScreenshot("saque-ultimo-mob-" + scenario);
			context.runOnClient(client -> { client.player.closeContainer(); client.setScreen(null); });
			context.waitTicks(3);
		}
	}

	private static void knownRewardScenarios(ClientGameTestContext context, TestServerContext server, TestSingleplayerContext world, AtomicInteger clicks) {
		for (int scenario = 0; scenario < 2; scenario++) {
			context.runOnClient(client -> AvisaAreia.autoSaque().stop("preparação do baú Kraken"));
			server.runCommand("gamemode creative @p");
			server.runCommand("kill @e[type=!player]");
			server.runCommand("fill -10 47 -20 38 47 15 stone");
			server.runCommand("fill -10 48 -20 38 51 15 air");
			server.runCommand("fill 12 48 -6 13 50 -1 stone_bricks");
			server.runCommand("scoreboard players reset * saque");
			score(server, "Cidade: Ilha Kraken", 5);
			score(server, "Derrote os mobs!", 4);
			score(server, "Mobs restantes: 1", 3);
			server.runCommand("tp @p 2.5 48 -2.5 -90 0");
			server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().setHealth(20));
			world.getClientWorld().waitForChunksRender();
			context.waitTicks(4);
			server.runCommand("gamemode survival @p");
			if (scenario == 0) server.runCommand("setblock 32 48 -3 chest");
			server.runCommand("summon zombie 5.5 48 -2.5 {NoAI:1b,Health:2.0f,Silent:1b,PersistenceRequired:1b}");
			context.waitTicks(3);
			context.runOnClient(client -> AvisaAreia.autoSaque().start());
			context.waitFor(client -> client.level.getEntitiesOfClass(LivingEntity.class, client.player.getBoundingBox().inflate(60), e -> AutoSaque.enemy(e) && e.isAlive()).isEmpty()
				|| !AvisaAreia.autoSaque().isActive(), 160);
			check(context.computeOnClient(client -> AvisaAreia.autoSaque().isActive()), "combate Kraken concluído para testar o baú");
			// Reproduz a transição real: some o contador e não há Siga o caminho.
			score(server, "Derrote os mobs!", null);
			score(server, "Mobs restantes: 1", null);
			int previousClicks = clicks.get();
			if (scenario == 1) {
				context.waitFor(client -> client.player.getX() > 20 || !AvisaAreia.autoSaque().isActive(), 400);
				check(context.computeOnClient(client -> AvisaAreia.autoSaque().isActive() && client.player.getX() > 20), "aproximou do destino mesmo sem marcador ou entidade carregada");
				server.runCommand("summon interaction 32.5 48 -2.5 {width:1.0f,height:1.0f,Tags:[\"saque_test_reward\"]}");
			}
			context.waitFor(client -> !AvisaAreia.autoSaque().isActive(), 500);
			String reason = context.computeOnClient(client -> AvisaAreia.autoSaque().lastStopReason());
			check(reason.contains(scenario == 0 ? "baú aberto" : "recompensa confirmada"),
				"alcançou 32 48 -3 contornando parede e abriu recompensa, cenário=" + scenario + " motivo=" + reason);
			if (scenario == 1) check(clicks.get() == previousClicks + 1, "confirmou uma interação no baú fixo");
			context.takeScreenshot("saque-kraken-bau-" + scenario);
			context.runOnClient(client -> { client.player.closeContainer(); client.setScreen(null); });
			context.waitTicks(3);
		}
	}

	private record Sample(boolean active, boolean alive, float hp, int enemies, net.minecraft.world.phys.Vec3 position, boolean back, boolean side) {}

	private static void activeCombats(ClientGameTestContext context, TestServerContext server, TestSingleplayerContext world) {
		server.runCommand("forceload add -32 -32 48 32");
		server.runCommand("effect clear @p strength");
		server.runCommand("attribute @p minecraft:attack_speed base set 100");
		// Sem cura durante as rodadas: dano recebido permanece visível na medição.
		server.runCommand("gamerule minecraft:natural_health_regeneration false");
		server.runCommand("gamerule minecraft:mob_griefing false");
		for (int round = Math.max(0, Integer.getInteger("avisaareia.combatFrom", 0)); round < Integer.getInteger("avisaareia.combatUntil", 5); round++) {
			reset(context, server, world, 10.5, 65);
			server.runCommand("fill -18 63 -18 35 63 18 bedrock");
			server.runCommand("fill -18 64 -18 35 64 18 bedrock");
			server.runCommand("fill -18 65 -18 35 68 18 air");
			// Parede atrás do jogador, pilares e caixas baixas como na praça observada.
			server.runCommand("fill 6 65 -2 7 67 2 stone_bricks");
			server.runCommand("fill 12 65 5 13 67 6 stone_bricks");
			server.runCommand("fill 12 65 -6 13 67 -5 stone_bricks");
			server.runCommand("fill 12 65 0 13 65 1 oak_slab");
			if (round == 1) server.runCommand("fill 1 65 -8 2 67 1 stone_bricks");
			if (round == 2) server.runCommand("fill -2 65 1 5 67 2 stone_bricks");
			if (round >= 3) {
				server.runCommand("fill 6 65 -2 7 67 2 air");
				server.runCommand("fill 1 65 -3 1 68 3 stone_bricks");
				server.runCommand("fill 2 65 -3 9 68 -3 stone_bricks");
				server.runCommand("fill 2 65 3 9 68 3 stone_bricks");
				if (round == 4) {
					// A saída inferior está fechada: deve contornar pelo lado oposto.
					server.runCommand("fill 10 65 3 17 68 3 stone_bricks");
					server.runCommand("fill 12 65 -6 13 67 -5 air");
				}
			}
			score(server, "Siga o caminho!", null);
			score(server, "Onda: 1", 3);
			score(server, "Mobs restantes: 28", 2);
			for (int i = 0; i < 28; i++) {
				String type = i < 20 ? "zombie" : "silverfish";
				double x = (round >= 3 ? 14 : 16.5) + (i % 4) * 1.2, z = -4 + (i / 4) * 1.25;
				if (round == 4 && z >= 3) z = 4.5; // nasce fora da parede que fecha a saída.
				server.runCommand("summon " + type + " " + x + " 65 " + z + " {Silent:1b,PersistenceRequired:1b}");
			}
			context.waitFor(client -> client.level.getEntitiesOfClass(LivingEntity.class,
				new AABB(-20, 60, -20, 40, 72, 20), e -> AutoSaque.enemy(e) && e.isAlive()).size() == 28, 30);
			check(context.computeOnClient(client -> client.level.getEntitiesOfClass(LivingEntity.class,
				new AABB(-20, 60, -20, 40, 72, 20), e -> AutoSaque.enemy(e) && e.isAlive()).size() == 28), "28 mobs vivos antes da rodada " + round);
			if (round >= 3) {
				context.waitTicks(2);
				check(context.computeOnClient(client -> {
					RaidSpace space = new RaidSpace(); long started = System.nanoTime(); space.update(client);
					int inside = space.distanceToOpen(new net.minecraft.world.phys.Vec3(5.5, 65, .5));
					int outside = space.distanceToOpen(new net.minecraft.world.phys.Vec3(10.5, 65, -6.5));
					AvisaAreia.LOGGER.info("[gametest saída] dentro={} fora={} calculoMs={}", inside, outside, (System.nanoTime() - started) / 1e6);
					return inside >= outside + 3;
				}), "paredes separam o fundo do beco do espaço aberto");
			}
			int killsBefore = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getStats().getValue(net.minecraft.stats.Stats.CUSTOM, net.minecraft.stats.Stats.MOB_KILLS));
			context.runOnClient(client -> AvisaAreia.autoSaque().start());
			float minHealth = 20;
			int backTicks = 0, sideTicks = 0, stalledTicks = 0, maxStalled = 0, elapsed = 0, pocketTicks = 0;
			var last = context.computeOnClient(client -> client.player.position());
			int left = 28;
			for (; elapsed < 1800; elapsed += 2) {
				context.waitTicks(2);
				Sample sample = context.computeOnClient(client -> new Sample(AvisaAreia.autoSaque().isActive(), client.player.isAlive(), client.player.getHealth(),
					client.level.getEntitiesOfClass(LivingEntity.class, client.player.getBoundingBox().inflate(60), e -> AutoSaque.enemy(e) && e.isAlive()).size(),
					client.player.position(), client.options.keyDown.isDown(), client.options.keyLeft.isDown() || client.options.keyRight.isDown()));
				minHealth = Math.min(minHealth, sample.hp());
				left = sample.enemies();
				if (round >= 3 && left >= 3 && sample.position().x > 2 && sample.position().x < 7.5 && Math.abs(sample.position().z) < 2.7) pocketTicks += 2;
				if (sample.back()) backTicks += 2;
				if (sample.side()) sideTicks += 2;
				if (RaidNavigation.horizontal(last, sample.position()) < .015) stalledTicks += 2; else stalledTicks = 0;
				maxStalled = Math.max(maxStalled, stalledTicks);
				last = sample.position();
				if (!sample.alive() || !sample.active() || left == 0) break;
			}
			AvisaAreia.LOGGER.info("[gametest saque ativo] rodada={} mortos={} ticks={} vidaMin={} recuoTicks={} lateralTicks={} paradoMax={}",
				round, 28 - left, elapsed, minHealth, backTicks, sideTicks, maxStalled);
			context.takeScreenshot("saque-ativo-" + round);
			check(context.computeOnClient(client -> AvisaAreia.autoSaque().isActive() && client.player.isAlive()) && left == 0,
				"onda com 28 mobs ativos concluída: rodada=" + round + " restantes=" + left + " " + context.computeOnClient(client -> AvisaAreia.autoSaque().status()));
			int credited = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getStats().getValue(net.minecraft.stats.Stats.CUSTOM, net.minecraft.stats.Stats.MOB_KILLS)) - killsBefore;
			AvisaAreia.LOGGER.info("[gametest saque abates] rodada={} creditados={}", round, credited);
			check(credited == 28, "28 abates creditados ao jogador no servidor integrado");
			check(minHealth >= 10, "preservou pelo menos metade da vida na rodada " + round);
			check(backTicks > 30 && sideTicks > 30, "recuou e contornou obstáculos na rodada " + round);
			if (round >= 3) check(pocketTicks == 0, "evitou o fundo do beco durante a onda de 28 mobs; rodada=" + round + " ticks no beco=" + pocketTicks);
		}
		reset(context, server, world, 10.5, 65);
		server.runCommand("fill -18 65 -18 35 68 18 air");
		server.runCommand("fill 6 65 -2 7 67 2 stone_bricks");
		score(server, "Onda: 1", 3);
		score(server, "Mobs restantes: 6", 2);
		for (int i = 0; i < 6; i++) server.runCommand("summon zombie " + (15.5 + i % 2) + " 65 " + (-2 + i / 2 * 2) + " {Silent:1b,PersistenceRequired:1b}");
		server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().setHealth(5));
		context.waitTicks(4);
		context.runOnClient(client -> AvisaAreia.autoSaque().start());
		int retreatTicks = 0;
		float lowest = 5;
		for (int i = 0; i < 160; i += 2) {
			context.waitTicks(2);
			lowest = Math.min(lowest, context.computeOnClient(client -> client.player.getHealth()));
			if (context.computeOnClient(client -> client.options.keyDown.isDown())) retreatTicks += 2;
			if (!context.computeOnClient(client -> AvisaAreia.autoSaque().isActive() && client.player.isAlive())) break;
		}
		AvisaAreia.LOGGER.info("[gametest saque fuga] vidaInicial=5 vidaMin={} recuoTicks={}", lowest, retreatTicks);
		check(context.computeOnClient(client -> AvisaAreia.autoSaque().isActive() && client.player.isAlive()) && retreatTicks > 20,
			"vida crítica manteve a fuga com seis zumbis ativos e uma parede atrás");
		context.runOnClient(client -> AvisaAreia.autoSaque().stop("fim do combate ativo"));
		assertReleased(context);
	}

	private static void score(TestServerContext server, String name, Integer value) {
		server.runOnServer(s -> {
			var board = s.getScoreboard();
			var holder = net.minecraft.world.scores.ScoreHolder.forNameOnly(name);
			var objective = board.getObjective("saque");
			if (value == null) board.resetSinglePlayerScore(holder, objective);
			else board.getOrCreatePlayerScore(holder, objective).set(value);
		});
	}

	private static void spawnWave(TestServerContext server) {
		score(server, "Siga o caminho!", null);
		score(server, "Onda: 1", 3);
		score(server, "Mobs restantes: 3", 2);
		server.runCommand("summon zombie 12.5 65 0.5 {NoAI:1b,Silent:1b,Health:2.0f,PersistenceRequired:1b}");
		server.runCommand("summon silverfish 14.5 65 1.5 {NoAI:1b,Silent:1b,Health:2.0f,PersistenceRequired:1b}");
		server.runCommand("summon zombie 15.5 65 -1.5 {NoAI:1b,Silent:1b,Health:2.0f,PersistenceRequired:1b}");
	}

	private static boolean noEnemies(net.minecraft.client.Minecraft client) {
		return client.level.getEntitiesOfClass(LivingEntity.class, new AABB(-3, 60, -8, 35, 72, 8), e -> AutoSaque.enemy(e) && e.isAlive()).isEmpty();
	}

	private static void reset(ClientGameTestContext context, TestServerContext server, TestSingleplayerContext world, double x, int y) {
		context.runOnClient(client -> AvisaAreia.autoSaque().stop("preparação do teste"));
		server.runCommand("gamemode creative @p");
		server.runCommand("kill @e[type=!player]");
		server.runCommand("fill -3 64 -8 5 68 8 air");
		server.runCommand("fill 6 65 -8 35 68 8 air");
		server.runCommand("scoreboard players reset * saque");
		server.runCommand("tp @p " + x + " " + y + " 0.5 -90 0");
		server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().setHealth(20));
		world.getClientWorld().waitForChunksRender();
		context.waitTicks(5);
		server.runCommand("gamemode survival @p");
		context.waitTicks(3);
		context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
	}

	private static void assertReleased(ClientGameTestContext context) {
		check(context.computeOnClient(client -> !client.options.keyUp.isDown() && !client.options.keyDown.isDown()
			&& !client.options.keyLeft.isDown() && !client.options.keyRight.isDown() && !client.options.keyJump.isDown()), "liberou os controles");
	}
	private static void check(boolean condition, String description) {
		if (!condition) throw new AssertionError(description);
		AvisaAreia.LOGGER.info("[gametest saque] ok: {}", description);
	}
}
