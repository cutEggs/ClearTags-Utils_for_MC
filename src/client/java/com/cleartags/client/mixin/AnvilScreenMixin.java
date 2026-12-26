package com.cleartags.client.mixin;

import com.cleartags.client.util.ContainerSearchBoxHost;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prevents AnvilScreen#keyPressed from intercepting ESC (closing the Anvil) while ClearTags'
 * Search Rules Overlay is open, and prevents the Anvil's item-rename EditBox from stealing
 * keys while typing in ClearTags' container search box.
 */
@Mixin(AnvilScreen.class)
public abstract class AnvilScreenMixin {
    @Shadow
    private EditBox name;

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void cleartags$handleAnvilSearchAndRulesKeys(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (this instanceof ContainerSearchBoxHost host) {
            if (host.cleartags$isRulesOverlayOpen()) {
                if (this.name != null) {
                    this.name.setFocused(false);
                }
                cir.setReturnValue(host.cleartags$handleRulesKeyPressed(event));
                return;
            }
            if (host.cleartags$isSearchBoxFocused()) {
                if (this.name != null) {
                    this.name.setFocused(false);
                }
                cir.setReturnValue(host.cleartags$handleSearchKeyPressed(event));
            }
        }
    }
}
