package com.cleartags.client.render;

import com.cleartags.client.ClearTagsClient;
import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.ItemEspMode;
import com.cleartags.client.config.ClearTagsConfig.ItemEspStyle;
import com.cleartags.client.mixin.GuiGraphicsExtractorAccessor;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2fStack;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class ItemEspRenderer {
    private static final int BOX_OUTLINE_ALPHA = 0xFF;
    private static final int BOX_FILL_ALPHA = 0x34;
    private static final float NEAR_CLIP_W = 0.05f;

    private static final int LABEL_BG_COLOR = 0x99000000;
    private static final double MAX_LABEL_DIST_SQ = 64.0 * 64.0;

    // 12 edges of a 3D AABB connecting corners 0..7
    private static final int[][] BOX_EDGES = {
        {0, 1}, {1, 3}, {3, 2}, {2, 0}, // bottom rectangle
        {4, 5}, {5, 7}, {7, 6}, {6, 4}, // top rectangle
        {0, 4}, {1, 5}, {2, 6}, {3, 7}  // vertical pillars
    };

    // 6 outward-facing 3D CCW faces; when front-facing, projected 2D cross product is < 0
    // (matching ColoredRectangleRenderState's front-face winding order in Y-down screen space)
    private static final int[][] BOX_FACES = {
        {2, 3, 7, 6}, // +Z front
        {1, 0, 4, 5}, // -Z back
        {6, 7, 5, 4}, // +Y top
        {0, 1, 3, 2}, // -Y bottom
        {3, 1, 5, 7}, // +X right
        {0, 2, 6, 4}  // -X left
    };

    private static final Identifier[] OUTLINE_ONLY_CHAINS = {
        Identifier.fromNamespaceAndPath(ClearTagsClient.MOD_ID, "outline_only_1"),
        Identifier.fromNamespaceAndPath(ClearTagsClient.MOD_ID, "outline_only_2"),
        Identifier.fromNamespaceAndPath(ClearTagsClient.MOD_ID, "outline_only_3"),
        Identifier.fromNamespaceAndPath(ClearTagsClient.MOD_ID, "outline_only_4")
    };

    private static final Identifier[] OUTLINE_FILLED_CHAINS = {
        Identifier.fromNamespaceAndPath(ClearTagsClient.MOD_ID, "outline_filled_1"),
        Identifier.fromNamespaceAndPath(ClearTagsClient.MOD_ID, "outline_filled_2"),
        Identifier.fromNamespaceAndPath(ClearTagsClient.MOD_ID, "outline_filled_3"),
        Identifier.fromNamespaceAndPath(ClearTagsClient.MOD_ID, "outline_filled_4")
    };

    private ItemEspRenderer() {}

    public static boolean isOutlineStyleActive() {
        ClearTagsConfig cfg = ClearTagsConfig.get();
        return cfg.itemEspMode != null
            && cfg.itemEspMode != ItemEspMode.OFF
            && (cfg.itemEspStyle == ItemEspStyle.OUTLINE_ONLY || cfg.itemEspStyle == ItemEspStyle.OUTLINE_FILLED);
    }

    public static boolean isOutlineFilledActive() {
        ClearTagsConfig cfg = ClearTagsConfig.get();
        return cfg.itemEspMode != null
            && cfg.itemEspMode != ItemEspMode.OFF
            && cfg.itemEspStyle == ItemEspStyle.OUTLINE_FILLED;
    }

    public static Identifier getActiveOutlinePostChainId() {
        return getOutlinePostChainId(isOutlineFilledActive());
    }

    public static Identifier getOutlinePostChainId(boolean filled) {
        ClearTagsConfig cfg = ClearTagsConfig.get();
        int idx = Math.max(0, Math.min(3, cfg.itemEspOutlineWidth - 1));
        return filled ? OUTLINE_FILLED_CHAINS[idx] : OUTLINE_ONLY_CHAINS[idx];
    }

    public static float getConfiguredHalfLineWidthPx() {
        ClearTagsConfig cfg = ClearTagsConfig.get();
        int widthPx = Math.max(
            ClearTagsConfig.MIN_OUTLINE_WIDTH,
            Math.min(ClearTagsConfig.MAX_OUTLINE_WIDTH, cfg.itemEspOutlineWidth)
        );
        return widthPx * 0.5f + 0.01f;
    }

    /**
     * Encodes a per-entity fill flag into the 3 RGB least-significant bits (invisible 1/255 delta).
     * Signature (r&1=0, g&1=1, b&1=0) = OUTLINE_FILLED; (0, 0, 0) = OUTLINE_ONLY.
     * None of Minecraft's 16 vanilla team colors match (0, 1, 0), so vanilla glowing entities stay unfilled.
     */
    public static int encodeOutlineFillFlag(int rgb, boolean filled) {
        int r = (rgb >>> 16) & 0xFE;
        int g = filled ? (((rgb >>> 8) & 0xFF) | 0x01) : ((rgb >>> 8) & 0xFE);
        int b = rgb & 0xFE;
        return (r << 16) | (g << 8) | b;
    }

    public static void collectGizmos(Minecraft mc) {
        // Rendered in renderHudOverlay() for guaranteed wall-piercing visibility
    }

    /**
     * Draws wall-piercing 3D-to-2D item hitboxes (exact projected cube faces + 12 edges)
     * and compact 2D HUD labels (for BOX_AND_NAME) in a single HUD pass.
     */
    public static void renderHudOverlay(
        GuiGraphicsExtractor graphics,
        Minecraft mc,
        Vec3 camPos,
        Matrix4f viewProj,
        float partialTick
    ) {
        ClearTagsConfig cfg = ClearTagsConfig.get();
        if (cfg.itemEspMode == null || cfg.itemEspMode == ItemEspMode.OFF) return;
        if (mc == null || mc.level == null || mc.player == null) return;

        boolean drawHitboxOutline = cfg.itemEspStyle == ItemEspStyle.HITBOX_OUTLINE;
        boolean drawHitboxFilled = cfg.itemEspStyle == ItemEspStyle.HITBOX_FILLED;
        boolean drawHitbox = drawHitboxOutline || drawHitboxFilled;
        boolean drawLabels = cfg.itemEspMode == ItemEspMode.BOX_AND_NAME;

        if (!drawHitbox && !drawLabels) return;

        List<ItemEntity> items = new ArrayList<>();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof ItemEntity item) || item.isRemoved()) continue;
            items.add(item);
        }
        if (items.isEmpty()) return;

        items.sort(Comparator.comparingDouble(e -> -e.distanceToSqr(camPos)));

        int guiW = graphics.guiWidth();
        int guiH = graphics.guiHeight();

        // 1. Wall-piercing 3D projected Hitbox (exact trapezoid faces + exact physical pixel-width edges)
        if (drawHitbox) {
            GuiRenderState guiRenderState = ((GuiGraphicsExtractorAccessor) graphics).cleartags$getGuiRenderState();
            int widthPx = Math.max(
                ClearTagsConfig.MIN_OUTLINE_WIDTH,
                Math.min(ClearTagsConfig.MAX_OUTLINE_WIDTH, cfg.itemEspOutlineWidth)
            );
            float pxPerGuiX = (float) mc.getWindow().getWidth() / Math.max(1, guiW);
            float pxPerGuiY = (float) mc.getWindow().getHeight() / Math.max(1, guiH);
            float halfWidthPx = widthPx * 0.5f + 0.01f;
            for (ItemEntity item : items) {
                ItemStack stack = item.getItem();
                if (stack.isEmpty()) continue;

                int rgb = ItemColorResolver.resolveRgb(stack);
                int strokeColor = (BOX_OUTLINE_ALPHA << 24) | rgb;
                int fillColor = (BOX_FILL_ALPHA << 24) | rgb;

                Vec3 interpPos = item.getPosition(partialTick);
                Vec3 delta = interpPos.subtract(item.position());
                AABB box = item.getBoundingBox().move(delta).inflate(0.04);

                drawProjectedBox(
                    guiRenderState, box, camPos, viewProj,
                    guiW, guiH, pxPerGuiX, pxPerGuiY, halfWidthPx,
                    strokeColor, drawHitboxFilled ? fillColor : 0
                );
            }
        }

        // 2. Compact 2D item name + count labels (with independent Near / Far perspective scaling)
        if (drawLabels) {
            Font font = mc.font;
            int guiScale = Math.max(1, mc.getWindow().getGuiScale());

            for (ItemEntity item : items) {
                double distSq = item.distanceToSqr(camPos);
                if (distSq > MAX_LABEL_DIST_SQ) continue;
                ItemStack stack = item.getItem();
                if (stack.isEmpty()) continue;

                Vec3 worldPos = item.getPosition(partialTick).add(0.0, item.getBbHeight() + 0.30, 0.0);
                Vector2f screen = projectPoint(worldPos, camPos, viewProj, guiW, guiH);
                if (screen == null) continue;

                double dist = worldPos.distanceTo(camPos);
                float labelScale = NametagHudRenderer.computePerspectiveLabelScale(
                    mc, dist, cfg.itemLabelNearScale, cfg.itemLabelFarScale, 3.0, 24.0
                );

                int rgb = ItemColorResolver.resolveRgb(stack);
                int borderColor = 0xCC000000 | rgb;
                int textColor = 0xFF000000 | rgb;

                String label = stack.getHoverName().getString();
                if (stack.getCount() > 1) {
                    label = label + " x" + stack.getCount();
                }

                int textW = font.width(label);
                int padX = 3;
                int padY = 2;
                int boxW = textW + padX * 2;
                int boxH = font.lineHeight + padY * 2;

                float snappedX = Math.round(screen.x * guiScale) / (float) guiScale;
                float snappedY = Math.round(screen.y * guiScale) / (float) guiScale;
                Matrix3x2fStack pose = graphics.pose();
                pose.pushMatrix();
                pose.translate(snappedX, snappedY);
                pose.scale(labelScale, labelScale);

                int bx = -boxW / 2;
                int by = -boxH;
                graphics.fill(bx, by, bx + boxW, by + boxH, LABEL_BG_COLOR);
                graphics.outline(bx, by, boxW, boxH, borderColor);
                graphics.text(font, label, bx + padX, by + padY + 1, textColor, true);

                pose.popMatrix();
            }
        }
    }

    public static void drawProjectedBox(
        GuiRenderState guiRenderState,
        AABB box,
        Vec3 camPos,
        Matrix4f viewProj,
        int guiW,
        int guiH,
        float pxPerGuiX,
        float pxPerGuiY,
        float halfWidthPx,
        int strokeColor,
        int fillColor
    ) {
        if (guiRenderState == null) return;
        Vector4f[] clipCorners = new Vector4f[8];
        float[] sx = new float[8];
        float[] sy = new float[8];
        boolean[] valid = new boolean[8];

        double[] xs = {box.minX, box.maxX};
        double[] ys = {box.minY, box.maxY};
        double[] zs = {box.minZ, box.maxZ};

        boolean anyInFront = false;
        int idx = 0;
        for (int yi = 0; yi < 2; yi++) {
            for (int zi = 0; zi < 2; zi++) {
                for (int xi = 0; xi < 2; xi++) {
                    Vector4f c = new Vector4f(
                        (float) (xs[xi] - camPos.x),
                        (float) (ys[yi] - camPos.y),
                        (float) (zs[zi] - camPos.z),
                        1.0f
                    ).mul(viewProj);
                    clipCorners[idx] = c;
                    if (c.w > NEAR_CLIP_W) {
                        anyInFront = true;
                        valid[idx] = true;
                        sx[idx] = ((c.x / c.w) * 0.5f + 0.5f) * guiW;
                        sy[idx] = (1.0f - ((c.y / c.w) * 0.5f + 0.5f)) * guiH;
                    }
                    idx++;
                }
            }
        }
        if (!anyInFront) return;

        // Exact projected 3D trapezoid faces with near-plane polygon clipping (handles close-up / looking down cleanly)
        if (fillColor != 0) {
            boolean[] faceVisible = {
                camPos.z > box.maxZ, // +Z front
                camPos.z < box.minZ, // -Z back
                camPos.y > box.maxY, // +Y top
                camPos.y < box.minY, // -Y bottom
                camPos.x > box.maxX, // +X right
                camPos.x < box.minX  // -X left
            };
            Vector4f[] poly = new Vector4f[5];
            float[] px = new float[5];
            float[] py = new float[5];

            for (int f = 0; f < BOX_FACES.length; f++) {
                if (!faceVisible[f]) continue;
                int[] face = BOX_FACES[f];

                int count = clipFaceNearPlane(
                    clipCorners[face[0]],
                    clipCorners[face[1]],
                    clipCorners[face[2]],
                    clipCorners[face[3]],
                    poly
                );
                if (count < 3) continue;

                float minX = Float.POSITIVE_INFINITY, maxX = Float.NEGATIVE_INFINITY;
                float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
                for (int k = 0; k < count; k++) {
                    Vector4f c = poly[k];
                    float x = ((c.x / c.w) * 0.5f + 0.5f) * guiW;
                    float y = (1.0f - ((c.y / c.w) * 0.5f + 0.5f)) * guiH;
                    px[k] = x;
                    py[k] = y;
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
                if (maxX < 0 || minX > guiW || maxY < 0 || minY > guiH) continue;

                // Ensure front-facing winding in Y-down screen space (cross < 0)
                float cross = (px[1] - px[0]) * (py[2] - py[0]) - (py[1] - py[0]) * (px[2] - px[0]);
                if (cross >= -0.05f) continue;

                if (count == 3) {
                    guiRenderState.addGuiElement(
                        new ProjectedQuadRenderState(px[0], py[0], px[1], py[1], px[2], py[2], px[2], py[2], fillColor)
                    );
                } else if (count == 4) {
                    guiRenderState.addGuiElement(
                        new ProjectedQuadRenderState(px[0], py[0], px[1], py[1], px[2], py[2], px[3], py[3], fillColor)
                    );
                } else {
                    // 5-vertex clipped pentagon -> 1 quad + 1 triangle (zero overlap)
                    guiRenderState.addGuiElement(
                        new ProjectedQuadRenderState(px[0], py[0], px[1], py[1], px[2], py[2], px[3], py[3], fillColor)
                    );
                    guiRenderState.addGuiElement(
                        new ProjectedQuadRenderState(px[0], py[0], px[3], py[3], px[4], py[4], px[4], py[4], fillColor)
                    );
                }
            }
        }

        // Crisp 12-edge 3D perspective wireframe with exact physical pixel width (1px - 4px)
        for (int[] edge : BOX_EDGES) {
            float[] seg = projectClippedEdge(clipCorners[edge[0]], clipCorners[edge[1]], guiW, guiH);
            if (seg != null) {
                drawExactPixelLine(
                    guiRenderState,
                    seg[0], seg[1], seg[2], seg[3],
                    pxPerGuiX, pxPerGuiY, halfWidthPx, strokeColor
                );
            }
        }
    }

    private static int clipFaceNearPlane(
        Vector4f v0, Vector4f v1, Vector4f v2, Vector4f v3,
        Vector4f[] out
    ) {
        Vector4f[] in = {v0, v1, v2, v3};
        int outCount = 0;
        Vector4f prev = in[3];
        boolean prevInside = prev.w > NEAR_CLIP_W;

        for (int i = 0; i < 4; i++) {
            Vector4f curr = in[i];
            boolean currInside = curr.w > NEAR_CLIP_W;
            if (currInside != prevInside) {
                float t = (NEAR_CLIP_W - prev.w) / (curr.w - prev.w);
                out[outCount++] = new Vector4f(prev).lerp(curr, t);
            }
            if (currInside) {
                out[outCount++] = curr;
            }
            prev = curr;
            prevInside = currInside;
        }
        return outCount;
    }

    private static float[] projectClippedEdge(Vector4f aIn, Vector4f bIn, int guiW, int guiH) {
        if (aIn.w <= NEAR_CLIP_W && bIn.w <= NEAR_CLIP_W) return null;

        Vector4f a = new Vector4f(aIn);
        Vector4f b = new Vector4f(bIn);

        if (a.w <= NEAR_CLIP_W) {
            float t = (NEAR_CLIP_W - a.w) / (b.w - a.w);
            a.lerp(b, t);
        } else if (b.w <= NEAR_CLIP_W) {
            float t = (NEAR_CLIP_W - b.w) / (a.w - b.w);
            b.lerp(a, t);
        }

        float x1 = ((a.x / a.w) * 0.5f + 0.5f) * guiW;
        float y1 = (1.0f - ((a.y / a.w) * 0.5f + 0.5f)) * guiH;
        float x2 = ((b.x / b.w) * 0.5f + 0.5f) * guiW;
        float y2 = (1.0f - ((b.y / b.w) * 0.5f + 0.5f)) * guiH;

        return clipSegment2D(x1, y1, x2, y2, guiW, guiH);
    }

    private static float[] clipSegment2D(float x0, float y0, float x1, float y1, int width, int height) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float t0 = 0.0f;
        float t1 = 1.0f;

        float[] p = {-dx, dx, -dy, dy};
        float[] q = {x0, width - x0, y0, height - y0};

        for (int i = 0; i < 4; i++) {
            if (Math.abs(p[i]) < 1e-6f) {
                if (q[i] < 0.0f) return null;
            } else {
                float r = q[i] / p[i];
                if (p[i] < 0.0f) {
                    if (r > t1) return null;
                    if (r > t0) t0 = r;
                } else {
                    if (r < t0) return null;
                    if (r < t1) t1 = r;
                }
            }
        }

        return new float[] {
            x0 + t0 * dx,
            y0 + t0 * dy,
            x0 + t1 * dx,
            y0 + t1 * dy
        };
    }

    public static void drawExactPixelLine(
        GuiRenderState guiRenderState,
        float x1, float y1,
        float x2, float y2,
        float pxPerGuiX, float pxPerGuiY,
        float halfWidthPx,
        int color
    ) {
        float px1 = x1 * pxPerGuiX;
        float py1 = y1 * pxPerGuiY;
        float px2 = x2 * pxPerGuiX;
        float py2 = y2 * pxPerGuiY;

        float dx = px2 - px1;
        float dy = py2 - py1;
        float lengthPx = (float) Math.hypot(dx, dy);
        if (lengthPx < 0.25f) return;

        float ux = dx / lengthPx;
        float uy = dy / lengthPx;

        // Fill corner notches on 2px-4px strokes without bloating tiny distant boxes
        float capPx = halfWidthPx > 0.6f ? Math.min(halfWidthPx * 0.5f, lengthPx * 0.2f) : 0.0f;
        float ex1 = px1 - ux * capPx;
        float ey1 = py1 - uy * capPx;
        float ex2 = px2 + ux * capPx;
        float ey2 = py2 + uy * capPx;

        float nx = -uy * halfWidthPx;
        float ny = ux * halfWidthPx;

        float invX = 1.0f / pxPerGuiX;
        float invY = 1.0f / pxPerGuiY;

        // Front-facing winding in Y-down screen space (cross < 0)
        guiRenderState.addGuiElement(new ProjectedQuadRenderState(
            (ex1 - nx) * invX, (ey1 - ny) * invY,
            (ex1 + nx) * invX, (ey1 + ny) * invY,
            (ex2 + nx) * invX, (ey2 + ny) * invY,
            (ex2 - nx) * invX, (ey2 - ny) * invY,
            color
        ));
    }

    private static Vector2f projectPoint(Vec3 worldPos, Vec3 camPos, Matrix4f viewProj, int guiWidth, int guiHeight) {
        Vector4f clip = new Vector4f(
            (float) (worldPos.x - camPos.x),
            (float) (worldPos.y - camPos.y),
            (float) (worldPos.z - camPos.z),
            1.0f
        ).mul(viewProj);

        if (clip.w <= NEAR_CLIP_W) return null;

        float ndcX = clip.x / clip.w;
        float ndcY = clip.y / clip.w;
        if (ndcX < -1.15f || ndcX > 1.15f || ndcY < -1.15f || ndcY > 1.15f) return null;

        float sx = (ndcX * 0.5f + 0.5f) * guiWidth;
        float sy = (1.0f - (ndcY * 0.5f + 0.5f)) * guiHeight;
        return new Vector2f(sx, sy);
    }
}
