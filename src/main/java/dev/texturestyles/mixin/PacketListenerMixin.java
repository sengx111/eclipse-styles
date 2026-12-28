package dev.texturestyles.mixin;

import dev.texturestyles.EclipseSignal;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class PacketListenerMixin {
	@Inject(method = "handleSetEntityData", at = @At("TAIL"))
	private void texturestyles$data(ClientboundSetEntityDataPacket packet, CallbackInfo ci) {
		var level = Minecraft.getInstance().level;
		if (level != null && level.getEntity(packet.id()) instanceof Player p) EclipseSignal.data(p, ((EclipseSignal.Stamped) (Object) packet).texturestyles$arrived());
	}

	@Inject(method = "handlePlayerInfoUpdate", at = @At("TAIL"))
	private void texturestyles$hat(net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket packet, CallbackInfo ci) {
		if (packet.actions().size() != 1 || !packet.actions().contains(net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action.UPDATE_HAT)) return;
		for (var e : packet.entries()) EclipseSignal.hat(e.profileId(), ((EclipseSignal.Stamped) (Object) packet).texturestyles$arrived());
	}
}