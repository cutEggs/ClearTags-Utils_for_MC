package com.cleartags.client.mixin;

import com.cleartags.client.render.SelfShaderRenderer;
import net.minecraft.client.renderer.SubmitNodeCollection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(SubmitNodeCollection.class)
public abstract class SubmitNodeCollectionMixin {
    @ModifyVariable(method = "submitItem", at = @At("HEAD"), ordinal = 2, argsOnly = true)
    private int cleartags$injectHandItemOutlineColor(int outlineColor) {
        if (outlineColor == 0 && SelfShaderRenderer.isSubmittingHands()) {
            return SelfShaderRenderer.getEncodedHandOutlineColor();
        }
        return outlineColor;
    }

    @ModifyVariable(method = "submitModel", at = @At("HEAD"), ordinal = 3, argsOnly = true)
    private int cleartags$injectHandModelOutlineColor(int outlineColor) {
        if (outlineColor == 0 && SelfShaderRenderer.isSubmittingHands()) {
            return SelfShaderRenderer.getEncodedHandOutlineColor();
        }
        return outlineColor;
    }

    @ModifyVariable(method = "submitBlockModel", at = @At("HEAD"), ordinal = 2, argsOnly = true)
    private int cleartags$injectHandBlockModelOutlineColor(int outlineColor) {
        if (outlineColor == 0 && SelfShaderRenderer.isSubmittingHands()) {
            return SelfShaderRenderer.getEncodedHandOutlineColor();
        }
        return outlineColor;
    }
}
