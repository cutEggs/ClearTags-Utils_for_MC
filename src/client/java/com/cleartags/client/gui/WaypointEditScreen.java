package com.cleartags.client.gui;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.Waypoint;
import com.cleartags.client.util.TpsTracker;
import com.cleartags.client.util.WaypointManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public class WaypointEditScreen extends Screen {
    @Nullable
    private final Screen parent;
    @Nullable
    private final Waypoint editing;

    private EditBox nameBox;
    private EditBox xBox;
    private EditBox yBox;
    private EditBox zBox;

    private String draftName = null;
    private String draftX = null;
    private String draftY = null;
    private String draftZ = null;
    private boolean initializedDefaults = false;

    private String dimension = "minecraft:overworld";
    private String worldKey = "*";
    private int colorRgb = 0x55FFFF;
    private boolean visible = true;
    private boolean globalScope = false;

    private int panelLeft;
    private int panelWidth;
    private int panelTop;

    public WaypointEditScreen(@Nullable Screen parent, @Nullable Waypoint editing) {
        super(Component.translatable(editing == null ? "screen.cleartags.waypoint_add" : "screen.cleartags.waypoint_edit"));
        this.parent = parent;
        this.editing = editing;
        if (editing != null) {
            this.dimension = editing.dimension;
            this.worldKey = editing.worldKey;
            this.colorRgb = editing.colorRgb & 0xFFFFFF;
            this.visible = editing.visible;
            this.globalScope = "*".equals(editing.worldKey);
        }
    }

    @Override
    protected void init() {
        this.panelWidth = Math.min(320, this.width - 28);
        this.panelLeft = (this.width - panelWidth) / 2;
        this.panelTop = Math.max(32, (this.height - 200) / 2);

        if (!initializedDefaults) {
            initializedDefaults = true;
            if (editing == null && this.minecraft != null && this.minecraft.level != null) {
                this.dimension = this.minecraft.level.dimension().identifier().toString();
                this.worldKey = TpsTracker.getWorldSessionKey(this.minecraft);
            }
            BlockPos defaultPos = editing != null
                ? new BlockPos(editing.x, editing.y, editing.z)
                : WaypointManager.getSuggestedPosition(this.minecraft);
            this.draftName = editing != null ? editing.name : "Base";
            this.draftX = String.valueOf(defaultPos.getX());
            this.draftY = String.valueOf(defaultPos.getY());
            this.draftZ = String.valueOf(defaultPos.getZ());
        }

        int y = panelTop + 8;

        this.nameBox = this.addRenderableWidget(new EditBox(
            this.font, panelLeft, y, panelWidth, 20, Component.translatable("field.cleartags.waypoint_name")
        ));
        this.nameBox.setMaxLength(32);
        this.nameBox.setHint(Component.translatable("field.cleartags.waypoint_name"));
        this.nameBox.setValue(draftName != null ? draftName : "Base");
        this.nameBox.setResponder(v -> this.draftName = v);
        this.setInitialFocus(this.nameBox);
        y += 28;

        int coordGap = 6;
        int coordW = (panelWidth - coordGap * 2) / 3;
        this.xBox = this.addRenderableWidget(new EditBox(this.font, panelLeft, y, coordW, 20, Component.literal("X")));
        this.yBox = this.addRenderableWidget(new EditBox(this.font, panelLeft + coordW + coordGap, y, coordW, 20, Component.literal("Y")));
        this.zBox = this.addRenderableWidget(new EditBox(this.font, panelLeft + (coordW + coordGap) * 2, y, panelWidth - (coordW + coordGap) * 2, 20, Component.literal("Z")));
        this.xBox.setValue(draftX != null ? draftX : "0");
        this.yBox.setValue(draftY != null ? draftY : "64");
        this.zBox.setValue(draftZ != null ? draftZ : "0");
        this.xBox.setResponder(v -> this.draftX = v);
        this.yBox.setResponder(v -> this.draftY = v);
        this.zBox.setResponder(v -> this.draftZ = v);
        y += 26;

        // Quick position fill buttons
        int halfW = (panelWidth - 6) / 2;
        this.addRenderableWidget(Button.builder(Component.translatable("button.cleartags.use_my_pos"), btn -> {
            if (this.minecraft != null && this.minecraft.player != null) {
                BlockPos pos = this.minecraft.player.blockPosition();
                xBox.setValue(String.valueOf(pos.getX()));
                yBox.setValue(String.valueOf(pos.getY()));
                zBox.setValue(String.valueOf(pos.getZ()));
                if (this.minecraft.level != null) {
                    this.dimension = this.minecraft.level.dimension().identifier().toString();
                }
            }
        }).bounds(panelLeft, y, halfW, 20).build());

        this.addRenderableWidget(Button.builder(Component.translatable("button.cleartags.use_crosshair"), btn -> {
            BlockPos pos = WaypointManager.getSuggestedPosition(this.minecraft);
            xBox.setValue(String.valueOf(pos.getX()));
            yBox.setValue(String.valueOf(pos.getY()));
            zBox.setValue(String.valueOf(pos.getZ()));
        }).bounds(panelLeft + halfW + 6, y, panelWidth - halfW - 6, 20).build());
        y += 26;

        // Color & Scope & Visibility
        int thirdW = (panelWidth - 12) / 3;
        this.addRenderableWidget(Button.builder(
            Component.literal("\u25a0 ").withStyle(s -> s.withColor(colorRgb & 0xFFFFFF))
                .append(Component.translatable("button.cleartags.color_cycle")),
            btn -> {
                if (this.minecraft != null) {
                    this.minecraft.gui.setScreen(new RgbColorPickerScreen(this, this.colorRgb, picked -> this.colorRgb = picked));
                }
            }
        ).bounds(panelLeft, y, thirdW, 20).build());

        this.addRenderableWidget(Button.builder(
            Component.translatable(globalScope ? "button.cleartags.scope_all" : "button.cleartags.scope_world"),
            btn -> {
                this.globalScope = !this.globalScope;
                rebuildWidgets();
            }
        ).bounds(panelLeft + thirdW + 6, y, thirdW, 20).build());

        this.addRenderableWidget(Button.builder(
            Component.translatable(visible ? "button.cleartags.visible_on" : "button.cleartags.visible_off"),
            btn -> {
                this.visible = !this.visible;
                rebuildWidgets();
            }
        ).bounds(panelLeft + (thirdW + 6) * 2, y, panelWidth - (thirdW + 6) * 2, 20).build());
        y += 30;

        // Save / Cancel
        this.addRenderableWidget(Button.builder(Component.translatable("button.cleartags.save"), btn -> saveAndClose())
            .bounds(panelLeft, y, halfW, 20)
            .build());
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, btn -> onClose())
            .bounds(panelLeft + halfW + 6, y, panelWidth - halfW - 6, 20)
            .build());
    }

    private void saveAndClose() {
        String name = nameBox.getValue().trim();
        if (name.isEmpty()) name = "Waypoint";
        int x = parseIntSafe(xBox.getValue(), 0);
        int y = parseIntSafe(yBox.getValue(), 64);
        int z = parseIntSafe(zBox.getValue(), 0);
        String effectiveWorld;
        if (globalScope) {
            effectiveWorld = "*";
        } else if (editing != null && this.worldKey != null && !this.worldKey.isBlank() && !"*".equals(this.worldKey)) {
            // Preserve the waypoint's original world when editing it from "All Worlds" view
            effectiveWorld = this.worldKey;
        } else {
            effectiveWorld = this.minecraft != null ? TpsTracker.getWorldSessionKey(this.minecraft) : worldKey;
        }

        if (editing != null) {
            editing.name = name;
            editing.x = x;
            editing.y = y;
            editing.z = z;
            editing.dimension = dimension;
            editing.worldKey = effectiveWorld;
            editing.colorRgb = colorRgb & 0xFFFFFF;
            editing.visible = visible;
            editing.deathPoint = false;
        } else {
            Waypoint created = new Waypoint(
                UUID.randomUUID().toString(),
                name, x, y, z, dimension, effectiveWorld, colorRgb, visible, false
            );
            ClearTagsConfig.get().waypoints.add(created);
        }
        ClearTagsConfig.save();
        onClose();
    }

    private static int parseIntSafe(String raw, int fallback) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int cardPad = 10;
        int cardTop = panelTop - 4;
        int cardBottom = panelTop + 150;
        graphics.fill(panelLeft - cardPad, cardTop, panelLeft + panelWidth + cardPad, cardBottom, 0xAA090D14);
        graphics.outline(panelLeft - cardPad, cardTop, panelWidth + cardPad * 2, cardBottom - cardTop, 0xCC000000 | (colorRgb & 0xFFFFFF));

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(this.font, this.title, this.width / 2, Math.max(8, cardTop - 14), 0xFFFFFFFF);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }
}
