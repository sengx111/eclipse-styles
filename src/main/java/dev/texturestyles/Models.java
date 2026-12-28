package dev.texturestyles;

import com.mojang.blaze3d.platform.NativeImage;
import dev.texturestyles.Recolor.Original;
import dev.texturestyles.Style.Img;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Draws styled blocks, crystals and items in the menu at full screen resolution. */
public final class Models {
	private static final int MAX_SKINS = 400;
	/** Time for new pictures in one frame. */
	private static final long NANOS = 3_000_000;
	private static final float SIN_45 = (float) Math.sin(Math.PI / 4), TILT = (float) (Math.PI / 3);
	private static int counter;

	/** Texture of one model. A cube has top, side and bottom next to each other. */
	public static final class Skin {
		final Identifier id = TextureStyles.id("skin/" + counter++);
		DynamicTexture texture;
		int w, h, parts = 1, glow = 0xFFFFFF;
		boolean ok;
		/** An unfolded crystal, drawn as a box. */
		boolean sheet;
		/** Point in time of a moving picture. */
		float phase;
		/** Only for the enchantment glint: the finished glint texture and the chestplate below it. */
		Img glint, item;
		long drawn;

		void set(Img[] images) {
			int width = 0, height = 1;
			for (Img i : images) {
				if (i == null) return;
				width = Math.max(width, i.w());
				height = Math.max(height, i.h());
			}
			parts = images.length;
			if (texture == null || w != width || h != height) {
				w = width;
				h = height;
				texture = new DynamicTexture(() -> "Eclipse Styles skin", w * parts, h, false);
				Minecraft.getInstance().getTextureManager().register(id, texture);
			}
			NativeImage out = texture.getPixels();
			for (int p = 0; p < parts; p++) {
				Img s = images[p];
				for (int y = 0; y < h; y++) {
					for (int x = 0; x < w; x++) out.setPixel(p * w + x, y, s.px()[y * s.h() / h * s.w() + x * s.w() / w]);
				}
			}
			texture.upload();
			ok = true;
		}

		void close() {
			if (texture != null) Minecraft.getInstance().getTextureManager().release(id);
			texture = null;
			ok = false;
		}
	}

	private record Key(String target, String style, boolean flat) {}

	/** Least recently shown first. */
	private final LinkedHashMap<Key, Skin> skins = new LinkedHashMap<>(64, 0.75F, true);
	private final Map<Key, Integer> versions = new HashMap<>();
	private int version, made;
	private long since;

	/** Call once per frame. New pictures are spread over several frames to avoid stutter. */
	public void beginFrame() {
		made = 0;
		Iterator<Map.Entry<Key, Skin>> old = skins.entrySet().iterator();
		while (skins.size() > MAX_SKINS) {
			Map.Entry<Key, Skin> e = old.next();
			e.getValue().close();
			versions.remove(e.getKey());
			old.remove();
		}
	}

	/** True if there is still time for one more new picture. At least one is always made. */
	private boolean free() {
		if (made++ == 0) since = System.nanoTime();
		return made == 1 || System.nanoTime() - since < NANOS;
	}

	/** Sliders changed: build all pictures again. */
	public void invalidate() {
		version++;
	}

	public void close() {
		skins.values().forEach(Skin::close);
		skins.clear();
		versions.clear();
	}

	/** Cards that show something moving: phase is 0 at rest and changes while the mouse is over the card. */
	Skin moving(Target t, Style style, float phase) {
		Key key = new Key(t.id, style.id(), false);
		Skin skin = skins.computeIfAbsent(key, k -> new Skin());
		boolean old = versions.getOrDefault(key, -1) != version;
		if (old && free() || !old && skin.phase != phase) {
			versions.put(key, version);
			skin.phase = phase;
			skin.set(new Img[]{Sky.view(style, Config.of(t), phase * Mth.TWO_PI)});
		}
		return skin.ok ? skin : null;
	}

	private static final int GLINT_SIZE = 64;
	private static final long GLINT_MILLIS = 30;

	/** A chestplate with exactly the glint that worn armor has at this moment. */
	Skin glint(Target t, Style style) {
		Key key = new Key(t.id, style.id(), false);
		Skin skin = skins.computeIfAbsent(key, k -> new Skin());
		long now = net.minecraft.util.Util.getMillis();
		if (versions.getOrDefault(key, -1) != version && free()) {
			versions.put(key, version);
			Tex tex = t.textures.get(1);
			Original o = TextureSwapper.base(tex, style);
			String armor = Mannequin.Armor.current().name().toLowerCase(java.util.Locale.ROOT);
			skin.item = item((armor.equals("gold") ? "golden" : armor) + "_chestplate");
			skin.glint = o == null ? null : new Img(o.img().w(), o.img().h(), Recolor.apply(tex, o, style, Config.of(t)));
			skin.drawn = 0;
		}
		if (skin.glint != null && skin.item != null && now - skin.drawn >= GLINT_MILLIS) {
			skin.drawn = now;
			skin.set(new Img[]{shine(skin.item, skin.glint, Mannequin.Armor.current() == Mannequin.Armor.LEATHER)});
		}
		return skin.ok ? skin : null;
	}

	/** Same calculation as the glint shader of the game, with the texture positions of the armor model. */
	private static Img shine(Img item, Img glint, boolean leather) {
		int size = GLINT_SIZE;
		Matrix4f move = net.minecraft.client.renderer.rendertype.TextureTransform.ARMOR_ENTITY_GLINT_TEXTURING.createMatrix();
		float strength = Minecraft.getInstance().options.glintStrength().get().floatValue();
		int[] out = new int[size * size];
		float[] q = new float[4];
		Vector3f uv = new Vector3f();
		for (int i = 0; i < out.length; i++) {
			int px = i % size, py = i / size, c = item.px()[py * item.h() / size * item.w() + px * item.w() / size];
			if (c >>> 24 < 16) continue;
			// Sleeves and chest are in different places of the 64x32 armor sheet.
			float x = (px + 0.5F) * 16 / size, y = (py + 0.5F) * 16 / size;
			float u = x < 4 ? 44 + x : x < 12 ? 16 + x : 60 - x, v = 20 + Mth.clamp((y - 1.5F) / 13, 0, 1) * 12;
			move.transformPosition(uv.set(u / 64, v / 32, 0));
			sample(glint, uv.x, uv.y, q);
			float r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
			if (leather) {
				r *= 0.63F;
				g *= 0.4F;
				b *= 0.25F;
			}
			if (q[0] >= 25.5F) {
				r += q[1] * q[1] * strength * strength / 255;
				g += q[2] * q[2] * strength * strength / 255;
				b += q[3] * q[3] * strength * strength / 255;
			}
			out[i] = Recolor.pack(255, r, g, b);
		}
		return new Img(size, size, out);
	}

	/** Smooth and repeating, like the graphics card does it. Result: alpha, red, green, blue. */
	private static void sample(Img img, float u, float v, float[] out) {
		float x = u * img.w() - 0.5F, y = v * img.h() - 0.5F;
		int x0 = Mth.floor(x), y0 = Mth.floor(y);
		float fx = x - x0, fy = y - y0;
		java.util.Arrays.fill(out, 0);
		for (int k = 0; k < 4; k++) {
			int c = img.px()[Math.floorMod(y0 + (k >> 1), img.h()) * img.w() + Math.floorMod(x0 + (k & 1), img.w())];
			float part = ((k & 1) == 0 ? 1 - fx : fx) * (k >> 1 == 0 ? 1 - fy : fy);
			out[0] += (c >>> 24) * part;
			out[1] += (c >> 16 & 255) * part;
			out[2] += (c >> 8 & 255) * part;
			out[3] += (c & 255) * part;
		}
	}
	private static final Map<String, Img> ITEMS = new HashMap<>();

	private static Img item(String name) {
		return ITEMS.computeIfAbsent(name, k -> {
			try (java.io.InputStream in = Minecraft.getInstance().getResourceManager().open(Identifier.withDefaultNamespace("textures/item/" + k + ".png"))) {
				Img img = Styles.read(in);
				return img.h() > img.w() ? new Img(img.w(), img.w(), java.util.Arrays.copyOf(img.px(), img.w() * img.w())) : img;
			} catch (java.io.IOException e) {
				TextureStyles.LOG.warn("Could not read item {}", k, e);
				return null;
			}
		});
	}

	/** Returns the skin for a card, or null if it is not ready yet. flat = the item instead of the model. */
	public Skin get(Target t, Style style, boolean flat) {
		if (t.shape == Target.Shape.SKY) return moving(t, style, 0);
		if (t.id.equals("glint") && !flat) return glint(t, style);
		Key key = new Key(t.id, style.id(), flat);
		Skin skin = skins.computeIfAbsent(key, k -> new Skin());
		if (versions.getOrDefault(key, -1) != version && free()) {
			versions.put(key, version);
			boolean cracks = t.id.equals(CRACKS) && !flat;
			int[] wanted = cracks ? STAGES : t.shape == Target.Shape.CUBE ? t.faces : new int[]{flat && t.textures.size() > 1 ? 1 : 0};
			if (!cracks && !flat && (t.shape == Target.Shape.FLAT || t.shape == Target.Shape.SHIELD) && style.effect() == Style.Effect.IMAGES) {
				// Show something the style really changes.
				for (int i = 0; i < t.textures.size(); i++) {
					if (style.images().containsKey(t.textures.get(i).file())) {
						wanted[0] = i;
						break;
					}
				}
			}
			Img[] images = new Img[wanted.length];
			for (int i = 0; i < wanted.length; i++) {
				Tex tex = t.textures.get(wanted[i]);
				Original o = TextureSwapper.base(tex, style);
				if (o == null) continue;
				o = o.firstFrame();
				int[] px = Recolor.apply(tex, o, style, Config.of(t));
				Recolor.grass(tex, px, GrassColors.preview(style));
				GrassColors.side(tex, px, o.img().w(), style);
				if (tex.anchor() && Config.of(t).glow) Bloom.bake(px, o.img().w(), Config.of(t).glowStrength);
				images[i] = new Img(o.img().w(), o.img().h(), px);
				// Ten pictures side by side must not become too large.
				while (cracks && images[i].w() > 128 && images[i].w() % 2 == 0 && images[i].h() % 2 == 0) images[i] = half(images[i]);
				if (t.shape == Target.Shape.CRYSTAL) skin.sheet = flat && CrystalSheet.is(images[i]);
				if (i == 0 && t.shape == Target.Shape.CRYSTAL) skin.glow = Recolor.glowColor(tex, o, px);
			}
			skin.set(images);
		}
		return skin.ok ? skin : null;
	}

	private static final String CRACKS = "break_animation";
	/** Places of destroy_stage_0 to 9 in the list of textures. */
	private static final int[] STAGES = {1, 2, 3, 4, 5, 6, 7, 0, 8, 9};
	private static final int STAGE_MILLIS = 140;

	private static Img half(Img img) {
		int w = img.w() / 2, h = img.h() / 2;
		int[] px = new int[w * h];
		for (int i = 0; i < px.length; i++) px[i] = img.px()[i / w * 2 * img.w() + i % w * 2];
		return new Img(w, h, px);
	}

	/** Draws the model that fits the target. turn is an angle, moving = crystal in motion. */
	public static void draw(GuiGraphicsExtractor g, Target t, Skin s, float cx, float cy, float size, float turn, boolean flat) {
		if (s == null || t.shape == Target.Shape.FONT) return;
		Shapes.Mesh m = new Shapes.Mesh();
		if (s.parts == STAGES.length && t.id.equals(CRACKS)) {
			// The block breaks again and again, the last picture stays a little longer.
			int stage = (int) Math.min(STAGES.length - 1, net.minecraft.util.Util.getMillis() / STAGE_MILLIS % (STAGES.length + 2));
			float k = size * 0.82F / Math.max(s.w, s.h), w = s.w * k / 2, h = s.h * k / 2, u0 = stage / (float) s.parts, u1 = (stage + 1) / (float) s.parts;
			m.add(cx - w, cy - h, u0, 0, -1).add(cx - w, cy + h, u0, 1, -1).add(cx + w, cy + h, u1, 1, -1).add(cx + w, cy - h, u1, 0, -1);
		} else if (s.sheet) {
			// Same size and rotation as the model has in the inventory.
			float k = size * 0.45F / 16;
			Matrix4f core = new Matrix4f().translate(cx, cy, 0).scale(k, -k, k).rotateX(rad(45)).rotateY(rad(45));
			Matrix4f glass = new Matrix4f(core).rotateX(rad(-45)), glass2 = new Matrix4f(core).rotateZ(rad(-45));
			box(m, glass2, 10.5F, s, false, SHEET_GLASS);
			box(m, glass, 10, s, false, SHEET_GLASS);
			box(m, core, 8, s, true, SHEET_CORE);
			box(m, glass, 10, s, true, SHEET_GLASS);
			box(m, glass2, 10.5F, s, true, SHEET_GLASS);
		} else if (flat || t.shape == Target.Shape.FLAT || t.shape == Target.Shape.SKY) {
			// Of long bars only the left end, otherwise nothing could be recognized.
			float part = Math.min(1, 3F * s.h / s.w), sw = s.w * part;
			float k = size * 0.82F / Math.max(sw, s.h), w = sw * k / 2, h = s.h * k / 2;
			m.add(cx - w, cy - h, 0, 0, -1).add(cx - w, cy + h, 0, 1, -1).add(cx + w, cy + h, part, 1, -1).add(cx + w, cy - h, part, 0, -1);
		} else if (t.shape == Target.Shape.SHIELD) {
			shield(m, cx, cy, size, turn);
		} else if (t.shape == Target.Shape.CUBE) {
			float k = size * 0.56F;
			box(m, new Matrix4f().translate(cx, cy, 0).scale(k, -k, k).rotateX(rad(30)).rotateY(rad(45) + turn), 0.5F, s, true, -1);
		} else {
			// Same rotations as in the world. The cubes sit inside each other, so back to front is known in advance.
			float k = size * 0.5F / 7F;
			Matrix4f outer = new Matrix4f().translate(cx, cy, 0).scale(k, -k, k).rotateX(rad(18)).rotateY(turn).rotate(TILT, SIN_45, 0, SIN_45);
			Matrix4f inner = new Matrix4f(outer).scale(0.875F).rotate(TILT, SIN_45, 0, SIN_45).rotateY(turn);
			Matrix4f core = new Matrix4f(inner).scale(0.765625F).rotate(TILT, SIN_45, 0, SIN_45).rotateY(turn);
			box(m, outer, 4, s, false, 0);
			box(m, inner, 4, s, false, 0);
			box(m, core, 4, s, true, 32);
			box(m, inner, 4, s, true, 0);
			box(m, outer, 4, s, true, 0);
		}
		m.draw(g, s.texture);
	}

	/** Square of blocks. cx, cy is the middle of its surface, size the width of one block. */
	static void ground(GuiGraphicsExtractor g, Skin s, float cx, float cy, float size, int blocks, float tilt, float yaw) {
		Shapes.Mesh out = new Shapes.Mesh();
		Matrix4f view = new Matrix4f().translate(cx, cy, 0).scale(size, -size, size).rotateX(tilt).rotateY(yaw);
		for (int i = 0; i < blocks * blocks; i++) {
			// From back to front.
			box(out, new Matrix4f(view).translate((blocks - 1) / 2F - i % blocks, -0.5F, i / blocks - (blocks - 1) / 2F), 0.5F, s, true, -1);
		}
		out.draw(g, s.texture);
	}

	/** The shield as it looks in the inventory. */
	private static void shield(Shapes.Mesh out, float cx, float cy, float size, float turn) {
		float k = size / 25;
		Matrix4f m = new Matrix4f().translate(cx, cy, 0).scale(k, -k, k).rotateXYZ(rad(15), rad(-25), rad(-5)).rotateY(turn).scale(1, -1, -1).translate(0, 0, 1.5F);
		boolean front = m.transformDirection(new Vector3f(0, 0, -1)).z > 0;
		// The grip is behind the plate.
		if (front) cuboid(out, m, -1, -3, -1, 2, 6, 6, 26, 0);
		cuboid(out, m, -6, -11, -2, 12, 22, 1, 0, 0);
		if (!front) cuboid(out, m, -1, -3, -1, 2, 6, 6, 26, 0);
	}

	/** A box of an entity model on a 64x64 sheet, y points down. */
	private static void cuboid(Shapes.Mesh out, Matrix4f m, float x, float y, float z, int dx, int dy, int dz, int u, int v) {
		float X = x + dx, Y = y + dy, Z = z + dz;
		int a = u + dz, b = a + dx, c = b + dz, e = c + dx, top = v + dz, end = top + dy;
		// four corners, texture u and v of the first and third corner, normal
		float[][] faces = {
			{X, y, z, x, y, z, x, Y, z, X, Y, z, b, top, a, end, 0, 0, -1}, {x, y, Z, X, y, Z, X, Y, Z, x, Y, Z, e, top, c, end, 0, 0, 1},
			{x, y, z, x, y, Z, x, Y, Z, x, Y, z, a, top, u, end, -1, 0, 0}, {X, y, Z, X, y, z, X, Y, z, X, Y, Z, c, top, b, end, 1, 0, 0},
			{X, y, Z, x, y, Z, x, y, z, X, y, z, b, v, a, top, 0, -1, 0}, {X, Y, z, x, Y, z, x, Y, Z, X, Y, Z, b + dx, top, b, v, 0, 1, 0}
		};
		for (float[] f : faces) {
			Vector3f n = m.transformDirection(new Vector3f(f[16], f[17], f[18])).normalize();
			if (n.z <= 0.001F) continue;
			int l = (int) (255 * Math.min(1, 0.72F + 0.28F * n.z - 0.12F * n.y)), color = 0xFF000000 | l << 16 | l << 8 | l;
			float inU = f[12] > f[14] ? 0.01F : -0.01F, inV = f[15] > f[13] ? 0.01F : -0.01F;
			float u0 = (f[12] - inU) / 64, u1 = (f[14] + inU) / 64, v0 = (f[13] + inV) / 64, v1 = (f[15] - inV) / 64;
			Vector3f[] p = new Vector3f[4];
			for (int i = 0; i < 4; i++) p[i] = m.transformPosition(new Vector3f(f[i * 3], f[i * 3 + 1], f[i * 3 + 2]));
			// The menu wants one winding only: down along the left side first.
			boolean swap = (p[1].x - p[0].x) * (p[3].y - p[0].y) - (p[1].y - p[0].y) * (p[3].x - p[0].x) > 0;
			float[][] uv = {{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}};
			for (int i = 0; i < 4; i++) {
				int q = swap ? (4 - i) % 4 : i;
				out.add(p[q].x, p[q].y, uv[q][0], uv[q][1], color);
			}
		}
	}

	private static float rad(float degrees) {
		return (float) Math.toRadians(degrees);
	}

	private static final int SHEET_GLASS = -2, SHEET_CORE = -3;

	/** Adds either the front or the back faces. sheetX: position on the 64x32 crystal sheet, or -1 for a block. */
	private static void box(Shapes.Mesh out, Matrix4f m, float r, Skin s, boolean front, int sheetX) {
		// corner (u0,v0), corner (u1,v0), corner (u0,v1), normal
		float[][] faces = {
			{-r, r, -r, r, r, -r, -r, r, r, 0, 1, 0}, {-r, -r, r, r, -r, r, -r, -r, -r, 0, -1, 0},
			{-r, r, r, r, r, r, -r, -r, r, 0, 0, 1}, {r, r, r, r, r, -r, r, -r, r, 1, 0, 0},
			{r, r, -r, -r, r, -r, r, -r, -r, 0, 0, -1}, {-r, r, -r, -r, r, r, -r, -r, -r, -1, 0, 0}
		};
		int[][] cells = {{8, 0}, {16, 0}, {8, 8}, {16, 8}, {24, 8}, {0, 8}};
		for (int i = 0; i < 6; i++) {
			float[] f = faces[i];
			Vector3f n = m.transformDirection(new Vector3f(f[9], f[10], f[11])).normalize();
			if (n.z > 0 != front) continue;
			Vector3f a = m.transformPosition(new Vector3f(f[0], f[1], f[2]));
			Vector3f b = m.transformPosition(new Vector3f(f[3], f[4], f[5]));
			Vector3f c = m.transformPosition(new Vector3f(f[6], f[7], f[8]));
			float light = Math.min(1, 0.74F + 0.3F * Math.abs(n.y) - 0.13F * n.x) * (front ? 1 : 0.62F);
			int l = (int) (255 * light), color = 0xFF000000 | l << 16 | l << 8 | l;
			float u0, u1, v0, v1;
			if (sheetX <= SHEET_GLASS) {
				int[][] sides = {{1, 0}, {2, 0}, {3, 1}, {0, 1}, {1, 1}, {2, 1}};
				u0 = sides[i][0] / 4F;
				u1 = u0 + 0.25F;
				v0 = (sides[i][1] + (sheetX == SHEET_CORE ? 2 : 0)) / 4F;
				v1 = v0 + 0.25F;
			} else if (sheetX < 0) {
				int part = Math.min(s.parts - 1, i == 0 ? 0 : i == 1 ? 2 : 1);
				u0 = part / (float) s.parts;
				u1 = (part + 1) / (float) s.parts;
				v0 = 0;
				v1 = 1;
			} else {
				u0 = (sheetX + cells[i][0]) / 64F;
				u1 = u0 + 8 / 64F;
				v0 = cells[i][1] / 32F;
				v1 = v0 + 8 / 32F;
			}
			// Stay a tiny bit inside, otherwise neighboring pixels shine through at the edges.
			float e = 0.02F / (s.w * s.parts), ev = 0.02F / s.h;
			out.add(a.x, a.y, u0 + e, v0 + ev, color).add(c.x, c.y, u0 + e, v1 - ev, color)
				.add(b.x + c.x - a.x, b.y + c.y - a.y, u1 - e, v1 - ev, color).add(b.x, b.y, u1 - e, v0 + ev, color);
		}
	}
}