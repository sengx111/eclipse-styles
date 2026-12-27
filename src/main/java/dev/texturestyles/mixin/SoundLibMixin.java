package dev.texturestyles.mixin;

import com.mojang.blaze3d.audio.SoundBuffer;
import dev.texturestyles.Sounds;
import dev.texturestyles.TextureStyles;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Our sounds are computed instead of being loaded from a file. */
@Mixin(SoundBufferLibrary.class)
public abstract class SoundLibMixin {
	@Shadow @Final private Map<Identifier, CompletableFuture<SoundBuffer>> cache;

	@Inject(method = "getCompleteBuffer", at = @At("HEAD"), cancellable = true)
	private void texturestyles$buffer(Identifier id, CallbackInfoReturnable<CompletableFuture<SoundBuffer>> ci) {
		if (id.getNamespace().equals(TextureStyles.ID)) {
			ci.setReturnValue(cache.computeIfAbsent(id, i -> CompletableFuture.completedFuture(Sounds.buffer(i))));
		}
	}
}