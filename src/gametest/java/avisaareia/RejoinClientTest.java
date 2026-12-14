package avisaareia;

import com.google.gson.Gson;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** TCP real, login de teste, bussola, RankUP e menus reais de inventario. */
public final class RejoinClientTest implements FabricClientGameTest {
	private boolean enabled = true, denyLogin, wrongMenu;
	private int logins, selected, compassClicks;
	@Override public void runTest(ClientGameTestContext context) {
		if (!Boolean.getBoolean("avisaareia.rejoinTest")) return;
		var raid = new RaidLoopClientTest.Scenario();
		CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
			dispatcher.register(Commands.literal("login").then(Commands.argument("password", StringArgumentType.word()).executes(command -> {
				if (!enabled) return 0;
				logins++; var player = command.getSource().getPlayerOrException();
				if (denyLogin) { player.sendSystemMessage(Component.literal("Senha incorreta.")); return 0; }
				if (!StringArgumentType.getString(command, "password").equals("dummy-test-only")) throw new AssertionError("Login incorreto");
				player.getInventory().setItem(4, new ItemStack(Items.COMPASS));
				return 1;
			})));
			dispatcher.register(Commands.literal("saque").executes(command -> { if (enabled) { raid.commands++; raid.menu(command.getSource().getPlayerOrException(), 0); } return 1; }));
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			if (!enabled) return;
			handler.player.getInventory().clearContent();
			handler.player.teleportTo(2.5, 65, .5);
			raid.lines(handler.player, "LOBBY");
		});
		UseItemCallback.EVENT.register((player, world, hand) -> {
			if (!enabled || !(player instanceof ServerPlayer who) || !player.getItemInHand(hand).is(Items.COMPASS)) return InteractionResult.PASS;
			compassClicks++;
			var box = new SimpleContainer(27);
			var item = new ItemStack(Items.CHEST); item.set(DataComponents.CUSTOM_NAME, Component.literal("RANKUP")); box.setItem(13, item);
			who.openMenu(new SimpleMenuProvider((id, inventory, owner) -> new ChestMenu(MenuType.GENERIC_9x3, id, inventory, box, 3) {
				@Override public void clicked(int slot, int button, ClickType kind, Player user) {
					if (slot != 13 || wrongMenu) throw new AssertionError("Clicou no menu errado");
					selected++;
					raid.pending = () -> { who.closeContainer(); who.getInventory().clearContent(); who.getInventory().setItem(0, new ItemStack(Items.NETHERITE_SWORD)); raid.lines(who, "RANKUP"); };
					raid.delay = 20;
				}
			}, Component.literal(wrongMenu ? "Outro menu" : "Selecione um servidor.")));
			return InteractionResult.SUCCESS;
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (enabled && raid.pending != null && --raid.delay <= 0) { var pending = raid.pending; raid.pending = null; pending.run(); }
		});
		var properties = new Properties(); properties.setProperty("online-mode", "false");
		try (var server = context.worldBuilder().createServer(properties)) {
			server.runCommand("gamerule minecraft:spawn_mobs false"); server.runCommand("difficulty easy");
			server.runCommand("forceload add -16 -16 32 16"); context.waitTicks(20);
			server.runCommand("fill -4 64 -8 26 64 8 bedrock"); server.runCommand("fill -4 65 -8 26 69 8 air");
			server.runCommand("scoreboard objectives add loop dummy SAQUE"); server.runCommand("scoreboard objectives setdisplay sidebar loop");
			int port = server.computeOnServer(s -> s.getPort());
			Path config = Path.of("rejoin-gametest.json").toAbsolutePath();
			try { Files.writeString(config, new Gson().toJson(Map.of("server", "localhost:" + port, "password", "dummy-test-only", "selector", "RankUP"))); }
			catch (Exception error) { throw new RuntimeException(error); }
			context.runOnClient(client -> { AvisaAreia.rejoin().configForTest(config); AvisaAreia.discord().start(true); selectHard(); client.options.pauseOnLostFocus = false; });
			server.connect();
			try {
				context.waitTicks(15);
				context.waitFor(client -> Files.isDirectory(AvisaAreia.discord().directory().resolve("commands")), 100);
				String expired = RaidLoopClientTest.remote(context, "rejoin", true, null);
				check(!RaidLoopClientTest.remoteReply(context, expired).get("ok").getAsBoolean() && context.computeOnClient(client -> client.level != null && !AvisaAreia.rejoin().isActive()), "rejoin expirado recusado sem desconectar");
				start(context);
				context.waitFor(client -> !AvisaAreia.rejoin().isActive(), 2000);
				check(context.computeOnClient(client -> AvisaAreia.rejoin().status().startsWith("Reconectado") && AvisaAreia.raidLoop().isActive()), "reconectou por TCP, login, bussola, RankUP, dificuldade e combate confirmados");
				check(logins == 1 && selected == 1 && compassClicks == 1 && raid.joins == 1 && raid.selected == RaidDifficulty.HARD, "uma acao por etapa e dificuldade Dificil preservada");
				check(RaidLoopClientTest.remoteReply(context, RaidLoopClientTest.remote(context, "desconectar", false, null)).get("ok").getAsBoolean(), "Discord confirmou desconexao pela ponte local");
				context.waitFor(client -> client.level == null, 100);
				check(context.computeOnClient(client -> !AvisaAreia.isAutomationActive()), "desconectar parou todas as automacoes mantendo cliente aberto");
				start(context);
				context.waitFor(client -> !AvisaAreia.rejoin().isActive(), 2000);
				check(logins == 2 && selected == 2 && raid.joins == 2 && context.computeOnClient(client -> AvisaAreia.rejoin().status().startsWith("Reconectado")), "rejoin tambem funciona ja desconectado");
				denyLogin = true; start(context);
				context.waitFor(client -> !AvisaAreia.rejoin().isActive(), 1000);
				check(logins == 3 && selected == 2 && context.computeOnClient(client -> AvisaAreia.rejoin().status().contains("recusou o login")), "senha recusada interrompe sem clicar ou repetir login");
				denyLogin = false; wrongMenu = true; start(context);
				context.waitFor(client -> !AvisaAreia.rejoin().isActive(), 1300);
				check(selected == 2 && raid.joins == 2 && context.computeOnClient(client -> AvisaAreia.rejoin().status().contains("Tempo esgotado")), "menu desconhecido nao recebe clique nem inicia Saque");
				wrongMenu = false; start(context);
				check(RaidLoopClientTest.remoteReply(context, RaidLoopClientTest.remote(context, "parar", false, null)).get("ok").getAsBoolean(), "parar pelo Discord cancelou o rejoin");
				context.waitTicks(30);
				check(context.computeOnClient(client -> !AvisaAreia.rejoin().isActive() && !AvisaAreia.raidLoop().isActive()), "cancelamento impede retomar a tarefa");
				context.runOnClient(client -> {
					AvisaAreia.rejoin().start(client);
					var data = new net.minecraft.client.multiplayer.ServerData("teste", "localhost:" + port, net.minecraft.client.multiplayer.ServerData.Type.OTHER);
					net.minecraft.client.gui.screens.ConnectScreen.startConnecting(new net.minecraft.client.gui.screens.TitleScreen(), client,
						net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(data.ip), data, false, null);
					AvisaAreia.rejoin().cancel("interrompido por voce");
					check(!(client.screen instanceof net.minecraft.client.gui.screens.ConnectScreen) && !AvisaAreia.rejoin().isActive(), "cancelou tambem o canal de conexao ainda abrindo");
				});
			} finally {
				context.runOnClient(client -> { AvisaAreia.rejoin().cancel("teste concluido"); AvisaAreia.rejoin().configForTest(null); AvisaAreia.raidLoop().stop("teste concluido"); });
				context.runOnClient(client -> { if (client.level != null) client.disconnectFromWorld(Component.literal("Fim do teste")); });
				context.waitFor(client -> client.level == null, 100);
				try { Files.deleteIfExists(config); } catch (Exception ignored) {}
			}
		} finally { enabled = false; raid.enabled = false; context.runOnClient(client -> client.setScreen(new net.minecraft.client.gui.screens.TitleScreen())); }
	}
	private static void selectHard() { try { AvisaAreia.raidOptions().select(RaidDifficulty.HARD); } catch (Exception error) { throw new RuntimeException(error); } }
	private static void start(ClientGameTestContext context) {
		context.runOnClient(client -> client.setScreen(null));
		var reply = RaidLoopClientTest.remoteReply(context, RaidLoopClientTest.remote(context, "rejoin", false, null));
		check(reply.get("ok").getAsBoolean() && context.computeOnClient(client -> AvisaAreia.rejoin().isActive()), "Discord recebeu inicio da tentativa sem antecipar confirmacao final");
	}
	private static void check(boolean result, String message) { if (!result) throw new AssertionError(message); AvisaAreia.LOGGER.info("[gametest rejoin] ok: {}", message); }
}
