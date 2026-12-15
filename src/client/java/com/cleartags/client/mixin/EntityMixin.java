package com.cleartags.client.mixin;

import com.cleartags.client.render.ItemColorResolver;
import com.cleartags.client.render.ItemEspRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void cleartags$itemGlowColor(CallbackInfoReturnable<Integer> cir) {
        if ((Object) this instanceof ItemEntity item && ItemEspRenderer.isOutlineStyleActive()) {
            cir.setReturnValue(ItemColorResolver.resolveRgb(item.getItem()));
        }
    }
}
