package com.cleartags.client.mixin;

import com.cleartags.client.ClearTagsClient;
import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.gui.RadialShortcutScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
    @Inject(method = "isDown", at = @At("HEAD"), cancellable = true)
    private void cleartags$handleSprintAndRadialMovement(CallbackInfoReturnable<Boolean> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.options == null) return;

        KeyMapping self = (KeyMapping) (Object) this;
        Options options = mc.options;

        // 1. Highest priority: Stop Moving After Command release latch
        if (ClearTagsClient.isMovementKeySuppressed(options, self)) {
            cir.setReturnValue(false);
            return;
        }

        // 2. Auto Toggle Sprint (works in Freecam too; FreeCamera sprint dust is suppressed cleanly in EntityMixin)
        if (ClearTagsConfig.get().autoSprint && self == options.keySprint) {
            cir.setReturnValue(true);
            return;
        }

        // 3. Allow full movement (WASD / Jump / Sneak / Sprint) while the Radial Shortcut Wheel is open
        if (RadialShortcutScreen.isOpen() && ClearTagsClient.isMovementKey(options, self)) {
            InputConstants.Key bound = KeyMappingHelper.getBoundKeyOf(self);
            if (bound.getType() == InputConstants.Type.KEYBOARD) {
                cir.setReturnValue(InputConstants.isKeyDown(bound.getValue()));
            }
        }
    }
}
