package dev.texturestyles;

import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPatterns;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The player's own skin with enchanted armor and sword, to look at the enchantment glint. */
final class Mannequin {
	enum Armor {
		LEATHER(Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS, Items.WOODEN_SWORD),
		COPPER(Items.COPPER_HELMET, Items.COPPER_CHESTPLATE, Items.COPPER_LEGGINGS, Items.COPPER_BOOTS, Items.COPPER_SWORD),
		CHAINMAIL(Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS, Items.STONE_SWORD),
		IRON(Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS, Items.IRON_SWORD),
		GOLD(Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS, Items.GOLDEN_SWORD),
		DIAMOND(Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS, Items.DIAMOND_SWORD),
		NETHERITE(Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS, Items.NETHERITE_SWORD);

		private final Item[] items;
		private ItemStack[] stacks, plain;

		Armor(Item... items) {
			this.items = items;
		}

		/** Helmet, chestplate, leggings, boots, sword. */
		ItemStack stack(int i) {
			if (stacks == null) {
				stacks = new ItemStack[items.length];
				for (int k = 0; k < stacks.length; k++) {
					stacks[k] = new ItemStack(items[k]);
					stacks[k].set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
				}
			}
			return stacks[i];
		}

		/** The same without enchantment. */
		ItemStack plain(int i) {
			if (plain == null) {
				plain = new ItemStack[items.length];
				for (int k = 0; k < plain.length; k++) plain[k] = new ItemStack(items[k]);
			}
			return plain[i];
		}

		static Armor current() {
			for (Armor a : values()) if (a.name().toLowerCase(Locale.ROOT).equals(Config.glintArmor())) return a;
			return NETHERITE;
		}
	}

	private Mannequin() {}


	/** Takes GUI units of the game, not of the menu. turn is an angle in degrees. */
	static void draw(GuiGraphicsExtractor g, Armor armor, int x0, int y0, int x1, int y1, float turn) {
		draw(g, armor, x0, y0, x1, y1, turn, true, false);
	}

	static void draw(GuiGraphicsExtractor g, Armor armor, int x0, int y0, int x1, int y1, float turn, boolean glint, boolean hurt) {
		AvatarRenderState s = state(armor, turn, glint, hurt);
		if (s != null) show(g, s, x0, y0, x1, y1);
	}

	/** Shows the textures of an armor. With trims, those that the player wears or an example. */
	static void armor(GuiGraphicsExtractor g, Armor armor, boolean trims, int x0, int y0, int x1, int y1, float turn) {
		AvatarRenderState s = state(armor, turn, false, false);
		if (s == null) return;
		if (trims) {
			s.headEquipment = trimmed(armor, 0, EquipmentSlot.HEAD);
			s.chestEquipment = trimmed(armor, 1, EquipmentSlot.CHEST);
			s.legsEquipment = trimmed(armor, 2, EquipmentSlot.LEGS);
			s.feetEquipment = trimmed(armor, 3, EquipmentSlot.FEET);
		}
		show(g, s, x0, y0, x1, y1);
	}

	private static ItemStack trimmed(Armor armor, int i, EquipmentSlot slot) {
		var player = Minecraft.getInstance().player;
		ItemStack worn = player.getItemBySlot(slot), out = armor.plain(i).copy();
		ArmorTrim trim = worn.getItem() == out.getItem() ? worn.get(DataComponents.TRIM) : null;
		if (trim == null) {
			var all = player.registryAccess();
			var material = all.lookupOrThrow(Registries.TRIM_MATERIAL).get(armor == Armor.NETHERITE ? TrimMaterials.GOLD : TrimMaterials.QUARTZ);
			var pattern = all.lookupOrThrow(Registries.TRIM_PATTERN).get(TrimPatterns.SILENCE);
			// Servers decide which trims there are.
			if (material.isEmpty() || pattern.isEmpty()) return out;
			trim = new ArmorTrim(material.get(), pattern.get());
		}
		out.set(DataComponents.TRIM, trim);
		return out;
	}

	private static final ItemStack SHIELD = new ItemStack(Items.SHIELD);

	/** Own skin, sword in the right hand and the shield held up with the left one. */
	static void shield(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, float turn) {
		AvatarRenderState s = state(null, turn, false, false);
		if (s == null) return;
		s.leftHandItemStack = SHIELD;
		s.leftArmPose = HumanoidModel.ArmPose.BLOCK;
		s.isUsingItem = true;
		s.useItemHand = net.minecraft.world.InteractionHand.OFF_HAND;
		Previews.using = true;
		try {
			Minecraft mc = Minecraft.getInstance();
			mc.getItemModelResolver().updateForLiving(s.leftHandItemState, SHIELD, ItemDisplayContext.THIRD_PERSON_LEFT_HAND, mc.player);
		} finally {
			Previews.using = false;
		}
		show(g, s, x0, y0, x1, y1);
	}

	/** armor null = none and only a netherite sword. */
	static AvatarRenderState state(Armor armor, float turn, boolean glint, boolean hurt) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return null;
		if (!(mc.getEntityRenderDispatcher().getRenderer(mc.player).createRenderState(mc.player, 1) instanceof AvatarRenderState s)) return null;
		ItemStack[] wear = new ItemStack[5];
		for (int i = 0; i < 5; i++) wear[i] = armor == null ? i == 4 ? Armor.NETHERITE.plain(4) : ItemStack.EMPTY : glint ? armor.stack(i) : armor.plain(i);
		s.lightCoords = 0xF000F0;
		s.shadowPieces.clear();
		s.outlineColor = 0;
		s.nameTag = null;
		s.scoreText = null;
		s.headEquipment = wear[0];
		s.chestEquipment = wear[1];
		s.legsEquipment = wear[2];
		s.feetEquipment = wear[3];
		s.headItem.clear();
		s.wornHeadType = null;
		s.mainArm = HumanoidArm.RIGHT;
		s.rightHandItemStack = wear[4];
		s.rightArmPose = HumanoidModel.ArmPose.ITEM;
		mc.getItemModelResolver().updateForLiving(s.rightHandItemState, wear[4], ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, mc.player);
		s.leftHandItemStack = ItemStack.EMPTY;
		s.leftArmPose = HumanoidModel.ArmPose.EMPTY;
		s.leftHandItemState.clear();
		s.showCape = false;
		Cosmetics.dress(s, 0);
		s.pose = Pose.STANDING;
		s.isCrouching = s.isFallFlying = s.isVisuallySwimming = s.isPassenger = s.isUsingItem = s.isAutoSpinAttack = s.isInvisible = false;
		s.hasRedOverlay = hurt;
		s.swimAmount = s.swingAnimation = s.walkAnimationSpeed = s.deathTime = s.ticksUsingItem = 0;
		s.bedOrientation = null;
		s.arrowCount = s.stingerCount = 0;
		s.scale = 1;
		s.bodyRot = 180 + turn;
		s.yRot = s.xRot = 0;
		return s;
	}

	/** Own skin with cosmetics, or only its head. */
	static void cosmetics(GuiGraphicsExtractor g, long worn, int x0, int y0, int x1, int y1, float turn, boolean head) {
		AvatarRenderState s = state(null, turn, false, false);
		if (s == null) return;
		s.rightHandItemStack = ItemStack.EMPTY;
		s.rightHandItemState.clear();
		s.rightArmPose = HumanoidModel.ArmPose.EMPTY;
		s.skin = Minecraft.getInstance().player.getSkin();
		s.capeFlap = s.capeLean2 = 0;
		s.capeLean = 12 + 4 * net.minecraft.util.Mth.sin(s.ageInTicks * 0.05F);
		Cosmetics.dress(s, worn);
		boolean wings = Cosmetics.Slot.WINGS.get(worn) > 0;
		if (head && wings) show(g, s, x0, y0, x1, y1, Math.min((y1 - y0) / 1.5F, (x1 - x0) / 2.35F), 1.25F, -4);
		else if (head && Cosmetics.Slot.HALO.get(worn) > 0) show(g, s, x0, y0, x1, y1, (y1 - y0) / 1.3F, 1.9F, -20);
		else if (head) show(g, s, x0, y0, x1, y1, (y1 - y0) / 1.02F, 1.72F, -6);
		else show(g, s, x0, y0, x1, y1, Math.min((y1 - y0) / 2.95F, (x1 - x0) / (wings ? 2.5F : 1.5F)), 1.16F, -12);
	}

	private static void show(GuiGraphicsExtractor g, AvatarRenderState s, int x0, int y0, int x1, int y1) {
		show(g, s, x0, y0, x1, y1, Math.min((y1 - y0) / 2.25F, (x1 - x0) / 1.5F), 0.93F, -6);
	}

	/** middle = height in blocks that is shown in the middle. */
	private static void show(GuiGraphicsExtractor g, AvatarRenderState s, int x0, int y0, int x1, int y1, float size, float middle, float above) {
		if (x1 <= x0 || y1 <= y0) return;
		Quaternionf tilt = new Quaternionf().rotateX((float) Math.toRadians(above));
		g.entity(s, size, new Vector3f(0, middle, 0), new Quaternionf().rotateZ((float) Math.PI).mul(tilt), tilt, x0, y0, x1, y1);
	}

	/** Upper half of the own skin with room above it, to compare the height of halos. */
	static void height(GuiGraphicsExtractor g, long worn, int x0, int y0, int x1, int y1, float turn) {
		AvatarRenderState s = state(null, turn, false, false);
		if (s == null) return;
		s.rightHandItemStack = ItemStack.EMPTY;
		s.rightHandItemState.clear();
		s.rightArmPose = HumanoidModel.ArmPose.EMPTY;
		s.skin = Minecraft.getInstance().player.getSkin();
		Cosmetics.dress(s, worn);
		show(g, s, x0, y0, x1, y1, Math.min((y1 - y0) / 1.75F, (x1 - x0) / 1.02F), 1.93F, -8);
	}
}