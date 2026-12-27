package dev.texturestyles.mixin;

import dev.texturestyles.Sounds;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
public abstract class BlockItemMixin {
	@Shadow
	public abstract Block getBlock();

	/** Right before the game plays its own sound. */
	@Inject(method = "place", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getSoundType()Lnet/minecraft/world/level/block/SoundType;"))
	private void texturestyles$placed(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> ci) {
		if (context.getLevel().isClientSide() && getBlock() == Blocks.RESPAWN_ANCHOR) {
			Sounds.action(Sounds.Spot.ANCHOR_PLACE, context.getClickedPos());
		}
	}
}