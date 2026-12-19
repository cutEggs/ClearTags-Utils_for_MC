package com.cleartags.client.render;

import com.cleartags.client.config.ClearTagsConfig;
import com.cleartags.client.config.ClearTagsConfig.Waypoint;
import com.cleartags.client.util.WaypointManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.phys.Vec3;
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

            int rgb = wp.colorRgb & 0xFFFFFF;
            int ix = Math.round(sx);
            int iy = Math.round(sy);

            // Draw delicate 1px vertical hairline beam fading upward above the waypoint pin
            int beamH = Math.max(20, Math.min(96, (int) (1600.0 / Math.max(12.0, dist))));
            int topY = Math.max(0, iy - beamH);
            int segments = 6;
            int segH = Math.max(1, (iy - topY) / segments);
            for (int s = 0; s < segments; s++) {
                int y1 = iy - (s + 1) * segH;
                int y2 = iy - s * segH;
                int alpha = Math.max(12, 110 - s * 17);
                int beamCol = (alpha << 24) | rgb;
                graphics.fill(ix, Math.max(0, y1), ix + 1, Math.min(guiH, y2), beamCol);
            }

            // Crosshair proximity check (within 26px of pin OR within 14px horizontally along the beam)
            float cdx = sx - crosshairX;
            float cdy = sy - crosshairY;
            boolean focused = (cdx * cdx + cdy * cdy <= 26.0f * 26.0f)
                || (Math.abs(cdx) <= 14.0f && crosshairY >= topY - 4 && crosshairY <= iy + 6);

            // Minimal crisp 3x3 colored pin with subtle dark shadow (no bulky white focus box)
            graphics.fill(ix - 2, iy - 2, ix + 3, iy + 3, 0x88090D14);
            graphics.fill(ix - 1, iy - 1, ix + 2, iy + 2, 0xFF000000 | rgb);

            if (onlyOnLook && !focused && !wp.deathPoint) {
                continue;
            }

            // Glass pill label cleanly above the pin
            String prefix = wp.deathPoint ? "\u2620 " : "";
            String label = prefix + wp.name + " (" + Math.round(dist) + "m)";
            int tw = font.width(label);
            int pillW = tw + 8;
            int pillH = font.lineHeight + 5;
            int px = Math.max(4, Math.min(guiW - pillW - 4, ix - pillW / 2));
            int py = Math.max(4, Math.min(guiH - pillH - 4, iy - pillH - 6));

            graphics.fill(px, py, px + pillW, py + pillH, 0xC80A0F17);
            graphics.fill(px, py, px + 2, py + pillH, 0xFF000000 | rgb);
            graphics.outline(px, py, pillW, pillH, 0xCC000000 | rgb);
            graphics.text(font, label, px + 5, py + 3, wp.deathPoint ? 0xFFFF6666 : 0xFFFFFFFF, true);
        }
    }
}
