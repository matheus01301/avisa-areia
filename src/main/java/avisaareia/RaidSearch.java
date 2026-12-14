package avisaareia;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Memória das entidades recebidas e varredura limitada à primeira área. */
final class RaidSearch {
	private record Seen(LivingEntity entity, Vec3 point) {}
	private final Map<UUID, Seen> memory = new HashMap<>();
	private final Set<BlockPos> checked = new HashSet<>();
	private Vec3 center, anchor, goal, progress;
	private int goalTicks, idleTicks;

	void reset() { memory.clear(); checked.clear(); center = anchor = goal = progress = null; goalTicks = idleTicks = 0; }
	void begin(Vec3 center, BlockPos anchor) { if (this.center == null) { this.center = center; this.anchor = anchor == null ? center : Vec3.atCenterOf(anchor); } }
	void observe(List<LivingEntity> entities) {
		memory.values().removeIf(seen -> seen.entity().getHealth() <= 0);
		for (LivingEntity entity : entities) {
			if (entity.getHealth() <= 0) memory.remove(entity.getUUID());
			else if (!entity.isRemoved()) memory.put(entity.getUUID(), new Seen(entity, entity.position()));
		}
	}
	void resumeCombat() { goal = progress = null; goalTicks = idleTicks = 0; }
	boolean hasMemory() { return memory.values().stream().anyMatch(seen -> !checked.contains(BlockPos.containing(seen.point()))); }

	Vec3 next(Minecraft client) {
		if (center == null) return null;
		Vec3 player = client.player.position();
		if (goal != null) {
			goalTicks++;
			if (progress == null || RaidNavigation.horizontal(progress, player) > .4) { progress = player; idleTicks = 0; } else idleTicks++;
			if (RaidNavigation.horizontal(player, goal) < 2.5 || idleTicks > 60 || goalTicks > 400) {
				checked.add(BlockPos.containing(goal)); goal = null;
			}
		}
		if (goal != null) return goal;
		double best = Double.POSITIVE_INFINITY;
		for (Seen seen : memory.values()) {
			if (checked.contains(BlockPos.containing(seen.point()))) continue;
			double distance = RaidNavigation.horizontal(player, seen.point());
			if (distance < best) { best = distance; goal = seen.point(); }
		}
		if (goal == null) {
			int minX = (int) Math.floor(Math.max(center.x - 48, Math.min(center.x - 24, anchor.x - 16)));
			int maxX = (int) Math.ceil(Math.min(center.x + 48, Math.max(center.x + 24, anchor.x + 16)));
			int minZ = (int) Math.floor(Math.max(center.z - 48, Math.min(center.z - 24, anchor.z - 16)));
			int maxZ = (int) Math.ceil(Math.min(center.z + 48, Math.max(center.z + 24, anchor.z + 16)));
			for (int x = minX; x <= maxX; x += 8) for (int z = minZ; z <= maxZ; z += 8) {
				Vec3 point = RaidNavigation.surface(client, x, z, center.y);
				if (point == null || checked.contains(BlockPos.containing(point))) continue;
				double distance = RaidNavigation.horizontal(player, point);
				if (distance < best) { best = distance; goal = point; }
			}
		}
		goalTicks = idleTicks = 0; progress = player;
		return goal;
	}
}
