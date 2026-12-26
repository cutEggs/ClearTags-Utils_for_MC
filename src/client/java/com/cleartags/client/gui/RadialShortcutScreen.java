package com.cleartags.client.gui;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.CommandShortcut;
import com.cleartags.client.mixin.GuiGraphicsExtractorAccessor;
import com.cleartags.client.render.ItemEspRenderer;
import com.cleartags.client.render.ProjectedQuadRenderState;
import com.cleartags.client.util.TabFriendsHelper;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.List;

public class RadialShortcutScreen extends Screen {
    private static final float INNER_RADIUS = 35.0f;
    private static final float HOVER_POP_OUT = 7.0f;

    private static final int SLICE_BG = 0xAA10131B;
    private static final int SLICE_BG_HOVER = 0xDD1A3B52;
    private static final int HUB_BG = 0xD80C0F16;
    private static final int DIVIDER_COLOR = 0xAA6E7C8E;
    private static final int OUTER_RIM_COLOR = 0xCC95A5B8;
    private static final int HOVER_BORDER_COLOR = 0xFF55FFFF;

    private static RadialShortcutScreen activeScreen;

    private final KeyMapping wheelKey;
    private final List<CommandShortcut> activeShortcuts = new ArrayList<>();

    private int hoveredSlice = -1;
    private boolean executed = false;

    public static boolean isOpen() {
        if (activeScreen == null) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.gui == null || mc.gui.screen() != activeScreen) {
            activeScreen = null;
            return false;
        }
        return true;
    }

    public static void clearActive() {
        activeScreen = null;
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

        if (count == 0) {
            int boxW = 190;
            int boxH = 34;
            graphics.fill(cx - boxW / 2, cy - boxH / 2, cx + boxW / 2, cy + boxH / 2, 0xCC101014);
            graphics.outline(cx - boxW / 2, cy - boxH / 2, boxW, boxH, 0xCCFFFFFF);
            graphics.centeredText(this.font, Component.translatable("hint.cleartags.radial_empty"), cx, cy - 4, 0xFFFFFFFF);
            return;
        }

        // Generous, crisp sector wheel footprint: 112px for <=6 items, up to 124px for 12 items (clamped to viewport)
        float maxSafeOuter = Math.max(76.0f, Math.min(this.width, this.height) * 0.44f);
        float crowdT = Math.max(0.0f, Math.min(1.0f, (count - 6) / 6.0f));
        float outerRadius = Math.min(maxSafeOuter, 112.0f + 12.0f * crowdT);
        float innerRadius = Math.min(INNER_RADIUS, outerRadius * 0.32f);
        float sizeRatio = Math.min(1.0f, outerRadius / 112.0f);

        // Determine hovered sector from mouse vector relative to screen center
        double dx = mouseX - cx;
        double dy = mouseY - cy;
        double dist = Math.hypot(dx, dy);

        if (dist < innerRadius) {
            hoveredSlice = -1;
        } else {
            double angle = Math.atan2(dy, dx) + Math.PI / 2.0; // 0 = straight up (-90 deg)
            if (angle < 0.0) angle += Math.PI * 2.0;
            double sectorAngle = (Math.PI * 2.0) / count;
            hoveredSlice = (int) Math.floor((angle + sectorAngle * 0.5) / sectorAngle) % count;
        }

        Minecraft mc = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
        GuiRenderState guiRenderState = ((GuiGraphicsExtractorAccessor) graphics).cleartags$getGuiRenderState();
        float pxPerGuiX = (float) mc.getWindow().getWidth() / Math.max(1, graphics.guiWidth());
        float pxPerGuiY = (float) mc.getWindow().getHeight() / Math.max(1, graphics.guiHeight());
        float thinHalfPx = 0.75f;
        float thickHalfPx = 1.25f;

        double sectorSpan = (Math.PI * 2.0) / count;

        if (guiRenderState != null) {
            // 1. Draw non-hovered sector fills and subtle outer rims
            for (int i = 0; i < count; i++) {
                if (i == hoveredSlice) continue;
                double centerA = getSliceAngle(i, count);
                double aStart = centerA - sectorSpan * 0.5;
                double aEnd = centerA + sectorSpan * 0.5;
                drawSectorFill(guiRenderState, cx, cy, innerRadius, outerRadius, aStart, aEnd, SLICE_BG);
                drawArcLine(guiRenderState, cx, cy, outerRadius, aStart, aEnd, pxPerGuiX, pxPerGuiY, thinHalfPx, OUTER_RIM_COLOR);
            }

            // 2. Draw crisp radial divider lines between sectors (only when 2+ items)
            if (count > 1) {
                for (int i = 0; i < count; i++) {
                    double boundaryA = getSliceAngle(i, count) - sectorSpan * 0.5;
                    float x1 = cx + (float) (Math.cos(boundaryA) * innerRadius);
                    float y1 = cy + (float) (Math.sin(boundaryA) * innerRadius);
                    float x2 = cx + (float) (Math.cos(boundaryA) * outerRadius);
                    float y2 = cy + (float) (Math.sin(boundaryA) * outerRadius);
                    ItemEspRenderer.drawExactPixelLine(
                        guiRenderState, x1, y1, x2, y2, pxPerGuiX, pxPerGuiY, thinHalfPx, DIVIDER_COLOR
                    );
                }
            }

            // 3. Draw hovered sector last with outward pop + crisp cyan highlight border
            if (hoveredSlice >= 0 && hoveredSlice < count) {
                double centerA = getSliceAngle(hoveredSlice, count);
                double aStart = centerA - sectorSpan * 0.5;
                double aEnd = centerA + sectorSpan * 0.5;
                float popOuter = outerRadius + HOVER_POP_OUT;

                drawSectorFill(guiRenderState, cx, cy, innerRadius, popOuter, aStart, aEnd, SLICE_BG_HOVER);
                drawArcLine(guiRenderState, cx, cy, popOuter, aStart, aEnd, pxPerGuiX, pxPerGuiY, thickHalfPx, HOVER_BORDER_COLOR);
                drawArcLine(guiRenderState, cx, cy, innerRadius, aStart, aEnd, pxPerGuiX, pxPerGuiY, thickHalfPx, HOVER_BORDER_COLOR);

                if (count > 1) {
                    drawRadialEdge(guiRenderState, cx, cy, innerRadius, popOuter, aStart, pxPerGuiX, pxPerGuiY, thickHalfPx, HOVER_BORDER_COLOR);
                    drawRadialEdge(guiRenderState, cx, cy, innerRadius, popOuter, aEnd, pxPerGuiX, pxPerGuiY, thickHalfPx, HOVER_BORDER_COLOR);
                }
            }

            // 4. Center hub circular fill & rim
            drawDiskFill(guiRenderState, cx, cy, innerRadius, 36, HUB_BG);
            drawArcLine(
                guiRenderState, cx, cy, innerRadius, 0.0, Math.PI * 2.0,
                pxPerGuiX, pxPerGuiY, hoveredSlice == -1 ? thickHalfPx : thinHalfPx,
                hoveredSlice == -1 ? 0xEEFFFFFF : 0xAA8899AA
            );
        }

        // 5. Draw icons & crisp native-size labels centered inside each sector
        float baseIconScale = (count >= 10 ? 1.25f : (count >= 7 ? 1.32f : 1.40f)) * sizeRatio;
        float labelScale = (count >= 11 ? 0.92f : 1.0f) * sizeRatio;

        for (int i = 0; i < count; i++) {
            CommandShortcut slot = activeShortcuts.get(i);
            boolean selected = (i == hoveredSlice);
            double centerA = getSliceAngle(i, count);

            float activeOuter = selected ? outerRadius + HOVER_POP_OUT : outerRadius;
            float contentR = innerRadius + (activeOuter - innerRadius) * 0.61f;
            float nx = cx + (float) (Math.cos(centerA) * contentR);
            float ny = cy + (float) (Math.sin(centerA) * contentR);

            float iconScale = selected ? baseIconScale + 0.18f * sizeRatio : baseIconScale;
            int iconPx = Math.round(16 * iconScale);
            int iconX = Math.round(nx - iconPx * 0.5f);
            int iconY = Math.round(ny - iconPx * 0.5f - 5.0f * sizeRatio);

            ItemStack icon = CommandShortcutScreen.resolveItemStack(slot.itemId);
            CommandShortcutScreen.drawScaledIcon(graphics, icon, iconX, iconY, iconScale);

            // Crisp label right below the icon, bounded cleanly to the sector chord width
            String label = (slot.label != null && !slot.label.isBlank()) ? slot.label : slot.command;
            double chordAtLabel = (count <= 2) ? 96.0 : (2.0 * contentR * Math.sin(Math.PI / count));
            int maxUnscaledW = Math.max(34, (int) Math.floor((chordAtLabel - 2.0) / Math.max(0.5f, labelScale)));
            String clipped = clipText(label, maxUnscaledW);

            Matrix3x2fStack pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(nx, iconY + iconPx + 3.0f);
            pose.scale(labelScale, labelScale);
            graphics.centeredText(this.font, clipped, 0, 0, selected ? 0xFFFFFFFF : 0xFFDDE4EE);
            pose.popMatrix();
        }

        // 6. Center hub text: "Cancel" in deadzone, or full hovered command pill
        if (hoveredSlice < 0) {
            Component cancel = Component.translatable("hint.cleartags.radial_cancel");
            graphics.centeredText(this.font, cancel, cx, cy - this.font.lineHeight / 2, 0xFFCCCCCC);
        } else {
            CommandShortcut hovered = activeShortcuts.get(hoveredSlice);
            String cmdText = hovered.command;
            int cmdW = this.font.width(cmdText);
            if (cmdW + 10 > innerRadius * 1.9f) {
                // Neat floating pill over center when command text is wider than the center circle
                int pillW = cmdW + 12;
                int pillH = this.font.lineHeight + 8;
                graphics.fill(cx - pillW / 2, cy - pillH / 2, cx + pillW / 2, cy + pillH / 2, 0xE60C1118);
                graphics.outline(cx - pillW / 2, cy - pillH / 2, pillW, pillH, HOVER_BORDER_COLOR);
            }
            graphics.centeredText(this.font, cmdText, cx, cy - this.font.lineHeight / 2, HOVER_BORDER_COLOR);
        }
    }

    private static void drawSectorFill(
        GuiRenderState guiRenderState,
        float cx, float cy,
        float rIn, float rOut,
        double aStart, double aEnd,
        int argb
    ) {
        double span = aEnd - aStart;
        int steps = Math.max(6, (int) Math.ceil(span / (Math.PI / 24.0)));
        double step = span / steps;

        for (int s = 0; s < steps; s++) {
            double a0 = aStart + s * step;
            double a1 = aStart + (s + 1) * step;

            float cos0 = (float) Math.cos(a0);
            float sin0 = (float) Math.sin(a0);
            float cos1 = (float) Math.cos(a1);
            float sin1 = (float) Math.sin(a1);

            float in0x = cx + cos0 * rIn;
            float in0y = cy + sin0 * rIn;
            float out0x = cx + cos0 * rOut;
            float out0y = cy + sin0 * rOut;
            float out1x = cx + cos1 * rOut;
            float out1y = cy + sin1 * rOut;
            float in1x = cx + cos1 * rIn;
            float in1y = cy + sin1 * rIn;

            // Front-facing winding in Y-down screen space (cross < 0): in0 -> in1 -> out1 -> out0
            guiRenderState.addGuiElement(new ProjectedQuadRenderState(
                in0x, in0y,
                in1x, in1y,
                out1x, out1y,
                out0x, out0y,
                argb
            ));
        }
    }

    private static void drawDiskFill(
        GuiRenderState guiRenderState,
        float cx, float cy,
        float radius,
        int segments,
        int argb
    ) {
        drawSectorFill(guiRenderState, cx, cy, 0.0f, radius, 0.0, Math.PI * 2.0, argb);
    }

    private static void drawArcLine(
        GuiRenderState guiRenderState,
        float cx, float cy,
        float radius,
        double aStart, double aEnd,
        float pxPerGuiX, float pxPerGuiY,
        float halfWidthPx,
        int argb
    ) {
        double span = aEnd - aStart;
        int steps = Math.max(6, (int) Math.ceil(span / (Math.PI / 24.0)));
        double step = span / steps;

        for (int s = 0; s < steps; s++) {
            double a0 = aStart + s * step;
            double a1 = aStart + (s + 1) * step;
            float x1 = cx + (float) (Math.cos(a0) * radius);
            float y1 = cy + (float) (Math.sin(a0) * radius);
            float x2 = cx + (float) (Math.cos(a1) * radius);
            float y2 = cy + (float) (Math.sin(a1) * radius);
            ItemEspRenderer.drawExactPixelLine(
                guiRenderState, x1, y1, x2, y2, pxPerGuiX, pxPerGuiY, halfWidthPx, argb
            );
        }
    }

    private static void drawRadialEdge(
        GuiRenderState guiRenderState,
        float cx, float cy,
        float rIn, float rOut,
        double angle,
        float pxPerGuiX, float pxPerGuiY,
        float halfWidthPx,
        int argb
    ) {
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        ItemEspRenderer.drawExactPixelLine(
            guiRenderState,
            cx + cos * rIn, cy + sin * rIn,
            cx + cos * rOut, cy + sin * rOut,
            pxPerGuiX, pxPerGuiY, halfWidthPx, argb
        );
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
            String displayName = (target.label != null && !target.label.isBlank())
                ? target.label.trim()
                : target.command.trim();
            if (mc.gui != null && mc.gui.hud != null) {
                Component feedback = TabFriendsHelper.chromaText("[ClearTags]")
                    .append(Component.literal(" Used Command ")
                        .withStyle(style -> style.withColor(0x55FFFF)))
                    .append(Component.literal("\"" + displayName + "\"")
                        .withStyle(style -> style.withColor(0xE07B1A)));
                mc.gui.hud.getChat().addClientSystemMessage(feedback);
            }
        } else {
            mc.gui.setScreen(null);
        }
        // Re-sync physically held movement keys unless this shortcut requested stopping movement
        if (!stopMoving) {
            KeyMapping.setAll();
        }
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
