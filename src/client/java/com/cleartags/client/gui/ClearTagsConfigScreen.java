package com.cleartags.client.gui;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.BreakIndicatorMode;
import com.cleartags.client.config.ClearTagsConfig.CropProtectMode;
import com.cleartags.client.config.ClearTagsConfig.FishReminderMode;
import com.cleartags.client.config.ClearTagsConfig.ItemEspMode;
import com.cleartags.client.config.ClearTagsConfig.ItemEspStyle;
import com.cleartags.client.config.ClearTagsConfig.PlayerEspMode;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;
import java.util.function.Supplier;

public class ClearTagsConfigScreen extends Screen {
    private static final int TOTAL_PAGES = 4;
    private static final int MAX_CONTENT_ROWS = 6;
    private static final String[] TAB_KEYS = {
        "tab.cleartags.nametags",
        "tab.cleartags.visuals",
        "tab.cleartags.social",
        "tab.cleartags.qols"
    };

    @Nullable
    private final Screen parent;
    private int currentPage;
    private ScaleSlider nearScaleSlider;
    private ScaleSlider farScaleSlider;
    private CycleButton<Boolean> breakThroughWallsButton;

    private int activeTabX;
    private int activeTabY;
    private int activeTabW;
    private int footerHintY;

    public ClearTagsConfigScreen(@Nullable Screen parent) {
        this(parent, 0);
    }

    public ClearTagsConfigScreen(@Nullable Screen parent, int page) {
        super(Component.translatable("screen.cleartags.title"));
        this.parent = parent;
        this.currentPage = Math.max(0, Math.min(TOTAL_PAGES - 1, page));
    }

    @Override
    protected void init() {
        ClearTagsConfig cfg = ClearTagsConfig.get();

        int colW = 152;
        int colGap = 8;
        int fullW = colW * 2 + colGap; // 312px
        int buttonH = 20;
        int rowStep = 24;

        int leftX = (this.width - fullW) / 2;
        int rightX = leftX + colW + colGap;

        // Vertical layout: title (y=12) -> 4 category tabs -> 6 content rows -> footer nav -> hint
        int totalBlockH = 28 + MAX_CONTENT_ROWS * rowStep + 6 + buttonH + 18;
        int tabY = Math.max(28, (this.height - totalBlockH) / 2);

        // Top 4 clickable category tabs (75 * 4 + 4 * 3 = 312px == fullW)
        int tabGap = 4;
        int tabW = (fullW - tabGap * (TOTAL_PAGES - 1)) / TOTAL_PAGES;
        for (int i = 0; i < TOTAL_PAGES; i++) {
            final int targetPage = i;
            int tx = leftX + i * (tabW + tabGap);
            Button tabBtn = this.addRenderableWidget(
                Button.builder(Component.translatable(TAB_KEYS[i]), btn -> switchPage(targetPage))
                    .bounds(tx, tabY, tabW, buttonH)
                    .build()
            );
            if (i == currentPage) {
                tabBtn.active = false;
                activeTabX = tx;
                activeTabY = tabY;
                activeTabW = tabW;
            }
        }

        int contentY = tabY + 28;
        switch (currentPage) {
            case 0 -> initNametagPage(cfg, leftX, rightX, colW, fullW, buttonH, rowStep, contentY);
            case 1 -> initVisualsPage(cfg, leftX, rightX, colW, fullW, buttonH, rowStep, contentY);
            case 2 -> initSocialPage(cfg, leftX, rightX, colW, fullW, buttonH, rowStep, contentY);
            default -> initQolPage(cfg, leftX, rightX, colW, fullW, buttonH, rowStep, contentY);
        }

        // Fixed footer: Prev / Done / Next
        int navY = contentY + MAX_CONTENT_ROWS * rowStep + 6;
        int navBtnW = 90;

        Button prevBtn = this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.prev_page"), btn -> switchPage(currentPage - 1))
                .bounds(leftX, navY, navBtnW, buttonH)
                .build()
        );
        prevBtn.active = currentPage > 0;

        Button nextBtn = this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.next_page"), btn -> switchPage(currentPage + 1))
                .bounds(leftX + fullW - navBtnW, navY, navBtnW, buttonH)
                .build()
        );
        nextBtn.active = currentPage < TOTAL_PAGES - 1;

        int doneW = 120;
        this.addRenderableWidget(
            Button.builder(CommonComponents.GUI_DONE, btn -> this.onClose())
                .bounds((this.width - doneW) / 2, navY, doneW, buttonH)
                .build()
        );

        footerHintY = navY + buttonH + 8;
    }

    /**
     * Tab 1: Nametags (all player nametag toggles and scaling).
     */
    private void initNametagPage(
        ClearTagsConfig cfg,
        int leftX, int rightX, int colW, int fullW,
        int buttonH, int rowStep, int y
    ) {
        // Row 1: Nametags master switch & Auto Scale toggle
        addToggle(leftX, y, colW, buttonH, "option.cleartags.enabled", cfg.enabled, v -> cfg.enabled = v);
        addToggle(rightX, y, colW, buttonH, "option.cleartags.auto_scale", cfg.autoScale, v -> {
            cfg.autoScale = v;
            if (farScaleSlider != null) {
                farScaleSlider.active = v;
            }
            if (nearScaleSlider != null) {
                nearScaleSlider.refreshFromConfig();
            }
        });
        y += rowStep;

        // Row 2: Independent Near Size & Far Size sliders (15% - 300%)
        nearScaleSlider = this.addRenderableWidget(new ScaleSlider(
            leftX, y, colW, buttonH,
            () -> cfg.autoScale ? "option.cleartags.near_scale" : "option.cleartags.fixed_scale",
            () -> cfg.nearTagScale,
            val -> cfg.nearTagScale = val
        ));

        farScaleSlider = this.addRenderableWidget(new ScaleSlider(
            rightX, y, colW, buttonH,
            () -> "option.cleartags.far_scale",
            () -> cfg.farTagScale,
            val -> cfg.farTagScale = val
        ));
        farScaleSlider.active = cfg.autoScale;
        y += rowStep;

        // Row 3: Items & Enchantments
        addToggle(leftX, y, colW, buttonH, "option.cleartags.show_items", cfg.showItems, v -> cfg.showItems = v);
        addToggle(rightX, y, colW, buttonH, "option.cleartags.show_enchants", cfg.showEnchants, v -> cfg.showEnchants = v);
        y += rowStep;

        // Row 4: Gamemode & Ping
        addToggle(leftX, y, colW, buttonH, "option.cleartags.show_gamemode", cfg.showGameMode, v -> cfg.showGameMode = v);
        addToggle(rightX, y, colW, buttonH, "option.cleartags.show_ping", cfg.showPing, v -> cfg.showPing = v);
        y += rowStep;

        // Row 5: HP & AntiBot
        addToggle(leftX, y, colW, buttonH, "option.cleartags.show_health", cfg.showHealth, v -> cfg.showHealth = v);
        addToggle(rightX, y, colW, buttonH, "option.cleartags.antibot", cfg.antiBot, v -> cfg.antiBot = v);
        y += rowStep;

        // Row 6: Show Self Nametag (for Freecam / F5)
        addToggle(leftX, y, fullW, buttonH, "option.cleartags.show_self", cfg.showSelf, v -> cfg.showSelf = v);
    }

    /**
     * Tab 2: Visuals / ESP (Player ESP, Tracers, Dropped Item ESP, Outline Width, Break Indicator).
     */
    private void initVisualsPage(
        ClearTagsConfig cfg,
        int leftX, int rightX, int colW, int fullW,
        int buttonH, int rowStep, int y
    ) {
        // Row 1: Player ESP & Tracers
        this.addRenderableWidget(
            new CycleButton.Builder<PlayerEspMode>(
                mode -> Component.translatable(mode.translationKey()),
                () -> cfg.playerEspMode
            )
                .withValues(PlayerEspMode.values())
                .create(
                    leftX, y, colW, buttonH,
                    Component.translatable("option.cleartags.player_esp"),
                    (button, value) -> {
                        cfg.playerEspMode = value;
                        cfg.showSkeleton = (value == PlayerEspMode.SKELETON);
                        ClearTagsConfig.save();
                    }
                )
        );
        addToggle(rightX, y, colW, buttonH, "option.cleartags.show_tracers", cfg.showTracers, v -> cfg.showTracers = v);
        y += rowStep;

        // Row 2: Dropped Item ESP mode (OFF / ON / ON + NAME)
        this.addRenderableWidget(
            new CycleButton.Builder<ItemEspMode>(
                mode -> Component.translatable(mode.translationKey()),
                () -> cfg.itemEspMode
            )
                .withValues(ItemEspMode.values())
                .create(
                    leftX, y, fullW, buttonH,
                    Component.translatable("option.cleartags.item_esp"),
                    (button, value) -> {
                        cfg.itemEspMode = value;
                        ClearTagsConfig.save();
                    }
                )
        );
        y += rowStep;

        // Row 3: Item ESP Style & Item Color toggle
        this.addRenderableWidget(
            new CycleButton.Builder<ItemEspStyle>(
                style -> Component.translatable(style.translationKey()),
                () -> cfg.itemEspStyle
            )
                .withValues(ItemEspStyle.values())
                .create(
                    leftX, y, colW, buttonH,
                    Component.translatable("option.cleartags.item_esp_style"),
                    (button, value) -> {
                        cfg.itemEspStyle = value;
                        ClearTagsConfig.save();
                    }
                )
        );
        addToggle(rightX, y, colW, buttonH, "option.cleartags.item_esp_color", cfg.itemEspItemColor, v -> cfg.itemEspItemColor = v);
        y += rowStep;

        // Row 4: Shared ESP Outline Width slider (1px - 4px)
        this.addRenderableWidget(new OutlineWidthSlider(leftX, y, fullW, buttonH, cfg));
        y += rowStep;

        // Row 5: Break Indicator & BreakESP Thru Walls
        this.addRenderableWidget(
            new CycleButton.Builder<BreakIndicatorMode>(
                mode -> Component.translatable(mode.translationKey()),
                () -> cfg.breakIndicatorMode
            )
                .withValues(BreakIndicatorMode.values())
                .create(
                    leftX, y, colW, buttonH,
                    Component.translatable("option.cleartags.break_indicator"),
                    (button, value) -> {
                        cfg.breakIndicatorMode = value;
                        if (breakThroughWallsButton != null) {
                            breakThroughWallsButton.active = (value != BreakIndicatorMode.OFF);
                        }
                        ClearTagsConfig.save();
                    }
                )
        );
        breakThroughWallsButton = this.addRenderableWidget(
            CycleButton.onOffBuilder(cfg.breakIndicatorThroughWalls)
                .create(
                    rightX, y, colW, buttonH,
                    Component.translatable("option.cleartags.break_through_walls"),
                    (button, value) -> {
                        cfg.breakIndicatorThroughWalls = value;
                        ClearTagsConfig.save();
                    }
                )
        );
        breakThroughWallsButton.active = (cfg.breakIndicatorMode != BreakIndicatorMode.OFF);
    }

    /**
     * Tab 3: Social, Chat & Shortcuts (Friends, Tab Highlight, Chat tools, F2 Copy, Shortcuts).
     */
    private void initSocialPage(
        ClearTagsConfig cfg,
        int leftX, int rightX, int colW, int fullW,
        int buttonH, int rowStep, int y
    ) {
        // Row 1: MCF & Friend Tracers
        addToggle(leftX, y, colW, buttonH, "option.cleartags.mcf", cfg.mcfEnabled, v -> cfg.mcfEnabled = v);
        addToggle(rightX, y, colW, buttonH, "option.cleartags.friend_tracers", cfg.showFriendTracers, v -> cfg.showFriendTracers = v);
        y += rowStep;

        // Row 2: Show Tab Friends (light-blue friends + Chroma self) & Edit Friend List
        addToggle(leftX, y, colW, buttonH, "option.cleartags.show_tab_friends", cfg.showTabFriends, v -> cfg.showTabFriends = v);
        int friendCount = cfg.friends != null ? cfg.friends.size() : 0;
        this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.edit_friends", friendCount), btn -> {
                if (this.minecraft != null) {
                    this.minecraft.gui.setScreen(new FriendListScreen(this));
                }
            }).bounds(rightX, y, colW, buttonH).build()
        );
        y += rowStep;

        // Row 3: Chat Reminder & Alt+Click Copy Chat
        addToggle(leftX, y, colW, buttonH, "option.cleartags.chat_reminder", cfg.chatReminder, v -> cfg.chatReminder = v);
        addToggle(rightX, y, colW, buttonH, "option.cleartags.alt_copy_chat", cfg.altClickCopyChat, v -> cfg.altClickCopyChat = v);
        y += rowStep;

        // Row 4: Infinite Chat & F2 Auto Copy Screenshot
        addToggle(leftX, y, colW, buttonH, "option.cleartags.infinite_chat", cfg.infiniteChat, v -> cfg.infiniteChat = v);
        addToggle(rightX, y, colW, buttonH, "option.cleartags.auto_copy_screenshot", cfg.autoCopyScreenshot, v -> cfg.autoCopyScreenshot = v);
        y += rowStep;

        // Row 5: Open Command Shortcuts screen
        this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.open_shortcuts"), btn -> {
                if (this.minecraft != null) {
                    this.minecraft.gui.setScreen(new CommandShortcutScreen(this));
                }
            }).bounds(leftX, y, fullW, buttonH).build()
        );
        y += rowStep;

        // Row 6: Stop-Move Buffer slider (0 - 4 ticks)
        this.addRenderableWidget(new StopGraceSlider(leftX, y, fullW, buttonH, cfg));
    }

    /**
     * Tab 4: QoLs & Farming (Crop/Tool protections, Fish Reminder, Auto Sprint).
     */
    private void initQolPage(
        ClearTagsConfig cfg,
        int leftX, int rightX, int colW, int fullW,
        int buttonH, int rowStep, int y
    ) {
        // Row 1: Immature Crop Protection (OFF / HOE_ONLY / ALL)
        this.addRenderableWidget(
            new CycleButton.Builder<CropProtectMode>(
                mode -> Component.translatable(mode.translationKey()),
                () -> cfg.cropProtectMode
            )
                .withValues(CropProtectMode.values())
                .create(
                    leftX, y, fullW, buttonH,
                    Component.translatable("option.cleartags.crop_protect"),
                    (button, value) -> {
                        cfg.cropProtectMode = value;
                        ClearTagsConfig.save();
                    }
                )
        );
        y += rowStep;

        // Row 2: Anti Hoe Break Farmland & Anti Hoe Till
        addToggle(leftX, y, colW, buttonH, "option.cleartags.no_hoe_break_farmland", cfg.preventHoeBreakFarmland, v -> cfg.preventHoeBreakFarmland = v);
        addToggle(rightX, y, colW, buttonH, "option.cleartags.no_hoe_till", cfg.preventHoeTill, v -> cfg.preventHoeTill = v);
        y += rowStep;

        // Row 3: Anti Shovel Path & Anti Axe Strip
        addToggle(leftX, y, colW, buttonH, "option.cleartags.no_shovel_path", cfg.preventShovelPath, v -> cfg.preventShovelPath = v);
        addToggle(rightX, y, colW, buttonH, "option.cleartags.no_axe_strip", cfg.preventAxeStrip, v -> cfg.preventAxeStrip = v);
        y += rowStep;

        // Row 4: Anti Axe Break Stems & Fish Reminder
        addToggle(leftX, y, colW, buttonH, "option.cleartags.no_axe_break_stems", cfg.preventAxeBreakStems, v -> cfg.preventAxeBreakStems = v);
        this.addRenderableWidget(
            new CycleButton.Builder<FishReminderMode>(
                mode -> Component.translatable(mode.translationKey()),
                () -> cfg.fishReminderMode
            )
                .withValues(FishReminderMode.values())
                .create(
                    rightX, y, colW, buttonH,
                    Component.translatable("option.cleartags.fish_reminder"),
                    (button, value) -> {
                        cfg.fishReminderMode = value;
                        ClearTagsConfig.save();
                    }
                )
        );
        y += rowStep;

        // Row 5: Auto Toggle Sprint
        addToggle(leftX, y, fullW, buttonH, "option.cleartags.auto_sprint", cfg.autoSprint, v -> cfg.autoSprint = v);
    }

    private void switchPage(int newPage) {
        int clamped = Math.max(0, Math.min(TOTAL_PAGES - 1, newPage));
        if (clamped != this.currentPage && this.minecraft != null) {
            this.minecraft.gui.setScreen(new ClearTagsConfigScreen(this.parent, clamped));
        }
    }

    private void addToggle(int x, int y, int w, int h, String translationKey, boolean initial, Consumer<Boolean> setter) {
        this.addRenderableWidget(
            CycleButton.onOffBuilder(initial)
                .create(x, y, w, h, Component.translatable(translationKey), (button, value) -> {
                    setter.accept(value);
                    ClearTagsConfig.save();
                })
        );
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        // Screen title
        graphics.centeredText(this.font, this.title, this.width / 2, Math.max(8, activeTabY - 14), 0xFFFFFFFF);

        // Active category tab cyan accent underline + subtle outline
        if (activeTabW > 0) {
            graphics.outline(activeTabX, activeTabY, activeTabW, 20, 0xFF55FFFF);
            graphics.fill(activeTabX + 1, activeTabY + 18, activeTabX + activeTabW - 1, activeTabY + 20, 0xFF55FFFF);
        }

        // Context-specific footer hint
        if (currentPage == 2) {
            graphics.centeredText(
                this.font,
                Component.translatable("hint.cleartags.shortcuts_key"),
                this.width / 2,
                footerHintY,
                0xFFAAAAAA
            );
        } else if (currentPage == 3) {
            graphics.centeredText(
                this.font,
                Component.translatable("hint.cleartags.crop_protect"),
                this.width / 2,
                footerHintY,
                0xFFAAAAAA
            );
        }
    }

    @Override
    public void onClose() {
        ClearTagsConfig.save();
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }

    private static final class ScaleSlider extends AbstractSliderButton {
        private final Supplier<String> translationKeySupplier;
        private final Supplier<Float> getter;
        private final Consumer<Float> setter;

        ScaleSlider(
            int x, int y, int width, int height,
            Supplier<String> translationKeySupplier,
            Supplier<Float> getter,
            Consumer<Float> setter
        ) {
            super(x, y, width, height, Component.empty(), scaleToNormalized(getter.get()));
            this.translationKeySupplier = translationKeySupplier;
            this.getter = getter;
            this.setter = setter;
            updateMessage();
        }

        private static double scaleToNormalized(float scale) {
            double n = (scale - ClearTagsConfig.MIN_SCALE_LIMIT)
                / (ClearTagsConfig.MAX_SCALE_LIMIT - ClearTagsConfig.MIN_SCALE_LIMIT);
            return Math.max(0.0, Math.min(1.0, n));
        }

        private float normalizedToScale() {
            float raw = ClearTagsConfig.MIN_SCALE_LIMIT
                + (float) this.value * (ClearTagsConfig.MAX_SCALE_LIMIT - ClearTagsConfig.MIN_SCALE_LIMIT);
            return Math.round(raw * 20.0f) / 20.0f; // 5% step
        }

        void refreshFromConfig() {
            this.value = scaleToNormalized(getter.get());
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            int percent = Math.round(normalizedToScale() * 100.0f);
            this.setMessage(Component.translatable(translationKeySupplier.get(), percent + "%"));
        }

        @Override
        protected void applyValue() {
            setter.accept(normalizedToScale());
            ClearTagsConfig.save();
        }
    }

    private static final class StopGraceSlider extends AbstractSliderButton {
        private final ClearTagsConfig config;

        StopGraceSlider(int x, int y, int width, int height, ClearTagsConfig config) {
            super(x, y, width, height, Component.empty(), ticksToNormalized(config.stopMoveGraceTicks));
            this.config = config;
            updateMessage();
        }

        private static double ticksToNormalized(int ticks) {
            int range = ClearTagsConfig.MAX_STOP_GRACE_TICKS - ClearTagsConfig.MIN_STOP_GRACE_TICKS;
            return (double) (ticks - ClearTagsConfig.MIN_STOP_GRACE_TICKS) / range;
        }

        private int normalizedToTicks() {
            int range = ClearTagsConfig.MAX_STOP_GRACE_TICKS - ClearTagsConfig.MIN_STOP_GRACE_TICKS;
            return ClearTagsConfig.MIN_STOP_GRACE_TICKS + (int) Math.round(this.value * range);
        }

        @Override
        protected void updateMessage() {
            int ticks = normalizedToTicks();
            if (ticks <= 0) {
                this.setMessage(Component.translatable("option.cleartags.stop_grace_off"));
            } else {
                String seconds = String.format("%.2fs", ticks * 0.05);
                this.setMessage(Component.translatable("option.cleartags.stop_grace_ticks", ticks, seconds));
            }
        }

        @Override
        protected void applyValue() {
            this.config.stopMoveGraceTicks = normalizedToTicks();
            ClearTagsConfig.save();
        }
    }

    private static final class OutlineWidthSlider extends AbstractSliderButton {
        private final ClearTagsConfig config;

        OutlineWidthSlider(int x, int y, int width, int height, ClearTagsConfig config) {
            super(x, y, width, height, Component.empty(), widthToNormalized(config.itemEspOutlineWidth));
            this.config = config;
            updateMessage();
        }

        private static double widthToNormalized(int px) {
            int range = ClearTagsConfig.MAX_OUTLINE_WIDTH - ClearTagsConfig.MIN_OUTLINE_WIDTH;
            return (double) (px - ClearTagsConfig.MIN_OUTLINE_WIDTH) / range;
        }

        private int normalizedToWidth() {
            int range = ClearTagsConfig.MAX_OUTLINE_WIDTH - ClearTagsConfig.MIN_OUTLINE_WIDTH;
            return ClearTagsConfig.MIN_OUTLINE_WIDTH + (int) Math.round(this.value * range);
        }

        @Override
        protected void updateMessage() {
            this.setMessage(Component.translatable("option.cleartags.item_esp_outline_width", normalizedToWidth() + "px"));
        }

        @Override
        protected void applyValue() {
            this.config.itemEspOutlineWidth = normalizedToWidth();
            ClearTagsConfig.save();
        }
    }
}
