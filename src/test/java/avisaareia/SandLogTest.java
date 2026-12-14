package avisaareia;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class SandLogTest {
	private static SandLog.Find find(String server, int y, String biome) {
		return new SandLog.Find("2026-10-24 10:00:00", server, "minecraft:overworld", 10, y, y * 3, "sand", biome, "revelada");
	}

	@Test
	void csvRoundTrip() {
		SandLog.Find find = new SandLog.Find("2026-10-24 10:00:00", "nerdzone.gg", "minecraft:overworld", -3, 41, 12,
			"sand", "minecraft:desert", "visível");
		assertEquals(find, SandLog.parse(find.toCsv()));
		assertNull(SandLog.parse(SandLog.HEADER));
		assertNull(SandLog.parse("lixo"));
	}

	@Test
	void commasInsideFieldsDoNotBreakTheFile() {
		SandLog.Find find = new SandLog.Find("d", "a,b", "w", 1, 2, 3, "sand", "x", "y");
		assertEquals("a;b", SandLog.parse(find.toCsv()).server());
	}

	@Test
	void summaryRanksHeightBandsAndBiomesAndIgnoresRepeats() {
		List<SandLog.Find> finds = List.of(
			find("nerdzone.gg", 41, "minecraft:desert"),
			find("nerdzone.gg", 41, "minecraft:desert"), // mesmo bloco de novo
			find("nerdzone.gg", 44, "minecraft:desert"),
			find("nerdzone.gg", 47, "minecraft:beach"),
			find("nerdzone.gg", 12, "minecraft:desert"),
			find("outro.server", 100, "minecraft:river"));
		List<String> lines = SandLog.summarize(finds, "nerdzone.gg");
		assertEquals("4 areias anotadas em nerdzone.gg.", lines.get(0));
		assertEquals("  Y 40 a 47: 3 (75%)", lines.get(2));
		assertEquals("  Y 8 a 15: 1 (25%)", lines.get(3));
		assertTrue(lines.contains("  minecraft:desert: 3 (75%)"), lines.toString());
		assertEquals("5 areias anotadas.", SandLog.summarize(finds, null).get(0), "sem filtro entram todos os servidores");
	}

	@Test
	void negativeHeightsGoToTheRightBand() {
		List<String> lines = SandLog.summarize(List.of(find("s", -1, "b"), find("s", -8, "b")), "s");
		assertEquals("  Y -8 a -1: 2 (100%)", lines.get(2));
	}

	@Test
	void emptyLog() {
		assertEquals(List.of("Nenhuma areia anotada ainda em s."), SandLog.summarize(List.of(), "s"));
	}
}
