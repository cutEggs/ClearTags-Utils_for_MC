package com.cleartags.client.util;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.ChestSearchScope;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Compiled Boolean + Field-Scoped query engine & live EditBox syntax highlighter for ClearTags Container Search.
 *
 * Supported syntax:
 *   - `||`        : OR separator (splits independent item conditions; lowest precedence)
 *   - `&&`        : AND combinator (same item must satisfy all clauses; binds tighter than `||`)
 *   - `!`         : NOT prefix on a clause (e.g. `!enchanted`, `!$D curse`)
 *   - `$N/$D/$A`  : Scope override prefix (case-insensitive: Name / Desc / All); omitted -> follows active button mode
 *   - `"..."`     : Per-clause exact phrase / exact line match (works even when global Exact Match is OFF)
 *   - `*`         : Wildcard matching (`*wood`, `raw*`, `*sharp*`)
 *   - Roman <-> Arabic numeral compatibility in Desc (`I`..`XX` <-> `1`..`20`, e.g. `Sharpness III` <-> `Sharpness 3`)
 *   - Parentheses `( )` are intentionally left as literal characters so RPG server item names & lore never break.
 */
public final class ContainerSearchQuery {
    // Syntax highlight colors (RGB, used with Style.withColor — 8 maximally separated hues)
    public static final int COLOR_OR = 0xFF8811;          // Vivid Orange
    public static final int COLOR_AND = 0x44FF66;         // Bright Lime Green
    public static final int COLOR_NOT = 0xFF4444;         // Pure Red
    public static final int COLOR_SCOPE_NAME = 0x4DA6FF;  // Sky Blue
    public static final int COLOR_SCOPE_DESC = 0xB866FF;  // Deep Violet Purple
    public static final int COLOR_SCOPE_ALL = 0x33FFEE;   // Bright Cyan / Aqua (far from Purple)
    public static final int COLOR_QUOTE = 0xFFEE44;       // Lemon Yellow
    public static final int COLOR_WILDCARD = 0xFF66CC;    // Hot Pink / Magenta (far from Yellow)
    public static final int COLOR_TEXT_NORMAL = 0xE6E6E6;
    public static final int COLOR_TEXT_EXACT = 0xFFE499;

    private static final String[] ROMAN_TABLE = {
        "", "i", "ii", "iii", "iv", "v", "vi", "vii", "viii", "ix", "x",
        "xi", "xii", "xiii", "xiv", "xv", "xvi", "xvii", "xviii", "xix", "xx"
    };

    private static final Map<String, String> ROMAN_TO_ARABIC = Map.ofEntries(
        Map.entry("i", "1"), Map.entry("ii", "2"), Map.entry("iii", "3"), Map.entry("iv", "4"),
        Map.entry("v", "5"), Map.entry("vi", "6"), Map.entry("vii", "7"), Map.entry("viii", "8"),
        Map.entry("ix", "9"), Map.entry("x", "10"), Map.entry("xi", "11"), Map.entry("xii", "12"),
        Map.entry("xiii", "13"), Map.entry("xiv", "14"), Map.entry("xv", "15"), Map.entry("xvi", "16"),
        Map.entry("xvii", "17"), Map.entry("xviii", "18"), Map.entry("xix", "19"), Map.entry("xx", "20")
    );

    private static final Map<String, String> ARABIC_TO_ROMAN = Map.ofEntries(
        Map.entry("1", "i"), Map.entry("2", "ii"), Map.entry("3", "iii"), Map.entry("4", "iv"),
        Map.entry("5", "v"), Map.entry("6", "vi"), Map.entry("7", "vii"), Map.entry("8", "viii"),
        Map.entry("9", "ix"), Map.entry("10", "x"), Map.entry("11", "xi"), Map.entry("12", "xii"),
        Map.entry("13", "xiii"), Map.entry("14", "xiv"), Map.entry("15", "xv"), Map.entry("16", "xvi"),
        Map.entry("17", "xvii"), Map.entry("18", "xviii"), Map.entry("19", "xix"), Map.entry("20", "xx")
    );

    private final List<OrGroup> orGroups;
    private final boolean needsDesc;

    private ContainerSearchQuery(List<OrGroup> orGroups) {
        this.orGroups = orGroups;
        boolean desc = false;
        for (OrGroup g : orGroups) {
            for (Clause c : g.clauses()) {
                if (c.scope() == ChestSearchScope.DESC || c.scope() == ChestSearchScope.ALL) {
                    desc = true;
                    break;
                }
            }
            if (desc) break;
        }
        this.needsDesc = desc;
    }

    public boolean isEmpty() {
        return orGroups.isEmpty();
    }

    public boolean needsDesc() {
        return needsDesc;
    }

    public record OrGroup(List<Clause> clauses) {}

    public record Token(String textLower, boolean quotedExact, boolean hasWildcard) {}

    public record Clause(
        ChestSearchScope scope,
        boolean negated,
        boolean wholeExact,
        String rawLower,
        List<Token> tokens
    ) {}

    /**
     * Compiles a raw query string into an executable DNF query tree.
     * Tolerates incomplete trailing operators while the user is actively typing (e.g. `diamond || `, `sword && $D`).
     */
    public static ContainerSearchQuery compile(@Nullable String rawQuery, ChestSearchScope defaultScope, boolean globalExact) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return new ContainerSearchQuery(List.of());
        }
        ChestSearchScope fallback = defaultScope != null ? defaultScope : ChestSearchScope.ALL;
        List<String> rawOrParts = splitOutsideQuotes(rawQuery, "||");
        List<OrGroup> groups = new ArrayList<>();

        for (String orPart : rawOrParts) {
            if (orPart.isBlank()) continue;
            List<String> rawAndParts = splitOutsideQuotes(orPart, "&&");
            List<Clause> clauses = new ArrayList<>();
            for (String andPart : rawAndParts) {
                Clause clause = parseClause(andPart, fallback, globalExact);
                if (clause != null) {
                    clauses.add(clause);
                }
            }
            if (!clauses.isEmpty()) {
                groups.add(new OrGroup(clauses));
            }
        }
        return new ContainerSearchQuery(groups);
    }

    @Nullable
    private static Clause parseClause(String rawPart, ChestSearchScope defaultScope, boolean globalExact) {
        String s = rawPart.trim();
        if (s.isEmpty()) return null;

        boolean negated = false;
        ChestSearchScope scope = defaultScope;

        // Allow `!` and `$N/$D/$A` prefixes in any order (e.g. `!$D curse` or `$D !curse`)
        boolean consumedPrefix = true;
        while (consumedPrefix && !s.isEmpty()) {
            consumedPrefix = false;
            if (s.charAt(0) == '!') {
                negated = !negated;
                s = s.substring(1).trim();
                consumedPrefix = true;
                continue;
            }
            if (s.length() >= 2 && s.charAt(0) == '$') {
                char code = Character.toUpperCase(s.charAt(1));
                boolean validBoundary = (s.length() == 2)
                    || Character.isWhitespace(s.charAt(2))
                    || s.charAt(2) == '"'
                    || s.charAt(2) == '!';
                if (validBoundary && (code == 'N' || code == 'D' || code == 'A')) {
                    scope = switch (code) {
                        case 'N' -> ChestSearchScope.NAME;
                        case 'D' -> ChestSearchScope.DESC;
                        default -> ChestSearchScope.ALL;
                    };
                    s = s.substring(2).trim();
                    consumedPrefix = true;
                }
            }
        }

        if (s.isEmpty()) return null;

        // Check if the entire clause body is a single quoted string `"..."`
        boolean singleQuoted = isWrappedInSingleQuotes(s);
        if (singleQuoted) {
            String inner = s.substring(1, s.length() - 1).trim().toLowerCase(Locale.ROOT);
            if (inner.isEmpty()) return null;
            return new Clause(scope, negated, true, inner, List.of(new Token(inner, true, inner.indexOf('*') >= 0)));
        }

        if (globalExact) {
            String lower = s.toLowerCase(Locale.ROOT);
            return new Clause(scope, negated, true, lower, List.of(new Token(lower, true, lower.indexOf('*') >= 0)));
        }

        List<Token> tokens = tokenizeClause(s);
        if (tokens.isEmpty()) return null;
        return new Clause(scope, negated, false, s.toLowerCase(Locale.ROOT), tokens);
    }

    private static boolean isWrappedInSingleQuotes(String s) {
        if (s.length() < 2 || s.charAt(0) != '"' || s.charAt(s.length() - 1) != '"') {
            return false;
        }
        // Ensure there are no other quotes inside (otherwise `"a" "b"` is two quoted tokens)
        for (int i = 1; i < s.length() - 1; i++) {
            if (s.charAt(i) == '"') return false;
        }
        return true;
    }

    private static List<Token> tokenizeClause(String s) {
        List<Token> tokens = new ArrayList<>();
        int n = s.length();
        int i = 0;
        while (i < n) {
            while (i < n && Character.isWhitespace(s.charAt(i))) i++;
            if (i >= n) break;

            if (s.charAt(i) == '"') {
                int end = s.indexOf('"', i + 1);
                String inner;
                if (end < 0) {
                    // Unclosed quote while user is still typing: treat rest as quoted phrase
                    inner = s.substring(i + 1).trim().toLowerCase(Locale.ROOT);
                    i = n;
                } else {
                    inner = s.substring(i + 1, end).trim().toLowerCase(Locale.ROOT);
                    i = end + 1;
                }
                if (!inner.isEmpty()) {
                    tokens.add(new Token(inner, true, inner.indexOf('*') >= 0));
                }
            } else {
                int start = i;
                while (i < n && !Character.isWhitespace(s.charAt(i)) && s.charAt(i) != '"') {
                    i++;
                }
                String word = s.substring(start, i).toLowerCase(Locale.ROOT);
                if (!word.isEmpty()) {
                    tokens.add(new Token(word, false, word.indexOf('*') >= 0));
                }
            }
        }
        return tokens;
    }

    private static List<String> splitOutsideQuotes(String input, String delimiter) {
        List<String> parts = new ArrayList<>();
        boolean inQuotes = false;
        int start = 0;
        int delimLen = delimiter.length();
        int len = input.length();
        for (int i = 0; i < len; i++) {
            char c = input.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (!inQuotes && i + delimLen <= len && input.regionMatches(i, delimiter, 0, delimLen)) {
                parts.add(input.substring(start, i));
                i += delimLen - 1;
                start = i + 1;
            }
        }
        parts.add(input.substring(start));
        return parts;
    }

    /**
     * Evaluates this compiled query against a single item's extracted Name & Desc fields.
     *
     * @param exactNameLower  clean lowercase item display name (or null)
     * @param itemIdLower     lowercase item registry path e.g. "diamond_sword" (or null)
     * @param nameBlobLower   searchable lowercase Name+ID blob (or null)
     * @param descBlobLower   newline-delimited lowercase Lore+Enchantments blob (or null)
     * @param extraExactNames optional legacy shulker inner exact names (for old cached JSON fallback)
     */
    public boolean matchesItem(
        @Nullable String exactNameLower,
        @Nullable String itemIdLower,
        @Nullable String nameBlobLower,
        @Nullable String descBlobLower,
        @Nullable List<String> extraExactNames
    ) {
        if (orGroups.isEmpty()) return false;
        for (OrGroup group : orGroups) {
            boolean allMatched = true;
            for (Clause clause : group.clauses()) {
                boolean matched = evaluateClause(clause, exactNameLower, itemIdLower, nameBlobLower, descBlobLower, extraExactNames);
                if (clause.negated()) {
                    matched = !matched;
                }
                if (!matched) {
                    allMatched = false;
                    break;
                }
            }
            if (allMatched) {
                return true;
            }
        }
        return false;
    }

    private static boolean evaluateClause(
        Clause clause,
        @Nullable String exactNameLower,
        @Nullable String itemIdLower,
        @Nullable String nameBlobLower,
        @Nullable String descBlobLower,
        @Nullable List<String> extraExactNames
    ) {
        boolean checkName = (clause.scope() == ChestSearchScope.ALL || clause.scope() == ChestSearchScope.NAME);
        boolean checkDesc = (clause.scope() == ChestSearchScope.ALL || clause.scope() == ChestSearchScope.DESC);

        if (clause.wholeExact()) {
            String pat = clause.rawLower();
            if (checkName && matchesNamePattern(exactNameLower, itemIdLower, extraExactNames, pat)) {
                return true;
            }
            if (checkDesc && matchesDescExactOrWildcard(descBlobLower, pat)) {
                return true;
            }
            return false;
        }

        // When matching Desc (either `$D` or `All` mode) and tokens include a bare numeral (e.g. `sharpness 3`, `tier iv`),
        // require all non-Name Desc tokens to match on the SAME tooltip line (with standalone numeral boundaries)
        // so `Sharpness V + Unbreaking III` or `Sharpness V + Quality: 93%` never falsely matches `sharpness 3`!
        if (checkDesc && clause.tokens().size() > 1 && containsNumeralToken(clause.tokens())) {
            if (!checkName) {
                return matchesDescTokensOnSameLine(descBlobLower, clause.tokens());
            }
            // In `All` mode, filter out tokens already satisfied by Name (e.g. `diamond` in `diamond sharpness 3`)
            List<Token> descOnlyTokens = new ArrayList<>();
            for (Token token : clause.tokens()) {
                if (!matchesNameToken(token, exactNameLower, itemIdLower, nameBlobLower, extraExactNames)) {
                    descOnlyTokens.add(token);
                }
            }
            if (descOnlyTokens.isEmpty()) {
                return true; // All tokens matched Name (e.g. an item literally named "Tier 3 Sword")
            }
            if (descOnlyTokens.size() > 1 && containsNumeralToken(descOnlyTokens)) {
                return matchesDescTokensOnSameLine(descBlobLower, descOnlyTokens);
            }
            // Fall through for single remaining Desc token (e.g. `sword 3` where `sword` matched Name)
            for (Token token : descOnlyTokens) {
                if (!matchesDescToken(token, descBlobLower)) {
                    return false;
                }
            }
            return true;
        }

        for (Token token : clause.tokens()) {
            boolean matchedToken = false;
            if (checkName && matchesNameToken(token, exactNameLower, itemIdLower, nameBlobLower, extraExactNames)) {
                matchedToken = true;
            } else if (checkDesc && matchesDescToken(token, descBlobLower)) {
                matchedToken = true;
            }
            if (!matchedToken) {
                return false;
            }
        }
        return true;
    }

    private static boolean matchesNameToken(
        Token token,
        @Nullable String exactNameLower,
        @Nullable String itemIdLower,
        @Nullable String nameBlobLower,
        @Nullable List<String> extraExactNames
    ) {
        String t = token.textLower();
        if (token.quotedExact() || token.hasWildcard()) {
            return matchesNamePattern(exactNameLower, itemIdLower, extraExactNames, t);
        }
        return nameBlobLower != null && nameBlobLower.contains(t);
    }

    private static boolean matchesDescToken(Token token, @Nullable String descBlobLower) {
        String t = token.textLower();
        if (token.quotedExact()) {
            return matchesDescExactOrWildcard(descBlobLower, t);
        }
        if (token.hasWildcard()) {
            return matchesDescWildcardToken(descBlobLower, t);
        }
        return matchesDescNormalToken(descBlobLower, t);
    }

    private static boolean containsNumeralToken(List<Token> tokens) {
        for (Token tok : tokens) {
            if (!tok.quotedExact() && !tok.hasWildcard() && getRomanArabicAlias(tok.textLower()) != null) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesDescTokensOnSameLine(@Nullable String descBlob, List<Token> tokens) {
        if (descBlob == null || descBlob.isEmpty()) return false;
        String[] lines = descBlob.split("\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            boolean allOnLine = true;
            for (Token token : tokens) {
                String t = token.textLower();
                boolean ok;
                if (token.quotedExact()) {
                    String alt = swapTrailingRomanArabic(t);
                    ok = matchesCandidatePattern(trimmed, t) || (alt != null && matchesCandidatePattern(trimmed, alt));
                } else if (token.hasWildcard()) {
                    ok = matchesDescWildcardOnLine(trimmed, t);
                } else {
                    ok = matchesDescNormalTokenOnLine(trimmed, t);
                }
                if (!ok) {
                    allOnLine = false;
                    break;
                }
            }
            if (allOnLine) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesDescNormalTokenOnLine(String lineLower, String tokenLower) {
        String alt = getRomanArabicAlias(tokenLower);
        if (alt != null) {
            // Bare numerals (e.g. `3` / `iii`) must match as standalone words on the line
            return containsStandaloneWord(lineLower, tokenLower) || containsStandaloneWord(lineLower, alt);
        }
        return lineLower.contains(tokenLower);
    }

    private static boolean matchesDescWildcardOnLine(String lineLower, String tokenLower) {
        if (matchesCandidatePattern(lineLower, tokenLower)) {
            return true;
        }
        for (String word : lineLower.split("\\s+")) {
            if (!word.isEmpty() && matchesCandidatePattern(word, tokenLower)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesNamePattern(
        @Nullable String exactNameLower,
        @Nullable String itemIdLower,
        @Nullable List<String> extraExactNames,
        String patternLower
    ) {
        if (exactNameLower != null && matchesCandidatePattern(exactNameLower, patternLower)) {
            return true;
        }
        if (itemIdLower != null && matchesCandidatePattern(itemIdLower, patternLower)) {
            return true;
        }
        if (extraExactNames != null) {
            for (String extra : extraExactNames) {
                if (extra != null && matchesCandidatePattern(extra.toLowerCase(Locale.ROOT), patternLower)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matchesDescNormalToken(@Nullable String descBlob, String tokenLower) {
        if (descBlob == null || descBlob.isEmpty()) return false;
        if (descBlob.contains(tokenLower)) {
            return true;
        }
        // Roman <-> Arabic standalone word compatibility (e.g. `3` <-> `iii`, `5` <-> `v`, `4` <-> `iv`)
        String alt = getRomanArabicAlias(tokenLower);
        return alt != null && containsStandaloneWord(descBlob, alt);
    }

    private static boolean matchesDescExactOrWildcard(@Nullable String descBlob, String patternLower) {
        if (descBlob == null || descBlob.isEmpty()) return false;
        String altPattern = swapTrailingRomanArabic(patternLower);
        String[] lines = descBlob.split("\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            if (matchesCandidatePattern(trimmed, patternLower)) {
                return true;
            }
            if (altPattern != null && matchesCandidatePattern(trimmed, altPattern)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesDescWildcardToken(@Nullable String descBlob, String tokenLower) {
        if (descBlob == null || descBlob.isEmpty()) return false;
        String[] lines = descBlob.split("\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            if (matchesCandidatePattern(trimmed, tokenLower)) {
                return true;
            }
            for (String word : trimmed.split("\\s+")) {
                if (!word.isEmpty() && matchesCandidatePattern(word, tokenLower)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Matches a lowercase item name, ID path, or description line against a query pattern:
     * - If pattern contains '*': wildcard matching (*wood, *wool, *plank -> also matches plural *_planks, raw*, *ore*).
     * - Otherwise: strict exact equality (normalizing '_' <-> ' ').
     */
    public static boolean matchesCandidatePattern(@Nullable String candidateLower, @Nullable String patternLower) {
        if (candidateLower == null || candidateLower.isEmpty() || patternLower == null || patternLower.isEmpty()) {
            return false;
        }
        String candSpace = candidateLower.replace('_', ' ');
        String patUnderscore = patternLower.replace(' ', '_');

        if (patternLower.indexOf('*') >= 0) {
            if (ClearTagsConfig.matchesWildcardPattern(candidateLower, patternLower)
                || ClearTagsConfig.matchesWildcardPattern(candidateLower, patUnderscore)
                || ClearTagsConfig.matchesWildcardPattern(candSpace, patternLower)) {
                return true;
            }
            if (!patternLower.endsWith("*") && !patternLower.endsWith("s")) {
                String patPlural = patternLower + "s";
                String patUnderPlural = patUnderscore + "s";
                return ClearTagsConfig.matchesWildcardPattern(candidateLower, patPlural)
                    || ClearTagsConfig.matchesWildcardPattern(candidateLower, patUnderPlural)
                    || ClearTagsConfig.matchesWildcardPattern(candSpace, patPlural);
            }
            return false;
        }

        return candidateLower.equals(patternLower)
            || candidateLower.equals(patUnderscore)
            || candSpace.equals(patternLower);
    }

    /**
     * Converts a positive integer level to lowercase Roman numerals (1..255).
     */
    @Nullable
    public static String toRomanLower(int num) {
        if (num <= 0 || num > 255) return null;
        if (num < ROMAN_TABLE.length) return ROMAN_TABLE[num];
        int[] vals = {100, 90, 50, 40, 10, 9, 5, 4, 1};
        String[] syms = {"c", "xc", "l", "xl", "x", "ix", "v", "iv", "i"};
        StringBuilder sb = new StringBuilder();
        int n = num;
        for (int i = 0; i < vals.length && n > 0; i++) {
            while (n >= vals[i]) {
                sb.append(syms[i]);
                n -= vals[i];
            }
        }
        return sb.toString();
    }

    @Nullable
    private static String getRomanArabicAlias(String tokenLower) {
        String arabic = ROMAN_TO_ARABIC.get(tokenLower);
        if (arabic != null) return arabic;
        return ARABIC_TO_ROMAN.get(tokenLower);
    }

    /**
     * If a phrase ends with a standalone Roman or Arabic numeral (e.g. "sharpness iii" or "sharpness 3"),
     * returns the alternate form ("sharpness 3" or "sharpness iii") for exact-line matching.
     */
    @Nullable
    private static String swapTrailingRomanArabic(String phraseLower) {
        int lastSpace = phraseLower.lastIndexOf(' ');
        if (lastSpace < 0 || lastSpace == phraseLower.length() - 1) {
            return getRomanArabicAlias(phraseLower);
        }
        String tail = phraseLower.substring(lastSpace + 1);
        String alt = getRomanArabicAlias(tail);
        if (alt == null) return null;
        return phraseLower.substring(0, lastSpace + 1) + alt;
    }

    private static boolean containsStandaloneWord(String text, String word) {
        int wordLen = word.length();
        int textLen = text.length();
        if (wordLen == 0 || wordLen > textLen) return false;
        int idx = text.indexOf(word);
        while (idx >= 0) {
            boolean leftOk = (idx == 0) || !isWordChar(text.charAt(idx - 1));
            int end = idx + wordLen;
            boolean rightOk = (end == textLen) || !isWordChar(text.charAt(end));
            if (leftOk && rightOk) {
                return true;
            }
            idx = text.indexOf(word, idx + 1);
        }
        return false;
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    // ==================== Live EditBox Syntax Highlighter ====================

    /**
     * Highlights boolean operators (`||`, `&&`, `!`), scope prefixes (`$N`, `$D`, `$A`),
     * quoted exact phrases (`"..."`), and wildcards (`*`) inside an EditBox,
     * accurately handling horizontal scrolling via the full text and displayPos offset.
     */
    public static FormattedCharSequence formatForEditBox(
        String fullText,
        String visibleSlice,
        int displayPos,
        boolean globalExact
    ) {
        if (visibleSlice == null || visibleSlice.isEmpty()) {
            return FormattedCharSequence.EMPTY;
        }
        if (fullText == null || fullText.isEmpty() || displayPos < 0 || displayPos + visibleSlice.length() > fullText.length()) {
            return FormattedCharSequence.forward(visibleSlice, Style.EMPTY.withColor(globalExact ? COLOR_TEXT_EXACT : COLOR_TEXT_NORMAL));
        }

        int[] colors = computeSyntaxColors(fullText, globalExact);
        List<FormattedCharSequence> runs = new ArrayList<>();
        int sliceLen = visibleSlice.length();
        int runStart = 0;
        int runColor = colors[displayPos];

        for (int i = 1; i <= sliceLen; i++) {
            int curColor = (i < sliceLen) ? colors[displayPos + i] : -1;
            if (curColor != runColor) {
                runs.add(FormattedCharSequence.forward(
                    visibleSlice.substring(runStart, i),
                    Style.EMPTY.withColor(runColor)
                ));
                runStart = i;
                runColor = curColor;
            }
        }
        return FormattedCharSequence.composite(runs);
    }

    /**
     * Builds a syntax-highlighted Component for the full search query (used for search box hover tooltips
     * so long horizontally-scrolled queries can be inspected cleanly in full).
     */
    public static Component toHighlightedComponent(String fullText, boolean globalExact) {
        if (fullText == null || fullText.isEmpty()) {
            return Component.empty();
        }
        int[] colors = computeSyntaxColors(fullText, globalExact);
        MutableComponent out = Component.empty();
        int len = fullText.length();
        int runStart = 0;
        int runColor = colors[0];
        for (int i = 1; i <= len; i++) {
            int curColor = (i < len) ? colors[i] : -1;
            if (curColor != runColor) {
                final int color = runColor;
                out.append(Component.literal(fullText.substring(runStart, i)).withStyle(s -> s.withColor(color)));
                runStart = i;
                runColor = curColor;
            }
        }
        return out;
    }

    private static int[] computeSyntaxColors(String fullText, boolean globalExact) {
        int len = fullText.length();
        int baseColor = globalExact ? COLOR_TEXT_EXACT : COLOR_TEXT_NORMAL;
        int[] colors = new int[len];
        for (int i = 0; i < len; i++) {
            colors[i] = baseColor;
        }

        boolean inQuotes = false;
        boolean atClauseStart = true;

        for (int i = 0; i < len; i++) {
            char c = fullText.charAt(i);
            if (c == '"') {
                colors[i] = COLOR_QUOTE;
                inQuotes = !inQuotes;
                atClauseStart = false;
                continue;
            }
            if (inQuotes) {
                colors[i] = (c == '*') ? COLOR_WILDCARD : COLOR_QUOTE;
                continue;
            }
            if (Character.isWhitespace(c)) {
                continue;
            }
            if (c == '|' && i + 1 < len && fullText.charAt(i + 1) == '|') {
                colors[i] = COLOR_OR;
                colors[i + 1] = COLOR_OR;
                i++;
                atClauseStart = true;
                continue;
            }
            if (c == '&' && i + 1 < len && fullText.charAt(i + 1) == '&') {
                colors[i] = COLOR_AND;
                colors[i + 1] = COLOR_AND;
                i++;
                atClauseStart = true;
                continue;
            }
            if (atClauseStart && c == '!') {
                colors[i] = COLOR_NOT;
                // Stay atClauseStart so `!$D` highlights both `!` and `$D`
                continue;
            }
            if (atClauseStart && c == '$' && i + 1 < len) {
                char code = Character.toUpperCase(fullText.charAt(i + 1));
                boolean validBoundary = (i + 2 == len)
                    || Character.isWhitespace(fullText.charAt(i + 2))
                    || fullText.charAt(i + 2) == '"'
                    || fullText.charAt(i + 2) == '!';
                if (validBoundary && (code == 'N' || code == 'D' || code == 'A')) {
                    int col = switch (code) {
                        case 'N' -> COLOR_SCOPE_NAME;
                        case 'D' -> COLOR_SCOPE_DESC;
                        default -> COLOR_SCOPE_ALL;
                    };
                    colors[i] = col;
                    colors[i + 1] = col;
                    i++;
                    // Stay atClauseStart so `$D !curse` also highlights `!`
                    continue;
                }
            }
            if (c == '*') {
                colors[i] = COLOR_WILDCARD;
            }
            atClauseStart = false;
        }
        return colors;
    }
}
