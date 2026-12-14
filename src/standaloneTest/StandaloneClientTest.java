package avisaareia;

import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.ScoreHolder;
import org.lwjgl.glfw.GLFW;

/** Run with stale contact state from an older installation; H must still work. */
public final class StandaloneClientTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        Path data=net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("avisa-areia");
        if(!Files.exists(data.resolve("attention.json")))throw new AssertionError("Missing historical pause fixture");
        try(var world=context.worldBuilder().create()) {
            var server=world.getServer();
            for(String command:java.util.List.of("gamerule minecraft:spawn_mobs false", "gamemode creative @p",
                "fill -8 64 -8 32 64 8 stone", "fill -8 65 -8 32 69 8 air", "tp @p 0.5 65 0.5 -90 0",
                "give @p netherite_sword[unbreakable={}]", "scoreboard objectives add standalone dummy SAQUE",
                "scoreboard objectives setdisplay sidebar standalone"))server.runCommand(command);
            server.runOnServer(s->{var board=s.getScoreboard();var objective=board.getObjective("standalone");
                board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("Cidade: Ilha Kraken"),objective).set(3);
                board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("Siga o caminho"),objective).set(2);
                board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("Onda: 1/6"),objective).set(1);
            });
            context.waitTicks(12);
            context.runOnClient(client->{client.options.pauseOnLostFocus=false;client.setScreen(null);client.player.getInventory().setSelectedSlot(0);});
            context.getInput().pressKey(GLFW.GLFW_KEY_H);
            context.waitFor(client->AvisaAreia.autoSaque().isActive(),100);
            check(context.computeOnClient(client->AvisaAreia.raidLoop().isActive()),"H starts standalone despite historical contact pause");
            server.runOnServer(s->{var player=s.getPlayerList().getPlayers().getFirst();player.sendSystemMessage(Component.literal("ADMIN: "+player.getName().getString()+", responda"));});
            context.waitTicks(8);
            check(context.computeOnClient(client->AvisaAreia.raidLoop().isActive()&&AvisaAreia.autoSaque().isActive()),"Chat mention does not impose an external unlock");
            check(!Files.exists(data.resolve("discord")),"No local Discord bridge created");
            context.getInput().pressKey(GLFW.GLFW_KEY_H);
            context.waitFor(client->!AvisaAreia.raidLoop().isActive()&&!AvisaAreia.autoSaque().isActive(),40);
            check(true,"H stops standalone locally");
        } finally {context.runOnClient(client->AvisaAreia.raidLoop().stop("fim do teste standalone"));}
    }
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);AvisaAreia.LOGGER.info("[standalone test] ok: {}",message);}
}
