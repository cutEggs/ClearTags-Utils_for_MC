package com.cleartags.client.mixin;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.HoverHighlightMode;
import com.cleartags.client.render.ShulkerBoxPreviewRenderer;
import com.cleartags.client.util.ChestSearchManager;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin extends Screen {
    @Shadow
    protected int leftPos;

    @Shadow
    protected int topPos;

    @Shadow
    protected int imageWidth;

    @Shadow
    @Nullable
    protected Slot hoveredSlot;

    @Unique
    @Nullable
    private EditBox cleartags$searchBox;

    @Unique
    @Nullable
    private Button cleartags$clearSearchBtn;

    @Unique
    private long cleartags$lastSearchClickMs = 0L;

    protected AbstractContainerScreenMixin(Component title) {
        super(title);
    }

    @Unique
    private boolean cleartags$isCreativeScreen() {
        return (Object) this instanceof CreativeModeInventoryScreen;
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void cleartags$initChestSearch(CallbackInfo ci) {
        this.cleartags$searchBox = null;
        this.cleartags$clearSearchBtn = null;
        if (!ClearTagsConfig.get().chestSearchEnabled) return;
        // Creative Mode already has its own top tabs and built-in Search Items tab — never overlap it!
        if (cleartags$isCreativeScreen()) return;

        if (this.minecraft != null) {
            ChestSearchManager.onContainerScreenOpened(this.minecraft, (AbstractContainerScreen<?>) (Object) this);
        }

        int boxW = 104;
        int clearW = 16;
        int boxH = 14;
        int totalW = boxW + clearW + 2;
        int bx = Math.min(this.width - totalW - 4, this.leftPos + this.imageWidth - totalW);
        int by = Math.max(4, this.topPos - boxH - 4);

        EditBox box = new EditBox(this.font, bx, by, boxW, boxH, Component.translatable("field.cleartags.chest_search"));
        box.setMaxLength(48);
        box.setValue(ChestSearchManager.getQuery());
        cleartags$applySearchBoxStyle(box);
        box.setResponder(val -> {
            ChestSearchManager.setQuery(val);
            if (this.cleartags$clearSearchBtn != null) {
                this.cleartags$clearSearchBtn.visible = val != null && !val.isBlank();
            }
        });
        this.cleartags$searchBox = this.addRenderableWidget(box);

        Button clearBtn = Button.builder(Component.literal("x"), btn -> {
            ChestSearchManager.clearQuery();
            if (this.cleartags$searchBox != null) {
                this.cleartags$searchBox.setValue("");
                this.cleartags$searchBox.setFocused(false);
            }
            btn.visible = false;
        }).bounds(bx + boxW + 2, by, clearW, boxH).build();
        clearBtn.visible = ChestSearchManager.hasActiveQuery();
        this.cleartags$clearSearchBtn = this.addRenderableWidget(clearBtn);
    }

    @Unique
    private static void cleartags$applySearchBoxStyle(EditBox box) {
        boolean exact = ChestSearchManager.isExactMatch();
        box.setTextColor(exact ? 0xFFFFDD55 : 0xFFE0E0E0);
        box.setHint(Component.translatable(exact ? "field.cleartags.chest_search_exact" : "field.cleartags.chest_search"));
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"))
    private void cleartags$onSearchBoxDoubleClick(MouseButtonEvent event, boolean isDoubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (this.cleartags$searchBox == null || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return;
        double mx = event.x();
        double my = event.y();
        if (mx >= this.cleartags$searchBox.getX()
            && mx <= this.cleartags$searchBox.getX() + this.cleartags$searchBox.getWidth()
            && my >= this.cleartags$searchBox.getY()
            && my <= this.cleartags$searchBox.getY() + this.cleartags$searchBox.getHeight()) {
            long now = System.currentTimeMillis();
            if (isDoubleClick || (now - this.cleartags$lastSearchClickMs) <= 320L) {
                this.cleartags$lastSearchClickMs = 0L;
                ChestSearchManager.toggleExactMatch();
                cleartags$applySearchBoxStyle(this.cleartags$searchBox);
                if (this.minecraft != null) {
                    this.minecraft.getSoundManager().play(
                        SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), ChestSearchManager.isExactMatch() ? 1.25f : 0.9f)
                    );
                }
            } else {
                this.cleartags$lastSearchClickMs = now;
            }
        }
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void cleartags$renderExactSearchBorder(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (this.cleartags$searchBox != null && ChestSearchManager.isExactMatch()) {
            graphics.outline(
                this.cleartags$searchBox.getX() - 1,
                this.cleartags$searchBox.getY() - 1,
                this.cleartags$searchBox.getWidth() + 2,
                this.cleartags$searchBox.getHeight() + 2,
                0xFFFFCC33
            );
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void cleartags$handleSearchKeys(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (this.cleartags$searchBox == null || !this.cleartags$searchBox.isFocused()) return;

        if (event.key() == InputConstants.KEY_ESCAPE
            || event.key() == InputConstants.KEY_RETURN
            || event.key() == InputConstants.KEY_NUMPADENTER) {
            this.cleartags$searchBox.setFocused(false);
            this.setFocused(null);
            cir.setReturnValue(true);
            return;
        }
        // Swallow all typing keys (including 'E' / hotbar keys) while editing the search query
        this.cleartags$searchBox.keyPressed(event);
        cir.setReturnValue(true);
    }

    @Inject(method = "extractSlot", at = @At("TAIL"))
    private void cleartags$highlightMatchingSlot(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        if (slot == null) return;
        ItemStack stack = slot.getItem();
        if (stack.isEmpty()) return;

        ClearTagsConfig cfg = ClearTagsConfig.get();

        // 1. Active Chest Search query takes priority (skipped on Creative screen)
        if (!cleartags$isCreativeScreen() && cfg.chestSearchEnabled && ChestSearchManager.hasActiveQuery()) {
            if (ChestSearchManager.matchesItemStack(stack, ChestSearchManager.getQuery())) {
                boolean exact = ChestSearchManager.isExactMatch();
                graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, exact ? 0x55FFCC33 : 0x5500E5FF);
                graphics.outline(slot.x - 1, slot.y - 1, 18, 18, exact ? 0xFFFFDD55 : 0xFF55FFFF);
            } else {
                graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x99000000);
            }
            return;
        }

        // 2. Hover Same-Item Highlight (OFF / Normal / Strict [custom identity] / Very Strict [exact NBT])
        HoverHighlightMode hoverMode = cfg.hoverHighlightMode;
        if (hoverMode != null && hoverMode != HoverHighlightMode.OFF
            && this.hoveredSlot != null && this.hoveredSlot.hasItem()) {
            ItemStack hoveredStack = this.hoveredSlot.getItem();
            boolean same = cleartags$matchesHoverMode(hoveredStack, stack, hoverMode);
            if (same) {
                graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x4CFFD54F);
                graphics.outline(slot.x - 1, slot.y - 1, 18, 18, 0xEEFFEE55);
            } else {
                graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x66000000);
            }
        }
    }

    @Unique
    private static boolean cleartags$matchesHoverMode(ItemStack a, ItemStack b, HoverHighlightMode mode) {
        return switch (mode) {
            case NORMAL -> ItemStack.isSameItem(a, b);
            case STRICT -> {
                // Same custom item identity (base item + display name + custom model/appearance + potion type),
                // intentionally ignoring durability, forge score, lore, enchants, and random RPG stats!
                if (!ItemStack.isSameItem(a, b)) yield false;
                String nameA = ChatFormatting.stripFormatting(a.getHoverName().getString());
                String nameB = ChatFormatting.stripFormatting(b.getHoverName().getString());
                if (!Objects.equals(nameA, nameB)) yield false;
                if (!Objects.equals(a.get(DataComponents.ITEM_MODEL), b.get(DataComponents.ITEM_MODEL))) yield false;
                if (!Objects.equals(a.get(DataComponents.CUSTOM_MODEL_DATA), b.get(DataComponents.CUSTOM_MODEL_DATA))) yield false;
                yield Objects.equals(a.get(DataComponents.POTION_CONTENTS), b.get(DataComponents.POTION_CONTENTS));
            }
            case VERY_STRICT -> ItemStack.isSameItemSameComponents(a, b);
            case OFF -> false;
        };
    }

    @Inject(method = "extractTooltip", at = @At("TAIL"))
    private void cleartags$renderShulkerPreview(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
        if (this.minecraft == null || this.hoveredSlot == null || !this.hoveredSlot.hasItem()) return;
        ItemStack stack = this.hoveredSlot.getItem();
        if (ShulkerBoxPreviewRenderer.isShulkerBox(stack)) {
            ShulkerBoxPreviewRenderer.renderPreview(graphics, this.minecraft, stack, mouseX, mouseY);
        }
    }

    @Inject(method = "onClose", at = @At("HEAD"))
    private void cleartags$onCloseContainer(CallbackInfo ci) {
        if (this.minecraft != null) {
            ChestSearchManager.onContainerScreenClosed(this.minecraft, (AbstractContainerScreen<?>) (Object) this);
        }
    }
}
