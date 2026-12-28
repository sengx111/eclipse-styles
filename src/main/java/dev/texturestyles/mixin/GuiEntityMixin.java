package dev.texturestyles.mixin;

import dev.texturestyles.Bloom;
import net.minecraft.client.gui.render.pip.GuiEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the glow that an entity is drawn in a menu and not in the world. */
@Mixin(GuiEntityRenderer.class)
public abstract class GuiEntityMixin {
	@Unique private static final String TEXTURESTYLES$METHOD = "renderToTexture(Lnet/minecraft/client/renderer/state/gui/pip/GuiEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V";

	@Inject(method = TEXTURESTYLES$METHOD, at = @At("HEAD"))
	private void texturestyles$start(CallbackInfo ci) {
		Bloom.gui = true;
	}

	@Inject(method = TEXTURESTYLES$METHOD, at = @At("RETURN"))
	private void texturestyles$end(CallbackInfo ci) {
		Bloom.gui = false;
	}
}
