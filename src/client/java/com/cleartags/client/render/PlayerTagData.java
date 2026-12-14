package com.cleartags.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

public record PlayerTagData(
    String name,
    String gameModeTag,
    String pingText,
    String hpText,
    int hpColorArgb,
    ItemStack[] equipment // Fixed length 6: offhand, head, chest, legs, feet, mainhand
) {
    public static final EquipmentSlot[] SLOT_ORDER = {
        EquipmentSlot.OFFHAND,
        EquipmentSlot.HEAD,
        EquipmentSlot.CHEST,
        EquipmentSlot.LEGS,
        EquipmentSlot.FEET,
        EquipmentSlot.MAINHAND
    };

    public static PlayerTagData from(Minecraft mc, AbstractClientPlayer player) {
        String name = player.getName().getString();

        String gmTag = "[?]";
        String pingText = "0ms";
        if (mc.getConnection() != null) {
            PlayerInfo info = mc.getConnection().getPlayerInfo(player.getUUID());
            if (info != null) {
                gmTag = formatGameMode(info.getGameMode());
                pingText = info.getLatency() + "ms";
            }
        }

        float health = player.getHealth();
        float absorption = player.getAbsorptionAmount();
        float totalHp = health + absorption;
        String hpText = String.valueOf(Math.round(totalHp));
        int hpColor = pickHpColor(health, player.getMaxHealth(), absorption);

        ItemStack[] items = new ItemStack[SLOT_ORDER.length];
        for (int i = 0; i < SLOT_ORDER.length; i++) {
            items[i] = player.getItemBySlot(SLOT_ORDER[i]);
        }

        return new PlayerTagData(name, gmTag, pingText, hpText, hpColor, items);
    }

    private static String formatGameMode(GameType type) {
        if (type == null) return "[?]";
        return switch (type) {
            case SURVIVAL -> "[S]";
            case CREATIVE -> "[C]";
            case ADVENTURE -> "[A]";
            case SPECTATOR -> "[SP]";
        };
    }

    private static int pickHpColor(float health, float maxHealth, float absorption) {
        if (absorption > 0.0f && health >= maxHealth * 0.65f) {
            return 0xFFFFD700; // Gold when buffed with absorption hearts
        }
        float ratio = maxHealth > 0.0f ? health / maxHealth : 1.0f;
        if (ratio >= 0.65f) return 0xFF55FF55; // Green
        if (ratio >= 0.35f) return 0xFFFFFF55; // Yellow
        return 0xFFFF5555;                     // Red
    }
}
