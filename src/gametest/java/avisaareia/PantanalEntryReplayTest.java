package avisaareia;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.ScoreHolder;

/** Reproduz os blocos e a pose exportados pela parada real no Pantanal. */
public final class PantanalEntryReplayTest implements FabricClientGameTest {
	@Override public void runTest(ClientGameTestContext context) {
		if (!Boolean.getBoolean("avisaareia.entryReplay")) return;
		com.google.gson.JsonObject incident;
		try { incident = JsonParser.parseString(Files.readString(Path.of(System.getProperty("avisaareia.entryIncident")))).getAsJsonObject(); }
		catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
		var blocks = new java.util.LinkedHashMap<String,String>();
		for (var terrain : incident.getAsJsonArray("terrain")) for (var value : terrain.getAsJsonObject().getAsJsonArray("blocks")) {
			var b = value.getAsJsonObject(); blocks.put(b.get("x") + " " + b.get("y") + " " + b.get("z"), b.get("state").getAsString().replaceFirst("Block\\{([^}]+)\\}", "$1"));
		}
		var frame = incident.getAsJsonArray("frames").get(incident.getAsJsonArray("frames").size()-1).getAsJsonObject(); var point = frame.getAsJsonObject("player");
		try (var world = context.worldBuilder().create()) {
			var server = world.getServer(); server.runCommand("gamerule minecraft:spawn_mobs false"); server.runCommand("gamemode creative @p"); server.runCommand("forceload add -16 -32 16 8"); context.waitTicks(20);
			server.runCommand("fill -12 40 -24 12 60 4 air"); server.runCommand("fill -12 45 -24 12 45 4 bedrock");
			server.runCommand("setblock -8 45 -23 air"); server.runCommand("setblock -6 45 -23 lava");
			server.runOnServer(s -> { var source = s.createCommandSourceStack().withSuppressedOutput(); for (var entry : blocks.entrySet()) s.getCommands().performPrefixedCommand(source, "setblock " + entry.getKey() + " " + entry.getValue()); });
			server.runCommand("scoreboard objectives add entry dummy SAQUE"); server.runCommand("scoreboard objectives setdisplay sidebar entry");
			server.runOnServer(s -> { var o=s.getScoreboard().getObjective("entry"); s.getScoreboard().getOrCreatePlayerScore(ScoreHolder.forNameOnly("Cidade: Ilha Pantanal"), o).set(2); s.getScoreboard().getOrCreatePlayerScore(ScoreHolder.forNameOnly("Siga o caminho!"),o).set(1); });
			server.runCommand("give @p netherite_sword[unbreakable={}]");
			server.runCommand(String.format(java.util.Locale.ROOT, "tp @p %.8f %.8f %.8f %.4f %.4f", point.get("x").getAsDouble(), point.get("y").getAsDouble(), point.get("z").getAsDouble(), frame.get("yaw").getAsDouble(), frame.get("pitch").getAsDouble())); context.waitTicks(10);
			if (!context.computeOnClient(client -> Math.abs(client.player.getY() - 51.5) < .05)) throw new AssertionError("Pose inicial da replica incorreta");
			server.runCommand("gamemode survival @p"); context.waitTicks(3);
			context.runOnClient(client -> {
				client.options.pauseOnLostFocus=false;
				var bounded = new RaidNavigation(); bounded.maximumDrop(6);
				if (RaidNavigation.surface(client, -10, -23, 51.5) != null) throw new AssertionError("Queda longa habilitada fora da entrada");
				if (bounded.travelSurface(client, -10, -23, 51.5) == null) throw new AssertionError("Piso de chegada seguro recusado");
				if (bounded.travelSurface(client, -8, -23, 51.5) != null) throw new AssertionError("Queda sem piso aceita");
				if (bounded.travelSurface(client, -6, -23, 51.5) != null) throw new AssertionError("Queda em lava aceita");
				Vec3 goal = new Vec3(-1.8112514202865102, 51, -15.8971496908254);
				var step = new RaidNavigation().next(client,goal);
				AvisaAreia.LOGGER.info("[replica entrada] origem={} rota={}",client.player.position(),step);
				for(int x=-2;x<=1;x++)for(int z=-14;z<=-11;z++)AvisaAreia.LOGGER.info("[replica entrada] piso {} {} = {}",x,z,RaidNavigation.surface(client,x,z,51.5));
				AvisaAreia.autoSaque().start();
			});
			for(int tick=0;tick<150&&context.computeOnClient(client->AvisaAreia.autoSaque().isActive()&&client.player.getY()>46.1);tick++)context.waitTick();
			context.takeScreenshot("pantanal-entrada-real");
			AvisaAreia.LOGGER.info("[replica entrada] resultado={} pos={}",context.computeOnClient(client->AvisaAreia.autoSaque().lastStopReason()),context.computeOnClient(client->client.player.position()));
			if(!context.computeOnClient(client->client.player.getY()<=46.1))throw new AssertionError("Nao desceu a entrada real reproduzida");
			if(!context.computeOnClient(client->AvisaAreia.autoSaque().isActive()))throw new AssertionError("Ciclo interrompido durante a descida planejada");
			server.runCommand("forceload add -64 -80 48 32"); context.waitTicks(10);
			var collector = new RaidArenaCapture();
			context.runOnClient(client -> collector.request(client,new net.minecraft.core.BlockPos(-2,46,-31)));
			for (int tick=0;tick<40;tick++) { context.waitTick(); context.runOnClient(collector::tick); }
			try {
				var capture = Path.of("avisa-areia/saque/mapas/ilha-pantanal.json.gz");
				try (var reader = new java.io.InputStreamReader(new java.util.zip.GZIPInputStream(Files.newInputStream(capture)), java.nio.charset.StandardCharsets.UTF_8)) {
					var map = JsonParser.parseReader(reader).getAsJsonObject();
					if (map.getAsJsonArray("missingChunks").size()!=0) throw new AssertionError("Mapa do teste com chunks desconhecidos");
					if (map.getAsJsonObject("bounds").get("minX").getAsInt()!=-50 || map.getAsJsonObject("bounds").get("maxZ").getAsInt()!=17) throw new AssertionError("Coleta nao cobriu a arena inteira");
					if (map.getAsJsonArray("blocks").size()<blocks.size()) throw new AssertionError("Coleta descartou blocos conhecidos da replica");
					AvisaAreia.LOGGER.info("[gametest mapa] captura completa: {} blocos; ar preservado; sem chunks ausentes",map.getAsJsonArray("blocks").size());
				}
			} catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
			server.runCommand("fill -12 45 -36 12 45 -25 bedrock"); server.runCommand("setblock -2 46 -31 chest");
			server.runOnServer(s -> { var o = s.getScoreboard().getObjective("entry"); s.getScoreboard().getOrCreatePlayerScore(ScoreHolder.forNameOnly("Mobs restantes: 0"),o).set(3); });
			context.waitFor(client -> client.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>, 240);
			context.waitTicks(3);
			if(context.computeOnClient(client->AvisaAreia.autoSaque().isActive()))throw new AssertionError("Nao confirmou abertura do bau nas coordenadas reais");
			AvisaAreia.LOGGER.info("[gametest entrada] desceu e abriu o bau real em -2 46 -31");
			context.runOnClient(client->client.setScreen(null));
			server.runOnServer(s->{ var mob=new net.minecraft.world.entity.monster.zombie.Zombie(net.minecraft.world.entity.EntityType.ZOMBIE,s.overworld());mob.setNoAi(true);mob.setPos(7.5,46,-30.5);mob.setCustomName(net.minecraft.network.chat.Component.literal("Zumbi rapido de teste"));mob.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));mob.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SPEED,200,1));s.overworld().addFreshEntity(mob); });
			context.waitTicks(5);var catalog=new RaidMobCatalog();
			context.runOnClient(client->catalog.sample(client,client.level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,new net.minecraft.world.phys.AABB(6,45,-32,9,49,-29),e->e.hasCustomName()),0));
			try {
				Path dir=Path.of("catalog-test");Files.createDirectories(dir);catalog.save(dir,1,"teste");
				try(var reader=new java.io.InputStreamReader(new java.util.zip.GZIPInputStream(Files.newInputStream(dir.resolve("mobs-1.json.gz"))),java.nio.charset.StandardCharsets.UTF_8)) {
					var variant=JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("variants").get(0).getAsJsonObject();
					if(!variant.get("name").getAsString().equals("Zumbi rapido de teste") || !variant.getAsJsonObject("equipment").toString().contains("minecraft:diamond_sword"))throw new AssertionError("Variante perdeu nome ou equipamento");
					if(!variant.getAsJsonObject("equipment").get("offhand").getAsString().equals("minecraft:air"))throw new AssertionError("Mao vazia da variante nao preservada");
					if(variant.getAsJsonObject("clientAttributes").getAsJsonObject("minecraft:movement_speed").get("value").getAsDouble()<.3)throw new AssertionError("Velocidade da variante nao preservada");
					server.runOnServer(s->{var copy=new net.minecraft.world.entity.monster.zombie.Zombie(net.minecraft.world.entity.EntityType.ZOMBIE,s.overworld());copy.setNoAi(true);copy.setPos(10.5,46,-30.5);copy.addTag("variant_copy");RaidVariantReplica.appearance(copy,variant,s.registryAccess());s.overworld().addFreshEntity(copy);});context.waitTicks(3);
					server.runOnServer(s->{var copy=s.overworld().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,new net.minecraft.world.phys.AABB(9,45,-32,12,49,-29),e->e.getTags().contains("variant_copy")).getFirst();RaidVariantReplica.attributes(copy,variant,s.registryAccess());if(!copy.getMainHandItem().is(net.minecraft.world.item.Items.DIAMOND_SWORD)||Math.abs(copy.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)-variant.getAsJsonObject("clientAttributes").getAsJsonObject("minecraft:movement_speed").get("value").getAsDouble())>.0001)throw new AssertionError("Replica nao reaplicou equipamento e atributos da variante");});
					AvisaAreia.LOGGER.info("[gametest variantes] nome, espada, mao vazia e velocidade especial preservados");
				}
			}catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}
		} finally { context.runOnClient(client->AvisaAreia.autoSaque().stop("interrompido pelo teste")); }
	}
}
