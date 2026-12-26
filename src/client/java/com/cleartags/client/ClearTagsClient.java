package com.cleartags.client;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.BlockSearchMode;
import com.cleartags.client.config.ClearTagsConfig.ParticleEspMode;
import com.cleartags.client.gui.ChestSearchScreen;
import com.cleartags.client.gui.ClearTagsConfigScreen;
import com.cleartags.client.gui.CommandShortcutScreen;
import com.cleartags.client.gui.HudEditorScreen;
import com.cleartags.client.gui.RadialShortcutScreen;
import com.cleartags.client.gui.WaypointEditScreen;
import com.cleartags.client.gui.WaypointListScreen;
import com.cleartags.client.render.AntiBotFilter;
import com.cleartags.client.render.BlockSearcherRenderer;
import com.cleartags.client.render.NametagHudRenderer;
import com.cleartags.client.render.ParticleBlockEspRenderer;
import com.cleartags.client.util.ChestSearchManager;
import com.cleartags.client.util.DiscordRpcManager;
import com.cleartags.client.util.DurabilityProtectionHelper;
import com.cleartags.client.util.FriendPresenceTracker;
import com.cleartags.client.util.TpsTracker;
import com.cleartags.client.util.UpdateChecker;
import com.cleartags.client.util.WaypointManager;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Optional;
import java.util.Set;

public class ClearTagsClient implements ClientModInitializer {
    public static final String MOD_ID = "cleartags";

    private static KeyMapping configKey;
    private static KeyMapping shortcutKey;
    private static KeyMapping radialKey;
    private static KeyMapping chestSearchKey;
    private static KeyMapping quickWaypointKey;
    private static KeyMapping waypointListKey;
    private static KeyMapping hudEditorKey;
    private static KeyMapping toggleNametagsKey;
    private static KeyMapping toggleFullbrightKey;
    private static KeyMapping cycleParticleEspKey;
    private static KeyMapping cycleBlockSearchKey;

    private static final Set<KeyMapping> latchedReleaseKeys = Collections.newSetFromMap(new IdentityHashMap<>());
    private static int stopMoveGraceTicks = 0;

    @Override
    public void onInitializeClient() {
        ClearTagsConfig.load();
        UpdateChecker.startAsyncCheck();
        DiscordRpcManager.start();
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            ChestSearchManager.saveIfDirty();
            DiscordRpcManager.shutdown();
        });
        Runtime.getRuntime().addShutdownHook(new Thread(DiscordRpcManager::shutdown, "ClearTags-DiscordRPC-Shutdown"));

        KeyMapping.Category category = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath(MOD_ID, "main")
        );

        configKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.cleartags.config",
            InputConstants.Type.KEYBOARD,
            InputConstants.KEY_K,
            category
        ));

        shortcutKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.cleartags.shortcuts",
            InputConstants.Type.KEYBOARD,
            InputConstants.KEY_G,
            category
        ));

        radialKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.cleartags.radial",
            InputConstants.Type.KEYBOARD,
            InputConstants.KEY_X,
            category
        ));

        chestSearchKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.cleartags.chest_search",
            InputConstants.Type.KEYBOARD,
            InputConstants.UNKNOWN.getValue(),
            category
        ));

        quickWaypointKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.cleartags.waypoint_quick",
            InputConstants.Type.KEYBOARD,
            InputConstants.UNKNOWN.getValue(),
            category
        ));

        waypointListKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.cleartags.waypoint_list",
            InputConstants.Type.KEYBOARD,
            InputConstants.UNKNOWN.getValue(),
            category
        ));

        hudEditorKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.cleartags.hud_editor",
            InputConstants.Type.KEYBOARD,
            InputConstants.UNKNOWN.getValue(),
            category
        ));

        toggleNametagsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.cleartags.toggle_nametags",
            InputConstants.Type.KEYBOARD,
            InputConstants.UNKNOWN.getValue(),
            category
        ));

        toggleFullbrightKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.cleartags.toggle_fullbright",
            InputConstants.Type.KEYBOARD,
            InputConstants.UNKNOWN.getValue(),
            category
        ));

        cycleParticleEspKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.cleartags.cycle_particle_esp",
            InputConstants.Type.KEYBOARD,
            InputConstants.UNKNOWN.getValue(),
            category
        ));

        cycleBlockSearchKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.cleartags.cycle_block_search",
            InputConstants.Type.KEYBOARD,
            InputConstants.UNKNOWN.getValue(),
            category
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null || client.player == null) {
                onWorldTransition();
            } else {
                tickStopMoveLatch();
            }
            TpsTracker.onClientTick(client);
            DurabilityProtectionHelper.onClientTick(client);
            ChestSearchManager.onClientTick(client);
            BlockSearcherRenderer.onClientTick(client);
            WaypointManager.onClientTick(client);
            DiscordRpcManager.onClientTick(client);
            FriendPresenceTracker.onClientTick(client);
            UpdateChecker.onClientTick(client);

            while (configKey.consumeClick()) {
                if (client.player != null && client.gui.screen() == null) {
                    client.gui.setScreen(new ClearTagsConfigScreen(null));
                }
            }

            while (shortcutKey.consumeClick()) {
                if (client.player != null && client.gui.screen() == null) {
                    client.gui.setScreen(new CommandShortcutScreen(null));
                }
            }

            while (radialKey.consumeClick()) {
                if (client.player != null && client.gui.screen() == null) {
                    client.gui.setScreen(new RadialShortcutScreen(radialKey));
                }
            }

            while (chestSearchKey.consumeClick()) {
                if (client.player != null && client.gui.screen() == null) {
                    client.gui.setScreen(new ChestSearchScreen(null));
                }
            }

            while (quickWaypointKey.consumeClick()) {
                if (client.player != null && client.gui.screen() == null) {
                    client.gui.setScreen(new WaypointEditScreen(null, null));
                }
            }

            while (waypointListKey.consumeClick()) {
                if (client.player != null && client.gui.screen() == null) {
                    client.gui.setScreen(new WaypointListScreen(null));
                }
            }

            while (hudEditorKey.consumeClick()) {
                if (client.player != null && client.gui.screen() == null) {
                    client.gui.setScreen(new HudEditorScreen(null));
                }
            }

            while (toggleNametagsKey.consumeClick()) {
                if (client.player != null) {
                    ClearTagsConfig cfg = ClearTagsConfig.get();
                    cfg.enabled = !cfg.enabled;
                    ClearTagsConfig.save();
                    client.player.sendOverlayMessage(
                        Component.translatable("option.cleartags.enabled").append(": " + (cfg.enabled ? "ON" : "OFF"))
                            .withStyle(cfg.enabled ? ChatFormatting.AQUA : ChatFormatting.GRAY)
                    );
                }
            }

            while (toggleFullbrightKey.consumeClick()) {
                if (client.player != null) {
                    ClearTagsConfig cfg = ClearTagsConfig.get();
                    cfg.gammaOverride = cfg.gammaOverride > 0.0f ? 0.0f : 15.0f;
                    ClearTagsConfig.save();
                    boolean on = cfg.gammaOverride > 0.0f;
                    client.player.sendOverlayMessage(
                        Component.literal("Fullbright: " + (on ? "1500%" : "Default"))
                            .withStyle(on ? ChatFormatting.YELLOW : ChatFormatting.GRAY)
                    );
                }
            }

            while (cycleParticleEspKey.consumeClick()) {
                if (client.player != null) {
                    ClearTagsConfig cfg = ClearTagsConfig.get();
                    ParticleEspMode[] vals = ParticleEspMode.values();
                    ParticleEspMode next = vals[(cfg.particleEspMode.ordinal() + 1) % vals.length];
                    cfg.particleEspMode = next;
                    cfg.particleBlockEsp = (next != ParticleEspMode.OFF);
                    if (next == ParticleEspMode.OFF) ParticleBlockEspRenderer.clear();
                    ClearTagsConfig.save();
                    client.player.sendOverlayMessage(
                        Component.translatable("option.cleartags.particle_block_esp").append(": ")
                            .append(Component.translatable(next.translationKey()))
                            .withStyle(next == ParticleEspMode.OFF ? ChatFormatting.GRAY : ChatFormatting.AQUA)
                    );
                }
            }

            while (cycleBlockSearchKey.consumeClick()) {
                if (client.player != null) {
                    ClearTagsConfig cfg = ClearTagsConfig.get();
                    BlockSearchMode[] vals = BlockSearchMode.values();
                    BlockSearchMode next = vals[(cfg.blockSearchMode.ordinal() + 1) % vals.length];
                    cfg.blockSearchMode = next;
                    if (next == BlockSearchMode.OFF) BlockSearcherRenderer.clear();
                    else BlockSearcherRenderer.markRulesDirty();
                    ClearTagsConfig.save();
                    client.player.sendOverlayMessage(
                        Component.translatable("option.cleartags.block_search").append(": ")
                            .append(Component.translatable(next.translationKey()))
                            .withStyle(next == BlockSearchMode.OFF ? ChatFormatting.GRAY : ChatFormatting.AQUA)
                    );
                }
            }
        });

        HudElementRegistry.attachElementBefore(
            VanillaHudElements.CHAT,
            Identifier.fromNamespaceAndPath(MOD_ID, "nametags"),
            NametagHudRenderer::extract
        );
    }

    public static boolean shouldRenderFor(Minecraft mc, AbstractClientPlayer player) {
        return shouldRenderFor(mc, player, 1.0f);
    }

    public static boolean shouldRenderFor(Minecraft mc, AbstractClientPlayer player, float partialTick) {
        return ClearTagsConfig.get().enabled && isTrackedPlayer(mc, player, partialTick);
    }

    public static boolean isTrackedPlayer(Minecraft mc, AbstractClientPlayer player, float partialTick) {
        ClearTagsConfig cfg = ClearTagsConfig.get();
        if (player.isRemoved()) return false;

        if (player == mc.player) {
            if (!cfg.showSelf) return false;
            var camera = mc.gameRenderer.mainCamera();
            if (!camera.isInitialized()) return false;
            // Show own overlay in F5 third-person or Freecam (detached camera or camera moved away from own eyes)
            return camera.isDetached()
                || camera.position().distanceToSqr(player.getEyePosition(partialTick)) > 0.25;
        }

        if (!cfg.showInvisible && player.isInvisible()) return false;
        if (cfg.antiBot && AntiBotFilter.isBot(mc, player)) return false;
        return true;
    }

    public static void onWorldTransition() {
        latchedReleaseKeys.clear();
        stopMoveGraceTicks = 0;
        RadialShortcutScreen.clearActive();
    }

    public static void triggerStopMoving(Minecraft mc) {
        KeyMapping.releaseAll();
        if (mc.player != null) {
            mc.player.setSprinting(false);
        }

        latchedReleaseKeys.clear();
        stopMoveGraceTicks = ClearTagsConfig.get().stopMoveGraceTicks;

        if (mc.options != null) {
            Options opt = mc.options;
            KeyMapping[] moveKeys = {
                opt.keyUp, opt.keyDown, opt.keyLeft, opt.keyRight,
                opt.keyJump, opt.keyShift, opt.keySprint
            };
            for (KeyMapping key : moveKeys) {
                key.setDown(false);
                InputConstants.Key bound = KeyMappingHelper.getBoundKeyOf(key);
                if (bound.getType() == InputConstants.Type.KEYBOARD && InputConstants.isKeyDown(bound.getValue())) {
                    latchedReleaseKeys.add(key);
                }
            }
        }
    }

    private static void tickStopMoveLatch() {
        if (stopMoveGraceTicks > 0) {
            stopMoveGraceTicks--;
        }
        if (latchedReleaseKeys.isEmpty()) return;

        Iterator<KeyMapping> it = latchedReleaseKeys.iterator();
        while (it.hasNext()) {
            KeyMapping key = it.next();
            InputConstants.Key bound = KeyMappingHelper.getBoundKeyOf(key);
            if (bound.getType() != InputConstants.Type.KEYBOARD || !InputConstants.isKeyDown(bound.getValue())) {
                it.remove();
            }
        }
    }

    public static boolean isMovementKeySuppressed(Options options, KeyMapping key) {
        if (!isMovementKey(options, key)) return false;
        return stopMoveGraceTicks > 0 || latchedReleaseKeys.contains(key);
    }

    public static boolean isMovementKey(Options options, KeyMapping key) {
        return key == options.keyUp
            || key == options.keyDown
            || key == options.keyLeft
            || key == options.keyRight
            || key == options.keyJump
            || key == options.keyShift
            || key == options.keySprint;
    }

    private static final double MCF_MAX_RANGE = 12.0;

    /**
     * Middle-Click Friend (MCF): checks direct crosshair entity first, then raycasts up to 12 blocks
     * (respecting block occlusion so middle-clicking blocks never friends players behind walls).
     * Returns true if a player was targeted and toggled.
     */
    public static boolean tryMiddleClickFriend(Minecraft mc) {
        if (mc.level == null || mc.player == null) return false;

        ClearTagsConfig cfg = ClearTagsConfig.get();
        AbstractClientPlayer target = null;

        if (mc.crosshairPickEntity instanceof AbstractClientPlayer picked && picked != mc.player) {
            if (!cfg.antiBot || !AntiBotFilter.isBot(mc, picked)) {
                target = picked;
            }
        }

        if (target == null) {
            Camera camera = mc.gameRenderer.mainCamera();
            if (camera.isInitialized()) {
                Vec3 start = camera.position();
                double maxRange = MCF_MAX_RANGE;
                if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK) {
                    maxRange = Math.min(maxRange, start.distanceTo(mc.hitResult.getLocation()));
                }

                Vector3fc fwd = camera.forwardVector();
                Vec3 end = start.add(fwd.x() * maxRange, fwd.y() * maxRange, fwd.z() * maxRange);

                double bestDistSq = maxRange * maxRange;
                for (AbstractClientPlayer candidate : mc.level.players()) {
                    if (candidate == mc.player || candidate.isRemoved()) continue;
                    if (cfg.antiBot && AntiBotFilter.isBot(mc, candidate)) continue;

                    Optional<Vec3> hit = candidate.getBoundingBox().inflate(0.15).clip(start, end);
                    if (hit.isPresent()) {
                        double distSq = start.distanceToSqr(hit.get());
                        if (distSq < bestDistSq) {
                            bestDistSq = distSq;
                            target = candidate;
                        }
                    }
                }
            }
        }

        if (target == null) return false;

        String name = target.getName().getString();
        boolean added = cfg.toggleFriend(name);
        Component msg = added
            ? Component.translatable("message.cleartags.friend_added", name).withStyle(ChatFormatting.AQUA)
            : Component.translatable("message.cleartags.friend_removed", name).withStyle(ChatFormatting.RED);
        mc.player.sendOverlayMessage(msg);
        return true;
    }
}
