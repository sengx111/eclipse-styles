package dev.texturestyles;

import dev.texturestyles.mixin.AvatarAccessor;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.world.entity.player.Player;

/**
 * White moon in front of everyone who uses this mod, in the player list and above their head.
 *
 * <p>There is no server for this. Every client tells the game server which parts of the skin are visible, and the server
 * passes that byte on to everyone who sees the player. The game uses only seven of its eight bits, the last one is the moon.
 * Players further away are known from {@link EclipseSignal}.
 */
public final class EclipseTag {
	private static final int BIT = 0x80;
	private static final Component MOON = Component.literal("\uE000 ").withStyle(s -> s.withFont(new FontDescription.Resource(TextureStyles.id("moon"))).withColor(0xFFFFFF).withItalic(false));

	/** Everyone seen with a moon since joining the server. */
	private static final Set<UUID> KNOWN = new HashSet<>();
	private static Object connection;
	private static int wait;

	private EclipseTag() {}

	public static ClientInformation mark(ClientInformation i) {
		return Config.eclipseTag() == EclipseSignal.inverted() ? i : flipped(i);
	}

	static ClientInformation flipped(ClientInformation i) {
		return new ClientInformation(i.language(), i.viewDistance(), i.chatVisibility(), i.chatColors(), i.modelCustomisation() ^ BIT, i.mainHand(), i.textFilteringEnabled(), i.allowsListing(), i.particleStatus());
	}

	public static boolean marked(Player p) {
		return (p.getEntityData().get(AvatarAccessor.texturestyles$skinParts()) & BIT) != 0;
	}

	static void tick(Minecraft mc) {
		if (mc.getConnection() != connection) {
			connection = mc.getConnection();
			KNOWN.clear();
		}
		if (mc.level == null || mc.player == null || ++wait < 10) return;
		wait = 0;
		for (Player p : mc.level.players()) {
			if (p == mc.player) continue;
			if (EclipseSignal.moon(p)) KNOWN.add(p.getUUID());
			else KNOWN.remove(p.getUUID());
		}
	}

	public static boolean has(UUID id) {
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null && id.equals(mc.player.getGameProfile().id()) ? Config.eclipseTag() : EclipseSignal.tag(id) instanceof Boolean said ? said : KNOWN.contains(id);
	}

	public static Component decorate(Component name) {
		return Component.empty().append(MOON).append(name);
	}

	/** Others see the change as well. */
	public static void set(boolean on) {
		Config.eclipseTag(on);
		Minecraft.getInstance().options.broadcastOptions();
	}
}
