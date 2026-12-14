package avisaareia;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Histórico persistente das confirmações e descrições realmente recebidas. */
final class RaidRewards {
	private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
	static final String UNKNOWN = "Recompensa confirmada (sem descrição)";
	static final String STORED_UNKNOWN = "Recompensa armazenada no /saque (sem descricao)";
	private static final class Saved {
		Map<String, Map<String, Integer>> servers = new LinkedHashMap<>();
		Map<String, Integer> emptyRolls = new LinkedHashMap<>();
	}
	private final Path file;
	private Saved saved = new Saved();
	private String server = "", pendingServer, pendingDescription;
	private long pendingAt;
	private boolean pending;
	private boolean pendingEmpty;

	RaidRewards(Path file) { this.file = file; }
	void load() throws IOException {
		if (!Files.exists(file)) return;
		try {
			Saved data = JSON.fromJson(Files.readString(file), Saved.class);
			if (data == null || data.servers == null) throw new IllegalArgumentException("Histórico inválido");
			saved = data;
			if (saved.emptyRolls == null) saved.emptyRolls = new LinkedHashMap<>();
		} catch (RuntimeException ex) { throw new IOException("Não foi possível ler o histórico de recompensas", ex); }
	}
	void server(String value) { server = value; }
	int total() { return saved.servers.getOrDefault(server, Map.of()).values().stream().mapToInt(Integer::intValue).sum(); }
	int emptyCount() { return saved.emptyRolls.getOrDefault(server, 0); }
	Map<String, Integer> totals() { return new LinkedHashMap<>(saved.servers.getOrDefault(server, Map.of())); }
	List<String> lines() {
		List<String> result = new ArrayList<>();
		for (var entry : saved.servers.getOrDefault(server, Map.of()).entrySet()) result.add(entry.getValue() + "× " + entry.getKey());
		return result;
	}
	boolean receive(String text, boolean expected, long now) throws IOException {
		if (RaidSignals.emptyReward(text)) return receiveEmpty(expected, now);
		String plain = RaidSignals.plain(text);
		boolean detail = plain.startsWith("voce encontrou ");
		boolean stored = RaidSignals.rewardStored(text);
		boolean title = stored || plain.equals("recompensa!") || plain.equals("recompensa")
			|| plain.startsWith("recompensa coletada") || plain.startsWith("recompensa recebida");
		if (!detail && !title) return false;
		boolean same = pending && now - pendingAt <= 3500 && server.equals(pendingServer);
		if (!expected && !same) return false;
		if (same && pendingEmpty) return false;
		if (!same) {
			pending = true; pendingEmpty = false; pendingAt = now; pendingServer = server; pendingDescription = stored ? STORED_UNKNOWN : UNKNOWN;
			saved.servers.computeIfAbsent(server, key -> new LinkedHashMap<>()).merge(pendingDescription, 1, Integer::sum);
		}
		if (detail) {
			String description = text.replaceAll("§.", "").replaceFirst("(?iu)^voc[eê] encontrou\\s+", "").trim();
			if (!description.equals(pendingDescription)) {
				var totals = saved.servers.get(server);
				totals.computeIfPresent(pendingDescription, (key, value) -> value <= 1 ? null : value - 1);
				totals.merge(description, 1, Integer::sum); pendingDescription = description;
			}
		}
		save();
		return true;
	}
	private boolean receiveEmpty(boolean expected, long now) throws IOException {
		boolean same = pending && now - pendingAt <= 3500 && server.equals(pendingServer);
		if (!expected && !same) return false;
		if (same && pendingEmpty) return false;
		if (same && !UNKNOWN.equals(pendingDescription)) return false;
		if (same) {
			var totals = saved.servers.getOrDefault(server, new LinkedHashMap<>());
			totals.computeIfPresent(UNKNOWN, (key, value) -> value <= 1 ? null : value - 1);
		}
		pending = pendingEmpty = true; pendingAt = now; pendingServer = server; pendingDescription = null;
		saved.emptyRolls.merge(server, 1, Integer::sum); save(); return true;
	}
	private void save() throws IOException {
		Files.createDirectories(file.getParent());
		Path temp = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(temp, JSON.toJson(saved), StandardCharsets.UTF_8);
		try { Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
		catch (java.nio.file.AtomicMoveNotSupportedException ex) { Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING); }
	}
}
