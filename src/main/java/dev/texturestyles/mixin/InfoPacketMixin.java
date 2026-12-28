package dev.texturestyles.mixin;

import dev.texturestyles.EclipseSignal;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Knows when it was read by the network thread, or made by the server inside this game. */
@Mixin(ClientboundPlayerInfoUpdatePacket.class)
public abstract class InfoPacketMixin implements EclipseSignal.Stamped {
	@Unique private long texturestyles$arrived;

	@Inject(method = "<init>*", at = @At("RETURN"))
	private void texturestyles$stamp(CallbackInfo ci) {
		texturestyles$arrived = EclipseSignal.now();
	}

	@Override
	public long texturestyles$arrived() {
		return texturestyles$arrived;
	}
}
