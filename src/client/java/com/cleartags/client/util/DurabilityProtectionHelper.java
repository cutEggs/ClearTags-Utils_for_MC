package com.cleartags.client.util;

import com.cleartags.client.config.ClearTagsConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Pure client-side durability safety:
 * 1. Tool Saver: strictly blocks using/swinging/mining with a damageable tool/weapon at <= 1 remaining durability (Shift bypasses).
 * 2. Armor Alert: one-shot text notification (no screen flash) when any equipped armor piece drops below 10% durability.
 */
public final class DurabilityProtectionHelper {
    private static final int TOOL_MIN_REMAINING = 1;
    private static final double ARMOR_ALERT_RATIO = 0.10;
    private static final long TOOL_NOTIFY_COOLDOWN_MS = 1200L;

    private static final EquipmentSlot[] ARMOR_SLOTS = {
        EquipmentSlot.HEAD,
        EquipmentSlot.CHEST,
        EquipmentSlot.LEGS,
        EquipmentSlot.FEET
    };

    private static final boolean[] alertedArmorSlots = new boolean[4];
    private static final Item[] lastAlertedArmorItem = new Item[4];
    private static long lastToolNotifyMs = 0L;

    private DurabilityProtectionHelper() {}

    public static boolean isToolAtLastDurability(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.isDamageableItem()) return false;
        int max = stack.getMaxDamage();
        if (max <= 0) return false;
        int remaining = max - stack.getDamageValue();
        return remaining <= TOOL_MIN_REMAINING;
    }

    public static boolean shouldBlockBreakWithTool(Minecraft mc) {
        if (mc == null || mc.player == null || mc.player.isCreative() || !ClearTagsConfig.get().toolSaverEnabled) return false;
        if (mc.player.isShiftKeyDown()) return false;
        ItemStack main = mc.player.getMainHandItem();
        if (isToolAtLastDurability(main)) {
            notifyToolSaved(mc, main);
            return true;
        }
        return false;
    }

    public static boolean shouldBlockAttackWithTool(Minecraft mc) {
        if (mc == null || mc.player == null || mc.player.isCreative() || !ClearTagsConfig.get().toolSaverEnabled) return false;
        if (mc.player.isShiftKeyDown()) return false;
        ItemStack main = mc.player.getMainHandItem();
        if (isToolAtLastDurability(main)) {
            notifyToolSaved(mc, main);
            return true;
        }
        return false;
    }

    /**
     * Blocks right-click on blocks ONLY when the held item would actually consume durability on that block
     * (so players can still open chests/doors while holding a 1-durability pickaxe).
     */
    public static boolean shouldBlockUseOnBlock(Minecraft mc, LocalPlayer player, InteractionHand hand, BlockPos pos) {
        if (mc == null || mc.level == null || player == null || player.isCreative() || pos == null || !ClearTagsConfig.get().toolSaverEnabled) {
            return false;
        }
        if (player.isShiftKeyDown()) return false;
        ItemStack stack = player.getItemInHand(hand);
        if (!isToolAtLastDurability(stack)) return false;

        BlockState state = mc.level.getBlockState(pos);
        if (consumesDurabilityOnBlockUse(stack, state)) {
            notifyToolSaved(mc, stack);
            return true;
        }
        return false;
    }

    /**
     * Blocks active right-click usage (bow, crossbow, trident, fishing rod, flint & steel, shears, brush, shield)
     * when at 1 remaining durability.
     */
    public static boolean shouldBlockUseItem(Minecraft mc, LocalPlayer player, InteractionHand hand) {
        if (mc == null || player == null || player.isCreative() || !ClearTagsConfig.get().toolSaverEnabled) return false;
        if (player.isShiftKeyDown()) return false;
        ItemStack stack = player.getItemInHand(hand);
        if (!isToolAtLastDurability(stack)) return false;

        if (isActiveUseDamageableItem(stack)) {
            notifyToolSaved(mc, stack);
            return true;
        }
        return false;
    }

    private static boolean consumesDurabilityOnBlockUse(ItemStack stack, BlockState state) {
        Item item = stack.getItem();
        if (item == Items.FLINT_AND_STEEL || item == Items.SHEARS || item == Items.BRUSH) {
            return true;
        }
        if (stack.is(ItemTags.HOES)) {
            return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT_PATH)
                || state.is(Blocks.DIRT) || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.ROOTED_DIRT);
        }
        if (stack.is(ItemTags.SHOVELS)) {
            return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.PODZOL)
                || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.MYCELIUM) || state.is(Blocks.ROOTED_DIRT)
                || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE);
        }
        if (stack.is(ItemTags.AXES)) {
            Block block = state.getBlock();
            if (block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof ChestBlock) {
                return false;
            }
            if (WeatheringCopper.getPrevious(state).isPresent()
                || HoneycombItem.WAX_OFF_BY_BLOCK.get().containsKey(block)) {
                return true;
            }
            return state.is(net.minecraft.tags.BlockTags.LOGS) || state.is(net.minecraft.tags.BlockTags.BAMBOO_BLOCKS);
        }
        return false;
    }

    private static boolean isActiveUseDamageableItem(ItemStack stack) {
        Item item = stack.getItem();
        return item == Items.BOW
            || item == Items.CROSSBOW
            || item == Items.TRIDENT
            || item == Items.FISHING_ROD
            || item == Items.FLINT_AND_STEEL
            || item == Items.SHEARS
            || item == Items.BRUSH
            || item == Items.SHIELD
            || item == Items.CARROT_ON_A_STICK
            || item == Items.WARPED_FUNGUS_ON_A_STICK;
    }

    private static void notifyToolSaved(Minecraft mc, ItemStack stack) {
        long now = System.currentTimeMillis();
        if (now - lastToolNotifyMs < TOOL_NOTIFY_COOLDOWN_MS) return;
        lastToolNotifyMs = now;

        if (mc.player != null) {
            Component msg = Component.translatable("message.cleartags.tool_saved", stack.getHoverName().getString())
                .withStyle(ChatFormatting.RED);
            mc.player.sendOverlayMessage(msg);
        }
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS.value(), 0.75f, 0.7f));
    }

    public static void onClientTick(Minecraft mc) {
        if (mc == null || mc.level == null || mc.player == null) {
            resetArmorAlerts();
            return;
        }
        if (!ClearTagsConfig.get().armorAlertEnabled || mc.player.isCreative() || mc.player.isSpectator()) {
            resetArmorAlerts();
            return;
        }

        for (int i = 0; i < ARMOR_SLOTS.length; i++) {
            ItemStack stack = mc.player.getItemBySlot(ARMOR_SLOTS[i]);
            if (stack.isEmpty() || !stack.isDamageableItem()) {
                alertedArmorSlots[i] = false;
                lastAlertedArmorItem[i] = null;
                continue;
            }

            int max = stack.getMaxDamage();
            if (max <= 0) {
                alertedArmorSlots[i] = false;
                lastAlertedArmorItem[i] = null;
                continue;
            }

            int remaining = Math.max(0, max - stack.getDamageValue());
            double ratio = (double) remaining / max;

            // Reset alert if swapped to a different armor piece or repaired back to >= 10%
            if (lastAlertedArmorItem[i] != stack.getItem() || ratio >= ARMOR_ALERT_RATIO) {
                alertedArmorSlots[i] = false;
                lastAlertedArmorItem[i] = null;
            }

            if (ratio < ARMOR_ALERT_RATIO && !alertedArmorSlots[i]) {
                alertedArmorSlots[i] = true;
                lastAlertedArmorItem[i] = stack.getItem();
                int pct = Math.max(1, (int) Math.round(ratio * 100.0));

                // One-shot text-only alert (no screen edge flash so PvP stays completely unobstructed)
                MutableComponent chatMsg = TabFriendsHelper.chromaText("[ClearTags]")
                    .append(Component.literal(" "))
                    .append(
                        Component.translatable(
                            "message.cleartags.armor_low",
                            stack.getHoverName().getString(),
                            remaining,
                            max,
                            pct + "%"
                        ).withStyle(ChatFormatting.RED)
                    );
                mc.gui.hud.getChat().addClientSystemMessage(chatMsg);
                mc.player.sendOverlayMessage(
                    Component.translatable(
                        "message.cleartags.armor_low",
                        stack.getHoverName().getString(),
                        remaining,
                        max,
                        pct + "%"
                    ).withStyle(ChatFormatting.RED)
                );
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 0.7f, 0.75f));
            }
        }
    }

    private static void resetArmorAlerts() {
        for (int i = 0; i < alertedArmorSlots.length; i++) {
            alertedArmorSlots[i] = false;
            lastAlertedArmorItem[i] = null;
        }
    }
}
