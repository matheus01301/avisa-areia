package avisaareia;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import org.junit.jupiter.api.Test;

class RaidSignalsTest {
	@Test void defeatIsAnExplicitResultRatherThanMobInstructionsOrPlayerChat() {
		assertTrue(RaidSignals.defeat("§cDerrota!"));
		assertTrue(RaidSignals.defeat("\uE128 ᴅᴇʀʀᴏᴛᴀ"));
		assertTrue(RaidSignals.defeat("Você foi derrotado."));
		assertFalse(RaidSignals.defeat("Derrote os mobs!"));
		assertFalse(RaidSignals.defeat("Jogador: derrota!"));
		assertFalse(RaidSignals.defeat("Recompensa!"));
	}
	@Test void distinguishesAnEmptyChestFromAPrizeOrAnUnrelatedMessage() {
		assertTrue(RaidSignals.emptyReward("§cAzar!"));
		assertTrue(RaidSignals.emptyReward("Você não ganhou nada."));
		assertTrue(RaidSignals.emptyReward("Você não encontrou nada."));
		assertTrue(RaidSignals.emptyReward("Não foi dessa vez!"));
		assertFalse(RaidSignals.emptyReward("Você encontrou 1 Cacto Plantável."));
		assertFalse(RaidSignals.emptyReward("Outro jogador: que azar!"));
	}
	@Test void keepsRecognizingKrakenWhenTheCombatCounterDisappears() {
		assertTrue(RaidSignals.read(List.of("Cidade: Ilha Kraken", "Colete a recompensa!")).inRaid());
		assertTrue(RaidSignals.read(List.of("Ilha Kraken", "Onda 2/6")).inRaid());
	}
	@Test void readsColoredRemainingMobCountAndPathPhase() {
		var combat = RaidSignals.read(List.of("§6SAQUE", "§fOnda: §e1", "§fMobs restantes: §e24"));
		assertTrue(combat.inRaid());
		assertEquals(24, combat.remaining());
		assertFalse(combat.followPath());
		var walking = RaidSignals.read(List.of("Ilha Kraken · Siga o caminho! · Onda 2/6"));
		assertTrue(walking.inRaid());
		assertTrue(walking.followPath());
	}

	@Test void doesNotTreatAnOrdinaryServerSidebarAsARaid() {
		assertFalse(RaidSignals.read(List.of("RANKUP", "Money: 500", "Cidade: Spawn")).inRaid());
	}

	@Test void identifiesTheObservedRewardWithoutConfusingWaveBuffs() {
		assertFalse(RaidSignals.rewardReceived("Recompensa indisponível"));
		assertFalse(RaidSignals.rewardReceived("Outro jogador: Você encontrou 500 moedas"));
		assertTrue(RaidSignals.rewardMarker("§fColete a recompensa!"));
		assertTrue(RaidSignals.rewardReceived("Recompensa!"));
		assertTrue(RaidSignals.rewardReceived("Você encontrou +15 Limite de Armazém."));
		assertFalse(RaidSignals.rewardMarker("Onda #1"));
		assertFalse(RaidSignals.rewardReceived("Efeito atual: Ventos Favoráveis"));
	}
}
