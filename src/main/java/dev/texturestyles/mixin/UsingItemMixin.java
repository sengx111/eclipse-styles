package dev.texturestyles.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.texturestyles.Previews;
import net.minecraft.client.renderer.item.properties.conditional.IsUsingItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The shield in the menu is held up although the real player does nothing. */
@Mixin(IsUsingItem.class)
public abstract class UsingItemMixin {
	@ModifyReturnValue(method = "get", at = @At("RETURN"))
	private boolean texturestyles$preview(boolean using) {
		return using || Previews.using;
	}
}
