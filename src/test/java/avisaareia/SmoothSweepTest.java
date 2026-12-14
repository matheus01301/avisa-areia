package avisaareia;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SmoothSweepTest {
	@Test
	void collectionCanLookUpSmoothlyAndReturnToTheSearch() {
		SmoothSweep sweep = new SmoothSweep();
		sweep.reset(0, 15);
		SmoothSweep.Pose previous = new SmoothSweep.Pose(0, 15);
		for (int i = 0; i < 180; i++) previous = sweep.advance(1.0 / 60, 0, 15, true);
		for (int i = 0; i < 240; i++) {
			SmoothSweep.Pose pose = sweep.focus(1.0 / 60, 130, -65);
			assertTrue(Math.abs(pose.yaw() - previous.yaw()) <= 3.68, "coleta não salta para o alvo");
			assertTrue(Math.abs(pose.pitch() - previous.pitch()) <= 1.09, "inclinação de coleta não salta");
			previous = pose;
		}
		assertTrue(previous.pitch() < -55, "alcança areia acima da cabeça");
		assertTrue(Math.abs(previous.yaw() - 130) < 3, "aproxima a mira do alvo");
		for (int i = 0; i < 360; i++) {
			SmoothSweep.Pose pose = sweep.advance(1.0 / 60, 0, 15, true);
			assertTrue(Math.abs(pose.yaw() - previous.yaw()) <= 3.68, "retomada não salta para a frente original");
			assertTrue(Math.abs(pose.pitch() - previous.pitch()) <= 1.09, "retomada vertical não salta");
			previous = pose;
		}
		assertTrue(previous.pitch() > 0, "voltou à inclinação da mineração");
	}

	@Test
	void verticalPassCanReachALowFrontAtCollisionDistanceWithoutSnapping() {
		SmoothSweep sweep = new SmoothSweep();
		sweep.reset(0, 0);
		SmoothSweep.Pose previous = new SmoothSweep.Pose(0, 0);
		float deepest = 0;
		double previousVelocity = 0;
		for (int i = 0; i < 1920; i++) {
			SmoothSweep.Pose pose = sweep.advance(1.0 / 240, 0, 75, 42, 1.8, 16, 65);
			double velocity = (pose.pitch() - previous.pitch()) * 240;
			assertTrue(Math.abs(velocity) <= 65.5, "aproximação vertical precisa ser suave");
			assertTrue(Math.abs(velocity - previousVelocity) * 240 < 230, "inclinação desacelera sem travar no limite");
			deepest = Math.max(deepest, pose.pitch());
			previous = pose;
			previousVelocity = velocity;
		}
		// Olhos 0,62 m acima do topo do bloco e colisão a 0,30 m da parede.
		assertTrue(deepest > Math.toDegrees(Math.atan2(0.62, 0.30)), "alcança sobra baixa junto aos pés");
	}

	@Test
	void sweepsBothSidesInsteadOfStayingAtTheGuide() {
		SmoothSweep sweep = new SmoothSweep();
		sweep.reset(0, 5);
		float min = 0;
		float max = 0;
		for (int i = 0; i < 360; i++) {
			float yaw = sweep.advance(1.0 / 60, 0, 5, true).yaw();
			min = Math.min(min, yaw);
			max = Math.max(max, yaw);
		}
		assertTrue(min < -25 && max > 25, "a passada precisa percorrer os dois lados: " + min + ", " + max);
	}

	@Test
	void narrowPassRemainsSmoothAndStaysNearTheForwardDirection() {
		SmoothSweep sweep = new SmoothSweep();
		sweep.reset(0, 10);
		float min = 0;
		float max = 0;
		for (int i = 0; i < 360; i++) {
			float yaw = sweep.advance(1.0 / 60, 0, 10, 20).yaw();
			min = Math.min(min, yaw);
			max = Math.max(max, yaw);
		}
		assertTrue(min < -10 && max > 10 && min > -22 && max < 22, "passada curta deve continuar nos dois sentidos sem girar para trás");
	}

	@Test
	void changingGuideCannotSnapTheCamera() {
		SmoothSweep sweep = new SmoothSweep();
		sweep.reset(0, 0);
		SmoothSweep.Pose previous = new SmoothSweep.Pose(0, 0);
		for (int i = 0; i < 600; i++) {
			SmoothSweep.Pose pose = sweep.advance(1.0 / 60, (i / 12) % 2 == 0 ? 150 : -150,
				(i / 20) % 2 == 0 ? 60 : -40, true);
			assertTrue(Math.abs(pose.yaw() - previous.yaw()) <= 3.68, "limite de velocidade horizontal por quadro");
			assertTrue(Math.abs(pose.pitch() - previous.pitch()) <= 1.09, "limite de velocidade vertical por quadro");
			previous = pose;
		}
	}

	@Test
	void reversalsDoNotChangeVelocityAbruptly() {
		SmoothSweep sweep = new SmoothSweep();
		sweep.reset(0, 0);
		double previousYaw = 0;
		double previousVelocity = 0;
		for (int i = 0; i < 1200; i++) {
			double yaw = sweep.advance(1.0 / 240, i < 600 ? 80 : -80, 10, true).yaw();
			double velocity = (yaw - previousYaw) * 240;
			assertTrue(Math.abs(velocity - previousVelocity) * 240 < 750, "inversão precisa desacelerar e acelerar gradualmente");
			previousYaw = yaw;
			previousVelocity = velocity;
		}
	}

	@Test
	void crossingTheAngleBoundaryTakesTheShortTurn() {
		SmoothSweep sweep = new SmoothSweep();
		sweep.reset(179, 0);
		SmoothSweep.Pose pose = null;
		for (int i = 0; i < 120; i++) pose = sweep.advance(1.0 / 60, -179, 0, false);
		assertTrue(pose.yaw() > 179 && pose.yaw() < 184, "não deve dar uma volta inteira: " + pose.yaw());
	}

	@Test
	void motionIsConsistentAcrossFrameRates() {
		for (MiningTuning tuning : new MiningTuning[] {MiningTuning.BASELINE,
			new MiningTuning("narrow", 24, 1.2), new MiningTuning("wide", 60, 1.8),
			new MiningTuning("fast", 42, 1.2), new MiningTuning("vertical", 42, 1.8, 0, 16, 65)}) {
			SmoothSweep.Pose low = simulate(30, tuning);
			SmoothSweep.Pose high = simulate(144, tuning);
			assertTrue(Math.abs(low.yaw() - high.yaw()) < 1, tuning.name() + ": velocidade não deve depender do FPS");
			assertTrue(Math.abs(low.pitch() - high.pitch()) < 1, tuning.name() + ": inclinação não deve depender do FPS");
		}
	}

	private static SmoothSweep.Pose simulate(int fps, MiningTuning tuning) {
		SmoothSweep sweep = new SmoothSweep();
		sweep.reset(0, 10);
		SmoothSweep.Pose pose = null;
		for (int i = 0; i < fps * 6; i++) pose = sweep.advance(1.0 / fps, 30, 15, tuning.width(), tuning.periodSeconds(),
			tuning.pitchAmplitude(), tuning.maxPitch());
		return pose;
	}
}
