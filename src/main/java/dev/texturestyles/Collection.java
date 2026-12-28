package dev.texturestyles;

import dev.texturestyles.Style.Effect;
import dev.texturestyles.Style.Img;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipFile;
import net.minecraft.network.chat.Component;

/**
 * The player's sorted texture collection: config/texture-styles/collection.zip with target/style name/file.png.
 * It can hold thousands of pictures, so each one is only read when it is shown or used.
 */
public final class Collection {
	private static final Path FILE = Styles.DIR.resolve("collection.zip");
	private static final int MAX_PIXELS = 16 << 20;
	/** Stands in for unreadable pictures. */
	public static final Img MISSING = new Img(1, 1, new int[1]);
	private static final Map<String, List<Style>> STYLES = new HashMap<>();
	private static final LinkedHashMap<String, Img> CACHE = new LinkedHashMap<>(64, 0.75F, true);
	private static long cached;
	private static ZipFile zip;

	private Collection() {}

	/** Called once at game start. */
	public static void open() {
		if (!Files.isRegularFile(FILE)) return;
		try {
			zip = new ZipFile(FILE.toFile());
			Map<String, Map<String, Map<String, String>>> found = new HashMap<>();
			zip.stream().filter(e -> !e.isDirectory()).forEach(e -> {
				String[] p = e.getName().split("/");
				if (p.length == 3) found.computeIfAbsent(p[0], k -> new TreeMap<>(String.CASE_INSENSITIVE_ORDER)).computeIfAbsent(p[1], k -> new HashMap<>()).put(p[2], e.getName());
			});
			snow(found);
			found.forEach((target, styles) -> {
				List<Style> list = new ArrayList<>();
				styles.forEach((name, files) -> {
					Map<String, String> models = new HashMap<>();
					for (String file : ShieldPose.FILES) {
						String entry = files.remove(file);
						if (entry != null) models.put(file, text(entry));
					}
					list.add(new Style("pack/" + name, Component.literal(name), Effect.IMAGES, -1, -1, new Lazy(files), models));
				});
				STYLES.put(target, List.copyOf(list));
			});
		} catch (Exception e) {
			TextureStyles.LOG.warn("Could not read {}", FILE, e);
		}
	}

	/** Snow has a category of its own. Older collections keep it with the grass. */
	private static void snow(Map<String, Map<String, Map<String, String>>> found) {
		String file = "grass_block_snow.png";
		Map<String, Map<String, String>> snow = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		found.getOrDefault("grass_block", new HashMap<>()).entrySet().removeIf(e -> {
			String entry = e.getValue().remove(file);
			if (entry == null || !e.getValue().isEmpty()) return false;
			snow.put(e.getKey(), new HashMap<>(Map.of(file, entry)));
			return true;
		});
		snow.forEach((name, files) -> found.computeIfAbsent("snow", k -> new TreeMap<>(String.CASE_INSENSITIVE_ORDER)).putIfAbsent(name, files));
	}

	public static List<Style> styles(Target t) {
		return STYLES.getOrDefault(t.id, List.of());
	}

	/** The files behind a style, without going through the cache. */
	static Map<String, JarPacks.Opener> pictures(Style s) {
		Map<String, JarPacks.Opener> out = new HashMap<>();
		if (s.images() instanceof Lazy l) l.entries.forEach((file, entry) -> out.put(file, () -> zip.getInputStream(zip.getEntry(entry))));
		return out;
	}

	private static String text(String entry) {
		try (InputStream in = zip.getInputStream(zip.getEntry(entry))) {
			return new String(in.readNBytes(ShieldPose.MAX_BYTES), java.nio.charset.StandardCharsets.UTF_8);
		} catch (java.io.IOException e) {
			TextureStyles.LOG.warn("Could not read model {}", entry, e);
			return "{}";
		}
	}

	/** Sprites are loaded by several threads. */
	private static Img load(String entry) {
		return load(entry, () -> {
			try (InputStream in = zip.getInputStream(zip.getEntry(entry))) {
				return Styles.read(in);
			}
		});
	}

	/** Keeps the pictures that were used last. */
	static synchronized Img load(String entry, java.util.concurrent.Callable<Img> reader) {
		Img img = CACHE.get(entry);
		if (img != null) return img;
		try {
			img = reader.call();
		} catch (Exception e) {
			TextureStyles.LOG.warn("Could not read texture {}", entry, e);
			img = MISSING;
		}
		CACHE.put(entry, img);
		cached += img.px().length;
		Iterator<Img> old = CACHE.values().iterator();
		while (cached > MAX_PIXELS && CACHE.size() > 1) {
			cached -= old.next().px().length;
			old.remove();
		}
		return img;
	}

	/** File name to picture, read on demand. */
	private static final class Lazy extends AbstractMap<String, Img> {
		private final Map<String, String> entries;

		Lazy(Map<String, String> entries) {
			this.entries = Map.copyOf(entries);
		}

		@Override
		public Img get(Object file) {
			String entry = entries.get(file);
			return entry == null ? null : load(entry);
		}

		@Override
		public boolean containsKey(Object file) {
			return entries.containsKey(file);
		}

		@Override
		public int size() {
			return entries.size();
		}

		@Override
		public Set<Entry<String, Img>> entrySet() {
			Map<String, Img> all = new HashMap<>();
			for (String file : entries.keySet()) all.put(file, get(file));
			return all.entrySet();
		}
	}
}