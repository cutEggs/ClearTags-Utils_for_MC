package com.cleartags.client;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.gui.ClearTagsConfigScreen;
import com.cleartags.client.gui.CommandShortcutScreen;
import com.cleartags.client.gui.RadialShortcutScreen;
import com.cleartags.client.render.AntiBotFilter;
import com.cleartags.client.render.NametagHudRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Set;

public class ClearTagsClient implements ClientModInitializer {
    public static final String MOD_ID = "cleartags";

    private static KeyMapping toggleKey;
    private static KeyMapping configKey;
    private static KeyMapping shortcutKey;
    private static KeyMapping radialKey;

    private static final Set<KeyMapping> latchedReleaseKeys = Collections.newSetFromMap(new IdentityHashMap<>());
    private static int stopMoveGraceTicks = 0;

    @Override
    public void onInitializeClient() {
        ClearTagsConfig.load();

        KeyMapping.Category category = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath(MOD_ID, "main")
        );

        toggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.cleartags.toggle",
            InputConstants.Type.KEYBOARD,
            InputConstants.KEY_N,
            category
        ));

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

            while (toggleKey.consumeClick()) {
                ClearTagsConfig cfg = ClearTagsConfig.get();
                cfg.enabled = !cfg.enabled;
                ClearTagsConfig.save();
                if (client.player != null) {
                    client.player.sendOverlayMessage(
                        Component.translatable(cfg.enabled ? "message.cleartags.enabled" : "message.cleartags.disabled")
                    );
                }
            }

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
        ClearTagsConfig cfg = ClearTagsConfig.get();
        if (!cfg.enabled || player.isRemoved()) return false;

        if (player == mc.player) {
            if (!cfg.showSelf) return false;
            var camera = mc.gameRenderer.mainCamera();
            if (!camera.isInitialized()) return false;
            // Show own tag in F5 third-person or Freecam (detached camera or camera moved away from own eyes)
            return camera.isDetached()
                || camera.position().distanceToSqr(player.getEyePosition(partialTick)) > 0.25;
        }

        if (cfg.antiBot && AntiBotFilter.isBot(mc, player)) return false;
        return true;
    }

    public static void triggerStopMoving(Minecraft mc) {
        KeyMapping.releaseAll();
        if (mc.player != null) {
            mc.player.setSprinting(false);
        }

        latchedReleaseKeys.clear();
        stopMoveGraceTicks = 4; // ~200ms safety buffer against stray key presses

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
}
