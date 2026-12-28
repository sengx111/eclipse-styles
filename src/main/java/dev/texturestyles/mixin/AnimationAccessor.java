package dev.texturestyles.mixin;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SpriteContents.AnimationState.class)
public interface AnimationAccessor {
	@Accessor("frameTexturesByIndex")
	Int2ObjectMap<GpuTextureView> texturestyles$frames();

	@Accessor("isDirty")
	void texturestyles$dirty(boolean dirty);
}