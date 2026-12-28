package dev.texturestyles.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.texturestyles.EclipseTag;
import net.minecraft.client.Options;
import net.minecraft.server.level.ClientInformation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Options.class)
public abstract class ClientInfoMixin {
	@ModifyReturnValue(method = "buildPlayerInformation", at = @At("RETURN"))
	private ClientInformation texturestyles$mark(ClientInformation info) {
		return EclipseTag.mark(info);
	}
}
