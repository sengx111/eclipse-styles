package dev.texturestyles.mixin;

import dev.texturestyles.Fonts;
import net.minecraft.client.gui.font.FontManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FontManager.class)
public abstract class FontManagerMixin {
	@Inject(method = "apply", at = @At("TAIL"))
	private void texturestyles$font(CallbackInfo ci) {
		Fonts.afterReload();
	}
}