package dev.texturestyles.mixin;

import dev.texturestyles.Fonts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.gui.font.FontManager$CachedFontProvider")
public abstract class FontCacheMixin implements Fonts.Cache {
	@Shadow
	public abstract void invalidate();

	@Override
	public void texturestyles$clear() {
		invalidate();
	}

	@Inject(method = "<init>", at = @At("TAIL"))
	private void texturestyles$register(CallbackInfo ci) {
		Fonts.register(this);
	}
}