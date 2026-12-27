package dev.texturestyles;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** Bandana and halo on the head, wings on the back. The cape is drawn by the game itself, see Cosmetics.dress. All sizes in pixels of the skin. */
public final class CosmeticLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static final int FULL_BRIGHT = 0xF000F0, RING = 48;

	public CosmeticLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState s, float yRot, float xRot) {
		long worn = ((Cosmetics.Wearer) s).texturestyles$worn();
		int wings = Cosmetics.Slot.WINGS.get(worn), band = Cosmetics.Slot.BANDANA.get(worn), halo = Cosmetics.Slot.HALO.get(worn);
		if (s.isInvisible) return;
		if (wings > 0 && !s.chestEquipment.has(net.minecraft.core.component.DataComponents.GLIDER)) wings(pose, out, light, s, wings);
		if (band == 0 && halo == 0) return;
		pose.pushPose();
		getParentModel().root().translateAndRotate(pose);
		getParentModel().translateToHead(pose);
		pose.scale(1 / 16F, 1 / 16F, 1 / 16F);
		// Never red when the player is hurt.
		int overlay = OverlayTexture.NO_OVERLAY;
		if (band > 0) {
			// Over the hat layer of the skin, or over a helmet.
			float r = s.headEquipment.isEmpty() ? 4.72F : 5.25F;
			float lean = Mth.clamp(s.capeLean * 0.5F + s.capeFlap * 0.6F, -6, 70), side = s.capeLean2, age = s.ageInTicks;
			out.submitCustomGeometry(pose, RenderTypes.entityCutoutNoCull(Cosmetics.texture(Cosmetics.Slot.BANDANA, band)), (p, v) -> bandana(new Brush(p, v, light, overlay), r, lean, side, age));
		}
		if (halo > 0) {
			boolean corners = Cosmetics.square(worn);
			float down = Math.min(1, 1 + Cosmetics.height(worn) / (float) Cosmetics.HEIGHT);
			pose.translate(0, -12.6F - Cosmetics.lift(worn) + Mth.sin(s.ageInTicks * 0.07F) * 0.35F * down, 0);
			if (corners) pose.scale(0.92F, 1, 0.92F);
			else {
				// Straight when it lies on the head.
				pose.mulPose(Axis.XP.rotationDegrees(-7 * down));
				pose.mulPose(Axis.YP.rotationDegrees(s.ageInTicks * 1.3F % 360));
			}
			out.submitCustomGeometry(pose, RenderTypes.entityCutoutNoCull(Cosmetics.texture(Cosmetics.Slot.HALO, halo)), (p, v) -> {
				square = corners;
				halo(new Brush(p, v, FULL_BRIGHT, overlay), Cosmetics.form(halo));
			});
			int rgb = Cosmetics.light(halo);
			Cosmetics.Form form = Cosmetics.form(halo);
			out.submitCustomGeometry(pose, Glow.TYPE, (p, v) -> {
				square = corners;
				shine(p, v, rgb, form);
			});
		}
		pose.popPose();
	}

	/** Draws single textured quads. */
	private record Brush(PoseStack.Pose pose, VertexConsumer out, int light, int overlay) {
		/** Corners in order around the quad, u and v run from the first to the third one. */
		void quad(Vector3f a, Vector3f b, Vector3f c, Vector3f d, float u0, float v0, float u1, float v1) {
			Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(d).sub(a)).normalize();
			corner(a, n, u0, v0);
			corner(b, n, u1, v0);
			corner(c, n, u1, v1);
			corner(d, n, u0, v1);
		}

		private void corner(Vector3f p, Vector3f n, float u, float v) {
			out.addVertex(pose, p.x, p.y, p.z).setColor(-1).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(pose, n.x, n.y, n.z);
		}
	}

	private static Vector3f at(float x, float y, float z) {
		return new Vector3f(x, y, z);
	}

	// ---- wings ----

	/** Size of the picture of one wing, and of one of its pixels. */
	private static final int WING = 36;
	private static final float DOT = 0.5F, THICK = 0.3F;
	/** For every design and side the visible edges between pixels: x, y, direction. */
	private static final java.util.Map<Integer, int[]> EDGES = new java.util.HashMap<>();

	private void wings(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState s, int design) {
		pose.pushPose();
		getParentModel().root().translateAndRotate(pose);
		getParentModel().body.translateAndRotate(pose);
		pose.scale(1 / 16F, 1 / 16F, 1 / 16F);
		boolean cape = s.showCape && s.skin != null && s.skin.cape() != null, chest = !s.chestEquipment.isEmpty();
		float move = Math.min(1, s.walkAnimationSpeed), age = s.ageInTicks, z = (chest ? 3.1F : 2.4F) + (cape ? 1 : 0), x = cape ? 1.6F : 0.8F;
		float flap = Mth.sin(age * 0.11F) * (6 + 7 * move), open = 26 + (s.isCrouching ? 14 : 0) + 10 * move + flap;
		boolean near = s.distanceToCameraSq < 500;
		out.submitCustomGeometry(pose, RenderTypes.entityCutoutNoCull(Cosmetics.texture(Cosmetics.Slot.WINGS, design)), (p, v) -> {
			Brush b = new Brush(p, v, light, OverlayTexture.NO_OVERLAY);
			for (int side = 0; side < 2; side++) wing(b, side, x, z, (float) Math.toRadians(open), near ? edges(design, side) : new int[0]);
		});
		pose.popPose();
	}

	/** side 0 = right. */
	private static void wing(Brush b, int side, float x, float z, float open, int[] edges) {
		float sign = side == 0 ? -1 : 1, cos = Mth.cos(open), sin = Mth.sin(open), u0 = side / 2F, w = WING * DOT, top = -7.5F;
		interface Place { Vector3f at(float out, float down, float thick); }
		Place at = (o, d, t) -> new Vector3f(sign * (x + o * cos - t * sin), top + d, z + o * sin + t * cos);
		for (int k = -1; k <= 1; k += 2) {
			float t = k * THICK;
			// The corners have to run the other way round for the light to come from the right side.
			if (k * sign > 0) b.quad(at.at(0, 0, t), at.at(w, 0, t), at.at(w, w, t), at.at(0, w, t), u0, 0, u0 + 0.5F, 1);
			else b.quad(at.at(w, 0, t), at.at(0, 0, t), at.at(0, w, t), at.at(w, w, t), u0 + 0.5F, 0, u0, 1);
		}
		for (int e : edges) {
			int px = e & 63, py = e >> 6 & 63, dir = e >> 12;
			float o0 = (px + (dir == 1 ? 1 : 0)) * DOT, o1 = (px + (dir == 0 ? 0 : 1)) * DOT, d0 = (py + (dir == 3 ? 1 : 0)) * DOT, d1 = (py + (dir == 2 ? 0 : 1)) * DOT;
			float u = u0 + (px + 0.5F) / WING / 2, v = (py + 0.5F) / WING;
			b.quad(at.at(o0, d0, -THICK), at.at(o0, d0, THICK), at.at(o1, d1, THICK), at.at(o1, d1, -THICK), u, v, u, v);
		}
	}

	private static int[] edges(int design, int side) {
		return EDGES.computeIfAbsent(design * 2 + side, k -> {
			try (var in = net.minecraft.client.Minecraft.getInstance().getResourceManager().open(Cosmetics.texture(Cosmetics.Slot.WINGS, design)); var image = com.mojang.blaze3d.platform.NativeImage.read(in)) {
				java.util.stream.IntStream.Builder all = java.util.stream.IntStream.builder();
				int[][] ways = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
				for (int y = 0; y < WING; y++) for (int x = 0; x < WING; x++) {
					if (!solid(image, side, x, y)) continue;
					for (int d = 0; d < 4; d++) if (!solid(image, side, x + ways[d][0], y + ways[d][1])) all.add(x | y << 6 | d << 12);
				}
				return all.build().toArray();
			} catch (java.io.IOException | RuntimeException e) {
				TextureStyles.LOG.warn("Could not read the wings {}", design, e);
				return new int[0];
			}
		});
	}

	private static boolean solid(com.mojang.blaze3d.platform.NativeImage image, int side, int x, int y) {
		return x >= 0 && y >= 0 && x < WING && y < WING && image.getPixel(x + side * WING, y) >>> 24 > 25;
	}
	// ---- bandana ----

	private static void bandana(Brush b, float r, float lean, float side, float age) {
		float top = -7.3F, bottom = -4.95F, in = r - 0.45F;
		// Right side, front, left side, back; seen from outside the texture runs from left to right.
		float[][] c = {{-r, r}, {-r, -r}, {r, -r}, {r, r}};
		for (int i = 0; i < 4; i++) {
			float[] p = c[i], q = c[(i + 1) % 4];
			float k = in / r, u = i / 4F;
			b.quad(at(p[0], top, p[1]), at(q[0], top, q[1]), at(q[0], bottom, q[1]), at(p[0], bottom, p[1]), u, 0, u + 0.25F, 0.5F);
			for (float y : new float[]{top, bottom}) b.quad(at(p[0], y, p[1]), at(q[0], y, q[1]), at(q[0] * k, y, q[1] * k), at(p[0] * k, y, p[1] * k), u, 0.03F, u + 0.25F, 0.06F);
		}
		// Plate with the moon on the forehead.
		cube(b, -1.55F, -7.75F, -r - 0.45F, 1.55F, -4.6F, -r + 0.1F, 0.5F, 0.5F, 0.5625F, 1);
		// Knot and two loose ends that swing with the movement.
		cube(b, -1, -7, r - 0.1F, 1, -5.2F, r + 0.9F, 0.625F, 0.5F, 0.6875F, 1);
		for (int s = -1; s <= 1; s += 2) {
			float len = s < 0 ? 8 : 6.6F, x = s * 0.45F, y = -6, z = r + 0.45F;
			int parts = 5;
			Vector3f l = at(x - 0.85F, y, z), q = at(x + 0.85F, y, z);
			for (int i = 0; i < parts; i++) {
				float wave = Mth.sin(age * 0.09F + i * 0.8F + s) * (2 + i * 1.5F);
				float up = (float) Math.toRadians(Mth.clamp(14 + lean - i * 2 + wave, 4, 86)), out = (float) Math.toRadians(s * 11 - side * 0.6F + wave * 0.4F), step = len / parts;
				float dy = Mth.cos(up) * step, dz = Mth.sin(up) * step, dx = Mth.sin(out) * step;
				Vector3f l2 = at(l.x + dx, l.y + dy, l.z + dz), q2 = at(q.x + dx, q.y + dy, q.z + dz);
				float u0 = 288 / 1024F * i / parts, u1 = 288 / 1024F * (i + 1) / parts;
				// The ribbon lies sideways in the texture.
				ribbon(b, l, q, q2, l2, u0, u1);
				l = l2;
				q = q2;
			}
		}
	}

	private static void ribbon(Brush b, Vector3f l, Vector3f r, Vector3f r2, Vector3f l2, float u0, float u1) {
		b.quad(l, l2, r2, r, u0, 0.5F, u1, 1);
	}

	private static void cube(Brush b, float x0, float y0, float z0, float x1, float y1, float z1, float u0, float v0, float u1, float v1) {
		float e = u0 + (u1 - u0) * 0.05F, f = v0 + (v1 - v0) * 0.05F;
		b.quad(at(x1, y0, z0), at(x0, y0, z0), at(x0, y1, z0), at(x1, y1, z0), u1, v0, u0, v1);
		b.quad(at(x0, y0, z1), at(x1, y0, z1), at(x1, y1, z1), at(x0, y1, z1), u0, v0, u1, v1);
		b.quad(at(x0, y0, z0), at(x0, y0, z1), at(x0, y1, z1), at(x0, y1, z0), u0, v0, e, v1);
		b.quad(at(x1, y0, z1), at(x1, y0, z0), at(x1, y1, z0), at(x1, y1, z1), u0, v0, e, v1);
		b.quad(at(x0, y0, z0), at(x1, y0, z0), at(x1, y0, z1), at(x0, y0, z1), u0, v0, u1, f);
		b.quad(at(x0, y1, z1), at(x1, y1, z1), at(x1, y1, z0), at(x0, y1, z0), u0, v0, u1, f);
	}

	// ---- halo ----

	private static final float OUTER = 5.4F;
	/** The halo that is drawn right now has corners. */
	private static boolean square;

	/** Half the height of the ring. */
	private static float half() {
		return square ? 1 : 0.62F;
	}

	private static float inner(float angle, Cosmetics.Form form) {
		// Thick beams.
		if (square) return OUTER - 1.45F;
		return switch (form) {
			case CRESCENT -> {
				// The logo: a smaller circle cut out of a larger one. Nothing is left where it reaches the edge.
				float m = OUTER * 0.386F, r = OUTER * 0.727F, c = -m * Mth.cos(angle);
				yield Math.min(OUTER, c + Mth.sqrt(c * c - m * m + r * r));
			}
			case ORBIT, BEADS -> OUTER - 0.6F;
			case THIN -> OUTER - 0.4F;
			case DOUBLE, SPIKES, PETALS, WAVE -> OUTER - 0.95F;
			case BROKEN -> OUTER - 1.25F;
			// Wide on one side and thin on the other, like a crescent.
			default -> OUTER - 0.85F - 0.75F * (0.5F + 0.5F * Mth.cos(angle));
		};
	}

	/** Parts of the ring that are not there. */
	private static boolean gap(int part, Cosmetics.Form form) {
		return form == Cosmetics.Form.BROKEN && part % 12 >= 10;
	}

	private static float lift(float angle, Cosmetics.Form form) {
		return form == Cosmetics.Form.WAVE ? Mth.sin(angle * 4) * 0.75F : 0;
	}

	private static Vector3f ring(float angle, float r, float y) {
		float x = Mth.sin(angle), z = Mth.cos(angle);
		if (square) r /= Math.max(Math.abs(x), Math.abs(z));
		return at(x * r, y, z * r);
	}

	private static void halo(Brush b, Cosmetics.Form form) {
		switch (form) {
			case CROWN -> {
				for (int i = 0; i < 8; i++) {
					float a = i * Mth.TWO_PI / 8, w = 0.24F, high = i % 2 == 0 ? 3.4F : 2, u = i / 8F;
					Vector3f l = ring(a - w, OUTER - 0.1F, -half()), q = ring(a + w, OUTER - 0.1F, -half()), tip = ring(a, OUTER + 0.5F, -half() - high), back = ring(a, OUTER - 1.1F, -half());
					b.quad(l, q, tip, tip, u, 0, u + 0.125F, 0.4F);
					b.quad(q, back, tip, tip, u, 0, u + 0.125F, 0.4F);
					b.quad(back, l, tip, tip, u, 0, u + 0.125F, 0.4F);
				}
			}
			case ORBIT -> {
				for (int i = 0; i < 3; i++) cube(b, ring(i * Mth.TWO_PI / 3, OUTER + 1.9F, (i - 1) * 0.8F), 0.95F - i * 0.2F);
			}
			case BEADS -> {
				for (int i = 0; i < 8; i++) cube(b, ring(i * Mth.TWO_PI / 8, OUTER - 0.3F, 0), i % 2 == 0 ? 1.05F : 0.8F);
			}
			case DOUBLE -> {
				for (int i = 0; i < RING; i++) part(b, i, i * Mth.TWO_PI / RING, (i + 1) * Mth.TWO_PI / RING, 3.5F, 2.8F, 2.8F, -2, -2, 0.42F);
			}
			case SPIKES -> {
				for (int i = 0; i < 12; i++) {
					float a = i * Mth.TWO_PI / 12, w = 0.15F, u = i / 12F;
					Vector3f l = ring(a - w, OUTER - 0.1F, 0), q = ring(a + w, OUTER - 0.1F, 0), tip = ring(a, OUTER + (i % 2 == 0 ? 2.6F : 1.4F), 0);
					// Pointed on all sides.
					for (int s = -1; s <= 1; s += 2) {
						Vector3f mid = ring(a, OUTER - 0.1F, s * half());
						b.quad(l, mid, tip, tip, u, 0.1F, u + 0.04F, 0.45F);
						b.quad(mid, q, tip, tip, u + 0.04F, 0.1F, u + 0.08F, 0.45F);
					}
				}
			}
			case PETALS -> {
				for (int i = 0; i < 12; i++) {
					float a = i * Mth.TWO_PI / 12, w = 0.2F, out = i % 2 == 0 ? 2.1F : 1.3F, up = i % 2 == 0 ? -1 : -1.7F, u = i % 8 / 8F;
					Vector3f foot = ring(a, OUTER - 0.2F, 0), l = ring(a - w, OUTER + out * 0.5F, up * 0.35F), q = ring(a + w, OUTER + out * 0.5F, up * 0.35F), tip = ring(a, OUTER + out, up);
					b.quad(foot, l, tip, q, u, 0.05F, u + 0.12F, 0.95F);
				}
			}
			default -> {}
		}
		for (int i = 0; i < RING; i++) {
			if (gap(i, form)) continue;
			float a = i * Mth.TWO_PI / RING, c = (i + 1) * Mth.TWO_PI / RING, ra = inner(a, form), rc = inner(c, form);
			if (ra >= OUTER && rc >= OUTER) continue;
			part(b, i, a, c, OUTER, ra, rc, lift(a, form), lift(c, form), half());
			// Closes the ends of a broken ring.
			for (int s = 0; s < 2; s++) {
				if (!gap(Math.floorMod(i + s * 2 - 1, RING), form)) continue;
				float e = s == 0 ? a : c, u = i / (float) RING;
				b.quad(ring(e, OUTER, -half()), ring(e, OUTER, half()), ring(e, inner(e, form), half()), ring(e, inner(e, form), -half()), u, 0, u + 0.02F, 1);
			}
		}
	}

	private static void cube(Brush b, Vector3f c, float h) {
		cube(b, c.x - h, c.y - h, c.z - h, c.x + h, c.y + h, c.z + h, 0, 0, 0.125F, 1);
	}

	/** One piece of a ring between two angles: ra and rc are the inner sizes there, ya and yc the heights. */
	private static void part(Brush b, int i, float a, float c, float outer, float ra, float rc, float ya, float yc, float half) {
		float u0 = i / (float) RING, u1 = (i + 1) / (float) RING;
		b.quad(ring(a, outer, ya - half), ring(c, outer, yc - half), ring(c, outer, yc + half), ring(a, outer, ya + half), u0, 0, u1, 1);
		b.quad(ring(c, rc, yc - half), ring(a, ra, ya - half), ring(a, ra, ya + half), ring(c, rc, yc + half), u1, 0, u0, 1);
		b.quad(ring(a, ra, ya - half), ring(c, rc, yc - half), ring(c, outer, yc - half), ring(a, outer, ya - half), u0, 0, u1, 1);
		b.quad(ring(a, outer, ya + half), ring(c, outer, yc + half), ring(c, rc, yc + half), ring(a, ra, ya + half), u0, 1, u1, 0);
	}

	/** Soft light around the ring. */
	private static void shine(PoseStack.Pose p, VertexConsumer v, int rgb, Cosmetics.Form form) {
		int strong = 0x58000000 | rgb;
		for (int i = 0; i < RING; i++) {
			float a = i * Mth.TWO_PI / RING, c = (i + 1) * Mth.TWO_PI / RING;
			float ra = inner(a, form), rc = inner(c, form), ya = lift(a, form), yc = lift(c, form);
			if (ra >= OUTER && rc >= OUTER || gap(i, form)) continue;
			glow(p, v, ring(a, OUTER, ya), ring(c, OUTER, yc), ring(c, OUTER + 2.4F, yc), ring(a, OUTER + 2.4F, ya), strong, rgb);
			glow(p, v, ring(a, ra, ya), ring(c, rc, yc), ring(c, rc - 1.8F, yc), ring(a, ra - 1.8F, ya), strong, rgb);
			// Leaning outwards, so that the light looks round from the side and not like a box.
			for (int s = -1; s <= 1; s += 2) glow(p, v, ring(a, OUTER, ya + s * half()), ring(c, OUTER, yc + s * half()), ring(c, OUTER + 0.9F, yc + s * (half() + 0.9F)), ring(a, OUTER + 0.9F, ya + s * (half() + 0.9F)), 0x30000000 | rgb, rgb);
		}
	}
	private static void glow(PoseStack.Pose p, VertexConsumer v, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int inside, int outside) {
		v.addVertex(p, a.x, a.y, a.z).setColor(inside);
		v.addVertex(p, b.x, b.y, b.z).setColor(inside);
		v.addVertex(p, c.x, c.y, c.z).setColor(outside);
		v.addVertex(p, d.x, d.y, d.z).setColor(outside);
	}
}
