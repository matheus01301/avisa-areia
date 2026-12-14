package avisaareia;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.inventory.ClickType;

/** Coordena ciclos da primeira área, incluindo retorno após derrota. */
final class RaidLoop {
	private enum Phase { PLAYING, CAPTURE, RECOVERING, LEAVING, MENU_START, MENU_ISLAND, MENU_CONFIRM, MENU_DIFFICULTY, JOINING }
	private boolean active;
	private Phase phase;
	private ClientPacketListener connection;
	private net.minecraft.network.Connection transport;
	private String server;
	private int listenerChanges;
	private int phaseTicks, stableTicks, rounds;
	private String clicked = "", seen = "";
	private int clickedMenu = -1, clickedState;
	private String clickedTitle = "";
	private boolean difficultyChosen, defeatDetected;
	private int respawnAt, defeats;
	private String lastStopReason = "desligado";
	String lastStopReason() { return lastStopReason; }
	boolean isActive() { return active; }
	boolean expectsTransfer() { return active && (phase != Phase.PLAYING || AvisaAreia.autoSaque().awaitingReward()); }
	int rounds() { return rounds; }
	int listenerChanges() { return listenerChanges; }
	int defeats() { return defeats; }
	String status() {
		String selected = " · " + AvisaAreia.raidOptions().island().label() + " · dificuldade: " + AvisaAreia.raidOptions().difficulty().label;
		if (!active) return AvisaAreia.autoSaque().status() + selected;
		return (phase == Phase.PLAYING ? AvisaAreia.autoSaque().status() : "Saque: " + switch (phase) {
			case CAPTURE -> "registrando resultado do baú"; case LEAVING -> "voltando ao spawn";
			case RECOVERING -> "derrota; preparando nova partida";
			case MENU_START -> "abrindo Iniciar saque"; case MENU_ISLAND -> "selecionando " + AvisaAreia.raidOptions().island().label();
			case MENU_CONFIRM -> "confirmando início"; case JOINING -> "aguardando a entrada";
			case MENU_DIFFICULTY -> "selecionando dificuldade";
			default -> "em andamento";
		} + " · H para parar") + selected;
	}
	void toggle() {
		if (active) stop("interrompido por você");
		else if (AvisaAreia.autoSaque().isActive()) AvisaAreia.autoSaque().stop("interrompido por você");
		else start();
	}
	void start() {
		if (!AvisaAreia.automationAllowed()) return;
		Minecraft client = Minecraft.getInstance();
		if (active) return;
		if (client.player == null || client.level == null || client.getConnection() == null) { report("Entre no servidor para iniciar."); return; }
		if (client.screen != null && (!(client.screen instanceof AbstractContainerScreen<?>) || client.screen instanceof InventoryScreen)) { report("Feche o menu para iniciar o ciclo."); return; }
		AvisaAreia.autoMiner().stop("ciclo de Saque iniciado");
		connection = client.getConnection(); active = true; rounds = 0; clicked = seen = ""; clickedMenu = -1;
		transport = connection.getConnection(); server = serverKey(client, connection); listenerChanges = 0;
		difficultyChosen = false;
		defeats = 0; respawnAt = -100;
		if (client.screen instanceof AbstractContainerScreen<?> screen && !(screen instanceof InventoryScreen)) enter(menuPhase(RaidMenu.stage(screen.getTitle().getString())));
		else if (AutoSaque.inRaid(client)) {
			RaidIsland currentIsland = AutoSaque.currentIsland(client);
			if ((currentIsland != null && !currentIsland.id().equals(AvisaAreia.raidOptions().island().id())) || AutoSaque.currentWave(client) > 1) { enter(Phase.LEAVING); command("spawn"); }
			else enter(Phase.JOINING);
		}
		else { enter(Phase.MENU_START); command("saque"); }
		report("Ciclo contínuo ligado. H para parar.");
	}
	void stop(String reason) {
		if (!active) return;
		active = false;
		lastStopReason = reason;
		AvisaAreia.autoSaque().stop(reason);
		report("Ciclo parado: " + reason + ".");
	}
	boolean rewardWindow() { return active && phase == Phase.CAPTURE; }
	void onMessage(Component message) {
		if (active && (phase == Phase.PLAYING || phase == Phase.JOINING || phase == Phase.RECOVERING)
			&& message != null && RaidSignals.defeat(message.getString())) recover(true);
	}
	private void recover(boolean defeated) {
		if (defeated) AvisaAreia.autoSaque().recordDefeat();
		if (phase == Phase.RECOVERING) {
			if (defeated && !defeatDetected) { defeats++; defeatDetected = true; }
			return;
		}
		AvisaAreia.autoSaque().stop(defeated ? "derrota; preparando nova partida" : "retorno do servidor; preparando nova partida");
		defeatDetected = defeated; if (defeated) defeats++;
		respawnAt = -100;
		enter(Phase.RECOVERING);
		AvisaAreia.LOGGER.info("[saque ciclo] aguardando retorno para reiniciar; derrota={}", defeated);
	}
	void tick(Minecraft client) {
		if (!active) return;
		phaseTicks++;
		if (client.screen instanceof net.minecraft.client.gui.screens.DisconnectedScreen || client.screen instanceof net.minecraft.client.gui.screens.TitleScreen) { stop("desconectado"); return; }
		ClientPacketListener current = client.getConnection();
		if (current != connection) {
			// O proxy pode começar o retorno antes de entregar o título de derrota.
			if (phase == Phase.PLAYING && (current == null || current.getConnection() == transport || server.equals(serverKey(client, current)))) recover(false);
			boolean expected = phase == Phase.LEAVING || phase == Phase.JOINING || phase == Phase.RECOVERING;
			if (!expected) { stop("conexão alterada fora de uma transição esperada"); return; }
			if (phaseTicks > 900) { stop("a troca de conexão demorou demais"); return; }
			if (current == null) return; // reconfiguração entre os protocolos e carregamento.
			if (current.getConnection() != transport && !server.equals(serverKey(client, current))) { stop("servidor alterado"); return; }
			connection = current; transport = current.getConnection(); listenerChanges++;
			AvisaAreia.LOGGER.info("[saque ciclo] conexão de jogo renovada durante {}; ciclo mantido", phase);
		}
		if (client.player == null || client.level == null) { if (phaseTicks > 900) stop("entrada demorou demais"); return; }
		if (!client.player.isAlive() && phase != Phase.RECOVERING) {
			if (phase == Phase.PLAYING || phase == Phase.JOINING) recover(true);
			else { stop("jogador morreu fora do Saque"); return; }
		}
		if (phase != Phase.PLAYING && phaseTicks > 900) { stop("a transição demorou demais"); return; }
		if (client.screen instanceof net.minecraft.client.gui.screens.PauseScreen
			|| client.screen instanceof net.minecraft.client.gui.screens.ChatScreen || client.screen instanceof InventoryScreen) { stop("menu manual aberto"); return; }
		if (client.getOverlay() != null) return;
		if (phase != Phase.PLAYING && AutoSaque.manualControl(client)) { stop("controle manual detectado"); return; }
		if (phase == Phase.RECOVERING) {
			if (!client.player.isAlive()) {
				stableTicks = 0;
				if (client.screen instanceof net.minecraft.client.gui.screens.DeathScreen && phaseTicks >= 20 && phaseTicks - respawnAt >= 100) {
					respawnAt = phaseTicks;
					client.player.respawn(); client.setScreen(null);
				}
				return;
			}
			if (client.screen != null || client.getOverlay() != null) { stableTicks = 0; return; }
			if (++stableTicks < 20 || phaseTicks < 30) return;
			enter(Phase.LEAVING); command("spawn"); return;
		}
		if (phase == Phase.PLAYING) {
			if (AvisaAreia.autoSaque().isActive()) return;
			String reason = AvisaAreia.autoSaque().lastStopReason();
			if (reason.contains("recompensa confirmada") || reason.contains("baú sem recompensa")) { rounds++; enter(Phase.CAPTURE); }
			else if (reason.equals("jogador morreu")) recover(true);
			else if (reason.equals("mundo alterado ou desconectado")) recover(false);
			else stop(reason);
			return;
		}
		if (phase == Phase.CAPTURE) {
			if (phaseTicks < 25) return; // aguarda o subtítulo com a descrição.
			if (client.screen != null) { stop("uma janela ainda precisa de coleta manual"); return; }
			enter(Phase.LEAVING); command("spawn"); return;
		}
		if (phase == Phase.LEAVING) {
			if (phaseTicks > 900) { stop("não consegui sair do Saque"); return; }
			if (AutoSaque.inRaid(client) || client.screen != null || client.getOverlay() != null) { stableTicks = 0; return; }
			if (++stableTicks >= 20 && phaseTicks >= 30) { clicked = ""; difficultyChosen = false; enter(Phase.MENU_START); command("saque"); }
			return;
		}
		if (phase == Phase.JOINING) {
			if (phaseTicks > 900) { stop("nao consegui entrar em " + AvisaAreia.raidOptions().island().label()); return; }
			if (client.screen != null || client.getOverlay() != null || !AutoSaque.readyForRaid(client)) { stableTicks = 0; return; }
			if (++stableTicks < 12) return;
			if (!client.player.getMainHandItem().is(ItemTags.SWORDS) && !client.player.getMainHandItem().is(ItemTags.AXES)) {
				for (int i = 0; i < 9; i++) if (client.player.getInventory().getItem(i).is(ItemTags.SWORDS) || client.player.getInventory().getItem(i).is(ItemTags.AXES)) {
					client.player.getInventory().setSelectedSlot(i); stableTicks = 0; return;
				}
				return;
			}
			AvisaAreia.autoSaque().start();
			if (AvisaAreia.autoSaque().isActive()) enter(Phase.PLAYING); else stop("não foi possível iniciar o combate");
			return;
		}
		if (phaseTicks > 300) {
			if (client.screen instanceof AbstractContainerScreen<?> screen) RaidMenu.diagnose(client, screen);
			stop(phase == Phase.MENU_CONFIRM && difficultyChosen ? "o servidor não confirmou a dificuldade " + AvisaAreia.raidOptions().difficulty().label : "não encontrei a opção esperada no menu"); return;
		}
		if (!(client.screen instanceof AbstractContainerScreen<?> screen) || screen instanceof InventoryScreen) return;
		if (screen.getMenu().containerId == clickedMenu && screen.getTitle().getString().equals(clickedTitle)
			&& (screen.getMenu().getStateId() <= clickedState || !screen.getMenu().getCarried().isEmpty())) return;
		String signature = RaidMenu.signature(client, screen);
		int stage = RaidMenu.stage(screen.getTitle().getString());
		int expected = phase == Phase.MENU_START ? 0 : phase == Phase.MENU_ISLAND ? 1 : phase == Phase.MENU_DIFFICULTY ? 3 : 2;
		if (stage == 3 && phase == Phase.MENU_CONFIRM && difficultyChosen) return;
		if (stage >= 0 && stage < expected) return;
		if (stage > expected) { enter(menuPhase(stage)); AvisaAreia.LOGGER.info("[saque ciclo] retomando etapa {} em {}", stage, screen.getTitle().getString()); }
		if (!signature.equals(seen)) { seen = signature; stableTicks = 0; }
		if (signature.equals(clicked) || ++stableTicks < 6 || phaseTicks < 10) return;
		String wanted; Phase next;
		if (phase == Phase.MENU_START) { wanted = "iniciar saque"; next = Phase.MENU_ISLAND; }
		else if (phase == Phase.MENU_ISLAND) { wanted = AvisaAreia.raidOptions().island().id(); next = Phase.MENU_CONFIRM; }
		else if (phase == Phase.MENU_DIFFICULTY) { wanted = AvisaAreia.raidOptions().difficulty().id; next = Phase.MENU_CONFIRM; }
		else if (RaidMenu.difficulty(client, screen) == AvisaAreia.raidOptions().difficulty()) {
			RaidIsland shown = RaidMenu.selectedIsland(client, screen);
			if (shown != null && !shown.id().equals(AvisaAreia.raidOptions().island().id())) { stop("o menu mostra " + shown.label() + ", mas voce selecionou " + AvisaAreia.raidOptions().island().label()); return; }
			wanted = "iniciar"; next = Phase.JOINING;
		} else {
			if (difficultyChosen) return;
			wanted = "dificuldade"; next = Phase.MENU_DIFFICULTY;
		}
		int slot = RaidMenu.find(client, screen, wanted);
		if (slot < 0) return;
		AvisaAreia.LOGGER.info("[saque ciclo] escolhendo {} no slot {} de {}", wanted, slot, screen.getTitle().getString());
		clicked = signature;
		clickedMenu = screen.getMenu().containerId; clickedState = screen.getMenu().getStateId(); clickedTitle = screen.getTitle().getString();
		if (phase == Phase.MENU_DIFFICULTY) difficultyChosen = true;
		client.gameMode.handleInventoryMouseClick(screen.getMenu().containerId, slot, 0, ClickType.PICKUP, client.player);
		enter(next);
	}
	private void enter(Phase next) { phase = next; phaseTicks = stableTicks = 0; seen = ""; }
	private static Phase menuPhase(int stage) { return stage == 1 ? Phase.MENU_ISLAND : stage == 2 ? Phase.MENU_CONFIRM : stage == 3 ? Phase.MENU_DIFFICULTY : Phase.MENU_START; }
	private static String serverKey(Minecraft client, ClientPacketListener listener) {
		var data = client.getCurrentServer() != null ? client.getCurrentServer() : listener.getServerData();
		return data == null ? "local" : data.ip;
	}
	private void command(String value) { AvisaAreia.LOGGER.info("[saque ciclo] /{}", value); connection.sendCommand(value); }
	private static void report(String text) {
		AvisaAreia.LOGGER.info("[saque ciclo] {}", text);
		Minecraft client = Minecraft.getInstance(); if (client.player != null) client.player.displayClientMessage(Component.literal("[Auto Saque] " + text), false);
	}
}
