package com.cleartags.client.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MultiPlayerGameMode.class)
public interface MultiPlayerGameModeAccessor {
    @Accessor("isDestroying")
    boolean cleartags$isDestroying();

    @Accessor("destroyBlockPos")
    BlockPos cleartags$getDestroyBlockPos();

    @Accessor("destroyProgress")
    float cleartags$getDestroyProgress();
}
