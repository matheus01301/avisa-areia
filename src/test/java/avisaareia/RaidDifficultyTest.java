package avisaareia;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RaidDifficultyTest {
	@TempDir Path folder;
	@Test void parsesAllFourOptionsAndTheActualCrewTooltip() {
		assertEquals(RaidDifficulty.EASY, RaidDifficulty.parse("Fácil"));
		assertEquals(RaidDifficulty.NORMAL, RaidDifficulty.parse("normal"));
		assertEquals(RaidDifficulty.HARD, RaidDifficulty.parse("Difícil"));
		assertEquals(RaidDifficulty.IMPOSSIBLE, RaidDifficulty.parse("impossivel"));
		assertEquals(RaidDifficulty.HARD, RaidDifficulty.selected(List.of("Dificuldade", "Maiores dificuldades oferecem", "Dificuldade: §cDifícil", "Clique para alterá-la.")));
		assertEquals(RaidDifficulty.IMPOSSIBLE, RaidDifficulty.selected(List.of("Dificuldade: Impossível (voltar para Difícil)")));
		assertNull(RaidDifficulty.parse("qualquer")); assertNull(RaidDifficulty.selected(List.of("Selecione uma dificuldade")));
		assertEquals(3, RaidMenu.stage("SELECIONE UMA DIFICULDADE"));
	}
	@Test void aNewConfigurationDefaultsToHardAndSavesIt() throws Exception {
		var file = folder.resolve("options.properties"); var options = new RaidOptions(file); options.load();
		assertEquals(RaidDifficulty.HARD, options.difficulty()); assertTrue(Files.readString(file).contains("dificuldade=dificil"));
	}
	@Test void everyChoiceSurvivesReload() throws Exception {
		var file = folder.resolve("options.properties"); var options = new RaidOptions(file);
		for (RaidDifficulty value : RaidDifficulty.values()) {
			options.select(value); var restored = new RaidOptions(file); restored.load(); assertEquals(value, restored.difficulty());
		}
	}
	@Test void anInvalidConfigurationIsPreservedForDiagnosis() throws Exception {
		var file = folder.resolve("options.properties"); Files.writeString(file, "dificuldade=invalida\n");
		assertThrows(java.io.IOException.class, () -> new RaidOptions(file).load());
		assertEquals("dificuldade=invalida\n", Files.readString(file));
	}
}
