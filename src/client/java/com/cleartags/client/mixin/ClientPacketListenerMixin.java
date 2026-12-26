package com.cleartags.client.mixin;

import com.cleartags.client.ClearTagsClient;
import com.cleartags.client.render.ParticleBlockEspRenderer;
import com.cleartags.client.util.TpsTracker;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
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

    @Inject(method = "handleSetTime", at = @At("TAIL"))
    private void cleartags$onSetTime(ClientboundSetTimePacket packet, CallbackInfo ci) {
        if (packet != null) {
            boolean pureGameTimeSync = packet.clockUpdates() == null || packet.clockUpdates().isEmpty();
            TpsTracker.onTimePacket(packet.gameTime(), pureGameTimeSync);
        }
    }

    @Inject(method = "handleLogin", at = @At("TAIL"))
    private void cleartags$onLogin(ClientboundLoginPacket packet, CallbackInfo ci) {
        ClearTagsClient.onWorldTransition();
        if (packet != null && packet.commonPlayerSpawnInfo() != null) {
            TpsTracker.onWorldSeedReceived(packet.commonPlayerSpawnInfo().seed());
        }
    }

    @Inject(method = "handleRespawn", at = @At("TAIL"))
    private void cleartags$onRespawn(ClientboundRespawnPacket packet, CallbackInfo ci) {
        ClearTagsClient.onWorldTransition();
        if (packet != null && packet.commonPlayerSpawnInfo() != null) {
            TpsTracker.onWorldSeedReceived(packet.commonPlayerSpawnInfo().seed());
        }
    }
}
