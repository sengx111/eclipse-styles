package dev.texturestyles;

import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Overview with one box per module, and the pages behind them. */
public class SettingsScreen extends UiScreen {
	private static final int PAD = 10, GAP = 5, CARD_H = 24;
	private static final int BOX_H = 46, STAGE = 120, CELL = 20;

	public enum Page {
		DESIGN(null, Items.PAINTING), HIT(null, Items.DYE.red()), ITEMS(null, Items.DIAMOND), TAG(null, Items.NAME_TAG), COSMETICS(null, Items.ELYTRA), BACKGROUND(null, Items.GLOW_ITEM_FRAME), SOUNDS(null, Items.NOTE_BLOCK),
		SIZE(ITEMS, Items.NETHERITE_SWORD), POSITION(ITEMS, Items.COMPASS), SHADOWS(ITEMS, Items.TOTEM_OF_UNDYING), DROPPED(ITEMS, Items.GOLDEN_APPLE), FACING(ITEMS, Items.ENDER_EYE);

		/** The page this one is opened from, null = overview. */
		private final Page parent;
		private final ItemStack icon;

		Page(Page parent, Item icon) {
			this.parent = parent;
			this.icon = new ItemStack(icon);
		}

		/** Pages that only have boxes for other pages. */
		private boolean boxes() {
			return this == ITEMS;
		}

		/** Width of the preview at the right, 0 = none. */
		private int stage() {
			return this == HIT ? STAGE : this == SHADOWS || this == FACING ? 130 : this == DROPPED ? 170 : 0;
		}

		private String key() {
			return "settings." + name().toLowerCase(Locale.ROOT);
		}
	}

	/** null = overview */
	private Page page;
	private double scroll;
	private int maxScroll;

	public SettingsScreen() {
		this(null);
	}

	public SettingsScreen(Page page) {
		super(tr("settings"));
		this.page = page;
	}

	public Page page() {
		return page;
	}

	private void open(Page next) {
		if (next == Page.SOUNDS) {
			minecraft.gui.setScreen(new SoundScreen());
			return;
		}
		if (next == Page.SIZE || next == Page.DROPPED) chosen = held().getItem();
		page = next;
		scroll = 0;
	}

	@Override
	public void onClose() {
		if (page != null) open(page.parent);
		else minecraft.gui.setScreen(new StyleScreen());
	}

	@Override
	void body(GuiGraphicsExtractor g, int mx, int my) {
		g.text(font, title, x + PAD, y + 8, WHITE);
		g.text(font, shorten(tr(page == null ? "settings.sub" : page.key()).getString(), w - 40 - font.width(title)), x + PAD + 10 + font.width(title), y + 8, page == null ? DIM : GREY);
		g.fill(x + 1, y + HEADER, x + w - 1, y + HEADER + 1, 0x28FFFFFF);
		int left = x + PAD, room = w - 2 * PAD - 4 - (page == null || page.stage() == 0 ? 0 : page.stage() + 6), top = y + HEADER + 1, bottom = y + h - 26;
		clip(g, x, top, x + w, bottom);
		int cy = top + 8 - (int) scroll;
		int end = page == null || page.boxes() ? overview(g, mx, my, left, room, cy) : switch (page) {
			case DESIGN -> design(g, mx, my, left, room, cy);
			case HIT -> hitColor(g, mx, my, left, room, cy);
			case TAG -> tag(g, left, room, cy);
			case COSMETICS -> cosmetics(g, left, room, cy);
			case BACKGROUND -> background(g, mx, my, left, room, cy);
			case SIZE -> itemSize(g, mx, my, left, room, cy, bottom);
			case POSITION -> position(g, left, room, cy);
			case SHADOWS -> shadows(g, left, room, cy);
			case DROPPED -> dropped(g, mx, my, left, room, cy, bottom);
			default -> facing(g, mx, my, left, room, cy);
		};
		endClip(g);
		maxScroll = Math.max(0, end + (int) scroll - bottom);
		scroll = net.minecraft.util.Mth.clamp(scroll, 0, maxScroll);
		bar(g, x + w - 6, top + 4, bottom - 4, scroll, maxScroll);
		if (page != null && page.stage() > 0) {
			int sw = page.stage(), sx = x + w - PAD - sw - 2, sh = bottom - top - 16;
			if (page == Page.HIT) stage(g, sx, top + 8, sh);
			else scene(g, sx, top + 8, sw, sh);
		}
		g.fill(x + 1, bottom, x + w - 1, bottom + 1, 0x28FFFFFF);
		if (page != null && !page.boxes()) button(g, tr("editor.reset"), left, y + h - 20, 84, 15, mx, my, false, () -> {
			reset();
		});
		button(g, tr("back"), x + w - PAD - 64, y + h - 20, 64, 15, mx, my, true, this::onClose);
	}

	private void reset() {
		switch (page) {
			case DESIGN -> {
				Config.theme(Theme.PURPLE);
				Config.transparency(10);
				Config.boxTransparency(Config.BOXES);
				Config.locked(false);
				Config.sideTabs(false);
			}
			case HIT -> {
				Config.damageTint(false);
				HitColor.set(HitColor.DEFAULT, HitColor.DEFAULT_STRENGTH);
			}
			case TAG -> EclipseTag.set(true);
			case COSMETICS -> {
				Config.showOwnCosmetics(true);
				Config.showOtherCosmetics(true);
				Config.shareCosmetics(true);
			}
			case BACKGROUND -> {
				Config.background("");
				Config.backgroundBlur(0);
			}
			case SIZE -> Config.itemSize(chosen, 1);
			case POSITION -> Config.resetItems((now, normal) -> now.mainX = now.mainY = now.offX = now.offY = 0);
			case SHADOWS -> Config.resetItems((now, normal) -> {
				now.shadow = normal.shadow;
				now.shadowSize = normal.shadowSize;
				now.shadowStrength = normal.shadowStrength;
			});
			case DROPPED -> {
				Config.items().dropSize = 1;
				Config.dropSize(chosen, null);
			}
			default -> Config.items().facing = false;
		}
	}

	private static String percent(float v) {
		return Math.round(v * 100) + "%";
	}

	/** What the player holds, or something else if the hand is empty. */
	private ItemStack held() {
		ItemStack s = minecraft.player == null ? ItemStack.EMPTY : minecraft.player.getMainHandItem();
		return s.isEmpty() ? Page.SHADOWS.icon : s;
	}

	/** Item whose size is being changed. */
	private Item chosen = Items.TOTEM_OF_UNDYING;
	private java.util.List<ItemStack> all, found;
	private ItemStack sample = ItemStack.EMPTY;

	/** The chosen item for the preview. */
	private ItemStack sample() {
		if (sample.getItem() != chosen) sample = new ItemStack(chosen);
		return sample;
	}

	private final Field search = new Field(tr("item.search"), s -> {
		scroll = 0;
		found = null;
	});

	/** Any item of the game with its own size in the hand. */
	private int itemSize(GuiGraphicsExtractor g, int mx, int my, int left, int room, int cy, int bottom) {
		panel(g, left, cy, room, 50);
		float size = Config.itemSize(chosen);
		ItemStack stack = new ItemStack(chosen);
		Shapes.box(g, left + 7, cy + 7, 36, 36, 6, Theme.tint(0x80323648));
		g.pose().pushMatrix();
		g.pose().translate(left + 25, cy + 25);
		// The biggest size just fits into the box.
		float k = 34 / 16F * Math.min(1, size / 3 + 0.12F);
		g.pose().scale(k, k);
		g.item(stack, -8, -8);
		g.pose().popMatrix();
		g.text(font, shorten(stack.getHoverName().getString(), room - 60), left + 52, cy + 11, WHITE);
		slider(g, tr("item.size"), left + 52, cy + 29, room - 62, 40, size, 0.1F, 3, percent(size), v -> Config.itemSize(chosen, v));
		cy += 56;
		return picker(g, mx, my, left, room, cy, bottom, i -> Config.itemSize(i) != 1);
	}

	/** Search field and all items of the game. Changed ones get a dot. */
	private int picker(GuiGraphicsExtractor g, int mx, int my, int left, int room, int cy, int bottom, java.util.function.Predicate<Item> changed) {
		if (all == null) all = net.minecraft.core.registries.BuiltInRegistries.ITEM.stream().filter(i -> i != Items.AIR).map(ItemStack::new).toList();
		if (found == null) {
			String q = search.text.trim().toLowerCase(Locale.ROOT);
			found = q.isEmpty() ? all : all.stream().filter(s -> s.getHoverName().getString().toLowerCase(Locale.ROOT).contains(q)).toList();
		}
		field(g, search, left, cy, room, 15);
		cy += 21;
		int columns = Math.max(1, room / CELL), start = left + (room - columns * CELL) / 2;
		for (int i = 0; i < found.size(); i++) {
			int ix = start + i % columns * CELL, iy = cy + i / columns * CELL;
			if (iy + CELL < y + HEADER || iy > bottom) continue;
			ItemStack s = found.get(i);
			boolean on = s.getItem() == chosen, hover = over(mx, my, ix, iy, CELL, CELL);
			if (on) {
				Shapes.box(g, ix, iy, CELL, CELL, 4, Theme.tint(0x809A7BF5), Theme.tint(0x50604AB0));
				Shapes.frame(g, ix, iy, CELL, CELL, 4, 0.5F, ACCENT);
			} else if (hover) Shapes.box(g, ix, iy, CELL, CELL, 4, 0x40FFFFFF);
			g.item(s, ix + 2, iy + 2);
			if (changed.test(s.getItem())) Shapes.box(g, ix + CELL - 5, iy + 1, 4, 4, 2, 0xFF5BE38A);
			hit(ix, iy, CELL, CELL, () -> chosen = s.getItem());
			if (hover) tip(s.getHoverName());
		}
		if (found.isEmpty()) g.centeredText(font, tr("item.none"), left + room / 2, cy + 12, GREY);
		return cy + Math.max(2, (found.size() + columns - 1) / columns) * CELL + 6;
	}

	private int position(GuiGraphicsExtractor g, int left, int room, int cy) {
		Config.Items c = Config.items();
		cy = hand(g, "main", left, room, cy, c.mainX, c.mainY, v -> c.mainX = v, v -> c.mainY = v);
		cy = hand(g, "off", left, room, cy, c.offX, c.offY, v -> c.offX = v, v -> c.offY = v);
		g.text(font, shorten(tr("item.position.note").getString(), room), left, cy, DIM);
		return cy + 16;
	}

	private int hand(GuiGraphicsExtractor g, String key, int left, int room, int cy, float px, float py, java.util.function.Consumer<Float> setX, java.util.function.Consumer<Float> setY) {
		cy = heading(g, tr("item.hand." + key).getString().toUpperCase(Locale.ROOT), null, left, cy) + 2;
		panel(g, left, cy, room, 39);
		slider(g, tr("item.x"), left + 9, cy + 8, room - 18, 80, px, -100, 100, Math.round(px) + "%", setX);
		slider(g, tr("item.y"), left + 9, cy + 24, room - 18, 80, py, -100, 100, Math.round(py) + "%", setY);
		return cy + 49;
	}

	private int shadows(GuiGraphicsExtractor g, int left, int room, int cy) {
		Config.Items c = Config.items();
		option(g, "item.shadow", left, cy, room, c.shadow, () -> c.shadow = !c.shadow);
		cy += 40;
		panel(g, left, cy, room, 39);
		slider(g, tr("item.shadow.size"), left + 9, cy + 8, room - 18, 62, c.shadowSize, 0.1F, 5, percent(c.shadowSize), v -> c.shadowSize = v);
		slider(g, tr("item.shadow.strength"), left + 9, cy + 24, room - 18, 62, c.shadowStrength, 0, 2.5F, percent(c.shadowStrength), v -> c.shadowStrength = v);
		cy += 45;
		// The game itself can switch all shadows off, then this page cannot do anything.
		if (c.shadow && !minecraft.options.entityShadows().get()) {
			for (var line : font.split(tr("item.shadow.off"), room)) {
				g.text(font, line, left, cy, YELLOW);
				cy += 10;
			}
		}
		return cy + 6;
	}

	private int dropped(GuiGraphicsExtractor g, int mx, int my, int left, int room, int cy, int bottom) {
		Config.Items c = Config.items();
		int label = 62;
		panel(g, left, cy, room, 23);
		slider(g, tr("item.dropped.all"), left + 9, cy + 8, room - 18, label, c.dropSize, 0.2F, 4, percent(c.dropSize), v -> c.dropSize = v);
		cy += 28;
		panel(g, left, cy, room, 40);
		ItemStack stack = new ItemStack(chosen);
		boolean own = Config.ownDropSize(chosen);
		g.item(stack, left + 7, cy + 4);
		g.text(font, shorten(stack.getHoverName().getString(), room - 56), left + 28, cy + 8, WHITE);
		// Back to the size of all others.
		if (own) iconButton(g, CROSS, left + room - 19, cy + 5, 12, WHITE, tr("item.dropped.same"), mx, my, () -> Config.dropSize(chosen, null));
		float size = Config.dropSize(chosen);
		slider(g, tr("item.dropped.one"), left + 9, cy + 26, room - 18, label, size, 0.2F, 4, percent(size), v -> Config.dropSize(chosen, v));
		return picker(g, mx, my, left, room, cy + 46, bottom, Config::ownDropSize);
	}
	private int facing(GuiGraphicsExtractor g, int mx, int my, int left, int room, int cy) {
		for (boolean face : new boolean[]{false, true}) {
			boolean on = Config.items().facing == face, hover = over(mx, my, left, cy, room, 36);
			Shapes.box(g, left, cy, room, 36, 6, Theme.tint(on ? 0x906A54B8 : hover ? 0x90474C66 : 0x70323648), Theme.tint(on ? 0x90352B62 : hover ? 0x902B2F42 : 0x70171923));
			Shapes.frame(g, left, cy, room, 36, 6, on ? 1 : 0.5F, on ? ACCENT : hover ? 0x90FFFFFF : 0x26FFFFFF);
			String key = face ? "item.facing.me" : "item.facing.normal";
			g.text(font, tr(key), left + 9, cy + 8, WHITE);
			g.text(font, shorten(tr(key + ".sub").getString(), room - 18), left + 9, cy + 20, on ? GREY : DIM);
			hit(left, cy, room, 36, () -> Config.items().facing = face);
			cy += 41;
		}
		return cy;
	}

	private void scene(GuiGraphicsExtractor g, int sx, int sy, int sw, int sh) {
		Shapes.box(g, sx, sy, sw, sh, 6, Theme.tint(0x80323648), Theme.tint(0x80171923));
		Shapes.frame(g, sx, sy, sw, sh, 6, 0.5F, 0x30FFFFFF);
		clip(g, sx + 1, sy + 1, sx + sw - 1, sy + sh - 1);
		boolean player = page == Page.DROPPED;
		Previews.scene(g, models, scale, sx + 2, sy + 2, sw - 4, sh - 4, player ? 2 : 1, player, player ? sample() : Page.SHADOWS.icon, player ? 0.6F : 0);
		endClip(g);
	}

	private int cosmetics(GuiGraphicsExtractor g, int left, int room, int cy) {
		option(g, "settings.cosmetics.own", left, cy, room, Config.showOwnCosmetics(), () -> Config.showOwnCosmetics(!Config.showOwnCosmetics()));
		option(g, "settings.cosmetics.others", left, cy + 39, room, Config.showOtherCosmetics(), () -> Config.showOtherCosmetics(!Config.showOtherCosmetics()));
		option(g, "settings.cosmetics.share", left, cy + 78, room, Config.shareCosmetics(), () -> Config.shareCosmetics(!Config.shareCosmetics()));
		cy += 120;
		for (var line : font.split(tr("settings.cosmetics.note"), room)) {
			g.text(font, line, left, cy, DIM);
			cy += 10;
		}
		return cy + 6;
	}

	private java.util.List<Backgrounds.Entry> pictures;
	private String deleting;
	private net.minecraft.network.chat.Component message;

	private void add(java.nio.file.Path file) {
		message = null;
		Backgrounds.add(file, id -> {
			pictures = null;
			if (id == null) message = tr("background.broken");
			else Config.background(id);
		});
	}

	@Override
	public void onFilesDrop(java.util.List<java.nio.file.Path> files) {
		var good = files.stream().filter(Backgrounds::readable).toList();
		if (page != Page.BACKGROUND) open(Page.BACKGROUND);
		if (good.isEmpty()) message = tr("background.broken");
		good.forEach(this::add);
	}

	@Override
	public void removed() {
		super.removed();
		Backgrounds.closeThumbs();
	}

	/** Picture behind the menu. */
	private int background(GuiGraphicsExtractor g, int mx, int my, int left, int room, int cy) {
		if (pictures == null) pictures = Backgrounds.list();
		panel(g, left, cy, room, 23);
		slider(g, tr("background.blur"), left + 9, cy + 8, room - 18, 62, Config.backgroundBlur(), 0, 100, Math.round(Config.backgroundBlur()) + "%", v -> Config.backgroundBlur(Math.round(v)));
		cy += 29;
		g.text(font, shorten((message == null ? tr("background.hint") : message).getString(), room), left, cy, message == null ? DIM : RED);
		cy += 14;
		int columns = Math.max(3, (room + GAP) / (92 + GAP)), n = 0;
		float cw = (room - GAP * (columns - 1)) / (float) columns;
		int ch = Math.round(cw * 9 / 16);
		for (int i = -2; i < pictures.size(); i++) {
			int bx = left + (int) (n % columns * (cw + GAP)), by = cy + n / columns * (ch + GAP), bw = (int) cw;
			n++;
			if (by + ch < y + HEADER || by > y + h) continue;
			boolean hover = over(mx, my, bx, by, bw, ch);
			if (i < 0) {
				boolean add = i == -2, on = !add && Config.background().isEmpty();
				Shapes.box(g, bx, by, bw, ch, 4, Theme.tint(hover ? 0x90474C66 : 0x70323648), Theme.tint(hover ? 0x902B2F42 : 0x70171923));
				Shapes.frame(g, bx, by, bw, ch, 4, on ? 1.5F : 0.5F, on ? ACCENT : hover ? 0x90FFFFFF : 0x40FFFFFF);
				String[] sign = add ? PLUS : CROSS;
				icon(g, sign, bx + (bw - sign[0].length()) / 2F, by + ch / 2F - 10, add ? WHITE : DIM);
				g.centeredText(font, shorten(tr(add ? "background.add" : "background.none").getString(), bw - 4), bx + bw / 2, by + ch / 2 + 3, on || hover ? WHITE : GREY);
				hit(bx, by, bw, ch, add ? () -> chooseFile(java.nio.file.Path.of(System.getProperty("user.home")), "PNG, JPG, GIF, BMP", this::add, "*.png", "*.jpg", "*.jpeg", "*.gif", "*.bmp") : () -> Config.background(""));
				continue;
			}
			Backgrounds.Entry e = pictures.get(i);
			boolean on = Config.background().equals(e.id());
			if (!Backgrounds.thumb(g, e.id(), bx, by, bw, ch)) Shapes.box(g, bx, by, bw, ch, 4, Theme.tint(0x80171923));
			Shapes.frame(g, bx, by, bw, ch, 4, on ? 1.5F : hover ? 1 : 0.5F, on ? ACCENT : hover ? 0xC0FFFFFF : 0x40FFFFFF);
			hit(bx, by, bw, ch, () -> {
				deleting = null;
				Config.background(e.id());
			});
			if (on) {
				Shapes.box(g, bx + 3, by + 3, 12, 11, 3, 0xC0000000);
				icon(g, CHECK, bx + 5.5F, by + 5.5F, WHITE);
			}
			if (hover) tip(e.name());
			if (e.own()) {
				boolean ask = e.id().equals(deleting);
				iconButton(g, CROSS, bx + bw - 15, by + 3, 12, ask ? RED : WHITE, tr(ask ? "import.sure" : "delete"), mx, my, () -> {
					// First click asks, second click deletes.
					if (!ask) {
						deleting = e.id();
						return;
					}
					deleting = null;
					Backgrounds.remove(e);
					pictures = null;
				});
			}
		}
		return cy + (n + columns - 1) / columns * (ch + GAP);
	}

	private int tag(GuiGraphicsExtractor g, int left, int room, int cy) {
		option(g, "settings.tag.display", left, cy, room, Config.eclipseTag(), () -> EclipseTag.set(!Config.eclipseTag()));
		cy += 42;
		if (minecraft.player != null) {
			net.minecraft.network.chat.Component name = net.minecraft.network.chat.Component.literal(minecraft.player.getGameProfile().name());
			if (Config.eclipseTag()) name = EclipseTag.decorate(name);
			int tw = font.width(name) + 12;
			Shapes.box(g, left, cy, tw, 15, 3, 0xA0000000);
			g.text(font, name, left + 6, cy + 4, WHITE);
			cy += 23;
		}
		for (var line : font.split(tr("settings.tag.note"), room)) {
			g.text(font, line, left, cy, DIM);
			cy += 10;
		}
		return cy + 6;
	}

	/** Boxes for all pages below the current one. */
	private int overview(GuiGraphicsExtractor g, int mx, int my, int left, int room, int cy) {
		int bw = (room - GAP) / 2, n = 0;
		for (Page p : Page.values()) {
			if (p.parent != page) continue;
			int bx = left + n % 2 * (bw + GAP), by = cy + n / 2 * (BOX_H + GAP);
			n++;
			boolean hover = over(mx, my, bx, by, bw, BOX_H);
			Shapes.box(g, bx, by, bw, BOX_H, 7, Theme.tint(hover ? 0x90474C66 : 0x70323648), Theme.tint(hover ? 0x902B2F42 : 0x70171923));
			Shapes.frame(g, bx, by, bw, BOX_H, 7, hover ? 1 : 0.5F, hover ? ACCENT : 0x26FFFFFF);
			Shapes.box(g, bx + 8, by + 8, 30, 30, 6, Theme.tint(0x66090A12));
			g.pose().pushMatrix();
			g.pose().translate(bx + 23, by + 23);
			g.pose().scale(1.5F, 1.5F);
			g.item(p.icon, -8, -8);
			g.pose().popMatrix();
			g.text(font, tr(p.key()), bx + 47, by + 13, WHITE);
			g.text(font, shorten(tr(p.key() + ".sub").getString(), bw - 55), bx + 47, by + 26, DIM);
			hit(bx, by, bw, BOX_H, () -> open(p));
		}
		return cy + (n + 1) / 2 * (BOX_H + GAP);
	}

	private int hitColor(GuiGraphicsExtractor g, int mx, int my, int left, int room, int cy) {
		cy = heading(g, tr("settings.hit").getString().toUpperCase(Locale.ROOT), null, left, cy) + 2;
		panel(g, left, cy, room, 39);
		int label = 62, color = Config.hitColor();
		colorRow(g, "hit.color", left + 9, cy + 8, room - 18, label, mx, my, color == HitColor.DEFAULT ? -1 : color, c -> HitColor.set(c < 0 ? HitColor.DEFAULT : c, Config.hitStrength()));
		slider(g, tr("hit.strength"), left + 9, cy + 24, room - 18, label, Config.hitStrength(), 0, 100, Math.round(Config.hitStrength()) + "%", v -> HitColor.set(Config.hitColor(), v));
		cy += 44;
		option(g, "settings.damage", left, cy, room, Config.damageTint(), () -> Config.damageTint(!Config.damageTint()));
		return cy + 40;
	}

	/** The player being hit again and again. */
	private void stage(GuiGraphicsExtractor g, int sx, int sy, int sh) {
		Shapes.box(g, sx, sy, STAGE, sh, 6, Theme.tint(0x80323648), Theme.tint(0x80171923));
		Shapes.frame(g, sx, sy, STAGE, sh, 6, 0.5F, 0x30FFFFFF);
		long now = net.minecraft.util.Util.getMillis();
		Mannequin.draw(g, Mannequin.Armor.current(), Math.round((sx + 2) * scale), Math.round((sy + 4) * scale), Math.round((sx + STAGE - 2) * scale), Math.round((sy + sh - 4) * scale),
			now % 9000 / 9000F * 360, false, now % 1600 < 1000);
	}

	private int design(GuiGraphicsExtractor g, int mx, int my, int left, int room, int cy) {
		cy = heading(g, tr("settings.color").getString().toUpperCase(Locale.ROOT), null, left, cy) + 2;
		Theme[] all = Theme.values();
		int columns = Math.max(3, (room + GAP) / (92 + GAP));
		float cw = (room - GAP * (columns - 1)) / (float) columns;
		for (int i = 0; i < all.length; i++) swatch(g, all[i], left + (int) (i % columns * (cw + GAP)), cy + i / columns * (CARD_H + GAP), (int) cw, mx, my);
		cy += (all.length + columns - 1) / columns * (CARD_H + GAP) + 4;

		panel(g, left, cy, room, 37);
		int label = 100, strip = left + 9 + label, sw = room - 18 - label - 34, stripY = cy + 21;
		java.util.function.Consumer<Float> hue = v -> {
			Config.hue(v);
			Config.theme(Theme.CUSTOM);
		};
		slider(g, tr("settings.hue"), left + 9, cy + 8, room - 18, label, Config.hue(), 0, 360, Math.round(Config.hue()) + "\u00B0", hue::accept);
		// Shows which color is where on the slider above.
		hues(g, strip, stripY, sw, 8);
		mark(g, strip, stripY, sw, 8, Config.hue() / 360);
		hit(strip - 2, stripY - 2, sw + 4, 13, () -> dragging = m -> hue.accept(net.minecraft.util.Mth.clamp((float) (m[0] - strip) / sw, 0, 1) * 360));
		cy += 48;

		cy = heading(g, tr("settings.background").getString().toUpperCase(Locale.ROOT), null, left, cy) + 2;
		panel(g, left, cy, room, 39);
		slider(g, tr("settings.boxes"), left + 9, cy + 24, room - 18, label, Config.boxTransparency(), 0, 100, Math.round(Config.boxTransparency()) + "%", Config::boxTransparency);
		slider(g, tr("settings.transparency"), left + 9, cy + 8, room - 18, label, Config.transparency(), 0, 100, Math.round(Config.transparency()) + "%", Config::transparency);
		cy += 50;

		cy = heading(g, tr("settings.more").getString().toUpperCase(Locale.ROOT), null, left, cy) + 2;
		option(g, "settings.tabs", left, cy, room, Config.sideTabs(), () -> Config.sideTabs(!Config.sideTabs()));
		cy += 39;
		option(g, "settings.lock", left, cy, room, Config.locked(), () -> Config.locked(!Config.locked()));
		return cy + 40;
	}

	private void option(GuiGraphicsExtractor g, String key, int left, int cy, int room, boolean on, Runnable action) {
		panel(g, left, cy, room, 34);
		g.text(font, tr(key), left + 9, cy + 7, WHITE);
		g.text(font, shorten(tr(key + ".sub").getString(), room - 50), left + 9, cy + 19, DIM);
		toggle(g, left + room - 27, cy + 12, on, action);
	}

	@Override
	void wheel(double mx, double my, double amount) {
		scroll = net.minecraft.util.Mth.clamp(scroll - amount * 30, 0, maxScroll);
	}

	private static void panel(GuiGraphicsExtractor g, int px, int py, int pw, int ph) {
		Shapes.box(g, px, py, pw, ph, 6, Theme.tint(0x66090A12));
		Shapes.frame(g, px, py, pw, ph, 6, 0.5F, 0x22FFFFFF);
	}

	private void swatch(GuiGraphicsExtractor g, Theme t, int cx, int cy, int cw, int mx, int my) {
		boolean chosen = t == Theme.current(), hover = over(mx, my, cx, cy, cw, CARD_H);
		Shapes.box(g, cx, cy, cw, CARD_H, 6, Theme.tint(chosen ? 0x906A54B8 : hover ? 0x90474C66 : 0x70323648), Theme.tint(chosen ? 0x90352B62 : hover ? 0x902B2F42 : 0x70171923));
		Shapes.frame(g, cx, cy, cw, CARD_H, 6, chosen ? 1 : 0.5F, chosen ? ACCENT : hover ? 0x90FFFFFF : 0x26FFFFFF);
		Shapes.box(g, cx + 6, cy + 6, 12, 12, 6, t.sample());
		Shapes.frame(g, cx + 6, cy + 6, 12, 12, 6, 0.5F, 0x60FFFFFF);
		g.text(font, shorten(t.title().getString(), cw - 28), cx + 23, cy + 8, chosen || hover ? WHITE : GREY);
		hit(cx, cy, cw, CARD_H, () -> Config.theme(t));
	}
}