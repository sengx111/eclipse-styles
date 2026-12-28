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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The sky fades into the fog color at the horizon, so both must be colored alike. */
@Mixin(FogRenderer.class)
public abstract class FogMixin {
	@Inject(method = "computeFogColor", at = @At("RETURN"))
	private void texturestyles$fog(Camera camera, float delta, ClientLevel level, int distance, float dark, Vector4f c, CallbackInfo ci) {
		if (!Sky.tinted() || camera.getFluidInCamera() != FogType.NONE || level.dimensionType().skybox() != DimensionType.Skybox.OVERWORLD) return;
		c.set(Sky.tint(c.x, c.y, c.z, c.w));
	}
}