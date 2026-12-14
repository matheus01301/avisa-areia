package avisaareia;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RaidRewardsTest {
	@Test void emptyChestIsNotAPrizeAndIsPersistedOnlyOnce() throws Exception {
		Path file = folder.resolve("empty.json"); var ledger = new RaidRewards(file); ledger.server("a");
		assertTrue(ledger.receive("Azar!", true, 10000));
		assertFalse(ledger.receive("Você não encontrou nada.", false, 10100));
		assertEquals(0, ledger.total()); assertEquals(1, ledger.emptyCount());
		var restored = new RaidRewards(file); restored.load(); restored.server("a");
		assertEquals(0, restored.total()); assertEquals(1, restored.emptyCount());
	}
	@Test void aGenericTitleFollowedByEmptyResultRemovesTheProvisionalPrize() throws Exception {
		var ledger = new RaidRewards(folder.resolve("pending.json")); ledger.server("a");
		ledger.receive("Recompensa!", true, 10000); ledger.receive("Não foi dessa vez!", false, 10100);
		assertEquals(0, ledger.total()); assertEquals(1, ledger.emptyCount());
		ledger.receive("Você encontrou +15 Limite de Armazém.", true, 30000);
		assertEquals(1, ledger.total()); assertEquals(1, ledger.emptyCount());
	}
	@TempDir Path folder;
	@Test void titleSubtitleAndDuplicateChatAreOneRewardAndSurviveReload() throws Exception {
		Path file = folder.resolve("rewards.json"); var ledger = new RaidRewards(file); ledger.server("server-a");
		assertTrue(ledger.receive("Recompensa!", true, 10000));
		ledger.receive("Você encontrou +15 Limite de Armazém.", false, 10100);
		ledger.receive("Você encontrou +15 Limite de Armazém.", false, 10200);
		assertEquals(1, ledger.total()); assertEquals("1× +15 Limite de Armazém.", ledger.lines().getFirst());
		var restored = new RaidRewards(file); restored.load(); restored.server("server-a");
		assertEquals(ledger.lines(), restored.lines()); assertEquals(1, restored.total());
	}
	@Test void totalsAccumulateAcrossCyclesAndRemainSeparatedByServer() throws Exception {
		var ledger = new RaidRewards(folder.resolve("rewards.json")); ledger.server("a");
		ledger.receive("Você encontrou +15 Limite de Armazém.", true, 10000);
		ledger.receive("Você encontrou +15 Limite de Armazém.", true, 30000);
		assertEquals(2, ledger.total()); assertEquals("2× +15 Limite de Armazém.", ledger.lines().getFirst());
		ledger.server("b"); assertEquals(0, ledger.total()); ledger.receive("Recompensa!", true, 40000);
		assertEquals(1, ledger.total()); ledger.server("a"); assertEquals(2, ledger.total());
	}
	@Test void ignoresUnrelatedRewardsAndDoesNotInventAMissingDescription() throws Exception {
		var ledger = new RaidRewards(folder.resolve("rewards.json")); ledger.server("a");
		assertFalse(ledger.receive("Você encontrou 500 moedas.", false, 10000));
		assertFalse(ledger.receive("Outro jogador: Você encontrou 500 moedas.", true, 10000));
		ledger.receive("Recompensa!", true, 20000);
		assertEquals("1× " + RaidRewards.UNKNOWN, ledger.lines().getFirst());
		assertFalse(ledger.receive("Você encontrou 500 moedas.", false, 30000)); assertEquals(1, ledger.total());
	}
}
