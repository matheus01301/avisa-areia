package avisaareia;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Caminha por superfícies, incluindo degraus, sem quebrar blocos nem saltar valas. */
final class RaidNavigation {
	record Step(Vec3 point, boolean jump) {}
	private record Node(BlockPos key, Vec3 point, double cost, double score) {}
	private static final Direction[] DIRECTIONS = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
	private List<Vec3> route = List.of();
	private BlockPos goalKey;
	private int age;
	private double maximumDrop = 1.25;
	void maximumDrop(double value) {
		if (maximumDrop != value) { route = List.of(); goalKey = null; maximumDrop = value; }
	}
	Vec3 travelSurface(Minecraft client, int x, int z, double y) { return surface(client, x, z, y, maximumDrop); }
	private record Edge(BlockPos from, BlockPos to) {}
	private final Map<Edge, Integer> blocked = new HashMap<>();
	private Vec3 progress, escape;
	private int ticks, idle, escapeAge, recoveries;

	void reset() { route = List.of(); goalKey = null; age = ticks = idle = escapeAge = recoveries = 0; blocked.clear(); progress = escape = null; maximumDrop = 1.25; }
	int recoveries() { return recoveries; }

	Step next(Minecraft client, Vec3 destination) {
		ticks++;
		blocked.values().removeIf(until -> until <= ticks);
		Vec3 player = client.player.position();
		if (progress == null || horizontal(progress, player) > .3) { progress = player; idle = 0; }
		else if (!route.isEmpty()) idle++;
		if (escape != null) {
			if (horizontal(player, escape) > .25 && ++escapeAge < 20) return new Step(escape, escape.y - player.y > .6);
			escape = null; route = List.of(); idle = 0; progress = player;
		}
		if (idle >= 20 && !route.isEmpty()) {
			Vec3 failed = route.getFirst();
			BlockPos from = client.player.blockPosition(), to = BlockPos.containing(failed);
			if (from.equals(to) && route.size() > 1) to = BlockPos.containing(route.get(1));
			blocked.put(new Edge(from, to), ticks + 160);
			route = List.of(); goalKey = null; age = idle = 0; recoveries++;
			escape = escape(client, failed); escapeAge = 0;
			AvisaAreia.LOGGER.info("[saque rota] sem avanço; recalculando {} -> {}; saída={}", from, to, escape);
			if (escape != null) return new Step(escape, escape.y - player.y > .6);
		}
		// A altura do jogador muda a cada meio degrau; isso não muda o destino.
		BlockPos key = BlockPos.containing(destination.x, 0, destination.z);
		while (!route.isEmpty() && horizontal(client.player.position(), route.getFirst()) < .3) route = route.subList(1, route.size());
		if (route.isEmpty() || !key.equals(goalKey) || ++age >= 24) {
			route = path(client, destination);
			goalKey = key;
			age = 0;
		}
		if (route.isEmpty()) return null;
		// Segue trechos livres em vez de acertar o centro de cada bloco da grade.
		int shortcut = 0;
		for (int i = 1; i < route.size(); i++) {
			Vec3 candidate = route.get(i);
			if (horizontal(player, candidate) > 3.5) break;
			if (levelShortcut(client, player, candidate)) shortcut = i;
		}
		if (shortcut > 0) route = route.subList(shortcut, route.size());
		Vec3 point = route.getFirst();
		return new Step(point, point.y - client.player.getY() > .6);
	}
	Vec3 lookAhead(Vec3 player) {
		Vec3 previous = player;
		double remaining = 3;
		for (Vec3 point : route) {
			double distance = horizontal(previous, point);
			if (distance >= remaining) return previous.lerp(point, remaining / distance);
			remaining -= distance; previous = point;
		}
		return previous;
	}
	private boolean levelShortcut(Minecraft client, Vec3 from, Vec3 to) {
		if (Math.abs(from.y - to.y) > .25 || !traversable(client, from, to)) return false;
		int samples = Math.max(1, (int) Math.ceil(horizontal(from, to) / .2));
		for (int i = 0; i <= samples; i++) {
			Vec3 at = from.lerp(to, (double) i / samples);
			Vec3 floor = surface(client, (int) Math.floor(at.x), (int) Math.floor(at.z), from.y);
			if (floor == null || Math.abs(floor.y - from.y) > .25) return false;
		}
		// Uma aresta bloqueada continua bloqueada mesmo durante o alisamento.
		for (Edge edge : blocked.keySet()) {
			if (horizontal(Vec3.atCenterOf(edge.to()), to) < .8) return false;
		}
		return true;
	}
	private Vec3 escape(Minecraft client, Vec3 failed) {
		Vec3 origin = client.player.position(), away = origin.subtract(failed).multiply(1, 0, 1).normalize();
		Vec3 best = null; double score = -Double.MAX_VALUE;
		for (Direction direction : DIRECTIONS) {
			int x = client.player.getBlockX() + direction.getStepX(), z = client.player.getBlockZ() + direction.getStepZ();
			Vec3 point = surface(client, x, z, origin.y);
			if (point == null || !traversable(client, origin, point)) continue;
			double value = point.subtract(origin).multiply(1, 0, 1).normalize().dot(away) - Math.abs(point.y - origin.y);
			if (value > score) { score = value; best = point; }
		}
		return best;
	}

	static double horizontal(Vec3 first, Vec3 second) { return Math.hypot(first.x - second.x, first.z - second.z); }

	static Vec3 surface(Minecraft client, int x, int z, double aroundY) {
		return surface(client, x, z, aroundY, 1.25);
	}
	private static Vec3 surface(Minecraft client, int x, int z, double aroundY, double maximumDrop) {
		for (int y = (int) Math.floor(aroundY) + 1; y >= (int) Math.floor(aroundY - maximumDrop) - 1; y--) {
			BlockPos below = new BlockPos(x, y, z);
			if (!client.level.hasChunkAt(below)) continue;
			var state = client.level.getBlockState(below);
			var shape = state.getCollisionShape(client.level, below);
			if (shape.isEmpty() || !state.getFluidState().isEmpty()) continue;
			double top = y + shape.max(Direction.Axis.Y);
			if (top > aroundY + 1.05 || top < aroundY - maximumDrop) continue;
			if (!supports(shape.toAabbs(), top - y)) continue;
			Vec3 point = new Vec3(x + .5, top, z + .5);
			AABB body = new AABB(x + .19, top + .02, z + .19, x + .81, top + 1.8, z + .81);
			// Mobs não tornam o piso inexistente: o combate calcula o risco deles separadamente.
			if (!client.level.getWorldBorder().isWithinBounds(body) || client.level.getBlockCollisions(client.player, body).iterator().hasNext()) continue;
			if (!webs(client, body).isEmpty()) continue;
			if (top < aroundY - 1.25) {
				AABB descent = new AABB(body.minX, body.minY, body.minZ, body.maxX, aroundY + 1.8, body.maxZ);
				if (client.level.getBlockCollisions(client.player, descent).iterator().hasNext() || !webs(client, descent).isEmpty()) continue;
			}
			boolean danger = false;
			for (BlockPos pos : BlockPos.betweenClosed(x - 1, y, z - 1, x + 1, y + 2, z + 1)) {
				var block = client.level.getBlockState(pos);
				if (!block.getFluidState().isEmpty() || block.is(net.minecraft.world.level.block.Blocks.FIRE)
					|| block.is(net.minecraft.world.level.block.Blocks.SOUL_FIRE) || block.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)) { danger = true; break; }
			}
			if (!danger) return point;
		}
		return null;
	}
	static boolean supports(List<AABB> boxes, double top) {
		if (!supported(boxes, .5, .5, top)) return false;
		int corners = 0;
		for (double x : new double[] {.23, .77}) for (double z : new double[] {.23, .77}) if (supported(boxes, x, z, top)) corners++;
		return corners >= 2;
	}
	private static boolean supported(List<AABB> boxes, double x, double z, double top) {
		for (AABB box : boxes) if (Math.abs(box.maxY - top) < 1e-6 && x >= box.minX - 1e-6 && x <= box.maxX + 1e-6 && z >= box.minZ - 1e-6 && z <= box.maxZ + 1e-6) return true;
		return false;
	}
	static boolean traversable(Minecraft client, Vec3 from, Vec3 to) {
		var initialWebs = webs(client, new AABB(from.x - .3, from.y + .015, from.z - .3, from.x + .3, from.y + 1.815, from.z + .3));
		double feet = Math.max(from.y, to.y) + .015;
		int samples = Math.max(1, (int) Math.ceil(horizontal(from, to) / .2));
		for (int sample = 0; sample <= samples; sample++) {
			double fraction = (double) sample / samples;
			double x = from.x + (to.x - from.x) * fraction, z = from.z + (to.z - from.z) * fraction;
			AABB body = new AABB(x - .3, feet, z - .3, x + .3, feet + 1.8 + (to.y - from.y > .6 ? .2 : 0), z + .3);
			if (!client.level.getWorldBorder().isWithinBounds(body) || client.level.getBlockCollisions(client.player, body).iterator().hasNext()) return false;
			for (BlockPos web : webs(client, body)) if (!initialWebs.contains(web)) return false;
		}
		return true;
	}
	private static java.util.Set<BlockPos> webs(Minecraft client, AABB box) {
		var found = new java.util.HashSet<BlockPos>();
		for (BlockPos p : BlockPos.betweenClosed((int) Math.floor(box.minX + .001), (int) Math.floor(box.minY + .001), (int) Math.floor(box.minZ + .001),
			(int) Math.floor(box.maxX - .001), (int) Math.floor(box.maxY - .001), (int) Math.floor(box.maxZ - .001)))
			if (client.level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.COBWEB)) found.add(p.immutable());
		return found;
	}

	private List<Vec3> path(Minecraft client, Vec3 goal) {
		Vec3 origin = client.player.position();
		BlockPos start = client.player.blockPosition();
		BlockPos goalCell = BlockPos.containing(goal.x, origin.y, goal.z);
		PriorityQueue<Node> queue = new PriorityQueue<>(Comparator.comparingDouble(Node::score));
		Map<BlockPos, Double> costs = new HashMap<>();
		Map<BlockPos, BlockPos> previous = new HashMap<>();
		Map<BlockPos, Vec3> points = new HashMap<>();
		queue.add(new Node(start, origin, 0, horizontal(origin, goal)));
		costs.put(start, 0.0);
		BlockPos found = null;
		Node closest = queue.peek();
		while (!queue.isEmpty() && costs.size() < 2048) {
			Node node = queue.remove();
			if (node.cost() > costs.getOrDefault(node.key(), Double.MAX_VALUE)) continue;
			if (horizontal(node.point(), goal) < horizontal(closest.point(), goal)) closest = node;
			if (node.key().getX() == goalCell.getX() && node.key().getZ() == goalCell.getZ()) { found = node.key(); break; }
			for (Direction direction : DIRECTIONS) {
				int x = node.key().getX() + direction.getStepX(), z = node.key().getZ() + direction.getStepZ();
				if (Math.abs(x - start.getX()) > 24 || Math.abs(z - start.getZ()) > 24) continue;
				Vec3 point = travelSurface(client, x, z, node.point().y);
				if (point == null || Math.abs(point.y - origin.y) > 16) continue;
				BlockPos next = BlockPos.containing(point);
				if (blocked.containsKey(new Edge(node.key(), next)) || !traversable(client, node.point(), point)) continue;
				double cost = node.cost() + 1 + Math.abs(point.y - node.point().y) * .5;
				if (cost < costs.getOrDefault(next, Double.MAX_VALUE)) {
					costs.put(next, cost);
					previous.put(next, node.key());
					points.put(next, point);
					queue.add(new Node(next, point, cost, cost + horizontal(point, goal)));
				}
			}
		}
		// Objetivos distantes podem ficar além da janela local: aproxima por trechos.
		if (found == null && horizontal(origin, goal) > 2 && horizontal(origin, goal) - horizontal(closest.point(), goal) > 1.5) found = closest.key();
		if (found == null) return List.of();
		ArrayDeque<Vec3> result = new ArrayDeque<>();
		for (BlockPos at = found; !at.equals(start); at = previous.get(at)) result.addFirst(points.get(at));
		if (result.isEmpty() && horizontal(origin, goal) > .3) {
			Vec3 point = surface(client, goalCell.getX(), goalCell.getZ(), origin.y);
			if (point != null) result.add(point);
		}
		return new ArrayList<>(result);
	}
}
