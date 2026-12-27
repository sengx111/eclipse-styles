package dev.texturestyles.mixin;

import dev.texturestyles.Sounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Notices what the player does with crystals and anchors. */
@Mixin(MultiPlayerGameMode.class)
public abstract class GameModeMixin {
	@Shadow @Final private Minecraft minecraft;
	/** Charge of the clicked anchor before the click, -1 = no anchor. */
	@Unique private int texturestyles$charge;

	@Unique
	private int texturestyles$chargeAt(BlockPos pos) {
		BlockState state = minecraft.level.getBlockState(pos);
		return state.is(Blocks.RESPAWN_ANCHOR) ? state.getValue(RespawnAnchorBlock.CHARGE) : -1;
	}

	@Inject(method = "attack", at = @At("HEAD"))
	private void texturestyles$attack(Player player, Entity entity, CallbackInfo ci) {
		if (entity instanceof EndCrystal && !player.isSpectator()) Sounds.broken(Sounds.Spot.CRYSTAL_BREAK, entity.getId(), entity.position());
	}

	@Inject(method = "performUseItemOn", at = @At("HEAD"))
	private void texturestyles$before(LocalPlayer player, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> ci) {
		texturestyles$charge = texturestyles$chargeAt(hit.getBlockPos());
	}

	@Inject(method = "performUseItemOn", at = @At("RETURN"))
	private void texturestyles$after(LocalPlayer player, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> ci) {
		if (texturestyles$charge < 0 || player.isSpectator()) return;
		BlockPos pos = hit.getBlockPos();
		if (texturestyles$chargeAt(pos) > texturestyles$charge) {
			Sounds.action(Sounds.Spot.ANCHOR_CHARGE, pos);
		} else if (ci.getReturnValue() == InteractionResult.CONSUME && minecraft.level.dimension() != Level.NETHER) {
			// Outside of the Nether a charged anchor explodes when used.
			Sounds.broken(Sounds.Spot.ANCHOR_BREAK, pos.immutable(), Vec3.atCenterOf(pos));
		}
	}

	@Inject(method = "destroyBlock", at = @At("HEAD"))
	private void texturestyles$mined(BlockPos pos, CallbackInfoReturnable<Boolean> ci) {
		if (texturestyles$chargeAt(pos) >= 0) Sounds.broken(Sounds.Spot.ANCHOR_BREAK, pos.immutable(), Vec3.atCenterOf(pos));
	}
}