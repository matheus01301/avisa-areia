package avisaareia;

import java.util.ArrayDeque;

/** Janela de deslocamento real: teclas, câmera e saltos não são avanço. */
final class StallDetector {
	private record Point(long at, double x, double z) {}
	private final ArrayDeque<Point> points = new ArrayDeque<>();
	private String session;
	private long since;
	private boolean alerted;
	private double alertX, alertZ;
	void reset() { points.clear(); session = null; alerted = false; }
	boolean sample(long now, long timeout, String key, double x, double z) {
		if (key == null || !Double.isFinite(x) || !Double.isFinite(z)) { reset(); return false; }
		if (!key.equals(session)) { reset(); session = key; since = now; }
		if (alerted) {
			if (Math.hypot(x - alertX, z - alertZ) < 2) return false;
			alerted = false; points.clear(); since = now;
		}
		points.addLast(new Point(now, x, z));
		while (points.size() > 1) {
			var iterator = points.iterator(); iterator.next();
			if (iterator.next().at() > now - timeout) break;
			points.removeFirst();
		}
		if (now - since < timeout) return false;
		double minX = x, maxX = x, minZ = z, maxZ = z;
		for (Point point : points) {
			minX = Math.min(minX, point.x()); maxX = Math.max(maxX, point.x());
			minZ = Math.min(minZ, point.z()); maxZ = Math.max(maxZ, point.z());
		}
		if (Math.hypot(maxX - minX, maxZ - minZ) >= 2) return false;
		alerted = true; alertX = x; alertZ = z;
		return true;
	}
}
