package com.cleartags.client.render;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.Waypoint;
import com.cleartags.client.util.WaypointManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2fStack;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.Comparator;
import java.util.List;

/**
 * Projects 3D Waypoints & Death Markers cleanly onto the 2D HUD layer with a sleek translucent beam + glass pill tag.
 */
public final class WaypointRenderer {
    private WaypointRenderer() {}

    public static void renderHudOverlay(GuiGraphicsExtractor graphics, Minecraft mc, Vec3 camPos, Matrix4f viewProj) {
        if (!ClearTagsConfig.get().waypointsEnabled) return;
        if (mc == null || mc.level == null || mc.player == null) return;

        List<Waypoint> waypoints = WaypointManager.getRenderableWaypoints(mc);
        if (waypoints.isEmpty()) return;

        // Draw farthest first
        waypoints.sort(Comparator.comparingDouble(wp -> {
            double dx = (wp.x + 0.5) - camPos.x;
            double dy = (wp.y + 0.5) - camPos.y;
            double dz = (wp.z + 0.5) - camPos.z;
            return -(dx * dx + dy * dy + dz * dz);
        }));

        int guiW = graphics.guiWidth();
        int guiH = graphics.guiHeight();
        int guiScale = Math.max(1, mc.getWindow().getGuiScale());
        Matrix3x2fStack pose = graphics.pose();
        float crosshairX = guiW * 0.5f;
        float crosshairY = guiH * 0.5f;
        boolean onlyOnLook = ClearTagsConfig.get().waypointLabelOnlyOnLook;
        Font font = mc.font;

        for (Waypoint wp : waypoints) {
            double wx = wp.x + 0.5;
            double wy = wp.y + 1.15;
            double wz = wp.z + 0.5;

            double dx = wx - camPos.x;
            double dy = wy - camPos.y;
            double dz = wz - camPos.z;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);

            // Clamp projection distance to 180m so super distant waypoints stay mathematically crisp in projection
            double scaleFactor = dist > 180.0 ? (180.0 / dist) : 1.0;
            float rx = (float) (dx * scaleFactor);
            float ry = (float) (dy * scaleFactor);
            float rz = (float) (dz * scaleFactor);

            Vector4f clip = new Vector4f(rx, ry, rz, 1.0f).mul(viewProj);
            if (clip.w <= 0.05f) continue;

            float sx = (clip.x / clip.w * 0.5f + 0.5f) * guiW;
            float sy = (0.5f - clip.y / clip.w * 0.5f) * guiH;
            if (sx < -80 || sx > guiW + 80 || sy < -60 || sy > guiH + 60) continue;

            // Snap to physical display pixels so pin, beam, and pill glide smoothly without 3-4px GUI-scale stair-stepping
            float snappedX = Math.round(sx * guiScale) / (float) guiScale;
            float snappedY = Math.round(sy * guiScale) / (float) guiScale;

            int rgb = wp.colorRgb & 0xFFFFFF;
            int beamH = Math.max(20, Math.min(96, (int) (1600.0 / Math.max(12.0, dist))));
            float topY = Math.max(0.0f, snappedY - beamH);
            int drawBeamH = Math.max(6, Math.round(snappedY - topY));
            int segments = 6;
            int segH = Math.max(1, drawBeamH / segments);

            // Draw delicate 1px vertical hairline beam + 3x3 colored pin anchored at physical-pixel-snapped origin
            pose.pushMatrix();
            pose.translate(snappedX, snappedY);
            for (int s = 0; s < segments; s++) {
                int y1 = -(s + 1) * segH;
                int y2 = -s * segH;
                int alpha = Math.max(12, 110 - s * 17);
                int beamCol = (alpha << 24) | rgb;
                graphics.fill(0, y1, 1, y2, beamCol);
            }
            graphics.fill(-2, -2, 3, 3, 0x88090D14);
            graphics.fill(-1, -1, 2, 2, 0xFF000000 | rgb);
            pose.popMatrix();

            // Crosshair proximity check (within 26px of pin OR within 14px horizontally along the beam)
            float cdx = sx - crosshairX;
            float cdy = sy - crosshairY;
            boolean focused = (cdx * cdx + cdy * cdy <= 26.0f * 26.0f)
                || (Math.abs(cdx) <= 14.0f && crosshairY >= topY - 4.0f && crosshairY <= snappedY + 6.0f);

            if (onlyOnLook && !focused && !wp.deathPoint) {
                continue;
            }

            // Glass pill label cleanly above the pin (physical-pixel snapped + independent Near / Far scaling)
            ClearTagsConfig cfg = ClearTagsConfig.get();
            float labelScale = NametagHudRenderer.computePerspectiveLabelScale(
                mc, dist, cfg.waypointLabelNearScale, cfg.waypointLabelFarScale, 8.0, 120.0
            );
            String prefix = wp.deathPoint ? "\u2620 " : "";
            String label = prefix + wp.name + " (" + Math.round(dist) + "m)";
            int tw = font.width(label);
            int pillW = tw + 8;
            int pillH = font.lineHeight + 5;
            float scaledW = pillW * labelScale;
            float scaledH = pillH * labelScale;
            float clampedPx = Math.max(4.0f, Math.min(guiW - scaledW - 4.0f, snappedX - scaledW * 0.5f));
            float clampedPy = Math.max(4.0f, Math.min(guiH - scaledH - 4.0f, snappedY - scaledH - 6.0f));
            float pillX = Math.round(clampedPx * guiScale) / (float) guiScale;
            float pillY = Math.round(clampedPy * guiScale) / (float) guiScale;

            pose.pushMatrix();
            pose.translate(pillX, pillY);
            pose.scale(labelScale, labelScale);
            graphics.fill(0, 0, pillW, pillH, 0xC80A0F17);
            graphics.fill(0, 0, 2, pillH, 0xFF000000 | rgb);
            graphics.outline(0, 0, pillW, pillH, 0xCC000000 | rgb);
            graphics.text(font, label, 5, 3, wp.deathPoint ? 0xFFFF6666 : 0xFFFFFFFF, true);
            pose.popMatrix();
        }
    }
}
