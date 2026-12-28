package dev.texturestyles;

import dev.texturestyles.Tex.Zone;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A block or item whose textures can be changed on their own. */
public final class Target {
	public enum Shape { CRYSTAL, CUBE, FLAT, SHIELD, SKY, FONT }

	public final String id;
	public final Item item;
	public final Shape shape;
	public final List<Tex> textures;
	/** Indices into textures for top, side and bottom of the cube preview. */
	public final int[] faces;
	private ItemStack icon;

	/** Set if the target is not simply one item, e.g. "hearts". */
	private boolean special;

	private Target special() {
		special = true;
		return this;
	}

	private Target(String id, Item item, Shape shape, int[] faces, Tex... textures) {
		this.id = id;
		this.item = item;
		this.shape = shape;
		this.faces = faces;
		this.textures = List.of(textures);
	}

	private static Target cube(String id, Item item, Zone zone) {
		return new Target(id, item, Shape.CUBE, new int[]{0, 0, 0}, Tex.block(id, zone));
	}

	private static Tex[] with(List<Tex> main, String... extras) {
		return java.util.stream.Stream.concat(main.stream(), java.util.Arrays.stream(extras).map(e -> Tex.block(e, Zone.NONE).asExtra())).toArray(Tex[]::new);
	}

	private static Target flat(String id, Item item) {
		return new Target(id, item, Shape.FLAT, null, Tex.item(id, Zone.NONE));
	}

	public static final List<Target> ALL = List.of(
		new Target("end_crystal", Items.END_CRYSTAL, Shape.CRYSTAL, null,
			Tex.entity("entity/end_crystal/end_crystal", "crystal.png", Zone.CRYSTAL_MODEL),
			Tex.item("end_crystal", Zone.CRYSTAL_ITEM)),
		cube("obsidian", Items.OBSIDIAN, Zone.NONE),
		new Target("respawn_anchor", Items.RESPAWN_ANCHOR, Shape.CUBE, new int[]{0, 6, 7},
			Tex.block("respawn_anchor_top", Zone.VIVID_OR_BRIGHT), Tex.block("respawn_anchor_top_off", Zone.VIVID_OR_BRIGHT),
			Tex.block("respawn_anchor_side0", Zone.VIVID_OR_BRIGHT), Tex.block("respawn_anchor_side1", Zone.VIVID_OR_BRIGHT),
			Tex.block("respawn_anchor_side2", Zone.VIVID_OR_BRIGHT), Tex.block("respawn_anchor_side3", Zone.VIVID_OR_BRIGHT),
			Tex.block("respawn_anchor_side4", Zone.VIVID_OR_BRIGHT), Tex.block("respawn_anchor_bottom", Zone.VIVID_OR_BRIGHT)),
		cube("glowstone", Items.GLOWSTONE, Zone.NONE),
		flat("totem_of_undying", Items.TOTEM_OF_UNDYING),
		flat("ender_pearl", Items.ENDER_PEARL),
		flat("golden_apple", Items.GOLDEN_APPLE),
		flat("experience_bottle", Items.EXPERIENCE_BOTTLE),
		new Target("fire", Items.FLINT_AND_STEEL, Shape.FLAT, null, Tex.block("fire_0", Zone.NONE), Tex.block("fire_1", Zone.NONE)).special(),
		flat("trident", Items.TRIDENT),
		flat("mace", Items.MACE),
		flat("netherite_sword", Items.NETHERITE_SWORD),
		flat("netherite_axe", Items.NETHERITE_AXE),
		flat("netherite_pickaxe", Items.NETHERITE_PICKAXE),
		flat("netherite_shovel", Items.NETHERITE_SHOVEL),
		new Target("netherite_armor", Items.NETHERITE_CHESTPLATE, Shape.FLAT, null,
			Tex.item("netherite_chestplate", Zone.NONE), Tex.item("netherite_helmet", Zone.NONE),
			Tex.item("netherite_leggings", Zone.NONE), Tex.item("netherite_boots", Zone.NONE),
			Tex.entity("entity/equipment/humanoid/netherite", "armor.png", Zone.NONE),
			Tex.entity("entity/equipment/humanoid_leggings/netherite", "armor_leggings.png", Zone.NONE)).special(),
		flat("diamond_sword", Items.DIAMOND_SWORD),
		flat("diamond_axe", Items.DIAMOND_AXE),
		flat("diamond_pickaxe", Items.DIAMOND_PICKAXE),
		flat("diamond_shovel", Items.DIAMOND_SHOVEL),
		new Target("diamond_armor", Items.DIAMOND_CHESTPLATE, Shape.FLAT, null,
			Tex.item("diamond_chestplate", Zone.NONE), Tex.item("diamond_helmet", Zone.NONE),
			Tex.item("diamond_leggings", Zone.NONE), Tex.item("diamond_boots", Zone.NONE),
			Tex.entity("entity/equipment/humanoid/diamond", "armor.png", Zone.NONE),
			Tex.entity("entity/equipment/humanoid_leggings/diamond", "armor_leggings.png", Zone.NONE)).special(),
		new Target("shield", Items.SHIELD, Shape.SHIELD, null, Tex.shield("entity/shield/shield_base_nopattern", "shield.png"), Tex.shield("entity/shield/shield_base", "shield_pattern.png")),
		new Target("elytra", Items.ELYTRA, Shape.FLAT, null,
			Tex.item("elytra", Zone.NONE), Tex.item("elytra_broken", Zone.NONE), Tex.entity("entity/equipment/wings/elytra", "wings.png", Zone.NONE)),
		flat("wind_charge", Items.WIND_CHARGE),
		flat("firework_rocket", Items.FIREWORK_ROCKET),
		new Target("potions", Items.SPLASH_POTION, Shape.FLAT, null, Tex.item("splash_potion", Zone.NONE), Tex.item("potion", Zone.NONE),
			Tex.item("lingering_potion", Zone.NONE), Tex.item("potion_overlay", Zone.NONE)).special(),
		new Target("crossbow", Items.CROSSBOW, Shape.FLAT, null, Tex.item("crossbow_standby", Zone.NONE), Tex.item("crossbow_pulling_0", Zone.NONE),
			Tex.item("crossbow_pulling_1", Zone.NONE), Tex.item("crossbow_pulling_2", Zone.NONE), Tex.item("crossbow_arrow", Zone.NONE), Tex.item("crossbow_firework", Zone.NONE)),
		new Target("bow", Items.BOW, Shape.FLAT, null, Tex.item("bow", Zone.NONE), Tex.item("bow_pulling_0", Zone.NONE),
			Tex.item("bow_pulling_1", Zone.NONE), Tex.item("bow_pulling_2", Zone.NONE)),
		new Target("tnt", Items.TNT, Shape.CUBE, new int[]{0, 1, 2},
			Tex.block("tnt_top", Zone.VIVID), Tex.block("tnt_side", Zone.VIVID), Tex.block("tnt_bottom", Zone.VIVID)),
		new Target("cobweb", Items.COBWEB, Shape.FLAT, null, Tex.block("cobweb", Zone.NONE)),
		new Target("stone", Items.STONE, Shape.CUBE, new int[]{0, 0, 0}, with(List.of(Tex.block("stone", Zone.NONE)),
			"coal_ore", "iron_ore", "copper_ore", "gold_ore", "redstone_ore", "emerald_ore", "lapis_ore", "diamond_ore")),
		new Target("deepslate", Items.DEEPSLATE, Shape.CUBE, new int[]{0, 1, 0}, with(List.of(Tex.block("deepslate_top", Zone.NONE), Tex.block("deepslate", Zone.NONE)),
			"deepslate_coal_ore", "deepslate_iron_ore", "deepslate_copper_ore", "deepslate_gold_ore", "deepslate_redstone_ore", "deepslate_emerald_ore",
			"deepslate_lapis_ore", "deepslate_diamond_ore", "cobbled_deepslate", "polished_deepslate", "chiseled_deepslate", "deepslate_bricks",
			"cracked_deepslate_bricks", "deepslate_tiles", "cracked_deepslate_tiles", "reinforced_deepslate_side", "reinforced_deepslate_top", "reinforced_deepslate_bottom")),
		new Target("grass_block", Items.GRASS_BLOCK, Shape.CUBE, new int[]{0, 1, 0}, Tex.block("grass_block_top", Zone.NONE), Tex.block("grass_block_side", Zone.NONE),
			Tex.block("grass_block_side_overlay", Zone.NONE), Tex.colormap("grass")),
		cube("dirt", Items.DIRT, Zone.NONE),
		cube("sand", Items.SAND, Zone.NONE),
		new Target("snow", Items.SNOW_BLOCK, Shape.CUBE, new int[]{0, 1, 0}, Tex.block("snow", Zone.NONE), Tex.block("grass_block_snow", Zone.NONE)),
		new Target("break_animation", Items.IRON_PICKAXE, Shape.FLAT, null, Tex.entity("block/destroy_stage_7", "destroy_7.png", Zone.NONE),
			Tex.entity("block/destroy_stage_0", "destroy_0.png", Zone.NONE), Tex.entity("block/destroy_stage_1", "destroy_1.png", Zone.NONE),
			Tex.entity("block/destroy_stage_2", "destroy_2.png", Zone.NONE), Tex.entity("block/destroy_stage_3", "destroy_3.png", Zone.NONE),
			Tex.entity("block/destroy_stage_4", "destroy_4.png", Zone.NONE), Tex.entity("block/destroy_stage_5", "destroy_5.png", Zone.NONE),
			Tex.entity("block/destroy_stage_6", "destroy_6.png", Zone.NONE), Tex.entity("block/destroy_stage_8", "destroy_8.png", Zone.NONE),
			Tex.entity("block/destroy_stage_9", "destroy_9.png", Zone.NONE)).special(),
		new Target("hearts", Items.DYE.red(), Shape.FLAT, null,
			Tex.hud("heart/full"), Tex.hud("heart/half"), Tex.hud("heart/container"), Tex.hud("heart/full_blinking"),
			Tex.hud("heart/half_blinking"), Tex.hud("heart/container_blinking"), Tex.hud("heart/absorbing_full"), Tex.hud("heart/absorbing_half"),
			Tex.hud("heart/absorbing_full_blinking"), Tex.hud("heart/absorbing_half_blinking"),
			Tex.hud("heart/hardcore_full"), Tex.hud("heart/hardcore_half"), Tex.hud("heart/hardcore_full_blinking"), Tex.hud("heart/hardcore_half_blinking"),
			Tex.hud("heart/container_hardcore"), Tex.hud("heart/container_hardcore_blinking"),
			Tex.hud("heart/poisoned_full"), Tex.hud("heart/poisoned_half"), Tex.hud("heart/poisoned_full_blinking"), Tex.hud("heart/poisoned_half_blinking"),
			Tex.hud("heart/withered_full"), Tex.hud("heart/withered_half"), Tex.hud("heart/withered_full_blinking"), Tex.hud("heart/withered_half_blinking")).special(),
		new Target("hunger", Items.COOKED_BEEF, Shape.FLAT, null, Tex.hud("food_full"), Tex.hud("food_half"), Tex.hud("food_empty"),
			Tex.hud("food_full_hunger"), Tex.hud("food_half_hunger"), Tex.hud("food_empty_hunger")).special(),
		new Target("armor_bar", Items.IRON_CHESTPLATE, Shape.FLAT, null, Tex.hud("armor_full"), Tex.hud("armor_half"), Tex.hud("armor_empty")).special(),
		new Target("xp_bar", Items.DYE.lime(), Shape.FLAT, null, Tex.hud("experience_bar_progress"), Tex.hud("experience_bar_background")).special(),
		new Target("hotbar", Items.ITEM_FRAME, Shape.FLAT, null, Tex.hud("hotbar"), Tex.hud("hotbar_selection"),
			Tex.hud("hotbar_offhand_left"), Tex.hud("hotbar_offhand_right")).special(),
		new Target("inventory", Items.CHEST, Shape.FLAT, null, Tex.entity("gui/container/inventory", "inventory.png", Zone.NONE),
			Tex.entity("gui/container/generic_54", "chest.png", Zone.NONE), Tex.entity("gui/container/shulker_box", "shulker_box.png", Zone.NONE),
			Tex.entity("gui/container/crafting_table", "crafting_table.png", Zone.NONE)).special(),
		new Target("crosshair", Items.SPYGLASS, Shape.FLAT, null, Tex.hud("crosshair")).special(),
		new Target("glint", Items.ENCHANTED_BOOK, Shape.FLAT, null,
			Tex.entity("misc/enchanted_glint_item", "glint_item.png", Zone.NONE), Tex.entity("misc/enchanted_glint_armor", "glint_armor.png", Zone.NONE)).special(),
		new Target("fonts", Items.NAME_TAG, Shape.FONT, null, Tex.font("ascii"), Tex.font("accented")).special(),
		new Target("sky", Items.CLOCK, Shape.SKY, null, Tex.sky(Sky.FILE), Tex.sky(Sky.PREVIEW)).special()
	);

	public ItemStack icon() {
		if (icon == null) icon = new ItemStack(item);
		return icon;
	}

	public Component name() {
		return special ? Component.translatable("texturestyles.target." + id) : item.getName(icon());
	}

	/** Targets with a switch for glowing: crystals, anchors and the trims of armor. */
	public boolean canGlow() {
		return id.equals("end_crystal") || id.equals("respawn_anchor") || isArmor();
	}

	/** Targets whose filter can be limited to the eyes. */
	public boolean hasEyes() {
		return id.equals("totem_of_undying");
	}

	public boolean isArmor() {
		return id.equals("netherite_armor") || id.equals("diamond_armor");
	}

	private static final java.util.Set<String> IN_HAND = java.util.Set.of("end_crystal", "respawn_anchor", "obsidian", "glowstone", "totem_of_undying",
		"golden_apple", "experience_bottle", "ender_pearl", "mace", "netherite_sword", "netherite_axe", "netherite_pickaxe", "netherite_shovel",
		"diamond_sword", "diamond_axe", "diamond_pickaxe", "diamond_shovel", "bow", "crossbow", "trident", "wind_charge", "firework_rocket");

	/** Targets whose size in the hand can be changed. */
	public boolean canResize() {
		return IN_HAND.contains(id);
	}

	/** Skies and fonts are too different for the pixel editor. */
	public boolean canEdit() {
		return shape != Shape.SKY && shape != Shape.FONT;
	}

	public static Target of(String id) {
		for (Target t : ALL) if (t.id.equals(id)) return t;
		throw new IllegalArgumentException(id);
	}

	/** True if frame and core can be colored separately. */
	public boolean twoZones() {
		return textures.get(0).zone() != Zone.NONE;
	}

	public static Target byItem(Item item) {
		for (Target t : ALL) if (t.item == item && !t.special) return t;
		return null;
	}
}