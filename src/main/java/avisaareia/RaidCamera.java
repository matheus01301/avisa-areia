package avisaareia;

/** Rastreamento do combate sem o filtro lento do centro da passada de mineração. */
final class RaidCamera {
	record Pose(float yaw, float pitch) {}
	private double yaw, pitch, yawVelocity, pitchVelocity;
	void reset(float yaw, float pitch) { this.yaw = yaw; this.pitch = pitch; yawVelocity = pitchVelocity = 0; }
	Pose focus(double seconds, float desiredYaw, float desiredPitch) {
		return focus(seconds, desiredYaw, desiredPitch, false);
	}
	Pose focus(double seconds, float desiredYaw, float desiredPitch, boolean travel) {
		return focus(seconds,desiredYaw,desiredPitch,travel,false);
	}
	Pose focus(double seconds, float desiredYaw, float desiredPitch, boolean travel, boolean urgent) {
		if (!Double.isFinite(seconds) || seconds <= 0) return new Pose((float) yaw, (float) pitch);
		double remaining = Math.min(seconds, .1);
		while (remaining > 1e-9) {
			double dt = Math.min(remaining, 1.0 / 240);
			remaining -= dt;
			double gain=travel?8:urgent?40:14, yawLimit=travel?160:urgent?540:300, pitchLimit=travel?70:urgent?360:180;
			yawVelocity = approach(yawVelocity, clamp(wrap(desiredYaw - yaw) * gain, -yawLimit, yawLimit), (travel ? 800 : urgent?4000:1800) * dt);
			pitchVelocity = approach(pitchVelocity, clamp((clamp(desiredPitch, -75, 75) - pitch) * gain, -pitchLimit, pitchLimit), (travel ? 400 : urgent?2400:1200) * dt);
			yaw += yawVelocity * dt;
			pitch = clamp(pitch + pitchVelocity * dt, -75, 75);
		}
		return new Pose((float) yaw, (float) pitch);
	}
	private static double approach(double from, double to, double delta) { return from + clamp(to - from, -delta, delta); }
	private static double clamp(double value, double min, double max) { return Math.max(min, Math.min(max, value)); }
	private static double wrap(double value) { return value - Math.floor((value + 180) / 360) * 360; }
}
