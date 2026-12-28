package dev.texturestyles;

import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Soft light around crystals, and glowing pixels on anchors. Hidden behind blocks like everything else. */
public final class Glow {
	private static final RenderPipeline PIPELINE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
		.withLocation(TextureStyles.id("pipeline/glow"))
		.withVertexShader("core/rendertype_lightning").withFragmentShader("core/rendertype_lightning")
		.withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING)).withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false)).withCull(false)
		.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS).build());
	static final RenderType TYPE = RenderType.create("texturestyles_glow", RenderSetup.builder(PIPELINE).createRenderSetup());
	private static final int SEGMENTS = 32, RINGS = 6, SCAN_TICKS = 4, SCAN_SECTIONS = 2, MAX_ANCHORS = 128;

	private static List<BlockPos> anchors = List.of();

	private Glow() {}

	public static void init() {
		if (FabricLoader.getInstance().isModLoaded("iris")) tellIris();
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			Bloom.tidy();
			if (mc.level == null || mc.player == null || !Config.of(Target.of("respawn_anchor")).glow) anchors = List.of();
			else if (mc.level.getGameTime() % SCAN_TICKS == 0) anchors = findAnchors(mc);
		});
		LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
			Minecraft mc = Minecraft.getInstance();
			if (anchors.isEmpty() || mc.level == null) return;
			float strength = Config.of(Target.of("respawn_anchor")).glowStrength;
			if (strength <= 0) return;
			Vec3 cam = ctx.levelState().cameraRenderState.pos;
			Bloom.Lights lights = new Bloom.Lights();
			for (BlockPos pos : anchors) {
				BlockState state = mc.level.getBlockState(pos);
				if (!state.is(Blocks.RESPAWN_ANCHOR)) continue;
				int charge = state.getValue(RespawnAnchorBlock.CHARGE);
				Bloom.anchor(ctx.poseStack(), ctx.submitNodeCollector(), lights, (float) (pos.getX() - cam.x), (float) (pos.getY() - cam.y), (float) (pos.getZ() - cam.z),
					TextureSwapper.block(charge > 0 ? "respawn_anchor_top" : "respawn_anchor_top_off"), TextureSwapper.block("respawn_anchor_side" + charge), TextureSwapper.block("respawn_anchor_bottom"), strength);
			}
			lights.submit(ctx.submitNodeCollector(), ctx.poseStack());
		});
	}

	/** Tells Iris how to draw the halo: plain colored shapes without a texture. Without this Iris may skip it while shaders are on. */
	private static void tellIris() {
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi"), program = Class.forName("net.irisshaders.iris.api.v0.IrisProgram");
			Object basic = program.getField("BASIC").get(null);
			api.getMethod("assignPipeline", RenderPipeline.class, program).invoke(api.getMethod("getInstance").invoke(null), PIPELINE, basic);
		} catch (ReflectiveOperationException | LinkageError e) {
			TextureStyles.LOG.info("Iris has no pipeline API, glow may be missing with shaders");
		}
	}

	private static List<BlockPos> findAnchors(Minecraft mc) {
		List<BlockPos> out = new ArrayList<>();
		SectionPos center = SectionPos.of(mc.player.blockPosition());
		for (int cx = -SCAN_SECTIONS; cx <= SCAN_SECTIONS; cx++) {
			for (int cz = -SCAN_SECTIONS; cz <= SCAN_SECTIONS; cz++) {
				LevelChunk chunk = mc.level.getChunkSource().getChunkNow(center.x() + cx, center.z() + cz);
				if (chunk == null) continue;
				for (int cy = -SCAN_SECTIONS; cy <= SCAN_SECTIONS; cy++) {
					int i = mc.level.getSectionIndexFromSectionY(center.y() + cy);
					if (i < 0 || i >= chunk.getSectionsCount()) continue;
					LevelChunkSection section = chunk.getSection(i);
					// Fast check of the section's block list; almost always false.
					if (section.hasOnlyAir() || !section.maybeHas(s -> s.is(Blocks.RESPAWN_ANCHOR))) continue;
					for (int n = 0; n < 4096; n++) {
						int x = n & 15, y = n >> 8, z = n >> 4 & 15;
						if (!section.getBlockState(x, y, z).is(Blocks.RESPAWN_ANCHOR)) continue;
						out.add(new BlockPos((center.x() + cx) * 16 + x, (center.y() + cy) * 16 + y, (center.z() + cz) * 16 + z));
						if (out.size() >= MAX_ANCHORS) return out;
					}
				}
			}
		}
		return out;
	}

	/** Draws a disc that always faces the camera, bright in the middle and invisible at the rim. */
	public static void halo(PoseStack pose, SubmitNodeCollector out, Quaternionf camera, Target t, float radius, float factor) {
		float strength = Config.of(t).glowStrength * factor;
		if (strength <= 0) return;
		int rgb = TextureSwapper.glowColor(t);
		float size = radius * (0.85F + 0.25F * strength), alpha = Math.min(1, 0.36F * strength);
		Vector3f right = new Vector3f(1, 0, 0).rotate(camera).mul(size), up = new Vector3f(0, 1, 0).rotate(camera).mul(size);
		out.submitCustomGeometry(pose, TYPE, (p, buffer) -> {
			for (int ring = 0; ring < RINGS; ring++) {
				float r0 = ring / (float) RINGS, r1 = (ring + 1) / (float) RINGS;
				int c0 = color(rgb, alpha, r0), c1 = color(rgb, alpha, r1);
				for (int s = 0; s < SEGMENTS; s++) {
					float a0 = s * Mth.TWO_PI / SEGMENTS, a1 = (s + 1) * Mth.TWO_PI / SEGMENTS;
					vertex(p, buffer, right, up, a0, r0, c0);
					vertex(p, buffer, right, up, a0, r1, c1);
					vertex(p, buffer, right, up, a1, r1, c1);
					vertex(p, buffer, right, up, a1, r0, c0);
				}
			}
		});
	}

	private static int color(int rgb, float alpha, float r) {
		return (int) (255 * alpha * (1 - r) * (1 - r)) << 24 | rgb;
	}

	private static void vertex(PoseStack.Pose p, VertexConsumer buffer, Vector3f right, Vector3f up, float angle, float r, int color) {
		float x = Mth.cos(angle) * r, y = Mth.sin(angle) * r;
		buffer.addVertex(p, right.x * x + up.x * y, right.y * x + up.y * y, right.z * x + up.z * y).setColor(color);
	}
}