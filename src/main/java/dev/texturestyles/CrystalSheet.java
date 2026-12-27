package dev.texturestyles;

import dev.texturestyles.Style.Img;
import java.io.IOException;
import java.io.InputStream;

/**
 * Crystal items that are an unfolded box: six sides of the glass in the upper half, six sides of the core in the lower half.
 * Without a model made for it, the game would show the unfolded picture.
 */
final class CrystalSheet {
	private CrystalSheet() {}

	static boolean is(Img img) {
		if (img == null || img.w() < 16 || img.w() != img.h()) return false;
		// Beside top and bottom of both boxes the corners are empty, the sides of the glass reach both edges.
		// The core may have holes or be missing, but a normal picture is never like this: it has the same left and right edge below its middle.
		return filled(img, 0, 8, 4, 12) < 0.05F && filled(img, 12, 8, 16, 12) < 0.05F && filled(img, 0, 0, 4, 4) < 0.05F && filled(img, 12, 0, 16, 4) < 0.05F
			&& filled(img, 0, 4, 4, 8) > 0.03F && filled(img, 12, 4, 16, 8) > 0.03F && filled(img, 4, 0, 8, 4) > 0.03F && filled(img, 8, 0, 12, 4) > 0.03F;
	}

	/** Part of the area that is not transparent, in sixteenths of the picture. */
	private static float filled(Img img, int x0, int y0, int x1, int y1) {
		int n = 0, all = 0, w = img.w();
		for (int y = y0 * w / 16; y < y1 * w / 16; y++) {
			for (int x = x0 * w / 16; x < x1 * w / 16; x++) {
				all++;
				if (img.px()[y * w + x] >>> 24 > 20) n++;
			}
		}
		return n / (float) all;
	}

	static byte[] model() throws IOException {
		try (InputStream in = CrystalSheet.class.getResourceAsStream("/assets/texturestyles/crystal_sheet.json")) {
			return in.readAllBytes();
		}
	}
}
