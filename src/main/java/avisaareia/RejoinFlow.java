package avisaareia;

import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Items;

/** Reconecta somente ao destino local configurado, sem mouse ou teclado do Windows. */
final class RejoinFlow {
	private enum Phase { DISCONNECT, CONNECT, LOGIN, COMPASS, MENU, TARGET, RESUME }
	private Phase phase;
	private RejoinSettings settings;
	private long since;
	private int stable, compassUses;
	private boolean sentLogin;
	private String seen = "", lastStatus = "Rejoin: desligado";
	private Path configOverride;
	void configForTest(Path file) { configOverride = file; }
	boolean isActive() { return phase != null; }
	String status() { return lastStatus; }
	private Path configFile() {
		return configOverride != null ? configOverride : Path.of(System.getenv("APPDATA"), "AvisaAreiaDiscord", "rejoin.json");
	}
	String start(Minecraft client) {
		if (!AvisaAreia.automationAllowed()) return "Automacoes pausadas por contato. Revise o alerta e use /controle retomar no Discord.";
		if (isActive()) return "O rejoin ja esta em andamento.";
		try { settings = RejoinSettings.load(configFile()); }
		catch (Exception error) { return "Configure o login e o servidor no arquivo local rejoin.json antes de reconectar."; }
		if (client.hasSingleplayerServer()) return "Saia do mundo de um jogador antes de usar o rejoin.";
		stopAutomation(); abortConnecting(client); sentLogin = false; compassUses = 0; seen = "";
		enter(Phase.DISCONNECT, "desconectando");
		if (client.getConnection() != null || client.level != null) client.disconnectFromWorld(Component.literal("Rejoin solicitado pelo Discord"));
		return "Rejoin iniciado. Vou conectar, fazer login, selecionar RankUP e retomar o Saque. A conclusao sera confirmada separadamente.";
	}
	void disconnect(Minecraft client) {
		cancel("desconectado por voce pelo Discord"); stopAutomation();
		abortConnecting(client);
		if (client.getConnection() != null || client.level != null) client.disconnectFromWorld(Component.literal("Desconectado pelo Discord"));
		lastStatus = "Servidor: desconectado pelo Discord";
	}
	void cancel(String reason) {
		if (!isActive()) return;
		stopAutomation();
		abortConnecting(Minecraft.getInstance());
		phase = null; settings = null; lastStatus = "Rejoin interrompido: " + reason;
		AvisaAreia.discord().notice("Rejoin interrompido", reason);
	}
	private static void stopAutomation() {
		AvisaAreia.raidLoop().stop("interrompido por voce pelo Discord");
		AvisaAreia.autoSaque().stop("interrompido por voce pelo Discord");
		AvisaAreia.autoMiner().stop("interrompido por voce pelo Discord");
	}
	private void enter(Phase next, String message) {
		phase = next; since = System.currentTimeMillis(); stable = 0; lastStatus = "Rejoin: " + message;
		AvisaAreia.LOGGER.info("[rejoin] {}", message);
	}
	private void fail(String message) {
		stopAutomation(); abortConnecting(Minecraft.getInstance()); phase = null; settings = null; lastStatus = "Rejoin falhou: " + message;
		AvisaAreia.LOGGER.warn("[rejoin] {}", message);
		AvisaAreia.discord().notice("Rejoin nao concluido", message);
	}
	private static void abortConnecting(Minecraft client) {
		if (!(client.screen instanceof ConnectScreen screen)) return;
		// Usa o cancelamento nativo: encerra tambem o canal que ainda esta abrindo.
		for (var child : screen.children()) if (child instanceof net.minecraft.client.gui.components.Button button
			&& button.getMessage().equals(net.minecraft.network.chat.CommonComponents.GUI_CANCEL)) {
			button.onPress(new net.minecraft.client.input.KeyEvent(256, 0, 0)); return;
		}
	}
	void onMessage(Component message) {
		if (!isActive() || !sentLogin || phase == Phase.RESUME || message == null) return;
		String text = RaidMenu.text(message.getString());
		if (text.contains("senha incorreta") || text.contains("senha errada") || text.contains("wrong password")
			|| text.contains("incorrect password") || text.contains("conta nao registrada")) fail("O servidor recusou o login. Verifique a configuracao local.");
	}
	void tick(Minecraft client) {
		try { advance(client); }
		catch (RuntimeException error) { fail("O cliente nao conseguiu concluir a etapa atual."); }
	}
	private void advance(Minecraft client) {
		if (!isActive()) return;
		long elapsed = System.currentTimeMillis() - since;
		if (elapsed > (phase == Phase.CONNECT ? 60000 : phase == Phase.RESUME ? 90000 : 30000)) { fail("Tempo esgotado na etapa: " + phase.name().toLowerCase(java.util.Locale.ROOT)); return; }
		if (phase != Phase.DISCONNECT && client.screen instanceof DisconnectedScreen) { fail("O servidor encerrou ou recusou a conexao."); return; }
		if (phase == Phase.DISCONNECT) {
			if (client.getConnection() != null || client.level != null || elapsed < 750) return;
			var data = new ServerData("Nerdzone", settings.server(), ServerData.Type.OTHER);
			// Respeita a escolha de pacote ja salva para este mesmo endereco.
			var list = new net.minecraft.client.multiplayer.ServerList(client); list.load();
			for (int i = 0; i < list.size(); i++) if (list.get(i).ip.equalsIgnoreCase(settings.server())) { data.copyFrom(list.get(i)); break; }
			enter(Phase.CONNECT, "conectando ao servidor");
			ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(settings.server()), data, false, null);
			return;
		}
		boolean loaded = client.player != null && client.level != null && client.getConnection() != null;
		if (!loaded || client.getOverlay() != null) { stable = 0; return; }
		if (AutoSaque.manualControl(client)) { cancel("controle manual detectado"); stopAutomation(); return; }
		if (phase == Phase.CONNECT) { if (++stable >= 15) enter(Phase.LOGIN, "aguardando login"); return; }
		if (phase == Phase.LOGIN) {
			if (elapsed < 1000) return;
			// Nao reutilizar RaidLoop.command: ele registra comandos no log.
			client.getConnection().sendCommand(settings.loginCommand()); sentLogin = true;
			enter(Phase.COMPASS, "aguardando a bussola do lobby"); return;
		}
		if (phase == Phase.COMPASS) {
			if (elapsed < 1500 || client.screen != null) return;
			int compass = -1;
			for (int i = 0; i < 9; i++) if (client.player.getInventory().getItem(i).is(Items.COMPASS)) { compass = i; break; }
			if (compass < 0 || client.gameMode == null) return;
			client.player.getInventory().setSelectedSlot(compass);
			client.gameMode.useItem(client.player, InteractionHand.MAIN_HAND);
			compassUses++; enter(Phase.MENU, "abrindo seletor de servidores"); return;
		}
		if (phase == Phase.MENU) {
			if (!(client.screen instanceof AbstractContainerScreen<?> screen) || screen instanceof InventoryScreen) {
				if (elapsed > 4000 && compassUses < 3) enter(Phase.COMPASS, "tentando abrir a bussola novamente");
				return;
			}
			String title = RaidMenu.text(screen.getTitle().getString());
			if (!title.contains("selecione um servidor") && !title.contains("selecione o servidor")) return;
			String signature = RaidMenu.signature(client, screen);
			if (!signature.equals(seen)) { seen = signature; stable = 0; }
			if (++stable < 8 || elapsed < 700) return;
			int slot = RaidMenu.find(client, screen, RaidMenu.text(settings.selector()));
			if (slot < 0) return;
			client.gameMode.handleInventoryMouseClick(screen.getMenu().containerId, slot, 0, ClickType.PICKUP, client.player);
			enter(Phase.TARGET, "RankUP selecionado; aguardando transferencia"); return;
		}
		if (phase == Phase.TARGET) {
			if (client.screen != null || elapsed < 5000) { stable = 0; return; }
			if (++stable < 30) return;
			AvisaAreia.raidLoop().start();
			if (!AvisaAreia.raidLoop().isActive()) { fail("Nao foi possivel iniciar o Saque depois de selecionar RankUP."); return; }
			enter(Phase.RESUME, "aguardando a entrada no Saque"); return;
		}
		if (phase == Phase.RESUME) {
			if (!AvisaAreia.raidLoop().isActive()) { fail("O ciclo de Saque parou antes de confirmar a entrada."); return; }
			if (!AvisaAreia.autoSaque().isActive()) return;
			phase = null; settings = null; lastStatus = "Reconectado ao RankUP; ciclo de Saque retomado.";
			AvisaAreia.discord().notice("Rejoin concluido", lastStatus);
		}
	}
}
