package dev.texturestyles.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.texturestyles.Glints;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState.FoilType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The glint of an item gets texture positions of its own. */
@Mixin(ItemFeatureRenderer.class)
abstract class ItemGlintMixin {
	@WrapOperation(method = "prepareFoilSubmit", at = @At(value = "INVOKE",
		target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;putBakedQuad(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lnet/minecraft/client/resources/model/geometry/BakedQuad;Lcom/mojang/blaze3d/vertex/QuadInstance;)V"))
	private void texturestyles$glint(VertexConsumer foil, PoseStack.Pose pose, BakedQuad quad, QuadInstance instance, Operation<Void> original, ItemFeatureRenderer.Submit item) {
		original.call(foil, pose, item.foilType() == FoilType.STANDARD ? Glints.quad(quad) : quad, instance);
	}
}