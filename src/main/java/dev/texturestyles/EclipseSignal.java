package dev.texturestyles;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.ServerboundClientInformationPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.Player;

/**
 * Tells other players with this mod who uses it and which cosmetics they wear, without a server of our own.
 *
 * <p>Normally with {@link HatCode}, which reaches everybody on the server within a few seconds. Everyone says it once
 * after joining and asks the others to do the same. The server sends the message back to its sender as well, who sees
 * that way whether it was damaged by lag and repeats it then.
 *
 * <p>Servers that do not pass on the hat (older than Minecraft 1.21.4) send nothing back. There the single bit of
 * {@link EclipseTag} is used: it is flipped a few times and the pauses in between are the message, each one a number from 0
 * to 7. Only players nearby see it and it takes about ten seconds.
 *
 * <p>Games stutter, above all while joining. So the pauses are kept by a thread of its own and measured when the packet
 * arrives from the network, not when the game gets around to it.
 */
public final class EclipseSignal {
	/** Milliseconds. */
	private static final int SHORTEST = 300, STEP = 250, SILENT = 2450, SETTLE = 2000, FORGET = 100_000;
	private static final int HELLO = 1000, TRYING_ON = 900, OVER = 1500, ANSWER_AGAIN = 3000, ASK_AGAIN = 20_000, GONE = 60_000, MAX_ASKS = 6;
	private static final int[] REPEAT = {10_000, 20_000, 60_000};
	private static final int MAX_MEMORY = 1000;

	/** What is known about the bit of one player in sight. */
	private static final class Track {
		int entity;
		/** The bit now, and without signals. */
		boolean level, stable;
		long since, changed;
		int seen;
		final List<Long> flips = new ArrayList<>();
	}

	/** What was heard from one player by hat, no matter where they are. */
	private static final class Voice {
		final List<Long> changes = new ArrayList<>();
		boolean read = true;
		/** null = nothing understood yet. */
		Boolean tag;
		long listed;
	}

	private static final Map<UUID, Track> TRACKS = new HashMap<>();
	private static final Map<UUID, Voice> VOICES = new HashMap<>();
	/** Everybody who was understood on this server. */
	private static final Map<UUID, Long> RECEIVED = new HashMap<>();
	/** What players wore when they were last understood, also from earlier days. */
	private static final Path FILE = Styles.DIR.resolve("worn.json"), OLD_FILE = Styles.DIR.resolve("seen.json");
	private static Map<UUID, Long> memory;
	private static final java.util.Set<UUID> NEAR = new java.util.HashSet<>();
	private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread t = new Thread(r, "Eclipse Styles signal");
		t.setDaemon(true);
		return t;
	});
	private static final java.util.Random RANDOM = new java.util.Random();

	private static ClientPacketListener connection;
	private static int ticks;
	private static volatile boolean inverted, sending;
	private static volatile long ended;

	/** Hat: when to speak next, what is wanted, and what was sent and has not come back yet. */
	private static long next = Long.MAX_VALUE, nextAsk;
	private static boolean ask, spoken;
	private static HatCode.Message last, sent;
	private static int tries, asks;
	/** The server passes on hats: null = not known yet. */
	private static Boolean wide;
	private static boolean echo;
	private static long nextSlow = Long.MAX_VALUE;
	private static int stage;

	private EclipseSignal() {}

	/** Packets that know when they arrived. Added by mixin. */
	public interface Stamped {
		long texturestyles$arrived();
	}

	public static long now() {
		return System.nanoTime() / 1_000_000;
	}

	/** True while the bit has to be the opposite of what the moon needs. */
	static boolean inverted() {
		return inverted;
	}

	public static long received(UUID id) {
		Long worn = RECEIVED.get(id);
		if (worn != null) return worn;
		// Shown at once if somebody is known from earlier. Corrected as soon as they are heard.
		Track t = TRACKS.get(id);
		return t != null && t.stable ? memory().getOrDefault(id, 0L) : 0;
	}

	/** Whether somebody said that they want the moon, null = they were not heard yet. */
	static Boolean tag(UUID id) {
		Voice v = VOICES.get(id);
		return v == null ? null : v.tag;
	}

	/** Moon of a player in sight, not disturbed by signals. */
	static boolean moon(Player p) {
		Track t = TRACKS.get(p.getUUID());
		return t == null ? EclipseTag.marked(p) : t.stable;
	}

	private static boolean deaf;

	/** Only for tests: as if the server did not pass on hats. */
	public static void deafen() {
		deaf = true;
		wide = false;
		sent = null;
	}

	static void tick(Minecraft mc) {
		ticks++;
		if (mc.getConnection() != connection) {
			connection = mc.getConnection();
			TRACKS.clear();
			VOICES.clear();
			RECEIVED.clear();
			NEAR.clear();
			spoken = echo = ask = false;
			wide = null;
			sent = last = null;
			next = nextSlow = Long.MAX_VALUE;
			nextAsk = 0;
			tries = asks = 0;
		}
		if (mc.level == null || mc.player == null || connection == null) return;
		long now = now();
		for (Player p : mc.level.players()) if (p != mc.player) listen(p, now);
		TRACKS.values().removeIf(t -> t.seen != ticks);
		NEAR.removeIf(id -> !TRACKS.containsKey(id));
		understand(now);
		speak(mc, now);
	}

	// ---- receiving by hat ----

	/** The server said that the hat of a player was switched. */
	public static void hat(UUID id, long arrived) {
		if (deaf) return;
		Voice v = VOICES.computeIfAbsent(id, k -> new Voice());
		if (!v.changes.isEmpty() && arrived - v.changes.getLast() > OVER) v.changes.clear();
		if (v.changes.size() > 600) v.changes.clear();
		v.changes.add(arrived);
		v.read = false;
		v.listed = now();
	}

	private static boolean own(UUID id) {
		Minecraft mc = Minecraft.getInstance();
		return id.equals(connection.getLocalGameProfile().id()) || mc.player != null && id.equals(mc.player.getUUID());
	}

	private static void understand(long now) {
		for (var e : VOICES.entrySet()) {
			UUID id = e.getKey();
			Voice v = e.getValue();
			boolean own = own(id);
			if (own && !v.changes.isEmpty()) echo = true;
			if (v.changes.isEmpty()) continue;
			long quiet = now - v.changes.getLast();
			if (!v.read && quiet > HatCode.QUIET) {
				v.read = true;
				HatCode.Message m = HatCode.read(v.changes);
				if (m != null) {
					v.changes.clear();
					if (own) {
						if (m.equals(sent)) {
							sent = null;
							tries = 0;
							wide = true;
						}
					} else {
						v.tag = m.tag();
						worn(id, m.worn());
						if (m.ask()) answer(now);
					}
					continue;
				}
			}
			if (quiet > OVER) {
				// Somebody spoke but lag has damaged it.
				if (!own && v.changes.size() >= 12) ask(now);
				v.changes.clear();
			}
		}
		if (ticks % 20 == 0) VOICES.entrySet().removeIf(e -> {
			if (connection.getPlayerInfo(e.getKey()) != null) e.getValue().listed = now;
			if (now - e.getValue().listed < GONE) return false;
			RECEIVED.remove(e.getKey());
			return true;
		});
	}

	private static void answer(long now) {
		// Not all at the same moment, and once is enough for several that ask.
		long at = Math.max(now + 200 + RANDOM.nextInt(1300), ended + ANSWER_AGAIN);
		if (sending || sent != null) at = now + ANSWER_AGAIN;
		next = Math.min(next, at);
	}

	/** Asks everybody to say again what they wear. */
	private static void ask(long now) {
		if (now < nextAsk || asks >= MAX_ASKS || !audible()) return;
		asks++;
		nextAsk = now + ASK_AGAIN;
		ask = true;
		next = Math.min(next, now + 500 + RANDOM.nextInt(1000));
	}

	private static void worn(UUID id, long worn) {
		RECEIVED.put(id, worn);
		Long before = Cosmetics.nothing(worn) ? memory().remove(id) : memory().put(id, worn);
		if ((before == null ? 0 : before) != (Cosmetics.nothing(worn) ? 0 : worn)) saveMemory();
	}

	// ---- receiving by the bit ----

	/** New data of a player was read from a packet. */
	public static void data(Player p, long arrived) {
		if (p == Minecraft.getInstance().player) return;
		Track t = TRACKS.get(p.getUUID());
		if (t != null && t.entity == p.getId()) level(p, t, arrived);
	}

	private static void listen(Player p, long now) {
		UUID id = p.getUUID();
		Track t = TRACKS.get(id);
		if (t == null || t.entity != p.getId()) {
			t = new Track();
			t.entity = p.getId();
			t.level = t.stable = EclipseTag.marked(p);
			t.since = t.changed = now;
			TRACKS.put(id, t);
		}
		t.seen = ticks;
		level(p, t, now);
		if (now - t.changed > SILENT) t.stable = t.level;
		boolean silent = !RECEIVED.containsKey(id);
		// Has the mod but was missed, for example because of lag.
		if (t.stable && silent && now - t.since > 6000 && wide == Boolean.TRUE) ask(now);
		// Somebody in sight for long who never says anything has nothing on any more.
		if (t.stable && now - t.since > FORGET && silent && audible() && memory().remove(id) != null) saveMemory();
		if ((t.stable || !silent) && NEAR.add(id)) {
			// Somebody new. Their world has to load first, so do not start at once.
			stage = 0;
			nextSlow = now + SETTLE + RANDOM.nextInt(800);
		}
	}

	private static void level(Player p, Track t, long at) {
		boolean level = EclipseTag.marked(p);
		if (level == t.level) return;
		if (at - t.changed > SILENT) t.flips.clear();
		t.level = level;
		t.changed = at;
		t.flips.add(at);
		long worn = Code.read(t.flips);
		if (worn < 0) return;
		// Every message ends where it began.
		t.stable = level;
		worn(p.getUUID(), worn);
	}

	// ---- sending ----

	/** False if the player does not want to be noticed at all. */
	private static boolean audible() {
		return Config.eclipseTag() || Config.shareCosmetics();
	}

	private static void speak(Minecraft mc, long now) {
		long worn = Config.shareCosmetics() ? Config.cosmetics() : 0;
		HatCode.Message wanted = new HatCode.Message(Cosmetics.nothing(worn) ? 0 : worn, Config.eclipseTag(), false);
		if (last == null) {
			// Just joined: tell everybody and ask who is here.
			last = wanted;
			ask = true;
			next = now + HELLO;
		} else if (!wanted.equals(last)) {
			// Wait until the player has stopped trying things on.
			last = wanted;
			stage = 0;
			tries = 0;
			next = now + TRYING_ON;
			nextSlow = now + 1500;
		}
		if (sending || !audible() && !spoken) return;
		if (sent != null) {
			// Sent, but not come back the way it was.
			if (now - ended < OVER + 700) return;
			tries++;
			ask |= sent.ask();
			sent = null;
			if (tries >= HatCode.PACE.length) {
				if (!echo) wide = false;
				tries = 0;
			} else next = now;
		}
		if (wide != Boolean.FALSE) {
			if (now < next) return;
			next = Long.MAX_VALUE;
			sent = new HatCode.Message(wanted.worn(), wanted.tag(), ask);
			ask = false;
			spoken = true;
			sendHat(mc, sent, HatCode.PACE[tries]);
			return;
		}
		if (now < nextSlow || now - ended <= SILENT || NEAR.isEmpty()) return;
		nextSlow = now + REPEAT[Math.min(stage++, REPEAT.length - 1)];
		sendSlow(mc, wanted.worn());
	}

	private static ClientInformation hatFlipped(ClientInformation i) {
		return new ClientInformation(i.language(), i.viewDistance(), i.chatVisibility(), i.chatColors(), i.modelCustomisation() ^ PlayerModelPart.HAT.getMask(), i.mainHand(), i.textFilteringEnabled(), i.allowsListing(), i.particleStatus());
	}

	private static void sendHat(Minecraft mc, HatCode.Message m, int pace) {
		ClientPacketListener to = connection;
		ClientInformation normal = mc.options.buildPlayerInformation(), other = hatFlipped(normal);
		int[] groups = HatCode.write(m);
		sending = true;
		for (int i = 0; i < groups.length; i++) {
			int pairs = groups[i];
			boolean end = i == groups.length - 1;
			TIMER.schedule(() -> {
				// After leaving the server the rest is dropped.
				if (to.getConnection().isConnected()) for (int k = 0; k < pairs; k++) {
					to.send(new ServerboundClientInformationPacket(other));
					to.send(new ServerboundClientInformationPacket(normal));
				}
				if (end) finish(mc, to, normal);
			}, (long) i * pace, TimeUnit.MILLISECONDS);
		}
	}

	private static void sendSlow(Minecraft mc, long worn) {
		ClientPacketListener to = connection;
		ClientInformation normal = mc.options.buildPlayerInformation(), other = EclipseTag.flipped(normal);
		int[] digits = Code.write(worn);
		sending = true;
		long at = 0;
		for (int i = 0; i <= digits.length; i++) {
			boolean flip = i % 2 == 0, end = i == digits.length;
			TIMER.schedule(() -> {
				if (to.getConnection().isConnected()) {
					inverted = flip;
					to.send(new ServerboundClientInformationPacket(flip ? other : normal));
				} else inverted = false;
				if (end) finish(mc, to, normal);
			}, at, TimeUnit.MILLISECONDS);
			if (!end) at += SHORTEST + digits[i] * STEP;
		}
	}

	/** The settings may have been changed in the meantime, then the last packet was out of date. */
	private static void finish(Minecraft mc, ClientPacketListener to, ClientInformation normal) {
		ended = now();
		sending = false;
		mc.execute(() -> {
			ClientInformation current = mc.options.buildPlayerInformation();
			if (!sending && to == mc.getConnection() && !current.equals(normal)) to.send(new ServerboundClientInformationPacket(current));
		});
	}

	// ---- the slow message ----

	/**
	 * An odd number of digits that always add up to the same, so the bit ends where it began and every message takes the
	 * same time. All such rows of digits are numbered, and the number consists of the outfit and a check.
	 */
	static final class Code {
		private static final int DIGITS = 17, CHECKS = 16;
		/** How many rows with this many digits have this sum. */
		private static final long[][] ROWS = new long[DIGITS + 1][DIGITS * 7 + 1];
		private static final int SUM;

		static {
			ROWS[0][0] = 1;
			for (int n = 1; n <= DIGITS; n++) for (int sum = 0; sum < ROWS[n].length; sum++) for (int d = 0; d < 8 && d <= sum; d++) ROWS[n][sum] += ROWS[n - 1][sum - d];
			int sum = 0;
			while (ROWS[DIGITS][sum] < HatCode.OUTFITS * CHECKS) sum++;
			SUM = sum;
		}

		private Code() {}

		private static long check(long content) {
			long n = content * 0x9E3779B97F4A7C15L;
			return n >>> 60;
		}

		static int[] write(long worn) {
			long content = HatCode.number(worn), number = content * CHECKS + check(content);
			int left = SUM;
			int[] d = new int[DIGITS];
			for (int i = 0; i < DIGITS; i++) {
				while (number >= ROWS[DIGITS - 1 - i][left - d[i]]) number -= ROWS[DIGITS - 1 - i][left - d[i]++];
				left -= d[i];
			}
			return d;
		}

		/** What the changes since the last silence mean, or -1. */
		static long read(List<Long> flips) {
			if (flips.size() != DIGITS + 1) return -1;
			long number = 0;
			int left = SUM;
			for (int i = 0; i < DIGITS; i++) {
				int d = Math.round((flips.get(i + 1) - flips.get(i) - SHORTEST) / (float) STEP);
				if (d < 0 || d > 7 || d > left) return -1;
				for (int k = 0; k < d; k++) number += ROWS[DIGITS - 1 - i][left - k];
				left -= d;
			}
			if (left != 0) return -1;
			long content = number / CHECKS;
			return number % CHECKS != check(content) || content >= HatCode.OUTFITS ? -1 : HatCode.outfit(content);
		}
	}

	/** Only for tests: null if both kinds of messages arrive as they were sent, otherwise what went wrong. */
	public static String selfTest(java.util.Random random) {
		int lost = 0, wrong = 0, total = 40_000;
		for (int i = 0; i < total; i++) {
			long worn = HatCode.outfit((long) (random.nextDouble() * HatCode.OUTFITS));
			if (HatCode.number(worn) >= HatCode.OUTFITS || Cosmetics.valid(worn) != worn) return "outfit " + worn;
			List<Long> flips = new ArrayList<>();
			long at = 1000;
			flips.add(at + random.nextInt(100));
			for (int d : Code.write(worn)) {
				at += SHORTEST + d * STEP;
				flips.add(at + random.nextInt(100));
			}
			if (Code.read(flips) != worn) return "slow " + Long.toHexString(worn);

			// The server handles packets once per tick, and the network delays them on both ways.
			HatCode.Message m = new HatCode.Message(i % 10 == 0 ? 0 : worn, random.nextBoolean(), random.nextBoolean());
			if (Cosmetics.nothing(m.worn())) m = new HatCode.Message(0, m.tag(), m.ask());
			List<Long> changes = new ArrayList<>();
			int pace = HatCode.PACE[i % 3], phase = random.nextInt(50);
			long before = 0;
			int[] groups = HatCode.write(m);
			for (int g = 0; g < groups.length; g++) for (int k = 0; k < groups[g] * 2; k++) {
				long t = g * pace + random.nextInt(12);
				t = (t + phase + 49) / 50 * 50 + random.nextInt(12);
				// Now and then everything stops for a moment.
				if (random.nextInt(4000) == 0) t += random.nextInt(400);
				before = Math.max(before, t);
				changes.add(before);
			}
			HatCode.Message read = HatCode.read(changes);
			if (read == null) lost++;
			else if (!read.equals(m)) wrong++;
		}
		return lost > total / 10 || wrong > total / 5000 ? "hat: " + lost + " lost, " + wrong + " wrong of " + total : null;
	}

	// ---- memory ----

	private static Map<UUID, Long> memory() {
		if (memory == null) {
			memory = new LinkedHashMap<>();
			boolean old = !Files.isRegularFile(FILE);
			Path file = old ? OLD_FILE : FILE;
			if (Files.isRegularFile(file)) {
				try {
					Map<UUID, Long> m = new Gson().fromJson(Files.readString(file), new TypeToken<Map<UUID, Long>>() {}.getType());
					if (m != null) m.forEach((id, worn) -> {
						if (id != null && worn != null) memory.put(id, Cosmetics.valid(old ? Cosmetics.fromOld(worn.intValue()) : worn));
					});
				} catch (java.io.IOException | RuntimeException e) {
					TextureStyles.LOG.warn("Could not read {}", file, e);
				}
			}
		}
		return memory;
	}

	private static void saveMemory() {
		var i = memory.entrySet().iterator();
		for (int n = memory.size(); n > MAX_MEMORY; n--) {
			i.next();
			i.remove();
		}
		try {
			Files.createDirectories(FILE.getParent());
			Files.writeString(FILE, new Gson().toJson(memory));
		} catch (java.io.IOException e) {
			TextureStyles.LOG.warn("Could not save {}", FILE, e);
		}
	}
}
