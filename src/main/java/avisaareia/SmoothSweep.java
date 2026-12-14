package avisaareia;

/** Movimento contínuo da câmera, independente dos ticks e dos centros dos blocos. */
public final class SmoothSweep {
	public record Pose(float yaw, float pitch) {}
	private double yaw;
	private double pitch;
	private double centerYaw;
	private double centerPitch;
	private double yawVelocity;
	private double pitchVelocity;
	private double amplitude;
	private double phase;

	public void reset(float yaw, float pitch) {
		this.yaw = centerYaw = yaw;
		this.pitch = centerPitch = pitch;
		yawVelocity = pitchVelocity = amplitude = phase = 0;
	}

	public Pose advance(double seconds, float desiredYaw, float desiredPitch, boolean sweeping) {
		return advance(seconds, desiredYaw, desiredPitch, sweeping ? 42 : 0);
	}

	public Pose advance(double seconds, float desiredYaw, float desiredPitch, float width) {
		return advance(seconds, desiredYaw, desiredPitch, width, 1.8);
	}

	public Pose advance(double seconds, float desiredYaw, float desiredPitch, float width, double periodSeconds) {
		return advance(seconds, desiredYaw, desiredPitch, width, periodSeconds, 8, 50);
	}

	public Pose advance(double seconds, float desiredYaw, float desiredPitch, float width, double periodSeconds,
		float pitchAmplitude, float maxPitch) {
		return advanceInternal(seconds, desiredYaw, desiredPitch, width, periodSeconds, pitchAmplitude, -15, maxPitch);
	}

	/** Aproximação suave para coletar um alvo, inclusive areia acima da cabeça. */
	public Pose focus(double seconds, float desiredYaw, float desiredPitch) {
		return advanceInternal(seconds, desiredYaw, desiredPitch, 0, 1.8, 0, -75, 75);
	}

	private Pose advanceInternal(double seconds, float desiredYaw, float desiredPitch, float width, double periodSeconds,
		float pitchAmplitude, float minPitch, float maxPitch) {
		if (!Double.isFinite(seconds) || seconds <= 0) {
			return new Pose((float) yaw, (float) pitch);
		}
		double remaining = Math.min(seconds, 0.1);
		while (remaining > 1.0e-9) {
			double dt = Math.min(remaining, 1.0 / 240);
			remaining -= dt;
			// A frente guia apenas o centro da passada. Não muda a trajetória em
			// direção a um bloco que acabou de aparecer ou desaparecer.
			centerYaw += clamp(wrap(desiredYaw - centerYaw) * 2.2, -55, 55) * dt;
			centerPitch += clamp((clamp(desiredPitch, minPitch, maxPitch) - centerPitch) * 2.2, -25, 25) * dt;
			amplitude += clamp(clamp(width, 0, 60) - amplitude, -65 * dt, 65 * dt);
			phase += Math.PI * 2 / clamp(periodSeconds, 0.8, 3) * dt;
			double targetYaw = centerYaw + amplitude * Math.sin(phase);
			double targetPitch = clamp(centerPitch + Math.min(amplitude, 42) / 42 * pitchAmplitude * Math.sin(phase * 0.75), -65, 75);
			yawVelocity += clamp(100 * wrap(targetYaw - yaw) - 20 * yawVelocity, -700, 700) * dt;
			pitchVelocity += clamp(100 * (targetPitch - pitch) - 20 * pitchVelocity, -200, 200) * dt;
			yawVelocity = clamp(yawVelocity, -220, 220);
			pitchVelocity = clamp(pitchVelocity, -65, 65);
			yaw += yawVelocity * dt;
			pitch = clamp(pitch + pitchVelocity * dt, -75, 80);
		}
		return new Pose((float) yaw, (float) pitch);
	}

	private static double clamp(double value, double min, double max) {
		return Math.max(min, Math.min(max, value));
	}

	private static double wrap(double angle) {
		return angle - Math.floor((angle + 180) / 360) * 360;
	}
}
