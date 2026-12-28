package dev.texturestyles.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While the game loads its resources, Skyboxify fills its list of skies in another thread. Going through the list at the
 * same time crashes the game, and a changed style can make the game load in the middle of a world.
 */
@Pseudo
@Mixin(targets = "btw.lowercase.skyboxify.skybox.SkyboxManager", remap = false)
public abstract class SkyboxifyTickMixin {
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
	private void texturestyles$notWhileLoading(CallbackInfo ci) {
		if (Minecraft.getInstance().gui.overlay() != null) ci.cancel();
	}
}
