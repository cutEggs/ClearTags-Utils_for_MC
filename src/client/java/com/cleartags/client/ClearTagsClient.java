package com.cleartags.client;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.gui.ClearTagsConfigScreen;
import com.cleartags.client.gui.CommandShortcutScreen;
import com.cleartags.client.gui.RadialShortcutScreen;
import com.cleartags.client.render.AntiBotFilter;
import com.cleartags.client.render.NametagHudRenderer;
import com.cleartags.client.util.DiscordRpcManager;
import com.cleartags.client.util.FriendPresenceTracker;
import com.cleartags.client.util.UpdateChecker;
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

    private static final Set<KeyMapping> latchedReleaseKeys = Collections.newSetFromMap(new IdentityHashMap<>());
    private static int stopMoveGraceTicks = 0;

    @Override
    public void onInitializeClient() {
        ClearTagsConfig.load();
        UpdateChecker.startAsyncCheck();
        DiscordRpcManager.start();
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> DiscordRpcManager.shutdown());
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

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            tickStopMoveLatch();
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
