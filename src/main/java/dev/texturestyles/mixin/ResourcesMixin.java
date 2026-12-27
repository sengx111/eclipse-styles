package dev.texturestyles.mixin;

import dev.texturestyles.JarModels;
import dev.texturestyles.QuietReload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Adds the models of the chosen styles on top of all resource packs. */
@Mixin(ReloadableResourceManager.class)
public abstract class ResourcesMixin {
	@Shadow @Final private PackType type;

	@ModifyVariable(method = "createReload", at = @At("HEAD"), argsOnly = true)
	private List<PackResources> texturestyles$models(List<PackResources> packs) {
		if (type != PackType.CLIENT_RESOURCES) return packs;
		PackResources own = JarModels.create(packs);
		JarModels.applied();
		QuietReload.normalReload();
		if (own == null) return packs;
		List<PackResources> all = new ArrayList<>(packs);
		all.add(own);
		return all;
	}
}
