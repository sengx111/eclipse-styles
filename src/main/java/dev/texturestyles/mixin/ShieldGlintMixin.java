package dev.texturestyles.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.texturestyles.Glints;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.UvMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ModelFeatureRenderer.class)
abstract class ShieldGlintMixin {
	@WrapOperation(method = "prepareModel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/UvMapping;wrap(Lcom/mojang/blaze3d/vertex/VertexConsumer;)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
	private VertexConsumer texturestyles$shield(UvMapping mapping, VertexConsumer buffer, Operation<VertexConsumer> original, ModelFeatureRenderer.Submit<?> submit) {
		boolean glint = submit.renderType() == RenderTypes.patternedShieldGlint() && mapping instanceof TextureAtlasSprite s && s.atlasLocation().equals(Sheets.SHIELD_SHEET);
		return original.call(mapping, glint ? Glints.shield(buffer, (TextureAtlasSprite) mapping) : buffer);
	}
}