package dev.texturestyles;

import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.ClientAsset;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * Capes, bandanas, halos and wings. What somebody wears is one number: seven bits for each slot, 0 = nothing, then one bit
 * for square halos and five for their height.
 */
public final class Cosmetics {
	public enum Slot {
		CAPE("cape"), BANDANA("band"), HALO("halo"), WINGS("wing");

		private final String file;

		Slot(String file) {
			this.file = file;
		}

		public int get(long worn) {
			return (int) (worn >> ordinal() * 7 & 127);
		}

		public long with(long worn, int design) {
			return worn & ~(127L << ordinal() * 7) | (long) design << ordinal() * 7;
		}

		Component title() {
			return UiScreen.tr("cosmetics." + name().toLowerCase(Locale.ROOT));
		}
	}

	private static final long DESIGN_BITS = (1L << 28) - 1, SQUARE = 1L << 28;
	/** Halos can be moved this many steps up and down. */
	static final int HEIGHT = 10;

	/** True if no slot is used. */
	static boolean nothing(long worn) {
		return (worn & DESIGN_BITS) == 0;
	}

	public static boolean square(long worn) {
		return (worn & SQUARE) != 0;
	}

	static long withSquare(long worn, boolean on) {
		return on ? worn | SQUARE : worn & ~SQUARE;
	}

	/** Steps above the normal height, or below if negative. */
	public static int height(long worn) {
		int n = (int) (worn >> 29 & 31);
		return n <= HEIGHT ? n : HEIGHT - n;
	}

	static long withHeight(long worn, int steps) {
		return worn & ~(31L << 29) | (long) (steps >= 0 ? steps : HEIGHT - steps) << 29;
	}

	/** The same height in pixels of the skin. There is less room below, because of the head. */
	static float lift(long worn) {
		int h = height(worn);
		return h < 0 ? h * 0.38F : h * 0.8F;
	}

	/** Form of a halo. */
	enum Form { RING, CRESCENT, CROWN, ORBIT, DOUBLE, SPIKES, WAVE, BEADS, BROKEN, PETALS, THIN }

	/** light = color of the shine around the halo. */
	private record Design(String id, int light, Form form) {}

	/** Written by tools/PaintCosmetics. Their order must never change, because other players are told the number. */
	private static final java.util.List<Design> DESIGNS = read();
	static final int COUNT = DESIGNS.size();
	/** Small pictures of all capes, ten in a row. */
	static final Identifier CAPES_SMALL = TextureStyles.id("cos/capes.png");
	private static final Identifier[][] TEXTURES = new Identifier[Slot.values().length][COUNT];
	private static final ClientAsset.Texture[] CAPES = new ClientAsset.Texture[COUNT];
	/** The wings keep their own look instead of showing a piece of the cape. */
	private static final ClientAsset.Texture WINGS;

	static {
		for (Slot s : Slot.values()) for (int i = 0; i < COUNT; i++) TEXTURES[s.ordinal()][i] = TextureStyles.id("cos/" + s.file + "_" + DESIGNS.get(i).id + ".png");
		for (int i = 0; i < COUNT; i++) CAPES[i] = new ClientAsset.ResourceTexture(TEXTURES[0][i], TEXTURES[0][i]);
		Identifier wings = Identifier.withDefaultNamespace("textures/entity/equipment/wings/elytra.png");
		WINGS = new ClientAsset.ResourceTexture(wings, wings);
	}

	private static java.util.List<Design> read() {
		try (var in = Cosmetics.class.getResourceAsStream("/assets/texturestyles/cos/designs.txt")) {
			return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).lines().filter(l -> !l.isBlank()).map(l -> {
				String[] p = l.split(" ");
				return new Design(p[0], Integer.parseInt(p[1], 16), Form.valueOf(p[2].toUpperCase(Locale.ROOT)));
			}).toList();
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	/** From the form with four bits that older versions used. */
	static int fromOld(int worn) {
		return worn & 15 | (worn >> 4 & 15) << 7 | (worn >> 8 & 15) << 14;
	}

	static Form form(int design) {
		return DESIGNS.get(design - 1).form;
	}

	/** Added to the state of players by mixin. */
	public interface Wearer {
		long texturestyles$worn();

		void texturestyles$worn(long worn);
	}

	private Cosmetics() {}

	/** Without designs that do not exist. */
	static long valid(long worn) {
		for (Slot s : Slot.values()) if (s.get(worn) > COUNT) worn = s.with(worn, 0);
		return withHeight(worn & (DESIGN_BITS | SQUARE), Math.clamp(height(worn), -HEIGHT, HEIGHT));
	}

	static Identifier texture(Slot slot, int design) {
		return TEXTURES[slot.ordinal()][design - 1];
	}

	static int light(int design) {
		return DESIGNS.get(design - 1).light;
	}

	static Component name(int design) {
		return UiScreen.tr(design == 0 ? "cosmetics.none" : "cosmetics.design." + DESIGNS.get(design - 1).id);
	}

	/** Only for tests: designs without picture or name. */
	public static java.util.List<String> missing(Slot slot) {
		var resources = Minecraft.getInstance().getResourceManager();
		return java.util.stream.IntStream.rangeClosed(1, COUNT).filter(i -> resources.getResource(texture(slot, i)).isEmpty() || name(i).getString().startsWith("texturestyles.")).mapToObj(i -> DESIGNS.get(i - 1).id).toList();
	}

	/** What this player should be seen with. */
	public static long of(Avatar a) {
		Minecraft mc = Minecraft.getInstance();
		if (a == mc.player) return Config.showOwnCosmetics() ? Config.cosmetics() : 0;
		if (!Config.showOtherCosmetics()) return 0;
		UUID id = a.getUUID();
		return EclipseSignal.received(id);
	}

	/** Puts cosmetics on a player that is about to be drawn. */
	public static void dress(AvatarRenderState s, long worn) {
		((Wearer) s).texturestyles$worn(worn);
		// The name floats above the halo instead of behind it.
		if (Slot.HALO.get(worn) > 0 && s.nameTagAttachment != null) s.nameTagAttachment = s.nameTagAttachment.add(0, 0.4 + Math.max(-0.25F, lift(worn) / 16), 0);
		int cape = Slot.CAPE.get(worn);
		if (cape == 0 || s.skin == null) return;
		PlayerSkin k = s.skin;
		ClientAsset.Texture wings = k.elytra() != null ? k.elytra() : k.cape() != null && s.showCape ? k.cape() : WINGS;
		s.skin = new PlayerSkin(k.body(), CAPES[cape - 1], wings, k.model(), k.secure());
		s.showCape = true;
	}
}
