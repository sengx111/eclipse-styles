package dev.texturestyles;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.loader.api.FabricLoader;

/** Everything that is remembered between game starts. */
public final class Config {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("texture-styles.json");
	private static final int MAX_RECENT = 10;

	public static final class Entry {
		public String style = "default";
		public float strength = 1, brightness = 1, handSize = 1, glowStrength = 1;
		public boolean glow;
		/** Color that is laid over the texture, or -1. */
		public int filter = -1;
		/** Totems: the filter only colors the eyes. */
		public boolean eyesOnly;
		public List<String> recent = new ArrayList<>();
		public Set<String> favorites = new HashSet<>();
	}

	/** How items look in the hand and on the ground. */
	public static final class Items {
		/** Item id -> size in the hand, only for items without a tab of their own that has this slider. */
		Map<String, Float> size = new ConcurrentHashMap<>();
		/** Item id -> size on the ground, for items that differ from dropSize. */
		Map<String, Float> dropSizes = new ConcurrentHashMap<>();
		/** Distance from the normal place in the hand, in percent. */
		public float mainX, mainY, offX, offY;
		public boolean shadow = true, facing;
		public float shadowSize = 1, shadowStrength = 1, dropSize = 1;
	}

	private static final class Data {
		Items items = new Items();
		/** Had another name in files of older versions. */
		@com.google.gson.annotations.SerializedName(value = "eclipseTag", alternate = "lunarTag")
		boolean eclipseTag = true;
		/** Three bits for each slot, only in files of version 2.7.0. */
		int cosmetics;
		/** Four bits for each slot, only in files of version 2.8.0. */
		int outfit = -1;
		/** See Cosmetics, -1 = take the older one. */
		int wearing = -1;
		/** The same with wings and settings for halos, -1 = take the older one. */
		long look = -1;
		boolean bundleWings = true;
		/** Picture in the menu window, see Backgrounds. Empty = none. */
		String background = "";
		float backgroundBlur;
		float boxTransparency = BOXES;
		boolean showOwnCosmetics = true, showOtherCosmetics = true, shareCosmetics = true;
		Map<String, Entry> targets = new ConcurrentHashMap<>();
		Map<String, Sounds.Setting> sounds = new ConcurrentHashMap<>();
		boolean showRecent = true;
		String theme = "purple";
		float hue = 200;
		/** Only in files of older versions. */
		boolean solid;
		/** 0 = solid menu window, 100 = no background at all. */
		Float transparency;
		boolean locked, sideTabs, damageTint, skySun;
		int hitColor = HitColor.DEFAULT;
		float hitStrength = HitColor.DEFAULT_STRENGTH;
		String glintArmor = "netherite";
	}

	private static Data data = new Data();

	private Config() {}

	public static Entry of(Target t) {
		return data.targets.computeIfAbsent(t.id, k -> new Entry());
	}

	public static Sounds.Setting sound(Sounds.Spot spot) {
		return data.sounds.computeIfAbsent(spot.id, k -> Sounds.defaults(spot));
	}

	public static void resetSound(Sounds.Spot spot) {
		data.sounds.remove(spot.id);
	}

	public static Items items() { return data.items; }
	public static void resetItems(java.util.function.BiConsumer<Items, Items> copy) { copy.accept(data.items, new Items()); }

	/** Size in the hand, 1 = normal. */
	public static float itemSize(net.minecraft.world.item.Item item) {
		Target t = Target.byItem(item);
		if (t != null && t.canResize()) return of(t).handSize;
		return data.items.size.isEmpty() ? 1 : data.items.size.getOrDefault(key(item), 1F);
	}

	public static void itemSize(net.minecraft.world.item.Item item, float size) {
		Target t = Target.byItem(item);
		if (t != null && t.canResize()) of(t).handSize = size;
		else if (size == 1) data.items.size.remove(key(item));
		else data.items.size.put(key(item), size);
	}

	/** Size on the ground: the one of this item, otherwise the one for all items. */
	public static float dropSize(net.minecraft.world.item.Item item) {
		return data.items.dropSizes.isEmpty() ? data.items.dropSize : data.items.dropSizes.getOrDefault(key(item), data.items.dropSize);
	}

	public static boolean ownDropSize(net.minecraft.world.item.Item item) {
		return !data.items.dropSizes.isEmpty() && data.items.dropSizes.containsKey(key(item));
	}

	/** null = same as all others */
	public static void dropSize(net.minecraft.world.item.Item item, Float size) {
		if (size == null) data.items.dropSizes.remove(key(item));
		else data.items.dropSizes.put(key(item), size);
	}

	private static String key(net.minecraft.world.item.Item item) {
		return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString();
	}

	/** Shows other players that this one uses the mod. */
	public static boolean eclipseTag() { return data.eclipseTag; }
	static void eclipseTag(boolean on) { data.eclipseTag = on; }

	public static long cosmetics() {
		if (data.wearing < 0) data.wearing = Cosmetics.fromOld(data.outfit >= 0 ? data.outfit : data.cosmetics & 7 | (data.cosmetics >> 3 & 7) << 4 | (data.cosmetics >> 6 & 7) << 8);
		if (data.look < 0) data.look = data.wearing;
		return Cosmetics.valid(data.look);
	}

	public static void cosmetics(long worn) { data.look = worn; }

	/** Wings are part of the bundles. */
	public static boolean bundleWings() { return data.bundleWings; }
	public static void bundleWings(boolean on) { data.bundleWings = on; }

	public static String background() { return data.background == null ? "" : data.background; }
	public static void background(String id) { data.background = id; }
	public static float backgroundBlur() { return Math.clamp(data.backgroundBlur, 0, 100); }
	public static void backgroundBlur(float percent) { data.backgroundBlur = percent; }

	public static boolean showOwnCosmetics() { return data.showOwnCosmetics; }
	public static void showOwnCosmetics(boolean on) { data.showOwnCosmetics = on; }

	public static boolean showOtherCosmetics() { return data.showOtherCosmetics; }
	public static void showOtherCosmetics(boolean on) { data.showOtherCosmetics = on; }

	/** Lets others with the mod see the own cosmetics. */
	public static boolean shareCosmetics() { return data.shareCosmetics; }
	public static void shareCosmetics(boolean on) { data.shareCosmetics = on; }

	public static boolean showRecent() { return data.showRecent; }
	public static void showRecent(boolean on) { data.showRecent = on; }

	public static String theme() { return data.theme; }
	public static void theme(Theme t) { data.theme = t.id(); }

	/** Hue of the custom menu color, 0 to 360. */
	public static float hue() { return data.hue; }
	public static void hue(float hue) { data.hue = hue; }

	/** How much the world shows through the menu window, in percent. */
	public static float transparency() { return data.transparency == null ? data.solid ? 0 : 10 : data.transparency; }
	public static void transparency(float percent) { data.transparency = percent; }

	/** Normal value of boxTransparency. */
	public static final float BOXES = 50;
	/** How much shows through the boxes with textures, 0 = solid, 100 = no boxes. */
	public static float boxTransparency() { return Math.clamp(data.boxTransparency, 0, 100); }
	public static void boxTransparency(float percent) { data.boxTransparency = percent; }

	/** True if the menu window cannot be moved. */
	public static boolean locked() { return data.locked; }
	public static void locked(boolean on) { data.locked = on; }

	/** Tabs of the main menu at the left side instead of the top. */
	public static boolean sideTabs() { return data.sideTabs; }
	public static void sideTabs(boolean on) { data.sideTabs = on; }

	/** Armor flashes red when its wearer is hit. */
	public static boolean damageTint() { return data.damageTint; }
	public static void damageTint(boolean on) { data.damageTint = on; }

	/** Use HitColor.set to change these. */
	public static int hitColor() { return data.hitColor & 0xFFFFFF; }
	static void hitColor(int rgb) { data.hitColor = rgb; }
	/** How strong it is, in percent. */
	public static float hitStrength() { return Math.clamp(data.hitStrength, 0, 100); }
	static void hitStrength(float percent) { data.hitStrength = percent; }

	/** Sun and moon in front of own skies. */
	public static boolean skySun() { return data.skySun; }
	public static void skySun(boolean on) { data.skySun = on; }

	public static String glintArmor() { return data.glintArmor; }
	public static void glintArmor(String name) { data.glintArmor = name; }

	public static void remember(Target t, String style) {
		List<String> recent = of(t).recent;
		recent.remove(style);
		recent.add(0, style);
		while (recent.size() > MAX_RECENT) recent.remove(recent.size() - 1);
	}

	public static void load() {
		if (!Files.isRegularFile(FILE)) return;
		try {
			Data d = GSON.fromJson(Files.readString(FILE), Data.class);
			if (d == null || d.targets == null) return;
			d.targets.values().removeIf(e -> e == null || e.style == null || e.recent == null || e.favorites == null);
			for (Entry e : d.targets.values()) {
				// These styles no longer exist.
				e.recent.removeIf(s -> s.startsWith("outline_"));
				e.favorites.removeIf(s -> s.startsWith("outline_"));
			}
			d.targets = new ConcurrentHashMap<>(d.targets);
			if ("lunar".equals(d.background)) d.background = "moonlight";
			if (d.items == null) d.items = new Items();
			d.items.size = d.items.size == null ? new ConcurrentHashMap<>() : new ConcurrentHashMap<>(d.items.size);
			d.items.dropSizes = d.items.dropSizes == null ? new ConcurrentHashMap<>() : new ConcurrentHashMap<>(d.items.dropSizes);
			if (d.sounds == null) d.sounds = new ConcurrentHashMap<>();
			d.sounds.values().removeIf(s -> s == null || !Synth.exists(s.sound));
			d.sounds = new ConcurrentHashMap<>(d.sounds);
			data = d;
		} catch (Exception e) {
			TextureStyles.LOG.warn("Could not read {}, using defaults", FILE, e);
		}
	}

	public static void save() {
		try {
			Files.createDirectories(FILE.getParent());
			Files.writeString(FILE, GSON.toJson(data));
		} catch (Exception e) {
			TextureStyles.LOG.warn("Could not save {}", FILE, e);
		}
	}
}