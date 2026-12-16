package com.cleartags.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class ClearTagsConfig {
    public static final float MIN_SCALE_LIMIT = 0.15f;
    public static final float MAX_SCALE_LIMIT = 3.00f;
    public static final int SHORTCUT_SLOT_COUNT = 12; // 4 x 3 grid
    public static final int MIN_STOP_GRACE_TICKS = 0;
    public static final int MAX_STOP_GRACE_TICKS = 4;
    public static final int MIN_OUTLINE_WIDTH = 1;
    public static final int MAX_OUTLINE_WIDTH = 4;
    public static final float MIN_GAMMA = 0.0f;  // 0% = Default (vanilla brightness)
    public static final float MAX_GAMMA = 15.0f; // 1500% = Fullbright
    private static final int CURRENT_CONFIG_VERSION = 4;

    private static final Logger LOGGER = LoggerFactory.getLogger("cleartags");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("cleartags.json");

    private static ClearTagsConfig instance;

    public boolean enabled = true;
    public boolean showItems = true;
    public boolean showEnchants = true;
    public boolean showGameMode = true;
    public boolean showPing = true;
    public boolean showHealth = true;
    public boolean antiBot = true;
    public boolean showTracers = true;
    public boolean showSkeleton = false; // legacy field kept for config migration -> playerEspMode
    public PlayerEspMode playerEspMode = null;
    public boolean showSelf = false;

    public int configVersion = 0;
    public boolean autoScale = true;
    public float nearTagScale = 1.30f;
    public float farTagScale = 0.55f;

    // Utility & Friends (Page 2)
    public boolean autoSprint = true;
    public boolean autoCopyScreenshot = true;
    public boolean altClickCopyChat = true;
    public boolean infiniteChat = true;
    public BreakIndicatorMode breakIndicatorMode = BreakIndicatorMode.ALL;
    public boolean breakIndicatorThroughWalls = false;
    public CropProtectMode cropProtectMode = CropProtectMode.HOE_ONLY;
    public boolean preventHoeBreakFarmland = false;
    public boolean preventHoeTill = false;
    public boolean preventShovelPath = false;
    public boolean preventAxeStrip = false;
    public boolean preventAxeScrapeCopper = false;
    public boolean preventAxeBreakStems = false;
    public boolean chatReminder = true;
    public FishReminderMode fishReminderMode = FishReminderMode.OFF;
    public SelfShaderMode selfShaderMode = SelfShaderMode.OFF;
    public float gammaOverride = 0.0f; // 0.0f = Default (vanilla), up to 15.0f (1500% fullbright)
    public ItemEspMode itemEspMode = ItemEspMode.OFF;
    public ItemEspStyle itemEspStyle = ItemEspStyle.OUTLINE_ONLY;
    public boolean itemEspItemColor = true;
    public int itemEspOutlineWidth = 2; // 1..4 px
    public int stopMoveGraceTicks = 0; // 0 (off) to 4 ticks (0.20s)
    public boolean mcfEnabled = true;
    public boolean showFriendTracers = false;
    public boolean showTabFriends = true;
    public List<String> friends = null;
    public List<CommandShortcut> shortcuts = null;

    public enum PlayerEspMode {
        OFF("option.cleartags.player_esp.off"),
        SKELETON("option.cleartags.player_esp.skeleton"),
        HITBOX_OUTLINE("option.cleartags.player_esp.hitbox_outline"),
        HITBOX_FILLED("option.cleartags.player_esp.hitbox_filled"),
        OUTLINE_ONLY("option.cleartags.player_esp.outline_only"),
        OUTLINE_FILLED("option.cleartags.player_esp.outline_filled");

        private final String translationKey;

        PlayerEspMode(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    public enum BreakIndicatorMode {
        OFF("option.cleartags.break_mode.off"),
        ONLY_OTHERS("option.cleartags.break_mode.only_others"),
        ONLY_SELF("option.cleartags.break_mode.only_self"),
        ALL("option.cleartags.break_mode.all");

        private final String translationKey;

        BreakIndicatorMode(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    public enum CropProtectMode {
        OFF("option.cleartags.crop_mode.off"),
        HOE_ONLY("option.cleartags.crop_mode.hoe_only"),
        ALL("option.cleartags.crop_mode.all");

        private final String translationKey;

        CropProtectMode(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    public enum SelfShaderMode {
        OFF("option.cleartags.self_shader.off"),
        OUTLINE_ONLY("option.cleartags.self_shader.outline_only"),
        OUTLINE_FILLED("option.cleartags.self_shader.outline_filled");

        private final String translationKey;

        SelfShaderMode(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    public enum FishReminderMode {
        OFF("option.cleartags.fish_reminder.off"),
        SOUND("option.cleartags.fish_reminder.sound"),
        TEXT_AND_SOUND("option.cleartags.fish_reminder.text_and_sound");

        private final String translationKey;

        FishReminderMode(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    public enum ItemEspMode {
        OFF("option.cleartags.item_esp.off"),
        HITBOX("option.cleartags.item_esp.on"),
        BOX_AND_NAME("option.cleartags.item_esp.on_and_name");

        private final String translationKey;

        ItemEspMode(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    public enum ItemEspStyle {
        HITBOX_OUTLINE("option.cleartags.item_esp_style.hitbox_outline"),
        HITBOX_FILLED("option.cleartags.item_esp_style.hitbox_filled"),
        OUTLINE_ONLY("option.cleartags.item_esp_style.outline_only"),
        OUTLINE_FILLED("option.cleartags.item_esp_style.outline_filled");

        private final String translationKey;

        ItemEspStyle(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    public static final class CommandShortcut {
        public String label = "";
        public String command = "";
        public String itemId = "";
        public boolean stopMovingAfterCommand = false;

        public CommandShortcut() {}

        public CommandShortcut(String label, String command, String itemId) {
            this.label = label;
            this.command = command;
            this.itemId = itemId;
            this.stopMovingAfterCommand = false;
        }

        public boolean isEmpty() {
            return command == null || command.isBlank();
        }
    }

    public static ClearTagsConfig get() {
        if (instance == null) {
            load();
        }
        return instance;
    }

    public static void load() {
        if (Files.exists(CONFIG_PATH)) {
            try {
                String json = Files.readString(CONFIG_PATH);
                ClearTagsConfig loaded = GSON.fromJson(json, ClearTagsConfig.class);
                instance = loaded != null ? loaded : new ClearTagsConfig();
                boolean migrated = instance.migrateIfNeeded();
                boolean fixedShortcuts = instance.ensureShortcutsInitialized();
                boolean fixedFriends = instance.ensureFriendsInitialized();
                instance.clamp();
                if (migrated || fixedShortcuts || fixedFriends) {
                    save();
                }
                return;
            } catch (Exception e) {
                LOGGER.warn("Failed to load ClearTags config, using defaults", e);
            }
        }
        instance = new ClearTagsConfig();
        instance.configVersion = CURRENT_CONFIG_VERSION;
        instance.ensureShortcutsInitialized();
        instance.ensureFriendsInitialized();
        save();
    }

    public static void save() {
        if (instance == null) {
            instance = new ClearTagsConfig();
        }
        instance.ensureShortcutsInitialized();
        instance.ensureFriendsInitialized();
        instance.clamp();
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.writeString(CONFIG_PATH, GSON.toJson(instance));
        } catch (IOException e) {
            LOGGER.error("Failed to save ClearTags config", e);
        }
    }

    public boolean isFriend(String playerName) {
        if (playerName == null || playerName.isBlank()) return false;
        ensureFriendsInitialized();
        for (String friend : friends) {
            if (friend.equalsIgnoreCase(playerName)) {
                return true;
            }
        }
        return false;
    }

    public boolean addFriend(String playerName) {
        if (playerName == null) return false;
        String trimmed = playerName.trim();
        if (trimmed.isEmpty() || isFriend(trimmed)) return false;
        friends.add(trimmed);
        save();
        return true;
    }

    public boolean removeFriend(String playerName) {
        if (playerName == null || playerName.isBlank()) return false;
        ensureFriendsInitialized();
        boolean removed = friends.removeIf(f -> f.equalsIgnoreCase(playerName.trim()));
        if (removed) {
            save();
        }
        return removed;
    }

    /**
     * Toggles friend status. Returns true if added, false if removed.
     */
    public boolean toggleFriend(String playerName) {
        if (isFriend(playerName)) {
            removeFriend(playerName);
            return false;
        } else {
            addFriend(playerName);
            return true;
        }
    }

    private boolean migrateIfNeeded() {
        if (configVersion < CURRENT_CONFIG_VERSION) {
            nearTagScale = 1.30f;
            farTagScale = 0.55f;
            configVersion = CURRENT_CONFIG_VERSION;
            return true;
        }
        return false;
    }

    private boolean ensureFriendsInitialized() {
        if (friends == null) {
            friends = new ArrayList<>();
            return true;
        }
        boolean changed = friends.removeIf(f -> f == null || f.isBlank());
        return changed;
    }

    private boolean ensureShortcutsInitialized() {
        boolean changed = false;
        if (shortcuts == null) {
            shortcuts = new ArrayList<>(SHORTCUT_SLOT_COUNT);
            shortcuts.add(new CommandShortcut("Spawn", "/spawn", "minecraft:compass"));
            shortcuts.add(new CommandShortcut("Home", "/home", "minecraft:red_bed"));
            shortcuts.add(new CommandShortcut("RTP", "/rtp", "minecraft:ender_pearl"));
            while (shortcuts.size() < SHORTCUT_SLOT_COUNT) {
                shortcuts.add(new CommandShortcut());
            }
            changed = true;
        } else {
            for (int i = 0; i < shortcuts.size(); i++) {
                if (shortcuts.get(i) == null) {
                    shortcuts.set(i, new CommandShortcut());
                    changed = true;
                }
            }
            while (shortcuts.size() < SHORTCUT_SLOT_COUNT) {
                shortcuts.add(new CommandShortcut());
                changed = true;
            }
            if (shortcuts.size() > SHORTCUT_SLOT_COUNT) {
                shortcuts = new ArrayList<>(shortcuts.subList(0, SHORTCUT_SLOT_COUNT));
                changed = true;
            }
        }
        return changed;
    }

    private void clamp() {
        nearTagScale = clampScale(nearTagScale, 1.30f);
        farTagScale = clampScale(farTagScale, 0.55f);
        stopMoveGraceTicks = Math.max(MIN_STOP_GRACE_TICKS, Math.min(MAX_STOP_GRACE_TICKS, stopMoveGraceTicks));
        if (playerEspMode == null) {
            playerEspMode = showSkeleton ? PlayerEspMode.SKELETON : PlayerEspMode.OFF;
        }
        showSkeleton = (playerEspMode == PlayerEspMode.SKELETON);
        if (breakIndicatorMode == null) {
            breakIndicatorMode = BreakIndicatorMode.ALL;
        }
        if (cropProtectMode == null) {
            cropProtectMode = CropProtectMode.HOE_ONLY;
        }
        if (fishReminderMode == null) {
            fishReminderMode = FishReminderMode.OFF;
        }
        if (selfShaderMode == null) {
            selfShaderMode = SelfShaderMode.OFF;
        }
        if (Float.isNaN(gammaOverride) || Float.isInfinite(gammaOverride)) {
            gammaOverride = 0.0f;
        }
        gammaOverride = Math.max(MIN_GAMMA, Math.min(MAX_GAMMA, gammaOverride));
        if (itemEspMode == null) {
            itemEspMode = ItemEspMode.OFF;
        }
        if (itemEspStyle == null) {
            itemEspStyle = ItemEspStyle.OUTLINE_ONLY;
        }
        itemEspOutlineWidth = Math.max(MIN_OUTLINE_WIDTH, Math.min(MAX_OUTLINE_WIDTH, itemEspOutlineWidth));
    }

    private static float clampScale(float value, float fallback) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            return fallback;
        }
        return Math.max(MIN_SCALE_LIMIT, Math.min(MAX_SCALE_LIMIT, value));
    }
}
