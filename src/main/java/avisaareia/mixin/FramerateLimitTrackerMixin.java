package avisaareia.mixin;

import avisaareia.AvisaAreia;
import com.mojang.blaze3d.platform.FramerateLimitTracker;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FramerateLimitTracker.class)
public abstract class FramerateLimitTrackerMixin {
	@Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true)
	private void avisaareia$keepBackgroundTicksAndView(CallbackInfoReturnable<Integer> cir) {
		if (!AvisaAreia.isAutomationActive()) return;
		Minecraft client = Minecraft.getInstance();
		if (!client.isWindowActive() || client.getWindow().isIconified()) {
			// 10 FPS faz a câmera e os ticks atrasarem. 60 mantém o controle suave.
			cir.setReturnValue(60);
		} else {
			client.getFramerateLimitTracker().onInputReceived();
		}
	}
}
