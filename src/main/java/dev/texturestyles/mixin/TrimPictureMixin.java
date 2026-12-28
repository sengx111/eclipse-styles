package dev.texturestyles.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.platform.NativeImage;
import dev.texturestyles.Bloom;
import net.minecraft.client.resources.palette.PalettedTextureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Trims are colored when they are first needed. Keeps their pixels, so that they can glow. */
@Mixin(PalettedTextureManager.class)
abstract class TrimPictureMixin {
	@Unique private Bloom.Pixels texturestyles$last;

	@ModifyExpressionValue(method = "prepareSlot", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/NativeImage;mappedCopy(Ljava/util/function/IntUnaryOperator;)Lcom/mojang/blaze3d/platform/NativeImage;"))
	private NativeImage texturestyles$keep(NativeImage img) {
		texturestyles$last = Bloom.Pixels.of(img);
		return img;
	}

	@ModifyReturnValue(method = "prepareSlot", at = @At("RETURN"))
	private PalettedTextureManager.Handle texturestyles$store(PalettedTextureManager.Handle handle) {
		if (texturestyles$last != null) Bloom.trimPicture(handle, texturestyles$last);
		texturestyles$last = null;
		return handle;
	}
}