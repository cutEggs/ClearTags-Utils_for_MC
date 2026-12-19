package com.cleartags.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.awt.Color;
import java.util.Locale;
import java.util.function.IntConsumer;

/**
 * Interactive 24-bit HSV/RGB color picker screen:
 * - Draggable 2D Saturation x Value gradient canvas
 * - Draggable vertical Rainbow Hue bar
 * - Live Hex (#RRGGBB) input + RGB numeric readout + quick preset swatches
 */
public class RgbColorPickerScreen extends Screen {
    private static final int SV_SIZE = 132;
    private static final int SV_STEP = 3;
    private static final int HUE_W = 18;
    private static final int[] QUICK_SWATCHES = {
        0xFF4444, 0xFF9933, 0xFFD700, 0x55FF55,
        0x55FFFF, 0x5599FF, 0xBB66FF, 0xFF66CC,
        0xFFFFFF
    };

    @Nullable
    private final Screen parent;
    private final IntConsumer onApply;

    private float hue;        // 0..1
    private float saturation; // 0..1
    private float brightness; // 0..1
    private int currentRgb;

    private EditBox hexBox;
    private boolean updatingHexInternally = false;

    private int cardX, cardY, cardW, cardH;
    private int svX, svY;
    private int hueX, hueY;
    private int swatchRowX, swatchRowY;
    private boolean draggingSv = false;
    private boolean draggingHue = false;

    public RgbColorPickerScreen(@Nullable Screen parent, int initialRgb, IntConsumer onApply) {
        super(Component.translatable("screen.cleartags.color_picker"));
        this.parent = parent;
        this.onApply = onApply;
        setFromRgb(initialRgb & 0xFFFFFF);
    }

    private void setFromRgb(int rgb) {
        this.currentRgb = rgb & 0xFFFFFF;
        int r = (currentRgb >> 16) & 0xFF;
        int g = (currentRgb >> 8) & 0xFF;
        int b = currentRgb & 0xFF;
        float[] hsb = Color.RGBtoHSB(r, g, b, null);
        this.hue = hsb[0];
        this.saturation = hsb[1];
        this.brightness = hsb[2];
    }

    private void recomputeRgbFromHsb() {
        this.currentRgb = Color.HSBtoRGB(hue, saturation, brightness) & 0xFFFFFF;
        syncHexBox();
    }

    private void syncHexBox() {
        if (hexBox == null) return;
        updatingHexInternally = true;
        hexBox.setValue(String.format(Locale.ROOT, "#%06X", currentRgb));
        updatingHexInternally = false;
    }

    @Override
    protected void init() {
        this.cardW = 264;
        this.cardH = 224;
        this.cardX = (this.width - cardW) / 2;
        this.cardY = (this.height - cardH) / 2;

        this.svX = cardX + 12;
        this.svY = cardY + 26;
        this.hueX = svX + SV_SIZE + 10;
        this.hueY = svY;

        int rightX = hueX + HUE_W + 12;
        int rightW = (cardX + cardW - 12) - rightX;

        // Hex input box on right side below live preview
        this.hexBox = this.addRenderableWidget(new EditBox(
            this.font, rightX, svY + 56, rightW, 20, Component.literal("#RRGGBB")
        ));
        this.hexBox.setMaxLength(7);
        syncHexBox();
        this.hexBox.setResponder(val -> {
            if (updatingHexInternally || val == null) return;
            String clean = val.trim();
            if (clean.startsWith("#")) clean = clean.substring(1);
            if (clean.length() == 6) {
                try {
                    int parsed = Integer.parseInt(clean, 16) & 0xFFFFFF;
                    setFromRgb(parsed);
                } catch (NumberFormatException ignored) {
                }
            }
        });

        this.swatchRowX = cardX + 12;
        this.swatchRowY = svY + SV_SIZE + 10;

        int btnY = cardY + cardH - 28;
        int btnW = (cardW - 30) / 2;
        this.addRenderableWidget(Button.builder(Component.translatable("button.cleartags.apply"), btn -> {
            onApply.accept(currentRgb & 0xFFFFFF);
            onClose();
        }).bounds(cardX + 12, btnY, btnW, 20).build());

        this.addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, btn -> onClose())
            .bounds(cardX + 18 + btnW, btnY, btnW, 20)
            .build());
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            double mx = event.x();
            double my = event.y();

            if (mx >= svX && mx <= svX + SV_SIZE && my >= svY && my <= svY + SV_SIZE) {
                draggingSv = true;
                updateSvFromMouse(mx, my);
                return true;
            }
            if (mx >= hueX && mx <= hueX + HUE_W && my >= hueY && my <= hueY + SV_SIZE) {
                draggingHue = true;
                updateHueFromMouse(my);
                return true;
            }

            // Quick preset swatches row
            int swSize = 18;
            int swGap = 6;
            for (int i = 0; i < QUICK_SWATCHES.length; i++) {
                int sx = swatchRowX + i * (swSize + swGap);
                if (mx >= sx && mx <= sx + swSize && my >= swatchRowY && my <= swatchRowY + swSize) {
                    setFromRgb(QUICK_SWATCHES[i]);
                    syncHexBox();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, isDoubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            if (draggingSv) {
                updateSvFromMouse(event.x(), event.y());
                return true;
            }
            if (draggingHue) {
                updateHueFromMouse(event.y());
                return true;
            }
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingSv || draggingHue) {
            draggingSv = false;
            draggingHue = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    private void updateSvFromMouse(double mx, double my) {
        this.saturation = (float) Math.max(0.0, Math.min(1.0, (mx - svX) / SV_SIZE));
        this.brightness = (float) Math.max(0.0, Math.min(1.0, 1.0 - (my - svY) / SV_SIZE));
        recomputeRgbFromHsb();
    }

    private void updateHueFromMouse(double my) {
        this.hue = (float) Math.max(0.0, Math.min(0.9999, (my - hueY) / SV_SIZE));
        recomputeRgbFromHsb();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Glass card backdrop
        graphics.fill(cardX, cardY, cardX + cardW, cardY + cardH, 0xEA090D14);
        graphics.outline(cardX, cardY, cardW, cardH, 0xCC000000 | currentRgb);

        graphics.centeredText(this.font, this.title, cardX + cardW / 2, cardY + 9, 0xFFFFFFFF);

        // 1. 2D Saturation x Value gradient square
        for (int py = 0; py < SV_SIZE; py += SV_STEP) {
            float v = 1.0f - (py + SV_STEP * 0.5f) / SV_SIZE;
            int yEnd = Math.min(SV_SIZE, py + SV_STEP);
            for (int px = 0; px < SV_SIZE; px += SV_STEP) {
                float s = (px + SV_STEP * 0.5f) / SV_SIZE;
                int xEnd = Math.min(SV_SIZE, px + SV_STEP);
                int col = 0xFF000000 | (Color.HSBtoRGB(hue, s, v) & 0xFFFFFF);
                graphics.fill(svX + px, svY + py, svX + xEnd, svY + yEnd, col);
            }
        }
        graphics.outline(svX - 1, svY - 1, SV_SIZE + 2, SV_SIZE + 2, 0xAA4D6078);

        // SV crosshair cursor
        int curX = svX + Math.round(saturation * SV_SIZE);
        int curY = svY + Math.round((1.0f - brightness) * SV_SIZE);
        graphics.outline(curX - 4, curY - 4, 8, 8, 0xFF000000);
        graphics.outline(curX - 3, curY - 3, 6, 6, 0xFFFFFFFF);

        // 2. Vertical Rainbow Hue bar
        for (int py = 0; py < SV_SIZE; py += 2) {
            float h = py / (float) SV_SIZE;
            int col = 0xFF000000 | (Color.HSBtoRGB(h, 1.0f, 1.0f) & 0xFFFFFF);
            graphics.fill(hueX, hueY + py, hueX + HUE_W, hueY + Math.min(SV_SIZE, py + 2), col);
        }
        graphics.outline(hueX - 1, hueY - 1, HUE_W + 2, SV_SIZE + 2, 0xAA4D6078);

        int hy = hueY + Math.round(hue * (SV_SIZE - 2));
        graphics.fill(hueX - 2, hy - 1, hueX + HUE_W + 2, hy + 3, 0xFF000000);
        graphics.fill(hueX - 1, hy, hueX + HUE_W + 1, hy + 2, 0xFFFFFFFF);

        // 3. Right column: Live preview swatch + RGB breakdown
        int rightX = hueX + HUE_W + 12;
        int rightW = (cardX + cardW - 12) - rightX;
        graphics.fill(rightX, svY, rightX + rightW, svY + 42, 0xFF000000 | currentRgb);
        graphics.outline(rightX, svY, rightW, 42, 0xCCFFFFFF);

        int r = (currentRgb >> 16) & 0xFF;
        int g = (currentRgb >> 8) & 0xFF;
        int b = currentRgb & 0xFF;
        graphics.text(this.font, "R: " + r, rightX + 2, svY + 84, 0xFFFF7777, true);
        graphics.text(this.font, "G: " + g, rightX + 2, svY + 98, 0xFF77FF77, true);
        graphics.text(this.font, "B: " + b, rightX + 2, svY + 112, 0xFF77BBFF, true);

        // 4. Quick preset swatches
        int swSize = 18;
        int swGap = 6;
        for (int i = 0; i < QUICK_SWATCHES.length; i++) {
            int sx = swatchRowX + i * (swSize + swGap);
            int swRgb = QUICK_SWATCHES[i];
            graphics.fill(sx, swatchRowY, sx + swSize, swatchRowY + swSize, 0xFF000000 | swRgb);
            boolean selected = (swRgb == currentRgb);
            graphics.outline(sx, swatchRowY, swSize, swSize, selected ? 0xFFFFFFFF : 0x883A4A5E);
        }

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
            onApply.accept(currentRgb & 0xFFFFFF);
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }
}
