package com.cleartags.client.mixin;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.util.ChatCopyAccessor;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void cleartags$altClickCopyChat(MouseButtonEvent event, boolean isDoubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (!ClearTagsConfig.get().altClickCopyChat) return;
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || !event.hasAltDown()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.gui == null || mc.gui.hud == null) return;

        int guiHeight = mc.getWindow().getGuiScaledHeight();
        String rawMsg = ((ChatCopyAccessor) mc.gui.hud.getChat()).cleartags$getMessageAt(event.x(), event.y(), guiHeight);
        if (rawMsg == null || rawMsg.isBlank()) return;

        String clean = ChatFormatting.stripFormatting(rawMsg);
        String toCopy = (clean != null && !clean.isBlank()) ? clean : rawMsg;
        mc.keyboardHandler.setClipboard(toCopy);

        if (mc.player != null) {
            mc.player.sendOverlayMessage(
                Component.translatable("message.cleartags.chat_copied").withStyle(ChatFormatting.GREEN)
            );
        }
        cir.setReturnValue(true);
    }
}
