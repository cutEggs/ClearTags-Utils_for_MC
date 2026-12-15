package com.cleartags.client.util;

import com.cleartags.client.config.ClearTagsConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.sounds.SoundEvents;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ChatReminderHelper {
    private static final TextColor HIGHLIGHT_COLOR = TextColor.fromRgb(0x55CCFF);
    private static final String[] CHAT_SEPARATORS = { "> ", ": ", "\u00bb ", "\u203a " };

    private static String cachedName = null;
    private static Pattern cachedNamePattern = null;

    private ChatReminderHelper() {}

    /**
     * Inspects an incoming chat Component:
     * - Plays a ding sound if the player's own ID is mentioned by someone else or if an incoming whisper arrives.
     * - Highlights occurrences of the player's own ID in light blue (#55CCFF), preserving all original styles/events.
     */
    public static Component processIncomingChat(Component original) {
        if (original == null || !ClearTagsConfig.get().chatReminder) {
            return original;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) {
            return original;
        }

        String myName = mc.player.getName().getString();
        if (myName == null || myName.isBlank()) {
            return original;
        }

        String rawPlain = original.getString();
        if (rawPlain == null || rawPlain.isBlank()) {
            return original;
        }
        String plain = ChatFormatting.stripFormatting(rawPlain);
        if (plain == null || plain.isBlank()) {
            return original;
        }

        if (isOutgoingWhisper(original, plain, myName)) {
            return original;
        }

        boolean incomingWhisper = isIncomingWhisper(original, plain, myName);
        Pattern namePattern = getNamePattern(myName);

        boolean mentioned = false;
        if (incomingWhisper) {
            mentioned = namePattern.matcher(plain).find();
        } else {
            // Avoid triggering a self-mention ding on our own public chat sender prefix (e.g. "<MyName> hello")
            int sepIdx = findFirstSeparator(plain);
            if (sepIdx > 0) {
                String header = plain.substring(0, sepIdx);
                String body = plain.substring(sepIdx);
                if (namePattern.matcher(header).find()) {
                    mentioned = namePattern.matcher(body).find();
                } else {
                    mentioned = namePattern.matcher(plain).find();
                }
            } else {
                mentioned = namePattern.matcher(plain).find();
            }
        }

        if (!incomingWhisper && !mentioned) {
            return original;
        }

        // Play crisp ding sound via UI sound channel (works cleanly even in Freecam)
        float pitch = incomingWhisper ? 1.40f : 1.20f;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, pitch, 0.85f));

        if (mentioned) {
            return highlightName(original, namePattern);
        }
        return original;
    }

    private static Pattern getNamePattern(String myName) {
        if (!myName.equals(cachedName) || cachedNamePattern == null) {
            cachedName = myName;
            cachedNamePattern = Pattern.compile(
                "(?<![A-Za-z0-9_])" + Pattern.quote(myName) + "(?![A-Za-z0-9_])",
                Pattern.CASE_INSENSITIVE
            );
        }
        return cachedNamePattern;
    }

    private static int findFirstSeparator(String plain) {
        int best = -1;
        for (String sep : CHAT_SEPARATORS) {
            int idx = plain.indexOf(sep);
            if (idx > 0 && (best < 0 || idx < best)) {
                best = idx;
            }
        }
        return best;
    }

    private static boolean isOutgoingWhisper(Component component, String plain, String myName) {
        if (component.getContents() instanceof TranslatableContents tc) {
            if ("commands.message.display.outgoing".equals(tc.getKey())) {
                return true;
            }
        }
        String lower = plain.trim().toLowerCase(Locale.ROOT);
        String myLower = myName.toLowerCase(Locale.ROOT);

        if (lower.startsWith("you whisper to ")
            || lower.startsWith("you whispered to ")
            || lower.startsWith("\u4f60\u6084\u6084\u5730\u5c0d")   // 你悄悄地對
            || lower.startsWith("\u4f60\u6084\u6084\u5730\u5bf9")   // 你悄悄地对
            || lower.startsWith("to ")
            || lower.startsWith("[to ")
            || lower.startsWith("(to ")
            || lower.startsWith("[me ->")
            || lower.startsWith("[you ->")
            || lower.startsWith("me ->")
            || lower.startsWith("you ->")
            || lower.startsWith("[\u4f60 ->")
            || lower.startsWith("[\u4f60 \u2192")) {
            return true;
        }

        // Check "<myName> -> <other>" or "[<myName> -> <other>]"
        int arrowIdx = findArrowIndex(lower);
        if (arrowIdx > 0 && arrowIdx < 48) {
            String left = lower.substring(0, arrowIdx);
            if (left.contains(myLower) || left.endsWith("me ") || left.endsWith("[me") || left.endsWith("you ")) {
                return true;
            }
        }
        return false;
    }

    private static boolean isIncomingWhisper(Component component, String plain, String myName) {
        if (component.getContents() instanceof TranslatableContents tc) {
            if ("commands.message.display.incoming".equals(tc.getKey())) {
                return true;
            }
        }

        String lower = plain.trim().toLowerCase(Locale.ROOT);
        String myLower = myName.toLowerCase(Locale.ROOT);

        // Vanilla & common English / Chinese whisper phrases
        if (lower.contains("whispers to you")
            || lower.contains("whispered to you")
            || lower.contains("\u6084\u6084\u5730\u5c0d\u4f60\u8aaa") // 悄悄地對你說
            || lower.contains("\u6084\u6084\u5730\u5bf9\u4f60\u8bf4") // 悄悄地对你说
            || lower.contains("\u5c0d\u4f60\u8aaa")                 // 對你說
            || lower.contains("\u5bf9\u4f60\u8bf4")                 // 对你说
            || lower.startsWith("from ")
            || lower.startsWith("[from ")
            || lower.startsWith("(from ")
            || lower.startsWith("[pm]")
            || lower.startsWith("[msg]")
            || lower.startsWith("[whisper]")
            || lower.startsWith("[\u79c1\u8a0a]")                   // [私訊]
            || lower.startsWith("[\u79c1\u804a]")                   // [私聊]
            || lower.startsWith("[\u5bc6\u8a9e]")) {                // [密語]
            return true;
        }

        // Arrow-style plugins: "[Steve -> me]", "[Steve -> You]", "[Steve -> <MyName>]", "Steve → me:"
        int arrowIdx = findArrowIndex(lower);
        if (arrowIdx > 0 && arrowIdx < 64) {
            String right = lower.substring(arrowIdx);
            if (right.startsWith("-> me")
                || right.startsWith("-> you")
                || right.startsWith("-> \u4f60")
                || right.startsWith("-> " + myLower)
                || right.startsWith("\u2192 me")
                || right.startsWith("\u2192 you")
                || right.startsWith("\u2192 \u4f60")
                || right.startsWith("\u2192 " + myLower)
                || right.startsWith("\u2794 me")
                || right.startsWith("\u2794 you")
                || right.startsWith("\u2794 " + myLower)) {
                return true;
            }
        }

        return false;
    }

    private static int findArrowIndex(String lower) {
        int idx = lower.indexOf("-> ");
        if (idx >= 0) return idx;
        idx = lower.indexOf("\u2192 ");
        if (idx >= 0) return idx;
        return lower.indexOf("\u2794 ");
    }

    private static Component highlightName(Component original, Pattern namePattern) {
        MutableComponent rebuilt = Component.empty();
        original.visit((style, text) -> {
            if (text == null || text.isEmpty()) {
                return Optional.empty();
            }
            Matcher matcher = namePattern.matcher(text);
            int lastEnd = 0;
            boolean matchedAny = false;
            while (matcher.find()) {
                matchedAny = true;
                if (matcher.start() > lastEnd) {
                    rebuilt.append(Component.literal(text.substring(lastEnd, matcher.start())).setStyle(style));
                }
                Style highlightStyle = style.withColor(HIGHLIGHT_COLOR);
                rebuilt.append(Component.literal(matcher.group()).setStyle(highlightStyle));
                lastEnd = matcher.end();
            }
            if (!matchedAny) {
                rebuilt.append(Component.literal(text).setStyle(style));
            } else if (lastEnd < text.length()) {
                rebuilt.append(Component.literal(text.substring(lastEnd)).setStyle(style));
            }
            return Optional.empty();
        }, Style.EMPTY);
        return rebuilt;
    }
}
