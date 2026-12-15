package com.cleartags.client.mixin;

import com.cleartags.client.util.CropProtectionHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void cleartags$protectBlockBreakStart(BlockPos pos, Direction face, CallbackInfoReturnable<Boolean> cir) {
        if (CropProtectionHelper.shouldBlockBreak(this.minecraft, pos)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "continueDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void cleartags$protectBlockBreakContinue(BlockPos pos, Direction face, CallbackInfoReturnable<Boolean> cir) {
        if (CropProtectionHelper.shouldBlockBreak(this.minecraft, pos)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void cleartags$protectToolUseOn(
        LocalPlayer player,
        InteractionHand hand,
        BlockHitResult hitResult,
        CallbackInfoReturnable<InteractionResult> cir
    ) {
        if (hitResult != null && CropProtectionHelper.shouldBlockUseOn(this.minecraft, player, hand, hitResult.getBlockPos())) {
            // Return FAIL so Minecraft#startUseItem terminates immediately without falling through to OFF_HAND
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}
