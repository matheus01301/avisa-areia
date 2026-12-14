package avisaareia;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;

/** Ponte local para um único bot. Rede e token ficam fora dos processos Minecraft. */
final class DiscordControl implements AutoCloseable {
	private static final Gson JSON = new Gson();
	private record Status(String version, String bootId, long pid, long heartbeat, String instance, String player, String server,
		boolean connected, boolean mining, boolean raiding, boolean loop, boolean rejoining, String rejoinStatus, boolean attentionPaused, String attentionReason, String status, String difficulty,
		int rounds, int defeats, int sand, int rewards, int emptyRewards, Map<String, Integer> rewardTotals, String island) {}
	private record Reply(String id, boolean ok, String message, long at) {}
	private record Notice(String id, long at, String title, String message, String image) {}
	private final String boot = UUID.randomUUID().toString();
	private final Path directory = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("avisa-areia/discord");
	private final Set<String> inFlight = ConcurrentHashMap.newKeySet();
	private final ConcurrentLinkedQueue<Reply> replies = new ConcurrentLinkedQueue<>();
	private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(task -> {
		Thread thread = new Thread(task, "avisa-areia-discord-local"); thread.setDaemon(true); return thread;
	});
	private volatile Status snapshot;
	private volatile Notice notice;
	private volatile boolean enabled;
	private long capturedAt, writtenAt;
	private String noticeWritten = "";
	private boolean botChecked;
	String bootId() { return boot; }
	Path directory() { return directory; }
	void start(boolean value) {
		if (!value || enabled) return;
		enabled = true;
		executor.scheduleWithFixedDelay(this::exchange, 0, 500, TimeUnit.MILLISECONDS);
	}
	void notice(String title, String message) {
		notice(title, message, "");
	}
	void notice(String title, String message, String image) { if (enabled) notice = new Notice(UUID.randomUUID().toString(), System.currentTimeMillis(), title, message, image); }
	void capture(Minecraft client) {
		if (!enabled) return;
		long now = System.currentTimeMillis(); if (now - capturedAt < 1000) return; capturedAt = now;
		boolean connected = client.player != null && client.level != null && client.getConnection() != null;
		var reward = AvisaAreia.raidRewards();
		snapshot = new Status(net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("avisaareia").orElseThrow().getMetadata().getVersion().getFriendlyString(),
			boot, ProcessHandle.current().pid(), now, directory.getParent().getParent().getFileName().toString(),
			connected ? client.player.getName().getString() : "", connected && client.getCurrentServer() != null ? client.getCurrentServer().ip : "",
			connected, AvisaAreia.autoMiner().isActive(), AvisaAreia.autoSaque().isActive(), AvisaAreia.raidLoop().isActive(), AvisaAreia.rejoin().isActive(), AvisaAreia.rejoin().status(),
			AvisaAreia.attention().isPaused(), AvisaAreia.attention().state().reason(),
			AvisaAreia.attention().isPaused() ? AvisaAreia.attention().status() : AvisaAreia.rejoin().isActive() ? AvisaAreia.rejoin().status() : AvisaAreia.autoMiner().isActive() ? AvisaAreia.autoMiner().status() : AvisaAreia.raidLoop().status(),
			AvisaAreia.raidOptions().difficulty().id, AvisaAreia.raidLoop().rounds(), AvisaAreia.raidLoop().defeats(),
			AvisaAreia.sessionCount(), reward.total(), reward.emptyCount(), reward.totals(), AvisaAreia.raidOptions().island().label());
	}
	private void exchange() {
		try {
			if (!botChecked) { botChecked = true; startBot(); }
			Files.createDirectories(directory.resolve("commands")); Files.createDirectories(directory.resolve("replies"));
			Status current = snapshot;
			if (current != null && current.heartbeat() != writtenAt) { write(directory.resolve("status.json"), current); writtenAt = current.heartbeat(); }
			Notice last = notice;
			if (last != null && !last.id().equals(noticeWritten)) { write(directory.resolve("last-alert.json"), last); noticeWritten = last.id(); }
			for (Reply reply; (reply = replies.peek()) != null;) {
				write(directory.resolve("replies").resolve(reply.id() + ".json"), reply);
				Files.deleteIfExists(directory.resolve("commands").resolve(reply.id() + ".json"));
				replies.poll(); inFlight.remove(reply.id());
			}
			try (var files = Files.list(directory.resolve("commands"))) {
				for (Path file : files.filter(path -> path.getFileName().toString().matches("[a-f0-9-]{36}\\.json")).sorted().limit(10).toList()) {
					String id = file.getFileName().toString().replace(".json", "");
					if (Files.exists(directory.resolve("replies").resolve(id + ".json"))) { Files.deleteIfExists(file); continue; }
					if (!inFlight.add(id)) continue;
					try {
						if (Files.size(file) > 16384) throw new IOException("Pedido muito grande");
						var request = JSON.fromJson(Files.readString(file), DiscordProtocol.Request.class);
						if (request == null || !id.equals(request.id())) throw new IOException("ID inconsistente");
						Minecraft.getInstance().execute(() -> run(request));
					} catch (IOException | RuntimeException error) { replies.add(new Reply(id, false, "Pedido inválido.", System.currentTimeMillis())); }
				}
			}
		} catch (IOException | RuntimeException error) { AvisaAreia.LOGGER.warn("Falha na ponte local do Discord: {}", error.getClass().getSimpleName()); }
	}
	private static void startBot() throws IOException {
		if (net.fabricmc.loader.api.FabricLoader.getInstance().isDevelopmentEnvironment() || System.getenv("APPDATA") == null) return;
		Path root = Path.of(System.getenv("APPDATA"), "AvisaAreiaDiscord");
		Path executable = root.resolve(".venv/Scripts/pythonw.exe"), application = root.resolve("app/bot.py");
		if (!Files.exists(root.resolve("autostart.enabled")) || !Files.exists(executable) || !Files.exists(application)) return;
		new ProcessBuilder(executable.toString(), application.toString(), "--config", root.resolve("config.json").toString())
			.directory(root.toFile()).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
	}
	private void run(DiscordProtocol.Request request) {
		String problem = DiscordProtocol.validate(request, boot, System.currentTimeMillis());
		if (problem != null) { replies.add(new Reply(request.id(), false, problem, System.currentTimeMillis())); return; }
		Minecraft client = Minecraft.getInstance();
		boolean ok = true; String message;
		try {
			if (request.action().equals("parar")) {
				AvisaAreia.rejoin().cancel("interrompido por voce pelo Discord");
				AvisaAreia.raidLoop().stop("interrompido por você pelo Discord"); AvisaAreia.autoSaque().stop("interrompido por você pelo Discord");
				message = "Saque parado.";
			} else if (request.action().equals("ilha")) { ok = AvisaAreia.setRaidIsland(request.value()) == 1; message = ok ? "Ilha salva: " + AvisaAreia.raidOptions().island().label() + ". Use /saque iniciar quando quiser jogar." : "Nao consegui salvar a ilha."; }
			else if (request.action().equals("retomar")) { message = AvisaAreia.attention().resume(client); ok = !AvisaAreia.attention().isPaused(); }
			else if (request.action().equals("rejoin")) { message = AvisaAreia.rejoin().start(client); ok = AvisaAreia.rejoin().isActive(); }
			else if (request.action().equals("desconectar")) { AvisaAreia.rejoin().disconnect(client); message = "Desconectado; automacoes paradas. O Minecraft permanece aberto."; }
			else if (request.action().equals("status")) message = AvisaAreia.attention().isPaused() ? AvisaAreia.attention().status() : AvisaAreia.rejoin().isActive() ? AvisaAreia.rejoin().status() : AvisaAreia.raidLoop().status();
			else if (AvisaAreia.attention().isPaused()) { ok = false; message = "Automacoes pausadas por contato. Revise o alerta e use /controle retomar no Discord."; }
			else if (AvisaAreia.rejoin().isActive()) { ok = false; message = "Aguarde o rejoin ou use /saque parar para cancela-lo."; }
			else if (AvisaAreia.raidLoop().isActive() || AvisaAreia.autoSaque().isActive()) message = "O Saque já está ativo.";
			else if (client.player == null || client.level == null || client.getConnection() == null) { ok = false; message = "Entre no servidor nesta instância do Minecraft."; }
			else if (!client.player.isAlive()) { ok = false; message = "O personagem precisa estar vivo para iniciar."; }
			else if (AutoSaque.manualControl(client)) { ok = false; message = "Há controles manuais em uso; tente novamente depois."; }
			else {
				if (client.screen instanceof PauseScreen) client.setScreen(null);
				AvisaAreia.raidLoop().start(); ok = AvisaAreia.raidLoop().isActive();
				message = ok ? "Ciclo de Saque iniciado." : "Não foi possível iniciar. Feche menus manuais e verifique a tela do jogo.";
			}
		} catch (RuntimeException error) { ok = false; message = "O cliente não conseguiu executar a ação."; }
		replies.add(new Reply(request.id(), ok, message, System.currentTimeMillis())); capturedAt = 0; capture(client);
	}
	private static void write(Path path, Object value) throws IOException {
		Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
		Files.writeString(temporary, JSON.toJson(value), StandardCharsets.UTF_8);
		try { Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
		catch (java.nio.file.AtomicMoveNotSupportedException error) { Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING); }
	}
	@Override public void close() { enabled = false; executor.shutdownNow(); }
}
