package com.cleartags.client.mixin;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.util.ClipboardHelper;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;
import java.util.function.Consumer;

@Mixin(Screenshot.class)
public abstract class ScreenshotMixin {
    @Inject(
        method = "lambda$grab$3",
        at = @At(
            value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/NativeImage;writeToFile(Ljava/io/File;)V",
            shift = At.Shift.AFTER
        )
    )
    private static void cleartags$copyScreenshotToClipboard(
        NativeImage image,
        File target,
        Consumer<Component> callback,
        CallbackInfo ci
    ) {
        if (!ClearTagsConfig.get().autoCopyScreenshot) return;
        if (ClipboardHelper.copyImageFileToClipboard(target)) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null) {
                mc.execute(() -> {
                    if (mc.player != null) {
                        mc.player.sendOverlayMessage(
                            Component.translatable("message.cleartags.screenshot_copied").withStyle(ChatFormatting.GREEN)
                        );
                    }
                });
            }
        }
    }
}
