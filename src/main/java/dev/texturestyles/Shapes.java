package dev.texturestyles;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2f;

/** Smooth rounded boxes, soft lights and other free shapes for the menu. */
public final class Shapes {
	/** Size of one real pixel in menu units. Used to soften edges. */
	static float pixel = 0.5F;
	private static final int CORNER = 6;

	private Shapes() {}

	/** Collects quads and hands them to the game as one element. */
	public static final class Mesh {
		private float[] v = new float[256];
		private int[] c = new int[64];
		private int n;

		/** Adds a corner: position, texture position, color. Every four corners form a quad. */
		public Mesh add(float x, float y, float tu, float tv, int color) {
			if (n == c.length) {
				c = Arrays.copyOf(c, n * 2);
				v = Arrays.copyOf(v, n * 8);
			}
			v[n * 4] = x;
			v[n * 4 + 1] = y;
			v[n * 4 + 2] = tu;
			v[n * 4 + 3] = tv;
			c[n++] = color;
			if (n % 4 == 0) fixWinding(n - 4);
			return this;
		}

		/** The game only draws quads that run counterclockwise. */
		private void fixWinding(int q) {
			float area = 0;
			for (int i = 0; i < 4; i++) {
				int a = (q + i) * 4, b = (q + (i + 1) % 4) * 4;
				area += v[a] * v[b + 1] - v[b] * v[a + 1];
			}
			if (area <= 0) return;
			float[] t = Arrays.copyOfRange(v, (q + 1) * 4, (q + 2) * 4);
			System.arraycopy(v, (q + 3) * 4, v, (q + 1) * 4, 4);
			System.arraycopy(t, 0, v, (q + 3) * 4, 4);
			int color = c[q + 1];
			c[q + 1] = c[q + 3];
			c[q + 3] = color;
		}

		public void draw(GuiGraphicsExtractor g, AbstractTexture texture) {
			if (n == 0) return;
			float x0 = Float.MAX_VALUE, y0 = x0, x1 = -x0, y1 = -x0;
			for (int i = 0; i < n; i++) {
				x0 = Math.min(x0, v[i * 4]);
				x1 = Math.max(x1, v[i * 4]);
				y0 = Math.min(y0, v[i * 4 + 1]);
				y1 = Math.max(y1, v[i * 4 + 1]);
			}
			Matrix3x2f pose = new Matrix3x2f(g.pose());
			ScreenRectangle scissor = g.scissorStack.peek();
			int ix = Mth.floor(x0), iy = Mth.floor(y0);
			ScreenRectangle bounds = new ScreenRectangle(ix, iy, Math.max(1, Mth.ceil(x1) - ix), Math.max(1, Mth.ceil(y1) - iy)).transformMaxBounds(pose);
			if (scissor != null) bounds = scissor.intersection(bounds);
			if (bounds == null) return;
			g.guiRenderState.addGuiElement(new Element(this, pose, texture != null,
				texture == null ? TextureSetup.noTexture() : TextureSetup.singleTexture(texture.getTextureView(), texture.getSampler()), scissor, bounds));
		}
	}

	private record Element(Mesh mesh, Matrix3x2f pose, boolean textured, TextureSetup textureSetup, ScreenRectangle scissorArea, ScreenRectangle bounds) implements GuiElementRenderState {
		@Override
		public RenderPipeline pipeline() {
			return textured ? RenderPipelines.GUI_TEXTURED : RenderPipelines.GUI;
		}

		@Override
		public void buildVertices(VertexConsumer out) {
			for (int i = 0; i < mesh.n; i++) {
				out.addVertexWith2DPose(pose, mesh.v[i * 4], mesh.v[i * 4 + 1]);
				if (textured) out.setUv(mesh.v[i * 4 + 2], mesh.v[i * 4 + 3]);
				out.setColor(mesh.c[i]);
			}
		}
	}

	/** Points around a rounded box with the direction that leads outside: x, y, dx, dy. */
	private static float[][] rim(float x, float y, float w, float h, float r) {
		r = Math.min(r, Math.min(w, h) / 2);
		float[][] out = new float[4 * (CORNER + 1)][];
		float[][] centers = {{x + r, y + r}, {x + r, y + h - r}, {x + w - r, y + h - r}, {x + w - r, y + r}};
		for (int k = 0; k < 4; k++) {
			for (int i = 0; i <= CORNER; i++) {
				// Starts at the top and runs counterclockwise.
				float a = -Mth.HALF_PI - (k + i / (float) CORNER) * Mth.HALF_PI, dx = Mth.cos(a), dy = Mth.sin(a);
				out[k * (CORNER + 1) + i] = new float[]{centers[k][0] + dx * r, centers[k][1] + dy * r, dx, dy};
			}
		}
		return out;
	}

	public static void box(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int color) {
		box(g, x, y, w, h, r, color, color);
	}

	/** Filled rounded box with a gradient from top to bottom. */
	public static void box(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int top, int bottom) {
		Mesh m = new Mesh();
		float[][] p = rim(x, y, w, h, r);
		int mid = mix(top, bottom, 0.5F);
		for (int i = 0; i < p.length; i++) {
			float[] a = p[i], b = p[(i + 1) % p.length];
			int ca = mix(top, bottom, (a[1] - y) / h), cb = mix(top, bottom, (b[1] - y) / h);
			m.add(x + w / 2, y + h / 2, 0, 0, mid).add(a[0], a[1], 0, 0, ca).add(b[0], b[1], 0, 0, cb).add(x + w / 2, y + h / 2, 0, 0, mid);
			band(m, a, b, 0, pixel, ca, ca & 0xFFFFFF);
		}
		m.draw(g, null);
	}

	/** Rounded box that is filled with a part of a texture. */
	static void picture(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, float u0, float v0, float u1, float v1, int color, AbstractTexture texture) {
		Mesh m = new Mesh();
		float[][] p = rim(x, y, w, h, r);
		float ku = (u1 - u0) / w, kv = (v1 - v0) / h, mx = x + w / 2, my = y + h / 2, mu = (u0 + u1) / 2, mv = (v0 + v1) / 2;
		for (int i = 0; i < p.length; i++) {
			float[] a = p[i], b = p[(i + 1) % p.length];
			m.add(mx, my, mu, mv, color).add(a[0], a[1], u0 + (a[0] - x) * ku, v0 + (a[1] - y) * kv, color).add(b[0], b[1], u0 + (b[0] - x) * ku, v0 + (b[1] - y) * kv, color).add(mx, my, mu, mv, color);
		}
		m.draw(g, texture);
	}

	/** Rounded frame, drawn inside the box. */
	public static void frame(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, float thick, int color) {
		Mesh m = new Mesh();
		float[][] p = rim(x, y, w, h, r);
		for (int i = 0; i < p.length; i++) {
			float[] a = p[i], b = p[(i + 1) % p.length];
			band(m, a, b, -thick - pixel, -thick, color & 0xFFFFFF, color);
			band(m, a, b, -thick, 0, color, color);
			band(m, a, b, 0, pixel, color, color & 0xFFFFFF);
		}
		m.draw(g, null);
	}

	private static void band(Mesh m, float[] a, float[] b, float from, float to, int c0, int c1) {
		m.add(a[0] + a[2] * from, a[1] + a[3] * from, 0, 0, c0).add(b[0] + b[2] * from, b[1] + b[3] * from, 0, 0, c0)
			.add(b[0] + b[2] * to, b[1] + b[3] * to, 0, 0, c1).add(a[0] + a[2] * to, a[1] + a[3] * to, 0, 0, c1);
	}

	/** Dark soft edge around a box. */
	public static void shadow(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, float size, int alpha) {
		Mesh m = new Mesh();
		float[][] p = rim(x, y, w, h, r);
		for (int i = 0; i < p.length; i++) {
			float[] a = p[i], b = p[(i + 1) % p.length];
			band(m, a, b, 0, size * 0.4F, alpha << 24, alpha / 3 << 24);
			band(m, a, b, size * 0.4F, size, alpha / 3 << 24, 0);
		}
		m.draw(g, null);
	}

	public static void light(GuiGraphicsExtractor g, float cx, float cy, float radius, int rgb, float alpha) {
		Mesh m = new Mesh();
		int rings = 5, parts = 24;
		for (int i = 0; i < rings; i++) {
			float r0 = i / (float) rings, r1 = (i + 1) / (float) rings;
			int c0 = (int) (255 * alpha * (1 - r0) * (1 - r0)) << 24 | rgb, c1 = (int) (255 * alpha * (1 - r1) * (1 - r1)) << 24 | rgb;
			for (int s = 0; s < parts; s++) {
				float a0 = s * Mth.TWO_PI / parts, a1 = (s + 1) * Mth.TWO_PI / parts;
				float x0 = Mth.cos(a0) * radius, y0 = Mth.sin(a0) * radius, x1 = Mth.cos(a1) * radius, y1 = Mth.sin(a1) * radius;
				m.add(cx + x0 * r0, cy + y0 * r0, 0, 0, c0).add(cx + x0 * r1, cy + y0 * r1, 0, 0, c1)
					.add(cx + x1 * r1, cy + y1 * r1, 0, 0, c1).add(cx + x1 * r0, cy + y1 * r0, 0, 0, c0);
			}
		}
		m.draw(g, null);
	}

	static int mix(int a, int b, float t) {
		t = Mth.clamp(t, 0, 1);
		return Recolor.pack(Math.round(Mth.lerp(t, a >>> 24, b >>> 24)), Mth.lerp(t, a >> 16 & 255, b >> 16 & 255),
			Mth.lerp(t, a >> 8 & 255, b >> 8 & 255), Mth.lerp(t, a & 255, b & 255));
	}
}