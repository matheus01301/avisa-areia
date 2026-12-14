package avisaareia;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPOutputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;

/** Variantes conhecidas pelo cliente, sem assumir que incluem regras privadas do plugin. */
final class RaidMobCatalog {
	private record Modifier(String id,double amount,String operation) {}
	private record Attribute(double base, double value,List<Modifier> modifiers) {}
	private record Variant(int tick, int id, String type, String name, double x,double y,double z,double speed,float maxHealth, boolean baby, boolean invisible,
		double width, double height, Map<String,Attribute> clientAttributes, JsonObject equipment, List<String> effects, List<String> passengers) {}
	private record Event(int tick, String text) {}
	private record Label(int tick,int id,String type,String text,double x,double y,double z,int vehicle) {}
	private record Attack(int tick,int target,String name,float charge,double x,double y,double z) {}
	private record Overlay(int tick,List<String> lines,int frozenTicks,double movementSpeed) {}
	private final Map<String,Variant> variants = new LinkedHashMap<>();
	private final List<Event> events = new ArrayList<>();
	private final List<Label> labels=new ArrayList<>();
	private final List<Attack> attacks=new ArrayList<>();
	private final List<Overlay> overlays=new ArrayList<>();
	private final Map<Integer,String> lastLabels=new HashMap<>();
	private JsonObject entry;
	private String island;
	void reset() { variants.clear(); events.clear(); labels.clear();attacks.clear();overlays.clear();lastLabels.clear();entry=null;island=null; }
	void tick(Minecraft client,int tick) {
		if(tick%2==0 && labels.size()<8192)for(var entity:client.level.getEntities((Entity)null,client.player.getBoundingBox().inflate(32),e->e.hasCustomName() || e instanceof Display.TextDisplay)) {
			String text=entity instanceof Display.TextDisplay display?display.getText().getString():entity.getName().getString();
			if(text.equals(lastLabels.put(entity.getId(),text)))continue;
			labels.add(new Label(tick,entity.getId(),BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString(),text,entity.getX(),entity.getY(),entity.getZ(),entity.getVehicle()==null?-1:entity.getVehicle().getId()));
		}
		if(tick%10==0 && overlays.size()<512)overlays.add(new Overlay(tick,AutoSaque.scoreboard(client).stream().map(RaidSignals::plain).toList(),client.player.getTicksFrozen(),client.player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)));
	}
	void attack(Entity target,float charge,int tick) {if(attacks.size()<2048)attacks.add(new Attack(tick,target.getId(),target.getName().getString(),charge,target.getX(),target.getY(),target.getZ()));}
	void message(String text, int tick) {
		String plain=RaidMenu.text(text);
		if (events.size()<128 && (plain.startsWith("efeito:") || plain.startsWith("efeito de sorte:"))) events.add(new Event(tick,RaidSignals.plain(text)));
	}
	void sample(Minecraft client,List<LivingEntity> enemies,int tick) {
		if (variants.size()>=256) return;
		if(!enemies.isEmpty() && entry==null) {
			entry=new JsonObject();var pos=new JsonObject();pos.addProperty("x",client.player.getX());pos.addProperty("y",client.player.getY());pos.addProperty("z",client.player.getZ());entry.add("player",pos);entry.addProperty("yaw",client.player.getYRot());entry.addProperty("pitch",client.player.getXRot());entry.addProperty("health",client.player.getHealth());
			entry.addProperty("tick",tick);entry.addProperty("frozenTicks",client.player.getTicksFrozen());entry.addProperty("movementSpeed",client.player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED));entry.addProperty("attackSpeed",client.player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED));entry.add("weapon",ItemStack.CODEC.encodeStart(RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,client.level.registryAccess()),client.player.getMainHandItem()).result().orElse(JsonNull.INSTANCE));var selected=AutoSaque.currentIsland(client);island=selected==null?"unknown":selected.label();
		}
		var ops=RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,client.level.registryAccess());
		for (var mob:enemies) {
			List<String> effects=mob.getActiveEffects().stream().map(e->BuiltInRegistries.MOB_EFFECT.getKey(e.getEffect().value())+":"+e.getAmplifier()).sorted().toList();
			StringBuilder signature=new StringBuilder(mob.getId()+"|"+mob.getName().getString()+"|"+mob.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)+"|"+effects);
			var slots=List.of(EquipmentSlot.MAINHAND,EquipmentSlot.OFFHAND,EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET);
			for(var slot:slots) { var stack=mob.getItemBySlot(slot); signature.append('|').append(BuiltInRegistries.ITEM.getKey(stack.getItem())).append(':').append(stack.getComponents().hashCode()); }
			if (variants.containsKey(signature.toString())) continue;
			var attributes=new TreeMap<String,Attribute>();
			for(var attr:mob.getAttributes().getSyncableAttributes()) attributes.put(BuiltInRegistries.ATTRIBUTE.getKey(attr.getAttribute().value()).toString(),new Attribute(attr.getBaseValue(),attr.getValue(),attr.getModifiers().stream().map(m->new Modifier(m.id().toString(),m.amount(),m.operation().name())).toList()));
			var equipment=new JsonObject();
			for(var slot:slots) { var stack=mob.getItemBySlot(slot); equipment.add(slot.name().toLowerCase(Locale.ROOT),stack.isEmpty()?new JsonPrimitive("minecraft:air"):ItemStack.CODEC.encodeStart(ops,stack).result().orElse(JsonNull.INSTANCE)); }
			variants.put(signature.toString(),new Variant(tick,mob.getId(),BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString(),mob.getName().getString(),mob.getX(),mob.getY(),mob.getZ(),mob.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED),mob.getMaxHealth(),mob.isBaby(),mob.isInvisible(),mob.getBbWidth(),mob.getBbHeight(),attributes,equipment,effects,mob.getPassengers().stream().map(e->BuiltInRegistries.ENTITY_TYPE.getKey(e.getType())+":"+e.getName().getString()).toList()));
			if (variants.size()>=256) break;
		}
	}
	void save(Path dir,long episode,String result) {
		if (variants.isEmpty()) return;
		try (var writer=new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(dir.resolve("mobs-"+episode+".json.gz"))),StandardCharsets.UTF_8)) {
			var json=new JsonObject(); json.addProperty("episode",episode);json.addProperty("result",result);json.addProperty("source","Client-visible names, equipment, attributes and effects. Server plugin abilities are not encoded here.");
			json.addProperty("island",island);
			Gson gson=new Gson();json.add("entry",entry);json.add("variants",gson.toJsonTree(variants.values()));json.add("events",gson.toJsonTree(events));json.add("labels",gson.toJsonTree(labels));json.add("attacks",gson.toJsonTree(attacks));json.add("overlays",gson.toJsonTree(overlays));gson.toJson(json,writer);
		} catch(IOException|RuntimeException e) { AvisaAreia.LOGGER.warn("Falha ao gravar variantes dos mobs",e); }
	}
}
