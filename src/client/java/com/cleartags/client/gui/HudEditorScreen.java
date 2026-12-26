package com.cleartags.client.gui;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.HudWidgetConfig;
import com.cleartags.client.render.MiniHudRenderer;
import com.cleartags.client.render.MiniHudRenderer.WidgetId;
import com.cleartags.client.render.MiniHudRenderer.WidgetRect;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Interactive drag-and-drop HUD Layout Editor:
 * - Left-click & drag any widget (optional 8px grid snap + center alignment guides)
 * - Right-click any widget to toggle it ON/OFF
 */
public class HudEditorScreen extends Screen {
    private static final int GRID_STEP = 8;

    @Nullable
    private final Screen parent;
    private List<WidgetRect> lastRects = List.of();
    @Nullable
    private WidgetId draggingId = null;
    private int dragOffsetX = 0;
    private int dragOffsetY = 0;
    private boolean snapCenterX = false;
    private boolean snapCenterY = false;
    private int toolbarLeft = 0;
    private int toolbarRight = 0;

    public HudEditorScreen(@Nullable Screen parent) {
        super(Component.translatable("screen.cleartags.hud_editor"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        ClearTagsConfig cfg = ClearTagsConfig.get();

        int btnH = 20;
        int gap = 4;
        int w1 = 68;
        int w2 = 66;
        int w3 = 66;
        int w4 = 84;
        int w5 = 52;
        int w6 = 52;
        int totalW = w1 + w2 + w3 + w4 + w5 + w6 + gap * 5;
        int startX = (this.width - totalW) / 2;
        this.toolbarLeft = startX - 6;
        this.toolbarRight = startX + totalW + 6;
        int y = this.height - 30;
        int curX = startX;

        this.addRenderableWidget(Button.builder(
            Component.translatable(cfg.miniHudEnabled ? "button.cleartags.minihud_on" : "button.cleartags.minihud_off"),
            btn -> {
                cfg.miniHudEnabled = !cfg.miniHudEnabled;
                ClearTagsConfig.save();
                rebuildWidgets();
            }
        ).bounds(curX, y, w1, btnH).build());
        curX += w1 + gap;

        this.addRenderableWidget(Button.builder(
            Component.translatable(cfg.hudSnapToGrid ? "button.cleartags.snap_on" : "button.cleartags.snap_off"),
            btn -> {
                cfg.hudSnapToGrid = !cfg.hudSnapToGrid;
                ClearTagsConfig.save();
                rebuildWidgets();
            }
        ).bounds(curX, y, w2, btnH).build());
        curX += w2 + gap;

        this.addRenderableWidget(Button.builder(
            Component.translatable(cfg.hudShowBackground ? "button.cleartags.bg_on" : "button.cleartags.bg_off"),
            btn -> {
                cfg.hudShowBackground = !cfg.hudShowBackground;
                ClearTagsConfig.save();
                rebuildWidgets();
            }
        ).bounds(curX, y, w3, btnH).build());
        curX += w3 + gap;

        this.addRenderableWidget(Button.builder(
            Component.translatable("button.cleartags.border_value", Component.translatable(cfg.hudBorderStyle.translationKey())),
            btn -> {
                ClearTagsConfig.HudBorderStyle[] vals = ClearTagsConfig.HudBorderStyle.values();
                cfg.hudBorderStyle = vals[(cfg.hudBorderStyle.ordinal() + 1) % vals.length];
                ClearTagsConfig.save();
                rebuildWidgets();
            }
        ).bounds(curX, y, w4, btnH).build());
        curX += w4 + gap;

        this.addRenderableWidget(Button.builder(Component.translatable("button.cleartags.reset"), btn -> {
            cfg.resetHudLayout();
        }).bounds(curX, y, w5, btnH).build());
        curX += w5 + gap;

        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, btn -> onClose())
            .bounds(curX, y, w6, btnH)
            .build());
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Keep transparent over live gameplay so players can align widgets with hotbar/chat/minimap
        graphics.fill(0, 0, this.width, this.height, 0x33050810);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        ClearTagsConfig cfg = ClearTagsConfig.get();

        // Subtle grid dots when snap is enabled
        if (cfg.hudSnapToGrid) {
            for (int gx = 0; gx < this.width; gx += GRID_STEP * 4) {
                graphics.fill(gx, 0, gx + 1, this.height, 0x1655FFFF);
            }
            for (int gy = 0; gy < this.height; gy += GRID_STEP * 4) {
                graphics.fill(0, gy, this.width, gy + 1, 0x1655FFFF);
            }
        }

        // Center alignment guides while dragging
        if (draggingId != null) {
            if (snapCenterX) {
                graphics.fill(this.width / 2, 0, this.width / 2 + 1, this.height, 0xBB55FFFF);
            }
            if (snapCenterY) {
                graphics.fill(0, this.height / 2, this.width, this.height / 2 + 1, 0xBB55FFFF);
            }
        }

        WidgetId hoveredId = null;
        for (int i = lastRects.size() - 1; i >= 0; i--) {
            if (lastRects.get(i).contains(mouseX, mouseY)) {
                hoveredId = lastRects.get(i).id();
                break;
            }
        }

        // Compact floating pill backdrop behind toolbar buttons only (leaves bottom-left & bottom-right corners open!)
        graphics.fill(toolbarLeft, this.height - 35, toolbarRight, this.height - 5, 0xCC090D14);
        graphics.outline(toolbarLeft, this.height - 35, toolbarRight - toolbarLeft, 30, 0x883A4A5E);

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        if (this.minecraft != null) {
            this.lastRects = MiniHudRenderer.renderAll(graphics, this.minecraft, true, draggingId, hoveredId);
        }

        graphics.centeredText(
            this.font,
            Component.translatable("hint.cleartags.hud_editor"),
            this.width / 2,
            8,
            0xFFD8ECFF
        );
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        if (super.mouseClicked(event, isDoubleClick)) {
            return true;
        }
        double mx = event.x();
        double my = event.y();

        for (int i = lastRects.size() - 1; i >= 0; i--) {
            WidgetRect rect = lastRects.get(i);
            if (!rect.contains(mx, my)) continue;

            if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                if (rect.id() == WidgetId.ARMOR
                    && ClearTagsConfig.get().hudArmorStyle == ClearTagsConfig.ArmorHudStyle.HOTBAR) {
                    // Horizontal Hotbar mode stays cleanly docked above the hunger/air bar
                    return true;
                }
                this.draggingId = rect.id();
                this.dragOffsetX = (int) Math.round(mx - rect.x());
                this.dragOffsetY = (int) Math.round(my - rect.y());
                return true;
            }
            if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
                HudWidgetConfig wc = MiniHudRenderer.getWidgetConfig(ClearTagsConfig.get(), rect.id());
                if (wc != null) {
                    wc.enabled = !wc.enabled;
                    ClearTagsConfig.save();
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (draggingId != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            ClearTagsConfig cfg = ClearTagsConfig.get();
            HudWidgetConfig wc = MiniHudRenderer.getWidgetConfig(cfg, draggingId);
            if (wc != null && this.width > 0 && this.height > 0) {
                WidgetRect currentRect = findRect(draggingId);
                int w = currentRect != null ? currentRect.w() : 60;
                int h = currentRect != null ? currentRect.h() : 20;

                int nx = (int) Math.round(event.x() - dragOffsetX);
                int ny = (int) Math.round(event.y() - dragOffsetY);

                // Center alignment magnetic snap
                int centerX = (this.width - w) / 2;
                int centerY = (this.height - h) / 2;
                snapCenterX = Math.abs(nx - centerX) <= 6;
                snapCenterY = Math.abs(ny - centerY) <= 6;
                if (snapCenterX) nx = centerX;
                if (snapCenterY) ny = centerY;

                if (cfg.hudSnapToGrid) {
                    if (!snapCenterX) nx = Math.round(nx / (float) GRID_STEP) * GRID_STEP;
                    if (!snapCenterY) ny = Math.round(ny / (float) GRID_STEP) * GRID_STEP;
                }

                int maxX = Math.max(2, this.width - w - 2);
                int maxY = Math.max(2, this.height - h - 2);
                nx = Math.max(2, Math.min(maxX, nx));
                ny = Math.max(2, Math.min(maxY, ny));

                // Smart quadrant anchoring:
                // - Left half pins LEFT edge (grows right); Right half pins RIGHT edge (grows left)
                // - Top half pins TOP edge (grows down); Bottom half pins BOTTOM edge (grows up, never overlapping below!)
                boolean anchorRight = (nx + w * 0.5f) >= (this.width * 0.5f);
                if (anchorRight) {
                    wc.xRatio = (nx >= maxX - 2) ? 1.0f : Math.min(1.0f, (nx + w) / (float) this.width);
                } else {
                    wc.xRatio = (nx <= 2) ? 0.0f : Math.max(0.0f, nx / (float) this.width);
                }

                boolean anchorBottom = (ny + h * 0.5f) >= (this.height * 0.5f);
                if (anchorBottom) {
                    wc.yRatio = (ny >= maxY - 2) ? 1.0f : Math.min(1.0f, (ny + h) / (float) this.height);
                } else {
                    wc.yRatio = (ny <= 2) ? 0.0f : Math.max(0.0f, ny / (float) this.height);
                }
                return true;
            }
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingId != null) {
            draggingId = null;
            snapCenterX = false;
            snapCenterY = false;
            ClearTagsConfig.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Nullable
    private WidgetRect findRect(WidgetId id) {
        for (WidgetRect r : lastRects) {
            if (r.id() == id) return r;
        }
        return null;
    }

    @Override
    public void removed() {
        draggingId = null;
        snapCenterX = false;
        snapCenterY = false;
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
}
