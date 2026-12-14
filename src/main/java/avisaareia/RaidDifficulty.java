package avisaareia;

import java.util.List;

enum RaidDifficulty {
	EASY("facil", "Fácil"), NORMAL("normal", "Normal"), HARD("dificil", "Difícil"), IMPOSSIBLE("impossivel", "Impossível");
	final String id, label;
	RaidDifficulty(String id, String label) { this.id = id; this.label = label; }
	static RaidDifficulty parse(String value) {
		String clean = RaidMenu.text(value);
		for (RaidDifficulty difficulty : values()) if (difficulty.id.equals(clean)) return difficulty;
		return null;
	}
	static RaidDifficulty selected(List<String> lines) {
		for (String line : lines) {
			String clean = RaidMenu.text(line);
			int start = clean.indexOf("dificuldade:");
			if (start < 0) continue;
			String value = clean.substring(start + "dificuldade:".length()).trim();
			for (RaidDifficulty difficulty : values()) if (value.matches("^" + difficulty.id + "\\b.*")) return difficulty;
		}
		return null;
	}
}
