package avisaareia;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Avisa quando aparece areia perto de você e anota onde, para descobrir as
 * melhores alturas e biomas para minerar.
 *
 * Só usa o que o servidor já mostra: blocos que o anti-xray revela quando você
 * minera perto (chegam como atualização de bloco) e areia encostada no ar, que
 * dá para ver. Areia enterrada que veio junto com o chunk é ignorada: o
 * anti-xray costuma mandar minério falso justamente nesses lugares.
 */
public final class AvisaAreia implements ClientModInitializer {
	public static final Logger LOGGER = LoggerFactory.getLogger("AvisaAreia");
	private static final int COLOR = 0xFFFF40FF; // magenta: aparece em cima de areia, pedra e terra
	private static final int FILL = 0x30FF40FF;
	/** Atualizações de bloco mais longe que isso não são de você minerando. */
	private static final int UPDATE_RANGE = 16;
	private static final int SCAN_EVERY_TICKS = 10;
	private static final long SOUND_GAP_MS = 1_000;
	private static final Path DIR = FabricLoader.getInstance().getGameDir().resolve("avisa-areia");
	private static final Path LOG = DIR.resolve("achados.csv");
	private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("avisaareia.properties");
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

	private static Set<String> sandBlocks = Set.of("sand");
	private static int scanRadius = 8;
	private static int highlightSeconds = 15;
	private static boolean sound = true;
	private static boolean enabled = true;
	private static boolean visible = true;
	private static boolean windowsNotifications = true;
	private static boolean notificationSound = true;
	private static int stalledSeconds = 20;
	private static boolean discordEnabled;

	/** Blocos já anotados nesta sessão (mundo + posição), para não repetir aviso nem linha no CSV. */
	private static final Set<String> known = new HashSet<>();
	/** Areia recebida por atualização: permite restaurar o highlight ao religar. */
	private static final Set<BlockPos> revealedSand = new HashSet<>();
	/** Destaques ativos: posição -> até quando (ms). */
	private static final Map<BlockPos, Long> highlights = new LinkedHashMap<>();
	private static int sessionCount;
	private static long lastSoundAt;
	private static int ticks;
	private static KeyMapping toggleKey;
	private static KeyMapping autoKey;
	private static KeyMapping raidKey;
	private static ClientLevel trackedLevel;
	private static final AutoMiner MINER = new AutoMiner();
	private static final AutoSaque RAIDER = new AutoSaque();
	private static final RaidLoop LOOP = new RaidLoop();
	private static final RaidRewards REWARDS = new RaidRewards(DIR.resolve("recompensas-saque.json"));
	private static final RaidOptions RAID_OPTIONS = new RaidOptions(FabricLoader.getInstance().getConfigDir().resolve("saqueauto.properties"));
	private static final AutomationWatchdog WATCHDOG = new AutomationWatchdog();
	static AutomationWatchdog watchdog() { return WATCHDOG; }
	private static final DiscordControl DISCORD = new DiscordControl();
	static DiscordControl discord() { return DISCORD; }
	private static final RejoinFlow REJOIN = new RejoinFlow();
	static RejoinFlow rejoin() { return REJOIN; }
	private static final AttentionGuard ATTENTION = new AttentionGuard();
	static AttentionGuard attention() { return ATTENTION; }
	static boolean automationAllowed() { return ATTENTION.allowStart(); }
	public static void onServerPosition(net.minecraft.world.phys.Vec3 from, net.minecraft.world.phys.Vec3 to) { ATTENTION.onServerPosition(from, to); }
	static void attentionNotification(String title, String message) { if (windowsNotifications) WindowsNotifications.show(title, message, notificationSound); }

	public static AutoMiner autoMiner() {
		return MINER;
	}

	public static AutoSaque autoSaque() { return RAIDER; }
	static RaidLoop raidLoop() { return LOOP; }
	static RaidRewards raidRewards() { return REWARDS; }
	static RaidOptions raidOptions() { return RAID_OPTIONS; }
	public static boolean isAutomationActive() { return MINER.isActive() || RAIDER.isActive() || LOOP.isActive() || REJOIN.isActive(); }
	public static void receiveRaidReward(Component message) {
		if (message == null) return;
		LOOP.onMessage(message);
		REJOIN.onMessage(message);
		Minecraft client = Minecraft.getInstance();
		REWARDS.server(client.getCurrentServer() == null ? "local" : client.getCurrentServer().ip);
		try {
			if (REWARDS.receive(message.getString(), RAIDER.awaitingReward() || LOOP.rewardWindow() || (RAIDER.acceptsStoredReward() && RaidSignals.rewardStored(message.getString())), System.currentTimeMillis()))
				LOGGER.info("[saque recompensa] {}", message.getString());
		} catch (IOException ex) { LOGGER.error("Não consegui salvar as recompensas do Saque", ex); LOOP.stop("não consegui salvar a recompensa"); }
	}

	public static boolean isEnabled() {
		return enabled;
	}

	public static boolean isHighlightVisible() {
		return enabled && visible;
	}

	private static String detectorStatus() {
		if (!enabled) {
			return "Avisa Areia: desligado · " + toggleKey.getTranslatedKeyMessage().getString() + " para ligar";
		}
		return "Avisa Areia: ligado · highlight " + (visible ? "ligado" : "desligado")
			+ " · perto: " + highlights.size() + " · sessão: " + sessionCount;
	}

	private static void setEnabled(boolean value) {
		enabled = value;
		if (enabled) {
			visible = true;
			scanForSand();
		} else {
			highlights.clear();
		}
		saveConfig();
		Minecraft.getInstance().gui.setOverlayMessage(Component.literal(enabled
			? "Avisa Areia ligado · avisos e highlight ativos" : "Avisa Areia desligado · avisos e highlight desativados"), false);
	}

	private static void setHighlightVisible(boolean value) {
		if (value && !enabled) {
			setEnabled(true);
			return;
		}
		visible = value;
		if (value) {
			scanForSand();
		}
		saveConfig();
		Minecraft.getInstance().gui.setOverlayMessage(Component.literal("Highlight de areia: " + (value ? "ligado" : "desligado")), false);
	}

	static String autoKeyLabel() {
		return autoKey == null ? "G" : autoKey.getTranslatedKeyMessage().getString();
	}

	@Override
	public void onInitializeClient() {
		loadConfig();
		ATTENTION.load();
		try { REWARDS.load(); } catch (IOException ex) { LOGGER.error("Histórico de recompensas não pôde ser lido", ex); }
		try { RAID_OPTIONS.load(); } catch (IOException ex) { LOGGER.error("Não consegui carregar a dificuldade do Saque", ex); }
		toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.avisaareia.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, KeyMapping.Category.MISC));
		autoKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.avisaareia.auto", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, KeyMapping.Category.MISC));
		raidKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.avisaareia.saque", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, KeyMapping.Category.MISC));
		WATCHDOG.start();
		DISCORD.start(discordEnabled);
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			try { tick(client); } finally { WATCHDOG.capture(client, windowsNotifications, stalledSeconds, notificationSound); DISCORD.capture(client); }
		});
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(client -> WATCHDOG.close());
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(client -> DISCORD.close());
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> { if (!overlay) ATTENTION.onChat(message, false, true); receiveRaidReward(message); RAIDER.onMessage(message); });
		ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, at) -> {
			Minecraft client = Minecraft.getInstance();
			ATTENTION.onChat(message, sender != null && client.player != null && sender.equals(client.player.getGameProfile()), false);
		});
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			ScreenKeyboardEvents.allowKeyPress(screen).register((current, key) -> {
				boolean toggle = raidKey.matches(key);
				if (REJOIN.isActive()) { REJOIN.cancel("controle manual no menu"); LOOP.stop("controle manual no menu"); return !toggle; }
				if (!LOOP.isActive()) {
					if (toggle && current instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>
						&& !(current instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen) && RaidMenu.stage(current.getTitle().getString()) >= 0) { LOOP.toggle(); return false; }
					return true;
				}
				LOOP.stop(toggle ? "interrompido por você" : "controle manual no menu");
				return !toggle;
			});
			ScreenMouseEvents.allowMouseClick(screen).register((current, button) -> {
				if (REJOIN.isActive()) { REJOIN.cancel("clique manual no menu"); LOOP.stop("clique manual no menu"); }
				if (LOOP.isActive()) LOOP.stop("clique manual no menu");
				return true;
			});
		});
		ClientPlayerBlockBreakEvents.AFTER.register((level, player, pos, state) -> {
			highlights.remove(pos);
			revealedSand.remove(pos);
		});
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("avisaareia", "status"), (graphics, tickCounter) -> {
			Minecraft client = Minecraft.getInstance();
			if (client.player != null && !client.options.hideGui) {
				graphics.drawString(client.font, detectorStatus(), 4, 16, enabled ? COLOR : 0xFFAAAAAA);
			}
			if (MINER.isActive() && !client.options.hideGui) {
				graphics.drawString(client.font, MINER.status(), 4, 30, 0xFFFFD400);
			}
			if ((RAIDER.isActive() || LOOP.isActive()) && !client.options.hideGui) graphics.drawString(client.font, LOOP.status(), 4, 44, 0xFFFFAA30);
			if (ATTENTION.isPaused() && !client.options.hideGui) graphics.drawString(client.font, client.font.plainSubstrByWidth(ATTENTION.status(), client.getWindow().getGuiScaledWidth() - 8), 4, 44, 0xFFFF5555);
			if (client.player != null && !client.options.hideGui) {
				REWARDS.server(client.getCurrentServer() == null ? "local" : client.getCurrentServer().ip);
				if (REWARDS.total() > 0 || REWARDS.emptyCount() > 0 || LOOP.isActive()) {
					List<String> prizes = REWARDS.lines();
					int rows = Math.min(6, prizes.size());
					int pages = Math.max(1, (prizes.size() + 5) / 6);
					int page = (int) ((System.currentTimeMillis() / 10000) % pages);
					int offset = page * 6;
					rows = Math.min(6, prizes.size() - offset);
					int width = Math.min(340, Math.max(160, client.getWindow().getGuiScaledWidth() - 12));
					graphics.fill(4, 58, width + 8, 84 + rows * 12 + (prizes.size() > rows ? 12 : 0), 0xA0000000);
					graphics.drawString(client.font, "Recompensas registradas: " + REWARDS.total(), 8, 62, 0xFFFFD95C);
					graphics.drawString(client.font, "Ciclos: " + LOOP.rounds() + " · Baús sem prêmio: " + REWARDS.emptyCount(), 8, 74, 0xFFD0D0D0);
					for (int i = 0; i < rows; i++) graphics.drawString(client.font, client.font.plainSubstrByWidth(prizes.get(offset + i), width - 8), 8, 86 + i * 12, 0xFFFFFFFF);
					if (pages > 1) graphics.drawString(client.font, "Página " + (page + 1) + "/" + pages + " · /saqueauto recompensas", 8, 86 + rows * 12, 0xFFAAAAAA);
				}
			}
		});
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
			ClientCommandManager.literal("areia")
				.executes(ctx -> {
					ctx.getSource().sendFeedback(text(detectorStatus()
						+ " · som " + (sound ? "ligado" : "desligado") + " · arquivo: " + LOG));
					return 1;
				})
				.then(ClientCommandManager.literal("ligar").executes(ctx -> {
					setEnabled(true);
					ctx.getSource().sendFeedback(text("Avisa Areia ligado, com avisos e highlight."));
					return 1;
				}))
				.then(ClientCommandManager.literal("desligar").executes(ctx -> {
					setEnabled(false);
					ctx.getSource().sendFeedback(text("Avisa Areia desligado: sem avisos, som ou highlight."));
					return 1;
				}))
				.then(ClientCommandManager.literal("highlight").executes(ctx -> {
					setHighlightVisible(!isHighlightVisible());
					ctx.getSource().sendFeedback(text("Highlight " + (isHighlightVisible() ? "ligado." : "desligado.")));
					return 1;
				}).then(ClientCommandManager.literal("ligar").executes(ctx -> {
					setHighlightVisible(true);
					ctx.getSource().sendFeedback(text("Highlight ligado."));
					return 1;
				})).then(ClientCommandManager.literal("desligar").executes(ctx -> {
					setHighlightVisible(false);
					ctx.getSource().sendFeedback(text("Highlight desligado."));
					return 1;
				})))
				.then(ClientCommandManager.literal("resumo").executes(ctx -> {
					summary(currentServer()).forEach(line -> ctx.getSource().sendFeedback(text(line)));
					return 1;
				}).then(ClientCommandManager.literal("todos").executes(ctx -> {
					summary(null).forEach(line -> ctx.getSource().sendFeedback(text(line)));
					return 1;
				})))
				.then(ClientCommandManager.literal("notificacoes").executes(ctx -> {
					ctx.getSource().sendFeedback(text("Notificações Windows: " + (windowsNotifications ? "ligadas" : "desligadas") + " · sem deslocamento por " + stalledSeconds + " segundos.")); return 1;
				}).then(ClientCommandManager.literal("ligar").executes(ctx -> {
					windowsNotifications = true; saveConfig(); ctx.getSource().sendFeedback(text("Notificações Windows ligadas.")); return 1;
				})).then(ClientCommandManager.literal("desligar").executes(ctx -> {
					windowsNotifications = false; saveConfig(); ctx.getSource().sendFeedback(text("Notificações Windows desligadas.")); return 1;
				})).then(ClientCommandManager.literal("testar").executes(ctx -> {
					WindowsNotifications.show("Avisa Areia · teste", "As notificações do Windows estão prontas. O vigia avisa quando a automação fica presa.", notificationSound);
					ctx.getSource().sendFeedback(text("Notificação de teste enviada ao Windows.")); return 1;
				})).then(ClientCommandManager.literal("som").executes(ctx -> {
					notificationSound = !notificationSound; saveConfig();
					ctx.getSource().sendFeedback(text("Som da notificação Windows: " + (notificationSound ? "ligado." : "desligado."))); return 1;
				})))
				.then(ClientCommandManager.literal("som").executes(ctx -> {
					sound = !sound;
					saveConfig();
					ctx.getSource().sendFeedback(text("Som " + (sound ? "ligado." : "desligado.")));
					return 1;
				}))
				.then(ClientCommandManager.literal("auto").executes(ctx -> {
					MINER.toggle();
					return 1;
				}).then(ClientCommandManager.literal("iniciar").executes(ctx -> {
					MINER.start();
					return 1;
				})).then(ClientCommandManager.literal("parar").executes(ctx -> {
					MINER.stop("interrompida por você");
					return 1;
				})))
				.then(ClientCommandManager.literal("limpar").executes(ctx -> {
					highlights.clear();
					ctx.getSource().sendFeedback(text("Destaques apagados (o arquivo continua)."));
					return 1;
				}))));
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
			ClientCommandManager.literal("saqueauto").executes(ctx -> { LOOP.toggle(); return 1; })
				.then(ClientCommandManager.literal("iniciar").executes(ctx -> { LOOP.start(); return 1; }))
				.then(ClientCommandManager.literal("parar").executes(ctx -> { LOOP.stop("interrompido por você"); RAIDER.stop("interrompido por você"); return 1; }))
				.then(ClientCommandManager.literal("status").executes(ctx -> { ctx.getSource().sendFeedback(text(LOOP.status())); return 1; }))
				.then(ClientCommandManager.literal("ilha").executes(ctx -> {
					ctx.getSource().sendFeedback(text("Ilha: " + RAID_OPTIONS.island().label() + " · /saqueauto ilha <nome>")); return 1;
				}).then(ClientCommandManager.argument("nome", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
					.executes(ctx -> setRaidIsland(com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "nome")))))
				.then(ClientCommandManager.literal("dificuldade").executes(ctx -> {
					ctx.getSource().sendFeedback(text("Dificuldade: " + RAID_OPTIONS.difficulty().label + " · opções: facil, normal, dificil, impossivel")); return 1;
				})
					.then(ClientCommandManager.literal("facil").executes(ctx -> setRaidDifficulty(RaidDifficulty.EASY)))
					.then(ClientCommandManager.literal("normal").executes(ctx -> setRaidDifficulty(RaidDifficulty.NORMAL)))
					.then(ClientCommandManager.literal("dificil").executes(ctx -> setRaidDifficulty(RaidDifficulty.HARD)))
					.then(ClientCommandManager.literal("impossivel").executes(ctx -> setRaidDifficulty(RaidDifficulty.IMPOSSIBLE))))
				.then(ClientCommandManager.literal("recompensas").executes(ctx -> {
					ctx.getSource().sendFeedback(text("Recompensas registradas: " + REWARDS.total()));
					ctx.getSource().sendFeedback(text("Baús sem prêmio: " + REWARDS.emptyCount()));
					for (String line : REWARDS.lines()) ctx.getSource().sendFeedback(text(line)); return 1;
				}))));
	}

	private static Component text(String line) {
		return Component.literal("[Avisa Areia] " + line);
	}
	private static int setRaidDifficulty(RaidDifficulty selected) {
		try {
			RAID_OPTIONS.select(selected); LOOP.stop("dificuldade alterada");
			Minecraft.getInstance().player.displayClientMessage(text("Dificuldade salva: " + selected.label + ". H para iniciar o ciclo."), false); return 1;
		} catch (IOException ex) { LOGGER.error("Não consegui salvar a dificuldade", ex); return 0; }
	}
	static int setRaidIsland(String name) {
		RaidIsland selected = RaidIsland.parse(name);
		if (selected == null) return 0;
		try {
			RAID_OPTIONS.selectIsland(selected); LOOP.stop("ilha alterada"); RAIDER.stop("ilha alterada");
			Minecraft client = Minecraft.getInstance();
			if (client.player != null) client.player.displayClientMessage(text("Ilha salva: " + selected.label() + ". H para iniciar o ciclo."), false);
			return 1;
		} catch (IOException error) { LOGGER.error("Nao consegui salvar a ilha", error); return 0; }
	}

	// Detecção ----------------------------------------------------------------

	/** Chamado pelo mixin antes de o cliente aplicar uma mudança de bloco vinda do servidor. */
	public static void onServerBlock(ClientLevel level, BlockPos pos, BlockState before, BlockState after) {
		if (Minecraft.getInstance().level != level) {
			return;
		}
		trackLevel(level);
		if (isSand(after) && !isSand(before) && near(pos, UPDATE_RANGE)) {
			// Atualizações em lote reaproveitam o mesmo BlockPos mutável: guardar uma cópia.
			revealedSand.add(pos.immutable());
			found(level, pos.immutable(), after, "revelada");
		} else if (isSand(before) && !isSand(after)) {
			highlights.remove(pos);
			revealedSand.remove(pos);
			if (after.isAir()) {
				known.remove(key(level, pos));
			}
		}
	}

	private static void tick(Minecraft client) {
		ATTENTION.tick(client);
		trackLevel(client.level);
		REJOIN.tick(client);
		while (toggleKey.consumeClick()) {
			if (client.screen == null) {
				setEnabled(!enabled);
			}
		}
		while (autoKey.consumeClick()) {
			REJOIN.cancel("interrompido por voce");
			if (client.screen == null) {
				MINER.toggle();
			}
		}
		while (raidKey.consumeClick()) {
			if (REJOIN.isActive()) { REJOIN.cancel("interrompido por voce"); LOOP.stop("interrompido por voce"); continue; }
			if (client.screen == null || LOOP.isActive()) LOOP.toggle();
		}
		if (client.level == null || client.player == null) {
			MINER.stop("desconectado");
			RAIDER.stop("desconectado");
			LOOP.tick(client);
			return;
		}
		if (++ticks % (MINER.isActive() ? 2 : SCAN_EVERY_TICKS) == 0 && (enabled || MINER.isActive())) {
			scanExposed(client.level, client.player.blockPosition());
		}
		if (ticks % 20 == 0) {
			revealedSand.removeIf(pos -> !near(pos, 64) || !client.level.hasChunkAt(pos) || !isSand(client.level.getBlockState(pos)));
		}
		MINER.tick(client);
		RAIDER.tick(client);
		LOOP.tick(client);
		long now = System.currentTimeMillis();
		Iterator<Map.Entry<BlockPos, Long>> it = highlights.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<BlockPos, Long> entry = it.next();
			if (entry.getValue() < now || !isSand(client.level.getBlockState(entry.getKey()))) {
				it.remove();
			} else if (isHighlightVisible()) {
				// Gizmos criados no tick ficam na tela até o próximo tick, por cima de tudo.
				Gizmos.cuboid(new AABB(entry.getKey()).inflate(0.01), GizmoStyle.strokeAndFill(COLOR, 4.0F, FILL)).setAlwaysOnTop();
			}
		}
	}

	private static void trackLevel(ClientLevel level) {
		if (trackedLevel != level) {
			MINER.stop("mundo alterado ou desconectado");
			RAIDER.stop("mundo alterado ou desconectado");
			trackedLevel = level;
			known.clear();
			revealedSand.clear();
			highlights.clear();
			sessionCount = ticks = 0;
			lastSoundAt = 0;
		}
	}

	static void scanForSand() {
		Minecraft client = Minecraft.getInstance();
		if (client.level != null && client.player != null) {
			trackLevel(client.level);
			scanExposed(client.level, client.player.blockPosition());
			// Também considera areia revelada, ainda coberta por outros blocos.
			for (BlockPos pos : revealedSand) {
				if (near(pos, UPDATE_RANGE) && isSand(client.level.getBlockState(pos))) {
					found(client.level, pos, client.level.getBlockState(pos), "revelada");
				}
			}
		}
	}

	/** Areia encostada em ar ou água perto de você: está à vista, então é de verdade. */
	private static void scanExposed(ClientLevel level, BlockPos center) {
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-scanRadius, -scanRadius, -scanRadius),
			center.offset(scanRadius, scanRadius, scanRadius))) {
			BlockState state = level.getBlockState(pos);
			if (isSand(state) && isExposed(level, pos)) {
				found(level, pos.immutable(), state, "visível");
			}
		}
	}

	private static boolean isExposed(ClientLevel level, BlockPos pos) {
		for (Direction direction : Direction.values()) {
			BlockState neighbour = level.getBlockState(pos.relative(direction));
			if (neighbour.isAir() || !neighbour.canOcclude()) {
				return true;
			}
		}
		return false;
	}

	private static void found(ClientLevel level, BlockPos pos, BlockState state, String how) {
		MINER.onSandFound(pos);
		if (!enabled) {
			return;
		}
		if (!known.add(key(level, pos))) {
			highlights.put(pos, System.currentTimeMillis() + highlightSeconds * 1000L);
			return;
		}
		sessionCount++;
		highlights.put(pos, System.currentTimeMillis() + highlightSeconds * 1000L);
		Minecraft client = Minecraft.getInstance();
		long now = System.currentTimeMillis();
		if (sound && now - lastSoundAt >= SOUND_GAP_MS) {
			lastSoundAt = now;
			client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, 1.6F));
		}
		int distance = (int) Math.round(Math.sqrt(client.player.blockPosition().distSqr(pos)));
		client.gui.setOverlayMessage(Component.literal(String.format(Locale.ROOT, "§dAreia a %d blocos (%d, %d, %d)",
			distance, pos.getX(), pos.getY(), pos.getZ())), false);

		SandLog.Find find = new SandLog.Find(LocalDateTime.now().format(DATE), currentServer(), level.dimension().identifier().toString(),
			pos.getX(), pos.getY(), pos.getZ(), BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath(),
			level.getBiome(pos).getRegisteredName(), how);
		LOGGER.info("areia {} em {} ({})", how, pos.toShortString(), find.biome());
		append(find);
	}

	static boolean isSand(BlockState state) {
		Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
		return sandBlocks.contains(id.toString()) || (id.getNamespace().equals("minecraft") && sandBlocks.contains(id.getPath()));
	}

	private static boolean near(BlockPos pos, int range) {
		var player = Minecraft.getInstance().player;
		return player != null && player.blockPosition().closerThan(pos, range);
	}

	private static String key(ClientLevel level, BlockPos pos) {
		return level.dimension().identifier() + "|" + pos.asLong();
	}

	private static String currentServer() {
		ServerData server = Minecraft.getInstance().getCurrentServer();
		return server == null ? "singleplayer" : server.ip;
	}

	// Arquivo -----------------------------------------------------------------

	private static void append(SandLog.Find find) {
		try {
			Files.createDirectories(DIR);
			if (!Files.exists(LOG)) {
				Files.writeString(LOG, SandLog.HEADER + System.lineSeparator(), StandardCharsets.UTF_8);
			}
			Files.writeString(LOG, find.toCsv() + System.lineSeparator(), StandardCharsets.UTF_8, StandardOpenOption.APPEND);
		} catch (IOException e) {
			LOGGER.warn("Não deu para escrever em {}: {}", LOG, e.toString());
		}
	}

	/** Resumo do arquivo inteiro (todas as sessões); server null = todos os servidores. */
	public static List<String> summary(String server) {
		List<SandLog.Find> finds = new ArrayList<>();
		try {
			if (Files.exists(LOG)) {
				for (String line : Files.readAllLines(LOG, StandardCharsets.UTF_8)) {
					SandLog.Find find = SandLog.parse(line);
					if (find != null) {
						finds.add(find);
					}
				}
			}
		} catch (IOException e) {
			LOGGER.warn("Não deu para ler {}: {}", LOG, e.toString());
		}
		return SandLog.summarize(finds, server);
	}

	/** Destaques ativos agora (usado pelos testes dentro do jogo). */
	public static Set<BlockPos> highlighted() {
		return highlights.keySet();
	}

	public static int sessionCount() {
		return sessionCount;
	}

	// Configuração ------------------------------------------------------------

	private static void loadConfig() {
		if (!Files.exists(CONFIG)) {
			saveConfig();
			return;
		}
		Properties props = new Properties();
		try (Reader reader = Files.newBufferedReader(CONFIG)) {
			props.load(reader);
			sandBlocks = Set.of(props.getProperty("blocos", String.join(",", sandBlocks)).replace(" ", "").split(","));
			scanRadius = Integer.parseInt(props.getProperty("raio", String.valueOf(scanRadius)));
			highlightSeconds = Integer.parseInt(props.getProperty("segundos", String.valueOf(highlightSeconds)));
			sound = Boolean.parseBoolean(props.getProperty("som", "true"));
			visible = Boolean.parseBoolean(props.getProperty("visivel", "true"));
			enabled = Boolean.parseBoolean(props.getProperty("habilitado", props.getProperty("visivel", "true")));
			windowsNotifications = Boolean.parseBoolean(props.getProperty("notificacoesWindows", "true"));
			notificationSound = Boolean.parseBoolean(props.getProperty("somNotificacoesWindows", "true"));
			stalledSeconds = Math.max(15, Math.min(120, Integer.parseInt(props.getProperty("paradoSegundos", "20"))));
			discordEnabled = Boolean.parseBoolean(props.getProperty("discordHabilitado", "false"));
		} catch (IOException | IllegalArgumentException e) {
			LOGGER.warn("Não deu para ler {}: {}", CONFIG, e.toString());
		}
	}

	private static void saveConfig() {
		Properties props = new Properties();
		props.setProperty("blocos", String.join(",", sandBlocks));
		props.setProperty("raio", String.valueOf(scanRadius));
		props.setProperty("segundos", String.valueOf(highlightSeconds));
		props.setProperty("som", String.valueOf(sound));
		props.setProperty("visivel", String.valueOf(visible));
		props.setProperty("habilitado", String.valueOf(enabled));
		props.setProperty("notificacoesWindows", String.valueOf(windowsNotifications));
		props.setProperty("somNotificacoesWindows", String.valueOf(notificationSound));
		props.setProperty("paradoSegundos", String.valueOf(stalledSeconds));
		props.setProperty("discordHabilitado", String.valueOf(discordEnabled));
		try (Writer writer = Files.newBufferedWriter(CONFIG)) {
			props.store(writer, "Avisa Areia - blocos: ids separados por virgula; raio: blocos em volta para procurar areia exposta");
		} catch (IOException e) {
			LOGGER.warn("Não deu para salvar {}: {}", CONFIG, e.toString());
		}
	}
}
