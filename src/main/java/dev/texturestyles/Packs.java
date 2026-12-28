package dev.texturestyles;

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
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Reads single textures out of resource packs. */
public final class Packs {
	private static final String ROOT = "assets/minecraft/";
	private static final long MAX_BYTES = 32L << 20;

	private Packs() {}

	public record Pack(Path path, String name, long size) {}

	/** What a pack offers for one target. style can be drawn like any other style. */
	public record Found(Target target, String name, Style style) {}

	public static Path folder() {
		return Minecraft.getInstance().getResourcePackDirectory();
	}

	public static String displayName(Path p) {
		String n = p.getFileName().toString();
		return (n.toLowerCase(java.util.Locale.ROOT).endsWith(".zip") ? n.substring(0, n.length() - 4) : n).replaceAll("\u00A7.", "").trim();
	}

	/** All packs in the resourcepacks folder. */
	public static List<Pack> list() {
		List<Pack> out = new ArrayList<>();
		try (Stream<Path> s = Files.list(folder())) {
			for (Path p : s.toList()) {
				boolean zip = Files.isRegularFile(p) && p.toString().toLowerCase(java.util.Locale.ROOT).endsWith(".zip");
				if (zip || Files.isRegularFile(p.resolve("pack.mcmeta"))) out.add(new Pack(p, displayName(p), zip ? Files.size(p) : -1));
			}
		} catch (IOException e) {
			TextureStyles.LOG.warn("Could not list resource packs", e);
		}
		out.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
		return out;
	}

	/** Opens a file inside the pack. */
	private interface Source {
		InputStream open(String name) throws IOException;
	}

	public static List<Found> scan(Path pack) throws IOException {
		if (Files.isDirectory(pack)) {
			List<String> names;
			try (Stream<Path> s = Files.walk(pack, 16)) {
				names = s.filter(Files::isRegularFile).map(p -> pack.relativize(p).toString().replace('\\', '/')).toList();
			}
			return scan(displayName(pack), names, n -> Files.newInputStream(pack.resolve(n)));
		}
		try (ZipFile zip = new ZipFile(pack.toFile())) {
			List<String> names = new ArrayList<>();
			zip.stream().filter(e -> !e.isDirectory()).forEach(e -> names.add(e.getName()));
			return scan(displayName(pack), names, n -> {
				ZipEntry e = zip.getEntry(n);
				if (e == null || e.getSize() > MAX_BYTES) throw new IOException("Entry is missing or too large");
				return zip.getInputStream(e);
			});
		}
	}

	private static List<Found> scan(String name, List<String> files, Source source) {
		// texture path -> prefix -> file. A zip can contain several packs in subfolders.
		Map<String, Map<String, String>> byPrefix = new LinkedHashMap<>();
		byPrefix.put("", new HashMap<>());
		for (String f : files) {
			int i = f.startsWith(ROOT) ? 0 : f.indexOf("/" + ROOT) + 1;
			if (!f.startsWith(ROOT, i) || !f.endsWith(".png") && !isShieldModel(f.substring(i + ROOT.length()))) continue;
			String prefix = f.substring(0, i);
			// Folders without a pack.mcmeta are version overlays of the main pack.
			if (!prefix.isEmpty() && !files.contains(prefix + "pack.mcmeta")) {
				byPrefix.get("").putIfAbsent(f.substring(i + ROOT.length()), f);
			} else {
				byPrefix.computeIfAbsent(prefix, k -> new HashMap<>()).put(f.substring(i + ROOT.length()), f);
			}
		}
		List<Found> out = new ArrayList<>();
		byPrefix.values().removeIf(Map::isEmpty);
		byPrefix.forEach((prefix, textures) -> {
			String title = prefix.isEmpty() || byPrefix.size() == 1 ? name : displayName(Path.of(Styles.cleanName(prefix.replace('/', ' '))));
			for (Target t : Target.ALL) {
				Map<String, Img> images = new HashMap<>();
				for (Tex tex : t.textures) {
					if (t.shape == Target.Shape.SKY) break;
					String file = textures.get(tex.packPath());
					if (file == null) file = textures.get(tex.oldPackPath());
					if (file == null && tex.zone() == Tex.Zone.CRYSTAL_MODEL) file = textures.get("textures/entity/endercrystal/endercrystal.png");
					if (file == null) continue;
					try (InputStream in = source.open(file)) {
						images.put(tex.file(), Styles.read(in));
					} catch (IOException | RuntimeException e) {
						TextureStyles.LOG.warn("Skipping broken texture {}", file);
					}
				}
				// Ores alone are no style for stone, but colors alone are one for grass.
				if (t.textures.stream().noneMatch(x -> images.containsKey(x.file()) && (!x.extra() || x.kind() == Tex.Kind.COLORMAP))) images.clear();
				Map<String, String> models = new HashMap<>();
				if (t.shape == Target.Shape.SHIELD) {
					for (String model : ShieldPose.FILES) {
						String file = textures.get(MODELS + model);
						if (file == null) continue;
						try (InputStream in = source.open(file)) {
							String json = new String(in.readNBytes(ShieldPose.MAX_BYTES), java.nio.charset.StandardCharsets.UTF_8);
							if (ShieldPose.usable(json)) models.put(model, json);
						} catch (IOException | RuntimeException e) {
							TextureStyles.LOG.warn("Skipping broken model {}", file);
						}
					}
				}
				if (t.shape == Target.Shape.SKY) out.addAll(skies(t, title, prefix, textures, source));
				else if (!images.isEmpty() || !models.isEmpty()) out.add(new Found(t, title, new Style("pack/" + prefix, Component.literal(title), Effect.IMAGES, -1, -1, images, models)));
			}
		});
		return out;
	}

	private static final String MODELS = "models/item/";

	private static boolean isShieldModel(String path) {
		return path.startsWith(MODELS) && ShieldPose.FILES.contains(path.substring(MODELS.length()));
	}

	private static final int MAX_SKIES = 4;

	/** Skies made for OptiFine. A pack often has several, for example for day and night. */
	private static List<Found> skies(Target t, String title, String prefix, Map<String, String> textures, Source source) {
		List<Found> out = new ArrayList<>();
		for (String path : new java.util.TreeSet<>(textures.keySet())) {
			if (out.size() >= MAX_SKIES || !path.contains("/sky/world0/") || path.contains("flare") || path.contains("horizon")) continue;
			try (InputStream in = source.open(textures.get(path))) {
				Img img = Styles.read(in);
				if (isSky(img)) out.add(sky(t, title + " " + path.substring(path.lastIndexOf('/') + 1, path.length() - 4), "pack/" + prefix + path, img));
			} catch (IOException | RuntimeException e) {
				TextureStyles.LOG.warn("Skipping broken sky {}", path);
			}
		}
		return out;
	}

	/** Three by two square tiles and hardly anything transparent. */
	private static boolean isSky(Img img) {
		if (img.w() * 2 != img.h() * 3 || img.w() < 384) return false;
		int clear = 0;
		for (int i = 0; i < img.px().length; i += 97) if (img.px()[i] >>> 24 < 128) clear++;
		return clear < img.px().length / 97 / 10;
	}

	private static Found sky(Target t, String name, String id, Img img) {
		img = Sky.shrink(img, 3072);
		return new Found(t, name, new Style(id, Component.literal(name), Effect.IMAGES, -1, -1, Map.of(Sky.FILE, img, Sky.PREVIEW, Sky.shrink(img, 576))));
	}

	/** A single picture: used for the texture with the same name, otherwise for everything of the given target. */
	public static Found png(Path file, Target fallback) throws IOException {
		Img img;
		try (InputStream in = Files.newInputStream(file)) {
			img = Styles.read(in);
		}
		String fileName = file.getFileName().toString(), name = fileName.substring(0, fileName.length() - 4);
		if (fallback.shape == Target.Shape.SKY && isSky(img)) return sky(fallback, name, "png/" + name, img);
		Target target = null;
		Map<String, Img> images = new HashMap<>();
		for (Target t : Target.ALL) {
			for (Tex tex : t.textures) {
				// The crystal and its item have the same file name but different proportions.
				boolean fits = tex.zone() != Tex.Zone.CRYSTAL_MODEL || img.w() == img.h() * 2;
				if (images.isEmpty() && fits && tex.packPath().endsWith("/" + fileName)) {
					target = t;
					images.put(tex.file(), img);
				}
			}
		}
		if (target == null) {
			if (!fallback.canEdit()) throw new IOException("Not a picture for " + fallback.id);
			target = fallback;
			for (Tex tex : fallback.textures) {
				if (!tex.extra() && !tex.wholeSheet() || tex.zone() == Tex.Zone.CRYSTAL_MODEL && img.w() == img.h() * 2) images.put(tex.file(), img);
			}
		}
		return new Found(target, name, new Style("png/" + name, Component.literal(name), Effect.IMAGES, -1, -1, images));
	}
}