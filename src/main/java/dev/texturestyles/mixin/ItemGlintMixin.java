package dev.texturestyles.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.texturestyles.Glints;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState.FoilType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Draws item and glint one after the other, so that the glint can have texture positions of its own. */
@Mixin(ItemRenderer.class)
abstract class ItemGlintMixin {
	@WrapOperation(method = "renderItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;getFoilBuffer(Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/renderer/rendertype/RenderType;ZZ)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
	private static VertexConsumer texturestyles$plain(MultiBufferSource buffers, RenderType type, boolean sheeted, boolean foil, Operation<VertexConsumer> original) {
		return original.call(buffers, type, sheeted, false);
	}

	@WrapOperation(method = "renderItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;renderQuadList(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Ljava/util/List;[III)V"))
	private static void texturestyles$glint(PoseStack pose, VertexConsumer out, List<BakedQuad> quads, int[] tints, int light, int overlay, Operation<Void> original,
			ItemDisplayContext context, PoseStack pose2, MultiBufferSource buffers, int light2, int overlay2, int[] tints2, List<BakedQuad> quads2, RenderType type, FoilType foil) {
		original.call(pose, out, quads, tints, light, overlay);
		if (foil != FoilType.STANDARD) return;
		RenderType glint = ItemRenderer.getFoilRenderTypes(type, true, true).get(1);
		original.call(pose, buffers.getBuffer(glint), Glints.quads(quads), tints, light, overlay);
	}
}
