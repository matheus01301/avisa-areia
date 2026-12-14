package avisaareia.mixin;

import java.util.Map;
import java.util.UUID;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lê os nomes das barras que já aparecem na tela do jogador. */
@Mixin(BossHealthOverlay.class)
public interface RaidBossOverlayAccessor {
	@Accessor("events") Map<UUID, LerpingBossEvent> avisaareia$events();
}
