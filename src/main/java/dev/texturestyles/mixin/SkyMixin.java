package dev.texturestyles.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.commands.RenderPass;
import dev.texturestyles.Config;
import dev.texturestyles.Sky;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.world.level.MoonPhase;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
public abstract class SkyMixin {
	@Inject(method = "renderSkyDisc", at = @At("HEAD"), cancellable = true)
	private void texturestyles$sky(RenderPass pass, Vector3fc color, CallbackInfo ci) {
		if (Sky.render(pass)) ci.cancel();
	}

	@ModifyVariable(method = "renderSkyDisc", at = @At("HEAD"), argsOnly = true)
	private Vector3fc texturestyles$color(Vector3fc c) {
		if (!Sky.tinted()) return c;
		Vector4f v = Sky.tint(c.x(), c.y(), c.z(), 1);
		return new Vector3f(v.x, v.y, v.z);
	}

	@Inject(method = "renderEndSky", at = @At("HEAD"), cancellable = true)
	private void texturestyles$end(RenderPass pass, CallbackInfo ci) {
		if (Sky.render(pass)) ci.cancel();
	}

	@Inject(method = "renderSunriseAndSunset", at = @At("HEAD"), cancellable = true)
	private void texturestyles$sunset(CallbackInfo ci) {
		if (Sky.active()) ci.cancel();
	}

	@Inject(method = "renderDarkDisc", at = @At("HEAD"), cancellable = true)
	private void texturestyles$dark(CallbackInfo ci) {
		if (Sky.active()) ci.cancel();
	}

	@Inject(method = "renderSunMoonAndStars", at = @At("HEAD"), cancellable = true)
	private void texturestyles$sun(RenderPass pass, PoseStack pose, float sun, float moon, float stars, MoonPhase phase, float rain, float brightness, CallbackInfo ci) {
		if (Sky.active() && !Config.skySun()) ci.cancel();
	}

	/** The pictures have their own stars. */
	@Inject(method = "renderStars", at = @At("HEAD"), cancellable = true)
	private void texturestyles$stars(CallbackInfo ci) {
		if (Sky.active()) ci.cancel();
	}
}