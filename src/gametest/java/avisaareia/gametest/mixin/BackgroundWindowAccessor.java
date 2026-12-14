package avisaareia.gametest.mixin;

import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** O harness cancela onIconify; espelha o estado nativo real somente no teste. */
@Mixin(Window.class)
public interface BackgroundWindowAccessor {
	@Accessor("iconified")
	void avisaareiaTest$setIconified(boolean value);
}
