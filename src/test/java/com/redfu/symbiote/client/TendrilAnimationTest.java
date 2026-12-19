package com.redfu.symbiote.client;

import com.redfu.symbiote.entity.TendrilFxEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class TendrilAnimationTest {
    @Test
    void attackExtendsAndReturnsSmoothlyWithinItsLifetime() {
        assertEquals(0f, TendrilFxRenderer.extendProgress(0, TendrilFxEntity.MODE_GRAB));
        assertTrue(TendrilFxRenderer.extendProgress(10, TendrilFxEntity.MODE_GRAB) > 0f);
        assertEquals(1f, TendrilFxRenderer.extendProgress(15, TendrilFxEntity.MODE_GRAB));
        assertTrue(TendrilFxRenderer.extendProgress(30, TendrilFxEntity.MODE_GRAB) < 1f);
        assertEquals(0f, TendrilFxRenderer.extendProgress(36, TendrilFxEntity.MODE_GRAB));
        for (int tick = 0; tick < 36; tick++) {
            float before = TendrilFxRenderer.extendProgress(tick, TendrilFxEntity.MODE_GRAB);
            float after = TendrilFxRenderer.extendProgress(tick + 1, TendrilFxEntity.MODE_GRAB);
            assertTrue(Math.abs(after - before) < 0.2f);
        }
    }

    @Test
    void curvedTentacleStartsAtAnchorAndEndsAtTarget() {
        Vec3 target = new Vec3(3, -1, 4);
        Vec3[] points = TendrilFxRenderer.curvePoints(target, 23f, 16);
        assertEquals(0, points[0].distanceTo(Vec3.ZERO), 1.0e-9);
        assertEquals(0, points[16].distanceTo(target), 1.0e-9);
        assertTrue(points[8].distanceTo(target.scale(0.5)) > 0.01);
    }

    @Test
    void targetCoordinatesRespectTheRotatedPlayerPoseAndCamera() {
        PoseStack pose = new PoseStack();
        pose.translate(5, 2, -3);
        pose.rotate(new Quaternionf().rotateXYZ(0.7f, -0.5f, 0.2f));
        pose.scale(1.2f, 0.8f, 1.1f);
        Vec3 local = new Vec3(1, 2, -4);
        Vector3f relative = pose.last().pose().transformPosition(
                new Vector3f((float) local.x, (float) local.y, (float) local.z));
        Vec3 camera = new Vec3(1200, 100, -800);
        Vec3 target = camera.add(relative.x, relative.y, relative.z);

        assertEquals(0, TendrilFxRenderer.worldToLocal(pose, target, camera).distanceTo(local), 1.0e-5);
    }

    @Test
    void firstPersonTentaclesEnterFromOutsideTheViewport() {
        double halfFov = Math.tan(Math.toRadians(Camera.BASE_HUD_FOV / 2.0));
        for (double aspect : new double[]{4.0 / 3, 16.0 / 9, 32.0 / 9}) {
            for (int i = 0; i < 4; i++) {
                FirstPersonTentacles.Layout layout = FirstPersonTentacles.layout(i, aspect, 10f);
                Vec3 root = layout.root();
                Vec3 tip = root.add(layout.idleTip());
                assertTrue(Math.abs(root.x) - 0.11 > -root.z * halfFov * aspect);
                assertTrue(Math.abs(tip.x) < -tip.z * halfFov * aspect);
                assertTrue(Math.abs(tip.y) < -tip.z * halfFov);
                Vec3[] curve = TendrilFxRenderer.curvePoints(layout.idleTip(), 10f + i, 16);
                assertTrue(java.util.Arrays.stream(curve).map(root::add).anyMatch(point ->
                        Math.abs(point.x) < -point.z * halfFov * aspect
                                && Math.abs(point.y) < -point.z * halfFov));
            }
        }
    }
}
