package dev.texturestyles.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.texturestyles.Config;
import dev.texturestyles.Previews;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Items on the ground: size, shadow and where they look. */
@Mixin(ItemEntityRenderer.class)
public abstract class DroppedItemMixin extends EntityRenderer<ItemEntity, ItemEntityRenderState> {
	@Unique private static final String TEXTURESTYLES$SUBMIT = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V";

	private DroppedItemMixin(EntityRendererProvider.Context context) {
		super(context);
	}

	/** The game calculates the shadow right after this. */
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V", at = @At("HEAD"))
	private void texturestyles$shadow(CallbackInfo ci, @Local(argsOnly = true) ItemEntity entity, @Local(argsOnly = true) ItemEntityRenderState state) {
		((Previews.Sized) state).texturestyles$size(Config.dropSize(entity.getItem().getItem()));
		shadowRadius = Previews.shadowRadius();
	}

	@Inject(method = TEXTURESTYLES$SUBMIT, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
	private void texturestyles$size(CallbackInfo ci, @Local(argsOnly = true) ItemEntityRenderState state, @Local(argsOnly = true) PoseStack pose) {
		float size = ((Previews.Sized) state).texturestyles$size();
		if (size != 1) pose.scale(size, size, size);
	}

	@WrapOperation(method = TEXTURESTYLES$SUBMIT, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;rotate(Lcom/mojang/math/Axis;F)V"))
	private void texturestyles$facing(PoseStack pose, Axis axis, float spin, Operation<Void> normal, @Local(argsOnly = true) ItemEntityRenderState state, @Local(argsOnly = true) CameraRenderState camera, @Local AABB box) {
		if (!Config.items().facing) {
			normal.call(pose, axis, spin);
			return;
		}
		// Turn around the middle of the item, so that it stays where it is.
		double middle = (box.minY + box.maxY) / 2;
		pose.translate(0, middle, 0);
		pose.rotate(Previews.toEyes(state, camera, (float) (box.getYsize() / 2)));
		pose.translate(0, -middle, 0);
	}
}
