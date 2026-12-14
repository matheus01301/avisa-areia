package avisaareia;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class AttentionSignalsTest {
	@Test void detectsNickCaseFormattingAndPunctuation() {
		assertNotNull(AttentionSignals.reason("[MOD] Pessoa: @AtlasOfWar, esta ai?", "AtlasOfWar", false, true));
		assertNotNull(AttentionSignals.reason("§aJogador§f: atlasofwar responde", "AtlasOfWar", false, true));
		assertNotNull(AttentionSignals.reason("Pessoa: (AtlasOfWar)", "AtlasOfWar", false, false));
	}
	@Test void alsoWatchesCurrentAccountWithoutMatchingLongerNicks() {
		assertNotNull(AttentionSignals.reason("Pessoa: ContaAlternativa, oi", "ContaAlternativa", false, false));
		assertNull(AttentionSignals.reason("Pessoa: AtlasOfWar, oi", "ContaAlternativa", false, true));
		assertNull(AttentionSignals.reason("Pessoa: AtlasOfWar123", "OutroNick", false, true));
		assertNull(AttentionSignals.reason("Pessoa: xAtlasOfWar", "OutroNick", false, true));
	}
	@Test void ownSignedMessagesDoNotCauseContactAlerts() {
		assertNull(AttentionSignals.reason("AtlasOfWar: ola", "AtlasOfWar", true, false));
		assertTrue(AttentionSignals.routineTranslation("chat.type.advancement.task"));
		assertTrue(AttentionSignals.routineTranslation("multiplayer.player.joined"));
		assertTrue(AttentionSignals.routineTranslation("death.attack.genericKill"));
		assertTrue(AttentionSignals.routineTranslation("death.fell.assist"));
		assertFalse(AttentionSignals.routineTranslation("chat.type.text"));
	}
	@Test void ignoresOnlyTheStructuredServerRaidReport() {
		String report = "\n Relatório do Saque\n Cidade: Ilha Kraken (Difícil)\n Mortes totais: 3\n Recompensas encontradas: 0\n Ranking de abates\n AtlasOfWar ▷ 5 abates\n Clique AQUI para ver o replay.";
		assertNull(AttentionSignals.reason(report, "AtlasOfWar", false, true));
		assertNotNull(AttentionSignals.reason(report, "AtlasOfWar", false, false));
		assertNotNull(AttentionSignals.reason("[MOD] AtlasOfWar responda. " + report, "AtlasOfWar", false, true));
	}
	@Test void detectsPrivateMessagesAndStaffRequestsButNotGeneralDiscussion() {
		assertNotNull(AttentionSignals.reason("[De Pessoa] esta ai?", "AtlasOfWar", false, true));
		assertNotNull(AttentionSignals.reason("Pessoa -> você: ola", "AtlasOfWar", false, true));
		assertNotNull(AttentionSignals.reason("[MOD] Pessoa: responda por favor", "AtlasOfWar", false, true));
		assertNull(AttentionSignals.reason("Membro: staff respondeu minha duvida", "AtlasOfWar", false, true));
		assertNull(AttentionSignals.reason("Membro: alguem responde no chat?", "AtlasOfWar", false, true));
	}
	@Test void differentiatesLargeRelocationFromNormalCombatAndTransitions() {
		assertTrue(AttentionSignals.unexpectedMove(8, 0, false));
		assertTrue(AttentionSignals.unexpectedMove(0, 20, false));
		assertFalse(AttentionSignals.unexpectedMove(.5, 11, false));
		assertFalse(AttentionSignals.unexpectedMove(3, -5, false));
		assertFalse(AttentionSignals.unexpectedMove(100, 30, true));
	}
}
