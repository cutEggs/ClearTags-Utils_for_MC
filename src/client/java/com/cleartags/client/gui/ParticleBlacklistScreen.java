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

import java.util.List;

public class ParticleBlacklistScreen extends Screen {
    private static final int ITEMS_PER_PAGE = 5;
    private static final int ENTRY_TEXT_COLOR = 0xFFFFCC66;
    private static final int SCOPE_BTN_W = 50;
    private static final int DEL_BTN_W = 48;
    private static final int BTN_GAP = 4;

    @Nullable
    private final Screen parent;
    private int page = 0;

    private EditBox inputBox;
    private int panelLeft;
    private int listTop;
    private int panelW;
    private int footerHintY;

    public ParticleBlacklistScreen(@Nullable Screen parent) {
        this(parent, 0);
    }

    private ParticleBlacklistScreen(@Nullable Screen parent, int page) {
        super(Component.translatable("screen.cleartags.particle_blacklist.title"));
        this.parent = parent;
        this.page = Math.max(0, page);
    }

    @Override
    protected void init() {
        List<String> entries = ClearTagsConfig.get().particleBlockBlacklist;
        int totalPages = Math.max(1, (entries.size() + ITEMS_PER_PAGE - 1) / ITEMS_PER_PAGE);
        if (this.page >= totalPages) {
            this.page = totalPages - 1;
        }

        this.panelW = 312;
        this.panelLeft = (this.width - this.panelW) / 2;
        int topY = Math.max(34, (this.height - 214) / 2);

        // Input box + Add button + Reset Defaults button
        int resetW = 64;
        int addBtnW = 48;
        int inputW = this.panelW - addBtnW - resetW - 10;
        this.inputBox = new EditBox(
            this.font, panelLeft, topY, inputW, 20,
            Component.translatable("field.cleartags.particle_blacklist_id")
        );
        this.inputBox.setMaxLength(64);
        this.inputBox.setHint(Component.translatable("hint.cleartags.particle_blacklist_input"));
        this.addRenderableWidget(this.inputBox);

        this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.add"), btn -> addEntryFromInput())
                .bounds(panelLeft + inputW + 5, topY, addBtnW, 20)
                .build()
        );

        this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.reset_defaults"), btn -> {
                ClearTagsConfig.get().resetParticleBlacklist();
                reopenAtPage(0);
            }).bounds(panelLeft + inputW + addBtnW + 10, topY, resetW, 20).build()
        );

        // Blacklist rows (with All/Client/Server scope toggle + Delete button on each row)
        this.listTop = topY + 28;
        int rowStep = 24;
        int startIndex = this.page * ITEMS_PER_PAGE;
        int endIndex = Math.min(entries.size(), startIndex + ITEMS_PER_PAGE);
        int delX = panelLeft + panelW - DEL_BTN_W;
        int scopeX = delX - BTN_GAP - SCOPE_BTN_W;

        for (int i = startIndex; i < endIndex; i++) {
            String rawEntry = entries.get(i);
            BlacklistScope scope = ClearTagsConfig.parseBlacklistScope(rawEntry);
            int rowY = this.listTop + (i - startIndex) * rowStep;

            this.addRenderableWidget(
                Button.builder(formatScopeLabel(scope), btn -> {
                    ClearTagsConfig.get().cycleParticleBlacklistScope(rawEntry);
                    reopenAtPage(this.page);
                }).bounds(scopeX, rowY, SCOPE_BTN_W, 20).build()
            );

            this.addRenderableWidget(
                Button.builder(Component.translatable("button.cleartags.clear_slot"), btn -> {
                    ClearTagsConfig.get().removeParticleBlacklistEntry(rawEntry);
                    reopenAtPage(this.page);
                }).bounds(delX, rowY, DEL_BTN_W, 20).build()
            );
        }

        // Footer: Prev / Done / Next
        int footerY = this.listTop + ITEMS_PER_PAGE * rowStep + 8;
        int navW = 76;
        int doneW = 112;

        Button prevBtn = this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.prev_page"), btn -> reopenAtPage(this.page - 1))
                .bounds(panelLeft, footerY, navW, 20)
                .build()
        );
        prevBtn.active = this.page > 0;

        this.addRenderableWidget(
            Button.builder(CommonComponents.GUI_DONE, btn -> this.onClose())
                .bounds((this.width - doneW) / 2, footerY, doneW, 20)
                .build()
        );

        Button nextBtn = this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.next_page"), btn -> reopenAtPage(this.page + 1))
                .bounds(panelLeft + panelW - navW, footerY, navW, 20)
                .build()
        );
        nextBtn.active = this.page < totalPages - 1;
        this.footerHintY = footerY + 26;
    }

    private static Component formatScopeLabel(BlacklistScope scope) {
        return switch (scope) {
            case ALL -> Component.literal("All").withStyle(s -> s.withColor(0xFF9966));
            case CLIENT -> Component.literal("Client").withStyle(s -> s.withColor(0xFFEE55));
            case SERVER -> Component.literal("Server").withStyle(s -> s.withColor(0x55FFFF));
        };
    }

    private void addEntryFromInput() {
        String raw = this.inputBox.getValue().trim();
        if (raw.isEmpty()) {
            if (this.minecraft != null) {
                this.minecraft.gui.setScreen(new ParticlePickerScreen(this));
            }
            return;
        }
        ClearTagsConfig.get().addParticleBlacklistEntry(raw);
        reopenAtPage(this.page);
    }

    public ParticleBlacklistScreen createRefreshed() {
        return new ParticleBlacklistScreen(this.parent, this.page);
    }

    private void reopenAtPage(int targetPage) {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(new ParticleBlacklistScreen(this.parent, targetPage));
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.inputBox != null && this.inputBox.isFocused()) {
            if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
                addEntryFromInput();
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        List<String> entries = ClearTagsConfig.get().particleBlockBlacklist;
        int totalPages = Math.max(1, (entries.size() + ITEMS_PER_PAGE - 1) / ITEMS_PER_PAGE);

        Component header = Component.translatable(
            "screen.cleartags.particle_blacklist.header",
            entries.size(),
            this.page + 1,
            totalPages
        );
        graphics.centeredText(this.font, header, this.width / 2, 14, 0xFFFFFFFF);

        int rowStep = 24;
        int listH = ITEMS_PER_PAGE * rowStep - 4;

        if (entries.isEmpty()) {
            graphics.fill(panelLeft, listTop, panelLeft + panelW, listTop + listH, 0x66101014);
            graphics.outline(panelLeft, listTop, panelW, listH, 0x55888899);
            graphics.centeredText(
                this.font,
                Component.translatable("hint.cleartags.particle_blacklist_empty"),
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
        int endIndex = Math.min(entries.size(), startIndex + ITEMS_PER_PAGE);
        int nameBoxW = panelW - SCOPE_BTN_W - DEL_BTN_W - BTN_GAP * 2;

        for (int i = startIndex; i < endIndex; i++) {
            String rawEntry = entries.get(i);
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
