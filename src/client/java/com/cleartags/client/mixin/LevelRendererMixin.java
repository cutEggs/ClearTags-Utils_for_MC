package com.cleartags.client.mixin;

import com.cleartags.client.render.BlockSearcherRenderer;
import com.cleartags.client.render.BreakIndicatorRenderer;
import com.cleartags.client.render.ItemEspRenderer;
import com.cleartags.client.render.ParticleBlockEspRenderer;
import com.cleartags.client.render.PlayerEspRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Shadow
    public abstract Gizmos.TemporaryCollection collectPerFrameRenderThreadGizmos();

    @ModifyArg(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ShaderManager;getPostChain(Lnet/minecraft/resources/Identifier;Ljava/util/Set;)Lnet/minecraft/client/renderer/PostChain;"
        ),
        index = 0
    )
    private Identifier cleartags$selectCustomOutlinePostChain(Identifier original) {
        if (ItemEspRenderer.isOutlineStyleActive() || PlayerEspRenderer.isOutlineStyleActive()) {
            boolean filled = ItemEspRenderer.isOutlineFilledActive() || PlayerEspRenderer.isOutlineFilledActive();
            return ItemEspRenderer.getOutlinePostChainId(filled);
        }
        return original;
    }

    @Inject(method = "submitBlockOutline", at = @At("HEAD"), cancellable = true)
    private void cleartags$hideVanillaOutlineWhenBreaking(
        PoseStack poseStack,
        SubmitNodeCollector submitNodeCollector,
        LevelRenderState levelRenderState,
        CallbackInfo ci
    ) {
        Minecraft mc = Minecraft.getInstance();
        BreakIndicatorRenderer.submitOutlines(mc, poseStack, submitNodeCollector, levelRenderState);
        ParticleBlockEspRenderer.submitOutlines(mc, poseStack, submitNodeCollector, levelRenderState);
        BlockSearcherRenderer.submitOutlines(mc, poseStack, submitNodeCollector, levelRenderState);

        BlockOutlineRenderState outline = levelRenderState.blockOutlineRenderState;
        if (outline != null && BreakIndicatorRenderer.shouldHideVanillaOutline(mc, outline.pos())) {
            ci.cancel();
        }
    }

    @Inject(method = "finalizeGizmoCollection", at = @At("HEAD"))
    private void cleartags$collectWorldGizmos(CallbackInfo ci) {
        try (Gizmos.TemporaryCollection ignored = this.collectPerFrameRenderThreadGizmos()) {
            Minecraft mc = Minecraft.getInstance();
            BreakIndicatorRenderer.collectGizmos(mc);
            ParticleBlockEspRenderer.collectGizmos(mc);
            BlockSearcherRenderer.collectGizmos(mc);
            ItemEspRenderer.collectGizmos(mc);
        }
    }
}
