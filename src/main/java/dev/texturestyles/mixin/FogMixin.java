package dev.texturestyles.mixin;

import dev.texturestyles.Sky;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FogType;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The sky fades into the fog color at the horizon, so both must be colored alike. */
@Mixin(FogRenderer.class)
public abstract class FogMixin {
	@Inject(method = "computeFogColor", at = @At("RETURN"), cancellable = true)
	private void texturestyles$fog(Camera camera, float delta, ClientLevel level, int distance, float dark, CallbackInfoReturnable<Vector4f> cir) {
		if (!Sky.tinted() || camera.getFluidInCamera() != FogType.NONE || level.dimensionType().skybox() != DimensionType.Skybox.OVERWORLD) return;
		Vector4f c = cir.getReturnValue();
		cir.setReturnValue(Sky.tint(c.x, c.y, c.z, c.w));
	}
}