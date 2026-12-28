package dev.texturestyles;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.texturestyles.Style.Effect;
import dev.texturestyles.Style.Img;
import java.util.OptionalDouble;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Own pictures around the world instead of the normal sky. A sky is one picture with 3x2 square tiles, in the order
 * that resource packs use: bottom, top and the four sides.
 */
public final class Sky {
	static final String FILE = "sky.png", PREVIEW = "preview.png";
	static final int VIEW_W = 160, VIEW_H = 116;
	private static final int FACE = 512, SMALL_FACE = 128;
	private static final Matrix4f[] TILES = tiles();
	private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Eclipse Styles sky");
		t.setDaemon(true);
		return t;
	});

	private static boolean started;
	private static volatile int job;
	private static DynamicTexture texture;
	private static GpuBuffer box;

	private Sky() {}

	private static Target target() {
		return Target.of("sky");
	}

	private static Matrix4f[] tiles() {
		float q = Mth.HALF_PI;
		Matrix4f base = new Matrix4f().rotateX(q).rotateZ(-q);
		return new Matrix4f[]{new Matrix4f(base).rotateX(-q), new Matrix4f(base).rotateX(q), new Matrix4f(base).rotateZ(2 * q),
			new Matrix4f(base).rotateZ(3 * q), base, new Matrix4f(base).rotateZ(q)};
	}

	// ---- pictures ----

	/** The whole sky as one picture. */
	private static Img atlas(Style s) {
		return s.effect() == Effect.IMAGES ? s.images().get(FILE) : paint(s, FACE);
	}

	/** Draws a sky from colors: bright at the horizon, with a few stars above. */
	private static Img paint(Style s, int face) {
		int w = face * 3;
		int[] px = new int[w * face * 2];
		Vector3f v = new Vector3f();
		for (int t = 0; t < 6; t++) {
			for (int y = 0; y < face; y++) {
				for (int x = 0; x < face; x++) {
					TILES[t].transformDirection(v.set((x + 0.5F) / face * 2 - 1, -1, (y + 0.5F) / face * 2 - 1)).normalize();
					px[(t / 3 * face + y) * w + t % 3 * face + x] = color(s, v);
				}
			}
		}
		Random random = new Random(7);
		for (int i = 0; i < 700; i++) {
			int t = 1 + random.nextInt(5), x = random.nextInt(face), y = random.nextInt(t == 1 ? face : face / 2);
			int at = (t / 3 * face + y) * w + t % 3 * face + x;
			px[at] = Shapes.mix(px[at], 0xFFFFFFFF, 0.25F + 0.6F * random.nextFloat());
		}
		return new Img(w, face * 2, px);
	}

	private static int color(Style s, Vector3f v) {
		// 0 at the horizon and below, 1 straight above.
		float up = Mth.clamp(v.y * 1.15F + 0.05F, 0, 1), t = (float) Math.sqrt(up);
		if (s.effect() == Effect.RAINBOW) {
			float around = (float) (Math.atan2(v.z, v.x) / (2 * Math.PI) + 0.5);
			return Shapes.mix(0xFF000000 | Mth.hsvToRgb(Math.min(around, 0.9999F), 0.55F, 1), 0xFF000000 | Mth.hsvToRgb(Math.min(around, 0.9999F), 0.9F, 0.55F), t);
		}
		int low = 0xFF000000 | s.frame(), high = 0xFF000000 | s.core();
		if (s.effect() == Effect.COLOR) {
			low = Shapes.mix(low, 0xFFFFFFFF, 0.45F);
			high = Shapes.mix(high, 0xFF000000, 0.35F);
		}
		return Shapes.mix(low, high, t);
	}

	/** Few pixels, for the pictures in the menu. */
	private static Img small(Style s) {
		if (s.isDefault()) return paint(new Style("", s.name(), Effect.GRADIENT, 0xB8D2FF, 0x5C8CFF, s.images()), SMALL_FACE);
		if (s.effect() != Effect.IMAGES) return paint(s, SMALL_FACE);
		Img ready = s.images().get(PREVIEW);
		if (ready != null) return ready;
		Img full = s.images().get(FILE);
		return full == null ? null : shrink(full, 576);
	}

	static Img shrink(Img img, int width) {
		if (img.w() <= width) return img;
		int h = width * img.h() / img.w();
		int[] px = new int[width * h];
		for (int i = 0; i < px.length; i++) {
			int x = i % width, y = i / width, r = 0, g = 0, b = 0;
			for (int k = 0; k < 9; k++) {
				int c = img.px()[(int) ((y + (k / 3 + 0.5F) / 3) * img.h() / h) * img.w() + (int) ((x + (k % 3 + 0.5F) / 3) * img.w() / width)];
				r += c >> 16 & 255;
				g += c >> 8 & 255;
				b += c & 255;
			}
			px[i] = Recolor.pack(255, r / 9F, g / 9F, b / 9F);
		}
		return new Img(width, h, px);
	}

	private static void finish(int[] px, Style s, float strength, float brightness, int filter) {
		for (int i = 0; i < px.length; i++) px[i] |= 0xFF000000;
		if (s.effect() != Effect.IMAGES && strength < 1) {
			for (int i = 0; i < px.length; i++) {
				int c = px[i], l = (int) ((c >> 16 & 255) * 0.3F + (c >> 8 & 255) * 0.59F + (c & 255) * 0.11F);
				px[i] = Shapes.mix(0xFF000000 | l << 16 | l << 8 | l, c, strength);
			}
		}
		if (filter >= 0) {
			int[] before = px.clone();
			Recolor.filter(px, filter, strength, null);
			// Black space stays black.
			for (int i = 0; i < px.length; i++) {
				int c = before[i], light = Math.max(c >> 16 & 255, Math.max(c >> 8 & 255, c & 255));
				if (light < 60) px[i] = Shapes.mix(c, px[i], light / 60F);
			}
		}
		if (brightness != 1) for (int i = 0; i < px.length; i++) px[i] = Recolor.pack(255, (px[i] >> 16 & 255) * brightness, (px[i] >> 8 & 255) * brightness, (px[i] & 255) * brightness);
	}

	/** What you would see when looking around, for the cards of the menu. */
	static Img view(Style s, Config.Entry cfg, float yaw) {
		Img a = small(s);
		if (a == null || a == Collection.MISSING) return null;
		int[] px = a.px().clone();
		finish(px, s, cfg.strength, cfg.brightness, cfg.filter);
		int face = a.w() / 3;
		int[] out = new int[VIEW_W * VIEW_H];
		Matrix4f look = new Matrix4f().rotateY(yaw).rotateX(0.22F);
		Matrix4f[] back = new Matrix4f[6];
		for (int t = 0; t < 6; t++) back[t] = new Matrix4f(TILES[t]).invert();
		Vector3f v = new Vector3f(), l = new Vector3f();
		for (int i = 0; i < out.length; i++) {
			look.transformDirection(v.set((i % VIEW_W + 0.5F) / VIEW_W * 2 - 1, (1 - (i / VIEW_W + 0.5F) / VIEW_H * 2) * VIEW_H / VIEW_W, -1));
			for (int t = 0; t < 6; t++) {
				back[t].transformDirection(l.set(v));
				if (-l.y < Math.abs(l.x) - 1e-4F || -l.y < Math.abs(l.z) - 1e-4F) continue;
				int x = Mth.clamp((int) ((l.x / -l.y + 1) / 2 * face), 0, face - 1), y = Mth.clamp((int) ((l.z / -l.y + 1) / 2 * face), 0, face - 1);
				out[i] = px[(t / 3 * face + y) * a.w() + t % 3 * face + x];
				break;
			}
		}
		return new Img(VIEW_W, VIEW_H, out);
	}

	// ---- in the world ----

	/** Prepares the chosen sky in the background, because the pictures are large. */
	static void apply() {
		started = true;
		Minecraft mc = Minecraft.getInstance();
		Config.Entry cfg = Config.of(target());
		Style s = Styles.find(target(), cfg.style);
		int id = ++job, filter = cfg.filter;
		if (s.isDefault()) {
			show(null);
			return;
		}
		float strength = cfg.strength, brightness = cfg.brightness;
		WORKER.execute(() -> {
			if (id != job) return;
			try {
				Img img = atlas(s);
				if (img == null || img == Collection.MISSING) return;
				int[] px = img.px().clone();
				finish(px, s, strength, brightness, filter);
				if (id != job) return;
				NativeImage out = new NativeImage(img.w(), img.h(), false);
				for (int i = 0; i < px.length; i++) out.setPixel(i % img.w(), i / img.w(), px[i]);
				mc.execute(() -> {
					if (id == job) show(new DynamicTexture(() -> "Eclipse Styles sky", out));
					else out.close();
				});
			} catch (Exception e) {
				TextureStyles.LOG.warn("Could not prepare the sky {}", s.id(), e);
			}
		});
	}

	private static void show(DynamicTexture next) {
		if (texture != null) texture.close();
		texture = next;
	}

	public static boolean active() {
		if (!started) apply();
		return texture != null;
	}

	/** The normal sky can be colored, too. */
	public static boolean tinted() {
		Config.Entry cfg = Config.of(target());
		return texture == null && (cfg.filter >= 0 || cfg.brightness != 1);
	}

	public static Vector4f tint(float r, float g, float b, float a) {
		Config.Entry cfg = Config.of(target());
		float k = cfg.brightness;
		if (cfg.filter >= 0) {
			float l = Math.min(1, (r * 0.3F + g * 0.59F + b * 0.11F) * 1.35F);
			r = Mth.lerp(cfg.strength, r, (cfg.filter >> 16 & 255) / 255F * l);
			g = Mth.lerp(cfg.strength, g, (cfg.filter >> 8 & 255) / 255F * l);
			b = Mth.lerp(cfg.strength, b, (cfg.filter & 255) / 255F * l);
		}
		return new Vector4f(Math.min(1, r * k), Math.min(1, g * k), Math.min(1, b * k), a);
	}

	/** Draws the pictures. Returns false if the normal sky should be drawn. */
	public static boolean render() {
		if (!active()) return false;
		if (box == null) box = build();
		RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
		GpuBuffer index = indices.getBuffer(36);
		GpuTextureView color = Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTextureView();
		GpuTextureView depth = Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTextureView();
		GpuBufferSlice transform = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrixCopy(), new Vector4f(1, 1, 1, 1));
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
			.createRenderPass(() -> "Eclipse Styles sky", color, Optional.empty(), depth, OptionalDouble.empty())) {
			pass.setPipeline(RenderPipelines.END_SKY);
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", transform);
			pass.bindTexture("Sampler0", texture.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			pass.setVertexBuffer(0, box.slice());
			pass.setIndexBuffer(index, indices.type());
			pass.drawIndexed(36, 1, 0, 0, 0);
		}
		return true;
	}

	private static GpuBuffer build() {
		VertexFormat format = DefaultVertexFormat.POSITION_TEX_COLOR;
		// Stay inside the tile, otherwise the neighbor shines through at the edges.
		float e = 0.6F / (3 * FACE);
		try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(24 * format.getVertexSize())) {
			BufferBuilder b = new BufferBuilder(bytes, PrimitiveTopology.QUADS, format);
			for (int t = 0; t < 6; t++) {
				float u0 = t % 3 / 3F + e, u1 = t % 3 / 3F + 1 / 3F - e, v0 = t / 3 / 2F + e, v1 = t / 3 / 2F + 0.5F - e;
				b.addVertex(TILES[t], -100, -100, -100).setUv(u0, v0).setColor(-1);
				b.addVertex(TILES[t], -100, -100, 100).setUv(u0, v1).setColor(-1);
				b.addVertex(TILES[t], 100, -100, 100).setUv(u1, v1).setColor(-1);
				b.addVertex(TILES[t], 100, -100, -100).setUv(u1, v0).setColor(-1);
			}
			try (MeshData mesh = b.buildOrThrow()) {
				return RenderSystem.getDevice().createBuffer(() -> "Eclipse Styles sky box", 32, mesh.vertexBuffer());
			}
		}
	}
}