package dev.texturestyles;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;

/** The color in which players and mobs flash when they are hit. Normally red with 30 percent. */
public final class HitColor {
	public static final int DEFAULT = 0xFF0000;
	public static final float DEFAULT_STRENGTH = 30;

	private HitColor() {}

	/** Added to the game's overlay texture by mixin. */
	public interface Holder {
		DynamicTexture texturestyles$texture();
	}

	static void set(int rgb, float strength) {
		Config.hitColor(rgb);
		Config.hitStrength(strength);
		paint(((Holder) Minecraft.getInstance().gameRenderer.overlayTexture()).texturestyles$texture());
	}

	/** The upper half of the texture is the hit color. Its alpha says how much of the skin stays visible. */
	public static void paint(DynamicTexture texture) {
		NativeImage img = texture.getPixels();
		if (img == null) return;
		int c = Math.round(255 * (1 - Config.hitStrength() / 100)) << 24 | Config.hitColor();
		for (int i = 0; i < 128; i++) img.setPixel(i % 16, i / 16, c);
		texture.upload();
	}

	/** For armor trims, which can only be multiplied with a color. */
	public static int trim() {
		return Shapes.mix(0xFFFFFFFF, 0xFF000000 | Config.hitColor(), Math.min(1, Config.hitStrength() / 100 * 1.85F));
	}
}