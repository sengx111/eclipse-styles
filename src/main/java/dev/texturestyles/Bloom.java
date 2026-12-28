package dev.texturestyles;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.resources.palette.PalettedTextureManager;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import org.joml.Vector3f;

/** Light that comes from single pixels: they are fully bright and have a soft shine around them. */
public final class Bloom {
	private static final int LIGHT = 0xF000F0, LATE = 1000;
	private static final float FAR = 32;
	private static final Identifier DOT = TextureStyles.id("bloom_dot");
	private static boolean dotReady;
	private static int counter;

	/** True while an entity is drawn in a menu, where the viewer is always in front. */
	public static boolean gui;

	private Bloom() {}

	/** The shining pixels of one texture, and the same in coarse cells. A cell color of 0 is dark. */
	static final class Source {
		long used;
		final Identifier id;
		/** Same place as the surface itself, or drawn like armor. */
		final RenderType flat, armor;
		final int cw, ch;
		final int[] color;
		final float[] power;
		final boolean moving;

		private Source(float strength, Identifier id, int[] px, int w, int h, float[] mask, int cw, int ch, boolean moving) {
			this.id = id;
			this.cw = cw;
			this.ch = ch;
			this.moving = moving;
			color = new int[cw * ch];
			power = new float[cw * ch];
			NativeImage img = new NativeImage(w, h, false);
			for (int i = 0; i < w * h; i++) img.setPixel(i % w, i / w, Math.round(255 * mask[i]) << 24 | hot(px[i], strength) & 0xFFFFFF);
			Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "Eclipse Styles glow", img));
			flat = RenderTypes.eyes(id);
			armor = RenderType.create("texturestyles_trim_glow", RenderSetup.builder(RenderPipelines.EYES).withTexture("Sampler0", id)
				.setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).sortOnUpload().createRenderSetup());
			float[][] sum = new float[cw * ch][4];
			for (int i = 0; i < w * h; i++) {
				float[] c = sum[i / w * ch / h * cw + i % w * cw / w];
				c[0] += mask[i];
				c[1] += (px[i] >> 16 & 255) * mask[i];
				c[2] += (px[i] >> 8 & 255) * mask[i];
				c[3] += (px[i] & 255) * mask[i];
			}
			for (int i = 0; i < sum.length; i++) {
				float[] c = sum[i];
				if (c[0] <= 0) continue;
				power[i] = c[0] * cw * ch / (w * h);
				// The shine is as bright as possible, only its tone comes from the texture.
				float up = 255 / Math.max(1, Math.max(c[1], Math.max(c[2], c[3])));
				color[i] = Recolor.pack(0, c[1] * up, c[2] * up, c[3] * up);
			}
		}

		void close() {
			Minecraft.getInstance().getTextureManager().release(id);
		}
	}

	/** version -1 = does not depend on the styles. */
	private record Key(Object from, int version, float strength) {}

	private static final long KEEP_MS = 5000;
	private static final Map<Key, Source> SOURCES = new HashMap<>();
	/** Goes up whenever textures change. */
	static volatile int version;

	/** A picture that is not in a texture atlas. */
	public record Pixels(int w, int h, int[] px) {
		public static Pixels of(NativeImage img) {
			int w = img.getWidth(), h = img.getHeight();
			int[] px = new int[w * h];
			for (int i = 0; i < px.length; i++) px[i] = img.getPixel(i % w, i / w);
			return new Pixels(w, h, px);
		}
	}

	private static final Map<PalettedTextureManager.Handle, Pixels> TRIMS = new java.util.WeakHashMap<>();

	public static void trimPicture(PalettedTextureManager.Handle handle, Pixels pixels) {
		TRIMS.put(handle, pixels);
	}

	/** Trims without a palette are normal textures. */
	private static Pixels load(PalettedTextureManager.Handle handle) {
		try (var in = Minecraft.getInstance().getResourceManager().open(handle.textureLocation()); NativeImage img = NativeImage.read(in)) {
			return Pixels.of(img);
		} catch (java.io.IOException e) {
			return new Pixels(1, 1, new int[1]);
		}
	}

	static Source source(TextureAtlasSprite sprite, float strength) {
		SpriteContents c = sprite.contents();
		return source(c, strength, false, () -> {
			NativeImage sheet = ((StyledSprite) c).texturestyles$mips()[0];
			int[] px = new int[c.width() * c.height()];
			for (int i = 0; i < px.length; i++) px[i] = sheet.getPixel(i % c.width(), i / c.width());
			return new Pixels(c.width(), c.height(), px);
		}, ((StyledSprite) c).texturestyles$mips()[0].getHeight() > c.height());
	}

	private static Source source(Object from, float strength, boolean trim, java.util.function.Supplier<Pixels> pixels, boolean moving) {
		Key key = new Key(from, trim ? -1 : version, strength);
		Source old = SOURCES.get(key);
		if (old != null) {
			old.used = net.minecraft.util.Util.getMillis();
			return old;
		}
		Pixels p = pixels.get();
		int w = p.w, h = p.h;
		int[] px = p.px.clone();
		float[] mask;
		if (trim) {
			mask = new float[px.length];
			int max = 1;
			for (int i = 0; i < px.length; i++) {
				if (px[i] >>> 24 < 16) continue;
				mask[i] = 1;
				max = Math.max(max, Math.max(px[i] >> 16 & 255, Math.max(px[i] >> 8 & 255, px[i] & 255)));
			}
			// Dark materials have to shine as well.
			float up = Math.min(3, 255F / max);
			for (int i = 0; i < px.length; i++) px[i] = Recolor.pack(px[i] >>> 24, (px[i] >> 16 & 255) * up, (px[i] >> 8 & 255) * up, (px[i] & 255) * up);
		} else mask = mask(px);
		Source s = new Source(strength, TextureStyles.id("bloom/" + counter++), px, w, h, mask, trim ? 32 : 8, trim ? 16 : 8, moving);
		s.used = net.minecraft.util.Util.getMillis();
		SOURCES.put(key, s);
		return s;
	}

	/** Called between frames: forgets textures that are no longer drawn. */
	static void tidy() {
		if (SOURCES.isEmpty()) return;
		long old = net.minecraft.util.Util.getMillis() - KEEP_MS;
		SOURCES.values().removeIf(s -> {
			if (s.used >= old) return false;
			s.close();
			return true;
		});
	}

	/** Bright pixels lose their color, like a lamp in a photo. */
	private static int hot(int c, float strength) {
		float k = 1 + 0.35F * strength, white = 34 * strength;
		return Recolor.pack(255, (c >> 16 & 255) * k + white, (c >> 8 & 255) * k + white, (c & 255) * k + white);
	}

	/** Finds the bright and colorful spots of a texture, 0 = no light. Never more than about a third of it. */
	static float[] mask(int[] px) {
		float[] score = new float[px.length];
		int[] count = new int[257];
		float max = 0;
		double sum = 0;
		int n = 0;
		for (int i = 0; i < px.length; i++) {
			int c = px[i];
			if (c >>> 24 < 16) continue;
			int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255, hi = Math.max(r, Math.max(g, b)), lo = Math.min(r, Math.min(g, b));
			float s = score[i] = hi / 255F * (0.35F + 0.65F * (hi - lo) / 255F) + Math.max(0, lo - 170) / 255F;
			max = Math.max(max, s);
			sum += s;
			count[Math.min(256, (int) (s * 256))]++;
			n++;
		}
		if (n == 0) return score;
		float mean = (float) (sum / n), limit = 0;
		for (int i = 256, seen = 0; i >= 0; i--) {
			seen += count[i];
			if (seen > n * 0.34F) {
				limit = i / 256F;
				break;
			}
		}
		float from = Math.max(0.26F, Math.min(max - 0.1F, Math.max(limit, mean + 0.3F * (max - mean))));
		for (int i = 0; i < score.length; i++) {
			float t = Mth.clamp((score[i] - from) / 0.1F, 0, 1);
			score[i] = t * t * (3 - 2 * t);
		}
		return score;
	}

	/** Paints the shine into a flat picture, for the cards in the menu. */
	static void bake(int[] px, int w, float strength) {
		int h = px.length / w, r = Math.max(1, w / 14);
		float[] mask = mask(px);
		float[][] c = new float[3][px.length];
		for (int i = 0; i < px.length; i++) for (int k = 0; k < 3; k++) c[k][i] = (px[i] >> 16 - 8 * k & 255) * mask[i];
		for (int k = 0; k < 3; k++) for (int pass = 0; pass < 2; pass++) c[k] = blur(blur(c[k], w, h, r), h, w, r);
		for (int i = 0; i < px.length; i++) {
			int base = mask[i] > 0 ? hot(px[i], strength * mask[i]) : px[i];
			px[i] = Recolor.pack(px[i] >>> 24, (base >> 16 & 255) + c[0][i] * strength, (base >> 8 & 255) + c[1][i] * strength, (base & 255) + c[2][i] * strength);
		}
	}

	/** Mean of the neighbors in a row. The result is turned, so doing it twice blurs both directions. */
	private static float[] blur(float[] from, int w, int h, int r) {
		float[] to = new float[from.length];
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				float sum = 0;
				for (int i = -r; i <= r; i++) if (x + i >= 0 && x + i < w) sum += from[y * w + x + i];
				to[x * h + y] = sum / (2 * r + 1);
			}
		}
		return to;
	}

	// ---- armor trims ----

	/** The tab whose settings belong to this armor, or null. */
	private static Target target(ResourceKey<EquipmentAsset> armor) {
		return armor == EquipmentAssets.NETHERITE ? Target.of("netherite_armor") : armor == EquipmentAssets.DIAMOND ? Target.of("diamond_armor") : null;
	}

	/** Called after the game has drawn a trim. */
	@SuppressWarnings("unchecked")
	public static void trim(ResourceKey<EquipmentAsset> armor, OrderedSubmitNodeCollector out, SubmitNodeCollector all, Model<?> model, Object state, PoseStack pose, PalettedTextureManager.Handle picture) {
		Target t = target(armor);
		if (t == null) return;
		Config.Entry cfg = Config.of(t);
		if (!cfg.glow || cfg.glowStrength <= 0) return;
		Source s = source(picture, cfg.glowStrength, true, () -> TRIMS.computeIfAbsent(picture, Bloom::load), false);
		Model<Object> m = (Model<Object>) model;
		out.submitModel(m, state, pose, s.armor, LIGHT, OverlayTexture.NO_OVERLAY, -1, null, 0);
		Vector3f at = pose.last().pose().transformPosition(new Vector3f());
		if (!gui && at.length() > FAR) return;
		m.setupAnim(state);
		Lights lights = new Lights();
		m.root().visit(pose, (p, path, i, cube) -> {
			Vector3f middle = p.pose().transformPosition(new Vector3f((cube.minX + cube.maxX) / 32, (cube.minY + cube.maxY) / 32, (cube.minZ + cube.maxZ) / 32));
			for (ModelPart.Polygon face : cube.polygons) face(lights, s, p, middle, face, 0.17F * cfg.glowStrength);
		});
		lights.submit(all, pose);
	}

	private static void face(Lights lights, Source s, PoseStack.Pose p, Vector3f middle, ModelPart.Polygon face, float alpha) {
		float u0 = 9, u1 = -9, v0 = 9, v1 = -9;
		for (ModelPart.Vertex v : face.vertices()) {
			u0 = Math.min(u0, v.u());
			u1 = Math.max(u1, v.u());
			v0 = Math.min(v0, v.v());
			v1 = Math.max(v1, v.v());
		}
		if (u1 - u0 < 1E-4F || v1 - v0 < 1E-4F) return;
		Vector3f a = null, b = null, c = null;
		for (ModelPart.Vertex v : face.vertices()) {
			boolean left = v.u() - u0 < 1E-5F, top = v.v() - v0 < 1E-5F;
			Vector3f at = p.pose().transformPosition(new Vector3f(v.worldX(), v.worldY(), v.worldZ()));
			if (left && top) a = at;
			else if (top) b = at;
			else if (left) c = at;
		}
		if (a != null && b != null && c != null) lights.face(s, a, b.sub(a), c.sub(a), middle, u0, u1, v0, v1, (u1 - u0) * s.cw * 2, 4.5F, alpha);
	}

	// ---- soft dots ----

	/** Collects soft dots that face the viewer. Positions are relative to the camera. */
	static final class Lights {
		private float[] data = new float[512];
		private int[] colors = new int[128];
		private int n;

		/** Adds the shining cells of a flat face. right and down lead to its other corners, pixels = its width in pixels. */
		void face(Source s, Vector3f corner, Vector3f right, Vector3f down, Vector3f middle, float u0, float u1, float v0, float v1, float pixels, float reach, float alpha) {
			Vector3f normal = new Vector3f(right).cross(down).normalize(), mid = new Vector3f(corner).add(new Vector3f(right).mul(0.5F)).add(new Vector3f(down).mul(0.5F));
			if (normal.dot(new Vector3f(mid).sub(middle)) < 0) normal.negate();
			Vector3f view = view(mid);
			float k = Mth.clamp(normal.dot(view) * 5, 0, 1);
			if (k <= 0) return;
			float pixel = right.length() / pixels;
			for (int cy = Math.round(v0 * s.ch); cy < Math.min(s.ch, Math.round(v1 * s.ch)); cy++) {
				for (int cx = Math.round(u0 * s.cw); cx < Math.min(s.cw, Math.round(u1 * s.cw)); cx++) {
					int i = cy * s.cw + cx;
					if (s.power[i] < 0.08F) continue;
					float fu = ((cx + 0.5F) / s.cw - u0) / (u1 - u0), fv = ((cy + 0.5F) / s.ch - v0) / (v1 - v0);
					// A bit in front of the surface, so that it is not cut off at the next edge.
					add(corner.x + right.x * fu + down.x * fv + view.x * pixel * 2, corner.y + right.y * fu + down.y * fv + view.y * pixel * 2,
						corner.z + right.z * fu + down.z * fv + view.z * pixel * 2, pixel * reach, (int) (255 * Math.min(1, alpha * k * s.power[i])) << 24 | s.color[i]);
				}
			}
		}

		private void add(float x, float y, float z, float r, int color) {
			if (n == colors.length) {
				data = java.util.Arrays.copyOf(data, data.length * 2);
				colors = java.util.Arrays.copyOf(colors, n * 2);
			}
			data[n * 4] = x;
			data[n * 4 + 1] = y;
			data[n * 4 + 2] = z;
			data[n * 4 + 3] = r;
			colors[n++] = color;
		}

		void submit(SubmitNodeCollector out, PoseStack pose) {
			if (n == 0) return;
			if (!dotReady) {
				dotReady = true;
				NativeImage img = new NativeImage(64, 64, false);
				for (int i = 0; i < 4096; i++) {
					float r = Math.min(1, (float) Math.hypot(i % 64 - 31.5, i / 64 - 31.5) / 31);
					img.setPixel(i % 64, i / 64, Math.round(255 * (1 - r) * (1 - r)) << 24 | 0xFFFFFF);
				}
				Minecraft.getInstance().getTextureManager().register(DOT, new DynamicTexture(() -> "Eclipse Styles dot", img));
			}
			boolean menu = gui;
			out.order(LATE).submitCustomGeometry(pose, RenderTypes.eyes(DOT), (p, buffer) -> draw(buffer, menu));
		}

		private void draw(VertexConsumer buffer, boolean menu) {
			Vector3f view = new Vector3f(0, 0, 1), right = new Vector3f(1, 0, 0), up = new Vector3f(0, 1, 0);
			for (int i = 0; i < n; i++) {
				float x = data[i * 4], y = data[i * 4 + 1], z = data[i * 4 + 2], r = data[i * 4 + 3];
				if (!menu) {
					view.set(-x, -y, -z).normalize();
					right.set(0, 1, 0);
					if (Math.abs(view.y) > 0.99F) right.set(0, 0, 1);
					right.cross(view).normalize();
					view.cross(right, up);
				}
				for (int k = 0; k < 4; k++) {
					// In menus y points down, so the corners go around the other way.
					int q = menu ? 3 - k : k;
					float sx = q == 1 || q == 2 ? r : -r, sy = q >= 2 ? r : -r;
					vertex(buffer, x + right.x * sx + up.x * sy, y + right.y * sx + up.y * sy, z + right.z * sx + up.z * sy, colors[i], sx > 0 ? 1 : 0, sy > 0 ? 1 : 0);
				}
			}
		}
	}

	private static Vector3f view(Vector3f at) {
		return gui ? new Vector3f(0, 0, 1) : new Vector3f(at).negate().normalize();
	}

	static void vertex(VertexConsumer buffer, float x, float y, float z, int color, float u, float v) {
		buffer.addVertex(x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LIGHT).setNormal(0, 1, 0);
	}

	// ---- respawn anchor ----

	/** Corner, way to the right and way down of every side of a block, as the game puts textures on them. */
	private static final float[][] SIDES = {
		{0, 1, 0, 1, 0, 0, 0, 0, 1}, {0, 0, 1, 1, 0, 0, 0, 0, -1},
		{1, 1, 0, -1, 0, 0, 0, -1, 0}, {0, 1, 1, 1, 0, 0, 0, -1, 0},
		{0, 1, 0, 0, 0, 1, 0, -1, 0}, {1, 1, 1, 0, 0, -1, 0, -1, 0}
	};

	/** x, y, z = lower corner of the block relative to the camera. */
	static void anchor(PoseStack pose, SubmitNodeCollector out, Lights lights, float x, float y, float z, TextureAtlasSprite top, TextureAtlasSprite side, TextureAtlasSprite bottom, float strength) {
		Vector3f middle = new Vector3f(x + 0.5F, y + 0.5F, z + 0.5F);
		float away = middle.length(), gap = 0.002F + away * 0.0003F;
		for (int i = 0; i < 6; i++) {
			Source s = source(i == 0 ? top : i == 1 ? bottom : side, strength);
			float[] f = SIDES[i];
			Vector3f corner = new Vector3f(x + f[0], y + f[1], z + f[2]), right = new Vector3f(f[3], f[4], f[5]), down = new Vector3f(f[6], f[7], f[8]);
			Vector3f normal = new Vector3f(down).cross(right);
			if (normal.dot(corner) >= 0) continue;
			corner.add(new Vector3f(normal).mul(gap));
			// Animated textures change below, so only their shine is drawn.
			if (!s.moving) out.submitCustomGeometry(pose, s.flat, (p, buffer) -> {
				vertex(buffer, corner.x, corner.y, corner.z, -1, 0, 0);
				vertex(buffer, corner.x + down.x, corner.y + down.y, corner.z + down.z, -1, 0, 1);
				vertex(buffer, corner.x + down.x + right.x, corner.y + down.y + right.y, corner.z + down.z + right.z, -1, 1, 1);
				vertex(buffer, corner.x + right.x, corner.y + right.y, corner.z + right.z, -1, 1, 0);
			});
			if (away < FAR) lights.face(s, corner, right, down, middle, 0, 1, 0, 1, 16, 5.5F, 0.45F * strength);
		}
	}
}
