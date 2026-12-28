package dev.texturestyles;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;

/**
 * Pictures behind the menu: some that come with the mod and those of the player. Their bright parts are always darkened,
 * so that the text on top can be read with any picture.
 */
public final class Backgrounds {
	public static final Path DIR = Styles.DIR.resolve("backgrounds");
	private static final String[] READY = {"moonlight", "nebula", "aurora", "eclipse", "ocean", "sakura", "forest", "city", "galaxy", "retro", "crystal", "moon"};
	/** How bright pictures may get, so that the text stays readable. */
	private static final float LIGHT = 0.5F;
	private static final int MAX_W = 1920, MAX_H = 1080, THUMB_W = 192, THUMB_H = 108;
	private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Eclipse Styles backgrounds");
		t.setDaemon(true);
		return t;
	});

	/** Own pictures have the name of their file as id. */
	record Entry(String id, Component name, boolean own) {}

	private static Picture picture;
	/** What was asked for last, and which picture was read last without changes. */
	private static String wanted = "";
	private static volatile int job;
	private static String sourceId;
	private static BufferedImage source;

	private static final Map<String, Picture> THUMBS = new HashMap<>();
	private static int thumbJob;

	private Backgrounds() {}

	/** Texture with smooth edges between the pixels. */
	private static final class Picture extends DynamicTexture {
		final int w, h;

		Picture(NativeImage image) {
			super(() -> "Eclipse Styles background", image);
			w = image.getWidth();
			h = image.getHeight();
		}

		@Override
		public GpuSampler getSampler() {
			return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		}
	}

	// ---- list ----

	static List<Entry> list() {
		List<Entry> all = new ArrayList<>();
		if (Files.isDirectory(DIR)) {
			try (var files = Files.list(DIR)) {
				files.filter(Files::isRegularFile).filter(p -> readable(p)).sorted().forEach(p -> all.add(new Entry("own/" + p.getFileName(), Component.literal(p.getFileName().toString().replaceFirst("\\.[^.]+$", "")), true)));
			} catch (IOException e) {
				TextureStyles.LOG.warn("Could not list {}", DIR, e);
			}
		}
		for (String id : READY) all.add(new Entry(id, UiScreen.tr("wall." + id), false));
		return all;
	}

	static boolean readable(Path p) {
		return p.toString().toLowerCase(Locale.ROOT).matches(".*\\.(png|jpe?g|gif|bmp)");
	}

	// ---- in the menu ----

	/** True while a picture is shown. */
	static boolean active() {
		return picture != null;
	}

	/** Called every frame of the menu; loads another picture if the settings have changed. */
	static void update() {
		String id = Config.background(), now = id.isEmpty() ? "" : id + "|" + Config.backgroundBlur();
		if (now.equals(wanted)) return;
		wanted = now;
		int mine = ++job;
		if (id.isEmpty()) {
			show(null);
			return;
		}
		float blur = Config.backgroundBlur() / 100;
		WORKER.execute(() -> {
			if (mine != job) return;
			NativeImage out = null;
			try {
				if (!id.equals(sourceId)) {
					source = read(id);
					sourceId = id;
				}
				out = finish(source, LIGHT, blur);
			} catch (Exception e) {
				sourceId = null;
				TextureStyles.LOG.warn("Could not read the background {}", id, e);
			}
			NativeImage ready = out;
			Minecraft.getInstance().execute(() -> {
				if (mine == job) show(ready == null ? null : new Picture(ready));
				else if (ready != null) ready.close();
			});
		});
	}

	private static void show(Picture next) {
		if (picture != null) picture.close();
		picture = next;
	}

	/** Fills the menu window, without stretching the picture. */
	static void draw(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int alpha) {
		draw(g, picture, x, y, w, h, r, alpha);
	}

	private static void draw(GuiGraphicsExtractor g, Picture p, float x, float y, float w, float h, float r, int alpha) {
		float have = p.w / (float) p.h, need = w / h, u = have > need ? need / have : 1, v = have > need ? 1 : have / need;
		Shapes.picture(g, x, y, w, h, r, 0.5F - u / 2, 0.5F - v / 2, 0.5F + u / 2, 0.5F + v / 2, alpha << 24 | 0xFFFFFF, p);
	}

	/** Small picture for the settings. Returns false while it is loading. */
	static boolean thumb(GuiGraphicsExtractor g, String id, float x, float y, float w, float h) {
		if (!THUMBS.containsKey(id)) {
			THUMBS.put(id, null);
			int mine = thumbJob;
			WORKER.execute(() -> {
				try {
					NativeImage out = image(scale(read(id), THUMB_W, THUMB_H, true));
					Minecraft.getInstance().execute(() -> {
						if (mine == thumbJob) THUMBS.put(id, new Picture(out));
						else out.close();
					});
				} catch (Exception e) {
					TextureStyles.LOG.warn("Could not read the background {}", id, e);
				}
			});
		}
		Picture p = THUMBS.get(id);
		if (p == null) return false;
		draw(g, p, x, y, w, h, 4, 255);
		return true;
	}

	static void closeThumbs() {
		thumbJob++;
		THUMBS.values().forEach(p -> {
			if (p != null) p.close();
		});
		THUMBS.clear();
	}

	// ---- own pictures ----

	/** Copies a picture into the folder of the mod. done gets its id, or null if it cannot be read. */
	static void add(Path file, Consumer<String> done) {
		WORKER.execute(() -> {
			String id = null;
			try {
				BufferedImage b = read(file);
				Files.createDirectories(DIR);
				String name = file.getFileName().toString().replaceFirst("\\.[^.]+$", "").replaceAll("[^\\p{L}\\p{N} _.-]", "_").strip();
				if (name.isEmpty() || name.startsWith(".")) name = "picture";
				if (name.length() > 40) name = name.substring(0, 40).strip();
				Path to = DIR.resolve(name + ".jpg");
				for (int i = 2; Files.exists(to); i++) to = DIR.resolve(name + " " + i + ".jpg");
				write(b, to);
				id = "own/" + to.getFileName();
			} catch (Exception e) {
				TextureStyles.LOG.warn("Could not add the background {}", file, e);
			}
			String result = id;
			Minecraft.getInstance().execute(() -> done.accept(result));
		});
	}

	static void remove(Entry e) {
		if (!e.own) return;
		if (Config.background().equals(e.id)) Config.background("");
		try {
			Files.deleteIfExists(DIR.resolve(e.id.substring(4)));
		} catch (IOException x) {
			TextureStyles.LOG.warn("Could not remove {}", e.id, x);
		}
		Picture p = THUMBS.remove(e.id);
		if (p != null) p.close();
	}

	private static void write(BufferedImage b, Path to) throws IOException {
		ImageWriter w = ImageIO.getImageWritersByFormatName("jpg").next();
		ImageWriteParam p = w.getDefaultWriteParam();
		p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
		p.setCompressionQuality(0.92F);
		try (var out = ImageIO.createImageOutputStream(to.toFile())) {
			w.setOutput(out);
			w.write(null, new IIOImage(b, null, null), p);
		} finally {
			w.dispose();
		}
	}

	// ---- pixels ----

	private static BufferedImage read(String id) throws IOException {
		if (id.startsWith("own/")) {
			Path file = DIR.resolve(id.substring(4)).normalize();
			if (!DIR.normalize().equals(file.getParent())) throw new IOException("Not in the folder: " + id);
			return read(file);
		}
		try (InputStream in = Backgrounds.class.getResourceAsStream("/assets/texturestyles/walls/" + id + ".jpg")) {
			if (in == null) throw new IOException("No background " + id);
			return read(ImageIO.createImageInputStream(in));
		}
	}

	private static BufferedImage read(Path file) throws IOException {
		return read(ImageIO.createImageInputStream(file.toFile()));
	}

	/** At most Full HD, on black where the picture is see-through. */
	private static BufferedImage read(ImageInputStream from) throws IOException {
		if (from == null) throw new IOException("Cannot open the picture");
		try (from) {
			var readers = ImageIO.getImageReaders(from);
			if (!readers.hasNext()) throw new IOException("Not a picture");
			ImageReader r = readers.next();
			try {
				r.setInput(from, true, true);
				ImageReadParam p = r.getDefaultReadParam();
				// Huge pictures are not read completely, that would need too much memory.
				int skip = Math.max(1, Math.min(r.getWidth(0) / (2 * MAX_W), r.getHeight(0) / (2 * MAX_H)));
				skip = Math.max(skip, Math.max(r.getWidth(0), r.getHeight(0)) / 8192);
				p.setSourceSubsampling(skip, skip, 0, 0);
				return scale(r.read(0, p), MAX_W, MAX_H, true);
			} finally {
				r.dispose();
			}
		}
	}

	/** Makes a picture smaller, never larger. cover: it still fills the area, otherwise it fits inside. */
	private static BufferedImage scale(BufferedImage b, int w, int h, boolean cover) {
		double kx = w / (double) b.getWidth(), ky = h / (double) b.getHeight(), k = Math.min(1, cover ? Math.max(kx, ky) : Math.min(kx, ky));
		int tw = Math.max(1, (int) Math.round(b.getWidth() * k)), th = Math.max(1, (int) Math.round(b.getHeight() * k));
		// Very long pictures would stay very long.
		if (cover) {
			tw = Math.min(tw, w * 3);
			th = Math.min(th, h * 3);
		}
		BufferedImage now = b;
		int cw = b.getWidth(), ch = b.getHeight();
		do {
			// In steps, because otherwise pixels would be left out.
			cw = Math.max(tw, cw / 2);
			ch = Math.max(th, ch / 2);
			BufferedImage next = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_RGB);
			Graphics2D g = next.createGraphics();
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.drawImage(now, 0, 0, cw, ch, null);
			g.dispose();
			now = next;
		} while (cw > tw || ch > th);
		return now;
	}

	/** Darkens bright parts and makes the picture blurry if that is wanted. */
	private static NativeImage finish(BufferedImage b, float light, float blur) {
		if (blur > 0) {
			b = scale(b, 640, 360, true);
			int w = b.getWidth(), h = b.getHeight(), r = Math.max(1, Math.round(blur * 16));
			int[] px = b.getRGB(0, 0, w, h, null, 0, w), other = new int[px.length];
			for (int i = 0; i < 3; i++) {
				blur(px, other, w, h, r);
				blur(other, px, h, w, r);
			}
			b = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
			b.setRGB(0, 0, w, h, px, 0, w);
		}
		int w = b.getWidth(), h = b.getHeight();
		int[] px = b.getRGB(0, 0, w, h, null, 0, w);
		float limit = limit(light);
		for (int i = 0; i < px.length; i++) px[i] = darken(px[i], limit);
		b.setRGB(0, 0, w, h, px, 0, w);
		return image(b);
	}

	/** Brightness that no pixel reaches, 1 = white. */
	static float limit(float light) {
		return 0.12F + 0.36F * light;
	}

	/** Dark colors nearly stay as they are, bright ones come close to the limit but keep their color. */
	static int darken(int c, float limit) {
		int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
		float l = (Math.max(r, Math.max(g, b)) * 0.5F + (r * 0.3F + g * 0.59F + b * 0.11F) * 0.5F) / 255;
		if (l <= 0) return 0xFF000000;
		float k = (float) (limit * (1 - Math.exp(-l / limit))) / l;
		return Recolor.pack(255, r * k, g * k, b * k);
	}

	/** Mean of the neighbors to the left and right. The result is turned, so doing it twice blurs both directions. */
	private static void blur(int[] from, int[] to, int w, int h, int r) {
		int n = 2 * r + 1;
		for (int y = 0; y < h; y++) {
			int red = 0, green = 0, blue = 0;
			for (int i = -r; i <= r; i++) {
				int c = from[y * w + Math.clamp(i, 0, w - 1)];
				red += c >> 16 & 255;
				green += c >> 8 & 255;
				blue += c & 255;
			}
			for (int x = 0; x < w; x++) {
				to[x * h + y] = 0xFF000000 | red / n << 16 | green / n << 8 | blue / n;
				int out = from[y * w + Math.max(0, x - r)], in = from[y * w + Math.min(w - 1, x + r + 1)];
				red += (in >> 16 & 255) - (out >> 16 & 255);
				green += (in >> 8 & 255) - (out >> 8 & 255);
				blue += (in & 255) - (out & 255);
			}
		}
	}

	private static NativeImage image(BufferedImage b) {
		int w = b.getWidth(), h = b.getHeight();
		int[] px = b.getRGB(0, 0, w, h, null, 0, w);
		NativeImage out = new NativeImage(w, h, false);
		for (int i = 0; i < px.length; i++) out.setPixel(i % w, i / w, px[i] | 0xFF000000);
		return out;
	}
}
