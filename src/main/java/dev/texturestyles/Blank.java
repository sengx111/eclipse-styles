package dev.texturestyles;

import dev.texturestyles.Style.Img;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Fires that cannot be seen. Their cards would be empty, so the menu leaves them out. */
final class Blank {
	private static final Map<String, Boolean> KNOWN = new ConcurrentHashMap<>();

	private Blank() {}

	static boolean is(Target t, Style s) {
		if (!t.id.equals("fire") || s.effect() != Style.Effect.IMAGES) return false;
		// Own styles can be changed at any time.
		return s.id().startsWith("own/") ? check(t, s) : KNOWN.computeIfAbsent(s.id(), k -> check(t, s));
	}

	private static boolean check(Target t, Style s) {
		for (Tex tex : t.textures) {
			// The card shows the first picture that the style has.
			if (!s.images().containsKey(tex.file())) continue;
			Img img = s.images().get(tex.file());
			return img != null && empty(img);
		}
		return false;
	}

	private static boolean empty(Img img) {
		int size = Math.min(img.px().length, img.w() * img.w()), seen = 0;
		for (int i = 0; i < size; i++) if (img.px()[i] >>> 24 > 25) seen++;
		return seen < size * 0.01F;
	}
}
