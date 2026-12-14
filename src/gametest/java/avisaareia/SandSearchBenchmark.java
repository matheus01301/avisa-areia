package avisaareia;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Benchmark real no Minecraft. Os locais ocultos existem somente no simulador do servidor. */
public final class SandSearchBenchmark implements FabricClientGameTest {
	private static final int FEET = 64;
	private static final int LENGTH = 128;
	private static final int HALF_WIDTH = 24;
	private static final AtomicReference<Mine> ACTIVE = new AtomicReference<>();
	private static final Map<String, MiningTuning> PROFILES = Map.of(
		"baseline", MiningTuning.BASELINE,
		"narrow", new MiningTuning("narrow", 24, 1.2),
		"balanced", new MiningTuning("balanced", 32, 1.5),
		"fast", new MiningTuning("fast", 42, 1.2),
		"vertical", new MiningTuning("vertical", 42, 1.8, 0, 16, 65),
		"wide", new MiningTuning("wide", 60, 1.8),
		"weave", new MiningTuning("weave", 42, 1.8, 20));

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Boolean.getBoolean("avisaareia.benchmark")) return;
		int rounds = Integer.getInteger("avisaareia.benchmark.rounds", 6);
		int cap = Integer.getInteger("avisaareia.benchmark.cap", 400);
		int offset = Integer.getInteger("avisaareia.benchmark.offset", 0);
		long baseSeed = Long.getLong("avisaareia.benchmark.seed", 71000);
		String stage = System.getProperty("avisaareia.benchmark.stage", "screening");
		List<MiningTuning> profiles = Arrays.stream(System.getProperty("avisaareia.benchmark.profiles", "baseline,narrow,balanced,wide").split(","))
			.map(name -> {
				MiningTuning value = PROFILES.get(name);
				if (value == null) throw new IllegalArgumentException("Perfil desconhecido: " + name);
				return value;
			}).toList();
		Path output = Path.of("..", "..", "..", "benchmarks", stage + ".csv").toAbsolutePath().normalize();
		write(output, "stage,profile,width,period,weave,pitch_amplitude,max_pitch,seed,scenario,reveal_radius,column_one_in,aoe,hidden_veins,success,ticks,seconds,cost_seconds,breaks,removed,revealed,advance,wall_seconds,reason\n", false);
		context.runOnClient(client -> {
			client.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
			client.options.framerateLimit().set(60);
		});
		PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
			Mine mine = ACTIVE.get();
			if (mine != null && world == mine.level && pos.getX() >= 0 && pos.getX() <= LENGTH
				&& pos.getY() >= FEET && pos.getY() <= FEET + 3) mine.broken(pos);
		});
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			server.runCommand("difficulty peaceful");
			server.runCommand("gamemode creative @p");
			server.runCommand("time set noon");
			server.runCommand("forceload add -16 -32 144 32");
			context.waitTicks(30);
			server.runCommand("fill -12 63 -26 130 63 26 bedrock");
			server.runCommand("fill -12 68 -26 130 68 26 bedrock");
			server.runCommand("fill -12 64 -26 -1 67 26 air");
			server.runCommand("give @p netherite_pickaxe[enchantments={\"minecraft:efficiency\":5},unbreakable={}]");
			server.runCommand("effect give @p haste infinite 255 true");
			server.runCommand("effect give @p saturation infinite 0 true");
			server.runCommand("effect give @p night_vision infinite 0 true");
			for (int index = offset; index < offset + rounds; index++) {
				long seed = baseSeed + index;
				int radius = (index / 3) % 2 + 1;
				int density = new int[] {192, 320, 512}[index % 3];
				boolean aoe = (index / 2) % 2 == 0;
				for (int order = 0; order < profiles.size(); order++) {
					MiningTuning profile = profiles.get((order + index) % profiles.size());
					ACTIVE.set(null);
					context.runOnClient(client -> AvisaAreia.autoMiner().stop("preparação do benchmark"));
					server.runCommand("gamemode creative @p");
					server.runCommand("tp @p -6.5 64 0.5 -90 0");
					context.waitTicks(3);
					server.runCommand("kill @e[type=minecraft:falling_block]");
					server.runOnServer(mcServer -> reset(mcServer.overworld(), seed));
					server.runCommand("clear @p minecraft:cobblestone");
					server.runCommand("clear @p minecraft:sand");
					server.runCommand("clear @p minecraft:raw_iron");
					server.runCommand("kill @e[type=minecraft:item]");
					server.runCommand("kill @e[type=minecraft:experience_orb]");
					Mine mine = server.computeOnServer(mcServer -> new Mine(mcServer.overworld(), seed, radius, density, aoe));
					server.runCommand("tp @p 2.5 64 0.5 -90 0");
					world.getClientWorld().waitForChunksRender();
					context.waitTicks(6);
					server.runCommand("gamemode survival @p");
					context.waitTicks(3);
					check(context.computeOnClient(client -> AvisaAreia.highlighted().isEmpty()), "areia não pode chegar antes da mineração");
					ACTIVE.set(mine);
					long startedAt = System.nanoTime();
					context.runOnClient(client -> {
						client.options.autoJump().set(false);
						client.player.getInventory().setSelectedSlot(0);
						AvisaAreia.autoMiner().setTuning(profile);
						AvisaAreia.autoMiner().start();
					});
					int ticks = 0;
					while (ticks < cap && context.computeOnClient(client -> AvisaAreia.autoMiner().isActive() && AvisaAreia.autoMiner().discoveryCount() == 0)) {
						context.waitTick();
						ticks++;
						check((System.nanoTime() - startedAt) / 1_000_000_000.0 < cap / 20.0 * 1.3 + 3,
							"relógio real divergiu dos ticks; rodada inválida por lentidão do ambiente");
					}
					double wallSeconds = (System.nanoTime() - startedAt) / 1_000_000_000.0;
					String reason = context.computeOnClient(client -> AvisaAreia.autoMiner().discoveryCount() > 0
						? "areia encontrada em " + AvisaAreia.autoMiner().lastDiscovery().toShortString()
						: AvisaAreia.autoMiner().isActive() ? "timeout" : AvisaAreia.autoMiner().lastStopReason());
					boolean success = reason.startsWith("areia encontrada") || reason.startsWith("areia coletada");
					double advance = context.computeOnClient(client -> client.player.getX() - 2.5);
					context.runOnClient(client -> AvisaAreia.autoMiner().stop("fim da rodada do benchmark"));
					ACTIVE.set(null);
					int[] counters = server.computeOnServer(mcServer -> new int[] {mine.breaks, mine.removed, mine.revealed});
					check(!success || counters[2] > 0, "achado exige revelação da mina atual");
					String row = String.format(java.util.Locale.ROOT, "%s,%s,%.1f,%.3f,%.1f,%.1f,%.1f,%d,%d,%d,%d,%s,%d,%s,%d,%.3f,%.3f,%d,%d,%d,%.3f,%.3f,%s%n",
						stage, profile.name(), profile.width(), profile.periodSeconds(), profile.weaveDegrees(), profile.pitchAmplitude(), profile.maxPitch(), seed, index % 12, radius, density, aoe, mine.totalVeins, success, ticks,
						ticks / 20.0, (success ? ticks : cap) / 20.0, counters[0], counters[1], counters[2], advance, wallSeconds,
						reason.replace(',', ';'));
					write(output, row, true);
					AvisaAreia.LOGGER.info("[sand benchmark] {}/{} {} seed {} success={} tempo={}s avanço={} motivo={}",
						index - offset + 1, rounds, profile.name(), seed, success, ticks / 20.0, advance, reason);
					if (index == offset + rounds - 1) context.takeScreenshot("benchmark-" + stage + "-" + profile.name());
					check(context.computeOnClient(client -> client.player.isAlive() && Math.abs(client.player.getY() - FEET) < 0.35), "piso e jogador preservados");
				}
			}
			context.runOnClient(client -> AvisaAreia.autoMiner().setTuning(MiningTuning.DEFAULT));
		} finally {
			ACTIVE.set(null);
		}
		AvisaAreia.LOGGER.info("[sand benchmark] resultados: {}", output);
	}

	private static void reset(ServerLevel level, long seed) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = 0; x <= LENGTH; x++) for (int z = -HALF_WIDTH; z <= HALF_WIDTH; z++) {
			for (int y = FEET; y <= FEET + 3; y++) {
				BlockState state = x <= 5 ? Blocks.AIR.defaultBlockState() : Blocks.STONE.defaultBlockState();
				long hash = mix(seed ^ (x * 73428767L) ^ (z * 912931L) ^ y);
				if (x > 5 && Math.floorMod(hash, 19) == 0) state = Blocks.IRON_ORE.defaultBlockState();
				// Uma frente já parcialmente minerada, com sobras em alturas variadas.
				if (x > 5 && x < 12 && Math.floorMod(hash, 7) == 0) state = Blocks.AIR.defaultBlockState();
				level.setBlock(pos.set(x, y, z), state, 2);
			}
		}
	}

	private static long mix(long value) {
		value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
		value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
		return value ^ (value >>> 31);
	}

	private static final class Mine {
		final ServerLevel level;
		final long seed;
		final int radius;
		final boolean aoe;
		final List<BlockPos> hidden = new ArrayList<>();
		final Set<Long> exploded = new HashSet<>();
		final int totalVeins;
		int breaks;
		int removed;
		int revealed;

		Mine(ServerLevel level, long seed, int radius, int density, boolean aoe) {
			this.level = level;
			this.seed = seed;
			this.radius = radius;
			this.aoe = aoe;
			Random random = new Random(seed);
			int veins = 0;
			for (int x = 10; x < LENGTH - 2; x++) for (int z = -HALF_WIDTH + 2; z <= HALF_WIDTH - 2; z++) {
				if (random.nextInt(density) == 0) {
					int y = FEET + random.nextInt(4);
					hidden.add(new BlockPos(x, y, z));
					if (random.nextBoolean()) hidden.add(new BlockPos(x, y == FEET + 3 ? y - 1 : y + 1, z));
					veins++;
				}
			}
			totalVeins = veins;
		}

		void broken(BlockPos pos) {
			breaks++;
			List<BlockPos> changed = new ArrayList<>();
			changed.add(pos.immutable());
			long column = BlockPos.asLong(pos.getX(), 0, pos.getZ());
			if (aoe && Math.floorMod(mix(seed ^ column), 13) == 0 && exploded.add(column)) {
				for (BlockPos extra : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
					if (extra.getY() >= FEET && extra.getY() <= FEET + 3 && extra.getX() >= 0 && extra.getX() <= LENGTH
						&& !level.getBlockState(extra).isAir() && !level.getBlockState(extra).is(Blocks.SAND)) {
						level.setBlock(extra, Blocks.AIR.defaultBlockState(), 2);
						changed.add(extra.immutable());
						removed++;
					}
				}
			}
			var iterator = hidden.iterator();
			while (iterator.hasNext()) {
				BlockPos sand = iterator.next();
				boolean close = changed.stream().anyMatch(b -> Math.abs(sand.getX() - b.getX()) <= radius
					&& Math.abs(sand.getY() - b.getY()) <= radius && Math.abs(sand.getZ() - b.getZ()) <= radius);
				if (close) {
					level.setBlock(sand, Blocks.SAND.defaultBlockState(), 3);
					iterator.remove();
					revealed++;
				}
			}
		}
	}

	private static void write(Path output, String text, boolean append) {
		try {
			Files.createDirectories(output.getParent());
			if (append) Files.writeString(output, text, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
			else Files.writeString(output, text, StandardCharsets.UTF_8);
		} catch (IOException error) { throw new RuntimeException(error); }
	}

	private static void check(boolean condition, String message) {
		if (!condition) throw new AssertionError(message);
	}
}
