package com.cleartags.client.mixin;

import com.cleartags.client.render.BreakIndicatorRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.gizmos.Gizmos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Shadow
    public abstract Gizmos.TemporaryCollection collectPerFrameRenderThreadGizmos();

    @Inject(method = "submitBlockOutline", at = @At("HEAD"), cancellable = true)
    private void cleartags$hideVanillaOutlineWhenBreaking(
        PoseStack poseStack,
        SubmitNodeCollector submitNodeCollector,
        LevelRenderState levelRenderState,
        CallbackInfo ci
    ) {
        BlockOutlineRenderState outline = levelRenderState.blockOutlineRenderState;
        if (outline != null && BreakIndicatorRenderer.shouldHideVanillaOutline(Minecraft.getInstance(), outline.pos())) {
            ci.cancel();
        }
    }

    @Inject(method = "finalizeGizmoCollection", at = @At("HEAD"))
    private void cleartags$collectBreakIndicatorGizmos(CallbackInfo ci) {
        try (Gizmos.TemporaryCollection ignored = this.collectPerFrameRenderThreadGizmos()) {
            BreakIndicatorRenderer.collectGizmos(Minecraft.getInstance());
        }
    }
}
