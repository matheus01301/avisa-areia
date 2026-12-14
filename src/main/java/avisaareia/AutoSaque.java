package avisaareia;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.PlayerTeam;
import org.lwjgl.glfw.GLFW;

/** Primeira área do Saque: caminho, combate PVE e uma recompensa. */
public final class AutoSaque {
	private enum Phase { APPROACH, FIGHT, SEARCH, REWARD, CONFIRM }
	private record Reward(Entity entity, BlockPos block, Vec3 point, boolean labelOnly) {}
	private final RaidCamera camera = new RaidCamera();
	private static final BlockPos KRAKEN_REWARD = new BlockPos(32, 48, -3);
	private static final BlockPos PANTANAL_REWARD = new BlockPos(-2, 46, -31);
	private final RaidNavigation navigation = new RaidNavigation();
	private final RaidCombat combat = new RaidCombat();
	private final RaidArenaCapture arenaCapture = new RaidArenaCapture();
	private final RaidSearch search = new RaidSearch();
	private final RaidAbility ability = new RaidAbility();
	private final RaidDiagnostics diagnostics = new RaidDiagnostics();
	private final RaidAirRecovery airRecovery = new RaidAirRecovery();
	private final RaidWaveEffect waveEffect = new RaidWaveEffect();
	private final RaidMobHealth mobHealth = new RaidMobHealth();
	private int searchTicks;
	private final Set<BlockPos> initialContainers = new HashSet<>();
	private boolean active;
	private Phase phase;
	private ClientLevel level;
	private Item weapon;
	private int slot;
	private float expectedYaw, expectedPitch, desiredYaw, desiredPitch, heading;
	private Vec3 origin, combatCenter, lastPosition, approachGoal;
	private boolean travelView;
	private long lastView;
	private int ticks, emptyTicks, lastAttack, lastInteract, interactTries, missingRaidTicks, stuckTicks;
	private String activity = "desligado", lastStop = "desligado";
	private LivingEntity target;
	private Reward reward;
	private boolean lowHealthWarned;
	private BlockPos knownReward;
	private int rewardTicks;
	private boolean pantanal;
	private Vec3 entryLanding;
	private int entryLandingUntil;
	private final Set<java.util.UUID> initialRewardBodies = new HashSet<>();

	public boolean isActive() { return active; }
	public String status() { return active ? "Saque: " + activity + " · H para parar" : "Saque parado: " + lastStop; }
	public String lastStopReason() { return lastStop; }
	int routeRecoveries() { return navigation.recoveries(); }
	com.google.gson.JsonElement telemetry() {return diagnostics.snapshot();}
	String waveEffect() { return waveEffect.name(); }
	boolean awaitingReward() { return active && phase == Phase.CONFIRM; }
	boolean acceptsStoredReward() { return active && pantanal && combatCenter != null; }
	static boolean inRaid(Minecraft client) { return client.level != null && signals(client).inRaid(); }
	static int currentWave(Minecraft client) { return RaidSignals.wave(scoreboard(client)); }
	static RaidIsland currentIsland(Minecraft client) {
		for (String line : scoreboard(client)) {
			String text = RaidMenu.text(line);
			if (text.startsWith("cidade:")) { RaidIsland parsed = RaidIsland.parse(text.substring(7).trim()); if (parsed != null) return parsed; }
			if (text.startsWith("ilha ")) { RaidIsland parsed = RaidIsland.parse(text); if (parsed != null) return parsed; }
		}
		return null;
	}
	static boolean readyForRaid(Minecraft client) {
		if (!inRaid(client)) return false;
		var value = signals(client);
		return value.followPath() || value.remaining() >= 0 || rewardMarkerVisible(client);
	}
	static boolean manualControl(Minecraft client) { return manual(client); }
	public void toggle() { if (active) stop("interrompido por você"); else start(); }

	public void start() {
		if (!AvisaAreia.automationAllowed()) return;
		Minecraft client = Minecraft.getInstance();
		if (active) return;
		if (client.player == null || client.level == null || client.screen != null) { report("Entre no Saque antes de ligar o modo."); return; }
		if (!signals(client).inRaid()) { report("O placar não indica uma área de Saque. Entre no modo e tente novamente."); return; }
		if (!client.player.getMainHandItem().is(ItemTags.SWORDS) && !client.player.getMainHandItem().is(ItemTags.AXES)) {
			report("Segure sua espada ou machado para iniciar o Saque automático."); return;
		}
		AvisaAreia.autoMiner().stop("modo Saque iniciado");
		pantanal = scoreboard(client).stream().map(RaidMenu::text).anyMatch(text -> text.contains("ilha pantanal"));
		level = client.level;
		weapon = client.player.getMainHandItem().getItem();
		slot = client.player.getInventory().getSelectedSlot();
		expectedYaw = desiredYaw = heading = client.player.getYRot();
		expectedPitch = desiredPitch = client.player.getXRot();
		camera.reset(expectedYaw, expectedPitch);
		lastView = System.nanoTime();
		origin = lastPosition = client.player.position();
		approachGoal = null; travelView = false;
		entryLanding = null; entryLandingUntil = 0;
		combatCenter = null;
		search.reset(); searchTicks = 0;
		knownReward = scoreboard(client).stream().map(RaidSignals::plain).anyMatch(text -> text.contains("ilha kraken"))
			&& Math.abs(client.player.getY() - KRAKEN_REWARD.getY()) < 8
			&& RaidNavigation.horizontal(client.player.position(), Vec3.atCenterOf(KRAKEN_REWARD)) < 100 ? KRAKEN_REWARD : null;
		if (pantanal && Math.abs(client.player.getY() - PANTANAL_REWARD.getY()) < 8
			&& RaidNavigation.horizontal(client.player.position(), Vec3.atCenterOf(PANTANAL_REWARD)) < 100) knownReward = PANTANAL_REWARD;
		phase = Phase.APPROACH;
		ticks = emptyTicks = lastAttack = lastInteract = interactTries = missingRaidTicks = stuckTicks = 0;
		initialContainers.clear();
		initialRewardBodies.clear();
		for (Entity e : client.level.getEntities((Entity) null, client.player.getBoundingBox().inflate(64), AutoSaque::rewardBody)) initialRewardBodies.add(e.getUUID());
		navigation.reset();
		combat.reset(client.player.getHealth());
		ability.reset();
		airRecovery.reset(client.player.position()); waveEffect.reset();
		mobHealth.begin();
		lowHealthWarned = false;
		rewardTicks = 0;
		reward = null;
		target = null;
		activity = "indo para a primeira área";
		active = true;
		diagnostics.begin(client);
		report("Saque automático ligado. H para parar. Vou até a primeira recompensa.");
		AvisaAreia.LOGGER.info("[saque diagnóstico] placar inicial: {}", scoreboard(client));
	}

	public void stop(String reason) {
		if (!active) return;
		active = false;
		lastStop = reason;
		if (reason.contains("derrota") || reason.equals("jogador morreu")) diagnostics.finish("derrota", reason);
		else if (reason.startsWith("recompensa confirmada") || reason.startsWith("baú sem recompensa") || reason.startsWith("baú aberto")) diagnostics.finish("recompensa", reason);
		else diagnostics.finish("interrompida", reason);
		release(Minecraft.getInstance());
		navigation.reset();
		target = null;
		reward = null;
		report("Saque automático parado: " + reason + ".");
	}

	public void onMessage(Component message) {
		if (!active || message == null) return;
		ability.onMessage(message.getString(), ticks);
		waveEffect.message(message.getString());
		diagnostics.message(message.getString(),ticks);
		if (acceptsStoredReward() && RaidSignals.rewardStored(message.getString())) { stop("recompensa confirmada; primeira area concluida"); return; }
		if (phase != Phase.CONFIRM) return;
		if (RaidSignals.emptyReward(message.getString())) stop("baú sem recompensa; primeira área concluída");
		else if (RaidSignals.rewardReceived(message.getString())) stop("recompensa confirmada; primeira área concluída");
	}
	void recordDefeat() { diagnostics.finish("derrota", "resultado enviado pelo servidor"); }

	public void tick(Minecraft client) {
		arenaCapture.tick(client);
		if (!active) return;
		ticks++;
		if (client.level != level || client.player == null || client.gameMode == null) { stop("mundo alterado ou desconectado"); return; }
		diagnostics.tick(client,ticks);
		mobHealth.tick(ticks);
		waveEffect.observe(scoreboard(client));
		if (client.screen != null) {
			if (phase == Phase.CONFIRM && client.screen instanceof AbstractContainerScreen<?> && !(client.screen instanceof InventoryScreen)) stop("baú aberto; primeira área concluída");
			else stop("menu aberto");
			return;
		}
		if (client.getOverlay() != null || client.isPaused()) { stop("jogo pausado ou carregando"); return; }
		if (!client.player.isAlive()) { stop("jogador morreu"); return; }
		if (client.player.getHealth() <= client.player.getMaxHealth() * .35f && !lowHealthWarned) {
			lowHealthWarned = true;
			report("Vida baixa: priorizando recuo. H ou controles manuais para assumir.");
		}
		List<LivingEntity> enemies = enemies(client);
		boolean airborne = airRecovery.update(client, phase == Phase.FIGHT || (phase == Phase.APPROACH && !enemies.isEmpty()));
		if (airRecovery.landed()) { combat.reset(client.player.getHealth()); navigation.reset(); AvisaAreia.LOGGER.info("[saque impulso] aterrissou; combate retomado"); }
		if (client.player.isInWater() || client.player.isInLava() || client.player.isOnFire()) { stop("água ou fogo"); return; }
		boolean plannedEntryDrop = pantanal && phase == Phase.APPROACH && entryLanding != null && ticks <= entryLandingUntil
			&& RaidNavigation.horizontal(client.player.position(), entryLanding) < 2
			&& client.player.getY() >= entryLanding.y - .1 && client.player.getY() <= entryLanding.y + 6;
		if (client.player.fallDistance > 2.5 && !airborne && !plannedEntryDrop) { stop("queda fora do combate"); return; }
		if (client.player.getInventory().getSelectedSlot() != slot || client.player.getMainHandItem().getItem() != weapon) { stop("arma trocada"); return; }
		var held = client.player.getMainHandItem();
		if (held.isDamageableItem() && held.getMaxDamage() - held.getDamageValue() <= Math.max(10, held.getMaxDamage() / 20)) { stop("arma com pouca durabilidade"); return; }
		if (Math.abs(Mth.wrapDegrees(client.player.getYRot() - expectedYaw)) > .05 || Math.abs(client.player.getXRot() - expectedPitch) > .05 || manual(client)) { stop("controle manual detectado"); return; }
		if (client.player.position().distanceToSqr(lastPosition) > 25 && !airRecovery.verticalImpulse(lastPosition, client.player.position())) { stop("teletransporte detectado"); return; }
		lastPosition = client.player.position();
		if (ticks > 20 * 240) { stop("tempo limite da primeira área"); return; }
		RaidSignals.Status status = signals(client);
		if (!status.inRaid()) missingRaidTicks++; else missingRaidTicks = 0;
		if (missingRaidTicks > (knownReward != null && phase != Phase.APPROACH ? 160 : 40)) { diagnose(client); stop("o placar deixou de indicar Saque"); return; }
		release(client);
		travelView = false;
		search.observe(client.level.getEntitiesOfClass(LivingEntity.class, combatBounds(client), AutoSaque::enemy));
		if (!enemies.isEmpty()) {
			if (phase == Phase.REWARD || phase == Phase.CONFIRM) { stop("uma nova onda começou antes da recompensa ser confirmada"); return; }
			if (phase != Phase.FIGHT) {
				phase = Phase.FIGHT;
				if (combatCenter == null) {
					combatCenter = client.player.position();
					if (pantanal && PANTANAL_REWARD.equals(knownReward)) arenaCapture.request(client,PANTANAL_REWARD);
					initialContainers.addAll(containers(client, combatCenter, 16));
					search.begin(combatCenter, knownReward);
				}
				search.resumeCombat();
				combat.reset(client.player.getHealth());
				navigation.reset();
				AvisaAreia.LOGGER.info("[saque] combate iniciado com {} alvos carregados", enemies.size());
			}
			emptyTicks = 0;
			// Mantém um alvo próximo enquanto ele continua alcançável, evitando inversões
			// da câmera por diferenças mínimas entre mobs do mesmo grupo.
			LivingEntity nearest = enemies.stream().min(Comparator.comparingDouble(enemy -> enemy.distanceToSqr(client.player))).orElseThrow();
			boolean difficultEffect = waveEffect.frenzy() || waveEffect.freezing();
			LivingEntity preferred = difficultEffect || pantanal ? enemies.stream()
				.filter(enemy -> client.player.isWithinEntityInteractionRange(enemy, 0) && client.player.hasLineOfSight(enemy))
				.min(Comparator.comparingDouble(enemy -> (pantanal?mobHealth.priority(enemy):enemy.getHealth()) + enemy.distanceToSqr(client.player) * .75)).orElse(nearest) : nearest;
			boolean finishing = (difficultEffect || pantanal) && target != null && enemies.contains(target) && client.player.hasLineOfSight(target)
				&& client.player.isWithinEntityInteractionRange(target, 0) && (pantanal?mobHealth.priority(target)<=mobHealth.priority(preferred)+2:target.getHealth()<=preferred.getHealth()+2);
			if (!finishing && (target == null || !enemies.contains(target) || !client.player.hasLineOfSight(target)
				|| preferred != nearest || target.distanceToSqr(client.player) > nearest.distanceToSqr(client.player) + 2.5)) target = preferred;
			boolean visibleThreat = enemies.stream().anyMatch(entity -> client.player.hasLineOfSight(entity)
				&& RaidNavigation.horizontal(client.player.position(), entity.position()) < 5);
			if (!airborne && !visibleThreat && (RaidNavigation.horizontal(client.player.position(), target.position()) > 5 || !client.player.hasLineOfSight(target))) {
				activity = "indo até o mob restante";
				walk(client, target.position(), false);
				diagnostics.sample(client, ticks, activity, combat.exitStatus(client.player.position()), target.getId(), null, enemies);
				if (ticks % 40 == 0) AvisaAreia.LOGGER.info("[saque busca] perseguindo alvo={} pos={} jogador={}", target.getType(), target.position(), client.player.position());
				return;
			}
			var plan = airborne ? new RaidCombat.Plan(null, true) : combat.next(client, enemies, target, waveEffect, pantanal);
			activity = plan.retreating() ? "recuando e combatendo" : "combatendo zumbis e silverfish";
			// Compensa parte do atraso da camera nos alvos que correm para o lado.
			Vec3 lead = target.getDeltaMovement().multiply(1, 0, 1).scale(2);
			if (lead.lengthSqr() > .1225) lead = lead.normalize().scale(.35);
			var targetBox = target.getBoundingBox();
			Vec3 aimPoint = new Vec3(Mth.clamp(target.getX() + lead.x, targetBox.minX + .06, targetBox.maxX - .06),
				Mth.clamp(client.player.getEyeY(), target.getY() + .12, targetBox.maxY - .08),
				Mth.clamp(target.getZ() + lead.z, targetBox.minZ + .06, targetBox.maxZ - .06));
			aim(client.player.getEyePosition(), aimPoint);
			client.gameRenderer.pick(1);
			if (client.hitResult instanceof EntityHitResult hit && enemy(hit.getEntity()) && hit.getEntity().isAlive()
				&& client.player.isWithinEntityInteractionRange(hit.getEntity(), 0) && client.player.hasLineOfSight(hit.getEntity())
				&& ticks - lastAttack >= 4 && (!(difficultEffect || pantanal) || client.player.getAttackStrengthScale(0) >= 1)) {
				diagnostics.attack(hit.getEntity(),client.player.getAttackStrengthScale(0),ticks);
				if(pantanal && hit.getEntity() instanceof LivingEntity mob)mobHealth.attack(mob,ticks);
				client.gameMode.attack(client.player, hit.getEntity());
				client.player.swing(InteractionHand.MAIN_HAND);
				lastAttack = ticks;
			}
			if (plan.step() != null) move(client, plan.step(), false);
			if (airborne) { airRecovery.steer(client, enemies); activity = "recuperando lançamento; buscando pouso"; }
			if (ability.use(scoreboard(client), RaidCombat.nearest(client.player.position(), enemies), ticks)) {
				client.options.keyShift.setDown(true);
				diagnostics.ability();
				AvisaAreia.LOGGER.info("[saque habilidade] Shift: aumento de dano carregado");
			}
			diagnostics.sample(client, ticks, activity, combat.exitStatus(client.player.position()), target.getId(), plan.step() == null ? null : plan.step().point(), enemies);
			if (ticks % 40 == 0) AvisaAreia.LOGGER.info("[saque combate] vida={}/{} mobs={} distancia={} recuando={} pos={} movimento={}/{}/{}/{} saida={}",
				client.player.getHealth(), client.player.getMaxHealth(), enemies.size(), RaidCombat.nearest(client.player.position(), enemies), plan.retreating(), client.player.position(),
				client.options.keyUp.isDown(), client.options.keyDown.isDown(), client.options.keyLeft.isDown(), client.options.keyRight.isDown(), combat.exitStatus(client.player.position()));
			return;
		}
		target = null;
		if (status.remaining() > 0 && (phase == Phase.APPROACH || phase == Phase.FIGHT || phase == Phase.SEARCH)) {
			if (combatCenter == null) { combatCenter = client.player.position(); search.begin(combatCenter, knownReward); }
			if (phase != Phase.SEARCH) { phase = Phase.SEARCH; navigation.reset(); AvisaAreia.LOGGER.info("[saque busca] iniciada; contador={} centro={}", status.remaining(), combatCenter); }
		}
		if (phase == Phase.APPROACH && knownReward != null && (status.remaining() == 0 || rewardMarkerVisible(client))) {
			phase = Phase.REWARD;
			navigation.reset();
			AvisaAreia.LOGGER.info("[saque] recompensa já disponível; seguindo para {}", knownReward);
		}
		if (phase == Phase.APPROACH) {
			if (RaidNavigation.horizontal(origin, client.player.position()) > 60) { stop("não encontrei a primeira área no caminho à frente"); return; }
			activity = "indo para a primeira área";
			desiredYaw = heading;
			desiredPitch = 0;
			boolean walking = false;
			if (approachGoal == null || RaidNavigation.horizontal(client.player.position(), approachGoal) < 3) {
				Vec3 base = approachGoal == null ? origin : approachGoal;
				approachGoal = base.add(-Math.sin(Math.toRadians(heading)) * 8, 0, Math.cos(Math.toRadians(heading)) * 8);
			}
			walking = walk(client, approachGoal, true);
			diagnostics.sample(client, ticks, activity, "entrada", -1, approachGoal, enemies);
			if (!walking && ++stuckTicks > 60) stop("caminho à frente bloqueado; reposicione o jogador");
			else if (walking) stuckTicks = 0;
			return;
		}
		if (phase == Phase.FIGHT || phase == Phase.SEARCH) {
			activity = "aguardando o fim da onda";
			boolean marker = rewardMarkerVisible(client);
			boolean complete = status.remaining() <= 0 && (status.remaining() == 0 || status.followPath() || marker
				|| (knownReward != null && status.remaining() < 0 && !search.hasMemory()));
			if (complete) emptyTicks++; else emptyTicks = 0;
			if (!complete) {
				if (++searchTicks > 20 * 120) { diagnose(client); stop("não localizei os mobs restantes na área em dois minutos"); return; }
				Vec3 point = search.next(client);
				activity = status.remaining() == 1 ? "procurando o último mob" : "procurando mobs restantes";
				if (point != null) { aim(client.player.getEyePosition(), point.add(0, 1.2, 0)); walk(client, point, false); }
				if (ticks % 40 == 0) AvisaAreia.LOGGER.info("[saque busca] contador={} destino={} jogador={}", status.remaining(), point, client.player.position());
			}
			if (emptyTicks >= 15) {
				phase = Phase.REWARD;
				emptyTicks = 0;
				navigation.reset();
				AvisaAreia.LOGGER.info("[saque] onda concluída; procurando recompensa; destino={} placar={}", knownReward, scoreboard(client));
			}
			return;
		}
		if (++rewardTicks > 20 * 60) { diagnose(client); stop("não consegui alcançar ou confirmar a recompensa em um minuto"); return; }
		if (phase == Phase.REWARD && (reward == null || (reward.labelOnly() && ticks % 10 == 0))) reward = findReward(client);
		if (reward == null) {
			activity = "procurando o baú de recompensa";
			if (++emptyTicks > 220) { diagnose(client); stop("não encontrei o alvo da recompensa"); }
			return;
		}
		activity = phase == Phase.CONFIRM ? "confirmando a recompensa" : "indo até a recompensa";
		aim(client.player.getEyePosition(), reward.point());
		client.gameRenderer.pick(1);
		boolean inRange = false;
		if (client.hitResult instanceof EntityHitResult hit && !(hit.getEntity() instanceof Player)
			&& (hit.getEntity() == reward.entity() || ((reward.labelOnly() || knownReward != null)
				&& rewardBody(hit.getEntity())
				&& hit.getEntity().position().distanceToSqr(knownReward == null ? reward.point() : Vec3.atCenterOf(knownReward)) < 6.25))
			&& client.player.isWithinEntityInteractionRange(hit.getEntity(), 0)) {
			inRange = true;
			if (ticks - lastInteract >= 20) {
				phase = Phase.CONFIRM;
				var result = client.gameMode.interactAt(client.player, hit.getEntity(), hit, InteractionHand.MAIN_HAND);
				if (!result.consumesAction()) client.gameMode.interact(client.player, hit.getEntity(), InteractionHand.MAIN_HAND);
				lastInteract = ticks;
				interactTries++;
			}
		} else if (client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
			&& (hit.getBlockPos().equals(reward.block()) || (reward.labelOnly() && isContainer(client, hit.getBlockPos())
				&& Vec3.atCenterOf(hit.getBlockPos()).distanceToSqr(reward.point()) < 6.25))
			&& client.player.isWithinBlockInteractionRange(hit.getBlockPos(), 0)) {
			inRange = true;
			if (ticks - lastInteract >= 20) {
				phase = Phase.CONFIRM;
				client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND, hit);
				lastInteract = ticks;
				interactTries++;
			}
		}
		if (!inRange) walk(client, new Vec3(reward.point().x, client.player.getY(), reward.point().z), false);
		if (interactTries >= 5 && ticks - lastInteract > 18) { diagnose(client); stop("não consegui confirmar a abertura da recompensa"); }
	}

	public void updateView(Minecraft client) {
		if (!active || client.player == null || client.level != level || client.screen != null || client.isPaused()) return;
		if (Math.abs(Mth.wrapDegrees(client.player.getYRot() - expectedYaw)) > .05 || Math.abs(client.player.getXRot() - expectedPitch) > .05) { stop("controle manual detectado"); return; }
		long now = System.nanoTime();
		var pose = camera.focus(Math.min(.05, (now - lastView) / 1e9), desiredYaw, desiredPitch, travelView,
			pantanal && !travelView && (waveEffect.frenzy() || waveEffect.freezing()));
		lastView = now;
		client.player.turn(Mth.wrapDegrees(pose.yaw() - client.player.getYRot()) / .15, (pose.pitch() - client.player.getXRot()) / .15);
		expectedYaw = client.player.getYRot();
		expectedPitch = client.player.getXRot();
	}

	private boolean walk(Minecraft client, Vec3 goal, boolean sprint) {
		// A entrada do Pantanal termina numa queda para a arena, nao numa escada continua.
		// Combate e retorno ao bau mantem o limite habitual de um degrau.
		navigation.maximumDrop(pantanal && phase == Phase.APPROACH ? 6 : 1.25);
		RaidNavigation.Step step = navigation.next(client, goal);
		if (step == null) return false;
		if (pantanal && phase == Phase.APPROACH && client.player.getY() - step.point().y > 1.25) {
			entryLanding = step.point(); entryLandingUntil = ticks + 40;
		}
		Vec3 look = navigation.lookAhead(client.player.position());
		if (RaidNavigation.horizontal(client.player.position(), look) < .2) look = step.point();
		if (RaidNavigation.horizontal(client.player.position(), look) > .2) {
			aim(client.player.getEyePosition(), new Vec3(look.x, client.player.getEyeY(), look.z));
			desiredPitch = step.point().y < client.player.getY() - .25 ? 8 : 3;
		}
		travelView = true;
		// Primeiro acompanha a curva com a câmera, depois segue andando para a frente.
		if (Math.abs(Mth.wrapDegrees(desiredYaw - client.player.getYRot())) > 65) return true;
		return move(client, step, sprint && client.player.onGround() && Math.abs(step.point().y - client.player.getY()) < .1, true);
	}

	private boolean move(Minecraft client, RaidNavigation.Step step, boolean sprint) {
		return move(client, step, sprint, false);
	}
	private boolean move(Minecraft client, RaidNavigation.Step step, boolean sprint, boolean travel) {
		Vec3 wanted = step.point().subtract(client.player.position()).multiply(1, 0, 1).normalize();
		double yaw = Math.toRadians(client.player.getYRot());
		Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
		Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
		double best = .1;
		int bestForward = 0, bestRight = 0;
		for (int f = -1; f <= 1; f++) for (int r = -1; r <= 1; r++) {
			if (f == 0 && r == 0) continue;
			if (travel && f <= 0) continue;
			Vec3 direction = forward.scale(f).add(right.scale(r)).normalize();
			double score = direction.dot(wanted) + (travel && r == 0 ? .055 : 0);
			if (score <= best) continue;
			double probe = sprint ? .32 : .22;
			Vec3 next = client.player.position().add(direction.scale(probe));
			if (!travel && !allowsFightPosition(next)) continue;
			if (!travel && !combat.allows(client, next)) continue;
			boolean safe = true;
			for (double x : new double[] {next.x - .3, next.x + .3}) for (double z : new double[] {next.z - .3, next.z + .3}) {
				Vec3 floor = travel ? navigation.travelSurface(client, Mth.floor(x), Mth.floor(z), Math.max(client.player.getY(), step.point().y))
					: RaidNavigation.surface(client, Mth.floor(x), Mth.floor(z), Math.max(client.player.getY(), step.point().y));
				// Ao descer, os pés ainda estão caindo do meio degrau anterior.
				// Confere também a altura da descida planejada para não frear em cada quina.
				if (floor == null && travel && step.point().y < client.player.getY() - .25)
					floor = RaidNavigation.surface(client, Mth.floor(x), Mth.floor(z), Math.max(step.point().y, client.player.getY() - .5));
				if (floor == null) safe = false;
			}
			var body = client.player.getBoundingBox().move(direction.scale(probe));
			if (step.point().y > client.player.getY() + .05) body = body.move(0, step.point().y - client.player.getY() + .02, 0);
			if (client.level.getBlockCollisions(client.player, body.deflate(.01)).iterator().hasNext()) safe = false;
			if (safe) { best = score; bestForward = f; bestRight = r; }
		}
		if (bestForward == 0 && bestRight == 0) return false;
		client.options.keyUp.setDown(bestForward > 0);
		client.options.keyDown.setDown(bestForward < 0);
		client.options.keyRight.setDown(bestRight > 0);
		client.options.keyLeft.setDown(bestRight < 0);
		client.options.keyJump.setDown(step.jump() && client.player.onGround());
		client.options.keySprint.setDown(sprint && bestForward > 0 && bestRight == 0);
		return true;
	}

	private static void release(Minecraft client) {
		for (KeyMapping key : new KeyMapping[] {client.options.keyUp, client.options.keyDown, client.options.keyLeft,
			client.options.keyRight, client.options.keyJump, client.options.keySprint, client.options.keyShift}) key.setDown(physicalDown(client, key));
	}

	private static boolean physicalDown(Minecraft client, KeyMapping mapping) {
		if (!client.isWindowActive()) return false;
		var key = KeyBindingHelper.getBoundKeyOf(mapping);
		if (key.getValue() < 0) return false;
		return key.getType() == InputConstants.Type.MOUSE ? GLFW.glfwGetMouseButton(client.getWindow().handle(), key.getValue()) == GLFW.GLFW_PRESS
			: key.getType() == InputConstants.Type.KEYSYM && InputConstants.isKeyDown(client.getWindow(), key.getValue());
	}

	private static boolean manual(Minecraft client) {
		if (!client.isWindowActive()) return false;
		for (KeyMapping mapping : new KeyMapping[] {client.options.keyUp, client.options.keyDown, client.options.keyLeft, client.options.keyRight,
			client.options.keyJump, client.options.keySprint, client.options.keyShift, client.options.keyAttack, client.options.keyUse, client.options.keyDrop}) {
			if (physicalDown(client, mapping)) return true;
		}
		return false;
	}

	static boolean enemyType(EntityType<?> type) { return type == EntityType.ZOMBIE || type == EntityType.HUSK || type == EntityType.DROWNED || type == EntityType.SILVERFISH; }
	static boolean enemy(Entity entity) {
		if (entity.getType() == EntityType.SLIME && entity.isInvisible() && (!entity.hasCustomName() || RaidSignals.plain(entity.getName().getString()).contains("bau"))) return false;
		return enemyType(entity.getType()) || (AvisaAreia.autoSaque().pantanal && entity instanceof net.minecraft.world.entity.monster.Enemy);
	}
	private List<LivingEntity> enemies(Minecraft client) {
		AABB area = combatBounds(client).minmax(client.player.getBoundingBox().inflate(8));
		return client.level.getEntitiesOfClass(LivingEntity.class, area, entity -> enemy(entity) && entity.isAlive() && !entity.isRemoved());
	}
	boolean allowsFightPosition(Vec3 point) {
		if (combatCenter == null) return true;
		if (pantanal && phase == Phase.FIGHT && PANTANAL_REWARD.equals(knownReward) && combat.protectingExit()) {
			Vec3 inward = combatCenter.subtract(origin).multiply(1, 0, 1);
			if (inward.lengthSqr() < 9) inward = combatCenter.z > PANTANAL_REWARD.getZ()+6
				? Vec3.atCenterOf(PANTANAL_REWARD).subtract(combatCenter).multiply(1, 0, 1) : Vec3.ZERO;
			if (inward.lengthSqr() > .01) {
				inward = inward.normalize();
				double progress = point.subtract(combatCenter).dot(inward);
				var player = Minecraft.getInstance().player;
				if (player != null && progress < -1.5 && progress < player.position().subtract(combatCenter).dot(inward) - .02) return false;
			}
		}
		double distance = Math.max(Math.abs(point.x - combatCenter.x), Math.abs(point.z - combatCenter.z));
		if (distance <= 45) return true;
		var player = Minecraft.getInstance().player;
		if (player == null) return false;
		double current = Math.max(Math.abs(player.getX() - combatCenter.x), Math.abs(player.getZ() - combatCenter.z));
		return current > 45 && distance <= current;
	}
	private AABB combatBounds(Minecraft client) {
		return combatCenter == null ? client.player.getBoundingBox().inflate(28)
			: new AABB(combatCenter.x - 48, combatCenter.y - 4, combatCenter.z - 48, combatCenter.x + 48, combatCenter.y + 5, combatCenter.z + 48);
	}

	static List<String> scoreboard(Minecraft client) {
		List<String> lines = new ArrayList<>();
		if (client.level == null) return lines;
		var overlay = (avisaareia.mixin.RaidBossOverlayAccessor) client.gui.getBossOverlay();
		for (var event : overlay.avisaareia$events().values()) lines.add(event.getName().getString());
		var board = client.level.getScoreboard();
		var objective = board.getDisplayObjective(DisplaySlot.SIDEBAR);
		if (objective == null) return lines;
		lines.add(objective.getDisplayName().getString());
		for (var entry : board.listPlayerScores(objective)) {
			lines.add(PlayerTeam.formatNameForTeam(board.getPlayersTeam(entry.owner()), entry.ownerName()).getString());
		}
		return lines;
	}
	private static RaidSignals.Status signals(Minecraft client) { return RaidSignals.read(scoreboard(client)); }

	private static Set<BlockPos> containers(Minecraft client, Vec3 center, int radius) {
		Set<BlockPos> result = new HashSet<>();
		BlockPos middle = BlockPos.containing(center);
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-radius, -3, -radius), middle.offset(radius, 4, radius))) {
			if (isContainer(client, pos)) result.add(pos.immutable());
		}
		return result;
	}
	private static boolean isContainer(Minecraft client, BlockPos pos) {
		var block = client.level.getBlockState(pos);
		return block.is(Blocks.CHEST) || block.is(Blocks.TRAPPED_CHEST) || block.is(Blocks.ENDER_CHEST) || block.is(Blocks.BARREL);
	}

	private Reward findReward(Minecraft client) {
		if (knownReward != null) {
			Vec3 anchor = Vec3.atCenterOf(knownReward);
			Entity body = client.level.getEntities((Entity) null, new AABB(knownReward).inflate(2),
				entity -> rewardBody(entity) && entity.isPickable()).stream()
				.min(Comparator.comparingDouble(entity -> entity.position().distanceToSqr(anchor) + (entity.getType() == EntityType.INTERACTION ? 0 : 2))).orElse(null);
			if (body != null) return new Reward(body, null, body.getBoundingBox().getCenter(), false);
			BlockPos chest = containers(client, anchor, 2).stream().min(Comparator.comparingDouble(pos -> Vec3.atCenterOf(pos).distanceToSqr(anchor))).orElse(null);
			if (chest != null) return new Reward(null, chest, Vec3.atCenterOf(chest), false);
			return new Reward(null, knownReward, anchor.add(0, .2, 0), true);
		}
		List<Entity> labels = client.level.getEntities((Entity) null, client.player.getBoundingBox().inflate(24), entity -> {
			String text = entity instanceof Display.TextDisplay display ? display.getText().getString() : entity.getName().getString();
			return RaidSignals.rewardMarker(text);
		});
		Entity label = labels.stream().min(Comparator.comparingDouble(entity -> entity.distanceToSqr(client.player))).orElse(null);
		if (label != null) {
			List<Entity> bodies = client.level.getEntities((Entity) null, label.getBoundingBox().inflate(3), entity -> !(entity instanceof Player)
				&& rewardBody(entity) && entity.isPickable());
			Entity body = bodies.stream().min(Comparator.comparingDouble(entity -> entity.position().distanceToSqr(label.position()) + (entity.getType() == EntityType.INTERACTION ? 0 : 4))).orElse(null);
			if (body != null) { AvisaAreia.LOGGER.info("[saque] recompensa entidade {}", body.getType()); return new Reward(body, null, body.getBoundingBox().getCenter(), false); }
			BlockPos chest = containers(client, label.position(), 3).stream().min(Comparator.comparingDouble(pos -> Vec3.atCenterOf(pos).distanceToSqr(label.position()))).orElse(null);
			if (chest != null) return new Reward(null, chest, Vec3.atCenterOf(chest), false);
			return new Reward(label, null, label.position().add(0, -.7, 0), true);
		}
		List<Entity> bodies = client.level.getEntities((Entity) null, new AABB(combatCenter.x - 32, combatCenter.y - 4, combatCenter.z - 32, combatCenter.x + 32, combatCenter.y + 6, combatCenter.z + 32),
			entity -> entity.isPickable() && (entity.getType() == EntityType.INTERACTION || (entity.getType() == EntityType.SLIME && entity.isInvisible())));
		var fresh = bodies.stream().filter(entity -> !initialRewardBodies.contains(entity.getUUID())).toList();
		if (!fresh.isEmpty()) return fresh.stream().min(Comparator.comparingDouble(entity -> entity.distanceToSqr(client.player)))
			.map(body -> new Reward(body, null, body.getBoundingBox().getCenter(), false)).orElse(null);
		if (bodies.size() == 1 && bodies.getFirst().getType() == EntityType.SLIME) { Entity body = bodies.getFirst(); return new Reward(body, null, body.getBoundingBox().getCenter(), false); }
		BlockPos chest = containers(client, combatCenter, 16).stream().filter(pos -> !initialContainers.contains(pos))
			.min(Comparator.comparingDouble(pos -> Vec3.atCenterOf(pos).distanceToSqr(client.player.position()))).orElse(null);
		return chest == null ? null : new Reward(null, chest, Vec3.atCenterOf(chest), false);
	}
	private static boolean rewardBody(Entity entity) {
		return !(entity instanceof Player) && (entity.getType() == EntityType.INTERACTION || entity.getType() == EntityType.ARMOR_STAND
			|| entity.getType() == EntityType.SLIME || RaidSignals.plain(entity.getName().getString()).contains("bau"));
	}
	private static boolean rewardMarkerVisible(Minecraft client) {
		return !client.level.getEntities((Entity) null, client.player.getBoundingBox().inflate(40),
			entity -> RaidSignals.rewardMarker(entity instanceof Display.TextDisplay display ? display.getText().getString() : entity.getName().getString())).isEmpty();
	}

	private static void diagnose(Minecraft client) {
		AvisaAreia.LOGGER.info("[saque diagnóstico] placar: {}", scoreboard(client));
		for (Entity entity : client.level.getEntities((Entity) null, client.player.getBoundingBox().inflate(16))) {
			AvisaAreia.LOGGER.info("[saque diagnóstico] entidade {} nome={} pos={}", entity.getType(),
				entity instanceof Display.TextDisplay text ? text.getText().getString() : entity.getName().getString(), entity.position());
		}
	}
	private void aim(Vec3 from, Vec3 to) {
		Vec3 delta = to.subtract(from);
		desiredYaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
		desiredPitch = Mth.clamp((float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z))), -75, 75);
	}
	private static void report(String message) {
		AvisaAreia.LOGGER.info(message);
		Minecraft client = Minecraft.getInstance();
		if (client.player != null) client.player.displayClientMessage(Component.literal("[Auto Saque] " + message), false);
	}
}
