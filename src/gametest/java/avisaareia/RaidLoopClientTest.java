package avisaareia;

import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.ScoreHolder;
import org.lwjgl.glfw.GLFW;

/** Servidor de teste com a mesma sequência de comandos, menus e títulos. */
public final class RaidLoopClientTest implements FabricClientGameTest {
	static final class Scenario {
		boolean enabled = true, fighting, rewardSpawned, badMenu, ignoreDifficulty;
		int spawned, commands, joins, clicks, rewards, empty;
		int difficultyChoices;
		RaidDifficulty selected = RaidDifficulty.EASY, expected = RaidDifficulty.HARD;
		RaidIsland selectedIsland = RaidIsland.KRAKEN, expectedIsland = RaidIsland.KRAKEN;
		Runnable pending; int delay;
		boolean defeatAfterHandoff;
		net.minecraft.server.network.ServerGamePacketListenerImpl previousListener;
		void lines(ServerPlayer player, String... values) {
			var board = player.level().getScoreboard(); var objective = board.getObjective("loop");
			for (var holder : java.util.List.copyOf(board.getTrackedPlayers())) board.resetSinglePlayerScore(holder, objective);
			int value = values.length;
			for (String text : values) board.getOrCreatePlayerScore(ScoreHolder.forNameOnly(text), objective).set(value--);
		}
		void menu(ServerPlayer player, int step) {
			String title = step == 0 ? "\uE128ѕᴀǫᴜᴇ" : step == 1 ? "\uE128ѕᴇʟᴇᴄɪᴏɴᴇ ᴜᴍᴀ ᴄɪᴅᴀᴅᴇ" : step == 2 ? "SAQUE — TRIPULAÇÃO" : "SELECIONE UMA DIFICULDADE";
			String label = step == 0 ? (badMenu ? "Opções indisponíveis" : "Iniciar saque") : step == 1 ? "Ilha Kraken" : "Iniciar";
			int target = step == 0 ? 11 : step == 1 ? 10 : 16;
			int rows = step == 0 || step == 3 ? 3 : 4;
			var box = new SimpleContainer(rows * 9);
			ItemStack token = new ItemStack(Items.EMERALD); token.set(DataComponents.CUSTOM_NAME, Component.literal(label)); box.setItem(target, token);
			if (step == 1) {
				for (int row = 0; row < 3; row++) for (int col = 0; col < 3; col++) {
					var tile = new ItemStack((col + row) % 2 == 0 ? Items.PAPER : Items.EMERALD);
					tile.set(DataComponents.CUSTOM_NAME, Component.literal("Ilha Kraken"));
					tile.set(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(java.util.List.of(Component.literal("Poder recomendado: 1,061"), Component.literal("Poder atual: 483"), Component.literal("Clique para selecionar."))));
					box.setItem(row * 9 + col, tile);
				}
				var pantanal = new ItemStack(Items.MOSS_BLOCK); pantanal.set(DataComponents.CUSTOM_NAME, Component.literal("Ilha Pantanal")); box.setItem(15, pantanal);
			} else { ItemStack other = new ItemStack(Items.GOLD_INGOT); other.set(DataComponents.CUSTOM_NAME, Component.literal("Recompensas")); box.setItem(2, other); }
			if (step == 0) { var decoy = new ItemStack(Items.PAPER); decoy.set(DataComponents.CUSTOM_NAME, Component.literal("Ilha Kraken")); box.setItem(20, decoy); }
			if (step == 2) {
				token.set(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(java.util.List.of(Component.literal("Cidade: " + selectedIsland.label()))));
				var difficulty = new ItemStack(Items.ENDER_PEARL); difficulty.set(DataComponents.CUSTOM_NAME, Component.literal("Dificuldade"));
				difficulty.set(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(java.util.List.of(Component.literal("Maiores dificuldades oferecem maiores recompensas."), Component.literal("Dificuldade: " + selected.label), Component.literal("Clique para alterá-la."))));
				box.setItem(24, difficulty);
			}
			if (step == 3) {
				box.clearContent(); int option = 0;
				for (RaidDifficulty value : RaidDifficulty.values()) { var item = new ItemStack(Items.PLAYER_HEAD); item.set(DataComponents.CUSTOM_NAME, Component.literal(value.label)); box.setItem(10 + option++ * 2, item); }
			}
			player.openMenu(new SimpleMenuProvider((id, inventory, owner) -> new ChestMenu(rows == 3 ? MenuType.GENERIC_9x3 : MenuType.GENERIC_9x4, id, inventory, box, rows) {
				@Override public void clicked(int slot, int button, ClickType kind, Player who) {
					boolean valid = step == 2 ? slot == 16 || slot == 24 : step == 3 ? slot >= 10 && slot <= 16 && slot % 2 == 0 : step == 1 ? slot == target || slot == 15 : slot == target;
					if (!valid || badMenu) throw new AssertionError("Clicou em uma opção não autorizada: " + slot);
					clicks++;
					pending = () -> {
						player.closeContainer();
						if (step == 0) menu(player, 1);
						else if (step == 1) { selectedIsland = slot == 15 ? RaidIsland.PANTANAL : RaidIsland.KRAKEN; selected = RaidDifficulty.EASY; menu(player, 2); }
						else if (step == 2 && slot == 24) menu(player, 3);
						else if (step == 3) { difficultyChoices++; if (!ignoreDifficulty) selected = RaidDifficulty.values()[(slot - 10) / 2]; menu(player, 2); }
						else join(player);
					}; delay = 20;
				}
			}, Component.literal(title)));
		}
		void join(ServerPlayer player) {
			if (!selectedIsland.id().equals(expectedIsland.id())) throw new AssertionError("Iniciou na ilha errada: " + selectedIsland);
			if (selected != expected) throw new AssertionError("Iniciou na dificuldade errada: " + selected + ", esperada: " + expected);
			joins++; fighting = true; rewardSpawned = false;
			var level = player.level().getServer().overworld();
			player.teleportTo(level, 10.5, 65, .5, Set.of(), -90, 0, false); player.setHealth(20);
			lines(player, "Cidade: " + selectedIsland.label(), "Siga o caminho!", "Mobs restantes: 1");
			if (selectedIsland.pantanal()) {
				var skeleton = new net.minecraft.world.entity.monster.skeleton.Skeleton(EntityType.SKELETON, level); skeleton.setNoAi(true);
				skeleton.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
				skeleton.setPos(13.5, 65, .5); skeleton.setHealth(2); level.addFreshEntity(skeleton); return;
			}
			var zombie = new net.minecraft.world.entity.monster.zombie.Zombie(EntityType.ZOMBIE, level);
			// Evita que o sol mate o alvo de teste antes de carregar o combate.
			zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
			zombie.setNoAi(true); zombie.setPos(13.5, 65, .5); zombie.setHealth(2); level.addFreshEntity(zombie);
		}
	}
	@Override public void runTest(ClientGameTestContext context) {
		if ((Boolean.getBoolean("avisaareia.raidReplay") && !Boolean.getBoolean("avisaareia.includeRaidRegression")) || Boolean.getBoolean("avisaareia.benchmark") || Boolean.getBoolean("avisaareia.navigationOnly") || Boolean.getBoolean("avisaareia.combatOnly") || Integer.getInteger("avisaareia.combatUntil", 5) < 5) return;
		Scenario scenario = new Scenario();
		CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
			dispatcher.register(Commands.literal("saque").executes(command -> { if (scenario.enabled) { scenario.commands++; scenario.menu(command.getSource().getPlayerOrException(), 0); } return 1; }));
			dispatcher.register(Commands.literal("spawn").executes(command -> {
				if (!scenario.enabled) return 1;
				scenario.spawned++; scenario.fighting = false;
				ServerPlayer player = command.getSource().getPlayerOrException(); var server = player.level().getServer();
				var hub = scenario.spawned == 1 ? server.getLevel(Level.NETHER) : server.overworld();
				player.teleportTo(hub, 2.5, 80, .5, Set.of(), -90, 0, false); scenario.lines(player, "RANKUP");
				if (scenario.spawned == 1) reconfigure(scenario, player);
				return 1;
			}));
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (scenario.enabled && scenario.pending != null && --scenario.delay <= 0) { Runnable action = scenario.pending; scenario.pending = null; action.run(); }
			if (scenario.enabled && scenario.defeatAfterHandoff && !server.getPlayerList().getPlayers().isEmpty()) {
				var player = server.getPlayerList().getPlayers().getFirst();
				if (player.connection != scenario.previousListener) {
					scenario.defeatAfterHandoff = false;
					player.connection.send(new ClientboundSetTitleTextPacket(Component.literal("Derrota!")));
				}
			}
			if (!scenario.enabled || !scenario.fighting || scenario.rewardSpawned || server.getPlayerList().getPlayers().isEmpty()) return;
			var level = server.overworld();
			if (!level.getEntitiesOfClass(LivingEntity.class, new AABB(0, 63, -8, 25, 69, 8), AutoSaque::enemy).stream().allMatch(e -> !e.isAlive())) return;
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			scenario.rewardSpawned = true; scenario.lines(player, "Cidade: Ilha Kraken", "Colete a recompensa!", "Mobs restantes: 0");
			var body = new net.minecraft.world.entity.Interaction(EntityType.INTERACTION, level); body.setPos(16.5, 65, .5); body.addTag("loop_reward"); level.addFreshEntity(body);
			var label = new Display.TextDisplay(EntityType.TEXT_DISPLAY, level); label.setPos(16.5, 67, .5); label.setText(Component.literal("Colete a recompensa!")); level.addFreshEntity(label);
		});
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (scenario.enabled && !level.isClientSide() && entity.getTags().contains("loop_reward")) {
				scenario.rewards++; entity.discard();
				ServerPlayer owner = (ServerPlayer) player;
				if (scenario.rewards == 2) {
					scenario.empty++;
					owner.connection.send(new ClientboundSetTitleTextPacket(Component.literal("Azar!")));
					owner.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("Você não encontrou nada.")));
				} else if (scenario.rewards != 3) {
					owner.connection.send(new ClientboundSetTitleTextPacket(Component.literal("Recompensa!")));
					owner.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("Você encontrou +15 Limite de Armazém.")));
				} else owner.sendSystemMessage(Component.literal("Você encontrou 2 Chaves Ouro."));
				return InteractionResult.SUCCESS;
			}
			return InteractionResult.PASS;
		});
		try (var world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("difficulty peaceful"); server.runCommand("gamemode creative @p");
			server.runCommand("gamerule minecraft:keep_inventory true");
			server.runCommand("forceload add -16 -16 32 16");
			server.runCommand("execute in minecraft:the_nether run forceload add -16 -16 16 16");
			context.waitTicks(30);
			server.runCommand("fill -4 64 -8 26 64 8 bedrock"); server.runCommand("fill -4 65 -8 26 69 8 air");
			server.runCommand("fill -4 79 -4 8 79 4 bedrock"); server.runCommand("fill -4 80 -4 8 84 4 air");
			server.runCommand("execute in minecraft:the_nether run fill -4 79 -4 8 79 4 bedrock");
			server.runCommand("execute in minecraft:the_nether run fill -4 80 -4 8 84 4 air");
			server.runCommand("scoreboard objectives add loop dummy SAQUE"); server.runCommand("scoreboard objectives setdisplay sidebar loop");
			server.runCommand("give @p netherite_sword[enchantments={\"minecraft:sharpness\":5},unbreakable={}]");
			server.runCommand("tp @p 2.5 80 0.5 -90 0");
			server.runOnServer(s -> scenario.lines(s.getPlayerList().getPlayers().getFirst(), "RANKUP"));
			world.getClientWorld().waitForChunksRender(); context.waitTicks(5);
			server.runCommand("difficulty easy"); server.runCommand("gamemode survival @p"); context.waitTicks(5);
			int before = context.computeOnClient(client -> { AvisaAreia.raidRewards().server("local"); return AvisaAreia.raidRewards().total(); });
			int emptyBefore = context.computeOnClient(client -> AvisaAreia.raidRewards().emptyCount());
			context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
			context.runOnClient(client -> selectDifficulty(RaidDifficulty.HARD));
			String remoteStart = null;
			if (Boolean.getBoolean("avisaareia.discordTest")) {
				context.runOnClient(client -> AvisaAreia.discord().start(true));
				context.waitFor(client -> java.nio.file.Files.exists(AvisaAreia.discord().directory().resolve("status.json")), 100);
				String expired = remote(context, "iniciar", true, null);
				check(!remoteReply(context, expired).get("ok").getAsBoolean() && scenario.commands == 0, "Discord recusou pedido expirado sem enviar /saque");
				remoteStart = remote(context, "iniciar", false, null);
				check(remoteReply(context, remoteStart).get("ok").getAsBoolean(), "Discord iniciou o ciclo pela thread do Minecraft e confirmou execução");
			} else context.getInput().pressKey(GLFW.GLFW_KEY_H);
			check(context.computeOnClient(client -> AvisaAreia.raidLoop().isActive()), "H iniciou ciclo no hub");
			context.waitFor(client -> scenario.commands >= 5 || !AvisaAreia.raidLoop().isActive(), 2400);
			check(context.computeOnClient(client -> AvisaAreia.raidLoop().isActive()) && scenario.rewards >= 4 && scenario.spawned >= 4 && scenario.empty == 1,
				"completou quatro runs com um baú vazio e reiniciou: prêmios=" + (scenario.rewards - scenario.empty) + " vazios=" + scenario.empty + " spawn=" + scenario.spawned + " menus=" + scenario.commands);
			check(scenario.clicks >= 20 && scenario.joins >= 4 && scenario.difficultyChoices >= 4, "configurou Difícil e confirmou a Tripulação em todas as quatro runs");
			check(context.computeOnClient(client -> AvisaAreia.raidLoop().listenerChanges() >= 1), "continuou após renovar a conexão de jogo no /spawn");
			check(context.computeOnClient(client -> AvisaAreia.raidRewards().total() == before + scenario.rewards - scenario.empty), "contou título e subtítulo apenas uma vez e excluiu baú vazio");
			check(context.computeOnClient(client -> AvisaAreia.raidRewards().emptyCount() == emptyBefore + 1), "registrou azar separadamente e continuou a próxima run");
			check(context.computeOnClient(client -> AvisaAreia.raidRewards().lines().stream().anyMatch(line -> line.contains("Limite de Armazém"))
				&& AvisaAreia.raidRewards().lines().stream().anyMatch(line -> line.contains("Chaves Ouro"))), "histórico contém as descrições reais");
			context.waitFor(client -> client.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>, 80);
			if (Boolean.getBoolean("avisaareia.discordTest")) {
				String stop = remote(context, "parar", false, null);
				check(remoteReply(context, stop).get("ok").getAsBoolean(), "Discord parou o ciclo mesmo dentro do menu");
				remote(context, "iniciar", false, remoteStart); context.waitTicks(20);
				check(context.computeOnClient(client -> !AvisaAreia.raidLoop().isActive()), "repetir o mesmo ID não reiniciou a automação");
				String status = remote(context, "status", false, null);
				check(remoteReply(context, status).get("ok").getAsBoolean(), "Discord leu status sem iniciar nem parar outra instância");
			} else context.getInput().pressKey(GLFW.GLFW_KEY_H);
			check(context.computeOnClient(client -> !AvisaAreia.raidLoop().isActive()), "H interrompeu dentro do menu");
			context.takeScreenshot("saque-ciclo-recompensas");
			context.runOnClient(client -> { client.player.closeContainer(); client.setScreen(null); }); context.waitTicks(3);
			// H pode retomar uma seleção que o usuário já deixou aberta.
			for (int stage : new int[] {1, 2, 3}) {
				int beforeJoin = scenario.joins;
				server.runOnServer(s -> scenario.menu(s.getPlayerList().getPlayers().getFirst(), stage));
				context.waitFor(client -> client.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>, 40);
				context.getInput().pressKey(GLFW.GLFW_KEY_H);
				check(context.computeOnClient(client -> AvisaAreia.raidLoop().isActive()), "H retomou o menu já aberto na etapa " + stage);
				context.waitFor(client -> scenario.joins > beforeJoin || !AvisaAreia.raidLoop().isActive(), 200);
				check(scenario.joins > beforeJoin && context.computeOnClient(client -> AvisaAreia.raidLoop().isActive()), "concluiu a entrada a partir da etapa " + stage);
				context.getInput().pressKey(GLFW.GLFW_KEY_H);
				context.runOnClient(client -> { client.player.closeContainer(); client.setScreen(null); }); context.waitTicks(3);
			}
			for (RaidDifficulty value : new RaidDifficulty[] {RaidDifficulty.EASY, RaidDifficulty.NORMAL, RaidDifficulty.IMPOSSIBLE}) {
				context.runOnClient(client -> selectDifficulty(value));
				scenario.expected = value; scenario.selected = value == RaidDifficulty.EASY ? RaidDifficulty.NORMAL : RaidDifficulty.EASY;
				int beforeJoin = scenario.joins;
				server.runOnServer(s -> scenario.menu(s.getPlayerList().getPlayers().getFirst(), 2));
				context.waitFor(client -> client.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>, 40);
				context.getInput().pressKey(GLFW.GLFW_KEY_H);
				context.waitFor(client -> scenario.joins > beforeJoin || !AvisaAreia.raidLoop().isActive(), 200);
				check(scenario.joins > beforeJoin && scenario.selected == value, "selecionou a opção configurada: " + value.label);
				context.getInput().pressKey(GLFW.GLFW_KEY_H);
				context.runOnClient(client -> { client.player.closeContainer(); client.setScreen(null); }); context.waitTicks(3);
			}
			context.runOnClient(client -> selectDifficulty(RaidDifficulty.HARD)); scenario.expected = RaidDifficulty.HARD;
			// O lançamento por um inimigo não é uma decisão de desligar o ciclo.
			for (int impulse = 0; impulse < 3; impulse++) {
				scenario.pending = null; scenario.fighting = false; scenario.rewardSpawned = true;
				server.runCommand("kill @e[type=!player]");
				server.runCommand("effect clear @p");
				server.runOnServer(s -> {
					var player = s.getPlayerList().getPlayers().getFirst();
					player.teleportTo(s.overworld(), 10.5, 65, .5, Set.of(), -90, 0, false); player.setHealth(20);
					scenario.lines(player, "Cidade: Ilha Kraken", "Mobs restantes: 1");
					var dummy = new net.minecraft.world.entity.monster.zombie.Zombie(EntityType.ZOMBIE, s.overworld());
					dummy.setNoAi(true); dummy.setInvulnerable(true); dummy.setPos(13.5, 65, .5); s.overworld().addFreshEntity(dummy);
				});
				context.waitTicks(5); context.runOnClient(client -> AvisaAreia.raidLoop().start());
				context.waitFor(client -> AvisaAreia.autoSaque().isActive(), 100); context.waitTicks(5);
				final int kind = impulse;
				server.runOnServer(s -> {
					var player = s.getPlayerList().getPlayers().getFirst();
					if (kind == 0) {
						player.setDeltaMovement(.05, 1.1, .04);
						player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(player));
					} else if (kind == 1) player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.LEVITATION, 40, 3));
					else player.teleportTo(s.overworld(), player.getX(), player.getY() + 6, player.getZ(), Set.of(), player.getYRot(), player.getXRot(), false);
				});
				double maxHeight = 65, maxFall = 0; boolean landed = false;
				for (int tick = 0; tick < 160; tick++) {
					context.waitTick();
					if (!context.computeOnClient(client -> AvisaAreia.raidLoop().isActive() && AvisaAreia.autoSaque().isActive()))
						throw new AssertionError("Ciclo parou no impulso " + impulse + " tick=" + tick);
					maxHeight = Math.max(maxHeight, context.computeOnClient(client -> client.player.getY()));
					maxFall = Math.max(maxFall, context.computeOnClient(client -> (double) client.player.fallDistance));
					if (tick > 10 && maxHeight > 67.5 && context.computeOnClient(client -> client.player.onGround())) { landed = true; break; }
				}
				check(landed && maxFall > 2.5, "aterrissou depois de queda real sem desligar: tipo=" + impulse + " altura=" + maxHeight + " queda=" + maxFall);
				context.takeScreenshot("saque-lancamento-" + impulse);
				int beforeJoin = scenario.joins;
				server.runCommand("kill @e[type=!player]");
				scenario.fighting = true; scenario.rewardSpawned = false;
				context.waitFor(client -> scenario.joins > beforeJoin || !AvisaAreia.raidLoop().isActive(), 400);
				check(scenario.joins > beforeJoin && context.computeOnClient(client -> AvisaAreia.raidLoop().rounds() == 1 && AvisaAreia.raidLoop().defeats() == 0), "pousou, coletou e iniciou outra run após o impulso " + impulse);
				context.runOnClient(client -> { AvisaAreia.raidLoop().stop("fim do teste de lançamento"); client.player.closeContainer(); client.setScreen(null); });
				context.waitTicks(3);
			}
			// Tanto a derrota anunciada pelo servidor quanto a morte vanilla reiniciam.
			for (int failure = 0; failure < 3; failure++) {
				boolean vanillaDeath = failure == 1, handoff = failure == 2;
				scenario.pending = null; scenario.fighting = false;
				server.runCommand("kill @e[type=!player]");
				server.runOnServer(s -> {
					var player = s.getPlayerList().getPlayers().getFirst();
					player.teleportTo(s.overworld(), 2.5, 80, .5, Set.of(), -90, 0, false); player.setHealth(20); scenario.lines(player, "RANKUP");
				});
				context.waitTicks(5);
				context.runOnClient(client -> AvisaAreia.raidLoop().start());
				context.waitFor(client -> AvisaAreia.autoSaque().isActive() || !AvisaAreia.raidLoop().isActive(), 250);
				check(context.computeOnClient(client -> AvisaAreia.autoSaque().isActive()), "iniciou partida para testar derrota");
				server.runOnServer(s -> {
					var player = s.getPlayerList().getPlayers().getFirst(); player.setHealth(10);
					var dummy = new net.minecraft.world.entity.monster.zombie.Zombie(EntityType.ZOMBIE, s.overworld());
					dummy.setNoAi(true); dummy.setInvulnerable(true); dummy.setPos(player.getX() + 3, player.getY(), player.getZ()); s.overworld().addFreshEntity(dummy);
				});
				context.runOnClient(client -> {
					client.mouseHandler.releaseMouse();
					GLFW.glfwSetWindowAttrib(client.getWindow().handle(), GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
					GLFW.glfwShowWindow(client.getWindow().handle());
				});
				context.waitTicks(3);
				context.runOnClient(client -> { GLFW.glfwIconifyWindow(client.getWindow().handle()); client.setWindowActive(false); });
				context.waitTicks(3);
				check(context.computeOnClient(client -> GLFW.glfwGetWindowAttrib(client.getWindow().handle(), GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE), "janela realmente minimizada antes da derrota");
				context.runOnClient(client -> ((avisaareia.gametest.mixin.BackgroundWindowAccessor) (Object) client.getWindow()).avisaareiaTest$setIconified(true));
				context.waitTicks(22); // inclui frames e um mapa do terreno no diagnóstico.
				int beforeSpawn = scenario.spawned, beforeJoin = scenario.joins;
				server.runOnServer(s -> {
					scenario.fighting = false; scenario.rewardSpawned = true;
					var player = s.getPlayerList().getPlayers().getFirst();
					if (handoff) {
						scenario.previousListener = player.connection; scenario.defeatAfterHandoff = true;
						reconfigure(scenario, player);
					} else {
						player.connection.send(new ClientboundSetTitleTextPacket(Component.literal("Derrota!")));
						player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("Você foi derrotado.")));
					}
				});
				if (vanillaDeath) server.runCommand("kill @p");
				context.waitFor(client -> scenario.joins > beforeJoin || !AvisaAreia.raidLoop().isActive(), 400);
				check(scenario.spawned == beforeSpawn + 1 && scenario.joins == beforeJoin + 1
					&& context.computeOnClient(client -> AvisaAreia.raidLoop().isActive() && AvisaAreia.raidLoop().defeats() == 1
						&& AvisaAreia.raidLoop().rounds() == 0 && client.player.isAlive() && !(client.screen instanceof net.minecraft.client.gui.screens.PauseScreen)),
					"derrota reiniciou sem contar recompensa nem abrir Escape; morte vanilla=" + vanillaDeath + " troca antes do título=" + handoff);
				check(scenario.selected == RaidDifficulty.HARD, "preservou Difícil depois da derrota");
				try (var files = java.nio.file.Files.list(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("avisa-areia/saque"))) {
					var latest = files.filter(path -> path.getFileName().toString().startsWith("derrota-")).max(java.util.Comparator.comparing(path -> path.getFileName().toString())).orElseThrow();
					var incident = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(latest)).getAsJsonObject();
					check(incident.getAsJsonObject("outcome").get("result").getAsString().equals("derrota") && !incident.getAsJsonArray("frames").isEmpty()
						&& !incident.getAsJsonArray("terrain").isEmpty(), "salvou o histórico e o terreno da derrota para reprodução");
					var frame = incident.getAsJsonArray("frames").get(0).getAsJsonObject();
					check(frame.getAsJsonObject("player").has("x") && frame.getAsJsonObject("player").has("y")
						&& frame.getAsJsonObject("player").has("z") && frame.has("attackSpeed")
						&& incident.getAsJsonObject("outcome").has("version"), "diagnóstico tem coordenadas estáveis, atributos e versão");
				} catch (java.io.IOException exception) { throw new java.io.UncheckedIOException(exception); }
				context.waitFor(client -> AvisaAreia.autoSaque().isActive() || !AvisaAreia.raidLoop().isActive(), 100);
				check(context.computeOnClient(client -> AvisaAreia.autoSaque().isActive()), "retomou o combate depois da derrota");
				context.runOnClient(RaidLoopClientTest::restoreWindow);
				context.getInput().pressKey(GLFW.GLFW_KEY_H);
				context.runOnClient(client -> { client.player.closeContainer(); client.setScreen(null); }); context.waitTicks(3);
			}
			scenario.selected = RaidDifficulty.EASY; scenario.ignoreDifficulty = true;
			int beforeWrongJoin = scenario.joins;
			server.runOnServer(s -> scenario.menu(s.getPlayerList().getPlayers().getFirst(), 2));
			context.waitFor(client -> client.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>, 40);
			context.getInput().pressKey(GLFW.GLFW_KEY_H);
			context.waitFor(client -> !AvisaAreia.raidLoop().isActive(), 400);
			check(scenario.joins == beforeWrongJoin, "não iniciou quando o servidor voltou mostrando Fácil em vez de Difícil");
			scenario.ignoreDifficulty = false;
			context.runOnClient(client -> { client.player.closeContainer(); client.setScreen(null); }); context.waitTicks(3);
			server.runOnServer(s -> {
				scenario.fighting = false;
				var player = s.getPlayerList().getPlayers().getFirst();
				for (var entity : s.overworld().getEntitiesOfClass(LivingEntity.class, new AABB(0, 63, -8, 25, 69, 8), AutoSaque::enemy)) entity.discard();
				player.teleportTo(s.overworld(), 2.5, 80, .5, Set.of(), -90, 0, false); scenario.lines(player, "RANKUP");
			});
			context.waitTicks(5);
			scenario.badMenu = true;
			context.runOnClient(client -> AvisaAreia.raidLoop().start());
			int clicksBefore = scenario.clicks;
			context.waitFor(client -> !AvisaAreia.raidLoop().isActive(), 360);
			check(scenario.clicks == clicksBefore, "menu desconhecido interrompeu sem clicar noutra opção");
			context.runOnClient(client -> { client.player.closeContainer(); client.setScreen(null); });
		} finally { scenario.enabled = false; context.runOnClient(client -> { restoreWindow(client); AvisaAreia.raidLoop().stop("fim do teste"); selectDifficulty(RaidDifficulty.HARD); }); }
	}
	static String remote(ClientGameTestContext context, String action, boolean expired, String reuse) {
		String id = reuse == null ? java.util.UUID.randomUUID().toString() : reuse;
		long now = System.currentTimeMillis() - (expired ? 30000 : 0);
		context.runOnClient(client -> {
			var request = new DiscordProtocol.Request(id, AvisaAreia.discord().bootId(), action, now, now + 10000);
			try { java.nio.file.Files.writeString(AvisaAreia.discord().directory().resolve("commands").resolve(id + ".json"), new com.google.gson.Gson().toJson(request)); }
			catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
		});
		return id;
	}
	static com.google.gson.JsonObject remoteReply(ClientGameTestContext context, String id) {
		context.waitFor(client -> java.nio.file.Files.exists(AvisaAreia.discord().directory().resolve("replies").resolve(id + ".json")), 100);
		return context.computeOnClient(client -> {
			try { return com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(AvisaAreia.discord().directory().resolve("replies").resolve(id + ".json"))).getAsJsonObject(); }
			catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
		});
	}
	private static void restoreWindow(net.minecraft.client.Minecraft client) {
		GLFW.glfwRestoreWindow(client.getWindow().handle()); GLFW.glfwHideWindow(client.getWindow().handle());
		((avisaareia.gametest.mixin.BackgroundWindowAccessor) (Object) client.getWindow()).avisaareiaTest$setIconified(false);
		client.setWindowActive(true);
	}
	private static void reconfigure(Scenario scenario, ServerPlayer player) {
		var server = player.level().getServer();
		var network = server.getConnection().getConnections().stream().filter(item -> item.getPacketListener() == player.connection).findFirst().orElseThrow();
		player.connection.switchToConfig();
		// Inicia o protocolo após o reconhecimento do cliente, como o proxy real.
		Thread.ofVirtual().start(() -> {
			for (int attempt = 0; attempt < 500 && scenario.enabled; attempt++) {
				if (network.getPacketListener() instanceof net.minecraft.server.network.ServerConfigurationPacketListenerImpl configuration) {
					server.execute(configuration::startConfiguration); return;
				}
				try { Thread.sleep(10); } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); return; }
			}
		});
	}
	private static void selectDifficulty(RaidDifficulty value) { try { AvisaAreia.raidOptions().select(value); } catch (java.io.IOException ex) { throw new java.io.UncheckedIOException(ex); } }
	private static void check(boolean value, String description) { if (!value) throw new AssertionError(description); AvisaAreia.LOGGER.info("[gametest ciclo] ok: {}", description); }
}
