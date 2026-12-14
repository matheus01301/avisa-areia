package avisaareia.mixin;

import avisaareia.AvisaAreia;
import net.minecraft.client.gui.Gui;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class RaidMessagesMixin {
	@Inject(method = {"setTitle", "setSubtitle"}, at = @At("HEAD"))
	private void avisaareia$raidRewardMessage(Component message, CallbackInfo ci) {
		AvisaAreia.receiveRaidReward(message);
		AvisaAreia.autoSaque().onMessage(message);
	}

	@Inject(method = "setOverlayMessage", at = @At("HEAD"))
	private void avisaareia$raidActionbar(Component message, boolean animate, CallbackInfo ci) {
		AvisaAreia.receiveRaidReward(message);
		AvisaAreia.autoSaque().onMessage(message);
	}
}
