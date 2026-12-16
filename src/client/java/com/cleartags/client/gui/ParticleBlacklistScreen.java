package com.cleartags.client.gui;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.BlacklistScope;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ParticleBlacklistScreen extends Screen {
    private static final int ITEMS_PER_PAGE = 5;
    private static final int ENTRY_TEXT_COLOR = 0xFFFFCC66;
    private static final int SCOPE_BTN_W = 50;
    private static final int DEL_BTN_W = 48;
    private static final int BTN_GAP = 4;

    @Nullable
    private final Screen parent;
    private int page = 0;
    private String searchQuery = "";

    private List<String> filteredEntries = List.of();
    private EditBox inputBox;
    private Button actionBtn; // Shows "List" when empty, switches to "Add" when typing!
    private final Button[] scopeButtons = new Button[ITEMS_PER_PAGE];
    private final Button[] deleteButtons = new Button[ITEMS_PER_PAGE];
    private Button prevBtn;
    private Button nextBtn;

    private int panelLeft;
    private int listTop;
    private int panelW;
    private int footerHintY;

    public ParticleBlacklistScreen(@Nullable Screen parent) {
        this(parent, 0, "");
    }

    private ParticleBlacklistScreen(@Nullable Screen parent, int page, String searchQuery) {
        super(Component.translatable("screen.cleartags.particle_blacklist.title"));
        this.parent = parent;
        this.page = Math.max(0, page);
        this.searchQuery = searchQuery != null ? searchQuery : "";
    }

    @Override
    protected void init() {
        this.panelW = 312;
        this.panelLeft = (this.width - this.panelW) / 2;
        int topY = Math.max(30, (this.height - 220) / 2);

        // Top bar: Search/Add input box + dynamic List/Add button + Reset Defaults button
        int resetW = 64;
        int actionBtnW = 48;
        int inputW = this.panelW - actionBtnW - resetW - 10;
        this.inputBox = new EditBox(
            this.font, panelLeft, topY, inputW, 20,
            Component.translatable("field.cleartags.particle_blacklist_id")
        );
        this.inputBox.setMaxLength(64);
        this.inputBox.setHint(Component.translatable("hint.cleartags.particle_blacklist_input"));
        this.inputBox.setValue(this.searchQuery);
        this.inputBox.setResponder(this::onQueryChanged);
        this.addRenderableWidget(this.inputBox);
        this.setInitialFocus(this.inputBox);

        this.actionBtn = this.addRenderableWidget(
            Button.builder(Component.empty(), btn -> onActionButtonPressed())
                .bounds(panelLeft + inputW + 5, topY, actionBtnW, 20)
                .build()
        );

        this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.reset_defaults"), btn -> {
                ClearTagsConfig.get().resetParticleBlacklist();
                this.searchQuery = "";
                if (this.inputBox != null) {
                    this.inputBox.setValue("");
                }
                rebuildFilteredList(true);
            }).bounds(panelLeft + inputW + actionBtnW + 10, topY, resetW, 20).build()
        );

        // 5 reusable rows (All/Client/Server scope button + Delete button)
        this.listTop = topY + 28;
        int rowStep = 24;
        int delX = panelLeft + panelW - DEL_BTN_W;
        int scopeX = delX - BTN_GAP - SCOPE_BTN_W;

        for (int i = 0; i < ITEMS_PER_PAGE; i++) {
            final int slot = i;
            int rowY = this.listTop + i * rowStep;

            this.scopeButtons[i] = this.addRenderableWidget(
                Button.builder(Component.empty(), btn -> cycleRowScope(slot))
                    .bounds(scopeX, rowY, SCOPE_BTN_W, 20)
                    .build()
            );

            this.deleteButtons[i] = this.addRenderableWidget(
                Button.builder(Component.translatable("button.cleartags.clear_slot"), btn -> deleteRow(slot))
                    .bounds(delX, rowY, DEL_BTN_W, 20)
                    .build()
            );
        }

        // Footer: Prev / Done / Next
        int footerY = this.listTop + ITEMS_PER_PAGE * rowStep + 8;
        int navW = 76;
        int doneW = 112;

        this.prevBtn = this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.prev_page"), btn -> setPage(this.page - 1))
                .bounds(panelLeft, footerY, navW, 20)
                .build()
        );

        this.addRenderableWidget(
            Button.builder(CommonComponents.GUI_DONE, btn -> this.onClose())
                .bounds((this.width - doneW) / 2, footerY, doneW, 20)
                .build()
        );

        this.nextBtn = this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.next_page"), btn -> setPage(this.page + 1))
                .bounds(panelLeft + panelW - navW, footerY, navW, 20)
                .build()
        );
        this.footerHintY = footerY + 26;

        rebuildFilteredList(false);
    }

    private void onQueryChanged(String newText) {
        this.searchQuery = newText != null ? newText : "";
        rebuildFilteredList(true);
    }

    private void onActionButtonPressed() {
        String raw = this.searchQuery.trim();
        if (raw.isEmpty()) {
            if (this.minecraft != null) {
                this.minecraft.gui.setScreen(new ParticlePickerScreen(this));
            }
            return;
        }
        ClearTagsConfig.get().addParticleBlacklistEntry(raw);
        rebuildFilteredList(false);
    }

    private void cycleRowScope(int slot) {
        int idx = this.page * ITEMS_PER_PAGE + slot;
        if (idx < 0 || idx >= filteredEntries.size()) return;
        ClearTagsConfig.get().cycleParticleBlacklistScope(filteredEntries.get(idx));
        rebuildFilteredList(false);
    }

    private void deleteRow(int slot) {
        int idx = this.page * ITEMS_PER_PAGE + slot;
        if (idx < 0 || idx >= filteredEntries.size()) return;
        ClearTagsConfig.get().removeParticleBlacklistEntry(filteredEntries.get(idx));
        rebuildFilteredList(false);
    }

    private void setPage(int targetPage) {
        int totalPages = getTotalPages();
        this.page = Math.max(0, Math.min(totalPages - 1, targetPage));
        syncWidgets();
    }

    private int getTotalPages() {
        return Math.max(1, (filteredEntries.size() + ITEMS_PER_PAGE - 1) / ITEMS_PER_PAGE);
    }

    private void rebuildFilteredList(boolean resetPage) {
        List<String> all = ClearTagsConfig.get().particleBlockBlacklist;
        String q = this.searchQuery.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            this.filteredEntries = new ArrayList<>(all);
        } else {
            List<String> matches = new ArrayList<>();
            for (String raw : all) {
                String clean = ClearTagsConfig.stripBlacklistScope(raw);
                String scopeName = ClearTagsConfig.parseBlacklistScope(raw).name().toLowerCase(Locale.ROOT);
                if (clean.contains(q) || raw.toLowerCase(Locale.ROOT).contains(q) || scopeName.equals(q)) {
                    matches.add(raw);
                }
            }
            this.filteredEntries = matches;
        }

        if (resetPage) {
            this.page = 0;
        } else {
            this.page = Math.max(0, Math.min(getTotalPages() - 1, this.page));
        }
        syncWidgets();
    }

    private void syncWidgets() {
        if (this.actionBtn != null) {
            boolean hasQuery = !this.searchQuery.trim().isEmpty();
            this.actionBtn.setMessage(Component.translatable(
                hasQuery ? "button.cleartags.add" : "button.cleartags.list"
            ));
        }

        int totalPages = getTotalPages();
        int startIndex = this.page * ITEMS_PER_PAGE;

        for (int i = 0; i < ITEMS_PER_PAGE; i++) {
            int idx = startIndex + i;
            boolean hasItem = idx < filteredEntries.size();
            if (scopeButtons[i] != null) {
                scopeButtons[i].visible = hasItem;
                scopeButtons[i].active = hasItem;
                if (hasItem) {
                    BlacklistScope scope = ClearTagsConfig.parseBlacklistScope(filteredEntries.get(idx));
                    scopeButtons[i].setMessage(formatScopeLabel(scope));
                }
            }
            if (deleteButtons[i] != null) {
                deleteButtons[i].visible = hasItem;
                deleteButtons[i].active = hasItem;
            }
        }

        if (prevBtn != null) prevBtn.active = this.page > 0;
        if (nextBtn != null) nextBtn.active = this.page < totalPages - 1;
    }

    private static Component formatScopeLabel(BlacklistScope scope) {
        return switch (scope) {
            case ALL -> Component.literal("All").withStyle(s -> s.withColor(0xFF9966));
            case CLIENT -> Component.literal("Client").withStyle(s -> s.withColor(0xFFEE55));
            case SERVER -> Component.literal("Server").withStyle(s -> s.withColor(0x55FFFF));
        };
    }

    public ParticleBlacklistScreen createRefreshed() {
        return new ParticleBlacklistScreen(this.parent, this.page, this.searchQuery);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.inputBox != null && this.inputBox.isFocused()) {
            if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
                if (!this.searchQuery.trim().isEmpty()) {
                    onActionButtonPressed();
                    return true;
                }
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int totalPages = getTotalPages();
        if (scrollY < 0 && this.page < totalPages - 1) {
            setPage(this.page + 1);
            return true;
        }
        if (scrollY > 0 && this.page > 0) {
            setPage(this.page - 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        List<String> allEntries = ClearTagsConfig.get().particleBlockBlacklist;
        int totalPages = getTotalPages();

        Component header = Component.translatable(
            "screen.cleartags.particle_blacklist.header",
            allEntries.size(),
            this.page + 1,
            totalPages
        );
        graphics.centeredText(this.font, header, this.width / 2, 12, 0xFFFFFFFF);

        int rowStep = 24;
        int listH = ITEMS_PER_PAGE * rowStep - 4;

        if (filteredEntries.isEmpty()) {
            graphics.fill(panelLeft, listTop, panelLeft + panelW, listTop + listH, 0x66101014);
            graphics.outline(panelLeft, listTop, panelW, listH, 0x55888899);
            Component emptyMsg = allEntries.isEmpty()
                ? Component.translatable("hint.cleartags.particle_blacklist_empty")
                : Component.translatable("hint.cleartags.particle_blacklist_no_match");
            graphics.centeredText(
                this.font,
                emptyMsg,
                this.width / 2,
                listTop + listH / 2 - 4,
                0xFFAAAAAA
            );
            graphics.centeredText(
                this.font,
                Component.translatable("hint.cleartags.particle_blacklist_scope"),
                this.width / 2,
                footerHintY,
                0xFFAAAAAA
            );
            return;
        }

        int startIndex = this.page * ITEMS_PER_PAGE;
        int endIndex = Math.min(filteredEntries.size(), startIndex + ITEMS_PER_PAGE);
        int nameBoxW = panelW - SCOPE_BTN_W - DEL_BTN_W - BTN_GAP * 2;

        for (int i = startIndex; i < endIndex; i++) {
            String rawEntry = filteredEntries.get(i);
            String displayPattern = ClearTagsConfig.stripBlacklistScope(rawEntry);
            BlacklistScope scope = ClearTagsConfig.parseBlacklistScope(rawEntry);
            int rowY = this.listTop + (i - startIndex) * rowStep;

            int borderColor = switch (scope) {
                case ALL -> 0x88FF9955;
                case CLIENT -> 0x88FFEE55;
                case SERVER -> 0x8855FFFF;
            };
            graphics.fill(panelLeft, rowY, panelLeft + nameBoxW, rowY + 20, 0x99121620);
            graphics.outline(panelLeft, rowY, nameBoxW, 20, borderColor);

            String clipped = displayPattern;
            int maxTextW = nameBoxW - 14;
            if (this.font.width(clipped) > maxTextW) {
                clipped = this.font.plainSubstrByWidth(clipped, Math.max(0, maxTextW - 10)) + "...";
            }
            graphics.text(this.font, clipped, panelLeft + 7, rowY + 6, ENTRY_TEXT_COLOR, true);
        }

        graphics.centeredText(
            this.font,
            Component.translatable("hint.cleartags.particle_blacklist_scope"),
            this.width / 2,
            footerHintY,
            0xFFAAAAAA
        );
    }

    @Override
    public void onClose() {
        ClearTagsConfig.save();
        if (this.minecraft != null) {
            if (this.parent instanceof ClearTagsConfigScreen) {
                this.minecraft.gui.setScreen(new ClearTagsConfigScreen(null, 3));
            } else {
                this.minecraft.gui.setScreen(this.parent);
            }
        }
    }
}
