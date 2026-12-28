package dev.texturestyles;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/**
 * The game places the enchantment glint by the position in the texture atlas. Large pictures fill more of the atlas, so
 * the glint would look far away on them. Here every item gets as much of the glint as a normal 16x16 item.
 */
public final class Glints {
	/** Part of the atlas that a sprite covers in the unchanged game. */
	private static final float ITEM = 16 / 512F, SHIELD = 64 / 512F;

	private Glints() {}

	/** Writes an item together with its glint: the picture stays, only the second position is for the glint. */
	public static VertexConsumer item(VertexConsumer out, BakedQuad q) {
		TextureAtlasSprite s = q.materialInfo().sprite();
		return new Scaled(out, s.getU0(), s.getV0(), ITEM / (s.getU1() - s.getU0()), ITEM / (s.getV1() - s.getV0()), true);
	}

	/** Writes the glint of a shield. */
	public static VertexConsumer shield(VertexConsumer glint, TextureAtlasSprite s) {
		float ku = SHIELD / (s.getU1() - s.getU0()), kv = SHIELD / (s.getV1() - s.getV0());
		return new Scaled(glint, s.getU0(), s.getV0(), ku, kv, false);
	}

	private record Scaled(VertexConsumer out, float u0, float v0, float ku, float kv, boolean second) implements VertexConsumer {
		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			out.addVertex(x, y, z);
			return this;
		}

		@Override
		public VertexConsumer setColor(int r, int g, int b, int a) {
			out.setColor(r, g, b, a);
			return this;
		}

		@Override
		public VertexConsumer setColor(int color) {
			out.setColor(color);
			return this;
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			float gu = u0 + (u - u0) * ku, gv = v0 + (v - v0) * kv;
			if (second) out.setUv(u, v).setUv3(gu, gv);
			else out.setUv(gu, gv);
			return this;
		}

		@Override
		public VertexConsumer setUv3(float u, float v) {
			out.setUv3(u, v);
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			out.setUv1(u, v);
			return this;
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			out.setUv2(u, v);
			return this;
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			out.setNormal(x, y, z);
			return this;
		}

		@Override
		public VertexConsumer setLineWidth(float width) {
			out.setLineWidth(width);
			return this;
		}
	}
}
