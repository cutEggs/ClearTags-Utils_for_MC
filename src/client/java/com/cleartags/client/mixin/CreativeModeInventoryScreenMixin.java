package com.cleartags.client.mixin;

import com.cleartags.client.util.ContainerSearchBoxHost;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Allows ClearTags' container search box to work cleanly inside CreativeModeInventoryScreen across ALL tabs
 * (preventing Creative's own Search tab / 'T' key shortcut from swallowing or stealing input).
 */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin {
    @Shadow
    private EditBox searchBox;

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void cleartags$handleCreativeSearchKey(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (this instanceof ContainerSearchBoxHost host) {
            if (host.cleartags$isRulesOverlayOpen()) {
                cir.setReturnValue(host.cleartags$handleRulesKeyPressed(event));
                return;
            }
            if (host.cleartags$isSearchBoxFocused()) {
                if (this.searchBox != null) {
                    this.searchBox.setFocused(false);
                }
                cir.setReturnValue(host.cleartags$handleSearchKeyPressed(event));
            }
        }
    }

    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    private void cleartags$handleCreativeSearchChar(CharacterEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (this instanceof ContainerSearchBoxHost host) {
            if (host.cleartags$isRulesOverlayOpen()) {
                cir.setReturnValue(true);
                return;
            }
            if (host.cleartags$isSearchBoxFocused()) {
                if (this.searchBox != null) {
                    this.searchBox.setFocused(false);
                }
                cir.setReturnValue(host.cleartags$handleSearchCharTyped(event));
            }
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void cleartags$syncCreativeSearchFocus(MouseButtonEvent event, boolean isDoubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (this instanceof ContainerSearchBoxHost host) {
            if (host.cleartags$isRulesOverlayOpen()) {
                cir.setReturnValue(host.cleartags$handleRulesMouseClicked(event));
                return;
            }
            if (host.cleartags$isMouseOverSearchUi(event.x(), event.y())) {
                if (this.searchBox != null) {
                    this.searchBox.setFocused(false);
                }
            } else {
                host.cleartags$unfocusSearchBox();
            }
        }
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void cleartags$handleCreativeRulesScroll(double mouseX, double mouseY, double horizontalAmount, double verticalAmount, CallbackInfoReturnable<Boolean> cir) {
        if (this instanceof ContainerSearchBoxHost host && host.cleartags$isRulesOverlayOpen()) {
            cir.setReturnValue(host.cleartags$handleRulesMouseScrolled(verticalAmount));
        }
    }
}
