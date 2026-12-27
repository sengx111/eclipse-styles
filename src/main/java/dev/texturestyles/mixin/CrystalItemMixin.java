package dev.texturestyles.mixin;

import dev.texturestyles.Sounds;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.EndCrystalItem;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EndCrystalItem.class)
public abstract class CrystalItemMixin {
	@Inject(method = "useOn", at = @At("RETURN"))
	private void texturestyles$placed(UseOnContext context, CallbackInfoReturnable<InteractionResult> ci) {
		if (context.getLevel().isClientSide() && ci.getReturnValue() == InteractionResult.SUCCESS) {
			Sounds.action(Sounds.Spot.CRYSTAL_PLACE, context.getClickedPos().above());
		}
	}
}