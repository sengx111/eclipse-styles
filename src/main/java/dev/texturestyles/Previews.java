package dev.texturestyles;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Util;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Small scenes for the settings of dropped items: ground, item, shadow and the player. */
public final class Previews {
	/** While true, items are drawn as if they were being used. */
	public static boolean using;
	private static final float RADIUS = 0.15F, TILT = 22, YAW = 45;

	private Previews() {}

	/** An item that exists only in the menu. */
	public static final class Dropped extends ItemEntityRenderState {}

	/** Added to the state of dropped items by mixin. */
	public interface Sized {
		float texturestyles$size();

		void texturestyles$size(float size);
	}

	/** Rotation that makes the front of an item look straight into the eyes of the player. half = half height of the item. */
	public static Quaternionf toEyes(ItemEntityRenderState s, CameraRenderState camera, float half) {
		if (s instanceof Dropped) return new Quaternionf().rotateY((float) Math.toRadians(180 - YAW)).rotateX((float) Math.toRadians(-TILT));
		Minecraft mc = Minecraft.getInstance();
		Vec3 eyes = camera.pos;
		if (!mc.options.getCameraType().isFirstPerson() && mc.player != null) eyes = mc.player.getEyePosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true));
		// Items float a little above the ground.
		double x = eyes.x - s.x, y = eyes.y - s.y - (half + 0.16) * ((Sized) s).texturestyles$size(), z = eyes.z - s.z;
		return new Quaternionf().rotateY((float) Math.atan2(x, z)).rotateX((float) -Math.atan2(y, Math.sqrt(x * x + z * z)));
	}

	public static float shadowRadius() {
		Config.Items i = Config.items();
		return i.shadow ? RADIUS * i.shadowSize : 0;
	}

	public static void shade(List<EntityRenderState.ShadowPiece> pieces) {
		float strength = Config.items().shadowStrength;
		if (strength != 1) pieces.replaceAll(p -> new EntityRenderState.ShadowPiece(p.relativeX(), p.relativeY(), p.relativeZ(), p.shapeBelow(), Math.min(1, p.alpha() * strength)));
	}

	private static ItemEntity entity;

	private static ItemEntityRenderState item(ItemStack stack) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return null;
		if (entity == null || entity.level() != mc.level) {
			entity = new ItemEntity(mc.level, 0, 0, 0, stack);
			// Never part of the world, but the game wants a number.
			entity.setId(-271828);
		}
		if (entity.getItem() != stack) entity.setItem(stack);
		if (!(mc.getEntityRenderDispatcher().getRenderer(entity) instanceof ItemEntityRenderer renderer)) return null;
		Dropped s = new Dropped();
		renderer.extractRenderState(entity, s, 1);
		s.ageInTicks = Util.getMillis() % 1000000 / 50F;
		s.bobOffset = 0;
		s.lightCoords = 0xF000F0;
		s.nameTag = null;
		s.outlineColor = 0;
		s.displayFireAnimation = false;
		s.count = 1;
		s.shadowPieces.clear();
		s.shadowRadius = shadowRadius();
		return s;
	}

	/**
	 * blocks = width of the ground, itemX = distance of the item from the middle in blocks. Takes menu units.
	 */
	static void scene(GuiGraphicsExtractor g, Models models, float scale, int sx, int sy, int sw, int sh, int blocks, boolean player, ItemStack stack, float itemX) {
		float size = Math.min(sw / (blocks * 1.5F), sh / (player ? 3.2F : 2.4F)), ox = sx + sw / 2F, oy = sy + sh * (player ? 0.68F : 0.55F);
		Models.Skin grass = models.get(Target.of("grass_block"), Styles.find(Target.of("grass_block"), "default"), false);
		if (grass != null) Models.ground(g, grass, ox, oy, size, blocks, (float) Math.toRadians(TILT), (float) Math.toRadians(YAW));
		int x0 = Math.round(sx * scale), y0 = Math.round(sy * scale), x1 = Math.round((sx + sw) * scale), y1 = Math.round((sy + sh) * scale);
		if (x1 <= x0 || y1 <= y0) return;
		float up = (oy - sy - sh / 2F) / size;
		Quaternionf tilt = new Quaternionf().rotateX((float) Math.toRadians(-TILT)).rotateY((float) Math.toRadians(YAW));
		Quaternionf turn = new Quaternionf().rotateZ((float) Math.PI).mul(tilt);
		if (player) {
			AvatarRenderState s = Mannequin.state(null, YAW, false, false);
			if (s != null) g.entity(s, size * scale, new Vector3f(-itemX, up, 0), turn, tilt, x0, y0, x1, y1);
		}
		ItemEntityRenderState d = item(stack);
		if (d == null) return;
		// Only the page for the size shows the real size, the others would cut off big items.
		if (!player) ((Sized) d).texturestyles$size(1);
		if (d.shadowRadius > 0) {
			// Where the item lies on the ground, seen from the middle of the ground.
			float at = itemX * (float) Math.cos(Math.toRadians(YAW)), half = blocks / 2F;
			for (int i = 0; i < blocks * blocks; i++) {
				d.shadowPieces.add(new EntityRenderState.ShadowPiece(i % blocks - half + at, 0.01F, i / blocks - half + at, Shapes.block(), 0.375F));
			}
			shade(d.shadowPieces);
		}
		g.entity(d, size * scale, new Vector3f(itemX, up, 0), turn, tilt, x0, y0, x1, y1);
	}
}
