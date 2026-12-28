package dev.texturestyles.mixin;

import dev.texturestyles.CosmeticLayer;
import dev.texturestyles.Cosmetics;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin extends LivingEntityRenderer<Avatar, AvatarRenderState, PlayerModel> {
	private AvatarRendererMixin(EntityRendererProvider.Context context, PlayerModel model, float shadow) {
		super(context, model, shadow);
	}

	@Inject(method = "<init>", at = @At("TAIL"))
	private void texturestyles$layer(EntityRendererProvider.Context context, boolean slim, CallbackInfo ci) {
		addLayer(new CosmeticLayer(this));
	}

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
	private void texturestyles$dress(Avatar avatar, AvatarRenderState state, float delta, CallbackInfo ci) {
		Cosmetics.dress(state, Cosmetics.of(avatar));
		if (state.nameTag != null && avatar instanceof net.minecraft.world.entity.player.Player && dev.texturestyles.EclipseTag.has(avatar.getUUID())) state.nameTag = dev.texturestyles.EclipseTag.decorate(state.nameTag);
	}
}
