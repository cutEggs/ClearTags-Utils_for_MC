package com.cleartags.client.mixin;

import com.cleartags.client.render.ItemEspRenderer;
import com.cleartags.client.render.PlayerEspRenderer;
import com.cleartags.client.util.CropProtectionHelper;
import com.cleartags.client.util.DurabilityProtectionHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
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

    /**
     * Blocks protected left-click block breaks and 1-durability tool swings at the very start of startAttack(),
     * preventing stray ServerboundSwingPacket / phantom arm swings.
     */
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void cleartags$blockProtectedAttack(CallbackInfoReturnable<Boolean> cir) {
        Minecraft self = (Minecraft) (Object) this;
        if (self.hitResult instanceof BlockHitResult blockHit
            && self.hitResult.getType() == HitResult.Type.BLOCK) {
            if (CropProtectionHelper.shouldBlockBreak(self, blockHit.getBlockPos())
                || DurabilityProtectionHelper.shouldBlockBreakWithTool(self)) {
                cir.setReturnValue(false);
            }
        } else if (self.hitResult != null && self.hitResult.getType() == HitResult.Type.ENTITY) {
            if (DurabilityProtectionHelper.shouldBlockAttackWithTool(self)) {
                cir.setReturnValue(false);
            }
        }
    }
}
