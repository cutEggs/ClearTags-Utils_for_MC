package com.cleartags.client.mixin;

import com.cleartags.client.render.ItemEspRenderer;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ItemFeatureRenderer.class)
public abstract class ItemFeatureRendererMixin {
    private static final int FULL_BRIGHT = 0x00F000F0;

    /**
     * Makes outlined ground items fullbright so items sitting in shadows look clean inside the outline.
     * The outline itself and OUTLINE_FILLED surface fill are handled cleanly by our custom PostEffect shader.
     */
    @ModifyVariable(method = "prepareMainSubmit", at = @At("HEAD"), argsOnly = true)
    private ItemFeatureRenderer.Submit cleartags$brightenOutlinedGroundItem(ItemFeatureRenderer.Submit submit) {
        if (submit.displayContext() != ItemDisplayContext.GROUND || !ItemEspRenderer.isOutlineStyleActive()) {
            return submit;
        }
        return new ItemFeatureRenderer.Submit(
            submit.pose(),
            submit.displayContext(),
            FULL_BRIGHT,
            submit.overlayCoords(),
            submit.outlineColor(),
            submit.tintLayers(),
            submit.quads(),
            submit.foilType()
        );
    }
}
