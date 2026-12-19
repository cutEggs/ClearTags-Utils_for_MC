package com.cleartags.client.mixin;

import com.cleartags.client.render.MiniHudRenderer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Shifts vanilla's held item name AND actionbar overlay message (mana/spell title) cleanly upward together
 * whenever ClearTags' Horizontal Hotbar Armor HUD is visible, preserving their vanilla vertical gap so none of
 * the three ever overlap (on land or underwater).
 */
@Mixin(Hud.class)
public abstract class HudMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Unique
    private boolean cleartags$shiftedItemName = false;

    @Unique
    private boolean cleartags$shiftedOverlayMsg = false;

    @Inject(method = "extractSelectedItemName", at = @At("HEAD"))
    private void cleartags$shiftSelectedItemNameUp(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        this.cleartags$shiftedItemName = false;
        int shiftUp = MiniHudRenderer.getSelectedItemNameShiftUp(this.minecraft, graphics.guiHeight());
        if (shiftUp > 0) {
            graphics.pose().pushMatrix();
            graphics.pose().translate(0.0f, -shiftUp);
            this.cleartags$shiftedItemName = true;
        }
    }

    @Inject(method = "extractSelectedItemName", at = @At("RETURN"))
    private void cleartags$restoreSelectedItemNamePose(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (this.cleartags$shiftedItemName) {
            graphics.pose().popMatrix();
            this.cleartags$shiftedItemName = false;
        }
    }

    @Inject(method = "extractOverlayMessage", at = @At("HEAD"))
    private void cleartags$shiftOverlayMessageUp(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        this.cleartags$shiftedOverlayMsg = false;
        int shiftUp = MiniHudRenderer.getSelectedItemNameShiftUp(this.minecraft, graphics.guiHeight());
        if (shiftUp > 0) {
            graphics.pose().pushMatrix();
            graphics.pose().translate(0.0f, -shiftUp);
            this.cleartags$shiftedOverlayMsg = true;
        }
    }

    @Inject(method = "extractOverlayMessage", at = @At("RETURN"))
    private void cleartags$restoreOverlayMessagePose(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        if (this.cleartags$shiftedOverlayMsg) {
            graphics.pose().popMatrix();
            this.cleartags$shiftedOverlayMsg = false;
        }
    }
}
