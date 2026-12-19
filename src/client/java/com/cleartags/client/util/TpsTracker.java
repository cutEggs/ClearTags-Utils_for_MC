package com.cleartags.client.util;

import net.minecraft.client.Minecraft;

import java.util.Arrays;

/**
 * Tracks client-estimated server TPS (via ClientboundSetTimePacket gameTime deltas)
 * and server responsiveness (time since the last incoming packet on the active Connection).
 */
public final class TpsTracker {
    private static final int SAMPLE_SIZE = 10;
    private static final double[] tpsSamples = new double[SAMPLE_SIZE];
    private static int sampleIndex = 0;
    private static int sampleCount = 0;

    private static long lastGameTime = -1L;
    private static long lastTimeUpdateMs = -1L;
    private static volatile long lastPacketMs = 0L;
    private static volatile boolean hasWorldSeed = false;
    private static volatile long currentWorldSeed = 0L;
    private static String lastSessionKey = "";

    private TpsTracker() {}

    public static void onPacketReceived() {
        lastPacketMs = System.currentTimeMillis();
    }

    public static void onWorldSeedReceived(long hashedSeed) {
        currentWorldSeed = hashedSeed;
        hasWorldSeed = true;
    }

    public static void onTimePacket(long gameTime, boolean pureGameTimeSync) {
        long now = System.currentTimeMillis();
        lastPacketMs = now;
        if (!pureGameTimeSync) {
            return;
        }
        if (lastGameTime >= 0L && lastTimeUpdateMs > 0L) {
            long tickDelta = gameTime - lastGameTime;
            if (tickDelta == 0L) {
                return;
            }
            long msDelta = now - lastTimeUpdateMs;
            if (tickDelta > 0L && tickDelta < 600L && msDelta >= 500L && msDelta < 15_000L) {
                double tps = Math.max(0.0, Math.min(20.0, (tickDelta * 1000.0) / msDelta));
                tpsSamples[sampleIndex] = tps;
                sampleIndex = (sampleIndex + 1) % SAMPLE_SIZE;
                if (sampleCount < SAMPLE_SIZE) {
                    sampleCount++;
                }
            }
        }
        lastGameTime = gameTime;
        lastTimeUpdateMs = now;
    }

    public static void onClientTick(Minecraft mc) {
        if (mc == null || mc.level == null || mc.getConnection() == null) {
            if (!lastSessionKey.isEmpty() || hasWorldSeed) {
                reset();
                hasWorldSeed = false;
                currentWorldSeed = 0L;
                lastSessionKey = "";
            }
            return;
        }
        String key = getWorldSessionKey(mc);
        if (!key.equals(lastSessionKey)) {
            reset();
            lastSessionKey = key;
            lastPacketMs = System.currentTimeMillis();
        }
    }

    public static void reset() {
        Arrays.fill(tpsSamples, 20.0);
        sampleIndex = 0;
        sampleCount = 0;
        lastGameTime = -1L;
        lastTimeUpdateMs = -1L;
        lastPacketMs = System.currentTimeMillis();
    }

    public static double getEstimatedTps() {
        if (sampleCount <= 0) {
            return 20.0;
        }
        double sum = 0.0;
        for (int i = 0; i < sampleCount; i++) {
            sum += tpsSamples[i];
        }
        return Math.max(0.0, Math.min(20.0, sum / sampleCount));
    }

    /**
     * Returns seconds elapsed since the last incoming server packet, or 0.0 when in singleplayer / disconnected.
     */
    public static double getSecondsSinceLastPacket(Minecraft mc) {
        if (mc == null || mc.level == null || mc.getConnection() == null || mc.isLocalServer()) {
            return 0.0;
        }
        long last = lastPacketMs;
        if (last <= 0L) return 0.0;
        long elapsed = Math.max(0L, System.currentTimeMillis() - last);
        return elapsed / 1000.0;
    }

    public static String getWorldSessionKey(Minecraft mc) {
        if (mc == null) return "unknown";
        if (mc.getCurrentServer() != null && mc.getCurrentServer().ip != null && !mc.getCurrentServer().ip.isBlank()) {
            String base = "mp_" + mc.getCurrentServer().ip.trim().toLowerCase(java.util.Locale.ROOT);
            if (hasWorldSeed && currentWorldSeed != 0L) {
                return base + "_s" + Long.toHexString(currentWorldSeed);
            }
            // Fallback for proxies that zero out biomeZoomSeed: differentiate sub-servers by world spawn pos
            if (mc.level != null && mc.level.getRespawnData() != null) {
                net.minecraft.core.BlockPos spawn = mc.level.getRespawnData().pos();
                if (spawn != null && (spawn.getX() != 0 || spawn.getY() != 0 || spawn.getZ() != 0)) {
                    return base + "_p" + spawn.getX() + "_" + spawn.getY() + "_" + spawn.getZ();
                }
            }
            return base;
        }
        if (mc.getSingleplayerServer() != null) {
            String name = mc.getSingleplayerServer().getWorldData().getLevelName();
            if (name != null && !name.isBlank()) {
                return "sp_" + name.trim();
            }
        }
        return "local";
    }
}
