package avisaareia;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/** Ring de vinte segundos; exporta o terreno e os mobs nas derrotas para réplicas. */
final class RaidDiagnostics {
	private static final Gson JSON = new GsonBuilder().create();
	private record Point(double x, double y, double z) { static Point of(Vec3 value) { return value == null ? null : new Point(value.x, value.y, value.z); } }
	private record Mob(int id, String type, Point position, Point velocity, float health, float maxHealth, double speed, String item,String name) {}
	private record Frame(int tick, long at, Point player, Point velocity, float health, float maxHealth, float yaw, float pitch, String mode, String escape, int target, Point waypoint, boolean forward, boolean back, boolean left, boolean right, boolean jump, boolean sneak, double attackSpeed, double attackDamage, float attackCharge, String waveEffect, List<String> effects, List<Mob> mobs, double movementSpeed, List<String> overlay) {}
	private record Block(int x, int y, int z, String state) {}
	private record Terrain(int tick, Point player, List<Block> blocks) {}
	private record Outcome(long episode, String result, String reason, long durationMillis, float minHealth, int maxMobs, int abilities, int attacks, int chargedAttacks, String difficulty, String version, String waveEffect) {}
	private record Incident(Outcome outcome, List<Frame> frames, List<Terrain> terrain) {}
	private final ArrayDeque<Frame> frames = new ArrayDeque<>();
	private final ArrayDeque<Terrain> terrain = new ArrayDeque<>();
	private final RaidMobCatalog catalog = new RaidMobCatalog();
	private long episode;
	private float minHealth;
	private int maxMobs, abilities, exports;
	private int attacks, chargedAttacks;
	private String result;
	void begin(Minecraft client) {
		if (episode != 0 && result == null) finish("interrompida", "outra ativação iniciada");
		episode = System.currentTimeMillis(); result = null;
		minHealth = client.player.getHealth(); maxMobs = abilities = 0;
		attacks = chargedAttacks = 0;
		frames.clear(); terrain.clear();
		catalog.reset();
	}
	void ability() { abilities++; }
	void message(String message,int tick) { catalog.message(message,tick); }
	void tick(Minecraft client,int tick) { catalog.tick(client,tick); }
	com.google.gson.JsonElement snapshot() {var json=new com.google.gson.JsonObject();json.add("frames",JSON.toJsonTree(List.copyOf(frames)));return json;}
	void attack(net.minecraft.world.entity.Entity target,float strength,int tick) { attacks++; if (strength >= .95f) chargedAttacks++; catalog.attack(target,strength,tick); }
	void sample(Minecraft client, int tick, String mode, String escape, int target, Vec3 waypoint, List<LivingEntity> enemies) {
		if (episode == 0 || client.player == null || client.level == null) return;
		minHealth = Math.min(minHealth, client.player.getHealth()); maxMobs = Math.max(maxMobs, enemies.size());
		if (tick % 10 != 0) return;
		catalog.sample(client,enemies,tick);
		List<Mob> mobs = new ArrayList<>();
		for (LivingEntity entity : enemies) {
			if (mobs.size() == 96) break;
			mobs.add(new Mob(entity.getId(), BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString(), Point.of(entity.position()), Point.of(entity.getDeltaMovement()), entity.getHealth(), entity.getMaxHealth(), entity.getAttributeValue(Attributes.MOVEMENT_SPEED), BuiltInRegistries.ITEM.getKey(entity.getMainHandItem().getItem()).toString(),entity.getName().getString()));
		}
		List<String> effects = client.player.getActiveEffects().stream().map(value -> BuiltInRegistries.MOB_EFFECT.getKey(value.getEffect().value()) + ":" + value.getAmplifier() + ":" + value.getDuration()).toList();
		frames.addLast(new Frame(tick, System.currentTimeMillis(), Point.of(client.player.position()), Point.of(client.player.getDeltaMovement()), client.player.getHealth(), client.player.getMaxHealth(), client.player.getYRot(), client.player.getXRot(), mode, escape, target, Point.of(waypoint), client.options.keyUp.isDown(), client.options.keyDown.isDown(), client.options.keyLeft.isDown(), client.options.keyRight.isDown(), client.options.keyJump.isDown(), client.options.keyShift.isDown(), client.player.getAttributeValue(Attributes.ATTACK_SPEED), client.player.getAttributeValue(Attributes.ATTACK_DAMAGE), client.player.getAttackStrengthScale(.5f), AvisaAreia.autoSaque().waveEffect(), effects, mobs, client.player.getAttributeValue(Attributes.MOVEMENT_SPEED), AutoSaque.scoreboard(client).stream().map(RaidSignals::plain).toList()));
		while (frames.size() > 40) frames.removeFirst();
		if (tick % 20 != 0 || (!RaidMenu.text(mode).contains("primeira area") && client.player.getHealth() >= client.player.getMaxHealth() * .75 && RaidCombat.nearest(client.player.position(), enemies) >= 2)) return;
		List<Block> blocks = new ArrayList<>(); BlockPos center = client.player.blockPosition();
		for (BlockPos at : BlockPos.betweenClosed(center.offset(-8, -8, -8), center.offset(8, 3, 8))) {
			if (!client.level.hasChunkAt(at)) continue;
			var state = client.level.getBlockState(at);
			if (!state.isAir()) blocks.add(new Block(at.getX(), at.getY(), at.getZ(), state.toString()));
		}
		terrain.addLast(new Terrain(tick, Point.of(client.player.position()), blocks));
		while (terrain.size() > 4) terrain.removeFirst();
	}
	void finish(String next, String reason) {
		if (episode == 0 || next.equals(result) || (result != null && !(result.equals("interrompida") && next.equals("derrota")))) return;
		result = next;
		Outcome outcome = new Outcome(episode, next, reason, System.currentTimeMillis() - episode, minHealth, maxMobs, abilities, attacks, chargedAttacks, AvisaAreia.raidOptions().difficulty().id, FabricLoader.getInstance().getModContainer("avisaareia").orElseThrow().getMetadata().getVersion().getFriendlyString(), AvisaAreia.autoSaque().waveEffect());
		try {
			Path dir = FabricLoader.getInstance().getGameDir().resolve("avisa-areia/saque"); Files.createDirectories(dir);
			catalog.save(dir,episode,next);
			Files.writeString(dir.resolve("resultados.jsonl"), JSON.toJson(outcome) + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
			if ((next.equals("derrota") || (next.equals("interrompida") && (reason.contains("queda") || reason.contains("água") || reason.contains("fogo") || reason.contains("caminho")))) && exports++ < 100)
				Files.writeString(dir.resolve((next.equals("derrota") ? "derrota-" : "interrupcao-") + episode + ".json"), JSON.toJson(new Incident(outcome, List.copyOf(frames), List.copyOf(terrain))));
			AvisaAreia.LOGGER.info("[saque resultado] {}", JSON.toJson(outcome));
		} catch (java.io.IOException exception) { AvisaAreia.LOGGER.warn("Não consegui salvar o diagnóstico do Saque", exception); }
	}
}
