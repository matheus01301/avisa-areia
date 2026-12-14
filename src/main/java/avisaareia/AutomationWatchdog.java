package avisaareia;

import java.nio.file.Path;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

/** Captura estado no tick; observa o relógio em outra thread, mesmo se o tick travar. */
final class AutomationWatchdog implements AutoCloseable {
	private record Snapshot(String key, String player, String instance, String mode, String reason, double x, double z, int seconds, boolean sound) {}
	record Alert(String title, String message, boolean sound) {}
	private final StallDetector detector = new StallDetector();
	private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(task -> {
		Thread thread = new Thread(task, "avisa-areia-vigia"); thread.setDaemon(true); return thread;
	});
	private volatile Snapshot snapshot;
	private volatile Consumer<Alert> sink = alert -> WindowsNotifications.show(alert.title(), alert.message(), alert.sound());
	private int previousOwner, generation;
	private Snapshot previous;
	private boolean pendingStop;
	private volatile int notices;
	void start() { executor.scheduleAtFixedRate(this::poll, 1, 1, TimeUnit.SECONDS); }
	int notices() { return notices; }
	Consumer<Alert> sink(Consumer<Alert> value) { var old = sink; sink = value; return old; }
	static boolean intentional(String reason) {
		String text = RaidMenu.text(reason);
		return text.contains("interrompid") || text.contains("manual") || text.contains("arma trocada") || text.contains("ferramenta trocada")
			|| text.contains("item selecionado") || text.contains("dificuldade alterada") || text.contains("ilha alterada") || text.contains("recompensa confirmada")
			|| text.contains("bau sem recompensa") || text.contains("bau aberto") || text.contains("iniciad");
	}
	void capture(Minecraft client, boolean enabled, int seconds, boolean sound) {
		int owner = AvisaAreia.raidLoop().isActive() ? 3 : AvisaAreia.autoMiner().isActive() ? 1 : AvisaAreia.autoSaque().isActive() ? 2 : 0;
		boolean manualMenu = client.isWindowActive() && (client.screen instanceof net.minecraft.client.gui.screens.PauseScreen
			|| client.screen instanceof net.minecraft.client.gui.screens.TitleScreen
			|| client.screen instanceof net.minecraft.client.gui.screens.ChatScreen
			|| client.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen);
		if (!enabled || manualMenu) { clear(); return; }
		if (owner != 0) {
			pendingStop = false;
			if (owner != previousOwner) generation++;
			previousOwner = owner;
			if (client.player == null || client.level == null) { snapshot = null; return; }
			Path directory = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir();
			String mode = owner == 1 ? "Automina" : "Saque";
			previous = new Snapshot(owner + ":" + generation, client.player.getName().getString(), directory.getFileName().toString(), mode, "",
				client.player.getX(), client.player.getZ(), seconds, sound);
			snapshot = owner == 3 && !AvisaAreia.autoSaque().isActive() ? null : previous;
		} else {
			if (previousOwner != 0 && previous != null) {
				String reason = previousOwner == 1 ? AvisaAreia.autoMiner().lastStopReason()
					: previousOwner == 3 ? AvisaAreia.raidLoop().lastStopReason() : AvisaAreia.autoSaque().lastStopReason();
				previousOwner = 0;
				if (intentional(reason)) { clear(); return; }
				pendingStop = true;
				previous = new Snapshot(previous.key(), previous.player(), previous.instance(), previous.mode(), reason, previous.x(), previous.z(), seconds, sound);
			}
			if (pendingStop && AutoSaque.manualControl(client)) { clear(); return; }
			snapshot = pendingStop ? previous : null;
		}
	}
	private void clear() { snapshot = null; previous = null; previousOwner = 0; pendingStop = false; generation++; }
	private void poll() {
		try {
			Snapshot current = snapshot;
			boolean alert = detector.sample(System.nanoTime(), TimeUnit.SECONDS.toNanos(current == null ? 20 : current.seconds()),
				current == null ? null : current.key(), current == null ? 0 : current.x(), current == null ? 0 : current.z());
			if (!alert || current == null) return;
			String reason = current.reason().isBlank() ? "Sem sair do mesmo local há " + current.seconds() + " segundos. Pode estar enganchado."
				: "A automação parou: " + current.reason() + ".";
			String title = "Avisa Areia: " + current.mode() + " · " + current.player();
			String message = reason + "\nInstância: " + current.instance();
			notices++; sink.accept(new Alert(title, message, current.sound()));
			AvisaAreia.discord().notice(title, message);
			AvisaAreia.LOGGER.info("[vigia] {}: {}", current.mode(), reason);
		} catch (RuntimeException error) { AvisaAreia.LOGGER.warn("Falha no vigia da automação", error); }
	}
	@Override public void close() { snapshot = null; executor.shutdownNow(); }
}
