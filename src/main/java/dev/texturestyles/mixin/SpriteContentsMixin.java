package dev.texturestyles.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Transparency;
import dev.texturestyles.Recolor;
import dev.texturestyles.StyledSprite;
import dev.texturestyles.TextureSwapper;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.texture.MipmapGenerator;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SpriteContents.class)
public abstract class SpriteContentsMixin implements StyledSprite {
	@Shadow @Final Identifier name;
	@Shadow @Final @Mutable int width;
	@Shadow @Final @Mutable int height;
	@Shadow @Final @Mutable private NativeImage originalImage;
	@Shadow NativeImage[] byMipLevel;
	@Shadow @Final private MipmapStrategy mipmapStrategy;
	@Shadow @Final private float alphaCutoffBias;
	/** Decides whether models with this picture are drawn see-through. */
	@Shadow @Final @Mutable private Transparency transparency;

	@Unique private Recolor.Original texturestyles$original;
	@Unique private int texturestyles$shape;
	@Unique private final List<SpriteContents.AnimationState> texturestyles$animations = new ArrayList<>(1);

	/** Runs while the game loads its textures, before models are built from them. */
	@Inject(method = "<init>(Lnet/minecraft/resources/Identifier;Lnet/minecraft/client/resources/metadata/animation/FrameSize;Lcom/mojang/blaze3d/platform/NativeImage;Ljava/util/Optional;Ljava/util/List;Ljava/util/Optional;)V", at = @At("RETURN"))
	private void texturestyles$load(CallbackInfo ci) {
		TextureSwapper.Loaded l = TextureSwapper.onSprite(name, originalImage, width, height);
		if (l == null) return;
		texturestyles$original = l.original();
		if (l.factor() > 1) {
			NativeImage big = new NativeImage(l.original().img().w(), l.original().img().h(), false);
			originalImage.close();
			originalImage = big;
			byMipLevel = new NativeImage[]{big};
			width *= l.factor();
			height *= l.factor();
		}
		texturestyles$write(l.styled());
		texturestyles$shape = texturestyles$shapeOf();
	}

	@Unique
	private void texturestyles$write(int[] px) {
		int w = originalImage.getWidth();
		for (int i = 0; i < px.length; i++) originalImage.setPixel(i % w, i / w, px[i]);
		transparency = originalImage.computeTransparency();
	}

	@Unique
	private int texturestyles$shapeOf() {
		return texturestyles$shapeOf(originalImage.getPixels());
	}

	@Unique
	private static int texturestyles$shapeOf(int[] pixels) {
		int hash = 1;
		for (int c : pixels) hash = hash * 31 + (c >>> 24 == 0 ? 0 : c >>> 24 == 255 ? 1 : 2);
		return hash;
	}

	@Override
	public NativeImage[] texturestyles$mips() {
		return byMipLevel;
	}

	@Override
	public Recolor.Original texturestyles$original() {
		return texturestyles$original;
	}

	@Override
	public void texturestyles$paint(int[] pixels) {
		texturestyles$write(pixels);
		int levels = byMipLevel.length - 1;
		if (levels == 0) return;
		for (int i = 1; i <= levels; i++) byMipLevel[i].close();
		byMipLevel = MipmapGenerator.generateMipLevels(name, new NativeImage[]{originalImage}, levels, mipmapStrategy, alphaCutoffBias, transparency);
	}

	@Override
	public boolean texturestyles$shapeChanged() {
		return texturestyles$shapeOf() != texturestyles$shape;
	}

	@Override
	public boolean texturestyles$shapeChanged(int[] pixels) {
		return texturestyles$shapeOf(pixels) != texturestyles$shape;
	}

	@Override
	public List<SpriteContents.AnimationState> texturestyles$animations() {
		return texturestyles$animations;
	}

	@Inject(method = "createAnimationState", at = @At("RETURN"))
	private void texturestyles$rememberAnimation(CallbackInfoReturnable<SpriteContents.AnimationState> cir) {
		if (cir.getReturnValue() != null) texturestyles$animations.add(cir.getReturnValue());
	}
}