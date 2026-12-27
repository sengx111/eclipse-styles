package dev.texturestyles.mixin;

import dev.texturestyles.Cosmetics;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(AvatarRenderState.class)
public abstract class AvatarStateMixin implements Cosmetics.Wearer {
	@Unique private long texturestyles$worn;

	@Override
	public long texturestyles$worn() {
		return texturestyles$worn;
	}

	@Override
	public void texturestyles$worn(long worn) {
		texturestyles$worn = worn;
	}
}
