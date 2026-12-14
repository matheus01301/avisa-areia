package avisaareia;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.ScoreHolder;

/** Real captured terrain and mob variants, with measured combat and pursuit parameters.
 * Incoming damage, healing and ranged plugin AI remain approximate. */
public final class PantanalCombatClientTest implements FabricClientGameTest {
	private AABB area;
	private static final class State { boolean enabled, shifted,started,resolved; int total, kills, souls, uses, cooldown, ticks, effect,capacity=5,startAt=40,goalBase; JsonObject model; final Map<Integer,Double> baseSpeed=new HashMap<>(); }
	private record Sample(boolean alive, boolean active, float hp, int left, Vec3 pos) {}
	private record Result(int run, String source, boolean won, boolean alive, int kills, int left, int ticks, float minHealth, double entranceRetreat, int stalledTicks, int abilities, String stop, int killsAt40Seconds, boolean aliveAt40Seconds, float minHealthAt40Seconds, String effectModel, boolean challengeSucceeded) {}
	@Override public void runTest(ClientGameTestContext context) {
		if (!Boolean.getBoolean("avisaareia.pantanalCombatTest")) return;
		JsonObject arena;
		try (var reader = new java.io.InputStreamReader(new java.util.zip.GZIPInputStream(Files.newInputStream(Path.of(System.getProperty("avisaareia.arenaMap")))), java.nio.charset.StandardCharsets.UTF_8)) {
			arena = JsonParser.parseReader(reader).getAsJsonObject();
		} catch (java.io.IOException e) { throw new java.io.UncheckedIOException("Falta captura completa do mapa real; piso artificial nao e aceito",e); }
		if (arena.getAsJsonArray("missingChunks").size()!=0) throw new AssertionError("Mapa incompleto: chunks desconhecidos");
		var bounds = arena.getAsJsonObject("bounds"); int minX=bounds.get("minX").getAsInt(), minY=bounds.get("minY").getAsInt(), minZ=bounds.get("minZ").getAsInt(), maxX=bounds.get("maxX").getAsInt(), maxY=bounds.get("maxY").getAsInt(), maxZ=bounds.get("maxZ").getAsInt();
		area = new AABB(minX,minY,minZ,maxX+1,maxY+1,maxZ+1);
		var fixtures = new ArrayList<JsonObject>();
		try (var paths = Files.list(Path.of(System.getProperty("avisaareia.combatFixtures")))) {
			for (var path : paths.sorted().toList()) fixtures.add(JsonParser.parseString(Files.readString(path)).getAsJsonObject());
		} catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
		if(System.getProperty("avisaareia.mobCatalog")!=null)loadCatalogs(fixtures,Path.of(System.getProperty("avisaareia.mobCatalog")));
		State state = new State(); var results = new ArrayList<Result>();
		boolean effectTests=Boolean.getBoolean("avisaareia.combatEffects");
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (!state.enabled || server.getPlayerList().getPlayers().isEmpty()) return;
			var p = server.getPlayerList().getPlayers().getFirst();
			if(state.model!=null)for(var extra:server.overworld().getEntitiesOfClass(LivingEntity.class,area,e->e instanceof Enemy&&e.getTags().stream().noneMatch(tag->tag.startsWith("pantanal_"))))extra.discard();
			int left = server.overworld().getEntitiesOfClass(LivingEntity.class, area, e -> e instanceof Enemy && e.isAlive()).size();
			int killed = state.total - left;
			if (killed > state.kills) { state.souls = Math.min(state.capacity, state.souls + killed - state.kills); state.kills = killed; }
			if (state.cooldown > 0) state.cooldown--;
			if (p.isShiftKeyDown() && !state.shifted && state.souls == state.capacity && state.cooldown == 0) {
				state.souls = 0; state.uses++; state.cooldown = 60;if(state.model==null)p.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 60, 0, false, false));
			}
			state.shifted = p.isShiftKeyDown();
			if (++state.ticks % 20 == 0 && p.isAlive()) p.heal(state.model==null?.1f:(float)(RaidReplicaRuntime.regenPerSecond/RaidReplicaRuntime.playerMax*20));
			if(state.model!=null)tickRecordedEffect(server,p,state);
			if(state.model==null && effectTests && state.ticks==40) {
				p.sendSystemMessage(Component.literal(state.effect==0?"EFEITO: FRENESI":"EFEITO: CONGELAMENTO"));
				if(state.effect==0) for(var mob:server.overworld().getEntitiesOfClass(LivingEntity.class,area,e->e instanceof Enemy && e.isAlive())) {
					var speed=mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);if(speed!=null)speed.setBaseValue(speed.getBaseValue()*1.25);
					// Dano +25% e um parametro conservador de teste; ainda nao medido no plugin.
					var damage=mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);if(damage!=null)damage.setBaseValue(damage.getBaseValue()+damage.getValue()*.25);
				}
			}
			if(state.model==null && effectTests && state.effect==1 && state.ticks>=40 && state.ticks%100==0) {
				// Modelo de estresse estimado: -15%, -30%, -45%; nao presume a regra real.
				p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(.1*(1-.15*Math.min(3,state.ticks/100)));
			}
			var board = server.getScoreboard(); var o = board.getObjective("pantanal_combat");
			for (var holder : List.copyOf(board.getTrackedPlayers())) if (holder.getScoreboardName().startsWith("Almas:") || holder.getScoreboardName().startsWith("Mobs restantes:") || holder.getScoreboardName().startsWith("Efeito Atual:")) board.resetSinglePlayerScore(holder, o);
			board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("Almas: " + state.souls + "/"+state.capacity), o).set(1);
			board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("Mobs restantes: " + left), o).set(2);
			if(state.model!=null && state.started && !state.resolved) {
				int age=state.ticks-state.startAt;String progress=age<400?(state.kills-state.goalBase)+"/8 "+(int)Math.ceil((400-age)/20.0)+"s":"Desafio falhou!";
				board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("Efeito Atual: "+state.model.get("effect").getAsString()+" "+progress),o).set(3);
			}
		});
		try (var world = context.worldBuilder().create()) {
			var server = world.getServer();
			for (String command : List.of("gamerule minecraft:spawn_mobs false", "gamerule minecraft:mob_griefing false", "gamerule minecraft:natural_health_regeneration false", "gamerule minecraft:random_tick_speed 0", "gamerule minecraft:keep_inventory true", "time set midnight", "difficulty normal", "forceload add -32 -64 32 16", "scoreboard objectives add pantanal_combat dummy SAQUE", "scoreboard objectives setdisplay sidebar pantanal_combat")) server.runCommand(command);
			context.waitTicks(20);
			server.runCommand("forceload add " + minX + " " + minZ + " " + maxX + " " + maxZ); context.waitTicks(20);
			for (int run = 0; run < Integer.getInteger("avisaareia.combatRounds", 4); run++) {
				state.enabled = false;RaidReplicaRuntime.active=false; context.runOnClient(client -> { AvisaAreia.raidLoop().stop("replica de combate"); AvisaAreia.autoSaque().stop("replica de combate"); client.options.pauseOnLostFocus = false; });
				if (!context.computeOnClient(client -> client.player.isAlive())) {
					context.runOnClient(client -> { client.player.respawn(); client.setScreen(null); }); context.waitFor(client -> client.player != null && client.player.isAlive(), 100);
				}
				for (String command : List.of("gamemode creative @p", "kill @e[type=!player]", "effect clear @p", "effect give @p saturation infinite 0 true", "clear @p", "give @p netherite_sword[unbreakable={}]", "attribute @p minecraft:attack_speed base set 5.6", "attribute @p minecraft:movement_speed base set 0.1", "scoreboard players reset * pantanal_combat")) server.runCommand(command);
				// Mortos ainda ficam vinte ticks no mundo: remove antes de reutilizar tags.
				// Reaplicar atributos num cadaver antigo pode ressuscita-lo e duplicar a rodada.
				server.runOnServer(s->{for(var mob:s.overworld().getEntitiesOfClass(LivingEntity.class,area,e->e instanceof Enemy))mob.discard();});
				for (String[] armor : new String[][] {{"head","helmet"},{"chest","chestplate"},{"legs","leggings"},{"feet","boots"}}) server.runCommand("item replace entity @p armor." + armor[0] + " with diamond_" + armor[1]);
				var fixture = fixtures.get(run % fixtures.size()); var frame = fixture.getAsJsonObject("frame"); var pos = frame.getAsJsonObject("player");
				state.model=fixture.has("catalog")&&fixture.getAsJsonObject("catalog").has("replicaModel")?fixture.getAsJsonObject("catalog").getAsJsonObject("replicaModel"):null;
				state.started=state.resolved=false;state.baseSpeed.clear();state.capacity=state.model==null?5:state.model.get("soulCapacity").getAsInt();state.startAt=state.model==null?40:state.model.get("effectStartsAt").getAsInt();
				if(state.model!=null) {
					RaidReplicaRuntime.configure(fixture.getAsJsonObject("catalog"));
					server.runOnServer(s->{var p=s.getPlayerList().getPlayers().getFirst();var ops=net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,s.registryAccess());p.getInventory().clearContent();for(var slot:List.of(net.minecraft.world.entity.EquipmentSlot.HEAD,net.minecraft.world.entity.EquipmentSlot.CHEST,net.minecraft.world.entity.EquipmentSlot.LEGS,net.minecraft.world.entity.EquipmentSlot.FEET))p.setItemSlot(slot,net.minecraft.world.item.ItemStack.EMPTY);p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,net.minecraft.world.item.ItemStack.CODEC.parse(ops,frame.get("weapon")).result().orElseThrow());p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED).setBaseValue(frame.get("attackSpeed").getAsDouble());p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(RaidReplicaRuntime.normalSpeed);});
				}
				server.runOnServer(s -> {
					var source = s.createCommandSourceStack().withSuppressedOutput();
					for (int x=minX;x<=maxX;x+=8) s.getCommands().performPrefixedCommand(source,"fill " + x + " " + minY + " " + minZ + " " + Math.min(maxX,x+7) + " " + maxY + " " + maxZ + " air");
					var palette = new ArrayList<net.minecraft.world.level.block.state.BlockState>();
					for (var value : arena.getAsJsonArray("palette")) {
						try { palette.add(net.minecraft.commands.arguments.blocks.BlockStateParser.parseForBlock(s.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK),value.getAsString().replaceFirst("Block\\{([^}]+)\\}","$1"),false).blockState()); }
						catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) { throw new IllegalStateException("Estado capturado invalido",e); }
					}
					int flags=net.minecraft.world.level.block.Block.UPDATE_SKIP_ALL_SIDEEFFECTS | net.minecraft.world.level.block.Block.UPDATE_CLIENTS;
					for (var value : arena.getAsJsonArray("blocks")) { var b=value.getAsJsonObject(); s.overworld().setBlock(new net.minecraft.core.BlockPos(b.get("x").getAsInt(),b.get("y").getAsInt(),b.get("z").getAsInt()),palette.get(b.get("state").getAsInt()),flags); }
					for (var value : arena.getAsJsonArray("blocks")) { var b=value.getAsJsonObject(); if(s.overworld().getBlockState(new net.minecraft.core.BlockPos(b.get("x").getAsInt(),b.get("y").getAsInt(),b.get("z").getAsInt()))!=palette.get(b.get("state").getAsInt())) throw new AssertionError("Bloco reconstruido difere da captura"); }
					// Barreira fora dos limites capturados: nenhum piso e inventado na arena.
					for (int x : new int[]{minX-1,maxX+1}) s.getCommands().performPrefixedCommand(source,"fill " + x + " " + minY + " " + (minZ-1) + " " + x + " " + maxY + " " + (maxZ+1) + " barrier");
					for (int z : new int[]{minZ-1,maxZ+1}) s.getCommands().performPrefixedCommand(source,"fill " + minX + " " + minY + " " + z + " " + maxX + " " + maxY + " " + z + " barrier");
				});
				AvisaAreia.LOGGER.info("[pantanal mapa real] {} blocos reconstruidos, sem piso sintetico",arena.getAsJsonArray("blocks").size());
				server.runCommand(String.format(Locale.ROOT, "tp @p %.8f %.8f %.8f %.4f %.4f", pos.get("x").getAsDouble(), pos.get("y").getAsDouble(), pos.get("z").getAsDouble(), frame.get("yaw").getAsDouble(), frame.get("pitch").getAsDouble()));
				server.runOnServer(s -> { var o = s.getScoreboard().getObjective("pantanal_combat"); s.getScoreboard().getOrCreatePlayerScore(ScoreHolder.forNameOnly("Cidade: Ilha Pantanal"), o).set(4); s.getPlayerList().getPlayers().getFirst().setHealth(20); });
				int index = 0;
				for (var value : frame.getAsJsonArray("mobs")) {
					var m = value.getAsJsonObject(); var at = m.getAsJsonObject("position"); String tag = "pantanal_" + index++;
					server.runCommand(String.format(Locale.ROOT,"summon %s %.8f %.8f %.8f {Silent:1b,PersistenceRequired:1b,Tags:[\"%s\"]}",m.get("type").getAsString(),at.get("x").getAsDouble(),at.get("y").getAsDouble(),at.get("z").getAsDouble(),tag));
					String who = "@e[tag=" + tag + ",limit=1]";
					server.runCommand("attribute " + who + " minecraft:movement_speed base set " + m.get("speed"));
					server.runCommand("item replace entity " + who + " weapon.mainhand with " + m.get("item").getAsString());
					if(m.has("variant"))server.runOnServer(s->{var mob=s.overworld().getEntitiesOfClass(LivingEntity.class,area,e->e.getTags().contains(tag)).getFirst();RaidVariantReplica.appearance(mob,m.getAsJsonObject("variant"),s.registryAccess());});
				}
				state.total = index; state.kills = state.souls = state.uses = state.cooldown = state.ticks = 0; state.shifted = false; state.effect=run/4%2;
				context.waitTicks(5);
				server.runOnServer(s->{int i=0;for(var value:frame.getAsJsonArray("mobs")){var m=value.getAsJsonObject();String tag="pantanal_"+i++;if(m.has("variant")){var mob=s.overworld().getEntitiesOfClass(LivingEntity.class,area,e->e.getTags().contains(tag)).getFirst();RaidVariantReplica.attributes(mob,m.getAsJsonObject("variant"),s.registryAccess());if(state.model!=null)RaidReplicaRuntime.initialize(mob,m.getAsJsonObject("variant"));}}});
				RaidReplicaRuntime.active=state.model!=null;
				if(state.model!=null)server.runOnServer(s->{for(var extra:s.overworld().getEntitiesOfClass(LivingEntity.class,area,e->e instanceof Enemy&&e.getTags().stream().noneMatch(tag->tag.startsWith("pantanal_"))))extra.discard();});
				var expected=server.computeOnServer(s->s.overworld().getEntitiesOfClass(LivingEntity.class,area,e->e instanceof Enemy&&e.isAlive()).stream().map(LivingEntity::getId).collect(java.util.stream.Collectors.toSet()));
				if(expected.size()!=state.total){server.runOnServer(s->{for(var mob:s.overworld().getEntitiesOfClass(LivingEntity.class,area,e->e instanceof Enemy&&e.isAlive()))AvisaAreia.LOGGER.error("[replica roster] id={} tipo={} tags={} nome={}",mob.getId(),mob.getType(),mob.getTags(),mob.getName().getString());});throw new AssertionError("Numero de mobs diferente do catalogo: "+expected.size()+" / "+state.total);}
				context.waitFor(client->expected.stream().allMatch(id->client.level.getEntity(id) instanceof LivingEntity mob&&mob.isAlive())&&client.level.getEntitiesOfClass(LivingEntity.class,area,e->e instanceof Enemy&&e.isAlive()).size()==expected.size(),100);
				server.runCommand("gamemode survival @p"); context.waitTicks(3); state.enabled = true;
				context.runOnClient(client -> { client.player.getInventory().setSelectedSlot(0); AvisaAreia.autoSaque().start(); });
				if(!effectTests && state.model==null)server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().sendSystemMessage(Component.literal(fixture.get("effect").getAsString())));
				float minHealth = 20, hpAt40 = 20; int ticks = 0, stalled = 0, maxStalled = 0, killsAt40=0; boolean aliveAt40=true; double back = 0; Sample sample = null; Vec3 previous = context.computeOnClient(client -> client.player.position()); double initialZ = previous.z;
				for (; ticks < Integer.getInteger("avisaareia.combatCap", 800); ticks += 2) {
					context.waitTicks(2); sample = context.computeOnClient(client -> new Sample(client.player.isAlive(), AvisaAreia.autoSaque().isActive(), client.player.getHealth(), client.level.getEntitiesOfClass(LivingEntity.class, area, e -> e instanceof Enemy && e.isAlive()).size(), client.player.position()));
					minHealth = Math.min(minHealth, sample.hp()); back = Math.max(back, sample.pos().z - initialZ);
					if (ticks < 800) { killsAt40=state.total-sample.left(); aliveAt40=sample.alive(); hpAt40=minHealth; }
					stalled = RaidNavigation.horizontal(previous,sample.pos()) < .015 ? stalled + 2 : 0; maxStalled = Math.max(maxStalled,stalled); previous = sample.pos();
					if (!sample.alive() || !sample.active() || sample.left() == 0) break;
				}
				state.enabled = false;
				try {Files.writeString(Path.of("pantanal-trace-"+run+".json"),new Gson().toJson(context.computeOnClient(client->AvisaAreia.autoSaque().telemetry())));}catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}
				var result = new Result(run, fixture.get("source").getAsString(), sample.alive() && sample.left() == 0, sample.alive(), state.total - sample.left(), sample.left(), ticks, minHealth, back, maxStalled, state.uses, context.computeOnClient(client -> AvisaAreia.autoSaque().lastStopReason()),killsAt40,aliveAt40,hpAt40,state.model!=null?"calibrated_"+state.model.get("effect").getAsString()+"_8_kills_20s":effectTests?(state.effect==0?"frenesi_speed_observed_damage_estimated":"freezing_progression_estimated"):"recorded_groups_without_plugin_challenge",state.resolved);
				results.add(result); AvisaAreia.LOGGER.info("[pantanal combate resultado] {}", result); context.takeScreenshot("pantanal-combate-" + run);
				try { Files.writeString(Path.of("pantanal-combat-results.json"), new GsonBuilder().setPrettyPrinting().create().toJson(results)); } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
			}
		} finally { state.enabled = false;RaidReplicaRuntime.active=false; context.runOnClient(client -> AvisaAreia.autoSaque().stop("fim da replica")); }
	}
	private static void loadCatalogs(List<JsonObject> fixtures,Path input) {
		try {
			List<Path> paths;if(Files.isDirectory(input)){try(var stream=Files.list(input)){paths=stream.filter(p->p.toString().endsWith(".gz")).sorted().toList();}}else paths=List.of(input);fixtures.clear();
			for(Path path:paths)try(var reader=new java.io.InputStreamReader(new java.util.zip.GZIPInputStream(Files.newInputStream(path)),java.nio.charset.StandardCharsets.UTF_8)) {
				var catalog=JsonParser.parseReader(reader).getAsJsonObject();if(!catalog.get("island").getAsString().equals("Ilha Pantanal"))throw new AssertionError("Catalogo nao pertence ao mapa Pantanal");
				var fixture=new JsonObject();fixture.addProperty("source",path.toString());fixture.addProperty("effect","nenhum");fixture.add("catalog",catalog);var frame=catalog.getAsJsonObject("entry").deepCopy();var mobs=new JsonArray();var ids=new HashSet<Integer>();int first=frame.get("tick").getAsInt();
				for(var value:catalog.getAsJsonArray("variants")){var v=value.getAsJsonObject();if(v.get("tick").getAsInt()>first+40||!ids.add(v.get("id").getAsInt()))continue;var m=new JsonObject();m.add("type",v.get("type"));m.add("speed",v.get("speed"));var p=new JsonObject();for(String c:List.of("x","y","z"))p.add(c,v.get(c));m.add("position",p);m.addProperty("item","minecraft:air");m.add("variant",v);mobs.add(m);}frame.add("mobs",mobs);fixture.add("frame",frame);fixtures.add(fixture);
			}
		}catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}
	}
	private void tickRecordedEffect(net.minecraft.server.MinecraftServer server,net.minecraft.server.level.ServerPlayer player,State state) {
		RaidReplicaRuntime.frenzy=state.started&&!state.resolved&&state.model.get("effect").getAsString().equals("frenesi");
		if(!state.started && state.ticks>=state.startAt) {
			state.started=true;state.goalBase=state.kills;player.sendSystemMessage(Component.literal("EFEITO: "+state.model.get("effect").getAsString()));
			if(state.model.get("effect").getAsString().equals("frenesi"))for(var mob:server.overworld().getEntitiesOfClass(LivingEntity.class,area,e->e instanceof Enemy && e.isAlive())){var speed=mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);if(speed!=null){state.baseSpeed.put(mob.getId(),speed.getBaseValue());speed.setBaseValue(speed.getBaseValue()*1.25);}}
		}
		if(!state.started || state.resolved)return;int age=state.ticks-state.startAt;
		if(age<=400 && state.kills-state.goalBase>=8) {
			state.resolved=true;player.setTicksFrozen(0);player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(RaidReplicaRuntime.normalSpeed);
			for(var entry:state.baseSpeed.entrySet()){var mob=server.overworld().getEntity(entry.getKey());if(mob instanceof LivingEntity living)living.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(entry.getValue());}
			AvisaAreia.LOGGER.info("[replica desafio] 8 abates em {} ticks; efeito removido",age);return;
		}
		if(state.model.get("effect").getAsString().equals("congelamento")) {
			int frozen=Math.min(140,40+age/4);player.setTicksFrozen(frozen);var speed=player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);double sprint=player.isSprinting()?1.3:1,target=RaidReplicaRuntime.normalSpeed*RaidReplicaRuntime.freezeRatio(state.model,frozen)*sprint;speed.setBaseValue(speed.getBaseValue()+(target-speed.getValue())/sprint);
		}
	}
}
