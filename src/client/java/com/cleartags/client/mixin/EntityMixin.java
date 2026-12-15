package com.cleartags.client.mixin;

import com.cleartags.client.render.ItemColorResolver;
import com.cleartags.client.render.ItemEspRenderer;
import com.cleartags.client.render.PlayerEspRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void cleartags$entityGlowColor(CallbackInfoReturnable<Integer> cir) {
        Object self = this;
        if (self instanceof ItemEntity item && ItemEspRenderer.isOutlineStyleActive()) {
            int rgb = ItemColorResolver.resolveRgb(item.getItem());
            cir.setReturnValue(ItemEspRenderer.encodeOutlineFillFlag(rgb, ItemEspRenderer.isOutlineFilledActive()));
            return;
        }
        if (self instanceof AbstractClientPlayer player && PlayerEspRenderer.shouldOutlinePlayer(player)) {
            int rgb = PlayerEspRenderer.resolvePlayerRgb(player);
            cir.setReturnValue(ItemEspRenderer.encodeOutlineFillFlag(rgb, PlayerEspRenderer.isOutlineFilledActive()));
        }
    }
}
