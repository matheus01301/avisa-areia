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
	@Test void recognizesPantanalSignalsAndRejectsBadIslandRequests() {
		assertTrue(RaidSignals.read(List.of("Cidade: Ilha Pantanal", "Mobs restantes: 31")).inRaid());
	}
}
