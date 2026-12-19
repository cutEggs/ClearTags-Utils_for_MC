package com.cleartags.client.gui;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.Waypoint;
import com.cleartags.client.util.WaypointManager;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class WaypointListScreen extends Screen {
    private static final int ROWS_PER_PAGE = 6;

    @Nullable
    private final Screen parent;
    private boolean showAllWorlds = false;
    private int page = 0;
    @Nullable
    private String pendingDeleteId = null;
    private int panelLeft;
    private int panelWidth;
    private int listTop;
    private final int rowStep = 24;

    public WaypointListScreen(@Nullable Screen parent) {
        super(Component.translatable("screen.cleartags.waypoints"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.panelWidth = Math.min(390, this.width - 28);
        this.panelLeft = (this.width - panelWidth) / 2;
        int topY = Math.max(30, (this.height - 235) / 2);

        int btnGap = 6;
        int btnW = (panelWidth - btnGap * 2) / 3;

        this.addRenderableWidget(Button.builder(
            Component.translatable(showAllWorlds ? "button.cleartags.scope_all" : "button.cleartags.scope_world"),
            btn -> {
                showAllWorlds = !showAllWorlds;
                page = 0;
                rebuildWidgets();
            }
        ).bounds(panelLeft, topY, btnW, 20).build());

        this.addRenderableWidget(Button.builder(Component.translatable("button.cleartags.add_waypoint"), btn -> {
            if (this.minecraft != null) {
                this.minecraft.gui.setScreen(new WaypointEditScreen(this, null));
            }
        }).bounds(panelLeft + btnW + btnGap, topY, btnW, 20).build());

        this.addRenderableWidget(Button.builder(Component.translatable("button.cleartags.copy_my_coords"), btn -> {
            if (this.minecraft != null && this.minecraft.player != null) {
                BlockPos pos = this.minecraft.player.blockPosition();
                WaypointManager.copyCoordinates(this.minecraft, "", pos.getX(), pos.getY(), pos.getZ());
            }
        }).bounds(panelLeft + (btnW + btnGap) * 2, topY, panelWidth - (btnW + btnGap) * 2, 20).build());

        this.listTop = topY + 28;
        List<Waypoint> visibleList = WaypointManager.getWaypointsForUi(this.minecraft, showAllWorlds);
        int totalPages = Math.max(1, (visibleList.size() + ROWS_PER_PAGE - 1) / ROWS_PER_PAGE);
        this.page = Math.max(0, Math.min(totalPages - 1, this.page));

        int start = page * ROWS_PER_PAGE;
        int end = Math.min(visibleList.size(), start + ROWS_PER_PAGE);

        int delW = 40;
        int copyW = 40;
        int editW = 36;
        int visW = 32;

        for (int i = start; i < end; i++) {
            Waypoint wp = visibleList.get(i);
            int y = listTop + (i - start) * rowStep;

            int xRight = panelLeft + panelWidth;
            int delX = xRight - delW;
            int copyX = delX - 4 - copyW;
            int editX = copyX - 4 - editW;
            int visX = editX - 4 - visW;

            this.addRenderableWidget(Button.builder(Component.literal(wp.visible ? "ON" : "OFF"), btn -> {
                pendingDeleteId = null;
                wp.visible = !wp.visible;
                ClearTagsConfig.save();
                rebuildWidgets();
            }).bounds(visX, y, visW, 20).build());

            this.addRenderableWidget(Button.builder(Component.translatable("button.cleartags.edit_short"), btn -> {
                pendingDeleteId = null;
                if (this.minecraft != null) {
                    this.minecraft.gui.setScreen(new WaypointEditScreen(this, wp));
                }
            }).bounds(editX, y, editW, 20).build());

            this.addRenderableWidget(Button.builder(Component.translatable("button.cleartags.copy_short"), btn -> {
                pendingDeleteId = null;
                WaypointManager.copyCoordinates(this.minecraft, wp.name, wp.x, wp.y, wp.z);
            }).bounds(copyX, y, copyW, 20).build());

            boolean confirmingDel = wp.id != null && wp.id.equals(pendingDeleteId);
            this.addRenderableWidget(Button.builder(
                confirmingDel
                    ? Component.translatable("button.cleartags.sure").withStyle(ChatFormatting.RED)
                    : Component.translatable("button.cleartags.delete_short"),
                btn -> {
                    if (wp.id != null && !wp.id.equals(pendingDeleteId)) {
                        pendingDeleteId = wp.id;
                        rebuildWidgets();
                    } else {
                        pendingDeleteId = null;
                        ClearTagsConfig.get().waypoints.remove(wp);
                        ClearTagsConfig.save();
                        rebuildWidgets();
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

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int cardPad = 8;
        int cardTop = listTop - 36;
        int cardBottom = listTop + ROWS_PER_PAGE * rowStep + 32;
        graphics.fill(panelLeft - cardPad, cardTop, panelLeft + panelWidth + cardPad, cardBottom, 0x99090D14);
        graphics.outline(panelLeft - cardPad, cardTop, panelWidth + cardPad * 2, cardBottom - cardTop, 0x993A4759);

        List<Waypoint> visibleList = WaypointManager.getWaypointsForUi(this.minecraft, showAllWorlds);
        int start = page * ROWS_PER_PAGE;
        int end = Math.min(visibleList.size(), start + ROWS_PER_PAGE);
        int infoW = panelWidth - 166;

        for (int i = start; i < end; i++) {
            Waypoint wp = visibleList.get(i);
            int y = listTop + (i - start) * rowStep;
            int rgb = wp.colorRgb & 0xFFFFFF;

            graphics.fill(panelLeft, y, panelLeft + infoW, y + 20, wp.visible ? 0x88131B26 : 0x5510141B);
            graphics.fill(panelLeft, y, panelLeft + 3, y + 20, 0xFF000000 | rgb);
            graphics.outline(panelLeft, y, infoW, 20, 0x66405064);

            String title = (wp.deathPoint ? "\u2620 " : "") + wp.name;
            String coords = "(" + wp.x + ", " + wp.y + ", " + wp.z + ") " + WaypointManager.shortDimensionName(wp.dimension);
            String full = title + " " + coords;
            String clipped = this.font.plainSubstrByWidth(full, Math.max(24, infoW - 10));
            int textColor = wp.visible ? (wp.deathPoint ? 0xFFFF7777 : 0xFFE8F2FC) : 0xFF778290;
            graphics.text(this.font, clipped, panelLeft + 7, y + 6, textColor, true);
        }

        if (visibleList.isEmpty()) {
            graphics.centeredText(
                this.font,
                Component.translatable("hint.cleartags.waypoints_empty"),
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
