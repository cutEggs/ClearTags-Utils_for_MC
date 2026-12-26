package com.cleartags.client.mixin;

import com.cleartags.client.util.ContainerSearchBoxHost;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hooks the final Screen#extractRenderStateWithTooltipAndSubtitles entrypoint so ClearTags'
 * Container Search Rules modal overlay ALWAYS renders on top of ALL container screen subclasses
 * (including AbstractRecipeBookScreen / InventoryScreen / CraftingScreen / FurnaceScreen, which
 * override extractRenderState without calling super.extractRenderState, as well as Creative & modded screens).
 */
@Mixin(Screen.class)
public abstract class ScreenMixin {
    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("TAIL"))
    private void cleartags$renderSearchRulesOverlayOnTop(
        GuiGraphicsExtractor graphics,
        int mouseX,
        int mouseY,
        float partialTick,
        CallbackInfo ci
    ) {
        if (this instanceof ContainerSearchBoxHost host && host.cleartags$isRulesOverlayOpen()) {
            host.cleartags$renderRulesOverlay(graphics, mouseX, mouseY);
        }
    }
}
