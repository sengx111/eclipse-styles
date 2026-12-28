package dev.texturestyles.test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Screenshot;

/** Screenshots. The way of the test library crashes together with Sodium on 26.1.2, so there the last normal frame is saved. */
final class Shots {
	private static int count;

	private Shots() {}

	static Path take(ClientGameTestContext ctx, String name) {
		if (!FabricLoader.getInstance().isModLoaded("sodium")) {
			return ctx.takeScreenshot(name);
		}
		ctx.waitTicks(2);
		CompletableFuture<Path> done = new CompletableFuture<>();
		ctx.runOnClient(mc -> Screenshot.takeScreenshot(mc.getMainRenderTarget(), img -> {
			try (img) {
				Path dir = Files.createDirectories(FabricLoader.getInstance().getGameDir().resolve("screenshots"));
				Path file = dir.resolve(String.format("%04d_%s.png", count++, name));
				img.writeToFile(file);
				done.complete(file);
			} catch (IOException e) {
				done.completeExceptionally(e);
			}
		}));
		ctx.waitFor(mc -> done.isDone());
		return done.join();
	}
}