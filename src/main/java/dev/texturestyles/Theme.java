package dev.texturestyles;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** Colors of the menu. It is designed in purple, all other themes are derived from that. */
public enum Theme {
	PURPLE(255, 1, 1), BLUE(217, 1.35F, 1), CYAN(187, 1.3F, 1), GREEN(145, 1.2F, 0.95F), LIME(88, 1.3F, 1), YELLOW(49, 1.5F, 1),
	ORANGE(26, 1.5F, 1), RED(356, 1.4F, 1), PINK(325, 1.1F, 1), WHITE(0, 0, 1), BLACK(0, 0, 0.55F), RAINBOW(0, 1.2F, 1), CUSTOM(0, 1.35F, 1);

	private static final int DARK_TEXT = 0xFF14151D;
	private static float hue, sat, val;
	private static boolean original = true, brightAccent, picture;

	private final float baseHue, baseSat, baseVal;

	Theme(float hue, float sat, float val) {
		baseHue = hue;
		baseSat = sat;
		baseVal = val;
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public Component title() {
		return Component.translatable("texturestyles." + (this == RAINBOW ? "style.rainbow" : this == CUSTOM ? "theme.custom" : "color." + id()));
	}

	public static Theme current() {
		for (Theme t : values()) if (t.id().equals(Config.theme())) return t;
		return PURPLE;
	}

	/** Called once per frame, because the rainbow keeps changing. */
	static void update() {
		Backgrounds.update();
		picture = Backgrounds.active();
		UiScreen.GREY = picture ? 0xFFD3D7E2 : 0xFFA9AEBD;
		UiScreen.DIM = picture ? 0xFFB6BBCA : 0xFF747A8C;
		use(current());
		UiScreen.ACCENT = tint(0xFFA98BFF);
	}

	private static void use(Theme t) {
		original = t == PURPLE;
		hue = (t == RAINBOW ? Util.getMillis() % 12000 / 12000F * 360 : t == CUSTOM ? Config.hue() : t.baseHue) / 360 % 1;
		sat = t.baseSat;
		val = t.baseVal;
		int c = tint(0xFF8B6CEB);
		brightAccent = (c >> 16 & 255) * 0.299F + (c >> 8 & 255) * 0.587F + (c & 255) * 0.114F > 158;
	}

	/** The main color of a theme, for its button in the settings. */
	int sample() {
		Theme now = current();
		use(this);
		int c = tint(0xFF9A7BF5);
		use(now);
		return c;
	}

	/** Text and symbols on top of the main color. */
	static int onAccent() {
		return brightAccent ? DARK_TEXT : UiScreen.WHITE;
	}

	/** Background of the boxes that textures are shown in. They have their own transparency. */
	static int card(int argb) {
		int c = tint(argb), a = c >>> 24;
		float t = Config.boxTransparency(), n = Config.BOXES;
		// The normal look is in the middle, from there it goes to solid and to invisible.
		a = Math.round(t <= n ? Mth.lerp(t / n, 255, a) : a * (100 - t) / (100 - n));
		return a << 24 | c & 0xFFFFFF;
	}

	/** Turns a color of the purple design into the matching one of the current theme. */
	static int tint(int argb) {
		if (picture) {
			// Boxes let less of the picture through than of the plain window.
			int a = argb >>> 24, light = Math.max(argb >> 16 & 255, Math.max(argb >> 8 & 255, argb & 255));
			if (a >= 0x40 && a < 0xC8 && light < 0x70) argb = argb & 0xFFFFFF | Math.min(0xD4, a + 0x50) << 24;
		}
		if (original) return argb;
		float r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
		float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
		float s = max == 0 ? 0 : (max - min) / max, v = max / 255;
		// Dark surfaces are nearly gray in the design. Other themes show more of their color there.
		if (v < 0.45F) s *= 1.25F;
		int rgb = Mth.hsvToRgb(Math.min(hue, 0.9999F), Mth.clamp(s * sat, 0, 0.9F), Mth.clamp(v * val, 0, 1));
		return argb & 0xFF000000 | rgb & 0xFFFFFF;
	}
}