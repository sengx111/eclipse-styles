package dev.texturestyles.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.texturestyles.Glints;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState.FoilType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The glint of an item gets texture positions of its own. */
@Mixin(ItemFeatureRenderer.class)
abstract class ItemGlintMixin {
	@WrapOperation(method = "renderItem", at = @At(value = "INVOKE", ordinal = 0,
		target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;putBakedQuad(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lnet/minecraft/client/resources/model/geometry/BakedQuad;Lcom/mojang/blaze3d/vertex/QuadInstance;)V"))
	private void texturestyles$glint(VertexConsumer foil, PoseStack.Pose pose, BakedQuad quad, QuadInstance instance, Operation<Void> original,
			MultiBufferSource.BufferSource buffers, OutlineBufferSource outlines, SubmitNodeStorage.ItemSubmit item) {
		original.call(foil, pose, item.foilType() == FoilType.STANDARD ? Glints.quad(quad) : quad, instance);
	}
}