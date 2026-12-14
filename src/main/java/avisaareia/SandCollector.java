package avisaareia;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Coleta apenas alvos que o detector já recebeu do mundo do cliente. */
final class SandCollector {
	record Step(Vec3 aim, Vec3 walk, String problem) {}
	private record Node(BlockPos pos, double cost, double score) {}
	private static final Direction[] DIRECTIONS = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
	private final Set<BlockPos> targets = new LinkedHashSet<>();
	private BlockPos target;
	private BlockPos pickup;
	private int elapsed;
	private int settling;
	private boolean active;
	private List<BlockPos> route = List.of();
	private BlockPos routeGoal;
	private int routeAge;

	boolean isActive() { return active; }

	boolean offer(BlockPos pos) {
		targets.add(pos.immutable());
		boolean starting = !active;
		active = true;
		return starting;
	}

	void reset() {
		targets.clear();
		target = pickup = routeGoal = null;
		route = List.of();
		elapsed = settling = routeAge = 0;
		active = false;
	}

	Step tick(Minecraft client, int feetY, Predicate<BlockPos> mayBreak, Predicate<BlockPos> routeable) {
		if (++elapsed > 1200) return new Step(null, null, "não consegui concluir a coleta; reposicione o jogador");
		// Mantém também posições já quebradas pela previsão do cliente ou por
		// uma habilidade: os drops ainda precisam ser visitados.
		if (target == null && pickup == null && !targets.isEmpty()) {
			target = targets.stream().min(Comparator.comparingDouble(pos -> client.player.position().distanceToSqr(Vec3.atCenterOf(pos)))).orElseThrow();
			route = List.of();
		}
		if (target != null && !AvisaAreia.isSand(client.level.getBlockState(target))) {
			targets.remove(target);
			pickup = target;
			target = null;
			settling = 0;
		}
		Vec3 destination;
		Vec3 aim;
		if (target != null) {
			if (target.getY() < feetY || target.getY() > feetY + 3) {
				return new Step(null, null, "areia fora da altura segura; colete manualmente");
			}
			pickup = target;
			destination = Vec3.atBottomCenterOf(new BlockPos(target.getX(), feetY, target.getZ()));
			aim = Vec3.atCenterOf(target);
		} else {
			if (pickup == null) { reset(); return null; }
			List<ItemEntity> drops = client.level.getEntitiesOfClass(ItemEntity.class, new AABB(pickup).inflate(3, 4, 3),
				item -> item.isAlive() && AvisaAreia.isSand(Block.byItem(item.getItem().getItem()).defaultBlockState()));
			ItemEntity drop = drops.stream().min(Comparator.comparingDouble(item -> item.distanceToSqr(client.player))).orElse(null);
			if (drop != null && !roomFor(client, drop.getItem())) return new Step(null, null, "inventário cheio para coletar areia");
			destination = drop == null ? Vec3.atBottomCenterOf(new BlockPos(pickup.getX(), feetY, pickup.getZ()))
				: new Vec3(drop.getX(), feetY, drop.getZ());
			aim = destination.add(0, 0.5, 0);
			if (client.player.position().multiply(1, 0, 1).distanceToSqr(destination.multiply(1, 0, 1)) < 0.8 * 0.8) {
				if (drop == null && ++settling >= 20) {
					BlockPos collected = pickup;
					targets.removeIf(pos -> Math.abs(pos.getX() - collected.getX()) <= 1
						&& Math.abs(pos.getZ() - collected.getZ()) <= 1 && !AvisaAreia.isSand(client.level.getBlockState(pos)));
					pickup = null;
					route = List.of();
					if (targets.isEmpty()) { reset(); return null; }
					return new Step(null, null, null);
				}
				return new Step(aim, null, null);
			}
		}
		BlockPos start = new BlockPos(client.player.getBlockX(), feetY, client.player.getBlockZ());
		BlockPos goal = BlockPos.containing(destination.x, feetY, destination.z);
		if (target != null) {
			var hit = client.level.clip(new net.minecraft.world.level.ClipContext(client.player.getEyePosition(), Vec3.atCenterOf(target),
				net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, client.player));
			if (hit.getBlockPos().equals(target) && client.player.getEyePosition().distanceToSqr(hit.getLocation()) <= Math.pow(client.player.blockInteractionRange(), 2)) {
				return new Step(Vec3.atCenterOf(target), null, null);
			}
		}
		if (!goal.equals(routeGoal) || route.isEmpty() || ++routeAge >= 10 || !routeable.test(route.getFirst())) {
			route = path(start, goal, routeable, pos -> client.level.isEmptyBlock(pos) && client.level.isEmptyBlock(pos.above()));
			routeGoal = goal;
			routeAge = 0;
		}
		while (!route.isEmpty() && route.getFirst().equals(start)) route = route.subList(1, route.size());
		if (route.isEmpty() && !start.equals(goal)) return new Step(null, null, "não há caminho seguro até a areia");
		Vec3 walk = route.isEmpty() ? destination : Vec3.atBottomCenterOf(route.getFirst());
		BlockPos next = route.isEmpty() ? goal : route.getFirst();
		// Primeiro abre a passagem dos pés e da cabeça, sem atravessar construções.
		for (BlockPos obstruction : new BlockPos[] {next, next.above()}) {
			if (!client.level.getBlockState(obstruction).getCollisionShape(client.level, obstruction).isEmpty() && mayBreak.test(obstruction)) {
				aim = Vec3.atCenterOf(obstruction);
				break;
			}
		}
		return new Step(aim, walk, null);
	}

	private static boolean roomFor(Minecraft client, ItemStack drop) {
		for (int slot = 0; slot < 36; slot++) {
			ItemStack stack = client.player.getInventory().getItem(slot);
			if (stack.isEmpty() || (ItemStack.isSameItemSameComponents(stack, drop) && stack.getCount() < stack.getMaxStackSize())) return true;
		}
		return false;
	}

	/** A* em um piso só: prioriza espaço aberto e nunca inclui uma vala na rota. */
	static List<BlockPos> path(BlockPos start, BlockPos goal, Predicate<BlockPos> passable, Predicate<BlockPos> open) {
		PriorityQueue<Node> queue = new PriorityQueue<>(Comparator.comparingDouble(Node::score));
		Map<BlockPos, Double> costs = new HashMap<>();
		Map<BlockPos, BlockPos> previous = new HashMap<>();
		queue.add(new Node(start, 0, start.distManhattan(goal)));
		costs.put(start, 0.0);
		while (!queue.isEmpty() && costs.size() < 4096) {
			Node node = queue.remove();
			if (node.cost() > costs.getOrDefault(node.pos(), Double.MAX_VALUE)) continue;
			if (node.pos().equals(goal)) {
				ArrayDeque<BlockPos> result = new ArrayDeque<>();
				for (BlockPos at = goal; !at.equals(start); at = previous.get(at)) result.addFirst(at);
				return new ArrayList<>(result);
			}
			for (Direction direction : DIRECTIONS) {
				BlockPos next = node.pos().relative(direction);
				if (Math.abs(next.getX() - start.getX()) > 24 || Math.abs(next.getZ() - start.getZ()) > 24 || !passable.test(next)) continue;
				double cost = node.cost() + (open.test(next) ? 1 : 1.8);
				if (cost < costs.getOrDefault(next, Double.MAX_VALUE)) {
					costs.put(next, cost);
					previous.put(next, node.pos());
					queue.add(new Node(next, cost, cost + next.distManhattan(goal)));
				}
			}
		}
		return List.of();
	}
}
