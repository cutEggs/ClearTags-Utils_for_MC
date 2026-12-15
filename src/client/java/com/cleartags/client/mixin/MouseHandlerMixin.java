package com.cleartags.client.mixin;

import com.cleartags.client.ClearTagsClient;
import com.cleartags.client.config.ClearTagsConfig;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void cleartags$middleClickFriend(long window, MouseButtonInfo buttonInfo, int action, CallbackInfo ci) {
        if (action != InputConstants.PRESS) return;
        if (buttonInfo.button() != InputConstants.MOUSE_BUTTON_MIDDLE) return;
        if (!ClearTagsConfig.get().mcfEnabled) return;
        if (this.minecraft.player == null || this.minecraft.level == null) return;
        if (this.minecraft.gui.screen() != null) return;
        if (window != 0L && window != this.minecraft.getWindow().handle()) return;

        if (ClearTagsClient.tryMiddleClickFriend(this.minecraft)) {
            ci.cancel();
        }
    }
}
