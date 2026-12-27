package dev.texturestyles.mixin;

import com.mojang.blaze3d.font.GlyphProvider;
import java.util.List;
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(FontSet.class)
public interface FontSetAccessor {
	@Accessor("allProviders")
	List<GlyphProvider.Conditional> texturestyles$providers();
}