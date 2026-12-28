package dev.texturestyles.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.texturestyles.Bloom;
import dev.texturestyles.Config;
import dev.texturestyles.HitColor;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.resources.palette.PalettedTextureManager;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.equipment.EquipmentAsset;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Lets armor flash red together with the body when someone is hit, and lets trims glow. */
@Mixin(EquipmentLayerRenderer.class)
public abstract class ArmorTintMixin {
	@Unique private static final String TEXTURESTYLES$METHOD = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)V";

	@Unique
	private static boolean texturestyles$hurt(Object state) {
		return Config.damageTint() && state instanceof LivingEntityRenderState s && s.hasRedOverlay;
	}

	/** The normal armor shader cannot show the red overlay. */
	@WrapOperation(method = TEXTURESTYLES$METHOD, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;armorCutoutNoCull(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/rendertype/RenderType;"))
	private RenderType texturestyles$type(Identifier texture, Operation<RenderType> normal, @Local(argsOnly = true) Object state) {
		return texturestyles$hurt(state) ? RenderTypes.entityCutoutZOffset(texture) : normal.call(texture);
	}

	@WrapOperation(method = TEXTURESTYLES$METHOD, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;armorCutoutNoCullGlint(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/rendertype/RenderType;"))
	private RenderType texturestyles$glintType(Identifier texture, Operation<RenderType> normal, @Local(argsOnly = true) Object state, @Share("glint") LocalBooleanRef glint) {
		if (!texturestyles$hurt(state)) return normal.call(texture);
		glint.set(true);
		return RenderTypes.entityCutoutZOffset(texture);
	}

	@WrapOperation(method = TEXTURESTYLES$METHOD, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/OrderedSubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/UvMapping;I)V"))
	private void texturestyles$tint(OrderedSubmitNodeCollector out, Model<Object> model, Object state, PoseStack pose, RenderType type, int light, int overlay, int color,
		UvMapping sprite, int outline, Operation<Void> normal, @Share("glint") LocalBooleanRef glint,
		@Local(argsOnly = true) ResourceKey<EquipmentAsset> armor, @Local(argsOnly = true) SubmitNodeCollector all) {
		if (texturestyles$hurt(state)) {
			overlay = OverlayTexture.pack(OverlayTexture.u(0), OverlayTexture.v(true));
			if (sprite != null) color = HitColor.trim();
		}
		normal.call(out, model, state, pose, type, light, overlay, color, sprite, outline);
		if (glint.get()) {
			// The red armor cannot have its glint in the same step.
			glint.set(false);
			all.order(40).submitModel(model, state, pose, RenderTypes.trimmedArmorGlint(), light, OverlayTexture.NO_OVERLAY, -1, null, 0);
		}
		if (sprite instanceof PalettedTextureManager.Handle h) Bloom.trim(armor, out, all, model, state, pose, h);
	}
}