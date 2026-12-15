package com.cleartags.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
    @Accessor("gameRenderState")
    GameRenderState cleartags$getGameRenderState();

    @Invoker("bobHurt")
    void cleartags$bobHurt(CameraRenderState cameraRenderState, PoseStack poseStack);

    @Invoker("bobView")
    void cleartags$bobView(CameraRenderState cameraRenderState, PoseStack poseStack);
}
