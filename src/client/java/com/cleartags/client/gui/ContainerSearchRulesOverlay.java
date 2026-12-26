package com.cleartags.client.gui;

import com.cleartags.client.util.ContainerSearchQuery;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/**
 * Reusable in-screen frosted-glass modal overlay that explains ClearTags' Container Searcher syntax & rules.
 * Renders directly over AbstractContainerScreen (without calling setScreen, so server chests NEVER close!)
 * as well as over ChestSearchScreen, with clickable syntax-highlighted example chips.
 */
public final class ContainerSearchRulesOverlay {
    private static final List<String> EXAMPLE_QUERIES = List.of(
        "diamond || gold",
        "diamond sword && $D sharpness 3",
        "pickaxe && $D efficiency && !$D silk touch",
        "gold sword && $D fire aspect || $N diamond sword && $D mending"
    );

    private boolean open = false;
    private int scrollY = 0;
    private int maxScrollY = 0;

    // Cached layout bounds from last render for crisp hit-testing
    private int cardX, cardY, cardW, cardH;
    private int closeBtnX, closeBtnY, closeBtnW, closeBtnH;
    private int contentTop, contentBottom;
    private final int[][] exampleRects = new int[EXAMPLE_QUERIES.size()][4];

    public boolean isOpen() {
        return open;
    }

    public void open() {
        this.open = true;
        this.scrollY = 0;
    }

    public void close() {
        this.open = false;
        this.scrollY = 0;
    }

    public void render(GuiGraphicsExtractor graphics, Font font, int screenW, int screenH, int mouseX, int mouseY) {
        if (!open) return;

        // Draw strictly above all container items, tooltips, and widgets
        graphics.nextStratum();

        // Fullscreen dim backdrop
        graphics.fill(0, 0, screenW, screenH, 0xB8060911);

        int maxW = Math.min(416, screenW - 24);
        int maxH = Math.min(308, screenH - 24);
        this.cardW = Math.max(240, maxW);
        this.cardH = Math.max(160, maxH);
        this.cardX = (screenW - cardW) / 2;
        this.cardY = (screenH - cardH) / 2;

        // Frosted-glass card backdrop & subtle glowing border
        graphics.fill(cardX, cardY, cardX + cardW, cardY + cardH, 0xEE0C1320);
        graphics.outline(cardX, cardY, cardW, cardH, 0xFF2E4968);
        // Top accent bar (cyan -> violet split)
        int midX = cardX + cardW / 2;
        graphics.fill(cardX + 1, cardY + 1, midX, cardY + 3, 0xFF45D9FF);
        graphics.fill(midX, cardY + 1, cardX + cardW - 1, cardY + 3, 0xFFCC77FF);

        // Header
        Component title = Component.translatable("screen.cleartags.search_rules.title");
        graphics.text(font, title, cardX + 12, cardY + 10, 0xFFF2F7FF, true);

        // Close button [x]
        this.closeBtnW = 46;
        this.closeBtnH = 16;
        this.closeBtnX = cardX + cardW - closeBtnW - 10;
        this.closeBtnY = cardY + 7;
        boolean closeHover = isInside(mouseX, mouseY, closeBtnX, closeBtnY, closeBtnW, closeBtnH);
        graphics.fill(closeBtnX, closeBtnY, closeBtnX + closeBtnW, closeBtnY + closeBtnH, closeHover ? 0xFF3A2332 : 0xFF1A2538);
        graphics.outline(closeBtnX, closeBtnY, closeBtnW, closeBtnH, closeHover ? 0xFFFF6677 : 0xFF3A5270);
        Component closeLabel = Component.translatable("button.cleartags.close");
        int closeTw = font.width(closeLabel);
        graphics.text(font, closeLabel, closeBtnX + (closeBtnW - closeTw) / 2, closeBtnY + 4, closeHover ? 0xFFFFB0B8 : 0xFFD8E4F4, false);

        // Header divider
        graphics.fill(cardX + 10, cardY + 27, cardX + cardW - 10, cardY + 28, 0x553C5A7A);

        this.contentTop = cardY + 33;
        this.contentBottom = cardY + cardH - 18;
        int contentLeft = cardX + 12;
        int contentW = cardW - 24;

        // Scrollable content area with scissor clipping
        graphics.enableScissor(cardX + 4, contentTop, cardX + cardW - 4, contentBottom);

        int y = contentTop - scrollY;

        // Rule rows
        y = drawRuleRow(graphics, font, contentLeft, y, contentW,
            "||", 0xFF000000 | ContainerSearchQuery.COLOR_OR,
            Component.translatable("rules.cleartags.search.or"));
        y = drawRuleRow(graphics, font, contentLeft, y, contentW,
            "&&", 0xFF000000 | ContainerSearchQuery.COLOR_AND,
            Component.translatable("rules.cleartags.search.and"));
        y = drawRuleRow(graphics, font, contentLeft, y, contentW,
            "!", 0xFF000000 | ContainerSearchQuery.COLOR_NOT,
            Component.translatable("rules.cleartags.search.not"));
        y = drawScopeRuleRow(graphics, font, contentLeft, y, contentW,
            Component.translatable("rules.cleartags.search.scope"));
        y = drawRuleRow(graphics, font, contentLeft, y, contentW,
            "\"...\"", 0xFF000000 | ContainerSearchQuery.COLOR_QUOTE,
            Component.translatable("rules.cleartags.search.exact"));
        y = drawRuleRow(graphics, font, contentLeft, y, contentW,
            "2x Click", 0xFFFFDD55,
            Component.translatable("rules.cleartags.search.double_click_exact"));
        y = drawWildcardNumeralRow(graphics, font, contentLeft, y, contentW,
            Component.translatable("rules.cleartags.search.wildcard_numeral"));
        y = drawRuleRow(graphics, font, contentLeft, y, contentW,
            "Alt+LMB", 0xFF88E8FF,
            Component.translatable("rules.cleartags.search.alt_click"));

        y += 4;
        graphics.fill(contentLeft, y, contentLeft + contentW, y + 1, 0x443C5A7A);
        y += 6;

        // Examples section header
        Component exHeader = Component.translatable("rules.cleartags.search.examples_header");
        graphics.text(font, exHeader, contentLeft, y, 0xFF9AC2E8, false);
        y += 12;

        // Clickable example chips with live syntax highlighting
        for (int i = 0; i < EXAMPLE_QUERIES.size(); i++) {
            String ex = EXAMPLE_QUERIES.get(i);
            int chipH = 16;
            boolean inView = (y + chipH >= contentTop) && (y <= contentBottom);
            boolean hovered = inView && mouseY >= contentTop && mouseY <= contentBottom
                && isInside(mouseX, mouseY, contentLeft, y, contentW, chipH);

            exampleRects[i][0] = contentLeft;
            exampleRects[i][1] = y;
            exampleRects[i][2] = contentW;
            exampleRects[i][3] = chipH;

            graphics.fill(contentLeft, y, contentLeft + contentW, y + chipH, hovered ? 0xFF1A2C44 : 0xCC111B2B);
            graphics.outline(contentLeft, y, contentW, chipH, hovered ? 0xFF55DDFF : 0xFF283D58);

            // Render syntax-highlighted query inside chip (truncated safely if narrow)
            String displayEx = ex;
            int availW = contentW - 12;
            if (font.width(displayEx) > availW) {
                displayEx = font.plainSubstrByWidth(displayEx, Math.max(20, availW - 8)) + "...";
            }
            FormattedCharSequence highlighted = ContainerSearchQuery.formatForEditBox(displayEx, displayEx, 0, false);
            graphics.text(font, highlighted, contentLeft + 6, y + 4, 0xFFFFFFFF, false);

            y += chipH + 3;
        }

        int totalContentH = (y + scrollY) - contentTop;
        int visibleH = contentBottom - contentTop;
        this.maxScrollY = Math.max(0, totalContentH - visibleH);
        if (this.scrollY > this.maxScrollY) {
            this.scrollY = this.maxScrollY;
        }

        graphics.disableScissor();

        // Scrollbar indicator if content overflows on compact screens
        if (maxScrollY > 0) {
            int trackX = cardX + cardW - 6;
            int trackH = contentBottom - contentTop;
            graphics.fill(trackX, contentTop, trackX + 3, contentBottom, 0x33FFFFFF);
            int thumbH = Math.max(18, (int) ((float) visibleH / totalContentH * trackH));
            int thumbY = contentTop + (int) ((float) scrollY / maxScrollY * (trackH - thumbH));
            graphics.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, 0xAA66DDFF);
        }

        // Footer hint
        Component footer = Component.translatable("rules.cleartags.search.footer");
        int fw = font.width(footer);
        graphics.text(font, footer, cardX + (cardW - fw) / 2, cardY + cardH - 13, 0xFF7B95B2, false);
    }

    private static int drawRuleRow(
        GuiGraphicsExtractor graphics,
        Font font,
        int x,
        int y,
        int width,
        String badge,
        int badgeColor,
        Component description
    ) {
        int badgeW = 52;
        int descX = x + badgeW + 6;
        int descMaxW = Math.max(80, width - badgeW - 6);

        // Badge pill
        graphics.fill(x, y, x + badgeW, y + 13, 0xCC162235);
        graphics.outline(x, y, badgeW, 13, 0x88334E70);
        int bw = font.width(badge);
        graphics.text(font, badge, x + (badgeW - bw) / 2, y + 3, badgeColor, false);

        List<FormattedCharSequence> lines = font.split(description, descMaxW);
        int textY = y + 3;
        for (FormattedCharSequence line : lines) {
            graphics.text(font, line, descX, textY, 0xFFDCE7F5, false);
            textY += font.lineHeight + 1;
        }
        return Math.max(y + 16, textY + 3);
    }

    private static int drawWildcardNumeralRow(
        GuiGraphicsExtractor graphics,
        Font font,
        int x,
        int y,
        int width,
        Component description
    ) {
        int badgeW = 52;
        int descX = x + badgeW + 6;
        int descMaxW = Math.max(80, width - badgeW - 6);

        graphics.fill(x, y, x + badgeW, y + 13, 0xCC162235);
        graphics.outline(x, y, badgeW, 13, 0x88334E70);
        String pStar = "*";
        String pSep = " / ";
        String pNum = "III";
        int totalW = font.width(pStar) + font.width(pSep) + font.width(pNum);
        int bx = x + (badgeW - totalW) / 2;
        graphics.text(font, pStar, bx, y + 3, 0xFF000000 | ContainerSearchQuery.COLOR_WILDCARD, false);
        bx += font.width(pStar);
        graphics.text(font, pSep, bx, y + 3, 0xFF88A0BC, false);
        bx += font.width(pSep);
        graphics.text(font, pNum, bx, y + 3, 0xFFFFD866, false);

        List<FormattedCharSequence> lines = font.split(description, descMaxW);
        int textY = y + 3;
        for (FormattedCharSequence line : lines) {
            graphics.text(font, line, descX, textY, 0xFFDCE7F5, false);
            textY += font.lineHeight + 1;
        }
        return Math.max(y + 16, textY + 3);
    }

    private static int drawScopeRuleRow(
        GuiGraphicsExtractor graphics,
        Font font,
        int x,
        int y,
        int width,
        Component description
    ) {
        int badgeW = 52;
        int descX = x + badgeW + 6;
        int descMaxW = Math.max(80, width - badgeW - 6);

        graphics.fill(x, y, x + badgeW, y + 13, 0xCC162235);
        graphics.outline(x, y, badgeW, 13, 0x88334E70);
        // Multi-colored "$N $D $A" inside badge
        String pN = "$N";
        String pD = "$D";
        String pA = "$A";
        int totalW = font.width(pN) + 2 + font.width(pD) + 2 + font.width(pA);
        int bx = x + (badgeW - totalW) / 2;
        graphics.text(font, pN, bx, y + 3, 0xFF000000 | ContainerSearchQuery.COLOR_SCOPE_NAME, false);
        bx += font.width(pN) + 2;
        graphics.text(font, pD, bx, y + 3, 0xFF000000 | ContainerSearchQuery.COLOR_SCOPE_DESC, false);
        bx += font.width(pD) + 2;
        graphics.text(font, pA, bx, y + 3, 0xFF000000 | ContainerSearchQuery.COLOR_SCOPE_ALL, false);

        List<FormattedCharSequence> lines = font.split(description, descMaxW);
        int textY = y + 3;
        for (FormattedCharSequence line : lines) {
            graphics.text(font, line, descX, textY, 0xFFDCE7F5, false);
            textY += font.lineHeight + 1;
        }
        return Math.max(y + 16, textY + 3);
    }

    public boolean mouseClicked(MouseButtonEvent event, @Nullable Minecraft mc, Consumer<String> onApplyExample) {
        if (!open) return false;
        double mx = event.x();
        double my = event.y();

        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            // Close button
            if (isInside(mx, my, closeBtnX, closeBtnY, closeBtnW, closeBtnH)) {
                playClick(mc, 0.9f);
                close();
                return true;
            }
            // Click outside the modal card closes it
            if (!isInside(mx, my, cardX, cardY, cardW, cardH)) {
                close();
                return true;
            }
            // Clickable example chips inside scrollable region
            if (my >= contentTop && my <= contentBottom) {
                for (int i = 0; i < EXAMPLE_QUERIES.size(); i++) {
                    int[] r = exampleRects[i];
                    if (isInside(mx, my, r[0], r[1], r[2], r[3])) {
                        playClick(mc, 1.15f);
                        onApplyExample.accept(EXAMPLE_QUERIES.get(i));
                        close();
                        return true;
                    }
                }
            }
        } else if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            if (!isInside(mx, my, cardX, cardY, cardW, cardH)) {
                close();
            }
            return true;
        }
        // Always consume clicks while overlay is open so underlying container slots are never touched
        return true;
    }

    public boolean mouseScrolled(double verticalAmount) {
        if (!open) return false;
        if (maxScrollY > 0) {
            this.scrollY = Math.max(0, Math.min(maxScrollY, this.scrollY - (int) (verticalAmount * 16)));
        }
        return true;
    }

    public boolean keyPressed(KeyEvent event, @Nullable Minecraft mc) {
        if (!open) return false;
        if (event.key() == InputConstants.KEY_ESCAPE) {
            playClick(mc, 0.9f);
            close();
            return true;
        }
        // Consume all other keys (e.g. 'E' inventory key) so chest never closes while viewing rules
        return true;
    }

    private static boolean isInside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static void playClick(@Nullable Minecraft mc, float pitch) {
        if (mc != null) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch));
        }
    }
}
