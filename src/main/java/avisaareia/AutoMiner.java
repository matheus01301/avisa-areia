package avisaareia;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/** Acompanha a frente de pedra com ataque e avanço contínuos e correções laterais. */
public final class AutoMiner {
	private static final int ROUTE_RADIUS = 12;
	private static final int STUCK_TICKS = 120;
	private static final Direction[] HORIZONTAL = {
		Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
	};
	private boolean active;
	private boolean ownsForward;
	private boolean ownsLeft;
	private boolean ownsRight;
	private boolean ownsAttack;
	private ClientLevel level;
	private int feetY;
	private int slot;
	private int sandInInventory;
	private final SandCollector collector = new SandCollector();
	private int discoveries;
	private BlockPos lastDiscovery;
	private Item tool;
	private float health;
	private float expectedYaw;
	private float expectedPitch;
	private float heading;
	private final BorderNavigator borderNavigator = new BorderNavigator();
	private boolean borderTurning;
	private Vec3 borderLaneStart;
	private double borderLaneLength;
	private float borderResumeHeading;
	private int borderTurns;
	private final SmoothSweep camera = new SmoothSweep();
	private MiningTuning tuning = MiningTuning.DEFAULT;
	private float desiredYaw;
	private float desiredPitch;
	private boolean sweeping;
	private float sweepWidth = 42;
	private long lastViewAt;
	private long startedAt;
	private Vec3 lastPosition;
	private Vec3 progressPosition;
	private int idleTicks;
	private BlockPos waypoint;
	private String activity = "procurando borda";
	private String lastStopReason = "desligada";

	public boolean isActive() {
		return active;
	}

	public boolean isCollecting() { return active && collector.isActive(); }
	int discoveryCount() { return discoveries; }
	BlockPos lastDiscovery() { return lastDiscovery; }
	int borderTurnCount() { return borderTurns; }
	boolean isBorderDetouring() { return borderTurning || borderLaneStart != null; }

	void setTuning(MiningTuning value) {
		if (active) throw new IllegalStateException("Pare a automina antes de mudar os parâmetros");
		tuning = value;
	}

	public String lastStopReason() {
		return lastStopReason;
	}

	public String status() {
		return active ? "Automina: " + activity + " · " + AvisaAreia.autoKeyLabel() + " para parar"
			: "Automina parada: " + lastStopReason;
	}

	public void toggle() {
		if (active) {
			stop("interrompida por você");
		} else {
			start();
		}
	}

	public void start() {
		if (!AvisaAreia.automationAllowed()) return;
		if (active) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.level == null || client.gameMode == null) {
			report("Entre em um mundo para iniciar a automina.");
			return;
		}
		ItemStack held = client.player.getMainHandItem();
		if (!held.is(ItemTags.PICKAXES)) {
			report("Segure uma picareta para iniciar a automina.");
			return;
		}
		if (client.options.toggleAttack().get()) {
			report("Desative o ataque alternado nas opções de acessibilidade antes de iniciar a automina.");
			return;
		}
		if (!client.player.onGround() || client.player.getAbilities().flying || client.player.isPassenger()) {
			report("Fique em pé no piso, sem voar, para iniciar a automina.");
			return;
		}
		level = client.level;
		AvisaAreia.autoSaque().stop("automina iniciada");
		AvisaAreia.raidLoop().stop("automina iniciada");
		feetY = client.player.getBlockY();
		slot = client.player.getInventory().getSelectedSlot();
		sandInInventory = countSand(client);
		collector.reset();
		discoveries = 0;
		lastDiscovery = null;
		borderNavigator.reset();
		borderTurning = false;
		borderLaneStart = null;
		borderTurns = 0;
		tool = held.getItem();
		health = client.player.getHealth();
		expectedYaw = heading = client.player.getYRot();
		expectedPitch = client.player.getXRot();
		desiredYaw = expectedYaw;
		desiredPitch = expectedPitch;
		camera.reset(expectedYaw, expectedPitch);
		sweeping = true;
		lastViewAt = System.nanoTime();
		startedAt = lastViewAt;
		lastPosition = progressPosition = client.player.position();
		idleTicks = 0;
		sweepWidth = tuning.width();
		waypoint = null;
		activity = "acompanhando a frente";
		active = true;
		report("Automina ligada. " + AvisaAreia.autoKeyLabel() + " para parar; mover a mira ou usar os controles também interrompe.");
		// Uma areia já conhecida também entra no ciclo de coleta.
		AvisaAreia.scanForSand();
	}

	public void stop(String reason) {
		if (!active) {
			return;
		}
		active = false;
		collector.reset();
		borderTurning = false;
		borderLaneStart = null;
		lastStopReason = reason;
		Minecraft client = Minecraft.getInstance();
		releaseMovement(client);
		cancelAttack(client);
		waypoint = null;
		report("Automina parada: " + reason + ".");
	}

	void onSandFound(BlockPos pos) {
		if (!active || !level.getWorldBorder().isWithinBounds(pos)) return;
		if (collector.offer(pos)) {
			discoveries++;
			lastDiscovery = pos.immutable();
			cancelAttack(Minecraft.getInstance());
			releaseMovement(Minecraft.getInstance());
			activity = "coletando areia";
			AvisaAreia.LOGGER.info("Automina encontrou areia em {}.", pos.toShortString());
		}
	}

	public void tick(Minecraft client) {
		if (!active) {
			return;
		}
		if (client.player != null && client.level == level) {
			int count = countSand(client);
			if (count > sandInInventory) {
				AvisaAreia.LOGGER.info("Automina coletou {} areia(s).", count - sandInInventory);
			}
			sandInInventory = count;
		}
		String unsafe = unsafeReason(client);
		if (unsafe != null) {
			stop(unsafe);
			return;
		}
		lastPosition = client.player.position();
		if (collector.isActive()) {
			releaseMovement(client);
			SandCollector.Step step = collector.tick(client, feetY, this::collectionMineable, this::collectionRouteable);
			if (step != null) {
				if (step.problem() != null) { stop(step.problem()); return; }
				sweeping = false;
				activity = "coletando areia";
				if (step.aim() != null) {
					aim(client, yawTo(client.player.getEyePosition(), step.aim()), pitchTo(client.player.getEyePosition(), step.aim()));
				}
				attackAlongView(client);
				if (step.walk() != null) moveAlongFront(client, yawTo(client.player.position(), step.walk()));
				return;
			}
			progressPosition = lastPosition;
			idleTicks = 0;
			waypoint = null;
			AvisaAreia.LOGGER.info("Automina retomou a busca.");
		}
		if (handleBorder(client)) return;
		// Quebrar blocos ao redor ou andar em círculos não conta como avanço.
		if (forwardDistance(progressPosition, lastPosition, heading) >= 0.4) {
			progressPosition = lastPosition;
			idleTicks = 0;
		}
		if (++idleTicks > STUCK_TICKS) {
			stop("sem avanço; reposicione o jogador");
			return;
		}
		releaseMovement(client);
		if (waypoint != null && horizontalDistance(client.player.position(), Vec3.atCenterOf(waypoint)) < 0.22) {
			waypoint = null;
		}
		MiningFront.Guide guide = MiningFront.scan(client, feetY, heading, this::mineable, this::dangerous);
		float movementHeading = heading;
		if (guide != null) {
			movementHeading += tuning.weaveDegrees() * (float) Math.sin((System.nanoTime() - startedAt) / 1_000_000_000.0 * Math.PI / 2);
			sweeping = true;
			waypoint = null;
			boolean recovering = idleTicks > 40;
			sweepWidth = recovering ? Math.min(20, tuning.width()) : tuning.width();
			float correction = recovering ? 0 : Mth.clamp(Mth.wrapDegrees(guide.yaw() - heading), -12, 12);
			aim(client, heading + correction, guide.pitch());
			activity = recovering ? "abrindo passagem à frente" : "minerando e avançando";
		} else {
			sweeping = false;
			if (waypoint == null) {
				waypoint = nextStep(client.player.blockPosition());
			}
			if (waypoint == null) {
				// A frente pode estar além do alcance da busca. Continua pelo piso
				// livre; a verificação de movimento impede atravessar valas.
				Vec3 ahead = client.player.position().add(forwardVector(heading).scale(6));
				waypoint = BlockPos.containing(ahead.x, feetY, ahead.z);
			}
			float travelYaw = yawTo(client.player.position(), Vec3.atBottomCenterOf(waypoint));
			movementHeading = travelYaw;
			aim(client, travelYaw, 0);
			activity = "avançando até a próxima frente";
		}
		attackAlongView(client);
		if (!active) {
			return;
		}
		moveAlongFront(client, movementHeading);
	}

	private BorderNavigator.Bounds borderBounds() {
		var border = level.getWorldBorder();
		return new BorderNavigator.Bounds(border.getMinX(), border.getMinZ(), border.getMaxX(), border.getMaxZ());
	}

	private boolean handleBorder(Minecraft client) {
		if (!borderTurning) {
			if (borderLaneStart != null && forwardDistance(borderLaneStart, lastPosition, heading) >= borderLaneLength) {
				borderLaneStart = null;
				beginBorderTurn(client, borderResumeHeading);
			} else if (BorderNavigator.approaching(borderBounds(), lastPosition.x, lastPosition.z, heading)) {
				BorderNavigator.Plan plan = borderNavigator.plan(borderBounds(), lastPosition.x, lastPosition.z, heading, this::borderTerrainScore);
				if (plan == null) { stop("sem saída segura junto à borda"); return true; }
				borderLaneStart = plan.laneLength() > 0 ? lastPosition : null;
				borderLaneLength = plan.laneLength();
				borderResumeHeading = plan.resumeHeading();
				borderTurns++;
				AvisaAreia.LOGGER.info("Automina desviando da borda em {}; nova direção {}.", client.player.blockPosition().toShortString(), plan.heading());
				beginBorderTurn(client, plan.heading());
			}
		}
		if (!borderTurning) return false;
		releaseMovement(client);
		sweeping = false;
		activity = "virando para o interior da mina";
		aim(client, heading, 10);
		attackAlongView(client);
		if (Math.abs(Mth.wrapDegrees(client.player.getYRot() - heading)) < 10) {
			borderTurning = false;
			progressPosition = lastPosition;
			idleTicks = 0;
		}
		return true;
	}

	private void beginBorderTurn(Minecraft client, float direction) {
		heading = direction;
		borderTurning = true;
		waypoint = null;
		progressPosition = lastPosition;
		idleTicks = 0;
		releaseMovement(client);
		cancelAttack(client);
	}

	private double borderTerrainScore(float direction) {
		double score = 0;
		double length = Math.min(10, borderBounds().span() * 0.25);
		for (double distance = 0.75; distance <= length; distance += 0.5) {
			BlockPos feet = BlockPos.containing(lastPosition.x + BorderNavigator.dx(direction) * distance, feetY,
				lastPosition.z + BorderNavigator.dz(direction) * distance);
			if (!level.getWorldBorder().isWithinBounds(feet) || !supported(feet) || dangerous(feet)) return Double.NEGATIVE_INFINITY;
			for (BlockPos pos : new BlockPos[] {feet, feet.above()}) {
				if (mineable(pos)) score += 1;
				else if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) return Double.NEGATIVE_INFINITY;
			}
		}
		return score;
	}

	private String unsafeReason(Minecraft client) {
		if (client.level != level || client.player == null || client.gameMode == null) {
			return "mundo alterado ou desconectado";
		}
		if (client.screen != null || client.getOverlay() != null || client.isPaused()) {
			return "menu aberto ou jogo pausado";
		}
		if (!client.player.isAlive() || client.player.getHealth() < health) {
			return "jogador recebeu dano";
		}
		health = client.player.getHealth();
		if (client.player.isInWater() || client.player.isInLava() || client.player.isOnFire()) {
			return "água, lava ou fogo";
		}
		if (client.player.isSpectator() || client.player.isPassenger() || client.player.getAbilities().flying
			|| Math.abs(client.player.getY() - feetY) > 0.35 || client.player.position().distanceToSqr(lastPosition) > 16) {
			return "altura alterada, queda ou teleporte";
		}
		ItemStack held = client.player.getMainHandItem();
		if (client.player.getInventory().getSelectedSlot() != slot || held.getItem() != tool || held.isEmpty()) {
			return "ferramenta trocada";
		}
		if (held.isDamageableItem() && held.getMaxDamage() - held.getDamageValue() <= Math.max(10, held.getMaxDamage() / 20)) {
			return "picareta com pouca durabilidade";
		}
		if (Math.abs(Mth.wrapDegrees(client.player.getYRot() - expectedYaw)) > 0.05
			|| Math.abs(client.player.getXRot() - expectedPitch) > 0.05 || manualControl(client)) {
			return "controle manual detectado";
		}
		if (!supported(client.player.blockPosition()) || dangerous(client.player.blockPosition())) {
			return "piso inseguro ou perigo próximo";
		}
		return null;
	}

	private boolean manualControl(Minecraft client) {
		for (KeyMapping key : new KeyMapping[] {client.options.keyUp, client.options.keyDown, client.options.keyLeft,
			client.options.keyRight, client.options.keyJump, client.options.keyShift, client.options.keySprint,
			client.options.keyAttack, client.options.keyUse, client.options.keyDrop, client.options.keySwapOffhand}) {
			if (physicalDown(client, key)) {
				return true;
			}
		}
		return false;
	}

	private static int countSand(Minecraft client) {
		int total = 0;
		for (int i = 0; i < client.player.getInventory().getContainerSize(); i++) {
			ItemStack stack = client.player.getInventory().getItem(i);
			if (!stack.isEmpty() && AvisaAreia.isSand(Block.byItem(stack.getItem()).defaultBlockState())) {
				total += stack.getCount();
			}
		}
		return total;
	}

	private static boolean physicalDown(Minecraft client, KeyMapping mapping) {
		// Teclas usadas em outro aplicativo não pertencem à janela do jogo.
		if (!client.isWindowActive()) return false;
		InputConstants.Key key = KeyBindingHelper.getBoundKeyOf(mapping);
		if (key.getValue() < 0) {
			return false;
		}
		if (key.getType() == InputConstants.Type.MOUSE) {
			return GLFW.glfwGetMouseButton(client.getWindow().handle(), key.getValue()) == GLFW.GLFW_PRESS;
		}
		return key.getType() == InputConstants.Type.KEYSYM && InputConstants.isKeyDown(client.getWindow(), key.getValue());
	}

	private void attackAlongView(Minecraft client) {
		// Usa a seleção normal do jogo, inclusive entidades entre o jogador e o bloco.
		client.gameRenderer.pick(1.0F);
	}

	/** Revalida a mira a cada quadro, inclusive se o servidor remover blocos entre ticks. */
	public void updateAttack(Minecraft client) {
		if (!active) {
			return;
		}
		if (client.level != level || client.player == null || client.screen != null || client.getOverlay() != null || client.isPaused()) {
			stop("mundo alterado, menu aberto ou jogo pausado");
			return;
		}
		boolean hold = client.hitResult != null && client.hitResult.getType() == HitResult.Type.MISS;
		if (client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
			BlockPos pos = hit.getBlockPos();
			if (AvisaAreia.isSand(level.getBlockState(pos))) {
				AvisaAreia.scanForSand();
			}
			hold = (collector.isActive() ? collectionMineable(pos) : mineable(pos)) && !dangerous(pos);
		}
		if (hold) {
			// Mantém o botão pressionado ao atravessar blocos e espaços vazios.
			client.options.keyAttack.setDown(true);
			ownsAttack = true;
		} else {
			cancelAttack(client);
		}
	}

	/** Só pedra natural, terra/cascalho e minérios; preserva piso, teto e construções. */
	private boolean mineable(BlockPos pos) {
		return naturalMineable(pos, feetY + 1, false);
	}

	private boolean collectionMineable(BlockPos pos) {
		return naturalMineable(pos, feetY + 3, true);
	}

	private boolean collectionRouteable(BlockPos pos) {
		if (!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos) || !supported(pos) || dangerous(pos)) return false;
		for (BlockPos body : new BlockPos[] {pos, pos.above()}) {
			if (!level.getBlockState(body).getCollisionShape(level, body).isEmpty() && !collectionMineable(body)) return false;
		}
		return true;
	}

	private boolean naturalMineable(BlockPos pos, int maxY, boolean sand) {
		if (pos.getY() < feetY || pos.getY() > maxY || !level.hasChunkAt(pos)
			|| !level.getWorldBorder().isWithinBounds(pos)) {
			return false;
		}
		BlockState state = level.getBlockState(pos);
		if (state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0) {
			return false;
		}
		if (AvisaAreia.isSand(state)) return sand;
		return state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.COAL_ORES)
			|| state.is(BlockTags.IRON_ORES) || state.is(BlockTags.COPPER_ORES) || state.is(BlockTags.GOLD_ORES)
			|| state.is(BlockTags.REDSTONE_ORES) || state.is(BlockTags.LAPIS_ORES)
			|| state.is(BlockTags.DIAMOND_ORES) || state.is(BlockTags.EMERALD_ORES)
			|| state.is(Blocks.DIRT) || state.is(Blocks.GRAVEL) || state.is(Blocks.CLAY) || state.is(Blocks.CALCITE);
	}

	/** Busca no piso aberto uma próxima posição junto a uma borda ainda não minerada. */
	private BlockPos nextStep(BlockPos start) {
		start = new BlockPos(start.getX(), feetY, start.getZ());
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		Map<BlockPos, BlockPos> previous = new HashMap<>();
		Map<BlockPos, Integer> depths = new HashMap<>();
		queue.add(start);
		previous.put(start, start);
		depths.put(start, 0);
		BlockPos goal = null;
		double bestScore = -Double.MAX_VALUE;
		Vec3 origin = Minecraft.getInstance().player.position();
		// Começar pela direção original dá preferência à expansão para a frente.
		Direction forward = Direction.fromYRot(heading);
		Direction[] directions = {forward, forward.getClockWise(), forward.getCounterClockWise(), forward.getOpposite()};
		while (!queue.isEmpty()) {
			BlockPos cell = queue.remove();
			double advance = forwardDistance(origin, Vec3.atBottomCenterOf(cell), heading);
			if (!cell.equals(start) && advance >= 0 && besideFrontier(cell)) {
				double side = Math.abs(forwardDistance(origin, Vec3.atBottomCenterOf(cell), heading + 90));
				double score = advance - side * 0.75 - depths.get(cell) * 0.1;
				if (score > bestScore) {
					bestScore = score;
					goal = cell;
				}
			}
			for (Direction direction : directions) {
				BlockPos next = cell.relative(direction);
				if (!previous.containsKey(next) && Math.abs(next.getX() - start.getX()) <= ROUTE_RADIUS
					&& Math.abs(next.getZ() - start.getZ()) <= ROUTE_RADIUS && walkable(next)) {
					previous.put(next, cell);
					depths.put(next, depths.get(cell) + 1);
					queue.add(next);
				}
			}
		}
		if (goal != null) {
			while (!previous.get(goal).equals(start)) {
				goal = previous.get(goal);
			}
		}
		return goal;
	}

	private boolean besideFrontier(BlockPos cell) {
		for (Direction direction : HORIZONTAL) {
			BlockPos wall = cell.relative(direction);
			if ((mineable(wall) || mineable(wall.above())) && !dangerous(wall)) {
				return true;
			}
		}
		return false;
	}

	private boolean supported(BlockPos feet) {
		BlockPos below = new BlockPos(feet.getX(), feetY - 1, feet.getZ());
		return level.hasChunkAt(below) && level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
	}

	private boolean walkable(BlockPos feet) {
		if (!level.hasChunkAt(feet) || !level.getWorldBorder().isWithinBounds(feet) || !supported(feet) || dangerous(feet)) {
			return false;
		}
		AABB body = new AABB(feet.getX() + 0.18, feetY + 0.01, feet.getZ() + 0.18,
			feet.getX() + 0.82, feetY + 1.85, feet.getZ() + 0.82);
		return level.noCollision(Minecraft.getInstance().player, body);
	}

	private boolean dangerous(BlockPos center) {
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
			if (!level.hasChunkAt(pos)) {
				if (!level.getWorldBorder().isWithinBounds(pos)) continue;
				return true;
			}
			BlockState state = level.getBlockState(pos);
			if (!state.getFluidState().isEmpty() || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE)
				|| state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CACTUS) || state.is(Blocks.POWDER_SNOW)
				|| state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE)) {
				return true;
			}
		}
		return false;
	}

	private void moveAlongFront(Minecraft client, float movementHeading) {
		// Compensa a varredura da câmera: olhar para a direita não deve fazer
		// o trajeto inteiro virar para a direita. A/D mantêm o deslocamento à frente.
		float offset = Mth.wrapDegrees(client.player.getYRot() - movementHeading);
		int lateral = offset > 22.5 ? 1 : offset < -22.5 ? -1 : 0;
		if (tryMovement(client, true, lateral, movementHeading)
			|| tryMovement(client, true, 0, movementHeading)
			|| (lateral != 0 && tryMovement(client, true, -lateral, movementHeading))
			|| (lateral != 0 && tryMovement(client, false, lateral, movementHeading))) {
			return;
		} else {
			waypoint = null;
		}
	}

	private boolean tryMovement(Minecraft client, boolean forward, int lateral, float movementHeading) {
		Vec3 wish = movementVector(client.player.getYRot(), forward, lateral);
		if (wish.dot(forwardVector(movementHeading)) < 0.6 || !movementSafe(client, forward, lateral)) {
			return false;
		}
		pressMovement(client, forward, lateral);
		return true;
	}

	private static Vec3 forwardVector(float yaw) {
		double angle = Math.toRadians(yaw);
		return new Vec3(-Math.sin(angle), 0, Math.cos(angle));
	}

	private static double forwardDistance(Vec3 from, Vec3 to, float yaw) {
		return to.subtract(from).dot(forwardVector(yaw));
	}

	private static Vec3 movementVector(float yaw, boolean forward, int lateral) {
		double angle = Math.toRadians(yaw);
		return new Vec3((forward ? -Math.sin(angle) : 0) + lateral * Math.cos(angle), 0,
			(forward ? Math.cos(angle) : 0) + lateral * Math.sin(angle)).normalize();
	}

	private boolean movementSafe(Minecraft client, boolean forward, int lateral) {
		Vec3 wish = movementVector(client.player.getYRot(), forward, lateral).scale(0.45);
		AABB body = client.player.getBoundingBox().deflate(0.015);
		AABB swept = body.minmax(body.move(wish));
		if (!level.getWorldBorder().isWithinBounds(swept)) {
			return false;
		}
		for (int x = Mth.floor(swept.minX); x <= Mth.floor(swept.maxX); x++) {
			for (int z = Mth.floor(swept.minZ); z <= Mth.floor(swept.maxZ); z++) {
				BlockPos feet = new BlockPos(x, feetY, z);
				if (!supported(feet) || dangerous(feet)) {
					return false;
				}
				for (int y = feetY; y <= feetY + 1; y++) {
					BlockPos pos = new BlockPos(x, y, z);
					if (!level.hasChunkAt(pos)) {
						return false;
					}
					BlockState state = level.getBlockState(pos);
					if (!state.getCollisionShape(level, pos).isEmpty() && !(collector.isActive() ? collectionMineable(pos) : mineable(pos))) {
						return false;
					}
				}
			}
		}
		return true;
	}

	private void pressMovement(Minecraft client, boolean forward, int lateral) {
		if (forward) {
			client.options.keyUp.setDown(true);
			ownsForward = true;
		}
		if (lateral > 0) {
			client.options.keyLeft.setDown(true);
			ownsLeft = true;
		} else if (lateral < 0) {
			client.options.keyRight.setDown(true);
			ownsRight = true;
		}
	}

	private void aim(Minecraft client, float yaw, float pitch) {
		desiredYaw = yaw;
		desiredPitch = pitch;
	}

	/** Chamado antes da seleção da mira em cada quadro, como o movimento do mouse. */
	public void updateView(Minecraft client) {
		if (!active || client.player == null || client.level != level || client.screen != null || client.getOverlay() != null || client.isPaused()) {
			return;
		}
		if (Math.abs(Mth.wrapDegrees(client.player.getYRot() - expectedYaw)) > 0.05
			|| Math.abs(client.player.getXRot() - expectedPitch) > 0.05) {
			stop("controle manual detectado");
			return;
		}
		long now = System.nanoTime();
		double elapsed = Math.min((now - lastViewAt) / 1_000_000_000.0, 0.05);
		lastViewAt = now;
		SmoothSweep.Pose pose = collector.isActive() ? camera.focus(elapsed, desiredYaw, desiredPitch)
			: camera.advance(elapsed, desiredYaw, desiredPitch, sweeping ? sweepWidth : 0,
				tuning.periodSeconds(), tuning.pitchAmplitude(), tuning.maxPitch());
		// turn atualiza também a rotação anterior, evitando saltos na interpolação
		// da câmera entre um tick e outro, exatamente como o mouse do Minecraft.
		client.player.turn(Mth.wrapDegrees(pose.yaw() - client.player.getYRot()) / 0.15,
			(pose.pitch() - client.player.getXRot()) / 0.15);
		expectedYaw = client.player.getYRot();
		expectedPitch = client.player.getXRot();
	}

	private static float yawTo(Vec3 from, Vec3 to) {
		return (float) Math.toDegrees(Math.atan2(-(to.x - from.x), to.z - from.z));
	}

	private static float pitchTo(Vec3 from, Vec3 to) {
		Vec3 delta = to.subtract(from);
		return (float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)));
	}

	private static double horizontalDistance(Vec3 a, Vec3 b) {
		return Math.sqrt((a.x - b.x) * (a.x - b.x) + (a.z - b.z) * (a.z - b.z));
	}

	private void releaseMovement(Minecraft client) {
		if (ownsForward) {
			client.options.keyUp.setDown(physicalDown(client, client.options.keyUp));
			ownsForward = false;
		}
		if (ownsLeft) {
			client.options.keyLeft.setDown(physicalDown(client, client.options.keyLeft));
			ownsLeft = false;
		}
		if (ownsRight) {
			client.options.keyRight.setDown(physicalDown(client, client.options.keyRight));
			ownsRight = false;
		}
	}

	private void cancelAttack(Minecraft client) {
		if (ownsAttack) {
			client.options.keyAttack.setDown(physicalDown(client, client.options.keyAttack));
			if (client.gameMode != null) {
				client.gameMode.stopDestroyBlock();
			}
		}
		ownsAttack = false;
	}

	private static void report(String message) {
		Minecraft client = Minecraft.getInstance();
		AvisaAreia.LOGGER.info("{}", message);
		if (client.player != null) {
			client.gui.getChat().addMessage(Component.literal("[Avisa Areia] " + message));
		}
	}
}
