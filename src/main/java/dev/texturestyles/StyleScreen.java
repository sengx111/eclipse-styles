package dev.texturestyles;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** Main menu: choose a block at the top or at the left side, then a style. */
public class StyleScreen extends UiScreen {
	private static final int BAR = 38, FOOTER = 24, PAD = 10, GAP = 5, CARD_W = 76, CARD_H = 64, STAGE = 132;
	/** Not clickable on purpose. */
	private static final String DISCORD = "Our Discord https://discord.gg/rG4XBVU86K";
	static Target target = Target.ALL.get(0);

	private final Field search = new Field(tr("search"), s -> {
		scroll = 0;
		filter();
	});
	private enum Source { ALL, PACKS, COLORS, OWN }

	private static Source source = Source.ALL;
	private boolean onlyFavorites;
	private List<Style> styles = List.of();
	private double scroll;
	private int maxScroll;

	public StyleScreen() {
		super(Component.translatable("texturestyles.title"));
	}

	public static StyleScreen forTarget(Target t) {
		target = t;
		return new StyleScreen();
	}

	@Override
	protected void init() {
		Styles.reloadCustom();
		filter();
		counts.clear();
		reveal = true;
	}

	private void filter() {
		String q = search.text.trim().toLowerCase(Locale.ROOT);
		Config.Entry cfg = Config.of(target);
		styles = Styles.forTarget(target).stream()
			.filter(s -> q.isEmpty() || s.name().getString().toLowerCase(Locale.ROOT).contains(q))
			.filter(s -> !Blank.is(target, s) || s.id().equals(cfg.style))
			.filter(s -> !Twins.hidden(target, s) || s.id().equals(cfg.style) || cfg.favorites.contains(s.id()))
			.filter(s -> source == Source.ALL || s.isDefault() || source == sourceOf(s))
			.filter(s -> !onlyFavorites || cfg.favorites.contains(s.id())).toList();
	}

	private static Source sourceOf(Style s) {
		return s.id().startsWith("own/") ? Source.OWN : s.id().startsWith("pack/") || s.id().startsWith("jar/") ? Source.PACKS : Source.COLORS;
	}

	private void open(Target t) {
		target = t;
		scroll = 0;
		filter();
	}

	private void choose(Style s) {
		Config.of(target).style = s.id();
		Config.remember(target, s.id());
		TextureSwapper.choose(target);
	}

	private void colorsChanged() {
		models.invalidate();
		TextureSwapper.apply(target);
	}

	@Override
	void body(GuiGraphicsExtractor g, int mx, int my) {
		fontLoaded = false;
		layout();
		int top = y + HEADER + (side > 0 ? 1 : BAR), bottom = y + h - FOOTER;
		clip(g, x + side, top, x + w, bottom);
		// Whole menu units for the layout, the rest in real pixels, so that nothing jumps or blurs.
		int whole = (int) scroll;
		float rest = Math.round((scroll - whole) / Shapes.pixel) * Shapes.pixel;
		g.pose().pushMatrix();
		g.pose().translate(0, -rest);
		int end = content(g, mx, my, top - whole);
		g.pose().popMatrix();
		endClip(g);
		maxScroll = Math.max(0, end + whole - bottom);
		scroll = Mth.clamp(scroll, 0, maxScroll);
		bar(g, x + w - 6, top + 4, bottom - 4, scroll, maxScroll);
		if (staged()) stage(g, mx, my, x + w - PAD - STAGE - 2, top + 7, STAGE, bottom - top - 14);

		iconButton(g, PLUS, x + PAD, y + 5, 14, WHITE, tr("import"), mx, my, () -> minecraft.gui.setScreen(new ImportScreen()));
		logo(g, x + PAD + 20, y + 6, 12, 0xFFFFFFFF);
		int searchW = w < 490 ? 90 : 120, sx = x + w - PAD - searchW;
		field(g, search, sx, y + 5, searchW, 14);
		int fw = font.width(tr("favorites")) + 22;
		boolean fav = over(mx, my, sx - fw - 5, y + 5, fw, 14);
		Shapes.box(g, sx - fw - 5, y + 5, fw, 14, 4, onlyFavorites ? Theme.tint(0xC07C5CE0) : fav ? Theme.tint(0xB04A4F68) : Theme.tint(0x80343849));
		icon(g, STAR, sx - fw, y + 8.5F, YELLOW);
		int favText = onlyFavorites ? Theme.onAccent() : WHITE;
		g.text(font, tr("favorites"), sx - fw + 11, y + 8, favText, favText == WHITE);
		hit(sx - fw - 5, y + 5, fw, 14, () -> {
			onlyFavorites = !onlyFavorites;
			scroll = 0;
			filter();
		});

		Component settings = tr("settings");
		int gw = font.width(settings) + 22, gx = sx - fw - gw - 10;
		boolean gear = over(mx, my, gx, y + 5, gw, 14);
		Shapes.box(g, gx, y + 5, gw, 14, 4, Theme.tint(gear ? 0xB04A4F68 : 0x80343849));
		icon(g, GEAR, gx + 5, y + 8.5F, ACCENT);
		g.text(font, settings, gx + 16, y + 8, WHITE);
		hit(gx, y + 5, gw, 14, () -> minecraft.gui.setScreen(new SettingsScreen()));

		Component cosmetics = tr("cosmetics");
		int cw = font.width(cosmetics) + 22, cx = gx - cw - 5;
		// Without enough room only the symbol.
		boolean tight = cx < x + PAD + 36;
		if (tight) {
			cw = 17;
			cx = gx - cw - 5;
		}
		boolean cape = over(mx, my, cx, y + 5, cw, 14);
		Shapes.box(g, cx, y + 5, cw, 14, 4, Theme.tint(cape ? 0xB04A4F68 : 0x80343849));
		icon(g, CAPE, cx + 5, y + 8.5F, ACCENT);
		if (!tight) g.text(font, cosmetics, cx + 16, y + 8, WHITE);
		else if (cape) tip(cosmetics);
		hit(cx, y + 5, cw, 14, () -> minecraft.gui.setScreen(new CosmeticsScreen()));
		targets(g, mx, my);
		g.fill(x + 1, top - 1, x + w - 1, top, 0x28FFFFFF);
		if (side > 0) {
			g.fill(x + side, top, x + side + 1, bottom, 0x28FFFFFF);
			bar(g, x + side - 5, top + 4, bottom - 4, tabScroll, maxTabScroll);
		}
		g.fill(x + 1, bottom, x + w - 1, bottom + 1, 0x28FFFFFF);
		g.text(font, shorten(DISCORD, w - 100), x + PAD, bottom + 9, GREY);
		button(g, tr("done"), x + w - PAD - 64, bottom + 5, 64, 15, mx, my, true, this::onClose);
	}

	/** Width of the list with the tabs, 0 if they are at the top. */
	private int side;
	private int perRow, tabW, tabH;
	private float stepX;
	private static final int ROW = 19;
	/** The list at the side can be scrolled. */
	private static double tabScroll;
	private int maxTabScroll;
	/** Scroll the list to the chosen target. */
	private boolean reveal;
	/** Number of styles, only counted for tabs that show it. */
	private final Map<String, Integer> counts = new HashMap<>();
	private Target hovered;
	private long hoveredSince;

	/** Two rows of icons at the top, or a list with names at the side. The order is the same. */
	private void layout() {
		int n = Target.ALL.size();
		if (!Config.sideTabs()) {
			side = 0;
			perRow = (n + 1) / 2;
			stepX = Math.min(20, (w - 2 * PAD) / (float) perRow);
			tabW = (int) Math.min(17, stepX);
			tabH = 17;
			return;
		}
		side = Mth.clamp((int) (w * 0.27F), 112, 136);
		tabW = side - 11;
		tabH = ROW - 1;
		int view = h - HEADER - FOOTER - 9;
		maxTabScroll = Math.max(0, n * ROW - view);
		if (reveal) {
			int row = Target.ALL.indexOf(target) * ROW;
			tabScroll = Mth.clamp(tabScroll, row + ROW * 2 - view, row - ROW);
			reveal = false;
		}
		tabScroll = Mth.clamp(tabScroll, 0, maxTabScroll);
	}

	/** Left and top edge of a tab. */
	private int[] tab(int i) {
		if (side > 0) return new int[]{x + 4, y + HEADER + 5 + i * ROW - (int) tabScroll};
		return new int[]{(int) (x + (w - stepX * perRow) / 2 + i % perRow * stepX), y + HEADER + 1 + i / perRow * 18};
	}

	private boolean overTabs(double mx, double my) {
		return my >= y + HEADER && (side > 0 ? mx >= x && mx < x + side && my < y + h - FOOTER : my < y + HEADER + BAR);
	}

	private int count(Target t) {
		return counts.computeIfAbsent(t.id, k -> (int) Styles.forTarget(t).stream().filter(s -> !Blank.is(t, s) && !Twins.hidden(t, s)).count());
	}

	/** The icons of all targets, at the side with their names. */
	private void targets(GuiGraphicsExtractor g, int mx, int my) {
		boolean list = side > 0;
		int top = y + HEADER + 1, bottom = y + h - FOOTER;
		float rest = list ? Math.round((tabScroll - (int) tabScroll) / Shapes.pixel) * Shapes.pixel : 0;
		if (list) {
			clip(g, x, top, x + side, bottom);
			g.pose().pushMatrix();
			g.pose().translate(0, -rest);
		}
		Target under = null;
		for (int i = 0; i < Target.ALL.size(); i++) {
			Target t = Target.ALL.get(i);
			int ix = tab(i)[0], iy = tab(i)[1];
			if (list && (iy + ROW < top || iy > bottom)) continue;
			boolean hover = over(mx, my, ix, iy, tabW, tabH), chosen = t == target;
			if (hover) under = t;
			if (list) {
				if (chosen || hover) Shapes.box(g, ix, iy, tabW, tabH, 4, chosen ? Theme.tint(0x70555A78) : 0x20FFFFFF);
				if (chosen) Shapes.box(g, ix - 2, iy + 3, 2, tabH - 6, 1, ACCENT);
			} else if (chosen) {
				Shapes.box(g, ix, iy, tabW, tabH, 4, Theme.tint(0x809A7BF5), Theme.tint(0x50604AB0));
				Shapes.frame(g, ix, iy, tabW, tabH, 4, 0.5F, ACCENT);
			} else if (hover) Shapes.box(g, ix, iy, tabW, tabH, 4, 0x40FFFFFF);
			int box = list ? tabH : tabW;
			int px = list ? ix + 4 : ix;
			g.pose().pushMatrix();
			g.pose().translate(px + box / 2F, iy + tabH / 2F);
			float k = (Math.min(box, tabH) - 2) / 16F;
			g.pose().scale(k, k);
			switch (t.id) {
				case "hearts" -> heart(g);
				case "sky" -> skyIcon(g);
				case "fonts" -> {
					g.pose().scale(1.25F, 1.25F);
					g.text(font, FONT_ICON, -font.width(FONT_ICON) / 2, -4, WHITE);
				}
				default -> g.item(t.icon(), -8, -8);
			}
			g.pose().popMatrix();
			if (!Styles.find(t, Config.of(t).style).isDefault()) Shapes.box(g, px + box - 4, iy, 4, 4, 2, 0xFF5BE38A);
			hit(ix, iy, tabW, tabH, () -> open(t));
			if (!list) {
				if (hover) tip(t.name());
				continue;
			}
			// Counting takes a moment, so not for tabs the mouse only passes.
			String number = chosen || hover && t == hovered && Util.getMillis() - hoveredSince > 100 ? Integer.toString(count(t)) : "";
			String name = tr("tab." + t.id).getString();
			int tx = px + box + 5, room = ix + tabW - 5 - tx - (number.isEmpty() ? 0 : font.width(number) + 5);
			String shown = shorten(name, room);
			g.text(font, shown, tx, iy + 5, chosen || hover ? WHITE : GREY);
			g.text(font, number, ix + tabW - 5 - font.width(number), iy + 5, DIM);
			if (hover && !shown.equals(name)) tip(Component.literal(name));
		}
		if (under != hovered) {
			hovered = under;
			hoveredSince = Util.getMillis();
		}
		if (list) {
			g.pose().popMatrix();
			endClip(g);
		}
	}
	private static final Component FONT_ICON = Component.literal("Aa").withStyle(s -> s.withFont(Fonts.VANILLA));

	private static final String[] HEART = {"..##.##..", ".#rr#rr#.", "#rwrrrrr#", "#rrrrrrr#", "#drrrrrd#", ".#drrrd#.", "..#drd#..", "...#d#...", "....#...."};

	/** Pixel heart: # outline, r red, d dark red, w white. */
	private static void heart(GuiGraphicsExtractor g) {
		g.pose().scale(1.6F, 1.6F);
		String[] layer = new String[HEART.length];
		String parts = "#rdw";
		int[] colors = {0xFF000000, 0xFFFF0000, 0xFFBC0000, 0xFFFFFFFF};
		for (int p = 0; p < colors.length; p++) {
			char part = parts.charAt(p);
			for (int i = 0; i < layer.length; i++) {
				StringBuilder row = new StringBuilder();
				for (char c : HEART[i].toCharArray()) row.append(c == part ? '#' : '.');
				layer[i] = row.toString();
			}
			icon(g, layer, -4.5F, -4.5F, colors[p]);
		}
	}
	private static void skyIcon(GuiGraphicsExtractor g) {
		Shapes.box(g, -7.5F, -7.5F, 15, 15, 3, 0xFF3F7BEB, 0xFFA9D4FF);
		Shapes.box(g, 1, -5.5F, 5, 5, 2.5F, 0xFFFFE36B);
		Shapes.box(g, -5.5F, 1, 10, 4, 2, WHITE);
		Shapes.box(g, -3.5F, -1.5F, 5, 5, 2.5F, WHITE);
	}

	/** Targets with a preview of the player at the right. */
	private boolean staged() {
		// The settings need their room, too.
		if (side > 0 && w - side - 2 * PAD - STAGE < 240) return false;
		return target.id.equals("glint") || target.id.equals("shield") || target.isArmor();
	}

	/** The player with enchanted armor and buttons for every kind of armor, or the player holding up the shield. */
	private void stage(GuiGraphicsExtractor g, int mx, int my, int sx, int sy, int sw, int sh) {
		Shapes.box(g, sx, sy, sw, sh, 6, Theme.tint(0x80323648), Theme.tint(0x80171923));
		Shapes.frame(g, sx, sy, sw, sh, 6, 0.5F, 0x30FFFFFF);
		if (target.id.equals("shield")) {
			Mannequin.shield(g, Math.round((sx + 2) * scale), Math.round((sy + 4) * scale), Math.round((sx + sw - 2) * scale), Math.round((sy + sh - 4) * scale), Util.getMillis() % 9000 / 9000F * 360);
			return;
		}
		if (target.isArmor()) {
			Mannequin.armor(g, target.id.equals("netherite_armor") ? Mannequin.Armor.NETHERITE : Mannequin.Armor.DIAMOND, Config.of(target).glow,
				Math.round((sx + 2) * scale), Math.round((sy + 4) * scale), Math.round((sx + sw - 2) * scale), Math.round((sy + sh - 4) * scale), Util.getMillis() % 9000 / 9000F * 360);
			return;
		}
		Mannequin.Armor[] all = Mannequin.Armor.values();
		int by = sy + sh - 22, step = (sw - 8) / all.length;
		for (int i = 0; i < all.length; i++) {
			Mannequin.Armor a = all[i];
			int bx = sx + (sw - step * all.length) / 2 + i * step;
			boolean on = a == Mannequin.Armor.current(), hover = over(mx, my, bx, by, step - 1, 17);
			if (on || hover) Shapes.box(g, bx, by, step - 1, 17, 4, on ? Theme.tint(0x809A7BF5) : 0x40FFFFFF);
			if (on) Shapes.frame(g, bx, by, step - 1, 17, 4, 0.5F, ACCENT);
			g.pose().pushMatrix();
			g.pose().translate(bx + (step - 1) / 2F, by + 8.5F);
			g.pose().scale(0.9F, 0.9F);
			g.item(a.stack(1), -8, -8);
			g.pose().popMatrix();
			hit(bx, by, step - 1, 17, () -> {
				Config.glintArmor(a.name().toLowerCase(Locale.ROOT));
				models.invalidate();
			});
			if (hover) tip(tr("armor." + a.name().toLowerCase(Locale.ROOT)));
		}
		float turn = Util.getMillis() % 9000 / 9000F * 360;
		Mannequin.draw(g, Mannequin.Armor.current(), Math.round((sx + 2) * scale), Math.round((sy + 4) * scale), Math.round((sx + sw - 2) * scale), Math.round((by - 3) * scale), turn);
	}

	/** Draws the scrolling part and returns the y position below it. */
	private int content(GuiGraphicsExtractor g, int mx, int my, int cy) {
		int left = x + side + PAD, room = w - side - 2 * PAD - 4 - (staged() ? STAGE + 6 : 0), columns = Math.max(2, (room + GAP) / (CARD_W + GAP));
		float cw = (room - GAP * (columns - 1)) / (float) columns;

		Source[] sources = Source.values();
		int bx = left + room;
		for (int i = sources.length - 1; i >= 0; i--) {
			Source s = sources[i];
			Component name = tr("source." + (s == Source.COLORS && target.shape == Target.Shape.FONT ? "computer" : s.name().toLowerCase(Locale.ROOT)));
			int bw = font.width(name) + 12;
			bx -= bw;
			button(g, name, bx, cy + 5, bw, 13, mx, my, s == source, () -> {
				source = s;
				scroll = 0;
				filter();
			});
			bx -= 4;
		}
		if (left + 24 + font.width(target.name()) + font.width(tr("count", styles.size())) > bx) cy += 17; // narrow: buttons get their own line
		cy = heading(g, target.name().getString().toUpperCase(Locale.ROOT), tr("count", styles.size()), left, cy + 8) + 4;
		if (target.shape != Target.Shape.FONT) cy = settings(g, left, cy, room, mx, my) + 10;
		List<Style> recent = Config.of(target).recent.stream().map(id -> Styles.find(target, id)).filter(s -> !Blank.is(target, s) || s.id().equals(Config.of(target).style)).distinct().limit(columns).toList();
		if (!recent.isEmpty()) {
			boolean show = Config.showRecent();
			Component toggle = tr(show ? "hide" : "show");
			int tw = font.width(toggle), tx = left + room - tw;
			g.text(font, toggle, tx, cy, over(mx, my, tx, cy, tw, 10) ? WHITE : DIM);
			hit(tx, cy, tw, 10, () -> Config.showRecent(!show));
			cy = heading(g, tr("recent").getString(), null, left, cy);
			if (show) {
				for (int i = 0; i < recent.size(); i++) card(g, recent.get(i), left + (int) (i * (cw + GAP)), cy, (int) cw, mx, my);
				cy += CARD_H + 8;
			}
			// Clear end of the recent ones.
			g.fill(left, cy + 4, left + room, cy + 5, 0x30FFFFFF);
			cy = heading(g, tr("all").getString(), null, left, cy + 14);
		}
		if (styles.isEmpty()) {
			g.centeredText(font, tr("empty"), left + room / 2, cy + 12, GREY);
			return cy + 34;
		}
		for (int i = 0; i < styles.size(); i++) {
			int row = cy + i / columns * (CARD_H + GAP);
			if (row + CARD_H > y && row < y + h) card(g, styles.get(i), left + (int) (i % columns * (cw + GAP)), row, (int) cw, mx, my);
		}
		// Prepare the next rows, so that scrolling does not show empty cards.
		if (target.shape != Target.Shape.FONT && !target.id.equals("glint")) {
			for (int i = 0; i < styles.size(); i++) {
				int row = cy + i / columns * (CARD_H + GAP);
				if (row >= y + h && row < y + h + 3 * CARD_H || row + CARD_H <= y && row > y - 2 * CARD_H) models.get(target, styles.get(i), false);
			}
		}
		return cy + (styles.size() + columns - 1) / columns * (CARD_H + GAP) + 4;
	}

	private static String percent(float v) {
		return Math.round(v * 100) + "%";
	}

	private int settings(GuiGraphicsExtractor g, int left, int sy, int room, int mx, int my) {
		boolean glow = target.canGlow(), size = target.canResize(), sky = target.shape == Target.Shape.SKY, eyes = target.hasEyes();
		// Little room: everything gets a line of its own.
		boolean narrow = room < 300;
		int height = 38 + (glow ? 15 : 0) + (size ? 15 : 0) + (sky || eyes ? 15 : 0) + (narrow ? glow ? 30 : 15 : 0), half = room / 2, a = left + 9, b = narrow ? a : left + half + 6, sw = narrow ? room - 18 : half - 15, lw = 80;
		Config.Entry cfg = Config.of(target);
		Shapes.box(g, left, sy, room, height, 6, Theme.tint(0x66090A12));
		Shapes.frame(g, left, sy, room, height, 6, 0.5F, 0x22FFFFFF);
		int cy = sy + 7;
		slider(g, tr("strength"), a, cy, sw, lw, cfg.strength, 0, 1, percent(cfg.strength), v -> {
			cfg.strength = v;
			colorsChanged();
		});
		if (narrow) cy += 15;
		slider(g, tr("brightness"), b, cy, sw, lw, cfg.brightness, sky ? 0.1F : 0.5F, 2, percent(cfg.brightness), v -> {
			cfg.brightness = v;
			colorsChanged();
		});
		cy += 16;
		filterRow(g, a, cy, room - 18, lw, mx, my, cfg.filter, c -> {
			cfg.filter = c;
			colorsChanged();
		});
		cy += 15;
		if (eyes) {
			g.text(font, shorten(tr("filter.eyes").getString(), sw - 24), a, cy, GREY);
			toggle(g, a + sw - 18, cy - 1, cfg.eyesOnly, () -> {
				cfg.eyesOnly = !cfg.eyesOnly;
				colorsChanged();
			});
			cy += 15;
		}
		if (size) {
			slider(g, tr("size"), a, cy, sw, lw, cfg.handSize, 0.3F, 2, percent(cfg.handSize), v -> cfg.handSize = v);
			cy += 15;
		}
		if (glow) {
			g.text(font, shorten(tr(target.isArmor() ? "glow.trims" : "glow." + target.id).getString(), sw - 24), a, cy, GREY);
			toggle(g, a + sw - 18, cy - 1, cfg.glow, () -> {
				cfg.glow = !cfg.glow;
				colorsChanged();
			});
			if (narrow) cy += 15;
			slider(g, tr("glow.strength"), b, cy, sw, lw, cfg.glowStrength, 0, 2, percent(cfg.glowStrength), v -> {
				cfg.glowStrength = v;
				colorsChanged();
			});
		}
		if (sky) {
			g.text(font, tr("sky.sun"), a, cy, GREY);
			toggle(g, a + sw - 18, cy - 1, Config.skySun(), () -> Config.skySun(!Config.skySun()));
		}
		return sy + height;
	}

	/** Example text in the font of the style. Loading a font takes a moment, so only one per frame. */
	private void sample(GuiGraphicsExtractor g, Style s, int cx, int cy, int cw) {
		if (!Fonts.ready(s)) {
			if (fontLoaded) return;
			fontLoaded = true;
		}
		var look = Fonts.preview(s);
		if (look == null) return;
		Component big = Component.literal("AaBb").withStyle(x -> x.withFont(look)), small = Component.literal("Hello 123!").withStyle(x -> x.withFont(look));
		float k = Math.min(2, (cw - 10) / (float) Math.max(1, font.width(big)));
		g.pose().pushMatrix();
		g.pose().translate(cx + cw / 2F, cy + 19);
		g.pose().scale(k, k);
		g.text(font, big, -font.width(big) / 2, 0, WHITE);
		g.pose().popMatrix();
		k = Math.min(1, (cw - 6) / (float) Math.max(1, font.width(small)));
		g.pose().pushMatrix();
		g.pose().translate(cx + cw / 2F, cy + 42);
		g.pose().scale(k, k);
		g.text(font, small, -font.width(small) / 2, 0, GREY);
		g.pose().popMatrix();
	}

	private boolean fontLoaded;
	private void card(GuiGraphicsExtractor g, Style s, int cx, int cy, int cw, int mx, int my) {
		Config.Entry cfg = Config.of(target);
		boolean hover = over(mx, my, cx, cy, cw, CARD_H), selected = Styles.find(target, cfg.style).id().equals(s.id());
		Shapes.box(g, cx, cy, cw, CARD_H, 6, Theme.card(selected ? 0x906A54B8 : hover ? 0x90474C66 : 0x70323648), Theme.card(selected ? 0x90352B62 : hover ? 0x902B2F42 : 0x70171923));
		Shapes.frame(g, cx, cy, cw, CARD_H, 6, selected ? 1 : 0.5F, selected ? ACCENT : hover ? 0x90FFFFFF : 0x26FFFFFF);
		hit(cx, cy, cw, CARD_H, () -> choose(s));

		float mid = cx + cw / 2F, my0 = cy + 32;
		boolean crystal = target.shape == Target.Shape.CRYSTAL;
		// Crystals always turn, blocks only under the mouse.
		float turn = crystal || hover ? Util.getMillis() % 8000 / 8000F * Mth.TWO_PI : 0;
		float phase = hover ? Util.getMillis() % 14000 / 14000F : 0;
		boolean sky = target.shape == Target.Shape.SKY;
		Models.Skin skin = target.shape == Target.Shape.FONT ? null : sky ? models.moving(target, s, phase) : models.get(target, s, false);
		if (skin != null && crystal && cfg.glow) Shapes.light(g, mid, my0, 34, skin.glow, Math.min(0.9F, 0.45F * cfg.glowStrength));
		if (sky && skin != null) {
			float x0 = cx + 3, x1 = cx + cw - 3, y0 = cy + 3, y1 = cy + CARD_H - 3, cut = Math.max(0, (1 - (x1 - x0) / (y1 - y0) * Sky.VIEW_H / Sky.VIEW_W) / 2), cutV = Math.max(0, (1 - (y1 - y0) / (x1 - x0) * Sky.VIEW_W / Sky.VIEW_H) / 2);
			new Shapes.Mesh().add(x0, y0, cut, cutV, -1).add(x0, y1, cut, 1 - cutV, -1).add(x1, y1, 1 - cut, 1 - cutV, -1).add(x1, y0, 1 - cut, cutV, -1).draw(g, skin.texture);
			Shapes.frame(g, x0, y0, x1 - x0, y1 - y0, 0, 0.5F, 0x40FFFFFF);
		} else if (target.shape == Target.Shape.FONT) sample(g, s, cx, cy, cw);
		else Models.draw(g, target, skin, mid, my0, 52, turn, false);
		if (crystal) {
			Shapes.box(g, cx + cw - 19, cy + 43, 15, 15, 3.5F, Theme.tint(0xB00C0D14));
			Models.draw(g, target, models.get(target, s, true), cx + cw - 11.5F, cy + 50.5F, 15, 0, true);
		}

		int left = cx + 5;
		if (selected) {
			icon(g, CHECK, left, cy + 6, WHITE);
			left += 11;
		}
		if (sourceOf(s) == Source.OWN) {
			Component badge = tr("own");
			int tw = font.width(badge) + 6;
			Shapes.box(g, left - 1, cy + 4, tw, 11, 3, 0xC03C6FA8);
			g.text(font, badge, left + 2, cy + 6, WHITE);
		}
		boolean favorite = cfg.favorites.contains(s.id());
		if (hover || favorite) {
			iconButton(g, STAR, cx + cw - 16, cy + 4, 12, favorite ? YELLOW : GREY, tr("favorite"), mx, my, () -> {
				if (!cfg.favorites.remove(s.id())) cfg.favorites.add(s.id());
				filter();
			});
		}
		if (hover && target.canEdit()) iconButton(g, PEN, cx + cw - 30, cy + 4, 12, WHITE, tr("edit"), mx, my, () -> minecraft.gui.setScreen(new EditorScreen(target, s)));
	}

	@Override
	boolean glides(double mx, double my) {
		return side > 0 || !overTabs(mx, my);
	}

	@Override
	void wheel(double mx, double my, double amount) {
		if (side > 0 && overTabs(mx, my)) tabScroll = Mth.clamp(tabScroll - amount * 2 * ROW, 0, maxTabScroll);
		else if (overTabs(mx, my)) {
			open(Target.ALL.get(Math.floorMod(Target.ALL.indexOf(target) - (int) Math.signum(amount), Target.ALL.size())));
		} else {
			scroll = Mth.clamp(scroll - amount * 36, 0, maxScroll);
		}
	}
}