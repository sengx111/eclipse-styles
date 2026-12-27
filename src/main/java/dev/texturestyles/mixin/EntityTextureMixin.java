package dev.texturestyles.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import dev.texturestyles.TextureSwapper;
import net.minecraft.client.renderer.texture.ReloadableTexture;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ReloadableTexture.class)
public abstract class EntityTextureMixin implements TextureSwapper.EntityUploader {
	@Shadow @Final private Identifier resourceId;
	@Unique private boolean texturestyles$busy;

	@Shadow
	protected abstract void doLoad(NativeImage image);

	@Override
	public void texturestyles$load(NativeImage image) {
		doLoad(image);
	}

	@Inject(method = "doLoad", at = @At("HEAD"), cancellable = true)
	private void texturestyles$style(NativeImage image, CallbackInfo ci) {
		if (texturestyles$busy) return;
		NativeImage styled = TextureSwapper.onEntityTexture(resourceId, image);
		if (styled == null) return;
		texturestyles$busy = true;
		try (styled) {
			doLoad(styled);
		} finally {
			texturestyles$busy = false;
		}
		ci.cancel();
	}
}