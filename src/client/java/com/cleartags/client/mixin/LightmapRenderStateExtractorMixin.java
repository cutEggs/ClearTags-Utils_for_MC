package com.cleartags.client.mixin;

import com.cleartags.client.config.ClearTagsConfig;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapRenderStateExtractor.class)
public abstract class LightmapRenderStateExtractorMixin {
    @Shadow
    private boolean needsUpdate;

    @Unique
    private float cleartags$lastGamma = -1.0f;

    @Inject(method = "extract", at = @At("HEAD"))
    private void cleartags$forceUpdateOnGammaChange(LightmapRenderState state, float partialTick, CallbackInfo ci) {
        float gamma = ClearTagsConfig.get().gammaOverride;
        if (Float.compare(gamma, this.cleartags$lastGamma) != 0) {
            this.cleartags$lastGamma = gamma;
            this.needsUpdate = true;
        }
    }

    @Inject(method = "extract", at = @At("TAIL"))
    private void cleartags$applyGammaOverride(LightmapRenderState state, float partialTick, CallbackInfo ci) {
        float gamma = ClearTagsConfig.get().gammaOverride;
        if (gamma > 0.0f && state.needsUpdate) {
            state.brightness = gamma;
        }
    }
}
