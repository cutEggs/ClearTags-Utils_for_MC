package com.cleartags.client.mixin;

import com.cleartags.client.render.ParticleBlockEspRenderer;
import net.minecraft.client.particle.LavaParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses ParticleTypes.SMOKE spawned by bouncing LavaParticle sparks as they land on nearby terrain blocks.
 */
@Mixin(LavaParticle.class)
public abstract class LavaParticleMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void cleartags$beginLavaSparkTick(CallbackInfo ci) {
        ParticleBlockEspRenderer.beginIgnoredClientParticle();
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void cleartags$endLavaSparkTick(CallbackInfo ci) {
        ParticleBlockEspRenderer.endIgnoredClientParticle();
    }
}
