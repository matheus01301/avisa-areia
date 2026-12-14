package avisaareia.mixin;

import avisaareia.AvisaAreia;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
public abstract class MinecraftInputMixin {
	@ModifyExpressionValue(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/MouseHandler;isMouseGrabbed()Z"))
	private boolean avisaareia$allowOwnedAttackWithoutCursorCapture(boolean grabbed) {
		// Mantém o ataque normal do jogo, sem capturar ou mover o cursor do Windows.
		return grabbed || AvisaAreia.autoMiner().isActive();
	}
}
