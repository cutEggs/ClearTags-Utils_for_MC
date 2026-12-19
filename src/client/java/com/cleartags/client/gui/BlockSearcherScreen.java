package com.cleartags.client.gui;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.BlockSearchEntry;
import com.cleartags.client.config.ClearTagsConfig.BlockSearchMode;
import com.cleartags.client.render.BlockSearcherRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Dual-mode Block Searcher manager:
 * - Tab 0 ("Targets"): manage active block search patterns (exact IDs & * wildcards), color picker, ON/OFF, delete.
 * - Tab 1 ("Browse Blocks"): searchable registry browser with 16x16 block icons for 1-click add/remove (typing never loses focus!).
 */
public class BlockSearcherScreen extends Screen {
    private static final int ROWS_PER_PAGE = 6;

    @Nullable
    private final Screen parent;
    private int activeTab = 0; // 0 = targets, 1 = browse all blocks
    private EditBox inputBox;
    private Button targetsTabBtn;
    private Button modeBtn;
    private String searchText = "";
    private int page = 0;
    private int pendingDeleteIndex = -1;
    private int panelLeft;
    private int panelWidth;
    private int listTop;
    private final int rowStep = 24;

    private final List<AbstractWidget> dynamicWidgets = new ArrayList<>();
    private List<Block> allBlocks = null;
    private List<Block> filteredBlocks = List.of();

    public BlockSearcherScreen(@Nullable Screen parent) {
        super(Component.translatable("screen.cleartags.block_searcher"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        ensureBlockList();
        ClearTagsConfig cfg = ClearTagsConfig.get();
        this.dynamicWidgets.clear();

        this.panelWidth = Math.min(380, this.width - 28);
        this.panelLeft = (this.width - panelWidth) / 2;
        int topY = Math.max(30, (this.height - 255) / 2);

        // Top row: Targets Tab | Browse Tab | Quick Mode Cycle (OFF / Normal / X-Ray)
        int gap = 5;
        int modeW = 104;
        int tabW = (panelWidth - modeW - gap * 2) / 2;

        this.targetsTabBtn = this.addRenderableWidget(Button.builder(
            Component.translatable("tab.cleartags.block_targets", cfg.blockSearchTargets.size()),
            btn -> {
                if (activeTab != 0) {
                    activeTab = 0;
                    searchText = "";
                    page = 0;
                    rebuildWidgets();
                }
            }
        ).bounds(panelLeft, topY, tabW, 20).build());

        this.addRenderableWidget(Button.builder(
            Component.translatable("tab.cleartags.block_browse"),
            btn -> {
                if (activeTab != 1) {
                    activeTab = 1;
                    searchText = "";
                    page = 0;
                    rebuildWidgets();
                }
            }
        ).bounds(panelLeft + tabW + gap, topY, tabW, 20).build());

        this.modeBtn = this.addRenderableWidget(Button.builder(
            formatModeButtonLabel(cfg.blockSearchMode),
            btn -> {
                BlockSearchMode[] vals = BlockSearchMode.values();
                BlockSearchMode next = vals[(cfg.blockSearchMode.ordinal() + 1) % vals.length];
                cfg.blockSearchMode = next;
                if (next == BlockSearchMode.OFF) {
                    BlockSearcherRenderer.clear();
                } else {
                    BlockSearcherRenderer.markRulesDirty();
                }
                ClearTagsConfig.save();
                btn.setMessage(formatModeButtonLabel(next));
            }
        ).bounds(panelLeft + (tabW + gap) * 2, topY, panelWidth - (tabW + gap) * 2, 20).build());

        int inputY = topY + 26;
        int addBtnW = 62;
        int boxW = activeTab == 0 ? (panelWidth - addBtnW - 6) : panelWidth;
        this.inputBox = this.addRenderableWidget(new EditBox(
            this.font, panelLeft, inputY, boxW, 20,
            Component.translatable(activeTab == 0 ? "field.cleartags.block_pattern" : "field.cleartags.block_search_filter")
        ));
        this.inputBox.setMaxLength(64);
        this.inputBox.setHint(Component.translatable(activeTab == 0 ? "field.cleartags.block_pattern" : "field.cleartags.block_search_filter"));
        this.inputBox.setValue(searchText);
        this.inputBox.setResponder(val -> {
            this.searchText = val != null ? val : "";
            if (activeTab == 1) {
                this.page = 0;
                updateFilteredBlocks();
                // Rebuild ONLY the list rows & paging buttons so inputBox never loses focus while typing!
                rebuildDynamicRows();
            }
        });

        if (activeTab == 0) {
            this.addRenderableWidget(Button.builder(Component.translatable("button.cleartags.add"), btn -> addTargetFromInput())
                .bounds(panelLeft + panelWidth - addBtnW, inputY, addBtnW, 20)
                .build());
        }

        this.listTop = inputY + 28;
        if (activeTab == 1) {
            updateFilteredBlocks();
        }
        rebuildDynamicRows();
    }

    private void rebuildDynamicRows() {
        for (AbstractWidget w : dynamicWidgets) {
            this.removeWidget(w);
        }
        dynamicWidgets.clear();

        ClearTagsConfig cfg = ClearTagsConfig.get();
        if (targetsTabBtn != null) {
            targetsTabBtn.setMessage(Component.translatable("tab.cleartags.block_targets", cfg.blockSearchTargets.size()));
        }

        int totalPages;
        if (activeTab == 0) {
            List<BlockSearchEntry> targets = cfg.blockSearchTargets;
            totalPages = Math.max(1, (targets.size() + ROWS_PER_PAGE - 1) / ROWS_PER_PAGE);
            this.page = Math.max(0, Math.min(totalPages - 1, this.page));
            int start = page * ROWS_PER_PAGE;
            int end = Math.min(targets.size(), start + ROWS_PER_PAGE);

            int delW = 40;
            int toggleW = 34;
            int colorW = 24;

            for (int i = start; i < end; i++) {
                final int idx = i;
                BlockSearchEntry entry = targets.get(i);
                int y = listTop + (i - start) * rowStep;

                int xRight = panelLeft + panelWidth;
                int delX = xRight - delW;
                int toggleX = delX - 4 - toggleW;
                int colorX = toggleX - 4 - colorW;

                addDynamic(Button.builder(
                    Component.literal("\u25a0").withStyle(s -> s.withColor(entry.colorRgb & 0xFFFFFF)),
                    btn -> {
                        pendingDeleteIndex = -1;
                        if (this.minecraft != null) {
                            this.minecraft.gui.setScreen(new RgbColorPickerScreen(this, entry.colorRgb, picked -> {
                                entry.colorRgb = picked;
                                ClearTagsConfig.save();
                                BlockSearcherRenderer.markRulesDirty();
                            }));
                        }
                    }
                ).bounds(colorX, y, colorW, 20).build());

                addDynamic(Button.builder(Component.literal(entry.enabled ? "ON" : "OFF"), btn -> {
                    pendingDeleteIndex = -1;
                    entry.enabled = !entry.enabled;
                    ClearTagsConfig.save();
                    BlockSearcherRenderer.markRulesDirty();
                    rebuildDynamicRows();
                }).bounds(toggleX, y, toggleW, 20).build());

                boolean confirmingDel = (idx == pendingDeleteIndex);
                addDynamic(Button.builder(
                    confirmingDel
                        ? Component.translatable("button.cleartags.sure").withStyle(ChatFormatting.RED)
                        : Component.translatable("button.cleartags.delete_short"),
                    btn -> {
                        if (pendingDeleteIndex != idx) {
                            pendingDeleteIndex = idx;
                            rebuildDynamicRows();
                        } else {
                            pendingDeleteIndex = -1;
                            if (idx >= 0 && idx < targets.size()) {
                                targets.remove(idx);
                                ClearTagsConfig.save();
                                BlockSearcherRenderer.markRulesDirty();
                                rebuildDynamicRows();
                            }
                        }
                    }
                ).bounds(delX, y, delW, 20).build());
            }
        } else {
            totalPages = Math.max(1, (filteredBlocks.size() + ROWS_PER_PAGE - 1) / ROWS_PER_PAGE);
            this.page = Math.max(0, Math.min(totalPages - 1, this.page));
            int start = page * ROWS_PER_PAGE;
            int end = Math.min(filteredBlocks.size(), start + ROWS_PER_PAGE);

            int actionW = 64;
            for (int i = start; i < end; i++) {
                Block block = filteredBlocks.get(i);
                Identifier id = BuiltInRegistries.BLOCK.getKey(block);
                String path = id != null ? id.getPath() : "";
                boolean added = hasTarget(path);
                int y = listTop + (i - start) * rowStep;

                addDynamic(Button.builder(
                    Component.translatable(added ? "button.cleartags.added" : "button.cleartags.add"),
                    btn -> {
                        toggleTarget(path);
                        rebuildDynamicRows();
                    }
                ).bounds(panelLeft + panelWidth - actionW, y, actionW, 20).build());
            }
        }

        int navY = listTop + ROWS_PER_PAGE * rowStep + 6;
        Button prevBtn = addDynamic(Button.builder(Component.translatable("button.cleartags.prev_page"), btn -> {
            if (page > 0) {
                page--;
                rebuildDynamicRows();
            }
        }).bounds(panelLeft, navY, 80, 20).build());
        prevBtn.active = page > 0;

        addDynamic(Button.builder(CommonComponents.GUI_DONE, btn -> onClose())
            .bounds((this.width - 110) / 2, navY, 110, 20)
            .build());

        Button nextBtn = addDynamic(Button.builder(Component.translatable("button.cleartags.next_page"), btn -> {
            if (page + 1 < totalPages) {
                page++;
                rebuildDynamicRows();
            }
        }).bounds(panelLeft + panelWidth - 80, navY, 80, 20).build());
        nextBtn.active = page + 1 < totalPages;
    }

    private <T extends AbstractWidget> T addDynamic(T widget) {
        dynamicWidgets.add(widget);
        return this.addRenderableWidget(widget);
    }

    private static Component formatModeButtonLabel(BlockSearchMode mode) {
        int color = switch (mode) {
            case OFF -> 0xAAAAAA;
            case NORMAL -> 0x55FFAA;
            case XRAY -> 0x55FFFF;
        };
        return Component.literal("Mode: ")
            .append(Component.translatable(mode.translationKey()).withStyle(s -> s.withColor(color)));
    }

    private void ensureBlockList() {
        if (allBlocks != null) return;
        List<Block> list = new ArrayList<>();
        for (Block b : BuiltInRegistries.BLOCK) {
            if (b == Blocks.AIR || b == Blocks.CAVE_AIR || b == Blocks.VOID_AIR) continue;
            list.add(b);
        }
        list.sort(Comparator.comparing(b -> {
            Identifier id = BuiltInRegistries.BLOCK.getKey(b);
            return id != null ? id.getPath() : "";
        }));
        allBlocks = list;
    }

    private void updateFilteredBlocks() {
        ensureBlockList();
        String q = searchText == null ? "" : searchText.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            filteredBlocks = allBlocks;
            return;
        }
        List<Block> out = new ArrayList<>();
        for (Block b : allBlocks) {
            Identifier id = BuiltInRegistries.BLOCK.getKey(b);
            String path = id != null ? id.getPath().toLowerCase(Locale.ROOT) : "";
            String name = b.getName().getString().toLowerCase(Locale.ROOT);
            if (path.contains(q) || name.contains(q)) {
                out.add(b);
            }
        }
        filteredBlocks = out;
    }

    private boolean hasTarget(String pattern) {
        String clean = normalizePattern(pattern);
        for (BlockSearchEntry e : ClearTagsConfig.get().blockSearchTargets) {
            if (e != null && normalizePattern(e.pattern).equals(clean)) {
                return true;
            }
        }
        return false;
    }

    private void toggleTarget(String pattern) {
        String clean = normalizePattern(pattern);
        if (clean.isEmpty()) return;
        ClearTagsConfig cfg = ClearTagsConfig.get();
        List<BlockSearchEntry> list = cfg.blockSearchTargets;
        boolean removed = list.removeIf(e -> e != null && normalizePattern(e.pattern).equals(clean));
        if (!removed) {
            int color = ChatKeywordsScreen.PRESET_COLORS[list.size() % ChatKeywordsScreen.PRESET_COLORS.length];
            list.add(new BlockSearchEntry(clean, color, true));
        }
        ClearTagsConfig.save();
        BlockSearcherRenderer.markRulesDirty();
    }

    private void addTargetFromInput() {
        if (inputBox == null) return;
        String pat = normalizePattern(inputBox.getValue());
        if (pat.isEmpty() || hasTarget(pat)) {
            searchText = "";
            inputBox.setValue("");
            return;
        }
        ClearTagsConfig cfg = ClearTagsConfig.get();
        List<BlockSearchEntry> list = cfg.blockSearchTargets;
        int color = ChatKeywordsScreen.PRESET_COLORS[list.size() % ChatKeywordsScreen.PRESET_COLORS.length];
        list.add(new BlockSearchEntry(pat, color, true));
        ClearTagsConfig.save();
        BlockSearcherRenderer.markRulesDirty();
        searchText = "";
        inputBox.setValue("");
        page = Math.max(0, (list.size() - 1) / ROWS_PER_PAGE);
        rebuildDynamicRows();
    }

    private static String normalizePattern(String raw) {
        if (raw == null) return "";
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (s.startsWith("minecraft:")) {
            s = s.substring("minecraft:".length());
        }
        return s;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (activeTab == 0 && inputBox != null && inputBox.isFocused()
            && (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)) {
            addTargetFromInput();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int cardPad = 8;
        int cardTop = listTop - 62;
        int cardBottom = listTop + ROWS_PER_PAGE * rowStep + 32;
        graphics.fill(panelLeft - cardPad, cardTop, panelLeft + panelWidth + cardPad, cardBottom, 0x99090D14);
        graphics.outline(panelLeft - cardPad, cardTop, panelWidth + cardPad * 2, cardBottom - cardTop, 0x993A4759);

        if (activeTab == 0) {
            List<BlockSearchEntry> targets = ClearTagsConfig.get().blockSearchTargets;
            int start = page * ROWS_PER_PAGE;
            int end = Math.min(targets.size(), start + ROWS_PER_PAGE);
            int labelMaxW = panelWidth - 112;
            for (int i = start; i < end; i++) {
                BlockSearchEntry entry = targets.get(i);
                int y = listTop + (i - start) * rowStep;
                graphics.fill(panelLeft, y, panelLeft + labelMaxW, y + 20, entry.enabled ? 0x88131B26 : 0x5510141B);
                graphics.fill(panelLeft, y, panelLeft + 3, y + 20, 0xFF000000 | (entry.colorRgb & 0xFFFFFF));
                graphics.outline(panelLeft, y, labelMaxW, 20, 0x66405064);

                ItemStack previewIcon = resolvePreviewIcon(entry.pattern);
                int textX = panelLeft + 8;
                if (!previewIcon.isEmpty()) {
                    graphics.item(previewIcon, panelLeft + 6, y + 2);
                    textX = panelLeft + 26;
                }
                int textColor = entry.enabled ? (0xFF000000 | (entry.colorRgb & 0xFFFFFF)) : 0xFF777777;
                String clipped = this.font.plainSubstrByWidth(entry.pattern, Math.max(20, panelLeft + labelMaxW - textX - 4));
                graphics.text(this.font, clipped, textX, y + 6, textColor, true);
            }
            if (targets.isEmpty()) {
                graphics.centeredText(
                    this.font,
                    Component.translatable("hint.cleartags.block_search_empty"),
                    this.width / 2,
                    listTop + 56,
                    0xFF99AABB
                );
            }
        } else {
            int start = page * ROWS_PER_PAGE;
            int end = Math.min(filteredBlocks.size(), start + ROWS_PER_PAGE);
            int labelMaxW = panelWidth - 70;
            for (int i = start; i < end; i++) {
                Block block = filteredBlocks.get(i);
                Identifier id = BuiltInRegistries.BLOCK.getKey(block);
                String path = id != null ? id.getPath() : "";
                boolean added = hasTarget(path);
                int y = listTop + (i - start) * rowStep;

                graphics.fill(panelLeft, y, panelLeft + labelMaxW, y + 20, added ? 0x88152C2E : 0x77121923);
                graphics.outline(panelLeft, y, labelMaxW, 20, added ? 0xCC55FFFF : 0x66405064);

                ItemStack icon = new ItemStack(block.asItem());
                if (!icon.isEmpty()) {
                    graphics.item(icon, panelLeft + 4, y + 2);
                }
                String label = block.getName().getString() + " (" + path + ")";
                String clipped = this.font.plainSubstrByWidth(label, Math.max(20, labelMaxW - 28));
                graphics.text(this.font, clipped, panelLeft + 24, y + 6, added ? 0xFF55FFFF : 0xFFE6F0FA, true);
            }
        }

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(this.font, this.title, this.width / 2, Math.max(8, cardTop - 14), 0xFFFFFFFF);
    }

    private static ItemStack resolvePreviewIcon(String pattern) {
        if (pattern == null || pattern.isBlank() || pattern.contains("*")) return ItemStack.EMPTY;
        Identifier id = Identifier.tryParse(pattern.contains(":") ? pattern : ("minecraft:" + pattern));
        if (id == null) return ItemStack.EMPTY;
        Block b = BuiltInRegistries.BLOCK.getValue(id);
        if (b == null || b == Blocks.AIR) return ItemStack.EMPTY;
        return new ItemStack(b.asItem());
    }

    @Override
    public void onClose() {
        ClearTagsConfig.save();
        BlockSearcherRenderer.markRulesDirty();
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }
}
