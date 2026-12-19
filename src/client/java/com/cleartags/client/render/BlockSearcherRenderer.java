package com.cleartags.client.render;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.BlockSearchEntry;
import com.cleartags.client.config.ClearTagsConfig.BlockSearchMode;
import com.cleartags.client.mixin.GuiGraphicsExtractorAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Incremental, FPS-friendly Block Searcher supporting OFF / NORMAL (depth-tested) / XRAY (wall-piercing HUD).
 */
public final class BlockSearcherRenderer {
    private static final int MAX_CHUNK_RADIUS = 6; // 96 blocks
    private static final int CHUNKS_PER_TICK = 8;
    private static final int MAX_RENDER_MATCHES = 240;
    private static final double MAX_RENDER_DIST_SQ = 96.0 * 96.0;

    private static final Map<Block, Integer> matchedBlockColors = new IdentityHashMap<>();
    private static final Predicate<BlockState> SECTION_PREDICATE = state -> matchedBlockColors.containsKey(state.getBlock());
    private static final Map<Long, List<FoundBlock>> chunkMatches = new HashMap<>();
    private static final List<FoundBlock> visibleCache = new ArrayList<>();

    private static String lastDimKey = "";
    private static int scanOffsetIndex = 0;
    private static int cachedSpiralRadius = -1;
    private static int[][] spiralOffsets = new int[0][];
    private static boolean rulesDirty = true;
    private static boolean immediateRefreshNeeded = false;

    private BlockSearcherRenderer() {}

    private record FoundBlock(BlockPos pos, int rgb) {}

    public static void markRulesDirty() {
        rulesDirty = true;
    }

    public static void clear() {
        chunkMatches.clear();
        visibleCache.clear();
        scanOffsetIndex = 0;
    }

    public static void onClientTick(Minecraft mc) {
        ClearTagsConfig cfg = ClearTagsConfig.get();
        if (cfg.blockSearchMode == null || cfg.blockSearchMode == BlockSearchMode.OFF) {
            if (!chunkMatches.isEmpty() || !visibleCache.isEmpty()) {
                clear();
            }
            return;
        }
        if (mc == null || mc.level == null || mc.player == null) {
            clear();
            return;
        }

        String dimKey = mc.level.dimension().identifier().toString();
        if (!dimKey.equals(lastDimKey)) {
            lastDimKey = dimKey;
            clear();
        }

        if (rulesDirty) {
            rebuildBlockColorTable(cfg);
            clear();
            rulesDirty = false;
            immediateRefreshNeeded = true;
        }

        if (matchedBlockColors.isEmpty()) {
            if (!visibleCache.isEmpty()) clear();
            return;
        }

        ChunkPos playerChunk = mc.player.chunkPosition();
        int radius = Math.min(MAX_CHUNK_RADIUS, Math.max(2, mc.options.renderDistance().get()));
        ensureSpiralOffsets(radius);
        int totalChunks = spiralOffsets.length;

        ClientChunkCache chunkSource = mc.level.getChunkSource();
        int batch = immediateRefreshNeeded ? Math.min(16, totalChunks) : CHUNKS_PER_TICK;
        for (int i = 0; i < batch; i++) {
            int idx = scanOffsetIndex % totalChunks;
            scanOffsetIndex = (scanOffsetIndex + 1) % totalChunks;
            int cx = playerChunk.x() + spiralOffsets[idx][0];
            int cz = playerChunk.z() + spiralOffsets[idx][1];

            LevelChunk chunk = chunkSource.getChunk(cx, cz, ChunkStatus.FULL, false);
            long cKey = ChunkPos.pack(cx, cz);
            if (chunk == null) {
                chunkMatches.remove(cKey);
                continue;
            }
            scanChunk(chunk, cKey, mc.player.getBlockY());
        }

        // Refresh sorted visible list immediately after rule change or every 4 ticks
        if (immediateRefreshNeeded || mc.player.tickCount % 4 == 0) {
            immediateRefreshNeeded = false;
            Iterator<Map.Entry<Long, List<FoundBlock>>> it = chunkMatches.entrySet().iterator();
            while (it.hasNext()) {
                long k = it.next().getKey();
                int cx = ChunkPos.getX(k);
                int cz = ChunkPos.getZ(k);
                if (Math.abs(cx - playerChunk.x()) > radius + 1 || Math.abs(cz - playerChunk.z()) > radius + 1) {
                    it.remove();
                }
            }

            Vec3 playerPos = mc.player.position();
            List<FoundBlock> collected = new ArrayList<>();
            for (List<FoundBlock> list : chunkMatches.values()) {
                for (FoundBlock fb : list) {
                    double dx = (fb.pos.getX() + 0.5) - playerPos.x;
                    double dy = (fb.pos.getY() + 0.5) - playerPos.y;
                    double dz = (fb.pos.getZ() + 0.5) - playerPos.z;
                    if (dx * dx + dy * dy + dz * dz <= MAX_RENDER_DIST_SQ) {
                        collected.add(fb);
                    }
                }
            }
            collected.sort(Comparator.comparingDouble(fb -> {
                double dx = (fb.pos.getX() + 0.5) - playerPos.x;
                double dy = (fb.pos.getY() + 0.5) - playerPos.y;
                double dz = (fb.pos.getZ() + 0.5) - playerPos.z;
                return dx * dx + dy * dy + dz * dz;
            }));

            visibleCache.clear();
            int limit = Math.min(MAX_RENDER_MATCHES, collected.size());
            for (int i = 0; i < limit; i++) {
                visibleCache.add(collected.get(i));
            }
        }
    }

    private static void ensureSpiralOffsets(int radius) {
        if (cachedSpiralRadius == radius && spiralOffsets.length > 0) return;
        cachedSpiralRadius = radius;
        List<int[]> list = new ArrayList<>((radius * 2 + 1) * (radius * 2 + 1));
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                list.add(new int[]{dx, dz});
            }
        }
        list.sort(Comparator.comparingInt(a -> a[0] * a[0] + a[1] * a[1]));
        spiralOffsets = list.toArray(new int[0][]);
        scanOffsetIndex = 0;
    }

    private static void scanChunk(LevelChunk chunk, long chunkKey, int playerY) {
        LevelChunkSection[] sections = chunk.getSections();
        int minSectionY = chunk.getMinSectionY();
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        int playerSec = (playerY >> 4) - minSectionY;

        // Scan sections closest to the player's vertical level first so nearby floors always show first
        Integer[] order = new Integer[sections.length];
        for (int i = 0; i < sections.length; i++) order[i] = i;
        java.util.Arrays.sort(order, Comparator.comparingInt(idx -> Math.abs(idx - playerSec)));

        List<FoundBlock> found = null;
        for (int sIdx : order) {
            LevelChunkSection section = sections[sIdx];
            if (section == null || section.hasOnlyAir()) continue;
            if (!section.maybeHas(SECTION_PREDICATE)) continue;

            int baseY = (minSectionY + sIdx) << 4;
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState state = section.getBlockState(x, y, z);
                        Integer rgb = matchedBlockColors.get(state.getBlock());
                        if (rgb != null) {
                            if (found == null) {
                                found = new ArrayList<>(8);
                            }
                            found.add(new FoundBlock(new BlockPos(baseX + x, baseY + y, baseZ + z), rgb));
                            if (found.size() >= 128) {
                                chunkMatches.put(chunkKey, found);
                                return;
                            }
                        }
                    }
                }
            }
        }

        if (found == null || found.isEmpty()) {
            chunkMatches.remove(chunkKey);
        } else {
            chunkMatches.put(chunkKey, found);
        }
    }

    private static void rebuildBlockColorTable(ClearTagsConfig cfg) {
        matchedBlockColors.clear();
        if (cfg.blockSearchTargets == null || cfg.blockSearchTargets.isEmpty()) return;

        for (Block block : BuiltInRegistries.BLOCK) {
            Identifier id = BuiltInRegistries.BLOCK.getKey(block);
            if (id == null) continue;
            String full = id.toString().toLowerCase(Locale.ROOT);
            String path = id.getPath().toLowerCase(Locale.ROOT);
            if (path.equals("air") || path.equals("cave_air") || path.equals("void_air")) continue;

            for (BlockSearchEntry entry : cfg.blockSearchTargets) {
                if (entry == null || !entry.enabled || entry.pattern == null || entry.pattern.isBlank()) continue;
                String pat = entry.pattern.trim().toLowerCase(Locale.ROOT);
                if (pat.startsWith("minecraft:")) {
                    pat = pat.substring("minecraft:".length());
                }
                String target = pat.contains(":") ? full : path;
                boolean match = pat.contains("*")
                    ? ClearTagsConfig.matchesWildcardPattern(target, pat)
                    : target.equals(pat);
                if (match) {
                    matchedBlockColors.put(block, entry.colorRgb & 0xFFFFFF);
                    break;
                }
            }
        }
    }

    public static void collectGizmos(Minecraft mc) {
        if (ClearTagsConfig.get().blockSearchMode != BlockSearchMode.NORMAL) return;
        if (mc == null || mc.level == null || visibleCache.isEmpty()) return;

        for (FoundBlock fb : visibleCache) {
            if (!matchedBlockColors.containsKey(mc.level.getBlockState(fb.pos).getBlock())) continue;
            int fillArgb = 0x3A000000 | (fb.rgb & 0xFFFFFF);
            AABB box = new AABB(fb.pos).inflate(0.004);
            Gizmos.cuboid(box, GizmoStyle.fill(fillArgb));
        }
    }

    public static void submitOutlines(
        Minecraft mc,
        PoseStack poseStack,
        SubmitNodeCollector collector,
        LevelRenderState levelRenderState
    ) {
        if (ClearTagsConfig.get().blockSearchMode != BlockSearchMode.NORMAL) return;
        if (mc == null || mc.level == null || visibleCache.isEmpty() || levelRenderState == null) return;

        Vec3 camPos = levelRenderState.cameraRenderState.pos;
        for (FoundBlock fb : visibleCache) {
            if (!matchedBlockColors.containsKey(mc.level.getBlockState(fb.pos).getBlock())) continue;
            int lineArgb = 0xE6000000 | (fb.rgb & 0xFFFFFF);
            poseStack.pushPose();
            poseStack.translate(fb.pos.getX() - camPos.x, fb.pos.getY() - camPos.y, fb.pos.getZ() - camPos.z);
            collector.submitShapeOutline(
                poseStack,
                Shapes.block(),
                RenderTypes.linesDepthBias(),
                lineArgb,
                2.0f,
                false
            );
            poseStack.popPose();
        }
    }

    public static void renderHudThroughWalls(GuiGraphicsExtractor graphics, Minecraft mc, Vec3 camPos, Matrix4f viewProj) {
        if (ClearTagsConfig.get().blockSearchMode != BlockSearchMode.XRAY) return;
        if (mc == null || mc.level == null || visibleCache.isEmpty()) return;

        GuiRenderState guiState = ((GuiGraphicsExtractorAccessor) graphics).cleartags$getGuiRenderState();
        int guiW = graphics.guiWidth();
        int guiH = graphics.guiHeight();
        float pxPerGuiX = (float) mc.getWindow().getWidth() / Math.max(1, guiW);
        float pxPerGuiY = (float) mc.getWindow().getHeight() / Math.max(1, guiH);

        // Iterate reverse (farthest to nearest since visibleCache is nearest-first)
        for (int i = visibleCache.size() - 1; i >= 0; i--) {
            FoundBlock fb = visibleCache.get(i);
            if (!matchedBlockColors.containsKey(mc.level.getBlockState(fb.pos).getBlock())) continue;
            int rgb = fb.rgb & 0xFFFFFF;
            int strokeArgb = 0xEE000000 | rgb;
            int fillArgb = 0x3A000000 | rgb;
            ItemEspRenderer.drawProjectedBox(
                guiState, new AABB(fb.pos).inflate(0.004), camPos, viewProj, guiW, guiH,
                pxPerGuiX, pxPerGuiY, 1.0f, strokeArgb, fillArgb
            );
        }
    }
}
