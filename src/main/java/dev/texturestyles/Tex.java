package dev.texturestyles;

import net.minecraft.resources.Identifier;

/** One texture that belongs to a target. {@code file} is its file name inside a custom style folder. */
public record Tex(Kind kind, Identifier id, String file, Zone zone, boolean extra) {
	Tex(Kind kind, Identifier id, String file, Zone zone) {
		this(kind, id, file, zone, false);
	}

	/** Only changed by packs that bring this picture. All other styles leave it as it is. */
	Tex asExtra() {
		return new Tex(kind, id, file, zone, true);
	}

	/** Colors of plants in the world. */
	static Tex colormap(String name) {
		return new Tex(Kind.COLORMAP, Identifier.withDefaultNamespace("textures/colormap/" + name + ".png"), "colormap_" + name + ".png", Zone.NONE, true);
	}

	public enum Kind { BLOCK, ITEM, GUI, ENTITY, SHIELD, FONT, SKY, COLORMAP }

	/** How the pixels of a texture are divided into "frame" and "core". */
	public enum Zone { NONE, VIVID, VIVID_OR_BRIGHT, CRYSTAL_MODEL, CRYSTAL_ITEM }

	public static final int KEEP = -1, FRAME = 0, CORE = 1;

	static Tex block(String name, Zone zone) {
		return new Tex(Kind.BLOCK, Identifier.withDefaultNamespace("block/" + name), name + ".png", zone);
	}

	static Tex item(String name, Zone zone) {
		return new Tex(Kind.ITEM, Identifier.withDefaultNamespace("item/" + name), "item_" + name + ".png", zone);
	}

	/** A HUD sprite, for example "heart/full". */
	static Tex hud(String name) {
		return new Tex(Kind.GUI, Identifier.withDefaultNamespace("hud/" + name), name.replace('/', '_') + ".png", Zone.NONE);
	}

	/** Where resource packs keep this texture, below assets/minecraft/. */
	public String packPath() {
		return switch (kind) {
			case BLOCK, ITEM -> "textures/" + id.getPath() + ".png";
			case GUI -> "textures/gui/sprites/" + id.getPath() + ".png";
			case ENTITY, FONT, COLORMAP -> id.getPath();
			case SHIELD -> "textures/" + id.getPath() + ".png";
			case SKY -> ""; // packs name them freely, see Packs
		};
	}

	/** Where packs for Minecraft before 26.1 keep it. */
	String oldPackPath() {
		return kind == Kind.SHIELD ? packPath().replace("entity/shield/", "entity/") : packPath();
	}

	/** A picture with all letters. */
	static Tex font(String name) {
		return new Tex(Kind.FONT, Identifier.withDefaultNamespace("textures/font/" + name + ".png"), name + ".png", Zone.NONE);
	}

	/** Shields have an atlas of their own. */
	static Tex shield(String path, String file) {
		return new Tex(Kind.SHIELD, Identifier.withDefaultNamespace(path), file, Zone.NONE);
	}

	/** Own pictures replace the whole texture and keep their resolution. */
	boolean wholeSheet() {
		return kind == Kind.ENTITY || kind == Kind.SHIELD;
	}

	boolean anchor() {
		return file.startsWith("respawn_anchor");
	}

	static Tex sky(String file) {
		return new Tex(Kind.SKY, TextureStyles.id("sky/" + file), file, Zone.NONE);
	}

	/** Belongs to a texture of the game. */
	boolean inGame() {
		return kind != Kind.FONT && kind != Kind.SKY && kind != Kind.COLORMAP;
	}

	static Tex entity(String path, String file, Zone zone) {
		return new Tex(Kind.ENTITY, Identifier.withDefaultNamespace("textures/" + path + ".png"), file, zone);
	}

	/** u and v are the pixel position in the range 0..1. */
	int zoneOf(int argb, float u, float v) {
		int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
		int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
		boolean vivid = max > 90 && max - min > 0.6F * max;
		return switch (zone) {
			case NONE -> FRAME;
			case VIVID -> vivid ? CORE : FRAME;
			case VIVID_OR_BRIGHT -> vivid || max > 190 ? CORE : FRAME;
			// Model layout: glass top left, inner cube top right, bedrock base in the lower half.
			case CRYSTAL_MODEL -> v >= 0.5F ? KEEP : u >= 0.5F ? CORE : FRAME;
			case CRYSTAL_ITEM -> r > g + 8 ? CORE : FRAME;
		};
	}
}