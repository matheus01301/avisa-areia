package avisaareia;

import com.google.gson.Gson;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.zip.GZIPOutputStream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;

/** Captura a geometria carregada; ar e trechos desconhecidos permanecem distintos. */
final class RaidArenaCapture {
	record Bounds(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {}
	record Cell(int x, int y, int z, int state) {}
	record Snapshot(int format, String island, long startedAt, long completedAt, Bounds bounds, List<String> palette,
		List<String> missingChunks, List<Cell> blocks, String airRule) {}
	private ClientLevel level;
	private Bounds bounds;
	private int nextX;
	private long started;
	private boolean active, completed;
	private final Map<String,Integer> palette = new LinkedHashMap<>();
	private final Set<String> missing = new TreeSet<>();
	private final List<Cell> blocks = new ArrayList<>();
	void request(Minecraft client, BlockPos anchor) {
		if (active || (completed && level == client.level)) return;
		level = client.level; completed = false; active = true; started = System.currentTimeMillis();
		bounds = new Bounds(anchor.getX()-48, anchor.getY()-12, anchor.getZ()-48, anchor.getX()+48, anchor.getY()+24, anchor.getZ()+48);
		nextX = bounds.minX(); palette.clear(); missing.clear(); blocks.clear();
		AvisaAreia.LOGGER.info("[saque mapa] iniciando captura do Pantanal: {}", bounds);
	}
	void tick(Minecraft client) {
		if (!active) return;
		if (client.level != level || client.player == null || client.player.getY() < bounds.minY() || client.player.getY() > bounds.maxY()
			|| client.player.getX() < bounds.minX() || client.player.getX() > bounds.maxX() || client.player.getZ() < bounds.minZ() || client.player.getZ() > bounds.maxZ()) {
			active = false; AvisaAreia.LOGGER.info("[saque mapa] captura cancelada: jogador deixou a regiao"); return;
		}
		// Leitura somente na thread do jogo; gravação comprimida fica em outra thread.
		for (int columns = 0; columns < 3 && nextX <= bounds.maxX(); columns++, nextX++) {
			for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
				if (!level.hasChunkAt(new BlockPos(nextX, bounds.minY(), z))) { missing.add((nextX >> 4) + "," + (z >> 4)); continue; }
				for (int y = bounds.minY(); y <= bounds.maxY(); y++) {
					var state = level.getBlockState(new BlockPos(nextX,y,z));
					if (state.isAir()) continue;
					String name = state.toString(); int id = palette.computeIfAbsent(name, key -> palette.size());
					blocks.add(new Cell(nextX,y,z,id));
				}
			}
		}
		if (nextX <= bounds.maxX()) return;
		active = false; completed = missing.isEmpty();
		var snapshot = new Snapshot(1, "Ilha Pantanal", started, System.currentTimeMillis(), bounds, List.copyOf(palette.keySet()), List.copyOf(missing), List.copyOf(blocks),
			"Within bounds, an omitted cell is air only when its chunk is not listed in missingChunks. Outside bounds is unknown.");
		palette.clear(); missing.clear(); blocks.clear();
		CompletableFuture.runAsync(() -> {
			try {
				Path dir = FabricLoader.getInstance().getGameDir().resolve("avisa-areia/saque/mapas"); Files.createDirectories(dir);
				Path pending = dir.resolve("ilha-pantanal.json.gz.pending"), target = dir.resolve("ilha-pantanal.json.gz");
				try (var out = new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(pending)), StandardCharsets.UTF_8)) { new Gson().toJson(snapshot,out); }
				Files.move(pending,target,StandardCopyOption.REPLACE_EXISTING);
				AvisaAreia.LOGGER.info("[saque mapa] captura gravada: {} blocos; {} chunks desconhecidos", snapshot.blocks().size(),snapshot.missingChunks().size());
			} catch (IOException e) { AvisaAreia.LOGGER.warn("Falha ao gravar mapa da arena",e); }
		});
	}
}
