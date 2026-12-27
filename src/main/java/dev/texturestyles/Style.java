package dev.texturestyles;

import java.util.Map;
import net.minecraft.network.chat.Component;

/** models = model files of shields, see ShieldPose. frame and core are RGB colors, or -1 to leave that part as it is. Gradients run from frame to core. */
public record Style(String id, Component name, Effect effect, int frame, int core, Map<String, Img> images, Map<String, String> models) {
	public enum Effect { NONE, COLOR, GRAY, INVERT, VIVID, DARK, RAINBOW, PASTEL, CLEAN, GRADIENT, IMAGES, FONT }

	public Style(String id, Component name, Effect effect, int frame, int core, Map<String, Img> images) {
		this(id, name, effect, frame, core, images, Map.of());
	}

	/** Plain ARGB image. */
	public record Img(int w, int h, int[] px) {}

	/** The id is unique within a target. Comparing images would load all of them. */
	@Override
	public boolean equals(Object o) {
		return o instanceof Style s && s.id.equals(id);
	}

	@Override
	public int hashCode() {
		return id.hashCode();
	}

	public boolean isDefault() {
		return effect == Effect.NONE;
	}
}