package dev.texturestyles.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.ShieldSpecialRenderer;
import net.minecraft.client.renderer.texture.UvMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game draws a shield and its glint in one go, with the same texture positions. Here the glint comes after it, like on shields with a pattern. */
@Mixin(ShieldSpecialRenderer.class)
abstract class ShieldFoilMixin {
	@WrapOperation(method = "submit(Lnet/minecraft/core/component/DataComponentMap;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IIZI)V", at = @At(value = "INVOKE", ordinal = 0,
		target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/UvMapping;I)V"))
	private void texturestyles$apart(SubmitNodeCollector out, Model<Object> model, Object state, PoseStack pose, RenderType type, int light, int overlay, int color, UvMapping sprite, int outline, Operation<Void> original) {
		original.call(out, model, state, pose, Sheets.SHIELD_BASE_NO_PATTERN.renderType(model.renderType()), light, overlay, color, sprite, outline);
		out.order(2).submitModel(model, state, pose, RenderTypes.patternedShieldGlint(), light, overlay, -1, sprite, 0);
	}
}