package avisaareia;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class RaidMenuTest {
	@Test void recognizesTheRealDecoratedMenuTitles() {
		assertEquals(0, RaidMenu.stage("\uE128ѕᴀǫᴜᴇ"));
		assertEquals(1, RaidMenu.stage("\uE128ѕᴇʟᴇᴄɪᴏɴᴇ ᴜᴍᴀ ᴄɪᴅᴀᴅᴇ"));
		assertEquals(2, RaidMenu.stage("SAQUE — TRIPULAÇÃO"));
	}
	@Test void choosesTheCenterOfTheNineEquivalentKrakenTiles() {
		var options = new java.util.ArrayList<RaidMenu.Option>();
		for (int row = 0; row < 3; row++) for (int col = 0; col < 3; col++) options.add(new RaidMenu.Option(row * 9 + col, col * 18, row * 18,
			"Ilha Kraken", java.util.List.of("Poder recomendado: 1,061", "Poder atual: 483", "Clique para selecionar.")));
		assertEquals(10, RaidMenu.choose(options, "ilha kraken"));
	}
	@Test void doesNotMergeSeparateButtonsOrDifferentRequirements() {
		var first = new RaidMenu.Option(0, 0, 0, "Ilha Kraken", java.util.List.of("Fácil"));
		assertEquals(-1, RaidMenu.choose(java.util.List.of(first, new RaidMenu.Option(1, 18, 0, "Ilha Kraken", java.util.List.of("Difícil"))), "ilha kraken"));
		assertEquals(-1, RaidMenu.choose(java.util.List.of(first, new RaidMenu.Option(3, 54, 0, "Ilha Kraken", java.util.List.of("Fácil"))), "ilha kraken"));
	}
	@Test void recognizesColoredDecoratedAndSmallCapitalMenuLabels() {
		assertTrue(RaidMenu.matches("§aIniciar saque", "iniciar saque"));
		assertTrue(RaidMenu.matches("§eɪʟʜᴀ ᴋʀᴀᴋᴇɴ", "ilha kraken"));
		assertTrue(RaidMenu.matches("▶ Iniciar ◀", "iniciar"));
	}
	@Test void doesNotConfuseOtherIslandsOrSimilarWords() {
		assertFalse(RaidMenu.matches("Ilha Imperial", "ilha kraken"));
		assertFalse(RaidMenu.matches("Reiniciar", "iniciar"));
		assertFalse(RaidMenu.matches("Recompensas", "iniciar saque"));
	}
}
