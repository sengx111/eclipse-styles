package dev.texturestyles;

import dev.texturestyles.Sounds.Setting;
import dev.texturestyles.Sounds.Spot;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** Choose an action on the left and its sound on the right. */
public class SoundScreen extends UiScreen {
	private static final int PAD = 10, ROW = 32, LIST = 158, CARD_H = 36, GAP = 5, BARS = 22;

	private final Map<String, float[]> curves = new HashMap<>();
	private final List<String> sounds = new ArrayList<>();
	private Spot spot = Spot.CRYSTAL_PLACE;
	private double scroll;
	private int maxScroll;

	public SoundScreen() {
		super(tr("sounds"));
		Synth.names().forEach(sounds::add);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(new SettingsScreen());
	}

	private void preview() {
		quiet = true;
		Sounds.play(spot);
	}

	@Override
	void body(GuiGraphicsExtractor g, int mx, int my) {
		g.text(font, title, x + PAD, y + 8, WHITE);
		g.text(font, shorten(tr("sounds.sub").getString(), w - 40 - font.width(title)), x + PAD + 10 + font.width(title), y + 8, DIM);
		g.fill(x + 1, y + HEADER, x + w - 1, y + HEADER + 1, 0x28FFFFFF);
		int left = x + PAD, top = y + HEADER + 7;
		for (Spot s : Spot.values()) spotRow(g, s, left, top + s.ordinal() * ROW, mx, my);

		int right = left + LIST + 12, room = x + w - PAD - right;
		int cy = settings(g, right, top, room, mx, my) + 7, bottom = y + h - 26;
		g.fill(right - 6, top, right - 5, bottom, 0x22FFFFFF);
		int columns = Math.max(2, (room - 7 + GAP) / (92 + GAP)), cw = (room - 7 - GAP * (columns - 1)) / columns;
		maxScroll = Math.max(0, (sounds.size() + columns - 1) / columns * (CARD_H + GAP) - (bottom - cy));
		scroll = Mth.clamp(scroll, 0, maxScroll);
		clip(g, right, cy, x + w - PAD, bottom);
		for (int i = 0; i < sounds.size(); i++) {
			int ry = cy + i / columns * (CARD_H + GAP) - (int) scroll;
			if (ry + CARD_H > cy && ry < bottom) card(g, sounds.get(i), right + i % columns * (cw + GAP), ry, cw, mx, my);
		}
		endClip(g);
		bar(g, x + w - PAD - 3, cy, bottom, scroll, maxScroll);
		button(g, tr("back"), x + w - PAD - 64, y + h - 20, 64, 15, mx, my, false, this::onClose);
	}

	private void spotRow(GuiGraphicsExtractor g, Spot s, int rx, int ry, int mx, int my) {
		Setting set = Config.sound(s);
		boolean chosen = s == spot, hover = over(mx, my, rx, ry, LIST, ROW - 4);
		Shapes.box(g, rx, ry, LIST, ROW - 4, 6, chosen ? Theme.tint(0x906A54B8) : hover ? Theme.tint(0x90474C66) : Theme.tint(0x70323648), chosen ? Theme.tint(0x90352B62) : hover ? Theme.tint(0x902B2F42) : Theme.tint(0x70171923));
		Shapes.frame(g, rx, ry, LIST, ROW - 4, 6, chosen ? 1 : 0.5F, chosen ? ACCENT : 0x26FFFFFF);
		g.item(new ItemStack(s.icon), rx + 5, ry + 6);
		g.text(font, shorten(tr("spot." + s.id).getString(), LIST - 52), rx + 26, ry + 5, set.on ? WHITE : DIM);
		g.text(font, set.on ? tr("sound." + set.sound) : tr("sounds.off"), rx + 26, ry + 16, DIM);
		hit(rx, ry, LIST, ROW - 4, () -> spot = s);
		toggle(g, rx + LIST - 23, ry + 9, set.on, () -> {
			set.on = !set.on;
			spot = s;
		});
	}

	private static String percent(float v) {
		return Math.round(v * 100) + "%";
	}

	private int settings(GuiGraphicsExtractor g, int left, int sy, int room, int mx, int my) {
		Setting set = Config.sound(spot);
		int half = room / 2, a = left + 9, b = left + half + 6, sw = half - 15;
		Shapes.box(g, left, sy, room, 40, 6, Theme.tint(0x66090A12));
		Shapes.frame(g, left, sy, room, 40, 6, 0.5F, 0x22FFFFFF);
		slider(g, tr("sounds.volume"), a, sy + 8, sw, 56, set.volume, 0, 1, percent(set.volume), v -> set.volume = v);
		slider(g, tr("sounds.pitch"), b, sy + 8, sw, 48, set.pitch, 0.5F, 2, percent(set.pitch), v -> set.pitch = v);
		if (!spot.replaces.isEmpty() && spot != Spot.MENU) {
			g.text(font, shorten(tr("sounds.original").getString(), sw - 24), a, sy + 25, GREY);
			toggle(g, a + sw - 18, sy + 24, set.original, () -> set.original = !set.original);
		}
		Component test = tr("sounds.test"), reset = tr("editor.reset");
		int tw = font.width(test) + 14, rw = font.width(reset) + 14, end = left + room - 9;
		button(g, test, end - tw, sy + 22, tw, 14, mx, my, true, this::preview);
		button(g, reset, end - tw - rw - 4, sy + 22, rw, 14, mx, my, false, () -> {
			Config.resetSound(spot);
			preview();
		});
		return sy + 40;
	}

	private void card(GuiGraphicsExtractor g, String name, int cx, int cy, int cw, int mx, int my) {
		Setting set = Config.sound(spot);
		boolean chosen = set.sound.equals(name), hover = over(mx, my, cx, cy, cw, CARD_H);
		Shapes.box(g, cx, cy, cw, CARD_H, 6, chosen ? Theme.tint(0x906A54B8) : hover ? Theme.tint(0x90474C66) : Theme.tint(0x70323648), chosen ? Theme.tint(0x90352B62) : hover ? Theme.tint(0x902B2F42) : Theme.tint(0x70171923));
		Shapes.frame(g, cx, cy, cw, CARD_H, 6, chosen ? 1 : 0.5F, chosen ? ACCENT : hover ? 0x90FFFFFF : 0x26FFFFFF);
		float[] curve = curves.computeIfAbsent(name, n -> Synth.curve(n, BARS));
		float step = (cw - 14) / (float) BARS;
		Shapes.Mesh wave = new Shapes.Mesh();
		int color = chosen || hover ? WHITE : ACCENT;
		for (int i = 0; i < BARS; i++) {
			float bh = Math.max(0.5F, curve[i] * 8), bx = cx + 7 + i * step, mid = cy + 12;
			wave.add(bx, mid - bh, 0, 0, color).add(bx, mid + bh, 0, 0, color).add(bx + step * 0.6F, mid + bh, 0, 0, color).add(bx + step * 0.6F, mid - bh, 0, 0, color);
		}
		wave.draw(g, null);
		g.text(font, shorten(tr("sound." + name).getString(), cw - 12), cx + 7, cy + CARD_H - 11, chosen ? WHITE : GREY);
		hit(cx, cy, cw, CARD_H, () -> {
			set.sound = name;
			set.on = true;
			preview();
		});
	}

	@Override
	void wheel(double mx, double my, double amount) {
		if (mx > x + PAD + LIST) scroll = Mth.clamp(scroll - amount * 30, 0, maxScroll);
		else spot = Spot.values()[Math.floorMod(spot.ordinal() - (int) Math.signum(amount), Spot.values().length)];
	}

	/** Lets the test open a certain action. */
	public SoundScreen show(String id) {
		spot = Spot.valueOf(id.toUpperCase(Locale.ROOT));
		return this;
	}
}