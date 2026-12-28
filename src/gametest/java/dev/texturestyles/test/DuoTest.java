package dev.texturestyles.test;

import dev.texturestyles.Config;
import dev.texturestyles.EclipseSignal;
import dev.texturestyles.EclipseTag;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.level.GameType;

/** Two real games that meet on one server. They talk about the next step through files. */
final class DuoTest {
	private static final int PORT = 25987;
	/** What happens before the guest is measured. Only the last one works without the hat, so it needs both to be close. */
	private static final String[] STEPS = {"joins, far away", "changes 3000 blocks away", "changes in the nether", "joins again with something else", "is close, server without hats"};
	private final ClientGameTestContext ctx;
	private final Path dir = Path.of(System.getenv("TEXTURE_STYLES_DUO_DIR"));

	DuoTest(ClientGameTestContext ctx) {
		this.ctx = ctx;
	}

	void run(String role) {
		if (role.equals("host")) host();
		else guest();
	}

	private static long worn(boolean host, int step) {
		long more = 20 * step;
		return host ? 3 + step + more | 14 - step + more << 7 | 6L << 14 | 9 + more << 21 | 1L << 28 | 4L << 29 : 1 + step * 3 | 7 - step + more << 7 | step + more << 14 | 70L + step << 21 | 13L << 29;
	}

	private static UUID id(String name) {
		return UUIDUtil.createOfflinePlayerUUID(name);
	}

	private void write(String name) {
		try {
			Files.writeString(dir.resolve(name), "1");
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	private void await(String name) {
		for (int i = 0; i < 4000 && !Files.exists(dir.resolve(name)); i++) ctx.waitTicks(1);
		if (!Files.exists(dir.resolve(name))) throw new AssertionError("Failed: other game did not reach " + name);
	}

	/** Ticks until the other player was understood. The guest stutters like games do while chunks are loading; the host is the server as well and must not. */
	private int measure(String who, long worn) {
		java.util.Random r = new java.util.Random(worn);
		for (int i = 0; i < 900; i++) {
			if (who.equals("Player0") && i < 160 && r.nextInt(14) == 0) ctx.runOnClient(mc -> {
				try {
					Thread.sleep(150 + r.nextInt(450));
				} catch (InterruptedException e) {
					throw new RuntimeException(e);
				}
			});
			if (ctx.computeOnClient(mc -> EclipseSignal.received(id(who))) == worn) return i;
			ctx.waitTicks(1);
		}
		return -1;
	}

	private void host() {
		ctx.runOnClient(mc -> Config.cosmetics(worn(true, 0)));
		boolean ok = true;
		try (var world = ctx.worldBuilder().create()) {
			var server = world.getServer();
			server.runOnServer(s -> {
				s.setUsesAuthentication(false);
				if (!((net.minecraft.client.server.IntegratedServer) s).publishServer(net.minecraft.server.MinecraftServer.MultiplayerScope.LAN, GameType.CREATIVE, true, PORT)) throw new AssertionError("Failed: open to LAN");
			});
			server.runCommand("setworldspawn 2000 -60 0");
			server.runCommand("tp @a 0.5 -60 0.5");
			ctx.waitTicks(200);
			write("open");
			for (int step = 0; step < STEPS.length; step++) {
				int now = step;
				if (step == 1) server.runCommand("tp Guest 3000 -60 0");
				if (step == 2) server.runCommand("execute in minecraft:the_nether run tp Guest 0 200 0");
				if (step == 4) {
					ctx.runOnClient(mc -> EclipseSignal.deafen());
					server.runCommand("execute in minecraft:overworld run tp Guest 0.5 -60 4.5");
					ctx.waitTicks(60);
				}
				if (step > 0) ctx.runOnClient(mc -> Config.cosmetics(worn(true, now)));
				write("go" + step);
				await("joined" + step);
				int took = measure("Guest", worn(false, step));
				boolean moon = ctx.computeOnClient(mc -> EclipseTag.has(id("Guest"))), sight = ctx.computeOnClient(mc -> mc.level.getPlayerByUUID(id("Guest")) != null);
				System.out.println("PACK duo host, guest " + STEPS[now] + ": saw guest after " + took + " ticks, moon " + moon + ", in sight " + sight);
				ok &= took >= 0 && moon && sight == (step == 4);
				await("seen" + step);
			}
			ctx.waitTicks(5);
			ctx.takeScreenshot("80_duo_host");
			write("end");
			ctx.waitTicks(60);
		}
		if (!ok) throw new AssertionError("Failed: cosmetics of the other player were not seen");
	}

	private void join() {
		ctx.runOnClient(mc -> {
			ServerData data = new ServerData("duo", "127.0.0.1:" + PORT, ServerData.Type.OTHER);
			ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(data.ip), data, false, null);
		});
		ctx.waitFor(mc -> mc.player != null && mc.level != null, 2400);
	}

	private void leave() {
		ctx.runOnClient(mc -> mc.disconnectFromWorld(net.minecraft.network.chat.Component.literal("done")));
		ctx.waitTicks(20);
		ctx.setScreen(TitleScreen::new);
	}

	private void guest() {
		await("open");
		boolean ok = true;
		for (int step = 0; step < STEPS.length; step++) {
			int now = step;
			await("go" + step);
			if (step == 3) leave();
			ctx.runOnClient(mc -> {
				if (now == 4) EclipseSignal.deafen();
				Config.cosmetics(worn(false, now));
			});
			if (step == 0 || step == 3) join();
			write("joined" + step);
			int took = measure("Player0", worn(true, step));
			boolean moon = ctx.computeOnClient(mc -> EclipseTag.has(id("Player0")));
			System.out.println("PACK duo guest " + STEPS[step] + ": saw host after " + took + " ticks, moon " + moon);
			ok &= took >= 0 && moon;
			write("seen" + step);
		}
		await("end");
		leave();
		if (!ok) throw new AssertionError("Failed: cosmetics of the host were not seen");
	}
}