package avisaareia;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Distância até chão espaçoso: evita recuar para corredores e cantos fechados. */
final class RaidSpace {
	private static final int[][] DIRECTIONS = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}, {1, -1}, {1, 1}, {-1, 1}, {-1, -1}};
	private record Ground(Vec3 point, int room) {}
	private final Map<BlockPos, Ground> ground = new HashMap<>();
	private final Map<BlockPos, Integer> openDistance = new HashMap<>();
	private BlockPos center;
	private int age;
	void reset() { center = null; ground.clear(); openDistance.clear(); age = 0; }
	void update(Minecraft client) {
		BlockPos at = client.player.blockPosition();
		if (center != null && center.distManhattan(at) < 3 && ++age < 20) return;
		center = at; age = 0; ground.clear(); openDistance.clear();
		Map<BlockPos, Vec3> floors = new HashMap<>();
		for (int dx = -11; dx <= 11; dx++) for (int dz = -11; dz <= 11; dz++) {
			Vec3 floor = RaidNavigation.surface(client, at.getX() + dx, at.getZ() + dz, client.player.getY());
			if (floor != null && Math.abs(floor.y - client.player.getY()) <= 1.05 && AvisaAreia.autoSaque().allowsFightPosition(floor)) floors.put(key(floor), floor);
		}
		Map<BlockPos, Integer> passages = new HashMap<>();
		for (var entry : floors.entrySet()) {
			int mask = 0;
			for (int direction = 0; direction < DIRECTIONS.length; direction++) {
				int[] offset = DIRECTIONS[direction];
				Vec3 next = floors.get(entry.getKey().offset(offset[0], 0, offset[1]));
				if (next != null && RaidNavigation.traversable(client, entry.getValue(), next)) mask |= 1 << direction;
			}
			passages.put(entry.getKey(), mask);
		}
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		for (var entry : floors.entrySet()) {
			int room = 0;
			for (int direction = 0; direction < DIRECTIONS.length; direction++) {
				BlockPos cell = entry.getKey(); int[] offset = DIRECTIONS[direction];
				for (int step = 0; step < 3; step++) {
					if ((passages.getOrDefault(cell, 0) & (1 << direction)) == 0) break;
					room++; cell = cell.offset(offset[0], 0, offset[1]);
				}
			}
			ground.put(entry.getKey(), new Ground(entry.getValue(), room));
			if (room >= 22) { openDistance.put(entry.getKey(), 0); queue.add(entry.getKey()); }
		}
		while (!queue.isEmpty()) {
			BlockPos cell = queue.removeFirst();
			for (int direction = 0; direction < 4; direction++) {
				int[] offset = DIRECTIONS[direction]; BlockPos next = cell.offset(offset[0], 0, offset[1]);
				if ((passages.getOrDefault(cell, 0) & (1 << direction)) == 0 || openDistance.containsKey(next)) continue;
				openDistance.put(next, openDistance.get(cell) + 1); queue.addLast(next);
			}
		}
	}
	double penalty(Vec3 point) {
		BlockPos key = key(point); Ground floor = ground.get(key);
		if (floor == null) return 10;
		return Math.min(10, openDistance.getOrDefault(key, 10)) + (24 - floor.room()) * .12;
	}
	int distanceToOpen(Vec3 point) { return Math.min(10, openDistance.getOrDefault(key(point), 10)); }
	int room(Vec3 point) { Ground floor = ground.get(key(point)); return floor == null ? 0 : floor.room(); }
	private static BlockPos key(Vec3 point) { return BlockPos.containing(point.x, 0, point.z); }
}
