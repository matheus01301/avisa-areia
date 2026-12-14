package avisaareia;

import com.google.gson.*;
import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.damagesource.DamageSource;

/** Calibração de combate do plugin para o mundo de teste, sem alterar o jogo real. */
public final class RaidReplicaRuntime {
	public static volatile boolean active;
	public static volatile boolean frenzy;
	private static JsonObject model;
	static double playerMax=200,normalSpeed=.114739,regenPerSecond=4;
	private static final Map<String,Double> damage=new HashMap<>();
	private static final Map<Integer,Double> hp=new HashMap<>();
	private static final Pattern NUMBER=Pattern.compile("\\uE046\\s*([0-9]+)");
	static String kind(String text){return text.split("\\uE046",2)[0].trim();}
	static void configure(JsonObject catalog) {
		active=false;frenzy=false;model=catalog.has("replicaModel")?catalog.getAsJsonObject("replicaModel"):null;damage.clear();hp.clear();var samples=new HashMap<String,List<Double>>();
		var labels=new HashMap<Integer,List<JsonObject>>();
		for(var value:catalog.getAsJsonArray("labels")){var l=value.getAsJsonObject();var m=NUMBER.matcher(l.get("text").getAsString());if(!m.find())continue;int id=l.get("id").getAsInt();double health=Double.parseDouble(m.group(1));hp.merge(id,health,Math::max);labels.computeIfAbsent(id,k->new ArrayList<>()).add(l);}
		for(var value:catalog.getAsJsonArray("attacks")) {
			var a=value.getAsJsonObject();if(a.get("charge").getAsDouble()<.95)continue;var series=labels.get(a.get("target").getAsInt());if(series==null)continue;
			int tick=a.get("tick").getAsInt();JsonObject before=null,after=null;
			for(var l:series){int t=l.get("tick").getAsInt();if(t<=tick)before=l;else if(t<=tick+6){after=l;break;}}
			if(before==null||after==null)continue;var b=NUMBER.matcher(before.get("text").getAsString());var e=NUMBER.matcher(after.get("text").getAsString());if(!b.find()||!e.find())continue;
			double delta=Double.parseDouble(b.group(1))-Double.parseDouble(e.group(1));if(delta>0&&Double.parseDouble(e.group(1))>0)samples.computeIfAbsent(kind(before.get("text").getAsString()),k->new ArrayList<>()).add(delta);
		}
		for(var entry:samples.entrySet()){Collections.sort(entry.getValue());damage.put(entry.getKey(),entry.getValue().get(entry.getValue().size()/2));}
		if(catalog.has("replicaModel")) {
			var model=catalog.getAsJsonObject("replicaModel");for(var e:model.getAsJsonObject("damageByKind").entrySet())damage.put(e.getKey(),e.getValue().getAsDouble());playerMax=model.get("playerMaxHP").getAsDouble();regenPerSecond=model.get("regenHPPerSecond").getAsDouble();
		}
		normalSpeed=catalog.getAsJsonObject("entry").get("movementSpeed").getAsDouble();
		for(var value:catalog.getAsJsonArray("overlays")){var o=value.getAsJsonObject();if(o.get("frozenTicks").getAsInt()==0)normalSpeed=Math.min(normalSpeed,o.get("movementSpeed").getAsDouble());}
		AvisaAreia.LOGGER.info("[replica calibracao] dano por variante={} velocidade={} HP jogador={}; dano recebido e regeneracao ainda aproximados",damage,normalSpeed,playerMax);
	}
	public static double motionFactor(LivingEntity mob) {
		if(model==null || !model.has("motionGains"))return 1;var row=model.getAsJsonObject("motionGains").getAsJsonObject(kind(mob.getName().getString()));if(row==null)return 1;
		return row.get("normal").getAsDouble()*(frenzy?row.get("frenzyExtra").getAsDouble():1);
	}
	static double freezeRatio(JsonObject model,int frozen) {
		var curve=model.getAsJsonArray("freezeCurve");double beforeX=0,beforeY=1;
		for(var value:curve){var p=value.getAsJsonObject();double x=p.get("frozenTicks").getAsDouble(),y=p.get("speedRatio").getAsDouble();if(frozen<=x)return beforeY+(y-beforeY)*(frozen-beforeX)/Math.max(1,x-beforeX);beforeX=x;beforeY=y;}
		return beforeY;
	}
	static void initialize(LivingEntity mob,JsonObject variant) {
		double health=hp.getOrDefault(variant.get("id").getAsInt(),variant.get("maxHealth").getAsDouble());
		var max=mob.getAttribute(Attributes.MAX_HEALTH);if(max!=null){max.removeModifiers();max.setBaseValue(health);}
		var armor=mob.getAttribute(Attributes.ARMOR);if(armor!=null){armor.removeModifiers();armor.setBaseValue(0);}
		mob.setHealth((float)health);updateName(mob);
	}
	public static boolean applies(LivingEntity target,DamageSource source){return active && ((target instanceof Enemy && source.getEntity() instanceof net.minecraft.server.level.ServerPlayer)||(target instanceof net.minecraft.server.level.ServerPlayer && source.getEntity() instanceof Enemy));}
	public static float amount(LivingEntity target,DamageSource source) {
		if(target instanceof Enemy) {target.invulnerableTime=0;return damage.getOrDefault(kind(target.getName().getString()),83.0).floatValue();}
		return (float)(22/playerMax*20); // Perda de ~20-23 HP observada; valor conservador até atribuir cada ataque.
	}
	public static void updateName(LivingEntity mob) {if(mob instanceof Enemy && NUMBER.matcher(mob.getName().getString()).find())mob.setCustomName(net.minecraft.network.chat.Component.literal(kind(mob.getName().getString())+" \uE046"+(int)Math.ceil(mob.getHealth())));}
	public static float clientHealth(LivingEntity mob,float actual){return active && mob.level().isClientSide() && mob instanceof Enemy && NUMBER.matcher(mob.getName().getString()).find() && actual>0 ? (mob.getType()==EntityType.SILVERFISH?8:20) : actual;}
}
