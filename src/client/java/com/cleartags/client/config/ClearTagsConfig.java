package com.cleartags.client.config;

import com.cleartags.client.util.FriendPresenceTracker;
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
    public static final float MIN_WORLD_LABEL_SCALE = 0.15f;
    public static final float MAX_WORLD_LABEL_SCALE = 2.50f;
    public static final int SHORTCUT_SLOT_COUNT = 12; // 4 x 3 grid
    public static final int MIN_STOP_GRACE_TICKS = 0;
    public static final int MAX_STOP_GRACE_TICKS = 4;
    public static final int MIN_OUTLINE_WIDTH = 1;
    public static final int MAX_OUTLINE_WIDTH = 4;
    public static final int MIN_CHEST_PRUNE_RANGE = 4;
    public static final int MAX_CHEST_PRUNE_RANGE = 128;
    public static final int MIN_CHEST_SIGHT_RANGE = 2;
    public static final int MAX_CHEST_SIGHT_RANGE = 32;
    public static final float MIN_GAMMA = 0.0f;  // 0% = Default (vanilla brightness)
    public static final float MAX_GAMMA = 15.0f; // 1500% = Fullbright
    public static final String DEFAULT_DISCORD_RPC_CLIENT_ID = "1582695390497742890";
    private static final int CURRENT_CONFIG_VERSION = 8;

    private static final Logger LOGGER = LoggerFactory.getLogger("cleartags");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("cleartags.json");
    private static final Path CONFIG_DIR = FabricLoader.getInstance().getConfigDir().resolve("cleartags");

    private static ClearTagsConfig instance;

    public boolean enabled = false;
    public boolean showItems = true;
    public DurabilityDisplayMode durabilityDisplayMode = DurabilityDisplayMode.VANILLA;
    public boolean showEnchants = true; // legacy boolean kept for seamless migration -> enchantDisplayMode
    public EnchantDisplayMode enchantDisplayMode = null;
    public boolean showGameMode = true;
    public boolean showPing = true;
    public boolean showHealth = true;
    public boolean antiBot = true;
    public boolean showTracers = false;
    public boolean showSkeleton = false; // legacy field kept for config migration -> playerEspMode
    public PlayerEspMode playerEspMode = null;
    public boolean showSelf = true;
    public boolean showInvisible = true;

    public int configVersion = 0;
    public boolean autoScale = true;
    public float nearTagScale = 1.90f;
    public float farTagScale = 0.95f;

    // Utility & Friends (Page 2)
    public boolean autoSprint = true;
    public boolean autoCopyScreenshot = true;
    public boolean altClickCopyChat = true;
    public boolean infiniteChat = true;
    public BreakIndicatorMode breakIndicatorMode = BreakIndicatorMode.ALL;
    public boolean breakIndicatorThroughWalls = false;
    public CropProtectMode cropProtectMode = CropProtectMode.HOE_ONLY;
    public AmethystProtectMode amethystProtectMode = AmethystProtectMode.OFF;
    public boolean preventHoeBreakFarmland = false;
    public boolean preventHoeTill = false;
    public boolean preventShovelPath = false;
    public boolean preventAxeStrip = false;
    public boolean preventAxeScrapeCopper = false;
    public boolean preventAxeBreakStems = false;
    public boolean particleBlockEsp = false; // legacy boolean kept for seamless migration -> particleEspMode
    public ParticleEspMode particleEspMode = null;
    public List<String> particleBlockBlacklist = null;
    public boolean chatReminder = true;
    public FishReminderMode fishReminderMode = FishReminderMode.OFF;
    public SelfShaderMode selfShaderMode = SelfShaderMode.OFF;
    public float gammaOverride = 0.0f; // 0.0f = Default (vanilla), up to 15.0f (1500% fullbright)
    public ItemEspMode itemEspMode = ItemEspMode.OFF;
    public ItemEspStyle itemEspStyle = ItemEspStyle.OUTLINE_ONLY;
    public boolean itemEspItemColor = true;
    public int itemEspOutlineWidth = 2; // 1..4 px
    public float itemLabelNearScale = 1.30f;
    public float itemLabelFarScale = 0.80f;
    public int stopMoveGraceTicks = 0; // 0 (off) to 4 ticks (0.20s)
    public boolean mcfEnabled = true;
    public boolean showFriendTracers = false;
    public boolean showTabFriends = true;
    public boolean discordRpcEnabled = true;
    public boolean discordRpcShowServerIcon = true;
    public String discordRpcClientId = ""; // blank = use built-in DEFAULT_DISCORD_RPC_CLIENT_ID
    public String discordRpcLargeImageKey = "default_icon";
    public String discordRpcSmallImageKey = "minecraft_icon";
    public List<String> friends = null;
    public List<CommandShortcut> shortcuts = null;

    // v1.1.0a Features: Durability, Chat Keywords, Chest Search, Shulker Viewer, Block Searcher, Waypoints, Mini HUD, Profiles
    public boolean toolSaverEnabled = true;
    public boolean armorAlertEnabled = true;
    public boolean chestSearchEnabled = true;
    public ChestSearchScope chestSearchScope = ChestSearchScope.ALL;
    public boolean chestShowEnderChest = true;
    public boolean chestAntiFakeContainers = true;
    public boolean chestAutoPrune = true; // legacy boolean migrated -> chestAutoPruneMode
    public ChestAutoPruneMode chestAutoPruneMode = null;
    public int chestAutoPruneRange = 16;      // 4..128 blocks (used when chestAutoPruneMode == DISTANCE)
    public int chestAutoPruneSightRange = 8;  // 2..32 blocks (used when chestAutoPruneMode == IN_SIGHT)
    public float chestLabelNearScale = 1.20f;
    public float chestLabelFarScale = 0.80f;
    public boolean shulkerViewerEnabled = true;
    public HoverHighlightMode hoverHighlightMode = HoverHighlightMode.OFF;
    public BlockSearchMode blockSearchMode = BlockSearchMode.OFF;
    public List<BlockSearchEntry> blockSearchTargets = null;
    public boolean waypointsEnabled = true;
    public boolean waypointLabelOnlyOnLook = true;
    public float waypointLabelNearScale = 1.10f;
    public float waypointLabelFarScale = 0.80f;
    public boolean deathMarkerEnabled = true;
    public List<Waypoint> waypoints = null;
    public List<ChatKeywordRule> chatKeywordRules = null;
    public boolean miniHudEnabled = false;
    public boolean hudSnapToGrid = true;
    public boolean hudShowBackground = true;
    public HudBorderStyle hudBorderStyle = HudBorderStyle.BAR;
    public ArmorHudStyle hudArmorStyle = ArmorHudStyle.VERTICAL;
    public HudWidgetConfig hudArmor = null;
    public HudWidgetConfig hudPotions = null;
    public HudWidgetConfig hudCoords = null;
    public HudWidgetConfig hudPerf = null;
    public HudWidgetConfig hudServerLag = null;
    public String activeProfileName = "";

    public enum DurabilityDisplayMode {
        OFF("option.cleartags.durability_mode.off"),
        VANILLA("option.cleartags.durability_mode.vanilla"),
        PERCENTAGE("option.cleartags.durability_mode.percentage"),
        ALL("option.cleartags.durability_mode.all");

        private final String translationKey;

        DurabilityDisplayMode(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    public enum EnchantDisplayMode {
        OFF("option.cleartags.enchants_mode.off"),
        NORMAL("option.cleartags.enchants_mode.normal"),
        COMPACT("option.cleartags.enchants_mode.compact");

        private final String translationKey;

        EnchantDisplayMode(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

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

    public enum AmethystProtectMode {
        OFF("option.cleartags.amethyst_mode.off"),
        BUDDING_ONLY("option.cleartags.amethyst_mode.budding_only"),
        ALL("option.cleartags.amethyst_mode.all");

        private final String translationKey;

        AmethystProtectMode(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    public enum ParticleEspMode {
        OFF("option.cleartags.particle_esp.off"),
        NORMAL("option.cleartags.particle_esp.normal"),
        XRAY("option.cleartags.particle_esp.xray");

        private final String translationKey;

        ParticleEspMode(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    public enum BlockSearchMode {
        OFF("option.cleartags.block_search.off"),
        NORMAL("option.cleartags.block_search.normal"),
        XRAY("option.cleartags.block_search.xray");

        private final String translationKey;

        BlockSearchMode(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    public enum HudBorderStyle {
        BAR("option.cleartags.hud_border.bar"),
        FULL("option.cleartags.hud_border.full"),
        OFF("option.cleartags.hud_border.off");

        private final String translationKey;

        HudBorderStyle(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    public enum ArmorHudStyle {
        VERTICAL("option.cleartags.hud_armor_style.vertical"),
        HOTBAR("option.cleartags.hud_armor_style.hotbar");

        private final String translationKey;

        ArmorHudStyle(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    public enum HoverHighlightMode {
        OFF("option.cleartags.hover_highlight.off"),
        NORMAL("option.cleartags.hover_highlight.normal"),
        STRICT("option.cleartags.hover_highlight.strict"),
        VERY_STRICT("option.cleartags.hover_highlight.very_strict");

        private final String translationKey;

        HoverHighlightMode(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    public enum ChestSearchScope {
        ALL("option.cleartags.chest_scope.all"),
        DESC("option.cleartags.chest_scope.desc"),
        NAME("option.cleartags.chest_scope.name");

        private final String translationKey;

        ChestSearchScope(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }

        public ChestSearchScope next() {
            ChestSearchScope[] vals = values();
            return vals[(ordinal() + 1) % vals.length];
        }
    }

    public enum ChestAutoPruneMode {
        OFF("option.cleartags.chest_prune.off"),
        IN_SIGHT("option.cleartags.chest_prune.in_sight"),
        DISTANCE("option.cleartags.chest_prune.distance");

        private final String translationKey;

        ChestAutoPruneMode(String translationKey) {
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

    public static final class ChatKeywordRule {
        public String keyword = "";
        public int colorRgb = 0xFFD700;
        public boolean playSound = true;
        public boolean enabled = true;

        public ChatKeywordRule() {}

        public ChatKeywordRule(String keyword, int colorRgb, boolean playSound, boolean enabled) {
            this.keyword = keyword;
            this.colorRgb = colorRgb & 0xFFFFFF;
            this.playSound = playSound;
            this.enabled = enabled;
        }
    }

    public static final class BlockSearchEntry {
        public String pattern = "";
        public int colorRgb = 0x55FFFF;
        public boolean enabled = true;

        public BlockSearchEntry() {}

        public BlockSearchEntry(String pattern, int colorRgb, boolean enabled) {
            this.pattern = pattern;
            this.colorRgb = colorRgb & 0xFFFFFF;
            this.enabled = enabled;
        }
    }

    public static final class Waypoint {
        public String id = "";
        public String name = "Waypoint";
        public int x;
        public int y;
        public int z;
        public String dimension = "minecraft:overworld";
        public String worldKey = "*";
        public int colorRgb = 0x55FFFF;
        public boolean visible = true;
        public boolean deathPoint = false;

        public Waypoint() {}

        public Waypoint(String id, String name, int x, int y, int z, String dimension, String worldKey, int colorRgb, boolean visible, boolean deathPoint) {
            this.id = id;
            this.name = name;
            this.x = x;
            this.y = y;
            this.z = z;
            this.dimension = dimension;
            this.worldKey = worldKey;
            this.colorRgb = colorRgb & 0xFFFFFF;
            this.visible = visible;
            this.deathPoint = deathPoint;
        }
    }

    public static final class HudWidgetConfig {
        public boolean enabled = true;
        public float xRatio = 0.02f;
        public float yRatio = 0.02f;

        public HudWidgetConfig() {}

        public HudWidgetConfig(boolean enabled, float xRatio, float yRatio) {
            this.enabled = enabled;
            this.xRatio = xRatio;
            this.yRatio = yRatio;
        }
    }

    public static Path getDataDir() {
        return CONFIG_DIR;
    }

    public static Gson gson() {
        return GSON;
    }

    public static void replaceFromProfile(ClearTagsConfig loaded, String profileName) {
        if (loaded == null) return;
        ClearTagsConfig prev = instance;
        // Preserve server-specific / social lists across visual & QoL profile switches
        if (prev != null) {
            loaded.friends = prev.friends != null ? new ArrayList<>(prev.friends) : new ArrayList<>();
            loaded.waypoints = prev.waypoints != null ? new ArrayList<>(prev.waypoints) : new ArrayList<>();
        }
        loaded.activeProfileName = profileName != null ? profileName : "";
        loaded.configVersion = CURRENT_CONFIG_VERSION;
        loaded.ensureAllCollectionsInitialized();
        loaded.clamp();
        instance = loaded;
        save();
    }

    public static void resetToDefaults() {
        ClearTagsConfig fresh = new ClearTagsConfig();
        if (instance != null) {
            fresh.friends = instance.friends != null ? new ArrayList<>(instance.friends) : new ArrayList<>();
            fresh.waypoints = instance.waypoints != null ? new ArrayList<>(instance.waypoints) : new ArrayList<>();
        }
        fresh.configVersion = CURRENT_CONFIG_VERSION;
        fresh.activeProfileName = "";
        fresh.ensureAllCollectionsInitialized();
        fresh.clamp();
        instance = fresh;
        save();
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
                boolean fixedCollections = instance.ensureAllCollectionsInitialized();
                instance.clamp();
                if (migrated || fixedCollections) {
                    save();
                }
                return;
            } catch (Exception e) {
                LOGGER.warn("Failed to load ClearTags config, using defaults", e);
            }
        }
        instance = new ClearTagsConfig();
        instance.configVersion = CURRENT_CONFIG_VERSION;
        instance.ensureAllCollectionsInitialized();
        save();
    }

    public static void save() {
        if (instance == null) {
            instance = new ClearTagsConfig();
        }
        instance.ensureAllCollectionsInitialized();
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
        FriendPresenceTracker.onFriendAdded(trimmed);
        save();
        return true;
    }

    public boolean removeFriend(String playerName) {
        if (playerName == null || playerName.isBlank()) return false;
        ensureFriendsInitialized();
        String trimmed = playerName.trim();
        boolean removed = friends.removeIf(f -> f.equalsIgnoreCase(trimmed));
        if (removed) {
            FriendPresenceTracker.onFriendRemoved(trimmed);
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
        boolean changed = false;
        if (configVersion < 4) {
            nearTagScale = 1.90f;
            farTagScale = 0.95f;
            changed = true;
        }
        if (configVersion < 5) {
            discordRpcEnabled = true;
            changed = true;
        }
        if (configVersion < 6) {
            if (DEFAULT_DISCORD_RPC_CLIENT_ID.equals(discordRpcClientId)) {
                discordRpcClientId = "";
                changed = true;
            }
        }
        if (configVersion < 7) {
            ensureParticleBlacklistInitialized();
            for (String def : createDefaultParticleExclusions()) {
                if (!hasParticleBlacklistEntry(def)) {
                    particleBlockBlacklist.add(def);
                    changed = true;
                }
            }
        }
        if (configVersion < CURRENT_CONFIG_VERSION) {
            configVersion = CURRENT_CONFIG_VERSION;
            changed = true;
        }
        return changed;
    }

    private boolean ensureFriendsInitialized() {
        if (friends == null) {
            friends = new ArrayList<>();
            return true;
        }
        boolean changed = friends.removeIf(f -> f == null || f.isBlank());
        return changed;
    }

    public static List<String> createDefaultParticleExclusions() {
        List<String> list = new ArrayList<>();
        // All-scope noise: block break/marker, items, rain/splash/bubbles/fishing, combat/explosions, ambient leaves/campfire
        list.add("particle:block_crumble");
        list.add("particle:block_marker");
        list.add("particle:dust_pillar");
        list.add("particle:dust_plume");
        list.add("particle:*item*");
        list.add("particle:egg_crack");
        list.add("particle:*bubble*");
        list.add("particle:rain");
        list.add("particle:splash");
        list.add("particle:fishing");
        list.add("particle:current_down");
        list.add("particle:lava");
        list.add("particle:*explosion*");
        list.add("particle:gust_emitter_*");
        list.add("particle:damage_indicator");
        list.add("particle:sweep_attack");
        list.add("particle:sonic_boom");
        list.add("particle:*leaves");
        list.add("particle:campfire_*");
        list.add("particle:crimson_spore");
        list.add("particle:warped_spore");
        list.add("particle:sneeze");
        list.add("particle:spit");
        list.add("particle:elder_guardian");
        list.add("particle:infested");
        list.add("particle:*_omen");
        list.add("particle:*_mob_growth");
        // Client-only noise (still allowed when sent by server plugins!)
        list.add("client:particle:block");
        list.add("client:particle:falling_*");
        list.add("client:particle:landing_*");
        list.add("client:particle:underwater");
        list.add("client:particle:dolphin");
        list.add("client:particle:nautilus");
        list.add("client:particle:*squid_ink");
        list.add("client:particle:crit");
        list.add("client:particle:enchanted_hit");
        list.add("client:particle:*effect");
        list.add("client:particle:totem_of_undying");
        list.add("client:particle:heart");
        list.add("client:particle:angry_villager");
        list.add("client:particle:poof");
        list.add("client:particle:cloud");
        list.add("client:particle:*gust");
        list.add("client:particle:firework");
        list.add("client:particle:flash");
        list.add("client:particle:snowflake");
        list.add("client:particle:firefly");
        list.add("client:particle:spore_blossom_air");
        list.add("client:particle:ominous_spawning");
        return list;
    }

    public static List<String> createDefaultParticleBlacklist() {
        List<String> defaults = new ArrayList<>();
        // Default block exclusions
        defaults.add("beehive");
        defaults.add("bee_nest");
        defaults.add("mycelium");
        defaults.add("spore_blossom");
        defaults.add("*torch");
        defaults.add("*campfire");
        defaults.add("*candle*");
        defaults.add("redstone_wire");
        defaults.add("repeater");
        defaults.add("comparator");
        defaults.add("redstone_ore");
        defaults.add("deepslate_redstone_ore");
        defaults.add("end_rod");
        // Default particle exclusions (fully editable & customizable!)
        defaults.addAll(createDefaultParticleExclusions());
        return defaults;
    }

    private boolean ensureParticleBlacklistInitialized() {
        if (particleBlockBlacklist == null) {
            particleBlockBlacklist = createDefaultParticleBlacklist();
            return true;
        }
        return particleBlockBlacklist.removeIf(s -> s == null || s.isBlank());
    }

    public enum BlacklistScope {
        ALL,
        CLIENT,
        SERVER;

        public BlacklistScope next() {
            return switch (this) {
                case ALL -> CLIENT;
                case CLIENT -> SERVER;
                case SERVER -> ALL;
            };
        }
    }

    public static BlacklistScope parseBlacklistScope(String raw) {
        if (raw == null) return BlacklistScope.ALL;
        String s = raw.trim().toLowerCase(java.util.Locale.ROOT);
        if (s.startsWith("client:")) return BlacklistScope.CLIENT;
        if (s.startsWith("server:")) return BlacklistScope.SERVER;
        return BlacklistScope.ALL;
    }

    public static String stripBlacklistScope(String raw) {
        if (raw == null) return "";
        String s = raw.trim().toLowerCase(java.util.Locale.ROOT);
        if (s.startsWith("client:")) {
            s = s.substring("client:".length()).trim();
        } else if (s.startsWith("server:")) {
            s = s.substring("server:".length()).trim();
        }
        return normalizeBlockPattern(s);
    }

    public static String formatBlacklistEntry(BlacklistScope scope, String pattern) {
        String clean = stripBlacklistScope(pattern);
        if (clean.isEmpty()) return "";
        return switch (scope) {
            case CLIENT -> "client:" + clean;
            case SERVER -> "server:" + clean;
            default -> clean;
        };
    }

    public boolean addParticleBlacklistEntry(String rawEntry) {
        if (rawEntry == null) return false;
        BlacklistScope scope = parseBlacklistScope(rawEntry);
        String cleanPattern = stripBlacklistScope(rawEntry);
        if (cleanPattern.isEmpty()) return false;
        ensureParticleBlacklistInitialized();
        for (String existing : particleBlockBlacklist) {
            if (stripBlacklistScope(existing).equals(cleanPattern)) {
                return false;
            }
        }
        particleBlockBlacklist.add(formatBlacklistEntry(scope, cleanPattern));
        save();
        return true;
    }

    public boolean removeParticleBlacklistEntry(String entry) {
        if (entry == null || entry.isBlank()) return false;
        ensureParticleBlacklistInitialized();
        String target = stripBlacklistScope(entry);
        boolean removed = particleBlockBlacklist.removeIf(e -> stripBlacklistScope(e).equals(target));
        if (removed) {
            save();
        }
        return removed;
    }

    public boolean cycleParticleBlacklistScope(String entry) {
        if (entry == null || entry.isBlank()) return false;
        ensureParticleBlacklistInitialized();
        String target = stripBlacklistScope(entry);
        for (int i = 0; i < particleBlockBlacklist.size(); i++) {
            String cur = particleBlockBlacklist.get(i);
            if (stripBlacklistScope(cur).equals(target)) {
                BlacklistScope next = parseBlacklistScope(cur).next();
                particleBlockBlacklist.set(i, formatBlacklistEntry(next, target));
                save();
                return true;
            }
        }
        return false;
    }

    public void resetParticleBlacklist() {
        particleBlockBlacklist = createDefaultParticleBlacklist();
        save();
    }

    private static boolean scopeApplies(BlacklistScope scope, boolean fromServerPacket) {
        return switch (scope) {
            case ALL -> true;
            case CLIENT -> !fromServerPacket;
            case SERVER -> fromServerPacket;
        };
    }

    public boolean isParticleBlockBlacklisted(String fullBlockId, String blockPath, boolean fromServerPacket) {
        ensureParticleBlacklistInitialized();
        if (particleBlockBlacklist.isEmpty()) return false;
        String lowerFull = fullBlockId != null ? fullBlockId.toLowerCase(java.util.Locale.ROOT) : "";
        String lowerPath = blockPath != null ? blockPath.toLowerCase(java.util.Locale.ROOT) : "";
        for (String raw : particleBlockBlacklist) {
            BlacklistScope scope = parseBlacklistScope(raw);
            if (!scopeApplies(scope, fromServerPacket)) continue;
            String pattern = stripBlacklistScope(raw);
            if (pattern.isEmpty() || pattern.startsWith("particle:")) continue;
            boolean hasNamespace = pattern.contains(":");
            String target = hasNamespace ? lowerFull : lowerPath;
            if (pattern.contains("*")) {
                if (matchesWildcard(target, pattern)) {
                    return true;
                }
            } else if (target.equals(pattern)) {
                return true;
            }
        }
        return false;
    }

    public boolean isParticleTypeBlacklisted(String fullParticleId, String particlePath, boolean fromServerPacket) {
        ensureParticleBlacklistInitialized();
        if (particleBlockBlacklist.isEmpty()) return false;
        String lowerFull = fullParticleId != null ? fullParticleId.toLowerCase(java.util.Locale.ROOT) : "";
        String lowerPath = particlePath != null ? particlePath.toLowerCase(java.util.Locale.ROOT) : "";
        for (String raw : particleBlockBlacklist) {
            BlacklistScope scope = parseBlacklistScope(raw);
            if (!scopeApplies(scope, fromServerPacket)) continue;
            String pattern = stripBlacklistScope(raw);
            if (!pattern.startsWith("particle:")) continue;
            String pPattern = pattern.substring("particle:".length()).trim();
            if (pPattern.startsWith("minecraft:")) {
                pPattern = pPattern.substring("minecraft:".length());
            }
            if (pPattern.isEmpty()) continue;
            boolean hasNamespace = pPattern.contains(":");
            String target = hasNamespace ? lowerFull : lowerPath;
            if (pPattern.contains("*")) {
                if (matchesWildcard(target, pPattern)) {
                    return true;
                }
            } else if (target.equals(pPattern)) {
                return true;
            }
        }
        return false;
    }

    public boolean hasParticleBlacklistEntry(String rawEntry) {
        if (rawEntry == null || rawEntry.isBlank()) return false;
        ensureParticleBlacklistInitialized();
        String target = stripBlacklistScope(rawEntry);
        for (String existing : particleBlockBlacklist) {
            if (stripBlacklistScope(existing).equals(target)) {
                return true;
            }
        }
        return false;
    }

    public boolean toggleParticleBlacklistEntry(String rawEntry) {
        if (hasParticleBlacklistEntry(rawEntry)) {
            removeParticleBlacklistEntry(rawEntry);
            return false;
        } else {
            addParticleBlacklistEntry(rawEntry);
            return true;
        }
    }

    private static String normalizeBlockPattern(String raw) {
        String s = raw.trim().toLowerCase(java.util.Locale.ROOT);
        if (s.startsWith("minecraft:")) {
            s = s.substring("minecraft:".length());
        }
        return s;
    }

    public static boolean matchesWildcardPattern(String text, String pattern) {
        return matchesWildcard(text, pattern);
    }

    private static boolean matchesWildcard(String text, String pattern) {
        int ti = 0;
        int pi = 0;
        int starIdx = -1;
        int matchIdx = 0;
        while (ti < text.length()) {
            if (pi < pattern.length() && pattern.charAt(pi) == text.charAt(ti)) {
                ti++;
                pi++;
            } else if (pi < pattern.length() && pattern.charAt(pi) == '*') {
                starIdx = pi++;
                matchIdx = ti;
            } else if (starIdx != -1) {
                pi = starIdx + 1;
                ti = ++matchIdx;
            } else {
                return false;
            }
        }
        while (pi < pattern.length() && pattern.charAt(pi) == '*') {
            pi++;
        }
        return pi == pattern.length();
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

    private boolean ensureAllCollectionsInitialized() {
        boolean changed = false;
        if (ensureShortcutsInitialized()) changed = true;
        if (ensureFriendsInitialized()) changed = true;
        if (ensureParticleBlacklistInitialized()) changed = true;
        if (chatKeywordRules == null) {
            chatKeywordRules = new ArrayList<>();
            changed = true;
        } else if (chatKeywordRules.removeIf(r -> r == null || r.keyword == null || r.keyword.isBlank())) {
            changed = true;
        }
        if (blockSearchTargets == null) {
            blockSearchTargets = new ArrayList<>();
            changed = true;
        } else if (blockSearchTargets.removeIf(e -> e == null || e.pattern == null || e.pattern.isBlank())) {
            changed = true;
        }
        if (waypoints == null) {
            waypoints = new ArrayList<>();
            changed = true;
        } else {
            if (waypoints.removeIf(w -> w == null || w.name == null)) changed = true;
            for (Waypoint w : waypoints) {
                if (w.id == null || w.id.isBlank()) {
                    w.id = java.util.UUID.randomUUID().toString();
                    changed = true;
                }
                if (w.dimension == null || w.dimension.isBlank()) {
                    w.dimension = "minecraft:overworld";
                    changed = true;
                }
                if (w.worldKey == null || w.worldKey.isBlank()) {
                    w.worldKey = "*";
                    changed = true;
                }
            }
        }
        if (hudArmor == null) {
            hudArmor = new HudWidgetConfig(true, 0.015f, 0.36f);
            changed = true;
        }
        if (hudPotions == null) {
            hudPotions = new HudWidgetConfig(true, 0.015f, 0.62f);
            changed = true;
        }
        if (hudCoords == null) {
            hudCoords = new HudWidgetConfig(true, 0.015f, 0.02f);
            changed = true;
        }
        if (hudPerf == null) {
            hudPerf = new HudWidgetConfig(true, 0.015f, 0.13f);
            changed = true;
        }
        if (hudServerLag == null) {
            hudServerLag = new HudWidgetConfig(true, 0.38f, 0.06f);
            changed = true;
        }
        return changed;
    }

    public void resetHudLayout() {
        hudArmor = new HudWidgetConfig(true, 0.015f, 0.36f);
        hudPotions = new HudWidgetConfig(true, 0.015f, 0.62f);
        hudCoords = new HudWidgetConfig(true, 0.015f, 0.02f);
        hudPerf = new HudWidgetConfig(true, 0.015f, 0.13f);
        hudServerLag = new HudWidgetConfig(true, 0.38f, 0.06f);
        save();
    }

    private void clamp() {
        nearTagScale = clampScale(nearTagScale, 1.90f);
        farTagScale = clampScale(farTagScale, 0.95f);
        itemLabelNearScale = clampWorldLabelScale(itemLabelNearScale, 1.30f);
        itemLabelFarScale = clampWorldLabelScale(itemLabelFarScale, 0.80f);
        chestLabelNearScale = clampWorldLabelScale(chestLabelNearScale, 1.20f);
        chestLabelFarScale = clampWorldLabelScale(chestLabelFarScale, 0.80f);
        waypointLabelNearScale = clampWorldLabelScale(waypointLabelNearScale, 1.10f);
        waypointLabelFarScale = clampWorldLabelScale(waypointLabelFarScale, 0.80f);
        stopMoveGraceTicks = Math.max(MIN_STOP_GRACE_TICKS, Math.min(MAX_STOP_GRACE_TICKS, stopMoveGraceTicks));
        if (durabilityDisplayMode == null) {
            durabilityDisplayMode = DurabilityDisplayMode.VANILLA;
        }
        if (enchantDisplayMode == null) {
            enchantDisplayMode = showEnchants ? EnchantDisplayMode.NORMAL : EnchantDisplayMode.OFF;
        }
        showEnchants = (enchantDisplayMode != EnchantDisplayMode.OFF);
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
        if (amethystProtectMode == null) {
            amethystProtectMode = AmethystProtectMode.OFF;
        }
        if (particleEspMode == null) {
            particleEspMode = particleBlockEsp ? ParticleEspMode.NORMAL : ParticleEspMode.OFF;
        }
        particleBlockEsp = (particleEspMode != ParticleEspMode.OFF);
        if (blockSearchMode == null) {
            blockSearchMode = BlockSearchMode.OFF;
        }
        if (hudBorderStyle == null) {
            hudBorderStyle = HudBorderStyle.BAR;
        }
        if (hudArmorStyle == null) {
            hudArmorStyle = ArmorHudStyle.VERTICAL;
        }
        if (hoverHighlightMode == null) {
            hoverHighlightMode = HoverHighlightMode.OFF;
        }
        if (chestSearchScope == null) {
            chestSearchScope = ChestSearchScope.ALL;
        }
        if (chestAutoPruneMode == null) {
            chestAutoPruneMode = chestAutoPrune ? ChestAutoPruneMode.IN_SIGHT : ChestAutoPruneMode.OFF;
        }
        chestAutoPrune = (chestAutoPruneMode != ChestAutoPruneMode.OFF);
        chestAutoPruneRange = Math.max(MIN_CHEST_PRUNE_RANGE, Math.min(MAX_CHEST_PRUNE_RANGE, chestAutoPruneRange));
        chestAutoPruneSightRange = Math.max(MIN_CHEST_SIGHT_RANGE, Math.min(MAX_CHEST_SIGHT_RANGE, chestAutoPruneSightRange));
        if (activeProfileName == null) {
            activeProfileName = "";
        }
        clampHudWidget(hudArmor);
        clampHudWidget(hudPotions);
        clampHudWidget(hudCoords);
        clampHudWidget(hudPerf);
        clampHudWidget(hudServerLag);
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
        if (discordRpcClientId == null) {
            discordRpcClientId = "";
        } else if (DEFAULT_DISCORD_RPC_CLIENT_ID.equals(discordRpcClientId.trim())) {
            discordRpcClientId = "";
        }
        if (discordRpcLargeImageKey == null) {
            discordRpcLargeImageKey = "default_icon";
        }
        if (discordRpcSmallImageKey == null) {
            discordRpcSmallImageKey = "minecraft_icon";
        }
    }

    public String getEffectiveDiscordRpcClientId() {
        if (discordRpcClientId == null || discordRpcClientId.isBlank()) {
            return DEFAULT_DISCORD_RPC_CLIENT_ID;
        }
        return discordRpcClientId.trim();
    }

    private static void clampHudWidget(HudWidgetConfig w) {
        if (w == null) return;
        if (Float.isNaN(w.xRatio) || Float.isInfinite(w.xRatio)) w.xRatio = 0.02f;
        if (Float.isNaN(w.yRatio) || Float.isInfinite(w.yRatio)) w.yRatio = 0.02f;
        w.xRatio = Math.max(0.0f, Math.min(1.0f, w.xRatio));
        w.yRatio = Math.max(0.0f, Math.min(1.0f, w.yRatio));
    }

    private static float clampScale(float value, float fallback) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            return fallback;
        }
        return Math.max(MIN_SCALE_LIMIT, Math.min(MAX_SCALE_LIMIT, value));
    }

    private static float clampWorldLabelScale(float value, float fallback) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            return fallback;
        }
        return Math.max(MIN_WORLD_LABEL_SCALE, Math.min(MAX_WORLD_LABEL_SCALE, value));
    }
}
