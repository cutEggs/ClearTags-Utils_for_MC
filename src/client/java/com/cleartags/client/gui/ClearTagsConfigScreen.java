package com.cleartags.client.gui;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.AmethystProtectMode;
import com.cleartags.client.config.ClearTagsConfig.BreakIndicatorMode;
import com.cleartags.client.config.ClearTagsConfig.CropProtectMode;
import com.cleartags.client.config.ClearTagsConfig.FishReminderMode;
import com.cleartags.client.config.ClearTagsConfig.ItemEspMode;
import com.cleartags.client.config.ClearTagsConfig.ItemEspStyle;
import com.cleartags.client.config.ClearTagsConfig.ParticleEspMode;
import com.cleartags.client.config.ClearTagsConfig.PlayerEspMode;
import com.cleartags.client.config.ClearTagsConfig.SelfShaderMode;
import com.cleartags.client.render.ParticleBlockEspRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;
import java.util.function.Supplier;

public class ClearTagsConfigScreen extends Screen {
    private static final int TOTAL_PAGES = 4;
    private static final int MAX_CONTENT_ROWS = 6;
    private static final int TAB_HEIGHT = 20;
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

    // Layout bounds for custom modern tab header strip & options backdrop
    private int panelLeftX;
    private int panelWidth;
    private int tabBarY;
    private int contentStartY;
    private int contentAreaH;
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

        int totalBlockH = TAB_HEIGHT + 12 + MAX_CONTENT_ROWS * rowStep + 10 + buttonH + 16;
        int tabY = Math.max(26, (this.height - totalBlockH) / 2);

        this.panelLeftX = leftX;
        this.panelWidth = fullW;
        this.tabBarY = tabY;
        this.contentStartY = tabY + TAB_HEIGHT + 12;
        this.contentAreaH = MAX_CONTENT_ROWS * rowStep;

        switch (currentPage) {
            case 0 -> initNametagPage(cfg, leftX, rightX, colW, fullW, buttonH, rowStep, contentStartY);
            case 1 -> initVisualsPage(cfg, leftX, rightX, colW, fullW, buttonH, rowStep, contentStartY);
            case 2 -> initSocialPage(cfg, leftX, rightX, colW, fullW, buttonH, rowStep, contentStartY);
            default -> initQolPage(cfg, leftX, rightX, colW, fullW, buttonH, rowStep, contentStartY);
        }

        // Fixed footer: Prev / Done / Next
        int navY = contentStartY + contentAreaH + 8;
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

        this.footerHintY = navY + buttonH + 8;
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

        // Row 6: Show Self Nametag (Freecam / F5) & Show Invisible Players (Nametags / Tracers / ESP)
        addToggle(leftX, y, colW, buttonH, "option.cleartags.show_self", cfg.showSelf, v -> cfg.showSelf = v);
        addToggle(rightX, y, colW, buttonH, "option.cleartags.show_invisible", cfg.showInvisible, v -> cfg.showInvisible = v);
    }

    /**
     * Tab 2: Visuals / ESP (Player ESP, Tracers, SelfShader, Gamma, Dropped Item ESP, Outline Width, Break Indicator).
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

        // Row 2: SelfShader (first-person hand & held item highlight) & Gamma slider (Default - 1500%)
        this.addRenderableWidget(
            new CycleButton.Builder<SelfShaderMode>(
                mode -> Component.translatable(mode.translationKey()),
                () -> cfg.selfShaderMode
            )
                .withValues(SelfShaderMode.values())
                .create(
                    leftX, y, colW, buttonH,
                    Component.translatable("option.cleartags.self_shader"),
                    (button, value) -> {
                        cfg.selfShaderMode = value;
                        ClearTagsConfig.save();
                    }
                )
        );
        this.addRenderableWidget(new GammaSlider(rightX, y, colW, buttonH, cfg));
        y += rowStep;

        // Row 3: Dropped Item ESP mode (OFF / ON / ON + NAME)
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

        // Row 4: Item ESP Style & Item Color toggle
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

        // Row 5: Shared ESP Outline Width slider (1px - 4px)
        this.addRenderableWidget(new OutlineWidthSlider(leftX, y, fullW, buttonH, cfg));
        y += rowStep;

        // Row 6: Break Indicator & BreakESP Thru Walls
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

        // Row 5: Open Command Shortcuts & Stop-Move Buffer slider (0 - 4 ticks)
        this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.open_shortcuts"), btn -> {
                if (this.minecraft != null) {
                    this.minecraft.gui.setScreen(new CommandShortcutScreen(this));
                }
            }).bounds(leftX, y, colW, buttonH).build()
        );
        this.addRenderableWidget(new StopGraceSlider(rightX, y, colW, buttonH, cfg));
        y += rowStep;

        // Row 6: Discord RPC settings (full width)
        this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.discord_rpc"), btn -> {
                if (this.minecraft != null) {
                    this.minecraft.gui.setScreen(new DiscordRpcConfigScreen(this));
                }
            }).bounds(leftX, y, fullW, buttonH).build()
        );
    }

    /**
     * Tab 4: QoLs & Protections
     * - Rows 1-2: Farming protections (Crop Protection, No Break Stems, No Break Farmland, No Hoe Till)
     * - Rows 3-4: Tool & Block protections (No Shovel Path, No Axe Strip, No Scrape Copper, Amethyst Protection)
     * - Rows 5-6: Utilities & ESP (Fish Reminder, Auto Sprint, Particle Block ESP, Particle Blacklist)
     */
    private void initQolPage(
        ClearTagsConfig cfg,
        int leftX, int rightX, int colW, int fullW,
        int buttonH, int rowStep, int y
    ) {
        // Row 1 (Farming): Immature Crop Protection & Anti Axe Break Stems
        this.addRenderableWidget(
            new CycleButton.Builder<CropProtectMode>(
                mode -> Component.translatable(mode.translationKey()),
                () -> cfg.cropProtectMode
            )
                .withValues(CropProtectMode.values())
                .create(
                    leftX, y, colW, buttonH,
                    Component.translatable("option.cleartags.crop_protect"),
                    (button, value) -> {
                        cfg.cropProtectMode = value;
                        ClearTagsConfig.save();
                    }
                )
        );
        addToggle(rightX, y, colW, buttonH, "option.cleartags.no_axe_break_stems", cfg.preventAxeBreakStems, v -> cfg.preventAxeBreakStems = v);
        y += rowStep;

        // Row 2 (Farming): Anti Hoe Break Farmland & Anti Hoe Till
        addToggle(leftX, y, colW, buttonH, "option.cleartags.no_hoe_break_farmland", cfg.preventHoeBreakFarmland, v -> cfg.preventHoeBreakFarmland = v);
        addToggle(rightX, y, colW, buttonH, "option.cleartags.no_hoe_till", cfg.preventHoeTill, v -> cfg.preventHoeTill = v);
        y += rowStep;

        // Row 3 (Tools & Blocks): Anti Shovel Path & Anti Axe Strip
        addToggle(leftX, y, colW, buttonH, "option.cleartags.no_shovel_path", cfg.preventShovelPath, v -> cfg.preventShovelPath = v);
        addToggle(rightX, y, colW, buttonH, "option.cleartags.no_axe_strip", cfg.preventAxeStrip, v -> cfg.preventAxeStrip = v);
        y += rowStep;

        // Row 4 (Tools & Blocks): Anti Axe Scrape Copper & Amethyst Protection (OFF / BUDDING_ONLY / ALL)
        addToggle(leftX, y, colW, buttonH, "option.cleartags.no_axe_scrape_copper", cfg.preventAxeScrapeCopper, v -> cfg.preventAxeScrapeCopper = v);
        this.addRenderableWidget(
            new CycleButton.Builder<AmethystProtectMode>(
                mode -> Component.translatable(mode.translationKey()),
                () -> cfg.amethystProtectMode
            )
                .withValues(AmethystProtectMode.values())
                .create(
                    rightX, y, colW, buttonH,
                    Component.translatable("option.cleartags.amethyst_protect"),
                    (button, value) -> {
                        cfg.amethystProtectMode = value;
                        ClearTagsConfig.save();
                    }
                )
        );
        y += rowStep;

        // Row 5 (Utilities): Fish Reminder & Auto Toggle Sprint
        this.addRenderableWidget(
            new CycleButton.Builder<FishReminderMode>(
                mode -> Component.translatable(mode.translationKey()),
                () -> cfg.fishReminderMode
            )
                .withValues(FishReminderMode.values())
                .create(
                    leftX, y, colW, buttonH,
                    Component.translatable("option.cleartags.fish_reminder"),
                    (button, value) -> {
                        cfg.fishReminderMode = value;
                        ClearTagsConfig.save();
                    }
                )
        );
        addToggle(rightX, y, colW, buttonH, "option.cleartags.auto_sprint", cfg.autoSprint, v -> cfg.autoSprint = v);
        y += rowStep;

        // Row 6: Particle ESP (OFF / Normal / X-Ray) & Blacklist editor
        this.addRenderableWidget(
            new CycleButton.Builder<ParticleEspMode>(
                mode -> Component.translatable(mode.translationKey()),
                () -> cfg.particleEspMode
            )
                .withValues(ParticleEspMode.values())
                .create(
                    leftX, y, colW, buttonH,
                    Component.translatable("option.cleartags.particle_block_esp"),
                    (button, value) -> {
                        cfg.particleEspMode = value;
                        cfg.particleBlockEsp = (value != ParticleEspMode.OFF);
                        if (value == ParticleEspMode.OFF) {
                            ParticleBlockEspRenderer.clear();
                        }
                        ClearTagsConfig.save();
                    }
                )
        );
        int blacklistCount = cfg.particleBlockBlacklist != null ? cfg.particleBlockBlacklist.size() : 0;
        this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.particle_blacklist", blacklistCount), btn -> {
                if (this.minecraft != null) {
                    this.minecraft.gui.setScreen(new ParticleBlacklistScreen(this));
                }
            }).bounds(rightX, y, colW, buttonH).build()
        );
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
    public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            double mx = event.x();
            double my = event.y();
            if (my >= tabBarY && my <= tabBarY + TAB_HEIGHT && mx >= panelLeftX && mx <= panelLeftX + panelWidth) {
                int tabW = panelWidth / TOTAL_PAGES;
                int clickedIdx = Math.max(0, Math.min(TOTAL_PAGES - 1, (int) ((mx - panelLeftX) / tabW)));
                if (clickedIdx != currentPage && this.minecraft != null) {
                    this.minecraft.getSoundManager().play(
                        SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f)
                    );
                    switchPage(clickedIdx);
                    return true;
                }
            }
        }
        return super.mouseClicked(event, isDoubleClick);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Draw subtle dark glass container behind options so the top tab strip and content panel feel cleanly unified
        int cardPad = 6;
        int cardLeft = panelLeftX - cardPad;
        int cardRight = panelLeftX + panelWidth + cardPad;
        int cardTop = tabBarY;
        int cardBottom = contentStartY + contentAreaH + 2;
        graphics.fill(cardLeft, cardTop, cardRight, cardBottom, 0x77090C12);
        graphics.outline(cardLeft, cardTop, cardRight - cardLeft, cardBottom - cardTop, 0x883A4759);

        // Draw custom flat modern category tab header bar (visually distinct from vanilla option buttons below!)
        graphics.fill(cardLeft + 1, tabBarY + 1, cardRight - 1, tabBarY + TAB_HEIGHT, 0xCC0D121B);
        graphics.fill(cardLeft + 1, tabBarY + TAB_HEIGHT, cardRight - 1, tabBarY + TAB_HEIGHT + 1, 0xCC4B5D73);

        int tabW = panelWidth / TOTAL_PAGES;
        for (int i = 0; i < TOTAL_PAGES; i++) {
            int tx = panelLeftX + i * tabW;
            int tw = (i == TOTAL_PAGES - 1) ? (panelLeftX + panelWidth - tx) : tabW;
            boolean active = (i == currentPage);
            boolean hovered = !active
                && mouseX >= tx && mouseX < tx + tw
                && mouseY >= tabBarY && mouseY < tabBarY + TAB_HEIGHT;

            if (active) {
                graphics.fill(tx, tabBarY + 1, tx + tw, tabBarY + TAB_HEIGHT, 0xDD173044);
                // Bright 2px cyan accent bar directly on the divider line
                graphics.fill(tx, tabBarY + TAB_HEIGHT - 1, tx + tw, tabBarY + TAB_HEIGHT + 1, 0xFF55FFFF);
            } else if (hovered) {
                graphics.fill(tx, tabBarY + 1, tx + tw, tabBarY + TAB_HEIGHT, 0x88202D3E);
            }

            // Subtle vertical separator between tabs
            if (i > 0) {
                graphics.fill(tx, tabBarY + 4, tx + 1, tabBarY + TAB_HEIGHT - 3, 0x664A5A6E);
            }

            int textColor = active ? 0xFF55FFFF : (hovered ? 0xFFE6F2FF : 0xFF9AA8B8);
            graphics.centeredText(
                this.font,
                Component.translatable(TAB_KEYS[i]),
                tx + tw / 2,
                tabBarY + (TAB_HEIGHT - this.font.lineHeight) / 2 + 1,
                textColor
            );
        }

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        // Screen title cleanly above the tab strip
        graphics.centeredText(this.font, this.title, this.width / 2, Math.max(8, tabBarY - 14), 0xFFFFFFFF);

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

    private static final class GammaSlider extends AbstractSliderButton {
        private final ClearTagsConfig config;

        GammaSlider(int x, int y, int width, int height, ClearTagsConfig config) {
            super(x, y, width, height, Component.empty(), gammaToNormalized(config.gammaOverride));
            this.config = config;
            updateMessage();
        }

        private static double gammaToNormalized(float gamma) {
            double n = (gamma - ClearTagsConfig.MIN_GAMMA)
                / (ClearTagsConfig.MAX_GAMMA - ClearTagsConfig.MIN_GAMMA);
            return Math.max(0.0, Math.min(1.0, n));
        }

        private float normalizedToGamma() {
            float raw = ClearTagsConfig.MIN_GAMMA
                + (float) this.value * (ClearTagsConfig.MAX_GAMMA - ClearTagsConfig.MIN_GAMMA);
            return Math.round(raw * 2.0f) / 2.0f; // 50% steps (0.0 = Default, 0.5..15.0 = 50%..1500%)
        }

        @Override
        protected void updateMessage() {
            float g = normalizedToGamma();
            if (g <= 0.0f) {
                this.setMessage(Component.translatable("option.cleartags.gamma_default"));
            } else {
                int percent = Math.round(g * 100.0f);
                this.setMessage(Component.translatable("option.cleartags.gamma_value", percent + "%"));
            }
        }

        @Override
        protected void applyValue() {
            this.config.gammaOverride = normalizedToGamma();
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
