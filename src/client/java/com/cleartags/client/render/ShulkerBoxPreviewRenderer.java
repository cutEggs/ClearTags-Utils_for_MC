package com.cleartags.client.render;

import com.cleartags.client.config.ClearTagsConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;

/**
 * Renders a crisp 9x3 mini visual grid preview when hovering over a Shulker Box in any container screen.
 */
public final class ShulkerBoxPreviewRenderer {
    private static final int COLS = 9;
    private static final int ROWS = 3;
    private static final int SLOT_SIZE = 18;
    private static final int PAD = 5;
    private static final int HEADER_H = 14;

    private ShulkerBoxPreviewRenderer() {}

    public static boolean isShulkerBox(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return stack.getItem() instanceof BlockItem bi && bi.getBlock() instanceof ShulkerBoxBlock;
    }

    public static void renderPreview(GuiGraphicsExtractor graphics, Minecraft mc, ItemStack stack, int mouseX, int mouseY) {
        if (!ClearTagsConfig.get().shulkerViewerEnabled) return;
        if (!isShulkerBox(stack)) return;

        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        NonNullList<ItemStack> items = NonNullList.withSize(COLS * ROWS, ItemStack.EMPTY);
        if (contents != null) {
            contents.copyInto(items);
        }

        int gridW = COLS * SLOT_SIZE;
        int gridH = ROWS * SLOT_SIZE;
        int boxW = gridW + PAD * 2;
        int boxH = HEADER_H + gridH + PAD * 2;

        int guiW = graphics.guiWidth();
        int guiH = graphics.guiHeight();

        // Position cleanly above the hovered slot/cursor (or below if near the top edge) so it won't obscure vanilla tooltip
        int x = mouseX + 12;
        if (x + boxW > guiW - 4) {
            x = mouseX - boxW - 12;
        }
        x = Math.max(4, Math.min(guiW - boxW - 4, x));

        int y = mouseY - boxH - 12;
        if (y < 4) {
            y = Math.min(guiH - boxH - 4, mouseY + 26);
        }

        int accentRgb = resolveShulkerAccentRgb(stack);
        int bgColor = 0xEA0C1018;
        int headerBg = 0xEE141B26;
        int borderColor = 0xEE000000 | accentRgb;

        // Outer glass panel
        graphics.fill(x, y, x + boxW, y + boxH, bgColor);
        graphics.fill(x + 1, y + 1, x + boxW - 1, y + HEADER_H, headerBg);
        graphics.fill(x + 1, y + HEADER_H, x + boxW - 1, y + HEADER_H + 1, 0x88000000 | accentRgb);
        graphics.outline(x, y, boxW, boxH, borderColor);

        Font font = mc.font;
        String title = font.plainSubstrByWidth(stack.getHoverName().getString(), boxW - 12);
        graphics.text(font, title, x + PAD + 1, y + 3, 0xFFFFFFFF, true);

        int gridX = x + PAD;
        int gridY = y + HEADER_H + PAD;

        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                int idx = row * COLS + col;
                int sx = gridX + col * SLOT_SIZE;
                int sy = gridY + row * SLOT_SIZE;

                graphics.fill(sx, sy, sx + SLOT_SIZE - 1, sy + SLOT_SIZE - 1, 0x9919222E);
                graphics.outline(sx, sy, SLOT_SIZE - 1, SLOT_SIZE - 1, 0x553B4A5E);

                ItemStack slotStack = items.get(idx);
                if (!slotStack.isEmpty()) {
                    graphics.item(slotStack, sx + 1, sy + 1);
                    graphics.itemDecorations(font, slotStack, sx + 1, sy + 1);
                }
            }
        }
    }

    private static int resolveShulkerAccentRgb(ItemStack stack) {
        if (stack.getItem() instanceof BlockItem bi && bi.getBlock() instanceof ShulkerBoxBlock shulker) {
            DyeColor color = shulker.getColor();
            if (color != null) {
                return color.getTextureDiffuseColor() & 0xFFFFFF;
            }
        }
        return 0xA86AE8; // Classic Shulker purple
    }
}
