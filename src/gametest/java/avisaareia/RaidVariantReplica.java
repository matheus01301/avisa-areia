package avisaareia;

import com.google.gson.*;
import java.util.*;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;

/** Reaplica dados efetivamente capturados; habilidades do plugin usam modelos separados. */
final class RaidVariantReplica {
	static void appearance(LivingEntity mob,JsonObject variant,RegistryAccess registry) {
		mob.setCustomName(Component.literal(variant.get("name").getAsString()));
		if(mob instanceof net.minecraft.world.entity.monster.zombie.Zombie zombie)zombie.setBaby(variant.get("baby").getAsBoolean());
		var ops=RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,registry);
		var gear=variant.getAsJsonObject("equipment");
		for(var slot:List.of(EquipmentSlot.MAINHAND,EquipmentSlot.OFFHAND,EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET)) {
			JsonElement value=gear.get(slot.name().toLowerCase(Locale.ROOT));
			mob.setItemSlot(slot,value==null || value.isJsonNull() || (value.isJsonPrimitive() && value.getAsString().equals("minecraft:air"))?ItemStack.EMPTY:ItemStack.CODEC.parse(ops,value).result().orElseThrow());
		}
		for(var value:variant.getAsJsonArray("effects")) {String text=value.getAsString();int colon=text.lastIndexOf(':');var effect=registry.lookupOrThrow(Registries.MOB_EFFECT).getOrThrow(ResourceKey.create(Registries.MOB_EFFECT,Identifier.parse(text.substring(0,colon))));mob.addEffect(new net.minecraft.world.effect.MobEffectInstance(effect,12000,Integer.parseInt(text.substring(colon+1))));}
	}
	static void attributes(LivingEntity mob,JsonObject variant,RegistryAccess registry) {
		for(var entry:variant.getAsJsonObject("clientAttributes").entrySet()) {
			var holder=registry.lookupOrThrow(Registries.ATTRIBUTE).getOrThrow(ResourceKey.create(Registries.ATTRIBUTE,Identifier.parse(entry.getKey())));var attribute=mob.getAttribute(holder);if(attribute==null)continue;
			var data=entry.getValue().getAsJsonObject();attribute.removeModifiers();attribute.setBaseValue(data.get("base").getAsDouble());
			if(data.has("modifiers"))for(var value:data.getAsJsonArray("modifiers")) {var m=value.getAsJsonObject();attribute.addTransientModifier(new AttributeModifier(Identifier.parse(m.get("id").getAsString()),m.get("amount").getAsDouble(),AttributeModifier.Operation.valueOf(m.get("operation").getAsString())));}
		}
		mob.setHealth(mob.getMaxHealth());
	}
}
