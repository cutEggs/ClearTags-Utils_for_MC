package com.cleartags.client.util;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.Waypoint;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Manages Waypoints & Automatic Death Markers (per server/world and dimension).
 */
public final class WaypointManager {
    private static final double DEATH_CLEAR_DIST_SQ = 4.5 * 4.5;
    private static final long DEATH_CLEAR_GRACE_MS = 3500L;

    private static boolean wasDead = false;
    private static long lastDeathSavedMs = 0L;

    private WaypointManager() {}

    public static void onClientTick(Minecraft mc) {
        if (mc == null || mc.level == null || mc.player == null) {
            wasDead = false;
            return;
        }

        ClearTagsConfig cfg = ClearTagsConfig.get();
        boolean isDead = mc.player.isDeadOrDying() || mc.player.getHealth() <= 0.0f;

        if (isDead && !wasDead) {
            wasDead = true;
            if (cfg.deathMarkerEnabled) {
                recordDeathWaypoint(mc);
            }
        } else if (!isDead && wasDead) {
            wasDead = false;
            lastDeathSavedMs = System.currentTimeMillis();
        }

        // Auto-clear death marker once the player returns alive to their death spot
        if (!isDead && cfg.deathMarkerEnabled && (System.currentTimeMillis() - lastDeathSavedMs) > DEATH_CLEAR_GRACE_MS) {
            String worldKey = TpsTracker.getWorldSessionKey(mc);
            String dim = mc.level.dimension().identifier().toString();
            boolean removed = false;
            Iterator<Waypoint> it = cfg.waypoints.iterator();
            while (it.hasNext()) {
                Waypoint wp = it.next();
                if (!wp.deathPoint) continue;
                if (!matchesWorld(wp, worldKey) || !dim.equals(wp.dimension)) continue;
                double dx = (wp.x + 0.5) - mc.player.getX();
                double dy = (wp.y + 0.5) - mc.player.getY();
                double dz = (wp.z + 0.5) - mc.player.getZ();
                if (dx * dx + dy * dy + dz * dz <= DEATH_CLEAR_DIST_SQ) {
                    it.remove();
                    removed = true;
                }
            }
            if (removed) {
                ClearTagsConfig.save();
                mc.player.sendOverlayMessage(
                    Component.translatable("message.cleartags.death_marker_cleared").withStyle(ChatFormatting.GREEN)
                );
            }
        }
    }

    private static void recordDeathWaypoint(Minecraft mc) {
        ClearTagsConfig cfg = ClearTagsConfig.get();
        BlockPos pos = mc.player.blockPosition();
        String dim = mc.level.dimension().identifier().toString();
        String worldKey = TpsTracker.getWorldSessionKey(mc);

        // Replace previous auto death point for this world so they don't pile up
        cfg.waypoints.removeIf(w -> w.deathPoint && matchesWorld(w, worldKey));

        Waypoint deathWp = new Waypoint(
            UUID.randomUUID().toString(),
            "Death",
            pos.getX(),
            pos.getY(),
            pos.getZ(),
            dim,
            worldKey,
            0xFF4444,
            true,
            true
        );
        cfg.waypoints.add(0, deathWp);
        ClearTagsConfig.save();
        lastDeathSavedMs = System.currentTimeMillis();

        MutableComponent chatMsg = TabFriendsHelper.chromaText("[ClearTags]")
            .append(Component.literal(" "))
            .append(
                Component.translatable("message.cleartags.death_marker_saved", pos.getX(), pos.getY(), pos.getZ())
                    .withStyle(ChatFormatting.RED)
            );
        mc.gui.hud.getChat().addClientSystemMessage(chatMsg);
    }

    public static boolean matchesWorld(Waypoint wp, String currentWorldKey) {
        if (wp == null) return false;
        if (wp.worldKey == null || wp.worldKey.isBlank() || "*".equals(wp.worldKey)) return true;
        if (wp.worldKey.equalsIgnoreCase(currentWorldKey)) return true;
        // Backward compatibility: legacy IP-only waypoints (e.g. "mp_play.stoneworks.gg") still match sub-server keys
        if (currentWorldKey != null && wp.worldKey.startsWith("mp_") && !wp.worldKey.contains("_s") && !wp.worldKey.contains("_p")) {
            return currentWorldKey.toLowerCase(java.util.Locale.ROOT)
                .startsWith(wp.worldKey.toLowerCase(java.util.Locale.ROOT) + "_");
        }
        return false;
    }

    public static List<Waypoint> getRenderableWaypoints(Minecraft mc) {
        List<Waypoint> out = new ArrayList<>();
        if (mc == null || mc.level == null) return out;
        ClearTagsConfig cfg = ClearTagsConfig.get();
        if (!cfg.waypointsEnabled) return out;

        String worldKey = TpsTracker.getWorldSessionKey(mc);
        String dim = mc.level.dimension().identifier().toString();
        for (Waypoint wp : cfg.waypoints) {
            if (wp == null || !wp.visible) continue;
            if (wp.deathPoint && !cfg.deathMarkerEnabled) continue;
            if (!matchesWorld(wp, worldKey)) continue;
            if (!dim.equals(wp.dimension)) continue;
            out.add(wp);
        }
        return out;
    }

    public static List<Waypoint> getWaypointsForUi(Minecraft mc, boolean showAllWorlds) {
        List<Waypoint> out = new ArrayList<>();
        ClearTagsConfig cfg = ClearTagsConfig.get();
        String worldKey = TpsTracker.getWorldSessionKey(mc);
        for (Waypoint wp : cfg.waypoints) {
            if (wp == null) continue;
            if (showAllWorlds || matchesWorld(wp, worldKey)) {
                out.add(wp);
            }
        }
        return out;
    }

    public static BlockPos getSuggestedPosition(Minecraft mc) {
        if (mc == null || mc.player == null) return BlockPos.ZERO;
        if (mc.hitResult instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) {
            BlockPos hit = bhr.getBlockPos();
            if (hit.distToCenterSqr(mc.player.position()) <= 64.0 * 64.0) {
                return hit;
            }
        }
        return mc.player.blockPosition();
    }

    public static void copyCoordinates(Minecraft mc, String label, int x, int y, int z) {
        if (mc == null) return;
        String text = (label == null || label.isBlank())
            ? (x + ", " + y + ", " + z)
            : (label + ": " + x + ", " + y + ", " + z);
        mc.keyboardHandler.setClipboard(text);
        if (mc.player != null) {
            mc.player.sendOverlayMessage(
                Component.translatable("message.cleartags.coords_copied", text).withStyle(ChatFormatting.AQUA)
            );
        }
    }

    public static String shortDimensionName(String dimensionId) {
        if (dimensionId == null) return "Overworld";
        if (dimensionId.endsWith("overworld")) return "Overworld";
        if (dimensionId.endsWith("the_nether")) return "Nether";
        if (dimensionId.endsWith("the_end")) return "End";
        int idx = dimensionId.indexOf(':');
        return idx >= 0 ? dimensionId.substring(idx + 1) : dimensionId;
    }
}
