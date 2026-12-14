package avisaareia;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

final class RaidOptions {
	private final Path file;
	private RaidDifficulty difficulty = RaidDifficulty.HARD;
	private RaidIsland island = RaidIsland.KRAKEN;
	RaidOptions(Path file) { this.file = file; }
	RaidDifficulty difficulty() { return difficulty; }
	RaidIsland island() { return island; }
	void load() throws IOException {
		if (!Files.exists(file)) { select(RaidDifficulty.HARD); return; }
		Properties values = new Properties();
		try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) { values.load(reader); }
		RaidDifficulty parsed = RaidDifficulty.parse(values.getProperty("dificuldade", "dificil"));
		if (parsed == null) throw new IOException("Dificuldade inválida em " + file);
		RaidIsland selectedIsland = RaidIsland.parse(values.getProperty("ilha", "Ilha Kraken"));
		if (selectedIsland == null) throw new IOException("Ilha invalida em " + file);
		difficulty = parsed;
		island = selectedIsland;
	}
	void select(RaidDifficulty selected) throws IOException {
		write(selected, island); difficulty = selected;
	}
	void selectIsland(RaidIsland selected) throws IOException {
		if (selected == null) throw new IOException("Nome de ilha invalido");
		write(difficulty, selected); island = selected;
	}
	private void write(RaidDifficulty selected, RaidIsland selectedIsland) throws IOException {
		Files.createDirectories(file.getParent());
		Path temp = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(temp, "# Auto Saque\ndificuldade=" + selected.id + "\nilha=" + selectedIsland.label() + "\n", StandardCharsets.UTF_8);
		try { Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
		catch (java.nio.file.AtomicMoveNotSupportedException ex) { Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING); }
	}
}
