package avisaareia.mixin;

import avisaareia.AvisaAreia;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Toda mudança de bloco vinda do servidor (uma a uma ou em lote) passa por aqui. */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
	@Inject(method = "setServerVerifiedBlockState", at = @At("HEAD"))
	private void avisaareia$onServerBlock(BlockPos pos, BlockState state, int flags, CallbackInfo ci) {
		ClientLevel level = (ClientLevel) (Object) this;
		AvisaAreia.onServerBlock(level, pos, level.getBlockState(pos), state);
	}
}
