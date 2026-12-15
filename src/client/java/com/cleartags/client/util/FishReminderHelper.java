package com.cleartags.client.util;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.FishReminderMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.projectile.FishingHook;
import org.joml.Matrix3x2fStack;

/**
 * Pure client-side fishing bite reminder (no automated input or packets).
 * Strictly listens to the player's own FishingHook DATA_BITING state transition (false -> true),
 * avoiding false positives from fake splashes, ambient water sounds, or nearby players.
 */
public final class FishReminderHelper {
    private static final long ALERT_DURATION_MS = 1800L;
    private static final long ALERT_FADE_MS = 400L;

    private static long alertEndMs = 0L;

    private FishReminderHelper() {}

    public static void onHookBiteState(FishingHook hook) {
        if (hook == null) return;
        ClearTagsConfig cfg = ClearTagsConfig.get();
        if (cfg.fishReminderMode == null || cfg.fishReminderMode == FishReminderMode.OFF) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.fishing != hook) return;

        // Play a crisp high bell ding so it's unmistakable and distinct from XP orb pickups
        mc.getSoundManager().play(
            SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.5f, 1.0f)
        );

        if (cfg.fishReminderMode == FishReminderMode.TEXT_AND_SOUND) {
            alertEndMs = System.currentTimeMillis() + ALERT_DURATION_MS;
        } else {
            alertEndMs = 0L;
        }
    }

    public static void renderHudAlert(GuiGraphicsExtractor graphics, Minecraft mc) {
        ClearTagsConfig cfg = ClearTagsConfig.get();
        if (cfg.fishReminderMode != FishReminderMode.TEXT_AND_SOUND) {
            alertEndMs = 0L;
            return;
        }
        if (alertEndMs <= 0L) return;

        // Clear immediately once the player has reeled in
        if (mc.player == null || mc.player.fishing == null) {
            alertEndMs = 0L;
            return;
        }

        long now = System.currentTimeMillis();
        long remaining = alertEndMs - now;
        if (remaining <= 0L) {
            alertEndMs = 0L;
            return;
        }

        float alphaFactor = remaining < ALERT_FADE_MS ? (float) remaining / ALERT_FADE_MS : 1.0f;
        int textAlpha = Math.max(8, Math.min(255, Math.round(255 * alphaFactor)));
        int bgAlpha = Math.max(0, Math.min(170, Math.round(160 * alphaFactor)));
        int borderAlpha = Math.max(0, Math.min(230, Math.round(220 * alphaFactor)));

        Component label = Component.translatable("message.cleartags.fish_bite");
        Font font = mc.font;
        int textW = font.width(label);
        int padX = 7;
        int padY = 4;
        int boxW = textW + padX * 2;
        int boxH = font.lineHeight + padY * 2;

        float scale = 1.25f;
        int centerX = graphics.guiWidth() / 2;
        int centerY = graphics.guiHeight() / 2 - 34;

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(centerX, centerY);
        pose.scale(scale, scale);

        int bx = -boxW / 2;
        int by = -boxH / 2;
        graphics.fill(bx, by, bx + boxW, by + boxH, (bgAlpha << 24));
        graphics.outline(bx, by, boxW, boxH, (borderAlpha << 24) | 0x55FFFF);
        graphics.text(font, label, bx + padX, by + padY + 1, (textAlpha << 24) | 0x55FFFF, true);

        pose.popMatrix();
    }
}
