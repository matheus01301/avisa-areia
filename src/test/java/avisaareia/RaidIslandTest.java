package avisaareia;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RaidIslandTest {
	@TempDir Path folder;
	@Test void acceptsTheMenuNamesAndOtherIslandsWithoutChatCommands() {
		assertEquals(RaidIsland.KRAKEN, RaidIsland.parse("Kraken"));
		assertEquals(RaidIsland.PANTANAL, RaidIsland.parse("ILHA PANTANAL"));
		assertEquals("ilha neblina", RaidIsland.parse("Ilha Neblina").id());
		for (String input : new String[] {"", "Ilha", "/spawn", "Pantanal\nspawn", "Pantanal;spawn", "x".repeat(70)}) assertNull(RaidIsland.parse(input));
	}
	@Test void oldDifficultyFileLoadsWithKrakenWithoutDiscardingDifficulty() throws Exception {
		Path file = folder.resolve("raid.properties"); Files.writeString(file, "dificuldade=normal\n");
		var options = new RaidOptions(file); options.load();
		assertEquals(RaidDifficulty.NORMAL, options.difficulty()); assertEquals(RaidIsland.KRAKEN, options.island());
	}
	@Test void changingIslandAndDifficultyPreservesBothAcrossReload() throws Exception {
		Path file = folder.resolve("raid.properties"); var options = new RaidOptions(file); options.load();
		options.selectIsland(RaidIsland.PANTANAL); options.select(RaidDifficulty.EASY);
		var restored = new RaidOptions(file); restored.load(); assertEquals(RaidIsland.PANTANAL, restored.island()); assertEquals(RaidDifficulty.EASY, restored.difficulty());
		restored.selectIsland(RaidIsland.KRAKEN); options.load(); assertEquals(RaidIsland.KRAKEN, options.island()); assertEquals(RaidDifficulty.EASY, options.difficulty());
	}
	@Test void pantanalRaidReportIsNotMistakenForContact() {
		String report = "\nRelatório do Saque\n Cidade: Ilha Pantanal (Fácil)\n Mortes totais: 5\n Recompensas encontradas: 0\n Ranking de abates\n AtlasOfWar ▷ 3 abates\n Clique AQUI para ver o replay.";
		assertNull(AttentionSignals.reason(report, "AtlasOfWar", false, true));
		assertNotNull(AttentionSignals.reason("Pessoa: AtlasOfWar, responda", "AtlasOfWar", false, true));
	}
	@Test void recognizesPantanalSignalsAndRejectsBadIslandRequests() {
		assertTrue(RaidSignals.read(List.of("Cidade: Ilha Pantanal", "Mobs restantes: 31")).inRaid());
		long now = 1000;
		String id = java.util.UUID.randomUUID().toString();
		assertNull(DiscordProtocol.validate(new DiscordProtocol.Request(id, "boot", "ilha", now, now + 10000, "Pantanal"), "boot", now));
		assertNotNull(DiscordProtocol.validate(new DiscordProtocol.Request(id, "boot", "ilha", now, now + 10000, "/spawn"), "boot", now));
		assertNotNull(DiscordProtocol.validate(new DiscordProtocol.Request(id, "boot", "iniciar", now, now + 10000, "Pantanal"), "boot", now));
	}
}
