package dev.texturestyles.mixin;

import dev.texturestyles.Sounds;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
	@Inject(method = "play", at = @At("HEAD"), cancellable = true)
	private void texturestyles$silence(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> ci) {
		if (Sounds.silence(sound)) ci.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
	}
}