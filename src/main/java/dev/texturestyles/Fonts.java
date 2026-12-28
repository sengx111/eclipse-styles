package dev.texturestyles;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.SpaceProvider;
import dev.texturestyles.Style.Effect;
import dev.texturestyles.Style.Img;
import dev.texturestyles.mixin.FontManagerAccessor;
import dev.texturestyles.mixin.FontSetAccessor;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.providers.BitmapProvider;
import net.minecraft.client.gui.font.providers.GlyphProviderDefinition;
import net.minecraft.client.gui.font.providers.TrueTypeGlyphProviderDefinition;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/** Changes the font of the whole game: letters out of resource packs, fonts of the computer or own .ttf files. */
public final class Fonts {
	static final String OWN_FILE = "font.ttf";
	private static final Identifier UNIFORM = Identifier.withDefaultNamespace("uniform");
	/** Fonts that come with Windows. They are only read from there, never copied. */
	private static final String[][] SYSTEM = {
		{"segoeui", "Segoe UI"}, {"segoeuib", "Segoe UI Bold"}, {"arial", "Arial"}, {"arialbd", "Arial Bold"}, {"ariblk", "Arial Black"},
		{"bahnschrift", "Bahnschrift"}, {"calibri", "Calibri"}, {"calibrib", "Calibri Bold"}, {"comic", "Comic Sans"}, {"comicbd", "Comic Sans Bold"},
		{"consola", "Consolas"}, {"consolab", "Consolas Bold"}, {"courbd", "Courier Bold"}, {"georgia", "Georgia"}, {"impact", "Impact"},
		{"Inkfree", "Ink Free"}, {"lucon", "Lucida Console"}, {"mvboli", "MV Boli"}, {"pala", "Palatino"}, {"segoepr", "Segoe Print"},
		{"segoesc", "Segoe Script"}, {"tahoma", "Tahoma"}, {"tahomabd", "Tahoma Bold"}, {"times", "Times"}, {"trebuc", "Trebuchet"},
		{"trebucbd", "Trebuchet Bold"}, {"verdana", "Verdana"}, {"verdanab", "Verdana Bold"}, {"framd", "Franklin Gothic"}, {"Gabriola", "Gabriola"}
	};
	private static final Map<String, Path> FILES = new HashMap<>();
	private static final List<Style> BUILT_IN = new ArrayList<>();

	/** The game's own glyphs, to be able to go back. */
	private static List<GlyphProvider.Conditional> original;
	private static List<GlyphProvider> mine = List.of();
	private static final Map<String, Identifier> PREVIEWS = new HashMap<>();
	private static final List<GlyphProvider> PREVIEW_PROVIDERS = new ArrayList<>();
	private static final List<Cache> CACHES = new ArrayList<>();
	private static int counter;

	private Fonts() {}

	/** Added to the game's glyph caches by mixin. */
	public interface Cache {
		void texturestyles$clear();
	}

	public static void register(Cache c) {
		CACHES.add(c);
	}

	private static Target target() {
		return Target.of("fonts");
	}

	static List<Style> builtIn() {
		if (BUILT_IN.isEmpty()) {
			BUILT_IN.add(new Style("sys/unicode", Component.literal("Unicode"), Effect.FONT, -1, -1, Map.of()));
			String win = System.getenv("WINDIR");
			if (win != null) {
				for (String[] f : SYSTEM) {
					Path file = Path.of(win, "Fonts", f[0] + ".ttf");
					if (!Files.isRegularFile(file)) continue;
					FILES.put("sys/" + f[0], file);
					BUILT_IN.add(new Style("sys/" + f[0], Component.literal(f[1]), Effect.FONT, -1, -1, Map.of()));
				}
			}
		}
		return BUILT_IN;
	}

	/** The style of an own .ttf file. */
	static Style own(String name, Path file) {
		FILES.put("own/" + name, file);
		return new Style("own/" + name, Component.literal(name), Effect.FONT, -1, -1, Map.of());
	}

	/** Copies a .ttf file to the own styles. Throws if the game cannot read it. */
	static void importFile(Path file) throws IOException {
		List<GlyphProvider> test = List.of(trueType(file));
		test.forEach(GlyphProvider::close);
		String name = file.getFileName().toString(), base = Styles.cleanName(name.substring(0, name.length() - 4)), use = base;
		Path dir = Styles.DIR.resolve("fonts");
		for (int i = 2; Files.exists(dir.resolve(use)); i++) use = base + " " + i;
		Files.createDirectories(dir.resolve(use));
		Files.copy(file, dir.resolve(use).resolve(OWN_FILE));
	}

	// ---- loading ----

	/** Hands out one file, no matter what is asked for. */
	private record OneFile(IoSupplier<InputStream> file) implements ResourceManager {
		@Override
		public Optional<Resource> getResource(Identifier id) {
			return Optional.of(new Resource(null, file));
		}

		@Override
		public Set<String> getNamespaces() {
			return Set.of();
		}

		@Override
		public List<Resource> getResourceStack(Identifier id) {
			return List.of();
		}

		@Override
		public Map<Identifier, Resource> listResources(String path, ResourceManager.Selector filter) {
			return Map.of();
		}

		@Override
		public Map<Identifier, List<Resource>> listResourceStacks(String path, ResourceManager.Selector filter) {
			return Map.of();
		}

		@Override
		public Stream<PackResources> listPacks() {
			return Stream.empty();
		}
	}

	private static GlyphProvider load(GlyphProviderDefinition def, IoSupplier<InputStream> file) throws IOException {
		return def.unpack().left().orElseThrow().load(new OneFile(file));
	}

	private static GlyphProvider trueType(Path file) throws IOException {
		int sharp = Math.clamp((int) Minecraft.getInstance().getWindow().getGuiScale(), 2, 6);
		return load(new TrueTypeGlyphProviderDefinition(TextureStyles.id("file"), 10, sharp, TrueTypeGlyphProviderDefinition.Shift.NONE, ""), IoSupplier.create(file));
	}

	/** Which letter is where in the pictures, taken from the game itself. */
	private static Map<String, BitmapProvider.Definition> layouts() throws IOException {
		Map<String, BitmapProvider.Definition> out = new LinkedHashMap<>();
		Resource r = Minecraft.getInstance().getResourceManager().getResourceStack(Identifier.withDefaultNamespace("font/include/default.json")).get(0);
		try (Reader in = r.openAsReader()) {
			for (JsonElement e : JsonParser.parseReader(in).getAsJsonObject().getAsJsonArray("providers")) {
				JsonObject o = e.getAsJsonObject();
				if (!o.get("type").getAsString().equals("bitmap")) continue;
				Identifier file = Identifier.parse(o.get("file").getAsString());
				JsonArray rows = o.getAsJsonArray("chars");
				int[][] grid = new int[rows.size()][];
				for (int i = 0; i < grid.length; i++) grid[i] = rows.get(i).getAsString().codePoints().toArray();
				out.put(file.getPath().substring(file.getPath().lastIndexOf('/') + 1),
					new BitmapProvider.Definition(file, o.has("height") ? o.get("height").getAsInt() : 8, o.get("ascent").getAsInt(), grid));
			}
		}
		return out;
	}

	private static List<GlyphProvider> providers(Style s) throws IOException {
		Path file = FILES.get(s.id());
		if (file != null) return List.of(trueType(file));
		List<GlyphProvider> out = new ArrayList<>();
		Map<String, BitmapProvider.Definition> layouts = layouts();
		for (Tex tex : target().textures) {
			Img img = s.images().get(tex.file());
			BitmapProvider.Definition def = layouts.get(tex.file());
			if (img == null || img == Collection.MISSING || def == null) continue;
			byte[] png = Styles.png(img);
			out.add(load(def, () -> new ByteArrayInputStream(png)));
		}
		// The space in the picture is empty and would become only one pixel wide.
		if (!out.isEmpty()) out.add(0, new SpaceProvider(Map.of(32, 4F)));
		return out;
	}

	// ---- in the game ----

	private static FontManagerAccessor manager() {
		return (FontManagerAccessor) ((dev.texturestyles.mixin.MinecraftAccessor) Minecraft.getInstance()).texturestyles$fontManager();
	}

	private static List<GlyphProvider.Conditional> all(FontSet set) {
		return ((FontSetAccessor) set).texturestyles$providers();
	}

	private static GlyphProvider.Conditional always(GlyphProvider p) {
		return new GlyphProvider.Conditional(p, FontOption.Filter.ALWAYS_PASS);
	}

	/** The game has just loaded all fonts again. */
	public static void afterReload() {
		original = null;
		mine.forEach(GlyphProvider::close);
		mine = List.of();
		PREVIEW_PROVIDERS.forEach(GlyphProvider::close);
		PREVIEW_PROVIDERS.clear();
		PREVIEWS.clear();
		if (!Styles.find(target(), Config.of(target()).style).isDefault()) apply();
	}

	static void apply() {
		Minecraft mc = Minecraft.getInstance();
		FontManagerAccessor fonts = manager();
		FontSet normal = fonts.texturestyles$sets().get(Minecraft.DEFAULT_FONT);
		if (normal == null) return;
		if (original == null) original = List.copyOf(all(normal));
		Style s = Styles.find(target(), Config.of(target()).style);
		List<GlyphProvider> next = List.of();
		List<GlyphProvider.Conditional> list = new ArrayList<>();
		try {
			if (s.id().equals("sys/unicode")) list.addAll(all(fonts.texturestyles$sets().get(UNIFORM)));
			else if (!s.isDefault()) next = providers(s);
		} catch (Exception e) {
			TextureStyles.LOG.warn("Could not load font {}", s.id(), e);
		}
		for (GlyphProvider p : next) list.add(always(p));
		// Letters that the new font does not have still come from the game.
		list.addAll(original);
		normal.reload(list, FontManagerAccessor.texturestyles$options(mc.options));
		mine.forEach(GlyphProvider::close);
		mine = next;
		CACHES.forEach(Cache::texturestyles$clear);
		if (mc.gui != null) mc.gui.hud.getChat().rescaleChat();
	}

	/** Font to show a style in the menu, or null if it could not be loaded. Slow the first time. */
	static FontDescription preview(Style s) {
		if (s.isDefault()) return VANILLA;
		if (s.id().equals("sys/unicode")) return new FontDescription.Resource(UNIFORM);
		if (!PREVIEWS.containsKey(s.id())) {
			Identifier id = null;
			try {
				List<GlyphProvider> list = new ArrayList<>(providers(s));
				if (!list.isEmpty()) {
					id = TextureStyles.id("preview/" + counter++);
					FontSet set = ((FontManagerAccessor) manager()).texturestyles$create(id, list.stream().map(Fonts::always).toList(), Set.of());
					manager().texturestyles$sets().put(id, set);
					PREVIEW_PROVIDERS.addAll(list);
				}
			} catch (Exception e) {
				TextureStyles.LOG.warn("Could not load font {}", s.id(), e);
				id = null;
			}
			PREVIEWS.put(s.id(), id);
		}
		Identifier id = PREVIEWS.get(s.id());
		return id == null ? null : new FontDescription.Resource(id);
	}

	static boolean ready(Style s) {
		return s.isDefault() || s.id().equals("sys/unicode") || PREVIEWS.containsKey(s.id());
	}

	/** Always the normal Minecraft font, no matter what was chosen. */
	static final FontDescription VANILLA = new FontDescription.Resource(TextureStyles.id("vanilla"));
}