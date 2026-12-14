package avisaareia;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class StallDetectorTest {
	@Test void waitsTwentySecondsAndDoesNotRepeatWhileStillStuck() {
		var detector = new StallDetector();
		assertFalse(detector.sample(0, 20_000, "miner", 4, 8));
		assertFalse(detector.sample(19_999, 20_000, "miner", 4, 8));
		assertTrue(detector.sample(20_000, 20_000, "miner", 4, 8));
		assertFalse(detector.sample(120_000, 20_000, "miner", 4, 8));
	}
	@Test void detectsPacingAndJitterEvenThoughControlsCouldBeHeld() {
		var detector = new StallDetector();
		for (int second = 0; second < 20; second++)
			assertFalse(detector.sample(second * 1000, 20_000, "miner", second % 2 == 0 ? .1 : 1.4, .02));
		assertTrue(detector.sample(20_000, 20_000, "miner", .1, .02));
	}
	@Test void normalTravelDoesNotAlertAndStoppingLaterDoes() {
		var detector = new StallDetector();
		for (int second = 0; second <= 40; second++)
			assertFalse(detector.sample(second * 1000, 20_000, "miner", second, 0));
		for (int second = 41; second < 59; second++)
			assertFalse(detector.sample(second * 1000, 20_000, "miner", 40, 0));
		assertTrue(detector.sample(59_000, 20_000, "miner", 40, 0));
	}
	@Test void rearmsAfterRealProgressButNotAfterSmallKnockback() {
		var detector = new StallDetector(); detector.sample(0, 20_000, "miner", 0, 0);
		assertTrue(detector.sample(20_000, 20_000, "miner", 0, 0));
		assertFalse(detector.sample(21_000, 20_000, "miner", .9, .1));
		assertFalse(detector.sample(22_000, 20_000, "miner", 3, 0));
		assertFalse(detector.sample(41_999, 20_000, "miner", 3, 0));
		assertTrue(detector.sample(42_000, 20_000, "miner", 3, 0));
	}
	@Test void manualStopOrAnExpectedTransitionDisarmsAndANewActivationRestartsTheClock() {
		var detector = new StallDetector(); detector.sample(0, 20_000, "miner", 0, 0);
		assertFalse(detector.sample(19_000, 20_000, null, 0, 0));
		assertFalse(detector.sample(90_000, 20_000, "raid", 0, 0));
		assertFalse(detector.sample(109_999, 20_000, "raid", 0, 0));
		assertTrue(detector.sample(110_000, 20_000, "raid", 0, 0));
	}
	@Test void lackOfClientTicksStillTriggersFromTheLastKnownPosition() {
		var detector = new StallDetector(); detector.sample(0, 20_000, "miner", 9, 2);
		assertTrue(detector.sample(25_000, 20_000, "miner", 9, 2));
	}
	@Test void distinguishesUserStopsFromFailures() {
		assertTrue(AutomationWatchdog.intentional("interrompida por você"));
		assertTrue(AutomationWatchdog.intentional("controle manual detectado"));
		assertTrue(AutomationWatchdog.intentional("ferramenta trocada"));
		assertTrue(AutomationWatchdog.intentional("recompensa confirmada; primeira área concluída"));
		assertFalse(AutomationWatchdog.intentional("sem avanço; reposicione o jogador"));
		assertFalse(AutomationWatchdog.intentional("desconectado"));
		assertFalse(AutomationWatchdog.intentional("picareta com pouca durabilidade"));
	}
	@Test void encodesNotificationTextSoItCannotBecomeAPowerShellCommand() {
		String untrusted = "nome'; $(Get-Process); & teste";
		String script = WindowsNotifications.script(untrusted, "Preso há 20 segundos.");
		assertFalse(script.contains(untrusted));
		assertTrue(script.contains("FromBase64String"));
		assertTrue(script.contains("ShowBalloonTip"));
		assertTrue(script.contains("Exclamation.Play()"));
		assertFalse(WindowsNotifications.script("teste", "aviso", false).contains("Exclamation.Play()"));
	}
}
