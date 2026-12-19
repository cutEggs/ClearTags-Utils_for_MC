package com.cleartags.client.gui;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.ChatKeywordRule;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class ChatKeywordsScreen extends Screen {
    private static final int ROWS_PER_PAGE = 6;
    public static final int[] PRESET_COLORS = {
        0xFFD700, // Gold
        0x55FF55, // Green
        0x55FFFF, // Aqua
        0xFF5555, // Red
        0xFF66CC, // Pink
        0xFF9933, // Orange
        0xFFFF55, // Yellow
        0xBB77FF  // Purple
    };

    @Nullable
    private final Screen parent;
    private EditBox inputBox;
    private int page = 0;
    private int pendingDeleteIndex = -1;
    private int panelLeft;
    private int panelWidth;
    private int listTop;
    private final int rowStep = 24;

    public ChatKeywordsScreen(@Nullable Screen parent) {
        super(Component.translatable("screen.cleartags.chat_keywords"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        ClearTagsConfig cfg = ClearTagsConfig.get();
        List<ChatKeywordRule> rules = cfg.chatKeywordRules;

        this.panelWidth = Math.min(360, this.width - 28);
        this.panelLeft = (this.width - panelWidth) / 2;
        int topY = Math.max(30, (this.height - 230) / 2);

        int addBtnW = 64;
        this.inputBox = this.addRenderableWidget(new EditBox(
            this.font, panelLeft, topY, panelWidth - addBtnW - 6, 20,
            Component.translatable("field.cleartags.keyword_placeholder")
        ));
        this.inputBox.setMaxLength(48);
        this.inputBox.setHint(Component.translatable("field.cleartags.keyword_placeholder"));

        this.addRenderableWidget(Button.builder(Component.translatable("button.cleartags.add"), btn -> addFromInput())
            .bounds(panelLeft + panelWidth - addBtnW, topY, addBtnW, 20)
            .build());

        this.listTop = topY + 28;
        int totalPages = Math.max(1, (rules.size() + ROWS_PER_PAGE - 1) / ROWS_PER_PAGE);
        this.page = Math.max(0, Math.min(totalPages - 1, this.page));

        int start = page * ROWS_PER_PAGE;
        int end = Math.min(rules.size(), start + ROWS_PER_PAGE);

        int delW = 40;
        int toggleW = 34;
        int soundW = 54;
        int colorW = 24;

        for (int i = start; i < end; i++) {
            final int idx = i;
            ChatKeywordRule rule = rules.get(i);
            int y = listTop + (i - start) * rowStep;

            int xRight = panelLeft + panelWidth;
            int delX = xRight - delW;
            int toggleX = delX - 4 - toggleW;
            int soundX = toggleX - 4 - soundW;
            int colorX = soundX - 4 - colorW;

            this.addRenderableWidget(Button.builder(
                Component.literal("\u25a0").withStyle(s -> s.withColor(rule.colorRgb & 0xFFFFFF)),
                btn -> {
                    pendingDeleteIndex = -1;
                    if (this.minecraft != null) {
                        this.minecraft.gui.setScreen(new RgbColorPickerScreen(this, rule.colorRgb, picked -> {
                            rule.colorRgb = picked;
                            ClearTagsConfig.save();
                        }));
                    }
                }
            ).bounds(colorX, y, colorW, 20).build());

            this.addRenderableWidget(Button.builder(
                Component.translatable(rule.playSound ? "button.cleartags.sound_on" : "button.cleartags.sound_off"),
                btn -> {
                    pendingDeleteIndex = -1;
                    rule.playSound = !rule.playSound;
                    ClearTagsConfig.save();
                    rebuildWidgets();
                }
            ).bounds(soundX, y, soundW, 20).build());

            this.addRenderableWidget(Button.builder(
                Component.literal(rule.enabled ? "ON" : "OFF"),
                btn -> {
                    pendingDeleteIndex = -1;
                    rule.enabled = !rule.enabled;
                    ClearTagsConfig.save();
                    rebuildWidgets();
                }
            ).bounds(toggleX, y, toggleW, 20).build());

            boolean confirmingDel = (idx == pendingDeleteIndex);
            this.addRenderableWidget(Button.builder(
                confirmingDel
                    ? Component.translatable("button.cleartags.sure").withStyle(ChatFormatting.RED)
                    : Component.translatable("button.cleartags.delete_short"),
                btn -> {
                    if (pendingDeleteIndex != idx) {
                        pendingDeleteIndex = idx;
                        rebuildWidgets();
                    } else {
                        pendingDeleteIndex = -1;
                        if (idx >= 0 && idx < rules.size()) {
                            rules.remove(idx);
                            ClearTagsConfig.save();
                            rebuildWidgets();
                        }
                    }
                }
            ).bounds(delX, y, delW, 20).build());
        }

        int navY = listTop + ROWS_PER_PAGE * rowStep + 6;
        Button prevBtn = this.addRenderableWidget(Button.builder(Component.translatable("button.cleartags.prev_page"), btn -> {
            if (page > 0) {
                page--;
                rebuildWidgets();
            }
        }).bounds(panelLeft, navY, 80, 20).build());
        prevBtn.active = page > 0;

        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, btn -> onClose())
            .bounds((this.width - 110) / 2, navY, 110, 20)
            .build());

        Button nextBtn = this.addRenderableWidget(Button.builder(Component.translatable("button.cleartags.next_page"), btn -> {
            if (page + 1 < totalPages) {
                page++;
                rebuildWidgets();
            }
        }).bounds(panelLeft + panelWidth - 80, navY, 80, 20).build());
        nextBtn.active = page + 1 < totalPages;
    }

    private void addFromInput() {
        if (inputBox == null) return;
        String kw = inputBox.getValue().trim();
        if (kw.isEmpty()) return;
        List<ChatKeywordRule> rules = ClearTagsConfig.get().chatKeywordRules;
        for (ChatKeywordRule r : rules) {
            if (r.keyword != null && r.keyword.equalsIgnoreCase(kw)) {
                inputBox.setValue("");
                return;
            }
        }
        int color = PRESET_COLORS[rules.size() % PRESET_COLORS.length];
        rules.add(new ChatKeywordRule(kw, color, true, true));
        ClearTagsConfig.save();
        inputBox.setValue("");
        page = Math.max(0, (rules.size() - 1) / ROWS_PER_PAGE);
        rebuildWidgets();
    }

    public static int nextColor(int currentRgb) {
        int masked = currentRgb & 0xFFFFFF;
        for (int i = 0; i < PRESET_COLORS.length; i++) {
            if (PRESET_COLORS[i] == masked) {
                return PRESET_COLORS[(i + 1) % PRESET_COLORS.length];
            }
        }
        return PRESET_COLORS[0];
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (inputBox != null && inputBox.isFocused()
            && (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)) {
            addFromInput();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int cardPad = 8;
        int cardTop = listTop - 36;
        int cardBottom = listTop + ROWS_PER_PAGE * rowStep + 32;
        graphics.fill(panelLeft - cardPad, cardTop, panelLeft + panelWidth + cardPad, cardBottom, 0x99090D14);
        graphics.outline(panelLeft - cardPad, cardTop, panelWidth + cardPad * 2, cardBottom - cardTop, 0x993A4759);

        List<ChatKeywordRule> rules = ClearTagsConfig.get().chatKeywordRules;
        int start = page * ROWS_PER_PAGE;
        int end = Math.min(rules.size(), start + ROWS_PER_PAGE);
        int textMaxW = panelWidth - 170;

        for (int i = start; i < end; i++) {
            ChatKeywordRule rule = rules.get(i);
            int y = listTop + (i - start) * rowStep;
            int rowBg = rule.enabled ? 0x88131B26 : 0x5510141B;
            graphics.fill(panelLeft, y, panelLeft + textMaxW, y + 20, rowBg);
            graphics.fill(panelLeft, y, panelLeft + 3, y + 20, 0xFF000000 | (rule.colorRgb & 0xFFFFFF));
            graphics.outline(panelLeft, y, textMaxW, 20, 0x66405064);

            String label = this.font.plainSubstrByWidth(rule.keyword, Math.max(20, textMaxW - 12));
            int textColor = rule.enabled ? (0xFF000000 | (rule.colorRgb & 0xFFFFFF)) : 0xFF777777;
            graphics.text(this.font, label, panelLeft + 8, y + 6, textColor, true);
        }

        if (rules.isEmpty()) {
            graphics.centeredText(
                this.font,
                Component.translatable("hint.cleartags.chat_keywords_empty"),
                this.width / 2,
                listTop + 56,
                0xFF99AABB
            );
        }

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(this.font, this.title, this.width / 2, Math.max(8, cardTop - 14), 0xFFFFFFFF);
    }

    @Override
    public void onClose() {
        ClearTagsConfig.save();
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }
}
