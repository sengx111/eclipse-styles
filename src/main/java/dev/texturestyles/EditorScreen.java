package dev.texturestyles;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import dev.texturestyles.Recolor.Original;
import dev.texturestyles.Style.Img;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** Color correction and pixel painting. The result is saved as an own style. */
public class EditorScreen extends UiScreen {
	private static final int PAD = 10, MAX_UNDO = 50, MAX_SIZE = 64;
	private static final int ALL = -1;

	private enum Tool { PENCIL, ERASER, FILL, PICKER }

	/** One texture. Painted pixels lie on top of the color-corrected picture and are the same in every animation frame. */
	private static final class Layer {
		final Tex tex;
		Img base;
		int frameH;
		byte[] zones;
		int[] paint;
		boolean[] painted;

		Layer(Tex tex, Img base, int frameH) {
			this.tex = tex;
			this.base = base;
			this.frameH = frameH;
			zones = new byte[base.px().length];
			for (int i = 0; i < zones.length; i++) zones[i] = (byte) Recolor.zone(tex, base, frameH, i);
			paint = new int[base.w() * frameH];
			painted = new boolean[paint.length];
		}
	}

	private record Step(int layer, int[] paint, boolean[] painted) {}

	private final Target target;
	private final Style source;
	private final List<Layer> layers = new ArrayList<>();
	private final Deque<Step> undo = new ArrayDeque<>();
	private final Field name;
	private int current;
	private float hue, saturation = 1, brightness = 1, contrast = 1, red = 1, green = 1, blue = 1;
	private int zone = ALL, filter = -1;
	private Tool tool = Tool.PENCIL;
	private int brush = 1;
	private float pickHue = 0.75F, pickSat = 0.6F, pickVal = 1;
	private float zoom = 1, panX, panY;
	private boolean dirty = true;
	private DynamicTexture canvas;
	private final Identifier canvasId = TextureStyles.id("editor_canvas");
	private Models.Skin skin;
	private Component message;
	// Canvas position of the last frame, for the mouse.
	private float cx, cy, cell;
	private int areaX, areaY, areaW, areaH;

	public EditorScreen(Target target, Style source) {
		super(tr("editor.title"));
		this.target = target;
		this.source = source;
		this.name = new Field(tr("editor.name"), s -> {});
		boolean own = source.effect() == Style.Effect.IMAGES;
		name.text = own ? source.name().getString() : Styles.cleanName(tr("editor.default", source.name()).getString());
		for (Tex tex : target.textures) {
			if (tex.extra()) continue;
			Original o = TextureSwapper.base(tex, source);
			if (o == null) continue;
			Img styled = new Img(o.img().w(), o.img().h(), Recolor.apply(tex, o, source, Config.of(target).strength, 1, 0, Config.of(target).filter, Config.of(target).eyesOnly));
			Img small = Recolor.shrink(styled, o.frameH());
			layers.add(new Layer(tex, small, o.frameH() * small.w() / styled.w()));
		}
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(new StyleScreen());
	}

	@Override
	public void removed() {
		super.removed();
		if (canvas != null) minecraft.getTextureManager().release(canvasId);
		if (skin != null) skin.close();
		canvas = null;
		skin = null;
		dirty = true;
	}

	// ---- picture ----

	private int[] render(Layer l, boolean onlyFirstFrame) {
		int frame = l.base.w() * l.frameH;
		int[] out = onlyFirstFrame ? Arrays.copyOf(l.base.px(), frame) : l.base.px().clone();
		for (int i = 0; i < out.length; i++) {
			int p = i % frame;
			if (l.painted[p]) out[i] = l.paint[p];
			else if (out[i] >>> 24 != 0 && (zone == ALL || l.zones[i] == zone)) out[i] = correct(out[i]);
		}
		Recolor.filter(out, filter, 1, i -> !l.painted[i % frame] && (zone == ALL || l.zones[i] == zone));
		return out;
	}

	private int correct(int c) {
		float r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
		if (hue != 0) {
			float[] hsv = java.awt.Color.RGBtoHSB((int) r, (int) g, (int) b, null);
			int t = java.awt.Color.HSBtoRGB(hsv[0] + hue, hsv[1], hsv[2]);
			r = t >> 16 & 255;
			g = t >> 8 & 255;
			b = t & 255;
		}
		float l = r * 0.299F + g * 0.587F + b * 0.114F;
		r = ((l + (r - l) * saturation) * red * brightness - 128) * contrast + 128;
		g = ((l + (g - l) * saturation) * green * brightness - 128) * contrast + 128;
		b = ((l + (b - l) * saturation) * blue * brightness - 128) * contrast + 128;
		return Recolor.pack(c >>> 24, r, g, b);
	}

	private void refresh() {
		dirty = false;
		Layer l = layers.get(current);
		int[] px = render(l, true);
		int lw = l.base.w();
		if (canvas == null || canvas.getPixels().getWidth() != lw || canvas.getPixels().getHeight() != l.frameH) {
			canvas = new DynamicTexture(() -> "Eclipse Styles editor", lw, l.frameH, false);
			minecraft.getTextureManager().register(canvasId, canvas);
		}
		NativeImage img = canvas.getPixels();
		for (int i = 0; i < px.length; i++) img.setPixel(i % lw, i / lw, px[i]);
		canvas.upload();

		if (skin == null) skin = new Models.Skin();
		int[] faces = target.shape == Target.Shape.CUBE ? target.faces : new int[]{0};
		Img[] images = new Img[faces.length];
		for (int i = 0; i < faces.length; i++) {
			for (Layer f : layers) if (f.tex == target.textures.get(faces[i])) {
				int[] face = render(f, true);
				Recolor.grass(f.tex, face, GrassColors.preview(source));
				images[i] = new Img(f.base.w(), f.frameH, face);
			}
		}
		skin.set(images);
	}

	private void change(Runnable r) {
		r.run();
		dirty = true;
	}

	// ---- painting ----

	private int color() {
		return 0xFF000000 | Mth.hsvToRgb(Math.min(pickHue, 0.9999F), pickSat, pickVal);
	}

	private void remember() {
		Layer l = layers.get(current);
		undo.push(new Step(current, l.paint.clone(), l.painted.clone()));
		while (undo.size() > MAX_UNDO) undo.removeLast();
	}

	private void undo() {
		if (undo.isEmpty()) return;
		Step s = undo.pop();
		Layer l = layers.get(s.layer);
		// The resolution may have been changed since then.
		if (s.paint.length == l.paint.length) {
			l.paint = s.paint;
			l.painted = s.painted;
			current = s.layer;
		}
		dirty = true;
	}

	private void paintAt(double mx, double my, boolean first) {
		Layer l = layers.get(current);
		int px = Mth.floor((mx - cx) / cell), py = Mth.floor((my - cy) / cell), lw = l.base.w();
		boolean inside = px >= 0 && py >= 0 && px < lw && py < l.frameH;
		if (tool == Tool.PICKER || tool == Tool.FILL) {
			if (!inside || !first) return;
			int[] now = render(l, true);
			int old = now[py * lw + px];
			if (tool == Tool.PICKER) {
				if (old >>> 24 == 0) return;
				float[] hsv = java.awt.Color.RGBtoHSB(old >> 16 & 255, old >> 8 & 255, old & 255, null);
				pickHue = hsv[0];
				pickSat = hsv[1];
				pickVal = hsv[2];
				tool = Tool.PENCIL;
				return;
			}
			fill(l, now, py * lw + px, old);
		} else {
			int off = (brush - 1) / 2;
			for (int y0 = py - off; y0 < py - off + brush; y0++) {
				for (int x0 = px - off; x0 < px - off + brush; x0++) {
					if (x0 >= 0 && y0 >= 0 && x0 < lw && y0 < l.frameH) set(l, y0 * lw + x0);
				}
			}
		}
		dirty = true;
	}

	private void set(Layer l, int i) {
		l.painted[i] = true;
		l.paint[i] = tool == Tool.ERASER ? 0 : color();
	}

	/** Colors all connected pixels of the same color. */
	private void fill(Layer l, int[] now, int start, int old) {
		int lw = l.base.w();
		boolean[] seen = new boolean[now.length];
		Deque<Integer> todo = new ArrayDeque<>(List.of(start));
		seen[start] = true;
		while (!todo.isEmpty()) {
			int i = todo.pop();
			set(l, i);
			int[] next = {i % lw > 0 ? i - 1 : -1, i % lw < lw - 1 ? i + 1 : -1, i - lw, i + lw};
			for (int n : next) {
				if (n < 0 || n >= now.length || seen[n] || now[n] != old) continue;
				seen[n] = true;
				todo.push(n);
			}
		}
	}

	/** Doubles the resolution so that finer details can be painted. */
	private void finer() {
		Layer l = layers.get(current);
		if (Math.max(l.base.w(), l.frameH) * 2 > (l.tex.kind() == Tex.Kind.ENTITY ? 512 : l.tex.kind() == Tex.Kind.SHIELD ? 256 : MAX_SIZE)) return;
		Layer n = new Layer(l.tex, Recolor.enlarge(l.base, 2), l.frameH * 2);
		int lw = l.base.w();
		for (int i = 0; i < n.paint.length; i++) {
			int from = i / (lw * 2) / 2 * lw + i % (lw * 2) / 2;
			n.paint[i] = l.paint[from];
			n.painted[i] = l.painted[from];
		}
		layers.set(current, n);
		dirty = true;
	}

	private void reset() {
		hue = 0;
		saturation = brightness = contrast = red = green = blue = 1;
		zone = ALL;
		filter = -1;
		remember();
		Arrays.fill(layers.get(current).painted, false);
		dirty = true;
	}

	private void save() {
		Map<String, Img> images = new HashMap<>();
		for (Layer l : layers) images.put(l.tex.file(), new Img(l.base.w(), l.base.h(), render(l, false)));
		for (Tex tex : target.textures) {
			Img extra = tex.extra() ? source.images().get(tex.file()) : null;
			if (extra != null) images.put(tex.file(), extra);
		}
		try {
			// Saving an own style under its old name updates it, everything else becomes a new style.
			boolean same = source.id().equals("own/" + Styles.cleanName(name.text));
			String id = Styles.save(target, name.text, images, source.models(), same);
			Styles.reloadCustom();
			Config.Entry cfg = Config.of(target);
			cfg.style = id;
			// The saved pictures already contain it.
			cfg.filter = -1;
			Config.remember(target, id);
			TextureSwapper.apply(target);
			onClose();
		} catch (Exception e) {
			TextureStyles.LOG.warn("Could not save style", e);
			message = tr("editor.failed");
		}
	}

	// ---- window ----

	@Override
	void body(GuiGraphicsExtractor g, int mx, int my) {
		g.text(font, title, x + PAD, y + 8, WHITE);
		g.text(font, shorten(target.name().getString(), w - 40 - font.width(title)), x + PAD + 10 + font.width(title), y + 8, DIM);
		g.fill(x + 1, y + HEADER, x + w - 1, y + HEADER + 1, 0x28FFFFFF);
		if (layers.isEmpty()) return;
		if (dirty) refresh();
		int side = 190, left = x + PAD, right = x + w - PAD - side - 10;
		tools(g, mx, my, left, y + HEADER + 7);
		canvas(g, mx, my, left, y + HEADER + 28, right, y + h - 48);
		pages(g, mx, my, left, right, y + h - 43);
		sidebar(g, mx, my, x + w - PAD - side, side);

		int by = y + h - 21;
		g.text(font, tr("editor.name"), left, by + 4, GREY);
		int fx = left + font.width(tr("editor.name")) + 6;
		field(g, name, fx, by, Math.min(170, right - fx), 15);
		button(g, tr("editor.save"), x + w - PAD - 74, by, 74, 15, mx, my, true, this::save);
		button(g, tr("cancel"), x + w - PAD - 132, by, 54, 15, mx, my, false, this::onClose);
		if (message != null) g.text(font, message, fx + 176, by + 4, RED);
	}

	private void tools(GuiGraphicsExtractor g, int mx, int my, int left, int ty) {
		int bx = left;
		for (Tool t : Tool.values()) {
			Component text = tr("tool." + t.name().toLowerCase(java.util.Locale.ROOT));
			int bw = font.width(text) + 12;
			button(g, text, bx, ty, bw, 15, mx, my, tool == t, () -> tool = t);
			bx += bw + 4;
		}
		Component size = tr("editor.brush", brush);
		int bw = font.width(size) + 12;
		button(g, size, bx, ty, bw, 15, mx, my, false, () -> brush = brush >= 8 ? 1 : brush * 2);
		bx += bw + 4;
		Layer l = layers.get(current);
		Component res = Component.literal(l.base.w() + "x" + l.frameH);
		bw = font.width(res) + 12;
		button(g, res, bx, ty, bw, 15, mx, my, false, this::finer);
		if (over(mx, my, bx, ty, bw, 15)) tip(tr("editor.finer"));
	}

	private void canvas(GuiGraphicsExtractor g, int mx, int my, int left, int top, int right, int bottom) {
		areaX = left;
		areaY = top;
		areaW = right - left;
		areaH = bottom - top;
		Layer l = layers.get(current);
		int lw = l.base.w();
		cell = Math.min((areaW - 12) / (float) lw, (areaH - 12) / (float) l.frameH) * zoom;
		cx = left + areaW / 2F - lw * cell / 2 + panX;
		cy = top + areaH / 2F - l.frameH * cell / 2 + panY;
		Shapes.box(g, left, top, areaW, areaH, 6, Theme.tint(0x90090A12));
		clip(g, left + 1, top + 1, right - 1, bottom - 1);
		// Checkerboard shows transparent places.
		Shapes.Mesh board = new Shapes.Mesh();
		int step = Math.max(1, lw / 16);
		for (int j = 0; j < l.frameH; j += step) {
			for (int i = 0; i < lw; i += step) {
				rect(board, cx + i * cell, cy + j * cell, step * cell, step * cell, (i + j) / step % 2 == 0 ? 0xFF2A2D3A : 0xFF353949);
			}
		}
		board.draw(g, null);
		Shapes.Mesh pic = new Shapes.Mesh();
		float x1 = cx + lw * cell, y1 = cy + l.frameH * cell;
		pic.add(cx, cy, 0, 0, -1).add(cx, y1, 0, 1, -1).add(x1, y1, 1, 1, -1).add(x1, cy, 1, 0, -1);
		pic.draw(g, canvas);
		if (cell >= 5) {
			Shapes.Mesh grid = new Shapes.Mesh();
			for (int i = 0; i <= lw; i++) rect(grid, cx + i * cell - 0.25F, cy, 0.5F, l.frameH * cell, 0x30FFFFFF);
			for (int j = 0; j <= l.frameH; j++) rect(grid, cx, cy + j * cell - 0.25F, lw * cell, 0.5F, 0x30FFFFFF);
			grid.draw(g, null);
		}
		int px = Mth.floor((mx - cx) / cell), py = Mth.floor((my - cy) / cell);
		if (over(mx, my, left, top, areaW, areaH) && px >= 0 && py >= 0 && px < lw && py < l.frameH) {
			int b = tool == Tool.PENCIL || tool == Tool.ERASER ? brush : 1, off = (b - 1) / 2;
			Shapes.frame(g, cx + (px - off) * cell, cy + (py - off) * cell, b * cell, b * cell, 0, 0.75F, WHITE);
		}
		hit(left, top, areaW, areaH, () -> {
			if (tool != Tool.PICKER) remember();
			boolean[] first = {true};
			dragging = m -> {
				paintAt(m[0], m[1], first[0]);
				first[0] = false;
			};
		});
		endClip(g);
	}

	private static void rect(Shapes.Mesh m, float rx, float ry, float rw, float rh, int color) {
		m.add(rx, ry, 0, 0, color).add(rx, ry + rh, 0, 0, color).add(rx + rw, ry + rh, 0, 0, color).add(rx + rw, ry, 0, 0, color);
	}

	private void page(int step) {
		current = Math.floorMod(current + step, layers.size());
		zoom = 1;
		panX = panY = 0;
		dirty = true;
	}

	private void pages(GuiGraphicsExtractor g, int mx, int my, int left, int right, int py) {
		String file = layers.get(current).tex.file().replace(".png", "").replace('_', ' ');
		if (layers.size() > 1) {
			button(g, Component.literal("<"), left, py, 16, 14, mx, my, false, () -> page(-1));
			button(g, Component.literal(">"), left + 20, py, 16, 14, mx, my, false, () -> page(1));
			g.text(font, shorten(file + "  " + (current + 1) + "/" + layers.size(), right - left - 54 - font.width(tr("editor.undo")) - font.width(tr("editor.reset")) - 28), left + 42, py + 4, GREY);
		}
		Component undoText = tr("editor.undo"), resetText = tr("editor.reset");
		int uw = font.width(undoText) + 12, rw = font.width(resetText) + 12;
		button(g, resetText, right - rw, py, rw, 14, mx, my, false, this::reset);
		button(g, undoText, right - rw - uw - 4, py, uw, 14, mx, my, false, this::undo);
	}

	private void sidebar(GuiGraphicsExtractor g, int mx, int my, int left, int sw) {
		int top = y + HEADER + 7, ph = Math.max(38, Math.min(96, h - 312));
		Shapes.box(g, left, top, sw, ph, 6, Theme.tint(0x70323648), Theme.tint(0x70171923));
		Models.draw(g, target, skin != null && skin.ok ? skin : null, left + sw / 2F, top + ph / 2F, ph * 0.86F, Util.getMillis() % 8000 / 8000F * Mth.TWO_PI, false);
		int sy = top + ph + 9;

		if (target.twoZones()) {
			String[] keys = {"zone.all", "zone.frame", "zone.core"};
			int bw = (sw - 8) / 3;
			for (int i = 0; i < 3; i++) {
				int z = i - 1;
				button(g, tr(keys[i]), left + i * (bw + 4), sy, bw, 13, mx, my, zone == z, () -> change(() -> zone = z));
			}
			sy += 19;
		}
		correction(g, "hue", left, sy, sw, hue, -0.5F, 0.5F, v -> hue = v);
		correction(g, "saturation", left, sy + 13, sw, saturation, 0, 2, v -> saturation = v);
		correction(g, "brightness", left, sy + 26, sw, brightness, 0, 2, v -> brightness = v);
		correction(g, "contrast", left, sy + 39, sw, contrast, 0, 2, v -> contrast = v);
		correction(g, "red", left, sy + 52, sw, red, 0, 2, v -> red = v);
		correction(g, "green", left, sy + 65, sw, green, 0, 2, v -> green = v);
		correction(g, "blue", left, sy + 78, sw, blue, 0, 2, v -> blue = v);
		filterRow(g, left, sy + 92, sw, 62, mx, my, filter, c -> change(() -> filter = c));
		picker(g, left, sy + 109, sw, y + h - 28 - (sy + 109));
	}

	private void correction(GuiGraphicsExtractor g, String key, int sx, int sy, int sw, float value, float min, float max, Consumer<Float> set) {
		String text = key.equals("hue") ? Math.round(value * 360) + "\u00B0" : Math.round(value * 100) + "%";
		slider(g, tr(key), sx, sy, sw, 62, value, min, max, text, v -> change(() -> set.accept(v)));
	}

	/** Color field for the pencil: saturation to the right, brightness up, hue in the strip below. */
	private void picker(GuiGraphicsExtractor g, int px, int py, int pw, int ph) {
		if (ph < 34) return;
		int fw = pw - 34, fh = ph - 14, pure = 0xFF000000 | Mth.hsvToRgb(Math.min(pickHue, 0.9999F), 1, 1);
		Shapes.Mesh m = new Shapes.Mesh();
		m.add(px, py, 0, 0, -1).add(px, py + fh, 0, 0, -1).add(px + fw, py + fh, 0, 0, pure).add(px + fw, py, 0, 0, pure);
		m.add(px, py, 0, 0, 0).add(px, py + fh, 0, 0, 0xFF000000).add(px + fw, py + fh, 0, 0, 0xFF000000).add(px + fw, py, 0, 0, 0);
		m.draw(g, null);
		hues(g, px, py + fh + 5, pw, 8);
		Shapes.frame(g, px + pickSat * fw - 3, py + (1 - pickVal) * fh - 3, 6, 6, 3, 1, WHITE);
		Shapes.frame(g, px + pickHue * pw - 2, py + fh + 4, 4, 10, 2, 1, WHITE);
		Shapes.box(g, px + fw + 6, py, 28, fh, 5, color());
		Shapes.frame(g, px + fw + 6, py, 28, fh, 5, 0.5F, 0x60FFFFFF);
		hit(px, py, fw, fh, () -> dragging = p -> {
			pickSat = Mth.clamp((float) (p[0] - px) / fw, 0, 1);
			pickVal = 1 - Mth.clamp((float) (p[1] - py) / fh, 0, 1);
		});
		hit(px, py + fh + 3, pw, 12, () -> dragging = p -> pickHue = Mth.clamp((float) (p[0] - px) / pw, 0, 1));
	}

	@Override
	void wheel(double mx, double my, double amount) {
		if (mx < areaX || my < areaY || mx >= areaX + areaW || my >= areaY + areaH) return;
		float old = zoom;
		zoom = Mth.clamp(zoom * (amount > 0 ? 1.25F : 0.8F), 1, 12);
		// Keep the pixel under the mouse in place.
		float k = zoom / old, mxRel = (float) mx - areaX - areaW / 2F, myRel = (float) my - areaY - areaH / 2F;
		panX = zoom == 1 ? 0 : mxRel - (mxRel - panX) * k;
		panY = zoom == 1 ? 0 : myRel - (myRel - panY) * k;
	}

	/** Right or middle button moves the canvas. */
	@Override
	boolean otherButton(double mx, double my, int button) {
		if (button == 0 || mx < areaX || my < areaY || mx >= areaX + areaW || my >= areaY + areaH) return false;
		float ox = panX, oy = panY;
		dragging = m -> {
			panX = ox + (float) (m[0] - mx);
			panY = oy + (float) (m[1] - my);
		};
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (focused == null && e.key() == InputConstants.KEY_Z && e.hasControlDown()) {
			undo();
			return true;
		}
		return super.keyPressed(e);
	}
}