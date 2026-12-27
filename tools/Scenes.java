import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.Random;

/** Pictures of the capes that are described in designs.txt: sky, moon, ground and a symbol. */
final class Scenes extends PaintCosmetics {
	private static final int H = 16 * S;
	private static final double CY = H * 0.42;
	/** Size of a cape; wallpapers are wider and have more pixels. */
	private static int W = 10 * S;
	private static double CX = W / 2.0, zoom = 1;

	private Scenes() {}

	/** Background of the menu, not to be used while capes are painted. */
	static BufferedImage wall(Look l) {
		W = 456;
		CX = W / 2.0;
		zoom = 3;
		return front(l);
	}

	static BufferedImage front(Look l) {
		Design d = l.design();
		int seed = l.id().hashCode() & 0xFFFF;
		boolean wall = zoom > 1;
		BufferedImage b = image((int) (W * zoom), (int) (H * zoom));
		Graphics2D g = graphics(b);
		g.scale(zoom, zoom);
		int second = turned(l.glow(), 0.12), third = turned(l.glow(), -0.12);
		paint(b, 0, 0, b.getWidth(), b.getHeight(), (px, py) -> {
			double x = px / zoom, y = py / zoom;
			double n = clouds(x / 40.0, y / 40.0, seed, 0), r = Math.hypot(x - CX, (y - CY) * 0.9) / H;
			int c = mix(l.light(), l.dark(), 0.15 + 1.5 * r + (n - 0.5) * 0.7);
			switch (d.sky()) {
				case "nebula" -> {
					double m = clouds(x / 34.0 + 7, y / 34.0 + n * 3, seed + 21, 0);
					c = mix(c, second, Math.max(0, m - 0.48) * 2.2);
					c = mix(c, third, Math.max(0, n - 0.55) * 2.4);
				}
				case "aurora" -> {
					for (int i = 0; i < 3; i++) {
						double line = H * (0.26 + 0.13 * i) + Math.sin(x / 19.0 + i * 2.1 + seed) * 13 + Math.sin(x / 8.0 + i) * 4, up = line - y;
						if (up > -5) c = mix(c, i == 0 ? l.glow() : i == 1 ? second : third, (up < 0 ? 1 + up / 5 : Math.exp(-up / 42)) * (0.55 + 0.45 * noise(x / 3.0, i * 5, seed + 31, 0)) * 0.6);
					}
				}
				case "clouds" -> c = mix(c, mix(l.light(), l.line(), 0.35), Math.max(0, clouds(x / 46.0, y / 17.0, seed + 5, 0) - 0.48) * 2);
				case "vortex" -> {
					double q = Math.atan2(y - CY, x - CX), t = Math.hypot(x - CX, y - CY);
					double arm = 0.5 + 0.5 * Math.sin(2 * q - t / 13 + n * 4);
					c = mix(c, arm > 0.5 ? l.glow() : second, Math.pow(arm, 2) * Math.exp(-t / 85) * 0.65);
				}
				case "sunset" -> c = mix(mix(l.dark(), l.glow(), Math.max(0, y / H - 0.1) * 1.1), c, 0.45);
				default -> {}
			}
			return c;
		});
		sky(g, l, seed);
		boolean silhouette = d.place().equals("in") || d.place().equals("stand");
		moon(g, l, seed);
		if (d.place().equals("main")) {
			glow(g, PaintCosmetics.circle(CX, CY, 34), l.glow(), 40, 0.5F);
			solid(g, Symbols.at(Symbols.get(d.symbol()), CX, CY, d.moon().equals("ring") ? 39 : 51, 0), l, 20);
		}
		ground(g, l, seed);
		int black = mix(l.dark(), 0, 0.55);
		if (d.place().equals("in")) {
			g.setColor(color(black, 1));
			g.fill(Symbols.at(Symbols.get(d.symbol()), CX, CY + 1, 35, 0));
		}
		if (d.place().equals("stand")) {
			double size = 40, y = d.ground().equals("city") ? 154 : d.ground().equals("mountains") ? 150 : 166;
			Area a = Symbols.at(Symbols.get(d.symbol()), CX, y - size * 0.86, size, 0);
			glow(g, a, l.glow(), 7, 0.5F);
			g.setColor(color(black, 1));
			g.fill(a);
		}
		if (d.place().equals("low")) {
			Area a = Symbols.at(Symbols.get(d.symbol()), CX, 203, 33, 0);
			// Dark light behind it, so that it stands out from the ground.
			glow(g, a, l.dark(), 12, 1.3F);
			solid(g, a, l, 9);
		}
		if (wall) return b;
		if (silhouette || d.place().equals("none")) sparkle(g, l, seed, 6);
		else sparkle(g, l, seed, 4);
		frame(g, 0, 0, W, H, l, 5);
		return b;
	}

	/** Bright symbol with a soft gradient. */
	static void solid(Graphics2D g, Area a, Look l, int size) {
		glow(g, a, l.glow(), size, 1);
		Rectangle2D r = a.getBounds2D();
		g.setPaint(new GradientPaint((float) r.getMinX(), (float) r.getMinY(), color(mix(l.line(), 0xFFFFFF, 0.6), 1), (float) r.getMaxX(), (float) r.getMaxY(), color(mix(l.line(), l.glow(), 0.45), 1)));
		g.fill(a);
	}

	static int turned(int rgb, double by) {
		float[] h = Color.RGBtoHSB(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, null);
		return Color.HSBtoRGB((float) (h[0] + by), h[1], h[2]) & 0xFFFFFF;
	}

	private static void sparkle(Graphics2D g, Look l, int seed, int n) {
		Random q = new Random(seed + 3);
		for (int i = 0; i < n; i++) {
			double x = i % 2 == 0 ? 16 + q.nextDouble() * 24 : W - 16 - q.nextDouble() * 24, y = 20 + q.nextDouble() * 50 + (i > 3 ? 100 : 0);
			lit(g, star(x, y, 4 + q.nextDouble() * 5), l.line(), l.glow(), 6);
		}
	}

	// ---- sky ----

	private static void sky(Graphics2D g, Look l, int seed) {
		Random q = new Random(seed);
		String sky = l.design().sky();
		stars(g, W, H, (sky.equals("clouds") || sky.equals("rain") ? 25 : 70) * W / 160, l.line(), seed + 1);
		switch (sky) {
			case "rays" -> {
				for (int i = 0; i < 24; i++) {
					double a = i * Math.PI / 12, h = i % 2 == 0 ? 0.075 : 0.035;
					g.setPaint(new RadialGradientPaint(new Point2D.Double(CX, CY), 170, new float[]{0.15F, 1}, new Color[]{color(l.glow(), i % 2 == 0 ? 0.42F : 0.3F), color(l.glow(), 0)}));
					g.fill(PaintCosmetics.moved(Symbols.poly(0, 0, Math.cos(-h) * 200, Math.sin(-h) * 200, Math.cos(h) * 200, Math.sin(h) * 200), CX, CY, 1, a));
				}
			}
			case "meteors" -> {
				for (int i = 0; i < 11; i++) {
					double x = q.nextDouble() * W * 1.1 - 10, y = 14 + q.nextDouble() * 190, len = 26 + q.nextDouble() * 44;
					g.setPaint(new GradientPaint((float) x, (float) y, color(l.line(), 0.95F), (float) (x + len), (float) (y - len), color(l.glow(), 0)));
					g.fill(Symbols.poly(x - 1.4, y - 1.4, x + len, y - len, x + 1.4, y + 1.4));
					lit(g, circle(x, y, 1.9), l.line(), l.glow(), 6);
				}
			}
			case "trails" -> {
				for (int i = 0; i < 46 * W / 160; i++) {
					double r = 20 + i * 3.6, a = q.nextDouble() * 360, len = 25 + q.nextDouble() * 60;
					g.setColor(color(i % 4 == 0 ? l.line() : l.glow(), 0.22F + 0.4F * q.nextFloat()));
					g.setStroke(new BasicStroke(1 + q.nextFloat(), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
					g.draw(new Arc2D.Double(CX - r, CY - r, r * 2, r * 2, a, len, Arc2D.OPEN));
				}
			}
			case "snow" -> {
				for (int i = 0; i < 80; i++) {
					g.setColor(color(0xFFFFFF, 0.4F + 0.5F * q.nextFloat()));
					g.fill(circle(q.nextDouble() * W, q.nextDouble() * H, 0.8 + q.nextDouble() * 2));
				}
				for (int i = 0; i < 7; i++) lit(g, flake(12 + q.nextDouble() * 136, 14 + q.nextDouble() * 170, 5 + q.nextDouble() * 6), l.line(), l.glow(), 4);
			}
			case "petals" -> {
				for (int i = 0; i < 34 * W / 160; i++) {
					g.setColor(color(i % 3 == 0 ? l.line() : mix(l.glow(), l.line(), 0.25), 0.55F + 0.35F * q.nextFloat()));
					g.fill(oval(q.nextDouble() * W, q.nextDouble() * H, 4.6, 2.3, q.nextDouble() * 3));
				}
			}
			case "embers" -> {
				for (int i = 0; i < 46; i++) {
					double x = q.nextDouble() * W, y = H - q.nextDouble() * q.nextDouble() * H;
					lit(g, circle(x, y, 0.7 + q.nextDouble() * 1.5), l.line(), l.glow(), 4);
				}
			}
			case "rain" -> {
				for (int i = 0; i < W / 40; i++) cloud(g, 12 + i * 46, 20 + i % 2 * 13, 34, mix(l.light(), l.line(), 0.25), 0.75F);
				g.setStroke(new BasicStroke(1.2F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				for (int i = 0; i < 90; i++) {
					double x = q.nextDouble() * (W + 30), y = 26 + q.nextDouble() * 220, n = 6 + q.nextDouble() * 9;
					g.setColor(color(l.line(), 0.18F + 0.32F * q.nextFloat()));
					g.draw(new Line2D.Double(x, y, x - n * 0.35, y + n));
				}
			}
			case "bubbles" -> {
				for (int i = 0; i < 26; i++) {
					double x = q.nextDouble() * W, y = q.nextDouble() * H, r = 1.5 + q.nextDouble() * q.nextDouble() * 8;
					g.setColor(color(l.glow(), 0.16F));
					g.fill(circle(x, y, r));
					g.setColor(color(l.line(), 0.55F));
					g.setStroke(new BasicStroke(0.9F));
					g.draw(circle(x, y, r));
					g.fill(circle(x - r * 0.35, y - r * 0.4, r * 0.18));
				}
			}
			case "web" -> {
				g.setStroke(new BasicStroke(0.9F));
				g.setColor(color(l.line(), 0.42F));
				for (int i = 0; i < 12; i++) {
					double a = i * Math.PI / 6 + 0.13, z = a + Math.PI / 6;
					g.draw(new Line2D.Double(CX, CY, CX + Math.cos(a) * 200, CY + Math.sin(a) * 200));
					for (int k = 1; k < 11; k++) {
						double r = 40 + k * 13;
						g.draw(new QuadCurve2D.Double(CX + Math.cos(a) * r, CY + Math.sin(a) * r, CX + Math.cos((a + z) / 2) * r * 0.86, CY + Math.sin((a + z) / 2) * r * 0.86, CX + Math.cos(z) * r, CY + Math.sin(z) * r));
					}
				}
			}
			case "runes" -> {
				g.setColor(color(l.line(), 0.5F));
				g.setStroke(new BasicStroke(1.3F));
				for (double r : new double[]{57, 73}) g.draw(circle(CX, CY, r));
				// Small signs around the moon: its phases, stars and gems.
				for (int i = 0; i < 16; i++) {
					double a = i * Math.PI / 8;
					Area sign = switch (i % 4) {
						case 0 -> Symbols.star(4, 1, 0.3);
						case 1 -> Symbols.crescent(0, 0, 0.8);
						case 2 -> Symbols.ring(0, 0, 0.75, 0.22);
						default -> Symbols.poly(0, -0.9, 0.55, 0, 0, 0.9, -0.55, 0);
					};
					lit(g, Symbols.at(sign, CX + Math.sin(a) * 65, CY - Math.cos(a) * 65, 4.8, a), l.line(), l.glow(), 3);
				}
			}
			case "grid" -> {
				g.setStroke(new BasicStroke(0.8F));
				g.setColor(color(l.glow(), 0.24F));
				for (int i = 0; i < H; i += 16) g.draw(new Line2D.Double(0, i, W, i));
				for (int i = 0; i < W; i += 16) g.draw(new Line2D.Double(i, 0, i, H));
			}
			case "sunset" -> {
				glow(g, circle(CX, CY + 10, 52), l.glow(), 30, 1);
				Shape old = g.getClip();
				Area disc = new Area(circle(CX, CY + 10, 54));
				for (int i = 0; i < 7; i++) disc.subtract(Symbols.box(0, CY + 8 + i * 8, W, CY + 10 + i * 9));
				g.setPaint(new GradientPaint(0, (float) CY - 44, color(l.line(), 1), 0, (float) CY + 64, color(l.glow(), 1)));
				g.fill(disc);
				g.setClip(old);
				g.setColor(color(l.dark(), 0.9F));
				g.fill(crescent(CX, CY - 12, 24));
			}
			default -> {}
		}
	}

	// ---- moon ----

	private static void moon(Graphics2D g, Look l, int seed) {
		int bright = mix(l.line(), 0xFFFFFF, 0.45), shade = mix(l.glow(), l.line(), 0.35);
		switch (l.design().moon()) {
			case "full" -> {
				glow(g, circle(CX, CY, 50), l.glow(), 34, 1.2F);
				moon(g, CX, CY, 51, bright, shade, seed);
			}
			case "big" -> {
				glow(g, circle(CX, CY + 14, 66), l.glow(), 30, 1);
				moon(g, CX, CY + 14, 67, bright, shade, seed);
			}
			case "crescent" -> {
				Area a = Symbols.crescent(CX, CY - 12, 43);
				boolean alone = l.design().place().equals("none");
				if (alone) a = Symbols.crescent(CX, CY, 46);
				solid(g, a, l, 24);
			}
			case "ring" -> {
				glow(g, circle(CX, CY, 54), l.glow(), 22, 1);
				g.setColor(color(l.line(), 0.95F));
				g.fill(Symbols.cut(Symbols.c(CX, CY, 55), Symbols.c(CX + 3, CY - 3, 50)));
				g.setColor(color(l.dark(), 0.45F));
				g.fill(circle(CX + 3, CY - 3, 50));
			}
			case "eclipse" -> {
				Random r = new Random(seed);
				for (int i = 0; i < 80; i++) {
					double q = r.nextDouble() * Math.PI * 2, len = 50 + r.nextDouble() * r.nextDouble() * 46;
					g.setColor(color(i % 3 == 0 ? l.line() : l.glow(), 0.1F + 0.16F * r.nextFloat()));
					g.setStroke(new BasicStroke(1 + 3 * r.nextFloat(), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
					g.draw(new Line2D.Double(CX + Math.cos(q) * 38, CY + Math.sin(q) * 38, CX + Math.cos(q) * len, CY + Math.sin(q) * len));
				}
				glow(g, circle(CX, CY, 42), l.glow(), 34, 1.5F);
				if (l.design().sky().equals("vortex")) {
					Area disc = new Area(oval(CX, CY, 74, 15, -0.3));
					solid(g, disc, l, 14);
				}
				g.setColor(color(bright, 1));
				g.fill(circle(CX, CY, 43));
				g.setColor(new Color(0x030203));
				g.fill(circle(CX, CY, 40));
				if (l.design().sky().equals("vortex")) {
					Area disc = new Area(oval(CX, CY, 74, 13, -0.3));
					disc.subtract(new Area(oval(CX, CY - 5, 60, 10, -0.3)));
					solid(g, disc, l, 6);
				}
			}
			case "twin" -> {
				solid(g, Symbols.crescent(CX - 14, CY + 6, 42), l, 22);
				glow(g, circle(CX + 40, CY - 48, 19), l.glow(), 16, 1);
				moon(g, CX + 40, CY - 48, 19, bright, shade, seed);
			}
			default -> {}
		}
	}

	// ---- ground ----

	private static Area hills(double base, double high, double wide, int seed) {
		Path2D m = new Path2D.Double();
		m.moveTo(0, H);
		for (int x = 0; x <= W; x += 2) m.lineTo(x, base - high * clouds(x / wide, 0.5, seed, 0));
		m.lineTo(W, H);
		m.closePath();
		return new Area(m);
	}

	private static void ground(Graphics2D g, Look l, int seed) {
		Random q = new Random(seed + 9);
		int far = mix(l.dark(), l.glow(), 0.28), near = mix(l.dark(), 0, 0.5), mid = mix(far, near, 0.55);
		switch (l.design().ground()) {
			case "mountains" -> {
				int[] c = {far, mid, near};
				for (int k = 0; k < 3; k++) {
					Path2D m = new Path2D.Double();
					m.moveTo(0, H);
					double y = 190 + k * 16, step = 18 + k * 3;
					for (int i = 0; i * step <= W + step; i++) m.lineTo(i * step, y - (i % 2 == 0 ? 0 : 16 + q.nextDouble() * 26) + q.nextDouble() * 8);
					m.lineTo(W, H);
					m.closePath();
					g.setColor(color(c[k], 1));
					g.fill(m);
					if (k == 0) {
						g.setColor(color(l.line(), 0.35F));
						g.setStroke(new BasicStroke(1));
						g.draw(m);
					}
				}
			}
			case "forest" -> {
				g.setColor(color(far, 0.8F));
				g.fill(hills(206, 32, 40, seed));
				for (int k = 0; k < 2; k++) {
					g.setColor(color(k == 0 ? mid : near, 1));
					for (int i = 0; i < W / 10 + 1; i++) {
						double z = (k == 0 ? 20 : 27) + q.nextDouble() * 16;
						g.fill(Symbols.at(Symbols.get("pine"), i * 10 + q.nextDouble() * 5, 222 + k * 16 - z * 0.3, z * 0.62, 0));
					}
					g.fill(Symbols.box(0, 228 + k * 14, W, H));
				}
			}
			case "waves" -> {
				for (int k = 0; k < 5; k++) {
					Path2D m = new Path2D.Double();
					double y = 184 + k * 15, z = 24 + k * 5;
					m.moveTo(0, H);
					for (int x = 0; x <= W; x += 2) m.lineTo(x, y - 5 * Math.pow(Math.abs(Math.sin((x + k * 17 + seed % 30) / z)), 0.6) * 1.8);
					m.lineTo(W, H);
					m.closePath();
					g.setColor(color(mix(mix(l.light(), l.glow(), 0.35), l.dark(), k * 0.2), 0.93F));
					g.fill(m);
					g.setColor(color(l.line(), 0.7F - k * 0.1F));
					g.setStroke(new BasicStroke(1.4F));
					g.draw(m);
				}
			}
			case "lake" -> {
				g.setColor(color(mid, 1));
				g.fill(hills(188, 22, 30, seed));
				g.setPaint(new GradientPaint(0, 182, color(mix(l.light(), l.glow(), 0.25), 1), 0, H, color(l.dark(), 1)));
				g.fill(Symbols.box(0, 182, W, H));
				for (int i = 0; i < 14; i++) {
					double y = 186 + i * 5, half = 8 + 30 * noise(i * 0.9, 3, seed, 0);
					g.setColor(color(i % 3 == 0 ? l.line() : l.glow(), 0.6F - i * 0.03F));
					g.fill(new RoundRectangle2D.Double(CX - half + 8 * Math.sin(i * 1.7), y, half * 2, 2, 2, 2));
				}
			}
			case "city" -> {
				for (int k = 0; k < 2; k++) {
					double x = -4;
					while (x < W) {
						double ww = 13 + q.nextInt(10), top = (k == 0 ? 160 : 186) + q.nextDouble() * 34;
						// Low in the middle, so that a figure can stand there.
						if (k == 1 && x < CX + 14 && x + ww > CX - 14) top = 210;
						g.setColor(color(k == 0 ? mid : near, 1));
						g.fill(Symbols.box(x, top, x + ww, H));
						if (q.nextInt(4) == 0) g.fill(Symbols.box(x + ww / 2 - 0.8, top - 11, x + ww / 2 + 0.8, top));
						for (double wy = top + 5; wy < H - 6; wy += 7) for (double wx = x + 3; wx < x + ww - 3; wx += 5) {
							if (q.nextInt(5) > (k == 0 ? 1 : 2)) continue;
							g.setColor(color(q.nextInt(3) == 0 ? l.glow() : l.line(), k == 0 ? 0.45F : 0.9F));
							g.fill(Symbols.box(wx, wy, wx + 2, wy + 3));
						}
						x += ww + 1;
					}
				}
				if (l.design().place().equals("stand")) {
					g.setColor(color(near, 1));
					g.fill(Symbols.poly(CX - 38, 172, CX - 32, 154, CX + 32, 154, CX + 38, 172));
					g.fill(Symbols.box(CX - 31, 171, CX + 31, H));
				}
			}
			case "dunes", "pyramids" -> {
				if (l.design().ground().equals("pyramids")) for (double[] p : new double[][]{{38, 46, 206}, {118, 58, 212}}) {
					g.setColor(color(mix(l.light(), l.line(), 0.35), 1));
					g.fill(Symbols.poly(p[0], p[2] - p[1], p[0] - p[1], p[2], p[0] + p[1] * 0.25, p[2]));
					g.setColor(color(mid, 1));
					g.fill(Symbols.poly(p[0], p[2] - p[1], p[0] + p[1] * 0.25, p[2], p[0] + p[1], p[2]));
				}
				for (int k = 0; k < 3; k++) {
					Path2D m = new Path2D.Double();
					double y = 186 + k * 18;
					m.moveTo(0, H);
					for (int x = 0; x <= W; x += 2) m.lineTo(x, y - 13 * Math.sin(x / (44.0 + k * 9) + k * 2.2 + seed % 7));
					m.lineTo(W, H);
					m.closePath();
					g.setPaint(new GradientPaint(0, (float) y - 14, color(mix(mix(l.light(), l.line(), 0.3), l.dark(), k * 0.3), 1), 0, (float) y + 40, color(mix(l.light(), l.dark(), 0.5 + k * 0.2), 1)));
					g.fill(m);
				}
			}
			case "craters" -> {
				Path2D m = new Path2D.Double();
				m.moveTo(0, H);
				for (int x = 0; x <= W; x += 2) m.lineTo(x, 178 + Math.pow((x - CX) / CX, 2) * 16 - 5 * noise(x / 13.0, 1, seed, 0));
				m.lineTo(W, H);
				m.closePath();
				Shape old = g.getClip();
				g.clip(m);
				g.setPaint(new GradientPaint(0, 170, color(mix(0xD8DAE2, l.glow(), 0.12), 1), 0, H, color(mix(0x40434F, l.dark(), 0.3), 1)));
				g.fillRect(0, 160, W, H);
				for (int i = 0; i < 24 * W / 160; i++) {
					double y = 186 + q.nextDouble() * 70, z = (y - 170) / 85, r = (4 + q.nextDouble() * 15) * (0.4 + z), x = q.nextDouble() * W;
					g.setColor(color(0x343846, 0.5F));
					g.fill(oval(x, y, r, r * 0.36, 0));
					g.setColor(color(0xFFFFFF, 0.45F));
					g.setStroke(new BasicStroke(1));
					g.draw(oval(x, y + 1, r, r * 0.36, 0));
				}
				g.setClip(old);
			}
			case "clouds" -> {
				g.setColor(color(mix(l.line(), l.light(), 0.42), 1));
				g.fill(Symbols.box(0, 212, W, H));
				for (int k = 0; k < 3; k++) for (int i = 0; i < W / 40; i++)
					cloud(g, i * 50 + k * 21 - 6, 190 + k * 24, 32 + q.nextDouble() * 10, mix(mix(l.line(), l.glow(), 0.15 + k * 0.1), l.light(), 0.12 + k * 0.16), 0.93F);
			}
			case "crystals" -> {
				for (int k = 0; k < 2; k++) for (int i = 0; i < W / 16; i++) {
					double x = i * 17 + q.nextDouble() * 8, z = (k == 0 ? 34 : 22) + q.nextDouble() * 26, t = (x - CX) * 160 / W / 260 + (q.nextDouble() - 0.5) * 0.3, r = 5 + q.nextDouble() * 5;
					Area a = PaintCosmetics.moved(Symbols.poly(-r, 0, -r, -z, 0, -z - r * 1.7, r, -z, r, 0), x, H + 2 - (1 - k) * 8, 1, t) instanceof Path2D p ? new Area(p) : new Area();
					glow(g, a, l.glow(), 5, 0.6F);
					g.setPaint(new GradientPaint((float) x, (float) (H - z), color(mix(l.line(), l.glow(), 0.3 + k * 0.2), 0.95F), (float) x + 6, H, color(mix(l.light(), l.dark(), 0.3), 0.95F)));
					g.fill(a);
					g.setColor(color(l.line(), 0.7F));
					g.setStroke(new BasicStroke(0.9F));
					g.draw(a);
					g.draw(PaintCosmetics.moved(new Line2D.Double(0, 0, 0, -z - r * 1.7), x, H + 2 - (1 - k) * 8, 1, t));
				}
			}
			case "castle" -> {
				g.setColor(color(mid, 1));
				g.fill(hills(206, 30, 36, seed));
				g.setColor(color(near, 1));
				g.fill(Symbols.at(Symbols.get("castle"), CX, 208, 44, 0));
				g.fill(hills(248, 26, 30, seed + 4));
				g.setColor(color(l.glow(), 0.9F));
				for (double[] p : new double[][]{{-29, -5}, {29, -5}, {0, -12}, {-14, 6}, {14, 6}}) g.fill(oval(CX + p[0], 208 + p[1], 2.2, 4, 0));
			}
			case "reeds" -> {
				g.setColor(color(near, 1));
				g.fill(hills(250, 26, 34, seed));
				for (int i = 0; i < 60; i++) {
					double x = q.nextDouble() * W, z = 16 + q.nextDouble() * 34, t = (q.nextDouble() - 0.5) * 22;
					g.setColor(color(mix(near, l.glow(), 0.12 + q.nextDouble() * 0.35), 1));
					g.setStroke(new BasicStroke(1.7F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
					g.draw(new QuadCurve2D.Double(x, H, x, H - z * 0.6, x + t, H - z));
				}
				for (int i = 0; i < 9; i++) lit(g, circle(8 + q.nextDouble() * 144, 196 + q.nextDouble() * 50, 1.7), l.line(), l.glow(), 6);
			}
			case "lava" -> {
				g.setColor(color(near, 1));
				g.fill(hills(232, 50, 34, seed));
				for (int i = 0; i < 9; i++) {
					double x = 6 + q.nextDouble() * 148, y = 214 + q.nextDouble() * 24;
					double[] p = new double[10];
					for (int k = 0; k < 5; k++) {
						p[k * 2] = x + (q.nextDouble() - 0.5) * 11;
						p[k * 2 + 1] = y + k * 9;
					}
					lit(g, Symbols.zig(1.7, p), l.line(), l.glow(), 7);
				}
			}
			case "gridfloor" -> {
				g.setPaint(new GradientPaint(0, 176, color(mix(l.dark(), l.glow(), 0.3), 1), 0, H, color(l.dark(), 1)));
				g.fill(Symbols.box(0, 176, W, H));
				g.setStroke(new BasicStroke(1.2F));
				g.setColor(color(l.glow(), 0.9F));
				for (int i = 0; i < 9; i++) g.draw(new Line2D.Double(0, 176 + i * i * 1.25, W, 176 + i * i * 1.25));
				for (int i = -24; i <= 24; i++) g.draw(new Line2D.Double(CX + i * 11, 176, CX + i * 40, H));
			}
			default -> {}
		}
	}
}
