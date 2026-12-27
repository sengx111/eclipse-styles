package dev.texturestyles;

import dev.texturestyles.JarPacks.Opener;
import dev.texturestyles.Style.Img;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/** Finds styles of the player's collection that look exactly like a pack in the mod file, so that the menu shows them once. */
public final class Twins {
	private static volatile Set<String> hidden = Set.of();

	private Twins() {}

	/** Compares in the background, because all pictures must be read. */
	public static CompletableFuture<Void> find() {
		hidden = Set.of();
		return CompletableFuture.runAsync(() -> {
			Set<String> out = new HashSet<>();
			for (Target t : Target.ALL) {
				if (t.shape == Target.Shape.SKY) continue;
				Set<Map<String, String>> jar = new HashSet<>();
				Set<Set<String>> names = new HashSet<>();
				for (Style s : JarPacks.styles(t)) {
					Map<String, Opener> files = JarPacks.pictures(t, s);
					// With a model of its own it looks different in the game.
					if (files == null || files.isEmpty() || !s.models().isEmpty() || JarModels.has(t, JarPacks.files(t, s))) continue;
					Map<String, String> look = look(files);
					if (look == null) continue;
					jar.add(look);
					names.add(files.keySet());
				}
				if (jar.isEmpty()) continue;
				for (Style s : Collection.styles(t)) {
					Map<String, Opener> files = Collection.pictures(s);
					if (s.models().isEmpty() && names.contains(files.keySet()) && jar.contains(look(files))) out.add(t.id + "/" + s.id());
				}
			}
			hidden = Set.copyOf(out);
			if (!out.isEmpty()) TextureStyles.LOG.info("{} styles of the collection are also in the mod file", out.size());
		}).exceptionally(e -> {
			TextureStyles.LOG.warn("Could not compare the packs", e);
			return null;
		});
	}

	public static boolean hidden(Target t, Style s) {
		return hidden.contains(t.id + "/" + s.id());
	}

	private static Map<String, String> look(Map<String, Opener> files) {
		Map<String, String> out = new HashMap<>();
		for (var e : files.entrySet()) {
			try {
				Img img = JarPacks.read(e.getValue());
				int[] px = img.px().clone();
				for (int i = 0; i < px.length; i++) if (px[i] >>> 24 == 0) px[i] = 0;
				long hash = 7;
				for (int p : px) hash = hash * 1000003 + p;
				out.put(e.getKey(), img.w() + "x" + img.h() + ":" + hash + ":" + Arrays.hashCode(px));
			} catch (IOException | RuntimeException x) {
				return null;
			}
		}
		return out;
	}
}
