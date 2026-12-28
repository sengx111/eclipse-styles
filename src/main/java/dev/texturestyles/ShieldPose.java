package dev.texturestyles;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Vector3f;

/** Shield models of resource packs. They only say where and how big the shield is in the hand, on the ground and in slots. */
public final class ShieldPose {
	public static final String NORMAL = "shield.json", BLOCKING = "shield_blocking.json";
	public static final java.util.List<String> FILES = java.util.List.of(NORMAL, BLOCKING);
	static final int MAX_BYTES = 1 << 16;

	private static Style parsed;
	private static Map<ItemDisplayContext, ItemTransform> normal = Map.of(), blocking = Map.of();

	private ShieldPose() {}

	/** Position of the chosen shield, or null if it is the one of the game. */
	public static ItemTransform get(ItemDisplayContext context, boolean up) {
		Target t = Target.of("shield");
		Style s = Styles.find(t, Config.of(t).style);
		if (s.models().isEmpty()) return null;
		if (parsed != s) {
			normal = parse(s.models().get(NORMAL));
			blocking = parse(s.models().get(BLOCKING));
			parsed = s;
		}
		return (up ? blocking : normal).get(context);
	}

	/** True if the text is a model this mod can use. */
	static boolean usable(String json) {
		return !parse(json).isEmpty();
	}

	static Map<ItemDisplayContext, ItemTransform> parse(String json) {
		Map<ItemDisplayContext, ItemTransform> out = new EnumMap<>(ItemDisplayContext.class);
		if (json == null) return out;
		try {
			JsonObject model = JsonParser.parseString(json).getAsJsonObject();
			if (!model.has("display") || model.has("elements")) return out;
			JsonObject display = model.getAsJsonObject("display");
			for (ItemDisplayContext c : ItemDisplayContext.values()) {
				String name = c.getSerializedName().toLowerCase(Locale.ROOT);
				// Like in the game, the left hand copies the right one if it is missing.
				if (!display.has(name) && name.endsWith("_lefthand")) name = name.replace("_lefthand", "_righthand");
				if (!display.has(name)) continue;
				JsonObject o = display.getAsJsonObject(name);
				Vector3f move = vector(o, "translation", 0).mul(0.0625F), scale = vector(o, "scale", 1);
				move.set(Mth.clamp(move.x, -5, 5), Mth.clamp(move.y, -5, 5), Mth.clamp(move.z, -5, 5));
				scale.set(Mth.clamp(scale.x, -4, 4), Mth.clamp(scale.y, -4, 4), Mth.clamp(scale.z, -4, 4));
				out.put(c, new ItemTransform(vector(o, "rotation", 0), move, scale));
			}
		} catch (RuntimeException e) {
			TextureStyles.LOG.warn("Unreadable shield model", e);
			out.clear();
		}
		return out;
	}

	private static Vector3f vector(JsonObject o, String key, float normal) {
		if (!o.has(key)) return new Vector3f(normal);
		JsonArray a = o.getAsJsonArray(key);
		return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
	}
}
