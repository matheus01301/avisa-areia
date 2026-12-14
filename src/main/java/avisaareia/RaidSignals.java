package avisaareia;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Interpreta somente textos que o servidor já enviou ao cliente. */
final class RaidSignals {
	private static final Pattern REMAINING = Pattern.compile("mobs?\\s*restantes?\\s*:?\\s*(\\d+)");
	record Status(boolean inRaid, boolean followPath, int remaining) {}
	record Charge(int current, int capacity) {}
	static int wave(List<String> lines) {
		var pattern = Pattern.compile("\\bonda\\s*:?\\s*(\\d+)\\s*/\\s*\\d+");
		for (String line : lines) { var match = pattern.matcher(RaidMenu.text(line)); if (match.find()) return Integer.parseInt(match.group(1)); }
		return -1;
	}
	private static final Pattern SOULS = Pattern.compile("^almas\\s*:\\s*(\\d+)\\s*/\\s*(\\d+)\\b.*");
	static Charge charge(List<String> lines) {
		for (String line : lines) {
			String value = RaidMenu.text(line).replaceAll("[^\\p{L}\\p{N}/: ]", "").trim();
			var match = SOULS.matcher(value);
			if (match.matches()) {
				int current = Integer.parseInt(match.group(1)), capacity = Integer.parseInt(match.group(2));
				if (capacity > 0 && current <= capacity) return new Charge(current, capacity);
			}
		}
		return null;
	}

	static String plain(String value) {
		return Normalizer.normalize(value.replaceAll("§.", ""), Normalizer.Form.NFD)
			.replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
	}

	static Status read(List<String> lines) {
		boolean raid = false, follow = false;
		int remaining = -1;
		for (String line : lines) {
			String text = plain(line);
			if (text.startsWith("ilha ") || text.startsWith("cidade: ilha ") || rewardMarker(text)) raid = true;
			if (text.contains("siga o caminho")) { raid = true; follow = true; }
			if (text.contains("derrote os mobs") || text.matches(".*onda\\s*:\\s*\\d+.*")) raid = true;
			var match = REMAINING.matcher(text);
			if (match.find()) { raid = true; remaining = Integer.parseInt(match.group(1)); }
		}
		return new Status(raid, follow, remaining);
	}

	static boolean rewardMarker(String text) {
		String normalized = plain(text);
		return (normalized.contains("colete") || normalized.contains("bau")) && normalized.contains("recompensa");
	}
	static boolean rewardStored(String text) { return RaidMenu.text(text).matches("colete em /saque na secao de recompensas[.!]?"); }

	static boolean rewardReceived(String text) {
		String normalized = plain(text);
		return normalized.equals("recompensa") || normalized.equals("recompensa!") || normalized.startsWith("voce encontrou ")
			|| normalized.startsWith("recompensa coletada") || normalized.startsWith("recompensa recebida");
	}
	static boolean emptyReward(String text) {
		String value = plain(text).replaceAll("[\\p{Co}\\p{Cf}]", "").replaceFirst("^[^\\p{L}\\p{N}]+", "").trim();
		return value.matches("azar\\b.*") || value.startsWith("que azar") || value.startsWith("bau vazio")
			|| value.startsWith("nenhuma recompensa") || value.startsWith("sem recompensa")
			|| value.startsWith("voce nao ganhou") || value.startsWith("voce nao encontrou")
			|| value.startsWith("nao foi dessa vez") || value.startsWith("nao foi desta vez");
	}
	static boolean defeat(String text) {
		String value = RaidMenu.text(text).replaceAll("[\\p{Co}\\p{Cf}]", "").replaceFirst("^[^\\p{L}\\p{N}]+", "").trim();
		return value.matches("(?:derrota|voce foi derrotado|voce foi derrotada|saque fracassado)(?:[!:.\\s].*)?");
	}
}
