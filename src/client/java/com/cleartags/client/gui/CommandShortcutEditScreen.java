package com.cleartags.client.gui;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.CommandShortcut;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

public class CommandShortcutEditScreen extends Screen {
    private final Screen parent;
    private final int slotIndex;

    private EditBox labelBox;
    private EditBox commandBox;
    private EditBox itemIdBox;
    private boolean stopMoving;

    private int formLeft;
    private int formTop;
    private int previewX;
    private int previewY;

    public CommandShortcutEditScreen(Screen parent, int slotIndex) {
        super(Component.translatable("screen.cleartags.shortcut_edit.title", slotIndex + 1));
        this.parent = parent;
        this.slotIndex = slotIndex;
    }

    @Override
    protected void init() {
        CommandShortcut slot = ClearTagsConfig.get().shortcuts.get(slotIndex);
        this.stopMoving = slot.stopMovingAfterCommand;

        int formW = 240;
        this.formLeft = (this.width - formW) / 2;
        this.formTop = Math.max(32, (this.height - 214) / 2);

        // 1. Label EditBox
        this.labelBox = new EditBox(this.font, formLeft, formTop + 12, formW, 20, Component.translatable("field.cleartags.label"));
        this.labelBox.setMaxLength(32);
        this.labelBox.setValue(slot.label != null ? slot.label : "");
        this.labelBox.setHint(Component.literal("Home"));
        this.addRenderableWidget(this.labelBox);

        // 2. Command EditBox
        this.commandBox = new EditBox(this.font, formLeft, formTop + 52, formW, 20, Component.translatable("field.cleartags.command"));
        this.commandBox.setMaxLength(256);
        this.commandBox.setValue(slot.command != null ? slot.command : "");
        this.commandBox.setHint(Component.literal("/home"));
        this.addRenderableWidget(this.commandBox);

        // 3. Item ID EditBox + Live Preview box on the right
        int previewSize = 24;
        int itemBoxW = formW - previewSize - 8;
        this.itemIdBox = new EditBox(this.font, formLeft, formTop + 92, itemBoxW, 20, Component.translatable("field.cleartags.item_id"));
        this.itemIdBox.setMaxLength(128);
        this.itemIdBox.setValue(slot.itemId != null ? slot.itemId : "");
        this.itemIdBox.setHint(Component.literal("minecraft:red_bed"));
        this.addRenderableWidget(this.itemIdBox);

        this.previewX = formLeft + itemBoxW + 8;
        this.previewY = formTop + 90;

        // 4. Use Held Item button
        this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.use_held_item"), btn -> applyHeldItem())
                .bounds(formLeft, formTop + 118, formW, 20)
                .build()
        );

        // 5. Stop Moving After Command toggle
        this.addRenderableWidget(
            CycleButton.onOffBuilder(this.stopMoving)
                .create(
                    formLeft, formTop + 144, formW, 20,
                    Component.translatable("option.cleartags.stop_moving_after_command"),
                    (btn, value) -> this.stopMoving = value
                )
        );

        // 6. Save / Clear / Cancel buttons
        int btnY = formTop + 174;
        int btnW = (formW - 12) / 3;

        this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.save"), btn -> saveAndClose())
                .bounds(formLeft, btnY, btnW, 20)
                .build()
        );

        this.addRenderableWidget(
            Button.builder(Component.translatable("button.cleartags.clear_slot"), btn -> clearAndClose())
                .bounds(formLeft + btnW + 6, btnY, btnW, 20)
                .build()
        );

        this.addRenderableWidget(
            Button.builder(CommonComponents.GUI_CANCEL, btn -> this.onClose())
                .bounds(formLeft + (btnW + 6) * 2, btnY, btnW, 20)
                .build()
        );
    }

    private void applyHeldItem() {
        if (this.minecraft == null || this.minecraft.player == null) return;
        ItemStack held = this.minecraft.player.getMainHandItem();
        if (held.isEmpty()) return;

        Identifier id = BuiltInRegistries.ITEM.getKey(held.getItem());
        if (id != null) {
            this.itemIdBox.setValue(id.toString());
        }
    }

    private void saveAndClose() {
        String cmd = this.commandBox.getValue().trim();
        if (cmd.isEmpty()) {
            // Saving with an empty command deletes the shortcut slot cleanly
            clearAndClose();
            return;
        }
        CommandShortcut slot = ClearTagsConfig.get().shortcuts.get(slotIndex);
        slot.label = this.labelBox.getValue().trim();
        slot.command = cmd;
        slot.itemId = this.itemIdBox.getValue().trim();
        slot.stopMovingAfterCommand = this.stopMoving;
        ClearTagsConfig.save();
        this.onClose();
    }

    private void clearAndClose() {
        ClearTagsConfig.get().shortcuts.set(slotIndex, new CommandShortcut());
        ClearTagsConfig.save();
        this.onClose();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        graphics.centeredText(this.font, this.title, this.width / 2, this.formTop - 22, 0xFFFFFFFF);

        graphics.text(this.font, Component.translatable("field.cleartags.label"), formLeft, formTop, 0xFFDDDDDD, true);
        graphics.text(this.font, Component.translatable("field.cleartags.command"), formLeft, formTop + 40, 0xFFDDDDDD, true);
        graphics.text(this.font, Component.translatable("field.cleartags.item_id"), formLeft, formTop + 80, 0xFFDDDDDD, true);

        // Live item icon preview box
        Optional<Item> resolved = CommandShortcutScreen.lookupItem(this.itemIdBox.getValue());
        boolean hasInput = !this.itemIdBox.getValue().isBlank();
        int borderColor = resolved.isPresent() ? 0xFF55FF55 : (hasInput ? 0xFFFF5555 : 0xFF888888);

        graphics.fill(previewX, previewY, previewX + 24, previewY + 24, 0xAA16161C);
        graphics.outline(previewX, previewY, 24, 24, borderColor);

        if (resolved.isPresent()) {
            graphics.item(new ItemStack(resolved.get()), previewX + 4, previewY + 4);
        } else if (hasInput) {
            graphics.centeredText(this.font, "?", previewX + 12, previewY + 8, 0xFFFF5555);
        }
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }
}
