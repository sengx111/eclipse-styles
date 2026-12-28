package dev.texturestyles.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.texturestyles.Previews;
import dev.texturestyles.ShieldPose;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.renderer.item.SpecialModelWrapper;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Holds the shield the way the pack of the chosen style wants it. */
@Mixin(SpecialModelWrapper.class)
public abstract class ShieldPoseMixin {
	@WrapOperation(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ModelRenderProperties;applyToLayer(Lnet/minecraft/client/renderer/item/ItemStackRenderState$LayerRenderState;Lnet/minecraft/world/item/ItemDisplayContext;)V"))
	private void texturestyles$pose(ModelRenderProperties properties, ItemStackRenderState.LayerRenderState layer, ItemDisplayContext context, Operation<Void> normal,
		@Local(argsOnly = true) ItemStackRenderState state, @Local(argsOnly = true) ItemStack stack, @Local(argsOnly = true) ItemOwner owner) {
		normal.call(properties, layer, context);
		if (!stack.is(Items.SHIELD)) return;
		LivingEntity holder = owner == null ? null : owner.asLivingEntity();
		boolean up = Previews.using || holder != null && holder.isUsingItem() && holder.getUseItem() == stack;
		ItemTransform own = ShieldPose.get(context, up);
		if (own == null) return;
		layer.setItemTransform(own);
		state.appendModelIdentityElement(own);
	}
}
