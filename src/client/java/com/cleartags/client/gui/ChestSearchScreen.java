package com.cleartags.client.gui;

import com.cleartags.client.util.ChestSearchManager;
import com.cleartags.client.util.ChestSearchManager.CachedContainer;
import com.cleartags.client.util.ChestSearchManager.SearchResult;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Global Chest Search modal: search across all remembered base chests even outside a container,
 * view distance-sorted hits, and keep 3D world chest highlights active while you walk to them.
 */
public class ChestSearchScreen extends Screen {
    private static final int ROWS_PER_PAGE = 6;

    @Nullable
    private final Screen parent;
    private EditBox searchBox;
    private Button prevBtn;
    private Button nextBtn;
    private int page = 0;
    private boolean confirmClearCache = false;
    private long lastSearchClickMs = 0L;
    private int panelLeft;
    private int panelWidth;
    private int listTop;
    private final int rowStep = 24;
    private List<SearchResult> results = List.of();

    public ChestSearchScreen(@Nullable Screen parent) {
        super(Component.translatable("screen.cleartags.chest_search"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.panelWidth = Math.min(370, this.width - 28);
        this.panelLeft = (this.width - panelWidth) / 2;
        int topY = Math.max(30, (this.height - 235) / 2);

        int clearBtnW = 58;
        this.searchBox = this.addRenderableWidget(new EditBox(
            this.font, panelLeft, topY, panelWidth - clearBtnW - 6, 20,
            Component.translatable("field.cleartags.chest_search_global")
        ));
        this.searchBox.setMaxLength(64);
        applySearchStyle();
        this.searchBox.setValue(ChestSearchManager.getQuery());
        this.searchBox.setResponder(val -> {
            ChestSearchManager.setQuery(val);
            this.page = 0;
            refreshResults();
        });
        this.setInitialFocus(this.searchBox);

        this.addRenderableWidget(Button.builder(Component.translatable("button.cleartags.clear_short"), btn -> {
            ChestSearchManager.clearQuery();
            this.searchBox.setValue("");
            this.page = 0;
            refreshResults();
        }).bounds(panelLeft + panelWidth - clearBtnW, topY, clearBtnW, 20).build());

        this.listTop = topY + 28;
        int navY = listTop + ROWS_PER_PAGE * rowStep + 6;

        this.prevBtn = this.addRenderableWidget(Button.builder(Component.translatable("button.cleartags.prev_page"), btn -> {
            if (page > 0) {
                page--;
                updatePageButtons();
            }
        }).bounds(panelLeft, navY, 72, 20).build());

        this.addRenderableWidget(Button.builder(
            confirmClearCache
                ? Component.translatable("button.cleartags.sure").withStyle(ChatFormatting.RED)
                : Component.translatable("button.cleartags.clear_chest_cache", ChestSearchManager.getCachedCount()),
            btn -> {
                if (!confirmClearCache && ChestSearchManager.getCachedCount() > 0) {
                    confirmClearCache = true;
                    rebuildWidgets();
                } else {
                    confirmClearCache = false;
                    if (this.minecraft != null) {
                        ChestSearchManager.clearWorldCache(this.minecraft);
                    }
                    refreshResults();
                    rebuildWidgets();
                }
            }
        ).bounds(panelLeft + 76, navY, 128, 20).build());

        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, btn -> onClose())
            .bounds(panelLeft + 208, navY, panelWidth - 284, 20)
            .build());

        this.nextBtn = this.addRenderableWidget(Button.builder(Component.translatable("button.cleartags.next_page"), btn -> {
            if (page + 1 < getTotalPages()) {
                page++;
                updatePageButtons();
            }
        }).bounds(panelLeft + panelWidth - 72, navY, 72, 20).build());

        refreshResults();
    }

    private void applySearchStyle() {
        if (this.searchBox == null) return;
        boolean exact = ChestSearchManager.isExactMatch();
        this.searchBox.setTextColor(exact ? 0xFFFFDD55 : 0xFFE0E0E0);
        this.searchBox.setHint(Component.translatable(exact ? "field.cleartags.chest_search_global_exact" : "field.cleartags.chest_search_global"));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        if (this.searchBox != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            double mx = event.x();
            double my = event.y();
            if (mx >= this.searchBox.getX() && mx <= this.searchBox.getX() + this.searchBox.getWidth()
                && my >= this.searchBox.getY() && my <= this.searchBox.getY() + this.searchBox.getHeight()) {
                long now = System.currentTimeMillis();
                if (isDoubleClick || (now - lastSearchClickMs) <= 320L) {
                    lastSearchClickMs = 0L;
                    ChestSearchManager.toggleExactMatch();
                    applySearchStyle();
                    this.setFocused(this.searchBox);
                    this.searchBox.setFocused(true);
                    this.searchBox.setHighlightPos(this.searchBox.getCursorPosition());
                    this.page = 0;
                    refreshResults();
                    if (this.minecraft != null) {
                        this.minecraft.getSoundManager().play(
                            SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), ChestSearchManager.isExactMatch() ? 1.25f : 0.9f)
                        );
                    }
                    // Consume the 2nd click so double-clicking toggles Exact mode without highlighting the word
                    return true;
                } else {
                    lastSearchClickMs = now;
                }
            }
        }
        return super.mouseClicked(event, isDoubleClick);
    }

    private int getTotalPages() {
        return Math.max(1, (results.size() + ROWS_PER_PAGE - 1) / ROWS_PER_PAGE);
    }

    private void updatePageButtons() {
        int totalPages = getTotalPages();
        this.page = Math.max(0, Math.min(totalPages - 1, this.page));
        if (this.prevBtn != null) {
            this.prevBtn.active = this.page > 0;
        }
        if (this.nextBtn != null) {
            this.nextBtn.active = this.page + 1 < totalPages;
        }
    }

    private void refreshResults() {
        if (this.minecraft != null && ChestSearchManager.hasActiveQuery()) {
            this.results = ChestSearchManager.findMatchingContainers(this.minecraft, ChestSearchManager.getQuery());
        } else {
            this.results = List.of();
        }
        updatePageButtons();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int cardPad = 8;
        int cardTop = listTop - 36;
        int cardBottom = listTop + ROWS_PER_PAGE * rowStep + 32;
        graphics.fill(panelLeft - cardPad, cardTop, panelLeft + panelWidth + cardPad, cardBottom, 0x99090D14);
        graphics.outline(panelLeft - cardPad, cardTop, panelWidth + cardPad * 2, cardBottom - cardTop, 0x993A4759);

        if (!ChestSearchManager.hasActiveQuery()) {
            graphics.centeredText(
                this.font,
                Component.translatable("hint.cleartags.chest_search_idle", ChestSearchManager.getCachedCount()),
                this.width / 2,
                listTop + 56,
                0xFF99AABB
            );
        } else if (results.isEmpty()) {
            graphics.centeredText(
                this.font,
                Component.translatable("hint.cleartags.chest_search_none"),
                this.width / 2,
                listTop + 56,
                0xFFFFAA66
            );
        } else {
            int start = page * ROWS_PER_PAGE;
            int end = Math.min(results.size(), start + ROWS_PER_PAGE);
            for (int i = start; i < end; i++) {
                SearchResult res = results.get(i);
                CachedContainer c = res.container();
                int y = listTop + (i - start) * rowStep;
                boolean isEc = res.enderChest();
                int accent = isEc ? 0xFFCC77FF : 0xFF55FFFF;

                graphics.fill(panelLeft, y, panelLeft + panelWidth, y + 20, isEc ? 0x8820142D : 0x88131D2A);
                graphics.fill(panelLeft, y, panelLeft + 3, y + 20, accent);
                graphics.outline(panelLeft, y, panelWidth, 20, isEc ? 0x887A4AA8 : 0x6640556B);

                String left = (isEc && res.distance() < 0)
                    ? (c.blockName + " (Global)")
                    : (c.blockName + " (" + c.x + ", " + c.y + ", " + c.z + ") " + Math.round(res.distance()) + "m");
                String right = String.join(", ", res.matchedPreview());
                int maxLeft = panelWidth / 2 + 12;
                graphics.text(this.font, this.font.plainSubstrByWidth(left, maxLeft), panelLeft + 7, y + 6, accent, true);
                String rightClip = this.font.plainSubstrByWidth(right, panelWidth - maxLeft - 18);
                int rw = this.font.width(rightClip);
                graphics.text(this.font, rightClip, panelLeft + panelWidth - rw - 6, y + 6, 0xFFE6F0FA, true);
            }
        }

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (this.searchBox != null && ChestSearchManager.isExactMatch()) {
            graphics.outline(
                this.searchBox.getX() - 1, this.searchBox.getY() - 1,
                this.searchBox.getWidth() + 2, this.searchBox.getHeight() + 2,
                0xFFFFCC33
            );
        }
        graphics.centeredText(this.font, this.title, this.width / 2, Math.max(8, cardTop - 14), 0xFFFFFFFF);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }
}
