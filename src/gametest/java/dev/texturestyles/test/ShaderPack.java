package dev.texturestyles.test;

import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;

/** Turns on a shader pack of Iris. The test framework empties the game folder at start, so this happens in the running game. */
final class ShaderPack {
	static void use(ClientGameTestContext ctx) {
		String file = System.getenv("TEXTURE_STYLES_SHADER");
		if (file == null) return;
		ctx.runOnClient(mc -> {
			try {
				Path pack = Path.of(file), dir = Files.createDirectories(FabricLoader.getInstance().getGameDir().resolve("shaderpacks"));
				Files.copy(pack, dir.resolve(pack.getFileName().toString()));
				Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
				Object config = iris.getMethod("getIrisConfig").invoke(null);
				config.getClass().getMethod("setShaderPackName", String.class).invoke(config, pack.getFileName().toString());
				config.getClass().getMethod("setShadersEnabled", boolean.class).invoke(config, true);
				config.getClass().getMethod("save").invoke(config);
				iris.getMethod("reload").invoke(null);
				System.out.println("PACK shader " + iris.getMethod("getCurrentPackName").invoke(null) + " " + iris.getMethod("getCurrentPack").invoke(null));
				if (iris.getMethod("getCurrentPack").invoke(null).equals(java.util.Optional.empty())) throw new IllegalStateException("no shader");
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		});
		ctx.waitTicks(40);
	}
}