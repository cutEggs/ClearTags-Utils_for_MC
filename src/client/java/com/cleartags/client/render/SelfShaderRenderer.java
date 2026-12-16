package com.cleartags.client.render;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.SelfShaderMode;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector4f;
import org.joml.Vector4fc;

import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Renders first-person hands and held items (main hand + offhand) through ClearTags' custom
 * PostEffect outline/fill shader into a dedicated offscreen target, independent of world entity outlines.
 */
public final class SelfShaderRenderer {
    private static final int BARE_HAND_COLOR_RGB = 0x55CCFF;
    private static final Vector4fc ZERO_CLEAR_COLOR = new Vector4f(0.0f);

    private static boolean submittingHands = false;
    private static int currentHandRgb = 0xFFFFFF;
    private static RenderTarget selfOutlineTarget = null;

    private SelfShaderRenderer() {}

    public static boolean isActive() {
        SelfShaderMode mode = ClearTagsConfig.get().selfShaderMode;
        return mode == SelfShaderMode.OUTLINE_ONLY || mode == SelfShaderMode.OUTLINE_FILLED;
    }

    public static boolean isFilled() {
        return ClearTagsConfig.get().selfShaderMode == SelfShaderMode.OUTLINE_FILLED;
    }

    public static boolean isSubmittingHands() {
        return submittingHands && isActive();
    }

    public static void beginHandSubmit() {
        submittingHands = isActive();
        currentHandRgb = ClearTagsConfig.get().itemEspItemColor ? BARE_HAND_COLOR_RGB : ItemColorResolver.DEFAULT_RGB;
    }

    public static void endHandSubmit() {
        submittingHands = false;
    }

    public static void setActiveHandItem(ItemStack stack) {
        if (!submittingHands) return;
        if (stack == null || stack.isEmpty()) {
            currentHandRgb = ClearTagsConfig.get().itemEspItemColor ? BARE_HAND_COLOR_RGB : ItemColorResolver.DEFAULT_RGB;
        } else {
            currentHandRgb = ItemColorResolver.resolveRgb(stack);
        }
    }

    public static int getEncodedHandOutlineColor() {
        int encoded = ItemEspRenderer.encodeOutlineFillFlag(currentHandRgb, isFilled());
        return 0xFF000000 | encoded;
    }

    public static void renderHandOutline(
        FeatureRenderDispatcher.PreparedFrame preparedFrame,
        Minecraft mc,
        RenderTarget mainRenderTarget,
        GraphicsResourceAllocator resourceAllocator
    ) {
        if (!isActive() || preparedFrame == null || !preparedFrame.hasAnyOutline()) return;
        if (mc == null || mainRenderTarget == null || resourceAllocator == null) return;

        int w = mainRenderTarget.width;
        int h = mainRenderTarget.height;
        if (w <= 0 || h <= 0) return;

        ensureTargetSize(w, h);
        if (selfOutlineTarget == null) return;

        // 1. Render hand & held-item outline silhouettes into selfOutlineTarget using active hand FOV & ModelView
        try (RenderPass outlinePass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
            () -> "ClearTags SelfShader Outline",
            selfOutlineTarget.getColorTextureView(),
            Optional.of(ZERO_CLEAR_COLOR),
            null,
            OptionalDouble.empty()
        )) {
            RenderSystem.bindDefaultUniforms(outlinePass);
            preparedFrame.executeOutline(outlinePass);
        }

        // 2. Run ClearTags' custom PostEffect shader (1px-4px clean outline + optional exact-color fill)
        Identifier chainId = ItemEspRenderer.getOutlinePostChainId(isFilled());
        PostChain postChain = mc.getShaderManager().getPostChain(chainId, LevelTargetBundle.OUTLINE_TARGETS);
        if (postChain == null) return;

        RenderSystem.backupProjectionMatrix();
        try {
            FrameGraphBuilder frameGraph = new FrameGraphBuilder();
            PostChain.TargetBundle bundle = PostChain.TargetBundle.of(
                LevelTargetBundle.ENTITY_OUTLINE_TARGET_ID,
                frameGraph.importExternal("entity_outline", selfOutlineTarget)
            );
            postChain.addToFrame(frameGraph, w, h, bundle);
            frameGraph.execute(resourceAllocator);

            // 3. Alpha-blend finished hand outline & fill cleanly onto the main framebuffer
            selfOutlineTarget.blitAndBlendToTexture(
                mainRenderTarget.getColorTextureView(),
                mainRenderTarget.getDepthTextureView()
            );
        } finally {
            RenderSystem.restoreProjectionMatrix();
        }
    }

    private static void ensureTargetSize(int width, int height) {
        if (selfOutlineTarget == null) {
            selfOutlineTarget = new TextureTarget("ClearTags Self Outline", width, height, GpuFormat.RGBA8_UNORM, null);
        } else if (selfOutlineTarget.width != width || selfOutlineTarget.height != height) {
            selfOutlineTarget.resize(width, height);
        }
    }

    public static void close() {
        if (selfOutlineTarget != null) {
            selfOutlineTarget.destroyBuffers();
            selfOutlineTarget = null;
        }
        submittingHands = false;
    }
}
