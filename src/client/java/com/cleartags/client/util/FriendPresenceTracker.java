package com.cleartags.client.util;

import com.cleartags.client.config.ClearTagsConfig;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Monitors the multiplayer Tab list for friends joining or leaving the current server/sub-server,
 * integrated under ClearTags' Show Friends INFO (showTabFriends) toggle.
 * Includes a 3.5s join warmup (prevents initial login spam) and a 2.5s offline debounce
 * (prevents false alerts when server TAB plugins briefly refresh player entries).
 */
public final class FriendPresenceTracker {
    private static final int POLL_INTERVAL_TICKS = 10; // 0.5s
    private static final long JOIN_WARMUP_MS = 3_500L;
    private static final long OFFLINE_DEBOUNCE_MS = 2_500L;
    private static final int MAX_INLINE_FRIENDS = 4;

    private static final int FRIEND_COLOR_RGB = 0x55CCFF;
    private static final int ONLINE_COLOR_RGB = 0x55FF55;
    private static final int OFFLINE_COLOR_RGB = 0xFF5555;
    private static final int LABEL_COLOR_RGB = 0xE0E0E0;
    private static final int MUTED_COLOR_RGB = 0xAAAAAA;

    private static ClientPacketListener trackedConnection = null;
    private static long warmupUntilMs = 0L;
    private static boolean joinSummarySent = false;
    private static int tickCounter = 0;

    // lowerCaseName -> original cased display name
    private static final Map<String, String> KNOWN_ONLINE_FRIENDS = new HashMap<>();
    // lowerCaseName -> timestamp (ms) when first seen missing from Tab
    private static final Map<String, Long> PENDING_OFFLINE_FRIENDS = new HashMap<>();

    private FriendPresenceTracker() {}

    public static void onClientTick(Minecraft mc) {
        if (++tickCounter < POLL_INTERVAL_TICKS) return;
        tickCounter = 0;

        if (mc == null || mc.level == null || mc.player == null || mc.isLocalServer()) {
            reset();
            return;
        }

        ClientPacketListener conn = mc.getConnection();
        if (conn == null) {
            reset();
            return;
        }

        long now = System.currentTimeMillis();
        if (trackedConnection != conn) {
            trackedConnection = conn;
            warmupUntilMs = now + JOIN_WARMUP_MS;
            joinSummarySent = false;
            KNOWN_ONLINE_FRIENDS.clear();
            PENDING_OFFLINE_FRIENDS.clear();
        }

        ClearTagsConfig cfg = ClearTagsConfig.get();
        String selfName = mc.player.getName().getString();
        Map<String, String> currentOnline = collectOnlineFriends(conn, cfg, selfName);

        // Warmup window: silently sync snapshot with zero notifications
        if (now < warmupUntilMs) {
            KNOWN_ONLINE_FRIENDS.clear();
            KNOWN_ONLINE_FRIENDS.putAll(currentOnline);
            PENDING_OFFLINE_FRIENDS.clear();
            return;
        }

        // Show Friends INFO OFF: skip join summary and silently keep snapshot synced
        if (!cfg.showTabFriends) {
            joinSummarySent = true;
            KNOWN_ONLINE_FRIENDS.clear();
            KNOWN_ONLINE_FRIENDS.putAll(currentOnline);
            PENDING_OFFLINE_FRIENDS.clear();
            return;
        }

        // First poll after join warmup finishes: post Online Friends summary once and set baseline
        if (!joinSummarySent) {
            joinSummarySent = true;
            KNOWN_ONLINE_FRIENDS.clear();
            KNOWN_ONLINE_FRIENDS.putAll(currentOnline);
            PENDING_OFFLINE_FRIENDS.clear();
            if (!currentOnline.isEmpty()) {
                notifyOnlineFriendsSummary(mc, currentOnline);
            }
            return;
        }

        // 1. Check for newly online friends (or friends returning from a brief TAB refresh blip)
        for (Map.Entry<String, String> entry : currentOnline.entrySet()) {
            String lower = entry.getKey();
            String displayName = entry.getValue();
            if (PENDING_OFFLINE_FRIENDS.remove(lower) != null) {
                KNOWN_ONLINE_FRIENDS.put(lower, displayName);
                continue;
            }
            if (!KNOWN_ONLINE_FRIENDS.containsKey(lower)) {
                KNOWN_ONLINE_FRIENDS.put(lower, displayName);
                notifyFriendStatus(mc, displayName, true);
            } else {
                KNOWN_ONLINE_FRIENDS.put(lower, displayName);
            }
        }

        // 2. Mark known online friends missing from Tab as pending offline
        for (String lower : KNOWN_ONLINE_FRIENDS.keySet()) {
            if (!currentOnline.containsKey(lower)) {
                PENDING_OFFLINE_FRIENDS.putIfAbsent(lower, now);
            }
        }

        // 3. Fire offline notification only after missing continuously for OFFLINE_DEBOUNCE_MS
        Iterator<Map.Entry<String, Long>> it = PENDING_OFFLINE_FRIENDS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Long> pending = it.next();
            if (now - pending.getValue() >= OFFLINE_DEBOUNCE_MS) {
                it.remove();
                String displayName = KNOWN_ONLINE_FRIENDS.remove(pending.getKey());
                if (displayName != null && cfg.isFriend(displayName)) {
                    notifyFriendStatus(mc, displayName, false);
                }
            }
        }
    }

    /**
     * Silently seeds an already-online friend when added via MCF or Friend List so it does not trigger
     * a false "is online now." alert for someone already in the server.
     */
    public static void onFriendAdded(String friendName) {
        if (friendName == null || friendName.isBlank()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getConnection() == null || mc.isLocalServer()) return;
        String targetLower = friendName.trim().toLowerCase(Locale.ROOT);
        for (PlayerInfo info : mc.getConnection().getListedOnlinePlayers()) {
            if (info == null) continue;
            GameProfile profile = info.getProfile();
            if (profile != null && profile.name() != null && profile.name().equalsIgnoreCase(targetLower)) {
                KNOWN_ONLINE_FRIENDS.put(targetLower, profile.name());
                PENDING_OFFLINE_FRIENDS.remove(targetLower);
                break;
            }
        }
    }

    /**
     * Silently removes a deleted friend from tracking so deleting a friend never fires an offline alert.
     */
    public static void onFriendRemoved(String friendName) {
        if (friendName == null || friendName.isBlank()) return;
        String lower = friendName.trim().toLowerCase(Locale.ROOT);
        KNOWN_ONLINE_FRIENDS.remove(lower);
        PENDING_OFFLINE_FRIENDS.remove(lower);
    }

    private static Map<String, String> collectOnlineFriends(
        ClientPacketListener conn,
        ClearTagsConfig cfg,
        String selfName
    ) {
        Map<String, String> out = new HashMap<>();
        if (cfg.friends == null || cfg.friends.isEmpty()) return out;

        for (PlayerInfo info : conn.getListedOnlinePlayers()) {
            if (info == null) continue;
            GameProfile profile = info.getProfile();
            if (profile == null) continue;
            String name = profile.name();
            if (name == null || name.isBlank()) continue;
            if (selfName != null && name.equalsIgnoreCase(selfName)) continue;
            if (cfg.isFriend(name)) {
                out.put(name.toLowerCase(Locale.ROOT), name);
            }
        }
        return out;
    }

    private static void notifyOnlineFriendsSummary(Minecraft mc, Map<String, String> onlineFriends) {
        if (mc.gui == null || mc.gui.hud == null || onlineFriends.isEmpty()) return;

        List<String> names = new ArrayList<>(onlineFriends.values());
        names.sort(String.CASE_INSENSITIVE_ORDER);

        MutableComponent msg = TabFriendsHelper.chromaText("[ClearTags]")
            .append(Component.translatable("message.cleartags.online_friends_prefix")
                .withStyle(s -> s.withColor(LABEL_COLOR_RGB)));

        int shown = Math.min(MAX_INLINE_FRIENDS, names.size());
        for (int i = 0; i < shown; i++) {
            if (i > 0) {
                msg.append(Component.literal(", ").withStyle(s -> s.withColor(MUTED_COLOR_RGB)));
            }
            String name = names.get(i);
            msg.append(Component.literal(name).withStyle(s -> s.withColor(FRIEND_COLOR_RGB)));
        }

        int extra = names.size() - shown;
        if (extra > 0) {
            MutableComponent hoverList = Component.translatable(
                "message.cleartags.online_friends_hover_title",
                names.size()
            ).withStyle(s -> s.withColor(LABEL_COLOR_RGB));
            for (String n : names) {
                hoverList.append(Component.literal("\n- ").withStyle(s -> s.withColor(MUTED_COLOR_RGB)))
                    .append(Component.literal(n).withStyle(s -> s.withColor(FRIEND_COLOR_RGB)));
            }
            msg.append(Component.translatable("message.cleartags.online_friends_more", extra)
                .withStyle(s -> s
                    .withColor(MUTED_COLOR_RGB)
                    .withHoverEvent(new HoverEvent.ShowText(hoverList))
                ));
        }

        mc.gui.hud.getChat().addClientSystemMessage(msg);
    }

    private static void notifyFriendStatus(Minecraft mc, String playerName, boolean online) {
        if (mc.gui == null || mc.gui.hud == null) return;

        String statusSuffix = online ? " is online now." : " is offline now.";
        int statusColor = online ? ONLINE_COLOR_RGB : OFFLINE_COLOR_RGB;

        Component msg = TabFriendsHelper.chromaText("[ClearTags]")
            .append(Component.literal(" "))
            .append(Component.literal(playerName).withStyle(s -> s.withColor(FRIEND_COLOR_RGB)))
            .append(Component.literal(statusSuffix).withStyle(s -> s.withColor(statusColor)));

        mc.gui.hud.getChat().addClientSystemMessage(msg);
    }

    private static void reset() {
        trackedConnection = null;
        warmupUntilMs = 0L;
        joinSummarySent = false;
        KNOWN_ONLINE_FRIENDS.clear();
        PENDING_OFFLINE_FRIENDS.clear();
    }
}
