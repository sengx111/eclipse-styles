package dev.texturestyles;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import dev.texturestyles.JarPacks.Opener;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.client.resources.model.cuboid.CuboidModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelDispatcher;
import net.minecraft.client.renderer.item.ClientItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;

/**
 * Item and block models of the chosen styles, handed to the game as one more resource pack above all others.
 * Everything a model needs is copied under a name of its own, so that no other item changes.
 */
public final class JarModels implements PackResources {
	private static final PackLocationInfo INFO = new PackLocationInfo("texturestyles_models", Component.literal("Eclipse Styles"), PackSource.BUILT_IN, Optional.empty());
	/** Target -> what the game has loaded for it, see wanted. */
	private static Map<String, String> loaded = Map.of();
	/** The same for what can be seen in the game. Differs while models are being loaded. */
	private static Map<String, String> shown = Map.of();
	/** Block pictures of the latest pack and of the one that can be seen. */
	private static Map<Identifier, Integer> blockPictures = Map.of(), shownPictures = Map.of();

	private final Map<Identifier, byte[]> files = new HashMap<>();

	private JarModels() {}

	static boolean isBlock(Target t) {
		return t.textures.get(0).kind() == Tex.Kind.BLOCK;
	}

	// ---- which models are needed ----

	/** Resource packs in the order of the game, the last one wins. */
	private record Below(List<PackResources> packs) {
		byte[] top(Identifier id) {
			for (int i = packs.size() - 1; i >= 0; i--) {
				if (packs.get(i) instanceof JarModels) continue;
				byte[] b = read(packs.get(i), id);
				if (b != null) return b;
			}
			return null;
		}
	}

	private static byte[] read(PackResources pack, Identifier id) {
		IoSupplier<InputStream> in = pack.getResource(PackType.CLIENT_RESOURCES, id);
		if (in == null) return null;
		try (InputStream s = in.get()) {
			return s.readAllBytes();
		} catch (IOException e) {
			return null;
		}
	}

	private static byte[] game(Identifier id) {
		return read(net.minecraft.client.Minecraft.getInstance().getVanillaPackResources().fullResources(), id);
	}

	private static JsonElement json(byte[] b) {
		if (b == null) return null;
		try {
			return JsonParser.parseString(new String(b, StandardCharsets.UTF_8));
		} catch (RuntimeException e) {
			return null;
		}
	}

	private static Identifier modelFile(Identifier id) {
		return id.withPath(p -> "models/" + p + ".json");
	}

	private static final String OWN = "|own", GAME = "|game", SHEET = "|sheet";

	/** Target -> own: models of the style, game: normal models instead of those of a resource pack, sheet: unfolded crystal. */
	private static Map<String, String> wanted(Below below) {
		Map<String, String> out = new HashMap<>();
		for (Target t : Target.ALL) {
			Style s = Styles.find(t, Config.of(t).style);
			Map<String, Opener> pack = JarPacks.files(t, s);
			boolean own = pack != null && has(t, pack), game = (own || paints(t, s)) && foreign(t, below);
			String what = (own ? s.id() + OWN : "") + (game ? GAME : "");
			if (t.shape == Target.Shape.CRYSTAL && sheet(t, s, own ? pack : Map.of(), game, below)) what += SHEET;
			if (!what.isEmpty()) out.put(t.id, what);
		}
		return out;
	}

	/** True if the style has pictures that are shown by means of a model. */
	private static boolean paints(Target t, Style s) {
		if (s.effect() != Style.Effect.IMAGES) return false;
		for (Tex tex : t.textures) if ((tex.kind() == Tex.Kind.ITEM || tex.kind() == Tex.Kind.BLOCK) && s.images().containsKey(tex.file())) return true;
		return false;
	}

	/** True if a resource pack has changed the models so much that the pictures of a style would not fit or not be seen. */
	private static boolean foreign(Target t, Below below) {
		Set<Identifier> known = new java.util.HashSet<>();
		for (Tex tex : t.textures) known.add(tex.id());
		List<String> roots = roots(t);
		for (String r : roots) if (json(game(Identifier.withDefaultNamespace(r))) instanceof JsonObject o) known.addAll(pictures(o));
		for (String r : roots) {
			Identifier id = Identifier.withDefaultNamespace(r);
			byte[] now = below.top(id), normal = game(id);
			if (now == null || normal == null || java.util.Arrays.equals(now, normal)) continue;
			JsonElement e = json(now);
			if (e == null || e.equals(json(normal))) continue; // the game cannot read it either
			if (r.startsWith("models/") ? strange(e, id, known, below, 0) : strangeReference(e, known, below)) return true;
		}
		return false;
	}

	private static boolean strangeReference(JsonElement e, Set<Identifier> known, Below below) {
		if (e instanceof JsonArray a) {
			for (JsonElement v : a) if (strangeReference(v, known, below)) return true;
		} else if (e instanceof JsonObject o) {
			for (String key : o.keySet()) {
				JsonElement v = o.get(key);
				if ((key.equals("model") || key.equals("base")) && v instanceof JsonPrimitive p) {
					Identifier id = Identifier.tryParse(p.getAsString());
					if (id == null) return true;
					Identifier file = modelFile(id);
					if (strange(json(below.top(file)), file, known, below, 0)) return true;
				} else if (strangeReference(v, known, below)) return true;
			}
		}
		return false;
	}

	/** Shapes of its own, or pictures that do not belong to the target. */
	private static boolean strange(JsonElement e, Identifier file, Set<Identifier> known, Below below, int depth) {
		if (!(e instanceof JsonObject o) || depth > 8) return true;
		if (!known.containsAll(pictures(o))) return true;
		if (o.has("elements") && !e.equals(json(game(file)))) return true;
		if (!(o.get("parent") instanceof JsonPrimitive p)) return false;
		Identifier parent = Identifier.tryParse(p.getAsString());
		if (parent == null) return true;
		if (parent.getPath().startsWith("builtin/")) return false;
		Identifier up = modelFile(parent);
		return strange(json(below.top(up)), up, known, below, depth + 1);
	}

	private static Set<Identifier> pictures(JsonObject model) {
		Set<Identifier> out = new LinkedHashSet<>();
		if (model.get("textures") instanceof JsonObject textures) {
			for (JsonElement v : textures.asMap().values()) {
				if (!(v instanceof JsonPrimitive p) || p.getAsString().startsWith("#")) continue;
				Identifier id = Identifier.tryParse(p.getAsString());
				if (id != null) out.add(id);
			}
		}
		return out;
	}

	/** True if the crystal item is an unfolded picture and nothing folds it. */
	private static boolean sheet(Target t, Style s, Map<String, Opener> own, boolean game, Below below) {
		Tex tex = t.textures.get(1);
		Style.Img img = s.images().get(tex.file());
		if (img == null) {
			byte[] b = below.top(tex.id().withPath(p -> "textures/" + p + ".png"));
			try {
				img = b == null ? null : Styles.read(new ByteArrayInputStream(b));
			} catch (IOException e) {
				return false;
			}
		}
		if (!CrystalSheet.is(img)) return false;
		String item = "items/end_crystal.json";
		if (own.containsKey("minecraft/" + item)) return false;
		if (!own.containsKey("minecraft/models/item/end_crystal.json") && !game) {
			byte[] now = below.top(Identifier.withDefaultNamespace(item));
			if (now != null && json(now) != null && !json(now).equals(json(game(Identifier.withDefaultNamespace(item))))) return false;
		}
		Identifier model = tex.id();
		for (int depth = 0; depth < 8 && model != null; depth++) {
			Identifier file = modelFile(model);
			Opener mine = own.get(file.getNamespace() + "/" + file.getPath());
			byte[] b = null;
			try {
				b = mine != null ? JarPacks.bytes(mine) : game ? game(file) : below.top(file);
			} catch (IOException e) {
				TextureStyles.LOG.debug("Unreadable model {}", file);
			}
			if (!(json(b) instanceof JsonObject o)) return true;
			if (o.has("elements")) return false;
			model = o.get("parent") instanceof JsonPrimitive p ? Identifier.tryParse(p.getAsString()) : null;
		}
		return true;
	}

	/** True if the game must load its models again. */
	static boolean changed() {
		return !wanted(new Below(net.minecraft.client.Minecraft.getInstance().getResourceManager().listPacks().toList())).equals(loaded);
	}

	/** Called whenever the game loads its resources. packs = all others. Returns null if nothing has to be changed. */
	public static JarModels create(List<PackResources> packs) {
		Map<String, String> now = wanted(new Below(packs));
		JarModels pack = new JarModels();
		now.forEach((target, what) -> {
			Target t = Target.of(target);
			if (what.contains(GAME)) {
				for (String r : roots(t)) {
					Identifier id = Identifier.withDefaultNamespace(r);
					byte[] b = game(id);
					if (b != null) pack.files.put(id, b);
				}
			}
			Style s = Styles.find(t, Config.of(t).style);
			if (what.contains(OWN)) new Copy(t, JarPacks.files(t, s), pack.files).run();
			if (what.endsWith(SHEET)) {
				try {
					pack.files.put(Identifier.withDefaultNamespace("models/item/end_crystal.json"), CrystalSheet.model());
				} catch (IOException e) {
					TextureStyles.LOG.warn("Could not read the crystal model", e);
				}
			}
		});
		loaded = now;
		blockPictures = new HashMap<>();
		pack.files.forEach((id, b) -> {
			if (id.getPath().startsWith("textures/block/")) blockPictures.put(id, java.util.Arrays.hashCode(b));
		});
		return pack.files.isEmpty() ? null : pack;
	}

	static boolean blockPicturesChanged() {
		return !blockPictures.equals(shownPictures);
	}

	/** The latest models can be seen from now on. Returns the blocks that look different. */
	public static Set<Identifier> applied() {
		Set<Identifier> out = new java.util.HashSet<>();
		for (Target t : Target.ALL) {
			if (java.util.Objects.equals(loaded.get(t.id), shown.get(t.id))) continue;
			for (String r : roots(t)) if (r.startsWith("blockstates/")) out.add(Identifier.withDefaultNamespace(r.substring(12, r.length() - 5)));
		}
		shown = loaded;
		shownPictures = blockPictures;
		return out;
	}

	/** Files of the game that belong to the target. */
	private static List<String> roots(Target t) {
		if (t.shape == Target.Shape.SHIELD || t.shape == Target.Shape.SKY || t.shape == Target.Shape.FONT) return List.of(); // shields: see ShieldPose
		Set<String> items = new LinkedHashSet<>(), blocks = new LinkedHashSet<>();
		String id = BuiltInRegistries.ITEM.getKey(t.item).getPath();
		if (Target.byItem(t.item) == t) {
			items.add(id);
			if (isBlock(t)) blocks.add(id);
		}
		for (Tex tex : t.textures) if (tex.kind() == Tex.Kind.ITEM) items.add(tex.id().getPath().substring("item/".length()));
		if (id.equals("trident")) items.addAll(List.of("trident_in_hand", "trident_throwing"));
		if (id.equals("respawn_anchor")) for (int i = 0; i < 5; i++) blocks.add(id + "_" + i);
		Set<String> out = new LinkedHashSet<>();
		for (String i : items) out.addAll(List.of("items/" + i + ".json", "models/item/" + i + ".json"));
		for (String b : blocks) out.addAll(List.of("blockstates/" + b + ".json", "models/block/" + b + ".json"));
		return List.copyOf(out);
	}

	static boolean has(Target t, Map<String, Opener> pack) {
		for (String r : roots(t)) if (pack.containsKey("minecraft/" + r)) return true;
		return false;
	}

	/** Picture for an item whose model does not use the usual file name. */
	static Opener firstLayer(Tex tex, Map<String, Opener> pack) {
		Identifier model = tex.id();
		try {
			for (int depth = 0; depth < 8 && model != null; depth++) {
				Opener file = pack.get(model.getNamespace() + "/models/" + model.getPath() + ".json");
				String text = file == null ? null : JarPacks.text(file);
				if (text == null) return null;
				JsonObject json = JsonParser.parseString(text).getAsJsonObject();
				if (json.has("textures")) {
					JsonObject textures = json.getAsJsonObject("textures");
					Set<String> keys = new LinkedHashSet<>(List.of("layer0", "particle"));
					keys.addAll(textures.keySet());
					for (String key : keys) {
						Identifier id = textures.get(key) instanceof JsonPrimitive p ? Identifier.tryParse(p.getAsString()) : null;
						Opener picture = id == null ? null : pack.get(id.getNamespace() + "/textures/" + id.getPath() + ".png");
						if (picture != null) return picture;
					}
				}
				model = json.has("parent") ? Identifier.tryParse(json.get("parent").getAsString()) : null;
			}
		} catch (RuntimeException e) {
			TextureStyles.LOG.debug("Unreadable model {}", model);
		}
		return null;
	}
	// ---- copying ----

	/** Stands in for pictures that a pack names but does not have. Otherwise they would be purple and black. */
	private static final byte[] EMPTY = empty();

	private static byte[] empty() {
		try {
			return Styles.png(new Style.Img(16, 16, new int[256]));
		} catch (IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	private static final class Copy {
		private final Target t;
		private final Map<String, Opener> pack;
		private final Map<Identifier, byte[]> out;
		/** Blocks and items have separate atlases, and one model can only use one of them. */
		private final String atlas;
		private final Map<String, String> models = new HashMap<>();

		Copy(Target t, Map<String, Opener> pack, Map<Identifier, byte[]> out) {
			this.t = t;
			this.pack = pack;
			this.out = out;
			atlas = isBlock(t) ? "block/" : "item/";
		}

		void run() {
			for (String root : roots(t)) {
				Opener file = pack.get("minecraft/" + root);
				if (file == null) continue;
				try {
					JsonElement json = JsonParser.parseString(JarPacks.text(file));
					if (root.startsWith("models/")) {
						model(json.getAsJsonObject());
						CuboidModel.fromStream(new StringReader(json.toString()));
					} else {
						references(json);
						if (root.startsWith("items/")) ClientItem.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
						else BlockStateModelDispatcher.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
					}
					put(Identifier.withDefaultNamespace(root), json);
				} catch (Exception e) {
					// Made for another version of the game: the normal model stays.
					TextureStyles.LOG.warn("Skipping model {} of {}: {}", root, t.id, e.toString());
				}
			}
		}

		private void put(Identifier id, JsonElement json) {
			out.put(id, json.toString().getBytes(StandardCharsets.UTF_8));
		}

		/** Item definitions and blockstates name their models in many places. */
		private void references(JsonElement e) {
			if (e instanceof JsonArray a) a.forEach(this::references);
			if (!(e instanceof JsonObject o)) return;
			for (String key : List.copyOf(o.keySet())) {
				JsonElement v = o.get(key);
				if ((key.equals("model") || key.equals("base")) && v instanceof JsonPrimitive) o.addProperty(key, copyModel(v.getAsString()));
				else references(v);
			}
		}

		private void model(JsonObject o) {
			// Gone since item definitions exist.
			if (o.has("parent") && o.get("parent").getAsString().endsWith("builtin/entity")) o.remove("parent");
			if (o.has("parent")) o.addProperty("parent", copyModel(o.get("parent").getAsString()));
			o.remove("overrides"); // only used by old versions
			if (!o.has("textures")) return;
			JsonObject textures = o.getAsJsonObject("textures");
			for (String key : List.copyOf(textures.keySet())) {
				if (textures.get(key) instanceof JsonPrimitive p) textures.addProperty(key, copyTexture(p.getAsString()));
			}
		}

		private String copyModel(String name) {
			Identifier id = Identifier.tryParse(name);
			if (id == null) return name;
			Opener file = pack.get(id.getNamespace() + "/models/" + id.getPath() + ".json");
			if (file == null) return name;
			String key = id.toString(), known = models.get(key);
			if (known != null) return known;
			Identifier copy = own("", id);
			models.put(key, copy.toString());
			try {
				JsonObject json = JsonParser.parseString(JarPacks.text(file)).getAsJsonObject();
				model(json);
				CuboidModel.fromStream(new StringReader(json.toString()));
				put(copy.withPath(p -> "models/" + p + ".json"), json);
			} catch (Exception e) {
				TextureStyles.LOG.warn("Skipping model {} of {}: {}", name, t.id, e.toString());
				models.put(key, name);
			}
			return models.get(key);
		}

		private String copyTexture(String name) {
			if (name.startsWith("#")) return name;
			Identifier id = Identifier.tryParse(name);
			if (id == null) return name;
			// The textures of the target are painted by the mod, with all color settings.
			for (Tex tex : t.textures) if (tex.id().equals(id) && id.getPath().startsWith(atlas)) return name;
			String path = id.getNamespace() + "/textures/" + id.getPath() + ".png";
			Opener file = pack.get(path);
			if (file == null) {
				Opener game = vanilla(id);
				// The game's own picture works as it is, unless it lies in the other atlas.
				if (game != null && id.getPath().startsWith(atlas)) return name;
				file = game != null ? game : () -> new ByteArrayInputStream(EMPTY);
			}
			Identifier copy = own(atlas, id);
			try {
				out.put(copy.withPath(p -> "textures/" + p + ".png"), JarPacks.bytes(file));
				Opener meta = pack.get(path + ".mcmeta");
				if (meta != null) out.put(copy.withPath(p -> "textures/" + p + ".png.mcmeta"), JarPacks.bytes(meta));
			} catch (IOException e) {
				TextureStyles.LOG.warn("Skipping texture {} of {}", name, t.id, e);
				return name;
			}
			return copy.toString();
		}

		private static Opener vanilla(Identifier id) {
			var pack = net.minecraft.client.Minecraft.getInstance().getVanillaPackResources().fullResources();
			IoSupplier<InputStream> in = pack.getResource(PackType.CLIENT_RESOURCES, id.withPath(p -> "textures/" + p + ".png"));
			return in == null ? null : in::get;
		}

		private Identifier own(String folder, Identifier id) {
			return TextureStyles.id(folder + "eclipse/" + t.id + "/" + id.getNamespace() + "/" + id.getPath());
		}
	}

	// ---- the resource pack ----

	@Override
	public IoSupplier<InputStream> getRootResource(String... path) {
		return null;
	}

	@Override
	public IoSupplier<InputStream> getResource(PackType type, Identifier id) {
		byte[] b = type == PackType.CLIENT_RESOURCES ? files.get(id) : null;
		return b == null ? null : () -> new ByteArrayInputStream(b);
	}

	@Override
	public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
		if (type != PackType.CLIENT_RESOURCES) return;
		files.forEach((id, b) -> {
			if (id.getNamespace().equals(namespace) && id.getPath().startsWith(path + "/")) output.accept(id, () -> new ByteArrayInputStream(b));
		});
	}

	@Override
	public Set<String> getNamespaces(PackType type) {
		return type == PackType.CLIENT_RESOURCES ? files.keySet().stream().map(Identifier::getNamespace).collect(Collectors.toSet()) : Set.of();
	}

	@Override
	public <T> T getMetadataSection(MetadataSectionType<T> type) {
		return null;
	}

	@Override
	public PackLocationInfo location() {
		return INFO;
	}

	@Override
	public void close() {}
}
