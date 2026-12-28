package dev.texturestyles.test;

import dev.texturestyles.Config;
import dev.texturestyles.JarPacks;
import dev.texturestyles.Style;
import dev.texturestyles.StyleScreen;
import dev.texturestyles.Styles;
import dev.texturestyles.Target;
import dev.texturestyles.TextureSwapper;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;

/** Packs inside the mod file, with a copy of such a file. */
final class JarTest {
	private static final String A = "assets/minecraft/";
	private final ClientGameTestContext ctx;

	JarTest(ClientGameTestContext ctx) {
		this.ctx = ctx;
	}

	private static byte[] png(int w, int h, Color a, Color b) throws IOException {
		BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		for (int i = 0; i < w * h; i++) img.setRGB(i % w, i / w, ((i % w / 4 + i / w / 4) % 2 == 0 ? a : b).getRGB());
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(img, "png", out);
		return out.toByteArray();
	}

	private static byte[] zip(Map<String, byte[]> files) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(out)) {
			for (var e : files.entrySet()) {
				zip.putNextEntry(new ZipEntry(e.getKey()));
				zip.write(e.getValue());
			}
		}
		return out.toByteArray();
	}

	private static String box(String texture, int from, int to) {
		StringBuilder faces = new StringBuilder();
		for (String f : List.of("north", "south", "east", "west", "up", "down")) faces.append(faces.isEmpty() ? "" : ",").append("\"").append(f).append("\":{\"uv\":[0,0,16,16],\"texture\":\"#all\"}");
		return "{\"textures\":{\"all\":\"" + texture + "\",\"particle\":\"" + texture + "\"},\"elements\":[{\"from\":[" + from + ",0," + from + "],\"to\":[" + to + "," + to + "," + to + "],\"faces\":{" + faces + "}}]}";
	}

	private static Path makeJar() throws IOException {
		byte[] red = png(32, 32, Color.RED, Color.ORANGE), blue = png(32, 32, Color.BLUE, Color.CYAN), green = png(16, 16, Color.GREEN, Color.YELLOW);
		// Item with a model of its own, which uses another model and a picture with an unusual name.
		byte[] totem = zip(Map.of("pack.mcmeta", "{}".getBytes(),
			A + "models/item/totem_of_undying.json", "{\"parent\":\"item/totem_util\"}".getBytes(),
			A + "models/item/totem_util.json", box("item/strange_name", 4, 12).getBytes(),
			A + "textures/item/strange_name.png", red,
			A + "models/item/apple.json", box("item/strange_name", 0, 16).getBytes()));
		byte[] anchor = zip(Map.of("Sub/pack.mcmeta", "{}".getBytes(),
			"Sub/" + A + "models/block/respawn_anchor_4.json", box("block/anchor_extra", 2, 14).getBytes(),
			"Sub/" + A + "textures/block/anchor_extra.png", blue,
			"Sub/" + A + "textures/block/respawn_anchor_side0.png", green));
		byte[] broken = zip(Map.of(A + "items/ender_pearl.json", "{\"model\":{\"type\":\"minecraft:nonsense\"}}".getBytes(),
			A + "models/item/ender_pearl.json", "{ this is no json ]".getBytes(), A + "textures/item/ender_pearl.png", red));
		Path jar = FabricLoader.getInstance().getGameDir().resolve("eclipse test.jar");
		byte[] all = zip(new java.util.LinkedHashMap<>(Map.ofEntries(
			Map.entry("resourcepacks/_INFO.txt", "x".getBytes()),
			Map.entry("resourcepacks/totem_of_undying/_INFO.txt", "x".getBytes()),
			Map.entry("resourcepacks/totem_of_undying/\u00A7dModel P\u00E4ck.zip", totem),
			Map.entry("resourcepacks/respawn_anchor/Anchor.zip", anchor),
			Map.entry("resourcepacks/ender_pearl/Broken.zip", broken),
			Map.entry("resourcepacks/ender_pearl/no zip.zip", "nothing".getBytes()),
			Map.entry("resourcepacks/obsidian/blue.png", blue),
			Map.entry("resourcepacks/end_crystal/Loose/end_crystal.png", png(128, 64, Color.MAGENTA, Color.WHITE)),
			Map.entry("resourcepacks/end_crystal/Loose/item/end_crystal.png", red),
			Map.entry("resourcepacks/golden_apple/Folder/assets/minecraft/textures/item/golden_apple.png", blue),
			Map.entry("resourcepacks/sky/Sky/stars.png", png(768, 512, Color.BLACK, Color.PINK)),
			Map.entry("resourcepacks/hearts/Hearts/full.png", green))));
		Files.write(jar, all);
		return jar;
	}

	void run(TestSingleplayerContext world) {
		var server = world.getServer();
		server.runCommand("setblock 2 -60 0 respawn_anchor[charges=4]");
		server.runCommand("item replace entity @a hotbar.0 with totem_of_undying");
		server.runCommand("item replace entity @a hotbar.1 with apple");
		server.runCommand("item replace entity @a hotbar.2 with ender_pearl");
		server.runCommand("item replace entity @a hotbar.3 with golden_apple");
		server.runCommand("item replace entity @a hotbar.4 with respawn_anchor");
		server.runCommand("item replace entity @a hotbar.5 with obsidian");
		server.runCommand("item replace entity @a hotbar.6 with end_crystal");
		ctx.waitTicks(10);
		ctx.takeScreenshot("80_before");
		FileSystem[] fs = new FileSystem[1];
		ctx.runOnClient(mc -> {
			check(JarPacks.styles(Target.of("end_crystal")).isEmpty(), "the mod itself has no packs");
			try {
				fs[0] = FileSystems.newFileSystem(makeJar());
			} catch (IOException e) {
				throw new RuntimeException(e);
			}
			JarPacks.load(fs[0].getPath("/resourcepacks"));
			Styles.reloadCustom();
			for (String id : List.of("totem_of_undying", "respawn_anchor", "ender_pearl", "obsidian", "end_crystal", "golden_apple", "sky", "hearts")) {
				Target t = Target.of(id);
				var list = JarPacks.styles(t);
				check(list.size() == 1, "one style for " + id + " but " + list.size());
				for (Style s : list) {
					System.out.println("PACK jar " + id + ": " + s.id() + " " + s.images().keySet());
					check(Styles.find(t, s.id()) == s, "found " + s.id());
					check(!s.images().isEmpty(), "images of " + id);
					for (var e : s.images().entrySet()) check(e.getValue().w() > 1, "readable " + id + "/" + e.getKey());
				}
			}
			check(JarPacks.styles(Target.of("end_crystal")).get(0).images().size() == 2, "crystal and its item");
			check(JarPacks.styles(Target.of("totem_of_undying")).get(0).id().equals("jar/Model P\u00E4ck"), "name with umlaut");
			mc.gui.setScreen(StyleScreen.forTarget(Target.of("totem_of_undying")));
		});
		ctx.waitTicks(20);
		ctx.takeScreenshot("81_menu");
		for (String id : List.of("totem_of_undying", "respawn_anchor", "ender_pearl", "obsidian", "end_crystal", "golden_apple", "hearts", "sky")) ctx.runOnClient(mc -> {
			Target t = Target.of(id);
			Config.of(t).style = JarPacks.styles(t).get(0).id();
			TextureSwapper.apply(t);
		});
		close();
		ctx.takeScreenshot("82_chosen");
		ctx.runOnClient(mc -> {
			check(has("models/item/totem_of_undying.json") == 1, "totem model is loaded");
			check(has("models/block/respawn_anchor_4.json") == 1, "anchor model is loaded");
			check(has("models/item/apple.json") == 0, "other items keep their model");
			check(has("models/item/ender_pearl.json") == 0 && has("items/ender_pearl.json") == 0, "broken models are skipped");
			mc.player.getInventory().setSelectedSlot(2);
		});
		ctx.waitTicks(20);
		ctx.takeScreenshot("83_pearl");
		for (Target t : Target.ALL) ctx.runOnClient(mc -> {
			Config.of(t).style = "default";
			TextureSwapper.apply(t);
		});
		close();
		ctx.runOnClient(mc -> {
			check(has("models/item/totem_of_undying.json") == 0, "totem model is gone");
			mc.player.getInventory().setSelectedSlot(0);
		});
		ctx.waitTicks(20);
		ctx.takeScreenshot("84_default");
		real();
		edited();
		sorted(world);
	}

	/** All sorted packs: each one gives a style, and many of them are used in the game. */
	private void sorted(TestSingleplayerContext world) {
		String file = System.getenv("TEXTURE_STYLES_TEST_SORTED");
		if (file == null) return;
		Path dir;
		try {
			dir = file.endsWith(".jar") ? FileSystems.newFileSystem(Path.of(file)).getPath("/resourcepacks") : Path.of(file);
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
		var found = new java.util.concurrent.CompletableFuture<?>[1];
		ctx.runOnClient(mc -> {
			long start = System.nanoTime();
			JarPacks.load(dir);
			Styles.reloadCustom();
			System.out.println("PACK sorted read in " + (System.nanoTime() - start) / 1000000 + " ms");
			int files = 0, styles = 0, broken = 0;
			for (Target t : Target.ALL) {
				Path f = dir.resolve(t.id);
				if (!Files.isDirectory(f)) continue;
				try (var s = Files.list(f)) {
					int n = (int) s.filter(p -> !p.getFileName().toString().startsWith("_")).count(), m = JarPacks.styles(t).size();
					files += n;
					styles += m;
					if (n != m) System.out.println("PACK sorted differs " + t.id + " " + n + " " + m);
				} catch (IOException e) {
					throw new RuntimeException(e);
				}
				for (Style s : JarPacks.styles(t)) for (var e : s.images().entrySet()) if (e.getValue() == dev.texturestyles.Collection.MISSING) {
					broken++;
					System.out.println("PACK sorted unreadable " + t.id + " " + s.id() + " " + e.getKey());
				}
			}
			System.out.println("PACK sorted " + files + " packs, " + styles + " styles, " + broken + " unreadable");
			check(files == styles, "every sorted pack is a style");
			String folder = System.getenv("TEXTURE_STYLES_TEST_FOLDER");
			if (folder != null) {
				Map<String, Integer> jar = looks();
				JarPacks.load(Path.of(folder));
				Styles.reloadCustom();
				check(jar.equals(looks()), "the jar has the same pictures as the folder");
				System.out.println("PACK sorted pictures compared " + jar.size());
				JarPacks.load(dir);
				Styles.reloadCustom();
			}
			String own = System.getenv("TEXTURE_STYLES_TEST_COLLECTION");
			if (own != null) {
				try {
					Files.copy(Path.of(own), Styles.DIR.resolve("collection.zip"));
				} catch (IOException e) {
					throw new RuntimeException(e);
				}
				dev.texturestyles.Collection.open();
			}
			found[0] = dev.texturestyles.Twins.find();
		});
		ctx.waitFor(mc -> found[0].isDone(), 2400);
		ctx.runOnClient(mc -> System.out.println("PACK sorted twins " + Target.ALL.stream().mapToLong(t -> dev.texturestyles.Collection.styles(t).stream().filter(s -> dev.texturestyles.Twins.hidden(t, s)).count()).sum()));
		for (String id : List.of("end_crystal", "respawn_anchor", "netherite_sword", "totem_of_undying", "sky", "shield")) {
			ctx.runOnClient(mc -> mc.gui.setScreen(StyleScreen.forTarget(Target.of(id))));
			ctx.waitTicks(20);
			ctx.takeScreenshot("90_" + id);
		}
		// Unfolded crystals must be boxes in the hand, normal ones must stay flat.
		world.getServer().runCommand("item replace entity @a hotbar.0 with end_crystal");
		ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
		for (String no : List.of("01", "93", "107", "109", "110", "91", "100", "104")) {
			ctx.runOnClient(mc -> {
				Target t = Target.of("end_crystal");
				Config.of(t).style = "jar/Pack " + no;
				check(!Styles.find(t, Config.of(t).style).isDefault(), "crystal " + no);
				TextureSwapper.apply(t);
			});
			close();
			boolean box = ctx.computeOnClient(mc -> {
				try (var in = mc.getResourceManager().open(net.minecraft.resources.Identifier.withDefaultNamespace("models/item/end_crystal.json"))) {
					return new String(in.readAllBytes()).contains("elements");
				} catch (IOException e) {
					throw new RuntimeException(e);
				}
			});
			check(box == !List.of("91", "100", "104").contains(no), "crystal " + no + " box " + box);
			ctx.takeScreenshot("93_crystal_" + no);
		}
		colors(world);
		// Packs whose models name missing pictures or pictures of the other atlas.
		ctx.runOnClient(mc -> {
			for (var e : Map.of("mace", "52", "cobweb", "54", "grass_block", "02", "golden_apple", "14", "diamond_sword", "81", "totem_of_undying", "39").entrySet()) {
				Target t = Target.of(e.getKey());
				Config.of(t).style = "jar/Pack " + e.getValue();
				check(!Styles.find(t, Config.of(t).style).isDefault(), "pack for " + t.id);
				TextureSwapper.apply(t);
			}
		});
		var server = world.getServer();
		server.runCommand("item replace entity @a hotbar.0 with mace");
		server.runCommand("item replace entity @a hotbar.1 with cobweb");
		server.runCommand("item replace entity @a hotbar.7 with diamond_sword");
		server.runCommand("item replace entity @a hotbar.8 with totem_of_undying");
		server.runCommand("setblock 1 -60 1 cobweb");
		close();
		ctx.takeScreenshot("92_models");
		// Different packs together, so that many models are loaded.
		for (int round = 0; round < 6; round++) {
			int r = round;
			ctx.runOnClient(mc -> {
				for (Target t : Target.ALL) {
					var list = JarPacks.styles(t);
					if (list.isEmpty()) continue;
					Config.of(t).style = list.get((r * 11 + 1) % list.size()).id();
					TextureSwapper.apply(t);
				}
			});
			close();
			ctx.takeScreenshot("91_round_" + r);
		}
	}

	/** Colors of the grass in the world, snow and ores. */
	private void colors(TestSingleplayerContext world) {
		var server = world.getServer();
		server.runCommand("fill -4 -60 4 4 -58 4 stone");
		server.runCommand("setblock -3 -59 4 coal_ore");
		server.runCommand("setblock -1 -59 4 deepslate_diamond_ore");
		server.runCommand("setblock 0 -59 4 deepslate_bricks");
		server.runCommand("setblock 1 -59 4 deepslate");
		server.runCommand("setblock 3 -60 3 grass_block[snowy=true]");
		server.runCommand("setblock 3 -59 3 snow");
		server.runCommand("setblock -3 -60 3 short_grass");
		server.runCommand("setblock -2 -60 3 grass_block");
		server.runCommand("item replace entity @a hotbar.0 with grass_block");
		server.runCommand("tp @a 0.5 -60 -1.5 0 10");
		ctx.waitTicks(40);
		int normal = ctx.computeOnClient(mc -> net.minecraft.world.level.GrassColor.get(0.8, 0.4));
		ctx.takeScreenshot("94_colors_normal");
		for (String no : List.of("174", "175", "172")) {
			ctx.runOnClient(mc -> {
				// Same colors in all four targets, the packs are numbered in the same order.
				for (var e : Map.of("grass_block", no, "stone", no.equals("174") ? "201" : no.equals("175") ? "202" : "199",
					"deepslate", no.equals("174") ? "150" : no.equals("175") ? "151" : "148", "snow", no.equals("174") ? "193" : no.equals("175") ? "194" : "191").entrySet()) {
					Target t = Target.of(e.getKey());
					Config.of(t).style = "jar/Pack " + e.getValue();
					check(!Styles.find(t, Config.of(t).style).isDefault(), "colors for " + t.id);
					TextureSwapper.apply(t);
				}
				check(net.minecraft.world.level.GrassColor.get(0.8, 0.4) != normal, "grass has the color of pack " + no);
			});
			close();
			ctx.waitTicks(40);
			ctx.takeScreenshot("94_colors_" + no);
		}
		for (String id : List.of("grass_block", "snow", "stone", "deepslate")) {
			ctx.runOnClient(mc -> mc.gui.setScreen(StyleScreen.forTarget(Target.of(id))));
			ctx.waitTicks(30);
			ctx.takeScreenshot("95_" + id);
		}
		close();
		ctx.runOnClient(mc -> {
			for (String id : List.of("grass_block", "stone", "deepslate", "snow")) {
				Config.of(Target.of(id)).style = "default";
				TextureSwapper.apply(Target.of(id));
			}
			check(net.minecraft.world.level.GrassColor.get(0.8, 0.4) == normal, "grass is normal again");
		});
		ctx.waitTicks(40);
		ctx.takeScreenshot("96_colors_back");
	}

	/** The finished mod file after someone put packs into it with the Windows Explorer. */
	private void edited() {
		String jar = System.getenv("TEXTURE_STYLES_TEST_JAR");
		if (jar == null) return;
		ctx.runOnClient(mc -> {
			try {
				JarPacks.load(FileSystems.newFileSystem(Path.of(jar)).getPath("/resourcepacks"));
			} catch (IOException e) {
				throw new RuntimeException(e);
			}
			Styles.reloadCustom();
			for (Target t : Target.ALL) for (Style s : JarPacks.styles(t)) System.out.println("PACK edited " + t.id + ": " + s.id() + " " + s.images().size());
			check(JarPacks.styles(Target.of("end_crystal")).size() == 2 && JarPacks.styles(Target.of("glowstone")).size() == 1, "packs from the edited file");
		});
	}

	/** The player's own packs in every folder they fit. */
	private void real() {
		String dir = System.getenv("TEXTURE_STYLES_TEST_PACKS");
		if (dir == null) return;
		ctx.runOnClient(mc -> {
			Path root = FabricLoader.getInstance().getGameDir().resolve("real");
			try (var packs = Files.list(Path.of(dir))) {
				for (Path p : packs.filter(f -> f.toString().endsWith(".zip")).toList()) for (Target t : Target.ALL) {
					Files.createDirectories(root.resolve(t.id));
					Files.createLink(root.resolve(t.id).resolve(p.getFileName().toString()), p);
				}
			} catch (IOException | UnsupportedOperationException e) {
				throw new RuntimeException(e);
			}
			long start = System.nanoTime();
			JarPacks.load(root);
			Styles.reloadCustom();
			System.out.println("PACK real packs read in " + (System.nanoTime() - start) / 1000000 + " ms");
			int n = 0;
			for (Target t : Target.ALL) {
				var list = JarPacks.styles(t);
				n += list.size();
				if (list.isEmpty()) continue;
				System.out.println("PACK real " + t.id + ": " + list.stream().map(s -> s.id() + (s.models().isEmpty() ? "" : "+model")).toList());
				Config.of(t).style = list.get(list.size() - 1).id();
				TextureSwapper.apply(t);
			}
			check(n > 10, "real packs are found");
		});
		close();
		ctx.takeScreenshot("85_real");
	}

	private static Map<String, Integer> looks() {
		Map<String, Integer> out = new java.util.HashMap<>();
		for (Target t : Target.ALL) if (t.shape != Target.Shape.SKY) for (Style s : JarPacks.styles(t)) for (var e : s.images().entrySet())
			out.put(t.id + "/" + s.id() + "/" + e.getKey(), java.util.Arrays.hashCode(e.getValue().px()));
		return out;
	}

	private static int has(String path) {
		return net.minecraft.client.Minecraft.getInstance().getResourceManager().getResourceStack(Identifier.withDefaultNamespace(path)).stream()
			.filter(r -> r.sourcePackId().equals("texturestyles_models")).toList().size();
	}

	private void close() {
		// Like the player does it.
		ctx.runOnClient(mc -> mc.gui.setScreen(new StyleScreen()));
		ctx.waitTicks(3);
		ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
		long start = System.currentTimeMillis();
		for (int i = 0; i < 1200; i++) {
			ctx.waitTick();
			check(ctx.computeOnClient(mc -> mc.gui.overlay() == null), "no loading screen");
			if (i > 1 && !ctx.computeOnClient(mc -> dev.texturestyles.QuietReload.busy())) break;
		}
		System.out.println("PACK quiet " + (System.currentTimeMillis() - start) + " ms");
		ctx.waitFor(mc -> mc.gui.overlay() == null && !dev.texturestyles.QuietReload.busy(), 1200);
		ctx.waitTicks(20);
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError("Failed: " + what);
	}
}
