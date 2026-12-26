package com.cleartags.client.gui;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.AmethystProtectMode;
import com.cleartags.client.config.ClearTagsConfig.ArmorHudStyle;
import com.cleartags.client.config.ClearTagsConfig.BlockSearchMode;
import com.cleartags.client.config.ClearTagsConfig.BreakIndicatorMode;
import com.cleartags.client.config.ClearTagsConfig.ChestAutoPruneMode;
import com.cleartags.client.config.ClearTagsConfig.CropProtectMode;
import com.cleartags.client.config.ClearTagsConfig.DurabilityDisplayMode;
import com.cleartags.client.config.ClearTagsConfig.EnchantDisplayMode;
import com.cleartags.client.config.ClearTagsConfig.FishReminderMode;
import com.cleartags.client.config.ClearTagsConfig.HoverHighlightMode;
import com.cleartags.client.config.ClearTagsConfig.HudBorderStyle;
import com.cleartags.client.config.ClearTagsConfig.ItemEspMode;
import com.cleartags.client.config.ClearTagsConfig.ItemEspStyle;
import com.cleartags.client.config.ClearTagsConfig.ParticleEspMode;
import com.cleartags.client.config.ClearTagsConfig.PlayerEspMode;
import com.cleartags.client.config.ClearTagsConfig.SelfShaderMode;
import com.cleartags.client.render.BlockSearcherRenderer;
import com.cleartags.client.render.ParticleBlockEspRenderer;
import com.cleartags.client.util.ChestSearchManager;
import com.cleartags.client.util.TabFriendsHelper;
import com.cleartags.client.util.WaypointManager;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Modern ClearTags v1.1.0a Dashboard Config GUI:
 * - Frosted dark-glass card with animated Chroma brand header & live global search across all categories
 * - Left vertical category sidebar (6 categories)
 * - Smooth scrollable right content pane with section headers, custom toggle pills, cycle badges, sliders, and action buttons
 */
public class ClearTagsConfigScreen extends Screen {
    private static final String VERSION_LABEL = "v" + FabricLoader.getInstance()
        .getModContainer("cleartags")
        .map(c -> c.getMetadata().getVersion().getFriendlyString())
        .orElse("1.1.1");
    private static final int HEADER_H = 30;
    private static final int FOOTER_H = 22;
    private static final int SIDEBAR_W = 116;
    private static final int ROW_H = 26;
    private static final int SECTION_H = 20;
    private static final int ROW_GAP = 4;

    private static final String[] CATEGORY_KEYS = {
        "tab.cleartags.nametags",
        "tab.cleartags.visuals",
        "tab.cleartags.search_world",
        "tab.cleartags.social",
        "tab.cleartags.qols",
        "tab.cleartags.hud_profiles"
    };

    private static final int[] CATEGORY_ACCENTS = {
        0xFF55FFFF,
        0xFF66BBFF,
        0xFF55FFAA,
        0xFFFF99DD,
        0xFFFFCC55,
        0xFFBB88FF
    };

    @Nullable
    private final Screen parent;
    private int activeCategory;
    private String searchQuery = "";
    private EditBox searchBox;

    // Dashboard geometry
    private int cardX, cardY, cardW, cardH;
    private int contentX, contentY, contentW, contentH;
    private double scrollOffset = 0.0;
    private int maxScroll = 0;

    // All rows for the current view (either active category or live search results)
    private final List<SettingRow> visibleRows = new ArrayList<>();
    @Nullable
    private SliderRow draggingSlider = null;
    private int draggingSliderLeft = 0;
    private int draggingSliderWidth = 1;
    private boolean draggingScrollbar = false;
    private double scrollbarGrabOffsetY = 0.0;

    public ClearTagsConfigScreen(@Nullable Screen parent) {
        this(parent, 0);
    }

    public ClearTagsConfigScreen(@Nullable Screen parent, int category) {
        super(Component.translatable("screen.cleartags.title"));
        this.parent = parent;
        this.activeCategory = Math.max(0, Math.min(CATEGORY_KEYS.length - 1, category));
    }

    @Override
    protected void init() {
        this.cardW = Math.min(520, this.width - 20);
        this.cardH = Math.min(316, this.height - 20);
        this.cardX = (this.width - this.cardW) / 2;
        this.cardY = (this.height - this.cardH) / 2;

        this.contentX = cardX + SIDEBAR_W + 8;
        this.contentY = cardY + HEADER_H + 6;
        this.contentW = cardW - SIDEBAR_W - 22;
        this.contentH = cardH - HEADER_H - FOOTER_H - 12;

        // Global search input in the top header bar
        int searchW = Math.min(165, Math.max(110, cardW - 260));
        int searchX = cardX + cardW - searchW - 26;
        int searchY = cardY + 6;
        this.searchBox = this.addRenderableWidget(new EditBox(
            this.font, searchX, searchY, searchW, 18,
            Component.translatable("field.cleartags.config_search")
        ));
        this.searchBox.setMaxLength(40);
        this.searchBox.setHint(Component.translatable("field.cleartags.config_search"));
        this.searchBox.setValue(this.searchQuery);
        this.searchBox.setResponder(val -> {
            this.searchQuery = val != null ? val : "";
            this.scrollOffset = 0.0;
            rebuildRows();
        });

        rebuildRows();
    }

    private void rebuildRows() {
        ClearTagsConfig cfg = ClearTagsConfig.get();
        this.visibleRows.clear();

        String q = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            buildCategoryRows(activeCategory, cfg, this.visibleRows);
        } else {
            for (int c = 0; c < CATEGORY_KEYS.length; c++) {
                List<SettingRow> catRows = new ArrayList<>();
                buildCategoryRows(c, cfg, catRows);
                List<SettingRow> matched = new ArrayList<>();
                for (SettingRow row : catRows) {
                    if (row instanceof SectionRow) continue;
                    if (row.matchesSearch(q)) {
                        matched.add(row);
                    }
                }
                if (!matched.isEmpty()) {
                    this.visibleRows.add(new SectionRow(Component.translatable(CATEGORY_KEYS[c]).getString()));
                    this.visibleRows.addAll(matched);
                }
            }
        }

        int totalH = 0;
        for (SettingRow row : visibleRows) {
            totalH += row.height() + ROW_GAP;
        }
        this.maxScroll = Math.max(0, totalH - contentH + 4);
        this.scrollOffset = Math.max(0.0, Math.min(maxScroll, scrollOffset));
    }

    private void buildCategoryRows(int category, ClearTagsConfig cfg, List<SettingRow> out) {
        switch (category) {
            case 0 -> {
                // Nametags
                out.add(new SectionRow(tr("section.cleartags.nametags_core")));
                out.add(toggle("option.cleartags.enabled", "nametag master enable", () -> cfg.enabled, v -> cfg.enabled = v));
                out.add(toggle("option.cleartags.auto_scale", "auto distance scale", () -> cfg.autoScale, v -> cfg.autoScale = v));
                out.add(slider(
                    () -> tr(cfg.autoScale ? "option.cleartags.near_scale_label" : "option.cleartags.fixed_scale_label"),
                    "near size scale fixed",
                    () -> (cfg.nearTagScale - ClearTagsConfig.MIN_SCALE_LIMIT) / (ClearTagsConfig.MAX_SCALE_LIMIT - ClearTagsConfig.MIN_SCALE_LIMIT),
                    norm -> cfg.nearTagScale = Math.round((ClearTagsConfig.MIN_SCALE_LIMIT + (float) norm * (ClearTagsConfig.MAX_SCALE_LIMIT - ClearTagsConfig.MIN_SCALE_LIMIT)) * 20.0f) / 20.0f,
                    () -> Math.round(cfg.nearTagScale * 100.0f) + "%",
                    () -> true
                ));
                out.add(slider(
                    () -> tr("option.cleartags.far_scale_label"),
                    "far size scale distance",
                    () -> (cfg.farTagScale - ClearTagsConfig.MIN_SCALE_LIMIT) / (ClearTagsConfig.MAX_SCALE_LIMIT - ClearTagsConfig.MIN_SCALE_LIMIT),
                    norm -> cfg.farTagScale = Math.round((ClearTagsConfig.MIN_SCALE_LIMIT + (float) norm * (ClearTagsConfig.MAX_SCALE_LIMIT - ClearTagsConfig.MIN_SCALE_LIMIT)) * 20.0f) / 20.0f,
                    () -> Math.round(cfg.farTagScale * 100.0f) + "%",
                    () -> cfg.autoScale
                ));

                out.add(new SectionRow(tr("section.cleartags.nametags_elements")));
                out.add(toggle("option.cleartags.show_items", "items armor equipment", () -> cfg.showItems, v -> cfg.showItems = v));
                out.add(cycle(
                    "option.cleartags.show_durability", "durability vanilla percentage bar all",
                    DurabilityDisplayMode.values(), () -> cfg.durabilityDisplayMode,
                    v -> cfg.durabilityDisplayMode = v,
                    m -> tr(m.translationKey()),
                    m -> m != DurabilityDisplayMode.OFF
                ));
                out.add(cycle(
                    "option.cleartags.show_enchants", "enchantments compact normal",
                    EnchantDisplayMode.values(), () -> cfg.enchantDisplayMode,
                    v -> {
                        cfg.enchantDisplayMode = v;
                        cfg.showEnchants = (v != EnchantDisplayMode.OFF);
                    },
                    m -> tr(m.translationKey()),
                    m -> m != EnchantDisplayMode.OFF
                ));
                out.add(toggle("option.cleartags.show_gamemode", "gamemode gm", () -> cfg.showGameMode, v -> cfg.showGameMode = v));
                out.add(toggle("option.cleartags.show_ping", "ping latency ms", () -> cfg.showPing, v -> cfg.showPing = v));
                out.add(toggle("option.cleartags.show_health", "hp health hearts", () -> cfg.showHealth, v -> cfg.showHealth = v));

                out.add(new SectionRow(tr("section.cleartags.nametags_filters")));
                out.add(toggle("option.cleartags.antibot", "antibot npc filter", () -> cfg.antiBot, v -> cfg.antiBot = v));
                out.add(toggle("option.cleartags.show_self", "show self f5 freecam", () -> cfg.showSelf, v -> cfg.showSelf = v));
                out.add(toggle("option.cleartags.show_invisible", "show invisible invis", () -> cfg.showInvisible, v -> cfg.showInvisible = v));
            }
            case 1 -> {
                // Visuals & ESP
                out.add(new SectionRow(tr("section.cleartags.visuals_player")));
                out.add(cycle(
                    "option.cleartags.player_esp", "player esp skeleton hitbox outline glow",
                    PlayerEspMode.values(), () -> cfg.playerEspMode,
                    v -> {
                        cfg.playerEspMode = v;
                        cfg.showSkeleton = (v == PlayerEspMode.SKELETON);
                    },
                    m -> tr(m.translationKey()),
                    m -> m != PlayerEspMode.OFF
                ));
                out.add(toggle("option.cleartags.show_tracers", "tracers lines player", () -> cfg.showTracers, v -> cfg.showTracers = v));
                out.add(cycle(
                    "option.cleartags.self_shader", "self shader hand held item outline",
                    SelfShaderMode.values(), () -> cfg.selfShaderMode,
                    v -> cfg.selfShaderMode = v,
                    m -> tr(m.translationKey()),
                    m -> m != SelfShaderMode.OFF
                ));
                out.add(slider(
                    () -> tr("option.cleartags.gamma_label"),
                    "gamma fullbright brightness light",
                    () -> (cfg.gammaOverride - ClearTagsConfig.MIN_GAMMA) / (ClearTagsConfig.MAX_GAMMA - ClearTagsConfig.MIN_GAMMA),
                    norm -> cfg.gammaOverride = Math.round((ClearTagsConfig.MIN_GAMMA + (float) norm * (ClearTagsConfig.MAX_GAMMA - ClearTagsConfig.MIN_GAMMA)) * 2.0f) / 2.0f,
                    () -> cfg.gammaOverride <= 0.0f ? tr("option.cleartags.gamma_default_val") : (Math.round(cfg.gammaOverride * 100.0f) + "%"),
                    () -> true
                ));

                out.add(new SectionRow(tr("section.cleartags.visuals_items")));
                out.add(cycle(
                    "option.cleartags.item_esp", "dropped item esp",
                    ItemEspMode.values(), () -> cfg.itemEspMode,
                    v -> cfg.itemEspMode = v,
                    m -> tr(m.translationKey()),
                    m -> m != ItemEspMode.OFF
                ));
                out.add(cycle(
                    "option.cleartags.item_esp_style", "item esp style outline hitbox",
                    ItemEspStyle.values(), () -> cfg.itemEspStyle,
                    v -> cfg.itemEspStyle = v,
                    s -> tr(s.translationKey()),
                    s -> true
                ));
                out.add(toggle("option.cleartags.item_esp_color", "item color tint", () -> cfg.itemEspItemColor, v -> cfg.itemEspItemColor = v));
                out.add(slider(
                    () -> tr("option.cleartags.outline_width_label"),
                    "outline width thickness px",
                    () -> (double) (cfg.itemEspOutlineWidth - ClearTagsConfig.MIN_OUTLINE_WIDTH) / (ClearTagsConfig.MAX_OUTLINE_WIDTH - ClearTagsConfig.MIN_OUTLINE_WIDTH),
                    norm -> cfg.itemEspOutlineWidth = ClearTagsConfig.MIN_OUTLINE_WIDTH + (int) Math.round(norm * (ClearTagsConfig.MAX_OUTLINE_WIDTH - ClearTagsConfig.MIN_OUTLINE_WIDTH)),
                    () -> cfg.itemEspOutlineWidth + "px",
                    () -> true
                ));
                out.add(slider(
                    () -> tr("option.cleartags.item_label_near_scale"),
                    "dropped item label near size scale",
                    () -> (cfg.itemLabelNearScale - ClearTagsConfig.MIN_WORLD_LABEL_SCALE) / (ClearTagsConfig.MAX_WORLD_LABEL_SCALE - ClearTagsConfig.MIN_WORLD_LABEL_SCALE),
                    norm -> cfg.itemLabelNearScale = Math.round((ClearTagsConfig.MIN_WORLD_LABEL_SCALE + (float) norm * (ClearTagsConfig.MAX_WORLD_LABEL_SCALE - ClearTagsConfig.MIN_WORLD_LABEL_SCALE)) * 20.0f) / 20.0f,
                    () -> Math.round(cfg.itemLabelNearScale * 100.0f) + "%",
                    () -> cfg.itemEspMode == ItemEspMode.BOX_AND_NAME
                ));
                out.add(slider(
                    () -> tr("option.cleartags.item_label_far_scale"),
                    "dropped item label far size scale",
                    () -> (cfg.itemLabelFarScale - ClearTagsConfig.MIN_WORLD_LABEL_SCALE) / (ClearTagsConfig.MAX_WORLD_LABEL_SCALE - ClearTagsConfig.MIN_WORLD_LABEL_SCALE),
                    norm -> cfg.itemLabelFarScale = Math.round((ClearTagsConfig.MIN_WORLD_LABEL_SCALE + (float) norm * (ClearTagsConfig.MAX_WORLD_LABEL_SCALE - ClearTagsConfig.MIN_WORLD_LABEL_SCALE)) * 20.0f) / 20.0f,
                    () -> Math.round(cfg.itemLabelFarScale * 100.0f) + "%",
                    () -> cfg.itemEspMode == ItemEspMode.BOX_AND_NAME
                ));

                out.add(new SectionRow(tr("section.cleartags.visuals_break")));
                out.add(cycle(
                    "option.cleartags.break_indicator", "break indicator mining progress",
                    BreakIndicatorMode.values(), () -> cfg.breakIndicatorMode,
                    v -> cfg.breakIndicatorMode = v,
                    m -> tr(m.translationKey()),
                    m -> m != BreakIndicatorMode.OFF
                ));
                out.add(toggle("option.cleartags.break_through_walls", "break esp thru walls xray", () -> cfg.breakIndicatorThroughWalls, v -> cfg.breakIndicatorThroughWalls = v));
            }
            case 2 -> {
                // Search & World
                out.add(new SectionRow(tr("section.cleartags.world_storage")));
                out.add(toggle("option.cleartags.chest_search", "chest container search highlight cache", () -> cfg.chestSearchEnabled, v -> cfg.chestSearchEnabled = v));
                out.add(toggle("option.cleartags.chest_show_ender_chest", "show ender chest ec highlight nearby global", () -> cfg.chestShowEnderChest, v -> cfg.chestShowEnderChest = v));
                out.add(toggle("option.cleartags.chest_anti_fake_containers", "anti plugins fake containers anti xray disguised stone barrel chest", () -> cfg.chestAntiFakeContainers, v -> cfg.chestAntiFakeContainers = v));
                out.add(cycle(
                    "option.cleartags.chest_auto_prune", "vanished chest removal auto prune anti xray insight range",
                    ChestAutoPruneMode.values(), () -> cfg.chestAutoPruneMode,
                    v -> {
                        cfg.chestAutoPruneMode = v;
                        cfg.chestAutoPrune = (v != ChestAutoPruneMode.OFF);
                    },
                    m -> tr(m.translationKey()),
                    m -> m != ChestAutoPruneMode.OFF
                ));
                out.add(slider(
                    () -> tr("option.cleartags.chest_prune_range"),
                    "vanished chest removal range distance sight blocks",
                    () -> {
                        if (cfg.chestAutoPruneMode == ChestAutoPruneMode.IN_SIGHT) {
                            return (double) (cfg.chestAutoPruneSightRange - ClearTagsConfig.MIN_CHEST_SIGHT_RANGE)
                                / (ClearTagsConfig.MAX_CHEST_SIGHT_RANGE - ClearTagsConfig.MIN_CHEST_SIGHT_RANGE);
                        }
                        return (double) (cfg.chestAutoPruneRange - ClearTagsConfig.MIN_CHEST_PRUNE_RANGE)
                            / (ClearTagsConfig.MAX_CHEST_PRUNE_RANGE - ClearTagsConfig.MIN_CHEST_PRUNE_RANGE);
                    },
                    norm -> {
                        if (cfg.chestAutoPruneMode == ChestAutoPruneMode.IN_SIGHT) {
                            int raw = ClearTagsConfig.MIN_CHEST_SIGHT_RANGE
                                + (int) Math.round(norm * (ClearTagsConfig.MAX_CHEST_SIGHT_RANGE - ClearTagsConfig.MIN_CHEST_SIGHT_RANGE));
                            cfg.chestAutoPruneSightRange = Math.max(ClearTagsConfig.MIN_CHEST_SIGHT_RANGE, Math.min(ClearTagsConfig.MAX_CHEST_SIGHT_RANGE, raw));
                        } else {
                            int raw = ClearTagsConfig.MIN_CHEST_PRUNE_RANGE
                                + (int) Math.round(norm * (ClearTagsConfig.MAX_CHEST_PRUNE_RANGE - ClearTagsConfig.MIN_CHEST_PRUNE_RANGE));
                            cfg.chestAutoPruneRange = Math.max(ClearTagsConfig.MIN_CHEST_PRUNE_RANGE, Math.min(ClearTagsConfig.MAX_CHEST_PRUNE_RANGE, Math.round(raw / 4.0f) * 4));
                        }
                    },
                    () -> cfg.chestAutoPruneMode == ChestAutoPruneMode.IN_SIGHT
                        ? (cfg.chestAutoPruneSightRange + "m")
                        : (cfg.chestAutoPruneRange + "m"),
                    () -> cfg.chestAutoPruneMode != ChestAutoPruneMode.OFF
                ));
                out.add(action("button.cleartags.open_chest_search", "search chests warehouse global", () -> tr("button.cleartags.open_with_count", ChestSearchManager.getCachedCount()), () -> openSub(new ChestSearchScreen(this))));
                out.add(slider(
                    () -> tr("option.cleartags.chest_label_near_scale"),
                    "container chest ender ec label near size scale",
                    () -> (cfg.chestLabelNearScale - ClearTagsConfig.MIN_WORLD_LABEL_SCALE) / (ClearTagsConfig.MAX_WORLD_LABEL_SCALE - ClearTagsConfig.MIN_WORLD_LABEL_SCALE),
                    norm -> cfg.chestLabelNearScale = Math.round((ClearTagsConfig.MIN_WORLD_LABEL_SCALE + (float) norm * (ClearTagsConfig.MAX_WORLD_LABEL_SCALE - ClearTagsConfig.MIN_WORLD_LABEL_SCALE)) * 20.0f) / 20.0f,
                    () -> Math.round(cfg.chestLabelNearScale * 100.0f) + "%",
                    () -> cfg.chestSearchEnabled
                ));
                out.add(slider(
                    () -> tr("option.cleartags.chest_label_far_scale"),
                    "container chest ender ec label far size scale",
                    () -> (cfg.chestLabelFarScale - ClearTagsConfig.MIN_WORLD_LABEL_SCALE) / (ClearTagsConfig.MAX_WORLD_LABEL_SCALE - ClearTagsConfig.MIN_WORLD_LABEL_SCALE),
                    norm -> cfg.chestLabelFarScale = Math.round((ClearTagsConfig.MIN_WORLD_LABEL_SCALE + (float) norm * (ClearTagsConfig.MAX_WORLD_LABEL_SCALE - ClearTagsConfig.MIN_WORLD_LABEL_SCALE)) * 20.0f) / 20.0f,
                    () -> Math.round(cfg.chestLabelFarScale * 100.0f) + "%",
                    () -> cfg.chestSearchEnabled
                ));
                out.add(cycle(
                    "option.cleartags.hover_highlight", "hover same item highlight duplicate strict nbt",
                    HoverHighlightMode.values(), () -> cfg.hoverHighlightMode,
                    v -> cfg.hoverHighlightMode = v,
                    m -> tr(m.translationKey()),
                    m -> m != HoverHighlightMode.OFF
                ));
                out.add(toggle("option.cleartags.shulker_viewer", "shulker box viewer tooltip preview", () -> cfg.shulkerViewerEnabled, v -> cfg.shulkerViewerEnabled = v));

                out.add(new SectionRow(tr("section.cleartags.world_searchers")));
                out.add(cycle(
                    "option.cleartags.block_search", "block searcher highlighter xray normal ore",
                    BlockSearchMode.values(), () -> cfg.blockSearchMode,
                    v -> {
                        cfg.blockSearchMode = v;
                        if (v == BlockSearchMode.OFF) BlockSearcherRenderer.clear();
                        else BlockSearcherRenderer.markRulesDirty();
                    },
                    m -> tr(m.translationKey()),
                    m -> m != BlockSearchMode.OFF
                ));
                out.add(action("button.cleartags.block_search_list", "block targets list picker", () -> tr("button.cleartags.edit_with_count", cfg.blockSearchTargets.size()), () -> openSub(new BlockSearcherScreen(this))));
                out.add(cycle(
                    "option.cleartags.particle_block_esp", "particle esp xray normal",
                    ParticleEspMode.values(), () -> cfg.particleEspMode,
                    v -> {
                        cfg.particleEspMode = v;
                        cfg.particleBlockEsp = (v != ParticleEspMode.OFF);
                        if (v == ParticleEspMode.OFF) ParticleBlockEspRenderer.clear();
                    },
                    m -> tr(m.translationKey()),
                    m -> m != ParticleEspMode.OFF
                ));
                out.add(action("button.cleartags.particle_blacklist_label", "particle blacklist filter", () -> tr("button.cleartags.edit_with_count", cfg.particleBlockBlacklist.size()), () -> openSub(new ParticleBlacklistScreen(this))));

                out.add(new SectionRow(tr("section.cleartags.world_waypoints")));
                out.add(toggle("option.cleartags.waypoints", "waypoints markers beacon", () -> cfg.waypointsEnabled, v -> cfg.waypointsEnabled = v));
                out.add(toggle("option.cleartags.waypoint_look_only", "waypoint nametag crosshair look focus", () -> cfg.waypointLabelOnlyOnLook, v -> cfg.waypointLabelOnlyOnLook = v));
                out.add(slider(
                    () -> tr("option.cleartags.waypoint_label_near_scale"),
                    "waypoint label near size scale",
                    () -> (cfg.waypointLabelNearScale - ClearTagsConfig.MIN_WORLD_LABEL_SCALE) / (ClearTagsConfig.MAX_WORLD_LABEL_SCALE - ClearTagsConfig.MIN_WORLD_LABEL_SCALE),
                    norm -> cfg.waypointLabelNearScale = Math.round((ClearTagsConfig.MIN_WORLD_LABEL_SCALE + (float) norm * (ClearTagsConfig.MAX_WORLD_LABEL_SCALE - ClearTagsConfig.MIN_WORLD_LABEL_SCALE)) * 20.0f) / 20.0f,
                    () -> Math.round(cfg.waypointLabelNearScale * 100.0f) + "%",
                    () -> cfg.waypointsEnabled
                ));
                out.add(slider(
                    () -> tr("option.cleartags.waypoint_label_far_scale"),
                    "waypoint label far size scale",
                    () -> (cfg.waypointLabelFarScale - ClearTagsConfig.MIN_WORLD_LABEL_SCALE) / (ClearTagsConfig.MAX_WORLD_LABEL_SCALE - ClearTagsConfig.MIN_WORLD_LABEL_SCALE),
                    norm -> cfg.waypointLabelFarScale = Math.round((ClearTagsConfig.MIN_WORLD_LABEL_SCALE + (float) norm * (ClearTagsConfig.MAX_WORLD_LABEL_SCALE - ClearTagsConfig.MIN_WORLD_LABEL_SCALE)) * 20.0f) / 20.0f,
                    () -> Math.round(cfg.waypointLabelFarScale * 100.0f) + "%",
                    () -> cfg.waypointsEnabled
                ));
                out.add(toggle("option.cleartags.death_marker", "death marker auto point", () -> cfg.deathMarkerEnabled, v -> cfg.deathMarkerEnabled = v));
                out.add(action("button.cleartags.edit_waypoints", "waypoint list manager edit", () -> tr("button.cleartags.edit_with_count", cfg.waypoints.size()), () -> openSub(new WaypointListScreen(this))));
                out.add(action("button.cleartags.copy_my_coords", "copy coordinates xyz", () -> tr("button.cleartags.copy_short"), () -> {
                    if (this.minecraft != null && this.minecraft.player != null) {
                        BlockPos pos = this.minecraft.player.blockPosition();
                        WaypointManager.copyCoordinates(this.minecraft, "", pos.getX(), pos.getY(), pos.getZ());
                    }
                }));
            }
            case 3 -> {
                // Social & Chat
                out.add(new SectionRow(tr("section.cleartags.social_friends")));
                out.add(toggle("option.cleartags.mcf", "middle click friend mcf", () -> cfg.mcfEnabled, v -> cfg.mcfEnabled = v));
                out.add(toggle("option.cleartags.friend_tracers", "friend tracers line", () -> cfg.showFriendTracers, v -> cfg.showFriendTracers = v));
                out.add(toggle("option.cleartags.show_tab_friends", "show friends info tab online offline", () -> cfg.showTabFriends, v -> cfg.showTabFriends = v));
                out.add(action("button.cleartags.edit_friends_label", "friend list", () -> tr("button.cleartags.edit_with_count", cfg.friends.size()), () -> openSub(new FriendListScreen(this))));

                out.add(new SectionRow(tr("section.cleartags.social_chat")));
                out.add(toggle("option.cleartags.chat_reminder", "chat reminder mention whisper ding", () -> cfg.chatReminder, v -> cfg.chatReminder = v));
                out.add(action("button.cleartags.chat_keywords", "chat keyword watchlist alert highlight", () -> tr("button.cleartags.edit_with_count", cfg.chatKeywordRules.size()), () -> openSub(new ChatKeywordsScreen(this))));
                out.add(toggle("option.cleartags.alt_copy_chat", "alt click copy chat", () -> cfg.altClickCopyChat, v -> cfg.altClickCopyChat = v));
                out.add(toggle("option.cleartags.infinite_chat", "infinite chat history", () -> cfg.infiniteChat, v -> cfg.infiniteChat = v));

                out.add(new SectionRow(tr("section.cleartags.social_shortcuts")));
                out.add(action("button.cleartags.open_shortcuts", "command shortcuts wheel grid", () -> tr("button.cleartags.open_short"), () -> openSub(new CommandShortcutScreen(this))));
                out.add(slider(
                    () -> tr("option.cleartags.stop_grace_label"),
                    "stop move buffer ticks",
                    () -> (double) (cfg.stopMoveGraceTicks - ClearTagsConfig.MIN_STOP_GRACE_TICKS) / (ClearTagsConfig.MAX_STOP_GRACE_TICKS - ClearTagsConfig.MIN_STOP_GRACE_TICKS),
                    norm -> cfg.stopMoveGraceTicks = ClearTagsConfig.MIN_STOP_GRACE_TICKS + (int) Math.round(norm * (ClearTagsConfig.MAX_STOP_GRACE_TICKS - ClearTagsConfig.MIN_STOP_GRACE_TICKS)),
                    () -> cfg.stopMoveGraceTicks <= 0 ? "OFF" : (cfg.stopMoveGraceTicks + "t (" + String.format(Locale.ROOT, "%.2fs", cfg.stopMoveGraceTicks * 0.05) + ")"),
                    () -> true
                ));
                out.add(toggle("option.cleartags.auto_copy_screenshot", "f2 auto copy screenshot clipboard", () -> cfg.autoCopyScreenshot, v -> cfg.autoCopyScreenshot = v));
                out.add(action("button.cleartags.discord_rpc", "discord rpc rich presence", () -> tr("button.cleartags.open_short"), () -> openSub(new DiscordRpcConfigScreen(this))));
            }
            case 4 -> {
                // QoL & Protect
                out.add(new SectionRow(tr("section.cleartags.qol_durability")));
                out.add(toggle("option.cleartags.tool_saver", "tool saver durability 1 break protect", () -> cfg.toolSaverEnabled, v -> cfg.toolSaverEnabled = v));
                out.add(toggle("option.cleartags.armor_alert", "armor low durability alert 10%", () -> cfg.armorAlertEnabled, v -> cfg.armorAlertEnabled = v));

                out.add(new SectionRow(tr("section.cleartags.qol_farming")));
                out.add(cycle(
                    "option.cleartags.crop_protect", "crop protection immature",
                    CropProtectMode.values(), () -> cfg.cropProtectMode,
                    v -> cfg.cropProtectMode = v,
                    m -> tr(m.translationKey()),
                    m -> m != CropProtectMode.OFF
                ));
                out.add(toggle("option.cleartags.no_axe_break_stems", "no break stems melon pumpkin", () -> cfg.preventAxeBreakStems, v -> cfg.preventAxeBreakStems = v));
                out.add(toggle("option.cleartags.no_hoe_break_farmland", "no break farmland hoe", () -> cfg.preventHoeBreakFarmland, v -> cfg.preventHoeBreakFarmland = v));
                out.add(toggle("option.cleartags.no_hoe_till", "no hoe till dirt", () -> cfg.preventHoeTill, v -> cfg.preventHoeTill = v));

                out.add(new SectionRow(tr("section.cleartags.qol_blocks")));
                out.add(toggle("option.cleartags.no_shovel_path", "no shovel path", () -> cfg.preventShovelPath, v -> cfg.preventShovelPath = v));
                out.add(toggle("option.cleartags.no_axe_strip", "no axe strip log", () -> cfg.preventAxeStrip, v -> cfg.preventAxeStrip = v));
                out.add(toggle("option.cleartags.no_axe_scrape_copper", "no scrape copper wax", () -> cfg.preventAxeScrapeCopper, v -> cfg.preventAxeScrapeCopper = v));
                out.add(cycle(
                    "option.cleartags.amethyst_protect", "amethyst budding cluster protection",
                    AmethystProtectMode.values(), () -> cfg.amethystProtectMode,
                    v -> cfg.amethystProtectMode = v,
                    m -> tr(m.translationKey()),
                    m -> m != AmethystProtectMode.OFF
                ));

                out.add(new SectionRow(tr("section.cleartags.qol_utilities")));
                out.add(cycle(
                    "option.cleartags.fish_reminder", "fish fishing bite reminder",
                    FishReminderMode.values(), () -> cfg.fishReminderMode,
                    v -> cfg.fishReminderMode = v,
                    m -> tr(m.translationKey()),
                    m -> m != FishReminderMode.OFF
                ));
                out.add(toggle("option.cleartags.auto_sprint", "auto sprint toggle", () -> cfg.autoSprint, v -> cfg.autoSprint = v));
            }
            default -> {
                // HUD & Profiles
                out.add(new SectionRow(tr("section.cleartags.hud_section")));
                out.add(toggle("option.cleartags.mini_hud", "mini hud armor potion coords fps tps ping server lag", () -> cfg.miniHudEnabled, v -> cfg.miniHudEnabled = v));
                out.add(action("button.cleartags.hud_editor", "hud layout editor drag widgets", () -> tr("button.cleartags.open_short"), () -> openSub(new HudEditorScreen(this))));
                out.add(cycle(
                    "option.cleartags.hud_border", "hud border bar full off outline",
                    HudBorderStyle.values(), () -> cfg.hudBorderStyle,
                    v -> cfg.hudBorderStyle = v,
                    s -> tr(s.translationKey()),
                    s -> s != HudBorderStyle.OFF
                ));
                out.add(cycle(
                    "option.cleartags.hud_armor_style", "armor hud horizontal hotbar vertical durability",
                    ArmorHudStyle.values(), () -> cfg.hudArmorStyle,
                    v -> cfg.hudArmorStyle = v,
                    s -> tr(s.translationKey()),
                    s -> true
                ));

                out.add(new SectionRow(tr("section.cleartags.hud_widgets")));
                out.add(toggle("hud.cleartags.coords", "coords xyz facing biome widget", () -> cfg.hudCoords.enabled, v -> cfg.hudCoords.enabled = v));
                out.add(toggle("hud.cleartags.perf", "fps tps ping performance widget", () -> cfg.hudPerf.enabled, v -> cfg.hudPerf.enabled = v));
                out.add(toggle("hud.cleartags.armor", "armor durability widget", () -> cfg.hudArmor.enabled, v -> cfg.hudArmor.enabled = v));
                out.add(toggle("hud.cleartags.potions", "potions effects timer widget", () -> cfg.hudPotions.enabled, v -> cfg.hudPotions.enabled = v));
                out.add(toggle("option.cleartags.hud_server_lag", "server not responding lag freeze timer", () -> cfg.hudServerLag.enabled, v -> cfg.hudServerLag.enabled = v));

                out.add(new SectionRow(tr("section.cleartags.profiles_section")));
                String activeProf = cfg.activeProfileName != null && !cfg.activeProfileName.isBlank()
                    ? cfg.activeProfileName : tr("label.cleartags.profile_default");
                out.add(action("button.cleartags.config_profiles", "config loader profiles preset save load", () -> activeProf + " >", () -> openSub(new ConfigProfilesScreen(this))));
            }
        }
    }

    private void openSub(Screen screen) {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(screen);
        }
    }

    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    private void playClick() {
        if (this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f));
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= contentX && mouseX <= contentX + contentW + 10
            && mouseY >= contentY && mouseY <= contentY + contentH) {
            this.scrollOffset = Math.max(0.0, Math.min(maxScroll, this.scrollOffset - scrollY * 22.0));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        if (super.mouseClicked(event, isDoubleClick)) {
            return true;
        }
        // Unfocus header search box when clicking anywhere else so Up/Down arrow scrolling works immediately
        if (this.searchBox != null && this.searchBox.isFocused()) {
            this.searchBox.setFocused(false);
            this.setFocused(null);
        }
        double mx = event.x();
        double my = event.y();

        // Top-right Close [X] button
        int closeX = cardX + cardW - 22;
        int closeY = cardY + 6;
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT
            && mx >= closeX && mx <= closeX + 16 && my >= closeY && my <= closeY + 18) {
            playClick();
            onClose();
            return true;
        }

        // Left Category Sidebar click
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT
            && mx >= cardX + 4 && mx <= cardX + SIDEBAR_W - 4
            && my >= cardY + HEADER_H + 6 && my <= cardY + cardH - FOOTER_H) {
            int relY = (int) (my - (cardY + HEADER_H + 8));
            int catStep = 28;
            int idx = relY / catStep;
            if (idx >= 0 && idx < CATEGORY_KEYS.length && (relY % catStep) < 24) {
                playClick();
                this.activeCategory = idx;
                if (this.searchBox != null && !this.searchQuery.isEmpty()) {
                    this.searchQuery = "";
                    this.searchBox.setValue("");
                }
                this.scrollOffset = 0.0;
                rebuildRows();
                return true;
            }
        }

        // Scrollbar click & drag (track or thumb)
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && maxScroll > 0) {
            int trackX = getScrollbarTrackX();
            if (mx >= trackX - 3 && mx <= trackX + 9 && my >= contentY && my <= contentY + contentH) {
                int thumbH = getScrollbarThumbHeight();
                int thumbY = getScrollbarThumbY(thumbH);
                this.draggingScrollbar = true;
                if (my >= thumbY && my <= thumbY + thumbH) {
                    this.scrollbarGrabOffsetY = my - thumbY;
                } else {
                    // Clicked track above/below thumb: jump thumb center to click & keep dragging
                    this.scrollbarGrabOffsetY = thumbH * 0.5;
                    updateScrollFromThumbMouseY(my);
                }
                return true;
            }
        }

        // Scrollable Right Content rows
        if (mx >= contentX && mx <= contentX + contentW && my >= contentY && my <= contentY + contentH) {
            int rowY = contentY - (int) Math.round(scrollOffset);
            for (SettingRow row : visibleRows) {
                int rh = row.height();
                if (my >= rowY && my < rowY + rh) {
                    if (row instanceof SliderRow sr) {
                        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && sr.active.getAsBoolean()) {
                            int sliderW = 126;
                            int sliderX = contentX + contentW - sliderW - 6;
                            if (mx >= sliderX - 4 && mx <= sliderX + sliderW + 4) {
                                this.draggingSlider = sr;
                                this.draggingSliderLeft = sliderX;
                                this.draggingSliderWidth = sliderW;
                                sr.updateFromMouse(mx, sliderX, sliderW);
                                ClearTagsConfig.save();
                                return true;
                            }
                        }
                    } else if (row.onClick(event.button())) {
                        playClick();
                        ClearTagsConfig.save();
                        return true;
                    }
                }
                rowY += rh + ROW_GAP;
            }
        }

        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (draggingScrollbar && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            updateScrollFromThumbMouseY(event.y());
            return true;
        }
        if (draggingSlider != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            draggingSlider.updateFromMouse(event.x(), draggingSliderLeft, draggingSliderWidth);
            ClearTagsConfig.save();
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingScrollbar) {
            draggingScrollbar = false;
            return true;
        }
        if (draggingSlider != null) {
            draggingSlider = null;
            ClearTagsConfig.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (maxScroll > 0 && (searchBox == null || !searchBox.isFocused())) {
            int key = event.key();
            if (key == InputConstants.KEY_DOWN) {
                this.scrollOffset = Math.min(maxScroll, this.scrollOffset + 28.0);
                return true;
            } else if (key == InputConstants.KEY_UP) {
                this.scrollOffset = Math.max(0.0, this.scrollOffset - 28.0);
                return true;
            } else if (key == InputConstants.KEY_PAGEDOWN) {
                this.scrollOffset = Math.min(maxScroll, this.scrollOffset + contentH * 0.75);
                return true;
            } else if (key == InputConstants.KEY_PAGEUP) {
                this.scrollOffset = Math.max(0.0, this.scrollOffset - contentH * 0.75);
                return true;
            }
        }
        return super.keyPressed(event);
    }

    private int getScrollbarTrackX() {
        return contentX + contentW + 4;
    }

    private int getScrollbarThumbHeight() {
        return Math.max(22, (int) (contentH * (contentH / (double) (contentH + maxScroll))));
    }

    private int getScrollbarThumbY(int thumbH) {
        if (maxScroll <= 0) return contentY;
        return contentY + (int) Math.round((contentH - thumbH) * (scrollOffset / maxScroll));
    }

    private void updateScrollFromThumbMouseY(double mouseY) {
        if (maxScroll <= 0) return;
        int thumbH = getScrollbarThumbHeight();
        int travel = Math.max(1, contentH - thumbH);
        double desiredThumbTop = mouseY - scrollbarGrabOffsetY - contentY;
        double ratio = Math.max(0.0, Math.min(1.0, desiredThumbTop / travel));
        this.scrollOffset = ratio * maxScroll;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // 1. Main frosted dark-glass card
        graphics.fill(cardX, cardY, cardX + cardW, cardY + cardH, 0xDF080C13);
        graphics.outline(cardX, cardY, cardW, cardH, 0xBB334459);

        // 2. Top header bar
        graphics.fill(cardX + 1, cardY + 1, cardX + cardW - 1, cardY + HEADER_H, 0xEE0D131E);
        graphics.fill(cardX + 1, cardY + HEADER_H, cardX + cardW - 1, cardY + HEADER_H + 1, 0x993B4E66);

        // Live animated Chroma "ClearTags" brand + version pill
        drawChromaBrand(graphics, cardX + 10, cardY + 11);
        int verX = cardX + 10 + this.font.width("ClearTags") + 6;
        int verW = this.font.width(VERSION_LABEL) + 8;
        graphics.fill(verX, cardY + 8, verX + verW, cardY + 21, 0xCC162B3A);
        graphics.outline(verX, cardY + 8, verW, 13, 0xAA44C8E8);
        graphics.text(this.font, VERSION_LABEL, verX + 4, cardY + 11, 0xFF55FFFF, false);

        // Close [X] button
        int closeX = cardX + cardW - 22;
        int closeY = cardY + 6;
        boolean closeHover = mouseX >= closeX && mouseX <= closeX + 16 && mouseY >= closeY && mouseY <= closeY + 18;
        graphics.fill(closeX, closeY, closeX + 16, closeY + 18, closeHover ? 0xCC992233 : 0x88161E2B);
        graphics.outline(closeX, closeY, 16, 18, closeHover ? 0xFFFF6677 : 0x66405064);
        graphics.centeredText(this.font, "x", closeX + 8, closeY + 5, closeHover ? 0xFFFFFFFF : 0xFFAABBCC);

        // 3. Left Category Sidebar
        graphics.fill(cardX + 1, cardY + HEADER_H + 1, cardX + SIDEBAR_W, cardY + cardH - FOOTER_H, 0xCC0A0F17);
        graphics.fill(cardX + SIDEBAR_W, cardY + HEADER_H + 1, cardX + SIDEBAR_W + 1, cardY + cardH - FOOTER_H, 0x88334459);

        boolean searching = searchQuery != null && !searchQuery.isBlank();
        int catY = cardY + HEADER_H + 8;
        for (int i = 0; i < CATEGORY_KEYS.length; i++) {
            boolean active = !searching && (i == activeCategory);
            boolean hovered = !active
                && mouseX >= cardX + 4 && mouseX <= cardX + SIDEBAR_W - 4
                && mouseY >= catY && mouseY < catY + 24;

            if (active) {
                graphics.fill(cardX + 4, catY, cardX + SIDEBAR_W - 4, catY + 24, 0xDD15293B);
                graphics.fill(cardX + 4, catY, cardX + 7, catY + 24, CATEGORY_ACCENTS[i]);
                graphics.outline(cardX + 4, catY, SIDEBAR_W - 8, 24, 0x8844AACC);
            } else if (hovered) {
                graphics.fill(cardX + 4, catY, cardX + SIDEBAR_W - 4, catY + 24, 0x88192434);
            }

            int txtCol = active ? 0xFFFFFFFF : (hovered ? 0xFFDCEEFF : 0xFF8EA0B5);
            String label = this.font.plainSubstrByWidth(tr(CATEGORY_KEYS[i]), SIDEBAR_W - 18);
            graphics.text(this.font, label, cardX + 12, catY + 8, txtCol, active);
            catY += 28;
        }

        // 4. Scrollable Right Content Panel with native Scissor clipping
        graphics.enableScissor(contentX - 2, contentY, contentX + contentW + 10, contentY + contentH);
        int rowY = contentY - (int) Math.round(scrollOffset);
        for (SettingRow row : visibleRows) {
            int rh = row.height();
            if (rowY + rh >= contentY && rowY <= contentY + contentH) {
                boolean hovered = mouseX >= contentX && mouseX <= contentX + contentW
                    && mouseY >= Math.max(contentY, rowY) && mouseY < Math.min(contentY + contentH, rowY + rh);
                row.render(graphics, this.font, contentX, rowY, contentW, rh, hovered);
            }
            rowY += rh + ROW_GAP;
        }
        if (visibleRows.isEmpty()) {
            graphics.centeredText(
                this.font,
                Component.translatable("hint.cleartags.search_no_results"),
                contentX + contentW / 2,
                contentY + 50,
                0xFF8EA0B5
            );
        }
        graphics.disableScissor();

        // Draggable scrollbar track & thumb
        if (maxScroll > 0) {
            int trackX = getScrollbarTrackX();
            int trackW = 6;
            int thumbH = getScrollbarThumbHeight();
            int thumbY = getScrollbarThumbY(thumbH);
            boolean trackHover = mouseX >= trackX - 3 && mouseX <= trackX + trackW + 3
                && mouseY >= contentY && mouseY <= contentY + contentH;
            boolean thumbHover = trackHover && mouseY >= thumbY && mouseY <= thumbY + thumbH;

            graphics.fill(trackX, contentY, trackX + trackW, contentY + contentH, trackHover ? 0x66273545 : 0x44222E3C);
            graphics.outline(trackX, contentY, trackW, contentH, 0x553B4E63);

            int thumbCol = draggingScrollbar ? 0xFF88FFFF : (thumbHover ? 0xEE66FFFF : 0xCC44DCEB);
            graphics.fill(trackX + 1, thumbY, trackX + trackW - 1, thumbY + thumbH, thumbCol);
        }

        // 5. Footer status bar
        int footY = cardY + cardH - FOOTER_H;
        graphics.fill(cardX + 1, footY, cardX + cardW - 1, cardY + cardH - 1, 0xDD0B1019);
        graphics.fill(cardX + 1, footY, cardX + cardW - 1, footY + 1, 0x88334459);

        String hintKey = switch (activeCategory) {
            case 3 -> "hint.cleartags.shortcuts_key";
            case 4 -> "hint.cleartags.crop_protect";
            default -> "hint.cleartags.dashboard_footer";
        };
        graphics.centeredText(this.font, Component.translatable(hintKey), cardX + cardW / 2, footY + 7, 0xFF8EA0B5);

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    private void drawChromaBrand(GuiGraphicsExtractor graphics, int x, int y) {
        String brand = "ClearTags";
        long now = System.currentTimeMillis();
        int cx = x;
        for (int i = 0; i < brand.length(); i++) {
            String ch = String.valueOf(brand.charAt(i));
            int rgb = TabFriendsHelper.computeChromaColor(i, now).getValue();
            graphics.text(this.font, ch, cx, y, 0xFF000000 | rgb, true);
            cx += this.font.width(ch);
        }
    }

    @Override
    public void removed() {
        this.draggingSlider = null;
        this.draggingScrollbar = false;
        ClearTagsConfig.save();
        super.removed();
    }

    @Override
    public void onClose() {
        ClearTagsConfig.save();
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }

    // ---- Row Builders ----

    private ToggleRow toggle(String labelKey, String keywords, BooleanSupplier getter, Consumer<Boolean> setter) {
        return new ToggleRow(tr(labelKey), keywords, getter, setter);
    }

    private <E extends Enum<E>> CycleRow<E> cycle(
        String labelKey, String keywords, E[] values, Supplier<E> getter, Consumer<E> setter,
        Function<E, String> labelFn, Function<E, Boolean> activeHighlightFn
    ) {
        return new CycleRow<>(tr(labelKey), keywords, values, getter, setter, labelFn, activeHighlightFn);
    }

    private SliderRow slider(
        Supplier<String> labelFn, String keywords, DoubleSupplier normGetter, DoubleConsumer normSetter,
        Supplier<String> valueTextFn, BooleanSupplier active
    ) {
        return new SliderRow(labelFn, keywords, normGetter, normSetter, valueTextFn, active);
    }

    private ActionRow action(String labelKey, String keywords, Supplier<String> btnTextFn, Runnable action) {
        return new ActionRow(tr(labelKey), keywords, btnTextFn, action);
    }

    // ---- Setting Row Types ----

    private interface SettingRow {
        int height();
        boolean matchesSearch(String queryLower);
        void render(GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, int x, int y, int w, int h, boolean hovered);
        default boolean onClick(int button) { return false; }
    }

    private static final class SectionRow implements SettingRow {
        private final String title;

        SectionRow(String title) {
            this.title = title;
        }

        @Override
        public int height() { return SECTION_H; }

        @Override
        public boolean matchesSearch(String queryLower) { return false; }

        @Override
        public void render(GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, int x, int y, int w, int h, boolean hovered) {
            int ty = y + 7;
            g.text(font, title, x + 2, ty, 0xFF66D8F8, true);
            int lineX = x + font.width(title) + 8;
            if (lineX < x + w - 4) {
                g.fill(lineX, ty + 4, x + w - 2, ty + 5, 0x553B526B);
            }
        }
    }

    private static final class ToggleRow implements SettingRow {
        private final String label;
        private final String searchKeywords;
        private final BooleanSupplier getter;
        private final Consumer<Boolean> setter;

        ToggleRow(String label, String searchKeywords, BooleanSupplier getter, Consumer<Boolean> setter) {
            this.label = label;
            this.searchKeywords = (label + " " + searchKeywords).toLowerCase(Locale.ROOT);
            this.getter = getter;
            this.setter = setter;
        }

        @Override
        public int height() { return ROW_H; }

        @Override
        public boolean matchesSearch(String queryLower) { return searchKeywords.contains(queryLower); }

        @Override
        public boolean onClick(int button) {
            if (button == InputConstants.MOUSE_BUTTON_LEFT || button == InputConstants.MOUSE_BUTTON_RIGHT) {
                setter.accept(!getter.getAsBoolean());
                return true;
            }
            return false;
        }

        @Override
        public void render(GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, int x, int y, int w, int h, boolean hovered) {
            boolean on = getter.getAsBoolean();
            g.fill(x, y, x + w, y + h, hovered ? 0xAA162130 : 0x77101722);
            g.outline(x, y, w, h, hovered ? 0x99496B8A : 0x552E3C4E);
            g.text(font, font.plainSubstrByWidth(label, w - 62), x + 8, y + (h - font.lineHeight) / 2 + 1, on ? 0xFFF0F8FF : 0xFFB0C0D0, true);

            // Modern sliding pill switch
            int sw = 36;
            int sh = 14;
            int sx = x + w - sw - 8;
            int sy = y + (h - sh) / 2;
            g.fill(sx, sy, sx + sw, sy + sh, on ? 0xDD145C73 : 0xAA1A212C);
            g.outline(sx, sy, sw, sh, on ? 0xFF55FFFF : 0x884A586B);
            int knobX = on ? (sx + sw - 12) : (sx + 2);
            g.fill(knobX, sy + 2, knobX + 10, sy + sh - 2, on ? 0xFF55FFFF : 0xFF7B8A9C);
        }
    }

    private static final class CycleRow<E extends Enum<E>> implements SettingRow {
        private final String label;
        private final String searchKeywords;
        private final E[] values;
        private final Supplier<E> getter;
        private final Consumer<E> setter;
        private final Function<E, String> valueLabel;
        private final Function<E, Boolean> activeHighlight;

        CycleRow(String label, String searchKeywords, E[] values, Supplier<E> getter, Consumer<E> setter,
                 Function<E, String> valueLabel, Function<E, Boolean> activeHighlight) {
            this.label = label;
            this.searchKeywords = (label + " " + searchKeywords).toLowerCase(Locale.ROOT);
            this.values = values;
            this.getter = getter;
            this.setter = setter;
            this.valueLabel = valueLabel;
            this.activeHighlight = activeHighlight;
        }

        @Override
        public int height() { return ROW_H; }

        @Override
        public boolean matchesSearch(String queryLower) { return searchKeywords.contains(queryLower); }

        @Override
        public boolean onClick(int button) {
            if (button != InputConstants.MOUSE_BUTTON_LEFT && button != InputConstants.MOUSE_BUTTON_RIGHT) return false;
            E cur = getter.get();
            int idx = 0;
            for (int i = 0; i < values.length; i++) {
                if (values[i] == cur) {
                    idx = i;
                    break;
                }
            }
            int dir = (button == InputConstants.MOUSE_BUTTON_RIGHT) ? -1 : 1;
            int next = (idx + dir + values.length) % values.length;
            setter.accept(values[next]);
            return true;
        }

        @Override
        public void render(GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, int x, int y, int w, int h, boolean hovered) {
            E cur = getter.get();
            String val = valueLabel.apply(cur);
            boolean active = activeHighlight.apply(cur);

            g.fill(x, y, x + w, y + h, hovered ? 0xAA162130 : 0x77101722);
            g.outline(x, y, w, h, hovered ? 0x99496B8A : 0x552E3C4E);

            int pillW = Math.max(66, Math.min(138, font.width(val) + 16));
            int pillH = 16;
            int px = x + w - pillW - 6;
            int py = y + (h - pillH) / 2;

            g.text(font, font.plainSubstrByWidth(label, w - pillW - 18), x + 8, y + (h - font.lineHeight) / 2 + 1, 0xFFEAF4FF, true);

            g.fill(px, py, px + pillW, py + pillH, active ? 0xCC143C4F : 0xAA19202B);
            g.outline(px, py, pillW, pillH, active ? 0xEE55FFFF : 0x884A586B);
            g.centeredText(font, font.plainSubstrByWidth(val, pillW - 8), px + pillW / 2, py + 4, active ? 0xFF55FFFF : 0xFF9AA8B8);
        }
    }

    private static final class SliderRow implements SettingRow {
        private final Supplier<String> labelFn;
        private final String searchKeywords;
        private final DoubleSupplier normGetter;
        private final DoubleConsumer normSetter;
        private final Supplier<String> valueTextFn;
        final BooleanSupplier active;

        SliderRow(Supplier<String> labelFn, String searchKeywords, DoubleSupplier normGetter, DoubleConsumer normSetter,
                  Supplier<String> valueTextFn, BooleanSupplier active) {
            this.labelFn = labelFn;
            this.searchKeywords = searchKeywords.toLowerCase(Locale.ROOT);
            this.normGetter = normGetter;
            this.normSetter = normSetter;
            this.valueTextFn = valueTextFn;
            this.active = active;
        }

        void updateFromMouse(double mx, int sliderX, int sliderW) {
            double norm = Math.max(0.0, Math.min(1.0, (mx - sliderX) / (double) Math.max(1, sliderW)));
            normSetter.accept(norm);
        }

        @Override
        public int height() { return ROW_H; }

        @Override
        public boolean matchesSearch(String queryLower) {
            return labelFn.get().toLowerCase(Locale.ROOT).contains(queryLower) || searchKeywords.contains(queryLower);
        }

        @Override
        public void render(GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, int x, int y, int w, int h, boolean hovered) {
            boolean enabled = active.getAsBoolean();
            g.fill(x, y, x + w, y + h, (hovered && enabled) ? 0xAA162130 : 0x77101722);
            g.outline(x, y, w, h, (hovered && enabled) ? 0x99496B8A : 0x552E3C4E);

            int sliderW = 126;
            int sliderX = x + w - sliderW - 6;
            int trackY = y + h / 2 - 2;
            double norm = Math.max(0.0, Math.min(1.0, normGetter.getAsDouble()));

            String label = labelFn.get();
            String val = valueTextFn.get();
            g.text(font, font.plainSubstrByWidth(label, w - sliderW - 70), x + 8, y + (h - font.lineHeight) / 2 + 1, enabled ? 0xFFEAF4FF : 0xFF6B7785, true);

            int valW = font.width(val);
            g.text(font, val, sliderX - valW - 8, y + (h - font.lineHeight) / 2 + 1, enabled ? 0xFF55FFFF : 0xFF6B7785, true);

            // Track
            g.fill(sliderX, trackY, sliderX + sliderW, trackY + 4, 0xCC1B2430);
            int fillW = (int) Math.round(sliderW * norm);
            g.fill(sliderX, trackY, sliderX + fillW, trackY + 4, enabled ? 0xEE44D6F5 : 0x88445566);

            // Handle
            int hx = sliderX + Math.max(0, Math.min(sliderW - 6, fillW - 3));
            g.fill(hx, trackY - 3, hx + 6, trackY + 7, enabled ? 0xFFFFFFFF : 0xFF778899);
        }
    }

    private static final class ActionRow implements SettingRow {
        private final String label;
        private final String searchKeywords;
        private final Supplier<String> btnTextFn;
        private final Runnable action;

        ActionRow(String label, String searchKeywords, Supplier<String> btnTextFn, Runnable action) {
            this.label = label;
            this.searchKeywords = (label + " " + searchKeywords).toLowerCase(Locale.ROOT);
            this.btnTextFn = btnTextFn;
            this.action = action;
        }

        @Override
        public int height() { return ROW_H; }

        @Override
        public boolean matchesSearch(String queryLower) { return searchKeywords.contains(queryLower); }

        @Override
        public boolean onClick(int button) {
            if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                action.run();
                return true;
            }
            return false;
        }

        @Override
        public void render(GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, int x, int y, int w, int h, boolean hovered) {
            g.fill(x, y, x + w, y + h, hovered ? 0xAA172638 : 0x77101722);
            g.outline(x, y, w, h, hovered ? 0xCC55FFFF : 0x552E3C4E);

            String btnTxt = btnTextFn.get();
            int bw = Math.max(66, Math.min(138, font.width(btnTxt) + 16));
            int bh = 16;
            int bx = x + w - bw - 6;
            int by = y + (h - bh) / 2;

            g.text(font, font.plainSubstrByWidth(label, w - bw - 18), x + 8, y + (h - font.lineHeight) / 2 + 1, 0xFFEAF4FF, true);

            g.fill(bx, by, bx + bw, by + bh, hovered ? 0xDD1A4861 : 0xBB142838);
            g.outline(bx, by, bw, bh, hovered ? 0xFF55FFFF : 0x99457A99);
            g.centeredText(font, font.plainSubstrByWidth(btnTxt, bw - 8), bx + bw / 2, by + 4, 0xFFE6F7FF);
        }
    }
}
