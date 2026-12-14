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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Escolhe uma rota de recuo considerando o grupo inteiro e o terreno. */
final class RaidCombat {
	record Plan(RaidNavigation.Step step, boolean retreating) {}
	private record Node(BlockPos cell, Vec3 point, double cost) {}
	private List<Vec3> route = List.of();
	private Vec3 previousDirection = Vec3.ZERO;
	private int age, cautious;
	private float health;
	private boolean retreating;
	private final RaidSpace space = new RaidSpace();
	private int escapeDepth = 10;
	private boolean protectExit;
	private boolean flanking;
	private Vec3 flankGoal;
	private Vec3 groupDirection = Vec3.ZERO;
	private List<LivingEntity> threats = List.of();
	private boolean frenzy, slowed, sustainedMelee;
	boolean protectingExit() { return protectExit; }

	void reset(float hp) {
		route = List.of(); previousDirection = Vec3.ZERO;
		age = cautious = 0; health = hp; retreating = false;
		space.reset();
		escapeDepth = 10; protectExit = false;
		flankGoal = null;
		threats = List.of();
	}

	Plan next(Minecraft client, List<LivingEntity> enemies, LivingEntity target, RaidWaveEffect effect, boolean sustainedMelee) {
		this.sustainedMelee = sustainedMelee;
		frenzy = effect.frenzy();
		slowed = (!sustainedMelee && effect.freezing()) || client.player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) < .085;
		Vec3 origin = client.player.position();
		threats = enemies;
		protectExit = enemies.size() >= 3;
		space.update(client);
		double nearest = nearest(origin, enemies);
		Vec3 center = Vec3.ZERO;
		for (LivingEntity enemy : enemies) center = center.add(enemy.position());
		groupDirection = center.scale(1.0 / enemies.size()).subtract(origin).multiply(1, 0, 1).normalize();
		if (flankGoal != null && (flankGoal.subtract(origin).multiply(1, 0, 1).normalize().dot(groupDirection) > .25
			|| nearest(flankGoal, enemies) < 2.8 || RaidNavigation.horizontal(origin, flankGoal) > 12)) {
			flankGoal = null; route = List.of(); age = 20;
		}
		if (protectExit) escapeDepth = Math.min(escapeDepth, Math.max(1, space.distanceToOpen(origin)));
		if (flankGoal != null && RaidNavigation.horizontal(origin, flankGoal) < 1) flankGoal = null;
		boolean closesExit = space.distanceToOpen(origin.subtract(groupDirection.scale(frenzy ? 4.5 : 3))) > Math.max(1, space.distanceToOpen(origin));
		flanking = protectExit && (flankGoal != null || closesExit);
		if (client.player.getHealth() < health) { cautious = 35; age = 20; }
		health = client.player.getHealth();
		if (cautious > 0) cautious--;
		boolean critical = health <= client.player.getMaxHealth() * .35f;
		double reach = target.getBbHeight() < 1 ? 2.55 : 3.05;
		double trigger = protectExit && !slowed && !frenzy && (critical || cautious > 0) ? 3.6 : reach;
		if (flanking) trigger = Math.max(trigger, 4.5);
		boolean oldRetreat = retreating;
		retreating = nearest < trigger || (retreating && nearest < trigger + (protectExit ? .55 : .15));
		if (oldRetreat != retreating) { route = List.of(); age = 20; }
		while (!route.isEmpty() && RaidNavigation.horizontal(origin, route.getFirst()) < .32) route = route.subList(1, route.size());
		if (route.isEmpty() || ++age >= 6) {
			route = search(client, enemies, target, retreating, critical);
			age = 0;
		}
		if (route.isEmpty()) return new Plan(null, retreating);
		Vec3 next = route.getFirst();
		previousDirection = next.subtract(origin).multiply(1, 0, 1).normalize();
		return new Plan(new RaidNavigation.Step(next, next.y - origin.y > .6), retreating);
	}

	private List<Vec3> search(Minecraft client, List<LivingEntity> enemies, LivingEntity target, boolean retreat, boolean critical) {
		Vec3 origin = client.player.position();
		BlockPos start = client.player.blockPosition();
		Map<BlockPos, Node> nodes = new HashMap<>();
		Map<BlockPos, BlockPos> previous = new HashMap<>();
		PriorityQueue<Node> queue = new PriorityQueue<>(Comparator.comparingDouble(Node::cost));
		Node initial = new Node(start, origin, 0);
		nodes.put(start, initial); queue.add(initial);
		Node best = initial;
		Node exit = null;
		Node shortExit = null;
		double exitScore = -Double.MAX_VALUE;
		double shortScore = -Double.MAX_VALUE;
		double bestScore = score(origin, 0, origin, enemies, target, retreat, critical);
		while (!queue.isEmpty() && nodes.size() < (flanking ? 400 : 180)) {
			Node node = queue.remove();
			if (node != nodes.get(node.cell())) continue;
			double value = score(node.point(), node.cost(), origin, enemies, target, retreat, critical);
			if (value > bestScore + .08) { best = node; bestScore = value; }
			if (flanking && space.room(node.point()) >= 16 && RaidNavigation.horizontal(origin, node.point()) >= 2
				&& node.point().subtract(origin).multiply(1, 0, 1).normalize().dot(groupDirection) <= .25) {
				double candidate = value + space.room(node.point()) * .35;
				if (candidate > shortScore) { shortExit = node; shortScore = candidate; }
			}
			if (flanking && space.room(node.point()) >= 23 && RaidNavigation.horizontal(origin, node.point()) >= 3
				&& node.point().subtract(origin).multiply(1, 0, 1).normalize().dot(groupDirection) <= .25) {
				double candidate = value - (flankGoal == null ? 0 : RaidNavigation.horizontal(node.point(), flankGoal) * 4);
				if (candidate > exitScore) { exit = node; exitScore = candidate; }
			}
			for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
				if (dx == 0 && dz == 0) continue;
				int x = node.cell().getX() + dx, z = node.cell().getZ() + dz;
				int radius = flanking ? 8 : 6;
				if (Math.abs(x - start.getX()) > radius || Math.abs(z - start.getZ()) > radius) continue;
				Vec3 point = RaidNavigation.surface(client, x, z, node.point().y);
				if (point == null || Math.abs(point.y - origin.y) > 1.05 || !RaidNavigation.traversable(client, node.point(), point)) continue;
				if (!AvisaAreia.autoSaque().allowsFightPosition(point)) continue;
				if (protectExit && point.y - node.point().y > .6 && nearest(origin, enemies) < 4) continue;
				// Contra um grupo, não troca distância dos mobs por uma saída pior.
				// Se já está num corredor, pode sair dele sem se aprofundar mais.
				if (protectExit && !spacePassage(node.point(), point)) continue;
				if (dx != 0 && dz != 0) {
					Vec3 sideX = RaidNavigation.surface(client, x, node.cell().getZ(), node.point().y);
					Vec3 sideZ = RaidNavigation.surface(client, node.cell().getX(), z, node.point().y);
					if (sideX == null || sideZ == null || Math.abs(sideX.y - point.y) > .1 || Math.abs(sideZ.y - point.y) > .1) continue;
				}
				double distance = nearest(point, enemies);
				double cost = node.cost() + Math.hypot(dx, dz) + Math.abs(point.y - node.point().y) * 3
					+ Math.pow(Math.max(0, 2.5 - distance), 2) * 2 + space.penalty(point) * .08;
				if (cost > (flanking ? 22 : 13)) continue;
				BlockPos cell = BlockPos.containing(point);
				if (nodes.containsKey(cell) && nodes.get(cell).cost() <= cost) continue;
				Node next = new Node(cell, point, cost);
				nodes.put(cell, next); previous.put(cell, node.cell()); queue.add(next);
			}
		}
		if (exit == null) exit = shortExit;
		if (exit != null) { best = exit; if (flankGoal == null) flankGoal = exit.point(); }
		ArrayDeque<Vec3> path = new ArrayDeque<>();
		for (BlockPos at = best.cell(); !at.equals(start); at = previous.get(at)) path.addFirst(nodes.get(at).point());
		return new ArrayList<>(path);
	}

	private double score(Vec3 point, double cost, Vec3 origin, List<LivingEntity> enemies, LivingEntity target, boolean retreat, boolean critical) {
		double danger = 0;
		// Quando fugir andando não abre distância, preserva o alcance para repelir o grupo.
		double dangerRadius = slowed ? 2.6 : frenzy || sustainedMelee ? 3 : 3.4;
		for (LivingEntity enemy : enemies) {
			double now = RaidNavigation.horizontal(point, enemy.position());
			Vec3 velocity = enemy.getDeltaMovement().multiply(1, 0, 1);
			if (velocity.length() > .3) velocity = velocity.normalize().scale(.3);
			double predicted = RaidNavigation.horizontal(point, enemy.position().add(velocity.scale(frenzy ? 8 : 5)));
			danger += Math.pow(Math.max(0, dangerRadius - Math.min(now, predicted)), 2);
		}
		double attackDistance = target.getBbHeight() < 1 ? 2.45 : 2.9;
		double desired = retreat ? (flanking ? (sustainedMelee ? 3.4 : 4.5) : slowed ? attackDistance : frenzy ? 3.2
			: critical && protectExit ? (sustainedMelee ? 3.3 : 4.3) : protectExit ? (sustainedMelee ? 3.05 : 3.65) : attackDistance) : attackDistance;
		double nearest = nearest(point, enemies);
		double targetDistance = RaidNavigation.horizontal(point, target.position());
		Vec3 direction = point.subtract(origin).multiply(1, 0, 1).normalize();
		return Math.min(nearest, desired) * (retreat ? 6 : .5)
			- Math.abs(targetDistance - desired) * (retreat ? .8 : 6)
			- danger * (retreat ? 2.5 : .25) - cost * .48
			- space.penalty(point) * (enemies.size() >= 3 ? 2.4 : .7)
			+ (flanking ? Math.min(4, RaidNavigation.horizontal(origin, point)) * 1.2 : 0)
			- Math.abs(point.y - origin.y) * 1.5 + direction.dot(previousDirection) * .45;
	}

	static double nearest(Vec3 point, List<LivingEntity> enemies) {
		double closest = Double.POSITIVE_INFINITY;
		for (LivingEntity enemy : enemies) closest = Math.min(closest, RaidNavigation.horizontal(point, enemy.position()));
		return closest;
	}
	boolean allows(Minecraft client, Vec3 point) {
		if (!protectExit) return true;
		if (!spacePassage(client.player.position(), point)) return false;
		// Uma saída distante não autoriza o primeiro passo para dentro de um mob.
		double current = nearest(client.player.position(), threats);
		return current <= 1.4 || nearest(point, threats) >= 1.4;
	}
	private boolean spacePassage(Vec3 from, Vec3 to) {
		int depth = space.distanceToOpen(to);
		if (depth <= Math.max(escapeDepth, space.distanceToOpen(from))) return true;
		// Contornar a quina pode passar brevemente por um ponto estreito.
		// Permite isso para o lado ou para a frente, sem recuar fundo no beco.
		return flanking && depth <= 3 && to.subtract(from).multiply(1, 0, 1).normalize().dot(groupDirection) >= -.1;
	}
	String exitStatus(Vec3 position) { return space.distanceToOpen(position) + "/" + escapeDepth + " alvo=" + flankGoal; }
}
