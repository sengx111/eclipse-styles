package dev.texturestyles.mixin;

import dev.texturestyles.GrassColors;
import net.minecraft.world.level.GrassColor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(GrassColor.class)
public abstract class GrassColorMixin {
	@ModifyVariable(method = "init", at = @At("HEAD"), argsOnly = true)
	private static int[] texturestyles$colors(int[] pixels) {
		return GrassColors.loaded(pixels);
	}
}