package avisaareia.gametest.mixin;
import avisaareia.RaidReplicaRuntime;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class RaidReplicaDamageMixin {
	@Unique private boolean avisaareia$calibrated;
	@Inject(method="hurtServer",at=@At("HEAD"),cancellable=true)
	private void avisaareia$damage(ServerLevel level,DamageSource source,float amount,CallbackInfoReturnable<Boolean> ci) {
		LivingEntity mob=(LivingEntity)(Object)this;if(avisaareia$calibrated||!RaidReplicaRuntime.applies(mob,source))return;
		avisaareia$calibrated=true;
		try {boolean hurt=mob.hurtServer(level,source,RaidReplicaRuntime.amount(mob,source));RaidReplicaRuntime.updateName(mob);ci.setReturnValue(hurt);}
		finally{avisaareia$calibrated=false;}
	}
	@Inject(method="getHealth",at=@At("RETURN"),cancellable=true)
	private void avisaareia$privateHealth(CallbackInfoReturnable<Float> ci){ci.setReturnValue(RaidReplicaRuntime.clientHealth((LivingEntity)(Object)this,ci.getReturnValueF()));}
}
