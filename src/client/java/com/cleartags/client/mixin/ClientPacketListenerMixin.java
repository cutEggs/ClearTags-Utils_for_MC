package com.cleartags.client.mixin;

import com.cleartags.client.render.ParticleBlockEspRenderer;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    /**
     * Hooks server-sent particle packets on the main client thread (right after ensureRunningOnSameThread)
     * so ParticleBlockEspRenderer receives the exact un-scattered origin (packet.x/y/z) instead of
     * Gaussian-scattered copies that spill onto neighboring blocks.
     */
    @Inject(
        method = "handleParticleEvent",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/game/ClientboundLevelParticlesPacket;count()I"
        )
    )
    private void cleartags$onServerParticleBegin(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
        ParticleBlockEspRenderer.beginServerParticlePacket(packet);
    }

    @Inject(method = "handleParticleEvent", at = @At("RETURN"))
    private void cleartags$onServerParticleEnd(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
        ParticleBlockEspRenderer.endServerParticlePacket();
    }
}
