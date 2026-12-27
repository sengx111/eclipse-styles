package dev.texturestyles.mixin;

import dev.texturestyles.TextureSwapper;
import java.util.List;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(TextureAtlas.class)
public abstract class TextureAtlasMixin implements TextureSwapper.AtlasUploader {
	@Shadow private List<TextureAtlasSprite> sprites;

	@Shadow
	private void uploadInitialContents() {}

	@Shadow
	private void uploadAnimationFrames() {}

	/** Reuses the game's own upload code, limited to the changed sprites. */
	@Override
	public void texturestyles$upload(List<TextureAtlasSprite> changed) {
		// The game's method cannot handle a list without any still picture, e.g. only fire.
		if (changed.stream().allMatch(s -> s.contents().isAnimated())) {
			uploadAnimationFrames();
			return;
		}
		List<TextureAtlasSprite> all = sprites;
		sprites = changed;
		try {
			uploadInitialContents();
		} finally {
			sprites = all;
		}
	}
}