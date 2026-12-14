package avisaareia;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import org.junit.jupiter.api.Test;

class RaidAbilityTest {
	@Test void retriesAChargeThatTheServerRejectedBecauseOfItsCooldown() {
		RaidAbility ability = new RaidAbility(); var ready = List.of("Almas: ☠5/5");
		assertTrue(ability.use(ready, 3, 100));
		ability.onMessage("Aguarde '1s' para utilizar a habilidade novamente.", 101);
		assertFalse(ability.use(ready, 3, 124));
		assertTrue(ability.use(ready, 3, 125));
		assertFalse(ability.use(ready, 3, 200));
	}
	@Test void parsesTheObservedSkullCounterWithoutTreatingOtherLinesAsCharge() {
		assertEquals(new RaidSignals.Charge(5, 5), RaidSignals.charge(List.of("§fAlmas: §b☠5/5")));
		assertEquals(new RaidSignals.Charge(0, 5), RaidSignals.charge(List.of("Almas: ☠0/5")));
		assertNull(RaidSignals.charge(List.of("Abates: 5", "Almas: 5/0", "Jogador: Almas: 5/5")));
	}
	@Test void pressesOncePerChargeAndWaitsUntilThereIsAnEnemyToFight() {
		RaidAbility ability = new RaidAbility();
		List<String> ready = List.of("Almas: ☠5/5");
		assertFalse(ability.use(ready, 9));
		assertTrue(ability.use(ready, 3));
		assertFalse(ability.use(ready, 3));
		assertFalse(ability.use(List.of(), 3));
		assertFalse(ability.use(ready, 3));
		assertFalse(ability.use(List.of("Almas: ☠1/5"), 3));
		assertTrue(ability.use(ready, 3));
		ability.reset(); assertTrue(ability.use(ready, 3));
	}
}
