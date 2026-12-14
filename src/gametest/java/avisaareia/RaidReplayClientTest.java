package avisaareia;

import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.scores.ScoreHolder;

/** Réplicas das aglomerações em mercados, árvores e passagens laterais observadas. */
public final class RaidReplayClientTest implements FabricClientGameTest {
	private static final AABB AREA = new AABB(-16, 46, -32, 58, 56, 28);
	private static final class State {
		boolean enabled, shifted; int souls, killed, uses;
		int cooldown, denied;
		int wave, elapsed;
	}
	private record Result(int scenario, int layout, int repetition, boolean survived, int kills, int left, int ticks, float minHealth, int abilityUses, int maxStalledTicks, String waveEffect, int cooldownDenials) {}
	private record Sample(boolean alive, boolean active, float health, int left, net.minecraft.world.phys.Vec3 position) {}
	@Override public void runTest(ClientGameTestContext context) {
		if (Boolean.getBoolean("avisaareia.pantanalCombatTest")) return;
		if (Boolean.getBoolean("avisaareia.notificationTest") || Boolean.getBoolean("avisaareia.rejoinTest") || Boolean.getBoolean("avisaareia.attentionTest") || Boolean.getBoolean("avisaareia.islandTest") || Boolean.getBoolean("avisaareia.pantanalFixTest") || Boolean.getBoolean("avisaareia.entryReplay")) return;
		if (!Boolean.getBoolean("avisaareia.raidReplay")) return;
		State state = new State();
		boolean waveReplay = Boolean.getBoolean("avisaareia.waveReplay");
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (!state.enabled || server.getPlayerList().getPlayers().isEmpty()) return;
			var player = server.getPlayerList().getPlayers().getFirst();
			if (waveReplay && state.wave == 2 && ++state.elapsed % 100 == 0)
				player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 120, Math.min(2, state.elapsed / 200), false, false));
			int alive = server.overworld().getEntitiesOfClass(LivingEntity.class, AREA, e -> AutoSaque.enemy(e) && e.isAlive()).size();
			int killed = 48 - alive;
			if (state.cooldown > 0) state.cooldown--;
			if (killed > state.killed) { state.souls = Math.min(5, state.souls + killed - state.killed); state.killed = killed; }
			if (player.isShiftKeyDown() && !state.shifted && state.souls == 5) {
				if (state.cooldown > 0) {
					state.denied++; player.sendSystemMessage(Component.literal("Aguarde '" + (int) Math.ceil(state.cooldown / 20.0) + "s' para utilizar a habilidade novamente."));
				} else {
					state.souls = 0; state.uses++; state.cooldown = 60;
					// Modelo de teste: +3 de dano por três segundos; não é o plugin real.
					player.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 60, 0, false, false));
				}
			}
			state.shifted = player.isShiftKeyDown();
			var board = server.getScoreboard(); var objective = board.getObjective("replay");
			for (var holder : List.copyOf(board.getTrackedPlayers())) if (holder.getScoreboardName().startsWith("Almas:")) board.resetSinglePlayerScore(holder, objective);
			board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("Almas: ☠" + state.souls + "/5"), objective).set(1);
		});
		List<Result> results = new ArrayList<>();
		List<com.google.gson.JsonObject> incidents = new ArrayList<>();
		if (System.getProperty("avisaareia.incidentDir") != null) {
			try (var files = Files.list(Path.of(System.getProperty("avisaareia.incidentDir")))) {
				for (Path file : files.filter(path -> path.toString().endsWith(".json")).sorted().toList()) incidents.add(com.google.gson.JsonParser.parseString(Files.readString(file)).getAsJsonObject());
			} catch (java.io.IOException exception) { throw new java.io.UncheckedIOException(exception); }
			if (incidents.isEmpty()) throw new AssertionError("Nenhum incidente para reproduzir");
		}
		try (var world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("gamerule minecraft:spawn_mobs false"); server.runCommand("gamerule minecraft:mob_griefing false");
			server.runCommand("gamerule minecraft:natural_health_regeneration false"); server.runCommand("gamerule minecraft:keep_inventory true");
			server.runCommand("time set midnight"); server.runCommand("difficulty normal");
			server.runCommand("forceload add -16 -32 64 32"); context.waitTicks(20);
			server.runCommand("scoreboard objectives add replay dummy SAQUE"); server.runCommand("scoreboard objectives setdisplay sidebar replay");
			server.runCommand("give @p netherite_sword[unbreakable={}]");
			for (String slot : new String[] {"head", "chest", "legs", "feet"}) {
				String item = slot.equals("head") ? "helmet" : slot.equals("chest") ? "chestplate" : slot.equals("legs") ? "leggings" : "boots";
				server.runCommand("item replace entity @p armor." + slot + " with iron_" + item);
			}
			// A espada vanilla aplica -2,4: base 5,6 reproduz os 3,2 observados.
			server.runCommand("attribute @p minecraft:attack_speed base set " + (waveReplay ? "5.6" : "100"));
			if (!incidents.isEmpty()) {
				// Representa a mitigação customizada: nove de dano bruto ficam ~2,6/20.
				for (String[] armor : new String[][] {{"head", "helmet"}, {"chest", "chestplate"}, {"legs", "leggings"}, {"feet", "boots"}})
					server.runCommand("item replace entity @p armor." + armor[0] + " with diamond_" + armor[1]);
			}
			int repetitions = Integer.getInteger("avisaareia.replayRounds", 6);
			for (int scenario = 0; scenario < repetitions; scenario++) {
				state.enabled = false;
				context.runOnClient(client -> AvisaAreia.autoSaque().stop("preparando réplica"));
				if (!context.computeOnClient(client -> client.player.isAlive())) {
					context.runOnClient(client -> { client.player.respawn(); client.setScreen(null); });
					context.waitFor(client -> client.player != null && client.player.isAlive(), 100);
				}
				server.runCommand("gamemode creative @p"); server.runCommand("kill @e[type=!player]");
				server.runCommand("effect clear @p"); server.runCommand("effect give @p saturation infinite 0 true");
				server.runCommand("fill -12 47 -28 54 47 24 bedrock");
				server.runCommand("fill -12 48 -28 54 54 24 air");
				server.runCommand("fill -9 48 -27 -9 51 23 stone_bricks");
				server.runCommand("fill -8 48 -27 20 52 -23 stone_bricks");
				server.runCommand("fill -7 48 8 -5 53 10 dark_oak_log");
				int layout = scenario % 3;
				if (incidents.isEmpty() && layout != 1) {
					server.runCommand("fill 6 48 7 15 48 10 oak_slab[type=bottom]");
					server.runCommand("fill 2 48 13 6 48 13 oak_slab[type=bottom]");
					server.runCommand("fill 8 48 8 8 49 9 oak_trapdoor[open=true,facing=east]");
					server.runCommand("setblock 11 48 8 barrel");
				}
				if (incidents.isEmpty() && layout != 0) {
					server.runCommand("fill -1 48 -22 6 48 -20 oak_slab[type=bottom]");
					server.runCommand("setblock 2 48 -20 barrel");
					server.runCommand("fill 3 48 -21 3 49 -20 oak_trapdoor[open=true,facing=north]");
				}
				if (incidents.isEmpty() && layout == 2) server.runCommand("fill 9 48 -1 12 51 2 dark_oak_log");
				server.runCommand("scoreboard players reset * replay");
				score(server, "Cidade: Ilha Kraken", 4); score(server, "Mobs restantes: 48", 3);
				server.runCommand("tp @p 24.5 48 -3.5 -90 0");
				server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().setHealth(20));
				world.getClientWorld().waitForChunksRender(); context.waitTicks(4);
				server.runCommand("gamemode survival @p");
				for (int i = 0; i < 48; i++) {
					String type = i < 16 ? "zombie" : i < 32 ? "drowned" : i < 40 ? "husk" : "silverfish";
					double x = 28.5 + i % 6 * .9, z = -7.5 + i / 6 * 1.0;
					server.runCommand("summon " + type + " " + x + " 48 " + z + " {Silent:1b,PersistenceRequired:1b,Tags:[\"replica\"]}");
				}
				final int number = scenario;
				server.runOnServer(s -> {
					int index = 0;
					for (var entity : s.overworld().getEntitiesOfClass(LivingEntity.class, AREA, AutoSaque::enemy)) {
						var speed = entity.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
						if (speed != null) speed.setBaseValue((.26 + (number % 2) * .025 + (index++ % 3) * .008) * (waveReplay && number % 3 == 1 ? 1.25 : 1));
						if (waveReplay && number % 3 == 1) {
							var damage = entity.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
							if (damage != null) damage.setBaseValue(damage.getBaseValue() * 1.25);
						}
					}
				});
				if (!incidents.isEmpty()) applyIncident(server, incidents.get(scenario % incidents.size()));
				context.waitFor(client -> client.level.getEntitiesOfClass(LivingEntity.class, AREA, e -> AutoSaque.enemy(e) && e.isAlive()).size() == 48, 50);
				state.souls = state.killed = state.uses = state.cooldown = state.denied = state.elapsed = 0;
				state.wave = scenario % 3; state.shifted = false; state.enabled = true;
				int before = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getStats().getValue(net.minecraft.stats.Stats.CUSTOM, net.minecraft.stats.Stats.MOB_KILLS));
				context.runOnClient(client -> { client.player.getInventory().setSelectedSlot(0); AvisaAreia.autoSaque().start(); });
				String effect = !waveReplay || state.wave == 0 ? "nenhum" : state.wave == 1 ? "FRENESI" : "CONGELAMENTO";
				if (!effect.equals("nenhum")) server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().sendSystemMessage(Component.literal("EFEITO: " + effect)));
				if (waveReplay && Math.abs(server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED)) - 3.2) > .001)
					throw new AssertionError("Velocidade da arma não reproduz o registro real");
				float min = 20; int elapsed = 0, left = 48, stalled = 0, maxStalled = 0;
				var last = context.computeOnClient(client -> client.player.position());
				boolean alive = true;
				for (; elapsed < 1400; elapsed += 2) {
					context.waitTicks(2);
					Sample sample = context.computeOnClient(client -> new Sample(client.player.isAlive(), AvisaAreia.autoSaque().isActive(), client.player.getHealth(), client.level.getEntitiesOfClass(LivingEntity.class, AREA, e -> AutoSaque.enemy(e) && e.isAlive()).size(), client.player.position()));
					min = Math.min(min, sample.health()); left = sample.left(); alive = sample.alive();
					if (RaidNavigation.horizontal(last, sample.position()) < .015) stalled += 2; else stalled = 0;
					maxStalled = Math.max(stalled, maxStalled); last = sample.position();
					if (!alive || !sample.active() || left == 0) break;
				}
				int kills = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getStats().getValue(net.minecraft.stats.Stats.CUSTOM, net.minecraft.stats.Stats.MOB_KILLS)) - before;
				Result result = new Result(scenario, layout, scenario / 3, alive && left == 0, kills, left, elapsed, min, state.uses, maxStalled, effect, state.denied);
				results.add(result); AvisaAreia.LOGGER.info("[replica resultado] {}", result);
				context.takeScreenshot("replica-" + scenario);
				state.enabled = false;
				context.runOnClient(client -> AvisaAreia.autoSaque().stop("fim da réplica"));
				context.waitTicks(2);
				if (context.computeOnClient(client -> client.options.keyShift.isDown()) || server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().isShiftKeyDown()))
					throw new AssertionError("Shift permaneceu pressionado após encerrar");
				if (state.uses > kills / 5) throw new AssertionError("Usou habilidade mais vezes que as cargas disponíveis");
			}
		} finally { state.enabled = false; }
		try { Files.writeString(Path.of("raid-replay-results.json"), new GsonBuilder().setPrettyPrinting().create().toJson(results)); }
		catch (java.io.IOException exception) { throw new java.io.UncheckedIOException(exception); }
	}
	private static void applyIncident(TestServerContext server, com.google.gson.JsonObject incident) {
		server.runCommand("gamemode creative @p");
		server.runCommand("kill @e[type=!player]");
		server.runCommand("fill -12 48 -28 54 54 24 air");
		var blocks = new java.util.LinkedHashMap<String, com.google.gson.JsonObject>();
		for (var terrain : incident.getAsJsonArray("terrain")) for (var entry : terrain.getAsJsonObject().getAsJsonArray("blocks")) {
			var block = entry.getAsJsonObject(); String key = block.get("x") + " " + block.get("y") + " " + block.get("z"); blocks.put(key, block);
		}
		for (var entry : blocks.entrySet()) {
			String state = entry.getValue().get("state").getAsString().replaceFirst("Block\\{([^}]+)\\}", "$1");
			server.runCommand("setblock " + entry.getKey() + " " + state);
		}
		var frame = incident.getAsJsonArray("frames").get(0).getAsJsonObject(); var position = frame.getAsJsonObject("player");
		server.runCommand("tp @p " + coords(position) + " " + frame.get("yaw") + " " + frame.get("pitch"));
		int index = 0;
		for (var entry : frame.getAsJsonArray("mobs")) {
			var mob = entry.getAsJsonObject(); String tag = "incident_" + index++;
			server.runCommand("summon " + mob.get("type").getAsString() + " " + coords(mob.getAsJsonObject("position")) + " {IsBaby:0b,Silent:1b,PersistenceRequired:1b,Tags:[\"replica\",\"" + tag + "\"]}");
			String who = "@e[tag=" + tag + ",limit=1]";
			server.runCommand("attribute " + who + " minecraft:movement_speed base set " + Math.min(.5, mob.get("speed").getAsDouble() * 1.25));
			String item = mob.get("item").getAsString();
			if (!item.equals("minecraft:air")) server.runCommand("item replace entity " + who + " weapon.mainhand with " + item);
		}
		server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().setHealth(frame.get("health").getAsFloat()));
		server.runCommand("gamemode survival @p");
		AvisaAreia.LOGGER.info("[replica incidente] terreno real={} blocos, mobs={}, velocidades observadas +25%", blocks.size(), index);
	}
	private static String coords(com.google.gson.JsonObject position) { return position.get("x") + " " + position.get("y") + " " + position.get("z"); }
	private static void score(TestServerContext server, String name, int value) {
		server.runOnServer(s -> s.getScoreboard().getOrCreatePlayerScore(ScoreHolder.forNameOnly(name), s.getScoreboard().getObjective("replay")).set(value));
	}
}
