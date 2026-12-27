package dev.texturestyles.mixin;

import dev.texturestyles.Previews;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Remembers the size of the item, the state itself does not know which item it is. */
@Mixin(ItemEntityRenderState.class)
public abstract class DroppedStateMixin implements Previews.Sized {
	@Unique private float texturestyles$size = 1;

	@Override
	public float texturestyles$size() {
		return texturestyles$size;
	}

	@Override
	public void texturestyles$size(float size) {
		texturestyles$size = size;
	}
}
