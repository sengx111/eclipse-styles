package dev.texturestyles.test;

import dev.texturestyles.Config;
import dev.texturestyles.EditorScreen;
import dev.texturestyles.ImportScreen;
import dev.texturestyles.Packs;
import dev.texturestyles.SoundScreen;
import dev.texturestyles.Sounds;
import dev.texturestyles.StyleScreen;
import dev.texturestyles.Styles;
import dev.texturestyles.Synth;
import dev.texturestyles.Target;
import dev.texturestyles.TextureSwapper;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;
import com.mojang.blaze3d.platform.InputConstants;

/** Plays through the whole menu in the real game. Window 1280x720, so one menu unit is two pixels. */
public class StylesTest implements FabricClientGameTest {
	private ClientGameTestContext ctx;

	@Override
	public void runTest(ClientGameTestContext context) {
		ctx = context;
		String duo = System.getenv("TEXTURE_STYLES_DUO");
		if (duo != null) {
			new DuoTest(ctx).run(duo);
			return;
		}
		if ("8".equals(System.getenv("TEXTURE_STYLES_TEST_PART"))) {
			// Settings from before the mod got its new name.
			ctx.runOnClient(mc -> {
				var file = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("texture-styles.json");
				try {
					java.nio.file.Files.createDirectories(file.getParent());
					java.nio.file.Files.writeString(file, "{\"lunarTag\": false, \"background\": \"lunar\", \"look\": 1}");
					Config.load();
					check(!Config.eclipseTag() && Config.background().equals("moonlight") && Config.cosmetics() == 1, "old settings are kept");
					Config.save();
					Config.load();
					check(!Config.eclipseTag() && Config.background().equals("moonlight") && !java.nio.file.Files.readString(file).contains("lunar"), "saved with the new names");
					java.nio.file.Files.writeString(file, "{}");
					Config.load();
					check(Config.eclipseTag() && Config.background().isEmpty(), "defaults");
				} catch (java.io.IOException e) {
					throw new RuntimeException(e);
				}
			});
			try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
				var server = world.getServer();
				ShaderPack.use(ctx);
				server.runCommand("gamemode creative @a");
				server.runCommand("time set midnight");
				server.runCommand("tp @a 0.5 -60 -4 0 0");
				server.runCommand("summon end_crystal 0.5 -60 2 {ShowBottom:0b}");
				ctx.waitTicks(40);
				for (float strength : new float[]{0, 1, 2}) {
					glow("end_crystal", strength);
					Config.of(Target.of("end_crystal")).glow = strength > 0;
					ctx.waitTicks(10);
					shot("h" + (int) strength);
				}
			}
			return;
		}
		makePack();
		if (System.getenv("TEXTURE_STYLES_VULKAN") == null) ctx.getInput().resizeWindow(1280, 720);
		ctx.runOnClient(mc -> {
			mc.options.guiScale().set(3);
			mc.resizeGui();
		});
		try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
			var server = world.getServer();
			for (String c : new String[]{
				"gamemode creative @a", "time set noon", "tp @a 0.5 -60 -3.2 0 -4",
				"setblock -2 -60 1 respawn_anchor[charges=4]", "setblock -4 -60 2 respawn_anchor", "setblock 0 -60 1 obsidian",
				"setblock 3 -60 1 diamond_ore", "setblock 5 -60 2 glowstone", "summon end_crystal 0.5 -59 1.5 {ShowBottom:0b}",
				"give @a netherite_sword"}) server.runCommand(c);
			ShaderPack.use(ctx);
			ctx.waitTicks(20);
			world.getConnection().waitForChunksRender();
			shot("01_before");
			ctx.runOnClient(mc -> {
				for (Target t : Target.ALL) for (var tex : t.textures) {
					if (tex.packPath().isEmpty()) continue;
					check(mc.getResourceManager().getResource(net.minecraft.resources.Identifier.withDefaultNamespace(tex.packPath())).isPresent(), "the game has " + tex.packPath());
				}
			});

			String part = System.getenv("TEXTURE_STYLES_TEST_PART");
			if ("3".equals(part)) {
				new JarTest(ctx).run(world);
				return;
			}
			if ("4".equals(part)) {
				new NewsTest(ctx).run(world);
				return;
			}
			if ("6".equals(part)) {
				shine(world);
				return;
			}
			if ("5".equals(part)) {
				new OrderTest(ctx).run(world);
				return;
			}
			if ("2".equals(part)) {
				secondHalf(world);
				return;
			}
			glow("end_crystal", 2);
			glow("respawn_anchor", 1.5F);
			ctx.waitTicks(10);
			shot("02_glow");

			ctx.getInput().pressKey(InputConstants.KEY_J);
			ctx.waitForScreen(StyleScreen.class);
			ctx.waitTicks(30);
			shot("03_menu");
			click(221, 237);
			check(!Config.of(Target.of("end_crystal")).style.equals("default"), "clicking a card selects a style");
			ctx.waitTicks(10);
			shot("04_menu_selected");

			click(87, 52);
			ctx.waitForScreen(ImportScreen.class);
			ctx.waitTicks(5);
			shot("05_import");
			click(120, 176);
			ctx.waitTicks(20);
			shot("06_import_choose");
			click(150, 285);
			ctx.waitTicks(20);
			shot("07_imported");
			check(Styles.custom(Target.of("end_crystal")).size() == 1, "import created a crystal style");
			check(Styles.custom(Target.of("netherite_sword")).size() == 1, "import created a sword style");

			scanRealPacks();
			String own = Styles.custom(Target.of("obsidian")).get(0).id();
			choose("obsidian", own);
			choose("end_crystal", Styles.custom(Target.of("end_crystal")).get(0).id());
			choose("netherite_sword", Styles.custom(Target.of("netherite_sword")).get(0).id());
			choose("respawn_anchor", "gradient_galaxy");
			choose("stone", "full_cyan");
			choose("glowstone", "gradient_sunset");
			choose("hearts", "full_purple");
			choose("hotbar", "full_purple");

			Target anchor = Target.of("respawn_anchor");
			screen(() -> new EditorScreen(anchor, Styles.find(anchor, "default")));
			ctx.waitTicks(5);
			click(500, 153);
			click(220, 180);
			click(232, 180);
			ctx.waitTicks(5);
			shot("08_editor");
			click(520, 306);
			ctx.waitForScreen(StyleScreen.class);
			check(Styles.custom(anchor).size() == 1, "editor saved a style");
			check(Config.of(anchor).style.startsWith("own/"), "saved style is selected");
			ctx.waitTicks(20);
			shot("09_after_editor");

			// The sword has a new outline, so closing the menu reloads the models once.
			ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
			ctx.waitTicks(5);
			ctx.waitFor(mc -> mc.gui.overlay() == null && !dev.texturestyles.QuietReload.busy() && mc.gui.screen() == null, 1200);
			ctx.waitTicks(20);
			shot("10_world_styled");

			for (Target t : Target.ALL) for (var s : Styles.custom(t)) {
				if (s.id().equals("own/sengx jizz") && !t.id.equals("netherite_sword")) choose(t.id, s.id());
			}
			ctx.waitTicks(10);
			shot("10b_real_pack");
			ctx.runOnClient(mc -> mc.gui.setScreen(StyleScreen.forTarget(Target.of("glowstone"))));
			ctx.waitTicks(30);
			shot("10c_menu_blocks");
			check(!Styles.find(Target.of("shield"), "own/sengx jizz").models().isEmpty(), "shield model is imported from packs");
			screen(() -> null);


			for (Target t : Target.ALL) {
				Config.of(t).glow = false;
				choose(t.id, "default");
			}
			ctx.runOnClient(mc -> mc.gui.setScreen(new StyleScreen()));
			ctx.waitTicks(3);
			ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
			ctx.waitTicks(5);
			ctx.waitFor(mc -> mc.gui.overlay() == null && !dev.texturestyles.QuietReload.busy(), 1200);
			ctx.waitTicks(10);
			shot("11_back_to_default");

			glowing(world);
			sounds(world);
			cosmetics(world);
			if (part == null) {
				secondHalf(world);
				new JarTest(ctx).run(world);
				new NewsTest(ctx).run(world);
				new OrderTest(ctx).run(world);
			}
		}
	}

	/** Trims and anchors shine at certain spots only. */
	private void glowing(TestSingleplayerContext world) {
		var server = world.getServer();
		String[] slots = {"head", "helmet", "chest", "chestplate", "legs", "leggings", "feet", "boots"};
		String[][] stands = {{"netherite", "gold", "silence"}, {"diamond", "quartz", "silence"}, {"netherite", "netherite", "rib"}, {"iron", "redstone", "silence"}};
		server.runCommand("tp @a 100.5 -60 -3.4 0 8");
		ctx.waitTicks(5);
		for (int i = 0; i < stands.length; i++) {
			StringBuilder eq = new StringBuilder();
			for (int k = 0; k < 8; k += 2) eq.append(k > 0 ? "," : "").append(slots[k]).append(":{id:\"").append(stands[i][0]).append("_").append(slots[k + 1]).append("\",components:{\"minecraft:trim\":{material:\"").append(stands[i][1]).append("\",pattern:\"").append(stands[i][2]).append("\"}}}");
			server.runCommand("summon armor_stand " + (102.3 - i * 1.2) + " -60 0.5 {Tags:[\"trim\"],NoGravity:1b,Rotation:[180f,0f],equipment:{" + eq + "}}");
		}
		for (String c : new String[]{"setblock 108 -60 1 respawn_anchor", "setblock 110 -60 1 respawn_anchor[charges=4]", "setblock 110 -60 2 stone", "setblock 109 -60 3 respawn_anchor[charges=2]", "setblock 109 -58 2 respawn_anchor[charges=1]"}) server.runCommand(c);
		ctx.waitTicks(20);
		world.getConnection().waitForChunksRender();
		for (String time : new String[]{"noon", "midnight"}) {
			server.runCommand("time set " + time);
			ctx.waitTicks(10);
			for (float strength : new float[]{0, 1, 2}) {
				for (String id : new String[]{"netherite_armor", "diamond_armor", "respawn_anchor"}) {
					glow(id, strength);
					Config.of(Target.of(id)).glow = strength > 0;
				}
				server.runCommand("tp @a 100.5 -60 -3.4 0 8");
				ctx.waitTicks(8);
				shot("60t_trims_" + time + (int) strength);
				server.runCommand("tp @a 109.5 -60 -1.6 0 14");
				ctx.waitTicks(8);
				shot("60a_anchor_" + time + (int) strength);
			}
		}
		server.runCommand("tp @a 102.3 -60 -1.1 0 10");
		ctx.waitTicks(8);
		shot("60t_close");
		server.runCommand("tp @a 103.8 -59 2 130 30");
		ctx.waitTicks(8);
		shot("60t_side");
		server.runCommand("tp @a 111.8 -57 -0.6 55 50");
		ctx.waitTicks(8);
		shot("60a_above");
		server.runCommand("time set noon");
		for (String id : new String[]{"netherite_armor", "diamond_armor", "respawn_anchor"}) {
			for (boolean on : new boolean[]{false, true}) {
				ctx.runOnClient(mc -> {
					Config.of(Target.of(id)).glowStrength = 1;
					Config.of(Target.of(id)).glow = on;
					TextureSwapper.apply(Target.of(id));
					Config.boxTransparency(on ? id.equals("diamond_armor") ? 0 : 100 : Config.BOXES);
					mc.gui.setScreen(StyleScreen.forTarget(Target.of(id)));
				});
				ctx.waitTicks(25);
				shot("60m_" + id + (on ? "_glow" : ""));
			}
			Config.of(Target.of(id)).glow = false;
		}
		ctx.runOnClient(mc -> {
			Config.boxTransparency(Config.BOXES);
			TextureSwapper.apply(Target.of("respawn_anchor"));
			mc.gui.setScreen(null);
		});
		server.runCommand("kill @e[tag=trim]");
	}

	/** Does not need anything from the first half, so both can run at the same time. */
	private void secondHalf(TestSingleplayerContext world) {
		collection(world);
		for (Target t : Target.ALL) choose(t.id, "default");
		glow("end_crystal", 2);
		features(world);
		items(world);
		ctx.getInput().resizeWindow(1920, 1080);
		ctx.runOnClient(mc -> {
			mc.options.guiScale().set(4);
			mc.resizeGui();
			mc.gui.setScreen(StyleScreen.forTarget(Target.of("end_crystal")));
		});
		ctx.waitTicks(40);
		shot("12_full_hd");
		themes();
		backgrounds();
		screen(() -> new SoundScreen().show("crystal_break"));
		ctx.waitTicks(5);
		shot("13_sounds_hd");
	}

	/** Every picture of the collection must be readable and belong to its category. */
	private void collection(TestSingleplayerContext world) {
		// The test framework empties the game folder at start, so the file arrives late.
		String file = System.getenv("TEXTURE_STYLES_TEST_COLLECTION");
		if (file == null) return;
		ctx.runOnClient(mc -> {
			try {
				Files.copy(Path.of(file), Styles.DIR.resolve("collection.zip"));
			} catch (java.io.IOException e) {
				throw new RuntimeException(e);
			}
			dev.texturestyles.Collection.open();
			Styles.reloadCustom();
			int styles = 0, images = 0;
			for (Target t : Target.ALL) {
				var known = t.textures.stream().map(x -> x.file()).toList();
				check(Styles.forTarget(t).stream().noneMatch(x -> x.id().startsWith("outline_")), "no outline styles for " + t.id);
				for (var s : dev.texturestyles.Collection.styles(t)) {
					styles++;
					check(Styles.find(t, s.id()) == s, "style can be found: " + s.id());
					for (var e : s.images().entrySet()) {
						images++;
						check(known.contains(e.getKey()), "known texture " + t.id + "/" + e.getKey());
						check(e.getValue() != dev.texturestyles.Collection.MISSING, "readable " + t.id + "/" + s.id() + "/" + e.getKey());
					}
				}
			}
			System.out.println("PACK collection: " + styles + " styles, " + images + " images");
			check(styles > 500, "collection was found");
		});
		// Every category once with a texture from the collection.
		for (Target t : Target.ALL) {
			var list = dev.texturestyles.Collection.styles(t);
			if (!list.isEmpty()) choose(t.id, list.get(list.size() / 2).id());
		}
		ctx.waitTicks(20);
		shot("10d_collection_world");
		for (String id : new String[]{"end_crystal", "respawn_anchor", "hearts", "hotbar", "inventory", "bow", "break_animation", "xp_bar", "diamond_armor", "grass_block", "sky", "fonts", "glint", "shield"}) {
			ctx.runOnClient(mc -> mc.gui.setScreen(StyleScreen.forTarget(Target.of(id))));
			ctx.waitTicks(20);
			shot("10e_" + id);
		}
		ctx.runOnClient(mc -> mc.gui.setScreen(StyleScreen.forTarget(Target.of("end_crystal"))));
		for (int i = 0; i < 25; i++) {
			ctx.runOnClient(mc -> mc.gui.screen().mouseScrolled(mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0, 0, -4));
			ctx.waitTicks(2);
		}
		ctx.waitTicks(10);
		shot("10f_scrolled");
		world.getServer().runCommand("gamemode survival @a");
		ctx.waitTicks(5);
		ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
		ctx.waitTicks(5);
		shot("10g_inventory");
		screen(() -> null);
		world.getServer().runCommand("gamemode creative @a");
		ctx.waitTicks(5);
	}

	private void filter(String id, int rgb) {
		ctx.runOnClient(mc -> {
			Config.of(Target.of(id)).filter = rgb;
			TextureSwapper.apply(Target.of(id));
		});
	}

	/** Color filter, sky, fonts, glint preview, armor tint and the locked window. */
	private void features(TestSingleplayerContext world) {
		var server = world.getServer();
		for (String id : new String[]{"end_crystal", "obsidian", "break_animation", "respawn_anchor", "hearts"}) {
			choose(id, "default");
			filter(id, 0xFF2A2A);
		}
		server.runCommand("tp @a 0.5 -60 -3.2 0 -4");
		ctx.waitTicks(10);
		shot("30_filter_red");
		ctx.runOnClient(mc -> mc.gui.setScreen(StyleScreen.forTarget(Target.of("break_animation"))));
		ctx.waitTicks(20);
		shot("31_filter_menu");
		for (String id : new String[]{"end_crystal", "obsidian", "break_animation", "respawn_anchor", "hearts"}) filter(id, -1);

		// Cracks while digging, in the filter color.
		screen(() -> null);
		server.runCommand("setblock 0 -60 1 stone");
		server.runCommand("item replace entity @a weapon.mainhand with air");
		server.runCommand("gamemode survival @a");
		server.runCommand("tp @a 0.5 -60 -2 0 22");
		for (int rgb : new int[]{-1, 0xFF2A2A, 0x2CF0F0}) {
			filter("break_animation", rgb);
			ctx.waitTicks(10);
			ctx.getInput().holdMouse(1);
			ctx.waitTicks(100);
			shot("31b_cracks_" + (rgb & 0xFFFFFF));
			ctx.getInput().releaseMouse(1);
		}
		filter("break_animation", -1);
		server.runCommand("setblock 0 -60 1 obsidian");
		server.runCommand("gamemode creative @a");
		server.runCommand("give @a netherite_sword");

		var skies = dev.texturestyles.Collection.styles(Target.of("sky"));
		server.runCommand("tp @a 0.5 -40 -3.2 30 -25");
		screen(() -> null);
		if (!skies.isEmpty()) {
			choose("sky", skies.get(4).id());
			ctx.waitFor(mc -> dev.texturestyles.Sky.active(), 400);
			ctx.waitTicks(5);
			shot("32_sky");
			server.runCommand("tp @a 0.5 -40 -3.2 0 -90");
			ctx.waitTicks(5);
			shot("32b_sky_up");
			server.runCommand("tp @a 0.5 -40 -3.2 30 -25");
			filter("sky", 0xFF2A2A);
			ctx.waitTicks(60);
			shot("33_sky_red");
			ctx.runOnClient(mc -> Config.skySun(true));
			ctx.waitTicks(3);
			shot("33b_sky_sun");
			ctx.runOnClient(mc -> Config.skySun(false));
			filter("sky", -1);
			choose("sky", skies.get(3).id());
			server.runCommand("execute in minecraft:the_end run tp @a 200 90 200 135 5");
			ctx.waitTicks(60);
			ctx.waitFor(mc -> mc.gui.screen() == null && mc.level != null && mc.level.dimension() == net.minecraft.world.level.Level.END, 1200);
			ctx.waitTicks(20);
			shot("33c_sky_end");
			server.runCommand("execute in minecraft:overworld run tp @a 0.5 -40 -3.2 30 -25");
			ctx.waitTicks(40);
			ctx.waitFor(mc -> mc.gui.screen() == null && mc.level.dimension() == net.minecraft.world.level.Level.OVERWORLD, 1200);
		}
		choose("sky", "gradient_sunset");
		filter("sky", -1);
		ctx.waitTicks(60);
		shot("34_sky_gradient");
		choose("sky", "default");
		filter("sky", 0xFF6AD0);
		ctx.waitTicks(5);
		check(!dev.texturestyles.Sky.active(), "normal sky is back");
		shot("35_sky_normal_pink");
		filter("sky", -1);

		for (String font : new String[]{"sys/comic", "pack", "sys/unicode"}) {
			var list = dev.texturestyles.Collection.styles(Target.of("fonts"));
			String id = font.equals("pack") ? list.isEmpty() ? "default" : list.get(0).id() : font;
			int before = ctx.computeOnClient(mc -> mc.font.width("Hello Minecraft"));
			choose("fonts", id);
			int after = ctx.computeOnClient(mc -> mc.font.width("Hello Minecraft"));
			System.out.println("PACK font " + id + " width " + before + " -> " + after);
			ctx.runOnClient(mc -> mc.gui.setScreen(StyleScreen.forTarget(Target.of("fonts"))));
			ctx.waitTicks(60);
			shot("36_font_" + font.replace('/', '_'));
			if (font.equals("sys/comic")) {
				check(before != after, "font changes letters");
				ctx.runOnClient(mc -> mc.reloadResourcePacks());
				ctx.waitTicks(5);
				ctx.waitFor(mc -> mc.gui.overlay() == null && !dev.texturestyles.QuietReload.busy(), 1200);
				ctx.waitTicks(20);
				check(ctx.computeOnClient(mc -> mc.font.width("Hello Minecraft")) == after, "font survives a reload");
			}
		}
		int unicode = ctx.computeOnClient(mc -> mc.font.width("Hello Minecraft"));
		choose("fonts", "default");
		check(ctx.computeOnClient(mc -> mc.font.width("Hello Minecraft")) != unicode, "normal font is back");

		for (String armor : new String[]{"leather", "gold", "diamond", "netherite"}) {
			choose("glint", armor.equals("diamond") ? "full_red" : armor.equals("netherite") ? "full_white" : "default");
			ctx.runOnClient(mc -> {
				Config.glintArmor(armor);
				mc.gui.setScreen(StyleScreen.forTarget(Target.of("glint")));
			});
			ctx.waitTicks(20);
			shot("37_glint_" + armor);
			if (armor.equals("netherite")) {
				ctx.runOnClient(mc -> {
					Config.of(Target.of("glint")).brightness = 2;
					TextureSwapper.apply(Target.of("glint"));
					mc.gui.setScreen(StyleScreen.forTarget(Target.of("glint")));
				});
				ctx.waitTicks(20);
				shot("37b_glint_bright");
				ctx.runOnClient(mc -> Config.of(Target.of("glint")).brightness = 1);
			}
		}

		// Moving the window: works, unless it is locked.
		for (boolean locked : new boolean[]{true, false}) {
			ctx.runOnClient(mc -> {
				Config.locked(locked);
				mc.gui.setScreen(StyleScreen.forTarget(Target.of("grass_block")));
			});
			ctx.waitTicks(5);
			ctx.getInput().setCursorPos(500, 85);
			ctx.waitTicks(2);
			ctx.getInput().holdMouse(1);
			ctx.waitTicks(2);
			ctx.getInput().setCursorPos(440, 65);
			ctx.waitTicks(3);
			ctx.getInput().releaseMouse(1);
			ctx.waitTicks(20);
			shot(locked ? "38_locked" : "39_moved");
		}
		ctx.getInput().setCursorPos(560, 105);
		ctx.waitTicks(1);
		ctx.getInput().holdMouse(1);
		ctx.waitTicks(1);
		ctx.getInput().setCursorPos(620, 125);
		ctx.waitTicks(2);
		ctx.getInput().releaseMouse(1);

		screen(() -> null);
		server.runCommand("tp @a 0.5 -60 -3.2 0 10");
		server.runCommand("summon zombie 0.5 -60 -0.5 {NoAI:1b,Silent:1b,Rotation:[180f,0f],equipment:{head:{id:\"diamond_helmet\"},chest:{id:\"iron_chestplate\"},legs:{id:\"netherite_leggings\"},feet:{id:\"golden_boots\"}}}");
		ctx.waitTicks(10);
		for (boolean on : new boolean[]{false, true}) {
			ctx.runOnClient(mc -> Config.damageTint(on));
			server.runCommand("damage @e[type=zombie,limit=1] 1");
			ctx.waitTicks(3);
			shot(on ? "41_tint_on" : "40_tint_off");
			ctx.waitTicks(25);
		}
		// Another hit color, set by clicking: green, then all the way to the right for the strength.
		for (boolean strong : new boolean[]{false, true}) {
			screen(dev.texturestyles.SettingsScreen::new);
			ctx.waitTicks(3);
			click(440, 88);
			check(((dev.texturestyles.SettingsScreen) ctx.computeOnClient(mc -> mc.gui.screen())).page() == dev.texturestyles.SettingsScreen.Page.HIT, "hit color box opens");
			click(strong ? 360 : 210, strong ? 119 : 103);
			ctx.waitTicks(3);
			shot(strong ? "42b_hit_page_strong" : "42_hit_page");
			screen(() -> null);
			server.runCommand("damage @e[type=zombie,limit=1] 1");
			ctx.waitTicks(3);
			shot(strong ? "43b_hit_strong" : "43_hit_green");
			ctx.waitTicks(25);
		}
		check(Config.hitColor() != 0xFF0000 && Config.hitStrength() > 60, "hit color was changed, is " + Integer.toHexString(Config.hitColor()) + " " + Config.hitStrength());
		server.runCommand("kill @e[type=zombie]");
		ctx.waitTicks(25);
	}

	private void page(dev.texturestyles.SettingsScreen.Page page, String name) {
		screen(() -> new dev.texturestyles.SettingsScreen(page));
		ctx.waitTicks(10);
		shot(name);
	}

	/** Shields, items in the hand and on the ground, and the moon in the player list. */
	private void items(TestSingleplayerContext world) {
		var server = world.getServer();
		var shields = dev.texturestyles.Collection.styles(Target.of("shield"));
		server.runCommand("clear @a");
		server.runCommand("item replace entity @a weapon.offhand with shield");
		server.runCommand("item replace entity @a weapon.mainhand with netherite_sword");
		server.runCommand("gamemode survival @a");
		server.runCommand("tp @a 0.5 -60 -3.2 0 10");
		screen(() -> null);
		choose("shield", "default");
		ctx.waitTicks(20);
		shot("50_shield_normal");
		if (!shields.isEmpty()) {
			var hand = net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
			check(dev.texturestyles.ShieldPose.get(hand, false) == null, "normal shield keeps the position of the game");
			int own = 0;
			for (var s : shields) {
				choose("shield", s.id());
				boolean model = dev.texturestyles.ShieldPose.get(hand, false) != null && dev.texturestyles.ShieldPose.get(hand, true) != null;
				check(model == !s.models().isEmpty(), "model of " + s.id());
				if (model) own++;
			}
			check(own == 13, "shields with a model of their own, is " + own);
			for (String name : new String[]{"EXK PACK V3.2", "Shant V4 Halloween", "xyzoom 5k", "Seymeennns Pack"}) {
				choose("shield", "pack/" + name);
				ctx.waitTicks(8);
				shot("50a_down_" + name.replace(' ', '_'));
				ctx.getInput().holdMouse(3);
				ctx.waitTicks(12);
				shot("50b_up_" + name.replace(' ', '_'));
				ctx.getInput().releaseMouse(3);
			}
		}
		ctx.runOnClient(mc -> mc.gui.setScreen(StyleScreen.forTarget(Target.of("shield"))));
		for (int i = 0; i < 4; i++) {
			ctx.waitTicks(45);
			shot("50d_shield_menu_" + i);
		}
		ctx.runOnClient(mc -> mc.gui.screen().mouseScrolled(mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0, 0, -6));
		ctx.waitTicks(20);
		shot("50e_shield_menu_down");
		screen(() -> null);
		ctx.getInput().releaseMouse(3);
		choose("shield", "full_red");
		ctx.waitTicks(5);
		shot("50c_shield_red");
		choose("shield", "default");

		// Boxes: Settings, Items, Item Size.
		screen(dev.texturestyles.SettingsScreen::new);
		ctx.waitTicks(3);
		shot("51_settings");
		click(200, 139);
		check(((dev.texturestyles.SettingsScreen) ctx.computeOnClient(mc -> mc.gui.screen())).page() == dev.texturestyles.SettingsScreen.Page.ITEMS, "items box opens");
		shot("51b_items");
		click(200, 88);
		check(((dev.texturestyles.SettingsScreen) ctx.computeOnClient(mc -> mc.gui.screen())).page() == dev.texturestyles.SettingsScreen.Page.SIZE, "item size box opens");
		ctx.waitTicks(10);
		click(420, 105);
		check(Config.itemSize(net.minecraft.world.item.Items.NETHERITE_SWORD) > 1.2F, "slider changes the held item, is " + Config.itemSize(net.minecraft.world.item.Items.NETHERITE_SWORD));
		shot("52_item_size");
		ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
		ctx.waitTicks(2);
		check(((dev.texturestyles.SettingsScreen) ctx.computeOnClient(mc -> mc.gui.screen())).page() == dev.texturestyles.SettingsScreen.Page.ITEMS, "back goes one step");

		ctx.runOnClient(mc -> {
			Config.itemSize(net.minecraft.world.item.Items.NETHERITE_SWORD, 1);
			Config.itemSize(net.minecraft.world.item.Items.CARROT, 2);
			Config.save();
			Config.load();
			check(Config.itemSize(net.minecraft.world.item.Items.CARROT) == 2, "size of any item is remembered");
			mc.gui.setScreen(null);
		});
		server.runCommand("item replace entity @a weapon.mainhand with carrot");
		ctx.waitTicks(20);
		shot("53_carrot_200");
		ctx.runOnClient(mc -> {
			Config.itemSize(net.minecraft.world.item.Items.CARROT, 1);
			Config.items().mainX = -50;
			Config.items().mainY = 50;
			Config.items().offY = -40;
		});
		ctx.waitTicks(5);
		shot("54_position");
		page(dev.texturestyles.SettingsScreen.Page.POSITION, "54b_position_menu");
		ctx.runOnClient(mc -> Config.items().mainX = Config.items().mainY = Config.items().offY = 0);

		server.runCommand("clear @a");
		server.runCommand("setblock 0 -60 1 air");
		server.runCommand("kill @e[type=end_crystal]");
		server.runCommand("tp @a 0.5 -60 -2.5 20 32");
		String[] things = {"totem_of_undying", "netherite_sword", "respawn_anchor"};
		for (int i = 0; i < things.length; i++) server.runCommand("summon item " + (i * 1.2 - 1.2) + " -60 0.2 {Item:{id:\"" + things[i] + "\"},PickupDelay:32767,NoGravity:1b,Motion:[0d,0d,0d]}");
		screen(() -> null);
		ctx.waitTicks(20);
		shot("55_dropped_normal");
		ctx.runOnClient(mc -> {
			Config.items().facing = true;
			Config.items().shadowSize = 3;
			Config.items().shadowStrength = 2;
		});
		ctx.waitTicks(5);
		shot("56_facing_big_shadow");
		ctx.runOnClient(mc -> {
			Config.items().dropSize = 2;
			Config.items().shadow = false;
		});
		ctx.waitTicks(5);
		shot("57_big_no_shadow");
		// One item differs from all others, also after a restart.
		ctx.runOnClient(mc -> {
			Config.items().dropSize = 1;
			Config.dropSize(net.minecraft.world.item.Items.TOTEM_OF_UNDYING, 3F);
			Config.save();
			Config.load();
			check(Config.dropSize(net.minecraft.world.item.Items.TOTEM_OF_UNDYING) == 3 && Config.dropSize(net.minecraft.world.item.Items.NETHERITE_SWORD) == 1, "size of a single dropped item");
		});
		server.runCommand("tp @a 0.5 -60 -1.2 0 60");
		ctx.waitTicks(10);
		shot("57b_big_totem_from_above");
		ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
		server.runCommand("tp @a 0.5 -60 -2.5 0 25");
		ctx.waitTicks(10);
		shot("57c_third_person");
		ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
		server.runCommand("tp @a 0.5 -60 -2.5 20 32");
		ctx.runOnClient(mc -> {
			Config.items().shadow = true;
			Config.items().dropSize = 1;
			Config.items().shadowSize = Config.items().shadowStrength = 1;
		});
		page(dev.texturestyles.SettingsScreen.Page.FACING, "58_facing_menu");
		page(dev.texturestyles.SettingsScreen.Page.SHADOWS, "59_shadow_menu");
		ctx.runOnClient(mc -> Config.items().shadowSize = 3);
		ctx.waitTicks(3);
		shot("59b_shadow_menu_big");
		ctx.runOnClient(mc -> {
			Config.items().shadowSize = 1;
			Config.items().facing = false;
		});
		server.runCommand("item replace entity @a weapon.mainhand with netherite_sword");
		ctx.waitTicks(5);
		screen(() -> new dev.texturestyles.SettingsScreen(dev.texturestyles.SettingsScreen.Page.ITEMS));
		ctx.waitTicks(3);
		click(440, 139);
		check(((dev.texturestyles.SettingsScreen) ctx.computeOnClient(mc -> mc.gui.screen())).page() == dev.texturestyles.SettingsScreen.Page.DROPPED, "dropped box opens");
		ctx.waitTicks(10);
		shot("60_dropped_menu");
		click(210, 130);
		check(Config.ownDropSize(net.minecraft.world.item.Items.NETHERITE_SWORD) && Config.items().dropSize == 1, "slider changes only the held item, is " + Config.dropSize(net.minecraft.world.item.Items.NETHERITE_SWORD));
		ctx.waitTicks(5);
		shot("60b_dropped_menu_big");
		ctx.runOnClient(mc -> {
			Config.dropSize(net.minecraft.world.item.Items.NETHERITE_SWORD, null);
			Config.dropSize(net.minecraft.world.item.Items.TOTEM_OF_UNDYING, null);
		});
		server.runCommand("kill @e[type=item]");

		// The server must pass the mark on, and take it back.
		page(dev.texturestyles.SettingsScreen.Page.TAG, "61_tag_menu");
		screen(() -> null);
		server.runCommand("scoreboard objectives add list dummy");
		server.runCommand("scoreboard objectives setdisplay list list");
		for (boolean on : new boolean[]{false, true}) {
			ctx.runOnClient(mc -> dev.texturestyles.EclipseTag.set(on));
			ctx.waitTicks(10);
			check(server.computeOnServer(s -> dev.texturestyles.EclipseTag.marked(s.getPlayerList().getPlayers().get(0))) == on, "server knows the mark " + on);
			check(ctx.computeOnClient(mc -> dev.texturestyles.EclipseTag.marked(mc.player)) == on, "server passes the mark on " + on);
			check(ctx.computeOnClient(mc -> mc.player.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.HAT)), "skin layers stay visible");
			ctx.getInput().holdKey(InputConstants.KEY_TAB);
			ctx.waitTicks(5);
			shot("62_list_" + on);
			ctx.getInput().releaseKey(InputConstants.KEY_TAB);
		}
		// Somebody else with the mod.
		ctx.runOnClient(mc -> {
			var other = new net.minecraft.client.player.RemotePlayer(mc.level, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Other"));
			other.setId(987654);
			check(!dev.texturestyles.EclipseTag.marked(other), "others have no mark by default");
			other.getEntityData().assignValues(mc.player.getEntityData().getNonDefaultValues());
			mc.level.addEntity(other);
		});
		ctx.waitTicks(15);
		check(ctx.computeOnClient(mc -> mc.level.players().stream().filter(p -> p != mc.player).allMatch(p -> dev.texturestyles.EclipseTag.has(p.getUUID()))), "others are recognized");
		ctx.runOnClient(mc -> mc.level.removeEntity(987654, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED));
		server.runCommand("gamemode creative @a");
		server.runCommand("summon end_crystal 0.5 -59 1.5 {ShowBottom:0b}");
		server.runCommand("setblock 0 -60 1 obsidian");
		ctx.waitTicks(5);
	}

	/** Every menu color, see-through and solid. */
	private void themes() {
		screen(dev.texturestyles.SettingsScreen::new);
		ctx.waitTicks(3);
		shot("20_settings");
		click(160, 118);
		check(((dev.texturestyles.SettingsScreen) ctx.computeOnClient(mc -> mc.gui.screen())).page() == dev.texturestyles.SettingsScreen.Page.DESIGN, "design box opens");
		ctx.waitTicks(3);
		shot("20b_design");
		// Second card in the first row is blue; window and menu are at scale 2 here.
		click(260, 120);
		check(Config.theme().equals("blue"), "clicking a color selects it, is " + Config.theme());
		for (var theme : dev.texturestyles.Theme.values()) {
			ctx.runOnClient(mc -> {
				Config.theme(theme);
				Config.transparency(theme.ordinal() * 9);
				mc.gui.setScreen(StyleScreen.forTarget(Target.of(theme.ordinal() % 3 == 0 ? "respawn_anchor" : "end_crystal")));
			});
			ctx.waitTicks(12);
			shot("21_" + theme.id());
		}
		for (String id : new String[]{"yellow", "white", "blue"}) {
			ctx.runOnClient(mc -> {
				Config.theme(dev.texturestyles.Theme.valueOf(id.toUpperCase(java.util.Locale.ROOT)));
				Config.transparency(0);
				mc.gui.setScreen(new dev.texturestyles.SettingsScreen(id.equals("white") ? null : id.equals("blue") ? dev.texturestyles.SettingsScreen.Page.HIT : dev.texturestyles.SettingsScreen.Page.DESIGN));
			});
			ctx.waitTicks(3);
			shot("22_settings_" + id);
		}
		screen(ImportScreen::new);
		ctx.waitTicks(3);
		shot("23_import_blue");
		screen(() -> new EditorScreen(Target.of("respawn_anchor"), Styles.find(Target.of("respawn_anchor"), "default")));
		ctx.waitTicks(3);
		shot("24_editor_blue");
		ctx.runOnClient(mc -> {
			Config.save();
			Config.theme(dev.texturestyles.Theme.RED);
			Config.transparency(50);
			Config.load();
			check(Config.theme().equals("blue") && Config.transparency() == 0, "settings are remembered");
		});
	}

	/** Own and ready pictures behind the menu. */
	private void backgrounds() {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("pictures");
		var own = dev.texturestyles.Backgrounds.DIR;
		try {
			Files.createDirectories(dir);
			// The worst case: white with colorful stripes, taller than wide.
			BufferedImage b = new BufferedImage(1500, 2600, BufferedImage.TYPE_INT_ARGB);
			for (int y = 0; y < 2600; y++) for (int x = 0; x < 1500; x++) b.setRGB(x, y, (x + y) / 60 % 3 == 0 ? 0xFF000000 | Color.HSBtoRGB(y / 2600F, 1, 1) : 0xFFFFFFFF);
			ImageIO.write(b, "png", dir.resolve("bright photo.png").toFile());
			Files.writeString(dir.resolve("broken.png"), "no picture");
		} catch (java.io.IOException e) {
			throw new RuntimeException(e);
		}
		ctx.runOnClient(mc -> {
			Config.theme(dev.texturestyles.Theme.PURPLE);
			Config.transparency(10);
		});
		page(dev.texturestyles.SettingsScreen.Page.BACKGROUND, "90_background_none");
		ctx.runOnClient(mc -> mc.gui.screen().onFilesDrop(List.of(dir.resolve("broken.png"))));
		ctx.waitTicks(20);
		check(Config.background().isEmpty(), "a broken file is not used");
		shot("90b_broken");
		ctx.runOnClient(mc -> mc.gui.screen().onFilesDrop(List.of(dir.resolve("bright photo.png"))));
		ctx.waitFor(mc -> Config.background().equals("own/bright photo.jpg"), 200);
		check(Files.exists(own.resolve("bright photo.jpg")), "own picture is copied");
		ctx.waitTicks(40);
		shot("91_own_picture");
		ctx.runOnClient(mc -> {
			Config.save();
			Config.background("");
			Config.load();
			check(Config.background().equals("own/bright photo.jpg"), "background is remembered");
		});
		for (int boxes : new int[]{0, 100, 50}) {
			ctx.runOnClient(mc -> {
				Config.boxTransparency(boxes);
				mc.gui.setScreen(StyleScreen.forTarget(Target.of("end_crystal")));
			});
			ctx.waitTicks(30);
			shot("92_own_menu_" + boxes);
		}
		int[] look = {0};
		for (String id : new String[]{"nebula", "sakura", "retro", "crystal", "aurora"}) {
			ctx.runOnClient(mc -> {
				Config.background(id);
				Config.backgroundBlur(id.equals("aurora") ? 60 : 0);
				mc.gui.setScreen(switch (look[0]++) {
					case 0 -> StyleScreen.forTarget(Target.of("respawn_anchor"));
					case 1 -> new dev.texturestyles.SettingsScreen();
					case 2 -> dev.texturestyles.CosmeticsScreen.forSlot(dev.texturestyles.Cosmetics.Slot.BANDANA);
					case 3 -> new SoundScreen();
					default -> new ImportScreen();
				});
			});
			ctx.waitTicks(30);
			shot("93_" + id);
		}
		for (var slot : new dev.texturestyles.Cosmetics.Slot[]{dev.texturestyles.Cosmetics.Slot.HALO, dev.texturestyles.Cosmetics.Slot.CAPE}) {
			screen(() -> dev.texturestyles.CosmeticsScreen.forSlot(slot));
			for (int i = 0; i < 4; i++) {
				ctx.waitTicks(12);
				shot("96_" + slot.name().toLowerCase(java.util.Locale.ROOT) + i);
				ctx.runOnClient(mc -> mc.gui.screen().mouseScrolled(mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0, 0, -10));
			}
		}
		page(dev.texturestyles.SettingsScreen.Page.DESIGN, "94_design");
		ctx.runOnClient(mc -> {
			Config.background("does not exist");
			mc.gui.setScreen(new dev.texturestyles.SettingsScreen(dev.texturestyles.SettingsScreen.Page.BACKGROUND));
		});
		ctx.waitTicks(20);
		shot("95_missing");
		ctx.runOnClient(mc -> {
			Config.background("");
			Config.backgroundBlur(0);
		});
	}

	private void camera(net.minecraft.client.CameraType type) {
		ctx.runOnClient(mc -> mc.options.setCameraType(type));
	}

	/** Capes, bandanas and halos: on the own player, in the menu and on somebody else. */
	private void cosmetics(TestSingleplayerContext world) {
		var server = world.getServer();
		server.runCommand("clear @a");
		server.runCommand("tp @a 80.5 -60 0.5 0 5");
		screen(() -> null);
		ctx.waitTicks(20);
		world.getConnection().waitForChunksRender();
		for (int i = 1; i <= 14; i++) {
			int design = i;
			ctx.runOnClient(mc -> Config.cosmetics(design | design << 7 | design << 14 | (long) design << 21));
			camera(i % 2 == 0 ? net.minecraft.client.CameraType.THIRD_PERSON_BACK : net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
			ctx.waitTicks(4);
			shot("70_worn_" + i);
		}
		ctx.runOnClient(mc -> {
			for (var slot : dev.texturestyles.Cosmetics.Slot.values()) check(dev.texturestyles.Cosmetics.missing(slot).isEmpty(), "pictures and names of all designs exist, missing: " + dev.texturestyles.Cosmetics.missing(slot));
		});
		// One of each new form of the halo, and some more capes.
		camera(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
		for (int i : new int[]{15, 16, 17, 18, 19, 22, 30, 45, 54, 64, 75, 78, 86, 91, 95, 100}) {
			// Square for every second one, at different heights.
			ctx.runOnClient(mc -> Config.cosmetics(i | i << 7 | i << 14 | (long) i << 21 | (long) (i % 2) << 28 | (long) (i % 21) << 29));
			ctx.waitTicks(4);
			shot("76_new_" + i);
		}
		// Wings alone, close and from the side.
		for (int i : new int[]{13, 2, 8, 97, 1, 12, 6}) {
			ctx.runOnClient(mc -> Config.cosmetics((long) i << 21));
			server.runCommand("tp @a 80.5 -60 0.5 " + (i % 2 == 0 ? 0 : 50) + " 5");
			ctx.waitTicks(6);
			shot("78_wings_" + i);
		}
		// Hurt: the skin is red, the cosmetics are not.
		ctx.runOnClient(mc -> Config.cosmetics(1 | 1 << 7 | 1 << 14 | 1 << 21));
		for (var type : new net.minecraft.client.CameraType[]{net.minecraft.client.CameraType.THIRD_PERSON_FRONT, net.minecraft.client.CameraType.THIRD_PERSON_BACK}) {
			camera(type);
			ctx.waitTicks(3);
			ctx.runOnClient(mc -> mc.player.hurtTime = 10);
			ctx.waitTicks(1);
			shot("70b_hurt_" + type.name().toLowerCase(java.util.Locale.ROOT));
		}
		ctx.runOnClient(mc -> Config.cosmetics(12 | 12 << 7 | 12 << 14));
		server.runCommand("item replace entity @a armor.head with netherite_helmet");
		server.runCommand("item replace entity @a armor.chest with elytra");
		camera(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
		ctx.waitTicks(5);
		shot("71_helmet_elytra");
		camera(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
		ctx.waitTicks(3);
		shot("71b_helmet_front");
		server.runCommand("clear @a");
		camera(net.minecraft.client.CameraType.FIRST_PERSON);

		screen(StyleScreen::new);
		ctx.waitTicks(3);
		click(262, 52);
		ctx.waitForScreen(dev.texturestyles.CosmeticsScreen.class);
		for (var slot : dev.texturestyles.Cosmetics.Slot.values()) {
			screen(() -> dev.texturestyles.CosmeticsScreen.forSlot(slot));
			ctx.waitTicks(30);
			shot("72_menu_" + slot.name().toLowerCase(java.util.Locale.ROOT));
			ctx.runOnClient(mc -> mc.gui.screen().mouseScrolled(mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0, 0, -9));
			ctx.waitTicks(3);
			shot("72b_menu_down_" + slot.name().toLowerCase(java.util.Locale.ROOT));
			ctx.runOnClient(mc -> mc.gui.screen().mouseScrolled(mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0, 0, 9));
		}
		// Bundles: one click puts on everything that matches.
		ctx.runOnClient(mc -> Config.cosmetics(1L << 28 | 3L << 29));
		screen(dev.texturestyles.CosmeticsScreen::bundles);
		ctx.waitTicks(20);
		click(190, 130);
		ctx.waitTicks(5);
		check(ctx.computeOnClient(mc -> Config.cosmetics()) == (1L | 1 << 7 | 1 << 14 | 1 << 21 | 1L << 28 | 3L << 29), "a bundle has everything and keeps the form of the halo, is " + Long.toHexString(Config.cosmetics()));
		shot("79_bundles");
		// Height and form of the halo with the comparison.
		screen(() -> dev.texturestyles.CosmeticsScreen.forSlot(dev.texturestyles.Cosmetics.Slot.HALO));
		for (int[] look : new int[][]{{0, 0}, {10, 0}, {20, 0}, {5, 1}, {20, 1}}) {
			ctx.runOnClient(mc -> Config.cosmetics(3 << 14 | (long) look[1] << 28 | (long) look[0] << 29));
			ctx.waitTicks(3);
			shot("79b_height_" + look[0] + "_" + look[1]);
		}
		ctx.runOnClient(mc -> Config.cosmetics(12 | 12 << 7 | 12 << 14));
		screen(() -> {
			var recent = Config.of(Target.of("obsidian")).recent;
			recent.clear();
			for (var s : List.copyOf(Styles.forTarget(Target.of("obsidian"))).subList(5, 8)) recent.add(s.id());
			Config.showRecent(true);
			return new StyleScreen();
		});
		choose("obsidian", List.copyOf(Styles.forTarget(Target.of("obsidian"))).get(6).id());
		ctx.waitTicks(3);
		// The tab of the obsidian.
		click(118, 74);
		ctx.waitTicks(3);
		ctx.runOnClient(mc -> mc.gui.screen().mouseScrolled(mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0, 0, -2));
		ctx.waitTicks(8);
		shot("75_recent_gap");
		screen(() -> dev.texturestyles.CosmeticsScreen.forSlot(dev.texturestyles.Cosmetics.Slot.HALO));
		ctx.waitTicks(10);
		long before = Config.cosmetics();
		click(190, 130);
		check(Config.cosmetics() != before && (Config.cosmetics() & 0x3FFF) == (before & 0x3FFF), "clicking a card changes only this slot, is " + Long.toHexString(Config.cosmetics()));
		// Search for a design by its name.
		click(490, 56);
		for (char c : "dragon".toCharArray()) ctx.runOnClient(mc -> mc.gui.screen().charTyped(new net.minecraft.client.input.CharacterEvent(c)));
		ctx.waitTicks(5);
		shot("77_search");
		click(120, 130);
		check(dev.texturestyles.Cosmetics.Slot.HALO.get(Config.cosmetics()) == 26, "search result can be chosen");
		page(dev.texturestyles.SettingsScreen.Page.COSMETICS, "73_settings");
		screen(() -> null);

		// Somebody with the mod comes near. The own data goes through the real server and is given to that player,
		// so everything is tested: noticing, sending, passing on, understanding.
		String wrong = dev.texturestyles.EclipseSignal.selfTest(new java.util.Random(1));
		check(wrong == null, "every outfit arrives as it was sent: " + wrong);
		long worn = 57 | 100 << 7 | 15 << 14 | 99L << 21 | 1L << 28 | 17L << 29;
		ctx.runOnClient(mc -> {
			Config.cosmetics(worn);
			dev.texturestyles.EclipseSignal.deafen();
			var other = new net.minecraft.client.player.RemotePlayer(mc.level, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Other"));
			other.setId(987655);
			other.setPos(80.5, -60, 3.5);
			other.setYRot(180);
			other.yBodyRot = other.yBodyRotO = other.yHeadRot = other.yHeadRotO = 180;
			other.getEntityData().assignValues(mc.player.getEntityData().getNonDefaultValues());
			mc.level.addEntity(other);
		});
		int packets = 0, ticks = 0;
		Boolean bit = null;
		for (; ticks < 500; ticks++) {
			ctx.waitTicks(1);
			boolean now = ctx.computeOnClient(mc -> {
				var data = mc.player.getEntityData().getNonDefaultValues();
				if (data != null) mc.level.getEntity(987655).getEntityData().assignValues(data);
				return dev.texturestyles.EclipseTag.marked(mc.player);
			});
			if (bit != null && bit != now) packets++;
			bit = now;
			if (ctx.computeOnClient(mc -> dev.texturestyles.EclipseSignal.received(mc.level.getEntity(987655).getUUID())) == worn) break;
		}
		System.out.println("PACK signal understood after " + ticks + " ticks, " + packets + " changes");
		check(ticks < 500 && packets == 18, "others understand the signal, ticks " + ticks + " changes " + packets);
		ctx.waitTicks(5);
		check(ctx.computeOnClient(mc -> dev.texturestyles.EclipseTag.has(mc.level.getEntity(987655).getUUID())), "moon stays during the signal");
		shot("74_other_player");
		ctx.runOnClient(mc -> {
			var other = (net.minecraft.world.entity.Avatar) mc.level.getEntity(987655);
			check(dev.texturestyles.Cosmetics.of(other) == worn, "others wear their cosmetics");
			Config.showOtherCosmetics(false);
			check(dev.texturestyles.Cosmetics.of(other) == 0, "cosmetics of others can be hidden");
			Config.showOtherCosmetics(true);
			Config.showOwnCosmetics(false);
			check(dev.texturestyles.Cosmetics.of(mc.player) == 0, "own cosmetics can be hidden");
			Config.showOwnCosmetics(true);
			Config.save();
			Config.cosmetics(0);
			Config.load();
			check(Config.cosmetics() == worn, "cosmetics are remembered");
			mc.level.removeEntity(987655, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
			Config.cosmetics(0);
		});
		check(server.computeOnServer(s -> s.getPlayerList().getPlayers().size()) == 1, "nobody was kicked");
	}

	private final List<String> heard = new CopyOnWriteArrayList<>();

	private void sounds(TestSingleplayerContext world) {
		var server = world.getServer();
		ctx.runOnClient(mc -> {
			for (Sounds.Spot spot : Sounds.Spot.values()) {
				Config.resetSound(spot);
				check(Config.sound(spot).on == (spot == Sounds.Spot.MENU), "at first only the menu makes sounds, not " + spot);
				Config.sound(spot).on = true;
			}
			check(Config.sound(Sounds.Spot.MENU).sound.equals("pop"), "the menu starts with pop");
		});
		ctx.runOnClient(mc -> mc.getSoundManager().addListener((sound, events, range) -> heard.add(sound.getIdentifier().toString())));
		for (String c : new String[]{"tp @a 40.5 -60 0.5 0 24", "setblock 40 -60 3 obsidian", "item replace entity @a weapon.mainhand with end_crystal"}) server.runCommand(c);
		ctx.waitTicks(20);
		world.getConnection().waitForChunksRender();
		expect(1, "crystal_place", null);
		server.runCommand("tp @a 40.5 -60 0.5 0 -8");
		ctx.waitTicks(5);
		expect(0, "crystal_break", "entity.generic.explode");

		ctx.runOnClient(mc -> Config.sound(Sounds.Spot.CRYSTAL_BREAK).on = false);
		server.runCommand("tp @a 40.5 -60 0.5 0 24");
		ctx.waitTicks(5);
		expect(1, "crystal_place", null);
		server.runCommand("tp @a 40.5 -60 0.5 0 -8");
		ctx.waitTicks(5);
		heard.clear();
		ctx.getInput().pressMouse(1);
		ctx.waitTicks(10);
		check(heard.contains("minecraft:entity.generic.explode"), "switched off: the game sound is back, heard " + heard);
		ctx.runOnClient(mc -> Config.sound(Sounds.Spot.CRYSTAL_BREAK).on = true);

		server.runCommand("tp @a 60.5 -60 0.5 0 35");
		server.runCommand("item replace entity @a weapon.mainhand with respawn_anchor");
		ctx.waitTicks(15);
		expect(1, "anchor_place", "block.stone.place");
		server.runCommand("item replace entity @a weapon.mainhand with glowstone");
		ctx.waitTicks(5);
		expect(1, "anchor_charge", "block.respawn_anchor.charge");
		server.runCommand("item replace entity @a weapon.mainhand with air");
		ctx.waitTicks(5);
		expect(1, "anchor_break", "entity.generic.explode");

		// Every sound goes through the real audio engine once.
		ctx.runOnClient(mc -> {
			for (String name : Synth.names()) {
				short[] pcm = Synth.samples(name);
				int peak = 0;
				for (short v : pcm) peak = Math.max(peak, Math.abs(v));
				check(peak > 20000 && pcm.length > 2000, "sound " + name + " is audible");
				Config.sound(Sounds.Spot.MENU).sound = name;
				Sounds.play(Sounds.Spot.MENU);
			}
			Config.resetSound(Sounds.Spot.MENU);
		});
		ctx.waitTicks(20);
		screen(dev.texturestyles.SettingsScreen::new);
		ctx.waitTicks(3);
		shot("11b_settings_with_sounds");
		heard.clear();
		click(200, 241);
		ctx.waitForScreen(SoundScreen.class);
		check(heard.contains("texturestyles:menu"), "menu click plops, heard " + heard);
		ctx.waitTicks(3);
		shot("11c_sounds");
		screen(() -> null);
	}

	/** Presses a mouse button and checks which sounds start. */
	private void expect(int button, String ours, String silent) {
		heard.clear();
		ctx.getInput().pressMouse(button == 0 ? 1 : 3);
		ctx.waitTicks(10);
		check(heard.stream().filter(("texturestyles:" + ours)::equals).count() == 1, ours + " plays once, heard " + heard);
		check(silent == null || !heard.contains("minecraft:" + silent), silent + " is replaced, heard " + heard);
	}

	/** A pack in an unusual layout: HD textures, one pack in a subfolder. */
	private static void makePack() {
		Path file = FabricLoader.getInstance().getGameDir().resolve("resourcepacks/Aaa Test Pack.zip");
		try {
			Files.createDirectories(file.getParent());
			try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
				zip.putNextEntry(new ZipEntry("sub/pack.mcmeta"));
				zip.write("{}".getBytes());
				String root = "sub/assets/minecraft/textures/";
				BufferedImage crystal = new BufferedImage(256, 128, BufferedImage.TYPE_INT_ARGB);
				for (int i = 0; i < 256 * 128; i++) {
					int x = i % 256, y = i / 256, u = x % 32, v = y % 32;
					boolean edge = u < 3 || v < 3 || u > 28 || v > 28;
					if (x >= 128) crystal.setRGB(x, y, Color.HSBtoRGB((u + v) / 64F, 0.7F, 1));
					else if (edge) crystal.setRGB(x, y, 0xFFFFD060);
				}
				put(zip, root + "entity/end_crystal/end_crystal.png", crystal);
				BufferedImage obsidian = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
				for (int i = 0; i < 4096; i++) obsidian.setRGB(i % 64, i / 64, Color.HSBtoRGB(0.55F, 0.8F, 0.3F + 0.7F * (float) Math.abs(Math.sin(Math.hypot(i % 64 - 32, i / 64 - 32) / 4))));
				put(zip, root + "block/obsidian.png", obsidian);
				BufferedImage sword = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
				for (int i = 0; i < 4096; i++) if (Math.abs(i % 64 + i / 64 - 63) < 5) sword.setRGB(i % 64, i / 64, 0xFFFF40A0);
				put(zip, root + "item/netherite_sword.png", sword);
			}
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

	/** Optional: folder with real resource packs, every one of them must be readable. */
	private void scanRealPacks() {
		String dir = System.getenv("TEXTURE_STYLES_TEST_PACKS");
		if (dir == null) return;
		ctx.runOnClient(mc -> {
			try (var files = Files.list(Path.of(dir))) {
				for (Path p : files.filter(f -> f.toString().endsWith(".zip")).toList()) {
					var found = Packs.scan(p);
					System.out.println("PACK " + p.getFileName() + ": " + found.stream().map(f -> f.target().id + "(" + f.style().images().size() + ")").toList());
					if (p.getFileName().toString().equals("sengx jizz.zip")) {
						for (var f : found) Styles.save(f.target(), f.name(), f.style().images(), f.style().models(), false);
					}
				}
			} catch (java.io.IOException e) {
				throw new RuntimeException(e);
			}
			Styles.reloadCustom();
		});
	}

	private static void put(ZipOutputStream zip, String name, BufferedImage img) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(img, "png", out);
		zip.putNextEntry(new ZipEntry(name));
		zip.write(out.toByteArray());
	}

	private void shot(String name) {
		ctx.takeScreenshot(name);
	}

	private void screen(java.util.function.Supplier<Screen> s) {
		ctx.runOnClient(mc -> mc.gui.setScreen(s.get()));
	}

	private void glow(String id, float strength) {
		Config.of(Target.of(id)).glow = true;
		Config.of(Target.of(id)).glowStrength = strength;
		ctx.runOnClient(mc -> TextureSwapper.apply(Target.of(id)));
	}

	private void choose(String id, String style) {
		ctx.runOnClient(mc -> {
			Config.of(Target.of(id)).style = style;
			TextureSwapper.apply(Target.of(id));
		});
	}

	/** Takes menu units. */
	private void click(int x, int y) {
		ctx.getInput().setCursorPos(x * 2, y * 2);
		ctx.waitTicks(2);
		ctx.getInput().pressMouse(1);
		ctx.waitTicks(2);
	}

	private static volatile String answer;

	/** The moving glint at several moments, enchanted things that get hit, and the file dialog, which is answered from outside. */
	private void shine(TestSingleplayerContext world) {
		var server = world.getServer();
		for (String style : new String[]{"full_white", "default"}) {
			choose("glint", style);
			ctx.runOnClient(mc -> {
				Config.glintArmor("netherite");
				mc.gui.setScreen(StyleScreen.forTarget(Target.of("glint")));
			});
			for (int i = 0; i < 8; i++) {
				ctx.waitTicks(20);
				shot("g_" + style + i);
			}
		}
		screen(() -> null);
		String ench = "components:{\"minecraft:enchantments\":{\"minecraft:protection\":4}}";
		server.runCommand("tp @a 0.5 -60 -3.2 0 10");
		server.runCommand("summon zombie 0.5 -60 -0.5 {NoAI:1b,Silent:1b,Rotation:[180f,0f],equipment:{head:{id:\"diamond_helmet\"," + ench + "},chest:{id:\"iron_chestplate\"," + ench + "},legs:{id:\"netherite_leggings\"," + ench + "},feet:{id:\"golden_boots\"," + ench + "}}}");
		server.runCommand("item replace entity @a weapon.offhand with shield[enchantments={\"minecraft:unbreaking\":3}]");
		ctx.runOnClient(mc -> Config.damageTint(true));
		ctx.waitTicks(20);
		shot("h_not_hit");
		for (int i = 0; i < 2; i++) {
			server.runCommand("damage @e[type=zombie,limit=1] 1");
			ctx.waitTicks(3);
			shot("h_hit" + i);
			ctx.waitTicks(25);
		}
		String file = System.getenv("TEXTURE_STYLES_TEST_DIALOG");
		if (file == null) return;
		for (String expected : new String[]{file, null}) {
			answer = "open";
			screen(ImportScreen::new);
			ctx.runOnClient(mc -> {
				try {
					var m = Class.forName("dev.texturestyles.UiScreen").getDeclaredMethod("chooseFile", java.nio.file.Path.class, String.class, java.util.function.Consumer.class, String[].class);
					m.setAccessible(true);
					java.util.function.Consumer<java.nio.file.Path> got = p -> answer = p.toString();
					m.invoke(mc.gui.screen(), dev.texturestyles.Packs.folder(), "Pack (.zip, .png, .ttf)", got, new String[]{"*.zip", "*.png", "*.ttf"});
				} catch (ReflectiveOperationException e) {
					throw new RuntimeException(e);
				}
			});
			ctx.waitFor(mc -> {
				try {
					var c = Class.forName("dev.texturestyles.UiScreen").getDeclaredField("choosing");
					c.setAccessible(true);
					return !c.getBoolean(null);
				} catch (ReflectiveOperationException e) {
					throw new RuntimeException(e);
				}
			}, 1200);
			System.out.println("PACK dialog answered " + answer);
			check(expected == null ? answer.equals("open") : answer.equalsIgnoreCase(expected), "the file dialog gives the file");
		}
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError("Failed: " + what);
	}
}