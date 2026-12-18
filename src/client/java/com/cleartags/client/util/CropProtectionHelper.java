package com.cleartags.client.util;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.AmethystProtectMode;
import com.cleartags.client.config.ClearTagsConfig.CropProtectMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockState;

public final class CropProtectionHelper {
    private CropProtectionHelper() {}

    /**
     * Checks left-click block breaking protections (immature crops & hoe-breaking farmland).
     * Hold Shift (sneak) to bypass.
     */
    public static boolean shouldBlockBreak(Minecraft mc, BlockPos pos) {
        if (mc == null || mc.level == null || mc.player == null || pos == null) return false;

        // Allow intentional breaking while holding Shift (sneaking)
        if (mc.player.isShiftKeyDown()) return false;

        ClearTagsConfig cfg = ClearTagsConfig.get();
        BlockState state = mc.level.getBlockState(pos);
        ItemStack mainHand = mc.player.getMainHandItem();
        boolean holdingHoe = mainHand.is(ItemTags.HOES);
        boolean holdingAxe = mainHand.is(ItemTags.AXES);

        // 1. Prevent hoe from breaking farmland
        if (cfg.preventHoeBreakFarmland && holdingHoe && state.is(Blocks.FARMLAND)) {
            return true;
        }

        // 2. Prevent axe from breaking melon & pumpkin stems (and the farmland directly underneath them)
        if (cfg.preventAxeBreakStems && holdingAxe) {
            if (isMelonOrPumpkinStem(state)) {
                return true;
            }
            if (state.is(Blocks.FARMLAND) && isMelonOrPumpkinStem(mc.level.getBlockState(pos.above()))) {
                return true;
            }
        }

        // 3. Prevent breaking immature crops
        CropProtectMode mode = cfg.cropProtectMode;
        if (mode != null && mode != CropProtectMode.OFF) {
            if (mode == CropProtectMode.ALL || holdingHoe) {
                if (isImmatureCrop(state)) {
                    return true;
                }
            }
        }

        // 4. Prevent breaking budding amethyst (and optionally immature amethyst buds)
        AmethystProtectMode amethystMode = cfg.amethystProtectMode;
        if (amethystMode != null && amethystMode != AmethystProtectMode.OFF) {
            if (state.is(Blocks.BUDDING_AMETHYST)) {
                return true;
            }
            if (amethystMode == AmethystProtectMode.ALL && isImmatureAmethystBud(state)) {
                return true;
            }
        }

        return false;
    }

    /**
     * Checks right-click tool-use protections (hoe till, shovel path, axe strip).
     * Returning true causes useItemOn to return InteractionResult.FAIL, stopping the entire right-click
     * cleanly without sending any packet or falling through to the offhand.
     * Hold Shift (sneak) to bypass.
     */
    public static boolean shouldBlockUseOn(Minecraft mc, LocalPlayer player, InteractionHand hand, BlockPos pos) {
        if (mc == null || mc.level == null || player == null || pos == null) return false;
        if (player.isShiftKeyDown()) return false;

        ClearTagsConfig cfg = ClearTagsConfig.get();
        ItemStack stack = player.getItemInHand(hand);
        if (stack.isEmpty()) return false;

        BlockState state = mc.level.getBlockState(pos);

        // 1. Prevent hoe tilling dirt/grass/path into farmland
        if (cfg.preventHoeTill && stack.is(ItemTags.HOES) && isTillableBlock(state)) {
            return true;
        }

        // 2. Prevent shovel flattening dirt/grass into dirt path
        if (cfg.preventShovelPath && stack.is(ItemTags.SHOVELS) && isFlattenableBlock(state)) {
            return true;
        }

        // 3. Prevent axe stripping logs / wood / bamboo blocks
        if (cfg.preventAxeStrip && stack.is(ItemTags.AXES) && isStrippableLog(state)) {
            return true;
        }

        // 4. Prevent axe scraping oxidation or wax off copper blocks (allow opening copper doors/trapdoors/chests)
        if (cfg.preventAxeScrapeCopper && stack.is(ItemTags.AXES) && isScrapableCopperBlock(state)) {
            return true;
        }

        return false;
    }

    private static boolean isImmatureCrop(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof CropBlock crop) {
            return !crop.isMaxAge(state);
        }
        if (block instanceof NetherWartBlock) {
            return state.getValue(NetherWartBlock.AGE) < NetherWartBlock.MAX_AGE;
        }
        if (block instanceof CocoaBlock) {
            return state.getValue(CocoaBlock.AGE) < CocoaBlock.MAX_AGE;
        }
        if (block instanceof SweetBerryBushBlock) {
            return state.getValue(SweetBerryBushBlock.AGE) < SweetBerryBushBlock.MAX_AGE;
        }
        if (block instanceof PitcherCropBlock) {
            return state.getValue(PitcherCropBlock.AGE) < PitcherCropBlock.MAX_AGE;
        }
        return false;
    }

    private static boolean isTillableBlock(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK)
            || state.is(Blocks.DIRT_PATH)
            || state.is(Blocks.DIRT)
            || state.is(Blocks.COARSE_DIRT)
            || state.is(Blocks.ROOTED_DIRT);
    }

    private static boolean isFlattenableBlock(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK)
            || state.is(Blocks.DIRT)
            || state.is(Blocks.PODZOL)
            || state.is(Blocks.COARSE_DIRT)
            || state.is(Blocks.MYCELIUM)
            || state.is(Blocks.ROOTED_DIRT);
    }

    private static boolean isImmatureAmethystBud(BlockState state) {
        return state.is(Blocks.SMALL_AMETHYST_BUD)
            || state.is(Blocks.MEDIUM_AMETHYST_BUD)
            || state.is(Blocks.LARGE_AMETHYST_BUD);
    }

    private static boolean isMelonOrPumpkinStem(BlockState state) {
        return state.is(Blocks.MELON_STEM)
            || state.is(Blocks.ATTACHED_MELON_STEM)
            || state.is(Blocks.PUMPKIN_STEM)
            || state.is(Blocks.ATTACHED_PUMPKIN_STEM);
    }

    private static boolean isStrippableLog(BlockState state) {
        if (!state.is(BlockTags.LOGS) && !state.is(BlockTags.BAMBOO_BLOCKS)) {
            return false;
        }
        Identifier key = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return key != null && !key.getPath().startsWith("stripped_");
    }

    private static boolean isScrapableCopperBlock(BlockState state) {
        Block block = state.getBlock();
        // Normal right-click on interactive copper blocks opens/toggles them rather than scraping; keep that working
        if (block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof ChestBlock) {
            return false;
        }
        return WeatheringCopper.getPrevious(state).isPresent()
            || HoneycombItem.WAX_OFF_BY_BLOCK.get().containsKey(block);
    }
}
