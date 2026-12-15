package com.cleartags.client.render;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.BreakIndicatorMode;
import com.cleartags.client.mixin.ClientLevelAccessor;
import com.cleartags.client.mixin.MultiPlayerGameModeAccessor;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.server.level.BlockDestructionProgress;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public final class BreakIndicatorRenderer {
    private static final float OUTLINE_WIDTH = 3.0f;
    private static final int OUTLINE_ALPHA = 0xF0;

    private BreakIndicatorRenderer() {}

    public static void collectGizmos(Minecraft mc) {
        if (mc == null || mc.level == null || mc.player == null) return;

        BreakIndicatorMode mode = ClearTagsConfig.get().breakIndicatorMode;
        if (mode == null || mode == BreakIndicatorMode.OFF) return;

        BlockPos selfPos = null;

        // 1. Self breaking progress (smooth 0.0 -> 1.0 float)
        // Note: When a claim plugin restores a block while holding left-click, vanilla re-enters
        // continueDestroyBlock with sameDestroyTarget=true without setting isDestroying=true again.
        if (mode == BreakIndicatorMode.ONLY_SELF || mode == BreakIndicatorMode.ALL) {
            SelfBreakState self = getActiveSelfBreak(mc);
            if (self != null) {
                selfPos = self.pos();
                renderBlockProgress(mc, self.pos(), self.progress());
            }
        }

        // 2. Other players' breaking progress (0..9 stage from server packets)
        if (mode == BreakIndicatorMode.ONLY_OTHERS || mode == BreakIndicatorMode.ALL) {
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
                    renderBlockProgress(mc, pos, progress);
                }
            }
        }
    }

    /**
     * Returns true if Break Indicator is actively rendering on the given block position,
     * so vanilla's black selection outline can be hidden cleanly on that block.
     */
    public static boolean shouldHideVanillaOutline(Minecraft mc, @Nullable BlockPos targetPos) {
        if (targetPos == null || mc == null || mc.level == null || mc.player == null) return false;

        BreakIndicatorMode mode = ClearTagsConfig.get().breakIndicatorMode;
        if (mode == null || mode == BreakIndicatorMode.OFF) return false;

        if (mode == BreakIndicatorMode.ONLY_SELF || mode == BreakIndicatorMode.ALL) {
            SelfBreakState self = getActiveSelfBreak(mc);
            if (self != null && targetPos.equals(self.pos())) {
                return true;
            }
        }

        if (mode == BreakIndicatorMode.ONLY_OTHERS || mode == BreakIndicatorMode.ALL) {
            Int2ObjectMap<BlockDestructionProgress> map = ((ClientLevelAccessor) mc.level).cleartags$getDestroyingBlocks();
            if (map != null && !map.isEmpty()) {
                int selfEntityId = mc.player.getId();
                for (BlockDestructionProgress entry : map.values()) {
                    if (entry == null || entry.getId() == selfEntityId) continue;
                    int stage = entry.getProgress();
                    if (stage >= 0 && stage <= 9 && targetPos.equals(entry.getPos())) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    @Nullable
    private static SelfBreakState getActiveSelfBreak(Minecraft mc) {
        if (mc.gameMode == null || mc.level == null) return null;
        MultiPlayerGameModeAccessor gm = (MultiPlayerGameModeAccessor) mc.gameMode;
        BlockPos pos = gm.cleartags$getDestroyBlockPos();
        if (pos == null) return null;

        float progress = Math.max(0.0f, Math.min(1.0f, gm.cleartags$getDestroyProgress()));
        boolean active = gm.cleartags$isDestroying()
            || (mc.options != null && mc.options.keyAttack.isDown() && progress > 0.0f);
        if (!active || progress <= 0.0f) return null;

        if (mc.level.getBlockState(pos).isAir()) return null;
        return new SelfBreakState(pos, progress);
    }

    private record SelfBreakState(BlockPos pos, float progress) {}

    private static void renderBlockProgress(Minecraft mc, BlockPos pos, float progress) {
        BlockState state = mc.level.getBlockState(pos);
        if (state.isAir()) return;

        VoxelShape shape = state.getShape(mc.level, pos);
        AABB box = (shape.isEmpty() ? new AABB(pos) : shape.bounds().move(pos)).inflate(0.003);

        int rgb = computeProgressRgb(progress);
        int fillAlpha = (int) Math.round(0x3C + (0x78 - 0x3C) * progress);

        int strokeColor = (OUTLINE_ALPHA << 24) | rgb;
        int fillColor = (fillAlpha << 24) | rgb;

        Gizmos.cuboid(box, GizmoStyle.strokeAndFill(strokeColor, OUTLINE_WIDTH, fillColor));
    }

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
