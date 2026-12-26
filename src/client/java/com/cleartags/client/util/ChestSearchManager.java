package com.cleartags.client.util;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.ChestAutoPruneMode;
import com.cleartags.client.config.ClearTagsConfig.ChestSearchScope;
import com.cleartags.client.mixin.GuiGraphicsExtractorAccessor;
import com.cleartags.client.render.ItemEspRenderer;
import com.cleartags.client.render.NametagHudRenderer;
import com.google.gson.reflect.TypeToken;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractFurnaceScreen;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CrafterScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2fStack;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Local client-side container memory & search engine:
 * - Remembers items inside containers you open (per world/server & dimension, persisted to config/cleartags/chests/).
 * - Matches live slots inside AbstractContainerScreen AND draws wall-piercing 3D highlight boxes over matching chests.
 */
public final class ChestSearchManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("cleartags");
    private static final Path CHESTS_DIR = ClearTagsConfig.getDataDir().resolve("chests");
    private static final int MAX_STORED_CONTAINERS = 1500;
    private static final long INTERACT_WINDOW_MS = 3000L;
    private static final long DISGUISED_INTERACT_WINDOW_MS = 1500L;
    private static final double MAX_RENDER_DIST_SQ = 96.0 * 96.0;
    // Require 4 consecutive 1-second checks (~4s) before pruning so delayed Anti-XRay reveal packets never wipe real chests
    private static final int PRUNE_CONFIRM_STRIKES = 4;

    private static String activeQuery = "";
    private static boolean exactMatchMode = false;
    private static String compiledQueryRaw = null;
    private static ChestSearchScope compiledQueryScope = null;
    private static boolean compiledQueryExact = false;
    private static ContainerSearchQuery compiledQuery = null;
    private static String loadedWorldKey = "";
    private static final Map<String, CachedContainer> containers = new LinkedHashMap<>();
    private static final Map<String, Integer> vanishedStrikes = new java.util.HashMap<>();
    private static boolean dirty = false;

    // Global per-world Ender Chest contents snapshot (shared across ALL Ender Chest blocks & /ec)
    private static List<CachedItem> enderChestItems = new ArrayList<>();
    private static boolean enderDirty = false;
    private static final List<BlockPos> nearbyEnderChests = new ArrayList<>();
    private static long lastEnderScanMs = 0L;

    // Last right-clicked container: for double chests, firstHalf = ChestType.RIGHT (slots 0..26), secondHalf = ChestType.LEFT (slots 27..53)
    private static BlockPos lastInteractFirstHalf = null;
    private static BlockPos lastInteractSecondHalf = null;
    private static boolean lastInteractWasEnderChest = false;
    private static String lastInteractDim = "";
    private static String lastInteractBlockName = "";
    private static long lastInteractMs = 0L;

    // Fallback for Anti-XRay / plugin-disguised containers (e.g. a real Barrel disguised client-side as Stone)
    private static BlockPos lastDisguisedPos = null;
    private static String lastDisguisedDim = "";
    private static long lastDisguisedMs = 0L;

    // Active screen's bound container (captured when screen first opens)
    private static AbstractContainerScreen<?> boundScreen = null;
    private static boolean boundIsEnderChest = false;
    private static BlockPos boundFirstHalf = null;
    private static BlockPos boundSecondHalf = null;
    private static String boundDim = "";
    private static String boundBlockName = "";
    private static int boundOpenTicks = 0;
    private static boolean boundHasSeenContent = false;

    private ChestSearchManager() {}

    public static final class CachedItem {
        public String id = "";
        public String name = "";
        public String searchText = "";
        public String loreText = null;
        public List<String> innerExactNames = null;
        public List<CachedItem> innerItems = null;
        public int count = 1;

        public CachedItem() {}

        public CachedItem(
            String id,
            String name,
            String searchText,
            @Nullable String loreText,
            @Nullable List<String> innerExactNames,
            @Nullable List<CachedItem> innerItems,
            int count
        ) {
            this.id = id;
            this.name = name;
            this.searchText = searchText;
            this.loreText = loreText;
            this.innerExactNames = innerExactNames;
            this.innerItems = innerItems;
            this.count = count;
        }
    }

    public static final class CachedContainer {
        public String dimension = "minecraft:overworld";
        public String blockName = "Chest";
        public int x, y, z;
        public boolean hasPartner = false;
        public int px, py, pz;
        public long updatedAt = 0L;
        public List<CachedItem> items = new ArrayList<>();

        public String key() {
            return dimension + "@" + x + "," + y + "," + z;
        }

        public AABB bounds() {
            if (!hasPartner) {
                return new AABB(x, y, z, x + 1.0, y + 1.0, z + 1.0);
            }
            return new AABB(
                Math.min(x, px), Math.min(y, py), Math.min(z, pz),
                Math.max(x, px) + 1.0, Math.max(y, py) + 1.0, Math.max(z, pz) + 1.0
            );
        }

        public Vec3 center() {
            return bounds().getCenter();
        }
    }

    public record SearchResult(CachedContainer container, int totalMatchingItems, List<String> matchedPreview, double distance, boolean enderChest) {}

    public static String getQuery() {
        return activeQuery;
    }

    public static void setQuery(String query) {
        activeQuery = query != null ? query : "";
    }

    public static void clearQuery() {
        activeQuery = "";
    }

    public static boolean hasActiveQuery() {
        return activeQuery != null && !activeQuery.isBlank();
    }

    /**
     * Returns true only when the active query compiles into at least one executable search clause
     * (so typing an incomplete prefix like `$D`, `$N`, `!`, or `"` does not black out all chest slots).
     */
    public static boolean hasExecutableQuery() {
        return hasActiveQuery() && !getCompiledQuery(activeQuery).isEmpty();
    }

    public static boolean isExactMatch() {
        return exactMatchMode;
    }

    public static boolean toggleExactMatch() {
        exactMatchMode = !exactMatchMode;
        return exactMatchMode;
    }

    public static ChestSearchScope getSearchScope() {
        ChestSearchScope scope = ClearTagsConfig.get().chestSearchScope;
        return scope != null ? scope : ChestSearchScope.ALL;
    }

    public static ChestSearchScope cycleSearchScope() {
        ClearTagsConfig cfg = ClearTagsConfig.get();
        ChestSearchScope next = getSearchScope().next();
        cfg.chestSearchScope = next;
        ClearTagsConfig.save();
        return next;
    }

    public static int getCachedCount() {
        return containers.size() + (enderChestItems.isEmpty() ? 0 : 1);
    }

    public static void clearWorldCache(Minecraft mc) {
        ensureLoadedForWorld(mc);
        containers.clear();
        vanishedStrikes.clear();
        enderChestItems.clear();
        nearbyEnderChests.clear();
        dirty = true;
        enderDirty = true;
        saveIfDirty();
    }

    public static void onClientTick(Minecraft mc) {
        if (mc == null || mc.level == null || mc.player == null) {
            saveIfDirty();
            boundScreen = null;
            boundIsEnderChest = false;
            boundFirstHalf = null;
            boundSecondHalf = null;
            boundOpenTicks = 0;
            boundHasSeenContent = false;
            lastInteractFirstHalf = null;
            lastInteractSecondHalf = null;
            lastInteractWasEnderChest = false;
            lastDisguisedPos = null;
            nearbyEnderChests.clear();
            return;
        }
        ensureLoadedForWorld(mc);

        // If a container screen is currently open and bound to a world container or Ender Chest, keep its snapshot synced
        if (mc.gui.screen() instanceof AbstractContainerScreen<?> screen) {
            if (screen != boundScreen) {
                tryBindScreen(mc, screen);
            }
            if (screen == boundScreen && (boundIsEnderChest || boundFirstHalf != null)) {
                boundOpenTicks++;
                // Snapshot every tick for the first 15 ticks (covers multiplayer packet latency) and every 5 ticks after
                if (boundOpenTicks <= 15 || mc.player.tickCount % 5 == 0) {
                    snapshotBoundScreen(mc, screen);
                }
            }
        } else if (boundScreen != null) {
            boundScreen = null;
            boundIsEnderChest = false;
            boundFirstHalf = null;
            boundSecondHalf = null;
            boundOpenTicks = 0;
            boundHasSeenContent = false;
            saveIfDirty();
        }

        // Auto-prune vanished containers according to selected ChestAutoPruneMode (~1x/sec)
        ClearTagsConfig cfg = ClearTagsConfig.get();
        if (cfg.chestSearchEnabled && cfg.chestAutoPruneMode != ChestAutoPruneMode.OFF && mc.player.tickCount % 20 == 0) {
            pruneVanishedContainers(mc, cfg.chestAutoPruneMode);
        }

        // Refresh nearby Ender Chest block entities (~2x/sec) only when Show Ender Chest is active & query matches EC
        if (cfg.chestSearchEnabled && cfg.chestShowEnderChest && hasActiveQuery()
            && !enderChestItems.isEmpty() && mc.player.tickCount % 10 == 0) {
            if (collectMatchesFromList(enderChestItems, activeQuery, null) > 0) {
                refreshNearbyEnderChests(mc);
            } else if (!nearbyEnderChests.isEmpty()) {
                nearbyEnderChests.clear();
            }
        } else if ((!cfg.chestSearchEnabled || !cfg.chestShowEnderChest || !hasActiveQuery()) && !nearbyEnderChests.isEmpty()) {
            nearbyEnderChests.clear();
        }
    }

    private static void pruneVanishedContainers(Minecraft mc, ChestAutoPruneMode mode) {
        if (mc == null || mc.level == null || mc.player == null || containers.isEmpty() || mode == ChestAutoPruneMode.OFF) return;
        String dim = mc.level.dimension().identifier().toString();
        Vec3 eyePos = mc.player.getEyePosition();
        Vec3 lookVec = mc.player.getViewVector(1.0f);
        boolean removedAny = false;

        Iterator<Map.Entry<String, CachedContainer>> it = containers.entrySet().iterator();
        while (it.hasNext()) {
            CachedContainer c = it.next().getValue();
            if (c == null || !dim.equals(c.dimension)) continue;

            String key = c.key();
            boolean looksVanished = shouldPrunePosition(mc, mode, eyePos, lookVec, c.x, c.y, c.z)
                || (c.hasPartner && shouldPrunePosition(mc, mode, eyePos, lookVec, c.px, c.py, c.pz));

            if (looksVanished) {
                int strikes = vanishedStrikes.getOrDefault(key, 0) + 1;
                if (strikes >= PRUNE_CONFIRM_STRIKES) {
                    it.remove();
                    vanishedStrikes.remove(key);
                    removedAny = true;
                } else {
                    vanishedStrikes.put(key, strikes);
                }
            } else {
                // Reset immediately once Anti-XRay reveals the real container or player moves away
                vanishedStrikes.remove(key);
            }
        }

        if (removedAny) {
            dirty = true;
            saveIfDirty();
        }
    }

    /**
     * Anti-XRay safe container pruning:
     * - IN_SIGHT: only prunes when within 16m, in front of camera FOV, AND an unobstructed visual raycast reaches the block directly.
     *   Immune even to extreme line-of-sight / frustum Anti-XRay plugins!
     * - DISTANCE: prunes within user-configured chestAutoPruneRange (4..128m) if air/non-solid, or replaced by an exposed solid block.
     */
    private static boolean shouldPrunePosition(
        Minecraft mc,
        ChestAutoPruneMode mode,
        Vec3 eyePos,
        Vec3 lookVec,
        int x, int y, int z
    ) {
        double tx = x + 0.5;
        double ty = y + 0.5;
        double tz = z + 0.5;
        double dx = tx - eyePos.x;
        double dy = ty - eyePos.y;
        double dz = tz - eyePos.z;
        double distSq = dx * dx + dy * dy + dz * dz;

        double maxRange = switch (mode) {
            case IN_SIGHT -> ClearTagsConfig.get().chestAutoPruneSightRange;
            case DISTANCE -> ClearTagsConfig.get().chestAutoPruneRange;
            case OFF -> 0.0;
        };
        if (distSq > maxRange * maxRange) {
            return false;
        }
        if (mc.level.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false) == null) {
            return false;
        }

        BlockPos pos = new BlockPos(x, y, z);
        BlockState state = mc.level.getBlockState(pos);
        if (isTrackableContainerBlock(state)) {
            return false;
        }

        if (mode == ChestAutoPruneMode.IN_SIGHT) {
            // Must be in front of camera (not behind player's back)
            double dist = Math.sqrt(Math.max(1e-6, distSq));
            double dot = (dx * lookVec.x + dy * lookVec.y + dz * lookVec.z) / dist;
            if (dot < 0.25) {
                return false;
            }
            // Visual raycast from player's eyes to block center must NOT be blocked by any wall in between
            BlockHitResult hit = mc.level.clip(new ClipContext(
                eyePos,
                new Vec3(tx, ty, tz),
                ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE,
                mc.player
            ));
            return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(pos);
        }

        // DISTANCE mode: air / non-solid is never Anti-XRay fake stone
        if (state.isAir() || !state.isSolidRender()) {
            return true;
        }
        // Replaced by a solid block: only prune if at least one adjacent face is exposed (not buried)
        for (Direction dir : Direction.values()) {
            if (!mc.level.getBlockState(pos.relative(dir)).isSolidRender()) {
                return true;
            }
        }
        return false;
    }

    public static void onUseBlock(Minecraft mc, BlockPos pos) {
        if (mc == null || mc.level == null || pos == null || !ClearTagsConfig.get().chestSearchEnabled) return;
        BlockState state = mc.level.getBlockState(pos);

        // Track physical Ender Chest clicks so even plugin-renamed Ender Chests update global EC memory
        if (state.getBlock() instanceof EnderChestBlock) {
            lastInteractWasEnderChest = true;
            lastInteractFirstHalf = null;
            lastInteractSecondHalf = null;
            lastDisguisedPos = null;
            lastInteractMs = System.currentTimeMillis();
            return;
        }
        lastInteractWasEnderChest = false;

        // Support server sign/banner click-through plugins (clicking a sign mounted on a barrel/chest)
        if (!isTrackableContainerBlock(state)) {
            BlockPos behind = resolveAttachedContainerBehind(state, pos);
            if (behind != null) {
                pos = behind;
                state = mc.level.getBlockState(pos);
                if (state.getBlock() instanceof EnderChestBlock) {
                    lastInteractWasEnderChest = true;
                    lastInteractFirstHalf = null;
                    lastInteractSecondHalf = null;
                    lastDisguisedPos = null;
                    lastInteractMs = System.currentTimeMillis();
                    return;
                }
            }
            if (!isTrackableContainerBlock(state)) {
                // Record solid opaque blocks as a short-lived Anti-XRay disguised container candidate
                if (ClearTagsConfig.get().chestAntiFakeContainers && state.isSolidRender()) {
                    lastInteractFirstHalf = null;
                    lastInteractSecondHalf = null;
                    lastDisguisedPos = pos.immutable();
                    lastDisguisedDim = mc.level.dimension().identifier().toString();
                    lastDisguisedMs = System.currentTimeMillis();
                }
                return;
            }
        }

        lastDisguisedPos = null;
        BlockPos firstHalf = pos.immutable();
        BlockPos secondHalf = null;
        if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE)) {
            ChestType type = state.getValue(ChestBlock.TYPE);
            if (type != ChestType.SINGLE) {
                Direction connected = ChestBlock.getConnectedDirection(state);
                BlockPos other = pos.relative(connected).immutable();
                // Vanilla ChestBlock.getBlockType: RIGHT = FIRST (slots 0..26), LEFT = SECOND (slots 27..53)
                if (type == ChestType.RIGHT) {
                    firstHalf = pos.immutable();
                    secondHalf = other;
                } else {
                    firstHalf = other;
                    secondHalf = pos.immutable();
                }
            }
        }

        lastInteractFirstHalf = firstHalf;
        lastInteractSecondHalf = secondHalf;
        lastInteractDim = mc.level.dimension().identifier().toString();
        lastInteractBlockName = state.getBlock().getName().getString();
        lastInteractMs = System.currentTimeMillis();
    }

    @Nullable
    private static BlockPos resolveAttachedContainerBehind(BlockState state, BlockPos pos) {
        Block b = state.getBlock();
        if (b instanceof WallSignBlock && state.hasProperty(WallSignBlock.FACING)) {
            return pos.relative(state.getValue(WallSignBlock.FACING).getOpposite());
        }
        if (b instanceof WallBannerBlock && state.hasProperty(WallBannerBlock.FACING)) {
            return pos.relative(state.getValue(WallBannerBlock.FACING).getOpposite());
        }
        return null;
    }

    public static void onContainerScreenOpened(Minecraft mc, AbstractContainerScreen<?> screen) {
        if (mc == null || screen == null) return;
        ensureLoadedForWorld(mc);
        if (screen != boundScreen) {
            tryBindScreen(mc, screen);
        }
    }

    public static void onBlockBroken(Minecraft mc, BlockPos pos) {
        if (mc == null || mc.level == null || pos == null) return;
        ensureLoadedForWorld(mc);
        String dim = mc.level.dimension().identifier().toString();
        // Removes ONLY the broken block's exact entry; if one half of a double chest is broken,
        // the surviving half's independent 27-slot entry remains 100% accurate!
        boolean removed = containers.values().removeIf(c -> {
            boolean match = dim.equals(c.dimension)
                && ((c.x == pos.getX() && c.y == pos.getY() && c.z == pos.getZ())
                    || (c.hasPartner && c.px == pos.getX() && c.py == pos.getY() && c.pz == pos.getZ()));
            if (match) {
                vanishedStrikes.remove(c.key());
            }
            return match;
        });
        if (removed) {
            dirty = true;
            saveIfDirty();
        }
    }

    public static void onContainerScreenClosed(Minecraft mc, AbstractContainerScreen<?> screen) {
        lastDisguisedPos = null;
        if (screen == boundScreen && (boundIsEnderChest || boundFirstHalf != null)) {
            snapshotBoundScreen(mc, screen);
            boundScreen = null;
            boundIsEnderChest = false;
            boundFirstHalf = null;
            boundSecondHalf = null;
            boundOpenTicks = 0;
            boundHasSeenContent = false;
            saveIfDirty();
        }
    }

    private static boolean isStorageScreen(AbstractContainerScreen<?> screen) {
        return screen instanceof ContainerScreen
            || screen instanceof ShulkerBoxScreen
            || screen instanceof HopperScreen
            || screen instanceof DispenserScreen
            || screen instanceof CrafterScreen
            || screen instanceof AbstractFurnaceScreen<?>
            || screen instanceof BrewingStandScreen;
    }

    private static void tryBindScreen(Minecraft mc, AbstractContainerScreen<?> screen) {
        boundScreen = null;
        boundIsEnderChest = false;
        boundFirstHalf = null;
        boundSecondHalf = null;
        boundOpenTicks = 0;
        boundHasSeenContent = false;

        ClearTagsConfig cfg = ClearTagsConfig.get();
        if (!cfg.chestSearchEnabled || mc.level == null || mc.player == null) return;
        // Ignore non-storage screens (player inventory, creative, crafting, anvil, villager, etc.) without wiping pending click
        if (!isStorageScreen(screen)) return;

        long now = System.currentTimeMillis();
        // Global Ender Chest snapshot (opened via /ec command OR physical Ender Chest block — never bound to a single world coord!)
        boolean isEnderScreen = isEnderChestTitle(screen.getTitle())
            || (lastInteractWasEnderChest && screen instanceof ContainerScreen && now - lastInteractMs <= INTERACT_WINDOW_MS);
        if (isEnderScreen) {
            lastInteractWasEnderChest = false;
            lastInteractFirstHalf = null;
            lastInteractSecondHalf = null;
            lastDisguisedPos = null;
            boundScreen = screen;
            boundIsEnderChest = true;
            boundOpenTicks = 0;
            boundHasSeenContent = false;
            snapshotBoundScreen(mc, screen);
            return;
        }

        AbstractContainerMenu menu = screen.getMenu();
        if (menu == null) return;
        int externalSlots = 0;
        Container playerInv = mc.player.getInventory();
        for (Slot slot : menu.slots) {
            if (slot != null && slot.container != playerInv) {
                externalSlots++;
            }
        }
        if (externalSlots <= 0) return;

        String currentDim = mc.level.dimension().identifier().toString();

        // Path 1: Normal real container click (visible chest/barrel/shulker or sign/banner/itemframe click-through)
        if (lastInteractFirstHalf != null && now - lastInteractMs <= INTERACT_WINDOW_MS) {
            BlockPos clickedPos = lastInteractFirstHalf;
            BlockPos clickedSecond = lastInteractSecondHalf;
            lastInteractFirstHalf = null;
            lastInteractSecondHalf = null;
            lastDisguisedPos = null;

            if (mc.player.position().distanceToSqr(clickedPos.getX() + 0.5, clickedPos.getY() + 0.5, clickedPos.getZ() + 0.5) > 7.5 * 7.5) {
                return;
            }
            if (!currentDim.equals(lastInteractDim)) {
                return;
            }

            // Only split double-chest slots (0..26 / 27..53) when menu actually has 54 external slots
            BlockPos effectiveSecond = (clickedSecond != null && externalSlots >= 54) ? clickedSecond : null;
            bindToPositions(mc, screen, clickedPos, effectiveSecond, lastInteractDim, lastInteractBlockName);
            return;
        }

        // Path 2: Anti Plugins Fake Containers (protocol-level verification for Anti-XRay disguised containers)
        if (!cfg.chestAntiFakeContainers || lastDisguisedPos == null) return;
        if (now - lastDisguisedMs > DISGUISED_INTERACT_WINDOW_MS) {
            lastDisguisedPos = null;
            return;
        }
        if (!currentDim.equals(lastDisguisedDim)) return;
        if (mc.player.position().distanceToSqr(lastDisguisedPos.getX() + 0.5, lastDisguisedPos.getY() + 0.5, lastDisguisedPos.getZ() + 0.5) > 7.5 * 7.5) {
            return;
        }

        BlockPos candidate = lastDisguisedPos;
        BlockState nowState = mc.level.getBlockState(candidate);

        // Rule 1: The server revealed the disguised block into a real container right as/after we clicked it!
        if (isTrackableContainerBlock(nowState)) {
            BlockPos firstHalf = candidate;
            BlockPos secondHalf = null;
            if (nowState.getBlock() instanceof ChestBlock && nowState.hasProperty(ChestBlock.TYPE)) {
                ChestType type = nowState.getValue(ChestBlock.TYPE);
                if (type != ChestType.SINGLE) {
                    Direction connected = ChestBlock.getConnectedDirection(nowState);
                    BlockPos other = candidate.relative(connected).immutable();
                    if (type == ChestType.RIGHT) {
                        firstHalf = candidate;
                        secondHalf = other;
                    } else {
                        firstHalf = other;
                        secondHalf = candidate;
                    }
                }
            }
            lastDisguisedPos = null;
            BlockPos effectiveSecond = (secondHalf != null && externalSlots >= 54) ? secondHalf : null;
            bindToPositions(mc, screen, firstHalf, effectiveSecond, currentDim, nowState.getBlock().getName().getString());
            return;
        }

        // Rule 2: Dedicated non-generic storage screens (Shulker / Furnace / Hopper / Brewing / Dispenser / Crafter)
        // Plugin compass/shop GUIs practically never use these menu types.
        if (!(screen instanceof ContainerScreen)) {
            lastDisguisedPos = null;
            String titleStr = screen.getTitle() != null ? screen.getTitle().getString() : "Container";
            bindToPositions(mc, screen, candidate, null, currentDim, titleStr);
            return;
        }

        // Rule 3: Generic 27/54-slot ContainerScreen whose title is a genuine vanilla TranslatableContents key
        // ("container.barrel", "container.chest", "container.chestDouble") — rejects plugin literal menus & ender chests!
        if ((externalSlots == 27 || externalSlots == 54) && isVanillaStorageTranslationTitle(screen.getTitle())) {
            lastDisguisedPos = null;
            String titleStr = screen.getTitle().getString();
            bindToPositions(mc, screen, candidate, null, currentDim, titleStr);
        }
    }

    private static void bindToPositions(
        Minecraft mc,
        AbstractContainerScreen<?> screen,
        BlockPos firstHalf,
        @Nullable BlockPos secondHalf,
        String dim,
        String blockName
    ) {
        boundScreen = screen;
        boundFirstHalf = firstHalf;
        boundSecondHalf = secondHalf;
        boundDim = dim;
        boundBlockName = blockName;
        boundOpenTicks = 0;
        boundHasSeenContent = false;
        snapshotBoundScreen(mc, screen);
    }

    private static boolean isEnderChestTitle(@Nullable Component title) {
        if (title == null) return false;
        return title.getContents() instanceof TranslatableContents tc
            && "container.enderchest".equals(tc.getKey());
    }

    private static boolean isVanillaStorageTranslationTitle(@Nullable Component title) {
        if (title == null) return false;
        if (title.getContents() instanceof TranslatableContents tc) {
            String key = tc.getKey();
            return "container.barrel".equals(key)
                || "container.chest".equals(key)
                || "container.chestDouble".equals(key);
        }
        return false;
    }

    private static void snapshotBoundScreen(Minecraft mc, AbstractContainerScreen<?> screen) {
        if (mc == null || mc.player == null || (!boundIsEnderChest && boundFirstHalf == null)) return;
        AbstractContainerMenu menu = screen.getMenu();
        if (menu == null) return;

        Container playerInv = mc.player.getInventory();
        boolean splitDoubleChest = (!boundIsEnderChest && boundSecondHalf != null);
        List<CachedItem> firstItems = new ArrayList<>();
        List<CachedItem> secondItems = splitDoubleChest ? new ArrayList<>() : null;

        for (Slot slot : menu.slots) {
            if (slot == null || slot.container == playerInv) continue;
            ItemStack stack = slot.getItem();
            if (stack == null || stack.isEmpty()) continue;
            CachedItem ci = buildCachedItem(stack, true);

            if (splitDoubleChest && slot.getContainerSlot() >= 27) {
                secondItems.add(ci);
            } else {
                firstItems.add(ci);
            }
        }

        if (boundIsEnderChest) {
            if (!firstItems.isEmpty()) {
                boundHasSeenContent = true;
            } else if (!boundHasSeenContent && boundOpenTicks < 10 && !enderChestItems.isEmpty()) {
                return;
            }
            enderChestItems = firstItems;
            enderDirty = true;
            return;
        }

        boolean anyItemsNow = !firstItems.isEmpty() || (secondItems != null && !secondItems.isEmpty());
        if (anyItemsNow) {
            boundHasSeenContent = true;
        } else if (!boundHasSeenContent && boundOpenTicks < 10) {
            // High-ping protection: on multiplayer Tick 0..9 before ClientboundContainerSetContentPacket arrives,
            // slots appear empty; never wipe a previously remembered non-empty chest until content arrives or 0.5s passes!
            boolean hadCachedItems = hasNonEmptyCachedEntry(boundDim, boundFirstHalf)
                || (splitDoubleChest && hasNonEmptyCachedEntry(boundDim, boundSecondHalf));
            if (hadCachedItems) {
                return;
            }
        }

        String name = (boundBlockName != null && !boundBlockName.isBlank()) ? boundBlockName : "Chest";
        long now = System.currentTimeMillis();

        putSingleBlockContainer(boundDim, name, boundFirstHalf, firstItems, now);
        if (splitDoubleChest) {
            putSingleBlockContainer(boundDim, name, boundSecondHalf, secondItems, now);
        }

        while (containers.size() > MAX_STORED_CONTAINERS) {
            String oldestKey = containers.keySet().iterator().next();
            containers.remove(oldestKey);
        }
        dirty = true;
    }

    private static boolean hasNonEmptyCachedEntry(String dim, @Nullable BlockPos pos) {
        if (dim == null || pos == null) return false;
        CachedContainer existing = containers.get(dim + "@" + pos.getX() + "," + pos.getY() + "," + pos.getZ());
        return existing != null && existing.items != null && !existing.items.isEmpty();
    }

    private static void putSingleBlockContainer(String dim, String blockName, BlockPos pos, List<CachedItem> items, long now) {
        CachedContainer entry = new CachedContainer();
        entry.dimension = dim;
        entry.blockName = blockName;
        entry.x = pos.getX();
        entry.y = pos.getY();
        entry.z = pos.getZ();
        entry.hasPartner = false;
        entry.updatedAt = now;
        entry.items = items;

        String key = entry.key();
        containers.remove(key);
        containers.put(key, entry);
    }

    private static ContainerSearchQuery getCompiledQuery(String query) {
        ChestSearchScope scope = getSearchScope();
        if (compiledQuery != null
            && query.equals(compiledQueryRaw)
            && scope == compiledQueryScope
            && exactMatchMode == compiledQueryExact) {
            return compiledQuery;
        }
        compiledQueryRaw = query;
        compiledQueryScope = scope;
        compiledQueryExact = exactMatchMode;
        compiledQuery = ContainerSearchQuery.compile(query, scope, exactMatchMode);
        return compiledQuery;
    }

    private static CachedItem buildCachedItem(ItemStack stack, boolean includeInner) {
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String idPath = id != null ? id.getPath() : "";
        String displayName = stack.getHoverName().getString();
        String searchBlob = buildSingleItemNameBlob(stack);
        String descBlob = buildSingleItemDescBlob(stack);
        List<CachedItem> innerItems = includeInner ? collectInnerCachedItems(stack) : null;
        return new CachedItem(idPath, displayName, searchBlob, descBlob, null, innerItems, stack.getCount());
    }

    @Nullable
    private static List<CachedItem> collectInnerCachedItems(ItemStack stack) {
        List<CachedItem> list = null;
        ItemContainerContents container = stack.get(DataComponents.CONTAINER);
        if (container != null) {
            NonNullList<ItemStack> inner = NonNullList.withSize(27, ItemStack.EMPTY);
            container.copyInto(inner);
            for (ItemStack sub : inner) {
                if (sub != null && !sub.isEmpty()) {
                    if (list == null) list = new ArrayList<>();
                    list.add(buildCachedItem(sub, false));
                }
            }
        }
        BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null && !bundle.isEmpty()) {
            List<ItemStack> bundleItems = bundle.itemCopies().toList();
            for (ItemStack sub : bundleItems) {
                if (sub != null && !sub.isEmpty()) {
                    if (list == null) list = new ArrayList<>();
                    list.add(buildCachedItem(sub, false));
                }
            }
        }
        return list;
    }

    public static boolean matchesItemStack(ItemStack stack, String query) {
        if (stack == null || stack.isEmpty() || query == null || query.isBlank()) return false;
        ContainerSearchQuery compiled = getCompiledQuery(query);
        if (compiled.isEmpty()) return false;

        if (matchesSingleItemStack(stack, compiled)) {
            return true;
        }

        // Per-item evaluation inside Shulker Boxes so `gold sword && $D fire aspect` never cross-matches two different items
        ItemContainerContents container = stack.get(DataComponents.CONTAINER);
        if (container != null) {
            NonNullList<ItemStack> inner = NonNullList.withSize(27, ItemStack.EMPTY);
            container.copyInto(inner);
            for (ItemStack sub : inner) {
                if (sub != null && !sub.isEmpty() && matchesSingleItemStack(sub, compiled)) {
                    return true;
                }
            }
        }

        // Also check inside Bundles per-item
        BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null && !bundle.isEmpty()) {
            for (ItemStack sub : bundle.itemCopies().toList()) {
                if (sub != null && !sub.isEmpty() && matchesSingleItemStack(sub, compiled)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matchesSingleItemStack(ItemStack stack, ContainerSearchQuery compiled) {
        String cleanName = net.minecraft.ChatFormatting.stripFormatting(stack.getHoverName().getString());
        String exactNameLower = (cleanName != null && !cleanName.isBlank()) ? cleanName.trim().toLowerCase(Locale.ROOT) : null;
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String idLower = id != null ? id.getPath().toLowerCase(Locale.ROOT) : null;
        String nameBlob = buildSingleItemNameBlob(stack);
        String descBlob = compiled.needsDesc() ? buildSingleItemDescBlob(stack) : null;
        return compiled.matchesItem(exactNameLower, idLower, nameBlob, descBlob, null);
    }

    private static boolean matchesCachedItem(CachedItem item, String query) {
        if (item == null || query == null || query.isBlank()) return false;
        ContainerSearchQuery compiled = getCompiledQuery(query);
        if (compiled.isEmpty()) return false;

        if (matchesSingleCachedItem(item, compiled, item.innerItems == null ? item.innerExactNames : null)) {
            return true;
        }
        if (item.innerItems != null) {
            for (CachedItem sub : item.innerItems) {
                if (sub != null && matchesSingleCachedItem(sub, compiled, null)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matchesSingleCachedItem(
        CachedItem item,
        ContainerSearchQuery compiled,
        @Nullable List<String> legacyInnerExactNames
    ) {
        String cleanName = item.name != null ? net.minecraft.ChatFormatting.stripFormatting(item.name) : null;
        String exactNameLower = (cleanName != null && !cleanName.isBlank()) ? cleanName.trim().toLowerCase(Locale.ROOT) : null;
        String idLower = (item.id != null && !item.id.isEmpty()) ? item.id.toLowerCase(Locale.ROOT) : null;
        return compiled.matchesItem(exactNameLower, idLower, item.searchText, item.loreText, legacyInnerExactNames);
    }

    /**
     * Builds the newline-delimited Tooltip Description blob (Lore lines + Enchantments with Roman/Arabic dual indexing)
     * for a single item (excluding nested container items, which are evaluated per-item).
     */
    @Nullable
    public static String buildSingleItemDescBlob(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        StringBuilder sb = new StringBuilder();
        appendLoreLines(stack.get(DataComponents.LORE), sb);
        appendDescEnchantments(stack.get(DataComponents.ENCHANTMENTS), sb);
        appendDescEnchantments(stack.get(DataComponents.STORED_ENCHANTMENTS), sb);
        return sb.isEmpty() ? null : sb.toString();
    }

    private static void appendLoreLines(@Nullable ItemLore lore, StringBuilder sb) {
        if (lore == null || lore.lines().isEmpty()) return;
        for (Component line : lore.lines()) {
            if (line != null) {
                appendDescLine(line.getString(), sb);
            }
        }
    }

    private static void appendDescEnchantments(@Nullable ItemEnchantments enchants, StringBuilder sb) {
        if (enchants == null || enchants.isEmpty()) return;
        Set<String> seen = new HashSet<>();
        for (Holder<Enchantment> holder : enchants.keySet()) {
            int lvl = enchants.getLevel(holder);
            String roman = ContainerSearchQuery.toRomanLower(lvl);
            String fullLine = normalizeDescLine(Enchantment.getFullname(holder, lvl).getString());
            String baseLine = normalizeDescLine(holder.value().description().getString());
            appendUniqueDescLine(fullLine, seen, sb);
            appendUniqueDescLine(baseLine, seen, sb);
            if (baseLine != null) {
                appendUniqueDescLine(baseLine + " " + lvl, seen, sb);
                if (roman != null) {
                    appendUniqueDescLine(baseLine + " " + roman, seen, sb);
                }
            }
            holder.unwrapKey().ifPresent(key -> {
                String path = key.identifier().getPath().toLowerCase(Locale.ROOT);
                appendUniqueDescLine(path, seen, sb);
                appendUniqueDescLine(path + " " + lvl, seen, sb);
                if (roman != null) {
                    appendUniqueDescLine(path + " " + roman, seen, sb);
                }
            });
        }
    }

    private static void appendUniqueDescLine(@Nullable String normalized, Set<String> seen, StringBuilder sb) {
        if (normalized == null || normalized.isEmpty() || !seen.add(normalized)) return;
        appendNormalizedDescLine(normalized, sb);
    }

    @Nullable
    private static String normalizeDescLine(@Nullable String raw) {
        if (raw == null) return null;
        String clean = net.minecraft.ChatFormatting.stripFormatting(raw);
        if (clean == null) return null;
        String trimmed = clean.trim().toLowerCase(Locale.ROOT);
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static void appendNormalizedDescLine(@Nullable String normalized, StringBuilder sb) {
        if (normalized == null || normalized.isEmpty()) return;
        if (!sb.isEmpty()) sb.append('\n');
        sb.append(normalized);
    }

    private static void appendDescLine(String raw, StringBuilder sb) {
        appendNormalizedDescLine(normalizeDescLine(raw), sb);
    }

    /**
     * Builds the pure Item Name + Registry ID blob for a single item (excluding enchantments, lore, and nested items).
     */
    public static String buildSingleItemNameBlob(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(48);
        String cleanName = net.minecraft.ChatFormatting.stripFormatting(stack.getHoverName().getString());
        if (cleanName != null && !cleanName.isBlank()) {
            sb.append(cleanName.trim().toLowerCase(Locale.ROOT)).append(' ');
        }
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id != null) {
            sb.append(id.getPath().toLowerCase(Locale.ROOT)).append(' ');
            sb.append(id.getPath().replace('_', ' ').toLowerCase(Locale.ROOT)).append(' ');
        }
        return sb.toString();
    }

    public static List<SearchResult> findMatchingContainers(Minecraft mc, String query) {
        List<SearchResult> out = new ArrayList<>();
        if (mc == null || mc.level == null || mc.player == null || query == null || query.isBlank()) {
            return out;
        }
        ensureLoadedForWorld(mc);
        String dim = mc.level.dimension().identifier().toString();
        Vec3 playerPos = mc.player.position();
        Set<String> visited = new HashSet<>();

        for (CachedContainer c : containers.values()) {
            if (!dim.equals(c.dimension) || visited.contains(c.key())) continue;

            // Visually merge connected double-chest halves when currently connected in the loaded level
            CachedContainer partner = findConnectedPartnerContainer(mc, dim, c);
            visited.add(c.key());
            if (partner != null) {
                visited.add(partner.key());
            }

            int total = 0;
            List<String> preview = new ArrayList<>();
            total += collectMatches(c, query, preview);
            if (partner != null) {
                total += collectMatches(partner, query, preview);
            }
            if (total > 0) {
                CachedContainer display = makeDisplayContainer(mc, c, partner);
                double dist = display.center().distanceTo(playerPos);
                out.add(new SearchResult(display, total, preview, dist, false));
            }
        }

        // Also include global Ender Chest hit when Show Ender Chest is ON and Ender Chest contains matching items
        if (ClearTagsConfig.get().chestShowEnderChest && !enderChestItems.isEmpty()) {
            List<String> ecPreview = new ArrayList<>();
            int ecTotal = collectMatchesFromList(enderChestItems, query, ecPreview);
            if (ecTotal > 0) {
                refreshNearbyEnderChests(mc);
                BlockPos nearestEc = null;
                double nearestDistSq = Double.MAX_VALUE;
                for (BlockPos ecPos : nearbyEnderChests) {
                    if (!mc.level.getBlockState(ecPos).is(Blocks.ENDER_CHEST)) continue;
                    double dSq = Vec3.atCenterOf(ecPos).distanceToSqr(playerPos);
                    if (dSq < nearestDistSq) {
                        nearestDistSq = dSq;
                        nearestEc = ecPos;
                    }
                }
                CachedContainer ecEntry = new CachedContainer();
                ecEntry.dimension = dim;
                ecEntry.blockName = Blocks.ENDER_CHEST.getName().getString();
                if (nearestEc != null) {
                    ecEntry.x = nearestEc.getX();
                    ecEntry.y = nearestEc.getY();
                    ecEntry.z = nearestEc.getZ();
                    out.add(new SearchResult(ecEntry, ecTotal, ecPreview, Math.sqrt(nearestDistSq), true));
                } else {
                    // Distance < 0 signals "Global / no physical Ender Chest currently loaded nearby"
                    out.add(new SearchResult(ecEntry, ecTotal, ecPreview, -1.0, true));
                }
            }
        }

        out.sort(Comparator.comparingDouble(SearchResult::distance));
        return out;
    }

    private static void refreshNearbyEnderChests(Minecraft mc) {
        nearbyEnderChests.clear();
        if (mc == null || mc.level == null || mc.player == null) return;
        lastEnderScanMs = System.currentTimeMillis();

        int pCx = mc.player.chunkPosition().x();
        int pCz = mc.player.chunkPosition().z();
        int radius = Math.min(6, Math.max(2, mc.options.renderDistance().get()));
        Vec3 playerPos = mc.player.position();

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                LevelChunk chunk = mc.level.getChunkSource().getChunk(pCx + dx, pCz + dz, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof EnderChestBlockEntity) {
                        BlockPos pos = be.getBlockPos();
                        if (Vec3.atCenterOf(pos).distanceToSqr(playerPos) <= MAX_RENDER_DIST_SQ) {
                            nearbyEnderChests.add(pos.immutable());
                        }
                    }
                }
            }
        }
    }

    public static void renderHudOverlay(GuiGraphicsExtractor graphics, Minecraft mc, Vec3 camPos, Matrix4f viewProj) {
        ClearTagsConfig cfg = ClearTagsConfig.get();
        if (!cfg.chestSearchEnabled || !hasActiveQuery()) return;
        if (mc == null || mc.level == null || mc.player == null) return;
        ensureLoadedForWorld(mc);

        String dim = mc.level.dimension().identifier().toString();
        List<SearchResult> matches = new ArrayList<>();
        Set<String> visited = new HashSet<>();

        for (CachedContainer c : containers.values()) {
            if (!dim.equals(c.dimension) || visited.contains(c.key())) continue;

            CachedContainer partner = findConnectedPartnerContainer(mc, dim, c);
            visited.add(c.key());
            if (partner != null) {
                visited.add(partner.key());
            }

            CachedContainer display = makeDisplayContainer(mc, c, partner);
            double distSq = display.center().distanceToSqr(camPos);
            if (distSq > MAX_RENDER_DIST_SQ) continue;

            int total = collectMatches(c, activeQuery, null)
                + (partner != null ? collectMatches(partner, activeQuery, null) : 0);
            if (total > 0) {
                matches.add(new SearchResult(display, total, List.of(), Math.sqrt(distSq), false));
            }
        }

        // Highlight ALL nearby loaded Ender Chests (even unvisited / placed by others!) when your EC has the searched item
        if (cfg.chestShowEnderChest && !enderChestItems.isEmpty()) {
            int ecTotal = collectMatchesFromList(enderChestItems, activeQuery, null);
            if (ecTotal > 0) {
                if (nearbyEnderChests.isEmpty() && System.currentTimeMillis() - lastEnderScanMs > 400L) {
                    refreshNearbyEnderChests(mc);
                }
                for (BlockPos ecPos : nearbyEnderChests) {
                    if (!mc.level.getBlockState(ecPos).is(Blocks.ENDER_CHEST)) continue;
                    double distSq = Vec3.atCenterOf(ecPos).distanceToSqr(camPos);
                    if (distSq > MAX_RENDER_DIST_SQ) continue;
                    CachedContainer ecBox = new CachedContainer();
                    ecBox.dimension = dim;
                    ecBox.x = ecPos.getX();
                    ecBox.y = ecPos.getY();
                    ecBox.z = ecPos.getZ();
                    matches.add(new SearchResult(ecBox, ecTotal, List.of(), Math.sqrt(distSq), true));
                }
            }
        }

        if (matches.isEmpty()) return;

        // Farthest first
        matches.sort((a, b) -> Double.compare(b.distance(), a.distance()));

        GuiRenderState guiState = ((GuiGraphicsExtractorAccessor) graphics).cleartags$getGuiRenderState();
        int guiW = graphics.guiWidth();
        int guiH = graphics.guiHeight();
        float pxPerGuiX = (float) mc.getWindow().getWidth() / Math.max(1, guiW);
        float pxPerGuiY = (float) mc.getWindow().getHeight() / Math.max(1, guiH);
        int guiScale = Math.max(1, mc.getWindow().getGuiScale());
        Matrix3x2fStack pose = graphics.pose();
        Font font = mc.font;

        for (SearchResult res : matches) {
            boolean isEc = res.enderChest();
            AABB box = isEc
                ? new AABB(
                    res.container().x + 0.06, res.container().y, res.container().z + 0.06,
                    res.container().x + 0.94, res.container().y + 0.88, res.container().z + 0.94
                ).inflate(0.01)
                : res.container().bounds().inflate(0.01);

            int strokeCol;
            int fillCol;
            int textCol;
            if (isEc) {
                strokeCol = exactMatchMode ? 0xEEFFCC33 : 0xEECC66FF;
                fillCol = 0x3A9933FF;
                textCol = exactMatchMode ? 0xFFFFDD55 : 0xFFEE99FF;
            } else {
                strokeCol = exactMatchMode ? 0xEEFFCC33 : 0xEE55FFFF;
                fillCol = exactMatchMode ? 0x38FFAA00 : 0x3800D4FF;
                textCol = exactMatchMode ? 0xFFFFDD55 : 0xFF55FFFF;
            }

            ItemEspRenderer.drawProjectedBox(
                guiState, box, camPos, viewProj, guiW, guiH,
                pxPerGuiX, pxPerGuiY, 1.15f, strokeCol, fillCol
            );

            // Draw compact count & distance pill snapped to physical display pixels (zero GUI-scale stair-step jitter)
            Vec3 center = box.getCenter();
            Vector4f clip = new Vector4f(
                (float) (center.x - camPos.x),
                (float) (center.y - camPos.y),
                (float) (center.z - camPos.z),
                1.0f
            ).mul(viewProj);
            if (clip.w > 0.05f) {
                float sx = (clip.x / clip.w * 0.5f + 0.5f) * guiW;
                float sy = (0.5f - clip.y / clip.w * 0.5f) * guiH;
                if (sx >= -40 && sx <= guiW + 40 && sy >= -20 && sy <= guiH + 20) {
                    String tag = (isEc ? "EC " : "") + res.totalMatchingItems() + "x (" + Math.round(res.distance()) + "m)";
                    int tw = font.width(tag);
                    float labelScale = NametagHudRenderer.computePerspectiveLabelScale(
                        mc, res.distance(), cfg.chestLabelNearScale, cfg.chestLabelFarScale, 4.0, 48.0
                    );
                    float snappedX = Math.round(sx * guiScale) / (float) guiScale;
                    float snappedY = Math.round(sy * guiScale) / (float) guiScale;
                    int lx = -tw / 2;
                    int ly = -font.lineHeight / 2;
                    pose.pushMatrix();
                    pose.translate(snappedX, snappedY);
                    pose.scale(labelScale, labelScale);
                    graphics.fill(lx - 3, ly - 2, lx + tw + 3, ly + font.lineHeight + 1, 0xBB09111B);
                    graphics.outline(lx - 3, ly - 2, tw + 6, font.lineHeight + 3, strokeCol);
                    graphics.text(font, tag, lx, ly, textCol, true);
                    pose.popMatrix();
                }
            }
        }
    }

    private static int collectMatches(CachedContainer c, String query, @Nullable List<String> previewOut) {
        return collectMatchesFromList(c != null ? c.items : null, query, previewOut);
    }

    private static int collectMatchesFromList(@Nullable List<CachedItem> items, String query, @Nullable List<String> previewOut) {
        if (items == null || items.isEmpty()) return 0;
        int total = 0;
        for (CachedItem item : items) {
            if (matchesCachedItem(item, query)) {
                total += Math.max(1, item.count);
                if (previewOut != null && previewOut.size() < 3) {
                    previewOut.add(item.count + "x " + item.name);
                }
            }
        }
        return total;
    }

    @Nullable
    private static CachedContainer findConnectedPartnerContainer(Minecraft mc, String dim, CachedContainer c) {
        if (c.hasPartner || mc == null || mc.level == null) return null;
        BlockPos partnerPos = getConnectedPartnerBlockPos(mc, c.x, c.y, c.z);
        if (partnerPos == null) return null;
        return containers.get(dim + "@" + partnerPos.getX() + "," + partnerPos.getY() + "," + partnerPos.getZ());
    }

    @Nullable
    private static BlockPos getConnectedPartnerBlockPos(Minecraft mc, int x, int y, int z) {
        if (mc.level.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false) == null) {
            return null;
        }
        BlockPos pos = new BlockPos(x, y, z);
        BlockState state = mc.level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE)) {
            ChestType type = state.getValue(ChestBlock.TYPE);
            if (type != ChestType.SINGLE) {
                return pos.relative(ChestBlock.getConnectedDirection(state));
            }
        }
        return null;
    }

    private static CachedContainer makeDisplayContainer(Minecraft mc, CachedContainer base, @Nullable CachedContainer partner) {
        if (base.hasPartner) return base;
        BlockPos partnerPos = partner != null
            ? new BlockPos(partner.x, partner.y, partner.z)
            : getConnectedPartnerBlockPos(mc, base.x, base.y, base.z);
        if (partnerPos == null) return base;

        CachedContainer merged = new CachedContainer();
        merged.dimension = base.dimension;
        merged.blockName = base.blockName;
        merged.x = base.x;
        merged.y = base.y;
        merged.z = base.z;
        merged.hasPartner = true;
        merged.px = partnerPos.getX();
        merged.py = partnerPos.getY();
        merged.pz = partnerPos.getZ();
        return merged;
    }

    private static boolean isTrackableContainerBlock(BlockState state) {
        Block b = state.getBlock();
        return b instanceof ChestBlock
            || b instanceof BarrelBlock
            || b instanceof ShulkerBoxBlock
            || b instanceof HopperBlock
            || b instanceof DispenserBlock
            || b instanceof CrafterBlock
            || b instanceof AbstractFurnaceBlock
            || b instanceof BrewingStandBlock;
    }

    private static void ensureLoadedForWorld(Minecraft mc) {
        String key = TpsTracker.getWorldSessionKey(mc);
        if (key.equals(loadedWorldKey)) return;
        saveIfDirty();
        loadedWorldKey = key;
        containers.clear();
        vanishedStrikes.clear();
        enderChestItems = new ArrayList<>();
        nearbyEnderChests.clear();
        lastEnderScanMs = 0L;

        Path file = resolveCachePath(key);
        if (Files.exists(file)) {
            try {
                String json = Files.readString(file);
                Type listType = new TypeToken<List<CachedContainer>>() {}.getType();
                List<CachedContainer> list = ClearTagsConfig.gson().fromJson(json, listType);
                if (list != null) {
                    for (CachedContainer c : list) {
                        if (c != null && c.dimension != null && c.items != null) {
                            containers.put(c.key(), c);
                        }
                    }
                }
            } catch (Exception e) {
                LOGGER.warn("Failed to load chest cache for {}", key, e);
            }
        }

        Path enderFile = resolveEnderCachePath(key);
        if (Files.exists(enderFile)) {
            try {
                String json = Files.readString(enderFile);
                Type itemListType = new TypeToken<List<CachedItem>>() {}.getType();
                List<CachedItem> list = ClearTagsConfig.gson().fromJson(json, itemListType);
                if (list != null) {
                    for (CachedItem item : list) {
                        if (item != null) {
                            enderChestItems.add(item);
                        }
                    }
                }
            } catch (Exception e) {
                LOGGER.warn("Failed to load ender chest cache for {}", key, e);
            }
        }
    }

    public static void saveIfDirty() {
        if (loadedWorldKey.isEmpty()) return;
        if (dirty) {
            dirty = false;
            try {
                Files.createDirectories(CHESTS_DIR);
                Path file = resolveCachePath(loadedWorldKey);
                Files.writeString(file, ClearTagsConfig.gson().toJson(new ArrayList<>(containers.values())));
            } catch (Exception e) {
                LOGGER.warn("Failed to save chest cache for {}", loadedWorldKey, e);
            }
        }
        if (enderDirty) {
            enderDirty = false;
            try {
                Files.createDirectories(CHESTS_DIR);
                Path enderFile = resolveEnderCachePath(loadedWorldKey);
                Files.writeString(enderFile, ClearTagsConfig.gson().toJson(enderChestItems));
            } catch (Exception e) {
                LOGGER.warn("Failed to save ender chest cache for {}", loadedWorldKey, e);
            }
        }
    }

    private static Path resolveEnderCachePath(String worldKey) {
        String safe = resolveSafeWorldFileName(worldKey);
        return CHESTS_DIR.resolve(safe + "_ender.json");
    }

    private static Path resolveCachePath(String worldKey) {
        return CHESTS_DIR.resolve(resolveSafeWorldFileName(worldKey) + ".json");
    }

    private static String resolveSafeWorldFileName(String worldKey) {
        String safe = worldKey.replaceAll("[^A-Za-z0-9._-]+", "_");
        if (safe.length() > 64) {
            // Preserve uniqueness for long hostnames so trailing _s<seed> / _p<spawn> never collide when truncated
            long h1 = 0xCBF29CE484222325L;
            for (int i = 0; i < worldKey.length(); i++) {
                h1 ^= worldKey.charAt(i);
                h1 *= 0x100000001B3L;
            }
            safe = safe.substring(0, 44) + "_" + Long.toHexString(h1);
        }
        return safe;
    }
}
