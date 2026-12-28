import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.*;

/** Pixel art wings for every design. Left half of the picture: right wing, right half: left wing. Both start at their left edge, where the back is. */
class Wings {
	static final int N = 36;

	enum Style { BUTTERFLY, DRAGON, FEATHER, SLENDER, ANGEL, CRYSTAL, MOON }

	private static final Map<String, Style> STYLES = new HashMap<>();
	/** One light and one dark wing. */
	private static final Set<String> SPLIT = Set.of("yinyang", "twin", "halfmoon", "sunmoon");

	static {
		put(Style.BUTTERFLY, "sakura rabbit butterfly moth koi jelly rose lotus shroom clover moonflower candy love nebula aurora toxic dream galaxy spider lantern");
		put(Style.DRAGON, "blood_moon eclipse dragon vampire demon witch serpent lava void pumpkin skull ember castle storm wolf shrine king");
		put(Style.FEATHER, "gold phoenix raven owl pharaoh harvest desert stag cat fox time seer sunmoon guard bamboo island ghost");
		put(Style.SLENDER, "yinyang twin halfmoon shatter comet blade north rain meteor whale tide trails newmoon anchor");
		put(Style.ANGEL, "moonlight angel swan above peaks blue_moon beacon earthrise triple rings turtle landing");
		put(Style.CRYSTAL, "frost winter crystal diamond emerald ruby amethyst pixel neon retro sigil nova");
		put(Style.MOON, "phases orbit astronaut ufo satellite stars key city");
	}

	private static void put(Style s, String ids) {
		for (String id : ids.split(" ")) if (STYLES.put(id, s) != null) throw new IllegalStateException("twice: " + id);
	}

	static BufferedImage paint(PaintCosmetics.Look l) {
		Style s = STYLES.remove(l.id());
		if (s == null) throw new IllegalStateException("no wings for " + l.id());
		// From the outline to the brightest spots.
		int[] c = {mix(l.dark(), 0, 0.35), mix(l.light(), l.glow(), 0.12), mix(l.light(), l.glow(), 0.5), l.glow(), mix(l.glow(), l.line(), 0.5), l.line()};
		// White moons get white wings.
		if (s == Style.ANGEL) c = new int[]{mix(l.light(), l.glow(), 0.35), mix(l.glow(), l.light(), 0.25), mix(l.glow(), 0xFFFFFF, 0.25), mix(l.glow(), 0xFFFFFF, 0.6), mix(l.line(), 0xFFFFFF, 0.6), 0xFFFFFF};
		BufferedImage out = new BufferedImage(2 * N, N, BufferedImage.TYPE_INT_ARGB);
		int[] dark = {0x050509, 0x15161D, 0x23252F, 0x343743, 0x484C5B, 0x6A7084};
		int[] light = {0x6A7084, 0x9AA0B4, 0xBCC2D2, 0xD8DCE8, 0xF0F2F8, 0xFFFFFF};
		if (l.id().equals("sunmoon")) {
			light = new int[]{0x7C3A08, 0xC8741C, 0xF0A034, 0xFFC854, 0xFFE490, 0xFFF8D8};
			dark = new int[]{0x0C1030, 0x202C68, 0x34489C, 0x5470D0, 0x8CA8F4, 0xDCE6FF};
		}
		int seed = l.id().hashCode();
		boolean split = SPLIT.contains(l.id());
		out.getRaster().setRect(0, 0, one(s, split ? light : c, seed).getRaster());
		out.getRaster().setRect(N, 0, one(s, split ? dark : c, seed).getRaster());
		return out;
	}

	private static BufferedImage one(Style s, int[] c, int seed) {
		BufferedImage b = new BufferedImage(N, N, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = b.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		Random r = new Random(seed);
		switch (s) {
			case FEATHER -> {
				feathers(g, c, new double[]{0, 21, 7, 9, 21, 9}, 9, -14, 100, 21, 13, 4.8);
				outline(b, c[1], 0.45);
				moon(b, 13, 11, c[1], c[1]);
			}
			case SLENDER -> {
				feathers(g, c, new double[]{0, 27, 8, 16, 25, 7}, 10, -34, 76, 19, 11, 4.2);
				outline(b, c[1], 0.5);
			}
			case ANGEL -> {
				feathers(g, c, new double[]{0, 20, 7, 3, 24, 7}, 8, 48, 108, 26, 14, 5.4);
				outline(b, c[0], 0.75);
				moon(b, 11, 7, c[0], c[0]);
			}
			case DRAGON -> {
				dragon(b, g, c);
				moon(b, 19, 11, c[1], c[5]);
			}
			case BUTTERFLY -> butterfly(b, g, c, r);
			case CRYSTAL -> {
				double[][] shards = {{74, 14, 3}, {-62, 17, 3.2}, {48, 21, 3.8}, {-36, 27, 4.2}, {20, 27, 4.2}, {-8, 32, 4.8}};
				for (double[] p : shards) shard(g, c, 1, 20, Math.toRadians(p[0]), p[1], p[2]);
				outline(b, c[0], 0.7);
				sparkle(b, c[5], r, 4);
			}
			case MOON -> {
				feathers(g, c, new double[]{0, 22, 9, 14, 20, 17}, 7, 10, 100, 13, 8, 4);
				Area m = new Area(new Ellipse2D.Double(5, 0, 28, 28));
				m.subtract(new Area(new Ellipse2D.Double(3.5, 3.5, 20.5, 20.5)));
				fill(g, m, c[4]);
				Area shade = new Area(m);
				shade.subtract(new Area(new Ellipse2D.Double(3.5, -2, 28, 28)));
				fill(g, shade, c[3]);
				for (double[] p : new double[][]{{27, 9, 3}, {29, 16, 2}, {22, 24, 3}, {25, 4, 2}}) fill(g, new Ellipse2D.Double(p[0], p[1], p[2], p[2]), c[2]);
				// A star in the opening.
				fill(g, new Rectangle2D.Double(13, 8, 1, 5), c[5]);
				fill(g, new Rectangle2D.Double(11, 10, 5, 1), c[5]);
				outline(b, c[0], 0.8);
			}
		}
		g.dispose();
		return b;
	}

	private static void fill(Graphics2D g, Shape s, int rgb) {
		g.setColor(new Color(rgb));
		g.fill(s);
	}

	/** Point on a curve through start, control and end. */
	private static double[] on(double[] arm, double t) {
		double a = (1 - t) * (1 - t), b = 2 * t * (1 - t), c = t * t;
		return new double[]{arm[0] * a + arm[2] * b + arm[4] * c, arm[1] * a + arm[3] * b + arm[5] * c};
	}

	/** Three rows of feathers along an arm. Angles in degrees at the hand and at the back: 0 = outwards, 90 = down. */
	private static void feathers(Graphics2D g, int[] c, double[] arm, int n, double outer, double inner, double longest, double shortest, double width) {
		for (int row = 0; row < 3; row++) {
			double k = new double[]{1, 0.66, 0.38}[row];
			int count = n + row;
			for (int i = 0; i < count; i++) {
				double t = i / (count - 1.0), a = Math.toRadians(inner + (outer - inner) * Math.pow(t, 1.25)), len = (shortest + (longest - shortest) * Math.sqrt(t)) * k;
				double[] p = on(arm, 0.08 + 0.92 * t);
				feather(g, p[0], p[1], a, len, width * (row == 0 ? 1 : 0.85), c[row + 1 + (i + row) % 2], c[row + 2], c[Math.min(5, row + 3)]);
			}
		}
		g.setColor(new Color(c[5]));
		g.setStroke(new BasicStroke(1.7F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.draw(new QuadCurve2D.Double(arm[0], arm[1], arm[2], arm[3], arm[4], arm[5]));
	}

	private static void feather(Graphics2D g, double x, double y, double a, double len, double w, int shade, int body, int tip) {
		AffineTransform t = AffineTransform.getTranslateInstance(x, y);
		t.rotate(a);
		Path2D p = new Path2D.Double();
		p.moveTo(0, -w * 0.3);
		p.lineTo(len * 0.7, -w / 2);
		p.lineTo(len, 0);
		p.lineTo(len * 0.75, w / 2);
		p.lineTo(0, w * 0.4);
		p.closePath();
		Area all = new Area(p), low = new Area(p), end = new Area(p);
		low.intersect(new Area(new Rectangle2D.Double(0, w * 0.12, len, w)));
		end.intersect(new Area(new Rectangle2D.Double(len * 0.78, -w, len, w * 1.1)));
		fill(g, all.createTransformedArea(t), body);
		fill(g, low.createTransformedArea(t), shade);
		fill(g, end.createTransformedArea(t), tip);
	}

	private static void shard(Graphics2D g, int[] c, double x, double y, double a, double len, double w) {
		AffineTransform t = AffineTransform.getTranslateInstance(x, y);
		t.rotate(a);
		double[][][] parts = {{{0, 0}, {len * 0.55, -w}, {len, 0}}, {{0, 0}, {len * 0.55, w}, {len, 0}}, {{len * 0.2, 0}, {len * 0.55, -w * 0.45}, {len * 0.85, 0}}, {{len * 0.72, -w * 0.62}, {len, 0}, {len * 0.72, 0}}};
		int[] tones = {c[3], c[2], c[4], c[5]};
		for (int i = 0; i < parts.length; i++) {
			Path2D p = new Path2D.Double();
			p.moveTo(parts[i][0][0], parts[i][0][1]);
			for (int k = 1; k < 3; k++) p.lineTo(parts[i][k][0], parts[i][k][1]);
			p.closePath();
			fill(g, t.createTransformedShape(p), tones[i]);
		}
	}

	private static void dragon(BufferedImage b, Graphics2D g, int[] c) {
		double wx = 11, wy = 6;
		double[][] tips = {{35, 2}, {35.5, 14}, {30, 25}, {20, 32}, {8, 32}, {1, 25}};
		Path2D skin = new Path2D.Double();
		skin.moveTo(0, 18);
		skin.lineTo(wx, wy);
		skin.lineTo(tips[0][0], tips[0][1]);
		for (int i = 1; i < tips.length; i++) {
			double mx = (tips[i][0] + tips[i - 1][0]) / 2, my = (tips[i][1] + tips[i - 1][1]) / 2;
			skin.quadTo(mx + (wx - mx) * 0.42, my + (wy - my) * 0.42, tips[i][0], tips[i][1]);
		}
		skin.closePath();
		fill(g, skin, c[2]);
		// Stripes that get brighter towards the edge, with a jagged border between them.
		for (int y = 0; y < N; y++) for (int x = 0; x < N; x++) {
			if (b.getRGB(x, y) >>> 24 == 0) continue;
			double a = Math.atan2(y - wy, x - wx), d = Math.hypot(x - wx, y - wy) + 2.2 * Math.abs(Math.sin(a * 9));
			b.setRGB(x, y, 0xFF000000 | c[d < 9 ? 1 : d < 16 ? 2 : d < 23 ? 3 : 4]);
		}
		int bone = mix(c[0], c[1], 0.45), shine = mix(bone, c[4], 0.4);
		for (int i = 0; i < tips.length - 1; i++) line(g, bone, i == 0 ? 2.2F : 1.2F, wx, wy, tips[i][0], tips[i][1]);
		line(g, bone, 3, 0, 19, wx, wy);
		line(g, shine, 1, 1, 17, wx, wy - 1);
		line(g, shine, 1, wx, wy - 1, tips[0][0] - 4, tips[0][1]);
		// Claw.
		line(g, bone, 1.6F, wx, wy, wx - 2, 1);
		line(g, c[5], 1, wx - 2, 1, wx - 2, 0);
	}

	private static void line(Graphics2D g, int rgb, float w, double x0, double y0, double x1, double y1) {
		g.setColor(new Color(rgb));
		g.setStroke(new BasicStroke(w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.draw(new Line2D.Double(x0, y0, x1, y1));
	}

	private static void butterfly(BufferedImage b, Graphics2D g, int[] c, Random r) {
		Path2D low = new Path2D.Double(), up = new Path2D.Double();
		low.moveTo(0, 19);
		low.curveTo(10, 17, 25, 18, 27, 25);
		low.curveTo(28, 31, 23, 36, 17, 35);
		low.curveTo(9, 34, 4, 28, 0, 22);
		low.closePath();
		up.moveTo(0, 21);
		up.curveTo(4, 12, 16, 0, 30, 0);
		up.curveTo(36, 0, 36, 7, 32, 12);
		up.curveTo(28, 18, 20, 21, 0, 22);
		up.closePath();
		for (Path2D p : new Path2D[]{low, up}) {
			BufferedImage one = new BufferedImage(N, N, BufferedImage.TYPE_INT_ARGB);
			Graphics2D q = one.createGraphics();
			fill(q, p, 0xFFFFFF);
			q.dispose();
			for (int y = 0; y < N; y++) for (int x = 0; x < N; x++) {
				if (one.getRGB(x, y) >>> 24 == 0) continue;
				double edge = 9;
				for (int j = -6; j <= 6; j++) for (int i = -6; i <= 6; i++) {
					// The side at the back has no border.
					if (x + i < 0) continue;
					if (x + i >= N || y + j < 0 || y + j >= N || one.getRGB(x + i, y + j) >>> 24 == 0) edge = Math.min(edge, Math.hypot(i, j));
				}
				double far = Math.hypot(x, y - 20) / 36, a = Math.atan2(y - 20, x + 1);
				double border = p == up ? 1.2 + 4 * Math.max(0, far - 0.55) * 2 : 1.6;
				int tone;
				if (edge <= border) tone = 0;
				else {
					double v = edge - border + 1.6 * Math.sin(a * 11);
					tone = v < 1 ? 2 : v < 3 ? 3 : v < 5.2 ? 4 : 3;
					if (Math.abs(Math.sin(a * 5.5)) < 0.13 && x > 3) tone = 2;
				}
				b.setRGB(x, y, 0xFF000000 | c[tone]);
			}
		}
		// Bright spots in the dark tip and a small moon on the lower wing.
		for (int[] p : new int[][]{{31, 2}, {32, 5}, {31, 9}, {27, 2}}) {
			b.setRGB(p[0], p[1], 0xFF000000 | c[5]);
			b.setRGB(p[0], p[1] + 1, 0xFF000000 | c[5]);
		}
		moon(b, 16, 25, c[2], c[5]);
		sparkle(b, c[5], r, 3);
	}

	/** Small crescent on a dark edge. */
	private static void moon(BufferedImage b, int x0, int y0, int edge, int rgb) {
		String[] moon = {".##.", "##..", "#...", "##.#", ".##."};
		for (int pass = 0; pass < 2; pass++) for (int y = 0; y < moon.length; y++) for (int x = 0; x < 4; x++) {
			if (moon[y].charAt(x) != (char) 35) continue;
			if (pass == 1) b.setRGB(x0 + x, y0 + y, 0xFF000000 | rgb);
			else if (edge != rgb) for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (b.getRGB(x0 + x + d[0], y0 + y + d[1]) >>> 24 != 0) b.setRGB(x0 + x + d[0], y0 + y + d[1], 0xFF000000 | edge);
		}
	}

	private static void sparkle(BufferedImage b, int rgb, Random r, int n) {
		for (int i = 0, tries = 0; i < n && tries < 400; tries++) {
			int x = 6 + r.nextInt(N - 10), y = 3 + r.nextInt(N - 6);
			boolean inside = true;
			for (int j = -1; j <= 1; j++) for (int k = -1; k <= 1; k++) inside &= b.getRGB(x + j, y + k) >>> 24 != 0;
			if (!inside) continue;
			b.setRGB(x, y, 0xFF000000 | rgb);
			i++;
		}
	}

	/** Darkens the pixels at the border. */
	private static void outline(BufferedImage b, int rgb, double strength) {
		int[] px = b.getRGB(0, 0, N, N, null, 0, N);
		for (int y = 0; y < N; y++) for (int x = 0; x < N; x++) {
			if (px[y * N + x] >>> 24 == 0) continue;
			boolean edge = x == N - 1 || y == 0 || y == N - 1 || px[y * N + x + 1] >>> 24 == 0 || x > 0 && px[y * N + x - 1] >>> 24 == 0 || px[y * N + x - N] >>> 24 == 0 || px[y * N + x + N] >>> 24 == 0;
			if (edge) b.setRGB(x, y, 0xFF000000 | mix(px[y * N + x] & 0xFFFFFF, rgb, strength));
		}
	}

	private static int mix(int a, int b, double t) {
		return PaintCosmetics.mix(a, b, t);
	}
}
