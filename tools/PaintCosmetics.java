import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/** Paints the logo and all capes, bandanas and halos. Run: java PaintCosmetics.java src/main/resources/assets/texturestyles */
public class PaintCosmetics {
	enum Kind { CRESCENT, ECLIPSE, BLOOD, BLUE, NEBULA, PHASES, AURORA, GOLD, RABBIT, EARTHRISE, WOLF, FROST, SAKURA, ORBIT, NEW }

	/** dark and light = background, line = frames and symbols, glow = light around them. */
	record Look(String id, Kind kind, int dark, int light, int line, int glow, Design design) {
		Look(String id, Kind kind, int dark, int light, int line, int glow) {
			this(id, kind, dark, light, line, glow, null);
		}
	}

	/** Parts of a cape, see designs.txt. */
	record Design(String symbol, String second, String sky, String moon, String ground, String place, String halo) {}

	/** Everything the mod knows about the first designs besides their pictures: light of the halo and its shape. */
	static final int[] LIGHT = {0xC8D4FF, 0xFF8A2A, 0xFF1C30, 0x3C9CFF, 0xC050FF, 0xB8C4DC, 0x2BFFA4, 0xFFC93C, 0xFF9AD8, 0x4C9CFF, 0x5CE0D0, 0x9CE8FF, 0xFF86B4, 0x8C8CFF};
	static final String[] HALO = {"ring", "ring", "ring", "ring", "ring", "ring", "ring", "crescent", "ring", "ring", "ring", "crown", "ring", "orbit"};

	static final Look[] LOOKS = {
		new Look("moonlight", Kind.CRESCENT, 0x050507, 0x1C1D24, 0xFFFFFF, 0xC8D4FF),
		new Look("eclipse", Kind.ECLIPSE, 0x060304, 0x1E0E06, 0xFFC25A, 0xFF7A1A),
		new Look("blood_moon", Kind.BLOOD, 0x0B0103, 0x4A0610, 0xFF4B4B, 0xFF1424),
		new Look("blue_moon", Kind.BLUE, 0x020818, 0x0D2C66, 0xA8E4FF, 0x2F9BFF),
		new Look("nebula", Kind.NEBULA, 0x0A0318, 0x3C1370, 0xF0C8FF, 0xB04CFF),
		new Look("phases", Kind.PHASES, 0x08090C, 0x2A2D36, 0xE4E8F0, 0x9AA6BE),
		new Look("aurora", Kind.AURORA, 0x020B14, 0x07303A, 0xC4FFE4, 0x2BFFA4),
		new Look("gold", Kind.GOLD, 0x070604, 0x2A2110, 0xFFDF82, 0xFFB52E),
		new Look("rabbit", Kind.RABBIT, 0x2A1240, 0x8A4C9C, 0xFFE2F4, 0xFF9AD8),
		new Look("earthrise", Kind.EARTHRISE, 0x020308, 0x10141F, 0xD6E6FF, 0x4C9CFF),
		new Look("wolf", Kind.WOLF, 0x020C10, 0x0F3A40, 0xC8FFF4, 0x5CE0D0),
		new Look("frost", Kind.FROST, 0x0E2A44, 0x4C8CB4, 0xF2FCFF, 0x9CE8FF),
		new Look("sakura", Kind.SAKURA, 0x1C0A1C, 0x5A2448, 0xFFD6E4, 0xFF86B4),
		new Look("orbit", Kind.ORBIT, 0x05051A, 0x1C1C54, 0xD8D8FF, 0x8C8CFF)
	};

	static java.util.List<Look> looks(String name) throws Exception {
		java.util.List<Look> all = new java.util.ArrayList<>();
		File file = new File(name).exists() ? new File(name) : new File("tools", name);
		for (String line : java.nio.file.Files.readAllLines(file.toPath())) {
			if (line.isBlank() || line.startsWith("#")) continue;
			String[] p = line.split("\\|");
			int[] c = new int[4];
			for (int i = 0; i < 4; i++) c[i] = Integer.parseInt(p[9 + i], 16);
			all.add(new Look(p[0], Kind.NEW, c[0], c[1], c[2], c[3], new Design(p[3], p[4], p[5], p[6], p[7], p[8], p[13])));
		}
		return all;
	}

	/** Few colors make small files. Pictures without half transparent pixels only. */
	static void save(BufferedImage b, File file) throws Exception {
		int w = b.getWidth(), h = b.getHeight();
		int[] px = b.getRGB(0, 0, w, h, null, 0, w);
		java.util.Map<Integer, int[]> count = new java.util.HashMap<>();
		for (int p : px) if (p >>> 24 != 0) count.computeIfAbsent(p & 0xFFFFFF, k -> new int[1])[0]++;
		java.util.List<int[]> colors = new java.util.ArrayList<>();
		count.forEach((c, n) -> colors.add(new int[]{c, n[0]}));
		// Halves the group whose colors differ most until there are enough groups.
		java.util.List<java.util.List<int[]>> groups = new java.util.ArrayList<>(java.util.List.of(colors));
		java.util.List<double[]> spread = new java.util.ArrayList<>(java.util.List.of(spread(colors)));
		while (groups.size() < 255) {
			int best = 0;
			for (int i = 1; i < groups.size(); i++) if (spread.get(i)[0] > spread.get(best)[0]) best = i;
			if (spread.get(best)[0] <= 0) break;
			java.util.List<int[]> g = groups.get(best);
			int shift = (int) spread.get(best)[1];
			double mean = spread.get(best)[2];
			java.util.List<int[]> low = new java.util.ArrayList<>(), high = new java.util.ArrayList<>();
			for (int[] c : g) ((c[0] >> shift & 255) <= mean ? low : high).add(c);
			groups.set(best, low);
			spread.set(best, spread(low));
			groups.add(high);
			spread.add(spread(high));
		}
		byte[][] map = new byte[4][256];
		java.util.Map<Integer, Integer> index = new java.util.HashMap<>();
		for (int i = 0; i < groups.size(); i++) {
			double[] sum = new double[4];
			for (int[] c : groups.get(i)) {
				index.put(c[0], i + 1);
				for (int k = 0; k < 3; k++) sum[k] += (double) (c[0] >> 16 - 8 * k & 255) * c[1];
				sum[3] += c[1];
			}
			for (int k = 0; k < 3; k++) map[k][i + 1] = (byte) Math.round(sum[k] / sum[3]);
			map[3][i + 1] = (byte) 255;
		}
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_INDEXED, new java.awt.image.IndexColorModel(8, 256, map[0], map[1], map[2], map[3]));
		for (int i = 0; i < px.length; i++) out.getRaster().setSample(i % w, i / w, 0, px[i] >>> 24 == 0 ? 0 : index.get(px[i] & 0xFFFFFF));
		ImageIO.write(out, "png", file);
	}

	/** How much the colors differ in their most different channel, which one that is, and its mean. */
	private static double[] spread(java.util.List<int[]> g) {
		double[] best = {-1, 0, 0};
		for (int shift = 0; shift <= 16; shift += 8) {
			double n = 0, sum = 0, sq = 0;
			int min = 255, max = 0;
			for (int[] c : g) {
				int v = c[0] >> shift & 255;
				// Large areas matter, but not so much that small bright details lose their colors.
				double k = Math.sqrt(c[1]);
				n += k;
				sum += v * k;
				sq += (double) v * v * k;
				min = Math.min(min, v);
				max = Math.max(max, v);
			}
			double var = max == min ? 0 : sq - sum * sum / n;
			if (var > best[0]) best = new double[]{var, shift, Math.min(max - 0.5, sum / n)};
		}
		return best;
	}

	public static void main(String[] a) throws Exception {
		File dir = new File(a[0], "cos");
		dir.mkdirs();
		java.util.List<Look> looks = new java.util.ArrayList<>(java.util.List.of(LOOKS));
		looks.addAll(looks("designs.txt"));
		if (looks.size() != 100) throw new IllegalStateException(looks.size() + " designs");
		for (Look l : looks) save(Wings.paint(l), new File(dir, "wing_" + l.id + ".png"));
		if (a.length > 1 && a[1].equals("wings")) return;
		looks.parallelStream().forEach(l -> {
			try {
				save(cape(l), new File(dir, "cape_" + l.id + ".png"));
				save(bandana(l), new File(dir, "band_" + l.id + ".png"));
				save(halo(l), new File(dir, "halo_" + l.id + ".png"));
			} catch (Exception e) {
				throw new RuntimeException(l.id, e);
			}
		});
		// Small pictures of all capes for the menu, and what the mod has to know about each design.
		BufferedImage all = new BufferedImage(800, 1280, BufferedImage.TYPE_INT_RGB);
		Graphics2D small = all.createGraphics();
		StringBuilder list = new StringBuilder();
		for (int i = 0; i < 100; i++) {
			Look l = looks.get(i);
			small.drawImage(front(l).getScaledInstance(80, 128, Image.SCALE_AREA_AVERAGING), i % 10 * 80, i / 10 * 128, null);
			list.append(l.id).append(' ').append(String.format("%06X", i < 14 ? LIGHT[i] : l.glow)).append(' ').append(i < 14 ? HALO[i] : l.design.halo).append('\n');
		}
		ImageIO.write(all, "png", new File(dir, "capes.png"));
		java.nio.file.Files.writeString(new File(dir, "designs.txt").toPath(), list);
		File walls = new File(a[0], "walls");
		walls.mkdirs();
		for (Look l : looks("walls.txt")) {
			BufferedImage b = Scenes.wall(l), rgb = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
			rgb.createGraphics().drawImage(b, 0, 0, null);
			javax.imageio.ImageWriter w = ImageIO.getImageWritersByFormatName("jpg").next();
			javax.imageio.ImageWriteParam p = w.getDefaultWriteParam();
			p.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT);
			p.setCompressionQuality(0.9F);
			File file = new File(walls, l.id + ".jpg");
			file.delete();
			try (var out = ImageIO.createImageOutputStream(file)) {
				w.setOutput(out);
				w.write(null, new javax.imageio.IIOImage(rgb, null, null), p);
			}
		}
		BufferedImage moon = image(32, 32);
		Graphics2D g = graphics(moon);
		g.setColor(Color.WHITE);
		g.fill(crescent(16, 16, 15));
		ImageIO.write(moon, "png", new File(a[0], "textures/moon.png"));
		BufferedImage icon = image(256, 256);
		g = graphics(icon);
		g.setColor(Color.BLACK);
		g.fill(new RoundRectangle2D.Float(0, 0, 256, 256, 56, 56));
		glow(g, crescent(128, 128, 84), 0xC8D4FF, 14, 0.5F);
		g.setColor(Color.WHITE);
		g.fill(crescent(128, 128, 84));
		ImageIO.write(icon, "png", new File(a[0], "icon.png"));
	}

	// ---- shapes ----

	/** The logo: a crescent that is open to the upper right. */
	static Shape crescent(double x, double y, double r) {
		Area a = new Area(circle(x, y, r));
		a.subtract(new Area(circle(x + r * 0.2727, y - r * 0.2727, r * 0.7273)));
		return a;
	}

	static Shape circle(double x, double y, double r) {
		return new Ellipse2D.Double(x - r, y - r, r * 2, r * 2);
	}

	/** The symbol of a design. */
	static Shape motif(Look l, double x, double y, double r) {
		return switch (l.kind) {
			case NEW -> Symbols.at(Symbols.get(l.design.symbol), x, y, r, 0);
			case RABBIT -> rabbit(x, y, r);
			case WOLF -> wolf(x, y, r);
			case FROST -> flake(x, y, r);
			case SAKURA -> blossom(x, y, r, 0.3);
			case ORBIT -> planet(x, y, r * 1.1);
			default -> crescent(x, y, r);
		};
	}

	static Shape moved(Shape s, double x, double y, double r, double turn) {
		AffineTransform t = AffineTransform.getTranslateInstance(x, y);
		t.rotate(turn);
		t.scale(r, r);
		return t.createTransformedShape(s);
	}

	static Shape oval(double x, double y, double w, double h, double turn) {
		return moved(new Ellipse2D.Double(-w, -h, 2 * w, 2 * h), x, y, 1, turn);
	}

	static Shape rabbit(double x, double y, double r) {
		Area a = new Area(oval(-0.12, 0.38, 0.55, 0.44, -0.1));
		for (Shape s : new Shape[]{oval(0.38, -0.08, 0.29, 0.24, 0.1), oval(0.12, -0.58, 0.1, 0.38, -0.35), oval(0.38, -0.62, 0.1, 0.38, -0.05), oval(-0.68, 0.36, 0.17, 0.16, 0), oval(0.18, 0.74, 0.42, 0.1, 0)}) a.add(new Area(s));
		return moved(a, x, y, r, 0);
	}

	static Shape wolf(double x, double y, double r) {
		double[] p = {-0.95, 0.97, -0.85, 0.62, -0.6, 0.45, -0.52, 0.12, -0.32, -0.16, -0.14, -0.4, -0.08, -0.6, -0.2, -0.84, 0.06, -0.72, 0.36, -1, 0.44, -0.94, 0.33, -0.74, 0.46, -0.7, 0.26, -0.46, 0.32, -0.15, 0.27, 0.25, 0.34, 0.88, 0.46, 0.97, 0.12, 0.97, 0.08, 0.45, -0.06, 0.62, 0.02, 0.97};
		Path2D w = new Path2D.Double();
		w.moveTo(p[0], p[1]);
		for (int i = 2; i < p.length; i += 2) w.lineTo(p[i], p[i + 1]);
		w.closePath();
		return moved(w, x, y, r, 0);
	}

	static Shape flake(double x, double y, double r) {
		Area a = new Area();
		BasicStroke s = new BasicStroke(0.13F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
		Path2D arm = new Path2D.Double();
		arm.moveTo(0, 0);
		arm.lineTo(0, -0.95);
		for (double[] q : new double[][]{{-0.4, 0.24}, {-0.66, 0.2}}) {
			arm.moveTo(-q[1], q[0] - q[1]);
			arm.lineTo(0, q[0]);
			arm.lineTo(q[1], q[0] - q[1]);
		}
		for (int i = 0; i < 6; i++) a.add(new Area(moved(s.createStrokedShape(arm), 0, 0, 1, i * Math.PI / 3)));
		return moved(a, x, y, r, 0);
	}

	static Shape blossom(double x, double y, double r, double turn) {
		Area a = new Area();
		for (int i = 0; i < 5; i++) {
			Area petal = new Area(oval(0, -0.58, 0.31, 0.42, 0));
			petal.subtract(new Area(moved(new Rectangle2D.Double(-0.1, -0.1, 0.2, 0.2), 0, -1.02, 1, Math.PI / 4)));
			a.add(new Area(moved(petal, 0, 0, 1, i * Math.PI * 0.4)));
		}
		a.subtract(new Area(circle(0, 0, 0.13)));
		return moved(a, x, y, r, turn);
	}

	static Shape planet(double x, double y, double r) {
		Area a = new Area(circle(0, 0, 0.55)), ring = new Area(oval(0, 0, 1, 0.3, -0.4));
		ring.subtract(new Area(oval(0, 0, 0.84, 0.17, -0.4)));
		Area gap = new Area(oval(0, 0, 1.06, 0.36, -0.4));
		gap.subtract(new Area(oval(0, -0.02, 0.8, 0.12, -0.4)));
		gap.intersect(new Area(moved(new Rectangle2D.Double(-1.2, 0, 2.4, 1), 0, 0, 1, -0.4)));
		a.subtract(gap);
		Area front = new Area(ring);
		front.subtract(new Area(circle(0, 0, 0.62)));
		a.add(front);
		ring.intersect(new Area(moved(new Rectangle2D.Double(-1.2, 0, 2.4, 1), 0, 0, 1, -0.4)));
		a.add(ring);
		return moved(a, x, y, r, 0);
	}

	/** The earth with clouds, land and a dark side. */
	static void earth(Graphics2D g, double x, double y, double r) {
		int n = (int) Math.ceil(r) * 2 + 2;
		BufferedImage b = image(n, n);
		for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
			double dx = (i + 0.5 - n / 2.0) / r, dy = (j + 0.5 - n / 2.0) / r, d = Math.hypot(dx, dy);
			if (d > 1) continue;
			double z = Math.sqrt(1 - d * d), land = clouds(dx * 2.4 / (0.6 + z) + 5, dy * 2.4 / (0.6 + z) + 3, 61, 0), white = clouds(dx * 3 + 9, dy * 7 + 2, 66, 0);
			int c = land > 0.52 ? mix(0x2F8A4A, 0xA88C4E, (land - 0.52) * 7) : mix(0x0C3C9C, 0x2A86E0, land * 1.6);
			c = mix(c, 0xFFFFFF, Math.max(0, white - 0.5) * 4 + Math.max(0, Math.abs(dy) - 0.82) * 6);
			c = mix(0x01030A, c, 0.12 + 1.25 * Math.max(0, -0.55 * dx - 0.6 * dy + 0.6 * z));
			b.setRGB(i, j, (int) (255 * Math.min(1, (1 - d) * r)) << 24 | c);
		}
		g.drawImage(b, (int) Math.round(x - n / 2.0), (int) Math.round(y - n / 2.0), null);
	}

	/** Moon phase from -1 (thin, waxing) over 0 (full) to 1 (thin, waning). */
	static Shape phase(double x, double y, double r, double p) {
		if (p == 0) return circle(x, y, r);
		Area a = new Area(circle(x, y, r));
		a.subtract(new Area(circle(x + Math.signum(p) * r * (2.05 - 1.55 * Math.abs(p)), y, r * 1.02)));
		return a;
	}

	static Shape star(double x, double y, double r) {
		Path2D p = new Path2D.Double();
		for (int i = 0; i < 8; i++) {
			double w = i * Math.PI / 4, q = i % 2 == 0 ? r : r * 0.28;
			if (i == 0) p.moveTo(x + Math.sin(w) * q, y - Math.cos(w) * q);
			else p.lineTo(x + Math.sin(w) * q, y - Math.cos(w) * q);
		}
		p.closePath();
		return p;
	}

	static BufferedImage image(int w, int h) {
		return new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
	}

	static Graphics2D graphics(BufferedImage b) {
		Graphics2D g = b.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		return g;
	}

	static Color color(int rgb, float alpha) {
		return new Color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, Math.round(255 * Math.max(0, Math.min(1, alpha))));
	}

	static int mix(int a, int b, double t) {
		t = Math.max(0, Math.min(1, t));
		int r = 0;
		for (int s = 0; s <= 16; s += 8) r |= (int) Math.round((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * t) << s;
		return r;
	}

	static void glow(Graphics2D g, Shape s, int rgb, int size, float strength) {
		for (int i = size; i > 0; i--) {
			g.setColor(color(rgb, strength * 1.6F / size * (1 - i / (size + 1F))));
			g.setStroke(new BasicStroke(i * 2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.draw(s);
		}
	}

	static void lit(Graphics2D g, Shape s, int rgb, int glow, int size) {
		glow(g, s, glow, size, 1);
		g.setColor(color(rgb, 1));
		g.fill(s);
	}

	// ---- noise ----

	static double hash(int x, int y, int seed) {
		int n = x * 374761393 + y * 668265263 + seed * 1274126177;
		n = (n ^ n >>> 13) * 1274126177;
		return ((n ^ n >>> 16) & 0x7FFFFFFF) / (double) Integer.MAX_VALUE;
	}

	/** wrap = number of cells after which the pattern repeats sideways, 0 = never. */
	static double noise(double x, double y, int seed, int wrap) {
		int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
		double fx = x - ix, fy = y - iy;
		fx = fx * fx * (3 - 2 * fx);
		fy = fy * fy * (3 - 2 * fy);
		int x0 = wrap > 0 ? Math.floorMod(ix, wrap) : ix, x1 = wrap > 0 ? Math.floorMod(ix + 1, wrap) : ix + 1;
		double a = hash(x0, iy, seed), b = hash(x1, iy, seed), c = hash(x0, iy + 1, seed), d = hash(x1, iy + 1, seed);
		return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy;
	}

	static double clouds(double x, double y, int seed, int wrap) {
		double v = 0, k = 0.5;
		for (int i = 0; i < 5; i++) {
			v += noise(x, y, seed + i, wrap) * k;
			x *= 2;
			y *= 2;
			wrap *= 2;
			k /= 2;
		}
		return v / 0.97;
	}

	interface Paint2 { int at(int x, int y); }

	static void paint(BufferedImage b, int x0, int y0, int w, int h, Paint2 p) {
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) b.setRGB(x0 + x, y0 + y, 0xFF000000 | p.at(x, y));
	}

	static void stars(Graphics2D g, int w, int h, int n, int rgb, int seed) {
		Random r = new Random(seed);
		for (int i = 0; i < n; i++) {
			double x = r.nextDouble() * w, y = r.nextDouble() * h, s = 0.6 + r.nextDouble() * r.nextDouble() * 1.6;
			g.setColor(color(rgb, 0.35F + 0.6F * r.nextFloat()));
			g.fill(circle(x, y, s));
		}
	}

	/** A round moon with craters. */
	static void moon(Graphics2D g, double x, double y, double r, int bright, int shade, int seed) {
		Shape disc = circle(x, y, r), old = g.getClip();
		g.setPaint(new RadialGradientPaint(new Point2D.Double(x - r * 0.35, y - r * 0.35), (float) (r * 1.5), new float[]{0, 1}, new Color[]{color(bright, 1), color(shade, 1)}));
		g.fill(disc);
		g.clip(disc);
		Random q = new Random(seed);
		for (int i = 0; i < 13; i++) {
			double w = q.nextDouble() * Math.PI * 2, d = Math.sqrt(q.nextDouble()) * r * 0.92, s = r * (0.06 + 0.17 * q.nextDouble());
			double cx = x + Math.cos(w) * d, cy = y + Math.sin(w) * d;
			g.setColor(color(mix(shade, 0, 0.25), 0.45F));
			g.fill(circle(cx, cy, s));
			g.setColor(color(bright, 0.35F));
			g.setStroke(new BasicStroke((float) (r * 0.025)));
			g.draw(circle(cx + s * 0.08, cy + s * 0.08, s));
		}
		g.setClip(old);
	}

	// ---- capes ----

	static final int S = 16;

	/** Layout of the game, 16 times as large: outside at 1,1, inside at 12,1, both 10 x 16. */
	static BufferedImage cape(Look l) {
		BufferedImage out = image(64 * S, 32 * S);
		Graphics2D g = out.createGraphics();
		// Edges, top and bottom.
		g.setColor(color(mix(l.dark, l.line, 0.35), 1));
		g.fillRect(0, 0, 22 * S, 17 * S);
		g.drawImage(front(l), S, S, null);
		BufferedImage back = image(10 * S, 16 * S);
		paint(back, 0, 0, 10 * S, 16 * S, (x, y) -> mix(l.light, l.dark, y / 256.0 * 0.8 + clouds(x / 30.0, y / 30.0, 9, 0) * 0.3));
		g.drawImage(back, 12 * S, S, null);
		return out;
	}

	static BufferedImage front(Look l) {
		if (l.kind == Kind.NEW) return Scenes.front(l);
		int w = 10 * S, h = 16 * S;
		BufferedImage b = image(w, h);
		Graphics2D g = graphics(b);
		double cx = w / 2.0, cy = h * 0.42;
		paint(b, 0, 0, w, h, (x, y) -> {
			double t = y / (double) h, n = clouds(x / 40.0, y / 40.0, 3, 0);
			double d = Math.hypot(x - cx, (y - cy) * 0.9) / h;
			int c = mix(l.light, l.dark, 0.15 + 1.5 * d + (n - 0.5) * 0.7);
			if (l.kind == Kind.NEBULA) {
				double m = clouds(x / 34.0 + 7, y / 34.0 + n * 3, 21, 0);
				c = mix(c, 0xE0409C, Math.max(0, m - 0.48) * 2.4);
				c = mix(c, 0x3A6CFF, Math.max(0, n - 0.55) * 2.6);
			}
			if (l.kind == Kind.AURORA) {
				for (int i = 0; i < 3; i++) {
					double line = h * (0.30 + 0.13 * i) + Math.sin(x / 19.0 + i * 2.1) * 13 + Math.sin(x / 8.0 + i) * 4, up = line - y;
					if (up > -5) {
						double s = up < 0 ? 1 + up / 5 : Math.exp(-up / 42);
						s *= 0.55 + 0.45 * noise(x / 3.0, i * 5, 31, 0);
						c = mix(c, i == 1 ? 0x35D6FF : i == 2 ? 0x8C5CFF : 0x2BFF9C, s * 0.75);
					}
				}
			}
			return c;
		});
		stars(g, w, h, l.kind == Kind.BLOOD ? 25 : 70, l.line, l.kind.ordinal() + 5);
		switch (l.kind) {
			case CRESCENT -> {
				lit(g, crescent(cx, cy, 44), l.line, l.glow, 26);
				g.setColor(color(l.line, 0.9F));
				for (double[] p : new double[][]{{112, 78, 9}, {126, 108, 5}, {95, 92, 4.5}, {36, 190, 5}, {124, 196, 7}, {80, 214, 4}}) lit(g, star(p[0], p[1], p[2]), l.line, l.glow, 6);
			}
			case ECLIPSE -> {
				Random r = new Random(4);
				for (int i = 0; i < 90; i++) {
					double q = r.nextDouble() * Math.PI * 2, len = 50 + r.nextDouble() * r.nextDouble() * 48;
					g.setColor(color(i % 3 == 0 ? l.line : l.glow, 0.10F + 0.16F * r.nextFloat()));
					g.setStroke(new BasicStroke(1 + 3 * r.nextFloat(), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
					g.draw(new Line2D.Double(cx + Math.cos(q) * 38, cy + Math.sin(q) * 38, cx + Math.cos(q) * len, cy + Math.sin(q) * len));
				}
				glow(g, circle(cx, cy, 42), l.glow, 34, 1.5F);
				g.setColor(color(0xFFF0C8, 1));
				g.fill(circle(cx, cy, 43));
				g.setColor(new Color(0x040203));
				g.fill(circle(cx - 1.2, cy + 1.2, 41));
				lit(g, circle(cx + 30, cy - 30, 4.5), 0xFFFFFF, l.line, 16);
			}
			case BLOOD -> {
				glow(g, circle(cx, cy, 46), l.glow, 36, 1.2F);
				moon(g, cx, cy, 47, 0xFF6A50, 0x9C0A18, 8);
				for (int i = 0; i < 5; i++) {
					double y = cy + 6 + i * 13;
					g.setColor(color(l.dark, 0.62F));
					g.fill(new RoundRectangle2D.Double(i % 2 == 0 ? -20 : 40, y, 125 - i * 9, 5, 5, 5));
				}
				int[][] bats = {{38, 196, 15}, {104, 178, 11}, {122, 214, 17}, {70, 222, 9}};
				g.setColor(new Color(0x080002));
				for (int[] p : bats) g.fill(bat(p[0], p[1], p[2]));
			}
			case BLUE -> {
				for (int i = 3; i > 0; i--) {
					g.setColor(color(l.glow, 0.13F));
					g.fill(circle(cx, cy - 8, 44 + i * 13));
				}
				lit(g, crescent(cx, cy - 8, 42), 0xE4F8FF, l.glow, 22);
				for (int i = 0; i < 15; i++) {
					double y = 176 + i * 5.2, half = (12 + 20 * noise(i * 0.9, 3, 77, 0)) * (1 - i / 26.0) + i * 1.6;
					g.setColor(color(i % 3 == 0 ? l.line : l.glow, 0.75F - i * 0.035F));
					g.fill(new RoundRectangle2D.Double(cx - half + 7 * Math.sin(i * 1.7), y, half * 2, 2.4, 2.4, 2.4));
				}
			}
			case NEBULA -> {
				lit(g, crescent(cx, cy, 42), 0xFFF2FF, 0xFF7CE0, 28);
				for (double[] p : new double[][]{{30, 44, 7}, {128, 60, 9}, {118, 176, 8}, {42, 196, 10}, {84, 226, 5}}) lit(g, star(p[0], p[1], p[2]), 0xFFFFFF, l.glow, 8);
			}
			case PHASES -> {
				double[] p = {-0.9, -0.5, 0, 0.5, 0.9};
				for (int i = 0; i < 5; i++) {
					double y = 38 + i * 45, r = i == 2 ? 23 : i % 4 == 0 ? 13 : 18;
					g.setColor(color(0x000000, 0.45F));
					g.fill(circle(cx, y, r));
					g.setColor(color(l.line, 0.35F));
					g.setStroke(new BasicStroke(1.2F));
					g.draw(circle(cx, y, r));
					if (i == 2) {
						glow(g, circle(cx, y, r), l.glow, 16, 1);
						moon(g, cx, y, r, 0xFFFFFF, 0x9AA2B4, 3);
					} else lit(g, phase(cx, y, r, p[i]), l.line, l.glow, 8);
				}
			}
			case AURORA -> {
				lit(g, crescent(112, 46, 19), 0xF2FFFA, l.glow, 14);
				for (int k = 0; k < 2; k++) {
					Path2D m = new Path2D.Double();
					m.moveTo(0, h);
					for (int x = 0; x <= w; x += 4) m.lineTo(x, h - 28 - (1 - k) * 26 - 46 * Math.abs(noise(x / (k == 0 ? 26.0 : 19.0) + k * 9, 0, 55 + k, 0) - 0.2));
					m.lineTo(w, h);
					m.closePath();
					g.setColor(new Color(k == 0 ? 0x06222B : 0x020A10));
					g.fill(m);
				}
			}
			case GOLD -> {
				g.setColor(color(l.line, 0.55F));
				g.setStroke(new BasicStroke(1.4F));
				for (double q : new double[]{58, 66}) g.draw(circle(cx, cy, q));
				for (int i = 0; i < 24; i++) {
					double q = i * Math.PI / 12, a = i % 2 == 0 ? 70 : 60, z = i % 2 == 0 ? 76 : 64;
					g.draw(new Line2D.Double(cx + Math.cos(q) * a, cy + Math.sin(q) * a, cx + Math.cos(q) * z, cy + Math.sin(q) * z));
				}
				Shape c = crescent(cx, cy, 44);
				glow(g, c, l.glow, 22, 1);
				g.setPaint(new LinearGradientPaint(36, 64, 124, 152, new float[]{0, 0.45F, 0.55F, 1}, new Color[]{new Color(0xFFF6CC), new Color(0xE8A92C), new Color(0xFFE48C), new Color(0x9C6410)}));
				g.fill(c);
				lit(g, star(cx + 17, cy - 15, 13), 0xFFF2C0, l.glow, 10);
				for (double[] p : new double[][]{{cx, 196, 9}, {cx - 24, 206, 5}, {cx + 24, 206, 5}, {cx, 222, 5}}) lit(g, star(p[0], p[1], p[2]), l.line, l.glow, 6);
				for (double[] p : new double[][]{{18, 18, 0}, {142, 18, 1}, {142, 238, 2}, {18, 238, 3}}) {
					g.setColor(color(l.line, 0.9F));
					g.fill(moved(crescent(0, 0, 1), p[0], p[1], 8, p[2] * Math.PI / 2));
				}
			}
			case RABBIT -> {
				glow(g, circle(cx, cy, 52), l.glow, 26, 1.2F);
				moon(g, cx, cy, 52, 0xFFF6E2, 0xF2C4DC, 12);
				g.setColor(new Color(0x7A3C84));
				g.fill(rabbit(cx - 2, cy + 6, 32));
				cloud(g, 34, 172, 26, 0xFFD2EC, 0.95F);
				cloud(g, 124, 186, 30, 0xFFE6F6, 0.95F);
				cloud(g, 72, 208, 24, 0xF2B4E0, 0.8F);
				for (double[] p : new double[][]{{26, 34, 7}, {134, 42, 9}, {140, 146, 5}, {22, 132, 5}, {106, 226, 5}}) lit(g, star(p[0], p[1], p[2]), 0xFFFFFF, l.glow, 7);
			}
			case EARTHRISE -> {
				glow(g, circle(cx + 6, cy - 14, 40), l.glow, 26, 1);
				earth(g, cx + 6, cy - 14, 41);
				Path2D ground = new Path2D.Double();
				ground.moveTo(0, h);
				for (int x = 0; x <= w; x += 2) ground.lineTo(x, 176 + Math.pow((x - cx) / 80, 2) * 16 - 5 * noise(x / 13.0, 1, 90, 0));
				ground.lineTo(w, h);
				ground.closePath();
				Shape old = g.getClip();
				g.clip(ground);
				g.setPaint(new GradientPaint(0, 170, new Color(0xE2E4EA), 0, 256, new Color(0x4C5060)));
				g.fillRect(0, 160, w, h);
				Random q = new Random(17);
				for (int i = 0; i < 26; i++) {
					double y = 184 + q.nextDouble() * 70, z = (y - 170) / 85, rx = (4 + q.nextDouble() * 15) * (0.4 + z), x = q.nextDouble() * w;
					g.setColor(color(0x3A3E4C, 0.5F));
					g.fill(oval(x, y, rx, rx * 0.36, 0));
					g.setColor(color(0xFFFFFF, 0.5F));
					g.setStroke(new BasicStroke(1));
					g.draw(oval(x, y + 1, rx, rx * 0.36, 0));
				}
				g.setClip(old);
			}
			case WOLF -> {
				glow(g, circle(cx, cy, 54), l.glow, 32, 1.2F);
				moon(g, cx, cy, 55, 0xF4FFFC, 0x8CC8C4, 21);
				Path2D rock = new Path2D.Double();
				rock.moveTo(0, h);
				double[] p = {0, 178, 18, 170, 40, 160, 66, 156, 98, 157, 108, 164, 104, 178, 118, 190, 114, 210, 132, 226, 160, 236, 160, 256};
				for (int i = 0; i < p.length; i += 2) rock.lineTo(p[i], p[i + 1]);
				rock.closePath();
				g.setColor(new Color(0x01070A));
				g.fill(rock);
				g.fill(wolf(74, 121, 38));
				for (int i = 0; i < 9; i++) {
					double x = 110 + i * 7, y = 246 - (i * 37 % 23), z = 16 + i * 29 % 13;
					Path2D tree = new Path2D.Double();
					for (int k = 0; k < 3; k++) {
						tree.moveTo(x, y - z + k * z * 0.28);
						tree.lineTo(x - 3 - k * 2, y - z * 0.45 + k * z * 0.28);
						tree.lineTo(x + 3 + k * 2, y - z * 0.45 + k * z * 0.28);
						tree.closePath();
					}
					g.fill(tree);
				}
			}
			case FROST -> {
				lit(g, crescent(cx, cy, 45), 0xFFFFFF, l.glow, 26);
				lit(g, flake(cx + 13, cy - 12, 21), 0xFFFFFF, l.glow, 8);
				double[][] p = {{30, 38, 11}, {134, 36, 8}, {24, 178, 9}, {128, 188, 15}, {70, 216, 12}, {142, 140, 6}, {108, 232, 6}, {18, 108, 6}};
				for (double[] q : p) lit(g, flake(q[0], q[1], q[2]), l.line, l.glow, 5);
				g.setColor(color(0xFFFFFF, 0.75F));
				for (int i = 0; i < 20; i++) {
					double x = 6 + i * 8, z = 8 + 20 * noise(i * 0.8, 4, 23, 0);
					Path2D ice = new Path2D.Double();
					ice.moveTo(x - 4, 0);
					ice.lineTo(x + 4, 0);
					ice.lineTo(x, z);
					ice.closePath();
					g.fill(ice);
				}
			}
			case SAKURA -> {
				glow(g, circle(cx + 8, cy - 4, 46), 0xFFC4D8, 28, 1);
				moon(g, cx + 8, cy - 4, 47, 0xFFF8F0, 0xF4B8C8, 9);
				g.setColor(new Color(0x2A1016));
				g.setStroke(new BasicStroke(6, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				g.draw(new CubicCurve2D.Double(-6, 176, 40, 160, 50, 122, 112, 104));
				g.setStroke(new BasicStroke(3, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				g.draw(new QuadCurve2D.Double(46, 146, 82, 150, 104, 136));
				g.draw(new QuadCurve2D.Double(60, 130, 58, 104, 74, 84));
				g.draw(new QuadCurve2D.Double(20, 168, 48, 184, 70, 176));
				double[][] p = {{112, 104, 13}, {96, 114, 10}, {104, 136, 12}, {84, 146, 9}, {74, 84, 12}, {62, 100, 9}, {70, 176, 11}, {46, 178, 9}, {50, 140, 12}, {30, 160, 10}};
				for (double[] q : p) lit(g, blossom(q[0], q[1], q[2], q[0]), q[2] > 10 ? 0xFFE0EA : 0xFFA8C6, l.glow, 5);
				Random q = new Random(31);
				for (int i = 0; i < 22; i++) {
					g.setColor(color(i % 2 == 0 ? 0xFFC0D6 : 0xFF94B8, 0.9F));
					g.fill(oval(12 + q.nextDouble() * 136, 188 + q.nextDouble() * 56, 4.2, 2.2, q.nextDouble() * 3));
				}
			}
			case ORBIT -> {
				g.setStroke(new BasicStroke(1.3F));
				double[][] ring = {{42, 0.2, 7}, {56, 2.4, 5}, {70, 4.1, 8}};
				for (double[] q : ring) {
					g.setColor(color(l.line, 0.6F));
					g.draw(oval(cx, cy, q[0], q[0] * 0.98, 0));
				}
				glow(g, circle(cx, cy, 27), l.glow, 20, 1.2F);
				moon(g, cx, cy, 28, 0xFFFFFF, 0x9C9CD4, 4);
				int[] tint = {0xFF9C6C, 0x7CE0FF, 0xD49CFF};
				for (int i = 0; i < 3; i++) {
					double x = cx + Math.cos(ring[i][1]) * ring[i][0], y = cy + Math.sin(ring[i][1]) * ring[i][0];
					lit(g, circle(x, y, ring[i][2]), tint[i], l.glow, 8);
					g.setColor(color(0, 0.35F));
					Area dark = new Area(circle(x, y, ring[i][2]));
					dark.subtract(new Area(circle(x - 2.5, y - 2.5, ring[i][2])));
					g.fill(dark);
				}
				lit(g, planet(cx + 34, 212, 20), 0xB4B4FF, l.glow, 8);
				lit(g, crescent(38, 218, 10), l.line, l.glow, 8);
			}
			default -> {}
		}
		frame(g, 0, 0, w, h, l, 5);
		return b;
	}

	static void cloud(Graphics2D g, double x, double y, double r, int rgb, float alpha) {
		Area a = new Area(oval(x, y, r, r * 0.3, 0));
		a.add(new Area(circle(x - r * 0.35, y - r * 0.18, r * 0.34)));
		a.add(new Area(circle(x + r * 0.2, y - r * 0.28, r * 0.44)));
		g.setColor(color(rgb, alpha));
		g.fill(a);
	}

	static Shape bat(double x, double y, double r) {
		Path2D p = new Path2D.Double();
		p.moveTo(x, y + r * 0.35);
		for (int s = 1; s >= -1; s -= 2) {
			if (s < 0) p.lineTo(x, y + r * 0.35);
			p.quadTo(x + s * r * 0.35, y + r * 0.05, x + s * r * 0.55, y + r * 0.35);
			p.quadTo(x + s * r * 0.8, y, x + s * r * 1.25, y + r * 0.2);
			p.quadTo(x + s * r * 0.95, y - r * 0.5, x + s * r * 0.3, y - r * 0.2);
			p.lineTo(x + s * r * 0.14, y - r * 0.42);
			p.lineTo(x, y - r * 0.22);
		}
		p.closePath();
		return p;
	}

	/** Shining line along the edge. */
	static void frame(Graphics2D g, int x, int y, int w, int h, Look l, int d) {
		Rectangle2D r = new Rectangle2D.Double(x + d, y + d, w - 2 * d, h - 2 * d);
		Shape old = g.getClip();
		g.clip(new Rectangle(x, y, w, h));
		glow(g, r, l.glow, d * 3, 0.9F);
		g.setColor(color(l.line, 1));
		g.setStroke(new BasicStroke(Math.max(1.5F, d * 0.45F)));
		g.draw(r);
		g.setClip(old);
	}

	// ---- bandanas ----

	/** 1024 x 128. Upper half: band around the head, 256 per side (front is the second). Lower half: ribbon, plate, knot. */
	static BufferedImage bandana(Look l) {
		BufferedImage b = image(1024, 128);
		Graphics2D g = graphics(b);
		paint(b, 0, 0, 1024, 64, (x, y) -> {
			double n = clouds(x / 64.0, y / 40.0, 12, 16);
			int c = mix(l.light, l.dark, 0.1 + Math.abs(y - 32) / 40.0 + (n - 0.5) * 0.8);
			if (l.kind == Kind.NEBULA) c = mix(c, 0xE0409C, Math.max(0, n - 0.5) * 2.2);
			if (l.kind == Kind.NEW) switch (l.id.hashCode() >>> 4 & 3) {
				case 0 -> c = mix(c, l.glow, Math.max(0, n - 0.48) * 1.5);
				case 1 -> c = mix(c, l.glow, Math.floorMod(x + y, 32) < 5 ? 0.32 : 0);
				case 2 -> c = mix(c, l.glow, 0.42 * Math.exp(-Math.pow((y - 32 - 9 * Math.sin(x / 128.0 * Math.PI * 2)) / 4, 2)));
				default -> c = mix(c, l.glow, Math.abs(Math.floorMod(x, 32) - 16) + Math.abs(Math.floorMod(y, 32) - 16) < 4 ? 0.4 : 0);
			}
			if (l.kind == Kind.AURORA) c = mix(c, x % 1024 / 512 == 0 ? 0x2BFF9C : 0x35D6FF, Math.max(0, clouds(x / 16.0, y / 90.0, 14, 64) - 0.45) * 1.8);
			return c;
		});
		g.setClip(0, 0, 1024, 64);
		for (int i = 0; i < 16; i++) {
			double x = 32 + i * 64, y = 32;
			boolean plate = i == 5 || i == 6;
			if (plate) continue;
			if (l.kind == Kind.PHASES) {
				double p = (i % 5 - 2) * 0.45;
				lit(g, phase(x, y, 13, p), l.line, l.glow, 7);
			} else if (i % 2 == 0) lit(g, l.kind == Kind.ECLIPSE ? new Area(circle(x, y, 12)) {{ subtract(new Area(circle(x - 1.5, y + 1.5, 9.5))); }} : motif(l, x, y, 14), l.line, l.glow, 8);
			else if (l.kind == Kind.NEW) lit(g, second(l, x, y, 10), l.line, l.glow, 6);
			else lit(g, star(x, y, l.kind == Kind.BLOOD ? 6 : 8), l.line, l.glow, 6);
		}
		for (int y : new int[]{5, 58}) {
			Shape line = new Rectangle2D.Double(-40, y, 1110, 1.5);
			lit(g, line, l.line, l.glow, 8);
			int edge = l.id.hashCode() >>> 7 & 3;
			if (l.kind == Kind.NEW && edge > 0) for (int x = 8; x < 1024; x += 16) {
				double in = y == 5 ? 11 : 53.5;
				if (edge == 1) lit(g, circle(x, in, 1.8), l.line, l.glow, 3);
				if (edge == 2) lit(g, Symbols.poly(x - 6, y == 5 ? 6 : 58, x + 6, y == 5 ? 6 : 58, x, y == 5 ? 13 : 51), mix(l.glow, l.line, 0.4), l.glow, 2);
				if (edge == 3) lit(g, new Rectangle2D.Double(x - 5, in - 0.7, 10, 1.4), l.line, l.glow, 3);
			}
		}
		g.setClip(null);
		// Ribbon.
		paint(b, 0, 64, 288, 64, (x, y) -> mix(l.light, l.dark, 0.2 + x / 420.0 + (clouds(x / 40.0, y / 40.0, 15, 0) - 0.5) * 0.7));
		frame(g, 0, 64, 288, 64, l, 5);
		for (int i = 0; i < 4; i++) lit(g, i % 2 == 0 ? motif(l, 52 + i * 62, 96, 13) : l.kind == Kind.NEW ? second(l, 52 + i * 62, 96, 9) : star(52 + i * 62, 96, 8), l.line, l.glow, 7);
		// Plate with the logo.
		paint(b, 512, 64, 64, 64, (x, y) -> mix(mix(l.light, 0x40444E, 0.25), l.dark, Math.hypot(x - 32, y - 32) / 42));
		if (l.kind == Kind.NEW) {
			int look = l.id.hashCode() >>> 2 & 3;
			if (look == 0 && !l.design.symbol.equals("crescent")) {
				glow(g, circle(544, 96, 21), l.glow, 8, 1);
				moon(g, 544, 96, 22, 0xFFFFFF, mix(l.line, l.glow, 0.4), 40);
				g.setColor(color(mix(l.dark, 0, 0.3), 1));
				g.fill(motif(l, 544, 96, 16));
			} else {
				if (look == 1) lit(g, Symbols.ring(544, 96, 24, 1.6), l.line, l.glow, 4);
				Scenes.solid(g, new Area(motif(l, 544, 96, look == 1 ? 17 : 21)), l, 9);
			}
		} else if (l.kind == Kind.ECLIPSE) {
			glow(g, circle(544, 96, 16), l.glow, 12, 1.4F);
			g.setColor(color(0xFFE2A0, 1));
			g.fill(circle(544, 96, 17));
			g.setColor(new Color(0x040203));
			g.fill(circle(543, 97, 15.4));
		} else if (l.kind == Kind.PHASES) {
			glow(g, circle(544, 96, 17), l.glow, 9, 1);
			moon(g, 544, 96, 17, 0xFFFFFF, 0x9AA2B4, 3);
		} else if (l.kind == Kind.EARTHRISE) {
			glow(g, circle(544, 96, 18), l.glow, 9, 1);
			earth(g, 544, 96, 19);
		} else if (l.kind == Kind.RABBIT || l.kind == Kind.WOLF) {
			glow(g, circle(544, 96, 20), l.glow, 8, 1);
			moon(g, 544, 96, 21, 0xFFFFFF, l.line, 40);
			g.setColor(color(mix(l.dark, l.light, 0.3), 1));
			g.fill(motif(l, 544, 97, 14));
		} else if (l.kind == Kind.FROST || l.kind == Kind.SAKURA || l.kind == Kind.ORBIT) lit(g, motif(l, 544, 96, 19), l.line, l.glow, 8);
		else lit(g, crescent(544, 96, 18), l.line, l.glow, 10);
		frame(g, 512, 64, 64, 64, l, 4);
		// Knot.
		paint(b, 640, 64, 64, 64, (x, y) -> mix(l.light, l.dark, 0.2 + Math.abs(Math.sin((x + y) / 9.0)) * 0.7));
		frame(g, 640, 64, 64, 64, l, 5);
		return b;
	}

	/** Small symbol between the large ones. */
	static Shape second(Look l, double x, double y, double r) {
		return switch (l.design.second) {
			case "star" -> star(x, y, r);
			case "dot" -> circle(x, y, r * 0.32);
			default -> Symbols.at(Symbols.get(l.design.second), x, y, r, 0);
		};
	}

	// ---- halos ----

	/** 512 x 64, repeats sideways. */
	static BufferedImage halo(Look l) {
		BufferedImage b = image(512, 64);
		paint(b, 0, 0, 512, 64, (x, y) -> {
			double n = clouds(x / 32.0, y / 26.0, 40, 16), m = clouds(x / 16.0 + n * 2, y / 20.0, 47, 32), edge = Math.abs(y - 31.5) / 32;
			int c = switch (l.kind) {
				case CRESCENT -> mix(0xFFFFFF, 0x9CA4BC, (n - 0.3) * 1.5);
				case PHASES -> mix(0x3A3E4A, 0x12141A, n);
				case BLOOD -> mix(0xC01020, 0x2A0206, (n - 0.25) * 1.6);
				case GOLD -> mix(0xFFE08A, 0xA8700E, (n - 0.25) * 1.7);
				case RABBIT -> mix(0xFFC4E8, 0xA45CB4, (n - 0.25) * 1.6);
				case EARTHRISE -> m > 0.52 ? mix(0x2F8A4A, 0xA88C4E, (m - 0.52) * 6) : mix(0x0C3C9C, 0x2A86E0, n * 1.3);
				case FROST -> mix(0xF4FCFF, 0x6CB4E0, (n - 0.25) * 1.6);
				case SAKURA -> mix(0xFFB4CC, 0xA83C6C, (n - 0.25) * 1.5);
				case BLUE -> mix(0x1C6CE0, 0x041438, (n - 0.25) * 1.6);
				case NEW -> switch (l.id.hashCode() >>> 3 & 3) {
					// Shining metal, colored stone, dark with light veins, or two colors that take turns.
					case 0 -> mix(mix(l.line, 0xFFFFFF, 0.2), l.glow, (n - 0.2) * 1.5);
					case 1 -> mix(l.glow, mix(l.glow, l.dark, 0.85), (n - 0.25) * 1.6);
					case 2 -> mix(mix(l.light, l.dark, n * 1.1), l.glow, Math.pow(1 - Math.min(1, Math.abs(m - 0.5) * 7), 2));
					default -> mix(mix(l.light, l.dark, n), l.glow, 0.5 + 0.5 * Math.sin(x / 512.0 * Math.PI * 8));
				};
				default -> mix(l.light, l.dark, n * 1.2);
			};
			if (l.kind == Kind.NEBULA) c = mix(mix(c, 0xC03CFF, Math.max(0, n - 0.35) * 1.7), 0xFF5CC0, Math.max(0, m - 0.55) * 2.5);
			if (l.kind == Kind.AURORA) c = mix(c, mix(0x2BFF9C, 0x5C7CFF, 0.5 + 0.5 * Math.sin(x / 512.0 * Math.PI * 4)), 0.25 + 0.75 * noise(x / 8.0, 0, 50, 64));
			if (l.kind == Kind.ECLIPSE) c = mix(c, 0xFFB040, Math.pow(edge, 5) * 1.2);
			return mix(c, l.line, Math.pow(edge, 9) * 1.3);
		});
		Graphics2D g = graphics(b);
		if (l.kind == Kind.PHASES) for (int i = 0; i < 8; i++) lit(g, phase(32 + i * 64, 32, 15, i == 4 ? 0 : (i - 4) * 0.24), l.line, l.glow, 8);
		if (l.kind != Kind.CRESCENT && l.kind != Kind.PHASES && l.kind != Kind.GOLD) {
			stars(g, 512, 64, 60, l.line, 70 + l.kind.ordinal());
			for (int i = 0; i < 16; i++) {
				Shape a = i % 2 == 0 ? motif(l, 16 + i * 32, 32, l.kind == Kind.NEW ? 17 : 14) : l.kind == Kind.NEW ? second(l, 16 + i * 32, 32, 11) : star(16 + i * 32, 32, 8);
				// Bright metal needs dark symbols.
				if (l.kind == Kind.NEW && (l.id.hashCode() >>> 3 & 3) == 0) {
					g.setColor(color(mix(l.dark, l.light, 0.3), 0.92F));
					g.fill(a);
				} else lit(g, a, l.line, l.kind == Kind.NEW ? l.dark : l.glow, 8);
			}
		}
		if (l.kind == Kind.CRESCENT) {
			Random r = new Random(6);
			for (int i = 0; i < 40; i++) {
				double x = 12 + r.nextDouble() * 488, y = 10 + r.nextDouble() * 44, s = 2 + r.nextDouble() * 7;
				g.setColor(color(0x5C6480, 0.35F));
				g.fill(circle(x, y, s));
				g.setColor(color(0xFFFFFF, 0.6F));
				g.setStroke(new BasicStroke(1));
				g.draw(circle(x + 0.8, y + 0.8, s));
			}
		}
		return b;
	}
}
