package avisaareia;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.world.entity.LivingEntity;

/** Vida publicada no nome pelo Saque; a vida vanilla pode permanecer inalterada. */
final class RaidMobHealth {
	private static final Pattern HEALTH=Pattern.compile("[\\uE046\\u2764\\u2665]\\s*([0-9][0-9.,]*)([kKmM]?)");
	private final ArrayDeque<Double> damage=new ArrayDeque<>();
	private LivingEntity pending;
	private double before;
	private int attackTick;
	void begin() { pending=null; damage.clear(); for(int i=0;i<5;i++)damage.add(80.0); }
	static OptionalDouble displayed(String name) {
		var match=HEALTH.matcher(name);if(!match.find())return OptionalDouble.empty();
		String number=match.group(1),suffix=match.group(2);
		if(suffix.isEmpty() && number.matches("[0-9]{1,3}([.,][0-9]{3})+"))number=number.replace(".","").replace(",","");
		else number=number.replace(',','.');
		try { double value=Double.parseDouble(number)*(suffix.equalsIgnoreCase("k")?1000:suffix.equalsIgnoreCase("m")?1000000:1);return Double.isFinite(value)&&value>=0?OptionalDouble.of(value):OptionalDouble.empty(); }
		catch(NumberFormatException e){return OptionalDouble.empty();}
	}
	void learn(double amount) {if(!Double.isFinite(amount)||amount<1||amount>100000)return;damage.addLast(amount);while(damage.size()>31)damage.removeFirst();}
	double damagePerHit() {if(damage.isEmpty())return 80;var sorted=new ArrayList<>(damage);Collections.sort(sorted);return sorted.get(sorted.size()/2);}
	double priority(LivingEntity mob) {var hp=displayed(mob.getName().getString());return hp.isPresent()?hitPriority(hp.getAsDouble()):mob.getHealth();}
	double hitPriority(double hp) {return Math.ceil(hp/damagePerHit())*8;}
	void attack(LivingEntity mob,int tick) {var hp=displayed(mob.getName().getString());if(hp.isPresent()){pending=mob;before=hp.getAsDouble();attackTick=tick;}}
	void tick(int tick) {
		if(pending==null)return;
		if(tick-attackTick>6 || pending.isRemoved()){pending=null;return;}
		var hp=displayed(pending.getName().getString());
		if(hp.isPresent() && hp.getAsDouble()>0 && hp.getAsDouble()<before) {learn(before-hp.getAsDouble());pending=null;}
	}
}
