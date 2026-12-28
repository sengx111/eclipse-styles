package dev.texturestyles;

import com.mojang.blaze3d.audio.SoundBuffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Plays the sounds of the mod and silences the game's own sound for the same action. */
public final class Sounds {
	private static final long WAIT_MS = 1500, REPEAT_MS = 600;

	/** Everything that can have a sound. replaces = the sounds the game would play. */
	public enum Spot {
		CRYSTAL_PLACE(Items.END_CRYSTAL, "pop", 0.7F),
		CRYSTAL_BREAK(Items.END_CRYSTAL, "glass", 0.7F, "entity.generic.explode"),
		ANCHOR_PLACE(Items.RESPAWN_ANCHOR, "thock", 0.8F, "block.stone.place"),
		ANCHOR_CHARGE(Items.GLOWSTONE, "power", 0.6F, "block.respawn_anchor.charge"),
		ANCHOR_BREAK(Items.RESPAWN_ANCHOR, "bass", 0.9F, "entity.generic.explode", "block.stone.break"),
		MENU(Items.NOTE_BLOCK, "pop", 0.5F, "ui.button.click");

		public final String id = name().toLowerCase(Locale.ROOT);
		final Item icon;
		final String sound;
		final float volume;
		final List<String> replaces;

		Spot(Item icon, String sound, float volume, String... replaces) {
			this.icon = icon;
			this.sound = sound;
			this.volume = volume;
			this.replaces = List.of(replaces);
		}
	}

	/** What the player has set for one spot. */
	public static final class Setting {
		public boolean on = true;
		/** Also play the sound of the game. */
		public boolean original;
		public String sound;
		public float volume, pitch = 1;
	}

	/** A sound of the game that is about to come and should stay silent. */
	private record Expected(Spot spot, Vec3 at, long until) {}

	private static final List<Expected> EXPECTED = new ArrayList<>();
	private static Object lastBroken;
	private static long lastBrokenTime;

	private Sounds() {}

	static Setting defaults(Spot spot) {
		Setting s = new Setting();
		s.sound = spot.sound;
		s.volume = spot.volume;
		// At first only the menu makes sounds.
		s.on = spot == Spot.MENU;
		return s;
	}

	/** Called when the player does something in the world. */
	public static void action(Spot spot, Vec3 at) {
		Setting s = Config.sound(spot);
		if (!s.on) return;
		play(spot);
		if (!s.original && !spot.replaces.isEmpty()) EXPECTED.add(new Expected(spot, at, Util.getMillis() + WAIT_MS));
	}

	public static void action(Spot spot, BlockPos at) {
		action(spot, Vec3.atCenterOf(at));
	}

	/** Like action, but several quick hits on the same thing only sound once. */
	public static void broken(Spot spot, Object thing, Vec3 at) {
		long now = Util.getMillis();
		if (thing.equals(lastBroken) && now - lastBrokenTime < REPEAT_MS) return;
		lastBroken = thing;
		lastBrokenTime = now;
		action(spot, at);
	}

	/** Asked for every sound of the game. */
	public static boolean silence(SoundInstance sound) {
		if (EXPECTED.isEmpty()) return false;
		long now = Util.getMillis();
		EXPECTED.removeIf(e -> e.until < now);
		Identifier id = sound.getIdentifier();
		if (!id.getNamespace().equals("minecraft")) return false;
		for (int i = 0; i < EXPECTED.size(); i++) {
			Expected e = EXPECTED.get(i);
			if (e.spot.replaces.contains(id.getPath()) && e.at.distanceToSqr(sound.getX(), sound.getY(), sound.getZ()) < 1) {
				EXPECTED.remove(i);
				return true;
			}
		}
		return false;
	}

	/** Plays the chosen sound, e.g. for the preview. */
	public static void play(Spot spot) {
		Setting s = Config.sound(spot);
		// A tiny change of pitch keeps repeated sounds from getting annoying.
		float pitch = s.pitch * (0.97F + 0.06F * ThreadLocalRandom.current().nextFloat());
		Minecraft.getInstance().getSoundManager().play(new Instance(spot, s.sound, s.volume, pitch));
	}

	private static final class Instance extends AbstractSoundInstance {
		private final String name;

		Instance(Spot spot, String name, float volume, float pitch) {
			super(TextureStyles.id(spot.id), spot == Spot.MENU ? SoundSource.UI : SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
			this.name = name;
			this.volume = volume;
			this.pitch = pitch;
			relative = true;
			attenuation = Attenuation.NONE;
		}

		@Override
		public WeighedSoundEvents getOrResolve(SoundManager manager) {
			sound = new Sound(TextureStyles.id(name), ConstantFloat.of(1), ConstantFloat.of(1), 1, Sound.Type.FILE, false, false, 16);
			WeighedSoundEvents events = new WeighedSoundEvents(getIdentifier(), null);
			events.addSound(sound);
			soundEvent = events;
			return events;
		}
	}

	/** Creates the audio data for a path like sounds/pop.ogg. */
	public static SoundBuffer buffer(Identifier path) {
		String p = path.getPath();
		short[] pcm = Synth.samples(p.substring(p.lastIndexOf('/') + 1).replace(".ogg", ""));
		ByteBuffer data = ByteBuffer.allocateDirect(pcm.length * 2).order(ByteOrder.nativeOrder());
		data.asShortBuffer().put(pcm);
		return new SoundBuffer(data, new AudioFormat(Synth.RATE, 16, 1, true, ByteOrder.nativeOrder() == ByteOrder.BIG_ENDIAN));
	}
}