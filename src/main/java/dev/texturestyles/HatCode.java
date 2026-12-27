package dev.texturestyles;

import java.util.ArrayList;
import java.util.List;

/**
 * Messages in groups of quick changes of the hat setting. The server tells every change to everybody at once, no matter
 * how far away. Every change is undone right after, so nothing is to be seen.
 *
 * <p>A message starts with a group of 5 pairs of changes (outfit) or 6 pairs (only: I am here). Each group after that has
 * 1 to 4 pairs and is one digit. The last digits are a check.
 */
final class HatCode {
	/** What one message says. tag = moon, ask = everybody please answer. */
	record Message(long worn, boolean tag, boolean ask) {}

	/** Milliseconds between two groups: the first try and slower ones for servers that lag. */
	static final int[] PACE = {150, 200, 300};
	/** No group is over before this much silence. */
	static final int QUIET = 260;
	private static final int FULL = 5, SHORT = 6, FULL_DIGITS = 21, SHORT_DIGITS = 5, KINDS = Cosmetics.COUNT + 1, HEIGHTS = 2 * Cosmetics.HEIGHT + 1;
	private static final int[] LIMITS = {75, 100, 125, 165, 220};
	private static final long FULL_CHECKS = (1L << 2 * FULL_DIGITS) / ((long) KINDS * KINDS * KINDS * KINDS * 2 * HEIGHTS * 4), SHORT_CHECKS = 1 << 2 * SHORT_DIGITS - 2;

	private HatCode() {}

	private static long check(long content, long checks) {
		long n = content * 0x9E3779B97F4A7C15L;
		return Long.remainderUnsigned(n ^ n >>> 29, checks);
	}

	/** Number of pairs in each group. */
	static int[] write(Message m) {
		boolean full = !Cosmetics.nothing(m.worn);
		long flags = (m.tag ? 2 : 0) + (m.ask ? 1 : 0), checks = full ? FULL_CHECKS : SHORT_CHECKS, content = flags;
		if (full) content = number(m.worn) * 4 + flags;
		long number = content * checks + check(content, checks);
		int[] groups = new int[1 + (full ? FULL_DIGITS : SHORT_DIGITS)];
		groups[0] = full ? FULL : SHORT;
		for (int i = 1; i < groups.length; i++) {
			groups[i] = 1 + (int) (number & 3);
			number >>= 2;
		}
		return groups;
	}

	/** All outfits numbered without gaps. */
	static long number(long worn) {
		long n = 0;
		for (Cosmetics.Slot s : Cosmetics.Slot.values()) n = n * KINDS + s.get(worn);
		return (n * 2 + (Cosmetics.square(worn) ? 1 : 0)) * HEIGHTS + Cosmetics.height(worn) + Cosmetics.HEIGHT;
	}

	static final long OUTFITS = (long) KINDS * KINDS * KINDS * KINDS * 2 * HEIGHTS;

	static long outfit(long n) {
		long worn = Cosmetics.withHeight(0, (int) (n % HEIGHTS) - Cosmetics.HEIGHT);
		n /= HEIGHTS;
		worn = Cosmetics.withSquare(worn, n % 2 == 1);
		n /= 2;
		Cosmetics.Slot[] all = Cosmetics.Slot.values();
		for (int i = all.length - 1; i >= 0; i--) {
			worn = all[i].with(worn, (int) (n % KINDS));
			n /= KINDS;
		}
		return worn;
	}

	/** The message that ends with the last change, or null. Lag moves changes, so several ways to form groups are tried. */
	static Message read(List<Long> changes) {
		for (int limit : LIMITS) {
			List<Integer> groups = new ArrayList<>();
			int n = 1;
			for (int i = 1; i < changes.size(); i++) {
				if (changes.get(i) - changes.get(i - 1) >= limit) {
					groups.add(n);
					n = 0;
				}
				n++;
			}
			groups.add(n);
			Message m = read(groups, FULL, FULL_DIGITS, FULL_CHECKS);
			if (m == null) m = read(groups, SHORT, SHORT_DIGITS, SHORT_CHECKS);
			if (m != null) return m;
		}
		return null;
	}

	private static Message read(List<Integer> groups, int start, int digits, long checks) {
		int from = groups.size() - digits - 1;
		if (from < 0 || groups.get(from) != start * 2) return null;
		long number = 0;
		for (int i = digits; i > 0; i--) {
			int n = groups.get(from + i);
			if (n < 2 || n > 8 || n % 2 != 0) return null;
			number = number << 2 | n / 2 - 1;
		}
		long content = number / checks;
		if (number % checks != check(content, checks)) return null;
		if (start == SHORT) return content < 4 ? new Message(0, (content & 2) != 0, (content & 1) != 0) : null;
		return content / 4 < OUTFITS ? new Message(outfit(content / 4), (content & 2) != 0, (content & 1) != 0) : null;
	}
}
