package dev.texturestyles.mixin;

import dev.texturestyles.QuietReload;
import net.minecraft.client.resources.model.ModelManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pictures and models are exchanged together. */
@Mixin(ModelManager.class)
public abstract class ModelManagerMixin {
	@Inject(method = "apply", at = @At("HEAD"), cancellable = true)
	private void texturestyles$before(CallbackInfo ci) {
		if (QuietReload.beforeModels()) ci.cancel();
	}

	@Inject(method = "apply", at = @At("TAIL"))
	private void texturestyles$after(CallbackInfo ci) {
		QuietReload.afterModels();
	}
}
