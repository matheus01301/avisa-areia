package avisaareia.gametest;

import avisaareia.AvisaAreia;
import java.util.List;
import java.util.Set;
import java.util.Properties;
import java.nio.file.Files;
import java.io.Reader;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import org.lwjgl.glfw.GLFW;

/**
 * Uma mina de pedra com um túnel em z = 0, montada enquanto o jogador está
 * longe: o cliente recebe tudo junto com o chunk, como no servidor.
 */
public class AvisaAreiaClientTest implements FabricClientGameTest {
	private static final int Y = 64;
	private static final BlockPos WALL = new BlockPos(5, Y, 1);      // na parede do túnel: à vista
	private static final BlockPos BURIED = new BlockPos(5, Y, 4);    // enterrada: pode ser minério falso
	private static final BlockPos FAR_WALL = new BlockPos(19, Y, 1); // na parede, mas longe do começo
	private static final BlockPos REVEALED = new BlockPos(4, Y + 2, 3);
	private static final BlockPos FAR_UPDATE = new BlockPos(26, Y - 2, 26);

	@Override
	public void runTest(ClientGameTestContext context) {
		if (Boolean.getBoolean("avisaareia.benchmark") || Boolean.getBoolean("avisaareia.raidOnly")) return;
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			server.runCommand("time set noon");
			server.runCommand("gamemode creative @p");
			server.runCommand("effect give @p night_vision infinite 0 true");
			server.runCommand("tp @p 3000 0 3000");
			context.waitTicks(60);

			server.runCommand("forceload add -16 -16 32 32");
			server.runCommand("fill -10 " + (Y - 4) + " -10 30 " + (Y + 4) + " 30 stone");
			server.runCommand("fill 0 " + Y + " 0 24 " + (Y + 1) + " 0 air");
			for (BlockPos pos : List.of(WALL, BURIED, FAR_WALL)) {
				setblock(server, pos, "sand");
			}
			context.waitTicks(5);

			server.runCommand("tp @p 2.5 " + Y + " 0.5 -90 0");
			singleplayer.getClientWorld().waitForChunksRender();
			context.waitTicks(30);
			check(highlighted(context).equals(Set.of(WALL)), "só a areia à vista no túnel, veio " + highlighted(context));
			context.takeScreenshot("avisaareia-1-areia-na-parede");

			context.getInput().pressKey(GLFW.GLFW_KEY_N);
			context.waitTicks(2);
			check(context.computeOnClient(client -> !AvisaAreia.isEnabled() && !AvisaAreia.isHighlightVisible()),
				"N desligou avisos e highlight");
			check(highlighted(context).isEmpty(), "desligar removeu os destaques ativos");
			setblock(server, REVEALED, "sand");
			context.waitTicks(5);
			check(highlighted(context).isEmpty() && context.computeOnClient(client -> AvisaAreia.sessionCount()) == 1,
				"areia recebida enquanto desligado não avisou nem contou");
			Properties config = new Properties();
			try (Reader reader = Files.newBufferedReader(FabricLoader.getInstance().getConfigDir().resolve("avisaareia.properties"))) {
				config.load(reader);
			} catch (java.io.IOException error) {
				throw new AssertionError(error);
			}
			check(config.getProperty("habilitado").equals("false"), "estado desligado salvo na configuração");
			context.takeScreenshot("avisaareia-2-desligado");
			command(context, "areia ligar");
			check(context.computeOnClient(client -> AvisaAreia.isEnabled() && AvisaAreia.isHighlightVisible()),
				"comando ligou avisos e highlight");
			check(highlighted(context).equals(Set.of(WALL, REVEALED)), "religar restaurou areia exposta e revelada");
			check(context.computeOnClient(client -> AvisaAreia.sessionCount()) == 2, "religar não duplicou a areia já conhecida");
			command(context, "areia highlight desligar");
			check(context.computeOnClient(client -> AvisaAreia.isEnabled() && !AvisaAreia.isHighlightVisible()),
				"highlight pode ser desligado sem desativar os avisos");
			command(context, "areia highlight ligar");
			check(context.computeOnClient(client -> AvisaAreia.isHighlightVisible()), "highlight pode ser religado pelo comando");
			command(context, "areia desligar");
			check(context.computeOnClient(client -> !AvisaAreia.isEnabled()), "comando desligou os avisos");
			context.getInput().pressKey(GLFW.GLFW_KEY_N);
			context.waitTicks(2);
			check(context.computeOnClient(client -> AvisaAreia.isEnabled() && AvisaAreia.isHighlightVisible()),
				"N religou avisos e highlight");
			context.takeScreenshot("avisaareia-3-religado-com-highlight");

			// O anti-xray revela blocos quando você minera perto: chegam como atualização.
			setblock(server, FAR_UPDATE, "sand");
			context.waitTicks(5);
			check(highlighted(context).equals(Set.of(WALL, REVEALED)), "revelada perto entra, longe não; veio " + highlighted(context));

			// Andando pelo túnel, a areia lá na frente entra no raio.
			server.runCommand("tp @p 15.5 " + Y + " 0.5 -90 0");
			context.waitTicks(20);
			check(highlighted(context).contains(FAR_WALL), "areia mais à frente no túnel, veio " + highlighted(context));
			check(!highlighted(context).contains(BURIED), "areia enterrada continua de fora");

			// Quebrando com clique, o destaque some.
			server.runCommand("tp @p 19.5 " + Y + " 0.5 0 60");
			context.waitTicks(5);
			context.getInput().pressKey(options -> options.keyAttack);
			context.waitTicks(5);
			boolean broken = context.computeOnClient(client -> client.level.getBlockState(FAR_WALL).isAir());
			check(broken, "clique quebrou a areia");
			check(!highlighted(context).contains(FAR_WALL), "areia quebrada sai do destaque");

			int count = context.computeOnClient(client -> AvisaAreia.sessionCount());
			check(count == 3, "3 areias anotadas na sessão, veio " + count);
			List<String> summary = context.computeOnClient(client -> AvisaAreia.summary("singleplayer"));
			AvisaAreia.LOGGER.info("[gametest] resumo: {}", summary);
			check(summary.get(0).contains("areias anotadas"), "resumo do arquivo: " + summary);
		}
	}

	private static void command(ClientGameTestContext context, String command) {
		context.getInput().pressKey(options -> options.keyCommand);
		context.getInput().typeChars(command);
		context.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
		context.waitTicks(2);
	}

	private static void setblock(TestServerContext server, BlockPos pos, String block) {
		server.runCommand(String.format("setblock %d %d %d %s", pos.getX(), pos.getY(), pos.getZ(), block));
	}

	private static Set<BlockPos> highlighted(ClientGameTestContext context) {
		return context.computeOnClient(client -> Set.copyOf(AvisaAreia.highlighted()));
	}

	private static void check(boolean ok, String what) {
		if (!ok) {
			throw new AssertionError("Falhou: " + what);
		}
		AvisaAreia.LOGGER.info("[gametest] ok: {}", what);
	}
}
