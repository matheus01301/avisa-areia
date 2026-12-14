package avisaareia.mixin;

import avisaareia.AvisaAreia;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@ModifyExpressionValue(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;isWindowActive()Z"))
	private boolean avisaareia$keepMiningWithoutAutoPause(boolean focused) {
		// Só evita o menu automático de perda de foco; Escape continua abrindo o menu.
		return focused || AvisaAreia.isAutomationActive();
	}

	@Inject(method = "pick", at = @At("HEAD"))
	private void avisaareia$smoothView(float partialTick, CallbackInfo ci) {
		AvisaAreia.autoMiner().updateView(Minecraft.getInstance());
		AvisaAreia.autoSaque().updateView(Minecraft.getInstance());
	}

	@Inject(method = "pick", at = @At("RETURN"))
	private void avisaareia$guardAttack(float partialTick, CallbackInfo ci) {
		AvisaAreia.autoMiner().updateAttack(Minecraft.getInstance());
	}
}
