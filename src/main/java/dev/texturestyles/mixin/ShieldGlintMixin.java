package dev.texturestyles.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import dev.texturestyles.Glints;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.feature.ModelPartFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ModelPartFeatureRenderer.class)
abstract class ShieldGlintMixin {
	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/ItemFeatureRenderer;getFoilBuffer(Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/rendertype/RenderType;ZZ)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
	private VertexConsumer texturestyles$shield(MultiBufferSource buffers, RenderType type, boolean sheeted, boolean foil, Operation<VertexConsumer> original, @Local SubmitNodeStorage.ModelPartSubmit part) {
		if (part.sprite() == null || !part.sprite().atlasLocation().equals(Sheets.SHIELD_SHEET)) return original.call(buffers, type, sheeted, foil);
		RenderType glint = ItemFeatureRenderer.getFoilRenderType(type, sheeted);
		return VertexMultiConsumer.create(Glints.shield(buffers.getBuffer(glint), part.sprite()), buffers.getBuffer(type));
	}
}
