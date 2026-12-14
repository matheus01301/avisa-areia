package avisaareia.mixin;

import avisaareia.AvisaAreia;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class AttentionPositionMixin {
	@Unique private Vec3 avisaareia$beforeServerMove;
	@Inject(method = "handleMovePlayer", at = @At("HEAD"))
	private void avisaareia$beforeMove(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
		Minecraft client = Minecraft.getInstance();
		if (client.isSameThread()) avisaareia$beforeServerMove = client.player == null ? null : client.player.position();
	}
	@Inject(method = "handleMovePlayer", at = @At("RETURN"))
	private void avisaareia$afterMove(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
		Minecraft client = Minecraft.getInstance(); Vec3 before = avisaareia$beforeServerMove; avisaareia$beforeServerMove = null;
		if (before != null && client.player != null) AvisaAreia.onServerPosition(before, client.player.position());
	}
}
