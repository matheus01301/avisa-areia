package avisaareia;

import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/** Pausa persistente: eventos do servidor nunca liberam a automacao. */
final class AttentionGuard {
	record State(boolean paused, String reason, String message, String mode, long at) {}
	private static final Gson JSON = new Gson();
	private final Path file = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("avisa-areia/attention.json");
	private State state = new State(false, "", "", "", 0);
	private Object level, connection;
	private long stableSince, expectedAt, lastReminder;
	private String image;
	private int captureTicks;
	private BiConsumer<String, String> windows = AvisaAreia::attentionNotification;
	BiConsumer<String, String> windowsForTest(BiConsumer<String, String> sink) { var previous = windows; windows = sink; return previous; }
	State state() { return state; }
	boolean isPaused() { return state.paused(); }
	String status() { return isPaused() ? "Automacoes pausadas: " + state.reason() + " · /controle retomar no Discord" : "Monitoramento de contato ativo"; }
	void load() {
		try { if (Files.exists(file)) {
			if (Files.size(file) > 8192) throw new java.io.IOException();
			var saved = JSON.fromJson(Files.readString(file), State.class);
			if (saved == null || saved.reason() == null || saved.message() == null || !java.util.Set.of("", "nenhum", "saque", "areia", "rejoin").contains(saved.mode())) throw new java.io.IOException();
			state = saved;
		} }
		catch (Exception error) { state = new State(true, "Verifique o arquivo local da pausa", "", "nenhum", System.currentTimeMillis()); }
	}
	private void save(State value) throws java.io.IOException {
		Files.createDirectories(file.getParent()); Path pending = file.resolveSibling("attention.json.tmp");
		Files.writeString(pending, JSON.toJson(value)); Files.move(pending, file, StandardCopyOption.REPLACE_EXISTING);
	}
	boolean allowStart() {
		if (!isPaused()) return true;
		long now = System.currentTimeMillis();
		if (now - lastReminder > 3000 && Minecraft.getInstance().player != null) {
			lastReminder = now; Minecraft.getInstance().player.displayClientMessage(Component.literal(status()), false);
		}
		return false;
	}
	void onChat(Component message, boolean own, boolean system) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || message == null || isPaused()) return;
		if (system && message.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents translated
			&& AttentionSignals.routineTranslation(translated.getKey())) return;
		String reason = AttentionSignals.reason(message.getString(), client.player.getName().getString(), own, system);
		if (reason != null) pause(reason, message.getString());
	}
	void onServerPosition(Vec3 from, Vec3 to) {
		Minecraft client = Minecraft.getInstance(); long now = System.currentTimeMillis();
		if (isPaused() || !AvisaAreia.isAutomationActive() || client.level != level || client.getConnection() != connection
			|| now - stableSince < 3000 || now - expectedAt < 3000) return;
		if (AttentionSignals.unexpectedMove(RaidNavigation.horizontal(from, to), to.y - from.y, expectedTransfer()))
			pause("Deslocamento inesperado pelo servidor", "Posicao: " + coordinates(from) + " → " + coordinates(to) + ". Verifique a tela antes de retomar.");
	}
	private static String coordinates(Vec3 v) { return String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f", v.x, v.y, v.z); }
	private static boolean expectedTransfer() { return AvisaAreia.rejoin().isActive() || AvisaAreia.raidLoop().expectsTransfer(); }
	void tick(Minecraft client) {
		long now = System.currentTimeMillis();
		if (client.level != level || client.getConnection() != connection) { level = client.level; connection = client.getConnection(); stableSince = now; }
		if (expectedTransfer()) expectedAt = now;
		if (!isPaused()) return;
		stop();
		if (captureTicks > 0 && --captureTicks == 0) {
			try { Screenshot.grab(client.gameDirectory, Path.of(image).getFileName().toString(), client.getMainRenderTarget(), 1,
				message -> AvisaAreia.LOGGER.info("[atencao] captura do jogo processada")); }
			catch (RuntimeException error) { AvisaAreia.LOGGER.warn("[atencao] captura indisponivel: {}", error.getClass().getSimpleName()); }
		}
	}
	void pause(String reason, String message) {
		if (isPaused()) return;
		String mode = AvisaAreia.rejoin().isActive() ? "rejoin" : AvisaAreia.autoMiner().isActive() ? "areia"
			: AvisaAreia.raidLoop().isActive() || AvisaAreia.autoSaque().isActive() ? "saque" : "nenhum";
		String excerpt = message.substring(0, Math.min(1400, message.length()));
		state = new State(true, reason, excerpt, mode, System.currentTimeMillis());
		try { save(state); } catch (java.io.IOException error) { AvisaAreia.LOGGER.warn("[atencao] pausa mantida em memoria; falha ao salvar"); }
		stop();
		String nick = Minecraft.getInstance().player == null ? "" : Minecraft.getInstance().player.getName().getString();
		String title = "Avisa Areia: automacoes pausadas · " + nick;
		String details = reason + "\n" + excerpt + "\nRevise o contato e use /controle retomar para liberar. Nao havera reinicio automatico.";
		image = "screenshots/avisa-atencao-" + UUID.randomUUID() + ".png"; captureTicks = 2;
		AvisaAreia.discord().notice(title, details, image);
		windows.accept(title, reason + "\nVerifique o Discord e a tela do Minecraft.");
		AvisaAreia.LOGGER.info("[atencao] automacoes pausadas: {}", reason);
	}
	private static void stop() {
		AvisaAreia.rejoin().cancel("interrompido por alerta de contato");
		AvisaAreia.raidLoop().stop("interrompido por alerta de contato");
		AvisaAreia.autoSaque().stop("interrompido por alerta de contato");
		AvisaAreia.autoMiner().stop("interrompido por alerta de contato");
	}
	String resume(Minecraft client) {
		if (!isPaused()) return "Nao ha pausa de contato pendente.";
		if (AutoSaque.manualControl(client)) return "Ha controles manuais em uso. A pausa continua ativa.";
		if (client.screen != null && !(client.screen instanceof PauseScreen)
			&& !(client.screen instanceof net.minecraft.client.gui.screens.DeathScreen)
			&& !(client.screen instanceof net.minecraft.client.gui.screens.DisconnectedScreen)
			&& !(client.screen instanceof net.minecraft.client.gui.screens.TitleScreen)) return "Feche o menu manual antes de retomar. A pausa continua ativa.";
		State previous = state;
		State cleared = new State(false, "", "", "", System.currentTimeMillis());
		try { save(cleared); } catch (java.io.IOException error) { return "Nao consegui salvar a liberacao. A pausa continua ativa."; }
		state = cleared; captureTicks = 0; stableSince = expectedAt = System.currentTimeMillis();
		if (client.screen instanceof PauseScreen) client.setScreen(null);
		if (previous.mode().equals("rejoin") || (previous.mode().equals("saque") && (client.player == null || !client.player.isAlive()))) return AvisaAreia.rejoin().start(client);
		if (previous.mode().equals("saque")) { AvisaAreia.raidLoop().start(); return AvisaAreia.raidLoop().isActive() ? "Pausa liberada; ciclo de Saque retomado." : "Pausa liberada. Verifique o jogo antes de iniciar o Saque."; }
		if (previous.mode().equals("areia")) { if (client.player != null && client.player.isAlive()) AvisaAreia.autoMiner().start(); return AvisaAreia.autoMiner().isActive() ? "Pausa liberada; automina retomada." : "Pausa liberada. Entre na mina e segure a picareta para iniciar."; }
		return "Pausa liberada. Escolha a automacao que deseja iniciar.";
	}
}
