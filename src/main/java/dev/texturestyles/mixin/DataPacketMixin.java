package dev.texturestyles.mixin;

import dev.texturestyles.EclipseSignal;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Packets are read by the network thread, which does not wait for the game. */
@Mixin(ClientboundSetEntityDataPacket.class)
public abstract class DataPacketMixin implements EclipseSignal.Stamped {
	@Unique private long texturestyles$arrived;

	@Inject(method = "<init>(Lnet/minecraft/network/RegistryFriendlyByteBuf;)V", at = @At("RETURN"))
	private void texturestyles$stamp(RegistryFriendlyByteBuf buf, CallbackInfo ci) {
		texturestyles$arrived = EclipseSignal.now();
	}

	@Override
	public long texturestyles$arrived() {
		return texturestyles$arrived == 0 ? EclipseSignal.now() : texturestyles$arrived;
	}
}
