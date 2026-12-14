package com.cleartags.client.gui;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.CommandShortcut;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.List;

public class RadialShortcutScreen extends Screen {
    private static final float DEADZONE_RADIUS = 24.0f;
    private static final float RING_RADIUS = 72.0f;
    private static final int NODE_W = 54;
    private static final int NODE_H = 44;

    private static RadialShortcutScreen activeScreen;

    private final KeyMapping wheelKey;
    private final List<CommandShortcut> activeShortcuts = new ArrayList<>();

    private int hoveredSlice = -1;
    private boolean executed = false;

    public static boolean isOpen() {
        return activeScreen != null;
    }

    public RadialShortcutScreen(KeyMapping wheelKey) {
        super(Component.translatable("screen.cleartags.radial.title"));
        this.wheelKey = wheelKey;
        refreshShortcuts();
    }

    @Override
    protected void init() {
        super.init();
        activeScreen = this;
    }

    @Override
    public void removed() {
        if (activeScreen == this) {
            activeScreen = null;
        }
        super.removed();
    }

    private void refreshShortcuts() {
        activeShortcuts.clear();
        for (CommandShortcut slot : ClearTagsConfig.get().shortcuts) {
            if (slot != null && !slot.isEmpty()) {
                activeShortcuts.add(slot);
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Keep the live 3D game world crisp and unobscured behind the wheel
    }

    @Override
    public void tick() {
        super.tick();
        if (executed) return;

        // Safety fallback: if the bound keyboard key is no longer physically held, finalize immediately
        InputConstants.Key boundKey = KeyMappingHelper.getBoundKeyOf(wheelKey);
        if (boundKey.getType() == InputConstants.Type.KEYBOARD && !InputConstants.isKeyDown(boundKey.getValue())) {
            confirmAndClose();
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int cx = this.width / 2;
        int cy = this.height / 2;
        int count = activeShortcuts.size();

        // Determine hovered slice from mouse vector relative to screen center
        double dx = mouseX - cx;
        double dy = mouseY - cy;
        double dist = Math.hypot(dx, dy);

        if (count == 0 || dist < DEADZONE_RADIUS) {
            hoveredSlice = -1;
        } else {
            double angle = Math.atan2(dy, dx) + Math.PI / 2.0; // 0 = straight up (-90 deg)
            if (angle < 0.0) angle += Math.PI * 2.0;
            double sectorAngle = (Math.PI * 2.0) / count;
            hoveredSlice = (int) Math.floor((angle + sectorAngle * 0.5) / sectorAngle) % count;
        }

        // Draw subtle outer guide ring (octadecagon / 36-segment circle)
        drawCircleOutline(graphics, cx, cy, RING_RADIUS, 36, 0x66FFFFFF);
        drawCircleOutline(graphics, cx, cy, DEADZONE_RADIUS, 24, hoveredSlice == -1 ? 0xCCFFFFFF : 0x55AAAAAA);

        if (count == 0) {
            int boxW = 190;
            int boxH = 34;
            graphics.fill(cx - boxW / 2, cy - boxH / 2, cx + boxW / 2, cy + boxH / 2, 0xCC101014);
            graphics.outline(cx - boxW / 2, cy - boxH / 2, boxW, boxH, 0xCCFFFFFF);
            graphics.centeredText(this.font, Component.translatable("hint.cleartags.radial_empty"), cx, cy - 4, 0xFFFFFFFF);
            return;
        }

        // Draw directional pointer line from center to the hovered node
        if (hoveredSlice >= 0) {
            double sliceAngle = getSliceAngle(hoveredSlice, count);
            float tx = cx + (float) (Math.cos(sliceAngle) * (RING_RADIUS - NODE_H * 0.45));
            float ty = cy + (float) (Math.sin(sliceAngle) * (RING_RADIUS - NODE_H * 0.45));
            float sx = cx + (float) (Math.cos(sliceAngle) * DEADZONE_RADIUS);
            float sy = cy + (float) (Math.sin(sliceAngle) * DEADZONE_RADIUS);
            drawSegment(graphics, sx, sy, tx, ty, 2, 0xEE55FFFF);
        }

        // Draw each radial shortcut node
        for (int i = 0; i < count; i++) {
            CommandShortcut slot = activeShortcuts.get(i);
            double sliceAngle = getSliceAngle(i, count);
            int nx = cx + (int) Math.round(Math.cos(sliceAngle) * RING_RADIUS);
            int ny = cy + (int) Math.round(Math.sin(sliceAngle) * RING_RADIUS);

            boolean selected = (i == hoveredSlice);
            int w = selected ? NODE_W + 6 : NODE_W;
            int h = selected ? NODE_H + 4 : NODE_H;
            int left = nx - w / 2;
            int top = ny - h / 2;

            int bg = selected ? 0xDD1A2D3D : 0xAA101218;
            int border = selected ? 0xFF55FFFF : 0x99AAAAAA;

            graphics.fill(left, top, left + w, top + h, bg);
            graphics.outline(left, top, w, h, border);

            ItemStack icon = CommandShortcutScreen.resolveItemStack(slot.itemId);
            float iconScale = selected ? 1.5f : 1.25f;
            int iconPx = Math.round(16 * iconScale);
            CommandShortcutScreen.drawScaledIcon(graphics, icon, nx - iconPx / 2, top + 5, iconScale);

            String label = (slot.label != null && !slot.label.isBlank()) ? slot.label : slot.command;
            String clipped = clipText(label, w - 6);
            graphics.centeredText(this.font, clipped, nx, top + h - 12, selected ? 0xFFFFFFFF : 0xFFDDDDDD);
        }

        // Center hub: shows hovered command or "Cancel"
        Component centerLabel = hoveredSlice >= 0
            ? Component.literal(activeShortcuts.get(hoveredSlice).command)
            : Component.translatable("hint.cleartags.radial_cancel");
        int hubTextW = this.font.width(centerLabel);
        int hubW = Math.max(40, hubTextW + 12);
        int hubH = this.font.lineHeight + 8;
        graphics.fill(cx - hubW / 2, cy - hubH / 2, cx + hubW / 2, cy + hubH / 2, 0xCC101218);
        graphics.outline(cx - hubW / 2, cy - hubH / 2, hubW, hubH, hoveredSlice >= 0 ? 0xFF55FFFF : 0x88CCCCCC);
        graphics.centeredText(this.font, centerLabel, cx, cy - this.font.lineHeight / 2, hoveredSlice >= 0 ? 0xFF55FFFF : 0xFFCCCCCC);
    }

    private static double getSliceAngle(int index, int total) {
        return -Math.PI / 2.0 + (Math.PI * 2.0 * index) / total;
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (wheelKey.matches(event)) {
            confirmAndClose();
            return true;
        }
        return super.keyReleased(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            confirmAndClose();
            return true;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            // Right-click cancels cleanly without executing
            this.executed = true;
            this.onClose();
            return true;
        }
        return super.mouseClicked(event, isDoubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (wheelKey.matchesMouse(event)) {
            confirmAndClose();
            return true;
        }
        return super.mouseReleased(event);
    }

    private void confirmAndClose() {
        if (executed) return;
        executed = true;
        if (activeScreen == this) {
            activeScreen = null;
        }
        Minecraft mc = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        boolean stopMoving = false;
        if (hoveredSlice >= 0 && hoveredSlice < activeShortcuts.size()) {
            CommandShortcut target = activeShortcuts.get(hoveredSlice);
            stopMoving = target.stopMovingAfterCommand;
            CommandShortcutScreen.executeShortcut(mc, target);
        } else {
            mc.gui.setScreen(null);
        }
        // Re-sync physically held movement keys unless this shortcut requested stopping movement
        if (!stopMoving) {
            KeyMapping.setAll();
        }
    }

    private static void drawCircleOutline(GuiGraphicsExtractor graphics, float cx, float cy, float radius, int segments, int color) {
        double step = (Math.PI * 2.0) / segments;
        for (int i = 0; i < segments; i++) {
            double a1 = i * step;
            double a2 = (i + 1) * step;
            float x1 = cx + (float) (Math.cos(a1) * radius);
            float y1 = cy + (float) (Math.sin(a1) * radius);
            float x2 = cx + (float) (Math.cos(a2) * radius);
            float y2 = cy + (float) (Math.sin(a2) * radius);
            drawSegment(graphics, x1, y1, x2, y2, 1, color);
        }
    }

    private static void drawSegment(GuiGraphicsExtractor graphics, float x1, float y1, float x2, float y2, int thickness, int color) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.hypot(dx, dy);
        if (length < 0.5f) return;

        float angle = (float) Math.atan2(dy, dx);
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x1, y1);
        pose.rotate(angle);
        graphics.fill(0, -thickness / 2, (int) Math.ceil(length), thickness - thickness / 2, color);
        pose.popMatrix();
    }

    private String clipText(String text, int maxWidth) {
        if (text == null) return "";
        if (this.font.width(text) <= maxWidth) return text;
        String ellipsis = "...";
        int ellipsisW = this.font.width(ellipsis);
        return this.font.plainSubstrByWidth(text, Math.max(0, maxWidth - ellipsisW)) + ellipsis;
    }

    @Override
    public void onClose() {
        this.executed = true;
        if (activeScreen == this) {
            activeScreen = null;
        }
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(null);
            KeyMapping.setAll();
        }
    }
}
