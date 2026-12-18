package com.cleartags.client.util;

import com.cleartags.client.config.ClearTagsConfig;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.EOFException;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pure-Java Windows Discord Rich Presence client over Discord's local Named Pipe (\\.\pipe\discord-ipc-0..9).
 * Zero external native libraries; runs asynchronously on a lightweight daemon thread and auto-reconnects.
 */
public final class DiscordRpcManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("cleartags-rpc");
    private static final int OP_HANDSHAKE = 0;
    private static final int OP_FRAME = 1;
    private static final int OP_CLOSE = 2;
    private static final int OP_PING = 3;
    private static final int OP_PONG = 4;

    private static final long RECONNECT_INTERVAL_MS = 10_000L;
    private static final long MIN_UPDATE_INTERVAL_MS = 2_000L;

    private static final HttpClient HTTP = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(4))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build();

    // serverIp (lowercase) -> verified HTTPS icon URL, or "" if unavailable
    private static final Map<String, String> SERVER_ICON_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> ICON_PROBE_IN_FLIGHT = new ConcurrentHashMap<>();

    private static volatile boolean running = false;
    private static volatile boolean forceReconnect = false;
    private static volatile boolean connected = false;
    private static volatile String activeClientId = "";
    private static volatile RpcStatus status = RpcStatus.DISABLED;

    private static volatile PresenceSnapshot desiredSnapshot = PresenceSnapshot.empty();
    private static volatile PresenceSnapshot lastSentSnapshot = null;

    // Session timer tracking (resets when entering a new server or singleplayer world)
    private static String currentSessionKey = "MENU";
    private static long currentSessionStartEpochSec = 0L;
    private static int tickCounter = 0;
    private static final String MOD_VERSION = resolveModVersion();

    private static RandomAccessFile pipe;
    private static Thread workerThread;

    private DiscordRpcManager() {}

    public enum RpcStatus {
        DISABLED("status.cleartags.rpc.disabled", 0xFFAAAAAA),
        NO_CLIENT_ID("status.cleartags.rpc.no_client_id", 0xFFFFCC55),
        CONNECTING("status.cleartags.rpc.connecting", 0xFFFFCC55),
        CONNECTED("status.cleartags.rpc.connected", 0xFF55FF88),
        UNSUPPORTED_OS("status.cleartags.rpc.unsupported_os", 0xFFFF6666);

        private final String translationKey;
        private final int color;

        RpcStatus(String translationKey, int color) {
            this.translationKey = translationKey;
            this.color = color;
        }

        public String translationKey() {
            return translationKey;
        }

        public int color() {
            return color;
        }
    }

    public record PresenceSnapshot(
        String details,
        String state,
        long startEpochSec,
        String largeImage,
        String largeText,
        String smallImage,
        String smallText
    ) {
        static PresenceSnapshot empty() {
            return new PresenceSnapshot("Main Menu", "", 0L, "", "", "", "");
        }
    }

    public static void start() {
        if (running) return;
        running = true;
        workerThread = new Thread(DiscordRpcManager::workerLoop, "ClearTags-DiscordRPC");
        workerThread.setDaemon(true);
        workerThread.start();
    }

    public static void shutdown() {
        running = false;
        Thread t = workerThread;
        if (t != null) {
            t.interrupt();
        }
        closePipeSafely(true);
        status = RpcStatus.DISABLED;
    }

    public static void requestReconnect() {
        forceReconnect = true;
        lastSentSnapshot = null;
        Thread t = workerThread;
        if (t != null) {
            t.interrupt();
        }
    }

    public static RpcStatus getStatus() {
        return status;
    }

    public static PresenceSnapshot getCurrentPreview() {
        return desiredSnapshot;
    }

    public static String getModVersion() {
        return MOD_VERSION;
    }

    /**
     * Called from ClientTickEvents.END_CLIENT_TICK on the client thread.
     * Samples live game state every 20 ticks (1s) with near-zero overhead.
     */
    public static void onClientTick(Minecraft mc) {
        if (++tickCounter < 20) return;
        tickCounter = 0;
        refreshSnapshotFromGame(mc);
    }

    public static void refreshSnapshotFromGame(Minecraft mc) {
        if (mc == null) return;
        ClearTagsConfig cfg = ClearTagsConfig.get();

        String playerName = "";
        if (mc.player != null) {
            playerName = mc.player.getName().getString();
        } else if (mc.getUser() != null && mc.getUser().getName() != null) {
            playerName = mc.getUser().getName();
        }

        String defaultLargeKey = cfg.discordRpcLargeImageKey != null ? cfg.discordRpcLargeImageKey.trim() : "";
        String smallKey = cfg.discordRpcSmallImageKey != null ? cfg.discordRpcSmallImageKey.trim() : "";
        String smallText = "ClearTags v" + MOD_VERSION + " by Shinto";

        String details;
        String state;
        String sessionKey;
        String largeImage = defaultLargeKey;
        String largeText = "Minecraft " + getMinecraftVersion();

        if (mc.level != null && mc.player != null) {
            String dimName = formatDimensionName(mc.level);
            state = playerName.isEmpty() ? dimName : (playerName + " \u2022 " + dimName);

            ServerData server = mc.getCurrentServer();
            if (server != null && !mc.isLocalServer() && server.ip != null && !server.ip.isBlank()) {
                String cleanIp = server.ip.trim();
                details = "Playing on " + cleanIp;
                sessionKey = "MP:" + cleanIp.toLowerCase(Locale.ROOT);
                largeText = cleanIp;

                if (cfg.discordRpcShowServerIcon && isPublicHost(cleanIp)) {
                    String cachedUrl = SERVER_ICON_CACHE.get(cleanIp.toLowerCase(Locale.ROOT));
                    if (cachedUrl == null) {
                        probeServerIconAsync(cleanIp);
                    } else if (!cachedUrl.isEmpty()) {
                        largeImage = cachedUrl;
                    }
                }
            } else {
                details = "Singleplayer";
                String worldId = "local";
                if (mc.getSingleplayerServer() != null && mc.getSingleplayerServer().getWorldData() != null) {
                    String levelName = mc.getSingleplayerServer().getWorldData().getLevelName();
                    if (levelName != null && !levelName.isBlank()) {
                        worldId = levelName;
                    }
                }
                sessionKey = "SP:" + worldId;
                largeText = "Singleplayer";
            }
        } else {
            details = "Main Menu";
            state = playerName;
            sessionKey = "MENU";
        }

        if (!sessionKey.equals(currentSessionKey)) {
            currentSessionKey = sessionKey;
            currentSessionStartEpochSec = sessionKey.equals("MENU") ? 0L : (System.currentTimeMillis() / 1000L);
        }

        desiredSnapshot = new PresenceSnapshot(
            details,
            state,
            currentSessionStartEpochSec,
            largeImage,
            largeText,
            smallKey,
            smallText
        );
    }

    private static void workerLoop() {
        boolean isWindows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        long lastConnectAttemptMs = 0L;
        long lastUpdateSentMs = 0L;

        while (running) {
            try {
                ClearTagsConfig cfg = ClearTagsConfig.get();
                if (!cfg.discordRpcEnabled) {
                    if (connected || pipe != null) {
                        closePipeSafely(true);
                    }
                    status = RpcStatus.DISABLED;
                    lastSentSnapshot = null;
                    sleepQuietly(1000L);
                    continue;
                }

                if (!isWindows) {
                    status = RpcStatus.UNSUPPORTED_OS;
                    sleepQuietly(5000L);
                    continue;
                }

                String clientId = cfg.getEffectiveDiscordRpcClientId();
                if (clientId.isEmpty() || !isNumericId(clientId)) {
                    if (connected || pipe != null) {
                        closePipeSafely(true);
                    }
                    status = RpcStatus.NO_CLIENT_ID;
                    lastSentSnapshot = null;
                    sleepQuietly(1000L);
                    continue;
                }

                if (forceReconnect || !clientId.equals(activeClientId)) {
                    forceReconnect = false;
                    if (connected || pipe != null) {
                        closePipeSafely(true);
                    }
                    lastConnectAttemptMs = 0L;
                    lastSentSnapshot = null;
                }

                long now = System.currentTimeMillis();
                if (!connected) {
                    status = RpcStatus.CONNECTING;
                    if (now - lastConnectAttemptMs >= RECONNECT_INTERVAL_MS) {
                        lastConnectAttemptMs = now;
                        if (tryConnect(clientId)) {
                            activeClientId = clientId;
                            connected = true;
                            status = RpcStatus.CONNECTED;
                            lastSentSnapshot = null;
                        }
                    }
                    if (!connected) {
                        sleepQuietly(1000L);
                        continue;
                    }
                }

                PresenceSnapshot target = desiredSnapshot;
                if (target != null && !Objects.equals(target, lastSentSnapshot)
                    && (now - lastUpdateSentMs >= MIN_UPDATE_INTERVAL_MS || lastSentSnapshot == null)) {
                    if (sendActivity(target)) {
                        lastSentSnapshot = target;
                        lastUpdateSentMs = now;
                    } else {
                        closePipeSafely(false);
                        status = RpcStatus.CONNECTING;
                    }
                }

                sleepQuietly(500L);
            } catch (Exception e) {
                LOGGER.debug("Discord RPC worker error", e);
                closePipeSafely(false);
                sleepQuietly(2000L);
            }
        }
    }

    private static boolean tryConnect(String clientId) {
        for (int i = 0; i < 10; i++) {
            String pipePath = "\\\\.\\pipe\\discord-ipc-" + i;
            RandomAccessFile candidate = null;
            try {
                candidate = new RandomAccessFile(pipePath, "rw");
                JsonObject handshake = new JsonObject();
                handshake.addProperty("v", 1);
                handshake.addProperty("client_id", clientId);
                writeFrame(candidate, OP_HANDSHAKE, handshake.toString());

                IpcFrame reply = readFrame(candidate);
                if (reply != null && reply.opcode() == OP_FRAME) {
                    JsonObject obj = JsonParser.parseString(reply.payload()).getAsJsonObject();
                    if (obj.has("evt") && "READY".equals(obj.get("evt").getAsString())) {
                        pipe = candidate;
                        LOGGER.info("Connected to Discord RPC on {}", pipePath);
                        return true;
                    }
                }
                closeQuietly(candidate);
            } catch (Exception ignored) {
                closeQuietly(candidate);
            }
        }
        return false;
    }

    private static boolean sendActivity(PresenceSnapshot snap) {
        RandomAccessFile active = pipe;
        if (active == null) return false;
        try {
            JsonObject activity = new JsonObject();
            if (snap.details() != null && !snap.details().isBlank()) {
                activity.addProperty("details", snap.details());
            }
            if (snap.state() != null && !snap.state().isBlank()) {
                activity.addProperty("state", snap.state());
            }
            if (snap.startEpochSec() > 0L) {
                JsonObject timestamps = new JsonObject();
                timestamps.addProperty("start", snap.startEpochSec());
                activity.add("timestamps", timestamps);
            }

            JsonObject assets = new JsonObject();
            if (snap.largeImage() != null && !snap.largeImage().isBlank()) {
                assets.addProperty("large_image", snap.largeImage());
                if (snap.largeText() != null && !snap.largeText().isBlank()) {
                    assets.addProperty("large_text", snap.largeText());
                }
            }
            if (snap.smallImage() != null && !snap.smallImage().isBlank()) {
                assets.addProperty("small_image", snap.smallImage());
                if (snap.smallText() != null && !snap.smallText().isBlank()) {
                    assets.addProperty("small_text", snap.smallText());
                }
            }
            if (!assets.isEmpty()) {
                activity.add("assets", assets);
            }

            JsonObject args = new JsonObject();
            args.addProperty("pid", ProcessHandle.current().pid());
            args.add("activity", activity);

            JsonObject frame = new JsonObject();
            frame.addProperty("cmd", "SET_ACTIVITY");
            frame.add("args", args);
            frame.addProperty("nonce", UUID.randomUUID().toString());

            writeFrame(active, OP_FRAME, frame.toString());
            return drainReply(active);
        } catch (Exception e) {
            LOGGER.debug("Failed to send Discord RPC activity", e);
            return false;
        }
    }

    private static boolean drainReply(RandomAccessFile active) throws IOException {
        for (int tries = 0; tries < 4; tries++) {
            IpcFrame reply = readFrame(active);
            if (reply == null) return false;
            if (reply.opcode() == OP_CLOSE) return false;
            if (reply.opcode() == OP_PING) {
                writeFrame(active, OP_PONG, reply.payload());
                continue;
            }
            if (reply.opcode() == OP_FRAME) {
                return true;
            }
        }
        return true;
    }

    private static void closePipeSafely(boolean clearActivityFirst) {
        RandomAccessFile active = pipe;
        pipe = null;
        connected = false;
        if (active == null) return;
        try {
            if (clearActivityFirst) {
                JsonObject args = new JsonObject();
                args.addProperty("pid", ProcessHandle.current().pid());
                JsonObject frame = new JsonObject();
                frame.addProperty("cmd", "SET_ACTIVITY");
                frame.add("args", args);
                frame.addProperty("nonce", UUID.randomUUID().toString());
                writeFrame(active, OP_FRAME, frame.toString());
                writeFrame(active, OP_CLOSE, "{}");
            }
        } catch (Exception ignored) {
        } finally {
            closeQuietly(active);
        }
    }

    private static void writeFrame(RandomAccessFile raf, int opcode, String json) throws IOException {
        byte[] payload = json.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buf = ByteBuffer.allocate(8 + payload.length).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(opcode);
        buf.putInt(payload.length);
        buf.put(payload);
        raf.write(buf.array());
    }

    @Nullable
    private static IpcFrame readFrame(RandomAccessFile raf) throws IOException {
        byte[] header = new byte[8];
        try {
            raf.readFully(header);
        } catch (EOFException e) {
            return null;
        }
        ByteBuffer bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        int opcode = bb.getInt();
        int len = bb.getInt();
        if (len < 0 || len > 2_000_000) {
            return null;
        }
        byte[] body = new byte[len];
        if (len > 0) {
            raf.readFully(body);
        }
        return new IpcFrame(opcode, new String(body, StandardCharsets.UTF_8));
    }

    private static void probeServerIconAsync(String rawIp) {
        String key = rawIp.toLowerCase(Locale.ROOT);
        if (ICON_PROBE_IN_FLIGHT.putIfAbsent(key, Boolean.TRUE) != null) return;

        String encoded = URLEncoder.encode(rawIp, StandardCharsets.UTF_8);
        String iconUrl = "https://api.mcsrvstat.us/icon/" + encoded;
        HttpRequest req = HttpRequest.newBuilder(URI.create(iconUrl))
            .timeout(Duration.ofSeconds(4))
            .header("User-Agent", "ClearTags-Mod/" + MOD_VERSION)
            .GET()
            .build();

        HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofByteArray())
            .whenComplete((resp, err) -> {
                try {
                    if (err == null && resp != null && resp.statusCode() == 200) {
                        String ct = resp.headers().firstValue("content-type").orElse("");
                        byte[] body = resp.body();
                        if (ct.toLowerCase(Locale.ROOT).startsWith("image/") && body != null && body.length > 100) {
                            SERVER_ICON_CACHE.put(key, iconUrl);
                            // Trigger snapshot refresh on next tick so Discord picks up the server icon promptly
                            Minecraft mc = Minecraft.getInstance();
                            if (mc != null) {
                                mc.execute(() -> refreshSnapshotFromGame(mc));
                            }
                            return;
                        }
                    }
                    SERVER_ICON_CACHE.put(key, "");
                } finally {
                    ICON_PROBE_IN_FLIGHT.remove(key);
                }
            });
    }

    private static boolean isPublicHost(String ip) {
        String host = ip.trim().toLowerCase(Locale.ROOT);
        int colon = host.indexOf(':');
        if (colon > 0 && !host.startsWith("[")) {
            host = host.substring(0, colon);
        }
        if (host.isEmpty() || host.equals("localhost") || host.equals("::1") || host.equals("[::1]")) return false;
        if (host.startsWith("127.") || host.startsWith("10.") || host.startsWith("192.168.") || host.startsWith("0.")) {
            return false;
        }
        return host.contains(".");
    }

    private static String formatDimensionName(Level level) {
        if (level.dimension() == Level.OVERWORLD) return "Overworld";
        if (level.dimension() == Level.NETHER) return "The Nether";
        if (level.dimension() == Level.END) return "The End";
        Identifier id = level.dimension().identifier();
        String path = id != null ? id.getPath() : "Unknown";
        String[] parts = path.replace('_', ' ').split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.isEmpty() ? "Unknown" : sb.toString();
    }

    private static boolean isNumericId(String s) {
        if (s.length() < 15 || s.length() > 22) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    private static String resolveModVersion() {
        return FabricLoader.getInstance()
            .getModContainer("cleartags")
            .map(c -> c.getMetadata().getVersion().getFriendlyString())
            .orElse("1.0.5.1");
    }

    private static String getMinecraftVersion() {
        return FabricLoader.getInstance()
            .getModContainer("minecraft")
            .map(c -> c.getMetadata().getVersion().getFriendlyString())
            .orElse("26.3");
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
            // Re-check running/forceReconnect flag immediately
        }
    }

    private static void closeQuietly(@Nullable RandomAccessFile raf) {
        if (raf != null) {
            try {
                raf.close();
            } catch (IOException ignored) {
            }
        }
    }

    private record IpcFrame(int opcode, String payload) {}
}
