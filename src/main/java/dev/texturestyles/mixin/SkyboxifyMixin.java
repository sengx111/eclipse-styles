package dev.texturestyles.mixin;

import dev.texturestyles.Sky;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skyboxify draws the skies of resource packs. They would cover the chosen sky. */
@Pseudo
@Mixin(targets = "btw.lowercase.skyboxify.Skyboxify", remap = false)
public abstract class SkyboxifyMixin {
	@Inject(method = "renderSkyboxes", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
	private static void texturestyles$ownSky(CallbackInfo ci) {
		if (Sky.active() || net.minecraft.client.Minecraft.getInstance().gui.overlay() != null) ci.cancel();
	}
}
