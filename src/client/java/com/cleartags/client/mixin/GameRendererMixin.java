package com.cleartags.client.mixin;

import com.cleartags.client.render.SelfShaderRenderer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    @Final
    private RenderTarget mainRenderTarget;

    @Shadow
    @Final
    private CrossFrameResourcePool resourcePool;

    @Inject(
        method = "renderItemInHand",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;submitHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/level/FirstPersonHandsAndItemsRenderState;)V"
        )
    )
    private void cleartags$beginHandOutlineSubmit(CallbackInfo ci) {
        SelfShaderRenderer.beginHandSubmit();
    }

    @Inject(
        method = "renderItemInHand",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;submitHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/level/FirstPersonHandsAndItemsRenderState;)V",
            shift = At.Shift.AFTER
        )
    )
    private void cleartags$endHandOutlineSubmit(CallbackInfo ci) {
        SelfShaderRenderer.endHandSubmit();
    }

    @Redirect(
        method = "renderItemInHand",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;close()V",
            ordinal = 0
        )
    )
    private void cleartags$renderSelfHandOutlineBeforeClose(FeatureRenderDispatcher.PreparedFrame preparedFrame) {
        try {
            if (SelfShaderRenderer.isActive() && preparedFrame.hasAnyOutline()) {
                SelfShaderRenderer.renderHandOutline(preparedFrame, this.minecraft, this.mainRenderTarget, this.resourcePool);
            }
        } finally {
            preparedFrame.close();
        }
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void cleartags$closeSelfShaderTarget(CallbackInfo ci) {
        SelfShaderRenderer.close();
    }
}
