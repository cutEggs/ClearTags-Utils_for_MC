package com.cleartags.client.mixin;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.util.ChatCopyAccessor;
import com.cleartags.client.util.ChatReminderHelper;
import com.cleartags.client.util.TabFriendsHelper;
import net.minecraft.client.Minecraft;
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
import java.util.Locale;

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
    private void cleartags$animateChromaChatLines(GuiMessage message, CallbackInfo ci) {
        if (message == null || message.content() == null || this.trimmedMessages.isEmpty()) return;

        // Collect the contiguous range [0 .. lastIdx] belonging to this message (prepended in reverse order,
        // so lastIdx is the first visual line of the message).
        int lastIdx = -1;
        for (int i = 0; i < this.trimmedMessages.size(); i++) {
            GuiMessage.Line line = this.trimmedMessages.get(i);
            if (line != null && line.parent() == message) {
                lastIdx = i;
            } else if (lastIdx >= 0) {
                break;
            }
        }
        if (lastIdx < 0) return;

        String selfNameLower = null;
        if (ClearTagsConfig.get().chatReminder) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.player != null) {
                String n = mc.player.getName().getString();
                if (n != null && !n.isBlank()) {
                    selfNameLower = n.toLowerCase(Locale.ROOT);
                }
            }
        }

        final String prefix = "[ClearTags]";
        final int prefixLen = prefix.length();

        for (int lineIdx = 0; lineIdx <= lastIdx; lineIdx++) {
            GuiMessage.Line line = this.trimmedMessages.get(lineIdx);
            if (line == null || line.content() == null) continue;

            // Flatten visual line once to build exact character chroma mask
            StringBuilder sb = new StringBuilder();
            line.content().accept((pos, style, codePoint) -> {
                sb.appendCodePoint(codePoint);
                return true;
            });
            int len = sb.length();
            if (len == 0) continue;

            // 0 = normal, 1 = fast logo Chroma ("[ClearTags]"), 2 = slower self-ID Chroma
            byte[] chromaMask = null;

            // 1. Live animated Chroma on "[ClearTags]" prefix at the start of the first line
            if (lineIdx == lastIdx && len >= prefixLen && sb.substring(0, prefixLen).equals(prefix)) {
                chromaMask = new byte[len];
                for (int k = 0; k < prefixLen; k++) {
                    chromaMask[k] = 1;
                }
            }

            // 2. Live animated slower Chroma on every whole-word occurrence of local player's own ID (when ChatReminder is ON)
            if (selfNameLower != null) {
                String lineText = sb.toString();
                int nLen = selfNameLower.length();
                for (int pos = 0; pos <= len - nLen; pos++) {
                    if (lineText.regionMatches(true, pos, selfNameLower, 0, nLen)) {
                        boolean startOk = (pos == 0) || !ChatReminderHelper.isIdChar(lineText.charAt(pos - 1));
                        boolean endOk = (pos + nLen == len) || !ChatReminderHelper.isIdChar(lineText.charAt(pos + nLen));
                        if (startOk && endOk) {
                            if (chromaMask == null) {
                                chromaMask = new byte[len];
                            }
                            for (int k = pos; k < pos + nLen; k++) {
                                if (chromaMask[k] == 0) {
                                    chromaMask[k] = 2;
                                }
                            }
                        }
                    }
                }
            }

            if (chromaMask != null) {
                this.trimmedMessages.set(
                    lineIdx,
                    new GuiMessage.Line(
                        line.parent(),
                        cleartags$wrapDynamicChromaMask(line.content(), chromaMask),
                        line.endOfEntry()
                    )
                );
            }
        }
    }

    @Unique
    private static FormattedCharSequence cleartags$wrapDynamicChromaMask(FormattedCharSequence original, byte[] chromaMask) {
        return sink -> {
            long now = System.currentTimeMillis();
            int[] charIdx = {0};
            return original.accept((pos, style, codePoint) -> {
                int i = charIdx[0];
                charIdx[0] += Character.charCount(codePoint);
                byte mode = (i < chromaMask.length) ? chromaMask[i] : 0;
                Style effective;
                if (mode == 1) {
                    effective = style.withColor(TabFriendsHelper.computeChromaColor(i, now));
                } else if (mode == 2) {
                    effective = style.withColor(TabFriendsHelper.computeSelfChromaColor(i, now));
                } else {
                    effective = style;
                }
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
