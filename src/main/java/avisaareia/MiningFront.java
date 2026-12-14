package avisaareia;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Mede a frente exposta para orientar suavemente o centro da passada. */
final class MiningFront {
	record Guide(float yaw, float pitch) {}
	private record Face(float yaw, float pitch, double weight) {}

	static Guide scan(Minecraft client, int feetY, float heading, Predicate<BlockPos> mineable,
		Predicate<BlockPos> dangerous) {
		Vec3 eye = client.player.getEyePosition();
		BlockPos center = client.player.blockPosition();
		double reach = client.player.blockInteractionRange();
		int radius = (int) Math.ceil(Math.min(6, reach));
		List<Face> faces = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(center.getX() - radius, feetY, center.getZ() - radius,
			center.getX() + radius, feetY + 1, center.getZ() + radius)) {
			if (!mineable.test(pos)) {
				continue;
			}
			Vec3 point = Vec3.atCenterOf(pos);
			if (Math.abs(Mth.wrapDegrees(yawTo(eye, point) - heading)) > 70) {
				continue;
			}
			if (eye.distanceToSqr(point) > (reach + 0.7) * (reach + 0.7)) {
				continue;
			}
			BlockHitResult hit = clip(client, eye, point);
			if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(pos)
				|| eye.distanceToSqr(hit.getLocation()) > reach * reach || dangerous.test(pos)) {
				continue;
			}
			double distance = Math.sqrt(eye.distanceToSqr(hit.getLocation()));
			// Sobras na altura dos pés recebem prioridade quando impedem o avanço.
			double lower = pos.getY() == feetY && distance < 1.7 ? 1.7 : 1;
			faces.add(new Face(yawTo(eye, point), pitchTo(eye, point), lower / (0.8 + distance)));
		}
		if (faces.isEmpty()) {
			return null;
		}

		Face patch = null;
		double bestScore = -1;
		for (Face candidate : faces) {
			double density = 0;
			for (Face other : faces) {
				if (Math.abs(Mth.wrapDegrees(other.yaw - candidate.yaw)) <= 24) {
					density += other.weight;
				}
			}
			double turn = Math.abs(Mth.wrapDegrees(candidate.yaw - heading));
			double score = density / (1 + Math.pow(turn / 65, 1.5));
			if (score > bestScore) {
				bestScore = score;
				patch = candidate;
			}
		}

		double yawSum = 0;
		double pitchSum = 0;
		double total = 0;
		for (Face face : faces) {
			float offset = Mth.wrapDegrees(face.yaw - patch.yaw);
			if (Math.abs(offset) <= 24) {
				yawSum += offset * face.weight;
				pitchSum += face.pitch * face.weight;
				total += face.weight;
			}
		}
		float yaw = patch.yaw + (float) (yawSum / total);
		float pitch = (float) (pitchSum / total);
		// A passada pode atravessar espaços vazios; nunca corrige para o centro de um bloco.
		return new Guide(yaw, Mth.clamp(pitch, -45, 75));
	}

	private static BlockHitResult clip(Minecraft client, Vec3 from, Vec3 to) {
		return client.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player));
	}

	private static float yawTo(Vec3 from, Vec3 to) {
		return (float) Math.toDegrees(Math.atan2(-(to.x - from.x), to.z - from.z));
	}

	private static float pitchTo(Vec3 from, Vec3 to) {
		Vec3 difference = to.subtract(from);
		return (float) -Math.toDegrees(Math.atan2(difference.y, Math.sqrt(difference.x * difference.x + difference.z * difference.z)));
	}
}
