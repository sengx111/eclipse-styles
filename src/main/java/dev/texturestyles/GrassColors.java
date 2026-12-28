package dev.texturestyles;

import dev.texturestyles.Recolor.Original;
import dev.texturestyles.Style.Img;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.GrassColor;

/** Packs can bring a picture with the colors that grass has in the world. */
public final class GrassColors {
	private static final int SIZE = 256, NORMAL = 0x7CBD6B;
	private static final String FILE = "colormap_grass.png";
	/** Everything that the game colors with this picture. */
	private static final Set<Identifier> PLANTS = Stream.of("grass_block", "short_grass", "tall_grass", "fern", "large_fern", "potted_fern", "sugar_cane", "bush", "pink_petals", "wildflowers")
		.map(Identifier::withDefaultNamespace).collect(Collectors.toUnmodifiableSet());
	/** Colors of the game or of its resource packs. */
	private static int[] game;
	private static String shown = "";
	private static boolean own;

	private GrassColors() {}

	static boolean is(Target t) {
		return t.id.equals("grass_block");
	}

	/** Called when the game sets its colors. Returns the ones to use. */
	public static int[] loaded(int[] colors) {
		if (own) return colors;
		game = colors;
		return chosen();
	}

	private static int[] chosen() {
		Target t = Target.of("grass_block");
		Style s = Styles.find(t, Config.of(t).style);
		Img img = s.images().get(FILE);
		shown = img == null ? "" : s.id();
		if (img == null) return game;
		int[] out = new int[SIZE * SIZE];
		for (int i = 0; i < out.length; i++) out[i] = 0xFF000000 | at(img, i % SIZE, i / SIZE);
		return out;
	}

	private static int at(Img img, int x, int y) {
		return img.px()[y * img.h() / SIZE * img.w() + x * img.w() / SIZE];
	}

	static void apply() {
		if (game == null) return;
		String before = shown;
		int[] colors = chosen();
		// Own styles can have changed under the same name.
		if (shown.equals(before) && !shown.startsWith("own/")) return;
		own = true;
		try {
			GrassColor.init(colors);
		} finally {
			own = false;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		mc.level.clearTintCaches();
		QuietReload.rebuild(mc, PLANTS);
	}

	/** The color for the menu: that of plains. */
	static int preview(Style s) {
		Img img = s.images().get(FILE);
		return img == null ? NORMAL : at(img, 51, 173) & 0xFFFFFF;
	}

	/** The side of the block has a green edge in its picture. In the world a colored one lies above it. */
	static void side(Tex tex, int[] px, int w, Style s) {
		if (!tex.id().getPath().equals("block/grass_block_side") || !s.images().containsKey(FILE)) return;
		Tex edge = Target.of("grass_block").textures.get(2);
		Original o = TextureSwapper.base(edge, s);
		if (o == null) return;
		Img img = new Img(o.img().w(), o.img().h(), Recolor.apply(edge, o, s, Config.of(Target.of("grass_block"))));
		int h = px.length / w, color = preview(s);
		for (int i = 0; i < px.length; i++) {
			int c = img.px()[i / w * o.frameH() / h * img.w() + i % w * img.w() / w];
			if (c >>> 24 > 127) px[i] = Recolor.multiply(c, color);
		}
	}
}