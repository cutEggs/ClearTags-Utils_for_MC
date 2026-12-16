package com.cleartags.client.mixin;

import com.cleartags.client.render.ParticleBlockEspRenderer;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ParticleEngine.class)
public abstract class ParticleEngineMixin {
    @Inject(method = "createParticle", at = @At("HEAD"))
    private void cleartags$trackParticleBlock(
        ParticleOptions options,
        double x, double y, double z,
        double xd, double yd, double zd,
        CallbackInfoReturnable<Particle> cir
    ) {
        ParticleBlockEspRenderer.onParticle(options, x, y, z);
    }
}
