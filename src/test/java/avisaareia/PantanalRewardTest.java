package avisaareia;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PantanalRewardTest {
	@TempDir Path folder;
	@Test void recognizesActualDepositMessageAndNotPlayerChat() {
		assertTrue(RaidSignals.rewardStored(" Colete em /saque na seção de Recompensas."));
		assertFalse(RaidSignals.rewardStored("[MEMBRO] Pessoa: Colete em /saque na seção de Recompensas."));
		assertTrue(RaidSignals.rewardMarker("Baú de Recompensas"));
	}
	@Test void storesOneConfirmedDepositWithoutInventingAnItem() throws Exception {
		var rewards = new RaidRewards(folder.resolve("rewards.json")); rewards.server("server");
		assertFalse(rewards.receive("Colete em /saque na seção de Recompensas.", false, 1000));
		assertTrue(rewards.receive("Colete em /saque na seção de Recompensas.", true, 2000));
		assertEquals(1, rewards.total()); assertEquals(1, rewards.totals().get(RaidRewards.STORED_UNKNOWN));
		rewards.receive("Colete em /saque na seção de Recompensas.", true, 2100); assertEquals(1, rewards.total());
		rewards.receive("Você encontrou 1 Chave.", true, 2200); assertEquals(1, rewards.total()); assertFalse(rewards.totals().containsKey(RaidRewards.STORED_UNKNOWN));
	}
	@Test void recognizesNextWaveInActualCombinedHud() {
		assertEquals(2, RaidSignals.wave(List.of("\uE122 Ilha Pantanal Siga o caminho! Onda 2/13 Fácil 01:11")));
		assertEquals(1, RaidSignals.wave(List.of("Onda: 1/6")));
		assertEquals(-1, RaidSignals.wave(List.of("RANKUP")));
	}
}
