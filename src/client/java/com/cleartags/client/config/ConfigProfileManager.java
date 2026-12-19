package com.cleartags.client.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

public final class ConfigProfileManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("cleartags");
    private static final Path PROFILES_DIR = ClearTagsConfig.getDataDir().resolve("profiles");

    private ConfigProfileManager() {}

    public static String sanitizeName(String raw) {
        if (raw == null) return "";
        String cleaned = raw.trim().replaceAll("[^A-Za-z0-9_\\- ]+", "").trim();
        if (cleaned.length() > 28) {
            cleaned = cleaned.substring(0, 28).trim();
        }
        return cleaned;
    }

    public static List<String> listProfiles() {
        List<String> names = new ArrayList<>();
        if (!Files.exists(PROFILES_DIR)) {
            return names;
        }
        try (Stream<Path> stream = Files.list(PROFILES_DIR)) {
            stream.filter(Files::isRegularFile).forEach(path -> {
                String fileName = path.getFileName().toString();
                if (fileName.toLowerCase(Locale.ROOT).endsWith(".json")) {
                    String base = fileName.substring(0, fileName.length() - 5);
                    if (!base.isBlank()) {
                        names.add(base);
                    }
                }
            });
        } catch (IOException e) {
            LOGGER.warn("Failed to list ClearTags profiles", e);
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    public static boolean saveProfile(String rawName) {
        String name = sanitizeName(rawName);
        if (name.isEmpty()) return false;
        try {
            Files.createDirectories(PROFILES_DIR);
            ClearTagsConfig current = ClearTagsConfig.get();
            current.activeProfileName = name;
            ClearTagsConfig.save();
            Path target = PROFILES_DIR.resolve(name + ".json");
            Files.writeString(target, ClearTagsConfig.gson().toJson(current));
            return true;
        } catch (IOException e) {
            LOGGER.error("Failed to save ClearTags profile {}", name, e);
            return false;
        }
    }

    public static boolean loadProfile(String name) {
        String clean = sanitizeName(name);
        if (clean.isEmpty()) return false;
        Path target = PROFILES_DIR.resolve(clean + ".json");
        if (!Files.exists(target)) return false;
        try {
            String json = Files.readString(target);
            ClearTagsConfig loaded = ClearTagsConfig.gson().fromJson(json, ClearTagsConfig.class);
            if (loaded == null) return false;
            ClearTagsConfig.replaceFromProfile(loaded, clean);
            return true;
        } catch (Exception e) {
            LOGGER.error("Failed to load ClearTags profile {}", clean, e);
            return false;
        }
    }

    public static boolean deleteProfile(String name) {
        String clean = sanitizeName(name);
        if (clean.isEmpty()) return false;
        Path target = PROFILES_DIR.resolve(clean + ".json");
        try {
            boolean deleted = Files.deleteIfExists(target);
            if (deleted) {
                ClearTagsConfig current = ClearTagsConfig.get();
                if (clean.equalsIgnoreCase(current.activeProfileName)) {
                    current.activeProfileName = "";
                    ClearTagsConfig.save();
                }
            }
            return deleted;
        } catch (IOException e) {
            LOGGER.error("Failed to delete ClearTags profile {}", clean, e);
            return false;
        }
    }
}
