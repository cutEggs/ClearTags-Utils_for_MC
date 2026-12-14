package com.cleartags.client.mixin;

import com.cleartags.client.config.ClearTagsConfig;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
    @Inject(method = "isDown", at = @At("HEAD"), cancellable = true)
    private void cleartags$autoToggleSprint(CallbackInfoReturnable<Boolean> cir) {
        if (!ClearTagsConfig.get().autoSprint) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null && mc.options != null && (Object) this == mc.options.keySprint) {
            cir.setReturnValue(true);
        }
    }
}
