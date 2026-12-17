package com.cleartags.client.gui;

import com.cleartags.client.ClearTagsClient;
import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.CommandShortcut;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2fStack;

import java.util.List;
import java.util.Optional;

public class CommandShortcutScreen extends Screen {
    private static final int COLS = 4;
    private static final int ROWS = 3;
    private static final int SLOT_W = 66;
    private static final int SLOT_H = 54;
    private static final int SLOT_GAP = 8;
    private static final int PANEL_PAD = 12;

    @Nullable
    private final Screen parent;
    private boolean editMode = false;

    private int gridLeft;
    private int gridTop;

    public CommandShortcutScreen(@Nullable Screen parent) {
        super(Component.translatable("screen.cleartags.shortcuts.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int gridW = COLS * SLOT_W + (COLS - 1) * SLOT_GAP;
        int gridH = ROWS * SLOT_H + (ROWS - 1) * SLOT_GAP;

        this.gridLeft = (this.width - gridW) / 2;
        this.gridTop = Math.max(36, (this.height - gridH - 56) / 2);

        int btnY = this.gridTop + gridH + PANEL_PAD + 18;
        int halfW = (gridW - 8) / 2;

        this.addRenderableWidget(
            CycleButton.onOffBuilder(this.editMode)
                .create(
                    this.gridLeft, btnY, halfW, 20,
                    Component.translatable("button.cleartags.edit_mode"),
                    (btn, value) -> this.editMode = value
                )
        );

        this.addRenderableWidget(
            Button.builder(CommonComponents.GUI_DONE, btn -> this.onClose())
                .bounds(this.gridLeft + halfW + 8, btnY, halfW, 20)
                .build()
        );
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        int gridW = COLS * SLOT_W + (COLS - 1) * SLOT_GAP;
        int gridH = ROWS * SLOT_H + (ROWS - 1) * SLOT_GAP;

        // Title
        graphics.centeredText(this.font, this.title, this.width / 2, this.gridTop - 24, 0xFFFFFFFF);

        // Backdrop panel
        int panelX = this.gridLeft - PANEL_PAD;
        int panelY = this.gridTop - PANEL_PAD;
        int panelW = gridW + PANEL_PAD * 2;
        int panelH = gridH + PANEL_PAD * 2;
        graphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xB8101014);
        graphics.outline(panelX, panelY, panelW, panelH, 0xCCFFFFFF);

        List<CommandShortcut> shortcuts = ClearTagsConfig.get().shortcuts;
        int hoveredIndex = findSlotAt(mouseX, mouseY);

        for (int i = 0; i < ClearTagsConfig.SHORTCUT_SLOT_COUNT; i++) {
            int col = i % COLS;
            int row = i / COLS;
            int sx = this.gridLeft + col * (SLOT_W + SLOT_GAP);
            int sy = this.gridTop + row * (SLOT_H + SLOT_GAP);
            boolean hovered = (i == hoveredIndex);

            CommandShortcut slot = shortcuts.get(i);
            boolean empty = slot.isEmpty();

            int bgColor;
            int borderColor;
            if (hovered) {
                bgColor = editMode ? 0xCC3B2E10 : 0xCC243040;
                borderColor = editMode ? 0xFFFFD700 : 0xFFFFFFFF;
            } else {
                bgColor = empty ? 0x6616161C : 0xAA1D1F28;
                borderColor = empty ? 0x55888899 : 0xAA99AACC;
            }

            graphics.fill(sx, sy, sx + SLOT_W, sy + SLOT_H, bgColor);
            graphics.outline(sx, sy, SLOT_W, SLOT_H, borderColor);

            if (empty) {
                graphics.centeredText(this.font, "+", sx + SLOT_W / 2, sy + (SLOT_H - this.font.lineHeight) / 2, hovered ? 0xFFFFFFFF : 0xFF777788);
            } else {
                ItemStack icon = resolveItemStack(slot.itemId);
                drawScaledIcon(graphics, icon, sx + (SLOT_W - 24) / 2, sy + 7, 1.5f);

                String displayLabel = (slot.label != null && !slot.label.isBlank())
                    ? slot.label
                    : slot.command;
                String clipped = clipText(displayLabel, SLOT_W - 8);
                graphics.centeredText(this.font, clipped, sx + SLOT_W / 2, sy + SLOT_H - 13, 0xFFFFFFFF);
            }
        }

        // Preview / help bar right below panel
        int hintY = panelY + panelH + 4;
        Component statusText;
        int statusColor;
        if (hoveredIndex >= 0) {
            CommandShortcut hoveredSlot = shortcuts.get(hoveredIndex);
            if (hoveredSlot.isEmpty()) {
                statusText = Component.translatable("hint.cleartags.shortcut_empty");
                statusColor = 0xFFCCCCCC;
            } else if (editMode) {
                statusText = Component.translatable("hint.cleartags.shortcut_edit_click", hoveredSlot.command);
                statusColor = 0xFFFFD700;
            } else {
                statusText = Component.literal(hoveredSlot.command);
                statusColor = 0xFF55FFFF;
            }
        } else {
            statusText = Component.translatable("hint.cleartags.shortcut_controls");
            statusColor = 0xFFAAAAAA;
        }
        graphics.centeredText(this.font, statusText, this.width / 2, hintY, statusColor);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        int slotIndex = findSlotAt(event.x(), event.y());
        if (slotIndex >= 0) {
            List<CommandShortcut> shortcuts = ClearTagsConfig.get().shortcuts;
            CommandShortcut slot = shortcuts.get(slotIndex);

            int button = event.button();
            boolean isLeftClick = (button == InputConstants.MOUSE_BUTTON_LEFT);
            boolean isMiddleClick = (button == InputConstants.MOUSE_BUTTON_MIDDLE);
            boolean isRightClick = (button == InputConstants.MOUSE_BUTTON_RIGHT);

            // Middle-click quickly deletes a slot
            if (isMiddleClick && !slot.isEmpty()) {
                shortcuts.set(slotIndex, new CommandShortcut());
                ClearTagsConfig.save();
                return true;
            }

            // Right-click (or Left-click on empty slot / in Edit Mode) opens editor
            if (isRightClick || (isLeftClick && (editMode || slot.isEmpty()))) {
                if (this.minecraft != null) {
                    this.minecraft.gui.setScreen(new CommandShortcutEditScreen(this, slotIndex));
                }
                return true;
            }

            // Left-click executes the command and closes the screen
            if (isLeftClick) {
                executeShortcut(this.minecraft != null ? this.minecraft : Minecraft.getInstance(), slot);
                return true;
            }
        }
        return super.mouseClicked(event, isDoubleClick);
    }

    public static void executeShortcut(Minecraft mc, CommandShortcut slot) {
        if (slot == null || slot.command == null || slot.command.isBlank()) {
            mc.gui.setScreen(null);
            return;
        }

        ClientPacketListener connection = mc.getConnection();
        mc.gui.setScreen(null);

        if (slot.stopMovingAfterCommand) {
            ClearTagsClient.triggerStopMoving(mc);
        }

        if (connection == null) return;
        String raw = slot.command.trim();
        boolean sent = false;
        if (raw.startsWith("/")) {
            String cmd = raw.substring(1).trim();
            if (!cmd.isEmpty()) {
                connection.sendCommand(cmd);
                sent = true;
            }
        } else if (raw.regionMatches(true, 0, "chat:", 0, 5)) {
            String msg = raw.substring(5).trim();
            if (!msg.isEmpty()) {
                connection.sendChat(msg);
                sent = true;
            }
        } else {
            connection.sendCommand(raw);
            sent = true;
        }
        if (sent) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.25f, 0.65f));
        }
    }

    private int findSlotAt(double mouseX, double mouseY) {
        for (int i = 0; i < ClearTagsConfig.SHORTCUT_SLOT_COUNT; i++) {
            int col = i % COLS;
            int row = i / COLS;
            int sx = this.gridLeft + col * (SLOT_W + SLOT_GAP);
            int sy = this.gridTop + row * (SLOT_H + SLOT_GAP);
            if (mouseX >= sx && mouseX < sx + SLOT_W && mouseY >= sy && mouseY < sy + SLOT_H) {
                return i;
            }
        }
        return -1;
    }

    private String clipText(String text, int maxWidth) {
        if (text == null) return "";
        if (this.font.width(text) <= maxWidth) return text;
        String ellipsis = "...";
        int ellipsisW = this.font.width(ellipsis);
        return this.font.plainSubstrByWidth(text, Math.max(0, maxWidth - ellipsisW)) + ellipsis;
    }

    static void drawScaledIcon(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y, float scale) {
        if (stack.isEmpty()) return;
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale, scale);
        graphics.item(stack, 0, 0);
        pose.popMatrix();
    }

    static ItemStack resolveItemStack(@Nullable String itemId) {
        Optional<Item> found = lookupItem(itemId);
        return new ItemStack(found.orElse(Items.PAPER));
    }

    static Optional<Item> lookupItem(@Nullable String itemId) {
        if (itemId == null || itemId.isBlank()) {
            return Optional.empty();
        }
        Identifier id = Identifier.tryParse(itemId.trim().toLowerCase());
        if (id == null) {
            return Optional.empty();
        }
        return BuiltInRegistries.ITEM.getOptional(id).filter(item -> item != Items.AIR);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }
}
