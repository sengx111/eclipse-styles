package dev.texturestyles;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** Wardrobe: choose a cape, a bandana, a halo and wings, or everything that matches at once. */
public class CosmeticsScreen extends UiScreen {
	private static final int PAD = 10, GAP = 5, CARD_H = 78, STAGE = 140;
	/** null = bundles. */
	private static Cosmetics.Slot slot = Cosmetics.Slot.CAPE;
	private double scroll;
	private int maxScroll;
	private final Field search = new Field(tr("cosmetics.search"), s -> scroll = 0);

	public CosmeticsScreen() {
		super(tr("cosmetics"));
	}

	public static CosmeticsScreen forSlot(Cosmetics.Slot s) {
		slot = s;
		return new CosmeticsScreen();
	}

	public static CosmeticsScreen bundles() {
		return forSlot(null);
	}

	/** Everything of one design. The form and height of the halo stay. */
	static long bundle(long worn, int design) {
		for (Cosmetics.Slot s : Cosmetics.Slot.values()) worn = s.with(worn, s == Cosmetics.Slot.WINGS && !Config.bundleWings() ? 0 : design);
		return worn;
	}

	private static long choose(long worn, int design) {
		return slot == null ? bundle(worn, design) : slot.with(worn, design);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(new StyleScreen());
	}

	@Override
	void body(GuiGraphicsExtractor g, int mx, int my) {
		g.text(font, title, x + PAD, y + 8, WHITE);
		g.text(font, shorten(tr("cosmetics.sub").getString(), w - STAGE - 50 - font.width(title)), x + PAD + 10 + font.width(title), y + 8, DIM);
		g.fill(x + 1, y + HEADER, x + w - 1, y + HEADER + 1, 0x28FFFFFF);
		int left = x + PAD, room = w - 2 * PAD - STAGE - 8, top = y + HEADER + 1, bottom = y + h - 26, tab = left;
		int count = Cosmetics.Slot.values().length;
		for (int i = 0; i <= count; i++) {
			Cosmetics.Slot s = i < count ? Cosmetics.Slot.values()[i] : null;
			Component name = s == null ? tr("cosmetics.bundles") : s.title();
			int tw = font.width(name) + 14;
			button(g, name, tab, top + 7, tw, 15, mx, my, s == slot, () -> {
				slot = s;
				scroll = 0;
			});
			if (s != null && s.get(Config.cosmetics()) > 0) Shapes.box(g, tab + tw - 5, top + 6, 4, 4, 2, 0xFF5BE38A);
			tab += tw + 3;
		}
		field(g, search, x + w - PAD - STAGE, y + 5, STAGE, 14);		String q = search.text.trim().toLowerCase(java.util.Locale.ROOT);
		int[] shown = java.util.stream.IntStream.rangeClosed(0, Cosmetics.COUNT).filter(i -> q.isEmpty() || i > 0 && Cosmetics.name(i).getString().toLowerCase(java.util.Locale.ROOT).contains(q)).toArray();
		int grid = top + 28, columns = Math.max(2, (room + GAP) / (70 + GAP));
		float cw = (room - GAP * (columns - 1)) / (float) columns;
		clip(g, x, grid, x + w - STAGE - 14, bottom);
		for (int i = 0; i < shown.length; i++) {
			int cy = grid + 1 + i / columns * (CARD_H + GAP) - (int) scroll;
			if (cy + CARD_H > grid && cy < bottom) card(g, shown[i], left + (int) (i % columns * (cw + GAP)), cy, (int) cw, mx, my);
		}
		endClip(g);
		maxScroll = Math.max(0, (shown.length + columns - 1) / columns * (CARD_H + GAP) + 2 - (bottom - grid));
		scroll = Mth.clamp(scroll, 0, maxScroll);
		bar(g, left + room + 2, grid + 2, bottom - 3, scroll, maxScroll);

		int sx = x + w - PAD - STAGE, sy = top + 7, sh = bottom - sy - 7;
		Shapes.box(g, sx, sy, STAGE, sh, 6, Theme.tint(0x80323648), Theme.tint(0x80171923));
		Shapes.frame(g, sx, sy, STAGE, sh, 6, 0.5F, 0x30FFFFFF);
		float turn = Util.getMillis() % 12000 / 12000F * 360 + 150;
		if (slot == Cosmetics.Slot.HALO) halo(g, sx, sy, sh, mx, my, turn);
		else {
			int foot = slot == null ? 22 : 0;
			Mannequin.cosmetics(g, Config.cosmetics(), px(sx + 2), px(sy + 3), px(sx + STAGE - 2), px(sy + sh - 3 - foot), turn, false);
			if (slot == null) {
				g.text(font, tr("cosmetics.bundles.wings"), sx + 9, sy + sh - 15, GREY);
				toggle(g, sx + STAGE - 27, sy + sh - 16, Config.bundleWings(), () -> {
					int worn = whole();
					Config.bundleWings(!Config.bundleWings());
					if (worn > 0) Config.cosmetics(bundle(Config.cosmetics(), worn));
				});
			}
		}
		g.fill(x + 1, bottom, x + w - 1, bottom + 1, 0x28FFFFFF);
		button(g, tr("cosmetics.remove"), left, y + h - 20, 84, 15, mx, my, false, () -> Config.cosmetics(bundle(Config.cosmetics(), 0)));
		button(g, tr("back"), x + w - PAD - 64, y + h - 20, 64, 15, mx, my, true, this::onClose);
	}

	/** The bundle that is worn completely, or 0. */
	private static int whole() {
		long worn = Config.cosmetics();
		int design = Cosmetics.Slot.CAPE.get(worn);
		return design > 0 && bundle(worn, design) == worn ? design : 0;
	}

	/** Normal height next to the chosen one, with a line to compare, and the settings of halos. */
	private void halo(GuiGraphicsExtractor g, int sx, int sy, int sh, int mx, int my, float turn) {
		long worn = Config.cosmetics();
		if (slot.get(worn) == 0) worn = slot.with(worn, 1);
		int half = STAGE / 2, top = sy + 16, bottom = sy + sh - 44, height = Cosmetics.height(worn);
		for (int i = 0; i < 2; i++) {
			Component name = tr(i == 0 ? "cosmetics.normal" : "cosmetics.yours");
			g.text(font, name, sx + half * i + (half - font.width(name)) / 2, sy + 6, i == 0 ? GREY : WHITE);
			Mannequin.height(g, i == 0 ? Cosmetics.withHeight(worn, 0) : worn, px(sx + half * i + 2), px(top), px(sx + half * (i + 1) - 1), px(bottom), turn);
		}
		g.fill(sx + half, sy + 6, sx + half + 1, bottom, 0x28FFFFFF);
		g.fill(sx + 1, bottom + 1, sx + STAGE - 1, bottom + 2, 0x28FFFFFF);
		slider(g, tr("cosmetics.height"), sx + 8, bottom + 8, STAGE - 14, 36, height, -Cosmetics.HEIGHT, Cosmetics.HEIGHT, (height > 0 ? "+" : "") + height, v -> Config.cosmetics(Cosmetics.withHeight(Config.cosmetics(), Math.round(v))));
		for (int i = 0; i < 2; i++) {
			boolean corners = i == 1;
			button(g, tr(corners ? "cosmetics.square" : "cosmetics.round"), sx + 7 + i * (half - 5), bottom + 23, half - 9, 15, mx, my, Cosmetics.square(worn) == corners, () -> Config.cosmetics(Cosmetics.withSquare(Config.cosmetics(), corners)));
		}
	}

	private int px(float menu) {
		return Math.round(menu * scale);
	}

	private void card(GuiGraphicsExtractor g, int design, int cx, int cy, int cw, int mx, int my) {
		long worn = Config.cosmetics();
		boolean on = slot != null ? slot.get(worn) == design : design == 0 ? Cosmetics.nothing(worn) : whole() == design, hover = over(mx, my, cx, cy, cw, CARD_H);
		Shapes.box(g, cx, cy, cw, CARD_H, 6, Theme.card(on ? 0x906A54B8 : hover ? 0x90474C66 : 0x70323648), Theme.card(on ? 0x90352B62 : hover ? 0x902B2F42 : 0x70171923));
		Shapes.frame(g, cx, cy, cw, CARD_H, 6, on ? 1 : 0.5F, on ? ACCENT : hover ? 0x90FFFFFF : 0x26FFFFFF);
		hit(cx, cy, cw, CARD_H, () -> Config.cosmetics(choose(Config.cosmetics(), design)));
		float mid = cx + cw / 2F;
		int text = cy + CARD_H - 13;
		if (design == 0) {
			g.pose().pushMatrix();
			g.pose().translate(mid, cy + 32);
			g.pose().scale(3, 3);
			icon(g, CROSS, -2.5F, -2.5F, DIM);
			g.pose().popMatrix();
		} else if (slot == Cosmetics.Slot.CAPE) {
			float ph = 57, pw = ph * 10 / 16, x0 = mid - pw / 2, y0 = cy + 5, u = (design - 1) % 10 / 10F, v = (design - 1) / 10 / 10F;
			new Shapes.Mesh().add(x0, y0, u, v, -1).add(x0, y0 + ph, u, v + 0.1F, -1).add(x0 + pw, y0 + ph, u + 0.1F, v + 0.1F, -1).add(x0 + pw, y0, u + 0.1F, v, -1)
				.draw(g, minecraft.getTextureManager().getTexture(Cosmetics.CAPES_SMALL));
		} else {
			boolean behind = slot == null || slot == Cosmetics.Slot.WINGS;
			float turn = (hover ? Util.getMillis() % 5000 / 5000F * 360 : slot == null ? 22 : behind ? 0 : 28) + (behind ? 180 : 0);
			long look = Cosmetics.withSquare(0, slot != Cosmetics.Slot.WINGS && Cosmetics.square(worn));
			Mannequin.cosmetics(g, choose(look, design), px(cx + 2), px(cy + 2), px(cx + cw - 2), px(text - 3), turn, slot != null);
		}
		if (on) icon(g, CHECK, cx + 5, cy + 6, WHITE);
		String name = shorten(Cosmetics.name(design).getString(), cw - 6);
		g.text(font, name, (int) (mid - font.width(name) / 2F), text, on || hover ? WHITE : GREY);
	}

	@Override
	void wheel(double mx, double my, double amount) {
		scroll = Mth.clamp(scroll - amount * 30, 0, maxScroll);
	}
}
