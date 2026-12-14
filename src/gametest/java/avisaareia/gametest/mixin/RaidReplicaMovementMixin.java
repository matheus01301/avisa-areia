package avisaareia.gametest.mixin;
import avisaareia.RaidReplicaRuntime;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.MoveControl;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(MoveControl.class)
public abstract class RaidReplicaMovementMixin {
	@Shadow @Final protected Mob mob;
	@ModifyVariable(method="setWantedPosition",at=@At("HEAD"),argsOnly=true,ordinal=3)
	private double avisaareia$navigationSpeed(double original){return RaidReplicaRuntime.active&&!mob.level().isClientSide()?original*RaidReplicaRuntime.motionFactor(mob):original;}
}
