package com.cleartags.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;

import java.util.UUID;

public final class AntiBotFilter {
    private AntiBotFilter() {}

    /**
     * Heuristic filter to ignore fake NPC players (Citizens, shopkeepers, anticheat bots)
     * while keeping real players intact.
     */
    public static boolean isBot(Minecraft mc, AbstractClientPlayer player) {
        if (player == mc.player) {
            return false;
        }

        UUID uuid = player.getUUID();
        // Standard Citizens / packet-based NPCs use UUID version 2; real players use v4 (online) or v3 (offline).
        if (uuid.version() == 2) {
            return true;
        }

        ClientPacketListener connection = mc.getConnection();
        if (connection != null) {
            PlayerInfo info = connection.getPlayerInfo(uuid);
            if (info == null) {
                return true;
            }
        }

        String rawName = player.getName().getString();
        if (rawName.isBlank() || rawName.contains("\u00a7") || rawName.contains(" ")) {
            return true;
        }

        return false;
    }
}
