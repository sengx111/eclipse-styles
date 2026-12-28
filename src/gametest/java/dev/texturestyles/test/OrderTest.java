package dev.texturestyles.test;

import dev.texturestyles.Config;
import dev.texturestyles.Style;
import dev.texturestyles.StyleScreen;
import dev.texturestyles.Styles;
import dev.texturestyles.Target;
import dev.texturestyles.TextureSwapper;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.resources.Identifier;

/** Unfolded crystals, and styles together with a resource pack that changes the same things. */
final class OrderTest {
	private static final String BOX = "{\"textures\":{\"all\":\"block/tnt_side\"},\"elements\":[{\"from\":[4,4,4],\"to\":[12,12,12],\"faces\":{\"north\":{\"uv\":[0,0,16,16],\"texture\":\"#all\"},\"up\":{\"uv\":[0,0,16,16],\"texture\":\"#all\"},\"south\":{\"uv\":[0,0,16,16],\"texture\":\"#all\"},\"east\":{\"uv\":[0,0,16,16],\"texture\":\"#all\"},\"west\":{\"uv\":[0,0,16,16],\"texture\":\"#all\"}}}]}";
	private final ClientGameTestContext ctx;

	OrderTest(ClientGameTestContext ctx) {
		this.ctx = ctx;
	}

	private static BufferedImage plain(int w, int h, Color c) {
		BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		for (int i = 0; i < w * h; i++) img.setRGB(i % w, i / w, c.getRGB());
		return img;
	}

	/** White frames above, a solid core below: every side has its own color. */
	private static BufferedImage sheet() {
		BufferedImage img = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
		int[][] cells = {{1, 0}, {2, 0}, {0, 1}, {1, 1}, {2, 1}, {3, 1}};
		Color[] colors = {Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW, Color.MAGENTA, Color.ORANGE};
		for (int k = 0; k < 6; k++) for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
			if (x < 2 || y < 2 || x > 29 || y > 29) img.setRGB(cells[k][0] * 32 + x, cells[k][1] * 32 + y, -1);
			img.setRGB(cells[k][0] * 32 + x, cells[k][1] * 32 + 64 + y, colors[k].getRGB());
		}
		return img;
	}

	private static void put(Path root, String path, Object content) throws IOException {
		Path file = root.resolve(path);
		Files.createDirectories(file.getParent());
		if (content instanceof BufferedImage img) ImageIO.write(img, "png", file.toFile());
		else Files.writeString(file, (String) content, StandardCharsets.UTF_8);
	}

	private static Style.Img img(BufferedImage b) {
		return new Style.Img(b.getWidth(), b.getHeight(), b.getRGB(0, 0, b.getWidth(), b.getHeight(), null, 0, b.getWidth()));
	}

	private int[] place(int i) {
		return ctx.computeOnClient(mc -> {
			try {
				var m = StyleScreen.class.getDeclaredMethod("tab", int.class);
				m.setAccessible(true);
				return (int[]) m.invoke(mc.gui.screen(), i);
			} catch (ReflectiveOperationException e) {
				throw new RuntimeException(e);
			}
		});
	}

	/** Tabs at the top and at the side: every one can be clicked, and the order is the same. */
	private void tabs() {
		for (boolean side : new boolean[]{false, true}) {
			ctx.runOnClient(mc -> {
				Config.sideTabs(side);
				mc.gui.setScreen(StyleScreen.forTarget(Target.of("obsidian")));
			});
			ctx.waitTicks(10);
			int before = -1;
			for (int i = 0; i < Target.ALL.size(); i++) {
				int k = i;
				if (side && i % 8 == 0) {
					// Bring the next rows into view.
					ctx.runOnClient(mc -> {
						try {
							var f = StyleScreen.class.getDeclaredField("tabScroll");
							f.setAccessible(true);
							f.set(null, k * 19.0);
						} catch (ReflectiveOperationException e) {
							throw new RuntimeException(e);
						}
					});
					before = Integer.MIN_VALUE;
					ctx.waitTick();
				}
				int[] at = ctx.computeOnClient(mc -> {
					try {
						var m = StyleScreen.class.getDeclaredMethod("tab", int.class);
						m.setAccessible(true);
						return (int[]) m.invoke(mc.gui.screen(), k);
					} catch (ReflectiveOperationException e) {
						throw new RuntimeException(e);
					}
				});
				check(at[1] * 10000 + at[0] > before, "tabs line by line");
				before = at[1] * 10000 + at[0];
				ctx.getInput().setCursorPos((at[0] + 7) * 2, (at[1] + 7) * 2);
				ctx.waitTick();
				ctx.getInput().pressMouse(1);
				ctx.waitTick();
				check(ctx.computeOnClient(mc -> {
					try {
						var f = StyleScreen.class.getDeclaredField("target");
						f.setAccessible(true);
						return f.get(null) == Target.ALL.get(k);
					} catch (ReflectiveOperationException e) {
						throw new RuntimeException(e);
					}
				}), "tab " + k + " opens, side " + side);
			}
			if (side) {
				// The wheel moves the list and does not change the tab.
				ctx.runOnClient(mc -> mc.gui.setScreen(StyleScreen.forTarget(Target.of("end_crystal"))));
				ctx.waitTicks(5);
				int[] a = place(1), b;
				ctx.getInput().setCursorPos((a[0] + 30) * 2, (a[1] + 7) * 2);
				ctx.waitTicks(20);
				shot("c_side_hover");
				ctx.getInput().scroll(-3);
				ctx.waitTicks(20);
				b = place(1);
				check(b[1] < a[1] - 60, "the list scrolls");
				shot("c_side_scrolled");
				// A small window
				ctx.getInput().resizeWindow(640, 480);
				ctx.waitTicks(10);
				ctx.runOnClient(mc -> mc.gui.setScreen(StyleScreen.forTarget(Target.of("glint"))));
				ctx.waitTicks(20);
				shot("c_side_small");
				ctx.getInput().resizeWindow(854, 480);
				ctx.waitTicks(10);
			}
			for (String id : List.of("end_crystal", "netherite_armor", "sky")) {
				ctx.runOnClient(mc -> mc.gui.setScreen(StyleScreen.forTarget(Target.of(id))));
				ctx.waitTicks(25);
				shot("c_" + (side ? "side_" : "top_") + id);
			}
		}
		ctx.runOnClient(mc -> mc.gui.setScreen(new dev.texturestyles.SettingsScreen(dev.texturestyles.SettingsScreen.Page.DESIGN)));
		ctx.waitTicks(5);
		ctx.runOnClient(mc -> mc.gui.screen().mouseScrolled(mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0, 0, -20));
		ctx.waitTicks(20);
		shot("c_setting");
		ctx.runOnClient(mc -> {
			Config.sideTabs(false);
			mc.gui.setScreen(null);
		});
		ctx.waitTicks(5);
	}

	void run(TestSingleplayerContext world) {
		tabs();
		var server = world.getServer();
		for (String c : new String[]{"clear @a", "gamemode creative @a", "fill -3 -60 -2 5 -56 4 air", "item replace entity @a hotbar.0 with end_crystal", "item replace entity @a hotbar.1 with obsidian",
			"item replace entity @a hotbar.2 with totem_of_undying", "item replace entity @a hotbar.3 with ender_pearl", "setblock 1 -60 1 obsidian", "setblock -1 -60 1 obsidian"}) server.runCommand(c);
		Path packs = ctx.computeOnClient(mc -> mc.getResourcePackDirectory());
		String a = "assets/minecraft/";
		try {
			Path flat = packs.resolve("flat"), loud = packs.resolve("loud");
			for (Path p : List.of(flat, loud)) put(p, "pack.mcmeta", "{\"pack\":{\"description\":\"test\",\"pack_format\":75,\"min_format\":75,\"max_format\":75}}");
			put(flat, a + "textures/item/end_crystal.png", sheet());
			for (String m : List.of("item/end_crystal", "block/obsidian", "item/ender_pearl")) put(loud, a + "models/" + m + ".json", BOX);
			put(loud, a + "blockstates/obsidian.json", "{\"variants\":{\"\":{\"model\":\"minecraft:block/tnt\"}}}");
			// Only another position in the hand: that stays.
			put(loud, a + "models/item/totem_of_undying.json", "{\"parent\":\"item/generated\",\"textures\":{\"layer0\":\"item/totem_of_undying\"},\"display\":{\"firstperson_righthand\":{\"translation\":[0,5,0]}}}");
			put(loud, a + "textures/item/totem_of_undying.png", plain(16, 16, Color.GREEN));
			put(loud, a + "textures/entity/end_crystal/end_crystal.png", plain(64, 32, Color.GREEN));
			put(loud, a + "textures/gui/sprites/hud/heart/full.png", plain(9, 9, Color.GREEN));
			put(loud, a + "optifine/sky/world0/sky1.png", plain(768, 512, Color.GREEN));
			put(loud, a + "optifine/sky/world0/sky1.properties", "source=./sky1.png\nblend=replace\nrotate=false\n");
		} catch (IOException e) {
			throw new RuntimeException(e);
		}

		// A resource pack with an unfolded crystal but without the model for it.
		packs("file/flat");
		shot("b0_pack_unfolded");
		check(model("item/end_crystal", "elements"), "unfolded crystal of a resource pack gets the box model");
		packs();
		check(ours("models/item/end_crystal.json") == 0, "the normal crystal stays normal");

		// The same picture as an own style.
		Style.Img blue = img(plain(16, 16, Color.BLUE));
		ctx.runOnClient(mc -> {
			try {
				Styles.save(Target.of("end_crystal"), "Sheet", Map.of("item_end_crystal.png", img(sheet())), true);
				Styles.save(Target.of("obsidian"), "Blue", Map.of("obsidian.png", blue), true);
				Styles.save(Target.of("end_crystal"), "Blue", Map.of("crystal.png", img(plain(64, 32, Color.BLUE)), "item_end_crystal.png", blue), true);
				Styles.save(Target.of("totem_of_undying"), "Blue", Map.of("item_totem_of_undying.png", blue), true);
				Styles.save(Target.of("hearts"), "Blue", Map.of("heart_full.png", img(plain(9, 9, Color.BLUE))), true);
				Styles.save(Target.of("sky"), "Blue", Map.of("sky.png", img(plain(768, 512, Color.BLUE))), true);
			} catch (IOException e) {
				throw new RuntimeException(e);
			}
			Styles.reloadCustom();
		});
		// Clicking in the menu: never a loading screen, and the last click wins.
		ctx.runOnClient(mc -> mc.gui.setScreen(StyleScreen.forTarget(Target.of("end_crystal"))));
		ctx.waitTicks(10);
		pick("own/Sheet");
		for (int i = 0; i < 8; i++) {
			ctx.waitTick();
			check(ctx.computeOnClient(mc -> mc.gui.overlay() == null), "no loading screen in the menu");
			shot("q" + i);
		}
		for (int i = 0; i < 24; i++) {
			pick(List.of("own/Blue", "own/Sheet", "default").get(i % 3));
			ctx.waitTicks(i % 5);
			check(ctx.computeOnClient(mc -> mc.gui.overlay() == null), "no loading screen while clicking fast");
		}
		pick("own/Sheet");
		ready();
		check(model("item/end_crystal", "elements"), "the last click wins");
		check(ctx.computeOnClient(mc -> {
			var s = mc.getAtlasManager().getAtlasOrThrow(net.minecraft.data.AtlasIds.ITEMS).getSprite(Identifier.withDefaultNamespace("item/end_crystal")).contents();
			var px = ((dev.texturestyles.StyledSprite) s).texturestyles$mips()[0].getPixels();
			return px[px.length - 1] == Color.ORANGE.getRGB() && px[0] >>> 24 == 0;
		}), "picture of the last click");
		pick("default");
		ready();
		check(ours("models/item/end_crystal.json") == 0, "normal model again");
		choose("end_crystal", "own/Sheet");
		check(model("item/end_crystal", "elements"), "unfolded crystal of a style gets the box model");
		shot("b1_style_unfolded");
		ctx.runOnClient(mc -> mc.gui.setScreen(StyleScreen.forTarget(Target.of("end_crystal"))));
		ctx.waitTicks(25);
		shot("b2_menu");
		choose("end_crystal", "default");
		check(ours("models/item/end_crystal.json") == 0, "box model is gone again");

		// A resource pack that changes everything, first alone and then below the styles.
		packs("file/loud");
		// Loading again and again inside a world must not crash together with Skyboxify.
		for (int i = 0; i < 12; i++) {
			ctx.runOnClient(mc -> mc.reloadResourcePacks());
			ctx.waitTicks(5);
			ctx.waitFor(mc -> mc.gui.overlay() == null && !dev.texturestyles.QuietReload.busy(), 1200);
		}
		ctx.runOnClient(mc -> mc.player.setXRot(-20));
		ctx.waitTicks(20);
		shot("b3_pack_alone");
		check(ours("blockstates/obsidian.json") == 0, "without a style the pack stays as it is");
		for (String id : List.of("obsidian", "end_crystal", "totem_of_undying", "hearts", "sky")) choose(id, "own/Blue");
		check(model("item/end_crystal", "layer0") && !model("item/end_crystal", "elements"), "crystal model of the pack is replaced");
		check(!text("blockstates/obsidian.json").contains("tnt") && !model("block/obsidian", "tnt"), "obsidian of the pack is replaced");
		check(ours("models/item/totem_of_undying.json") == 0, "a pure position in the hand is kept");
		check(model("item/ender_pearl", "elements"), "things without a style keep the look of the pack");
		ctx.waitTicks(40);
		Path picture = ctx.takeScreenshot("b4_styles_above");
		try {
			BufferedImage img = ImageIO.read(picture.toFile());
			int c = img.getRGB(img.getWidth() / 2, img.getHeight() / 8);
			System.out.println("PACK order sky color " + Integer.toHexString(c));
			check((c & 255) > (c >> 8 & 255) + 60, "the sky of the style is above the sky of the pack");
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
		ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(2));
		ctx.waitTicks(20);
		shot("b5_totem");
		for (String id : List.of("obsidian", "end_crystal", "totem_of_undying", "hearts", "sky")) choose(id, "default");
		check(model("block/obsidian", "tnt"), "back to the look of the pack");
		ctx.waitTicks(20);
		shot("b6_pack_again");
		packs();
	}

	private void packs(String... ids) {
		ctx.runOnClient(mc -> {
			mc.getResourcePackRepository().reload();
			List<String> all = new java.util.ArrayList<>(mc.getResourcePackRepository().getSelectedIds());
			all.removeIf(s -> s.startsWith("file/"));
			all.addAll(List.of(ids));
			mc.getResourcePackRepository().setSelected(all);
			check(mc.getResourcePackRepository().getSelectedIds().containsAll(List.of(ids)), "packs are active");
			mc.reloadResourcePacks();
		});
		ready();
	}

	/** Like a click on a card. */
	private void pick(String style) {
		ctx.runOnClient(mc -> {
			try {
				var m = StyleScreen.class.getDeclaredMethod("choose", Style.class);
				m.setAccessible(true);
				m.invoke(mc.gui.screen(), Styles.find(Target.of("end_crystal"), style));
			} catch (ReflectiveOperationException e) {
				throw new RuntimeException(e);
			}
		});
	}

	private void choose(String id, String style) {
		ctx.runOnClient(mc -> {
			Target t = Target.of(id);
			check(style.equals("default") || !Styles.find(t, style).isDefault(), "style " + style);
			Config.of(t).style = style;
			TextureSwapper.apply(t);
		});
		ctx.runOnClient(mc -> mc.gui.setScreen(new StyleScreen()));
		ctx.waitTicks(3);
		ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
		ready();
	}

	private void ready() {
		ctx.waitTicks(5);
		ctx.waitFor(mc -> mc.gui.overlay() == null && !dev.texturestyles.QuietReload.busy(), 1200);
		ctx.waitTicks(15);
	}

	private String text(String path) {
		return ctx.computeOnClient(mc -> {
			try (var in = mc.getResourceManager().open(Identifier.withDefaultNamespace(path))) {
				return new String(in.readAllBytes(), StandardCharsets.UTF_8);
			} catch (IOException e) {
				throw new RuntimeException(e);
			}
		});
	}

	private boolean model(String name, String part) {
		return text("models/" + name + ".json").contains(part);
	}

	private int ours(String path) {
		return ctx.computeOnClient(mc -> (int) mc.getResourceManager().getResourceStack(Identifier.withDefaultNamespace(path)).stream().filter(r -> r.sourcePackId().equals("texturestyles_models")).count());
	}

	private void shot(String name) {
		ctx.takeScreenshot(name);
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError("Failed: " + what);
	}
}
