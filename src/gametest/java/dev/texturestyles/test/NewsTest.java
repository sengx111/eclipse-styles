package dev.texturestyles.test;

import dev.texturestyles.Config;
import dev.texturestyles.JarPacks;
import dev.texturestyles.StyleScreen;
import dev.texturestyles.Styles;
import dev.texturestyles.Target;
import dev.texturestyles.TextureSwapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Glint of items, eyes of totems, breaking animation, empty fires and smooth scrolling. */
final class NewsTest {
	private final ClientGameTestContext ctx;

	NewsTest(ClientGameTestContext ctx) {
		this.ctx = ctx;
	}

	void run(TestSingleplayerContext world) {
		var server = world.getServer();
		String e = "[enchantments={unbreaking:3}]";
		for (String c : new String[]{"clear @a", "gamemode survival @a", "item replace entity @a armor.head with netherite_helmet" + e, "item replace entity @a armor.chest with netherite_chestplate" + e,
			"item replace entity @a armor.legs with diamond_leggings" + e, "item replace entity @a armor.feet with iron_boots" + e, "item replace entity @a weapon.offhand with shield" + e,
			"item replace entity @a hotbar.0 with netherite_sword" + e, "item replace entity @a hotbar.1 with iron_sword" + e, "item replace entity @a hotbar.2 with end_crystal", "item replace entity @a hotbar.3 with experience_bottle",
			"item replace entity @a hotbar.4 with bow" + e, "item replace entity @a hotbar.5 with trident" + e, "item replace entity @a hotbar.6 with obsidian" + e, "item replace entity @a hotbar.7 with glass_bottle", "item replace entity @a hotbar.8 with elytra" + e}) server.runCommand(c);
		ctx.runOnClient(mc -> mc.options.glintStrength().set(1.0));
		ctx.waitTicks(20);
		shot("a0_hand");
		ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
		ctx.waitTicks(10);
		for (int i = 0; i < 6; i++) {
			shot("a1_inventory_" + i);
			ctx.waitTicks(25);
		}
		ctx.runOnClient(mc -> mc.gui.setScreen(null));

		String sorted = System.getenv("TEXTURE_STYLES_TEST_FOLDER"), own = System.getenv("TEXTURE_STYLES_TEST_COLLECTION");
		ctx.runOnClient(mc -> {
			try {
				if (own != null) Files.copy(Path.of(own), Styles.DIR.resolve("collection.zip"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			} catch (java.io.IOException x) {
				throw new RuntimeException(x);
			}
			if (sorted != null) JarPacks.load(Path.of(sorted));
			dev.texturestyles.Collection.open();
			Styles.reloadCustom();
		});
		// Tabs, fires and cracks.
		for (String id : List.of("end_crystal", "fire", "break_animation")) {
			open(id);
			shot("a2_" + id);
		}
		ctx.waitTicks(9);
		shot("a2_break_animation_later");
		wheel(-10);
		ctx.waitTicks(25);
		shot("a2_break_animation_down");
		open("fire");
		System.out.println("PACK news fires shown " + shown() + " of " + Styles.forTarget(Target.of("fire")).size());
		if (sorted != null) check(shown() < Styles.forTarget(Target.of("fire")).size(), "empty fires are left out");
		for (int i = 0; i < 4; i++) {
			wheel(-6);
			ctx.waitTicks(20);
			shot("a3_fire_" + i);
		}

		// Only the eyes change their color.
		Config.Entry totem = Config.of(Target.of("totem_of_undying"));
		ctx.runOnClient(mc -> {
			totem.filter = 0xFF2A2A;
			totem.eyesOnly = true;
			TextureSwapper.apply(Target.of("totem_of_undying"));
		});
		open("totem_of_undying");
		shot("a4_eyes_0");
		for (int i = 1; i < 6; i++) {
			wheel(-6);
			ctx.waitTicks(20);
			shot("a4_eyes_" + i);
		}
		server.runCommand("item replace entity @a hotbar.0 with totem_of_undying");
		ctx.runOnClient(mc -> mc.gui.setScreen(null));
		ctx.waitTicks(20);
		shot("a5_totem_hand");

		// One step of the wheel moves the list a little in every frame.
		open("end_crystal");
		double before = scroll();
		List<Double> way = new java.util.ArrayList<>();
		wheel(-3);
		for (int i = 0; i < 16; i++) {
			ctx.waitTick();
			way.add(scroll() - before);
		}
		System.out.println("PACK news scroll " + way);
		check(Math.abs(way.get(15) - 108) < 1, "wheel scrolls the full way");
		check(way.stream().distinct().count() > 4, "wheel scrolls in small steps");
		for (int i = 1; i < 16; i++) check(way.get(i) >= way.get(i - 1), "never backwards");
		wheel(-2);
		ctx.waitTick();
		wheel(3);
		ctx.waitTicks(16);
		check(scroll() < 108 + 72, "turning back works");
		ctx.runOnClient(mc -> {
			totem.filter = -1;
			totem.eyesOnly = false;
			TextureSwapper.apply(Target.of("totem_of_undying"));
			mc.gui.setScreen(null);
		});
	}

	private void open(String id) {
		ctx.runOnClient(mc -> mc.gui.setScreen(StyleScreen.forTarget(Target.of(id))));
		ctx.waitTicks(25);
	}

	private void wheel(double steps) {
		ctx.runOnClient(mc -> mc.gui.screen().mouseScrolled(mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0, 0, steps));
	}

	private Object field(String name) {
		return ctx.computeOnClient(mc -> {
			try {
				var f = StyleScreen.class.getDeclaredField(name);
				f.setAccessible(true);
				return f.get(mc.gui.screen());
			} catch (ReflectiveOperationException x) {
				throw new RuntimeException(x);
			}
		});
	}

	private double scroll() {
		return (double) field("scroll");
	}

	private int shown() {
		return ((List<?>) field("styles")).size();
	}

	private void shot(String name) {
		ctx.takeScreenshot(name);
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError("Failed: " + what);
	}
}
