package avisaareia;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Linhas do achados.csv e o resumo de onde a areia aparece.
 *
 * Não depende do Minecraft, para dar para testar sem abrir o jogo.
 */
public final class SandLog {
	public static final String HEADER = "data,servidor,mundo,x,y,z,bloco,bioma,como";
	/** Faixas de altura do resumo: 0-7, 8-15... */
	public static final int BAND = 8;

	public record Find(String date, String server, String world, int x, int y, int z, String block, String biome, String how) {
		public String toCsv() {
			return String.join(",", date, clean(server), clean(world), String.valueOf(x), String.valueOf(y), String.valueOf(z),
				clean(block), clean(biome), clean(how));
		}

		/** Mesmo bloco no mesmo mundo: achado repetido (voltou ao lugar, relogou). */
		String place() {
			return server + "|" + world + "|" + x + "|" + y + "|" + z;
		}
	}

	private SandLog() {
	}

	private static String clean(String value) {
		return value.replace(",", ";").replace("\n", " ");
	}

	/** null para o cabeçalho e linhas estragadas. */
	public static Find parse(String line) {
		String[] parts = line.split(",", -1);
		if (parts.length != 9 || parts[0].equals("data")) {
			return null;
		}
		try {
			return new Find(parts[0], parts[1], parts[2], Integer.parseInt(parts[3]), Integer.parseInt(parts[4]),
				Integer.parseInt(parts[5]), parts[6], parts[7], parts[8]);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** Linhas para o chat: total, melhores faixas de altura e biomas. */
	public static List<String> summarize(List<Find> finds, String server) {
		Set<String> seen = new LinkedHashSet<>();
		List<Find> unique = new ArrayList<>();
		for (Find find : finds) {
			if ((server == null || find.server().equals(server)) && seen.add(find.place())) {
				unique.add(find);
			}
		}
		List<String> lines = new ArrayList<>();
		if (unique.isEmpty()) {
			lines.add("Nenhuma areia anotada ainda" + (server == null ? "." : " em " + server + "."));
			return lines;
		}
		lines.add(unique.size() + " areias anotadas" + (server == null ? "" : " em " + server) + ".");

		Map<Integer, Integer> bands = new TreeMap<>();
		Map<String, Integer> biomes = new LinkedHashMap<>();
		for (Find find : unique) {
			bands.merge(Math.floorDiv(find.y(), BAND), 1, Integer::sum);
			biomes.merge(find.biome(), 1, Integer::sum);
		}
		lines.add("Alturas com mais areia:");
		top(bands, 5).forEach(entry -> lines.add(String.format(Locale.ROOT, "  Y %d a %d: %d (%d%%)",
			entry.getKey() * BAND, entry.getKey() * BAND + BAND - 1, entry.getValue(), percent(entry.getValue(), unique.size()))));
		lines.add("Biomas com mais areia:");
		top(biomes, 5).forEach(entry -> lines.add(String.format(Locale.ROOT, "  %s: %d (%d%%)",
			entry.getKey(), entry.getValue(), percent(entry.getValue(), unique.size()))));
		return lines;
	}

	private static <K> List<Map.Entry<K, Integer>> top(Map<K, Integer> counts, int limit) {
		return counts.entrySet().stream()
			.sorted(Map.Entry.<K, Integer>comparingByValue(Comparator.reverseOrder()))
			.limit(limit)
			.toList();
	}

	private static int percent(int part, int total) {
		return Math.round(100f * part / total);
	}
}
