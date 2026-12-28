package dev.texturestyles;

import dev.texturestyles.Style.Effect;
import dev.texturestyles.Style.Img;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.stream.Stream;
import java.util.zip.ZipFile;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;

/**
 * Packs that lie in the mod file itself: resourcepacks/&lt;target&gt;/&lt;pack.zip, folder or picture&gt;.
 * Only the textures and models of that target are used. Pictures are read when they are needed.
 */
public final class JarPacks {
	public static final String FOLDER = "resourcepacks";
	private static final int MAX_BYTES = 32 << 20, MAX_SKIES = 4, SMALL = 1 << 20;
	/** Java cannot jump around in a zip inside a zip, so these are copied out once. */
	private static final Path CACHE = Styles.DIR.resolve("_jar_cache");

	interface Opener {
		InputStream open() throws IOException;
	}

	private static final Map<String, List<Style>> STYLES = new HashMap<>();
	/** target/style id -> path below assets/ -> file */
	private static final Map<String, Map<String, Opener>> FILES = new HashMap<>();
	/** target/style id -> picture of the target -> file */
	private static final Map<String, Map<String, Opener>> PICTURES = new HashMap<>();
	private static final Map<Path, ZipFile> ZIPS = new HashMap<>();

	private JarPacks() {}

	/** Called once at game start. */
	static void open() {
		FabricLoader.getInstance().getModContainer(TextureStyles.ID).ifPresent(mod -> {
			for (Path root : mod.getRootPaths()) {
				Path dir = root.resolve(FOLDER);
				if (Files.isDirectory(dir)) load(dir);
			}
		});
	}

	public static List<Style> styles(Target t) {
		return STYLES.getOrDefault(t.id, List.of());
	}

	/** Everything in the pack of a style, or null if the style does not come from the mod file. */
	static Map<String, Opener> files(Target t, Style s) {
		return FILES.get(t.id + "/" + s.id());
	}

	static Map<String, Opener> pictures(Target t, Style s) {
		return PICTURES.get(t.id + "/" + s.id());
	}

	public static void load(Path dir) {
		STYLES.clear();
		FILES.clear();
		PICTURES.clear();
		Set<Path> used = new HashSet<>();
		for (Target t : Target.ALL) {
			Path folder = dir.resolve(t.id);
			if (!Files.isDirectory(folder)) continue;
			List<Style> list = new ArrayList<>();
			for (Path p : children(folder)) {
				String file = fileName(p), lower = file.toLowerCase(Locale.ROOT);
				if (file.startsWith("_") || file.startsWith(".")) continue;
				try {
					Map<String, Opener> raw = new TreeMap<>();
					String name = Packs.displayName(Path.of(file));
					if (Files.isDirectory(p)) walk(p, p, raw);
					else if (lower.endsWith(".zip")) zip(p, raw, used);
					else if (lower.endsWith(".png")) {
						raw.put(file, () -> Files.newInputStream(p));
						name = file.substring(0, file.length() - 4);
					} else continue;
					int before = list.size();
					add(t, name, raw, list);
					if (list.size() == before) TextureStyles.LOG.warn("Nothing for {} found in {}", t.id, p);
				} catch (Exception e) {
					TextureStyles.LOG.warn("Could not read {}", p, e);
				}
			}
			if (!list.isEmpty()) STYLES.put(t.id, List.copyOf(list));
		}
		clean(used);
	}

	// ---- finding files ----

	private static String fileName(Path p) {
		String n = p.getFileName().toString();
		return n.endsWith("/") ? n.substring(0, n.length() - 1) : n;
	}

	private static List<Path> children(Path folder) {
		try (Stream<Path> s = Files.list(folder)) {
			return s.sorted(Comparator.comparing(JarPacks::fileName, String.CASE_INSENSITIVE_ORDER)).toList();
		} catch (IOException e) {
			TextureStyles.LOG.warn("Could not read {}", folder, e);
			return List.of();
		}
	}

	private static void walk(Path root, Path dir, Map<String, Opener> out) throws IOException {
		try (Stream<Path> s = Files.walk(dir, 20)) {
			for (Path p : s.filter(Files::isRegularFile).toList()) out.put(root.relativize(p).toString().replace('\\', '/'), () -> Files.newInputStream(p));
		}
	}

	private static void zip(Path p, Map<String, Opener> out, Set<Path> used) throws IOException {
		Path file = p;
		if (p.getFileSystem() != FileSystems.getDefault()) {
			long size = Files.size(p), time = Files.getLastModifiedTime(p).toMillis();
			if (size <= SMALL && unpack(p, out)) return;
			// The whole path, because packs in different folders often have the same name.
			file = CACHE.resolve(Integer.toHexString(p.toString().hashCode()) + "_" + size + "_" + time + ".zip");
			if (!Files.isRegularFile(file) || Files.size(file) != size) {
				Files.createDirectories(CACHE);
				Path part = Files.createTempFile(CACHE, "part", ".tmp");
				Files.copy(p, part, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
				Files.move(part, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			}
			used.add(file);
		}
		ZipFile zip = ZIPS.get(file);
		if (zip == null) ZIPS.put(file, zip = new ZipFile(file.toFile()));
		ZipFile z = zip;
		z.stream().filter(e -> !e.isDirectory() && e.getSize() <= MAX_BYTES).forEach(e -> out.put(e.getName().replace('\\', '/'), () -> z.getInputStream(e)));
	}

	/** Small packs are simply kept in memory. Returns false if the content is too large for that. */
	private static boolean unpack(Path p, Map<String, Opener> out) throws IOException {
		Map<String, Opener> found = new HashMap<>();
		int left = 4 * SMALL;
		try (var in = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(Files.readAllBytes(p)))) {
			for (var e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
				if (e.isDirectory()) continue;
				byte[] b = in.readNBytes(left + 1);
				if (b.length > left) return false;
				left -= b.length;
				found.put(e.getName().replace('\\', '/'), () -> new java.io.ByteArrayInputStream(b));
			}
		} catch (IOException | IllegalArgumentException e) {
			return false; // the other way can read more kinds of files and reports broken ones
		}
		if (found.isEmpty()) return false;
		out.putAll(found);
		return true;
	}

	/** Copies of packs that are no longer in the mod file. */
	private static void clean(Set<Path> used) {
		if (!Files.isDirectory(CACHE)) return;
		for (Path p : children(CACHE)) {
			if (used.contains(p) || ZIPS.containsKey(p)) continue;
			try {
				Files.delete(p);
			} catch (IOException e) {
				TextureStyles.LOG.debug("Still in use: {}", p);
			}
		}
	}

	private static boolean junk(String path) {
		return path.startsWith("__MACOSX") || path.substring(path.lastIndexOf('/') + 1).startsWith(".");
	}

	/** Path below assets/ -> file. The main pack wins over version overlays, which lie in subfolders. */
	private static Map<String, Opener> assets(Map<String, Opener> raw) {
		Map<String, Opener> out = new HashMap<>();
		raw.keySet().stream().filter(n -> !junk(n)).sorted(Comparator.comparingInt((String n) -> n.indexOf("assets/")).thenComparing(n -> n)).forEach(n -> {
			int i = n.startsWith("assets/") ? 0 : n.indexOf("/assets/") + 1;
			if (n.startsWith("assets/", i)) out.putIfAbsent(n.substring(i + 7), raw.get(n));
		});
		return out;
	}

	/** Pictures and models without the folders of a pack: puts them where a pack would have them. */
	private static Map<String, Opener> loose(Target t, Map<String, Opener> raw) {
		Map<String, Opener> out = new HashMap<>();
		boolean block = JarModels.isBlock(t);
		int pictures = (int) raw.keySet().stream().filter(n -> !junk(n) && lower(n).endsWith(".png")).count();
		raw.forEach((path, file) -> {
			String name = path.substring(path.lastIndexOf('/') + 1), lower = lower(name);
			if (junk(path)) return;
			if (lower.endsWith(".json")) {
				out.put("minecraft/models/" + (block && !path.contains("item/") ? "block/" : "item/") + lower, file);
			} else if (lower.endsWith(".png.mcmeta")) {
				out.put("minecraft/textures/" + (block ? "block/" : "item/") + lower, file);
			} else if (lower.endsWith(".png")) {
				boolean wide = false, known = false;
				if (t.shape == Target.Shape.CRYSTAL) {
					int[] size = size(file);
					wide = size[0] == size[1] * 2;
				}
				for (Tex tex : t.textures) {
					if (t.shape == Target.Shape.SKY || t.shape == Target.Shape.CRYSTAL && wide != (tex.zone() == Tex.Zone.CRYSTAL_MODEL)) continue;
					if (!tex.file().equals(lower) && !tex.packPath().endsWith("/" + lower) && t.shape != Target.Shape.CRYSTAL) continue;
					out.put("minecraft/" + tex.packPath(), file);
					known = true;
				}
				if (known) return;
				if (t.shape == Target.Shape.SKY) out.put("minecraft/optifine/sky/world0/" + lower, file);
				// A single picture with any name.
				else if (pictures == 1 && t.shape == Target.Shape.CUBE) for (Tex tex : t.textures) {
					if (!tex.extra()) out.put("minecraft/" + tex.packPath(), file);
				}
				else if (pictures == 1) out.put("minecraft/" + t.textures.get(0).packPath(), file);
				else out.put("minecraft/textures/" + (block ? "block/" : "item/") + lower, file);
			}
		});
		return out;
	}

	private static String lower(String s) {
		return s.toLowerCase(Locale.ROOT);
	}

	/** Width and height from the first bytes of a PNG. */
	private static int[] size(Opener file) {
		try (DataInputStream in = new DataInputStream(file.open())) {
			in.skipNBytes(16);
			return new int[]{in.readInt(), in.readInt()};
		} catch (IOException e) {
			return new int[]{0, 0};
		}
	}

	// ---- turning them into styles ----

	private static void add(Target t, String name, Map<String, Opener> raw, List<Style> out) {
		Map<String, Opener> files = assets(raw);
		if (files.isEmpty()) files = loose(t, raw);
		if (t.shape == Target.Shape.SKY) {
			skies(t, name, files, out);
			return;
		}
		String id = "jar/" + name, key = t.id + "/" + id;
		Map<String, Supplier<Img>> images = new HashMap<>();
		Map<String, Opener> pictures = new HashMap<>();
		for (Tex tex : t.textures) {
			Opener file = files.get("minecraft/" + tex.packPath());
			if (file == null) file = files.get("minecraft/" + tex.oldPackPath());
			if (file == null && tex.zone() == Tex.Zone.CRYSTAL_MODEL) file = files.get("minecraft/textures/entity/endercrystal/endercrystal.png");
			// Models can use a picture with another name.
			if (file == null && tex.kind() == Tex.Kind.ITEM) file = JarModels.firstLayer(tex, files);
			if (file == null) continue;
			Opener f = file;
			String cache = key + "/" + tex.file();
			pictures.put(tex.file(), f);
			images.put(tex.file(), () -> Collection.load(cache, () -> read(f)));
		}
		Map<String, String> shield = new HashMap<>();
		if (t.shape == Target.Shape.SHIELD) {
			for (String model : ShieldPose.FILES) {
				Opener file = files.get("minecraft/models/item/" + model);
				String json = file == null ? null : text(file);
				if (json != null && ShieldPose.usable(json)) shield.put(model, json);
			}
		}
		if (images.isEmpty() && shield.isEmpty() && !JarModels.has(t, files)) return;
		out.add(new Style(id, Component.literal(name), Effect.IMAGES, -1, -1, new Lazy(images), shield));
		FILES.put(key, files);
		PICTURES.put(key, pictures);
	}

	private static void skies(Target t, String name, Map<String, Opener> files, List<Style> out) {
		int found = 0;
		for (String path : new java.util.TreeSet<>(files.keySet())) {
			if (found >= MAX_SKIES || !path.contains("/sky/world0/") || !path.endsWith(".png") || path.contains("flare") || path.contains("horizon")) continue;
			int[] size = size(files.get(path));
			if (size[0] * 2 != size[1] * 3 || size[0] < 384) continue;
			Opener f = files.get(path);
			String id = "jar/" + name + (found++ == 0 ? "" : " " + found), key = t.id + "/" + id + "/";
			Supplier<Img> full = () -> Collection.load(key + Sky.FILE, () -> Sky.shrink(read(f), 3072));
			out.add(new Style(id, Component.literal(name), Effect.IMAGES, -1, -1,
				new Lazy(Map.of(Sky.FILE, full, Sky.PREVIEW, () -> Collection.load(key + Sky.PREVIEW, () -> Sky.shrink(full.get(), 576))))));
		}
	}

	static Img read(Opener file) throws IOException {
		try (InputStream in = file.open()) {
			return Styles.read(in);
		}
	}

	static byte[] bytes(Opener file) throws IOException {
		try (InputStream in = file.open()) {
			return in.readNBytes(MAX_BYTES);
		}
	}

	static String text(Opener file) {
		try {
			String s = new String(bytes(file), StandardCharsets.UTF_8);
			return s.startsWith("\uFEFF") ? s.substring(1) : s;
		} catch (IOException e) {
			TextureStyles.LOG.warn("Could not read a model", e);
			return null;
		}
	}

	/** File name to picture, read on demand. */
	private static final class Lazy extends AbstractMap<String, Img> {
		private final Map<String, Supplier<Img>> images;

		Lazy(Map<String, Supplier<Img>> images) {
			this.images = Map.copyOf(images);
		}

		@Override
		public Img get(Object file) {
			Supplier<Img> s = images.get(file);
			return s == null ? null : s.get();
		}

		@Override
		public boolean containsKey(Object file) {
			return images.containsKey(file);
		}

		@Override
		public int size() {
			return images.size();
		}

		@Override
		public Set<Entry<String, Img>> entrySet() {
			Map<String, Img> all = new LinkedHashMap<>();
			images.forEach((k, v) -> all.put(k, v.get()));
			return all.entrySet();
		}
	}
}
