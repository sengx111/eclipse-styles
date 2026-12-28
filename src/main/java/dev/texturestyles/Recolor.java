package dev.texturestyles;

import dev.texturestyles.Style.Effect;
import dev.texturestyles.Style.Img;
import net.minecraft.util.Mth;

/** Pure pixel work: takes original pixels, returns styled ones. */
public final class Recolor {
	private Recolor() {}

	/** Darkest and brightest value of each zone, so that dark textures like obsidian still show the color. */
	public record Range(float[] min, float[] max) {}

	/** An original texture plus the height of one animation frame. */
	public record Original(Img img, int frameH, Range range) {
		public static Original of(Tex tex, Img img, int frameH) {
			return new Original(img, frameH, measure(tex, img, frameH));
		}

		/** Only the first animation frame. */
		public Original firstFrame() {
			if (frameH == img.h()) return this;
			return new Original(new Img(img.w(), frameH, java.util.Arrays.copyOf(img.px(), img.w() * frameH)), frameH, range);
		}
	}

	private static Range measure(Tex tex, Img img, int frameH) {
		float[] min = {1, 1}, max = {0, 0};
		for (int i = 0; i < img.px().length; i++) {
			int c = img.px()[i];
			if (c >>> 24 < 16) continue;
			int z = zone(tex, img, frameH, i);
			if (z < 0) continue;
			float l = lum(c);
			min[z] = Math.min(min[z], l);
			max[z] = Math.max(max[z], l);
		}
		return new Range(min, max);
	}

	public static int zone(Tex tex, Img img, int frameH, int i) {
		return tex.zoneOf(img.px()[i], (i % img.w() + 0.5F) / img.w(), (i / img.w() % frameH + 0.5F) / frameH);
	}

	/** Applies a style together with the player's sliders. */
	public static int[] apply(Tex tex, Original o, Style style, Config.Entry cfg) {
		return apply(tex, o, style, cfg.strength, cfg.brightness, cfg.glow ? cfg.glowStrength : 0, cfg.filter, cfg.eyesOnly);
	}

	public static int[] apply(Tex tex, Original o, Style style, float strength, float brightness, float glow, int filter, boolean eyesOnly) {
		Img img = o.img();
		if (tex.extra() && !style.images().containsKey(tex.file())) return img.px().clone();
		int w = img.w(), frameH = o.frameH();
		int[] out = img.px().clone();
		Img own = style.images().get(tex.file());
		boolean recolor = !style.isDefault() && style.effect() != Effect.IMAGES;
		for (int i = 0; i < out.length; i++) {
			int c = out[i], x = i % w, y = i / w;
			if (own != null) {
				c = own == img ? c : sample(own, w, frameH, x, y);
			} else if (c >>> 24 != 0 && recolor) {
				int z = zone(tex, img, frameH, i);
				if (z >= 0) c = lerp(c, effect(tex, c, z, o, style, x, y), strength);
			}
			out[i] = c;
		}
		if (eyesOnly && filter >= 0) {
			boolean[] eyes = Eyes.find(out, w, frameH);
			filter(out, filter, strength, i -> eyes[i]);
		} else filter(out, filter, strength, tex.zone() == Tex.Zone.CRYSTAL_MODEL ? i -> zone(tex, img, frameH, i) >= 0 : null);
		// Anchors only shine at their brightest spots.
		float[] spots = glow > 0 && tex.anchor() ? Bloom.mask(out) : null;
		if (brightness == 1 && glow <= 0) return out;
		for (int i = 0; i < out.length; i++) {
			int c = out[i];
			float k = brightness;
			// Glowing parts are overexposed: bright pixels turn white, dark ones stay colorful.
			if (spots != null) k *= 1 + 0.3F * glow * spots[i];
			else if (glow > 0 && c >>> 24 != 0) {
				int z = zone(tex, img, frameH, i);
				if (z == Tex.CORE && tex.zone() != Tex.Zone.NONE) k *= 1 + 0.45F * glow;
			}
			out[i] = k == 1 ? c : pack(c >>> 24, (c >> 16 & 255) * k, (c >> 8 & 255) * k, (c & 255) * k);
		}
		return out;
	}

	/**
	 * Gives everything the same color, but keeps light and dark. In colorful pictures gray parts stay gray, so that a blue
	 * crystal in a white frame becomes a red crystal in a white frame. rgb -1 = no filter.
	 */
	public static void filter(int[] px, int rgb, float strength, java.util.function.IntPredicate where) {
		if (rgb < 0 || strength <= 0) return;
		float min = 1, max = 0;
		int solid = 0, colorful = 0;
		for (int i = 0; i < px.length; i++) {
			int c = px[i];
			if (c >>> 24 < 16 || where != null && !where.test(i)) continue;
			float l = lum(c);
			min = Math.min(min, l);
			max = Math.max(max, l);
			solid++;
			if (chroma(c) > 0.2F) colorful++;
		}
		boolean keepGray = colorful > solid * 0.08F;
		for (int i = 0; i < px.length; i++) {
			int c = px[i];
			if (c >>> 24 == 0 || where != null && !where.test(i)) continue;
			float k = keepGray ? Mth.clamp((chroma(c) - 0.03F) / 0.14F, 0, 1) : 1;
			if (k > 0) px[i] = lerp(c, tint(c, min, max, rgb), k * strength);
		}
	}

	private static float chroma(int c) {
		int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
		return (Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b))) / 255F;
	}

	/** Grass is gray in its picture. The game colors it in the world, the menu has to do the same. */
	public static void grass(Tex tex, int[] px, int color) {
		if (!tex.id().getPath().equals("block/grass_block_top")) return;
		for (int i = 0; i < px.length; i++) px[i] = multiply(px[i], color);
	}

	static int multiply(int c, int color) {
		return pack(c >>> 24, (c >> 16 & 255) * (color >> 16 & 255) / 255F, (c >> 8 & 255) * (color >> 8 & 255) / 255F, (c & 255) * (color & 255) / 255F);
	}

	private static int effect(Tex tex, int c, int zone, Original o, Style style, int x, int y) {
		int w = o.img().w(), h = o.frameH(), fy = y % h;
		Range range = o.range();
		float r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255, l = lum(c) * 255;
		int a = c >>> 24;
		return switch (style.effect()) {
			case GRAY -> pack(a, l, l, l);
			case INVERT -> pack(a, 255 - r, 255 - g, 255 - b);
			case VIVID -> pack(a, (l + (r - l) * 1.9F) * 1.15F, (l + (g - l) * 1.9F) * 1.15F, (l + (b - l) * 1.9F) * 1.15F);
			case DARK -> pack(a, r * 0.4F, g * 0.4F, b * 0.4F);
			case PASTEL -> pack(a, 120 + r * 0.53F, 120 + g * 0.53F, 120 + b * 0.53F);
			case CLEAN -> {
				// Few flat tones instead of noise.
				float t = level(c, zone, range), step = Math.round(t * 2) / 2F;
				float k = (Math.max(0.02F, range.min()[zone]) + (range.max()[zone] - range.min()[zone]) * step) / Math.max(0.02F, lum(c));
				yield pack(a, r * k, g * k, b * k);
			}
			case RAINBOW -> tint(c, zone, range, Mth.hsvToRgb(((x + fy) / (float) w) % 1F, 0.85F, 1F));
			case GRADIENT -> {
				// On the crystal every face of the model gets the whole gradient.
				int cell = tex.zone() == Tex.Zone.CRYSTAL_MODEL ? h / 4 : h;
				float t = cell <= 1 ? 0 : (fy % cell) / (float) (cell - 1);
				yield tint(c, zone, range, lerp(0xFF000000 | style.frame(), 0xFF000000 | style.core(), t * 0.9999F) & 0xFFFFFF);
			}
			case COLOR -> {
				int color = zone == Tex.CORE ? style.core() : style.frame();
				yield color < 0 ? c : tint(c, zone, range, color);
			}
			default -> c;
		};
	}

	private static float level(int c, int zone, Range range) {
		return level(c, range.min()[zone], range.max()[zone]);
	}

	private static float level(int c, float min, float max) {
		return max - min < 0.02F ? 0.7F : Mth.clamp((lum(c) - min) / (max - min), 0, 1);
	}

	private static int tint(int c, int zone, Range range, int rgb) {
		return tint(c, range.min()[zone], range.max()[zone], rgb);
	}

	private static int tint(int c, float min, float max, int rgb) {
		float t = level(c, min, max);
		float lo = 0.22F + 0.5F * min;
		float k = lo + (1 - lo) * t;
		float white = Math.max(0, t - 0.75F) * 1.4F; // brightest pixels become highlights
		float r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
		return pack(c >>> 24, (r + (255 - r) * white) * k, (g + (255 - g) * white) * k, (b + (255 - b) * white) * k);
	}

	/** Reads the own image at the place of pixel x/y of a texture that is w wide with frames of height frameH. */
	private static int sample(Img own, int w, int frameH, int x, int y) {
		// Own images may be animation strips with a different number of frames.
		int ownH = Math.max(1, own.w() * frameH / w), frames = own.h() / ownH;
		if (frames < 1 || own.h() % ownH != 0) {
			ownH = own.h();
			frames = 1;
		}
		int off = y / frameH % frames * ownH, fy = y % frameH;
		int x0 = x * own.w() / w, x1 = Math.max(x0 + 1, (x + 1) * own.w() / w);
		int y0 = off + fy * ownH / frameH, y1 = Math.max(y0 + 1, off + (fy + 1) * ownH / frameH);
		if (x1 - x0 == 1 && y1 - y0 == 1) return own.px()[y0 * own.w() + x0];
		long a = 0, r = 0, g = 0, b = 0;
		for (int j = y0; j < y1; j++) {
			for (int i = x0; i < x1; i++) {
				int c = own.px()[j * own.w() + i], ca = c >>> 24;
				a += ca;
				r += (long) (c >> 16 & 255) * ca;
				g += (long) (c >> 8 & 255) * ca;
				b += (long) (c & 255) * ca;
			}
		}
		if (a == 0) return 0;
		return pack((int) (a / ((x1 - x0) * (y1 - y0))), (float) r / a, (float) g / a, (float) b / a);
	}

	/** Enlarges without blurring. */
	public static Img enlarge(Img img, int factor) {
		int w = img.w() * factor, h = img.h() * factor;
		int[] px = new int[w * h];
		for (int i = 0; i < px.length; i++) px[i] = img.px()[i / w / factor * img.w() + i % w / factor];
		return new Img(w, h, px);
	}

	/** Undoes enlarge as far as possible without losing detail. */
	public static Img shrink(Img img, int frameH) {
		while (img.w() % 2 == 0 && frameH % 2 == 0 && img.w() > 8) {
			int w = img.w() / 2, h = img.h() / 2;
			int[] px = new int[w * h];
			for (int i = 0; i < px.length; i++) {
				int at = i / w * 2 * img.w() + i % w * 2, c = img.px()[at];
				if (img.px()[at + 1] != c || img.px()[at + img.w()] != c || img.px()[at + img.w() + 1] != c) return img;
				px[i] = c;
			}
			img = new Img(w, h, px);
			frameH /= 2;
		}
		return img;
	}

	/** Average color of the core, or of everything if there is no core. Made bright enough for a halo. */
	public static int glowColor(Tex tex, Original o, int[] styled) {
		double r = 0, g = 0, b = 0, sum = 0;
		for (int i = 0; i < styled.length; i++) {
			int c = styled[i];
			if (c >>> 24 < 16 || zone(tex, o.img(), o.frameH(), i) != Tex.CORE) continue;
			int cr = c >> 16 & 255, cg = c >> 8 & 255, cb = c & 255;
			// Colorful pixels count more, otherwise most halos would be white.
			double k = 1 + Math.pow(Math.max(cr, Math.max(cg, cb)) - Math.min(cr, Math.min(cg, cb)), 2);
			r += cr * k;
			g += cg * k;
			b += cb * k;
			sum += k;
		}
		if (sum == 0) return 0xFFFFFF;
		r /= sum;
		g /= sum;
		b /= sum;
		// A bit more colorful than the texture itself, because light on a bright sky quickly looks white.
		double l = r * 0.299 + g * 0.587 + b * 0.114;
		r = Math.max(0, l + (r - l) * 1.35);
		g = Math.max(0, l + (g - l) * 1.35);
		b = Math.max(0, l + (b - l) * 1.35);
		double up = 255 / Math.max(1, Math.max(r, Math.max(g, b)));
		return pack(0, (float) (r * up), (float) (g * up), (float) (b * up));
	}

	private static float lum(int c) {
		return ((c >> 16 & 255) * 0.299F + (c >> 8 & 255) * 0.587F + (c & 255) * 0.114F) / 255F;
	}

	private static int lerp(int from, int to, float t) {
		if (t >= 1) return to;
		return pack(from >>> 24, Mth.lerp(t, from >> 16 & 255, to >> 16 & 255), Mth.lerp(t, from >> 8 & 255, to >> 8 & 255), Mth.lerp(t, from & 255, to & 255));
	}

	public static int pack(int a, float r, float g, float b) {
		return a << 24 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
	}

	private static int clamp(float v) {
		return Mth.clamp(Math.round(v), 0, 255);
	}
}