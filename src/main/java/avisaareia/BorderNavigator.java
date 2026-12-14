package avisaareia;

import java.util.function.ToDoubleFunction;

/** Planeja uma nova faixa usando os limites reais enviados pelo servidor. */
final class BorderNavigator {
	record Bounds(double minX, double minZ, double maxX, double maxZ) {
		double span() { return Math.min(maxX - minX, maxZ - minZ); }
		boolean contains(double x, double z, double margin) {
			return x >= minX + margin && x <= maxX - margin && z >= minZ + margin && z <= maxZ - margin;
		}
	}
	record Plan(float heading, float resumeHeading, double laneLength) {}
	private double previousSideX;
	private double previousSideZ;

	void reset() { previousSideX = previousSideZ = 0; }

	static boolean approaching(Bounds bounds, double x, double z, float heading) {
		double dx = dx(heading), dz = dz(heading);
		double distance = Double.POSITIVE_INFINITY;
		if (dx > 1e-6) distance = Math.min(distance, (bounds.maxX - 0.4 - x) / dx);
		if (dx < -1e-6) distance = Math.min(distance, (bounds.minX + 0.4 - x) / dx);
		if (dz > 1e-6) distance = Math.min(distance, (bounds.maxZ - 0.4 - z) / dz);
		if (dz < -1e-6) distance = Math.min(distance, (bounds.minZ + 0.4 - z) / dz);
		return distance < Math.min(6, bounds.span() * 0.2);
	}

	Plan plan(Bounds bounds, double x, double z, float heading, ToDoubleFunction<Float> terrainScore) {
		double length = Math.min(10, bounds.span() * 0.25);
		double margin = Math.min(0.65, bounds.span() * 0.15);
		Plan best = null;
		double bestScore = Double.NEGATIVE_INFINITY;
		for (int side : new int[] {1, -1}) {
			float turn = wrap(heading + side * 135);
			float resume = wrap(heading + 180);
			double endX = x + dx(turn) * length, endZ = z + dz(turn) * length;
			if (!bounds.contains(endX, endZ, margin) || approaching(bounds, endX, endZ, resume)) continue;
			double score = terrainScore.applyAsDouble(turn);
			if (!Double.isFinite(score)) continue;
			// Mantém o deslocamento lateral entre faixas, em vez de retornar à anterior.
			double sideX = dx(turn) - dx(heading) * (dx(turn) * dx(heading) + dz(turn) * dz(heading));
			double sideZ = dz(turn) - dz(heading) * (dx(turn) * dx(heading) + dz(turn) * dz(heading));
			score += 8 * (sideX * previousSideX + sideZ * previousSideZ);
			if (score > bestScore) {
				bestScore = score;
				best = new Plan(turn, resume, length);
			}
		}
		if (best != null) {
			double projection = dx(best.heading) * dx(heading) + dz(best.heading) * dz(heading);
			previousSideX = dx(best.heading) - dx(heading) * projection;
			previousSideZ = dz(best.heading) - dz(heading) * projection;
			return best;
		}
		// Em um canto, uma diagonal direta ao interior evita alternar entre duas bordas.
		double centerX = (bounds.minX + bounds.maxX) / 2, centerZ = (bounds.minZ + bounds.maxZ) / 2;
		if (Math.hypot(centerX - x, centerZ - z) < 0.5) return null;
		float inward = (float) Math.toDegrees(Math.atan2(-(centerX - x), centerZ - z));
		return Double.isFinite(terrainScore.applyAsDouble(inward)) ? new Plan(inward, inward, 0) : null;
	}

	static double dx(float yaw) { return -Math.sin(Math.toRadians(yaw)); }
	static double dz(float yaw) { return Math.cos(Math.toRadians(yaw)); }
	private static float wrap(float angle) { return angle - (float) Math.floor((angle + 180) / 360) * 360; }
}
