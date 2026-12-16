package com.cleartags.client.mixin;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.util.ChatCopyAccessor;
import com.cleartags.client.util.ChatReminderHelper;
import com.cleartags.client.util.TabFriendsHelper;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin implements ChatCopyAccessor {
    private static final int INFINITE_CHAT_CAP = 100_000;

    @Shadow
    @Final
    private List<GuiMessage.Line> trimmedMessages;

    @Shadow
    private int chatScrollbarPos;

    @Shadow
    protected abstract double getScale();

    @Shadow
    protected abstract int getWidth();

    @Shadow
    public abstract int getLinesPerPage();

    @Shadow
    protected abstract int getLineHeight();

    @ModifyVariable(method = "addMessage", at = @At("HEAD"), argsOnly = true)
    private Component cleartags$chatReminder(Component content) {
        return ChatReminderHelper.processIncomingChat(content);
    }

    @ModifyConstant(
        method = {"addMessageToDisplayQueue", "addMessageToQueue"},
        constant = @Constant(intValue = 100)
    )
    private int cleartags$infiniteChatLimit(int original) {
        return ClearTagsConfig.get().infiniteChat ? INFINITE_CHAT_CAP : original;
    }

    @Inject(method = "addMessageToDisplayQueue", at = @At("TAIL"))
    private void cleartags$animateChromaPrefix(GuiMessage message, CallbackInfo ci) {
        if (message == null || message.content() == null || this.trimmedMessages.isEmpty()) return;
        String plain = message.content().getString();
        if (!plain.startsWith("[ClearTags]")) return;

        // Lines are prepended at index 0, so the last contiguous entry for this parent is the first line.
        int firstLineIdx = -1;
        for (int i = 0; i < this.trimmedMessages.size(); i++) {
            GuiMessage.Line line = this.trimmedMessages.get(i);
            if (line != null && line.parent() == message) {
                firstLineIdx = i;
            } else if (firstLineIdx >= 0) {
                break;
            }
        }
        if (firstLineIdx >= 0) {
            GuiMessage.Line line = this.trimmedMessages.get(firstLineIdx);
            this.trimmedMessages.set(
                firstLineIdx,
                new GuiMessage.Line(
                    line.parent(),
                    cleartags$wrapDynamicChromaPrefix(line.content(), "[ClearTags]".length()),
                    line.endOfEntry()
                )
            );
        }
    }

    @Unique
    private static FormattedCharSequence cleartags$wrapDynamicChromaPrefix(FormattedCharSequence original, int prefixLen) {
        return sink -> {
            long now = System.currentTimeMillis();
            int[] idx = {0};
            return original.accept((pos, style, codePoint) -> {
                int i = idx[0]++;
                Style effective = (i < prefixLen)
                    ? style.withColor(TabFriendsHelper.computeChromaColor(i, now))
                    : style;
                return sink.accept(pos, effective, codePoint);
            });
        };
    }

    @Override
    @Nullable
    public String cleartags$getMessageAt(double mouseX, double mouseY, int guiHeight) {
        if (this.trimmedMessages.isEmpty()) return null;

        double scale = this.getScale();
        if (scale <= 0.0) return null;

        int scaledWidth = Mth.ceil(this.getWidth() / scale);
        double chatX = mouseX / scale - 4.0;
        double chatY = (guiHeight - 40.0 - mouseY) / scale;

        if (chatX < -4.0 || chatX > scaledWidth + 8.0 || chatY < 0.0) {
            return null;
        }

        int lineHeight = this.getLineHeight();
        if (lineHeight <= 0) return null;

        int lineOffset = Mth.floor(chatY / lineHeight);
        if (lineOffset < 0 || lineOffset >= this.getLinesPerPage()) {
            return null;
        }

        int index = lineOffset + this.chatScrollbarPos;
        if (index < 0 || index >= this.trimmedMessages.size()) {
            return null;
        }

        GuiMessage.Line line = this.trimmedMessages.get(index);
        if (line == null || line.parent() == null || line.parent().content() == null) {
            return null;
        }
        return line.parent().content().getString();
    }
}
