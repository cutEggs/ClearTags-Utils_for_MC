package com.cleartags.client.mixin;

import com.cleartags.client.util.ContainerSearchBoxHost;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prevents the vanilla Recipe Book from stealing 'T' (keyChat) focus or character/IME input
 * while the player is typing in ClearTags' container search box.
 */
@Mixin(AbstractRecipeBookScreen.class)
public abstract class AbstractRecipeBookScreenMixin {
    @Shadow
    @Final
    private RecipeBookComponent<?> recipeBookComponent;

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void cleartags$blockRecipeBookKeySteal(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (this instanceof ContainerSearchBoxHost host) {
            if (host.cleartags$isRulesOverlayOpen()) {
                cir.setReturnValue(host.cleartags$handleRulesKeyPressed(event));
                return;
            }
            if (host.cleartags$isSearchBoxFocused()) {
                this.recipeBookComponent.setFocused(false);
                cir.setReturnValue(host.cleartags$handleSearchKeyPressed(event));
            }
        }
    }

    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    private void cleartags$blockRecipeBookCharSteal(CharacterEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (this instanceof ContainerSearchBoxHost host) {
            if (host.cleartags$isRulesOverlayOpen()) {
                cir.setReturnValue(true);
                return;
            }
            if (host.cleartags$isSearchBoxFocused()) {
                this.recipeBookComponent.setFocused(false);
                cir.setReturnValue(host.cleartags$handleSearchCharTyped(event));
            }
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void cleartags$syncFocusWithRecipeBook(MouseButtonEvent event, boolean isDoubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (this instanceof ContainerSearchBoxHost host) {
            if (host.cleartags$isRulesOverlayOpen()) {
                cir.setReturnValue(host.cleartags$handleRulesMouseClicked(event));
                return;
            }
            if (host.cleartags$isMouseOverSearchUi(event.x(), event.y())) {
                this.recipeBookComponent.setFocused(false);
            } else if (this.recipeBookComponent.isVisible() && this.recipeBookComponent.isMouseOver(event.x(), event.y())) {
                host.cleartags$unfocusSearchBox();
            }
        }
    }
}
