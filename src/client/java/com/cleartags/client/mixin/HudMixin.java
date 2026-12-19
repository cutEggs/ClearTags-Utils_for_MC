package com.cleartags.client.mixin;

import com.cleartags.client.render.MiniHudRenderer;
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
 * Shifts vanilla's held item name cleanly upward whenever ClearTags' Horizontal Hotbar Armor HUD
 * is visible, so the armor durability bar and held item tooltip never overlap (on land or underwater).
 */
@Mixin(Hud.class)
public abstract class HudMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Unique
    private boolean cleartags$shiftedItemName = false;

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
}
