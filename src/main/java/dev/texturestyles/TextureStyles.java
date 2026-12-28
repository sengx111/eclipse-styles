package dev.texturestyles;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TextureStyles implements ClientModInitializer {
	public static final String ID = "texturestyles";
	public static final Logger LOG = LoggerFactory.getLogger(ID);

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(ID, path);
	}

	@Override
	public void onInitializeClient() {
		Config.load();
		Collection.open();
		JarPacks.open();
		Styles.reloadCustom();
		Twins.find();
		Glow.init();
		KeyMapping open = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.texturestyles.open",
			InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, KeyMapping.Category.register(id("main"))));
		ClientTickEvents.END_CLIENT_TICK.register(UiScreen::tick);
		ClientTickEvents.END_CLIENT_TICK.register(EclipseSignal::tick);
		ClientTickEvents.END_CLIENT_TICK.register(EclipseTag::tick);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (open.consumeClick()) {
				if (mc.gui.screen() == null) mc.gui.setScreen(new StyleScreen());
			}
		});
	}
}