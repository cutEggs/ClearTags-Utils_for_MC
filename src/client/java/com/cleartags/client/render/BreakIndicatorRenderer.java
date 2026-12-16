package com.cleartags.client.render;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.BreakIndicatorMode;
import com.cleartags.client.mixin.ClientLevelAccessor;
import com.cleartags.client.mixin.GuiGraphicsExtractorAccessor;
import com.cleartags.client.mixin.MultiPlayerGameModeAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.server.level.BlockDestructionProgress;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class BreakIndicatorRenderer {
    private static final float OUTLINE_WIDTH = 3.0f;
    private static final float HUD_HALF_LINE_WIDTH_PX = 1.25f;
    private static final int OUTLINE_ALPHA = 0xFF;
    private static final long POST_BREAK_FADE_NANOS = 200_000_000L; // 0.2s fade-out after breaking
    private static final int MAX_FADING_ENTRIES = 64;

    private static final Map<BlockPos, FadingBreak> FADING_BREAKS = new HashMap<>();
    private static final Map<BlockPos, VoxelShape> LAST_OTHER_BREAKS = new HashMap<>();
    private static ClientLevel trackedLevel;

    private BreakIndicatorRenderer() {}

    /**
     * Records a block broken by the local player so a 0.3s green fade-out indicator renders
     * even on instant-mine blocks.
     */
    public static void onSelfBlockBroken(Minecraft mc, BlockPos pos, VoxelShape shape) {
        if (mc == null || mc.level == null || pos == null) return;
        BreakIndicatorMode mode = ClearTagsConfig.get().breakIndicatorMode;
        if (mode != BreakIndicatorMode.ONLY_SELF && mode != BreakIndicatorMode.ALL) return;

        syncTrackedLevel(mc.level);
        long now = System.nanoTime();
        pruneExpiredFades(now);
        if (FADING_BREAKS.size() < MAX_FADING_ENTRIES || FADING_BREAKS.containsKey(pos)) {
            FADING_BREAKS.put(
                pos.immutable(),
                new FadingBreak(pos.immutable(), (shape == null || shape.isEmpty()) ? Shapes.block() : shape, now)
            );
        }
    }

    /**
     * Submits translucent 3D fill cuboids for active and recently-broken blocks via Gizmos (normal depth-tested mode).
     * Outlines are submitted separately via {@link #submitOutlines} using {@link RenderTypes#linesDepthBias()}.
     */
    public static void collectGizmos(Minecraft mc) {
        if (ClearTagsConfig.get().breakIndicatorThroughWalls) return;
        List<ActiveBreak> breaks = collectActiveBreaks(mc);
        List<FadingSample> fades = collectActiveFades(mc, breaks);
        if (breaks.isEmpty() && fades.isEmpty()) return;

        for (ActiveBreak entry : breaks) {
            BlockPos pos = entry.pos();
            BlockState state = mc.level.getBlockState(pos);
            if (state.isAir()) continue;

            VoxelShape shape = state.getShape(mc.level, pos);
            int rgb = computeProgressRgb(entry.progress());
            int fillAlpha = (int) Math.round(0x3C + (0x78 - 0x3C) * entry.progress());
            int fillColor = (fillAlpha << 24) | rgb;
            GizmoStyle fillStyle = GizmoStyle.fill(fillColor);

            if (shape.isEmpty()) {
                Gizmos.cuboid(new AABB(pos).inflate(0.002), fillStyle);
            } else {
                for (AABB subBox : shape.toAabbs()) {
                    Gizmos.cuboid(subBox.move(pos).inflate(0.002), fillStyle);
                }
            }
        }

        int brokenRgb = computeProgressRgb(1.0f);
        for (FadingSample fade : fades) {
            int fillAlpha = Math.round(0x78 * fade.alpha());
            if (fillAlpha <= 1) continue;
            GizmoStyle fillStyle = GizmoStyle.fill((fillAlpha << 24) | brokenRgb);
            for (AABB subBox : fade.shape().toAabbs()) {
                Gizmos.cuboid(subBox.move(fade.pos()).inflate(0.002), fillStyle);
            }
        }
    }

    /**
     * Submits crisp, depth-biased VoxelShape outlines in the solid pass (normal depth-tested mode),
     * matching vanilla's high-contrast block outline pipeline so every edge stays complete from all angles.
     */
    public static void submitOutlines(
        Minecraft mc,
        PoseStack poseStack,
        SubmitNodeCollector submitNodeCollector,
        LevelRenderState levelRenderState
    ) {
        if (ClearTagsConfig.get().breakIndicatorThroughWalls) return;
        if (levelRenderState == null || levelRenderState.cameraRenderState == null) return;
        List<ActiveBreak> breaks = collectActiveBreaks(mc);
        List<FadingSample> fades = collectActiveFades(mc, breaks);
        if (breaks.isEmpty() && fades.isEmpty()) return;

        Vec3 camPos = levelRenderState.cameraRenderState.pos;
        for (ActiveBreak entry : breaks) {
            BlockPos pos = entry.pos();
            BlockState state = mc.level.getBlockState(pos);
            if (state.isAir()) continue;

            VoxelShape shape = state.getShape(mc.level, pos);
            if (shape.isEmpty()) {
                shape = Shapes.block();
            }

            int rgb = computeProgressRgb(entry.progress());
            int strokeColor = (OUTLINE_ALPHA << 24) | rgb;

            poseStack.pushPose();
            poseStack.translate(pos.getX() - camPos.x, pos.getY() - camPos.y, pos.getZ() - camPos.z);
            submitNodeCollector.submitShapeOutline(
                poseStack,
                shape,
                RenderTypes.linesDepthBias(),
                strokeColor,
                OUTLINE_WIDTH,
                false
            );
            poseStack.popPose();
        }

        int brokenRgb = computeProgressRgb(1.0f);
        for (FadingSample fade : fades) {
            int strokeAlpha = Math.round(OUTLINE_ALPHA * fade.alpha());
            if (strokeAlpha <= 2) continue;
            int strokeColor = (strokeAlpha << 24) | brokenRgb;
            BlockPos pos = fade.pos();

            poseStack.pushPose();
            poseStack.translate(pos.getX() - camPos.x, pos.getY() - camPos.y, pos.getZ() - camPos.z);
            submitNodeCollector.submitShapeOutline(
                poseStack,
                fade.shape(),
                RenderTypes.linesDepthBias(),
                strokeColor,
                OUTLINE_WIDTH,
                false
            );
            poseStack.popPose();
        }
    }

    /**
     * Renders wall-piercing 3D-to-2D projected block break indicators on the HUD layer when
     * {@code breakIndicatorThroughWalls} is enabled.
     */
    public static void renderHudThroughWalls(
        GuiGraphicsExtractor graphics,
        Minecraft mc,
        Camera camera,
        Matrix4f viewProj
    ) {
        if (!ClearTagsConfig.get().breakIndicatorThroughWalls) return;
        List<ActiveBreak> breaks = collectActiveBreaks(mc);
        List<FadingSample> fades = collectActiveFades(mc, breaks);
        if (breaks.isEmpty() && fades.isEmpty()) return;

        GuiRenderState guiRenderState = ((GuiGraphicsExtractorAccessor) graphics).cleartags$getGuiRenderState();
        if (guiRenderState == null) return;

        Vec3 camPos = camera.position();
        if (breaks.size() > 1) {
            breaks.sort(Comparator.comparingDouble(b -> -camPos.distanceToSqr(Vec3.atCenterOf(b.pos()))));
        }
        if (fades.size() > 1) {
            fades.sort(Comparator.comparingDouble(f -> -camPos.distanceToSqr(Vec3.atCenterOf(f.pos()))));
        }

        int guiW = graphics.guiWidth();
        int guiH = graphics.guiHeight();
        float pxPerGuiX = (float) mc.getWindow().getWidth() / Math.max(1, guiW);
        float pxPerGuiY = (float) mc.getWindow().getHeight() / Math.max(1, guiH);

        for (ActiveBreak entry : breaks) {
            BlockPos pos = entry.pos();
            BlockState state = mc.level.getBlockState(pos);
            if (state.isAir()) continue;

            int rgb = computeProgressRgb(entry.progress());
            int strokeColor = (OUTLINE_ALPHA << 24) | rgb;
            int fillAlpha = (int) Math.round(0x2E + (0x5A - 0x2E) * entry.progress());
            int fillColor = (fillAlpha << 24) | rgb;

            VoxelShape shape = state.getShape(mc.level, pos);
            if (shape.isEmpty()) {
                ItemEspRenderer.drawProjectedBox(
                    guiRenderState, new AABB(pos).inflate(0.002), camPos, viewProj,
                    guiW, guiH, pxPerGuiX, pxPerGuiY, HUD_HALF_LINE_WIDTH_PX,
                    strokeColor, fillColor
                );
            } else {
                for (AABB subBox : shape.toAabbs()) {
                    ItemEspRenderer.drawProjectedBox(
                        guiRenderState, subBox.move(pos).inflate(0.002), camPos, viewProj,
                        guiW, guiH, pxPerGuiX, pxPerGuiY, HUD_HALF_LINE_WIDTH_PX,
                        strokeColor, fillColor
                    );
                }
            }
        }

        int brokenRgb = computeProgressRgb(1.0f);
        for (FadingSample fade : fades) {
            int strokeAlpha = Math.round(OUTLINE_ALPHA * fade.alpha());
            int fillAlpha = Math.round(0x5A * fade.alpha());
            if (strokeAlpha <= 2 && fillAlpha <= 1) continue;
            int strokeColor = (strokeAlpha << 24) | brokenRgb;
            int fillColor = (fillAlpha << 24) | brokenRgb;

            for (AABB subBox : fade.shape().toAabbs()) {
                ItemEspRenderer.drawProjectedBox(
                    guiRenderState, subBox.move(fade.pos()).inflate(0.002), camPos, viewProj,
                    guiW, guiH, pxPerGuiX, pxPerGuiY, HUD_HALF_LINE_WIDTH_PX,
                    strokeColor, fillColor
                );
            }
        }
    }

    /**
     * Returns true if Break Indicator is actively rendering on the given block position,
     * so vanilla's black selection outline can be hidden cleanly on that block.
     */
    public static boolean shouldHideVanillaOutline(Minecraft mc, @Nullable BlockPos targetPos) {
        if (targetPos == null) return false;
        List<ActiveBreak> breaks = collectActiveBreaks(mc);
        for (ActiveBreak entry : breaks) {
            if (targetPos.equals(entry.pos())) {
                return true;
            }
        }
        return false;
    }

    private static List<ActiveBreak> collectActiveBreaks(Minecraft mc) {
        if (mc == null || mc.level == null || mc.player == null) return List.of();

        BreakIndicatorMode mode = ClearTagsConfig.get().breakIndicatorMode;
        if (mode == null || mode == BreakIndicatorMode.OFF) return List.of();

        List<ActiveBreak> result = new ArrayList<>(4);
        BlockPos selfPos = null;

        // 1. Self breaking progress (smooth 0.0 -> 1.0 float)
        // Note: When a claim plugin restores a block while holding left-click, vanilla re-enters
        // continueDestroyBlock with sameDestroyTarget=true without setting isDestroying=true again.
        if (mode == BreakIndicatorMode.ONLY_SELF || mode == BreakIndicatorMode.ALL) {
            ActiveBreak self = getActiveSelfBreak(mc);
            if (self != null) {
                selfPos = self.pos();
                result.add(self);
            }
        }

        // 2. Other players' breaking progress (0..9 stage from server packets)
        if (mode == BreakIndicatorMode.ONLY_OTHERS || mode == BreakIndicatorMode.ALL) {
            syncTrackedLevel(mc.level);
            Map<BlockPos, VoxelShape> currentOthers = new HashMap<>();
            Int2ObjectMap<BlockDestructionProgress> map = ((ClientLevelAccessor) mc.level).cleartags$getDestroyingBlocks();
            if (map != null && !map.isEmpty()) {
                int selfEntityId = mc.player.getId();
                for (BlockDestructionProgress entry : map.values()) {
                    if (entry == null) continue;
                    if (entry.getId() == selfEntityId) continue;

                    BlockPos pos = entry.getPos();
                    if (pos == null || pos.equals(selfPos)) continue;

                    int stage = entry.getProgress();
                    if (stage < 0 || stage > 9) continue;

                    float progress = (stage + 1) / 10.0f;
                    BlockPos imm = pos.immutable();
                    result.add(new ActiveBreak(imm, progress));

                    BlockState st = mc.level.getBlockState(imm);
                    if (!st.isAir()) {
                        VoxelShape sh = st.getShape(mc.level, imm);
                        currentOthers.put(imm, sh.isEmpty() ? Shapes.block() : sh);
                    }
                }
            }

            // Detect other players' blocks that finished breaking (disappeared from map and turned to air)
            if (!LAST_OTHER_BREAKS.isEmpty()) {
                long now = System.nanoTime();
                for (Map.Entry<BlockPos, VoxelShape> prev : LAST_OTHER_BREAKS.entrySet()) {
                    BlockPos prevPos = prev.getKey();
                    if (!currentOthers.containsKey(prevPos) && mc.level.getBlockState(prevPos).isAir()) {
                        if (FADING_BREAKS.size() < MAX_FADING_ENTRIES || FADING_BREAKS.containsKey(prevPos)) {
                            FADING_BREAKS.put(prevPos, new FadingBreak(prevPos, prev.getValue(), now));
                        }
                    }
                }
            }
            LAST_OTHER_BREAKS.clear();
            LAST_OTHER_BREAKS.putAll(currentOthers);
        } else {
            LAST_OTHER_BREAKS.clear();
        }

        return result;
    }

    private static List<FadingSample> collectActiveFades(Minecraft mc, List<ActiveBreak> activeBreaks) {
        if (mc == null || mc.level == null) {
            FADING_BREAKS.clear();
            LAST_OTHER_BREAKS.clear();
            trackedLevel = null;
            return List.of();
        }
        BreakIndicatorMode mode = ClearTagsConfig.get().breakIndicatorMode;
        if (mode == null || mode == BreakIndicatorMode.OFF) {
            FADING_BREAKS.clear();
            LAST_OTHER_BREAKS.clear();
            return List.of();
        }
        syncTrackedLevel(mc.level);
        if (FADING_BREAKS.isEmpty()) return List.of();

        Set<BlockPos> activePositions = null;
        if (!activeBreaks.isEmpty()) {
            activePositions = new HashSet<>(activeBreaks.size());
            for (ActiveBreak ab : activeBreaks) {
                activePositions.add(ab.pos());
            }
        }

        long now = System.nanoTime();
        List<FadingSample> out = new ArrayList<>(FADING_BREAKS.size());
        Iterator<Map.Entry<BlockPos, FadingBreak>> it = FADING_BREAKS.entrySet().iterator();
        while (it.hasNext()) {
            FadingBreak fb = it.next().getValue();
            long age = now - fb.startNanos();
            if (age >= POST_BREAK_FADE_NANOS) {
                it.remove();
                continue;
            }
            if (activePositions != null && activePositions.contains(fb.pos())) {
                continue;
            }
            float alpha = 1.0f - (float) age / (float) POST_BREAK_FADE_NANOS;
            if (alpha > 0.005f) {
                out.add(new FadingSample(fb.pos(), fb.shape(), alpha));
            }
        }
        return out;
    }

    private static void syncTrackedLevel(ClientLevel level) {
        if (trackedLevel != level) {
            FADING_BREAKS.clear();
            LAST_OTHER_BREAKS.clear();
            trackedLevel = level;
        }
    }

    private static void pruneExpiredFades(long now) {
        FADING_BREAKS.entrySet().removeIf(e -> now - e.getValue().startNanos() >= POST_BREAK_FADE_NANOS);
    }

    @Nullable
    private static ActiveBreak getActiveSelfBreak(Minecraft mc) {
        if (mc.gameMode == null || mc.level == null) return null;
        MultiPlayerGameModeAccessor gm = (MultiPlayerGameModeAccessor) mc.gameMode;
        BlockPos pos = gm.cleartags$getDestroyBlockPos();
        if (pos == null) return null;

        float progress = Math.max(0.0f, Math.min(1.0f, gm.cleartags$getDestroyProgress()));
        boolean active = gm.cleartags$isDestroying()
            || (mc.options != null && mc.options.keyAttack.isDown() && progress > 0.0f);
        if (!active || progress <= 0.0f) return null;

        if (mc.level.getBlockState(pos).isAir()) return null;
        return new ActiveBreak(pos, progress);
    }

    private record ActiveBreak(BlockPos pos, float progress) {}

    private record FadingBreak(BlockPos pos, VoxelShape shape, long startNanos) {}

    private record FadingSample(BlockPos pos, VoxelShape shape, float alpha) {}

    /**
     * Smooth gradient: Red (0%) -> Yellow (50%) -> Green (100%).
     */
    private static int computeProgressRgb(float progress) {
        float p = Math.max(0.0f, Math.min(1.0f, progress));
        int r, g, b;
        if (p < 0.5f) {
            float t = p * 2.0f;
            r = 255;
            g = lerpInt(45, 235, t);
            b = lerpInt(45, 45, t);
        } else {
            float t = (p - 0.5f) * 2.0f;
            r = lerpInt(255, 45, t);
            g = lerpInt(235, 245, t);
            b = lerpInt(45, 75, t);
        }
        return (r << 16) | (g << 8) | b;
    }

    private static int lerpInt(int a, int b, float t) {
        return Math.round(a + (b - a) * t);
    }
}
