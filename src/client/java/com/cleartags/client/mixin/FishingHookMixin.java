package com.cleartags.client.mixin;

import com.cleartags.client.util.FishReminderHelper;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FishingHook.class)
public abstract class FishingHookMixin {
    @Shadow
    @Final
    private static EntityDataAccessor<Boolean> DATA_BITING;

    @Shadow
    private boolean biting;

    @Unique
    private boolean cleartags$wasBiting = false;

    @Inject(method = "onSyncedDataUpdated", at = @At("TAIL"))
    private void cleartags$onSyncedDataUpdated(EntityDataAccessor<?> dataAccessor, CallbackInfo ci) {
        if (!DATA_BITING.equals(dataAccessor)) return;
        FishingHook self = (FishingHook) (Object) this;
        if (!self.level().isClientSide()) return;
        if (this.biting && !this.cleartags$wasBiting) {
            FishReminderHelper.onHookBiteState(self);
        }
        this.cleartags$wasBiting = this.biting;
    }
}
