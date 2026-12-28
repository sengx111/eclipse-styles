package dev.texturestyles.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.texturestyles.Config;
import dev.texturestyles.Glow;
import dev.texturestyles.Target;
import dev.texturestyles.TextureSwapper;
import net.minecraft.client.model.object.crystal.EndCrystalModel;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EndCrystalRenderer;
import net.minecraft.client.renderer.entity.state.EndCrystalRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EndCrystalRenderer.class)
public abstract class CrystalMixin {
	@Shadow @Final private EndCrystalModel model;

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/boss/enderdragon/EndCrystal;Lnet/minecraft/client/renderer/entity/state/EndCrystalRenderState;F)V", at = @At("TAIL"))
	private void texturestyles$light(EndCrystal crystal, EndCrystalRenderState state, float partialTick, CallbackInfo ci) {
		if (Config.of(Target.ALL.get(0)).glow) state.lightCoords = LightCoordsUtil.FULL_BRIGHT;
	}

	/** Draws the core again on top of itself, at full brightness. */
	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/EndCrystalRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
		at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V", ordinal = 0))
	private void texturestyles$core(EndCrystalRenderState state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera, CallbackInfo ci) {
		if (!Config.of(Target.ALL.get(0)).glow) return;
		out.order(1).submitModel(model, state, pose, RenderTypes.eyes(TextureSwapper.crystalCore()), LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0, null);
	}

	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/EndCrystalRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At("HEAD"))
	private void texturestyles$halo(EndCrystalRenderState state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera, CallbackInfo ci) {
		Target t = Target.ALL.get(0);
		if (!Config.of(t).glow) return;
		pose.pushPose();
		// Middle of the floating cubes, which move up and down.
		pose.translate(0, 2 + EndCrystalRenderer.getY(state.ageInTicks), 0);
		Glow.halo(pose, out, camera.orientation, t, 1.9F, 1);
		pose.popPose();
	}
}