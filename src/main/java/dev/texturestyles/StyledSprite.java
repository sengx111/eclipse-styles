package dev.texturestyles;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.List;
import net.minecraft.client.renderer.texture.SpriteContents;

/** Added to SpriteContents by mixin. */
public interface StyledSprite {
	NativeImage[] texturestyles$mips();

	/** Untouched pixels, or null if this sprite does not belong to a target. */
	Recolor.Original texturestyles$original();

	/** Replaces the pixels and rebuilds the smaller mip levels. */
	void texturestyles$paint(int[] pixels);

	/** True if the outline differs from the one the 3D item model was built from. */
	boolean texturestyles$shapeChanged();

	/** The same for pixels that are not painted yet. */
	boolean texturestyles$shapeChanged(int[] pixels);

	List<SpriteContents.AnimationState> texturestyles$animations();
}