package dev.texturestyles;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** Takes single textures out of resource packs. */
public class ImportScreen extends UiScreen {
	private static final int PAD = 10, ROW = 18;

	private record Own(Target target, Style style) {}

	private List<Packs.Pack> packs = List.of();
	private List<Own> own = List.of();
	private String opened;
	private List<Packs.Found> found = List.of();
	private final Set<Packs.Found> ticked = new HashSet<>();
	private Component message;
	private String deleting;
	private double packScroll, foundScroll, ownScroll;

	public ImportScreen() {
		super(tr("import.title"));
	}

	@Override
	protected void init() {
		packs = Packs.list();
		reloadOwn();
	}

	private void reloadOwn() {
		Styles.reloadCustom();
		List<Own> list = new ArrayList<>();
		for (Target t : Target.ALL) for (Style s : Styles.custom(t)) list.add(new Own(t, s));
		own = list;
		models.invalidate();
	}

	@Override
	public void onClose() {
		minecraft.setScreen(new StyleScreen());
	}

	/** Opens a pack or picture and shows what is inside. */
	void open(Path file) {
		message = null;
		models.close();
		try {
			String n = file.getFileName().toString().toLowerCase(Locale.ROOT);
			if (n.endsWith(".ttf")) {
				Fonts.importFile(file);
				opened = null;
				message = tr("import.done", 1);
				reloadOwn();
				return;
			}
			found = n.endsWith(".png") ? List.of(Packs.png(file, StyleScreen.target)) : Packs.scan(file);
			opened = Packs.displayName(file);
			ticked.clear();
			ticked.addAll(found);
			foundScroll = 0;
		} catch (Exception e) {
			TextureStyles.LOG.warn("Could not open {}", file, e);
			opened = null;
			message = tr("import.broken");
		}
	}

	@Override
	public void onFilesDrop(List<Path> files) {
		for (Path p : files) {
			String n = p.toString().toLowerCase(Locale.ROOT);
			if (n.endsWith(".zip") || n.endsWith(".png") || n.endsWith(".ttf") || Files.isDirectory(p)) {
				open(p);
				return;
			}
		}
		message = tr("import.wrong");
	}

	private void importTicked() {
		int done = 0;
		for (Packs.Found f : found) {
			if (!ticked.contains(f)) continue;
			try {
				Styles.save(f.target(), f.name(), f.style().images(), f.style().models(), false);
				done++;
			} catch (Exception e) {
				TextureStyles.LOG.warn("Could not import {} for {}", f.name(), f.target().id, e);
			}
		}
		message = tr("import.done", done);
		opened = null;
		reloadOwn();
	}

	private void delete(Own o) {
		// First click asks, second click deletes.
		String key = o.target.id + "/" + o.style.id();
		if (!key.equals(deleting)) {
			deleting = key;
			return;
		}
		deleting = null;
		try {
			Styles.remove(o.target, o.style);
		} catch (Exception e) {
			TextureStyles.LOG.warn("Could not remove {}", key, e);
			message = tr("import.broken");
		}
		boolean active = Config.of(o.target).style.equals(o.style.id());
		reloadOwn();
		if (active) {
			Config.of(o.target).style = "default";
			TextureSwapper.apply(o.target);
		}
	}

	@Override
	void body(GuiGraphics g, int mx, int my) {
		g.drawString(font, title, x + PAD, y + 8, WHITE);
		g.drawString(font, shorten(tr("import.sub").getString(), w - 40 - font.width(title)), x + PAD + 10 + font.width(title), y + 8, DIM);
		g.fill(x + 1, y + HEADER, x + w - 1, y + HEADER + 1, 0x28FFFFFF);
		int left = x + PAD, split = x + w * 55 / 100, bottom = y + h - 26;
		if (opened == null) packList(g, mx, my, left, split - 8, bottom);
		else contents(g, mx, my, left, split - 8, bottom);
		ownList(g, mx, my, split + 4, x + w - PAD, bottom);
		if (message != null) g.drawString(font, message, left, y + h - 17, ACCENT);
		button(g, tr("back"), x + w - PAD - 64, y + h - 20, 64, 15, mx, my, false, this::onClose);
	}

	private void packList(GuiGraphics g, int mx, int my, int left, int right, int bottom) {
		int top = y + HEADER + 8, dw = right - left, dh = 74;
		Shapes.box(g, left, top, dw, dh, 6, Theme.tint(0x70090A12));
		dashes(g, left, top, dw, dh);
		icon(g, DOWN, left + dw / 2F - 4.5F, top + 12, WHITE);
		g.drawCenteredString(font, tr("import.drop"), left + dw / 2, top + 30, WHITE);
		button(g, tr("import.choose"), left + dw / 2 - 50, top + 48, 100, 15, mx, my, true, () -> chooseFile(Packs.folder(), "Pack (.zip, .png, .ttf)", this::open, "*.zip", "*.png", "*.ttf"));

		int cy = top + dh + 9;
		Component folder = tr("import.folder");
		int fw = font.width(folder) + 12;
		button(g, folder, right - fw, cy - 3, fw, 13, mx, my, false, () -> Util.getPlatform().openPath(Packs.folder()));
		cy = heading(g, tr("import.packs").getString().toUpperCase(Locale.ROOT), Component.literal("" + packs.size()), left, cy);
		packScroll = Mth.clamp(packScroll, 0, Math.max(0, packs.size() * ROW - (bottom - cy)));
		clip(g, left, cy, right, bottom);
		for (int i = 0; i < packs.size(); i++) {
			Packs.Pack p = packs.get(i);
			int ry = cy + i * ROW - (int) packScroll;
			if (ry + ROW < cy || ry > bottom) continue;
			boolean hover = over(mx, my, left, ry, dw - 7, ROW - 2);
			Shapes.box(g, left, ry, dw - 7, ROW - 2, 4, hover ? Theme.tint(0xA04A4F6C) : Theme.tint(0x80292D3C));
			String size = p.size() < 0 ? "" : p.size() < 1 << 20 ? Math.max(1, p.size() >> 10) + " KB" : String.format(Locale.ROOT, "%.1f MB", p.size() / 1048576F);
			g.drawString(font, shorten(p.name(), dw - 34 - font.width(size)), left + 6, ry + 4, hover ? WHITE : GREY);
			g.drawString(font, size, right - 13 - font.width(size), ry + 4, DIM);
			hit(left, ry, dw - 7, ROW - 2, () -> open(p.path()));
		}
		endClip(g);
		bar(g, right - 3, cy, bottom, packScroll, packs.size() * ROW - (bottom - cy));
	}

	/** Small picture of a style. */
	private void picture(GuiGraphics g, Target t, Style s, float cx, float cy) {
		if (t.shape == Target.Shape.FONT) g.drawCenteredString(font, "Aa", (int) cx, (int) cy - 4, WHITE);
		else Models.draw(g, t, models.get(t, s, false), cx, cy, 21, 0, false);
	}

	private static void dashes(GuiGraphics g, int dx, int dy, int dw, int dh) {
		for (int i = 8; i < dw - 8; i += 8) {
			g.fill(dx + i, dy, dx + i + 4, dy + 1, Theme.tint(0xA0B9B4E8));
			g.fill(dx + i, dy + dh - 1, dx + i + 4, dy + dh, Theme.tint(0xA0B9B4E8));
		}
		for (int i = 8; i < dh - 8; i += 8) {
			g.fill(dx, dy + i, dx + 1, dy + i + 4, Theme.tint(0xA0B9B4E8));
			g.fill(dx + dw - 1, dy + i, dx + dw, dy + i + 4, Theme.tint(0xA0B9B4E8));
		}
	}

	private void contents(GuiGraphics g, int mx, int my, int left, int right, int bottom) {
		int cy = y + HEADER + 8, dw = right - left;
		button(g, tr("cancel"), right - 52, cy - 3, 52, 14, mx, my, false, () -> opened = null);
		cy = heading(g, shorten(opened.toUpperCase(Locale.ROOT), dw - 70), null, left, cy);
		g.drawString(font, shorten(tr(found.isEmpty() ? "import.none" : "import.found", found.size()).getString(), dw), left, cy, DIM);
		cy += 13;
		if (found.isEmpty()) return;
		button(g, tr("all"), left, cy, 36, 13, mx, my, false, () -> ticked.addAll(found));
		button(g, tr("none"), left + 40, cy, 42, 13, mx, my, false, ticked::clear);
		cy += 19;

		int row = 28, end = bottom - 24, cw = (dw - 12) / 2, rows = (found.size() + 1) / 2;
		foundScroll = Mth.clamp(foundScroll, 0, Math.max(0, rows * row - (end - cy)));
		clip(g, left, cy, right, end);
		for (int i = 0; i < found.size(); i++) {
			Packs.Found f = found.get(i);
			int rx = left + i % 2 * (cw + 5), ry = cy + i / 2 * row - (int) foundScroll;
			if (ry + row < cy || ry > end) continue;
			boolean on = ticked.contains(f), hover = over(mx, my, rx, ry, cw, row - 4);
			Shapes.box(g, rx, ry, cw, row - 4, 5, on ? Theme.tint(0x906A54B8) : hover ? Theme.tint(0xA04A4F6C) : Theme.tint(0x80292D3C), on ? Theme.tint(0x90453A7C) : hover ? Theme.tint(0xA0383C54) : Theme.tint(0x80202330));
			Shapes.box(g, rx + 6, ry + 7, 10, 10, 3, on ? Theme.tint(0xFF9A7BF5) : Theme.tint(0xFF161821));
			if (on) icon(g, CHECK, rx + 7.5F, ry + 9, Theme.onAccent());
			picture(g, f.target(), f.style(), rx + 30, ry + 12);
			String count = "" + (f.style().images().size() + f.style().models().size());
			g.drawString(font, shorten(f.target().name().getString(), cw - 54 - font.width(count)), rx + 44, ry + 8, WHITE);
			g.drawString(font, count, rx + cw - 6 - font.width(count), ry + 8, DIM);
			if (hover) tip(Component.literal(f.name()));
			hit(rx, ry, cw, row - 4, () -> {
				if (!ticked.remove(f)) ticked.add(f);
			});
		}
		endClip(g);
		bar(g, right - 3, cy, end, foundScroll, rows * row - (end - cy));
		if (!ticked.isEmpty()) button(g, tr("import.go", ticked.size()), left, bottom - 18, dw, 17, mx, my, true, this::importTicked);
	}

	private void ownList(GuiGraphics g, int mx, int my, int left, int right, int bottom) {
		int cy = heading(g, tr("import.own").getString().toUpperCase(Locale.ROOT), Component.literal("" + own.size()), left, y + HEADER + 8), dw = right - left - 7, row = 27;
		g.fill(left - 7, y + HEADER + 8, left - 6, bottom, 0x22FFFFFF);
		if (own.isEmpty()) g.drawString(font, shorten(tr("import.empty").getString(), dw), left, cy + 2, DIM);
		ownScroll = Mth.clamp(ownScroll, 0, Math.max(0, own.size() * row - (bottom - cy)));
		clip(g, left, cy, right, bottom);
		for (int i = 0; i < own.size(); i++) {
			Own o = own.get(i);
			int ry = cy + i * row - (int) ownScroll;
			if (ry + row < cy || ry > bottom) continue;
			Shapes.box(g, left, ry, dw, row - 3, 5, Theme.tint(0x80292D3C));
			picture(g, o.target, o.style, left + 14, ry + 12);
			boolean ask = (o.target.id + "/" + o.style.id()).equals(deleting);
			g.drawString(font, shorten(o.style.name().getString(), dw - 50), left + 28, ry + 3, WHITE);
			g.drawString(font, ask ? tr("import.sure") : o.target.name(), left + 28, ry + 13, ask ? RED : DIM);
			iconButton(g, CROSS, left + dw - 18, ry + 6, 12, ask ? RED : GREY, tr("delete"), mx, my, () -> delete(o));
		}
		endClip(g);
		bar(g, right - 3, cy, bottom, ownScroll, own.size() * row - (bottom - cy));
	}

	@Override
	void wheel(double mx, double my, double amount) {
		if (mx > x + w * 55 / 100) ownScroll -= amount * 27;
		else if (opened == null) packScroll -= amount * 27;
		else foundScroll -= amount * 27;
	}
}