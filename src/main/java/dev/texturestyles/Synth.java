package dev.texturestyles;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;

/** Computes all sounds of the mod. No sound files are needed. */
public final class Synth {
	static final int RATE = 44100;
	private static final Map<String, Recipe> ALL = new LinkedHashMap<>();
	private static final Map<String, short[]> DONE = new LinkedHashMap<>();

	private record Recipe(double seconds, Consumer<Synth> notes) {}

	static {
		add("pop", 0.14, s -> s.sweep(0, 320, 1250, 0.05, 38, 1, 0));
		add("plop", 0.2, s -> s.sweep(0, 190, 720, 0.07, 26, 1, 0.1));
		add("bubbles", 0.3, s -> {
			s.sweep(0, 380, 1000, 0.05, 40, 0.8, 0);
			s.sweep(0.07, 520, 1400, 0.05, 40, 1, 0);
			s.sweep(0.15, 700, 1900, 0.05, 40, 0.7, 0);
		});
		add("drop", 0.35, s -> {
			s.sweep(0, 1500, 650, 0.02, 90, 0.5, 0);
			s.sweep(0.03, 620, 1700, 0.09, 20, 1, 0);
		});
		add("tick", 0.06, s -> {
			s.noise(0, 0.9, 0.5, 350, 0.6);
			s.tone(0, 2400, 130, 0.7);
		});
		add("thock", 0.18, s -> {
			s.noise(0, 0.35, 0.05, 160, 1);
			s.sweep(0, 260, 170, 0.04, 34, 1, 0.2);
			s.tone(0, 640, 80, 0.35);
		});
		add("snap", 0.14, s -> {
			s.noise(0, 0.95, 0.6, 75, 1);
			s.tone(0, 1450, 60, 0.6);
		});
		add("marimba", 0.55, s -> {
			s.tone(0, 523.3, 9, 1);
			s.tone(0, 2093, 28, 0.35);
			s.noise(0, 0.3, 0.1, 200, 0.25);
		});
		add("kalimba", 0.7, s -> {
			s.tone(0, 784, 7, 1);
			s.tone(0, 784 * 2.01, 14, 0.25);
			s.tone(0, 784 * 5.4, 35, 0.25);
		});
		add("bell", 0.9, s -> s.bell(0, 988, 1));
		add("chime", 0.95, s -> {
			s.bell(0, 1046.5, 0.8);
			s.bell(0.07, 1318.5, 0.8);
			s.bell(0.14, 1568, 1);
		});
		add("coin", 0.45, s -> {
			s.sweep(0, 988, 988, 1, 22, 0.6, 0.35);
			s.sweep(0.07, 1318.5, 1318.5, 1, 9, 1, 0.35);
		});
		add("glass", 0.6, s -> {
			s.noise(0, 0.98, 0.8, 60, 0.7);
			double[] f = {2130, 3370, 4790, 6250, 2890};
			for (int i = 0; i < f.length; i++) s.tone(i * 0.018, f[i], 11 + i * 3, 0.6);
		});
		add("sparkle", 0.8, s -> {
			double[] f = {2093, 2637, 3136, 2794, 3520, 4186};
			for (int i = 0; i < f.length; i++) s.tone(i * 0.055, f[i], 13, 0.6);
		});
		add("orb", 0.4, s -> {
			s.sweep(0, 1250, 1500, 0.1, 13, 1, 0.1);
			s.sweep(0.05, 1870, 2250, 0.1, 15, 0.5, 0);
		});
		add("power", 0.55, s -> {
			s.sweep(0, 180, 1100, 0.4, 4, 0.8, 0.4);
			s.sweep(0.02, 270, 1650, 0.4, 5, 0.5, 0.2);
			s.bell(0.32, 1568, 0.6);
		});
		add("laser", 0.3, s -> s.sweep(0, 2300, 180, 0.2, 12, 1, 0.35));
		add("whoosh", 0.4, s -> {
			s.noise(0, 0.03, 0.4, 9, 1);
			s.sweep(0, 160, 520, 0.2, 10, 0.35, 0);
		});
		add("bass", 0.5, s -> {
			s.sweep(0, 210, 48, 0.09, 8, 1, 0.15);
			s.noise(0, 0.5, 0.1, 220, 0.4);
		});
		add("boom", 0.95, s -> {
			s.sweep(0, 170, 34, 0.16, 5, 1, 0.3);
			s.noise(0, 0.35, 0.02, 7, 0.9);
			s.noise(0, 0.9, 0.3, 80, 0.5);
		});
	}

	private final double[] out;
	private final Random random = new Random(7);

	private Synth(double seconds) {
		out = new double[(int) (seconds * RATE)];
	}

	private static void add(String name, double seconds, Consumer<Synth> notes) {
		ALL.put(name, new Recipe(seconds, notes));
	}

	public static Iterable<String> names() {
		return ALL.keySet();
	}

	public static boolean exists(String name) {
		return ALL.containsKey(name);
	}

	/** The finished sound as 16-bit mono samples. */
	public static synchronized short[] samples(String name) {
		return DONE.computeIfAbsent(name, n -> {
			Recipe r = ALL.getOrDefault(n, ALL.get("pop"));
			Synth s = new Synth(r.seconds);
			r.notes.accept(s);
			return s.finish();
		});
	}

	private short[] finish() {
		double peak = 1e-9;
		for (double v : out) peak = Math.max(peak, Math.abs(v));
		int fade = Math.min(out.length, RATE / 100);
		short[] pcm = new short[out.length];
		for (int i = 0; i < pcm.length; i++) {
			// The fade avoids a crackle at the end.
			double end = Math.min(1, (out.length - 1 - i) / (double) fade);
			pcm[i] = (short) Math.round(out[i] / peak * end * 0.85 * Short.MAX_VALUE);
		}
		return pcm;
	}

	/** Sine that glides between two pitches. edge adds overtones. */
	private void sweep(double start, double from, double to, double glide, double decay, double gain, double edge) {
		double phase = 0;
		for (int i = (int) (start * RATE), n = 0; i < out.length; i++, n++) {
			double t = n / (double) RATE;
			phase += 2 * Math.PI * from * Math.pow(to / from, Math.min(1, t / glide)) / RATE;
			double wave = Math.sin(phase) + edge * (Math.sin(phase * 2) * 0.6 + Math.sin(phase * 3) * 0.4);
			out[i] += wave * gain * Math.min(1, t / 0.002) * Math.exp(-t * decay);
		}
	}

	private void tone(double start, double freq, double decay, double gain) {
		sweep(start, freq, freq, 1, decay, gain, 0);
	}

	private void bell(double start, double freq, double gain) {
		double[] ratio = {1, 2, 2.76, 5.4}, loud = {1, 0.45, 0.3, 0.15};
		for (int i = 0; i < ratio.length; i++) tone(start, freq * ratio[i], 5 + i * 4, gain * loud[i]);
	}

	/** Noise through a low-pass filter that moves from one brightness (0 to 1) to another. */
	private void noise(double start, double from, double to, double decay, double gain) {
		double low = 0;
		for (int i = (int) (start * RATE), n = 0; i < out.length; i++, n++) {
			double t = n / (double) RATE, k = from + (to - from) * Math.min(1, t / 0.25);
			low += (random.nextDouble() * 2 - 1 - low) * k;
			out[i] += low / Math.sqrt(k) * gain * Math.min(1, t / 0.001) * Math.exp(-t * decay);
		}
	}

	/** Loudness curve from 0 to 1, for the picture on the card. */
	static float[] curve(String name, int bars) {
		short[] pcm = samples(name);
		float[] c = new float[bars];
		for (int i = 0; i < pcm.length; i++) {
			int b = Math.min(bars - 1, (int) ((long) i * bars / pcm.length));
			c[b] = Math.max(c[b], Math.abs(pcm[i]) / (float) Short.MAX_VALUE);
		}
		return Arrays.copyOf(c, bars);
	}
}