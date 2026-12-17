package com.cleartags.client.util;

import com.cleartags.client.config.ClearTagsConfig;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Enhances the Tab player list display name:
 * - Friends' IDs are highlighted in light blue (#55CCFF).
 * - The local player's own ID is rendered with a smooth animated Chroma (rainbow) gradient.
 * Preserves server rank prefixes, icons, suffixes, and formatting (including per-character gradient spans).
 */
public final class TabFriendsHelper {
    private static final TextColor FRIEND_COLOR = TextColor.fromRgb(0x55CCFF);
    private static final long CHROMA_PERIOD_MS = 2600L;
    private static final float CHROMA_CHAR_STEP = 0.065f;
    private static final long SELF_CHROMA_PERIOD_MS = 7500L;
    private static final float SELF_CHROMA_CHAR_STEP = 0.045f;

    private TabFriendsHelper() {}

    /**
     * Builds a vibrant per-character Chroma (rainbow) styled component for prefixes such as "[ClearTags]".
     */
    public static MutableComponent chromaText(String text) {
        MutableComponent out = Component.empty();
        if (text == null || text.isEmpty()) return out;
        long now = System.currentTimeMillis();
        for (int i = 0; i < text.length(); i++) {
            TextColor c = computeChromaColor(i, now);
            out.append(Component.literal(String.valueOf(text.charAt(i))).withStyle(style -> style.withColor(c)));
        }
        return out;
    }

    public static Component styleTabName(PlayerInfo playerInfo, Component original) {
        if (playerInfo == null || original == null) return original;
        ClearTagsConfig cfg = ClearTagsConfig.get();
        if (!cfg.showTabFriends) return original;

        GameProfile profile = playerInfo.getProfile();
        if (profile == null) return original;

        String profileName = profile.name();
        if (profileName == null || profileName.isBlank()) return original;

        Minecraft mc = Minecraft.getInstance();
        boolean isSelf = false;
        if (mc != null && mc.player != null) {
            UUID selfId = mc.player.getUUID();
            isSelf = (profile.id() != null && profile.id().equals(selfId))
                || profileName.equalsIgnoreCase(mc.player.getName().getString());
        }

        boolean isFriend = !isSelf && cfg.isFriend(profileName);
        if (!isSelf && !isFriend) return original;

        return recolorUsernameInComponent(original, profileName, isSelf);
    }

    private static Component recolorUsernameInComponent(Component original, String username, boolean chroma) {
        // Flatten styled spans while stripping legacy §x codes into Style-aware runs so even per-char TAB gradients match cleanly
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

        int matchStart = findWholeWordIgnoreCase(plain, username);
        int matchEnd;
        if (matchStart >= 0) {
            matchEnd = matchStart + username.length();
        } else {
            // Fallback if server nicked/masked the name: apply color to the whole display name
            matchStart = 0;
            matchEnd = plain.length();
        }

        long now = System.currentTimeMillis();
        MutableComponent result = Component.empty();
        int cursor = 0;

        for (StyledSpan span : spans) {
            int spanStart = cursor;
            int spanEnd = cursor + span.text.length();
            cursor = spanEnd;

            // 1. Before match
            if (spanEnd <= matchStart || spanStart >= matchEnd) {
                result.append(Component.literal(span.text).setStyle(span.style));
                continue;
            }

            if (spanStart < matchStart) {
                String before = span.text.substring(0, matchStart - spanStart);
                result.append(Component.literal(before).setStyle(span.style));
            }

            // 2. Overlapping match region
            int localFrom = Math.max(0, matchStart - spanStart);
            int localTo = Math.min(span.text.length(), matchEnd - spanStart);
            String matchedPart = span.text.substring(localFrom, localTo);

            if (!chroma) {
                result.append(Component.literal(matchedPart).setStyle(span.style.withColor(FRIEND_COLOR)));
            } else {
                int baseCharIdx = (spanStart + localFrom) - matchStart;
                for (int i = 0; i < matchedPart.length(); i++) {
                    char ch = matchedPart.charAt(i);
                    TextColor c = computeSelfChromaColor(baseCharIdx + i, now);
                    result.append(Component.literal(String.valueOf(ch)).setStyle(span.style.withColor(c)));
                }
            }

            // 3. After match
            if (spanEnd > matchEnd) {
                String after = span.text.substring(matchEnd - spanStart);
                result.append(Component.literal(after).setStyle(span.style));
            }
        }

        return result;
    }

    private static void appendStrippingLegacyCodes(
        String text,
        Style baseStyle,
        List<StyledSpan> outSpans,
        StringBuilder plainBuilder
    ) {
        // Fast path: no legacy section sign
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

    private static int findWholeWordIgnoreCase(String haystack, String needle) {
        String lowerH = haystack.toLowerCase(Locale.ROOT);
        String lowerN = needle.toLowerCase(Locale.ROOT);
        int len = lowerN.length();
        int idx = 0;
        while ((idx = lowerH.indexOf(lowerN, idx)) >= 0) {
            boolean startOk = (idx == 0) || !isIdChar(lowerH.charAt(idx - 1));
            boolean endOk = (idx + len == lowerH.length()) || !isIdChar(lowerH.charAt(idx + len));
            if (startOk && endOk) {
                return idx;
            }
            idx += 1;
        }
        return -1;
    }

    private static boolean isIdChar(char c) {
        return (c >= 'a' && c <= 'z')
            || (c >= 'A' && c <= 'Z')
            || (c >= '0' && c <= '9')
            || c == '_';
    }

    public static TextColor computeChromaColor(int charIndex, long nowMs) {
        return computeChromaColor(charIndex, nowMs, CHROMA_PERIOD_MS, CHROMA_CHAR_STEP);
    }

    /**
     * Slower, gentler Chroma wave used for the local player's own ID (Tab list & chat)
     * to distinguish it visually from the faster "[ClearTags]" logo prefix.
     */
    public static TextColor computeSelfChromaColor(int charIndex, long nowMs) {
        return computeChromaColor(charIndex, nowMs, SELF_CHROMA_PERIOD_MS, SELF_CHROMA_CHAR_STEP);
    }

    private static TextColor computeChromaColor(int charIndex, long nowMs, long periodMs, float charStep) {
        float phase = (nowMs % periodMs) / (float) periodMs;
        float hue = phase - charIndex * charStep;
        hue -= (float) Math.floor(hue);
        return TextColor.fromRgb(hsvToRgb(hue, 0.80f, 1.0f));
    }

    private static int hsvToRgb(float h, float s, float v) {
        float scaled = h * 6.0f;
        int sector = (int) Math.floor(scaled) % 6;
        float f = scaled - (float) Math.floor(scaled);
        float p = v * (1.0f - s);
        float q = v * (1.0f - f * s);
        float t = v * (1.0f - (1.0f - f) * s);

        float r, g, b;
        switch (sector) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        int ri = Math.max(0, Math.min(255, Math.round(r * 255.0f)));
        int gi = Math.max(0, Math.min(255, Math.round(g * 255.0f)));
        int bi = Math.max(0, Math.min(255, Math.round(b * 255.0f)));
        return (ri << 16) | (gi << 8) | bi;
    }

    private record StyledSpan(String text, Style style) {}
}
