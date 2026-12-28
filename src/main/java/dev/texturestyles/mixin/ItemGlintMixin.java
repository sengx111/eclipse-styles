package dev.texturestyles.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.texturestyles.Glints;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState.FoilType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The glint of an item gets texture positions of its own. The game has a kind of glint that can do this, used for compasses. */
@Mixin(ItemFeatureRenderer.class)
abstract class ItemGlintMixin {
	@WrapOperation(method = "prepareMainSubmit", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/model/geometry/BakedQuad$MaterialInfo;itemGlintRenderType()Lnet/minecraft/client/renderer/rendertype/RenderType;"))
	private RenderType texturestyles$type(BakedQuad.MaterialInfo material, Operation<RenderType> original) {
		return material.itemGlintSpecialRenderType();
	}

	@WrapOperation(method = "prepareMainSubmit", at = @At(value = "INVOKE",
		target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;putBakedQuad(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lnet/minecraft/client/resources/model/geometry/BakedQuad;Lcom/mojang/blaze3d/vertex/QuadInstance;)V"))
	private void texturestyles$glint(VertexConsumer out, PoseStack.Pose pose, BakedQuad quad, QuadInstance instance, Operation<Void> original, ItemFeatureRenderer.Submit item) {
		original.call(item.foilType() == FoilType.STANDARD ? Glints.item(out, quad) : out, pose, quad, instance);
	}
}