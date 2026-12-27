package dev.texturestyles;

/** Finds the eyes in pictures of totems. */
final class Eyes {
	/** The normal totem: # body, e eye. */
	private static final String[] TOTEM = {
		"................", ".....######.....", "....########....", "....########....", "....########....", "....#ee##ee#....", "....#ee##ee#....", "....########....",
		".##############.", ".##############.", "..############..", "....########....", "....########....", ".....######.....", ".....######.....", "......####......"};
	private static final int LEFT = 1, TOP = 1, WIDTH = 14, HEIGHT = 15;

	private Eyes() {}

	/** px may have several frames of height frameH below each other. */
	static boolean[] find(int[] px, int w, int frameH) {
		boolean[] out = new boolean[px.length];
		for (int from = 0; from + w * frameH <= px.length; from += w * frameH) frame(px, from, w, frameH, out);
		return out;
	}

	private static void frame(int[] px, int from, int w, int h, boolean[] out) {
		int x0 = w, y0 = h, x1 = -1, y1 = -1, solid = 0;
		for (int i = 0; i < w * h; i++) {
			if (px[from + i] >>> 24 < 32) continue;
			solid++;
			x0 = Math.min(x0, i % w);
			x1 = Math.max(x1, i % w);
			y0 = Math.min(y0, i / w);
			y1 = Math.max(y1, i / w);
		}
		if (solid == 0) return;
		// Either in the usual place or the same totem in another size.
		float[] usual = {0, 0, w / 16F, h / 16F};
		float kx = (x1 + 1 - x0) / (float) WIDTH, ky = (y1 + 1 - y0) / (float) HEIGHT;
		float[] fitted = {x0 - LEFT * kx, y0 - TOP * ky, kx, ky};
		float a = match(px, from, w, h, usual), b = match(px, from, w, h, fitted);
		float[] use = a >= 0.8F && a >= b - 0.05F ? usual : b >= 0.86F && kx < ky * 1.35F && ky < kx * 1.35F ? fitted : null;
		if (use != null) {
			for (int i = 0; i < w * h; i++) if (px[from + i] >>> 24 != 0 && cell(i, w, use) == 'e') out[from + i] = true;
			return;
		}
		// Another shape: a few bright green pixels are the eyes.
		int green = 0;
		for (int i = 0; i < w * h; i++) if (green(px[from + i])) green++;
		if (green == 0 || green > solid * 0.12F) return;
		for (int i = 0; i < w * h; i++) out[from + i] = green(px[from + i]);
	}

	private static boolean green(int c) {
		int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
		return c >>> 24 >= 32 && g > 90 && g > r * 1.4F && g > b * 1.15F;
	}

	private static char cell(int i, int w, float[] m) {
		int x = (int) Math.floor((i % w + 0.5F - m[0]) / m[2]), y = (int) Math.floor((i / w + 0.5F - m[1]) / m[3]);
		return x < 0 || y < 0 || x > 15 || y > 15 ? '.' : TOTEM[y].charAt(x);
	}

	/** How much the outline agrees with the normal totem: common area divided by total area. */
	private static float match(int[] px, int from, int w, int h, float[] m) {
		int both = 0, any = 0;
		for (int i = 0; i < w * h; i++) {
			boolean p = px[from + i] >>> 24 >= 32, t = cell(i, w, m) != '.';
			if (p && t) both++;
			if (p || t) any++;
		}
		return any == 0 ? 0 : both / (float) any;
	}
}
