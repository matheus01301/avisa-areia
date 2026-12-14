package avisaareia;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class RaidCameraTest {
	@Test void followsAcceleratedEnemiesWithLessAimLag() {
		RaidCamera normal=new RaidCamera(),urgent=new RaidCamera();normal.reset(0,0);urgent.reset(0,0);
		float previous=0;
		for(int frame=1;frame<=120;frame++) {
			float target=frame*3;var a=urgent.focus(1.0/60,target,25,false,true);var b=normal.focus(1.0/60,target,25,false);
			assertTrue(Math.abs(a.yaw()-previous)<=9.01);previous=a.yaw();
			if(frame>30){assertTrue(Math.abs(target-a.yaw())<6);assertTrue(Math.abs(target-b.yaw())>Math.abs(target-a.yaw())+4);}
		}
	}
	@Test void travelTurnsGraduallyWhileCombatKeepsItsFasterResponse() {
		RaidCamera travel = new RaidCamera(), combat = new RaidCamera();
		travel.reset(0, 0); combat.reset(0, 0);
		float previous = 0; RaidCamera.Pose pose = null, attack = null;
		for (int frame = 0; frame < 30; frame++) {
			pose = travel.focus(1.0 / 60, 90, 8, true);
			attack = combat.focus(1.0 / 60, 90, 8);
			assertTrue(Math.abs(pose.yaw() - previous) <= 160.0 / 60 + .01);
			previous = pose.yaw();
		}
		assertTrue(pose.yaw() > 45 && pose.yaw() < attack.yaw() - 10);
		assertEquals(8, pose.pitch(), .5);
		for (int frame = 0; frame < 60; frame++) pose = travel.focus(1.0 / 60, 90, 8, true);
		assertEquals(90, pose.yaw(), .1);
	}
	@Test void turnsNinetyDegreesMuchSoonerThanTheMiningCamera() {
		RaidCamera camera = new RaidCamera();
		SmoothSweep old = new SmoothSweep();
		camera.reset(0, 0); old.reset(0, 0);
		RaidCamera.Pose pose = null;
		SmoothSweep.Pose oldPose = null;
		for (int i = 0; i < 36; i++) { pose = camera.focus(1.0 / 60, 90, -30); oldPose = old.focus(1.0 / 60, 90, -30); }
		assertEquals(90, pose.yaw(), 2);
		assertEquals(-30, pose.pitch(), 1);
		assertTrue(oldPose.yaw() < 35);
	}

	@Test void tracksAFastLateralTargetWithBoundedFrameChanges() {
		RaidCamera camera = new RaidCamera(); camera.reset(0, 0);
		float previous = 0;
		for (int frame = 1; frame <= 240; frame++) {
			float desired = frame * 2; // 120 graus/s, acima do limite antigo de 55.
			var pose = camera.focus(1.0 / 60, desired, 0);
			assertTrue(Math.abs(pose.yaw() - previous) <= 5.01);
			if (frame > 30) assertTrue(Math.abs(pose.yaw() - desired) < 12);
			previous = pose.yaw();
		}
	}

	@Test void behavesConsistentlyAtDifferentFrameRatesAndAcrossTheYawSeam() {
		float[] result = new float[3]; int index = 0;
		for (int fps : new int[] {30, 60, 144}) {
			RaidCamera camera = new RaidCamera(); camera.reset(175, 0);
			for (int i = 0; i < fps; i++) result[index] = camera.focus(1.0 / fps, -170, 30).yaw();
			assertEquals(190, result[index], .1);
			index++;
		}
		assertEquals(result[0], result[2], .02);
	}
}
