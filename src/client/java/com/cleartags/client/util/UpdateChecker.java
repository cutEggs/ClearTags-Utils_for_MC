package com.cleartags.client.util;

import com.cleartags.client.ClearTagsClient;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lightweight asynchronous GitHub Releases update checker.
 * Queries the latest GitHub Release once on client startup on a daemon thread,
 * and posts a single clickable chat notification after the player joins a world/server.
 */
public final class UpdateChecker {
    private static final Logger LOGGER = LoggerFactory.getLogger("cleartags");
    private static final String REPO_SLUG = "cutEggs/ClearTags-Utils_for_MC";
    private static final String LATEST_RELEASE_API = "https://api.github.com/repos/" + REPO_SLUG + "/releases/latest";
    private static final String FALLBACK_RELEASES_URL = "https://github.com/" + REPO_SLUG + "/releases/latest";
    private static final Pattern SEMVER_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+)+[a-zA-Z]?)");
    private static final int JOIN_NOTIFY_DELAY_TICKS = 50; // ~2.5s after entering world so MOTD doesn't bury it

    private static volatile boolean checkStarted = false;
    private static volatile UpdateCheckResult pendingResult = null;
    private static boolean notified = false;
    private static int inWorldTicks = 0;

    private UpdateChecker() {}

    public static void startAsyncCheck() {
        if (checkStarted) return;
        checkStarted = true;

        String currentVersion = getLocalVersion();
        Thread worker = new Thread(() -> runCheck(currentVersion), "ClearTags-UpdateChecker");
        worker.setDaemon(true);
        worker.start();
    }

    public static void onClientTick(Minecraft mc) {
        if (notified) return;
        UpdateCheckResult result = pendingResult;
        if (result == null) return;

        if (mc == null || mc.level == null || mc.player == null || mc.gui == null || mc.gui.hud == null) {
            inWorldTicks = 0;
            return;
        }

        if (++inWorldTicks < JOIN_NOTIFY_DELAY_TICKS) return;

        notified = true;
        pendingResult = null;

        if (!result.updateAvailable()) {
            Component msg = TabFriendsHelper.chromaText("[ClearTags]")
                .append(Component.translatable(
                    "message.cleartags.update_newest",
                    "v" + result.currentVersion()
                ).withStyle(style -> style.withColor(0x55FF55)));
            mc.gui.hud.getChat().addClientSystemMessage(msg);
            return;
        }

        URI downloadUri;
        try {
            downloadUri = URI.create(result.downloadUrl());
        } catch (Exception e) {
            downloadUri = URI.create(FALLBACK_RELEASES_URL);
        }

        final URI finalUri = downloadUri;
        Component downloadBtn = Component.translatable("message.cleartags.update_download")
            .withStyle(style -> style
                .withColor(0x55FF55)
                .withUnderlined(true)
                .withClickEvent(new ClickEvent.OpenUrl(finalUri))
                .withHoverEvent(new HoverEvent.ShowText(
                    Component.translatable("message.cleartags.update_hover", result.downloadUrl())
                ))
            );

        Component msg = TabFriendsHelper.chromaText("[ClearTags]")
            .append(Component.translatable(
                "message.cleartags.update_available",
                "v" + result.currentVersion(),
                "v" + result.latestVersion()
            ).withStyle(style -> style.withColor(0x55FFFF)))
            .append(downloadBtn);

        mc.gui.hud.getChat().addClientSystemMessage(msg);
    }

    private static void runCheck(String currentVersion) {
        try (HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(4))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build()) {

            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(LATEST_RELEASE_API))
                .timeout(Duration.ofSeconds(5))
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "ClearTags-Mod/" + currentVersion)
                .GET()
                .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                return;
            }

            JsonElement parsed = JsonParser.parseString(response.body());
            if (!parsed.isJsonObject()) return;
            JsonObject obj = parsed.getAsJsonObject();

            String tagName = getStringOrNull(obj, "tag_name");
            String releaseName = getStringOrNull(obj, "name");
            String htmlUrl = getStringOrNull(obj, "html_url");

            String latestVersion = extractVersion(tagName);
            if (latestVersion == null) {
                latestVersion = extractVersion(releaseName);
            }
            if (latestVersion == null) return;

            String localSemver = extractVersion(currentVersion);
            if (localSemver == null) return;

            if (compareVersions(latestVersion, localSemver) > 0) {
                String safeUrl = (htmlUrl != null && htmlUrl.startsWith("https://github.com/"))
                    ? htmlUrl
                    : FALLBACK_RELEASES_URL;
                pendingResult = new UpdateCheckResult(true, localSemver, latestVersion, safeUrl);
                LOGGER.info("ClearTags update available: v{} -> v{} ({})", localSemver, latestVersion, safeUrl);
            } else {
                pendingResult = new UpdateCheckResult(false, localSemver, latestVersion, FALLBACK_RELEASES_URL);
            }
        } catch (Exception ignored) {
            // Silently ignore offline / timeout / rate-limit errors so startup is never impacted
        }
    }

    private static String getLocalVersion() {
        return FabricLoader.getInstance()
            .getModContainer(ClearTagsClient.MOD_ID)
            .map(container -> container.getMetadata().getVersion().getFriendlyString())
            .orElse("1.1.0b");
    }

    private static String getStringOrNull(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) return null;
        return el.getAsString();
    }

    static String extractVersion(String raw) {
        if (raw == null || raw.isBlank()) return null;
        Matcher m = SEMVER_PATTERN.matcher(raw);
        return m.find() ? m.group(1) : null;
    }

    static int compareVersions(String a, String b) {
        String numA = stripTrailingLetter(a);
        String numB = stripTrailingLetter(b);
        String[] partsA = numA.split("\\.");
        String[] partsB = numB.split("\\.");
        int len = Math.max(partsA.length, partsB.length);
        for (int i = 0; i < len; i++) {
            int va = i < partsA.length ? parseIntSafe(partsA[i]) : 0;
            int vb = i < partsB.length ? parseIntSafe(partsB[i]) : 0;
            if (va != vb) {
                return Integer.compare(va, vb);
            }
        }
        char sufA = trailingLetter(a);
        char sufB = trailingLetter(b);
        if (sufA == sufB) return 0;
        // No suffix (final release, e.g. 1.1.0) sorts higher than alpha/beta letter suffix (e.g. 1.1.0a < 1.1.0b < 1.1.0)
        if (sufA == 0) return 1;
        if (sufB == 0) return -1;
        return Character.compare(sufA, sufB);
    }

    private static String stripTrailingLetter(String s) {
        if (s == null || s.isEmpty()) return "";
        char last = s.charAt(s.length() - 1);
        return Character.isLetter(last) ? s.substring(0, s.length() - 1) : s;
    }

    private static char trailingLetter(String s) {
        if (s == null || s.isEmpty()) return 0;
        char last = s.charAt(s.length() - 1);
        return Character.isLetter(last) ? Character.toLowerCase(last) : 0;
    }

    private static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private record UpdateCheckResult(
        boolean updateAvailable,
        String currentVersion,
        String latestVersion,
        String downloadUrl
    ) {}
}
