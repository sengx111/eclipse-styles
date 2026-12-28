package dev.texturestyles;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.texturestyles.Recolor.Original;
import dev.texturestyles.Style.Img;
import dev.texturestyles.mixin.AnimationAccessor;
import dev.texturestyles.mixin.GameRendererAccessor;
import dev.texturestyles.mixin.GuiRendererInvoker;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;

/** Puts styled pixels into the game's textures. */
public final class TextureSwapper {
	/** Sprites are enlarged to about this size, so that HD textures can be swapped in at any time. */
	private static final int SPRITE_SIZE = 64, SHIELD_SIZE = 256;
	/** Entity textures as the resource packs deliver them. */
	private static final Map<Identifier, Original> ENTITY = new HashMap<>();
	private static final Map<String, Integer> GLOW = new HashMap<>();
	private static final Identifier CORE_ID = TextureStyles.id("crystal_core");
	/** Only the inner cube of the crystal, waiting to be uploaded. */
	private static Img core;
	private static boolean uploading;

	private TextureSwapper() {}

	public record Loaded(Original original, int factor, int[] styled) {}

	private record Use(Target target, Tex tex) {}

	private static Use find(Identifier id, boolean entity) {
		for (Target t : Target.ALL) {
			for (Tex tex : t.textures) if (tex.kind() == Tex.Kind.ENTITY == entity && tex.id().equals(id)) return new Use(t, tex);
		}
		return null;
	}

	// ---- while the game loads textures ----

	/** Called from worker threads. Returns null for sprites that have no styles. */
	public static Loaded onSprite(Identifier name, NativeImage image, int w, int h) {
		Use use = find(name, false);
		if (use == null) return null;
		int factor = Math.max(1, (use.tex.kind() == Tex.Kind.SHIELD ? SHIELD_SIZE : SPRITE_SIZE) / Math.max(w, h));
		Img img = new Img(image.getWidth(), image.getHeight(), image.getPixels());
		if (factor > 1) img = Recolor.enlarge(img, factor);
		Original o = Original.of(use.tex, img, h * factor);
		Config.Entry cfg = Config.of(use.target);
		return new Loaded(o, factor, Recolor.apply(use.tex, o, Styles.find(use.target, cfg.style), cfg));
	}

	/** Returns the image to load instead, or null to load the given one. */
	public static NativeImage onEntityTexture(Identifier id, NativeImage image) {
		if (uploading) return null;
		Use use = find(id, true);
		if (use == null) return null;
		ENTITY.put(id, Original.of(use.tex, new Img(image.getWidth(), image.getHeight(), image.getPixels()), image.getHeight()));
		GLOW.remove(use.target.id);
		return styledEntity(use.target, use.tex);
	}

	// ---- when the player changes something ----

	public static void apply(Target t) {
		if (t.shape == Target.Shape.SKY || t.shape == Target.Shape.FONT) {
			if (t.shape == Target.Shape.SKY) Sky.apply();
			else Fonts.apply();
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		Config.Entry cfg = Config.of(t);
		Style style = Styles.find(t, cfg.style);
		QuietReload.painted(t);
		GLOW.remove(t.id);
		Bloom.version++;
		for (Tex.Kind kind : new Tex.Kind[]{Tex.Kind.BLOCK, Tex.Kind.ITEM, Tex.Kind.GUI, Tex.Kind.SHIELD}) {
			List<TextureAtlasSprite> changed = new ArrayList<>();
			for (Tex tex : t.textures) {
				if (tex.kind() != kind) continue;
				TextureAtlasSprite s = atlas(kind).getSprite(tex.id());
				StyledSprite sprite = (StyledSprite) s.contents();
				if (sprite.texturestyles$original() == null) continue;
				sprite.texturestyles$paint(Recolor.apply(tex, sprite.texturestyles$original(), style, cfg));
				uploadAnimation(s.contents());
				changed.add(s);
			}
			if (!changed.isEmpty()) ((AtlasUploader) atlas(kind)).texturestyles$upload(changed);
		}
		for (Tex tex : t.textures) {
			if (tex.kind() != Tex.Kind.ENTITY || original(tex) == null) continue;
			if (mc.getTextureManager().getTexture(tex.id()) instanceof EntityUploader up) {
				uploading = true;
				try (NativeImage img = styledEntity(t, tex)) {
					up.texturestyles$load(img);
				} finally {
					uploading = false;
				}
			}
		}
		if (GrassColors.is(t)) GrassColors.apply();
		// Hotbar and inventory icons are cached images, so have them drawn again.
		((GuiRendererInvoker) ((GameRendererAccessor) mc.gameRenderer).texturestyles$guiRenderer()).texturestyles$invalidateItems();
	}

	/** Shows a newly chosen style. If it needs other models, it appears together with them a moment later. */
	static void choose(Target t) {
		if (needsModels(t)) QuietReload.request(t);
		else apply(t);
	}

	/**
	 * The thin sides of held items are built from the outline of the texture. If a new texture has another outline,
	 * the models must be built again.
	 */
	private static boolean needsModels(Target t) {
		if (t.shape == Target.Shape.SKY || t.shape == Target.Shape.FONT) return false;
		if (JarModels.changed()) return true;
		Config.Entry cfg = Config.of(t);
		for (Tex tex : t.textures) {
			if (tex.kind() != Tex.Kind.ITEM) continue;
			StyledSprite s = (StyledSprite) atlas(tex.kind()).getSprite(tex.id()).contents();
			if (s.texturestyles$original() != null && s.texturestyles$shapeChanged(Recolor.apply(tex, s.texturestyles$original(), Styles.find(t, cfg.style), cfg))) return true;
		}
		return false;
	}

	/** Called when a menu closes: changes from the other menus may need other models, too. */
	static void finish() {
		boolean needed = JarModels.changed();
		for (Target t : Target.ALL) {
			for (Tex tex : t.textures) {
				if (needed) break;
				needed = tex.kind() == Tex.Kind.ITEM && ((StyledSprite) atlas(tex.kind()).getSprite(tex.id()).contents()).texturestyles$shapeChanged();
			}
		}
		if (needed) QuietReload.request(null);
	}
	public interface AtlasUploader {
		void texturestyles$upload(List<TextureAtlasSprite> sprites);
	}

	public interface EntityUploader {
		void texturestyles$load(NativeImage image);
	}

	/** The unstyled texture, or null if the game does not have it. */
	public static Original original(Tex tex) {
		if (!tex.inGame()) return null;
		if (tex.kind() == Tex.Kind.ENTITY) {
			if (!ENTITY.containsKey(tex.id())) Minecraft.getInstance().getTextureManager().getTexture(tex.id());
			return ENTITY.get(tex.id());
		}
		return ((StyledSprite) atlas(tex.kind()).getSprite(tex.id()).contents()).texturestyles$original();
	}

	/**
	 * What a style is applied to. Entity textures are not part of an atlas, so own images replace the original
	 * completely and keep their full resolution.
	 */
	public static Original base(Tex tex, Style style) {
		Original o = original(tex);
		Img own = style.images().get(tex.file());
		return o != null && own != null && tex.wholeSheet() ? Original.of(tex, own, tex.kind() == Tex.Kind.SHIELD ? Math.min(own.w(), own.h()) : own.h()) : o;
	}

	/** Color of the halo that fits the current style. */
	public static int glowColor(Target t) {
		return GLOW.computeIfAbsent(t.id, k -> {
			Tex tex = t.textures.get(0);
			Style style = Styles.find(t, Config.of(t).style);
			Original o = base(tex, style);
			if (o == null) return 0xFFFFFF;
			o = o.firstFrame();
			return Recolor.glowColor(tex, o, Recolor.apply(tex, o, style, Config.of(t).strength, 1, 0, Config.of(t).filter, false));
		});
	}

	/** Texture with nothing but the inner cube. It is drawn a second time without shading, so that it seems to shine. */
	public static Identifier crystalCore() {
		if (core != null) {
			Img c = core;
			core = null;
			NativeImage img = new NativeImage(c.w(), c.h(), false);
			for (int i = 0; i < c.px().length; i++) img.setPixel(i % c.w(), i / c.w(), c.px()[i]);
			Minecraft.getInstance().getTextureManager().register(CORE_ID, new DynamicTexture(() -> "Eclipse Styles crystal core", img));
		}
		return CORE_ID;
	}

	static TextureAtlasSprite block(String name) {
		return atlas(Tex.Kind.BLOCK).getSprite(Identifier.withDefaultNamespace("block/" + name));
	}

	private static TextureAtlas atlas(Tex.Kind kind) {
		return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(switch (kind) {
			case BLOCK -> AtlasIds.BLOCKS;
			case GUI -> AtlasIds.GUI;
			case SHIELD -> AtlasIds.SHIELD_PATTERNS;
			default -> AtlasIds.ITEMS;
		});
	}

	private static NativeImage styledEntity(Target t, Tex tex) {
		Config.Entry cfg = Config.of(t);
		Style style = Styles.find(t, cfg.style);
		Original o = ENTITY.get(tex.id());
		Img own = style.images().get(tex.file());
		if (own != null) o = Original.of(tex, own, own.h());
		int[] px = Recolor.apply(tex, o, style, cfg);
		if (tex.zone() == Tex.Zone.CRYSTAL_MODEL) {
			int[] inner = px.clone();
			for (int i = 0; i < inner.length; i++) if (Recolor.zone(tex, o.img(), o.frameH(), i) != Tex.CORE) inner[i] = 0;
			core = new Img(o.img().w(), o.img().h(), inner);
		}
		NativeImage img = new NativeImage(o.img().w(), o.img().h(), false);
		for (int i = 0; i < px.length; i++) img.setPixel(i % o.img().w(), i / o.img().w(), px[i]);
		return img;
	}

	/** Animated sprites keep one GPU texture per frame. */
	private static void uploadAnimation(SpriteContents c) {
		StyledSprite sprite = (StyledSprite) c;
		NativeImage[] mips = sprite.texturestyles$mips();
		int perRow = mips[0].getWidth() / c.width();
		for (SpriteContents.AnimationState state : sprite.texturestyles$animations()) {
			AnimationAccessor acc = (AnimationAccessor) state;
			acc.texturestyles$frames().forEach((frame, view) -> {
				int x = frame % perRow * c.width(), y = frame / perRow * c.height();
				for (int m = 0; m < mips.length; m++) {
					int w = c.width() >> m, h = c.height() >> m;
					try (NativeImage part = new NativeImage(w, h, false)) {
						for (int py = 0; py < h; py++) for (int px = 0; px < w; px++) part.setPixel(px, py, mips[m].getPixel((x >> m) + px, (y >> m) + py));
						RenderSystem.getDevice().createCommandEncoder().writeToTexture(view.texture(), part, m, 0, 0, 0);
					}
				}
			});
			acc.texturestyles$dirty(true);
		}
	}
}