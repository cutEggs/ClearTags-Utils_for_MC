package com.cleartags.client.render;

import com.cleartags.client.ClearTagsClient;
import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.DurabilityDisplayMode;
import com.cleartags.client.config.ClearTagsConfig.EnchantDisplayMode;
import com.cleartags.client.mixin.GameRendererAccessor;
import com.cleartags.client.util.ChestSearchManager;
import com.cleartags.client.util.FishReminderHelper;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2fStack;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class NametagHudRenderer {
    private static final int BOX_BG_COLOR = 0xAA000000;
    private static final int BOX_BORDER_COLOR = 0xFFFFFFFF;
    private static final int TEXT_COLOR = 0xFFFFFFFF;
    private static final int FRIEND_COLOR = 0xFF55CCFF;
    private static final int TRACER_FRIEND_COLOR = 0xDD55CCFF;

    // Smooth tracer color gradient distances (in blocks): Red (near) -> Yellow (mid) -> Green (far)
    private static final double TRACER_NEAR_DIST = 6.0;
    private static final double TRACER_MID_DIST = 24.0;
    private static final double TRACER_FAR_DIST = 56.0;
    private static final int TRACER_ALPHA = 0xDD;

    // Inverse-distance interpolation between nearTagScale (<=3m) and farTagScale (>=32m)
    // Normalized to GUI Scale 2 so physical size stays consistent across GUI Scale 2/3/4/Auto
    private static final double SCALE_NEAR_DIST = 3.0;
    private static final double SCALE_FAR_DIST = 32.0;
    private static final double INV_NEAR_DIST = 1.0 / SCALE_NEAR_DIST;
    private static final double INV_FAR_DIST = 1.0 / SCALE_FAR_DIST;
    private static final double BASE_TAN_HALF_FOV = Math.tan(Math.toRadians(35.0)); // 70 deg vertical FOV baseline

    private static final int ITEM_SIZE = 16;
    private static final int ITEM_GAP = 2;
    private static final int FIXED_SLOTS = 6;
    private static final float ENCHANT_SCALE = 0.55f;
    private static final float COMPACT_ENCHANT_SCALE = 0.48f;
    private static final float DURABILITY_PCT_SCALE = 0.50f;

    private static final Matrix4f VIEW_ROT_MATRIX = new Matrix4f();
    private static final Matrix4f VIEW_PROJ_MATRIX = new Matrix4f();

    private NametagHudRenderer() {}

    public static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        ClearTagsConfig config = ClearTagsConfig.get();

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        Camera camera = mc.gameRenderer.mainCamera();
        if (!camera.isInitialized()) return;

        camera.getViewRotationMatrix(VIEW_ROT_MATRIX);
        camera.getViewRotationProjectionMatrix(VIEW_PROJ_MATRIX);

        // Apply GameRenderer's exact bobHurt + bobView matrix so 3D->2D overlays stay pixel-locked while moving
        final Vec3 camPos;
        float cameraPartialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
        float worldPartialTick = deltaTracker.getGameTimeDeltaPartialTick(false);
        GameRendererAccessor gr = (GameRendererAccessor) mc.gameRenderer;
        GameRenderState grs = gr.cleartags$getGameRenderState();
        if (grs != null && grs.levelRenderState != null) {
            worldPartialTick = grs.levelRenderState.worldPartialTicks;
            CameraRenderState crs = grs.levelRenderState.cameraRenderState;
            if (crs != null && crs.initialized) {
                camPos = crs.pos;
                cameraPartialTick = crs.cameraEntityPartialTicks;
                PoseStack bobStack = new PoseStack();
                gr.cleartags$bobHurt(crs, bobStack);
                if (grs.optionsRenderState != null && grs.optionsRenderState.bobView) {
                    gr.cleartags$bobView(crs, bobStack);
                }
                Matrix4f bobMat = bobStack.last().pose();
                VIEW_ROT_MATRIX.set(bobMat).mul(crs.viewRotationMatrix);
                VIEW_PROJ_MATRIX.set(crs.projectionMatrix).mul(VIEW_ROT_MATRIX);
            } else {
                camPos = camera.position();
            }
        } else {
            camPos = camera.position();
        }

        final float camTick = cameraPartialTick;
        final float worldTick = worldPartialTick;

        // Draw wall-piercing break indicators, particle block X-Ray, block searcher X-Ray, chest search boxes, waypoints, dropped item ESP, and fishing bite alert independently of player overlays
        BreakIndicatorRenderer.renderHudThroughWalls(graphics, mc, camPos, VIEW_PROJ_MATRIX);
        ParticleBlockEspRenderer.renderHudThroughWalls(graphics, mc, camPos, VIEW_PROJ_MATRIX);
        BlockSearcherRenderer.renderHudThroughWalls(graphics, mc, camPos, VIEW_PROJ_MATRIX);
        ChestSearchManager.renderHudOverlay(graphics, mc, camPos, VIEW_PROJ_MATRIX);
        WaypointRenderer.renderHudOverlay(graphics, mc, camPos, VIEW_PROJ_MATRIX);
        ItemEspRenderer.renderHudOverlay(graphics, mc, camPos, VIEW_PROJ_MATRIX, worldTick);
        FishReminderHelper.renderHudAlert(graphics, mc, camPos, VIEW_PROJ_MATRIX, worldTick);

        boolean drawPlayerEspHud = PlayerEspRenderer.isHudModeActive();
        boolean drawAnyTracer = config.showTracers || config.showFriendTracers;
        if (!config.enabled && !drawPlayerEspHud && !drawAnyTracer) {
            MiniHudRenderer.renderLive(graphics, mc);
            return;
        }

        List<AbstractClientPlayer> players = new ArrayList<>();
        for (AbstractClientPlayer player : mc.level.players()) {
            float pTick = (player == mc.getCameraEntity()) ? camTick : worldTick;
            if (!ClearTagsClient.isTrackedPlayer(mc, player, pTick)) continue;
            players.add(player);
        }
        if (players.isEmpty()) {
            MiniHudRenderer.renderLive(graphics, mc);
            return;
        }

        // Draw farthest players first so closer players render cleanly on top (using interpolated positions)
        players.sort(Comparator.comparingDouble(p -> {
            float pTick = (p == mc.getCameraEntity()) ? camTick : worldTick;
            return -p.getPosition(pTick).distanceToSqr(camPos);
        }));

        int guiW = graphics.guiWidth();
        int guiH = graphics.guiHeight();
        Font font = mc.font;

        // 1. Draw Player ESP HUD overlay (Skeleton / Hitbox / Hitbox Filled) first (lowest overlay layer)
        if (drawPlayerEspHud) {
            PlayerEspRenderer.renderHudPlayers(graphics, mc, players, camTick, worldTick, camPos, VIEW_PROJ_MATRIX, guiW, guiH);
        }

        // 2. Draw tracers (above skeletons, behind nametags) for other players only
        // Tracers controls non-friend players; Friend Tracers independently controls friends.
        if (drawAnyTracer) {
            float crosshairX = guiW * 0.5f;
            float crosshairY = guiH * 0.5f;

            for (AbstractClientPlayer player : players) {
                if (player == mc.player) continue; // Never draw a tracer line to yourself
                boolean isFriend = config.isFriend(player.getName().getString());
                if (isFriend) {
                    if (!config.showFriendTracers) continue;
                } else {
                    if (!config.showTracers) continue;
                }

                float pTick = (player == mc.getCameraEntity()) ? camTick : worldTick;
                Vec3 bodyPos = player.getPosition(pTick).add(0.0, player.getBbHeight() * 0.5, 0.0);
                Vector2f target = projectTracerTarget(bodyPos, camPos, VIEW_ROT_MATRIX, VIEW_PROJ_MATRIX, guiW, guiH);
                double dist = bodyPos.distanceTo(camPos);
                int color = isFriend
                    ? ((TRACER_ALPHA << 24) | PlayerEspRenderer.resolvePlayerRgb(player))
                    : pickTracerGradientColor(dist);
                drawLine(graphics, crosshairX, crosshairY, target.x, target.y, color);
            }
        }

        // 3. Draw nametags with GUI-scale-normalized perspective interpolation between nearTagScale and farTagScale
        if (!config.enabled) {
            MiniHudRenderer.renderLive(graphics, mc);
            return;
        }

        double fovDeg = Math.max(10.0, Math.min(160.0, camera.getFov()));
        double fovFactor = BASE_TAN_HALF_FOV / Math.tan(Math.toRadians(fovDeg * 0.5));
        int guiScale = Math.max(1, mc.getWindow().getGuiScale());
        float guiNorm = 2.0f / guiScale;

        for (AbstractClientPlayer player : players) {
            float pTick = (player == mc.getCameraEntity()) ? camTick : worldTick;
            Vec3 headPos = player.getPosition(pTick).add(0.0, player.getBbHeight() + 0.45, 0.0);
            Vector2f screen = projectToGui(headPos, camPos, VIEW_PROJ_MATRIX, guiW, guiH);
            if (screen == null) continue;

            // Use interpolated position so distance stays smooth while walking (fixes 20Hz F5 scale jitter)
            double dist = headPos.distanceTo(camPos);
            float scale = computeTagScale(config, dist, fovFactor) * guiNorm;

            // Snap anchor to physical display pixels to prevent NEAREST-filtered text & 1px border shimmer when small
            float snappedX = Math.round(screen.x * guiScale) / (float) guiScale;
            float snappedY = Math.round(screen.y * guiScale) / (float) guiScale;

            PlayerTagData data = PlayerTagData.from(mc, player);
            int accentArgb = 0xFF000000 | PlayerEspRenderer.resolvePlayerRgb(player);
            drawTag(graphics, font, config, data, snappedX, snappedY, scale, guiScale, accentArgb);
        }

        // 4. Draw Mini HUD modular overlay on top of 3D world projections
        MiniHudRenderer.renderLive(graphics, mc);
    }

    /**
     * Computes a GUI-scale-normalized, FOV-compensated inverse-distance scale for 3D world HUD labels
     * (Chest Search / EC, Waypoints, Dropped Item ESP) matching Player Nametags' smooth scaling curve.
     */
    public static float computePerspectiveLabelScale(
        Minecraft mc,
        double distance,
        float nearScale,
        float farScale,
        double nearDist,
        double farDist
    ) {
        int guiScale = Math.max(1, mc.getWindow().getGuiScale());
        float guiNorm = 2.0f / guiScale;
        double fovFactor = 1.0;
        Camera camera = mc.gameRenderer.mainCamera();
        if (camera != null && camera.isInitialized()) {
            double fovDeg = Math.max(10.0, Math.min(160.0, camera.getFov()));
            fovFactor = BASE_TAN_HALF_FOV / Math.tan(Math.toRadians(fovDeg * 0.5));
        }
        double effectiveDist = distance / Math.max(0.2, fovFactor);
        double clampedDist = Math.max(nearDist, Math.min(farDist, effectiveDist));
        double invNear = 1.0 / nearDist;
        double invFar = 1.0 / farDist;
        double nearFactor = (1.0 / clampedDist - invFar) / (invNear - invFar);
        nearFactor = Math.max(0.0, Math.min(1.0, nearFactor));
        return (float) (farScale + (nearScale - farScale) * nearFactor) * guiNorm;
    }

    private static float computeTagScale(ClearTagsConfig config, double distance, double fovFactor) {
        if (!config.autoScale) {
            return config.nearTagScale;
        }
        // Adjust effective distance by FOV so zooming makes targets behave as closer
        double effectiveDist = distance / Math.max(0.2, fovFactor);
        double clampedDist = Math.max(SCALE_NEAR_DIST, Math.min(SCALE_FAR_DIST, effectiveDist));
        double inv = 1.0 / clampedDist;
        // t = 1.0 at <=3m (nearTagScale), t = 0.0 at >=32m (farTagScale)
        double nearFactor = (inv - INV_FAR_DIST) / (INV_NEAR_DIST - INV_FAR_DIST);
        nearFactor = Math.max(0.0, Math.min(1.0, nearFactor));
        return (float) (config.farTagScale + (config.nearTagScale - config.farTagScale) * nearFactor);
    }

    /**
     * Smooth gradient from Red (near) -> Yellow (mid) -> Green (far).
     */
    private static int pickTracerGradientColor(double distance) {
        int r, g, b;
        if (distance <= TRACER_NEAR_DIST) {
            r = 255; g = 45; b = 45;
        } else if (distance < TRACER_MID_DIST) {
            double t = (distance - TRACER_NEAR_DIST) / (TRACER_MID_DIST - TRACER_NEAR_DIST);
            r = 255;
            g = lerpInt(45, 235, t);
            b = lerpInt(45, 50, t);
        } else if (distance < TRACER_FAR_DIST) {
            double t = (distance - TRACER_MID_DIST) / (TRACER_FAR_DIST - TRACER_MID_DIST);
            r = lerpInt(255, 55, t);
            g = lerpInt(235, 240, t);
            b = lerpInt(50, 80, t);
        } else {
            r = 55; g = 240; b = 80;
        }
        return (TRACER_ALPHA << 24) | (r << 16) | (g << 8) | b;
    }

    private static int lerpInt(int a, int b, double t) {
        return (int) Math.round(a + (b - a) * t);
    }

    @Nullable
    private static Vector2f projectToGui(Vec3 worldPos, Vec3 camPos, Matrix4f viewProj, int guiWidth, int guiHeight) {
        float rx = (float) (worldPos.x - camPos.x);
        float ry = (float) (worldPos.y - camPos.y);
        float rz = (float) (worldPos.z - camPos.z);

        Vector4f clip = new Vector4f(rx, ry, rz, 1.0f);
        clip.mul(viewProj);

        // Only clip points behind camera / near plane; do not clip beyond zFar
        if (clip.w <= 0.05f) return null;

        float ndcX = clip.x / clip.w;
        float ndcY = clip.y / clip.w;

        if (ndcX < -1.35f || ndcX > 1.35f || ndcY < -1.35f || ndcY > 1.35f) return null;

        float screenX = (ndcX * 0.5f + 0.5f) * guiWidth;
        float screenY = (1.0f - (ndcY * 0.5f + 0.5f)) * guiHeight;
        return new Vector2f(screenX, screenY);
    }

    private static Vector2f projectTracerTarget(
        Vec3 worldPos,
        Vec3 camPos,
        Matrix4f viewRot,
        Matrix4f viewProj,
        int guiWidth,
        int guiHeight
    ) {
        float rx = (float) (worldPos.x - camPos.x);
        float ry = (float) (worldPos.y - camPos.y);
        float rz = (float) (worldPos.z - camPos.z);

        float cx = guiWidth * 0.5f;
        float cy = guiHeight * 0.5f;

        Vector4f clip = new Vector4f(rx, ry, rz, 1.0f);
        clip.mul(viewProj);

        float tx;
        float ty;
        if (clip.w > 0.05f) {
            float ndcX = clip.x / clip.w;
            float ndcY = clip.y / clip.w;
            tx = (ndcX * 0.5f + 0.5f) * guiWidth;
            ty = (1.0f - (ndcY * 0.5f + 0.5f)) * guiHeight;
        } else {
            Vector4f view = new Vector4f(rx, ry, rz, 1.0f);
            view.mul(viewRot);
            float dirX = view.x;
            float dirY = -view.y;
            float len = (float) Math.hypot(dirX, dirY);
            if (len < 1e-4f) {
                dirX = 0.0f;
                dirY = 1.0f;
            } else {
                dirX /= len;
                dirY /= len;
            }
            float reach = (float) Math.hypot(guiWidth, guiHeight);
            tx = cx + dirX * reach;
            ty = cy + dirY * reach;
        }

        return clipRayToScreen(cx, cy, tx, ty, guiWidth, guiHeight);
    }

    private static Vector2f clipRayToScreen(float x0, float y0, float x1, float y1, int guiWidth, int guiHeight) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float tMax = 1.0f;

        if (dx > 1e-5f) {
            tMax = Math.min(tMax, (guiWidth - x0) / dx);
        } else if (dx < -1e-5f) {
            tMax = Math.min(tMax, (0.0f - x0) / dx);
        }

        if (dy > 1e-5f) {
            tMax = Math.min(tMax, (guiHeight - y0) / dy);
        } else if (dy < -1e-5f) {
            tMax = Math.min(tMax, (0.0f - y0) / dy);
        }

        tMax = Math.max(0.0f, tMax);
        return new Vector2f(x0 + dx * tMax, y0 + dy * tMax);
    }

    private static void drawLine(GuiGraphicsExtractor graphics, float x1, float y1, float x2, float y2, int color) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.hypot(dx, dy);
        if (length < 1.0f) return;

        float angle = (float) Math.atan2(dy, dx);
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x1, y1);
        pose.rotate(angle);
        graphics.fill(0, 0, Math.round(length), 1, color);
        pose.popMatrix();
    }

    private static void drawTag(
        GuiGraphicsExtractor graphics,
        Font font,
        ClearTagsConfig config,
        PlayerTagData data,
        float anchorX,
        float anchorY,
        float scale,
        int guiScale,
        int accentArgb
    ) {
        StringBuilder prefixBuilder = new StringBuilder(data.name());
        if (config.showGameMode) {
            prefixBuilder.append(' ').append(data.gameModeTag());
        }
        if (config.showPing) {
            prefixBuilder.append(' ').append(data.pingText());
        }
        if (config.showHealth) {
            prefixBuilder.append(' ');
        }

        String prefix = prefixBuilder.toString();
        String hpText = config.showHealth ? data.hpText() : "";

        int prefixW = font.width(prefix);
        int hpW = config.showHealth ? font.width(hpText) : 0;

        int padX = 5;
        int padY = 3;
        int boxW = prefixW + hpW + padX * 2;
        int boxH = font.lineHeight + padY * 2;

        int boxX = -boxW / 2;
        int boxY = -boxH;

        int borderColor = accentArgb;
        int textColor = accentArgb;

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(anchorX, anchorY);

        // Bottom info box: black background + white (or light-blue for friends) border
        // When scaled below 1 physical pixel per local unit, draw box & 1px border in exact physical pixel space
        // so the hairline border stays solid and crisp without blinking or shimmering.
        float physScale = scale * guiScale;
        if (physScale < 1.0f) {
            int px0 = Math.round(boxX * physScale);
            int py0 = Math.round(boxY * physScale);
            int px1 = Math.round((boxX + boxW) * physScale);
            int py1 = Math.round((boxY + boxH) * physScale);
            int pw = Math.max(2, px1 - px0);
            int ph = Math.max(2, py1 - py0);

            pose.pushMatrix();
            float invGuiScale = 1.0f / guiScale;
            pose.scale(invGuiScale, invGuiScale);
            graphics.fill(px0, py0, px0 + pw, py0 + ph, BOX_BG_COLOR);
            graphics.outline(px0, py0, pw, ph, borderColor);
            pose.popMatrix();

            pose.scale(scale, scale);
        } else {
            pose.scale(scale, scale);
            graphics.fill(boxX, boxY, boxX + boxW, boxY + boxH, BOX_BG_COLOR);
            graphics.outline(boxX, boxY, boxW, boxH, borderColor);
        }

        int textY = boxY + padY + 1;
        graphics.text(font, prefix, boxX + padX, textY, textColor, true);
        if (config.showHealth) {
            graphics.text(font, hpText, boxX + padX + prefixW, textY, data.hpColorArgb(), true);
        }

        // Top row: fixed 6 equipment positions (offhand, head, chest, leg, boot, main) tightly docked right above nametag
        if (config.showItems) {
            DurabilityDisplayMode durMode = config.durabilityDisplayMode != null
                ? config.durabilityDisplayMode
                : DurabilityDisplayMode.VANILLA;
            boolean showBar = (durMode == DurabilityDisplayMode.VANILLA || durMode == DurabilityDisplayMode.ALL);
            boolean showPercent = (durMode == DurabilityDisplayMode.PERCENTAGE || durMode == DurabilityDisplayMode.ALL);

            EnchantDisplayMode enchMode = config.enchantDisplayMode != null
                ? config.enchantDisplayMode
                : (config.showEnchants ? EnchantDisplayMode.NORMAL : EnchantDisplayMode.OFF);
            boolean compactEnchants = (enchMode == EnchantDisplayMode.COMPACT);

            ItemStack[] equipment = data.equipment();
            boolean anyDamageable = false;
            if (showPercent) {
                for (int i = 0; i < FIXED_SLOTS; i++) {
                    ItemStack s = equipment[i];
                    if (!s.isEmpty() && s.isDamageableItem() && s.getMaxDamage() > 0) {
                        anyDamageable = true;
                        break;
                    }
                }
            }

            // In Compact enchant mode + Percentage durability, reserve a tight strip below the items (above the nametag)
            // so durability % never collides with bottom-left Compact enchants!
            boolean percentBelowItem = showPercent && compactEnchants;
            int totalItemsW = FIXED_SLOTS * ITEM_SIZE + (FIXED_SLOTS - 1) * ITEM_GAP;
            int startX = -totalItemsW / 2;
            int itemY;
            if (percentBelowItem && anyDamageable) {
                itemY = showBar ? (boxY - ITEM_SIZE - 5) : (boxY - ITEM_SIZE - 4);
            } else {
                itemY = boxY - ITEM_SIZE - 1;
            }

            for (int i = 0; i < FIXED_SLOTS; i++) {
                ItemStack stack = equipment[i];
                if (stack.isEmpty()) continue;

                int slotX = startX + i * (ITEM_SIZE + ITEM_GAP);
                graphics.item(stack, slotX, itemY);
                // Hide vanilla durability bar in OFF & PERCENTAGE modes while keeping stack counts (e.g. 57 torches)
                if (showBar || !stack.isDamageableItem() || stack.getCount() > 1) {
                    graphics.itemDecorations(font, stack, slotX, itemY);
                }
            }

            if (showPercent && anyDamageable) {
                for (int i = 0; i < FIXED_SLOTS; i++) {
                    ItemStack stack = equipment[i];
                    if (stack.isEmpty() || !stack.isDamageableItem() || stack.getMaxDamage() <= 0) continue;
                    int slotX = startX + i * (ITEM_SIZE + ITEM_GAP);
                    drawDurabilityPercent(graphics, font, stack, slotX, itemY, percentBelowItem, showBar);
                }
            }

            if (enchMode != EnchantDisplayMode.OFF) {
                for (int i = 0; i < FIXED_SLOTS; i++) {
                    ItemStack stack = equipment[i];
                    if (stack.isEmpty()) continue;
                    int slotX = startX + i * (ITEM_SIZE + ITEM_GAP);
                    boolean hasPercentAbove = showPercent && !percentBelowItem
                        && stack.isDamageableItem() && stack.getMaxDamage() > 0;
                    drawEnchantments(graphics, font, stack, slotX, itemY, compactEnchants, hasPercentAbove, showBar);
                }
            }
        }

        pose.popMatrix();
    }

    private static void drawDurabilityPercent(
        GuiGraphicsExtractor graphics,
        Font font,
        ItemStack stack,
        int slotX,
        int slotY,
        boolean belowItem,
        boolean showBar
    ) {
        int max = Math.max(1, stack.getMaxDamage());
        int rem = Math.max(0, max - stack.getDamageValue());
        float ratio = Math.max(0.0f, Math.min(1.0f, rem / (float) max));
        int pct = Math.max(0, Math.min(100, Math.round(ratio * 100.0f)));
        String text = pct + "%";
        int rgb = MiniHudRenderer.durabilityGradientRgb(ratio);

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.scale(DURABILITY_PCT_SCALE, DURABILITY_PCT_SCALE);

        float invScale = 1.0f / DURABILITY_PCT_SCALE;
        int centerX = Math.round((slotX + ITEM_SIZE * 0.5f) * invScale);
        int textW = font.width(text);
        int drawX = centerX - textW / 2;
        int drawY = belowItem
            ? Math.round((slotY + ITEM_SIZE - (showBar ? 0.5f : 1.0f)) * invScale)
            : (Math.round((slotY + 0.5f) * invScale) - font.lineHeight);

        graphics.text(font, text, drawX, drawY, 0xFF000000 | rgb, true);
        pose.popMatrix();
    }

    private static void drawEnchantments(
        GuiGraphicsExtractor graphics,
        Font font,
        ItemStack stack,
        int slotX,
        int slotY,
        boolean compact,
        boolean hasPercentAbove,
        boolean showBar
    ) {
        List<EnchantmentFormatter.EnchantEntry> enchants = EnchantmentFormatter.getEnchantmentTags(stack);
        if (enchants.isEmpty()) return;

        float textScale = compact ? COMPACT_ENCHANT_SCALE : ENCHANT_SCALE;
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.scale(textScale, textScale);

        float invScale = 1.0f / textScale;
        int lineStep = font.lineHeight + 1;
        int centerX = Math.round((slotX + ITEM_SIZE * 0.5f) * invScale);
        int leftX = Math.round((slotX + 0.5f) * invScale);
        // Normal: tightly docked above item icon (or tightly above the durability % row when Percentage/All is active).
        // Compact: anchored at each slot's bottom-left corner, growing cleanly upward!
        float anchorBottomY = compact
            ? (showBar ? (slotY + 11.5f) : (slotY + 12.5f))
            : (hasPercentAbove ? (slotY - 5.0f) : (slotY - 0.5f));
        int startY = Math.round(anchorBottomY * invScale) - enchants.size() * lineStep;

        for (int i = 0; i < enchants.size(); i++) {
            EnchantmentFormatter.EnchantEntry entry = enchants.get(i);
            String label = entry.label();
            int textW = font.width(label);
            int drawX = compact ? leftX : (centerX - textW / 2);
            int drawY = startY + i * lineStep;
            if (compact) {
                int outlineCol = 0xDD06090F;
                graphics.text(font, label, drawX - 1, drawY, outlineCol, false);
                graphics.text(font, label, drawX + 1, drawY, outlineCol, false);
                graphics.text(font, label, drawX, drawY - 1, outlineCol, false);
                graphics.text(font, label, drawX, drawY + 1, outlineCol, false);
                graphics.text(font, label, drawX, drawY, entry.colorArgb(), false);
            } else {
                graphics.text(font, label, drawX, drawY, entry.colorArgb(), true);
            }
        }

        pose.popMatrix();
    }
}
