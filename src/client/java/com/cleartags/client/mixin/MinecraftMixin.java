package com.cleartags.client.mixin;

import com.cleartags.client.render.ItemEspRenderer;
import com.cleartags.client.render.PlayerEspRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void cleartags$entityGlowOutline(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof ItemEntity && ItemEspRenderer.isOutlineStyleActive()) {
            cir.setReturnValue(true);
            return;
        }
        if (entity instanceof AbstractClientPlayer player && PlayerEspRenderer.shouldOutlinePlayer(player)) {
            cir.setReturnValue(true);
        }
    }
}
