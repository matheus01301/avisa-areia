package avisaareia;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Usa somente direção de caminhada para procurar um pouso depois de um impulso. */
final class RaidAirRecovery {
	private Vec3 ground, landing;
	private boolean active, landed;
	private int age;
	void reset(Vec3 position) { ground = position; landing = null; active = landed = false; age = 0; }
	boolean update(Minecraft client, boolean fighting) {
		boolean supported = client.player.onGround() && client.level.getBlockCollisions(client.player,
			client.player.getBoundingBox().move(0, -.06, 0).deflate(.01)).iterator().hasNext();
		if (supported) {
			landed = active; active = false; ground = client.player.position(); landing = null;
		} else if (fighting && (client.player.getDeltaMovement().y > .5 || client.player.hasEffect(MobEffects.LEVITATION)
			|| client.player.getY() - ground.y > 1.5 || client.player.fallDistance > 2.5)) {
			if (!active) { active = true; age = 5; AvisaAreia.LOGGER.info("[saque impulso] recuperando lançamento; origem={} posição={}", ground, client.player.position()); }
		}
		return active;
	}
	boolean landed() { boolean value = landed; landed = false; return value; }
	boolean verticalImpulse(Vec3 from, Vec3 to) { return active && RaidNavigation.horizontal(from, to) < 3 && Math.abs(to.y - from.y) < 12; }
	Vec3 steer(Minecraft client, List<LivingEntity> enemies) {
		Vec3 origin = client.player.position();
		Vec3 predicted = origin.add(client.player.getDeltaMovement().multiply(6, 0, 6));
		if (landing == null || ++age >= 5) {
			age = 0; double best = -Double.MAX_VALUE; landing = null;
			for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
				Vec3 point = floor(client, Mth.floor(predicted.x) + dx, Mth.floor(predicted.z) + dz);
				if (point == null || !AvisaAreia.autoSaque().allowsFightPosition(point)) continue;
				double danger = 0;
				for (LivingEntity enemy : enemies) danger += Math.pow(Math.max(0, 3 - RaidNavigation.horizontal(point, enemy.position())), 2);
				double value = Math.min(5, RaidCombat.nearest(point, enemies)) * 2 - danger * 2
					- RaidNavigation.horizontal(point, predicted) * 1.4;
				if (value > best) { best = value; landing = point; }
			}
		}
		if (landing == null) return null;
		Vec3 wanted = landing.subtract(predicted).multiply(1, 0, 1);
		if (wanted.lengthSqr() < .09) return landing;
		wanted = wanted.normalize();
		double yaw = Math.toRadians(client.player.getYRot());
		Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
		Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
		double best = .1; int front = 0, side = 0;
		for (int f = -1; f <= 1; f++) for (int r = -1; r <= 1; r++) {
			if (f == 0 && r == 0) continue;
			Vec3 direction = forward.scale(f).add(right.scale(r)).normalize();
			double score = direction.dot(wanted);
			if (score <= best || floor(client, Mth.floor(predicted.x + direction.x * .5), Mth.floor(predicted.z + direction.z * .5)) == null) continue;
			if (client.level.getBlockCollisions(client.player, client.player.getBoundingBox().move(direction.scale(.15)).deflate(.01)).iterator().hasNext()) continue;
			best = score; front = f; side = r;
		}
		client.options.keyUp.setDown(front > 0); client.options.keyDown.setDown(front < 0);
		client.options.keyRight.setDown(side > 0); client.options.keyLeft.setDown(side < 0);
		return landing;
	}
	private Vec3 floor(Minecraft client, int x, int z) { return RaidNavigation.surface(client, x, z, ground.y); }
}
