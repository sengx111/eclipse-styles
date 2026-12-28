package dev.texturestyles;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/** A movable rounded window with its own scale, plus the few controls the menus need. */
abstract class UiScreen extends Screen {
	static final int WHITE = 0xFFF4F5FA, YELLOW = 0xFFFFC933, RED = 0xFFFF6B7A;
	/** Set by the theme. */
	static int ACCENT = 0xFFA98BFF, GREY = 0xFFA9AEBD, DIM = 0xFF747A8C;
	static final int HEADER = 24;
	/** Room above the window for the name of the mod. */
	private static final int TITLE = 32;
	/** Position the player dragged the window to, shared by all menus. */
	private static float movedX, movedY;

	record Hit(int x, int y, int w, int h, Runnable action) {}

	/** One-line text input. */
	static final class Field {
		String text = "";
		final Component hint;
		final Consumer<String> changed;

		Field(Component hint, Consumer<String> changed) {
			this.hint = hint;
			this.changed = changed;
		}
	}

	final Models models = new Models();
	/** Window position and size in menu units. */
	int x, y, w, h;
	private int vw, vh;
	float scale = 1;
	private final List<Hit> hits = new ArrayList<>();
	private int clipTop = Integer.MIN_VALUE, clipBottom = Integer.MAX_VALUE;
	/** Gets the mouse position while the button is held. */
	Consumer<double[]> dragging;
	Field focused;
	/** Set by an action that already made a sound itself. */
	boolean quiet;
	private Component tooltip;

	UiScreen(Component title) {
		super(title);
	}

	static Component tr(String key, Object... args) {
		return Component.translatable("texturestyles." + key, args);
	}

	/** Draws the content of the window. */
	abstract void body(GuiGraphicsExtractor g, int mx, int my);

	/** amount may be a small part of one step, see glide. */
	void wheel(double mx, double my, double amount) {}

	/** False where the wheel switches between things instead of scrolling. */
	boolean glides(double mx, double my) {
		return true;
	}

	/** Steps of the wheel that are still to be scrolled, and where the mouse was. */
	private double rest, restX, restY;
	private long lastFrame;
	private static final double GLIDE_MILLIS = 85;

	/** Spreads the steps of the wheel over several frames. */
	private void glide() {
		long now = System.nanoTime();
		double millis = Math.min(100, (now - lastFrame) / 1e6);
		lastFrame = now;
		if (rest == 0) return;
		double step = Math.abs(rest) < 0.004 ? rest : rest * (1 - Math.exp(-millis / GLIDE_MILLIS));
		rest -= step;
		wheel(restX, restY, step);
	}

	// ---- frame ----

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void removed() {
		models.close();
		Config.save();
		closed = true;
	}

	/** A menu was closed and the models of the game may have to be loaded again. */
	private static boolean closed;

	static boolean closing() {
		return closed;
	}

	static void tick(net.minecraft.client.Minecraft mc) {
		if (closed && mc.gui.overlay() == null) {
			closed = false;
			TextureSwapper.finish();
		}
		QuietReload.tick(mc);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float delta) {
		// No blur and only a little shade: you should see your change in the world right away.
		g.fill(0, 0, width, height, Math.round(0x38 * Math.min(1, (100 - Config.transparency()) / 60)) << 24);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		// The window has its own size and does not grow with the GUI scale of the game.
		int real = Math.max(1, Math.round(minecraft.getWindow().getHeight() / 480F));
		scale = real / (float) minecraft.getWindow().getGuiScale();
		Shapes.pixel = 1F / real;
		vw = (int) (width / scale);
		vh = (int) (height / scale);
		w = Math.min(vw - 12, Math.max(420, (int) (vw * 0.78F)));
		h = Math.min(vh - TITLE - 4, Math.max(260, (int) (vh * 0.78F)));
		float freeX = (vw - w) / 2F, freeY = (vh - h) / 2F;
		movedX = Mth.clamp(movedX, -freeX, freeX);
		movedY = Mth.clamp(movedY, TITLE - freeY, Math.max(TITLE - freeY, freeY));
		x = Math.round(freeX + movedX);
		y = Math.round(freeY + movedY);
		int mx = (int) (mouseX / scale), my = (int) (mouseY / scale);

		Theme.update();
		hits.clear();
		tooltip = null;
		models.beginFrame();
		glide();
		g.pose().pushMatrix();
		g.pose().scale(scale, scale);
		banner(g);
		Shapes.shadow(g, x, y, w, h, 9, 14, 0x70);
		int see = Math.round(255 * (100 - Config.transparency()) / 100) << 24;
		if (Backgrounds.active()) Backgrounds.draw(g, x, y, w, h, 9, see >>> 24);
		else Shapes.box(g, x, y, w, h, 9, see | Theme.tint(0x001B1D29), see | Theme.tint(0x0010111A));
		Shapes.frame(g, x, y, w, h, 9, 0.5F, Theme.tint(0x50B9B4E8));
		if (!Config.locked()) hits.add(new Hit(x, y, w, HEADER, () -> {
			double[] start = {Double.NaN, 0};
			float ox = movedX, oy = movedY;
			dragging = m -> {
				if (Double.isNaN(start[0])) {
					start[0] = m[0];
					start[1] = m[1];
				}
				movedX = ox + (float) (m[0] - start[0]);
				movedY = oy + (float) (m[1] - start[1]);
			};
		}));
		body(g, mx, my);
		if (tooltip != null) {
			g.nextStratum();
			int tw = font.width(tooltip) + 10, tx = Mth.clamp(mx + 8, 2, vw - tw - 2), ty = Math.min(my + 12, vh - 18);
			Shapes.box(g, tx, ty, tw, 15, 4, Theme.tint(0xF60C0D14));
			Shapes.frame(g, tx, ty, tw, 15, 4, 0.5F, Theme.tint(0x70B9B4E8));
			g.text(font, tooltip, tx + 5, ty + 4, WHITE);
		}
		g.pose().popMatrix();
	}

	/** Name of the mod above the window. */
	private void banner(GuiGraphicsExtractor g) {
		Component name = Component.literal("Eclipse Styles").withStyle(s -> s.withFont(Fonts.VANILLA)), by = Component.literal("by sengx & zynkk_").withStyle(s -> s.withFont(Fonts.VANILLA));
		g.pose().pushMatrix();
		g.pose().translate(x + w / 2F, y - TITLE + 2);
		g.pose().scale(2, 2);
		g.text(font, name, -font.width(name) / 2, 0, WHITE);
		g.pose().popMatrix();
		g.text(font, by, x + (w - font.width(by)) / 2, y - 11, 0xFFD0D3DE);
	}

	// ---- controls ----

	/** Strip with all colors of the rainbow. */
	static void hues(GuiGraphicsExtractor g, float hx, float hy, float hw, float hh) {
		Shapes.Mesh m = new Shapes.Mesh();
		for (int i = 0; i < 24; i++) {
			int a = 0xFF000000 | Mth.hsvToRgb(i / 24F, 0.9F, 1), b = 0xFF000000 | Mth.hsvToRgb((i + 1) % 24 / 24F, 0.9F, 1);
			float x0 = hx + hw * i / 24, x1 = hx + hw * (i + 1) / 24;
			m.add(x0, hy, 0, 0, a).add(x0, hy + hh, 0, 0, a).add(x1, hy + hh, 0, 0, b).add(x1, hy, 0, 0, b);
		}
		m.draw(g, null);
	}

	/** Mark on a color strip. pos from 0 to 1. */
	static void mark(GuiGraphicsExtractor g, float hx, float hy, float hw, float hh, float pos) {
		Shapes.box(g, hx + pos * hw - 2, hy - 1.5F, 4, hh + 3, 2, 0xFF14151D);
		Shapes.box(g, hx + pos * hw - 1, hy - 0.5F, 2, hh + 1, 1, WHITE);
	}

	private static final int[] FILTERS = {0xFF2A2A, 0xFF8A1E, 0xFFE93A, 0x2BD44A, 0x2CF0F0, 0x2F6BFF, 0x9A3CFF, 0xFF6AD0, 0xFFFFFF, 0x2A2A32};

	/** One click colors everything: off, ready colors and a strip for all others. */
	void filterRow(GuiGraphicsExtractor g, int fx, int fy, int fw, int labelWidth, int mx, int my, int chosen, java.util.function.IntConsumer set) {
		colorRow(g, "filter", fx, fy, fw, labelWidth, mx, my, chosen, set);
	}

	/** chosen and set use -1 for the button with the cross. */
	void colorRow(GuiGraphicsExtractor g, String key, int fx, int fy, int fw, int labelWidth, int mx, int my, int chosen, java.util.function.IntConsumer set) {
		g.text(font, tr(key), fx, fy, GREY);
		int bx = fx + labelWidth, step = fw < 260 ? 0 : 13;
		boolean off = over(mx, my, bx, fy - 1, 10, 10);
		Shapes.box(g, bx, fy - 1, 10, 10, 3, Theme.tint(off ? 0xD0505672 : 0x90262A3A));
		icon(g, CROSS, bx + 2.5F, fy + 1.5F, chosen < 0 ? WHITE : DIM);
		if (chosen < 0) Shapes.frame(g, bx, fy - 1, 10, 10, 3, 1, WHITE);
		if (off) tip(tr(key + ".off"));
		hit(bx - 1, fy - 2, 12, 12, () -> set.accept(-1));
		bx += 14;
		boolean ready = false;
		if (step > 0) {
			for (int c : FILTERS) {
				boolean on = chosen == c, hover = over(mx, my, bx, fy - 1, 10, 10);
				ready |= on;
				Shapes.box(g, bx, fy - 1, 10, 10, 5, 0xFF000000 | c);
				Shapes.frame(g, bx, fy - 1, 10, 10, 5, on ? 1.5F : 0.5F, on || hover ? WHITE : 0x60FFFFFF);
				hit(bx - 1, fy - 2, 12, 12, () -> set.accept(c));
				bx += step;
			}
			bx += 5;
		}
		int sx = bx, sw = fx + fw - bx - 2;
		hues(g, sx, fy + 1, sw, 6);
		if (chosen >= 0 && !ready) mark(g, sx, fy + 1, sw, 6, java.awt.Color.RGBtoHSB(chosen >> 16 & 255, chosen >> 8 & 255, chosen & 255, null)[0]);
		int[] last = {chosen};
		hit(sx, fy - 2, sw, 12, () -> dragging = m -> {
			int c = Mth.hsvToRgb(Mth.clamp((float) (m[0] - sx) / sw, 0, 0.9999F), 0.85F, 1) & 0xFFFFFF;
			if (c == last[0]) return;
			last[0] = c;
			set.accept(c);
		});
	}

	/** Everything until endClip is only visible and clickable between top and bottom. */
	void clip(GuiGraphicsExtractor g, int left, int top, int right, int bottom) {
		g.enableScissor(left, top, right, bottom);
		clipTop = top;
		clipBottom = bottom;
	}

	void endClip(GuiGraphicsExtractor g) {
		g.disableScissor();
		clipTop = Integer.MIN_VALUE;
		clipBottom = Integer.MAX_VALUE;
	}

	void hit(int hx, int hy, int hw, int hh, Runnable action) {
		int top = Math.max(hy, clipTop), bottom = Math.min(hy + hh, clipBottom);
		if (bottom > top) hits.add(new Hit(hx, top, hw, bottom - top, action));
	}

	boolean over(int mx, int my, int hx, int hy, int hw, int hh) {
		return mx >= hx && mx < hx + hw && my >= Math.max(hy, clipTop) && my < Math.min(hy + hh, clipBottom);
	}

	void tip(Component text) {
		tooltip = text;
	}

	void button(GuiGraphicsExtractor g, Component text, int bx, int by, int bw, int bh, int mx, int my, boolean primary, Runnable action) {
		boolean hover = over(mx, my, bx, by, bw, bh);
		if (primary) Shapes.box(g, bx, by, bw, bh, 4, hover ? Theme.tint(0xFFB79DFF) : Theme.tint(0xFF9A7BF5), hover ? Theme.tint(0xFF9A7BF5) : Theme.tint(0xFF7C5CE0));
		else Shapes.box(g, bx, by, bw, bh, 4, hover ? Theme.tint(0xB04A4F68) : Theme.tint(0x80343849));
		if (!primary) Shapes.frame(g, bx, by, bw, bh, 4, 0.5F, hover ? 0x80FFFFFF : 0x30FFFFFF);
		int color = primary ? Theme.onAccent() : WHITE;
		g.text(font, text, bx + (bw - font.width(text)) / 2, by + (bh - 8) / 2 + 1, color, color == WHITE);
		hit(bx, by, bw, bh, action);
	}

	/** Small square button with a pixel icon. */
	void iconButton(GuiGraphicsExtractor g, String[] icon, int bx, int by, int size, int color, Component text, int mx, int my, Runnable action) {
		boolean hover = over(mx, my, bx, by, size, size);
		Shapes.box(g, bx, by, size, size, 3.5F, hover ? Theme.tint(0xD0505672) : Theme.tint(0x90262A3A));
		icon(g, icon, bx + (size - icon[0].length()) / 2F, by + (size - icon.length) / 2F, color);
		if (hover) tip(text);
		hit(bx, by, size, size, action);
	}

	static final String[] STAR = {"...#...", "...#...", "#######", ".#####.", "..###..", ".##.##.", ".#...#."};
	static final String[] PEN = {".....##", "....###", "...###.", "..###..", ".###...", "###....", "##....."};
	static final String[] PLUS = {"...#...", "...#...", "...#...", "#######", "...#...", "...#...", "...#..."};
	static final String[] CROSS = {"#...#", ".#.#.", "..#..", ".#.#.", "#...#"};
	static final String[] NOTE = {"..#####", "..#...#", "..#...#", "..#...#", "###.###", "###.###"};
	static final String[] CAPE = {".#...#.", "#######", "#######", ".#####.", ".#####.", ".#####.", ".#.#.#."};
	private static final net.minecraft.resources.Identifier LOGO = TextureStyles.id("textures/moon.png");

	/** The moon is the logo of the mod. */
	void logo(GuiGraphicsExtractor g, float lx, float ly, float size, int color) {
		new Shapes.Mesh().add(lx, ly, 0, 0, color).add(lx, ly + size, 0, 1, color).add(lx + size, ly + size, 1, 1, color).add(lx + size, ly, 1, 0, color)
			.draw(g, minecraft.getTextureManager().getTexture(LOGO));
	}
	static final String[] GEAR = {"..#.#..", ".#####.", "###.###", ".#...#.", "###.###", ".#####.", "..#.#.."};
	static final String[] CHECK = {"......#", ".....##", "#...##.", "##.##..", ".###...", "..#...."};
	static final String[] DOWN = {"....#....", "....#....", "....#....", ".#..#..#.", "..#.#.#..", "...###...", "....#....", "#.......#", "#########"};

	static void icon(GuiGraphicsExtractor g, String[] rows, float ix, float iy, int color) {
		Shapes.Mesh m = new Shapes.Mesh();
		for (int r = 0; r < rows.length; r++) {
			for (int c = 0; c < rows[r].length(); c++) {
				if (rows[r].charAt(c) != '#') continue;
				m.add(ix + c, iy + r, 0, 0, color).add(ix + c, iy + r + 1, 0, 0, color).add(ix + c + 1, iy + r + 1, 0, 0, color).add(ix + c + 1, iy + r, 0, 0, color);
			}
		}
		m.draw(g, null);
	}

	void slider(GuiGraphicsExtractor g, Component label, int sx, int sy, int sw, int labelWidth, float value, float min, float max, String text, Consumer<Float> set) {
		int bx = sx + labelWidth, bw = sw - labelWidth - 34;
		g.text(font, label, sx, sy, GREY);
		float pos = bw * Mth.clamp((value - min) / (max - min), 0, 1);
		Shapes.box(g, bx, sy + 2.5F, bw, 3, 1.5F, Theme.tint(0xFF3A3E50));
		if (pos > 1) Shapes.box(g, bx, sy + 2.5F, pos, 3, 1.5F, Theme.tint(0xFF7C5CE0), ACCENT);
		Shapes.box(g, bx + pos - 3, sy + 1, 6, 6, 3, WHITE);
		g.text(font, text, sx + sw - font.width(text), sy, GREY);
		float[] last = {value};
		hit(bx - 3, sy - 2, bw + 6, 12, () -> dragging = m -> {
			float v = Math.round((min + (max - min) * Mth.clamp((float) (m[0] - bx) / bw, 0, 1)) * 20) / 20F;
			if (v == last[0]) return;
			last[0] = v;
			set.accept(v);
		});
	}

	void toggle(GuiGraphicsExtractor g, int tx, int ty, boolean on, Runnable action) {
		Shapes.box(g, tx, ty, 18, 9, 4.5F, on ? Theme.tint(0xFF8E6DF0) : Theme.tint(0xFF3A3E50));
		Shapes.box(g, on ? tx + 10 : tx + 1, ty + 1, 7, 7, 3.5F, on ? Theme.onAccent() : WHITE);
		hit(tx - 2, ty - 2, 22, 13, action);
	}

	void field(GuiGraphicsExtractor g, Field f, int fx, int fy, int fw, int fh) {
		boolean active = focused == f;
		Shapes.box(g, fx, fy, fw, fh, 4, Theme.tint(0xA0090A10));
		Shapes.frame(g, fx, fy, fw, fh, 4, 0.5F, active ? ACCENT : 0x38FFFFFF);
		int ty = fy + (fh - 8) / 2 + 1;
		if (f.text.isEmpty() && !active) g.text(font, f.hint, fx + 6, ty, DIM);
		else {
			String shown = f.text;
			while (font.width(shown) > fw - 16) shown = shown.substring(1);
			g.text(font, shown + (active && System.currentTimeMillis() / 500 % 2 == 0 ? "_" : ""), fx + 6, ty, WHITE);
		}
		hit(fx, fy, fw, fh, () -> focused = f);
	}

	String shorten(String text, int max) {
		return font.width(text) <= max ? text : font.plainSubstrByWidth(text, max - font.width("...")) + "...";
	}

	int heading(GuiGraphicsExtractor g, String text, Component extra, int hx, int hy) {
		Shapes.box(g, hx, hy, 2, 8, 1, ACCENT);
		g.text(font, text, hx + 6, hy, WHITE);
		if (extra != null) g.text(font, extra, hx + 12 + font.width(text), hy, DIM);
		return hy + 14;
	}

	/** Scroll bar at the right edge. */
	static void bar(GuiGraphicsExtractor g, int bx, int top, int bottom, double scroll, int max) {
		if (max <= 0) return;
		int view = bottom - top, len = Math.max(14, view * view / (view + max));
		Shapes.box(g, bx, top + (float) ((view - len) * scroll / max), 3, len, 1.5F, Theme.tint(0x70C9C4F0));
	}

	private static boolean choosing;
	private static org.lwjgl.sdl.SDL_DialogFileCallback dialog;

	/** Asks for a file. patterns look like "*.png". Nothing happens if this screen was closed in the meantime. */
	void chooseFile(java.nio.file.Path start, String what, Consumer<java.nio.file.Path> chosen, String... patterns) {
		if (choosing) return;
		choosing = true;
		// SDL answers later, maybe on another thread. Until then it needs the filter, so that memory is kept.
		StringBuilder endings = new StringBuilder();
		for (String p : patterns) endings.append(endings.isEmpty() ? "" : ";").append(p.substring(p.lastIndexOf('.') + 1));
		var filter = org.lwjgl.sdl.SDL_DialogFileFilter.calloc(1);
		filter.get(0).name(org.lwjgl.system.MemoryUtil.memUTF8(what)).pattern(org.lwjgl.system.MemoryUtil.memUTF8(endings));
		if (dialog != null) dialog.free();
		dialog = org.lwjgl.sdl.SDL_DialogFileCallback.create((data, list, used) -> {
			long first = list == 0 ? 0 : org.lwjgl.system.MemoryUtil.memGetAddress(list);
			String file = first == 0 ? null : org.lwjgl.system.MemoryUtil.memUTF8(first);
			if (list == 0) TextureStyles.LOG.warn("Could not open the file dialog");
			minecraft.execute(() -> {
				choosing = false;
				org.lwjgl.system.MemoryUtil.memFree(filter.get(0).name());
				org.lwjgl.system.MemoryUtil.memFree(filter.get(0).pattern());
				filter.free();
				if (file != null && minecraft.gui.screen() == this) chosen.accept(java.nio.file.Path.of(file));
			});
		});
		org.lwjgl.sdl.SDLDialog.SDL_ShowOpenFileDialog(dialog, 0, minecraft.getWindow().handle(), filter, start.toAbsolutePath() + java.io.File.separator, false);
	}

	// ---- input ----

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
		double mx = e.x() / scale, my = e.y() / scale;
		int pressed = e.button() == InputConstants.MOUSE_BUTTON_LEFT ? 0 : e.button() == InputConstants.MOUSE_BUTTON_RIGHT ? 1 : e.button();
		if (otherButton(mx, my, pressed)) return true;
		if (pressed != 0) return false;
		focused = null;
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit hit = hits.get(i);
			if (mx < hit.x || my < hit.y || mx >= hit.x + hit.w || my >= hit.y + hit.h) continue;
			quiet = false;
			rest = 0;
			hit.action.run();
			if (dragging != null) dragging.accept(new double[]{mx, my});
			else if (!quiet) {
				if (Config.sound(Sounds.Spot.MENU).on) Sounds.play(Sounds.Spot.MENU);
				else minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
			}
			return true;
		}
		return false;
	}

	boolean otherButton(double mx, double my, int button) {
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (dragging == null) return false;
		dragging.accept(new double[]{e.x() / scale, e.y() / scale});
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		dragging = null;
		return super.mouseReleased(e);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double sx, double sy) {
		if (!glides(mx / scale, my / scale)) {
			wheel(mx / scale, my / scale, sy);
			return true;
		}
		// Turning back stops at once.
		if (rest * sy < 0) rest = 0;
		rest += sy;
		restX = mx / scale;
		restY = my / scale;
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		if (focused == null || e.codepoint() < 32 || focused.text.length() >= 40) return false;
		focused.text += Character.toString(e.codepoint());
		focused.changed.accept(focused.text);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (focused != null) {
			if (e.key() == InputConstants.KEY_BACKSPACE && !focused.text.isEmpty()) {
				focused.text = focused.text.substring(0, focused.text.offsetByCodePoints(focused.text.length(), -1));
				focused.changed.accept(focused.text);
				return true;
			}
			if (e.key() == InputConstants.KEY_RETURN) {
				focused = null;
				return true;
			}
		}
		return super.keyPressed(e);
	}
}