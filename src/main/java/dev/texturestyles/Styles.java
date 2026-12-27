package dev.texturestyles;

import com.mojang.blaze3d.platform.NativeImage;
import dev.texturestyles.Style.Effect;
import dev.texturestyles.Style.Img;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Built-in styles plus the player's own ones from config/texture-styles. */
public final class Styles {
	public static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("texture-styles");
	public static final Style DEFAULT = new Style("default", tr("style.default"), Effect.NONE, -1, -1, Map.of());

	private static final Object[][] COLORS = {
		{"white", 0xFFFFFF}, {"silver", 0xB4BCC8}, {"black", 0x2A2A32}, {"red", 0xFF2A2A}, {"crimson", 0xA80F2E},
		{"orange", 0xFF8A1E}, {"gold", 0xFFC933}, {"yellow", 0xFFF04A}, {"lime", 0x9BFF3C}, {"green", 0x2BD44A},
		{"mint", 0x7CFFCB}, {"cyan", 0x2CF0F0}, {"ice", 0xA6DCFF}, {"blue", 0x2F6BFF}, {"navy", 0x243C9C},
		{"purple", 0x9A3CFF}, {"magenta", 0xFF3CE0}, {"pink", 0xFF9AD0}
	};
	private static final Object[][] GRADIENTS = {
		{"sunset", 0xFFB03A, 0xE0218A}, {"ocean", 0x5CF2E3, 0x1C4FD8}, {"aurora", 0x6BFFB0, 0x7A3CFF}, {"candy", 0xFFB3E6, 0x7FD6FF},
		{"galaxy", 0xC45CFF, 0x1B1464}, {"toxic", 0xE8FF3C, 0x118A3A}, {"lava", 0xFFE14A, 0xB3150A}, {"frost", 0xFFFFFF, 0x4FA8FF},
		{"rose", 0xFFD9E0, 0xB03060}, {"midnight", 0x5A6CFF, 0x0B0B22}, {"peach", 0xFFE0B5, 0xFF6F61}, {"emerald", 0xB8FFD0, 0x007A4D}
	};
	private static final List<Style> ONE_ZONE = build(false), TWO_ZONES = build(true);
	private static final List<Style> SKIES = ONE_ZONE.stream().filter(s -> s.effect() == Effect.COLOR || s.effect() == Effect.GRADIENT || s.effect() == Effect.RAINBOW).toList();
	private static final Map<String, List<Style>> CUSTOM = new ConcurrentHashMap<>();
	private static final int MAX_SIZE = 8192;

	private static MutableComponent tr(String key, Object... args) {
		return Component.translatable("texturestyles." + key, args);
	}

	private static List<Style> build(boolean two) {
		List<Style> out = new ArrayList<>();
		for (Object[] c : COLORS) {
			int rgb = (int) c[1];
			out.add(new Style("full_" + c[0], tr("color." + c[0]), Effect.COLOR, rgb, rgb, Map.of()));
		}
		for (Effect e : new Effect[]{Effect.RAINBOW, Effect.GRAY, Effect.INVERT, Effect.VIVID, Effect.DARK, Effect.PASTEL, Effect.CLEAN}) {
			String n = e.name().toLowerCase(java.util.Locale.ROOT);
			out.add(new Style(n, tr("style." + n), e, -1, -1, Map.of()));
		}
		for (Object[] g : GRADIENTS) {
			out.add(new Style("gradient_" + g[0], tr("gradient." + g[0]), Effect.GRADIENT, (int) g[1], (int) g[2], Map.of()));
		}
		if (two) {
			// {name, frame color or -1 for original}; the core gets the color.
			for (Object[] k : new Object[][]{{"core", -1}, {"black", 0x2A2A32}, {"white", 0xFFFFFF}}) {
				for (Object[] c : COLORS) {
					if (k[0].equals(c[0])) continue;
					out.add(new Style(k[0] + "_" + c[0], tr("mix." + k[0], tr("color." + c[0])), Effect.COLOR, (int) k[1], (int) c[1], Map.of()));
				}
			}
			for (Object[] c : COLORS) {
				out.add(new Style("frame_" + c[0], tr("mix.frame", tr("color." + c[0])), Effect.COLOR, (int) c[1], -1, Map.of()));
			}
		}
		return List.copyOf(out);
	}

	private static final Map<String, Map<String, Style>> BY_ID = new ConcurrentHashMap<>();

	private static Map<String, Style> byId(Target t) {
		return BY_ID.computeIfAbsent(t.id, k -> {
			Map<String, Style> out = new LinkedHashMap<>();
			out.put(DEFAULT.id(), DEFAULT);
			for (List<Style> list : List.of(custom(t), JarPacks.styles(t), Collection.styles(t), builtIn(t))) for (Style s : list) out.put(s.id(), s);
			return java.util.Collections.unmodifiableMap(out);
		});
	}

	private static List<Style> builtIn(Target t) {
		if (t.shape == Target.Shape.FONT) return Fonts.builtIn();
		if (t.shape == Target.Shape.SKY) return SKIES;
		return t.twoZones() ? TWO_ZONES : ONE_ZONE;
	}

	/** Default first, then own styles, then the collection, then the built-in ones. */
	public static java.util.Collection<Style> forTarget(Target t) {
		return byId(t).values();
	}

	public static Style find(Target t, String id) {
		return id == null ? DEFAULT : byId(t).getOrDefault(id, DEFAULT);
	}

	/** Reads config/texture-styles/&lt;target&gt;/&lt;style name&gt;/*.png */
	public static void reloadCustom() {
		for (Target t : Target.ALL) {
			Path dir = DIR.resolve(t.id);
			List<Style> list = new ArrayList<>();
			try {
				Files.createDirectories(dir);
				try (Stream<Path> s = Files.list(dir)) {
					for (Path p : s.filter(Files::isDirectory).sorted().toList()) {
						Map<String, Img> images = new HashMap<>();
						if (t.shape == Target.Shape.FONT && Files.isRegularFile(p.resolve(Fonts.OWN_FILE))) {
							list.add(Fonts.own(p.getFileName().toString(), p.resolve(Fonts.OWN_FILE)));
							continue;
						}
						if (t.shape == Target.Shape.SKY) {
							String sky = p.getFileName().toString();
							if (Files.isRegularFile(p.resolve(Sky.FILE))) list.add(new Style("own/" + sky, Component.literal(sky), Effect.IMAGES, -1, -1, new Disk(p)));
							continue;
						}
						for (Tex tex : t.textures) {
							Path file = p.resolve(tex.file());
							if (Files.isRegularFile(file)) {
								Img img = read(file);
								if (img != null) images.put(tex.file(), img);
							}
						}
						String name = p.getFileName().toString();
						Map<String, String> models = new HashMap<>();
						if (t.shape == Target.Shape.SHIELD) {
							for (String file : ShieldPose.FILES) {
								Path model = p.resolve(file);
								if (Files.isRegularFile(model) && Files.size(model) <= ShieldPose.MAX_BYTES) models.put(file, Files.readString(model));
							}
						}
						if (!images.isEmpty() || !models.isEmpty()) list.add(new Style("own/" + name, Component.literal(name), Effect.IMAGES, -1, -1, Map.copyOf(images), Map.copyOf(models)));
					}
				}
			} catch (Exception e) {
				TextureStyles.LOG.warn("Could not read own styles in {}", dir, e);
			}
			CUSTOM.put(t.id, list);
		}
		BY_ID.clear();
	}

	/** Skies are large, so they are only read when needed. */
	private static final class Disk extends java.util.AbstractMap<String, Img> {
		private final Path dir;

		Disk(Path dir) {
			this.dir = dir;
		}

		@Override
		public Img get(Object file) {
			Path p = dir.resolve((String) file);
			return Files.isRegularFile(p) ? read(p) : null;
		}

		@Override
		public boolean containsKey(Object file) {
			return Files.isRegularFile(dir.resolve((String) file));
		}

		@Override
		public java.util.Set<Entry<String, Img>> entrySet() {
			Map<String, Img> all = new HashMap<>();
			for (String f : List.of(Sky.FILE, Sky.PREVIEW)) if (containsKey(f)) all.put(f, get(f));
			return all.entrySet();
		}
	}

	private static Img read(Path file) {
		try (InputStream in = Files.newInputStream(file)) {
			return read(in);
		} catch (Exception e) {
			TextureStyles.LOG.warn("Could not read texture {}", file, e);
			return null;
		}
	}

	public static Img read(InputStream stream) throws IOException {
		java.io.BufferedInputStream in = new java.io.BufferedInputStream(stream);
		in.mark(4);
		int first = in.read();
		in.reset();
		if (first == 0xFF) {
			// The skies of the collection are JPEG files, because PNG would be ten times as large.
			java.awt.image.BufferedImage jpeg = javax.imageio.ImageIO.read(in);
			if (jpeg == null) throw new IOException("Unreadable JPEG");
			int w = jpeg.getWidth(), h = jpeg.getHeight();
			return new Img(w, h, jpeg.getRGB(0, 0, w, h, null, 0, w));
		}
		try (NativeImage img = NativeImage.read(in)) {
			if (img.getWidth() > MAX_SIZE || img.getHeight() > MAX_SIZE * 4) throw new IOException("Image is too large");
			return new Img(img.getWidth(), img.getHeight(), img.getPixels());
		}
	}

	public static byte[] png(Img img) throws IOException {
		java.awt.image.BufferedImage b = new java.awt.image.BufferedImage(img.w(), img.h(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
		b.setRGB(0, 0, img.w(), img.h(), img.px(), 0, img.w());
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		javax.imageio.ImageIO.write(b, "png", out);
		return out.toByteArray();
	}

	/** Only the player's own styles. */
	public static List<Style> custom(Target t) {
		return CUSTOM.getOrDefault(t.id, List.of());
	}

	/** Turns any text into a safe folder name. */
	public static String cleanName(String name) {
		String s = name.replaceAll("\u00A7.", "").replaceAll("[^\\p{L}\\p{N} ._+()-]", "").trim();
		s = s.replaceAll("^[. ]+|[. ]+$", "");
		if (s.length() > 40) s = s.substring(0, 40).trim();
		return s.isEmpty() ? "Style" : s;
	}

	/** Saves images as an own style and returns its id. */
	public static String save(Target t, String name, Map<String, Img> images, boolean overwrite) throws IOException {
		return save(t, name, images, Map.of(), overwrite);
	}

	public static String save(Target t, String name, Map<String, Img> images, Map<String, String> models, boolean overwrite) throws IOException {
		String base = cleanName(name), use = base;
		for (int i = 2; !overwrite && Files.exists(DIR.resolve(t.id).resolve(use)); i++) use = base + " " + i;
		Path dir = Files.createDirectories(DIR.resolve(t.id).resolve(use));
		for (Map.Entry<String, Img> e : images.entrySet()) {
			Img img = e.getValue();
			try (NativeImage out = new NativeImage(img.w(), img.h(), false)) {
				for (int i = 0; i < img.px().length; i++) out.setPixel(i % img.w(), i / img.w(), img.px()[i]);
				out.writeToFile(dir.resolve(e.getKey()));
			}
		}
		for (Map.Entry<String, String> e : models.entrySet()) Files.writeString(dir.resolve(e.getKey()), e.getValue());
		return "own/" + use;
	}

	/** Moves an own style into the _trash folder, so that nothing is lost by a wrong click. */
	public static void remove(Target t, Style s) throws IOException {
		String name = s.id().substring("own/".length());
		Path trash = Files.createDirectories(DIR.resolve("_trash"));
		Files.move(DIR.resolve(t.id).resolve(name), trash.resolve(t.id + "_" + name + "_" + System.currentTimeMillis()));
	}
}