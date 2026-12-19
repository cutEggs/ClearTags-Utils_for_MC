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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ChatReminderHelper {
    public static final TextColor FRIEND_CHAT_COLOR = TextColor.fromRgb(0x55CCFF);
    private static final String[] CHAT_SEPARATORS = { "> ", ": ", "\u00bb ", "\u203a " };

    private static String cachedName = null;
    private static Pattern cachedNamePattern = null;

    private ChatReminderHelper() {}

    /**
     * Inspects an incoming chat Component when Chat Reminder is enabled:
     * - Plays a ding sound if the player's own ID is mentioned by someone else or if an incoming whisper arrives.
     * - Recolors occurrences of Friends' IDs in aqua/light-blue (#55CCFF) across span boundaries.
     *   (Self ID live animated Chroma is applied per-line in ChatComponentMixin.)
     */
    public static Component processIncomingChat(Component original) {
        if (original == null) {
            return original;
        }
        ClearTagsConfig cfg = ClearTagsConfig.get();
        boolean hasActiveKeywords = hasEnabledKeywordRules(cfg);
        if (!cfg.chatReminder && !hasActiveKeywords) {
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

        // Never double-process or ding on our own ClearTags client feedback messages
        if (plain.startsWith("[ClearTags]")) {
            return original;
        }

        boolean dinged = false;
        // 1. Mention & incoming whisper ding check (skip outgoing whispers for ding)
        if (cfg.chatReminder && !isOutgoingWhisper(original, plain, myName)) {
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

            if (incomingWhisper || mentioned) {
                float pitch = incomingWhisper ? 1.40f : 1.20f;
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, pitch, 0.85f));
                dinged = true;
            }
        }

        // 2. Highlight friends' IDs (#55CCFF) and custom keyword rules across span boundaries
        return applyHighlightsAndKeywordAlerts(mc, original, myName, cfg, dinged);
    }

    private static boolean hasEnabledKeywordRules(ClearTagsConfig cfg) {
        if (cfg.chatKeywordRules == null || cfg.chatKeywordRules.isEmpty()) return false;
        for (ClearTagsConfig.ChatKeywordRule r : cfg.chatKeywordRules) {
            if (r != null && r.enabled && r.keyword != null && !r.keyword.isBlank()) {
                return true;
            }
        }
        return false;
    }

    private static Component applyHighlightsAndKeywordAlerts(
        Minecraft mc,
        Component original,
        String myName,
        ClearTagsConfig cfg,
        boolean alreadyDinged
    ) {
        List<String> friends = cfg.chatReminder ? cfg.friends : null;
        List<ClearTagsConfig.ChatKeywordRule> rules = cfg.chatKeywordRules;
        boolean checkFriends = friends != null && !friends.isEmpty();
        boolean checkRules = hasEnabledKeywordRules(cfg);
        if (!checkFriends && !checkRules) {
            return original;
        }

        List<StyledSpan> spans = new ArrayList<>();
        StringBuilder plainBuilder = new StringBuilder();
        original.visit((style, text) -> {
            if (text != null && !text.isEmpty()) {
                appendStrippingLegacyCodes(text, style, spans, plainBuilder);
            }
            return Optional.empty();
        }, Style.EMPTY);

        String plain = plainBuilder.toString();
        if (plain.isEmpty()) return original;

        int len = plain.length();
        // 0 = unchanged, >0 = RGB | 0x01000000 (bit 25 = bold for keyword highlight)
        int[] colorMask = null;
        boolean keywordSoundTriggered = false;

        // First apply custom keyword rules (friends override on exact ID matches if overlapping)
        if (checkRules) {
            for (ClearTagsConfig.ChatKeywordRule rule : rules) {
                if (rule == null || !rule.enabled || rule.keyword == null || rule.keyword.isBlank()) continue;
                String needle = rule.keyword.trim();
                int nLen = needle.length();
                if (nLen == 0 || nLen > len) continue;

                boolean matchedThisRule = false;
                for (int idx = 0; idx <= len - nLen; idx++) {
                    if (plain.regionMatches(true, idx, needle, 0, nLen)) {
                        if (colorMask == null) {
                            colorMask = new int[len];
                        }
                        int encoded = (rule.colorRgb & 0xFFFFFF) | 0x03000000; // flag set + bold
                        for (int k = idx; k < idx + nLen; k++) {
                            if (colorMask[k] == 0) {
                                colorMask[k] = encoded;
                            }
                        }
                        matchedThisRule = true;
                        idx += nLen - 1;
                    }
                }
                if (matchedThisRule && rule.playSound) {
                    keywordSoundTriggered = true;
                }
            }
        }

        if (keywordSoundTriggered && !alreadyDinged) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.35f, 0.85f));
        }

        // Then apply friend ID light-blue highlight
        if (checkFriends) {
            int friendEncoded = (FRIEND_CHAT_COLOR.getValue() & 0xFFFFFF) | 0x01000000;
            for (String friend : friends) {
                if (friend == null || friend.isBlank() || friend.equalsIgnoreCase(myName)) continue;
                String needle = friend.trim();
                int nLen = needle.length();
                if (nLen == 0 || nLen > len) continue;
                for (int idx = 0; idx <= len - nLen; idx++) {
                    if (plain.regionMatches(true, idx, needle, 0, nLen)) {
                        boolean startOk = (idx == 0) || !isIdChar(plain.charAt(idx - 1));
                        boolean endOk = (idx + nLen == len) || !isIdChar(plain.charAt(idx + nLen));
                        if (startOk && endOk) {
                            if (colorMask == null) {
                                colorMask = new int[len];
                            }
                            for (int k = idx; k < idx + nLen; k++) {
                                colorMask[k] = friendEncoded;
                            }
                        }
                    }
                }
            }
        }

        if (colorMask == null) {
            return original;
        }

        MutableComponent rebuilt = Component.empty();
        int cursor = 0;
        for (StyledSpan span : spans) {
            String text = span.text();
            int spanLen = text.length();
            int runStart = 0;
            int runVal = colorMask[cursor];

            for (int i = 1; i <= spanLen; i++) {
                int curVal = (i < spanLen) ? colorMask[cursor + i] : -1;
                if (i == spanLen || curVal != runVal) {
                    String segment = text.substring(runStart, i);
                    Style st = span.style();
                    if (runVal != 0) {
                        st = st.withColor(TextColor.fromRgb(runVal & 0xFFFFFF));
                        if ((runVal & 0x02000000) != 0) {
                            st = st.withBold(true);
                        }
                    }
                    rebuilt.append(Component.literal(segment).setStyle(st));
                    runStart = i;
                    runVal = curVal;
                }
            }
            cursor += spanLen;
        }
        return rebuilt;
    }

    private static void appendStrippingLegacyCodes(
        String text,
        Style baseStyle,
        List<StyledSpan> outSpans,
        StringBuilder plainBuilder
    ) {
        if (text.indexOf('\u00a7') < 0) {
            outSpans.add(new StyledSpan(text, baseStyle));
            plainBuilder.append(text);
            return;
        }

        StringBuilder run = new StringBuilder();
        Style currentStyle = baseStyle;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u00a7' && i + 1 < text.length()) {
                if (!run.isEmpty()) {
                    String s = run.toString();
                    outSpans.add(new StyledSpan(s, currentStyle));
                    plainBuilder.append(s);
                    run.setLength(0);
                }
                char code = Character.toLowerCase(text.charAt(++i));
                currentStyle = applyLegacyCode(currentStyle, code);
            } else {
                run.append(c);
            }
        }
        if (!run.isEmpty()) {
            String s = run.toString();
            outSpans.add(new StyledSpan(s, currentStyle));
            plainBuilder.append(s);
        }
    }

    private static Style applyLegacyCode(Style style, char code) {
        return switch (code) {
            case '0' -> style.withColor(TextColor.fromRgb(0x000000));
            case '1' -> style.withColor(TextColor.fromRgb(0x0000AA));
            case '2' -> style.withColor(TextColor.fromRgb(0x00AA00));
            case '3' -> style.withColor(TextColor.fromRgb(0x00AAAA));
            case '4' -> style.withColor(TextColor.fromRgb(0xAA0000));
            case '5' -> style.withColor(TextColor.fromRgb(0xAA00AA));
            case '6' -> style.withColor(TextColor.fromRgb(0xFFAA00));
            case '7' -> style.withColor(TextColor.fromRgb(0xAAAAAA));
            case '8' -> style.withColor(TextColor.fromRgb(0x555555));
            case '9' -> style.withColor(TextColor.fromRgb(0x5555FF));
            case 'a' -> style.withColor(TextColor.fromRgb(0x55FF55));
            case 'b' -> style.withColor(TextColor.fromRgb(0x55FFFF));
            case 'c' -> style.withColor(TextColor.fromRgb(0xFF5555));
            case 'd' -> style.withColor(TextColor.fromRgb(0xFF55FF));
            case 'e' -> style.withColor(TextColor.fromRgb(0xFFFF55));
            case 'f' -> style.withColor(TextColor.fromRgb(0xFFFFFF));
            case 'l' -> style.withBold(true);
            case 'o' -> style.withItalic(true);
            case 'n' -> style.withUnderlined(true);
            case 'm' -> style.withStrikethrough(true);
            case 'k' -> style.withObfuscated(true);
            case 'r' -> Style.EMPTY;
            default -> style;
        };
    }

    public static boolean isIdChar(char c) {
        return (c >= 'a' && c <= 'z')
            || (c >= 'A' && c <= 'Z')
            || (c >= '0' && c <= '9')
            || c == '_';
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

    private record StyledSpan(String text, Style style) {}
}
