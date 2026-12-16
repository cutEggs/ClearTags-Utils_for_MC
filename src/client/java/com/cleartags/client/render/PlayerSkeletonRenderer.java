package com.cleartags.client.render;

import com.cleartags.client.mixin.GuiGraphicsExtractorAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class PlayerSkeletonRenderer {
    private static final int BONE_COLOR = 0xFFFFFFFF;
    private static final int FRIEND_BONE_COLOR = 0xFF55CCFF;
    private static final int LOOK_COLOR = 0xFF55FFFF;
    private static final float NEAR_CLIP_W = 0.05f;

    private PlayerSkeletonRenderer() {}

    public static void renderSkeleton(
        GuiGraphicsExtractor graphics,
        Minecraft mc,
        AbstractClientPlayer player,
        float partialTick,
        Vec3 camPos,
        Matrix4f viewProj,
        int guiW,
        int guiH,
        boolean isFriend
    ) {
        GuiRenderState guiRenderState = ((GuiGraphicsExtractorAccessor) graphics).cleartags$getGuiRenderState();
        if (guiRenderState == null) return;

        float pxPerGuiX = (float) mc.getWindow().getWidth() / Math.max(1, guiW);
        float pxPerGuiY = (float) mc.getWindow().getHeight() / Math.max(1, guiH);
        float halfWidthPx = ItemEspRenderer.getConfiguredHalfLineWidthPx();
        int boneColor = 0xFF000000 | PlayerEspRenderer.resolvePlayerRgb(player);

        Vec3 base = player.getPosition(partialTick);

        float bodyYawDeg = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
        float headYawDeg = Mth.rotLerp(partialTick, player.yHeadRotO, player.yHeadRot);
        float headPitchDeg = player.getXRot(partialTick);

        double bodyYawRad = Math.toRadians(bodyYawDeg);
        // Minecraft yaw=0 faces +Z (South); right side when facing +Z is -X (West)
        double fwdX = -Math.sin(bodyYawRad);
        double fwdZ = Math.cos(bodyYawRad);
        double rightX = -Math.cos(bodyYawRad);
        double rightZ = -Math.sin(bodyYawRad);

        boolean crouching = player.isCrouching();
        boolean riding = player.isPassenger();
        boolean horizontal = player.isVisuallySwimming() || player.isFallFlying();

        // Limb swing animation matching vanilla HumanoidModel
        float limbPos = player.walkAnimation.position(partialTick);
        float limbSpeed = Math.min(1.0f, player.walkAnimation.speed(partialTick));

        float rightLegPitch = Mth.cos(limbPos * 0.6662f) * 1.4f * limbSpeed;
        float leftLegPitch = Mth.cos(limbPos * 0.6662f + (float) Math.PI) * 1.4f * limbSpeed;
        float rightArmPitch = Mth.cos(limbPos * 0.6662f + (float) Math.PI) * limbSpeed;
        float leftArmPitch = Mth.cos(limbPos * 0.6662f) * limbSpeed;

        if (riding) {
            rightLegPitch = -1.4137f;
            leftLegPitch = -1.4137f;
            rightArmPitch -= 0.6283f;
            leftArmPitch -= 0.6283f;
        }

        // Compute anatomical joints in world space
        Vec3 pelvis;
        Vec3 neck;
        Vec3 headTop;
        Vec3 leftHip;
        Vec3 rightHip;
        Vec3 leftShoulder;
        Vec3 rightShoulder;
        Vec3 leftFoot;
        Vec3 rightFoot;
        Vec3 leftHand;
        Vec3 rightHand;

        double hipHalfW = 0.125;
        double shoulderHalfW = 0.3125;
        double legLen = 0.72;
        double armLen = 0.68;

        if (horizontal) {
            // Prone / swimming / elytra pose aligned along look vector
            double pitchRad = Math.toRadians(headPitchDeg);
            double hx = -Math.sin(Math.toRadians(headYawDeg)) * Math.cos(pitchRad);
            double hy = -Math.sin(pitchRad);
            double hz = Math.cos(Math.toRadians(headYawDeg)) * Math.cos(pitchRad);
            Vec3 axis = new Vec3(hx, hy, hz).normalize();
            Vec3 center = base.add(0.0, 0.30, 0.0);

            pelvis = center.subtract(axis.scale(0.15));
            neck = center.add(axis.scale(0.50));
            headTop = neck.add(axis.scale(0.32));

            Vec3 rightVec = new Vec3(rightX, 0.0, rightZ);
            leftHip = pelvis.subtract(rightVec.scale(hipHalfW));
            rightHip = pelvis.add(rightVec.scale(hipHalfW));
            leftShoulder = neck.subtract(rightVec.scale(shoulderHalfW));
            rightShoulder = neck.add(rightVec.scale(shoulderHalfW));

            leftFoot = leftHip.subtract(axis.scale(legLen));
            rightFoot = rightHip.subtract(axis.scale(legLen));
            leftHand = leftShoulder.subtract(axis.scale(armLen * 0.75)).subtract(rightVec.scale(0.08));
            rightHand = rightShoulder.subtract(axis.scale(armLen * 0.75)).add(rightVec.scale(0.08));
        } else {
            double pelvisY = crouching ? 0.66 : 0.75;
            double pelvisBack = crouching ? -0.14 : 0.0;
            double neckY = crouching ? 1.24 : 1.44;
            double neckFwd = crouching ? 0.06 : 0.0;

            pelvis = base.add(fwdX * pelvisBack, pelvisY, fwdZ * pelvisBack);
            neck = base.add(fwdX * neckFwd, neckY, fwdZ * neckFwd);
            headTop = neck.add(0.0, 0.32, 0.0);

            leftHip = pelvis.add(-rightX * hipHalfW, 0.0, -rightZ * hipHalfW);
            rightHip = pelvis.add(rightX * hipHalfW, 0.0, rightZ * hipHalfW);

            leftShoulder = neck.add(-rightX * shoulderHalfW, -0.04, -rightZ * shoulderHalfW);
            rightShoulder = neck.add(rightX * shoulderHalfW, -0.04, rightZ * shoulderHalfW);

            // Pitch angle > 0 swings limb backward, < 0 swings forward (matching HumanoidModel xRot)
            leftFoot = extendLimb(leftHip, fwdX, fwdZ, leftLegPitch, legLen);
            rightFoot = extendLimb(rightHip, fwdX, fwdZ, rightLegPitch, legLen);
            leftHand = extendLimb(leftShoulder, fwdX, fwdZ, leftArmPitch, armLen);
            rightHand = extendLimb(rightShoulder, fwdX, fwdZ, rightArmPitch, armLen);
        }

        // Head look-direction indicator (short cyan pointer from head center)
        double hYawRad = Math.toRadians(headYawDeg);
        double hPitchRad = Math.toRadians(headPitchDeg);
        double lookX = -Math.sin(hYawRad) * Math.cos(hPitchRad);
        double lookY = -Math.sin(hPitchRad);
        double lookZ = Math.cos(hYawRad) * Math.cos(hPitchRad);
        Vec3 headCenter = neck.lerp(headTop, 0.6);
        Vec3 lookTip = headCenter.add(lookX * 0.30, lookY * 0.30, lookZ * 0.30);

        // Draw bones with exact physical-pixel subpixel quads (eliminates integer GUI-px stepping jitter)
        drawBone(guiRenderState, pelvis, neck, camPos, viewProj, guiW, guiH, pxPerGuiX, pxPerGuiY, halfWidthPx, boneColor);
        drawBone(guiRenderState, neck, headTop, camPos, viewProj, guiW, guiH, pxPerGuiX, pxPerGuiY, halfWidthPx, boneColor);
        drawBone(guiRenderState, headCenter, lookTip, camPos, viewProj, guiW, guiH, pxPerGuiX, pxPerGuiY, halfWidthPx, LOOK_COLOR);
        drawBone(guiRenderState, leftShoulder, rightShoulder, camPos, viewProj, guiW, guiH, pxPerGuiX, pxPerGuiY, halfWidthPx, boneColor);
        drawBone(guiRenderState, leftShoulder, leftHand, camPos, viewProj, guiW, guiH, pxPerGuiX, pxPerGuiY, halfWidthPx, boneColor);
        drawBone(guiRenderState, rightShoulder, rightHand, camPos, viewProj, guiW, guiH, pxPerGuiX, pxPerGuiY, halfWidthPx, boneColor);
        drawBone(guiRenderState, leftHip, rightHip, camPos, viewProj, guiW, guiH, pxPerGuiX, pxPerGuiY, halfWidthPx, boneColor);
        drawBone(guiRenderState, leftHip, leftFoot, camPos, viewProj, guiW, guiH, pxPerGuiX, pxPerGuiY, halfWidthPx, boneColor);
        drawBone(guiRenderState, rightHip, rightFoot, camPos, viewProj, guiW, guiH, pxPerGuiX, pxPerGuiY, halfWidthPx, boneColor);
    }

    private static Vec3 extendLimb(Vec3 origin, double fwdX, double fwdZ, float pitchRad, double length) {
        double horizontalOffset = -Math.sin(pitchRad) * length;
        double verticalOffset = -Math.cos(pitchRad) * length;
        return origin.add(fwdX * horizontalOffset, verticalOffset, fwdZ * horizontalOffset);
    }

    private static void drawBone(
        GuiRenderState guiRenderState,
        Vec3 worldA,
        Vec3 worldB,
        Vec3 camPos,
        Matrix4f viewProj,
        int guiW,
        int guiH,
        float pxPerGuiX,
        float pxPerGuiY,
        float halfWidthPx,
        int color
    ) {
        Vector4f clipA = new Vector4f(
            (float) (worldA.x - camPos.x),
            (float) (worldA.y - camPos.y),
            (float) (worldA.z - camPos.z),
            1.0f
        ).mul(viewProj);

        Vector4f clipB = new Vector4f(
            (float) (worldB.x - camPos.x),
            (float) (worldB.y - camPos.y),
            (float) (worldB.z - camPos.z),
            1.0f
        ).mul(viewProj);

        // Clip against camera near plane in homogeneous clip space
        if (clipA.w <= NEAR_CLIP_W && clipB.w <= NEAR_CLIP_W) {
            return;
        }
        if (clipA.w <= NEAR_CLIP_W) {
            float t = (NEAR_CLIP_W - clipA.w) / (clipB.w - clipA.w);
            clipA.lerp(clipB, t);
        } else if (clipB.w <= NEAR_CLIP_W) {
            float t = (NEAR_CLIP_W - clipB.w) / (clipA.w - clipB.w);
            clipB.lerp(clipA, t);
        }

        float x1 = ((clipA.x / clipA.w) * 0.5f + 0.5f) * guiW;
        float y1 = (1.0f - ((clipA.y / clipA.w) * 0.5f + 0.5f)) * guiH;
        float x2 = ((clipB.x / clipB.w) * 0.5f + 0.5f) * guiW;
        float y2 = (1.0f - ((clipB.y / clipB.w) * 0.5f + 0.5f)) * guiH;

        // 2D Liang-Barsky screen clip so off-screen bones stay bounded
        float[] clipped = clipSegment2D(x1, y1, x2, y2, guiW, guiH);
        if (clipped == null) return;

        ItemEspRenderer.drawExactPixelLine(
            guiRenderState,
            clipped[0], clipped[1], clipped[2], clipped[3],
            pxPerGuiX, pxPerGuiY, halfWidthPx, color
        );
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
}
