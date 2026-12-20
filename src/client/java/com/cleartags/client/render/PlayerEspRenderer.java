package com.cleartags.client.render;

import com.cleartags.client.ClearTagsClient;
import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.PlayerEspMode;
import com.cleartags.client.mixin.GuiGraphicsExtractorAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Renders Player ESP across 5 active modes:
 * SKELETON (smooth subpixel bones), HITBOX_OUTLINE, HITBOX_FILLED (wall-piercing exact 3D faces + edges),
 * OUTLINE_ONLY, and OUTLINE_FILLED (wall-piercing custom PostEffect silhouette).
 */
public final class PlayerEspRenderer {
    public static final int DEFAULT_RGB = 0xFFFFFF;
    public static final int INVISIBLE_RGB = 0x9096A0;
    public static final int FRIEND_RGB = 0x55CCFF;
    public static final int INVISIBLE_FRIEND_RGB = 0x5E85A3;
    private static final int BOX_OUTLINE_ALPHA = 0xFF;
    private static final int BOX_FILL_ALPHA = 0x34;

    private PlayerEspRenderer() {}

    public static boolean isHudModeActive() {
        PlayerEspMode mode = ClearTagsConfig.get().playerEspMode;
        return mode == PlayerEspMode.SKELETON
            || mode == PlayerEspMode.HITBOX_OUTLINE
            || mode == PlayerEspMode.HITBOX_FILLED;
    }

    public static boolean isOutlineStyleActive() {
        PlayerEspMode mode = ClearTagsConfig.get().playerEspMode;
        return mode == PlayerEspMode.OUTLINE_ONLY || mode == PlayerEspMode.OUTLINE_FILLED;
    }

    public static boolean isOutlineFilledActive() {
        return ClearTagsConfig.get().playerEspMode == PlayerEspMode.OUTLINE_FILLED;
    }

    public static boolean shouldOutlinePlayer(AbstractClientPlayer player) {
        if (!isOutlineStyleActive()) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.player == null) return false;
        return ClearTagsClient.isTrackedPlayer(mc, player, 1.0f);
    }

    public static int resolvePlayerRgb(AbstractClientPlayer player) {
        if (player == null) return DEFAULT_RGB;
        boolean isFriend = ClearTagsConfig.get().isFriend(player.getName().getString());
        boolean invisible = player.isInvisible();
        if (isFriend) {
            return invisible ? INVISIBLE_FRIEND_RGB : FRIEND_RGB;
        }
        return invisible ? INVISIBLE_RGB : DEFAULT_RGB;
    }

    public static void renderHudPlayers(
        GuiGraphicsExtractor graphics,
        Minecraft mc,
        List<AbstractClientPlayer> players,
        float camTick,
        float worldTick,
        Vec3 camPos,
        Matrix4f viewProj,
        int guiW,
        int guiH
    ) {
        PlayerEspMode mode = ClearTagsConfig.get().playerEspMode;
        if (mode == null || mode == PlayerEspMode.OFF) return;

        if (mode == PlayerEspMode.SKELETON) {
            ClearTagsConfig cfg = ClearTagsConfig.get();
            for (AbstractClientPlayer player : players) {
                float pTick = (player == mc.getCameraEntity()) ? camTick : worldTick;
                boolean isFriend = cfg.isFriend(player.getName().getString());
                PlayerSkeletonRenderer.renderSkeleton(
                    graphics, mc, player, pTick, camPos, viewProj, guiW, guiH, isFriend
                );
            }
            return;
        }

        if (mode == PlayerEspMode.HITBOX_OUTLINE || mode == PlayerEspMode.HITBOX_FILLED) {
            GuiRenderState guiRenderState = ((GuiGraphicsExtractorAccessor) graphics).cleartags$getGuiRenderState();
            if (guiRenderState == null) return;

            float pxPerGuiX = (float) mc.getWindow().getWidth() / Math.max(1, guiW);
            float pxPerGuiY = (float) mc.getWindow().getHeight() / Math.max(1, guiH);
            float halfWidthPx = ItemEspRenderer.getConfiguredHalfLineWidthPx();
            boolean filled = (mode == PlayerEspMode.HITBOX_FILLED);

            for (AbstractClientPlayer player : players) {
                float pTick = (player == mc.getCameraEntity()) ? camTick : worldTick;
                int rgb = resolvePlayerRgb(player);
                int strokeColor = (BOX_OUTLINE_ALPHA << 24) | rgb;
                int fillColor = filled ? ((BOX_FILL_ALPHA << 24) | rgb) : 0;

                Vec3 interpPos = player.getPosition(pTick);
                Vec3 delta = interpPos.subtract(player.position());
                AABB box = player.getBoundingBox().move(delta);

                ItemEspRenderer.drawProjectedBox(
                    guiRenderState, box, camPos, viewProj,
                    guiW, guiH, pxPerGuiX, pxPerGuiY, halfWidthPx,
                    strokeColor, fillColor
                );
            }
        }
    }
}
