package dev.texturestyles.mixin;

import dev.texturestyles.Previews;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.sugar.Local;

/** How dark the shadow of dropped items is. */
@Mixin(EntityRenderer.class)
public abstract class ShadowMixin {
	@Inject(method = "extractShadow", at = @At("TAIL"))
	private void texturestyles$strength(CallbackInfo ci, @Local(argsOnly = true) EntityRenderState state) {
		if (state instanceof ItemEntityRenderState) Previews.shade(state.shadowPieces);
	}
}
