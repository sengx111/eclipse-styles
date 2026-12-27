package dev.texturestyles.mixin;

import com.mojang.blaze3d.font.GlyphProvider;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Options;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(FontManager.class)
public interface FontManagerAccessor {
	@Accessor("fontSets")
	Map<Identifier, FontSet> texturestyles$sets();

	@Invoker("createFontSet")
	FontSet texturestyles$create(Identifier id, List<GlyphProvider.Conditional> providers, Set<FontOption> options);

	@Invoker("getFontOptions")
	static Set<FontOption> texturestyles$options(Options options) {
		throw new AssertionError();
	}
}