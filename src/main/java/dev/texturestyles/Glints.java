package dev.texturestyles;

import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/**
 * The game places the enchantment glint by the position in the texture atlas. Large pictures fill more of the atlas, so
 * the glint would look far away on them. Here every item gets as much of the glint as a normal 16x16 item.
 */
public final class Glints {
	/** Part of the atlas that a sprite covers in the unchanged game. */
	private static final float ITEM = 16 / 512F, SHIELD = 64 / 512F;
	private static final int MAX = 8192;
	private static final Reference2ObjectOpenHashMap<BakedQuad, BakedQuad> QUADS = new Reference2ObjectOpenHashMap<>();

	private Glints() {}

	public static List<BakedQuad> quads(List<BakedQuad> quads) {
		if (QUADS.size() > MAX) QUADS.clear();
		List<BakedQuad> out = new ArrayList<>(quads.size());
		for (BakedQuad q : quads) out.add(QUADS.computeIfAbsent(q, k -> scale((BakedQuad) k)));
		return out;
	}

	private static BakedQuad scale(BakedQuad q) {
		TextureAtlasSprite s = q.sprite();
		float ku = ITEM / (s.getU1() - s.getU0()), kv = ITEM / (s.getV1() - s.getV0());
		return new BakedQuad(q.position0(), q.position1(), q.position2(), q.position3(), scale(q.packedUV0(), s, ku, kv), scale(q.packedUV1(), s, ku, kv),
			scale(q.packedUV2(), s, ku, kv), scale(q.packedUV3(), s, ku, kv), q.tintIndex(), q.direction(), s, q.shade(), q.lightEmission());
	}

	private static long scale(long uv, TextureAtlasSprite s, float ku, float kv) {
		return UVPair.pack(s.getU0() + (UVPair.unpackU(uv) - s.getU0()) * ku, s.getV0() + (UVPair.unpackV(uv) - s.getV0()) * kv);
	}

	/** Writes the glint of a shield. */
	public static VertexConsumer shield(VertexConsumer glint, TextureAtlasSprite s) {
		float ku = SHIELD / (s.getU1() - s.getU0()), kv = SHIELD / (s.getV1() - s.getV0());
		return new Scaled(glint, s.getU0(), s.getV0(), ku, kv);
	}

	private record Scaled(VertexConsumer out, float u0, float v0, float ku, float kv) implements VertexConsumer {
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
			out.setUv(u0 + (u - u0) * ku, v0 + (v - v0) * kv);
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
