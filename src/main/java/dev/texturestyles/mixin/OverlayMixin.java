package dev.texturestyles.mixin;

import dev.texturestyles.HitColor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(OverlayTexture.class)
public abstract class OverlayMixin implements HitColor.Holder {
	@Shadow @Final private DynamicTexture texture;

	@Override
	public DynamicTexture texturestyles$texture() {
		return texture;
	}

	@Inject(method = "<init>", at = @At("TAIL"))
	private void texturestyles$color(CallbackInfo ci) {
		HitColor.paint(texture);
	}
}