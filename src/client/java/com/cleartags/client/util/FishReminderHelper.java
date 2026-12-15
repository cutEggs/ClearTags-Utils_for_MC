package com.cleartags.client.util;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.FishReminderMode;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2fStack;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Pure client-side fishing bite reminder (no automated input or packets).
 * Strictly listens to the player's own FishingHook DATA_BITING state transition (false -> true),
 * avoiding false positives from fake splashes, ambient water sounds, or nearby players.
 */
public final class FishReminderHelper {
    private static final long ALERT_DURATION_MS = 1800L;
    private static final long ALERT_FADE_MS = 400L;
    private static final float NEAR_CLIP_W = 0.05f;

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

    public static void renderHudAlert(
        GuiGraphicsExtractor graphics,
        Minecraft mc,
        Camera camera,
        Matrix4f viewProj,
        float partialTick
    ) {
        ClearTagsConfig cfg = ClearTagsConfig.get();
        if (cfg.fishReminderMode != FishReminderMode.TEXT_AND_SOUND) {
            alertEndMs = 0L;
            return;
        }
        if (alertEndMs <= 0L) return;

        // Clear immediately once the player has reeled in
        if (mc.player == null || mc.player.fishing == null || mc.player.fishing.isRemoved()) {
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
        int padX = 6;
        int padY = 3;
        int boxW = textW + padX * 2;
        int boxH = font.lineHeight + padY * 2;

        float scale = 1.1f;
        int guiW = graphics.guiWidth();
        int guiH = graphics.guiHeight();

        // Project right above the player's fishing bobber; fall back above crosshair if looking away
        FishingHook bobber = mc.player.fishing;
        Vec3 camPos = camera.position();
        Vec3 worldPos = bobber.getPosition(partialTick).add(0.0, bobber.getBbHeight() + 0.45, 0.0);
        Vector4f clip = new Vector4f(
            (float) (worldPos.x - camPos.x),
            (float) (worldPos.y - camPos.y),
            (float) (worldPos.z - camPos.z),
            1.0f
        ).mul(viewProj);

        float anchorX;
        float anchorY;
        boolean projectedOnScreen = false;
        if (clip.w > NEAR_CLIP_W) {
            float ndcX = clip.x / clip.w;
            float ndcY = clip.y / clip.w;
            if (ndcX >= -1.05f && ndcX <= 1.05f && ndcY >= -1.05f && ndcY <= 1.05f) {
                float sx = (ndcX * 0.5f + 0.5f) * guiW;
                float sy = (1.0f - (ndcY * 0.5f + 0.5f)) * guiH;
                float halfW = (boxW * scale) * 0.5f;
                float fullH = boxH * scale;
                anchorX = Math.max(halfW + 4.0f, Math.min(guiW - halfW - 4.0f, sx));
                anchorY = Math.max(fullH + 4.0f, Math.min(guiH - 4.0f, sy));
                projectedOnScreen = true;
            } else {
                anchorX = guiW * 0.5f;
                anchorY = guiH * 0.5f - 28.0f;
            }
        } else {
            anchorX = guiW * 0.5f;
            anchorY = guiH * 0.5f - 28.0f;
        }

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(anchorX, anchorY);
        pose.scale(scale, scale);

        int bx = -boxW / 2;
        int by = projectedOnScreen ? -boxH : -boxH / 2;
        graphics.fill(bx, by, bx + boxW, by + boxH, (bgAlpha << 24));
        graphics.outline(bx, by, boxW, boxH, (borderAlpha << 24) | 0x55FFFF);
        graphics.text(font, label, bx + padX, by + padY + 1, (textAlpha << 24) | 0x55FFFF, true);

        pose.popMatrix();
    }
}
