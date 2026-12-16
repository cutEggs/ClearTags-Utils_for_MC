package com.cleartags.client.render;

import com.cleartags.client.config.ClearTagsConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SpellParticleOption;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class ParticleBlockEspRenderer {
    private static final long TTL_NANOS = 2_000_000_000L; // 2.0s total lifetime without new particles
    private static final long HOLD_NANOS = 800_000_000L;  // 0.8s full opacity, then 1.2s smooth fade-out
    private static final long RECENT_PARTICLE_TTL_NANOS = 60_000_000_000L; // 60s memory for UI inspector
    private static final int MAX_TRACKED_BLOCKS = 512;
    private static final double MAX_RENDER_DIST_SQ = 48.0 * 48.0;
    private static final float OUTLINE_WIDTH = 2.5f;
    private static final int MAX_OUTLINE_ALPHA = 0xEE;
    private static final int MAX_FILL_ALPHA = 0x44;

    /**
     * Everyday action, combat, mob, and explosion particles ignored for both client and server sources.
     */
    private static final Set<ParticleType<?>> ALWAYS_IGNORED_PARTICLES = Set.of(
        // Block breaking / marker / mace dust pillars
        ParticleTypes.BLOCK_CRUMBLE,
        ParticleTypes.BLOCK_MARKER,
        ParticleTypes.DUST_PILLAR,
        ParticleTypes.DUST_PLUME,
        // Eating, item breaking, thrown projectiles
        ParticleTypes.ITEM,
        ParticleTypes.ITEM_SLIME,
        ParticleTypes.ITEM_COBWEB,
        ParticleTypes.ITEM_SNOWBALL,
        ParticleTypes.EGG_CRACK,
        // Fishing, rain, water splashes, bubbles, & open lava surface popping sparks
        ParticleTypes.FISHING,
        ParticleTypes.RAIN,
        ParticleTypes.SPLASH,
        ParticleTypes.BUBBLE,
        ParticleTypes.BUBBLE_POP,
        ParticleTypes.BUBBLE_COLUMN_UP,
        ParticleTypes.CURRENT_DOWN,
        ParticleTypes.LAVA,
        // Combat hit splashes, explosions, mob deaths/reactions
        ParticleTypes.DAMAGE_INDICATOR,
        ParticleTypes.SWEEP_ATTACK,
        ParticleTypes.EXPLOSION,
        ParticleTypes.EXPLOSION_EMITTER,
        ParticleTypes.GUST_EMITTER_LARGE,
        ParticleTypes.GUST_EMITTER_SMALL,
        ParticleTypes.SONIC_BOOM,
        ParticleTypes.SNEEZE,
        ParticleTypes.SPIT,
        ParticleTypes.ELDER_GUARDIAN,
        ParticleTypes.INFESTED,
        ParticleTypes.RAID_OMEN,
        ParticleTypes.TRIAL_OMEN,
        ParticleTypes.PAUSE_MOB_GROWTH,
        ParticleTypes.RESET_MOB_GROWTH,
        // Ambient biome leaves & rising campfire smoke columns
        ParticleTypes.CHERRY_LEAVES,
        ParticleTypes.PALE_OAK_LEAVES,
        ParticleTypes.RED_POPLAR_LEAVES,
        ParticleTypes.ORANGE_POPLAR_LEAVES,
        ParticleTypes.YELLOW_POPLAR_LEAVES,
        ParticleTypes.TINTED_LEAVES,
        ParticleTypes.CRIMSON_SPORE,
        ParticleTypes.WARPED_SPORE,
        ParticleTypes.CAMPFIRE_COSY_SMOKE,
        ParticleTypes.CAMPFIRE_SIGNAL_SMOKE
    );

    /**
     * Ignored when spawned purely client-side (walking/breaking BLOCK dust, rain, water/dolphin bubbles,
     * falling drops, falling sand, player potion bubbles, local crits, ambient spores),
     * but ALLOWED when sent via a server particle packet on a block (widely used by custom ore / plugin blocks!).
     */
    private static final Set<ParticleType<?>> CLIENT_ONLY_IGNORED_PARTICLES = Set.of(
        ParticleTypes.BLOCK,
        ParticleTypes.FALLING_DUST,
        ParticleTypes.UNDERWATER,
        ParticleTypes.DOLPHIN,
        ParticleTypes.NAUTILUS,
        ParticleTypes.SQUID_INK,
        ParticleTypes.GLOW_SQUID_INK,
        ParticleTypes.OMINOUS_SPAWNING,
        ParticleTypes.FALLING_WATER,
        ParticleTypes.FALLING_LAVA,
        ParticleTypes.LANDING_LAVA,
        ParticleTypes.FALLING_HONEY,
        ParticleTypes.LANDING_HONEY,
        ParticleTypes.FALLING_NECTAR,
        ParticleTypes.FALLING_OBSIDIAN_TEAR,
        ParticleTypes.LANDING_OBSIDIAN_TEAR,
        ParticleTypes.FALLING_DRIPSTONE_WATER,
        ParticleTypes.FALLING_DRIPSTONE_LAVA,
        ParticleTypes.FALLING_SPORE_BLOSSOM,
        ParticleTypes.CRIT,
        ParticleTypes.ENCHANTED_HIT,
        ParticleTypes.ENTITY_EFFECT,
        ParticleTypes.EFFECT,
        ParticleTypes.INSTANT_EFFECT,
        ParticleTypes.TOTEM_OF_UNDYING,
        ParticleTypes.HEART,
        ParticleTypes.ANGRY_VILLAGER,
        ParticleTypes.POOF,
        ParticleTypes.CLOUD,
        ParticleTypes.GUST,
        ParticleTypes.SMALL_GUST,
        ParticleTypes.FIREWORK,
        ParticleTypes.FLASH,
        ParticleTypes.SNOWFLAKE,
        ParticleTypes.FIREFLY,
        ParticleTypes.SPORE_BLOSSOM_AIR
    );

    /**
     * Server-sent particles that can also be spawned on living entities (combat crits, potion swirls,
     * fall-landing dust, mob hearts/poof). Ignored if packet origin falls inside a living entity's hitbox.
     */
    private static final Set<ParticleType<?>> ENTITY_PRONE_SERVER_PARTICLES = Set.of(
        ParticleTypes.BLOCK,
        ParticleTypes.CRIT,
        ParticleTypes.ENCHANTED_HIT,
        ParticleTypes.ENTITY_EFFECT,
        ParticleTypes.EFFECT,
        ParticleTypes.INSTANT_EFFECT,
        ParticleTypes.TOTEM_OF_UNDYING,
        ParticleTypes.HEART,
        ParticleTypes.ANGRY_VILLAGER,
        ParticleTypes.POOF,
        ParticleTypes.CLOUD,
        ParticleTypes.SQUID_INK,
        ParticleTypes.GLOW_SQUID_INK,
        ParticleTypes.GUST,
        ParticleTypes.SMALL_GUST
    );

    private static final Set<ParticleType<?>> DRIPPING_CEILING_PARTICLES = Set.of(
        ParticleTypes.DRIPPING_WATER,
        ParticleTypes.DRIPPING_LAVA,
        ParticleTypes.DRIPPING_HONEY,
        ParticleTypes.DRIPPING_OBSIDIAN_TEAR,
        ParticleTypes.DRIPPING_DRIPSTONE_WATER,
        ParticleTypes.DRIPPING_DRIPSTONE_LAVA
    );

    private static final ConcurrentHashMap<BlockPos, TrackedBlock> TRACKED_BLOCKS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, RecentParticle> RECENT_PARTICLES = new ConcurrentHashMap<>();
    private static volatile ClientLevel trackedLevel;
    private static boolean inServerParticlePacket = false;
    private static int ignoredClientParticleDepth = 0;

    private ParticleBlockEspRenderer() {}

    public static void clear() {
        TRACKED_BLOCKS.clear();
        trackedLevel = null;
    }

    public static void beginIgnoredClientParticle() {
        ignoredClientParticleDepth++;
    }

    public static void endIgnoredClientParticle() {
        if (ignoredClientParticleDepth > 0) {
            ignoredClientParticleDepth--;
        }
    }

    public static void beginServerParticlePacket(ClientboundLevelParticlesPacket packet) {
        inServerParticlePacket = true;
        if (packet != null) {
            handleParticle(packet.particle(), packet.x(), packet.y(), packet.z(), true);
        }
    }

    public static void endServerParticlePacket() {
        inServerParticlePacket = false;
    }

    /**
     * Called whenever a particle is created in {@link net.minecraft.client.particle.ParticleEngine}.
     * Skips Gaussian-scattered copies emitted while handling a server particle packet (already recorded at exact origin)
     * and secondary smoke emitted by flying LavaParticle sparks.
     */
    public static void onParticle(ParticleOptions options, double x, double y, double z) {
        if (inServerParticlePacket || ignoredClientParticleDepth > 0) return;
        handleParticle(options, x, y, z, false);
    }

    private static void handleParticle(ParticleOptions options, double x, double y, double z, boolean fromServerPacket) {
        if (options == null) return;
        ClearTagsConfig cfg = ClearTagsConfig.get();
        if (!cfg.particleBlockEsp) {
            if (!TRACKED_BLOCKS.isEmpty()) {
                TRACKED_BLOCKS.clear();
            }
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;

        if (trackedLevel != level) {
            TRACKED_BLOCKS.clear();
            RECENT_PARTICLES.clear();
            trackedLevel = level;
        }

        ParticleType<?> type = options.getType();
        Identifier particleId = BuiltInRegistries.PARTICLE_TYPE.getKey(type);
        int rgb = extractParticleRgb(options);
        long now = System.nanoTime();

        if (ALWAYS_IGNORED_PARTICLES.contains(type)) return;
        // Special case: server custom ores built on impossible waterlogged full blocks (e.g. double slab + waterlogged=true)
        // emit client-side UNDERWATER particles from WaterFluid#animateTick(). Allow UNDERWATER ONLY on those full blocks!
        boolean isWaterloggedCustomOreParticle = false;
        if (!fromServerPacket && CLIENT_ONLY_IGNORED_PARTICLES.contains(type)) {
            if (type == ParticleTypes.UNDERWATER) {
                BlockPos directPos = BlockPos.containing(x, y, z);
                if (isWaterloggedCustomFullBlock(level, directPos, level.getBlockState(directPos))) {
                    isWaterloggedCustomOreParticle = true;
                } else {
                    return;
                }
            } else {
                return;
            }
        }
        if (fromServerPacket && ENTITY_PRONE_SERVER_PARTICLES.contains(type) && isInsideLivingEntity(level, x, y, z)) {
            return;
        }

        BlockPos targetPos = isWaterloggedCustomOreParticle
            ? BlockPos.containing(x, y, z)
            : resolveTargetBlock(level, type, x, y, z, fromServerPacket);
        if (targetPos == null) {
            // Still record nearby server particle packets into inspector so unknown custom particles stay discoverable
            if (fromServerPacket && particleId != null && mc.player != null
                && mc.player.distanceToSqr(x, y, z) <= 256.0) {
                RECENT_PARTICLES.put(
                    particleId.getPath(),
                    new RecentParticle(particleId.getPath(), rgb, "air", true, now)
                );
            }
            return;
        }

        // Avoid ambient Nether Basalt Deltas ash unless it's actually on farmland or server-sent
        if (!fromServerPacket
            && (type == ParticleTypes.WHITE_ASH || type == ParticleTypes.ASH)
            && level.dimension() == Level.NETHER
            && !level.getBlockState(targetPos).is(Blocks.FARMLAND)) {
            return;
        }

        BlockState state = level.getBlockState(targetPos);
        if (!isHighlightableBlock(level, targetPos, state, fromServerPacket)) return;

        Identifier blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (particleId != null) {
            String blockPath = blockId != null ? blockId.getPath() : "";
            RECENT_PARTICLES.put(
                particleId.getPath(),
                new RecentParticle(particleId.getPath(), rgb, blockPath, fromServerPacket, now)
            );
            if (cfg.isParticleTypeBlacklisted(particleId.toString(), particleId.getPath(), fromServerPacket)) {
                return;
            }
        }

        if (blockId != null && cfg.isParticleBlockBlacklisted(blockId.toString(), blockId.getPath(), fromServerPacket)) {
            return;
        }

        if (TRACKED_BLOCKS.size() >= MAX_TRACKED_BLOCKS && !TRACKED_BLOCKS.containsKey(targetPos)) {
            pruneExpired(now);
            if (TRACKED_BLOCKS.size() >= MAX_TRACKED_BLOCKS) {
                return;
            }
        }

        BlockPos immutable = targetPos.immutable();
        TrackedBlock tracked = TRACKED_BLOCKS.computeIfAbsent(immutable, k -> new TrackedBlock());
        tracked.recordColor(rgb, fromServerPacket, now);
    }

    private static boolean isInsideLivingEntity(ClientLevel level, double x, double y, double z) {
        for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof LivingEntity && !entity.isRemoved()) {
                if (entity.getBoundingBox().inflate(0.45).contains(x, y, z)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Nullable
    private static BlockPos resolveTargetBlock(
        ClientLevel level,
        ParticleType<?> type,
        double x, double y, double z,
        boolean fromServerPacket
    ) {
        // 1. Dripping particles (water/lava/honey/crying obsidian) spawn just underneath the ceiling block.
        // For server packets (e.g. custom wall ores emitting dripping_water on a side face), fall through to face snap!
        if (DRIPPING_CEILING_PARTICLES.contains(type)) {
            BlockPos above = BlockPos.containing(x, y + 0.25, z);
            if (isHighlightableBlock(level, above, level.getBlockState(above), fromServerPacket)) {
                return above;
            }
            BlockPos direct = BlockPos.containing(x, y, z);
            if (isHighlightableBlock(level, direct, level.getBlockState(direct), fromServerPacket)) {
                return direct;
            }
            if (!fromServerPacket) {
                return null;
            }
        }

        BlockPos pos = BlockPos.containing(x, y, z);
        BlockState state = level.getBlockState(pos);

        // 2. Farmland & crops growing directly on farmland (e.g. server fertilizer particles)
        if (state.is(Blocks.FARMLAND)) {
            return pos;
        }
        BlockPos below = pos.below();
        if (level.getBlockState(below).is(Blocks.FARMLAND)) {
            return below;
        }

        // 3. Particle spawned directly inside a non-air, non-liquid block (e.g. custom ore center!)
        if (isHighlightableBlock(level, pos, state, fromServerPacket)) {
            return pos;
        }

        // 4. Particle spawned in air next to a block surface -> snap to the CLOSEST highlightable face
        boolean aboveFluid = !fromServerPacket && !level.getBlockState(below).getFluidState().isEmpty();
        double maxSnap = fromServerPacket ? 0.65 : 0.14;
        double maxBelowSnap = fromServerPacket ? 0.65 : 0.20;

        double fx = x - Math.floor(x);
        double fy = y - Math.floor(y);
        double fz = z - Math.floor(z);

        BlockPos bestPos = null;
        double bestDist = Double.MAX_VALUE;

        if (fy <= maxBelowSnap && isHighlightableBlock(level, below, level.getBlockState(below), fromServerPacket)) {
            bestPos = below;
            bestDist = fy;
        }
        BlockPos abovePos = pos.above();
        if ((1.0 - fy) <= maxSnap && (1.0 - fy) < bestDist && isHighlightableBlock(level, abovePos, level.getBlockState(abovePos), fromServerPacket)) {
            bestPos = abovePos;
            bestDist = 1.0 - fy;
        }
        if (!aboveFluid) {
            BlockPos west = pos.west();
            if (fx <= maxSnap && fx < bestDist && isHighlightableBlock(level, west, level.getBlockState(west), fromServerPacket)) {
                bestPos = west;
                bestDist = fx;
            }
            BlockPos east = pos.east();
            if ((1.0 - fx) <= maxSnap && (1.0 - fx) < bestDist && isHighlightableBlock(level, east, level.getBlockState(east), fromServerPacket)) {
                bestPos = east;
                bestDist = 1.0 - fx;
            }
            BlockPos north = pos.north();
            if (fz <= maxSnap && fz < bestDist && isHighlightableBlock(level, north, level.getBlockState(north), fromServerPacket)) {
                bestPos = north;
                bestDist = fz;
            }
            BlockPos south = pos.south();
            if ((1.0 - fz) <= maxSnap && (1.0 - fz) < bestDist && isHighlightableBlock(level, south, level.getBlockState(south), fromServerPacket)) {
                bestPos = south;
                bestDist = 1.0 - fz;
            }
        }

        return bestPos;
    }

    /**
     * In vanilla Minecraft, a full-collision block (like a double slab) can never be waterlogged.
     * Server plugins (ItemsAdder/Oraxen/Nexo) hijack waterlogged double-slab states for custom ores,
     * which causes WaterFluid#animateTick() to emit UNDERWATER particles inside them.
     */
    private static boolean isWaterloggedCustomFullBlock(ClientLevel level, BlockPos pos, BlockState state) {
        return !state.isAir()
            && !(state.getBlock() instanceof LiquidBlock)
            && !state.getFluidState().isEmpty()
            && state.isCollisionShapeFullBlock(level, pos);
    }

    private static boolean isHighlightableBlock(ClientLevel level, BlockPos pos, BlockState state, boolean fromServerPacket) {
        if (state.isAir()) return false;
        if (fromServerPacket) {
            return !(state.getBlock() instanceof LiquidBlock);
        }
        // For client-side particles: skip normal waterlogged stairs/slabs/fences,
        // but ALLOW impossible waterlogged full blocks (server custom ores!).
        return state.getFluidState().isEmpty() || isWaterloggedCustomFullBlock(level, pos, state);
    }

    public static int extractParticleRgb(ParticleOptions options) {
        if (options instanceof DustParticleOptions dust) {
            Vector3f c = dust.getColor();
            return rgbFromFloats(c.x(), c.y(), c.z());
        }
        if (options instanceof DustColorTransitionOptions trans) {
            Vector3f c = trans.getFromColor();
            return rgbFromFloats(c.x(), c.y(), c.z());
        }
        if (options instanceof ColorParticleOption colored) {
            return rgbFromFloats(colored.getRed(), colored.getGreen(), colored.getBlue());
        }
        if (options instanceof SpellParticleOption spell) {
            return rgbFromFloats(spell.getRed(), spell.getGreen(), spell.getBlue());
        }
        if (options instanceof BlockParticleOption blockOpt) {
            int mapCol = blockOpt.getState().getBlock().defaultMapColor().col;
            return mapCol != 0 ? (mapCol & 0xFFFFFF) : 0xFFFFFF;
        }

        ParticleType<?> type = options.getType();
        if (type == ParticleTypes.DRIPPING_WATER || type == ParticleTypes.DRIPPING_DRIPSTONE_WATER
            || type == ParticleTypes.FALLING_WATER || type == ParticleTypes.FALLING_DRIPSTONE_WATER
            || type == ParticleTypes.UNDERWATER || type == ParticleTypes.RAIN || type == ParticleTypes.SPLASH
            || type == ParticleTypes.DOLPHIN) {
            return 0x3388FF;
        }
        if (type == ParticleTypes.NAUTILUS || type == ParticleTypes.BUBBLE || type == ParticleTypes.BUBBLE_POP
            || type == ParticleTypes.BUBBLE_COLUMN_UP || type == ParticleTypes.CURRENT_DOWN) {
            return 0x55CCFF;
        }
        if (type == ParticleTypes.DRIPPING_LAVA || type == ParticleTypes.DRIPPING_DRIPSTONE_LAVA
            || type == ParticleTypes.FALLING_LAVA || type == ParticleTypes.FALLING_DRIPSTONE_LAVA
            || type == ParticleTypes.LANDING_LAVA) {
            return 0xFF5511;
        }
        if (type == ParticleTypes.DRIPPING_HONEY || type == ParticleTypes.FALLING_HONEY
            || type == ParticleTypes.LANDING_HONEY || type == ParticleTypes.FALLING_NECTAR) {
            return 0xFFCC22;
        }
        if (type == ParticleTypes.DRIPPING_OBSIDIAN_TEAR || type == ParticleTypes.FALLING_OBSIDIAN_TEAR
            || type == ParticleTypes.LANDING_OBSIDIAN_TEAR) {
            return 0x9933FF;
        }
        if (type == ParticleTypes.OMINOUS_SPAWNING || type == ParticleTypes.GLOW_SQUID_INK) {
            return 0x33EEFF;
        }
        if (type == ParticleTypes.HEART) {
            return 0xFF4477;
        }
        if (type == ParticleTypes.ANGRY_VILLAGER) {
            return 0xFF4433;
        }
        if (type == ParticleTypes.HAPPY_VILLAGER || type == ParticleTypes.COMPOSTER || type == ParticleTypes.SPORE_BLOSSOM_AIR) {
            return 0x4CFF4C;
        }
        if (type == ParticleTypes.TOTEM_OF_UNDYING) {
            return 0xAAFF44;
        }
        if (type == ParticleTypes.CRIT || type == ParticleTypes.FIREFLY) {
            return 0xFFEE66;
        }
        if (type == ParticleTypes.ENCHANTED_HIT) {
            return 0x55EEFF;
        }
        if (type == ParticleTypes.FLAME || type == ParticleTypes.SMALL_FLAME || type == ParticleTypes.TRIAL_SPAWNER_DETECTED_PLAYER) {
            return 0xFF8822;
        }
        if (type == ParticleTypes.SOUL_FIRE_FLAME || type == ParticleTypes.SOUL || type == ParticleTypes.SCULK_SOUL
            || type == ParticleTypes.SCULK_CHARGE_POP || type == ParticleTypes.TRIAL_SPAWNER_DETECTED_PLAYER_OMINOUS) {
            return 0x22EEFF;
        }
        if (type == ParticleTypes.COPPER_FIRE_FLAME) {
            return 0x44FF99;
        }
        if (type == ParticleTypes.ENCHANT || type == ParticleTypes.PORTAL || type == ParticleTypes.REVERSE_PORTAL
            || type == ParticleTypes.WITCH || type == ParticleTypes.DRAGON_BREATH) {
            return 0xB055FF;
        }
        if (type == ParticleTypes.WAX_ON) {
            return 0xFFAA33;
        }
        if (type == ParticleTypes.SCRAPE || type == ParticleTypes.ELECTRIC_SPARK || type == ParticleTypes.GLOW) {
            return 0x55FFEE;
        }
        if (type == ParticleTypes.NOTE) {
            return 0xFF55AA;
        }
        if (type == ParticleTypes.END_ROD || type == ParticleTypes.WAX_OFF || type == ParticleTypes.WHITE_ASH
            || type == ParticleTypes.WHITE_SMOKE || type == ParticleTypes.SNOWFLAKE || type == ParticleTypes.FIREWORK) {
            return 0xFFFFFF;
        }
        if (type == ParticleTypes.ASH || type == ParticleTypes.MYCELIUM || type == ParticleTypes.SMOKE
            || type == ParticleTypes.LARGE_SMOKE || type == ParticleTypes.POOF || type == ParticleTypes.CLOUD) {
            return 0xC8D0D8;
        }
        return 0xFFFFFF;
    }

    private static int rgbFromFloats(float r, float g, float b) {
        int ri = Math.max(0, Math.min(255, Math.round(r * 255.0f)));
        int gi = Math.max(0, Math.min(255, Math.round(g * 255.0f)));
        int bi = Math.max(0, Math.min(255, Math.round(b * 255.0f)));
        return (ri << 16) | (gi << 8) | bi;
    }

    /**
     * Returns recently detected particles near blocks (within the last 60s), newest first,
     * for display inside the Particle Blacklist visual reference picker.
     */
    public static List<RecentParticle> getRecentParticles() {
        long now = System.nanoTime();
        List<RecentParticle> list = new ArrayList<>();
        Iterator<Map.Entry<String, RecentParticle>> it = RECENT_PARTICLES.entrySet().iterator();
        while (it.hasNext()) {
            RecentParticle rp = it.next().getValue();
            if (now - rp.lastSeenNanos() > RECENT_PARTICLE_TTL_NANOS) {
                it.remove();
            } else {
                list.add(rp);
            }
        }
        list.sort(Comparator.comparingLong(RecentParticle::lastSeenNanos).reversed());
        return list;
    }

    public record RecentParticle(String particlePath, int rgb, String blockPath, boolean fromServer, long lastSeenNanos) {}

    public static void collectGizmos(Minecraft mc) {
        if (!isRenderReady(mc)) return;
        ClientLevel level = mc.level;
        Vec3 camPos = mc.gameRenderer.mainCamera().position();
        long now = System.nanoTime();
        ClearTagsConfig cfg = ClearTagsConfig.get();

        Iterator<Map.Entry<BlockPos, TrackedBlock>> it = TRACKED_BLOCKS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, TrackedBlock> entry = it.next();
            BlockPos pos = entry.getKey();
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || (state.getBlock() instanceof LiquidBlock)) {
                it.remove();
                continue;
            }

            Identifier blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            boolean blockClientBanned = blockId != null && cfg.isParticleBlockBlacklisted(blockId.toString(), blockId.getPath(), false);
            boolean blockServerBanned = blockId != null && cfg.isParticleBlockBlacklisted(blockId.toString(), blockId.getPath(), true);
            RenderSample sample = entry.getValue().sample(now, blockClientBanned, blockServerBanned);
            if (sample == null) {
                it.remove();
                continue;
            }

            if (camPos.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > MAX_RENDER_DIST_SQ) {
                continue;
            }

            int fillAlpha = Math.round(MAX_FILL_ALPHA * sample.fade());
            if (fillAlpha <= 1) continue;
            int fillColor = (fillAlpha << 24) | sample.rgb();
            GizmoStyle fillStyle = GizmoStyle.fill(fillColor);

            VoxelShape shape = state.getShape(level, pos);
            if (shape.isEmpty()) {
                Gizmos.cuboid(new AABB(pos).inflate(0.002), fillStyle);
            } else {
                for (AABB subBox : shape.toAabbs()) {
                    Gizmos.cuboid(subBox.move(pos).inflate(0.002), fillStyle);
                }
            }
        }
    }

    public static void submitOutlines(
        Minecraft mc,
        PoseStack poseStack,
        SubmitNodeCollector submitNodeCollector,
        LevelRenderState levelRenderState
    ) {
        if (!isRenderReady(mc)) return;
        if (levelRenderState == null || levelRenderState.cameraRenderState == null) return;

        ClientLevel level = mc.level;
        Vec3 camPos = levelRenderState.cameraRenderState.pos;
        long now = System.nanoTime();
        ClearTagsConfig cfg = ClearTagsConfig.get();

        Iterator<Map.Entry<BlockPos, TrackedBlock>> it = TRACKED_BLOCKS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, TrackedBlock> entry = it.next();
            BlockPos pos = entry.getKey();
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || (state.getBlock() instanceof LiquidBlock)) {
                it.remove();
                continue;
            }

            Identifier blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            boolean blockClientBanned = blockId != null && cfg.isParticleBlockBlacklisted(blockId.toString(), blockId.getPath(), false);
            boolean blockServerBanned = blockId != null && cfg.isParticleBlockBlacklisted(blockId.toString(), blockId.getPath(), true);
            RenderSample sample = entry.getValue().sample(now, blockClientBanned, blockServerBanned);
            if (sample == null) {
                it.remove();
                continue;
            }

            if (camPos.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > MAX_RENDER_DIST_SQ) {
                continue;
            }

            int outlineAlpha = Math.round(MAX_OUTLINE_ALPHA * sample.fade());
            if (outlineAlpha <= 2) continue;
            int strokeColor = (outlineAlpha << 24) | sample.rgb();

            VoxelShape shape = state.getShape(level, pos);
            if (shape.isEmpty()) {
                shape = Shapes.block();
            }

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
    }

    private static boolean isRenderReady(Minecraft mc) {
        if (mc == null || mc.level == null) {
            clear();
            return false;
        }
        if (!ClearTagsConfig.get().particleBlockEsp) {
            if (!TRACKED_BLOCKS.isEmpty()) {
                TRACKED_BLOCKS.clear();
            }
            return false;
        }
        if (trackedLevel != mc.level) {
            TRACKED_BLOCKS.clear();
            RECENT_PARTICLES.clear();
            trackedLevel = mc.level;
            return false;
        }
        return !TRACKED_BLOCKS.isEmpty();
    }

    private static void pruneExpired(long now) {
        TRACKED_BLOCKS.entrySet().removeIf(e -> e.getValue().sample(now, false, false) == null);
    }

    private record RenderSample(int rgb, float fade) {}

    private record ColorKey(int rgb, boolean fromServer) {}

    private static final class TrackedBlock {
        private final Map<ColorKey, Long> colorTimestamps = new HashMap<>(4);

        synchronized void recordColor(int rgb, boolean fromServer, long now) {
            ColorKey key = new ColorKey(rgb & 0xFFFFFF, fromServer);
            if (colorTimestamps.size() >= 8 && !colorTimestamps.containsKey(key)) {
                colorTimestamps.entrySet().removeIf(e -> now - e.getValue() >= TTL_NANOS);
            }
            colorTimestamps.put(key, now);
        }

        @Nullable
        synchronized RenderSample sample(long now, boolean clientBanned, boolean serverBanned) {
            if (colorTimestamps.isEmpty()) return null;

            long newest = Long.MIN_VALUE;
            int sumR = 0;
            int sumG = 0;
            int sumB = 0;
            int count = 0;

            Iterator<Map.Entry<ColorKey, Long>> it = colorTimestamps.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<ColorKey, Long> entry = it.next();
                long age = now - entry.getValue();
                if (age >= TTL_NANOS) {
                    it.remove();
                    continue;
                }
                ColorKey key = entry.getKey();
                if (key.fromServer() ? serverBanned : clientBanned) {
                    it.remove();
                    continue;
                }
                if (entry.getValue() > newest) {
                    newest = entry.getValue();
                }
                int c = key.rgb();
                sumR += (c >> 16) & 0xFF;
                sumG += (c >> 8) & 0xFF;
                sumB += c & 0xFF;
                count++;
            }

            if (count == 0) return null;

            long newestAge = Math.max(0L, now - newest);
            float fade;
            if (newestAge <= HOLD_NANOS) {
                fade = 1.0f;
            } else {
                fade = 1.0f - (float) (newestAge - HOLD_NANOS) / (float) (TTL_NANOS - HOLD_NANOS);
            }
            fade = Math.max(0.0f, Math.min(1.0f, fade));
            if (fade <= 0.005f) return null;

            int blendedRgb = ((sumR / count) << 16) | ((sumG / count) << 8) | (sumB / count);
            return new RenderSample(blendedRgb, fade);
        }
    }
}
