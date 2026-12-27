package dev.texturestyles.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.texturestyles.Config;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Size and position of items in the own hand, only in first person. */
@Mixin(ItemInHandRenderer.class)
public abstract class HandMixin {
	@Inject(method = "renderItem", at = @At("HEAD"))
	private void texturestyles$size(LivingEntity entity, ItemStack stack, ItemDisplayContext context, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
		if (!context.firstPerson()) return;
		float size = Config.itemSize(stack.getItem());
		// The caller restores the pose right after this method.
		if (size != 1) pose.scale(size, size, size);
	}

	@Inject(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
	private void texturestyles$position(CallbackInfo ci, @Local(argsOnly = true) InteractionHand hand, @Local(argsOnly = true) ItemStack stack, @Local(argsOnly = true) PoseStack pose) {
		if (stack.isEmpty()) return;
		Config.Items i = Config.items();
		float x = hand == InteractionHand.MAIN_HAND ? i.mainX : i.offX, y = hand == InteractionHand.MAIN_HAND ? i.mainY : i.offY;
		if (x != 0 || y != 0) pose.translate(x * 0.007F, y * 0.007F, 0);
	}
}
