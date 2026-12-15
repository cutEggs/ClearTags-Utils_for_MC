package com.cleartags.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/**
 * Renders an arbitrary 2D projected quad (4 exact screen vertices) directly on the HUD layer.
 * Used for wall-piercing 3D Hitbox Filled cube faces without axis-aligned rectangular spill.
 */
public final class ProjectedQuadRenderState implements GuiElementRenderState {
    private static final Matrix3x2fc IDENTITY = new Matrix3x2f();

    private final float x0, y0, x1, y1, x2, y2, x3, y3;
    private final int argb;
    private final ScreenRectangle bounds;

    public ProjectedQuadRenderState(
        float x0, float y0,
        float x1, float y1,
        float x2, float y2,
        float x3, float y3,
        int argb
    ) {
        this.x0 = x0; this.y0 = y0;
        this.x1 = x1; this.y1 = y1;
        this.x2 = x2; this.y2 = y2;
        this.x3 = x3; this.y3 = y3;
        this.argb = argb;

        int minX = clampCoord((int) Math.floor(Math.min(Math.min(x0, x1), Math.min(x2, x3))));
        int minY = clampCoord((int) Math.floor(Math.min(Math.min(y0, y1), Math.min(y2, y3))));
        int maxX = clampCoord((int) Math.ceil(Math.max(Math.max(x0, x1), Math.max(x2, x3))));
        int maxY = clampCoord((int) Math.ceil(Math.max(Math.max(y0, y1), Math.max(y2, y3))));
        this.bounds = new ScreenRectangle(minX, minY, Math.max(1, maxX - minX), Math.max(1, maxY - minY));
    }

    private static int clampCoord(int v) {
        return Math.max(-4096, Math.min(8192, v));
    }

    @Override
    public void buildVertices(VertexConsumer consumer) {
        consumer.addVertexWith2DPose(IDENTITY, x0, y0).setColor(argb);
        consumer.addVertexWith2DPose(IDENTITY, x1, y1).setColor(argb);
        consumer.addVertexWith2DPose(IDENTITY, x2, y2).setColor(argb);
        consumer.addVertexWith2DPose(IDENTITY, x3, y3).setColor(argb);
    }

    @Override
    public RenderPipeline pipeline() {
        return RenderPipelines.GUI;
    }

    @Override
    public TextureSetup textureSetup() {
        return TextureSetup.noTexture();
    }

    @Override
    @Nullable
    public ScreenRectangle scissorArea() {
        return null;
    }

    @Override
    public ScreenRectangle bounds() {
        return bounds;
    }
}
