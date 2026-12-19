package com.redfu.symbiote.client;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ProceduralTentaclesTest {
    private static boolean insideBody(Vec3 p) {
        // mesmas hitboxes do render (sem o pad): caixa torácica/cabeça/quadril
        double[][] boxes = {{0.34, 0.95, 1.50, 0.24}, {0.32, 1.50, 1.92, 0.32}, {0.34, 0.50, 0.95, 0.24}};
        for (double[] b : boxes)
            if (Math.abs(p.x) < b[0] && p.y > b[1] && p.y < b[2] && Math.abs(p.z) < b[3]) return true;
        for (int s = -1; s <= 1; s += 2)
            if (p.distanceTo(new Vec3(s * 0.42, 1.42, 0)) < 0.27) return true;
        return false;
    }

    @Test
    void routeNeverCrossesTheBodyForTargetsAllAround() {
        for (int index = 0; index < 4; index++)
            for (int deg = 0; deg < 360; deg += 15)
                for (double dist : new double[]{1.2, 2.5, 4.0, 7.0}) {
                    double rad = Math.toRadians(deg);
                    Vec3 target = new Vec3(Math.sin(rad) * dist, 1.1, Math.cos(rad) * dist);
                    for (float progress : new float[]{0.35f, 0.7f, 1f}) {
                        Vec3[] route = ProceduralTentacles.routePoints(index, target, progress, false, 40f);
                        for (int s = 2; s < route.length - 1; s++)
                            assertTrue(!insideBody(route[s]),
                                    "index " + index + " deg " + deg + " dist " + dist
                                            + " seg " + s + " at " + route[s]);
                    }
                }
    }

    @Test
    void tipPiercesTheTargetAtFullExtensionWithinReach() {
        Vec3 target = new Vec3(0.4, 1.1, 3.0);
        for (int index = 0; index < 4; index++) {
            Vec3[] route = ProceduralTentacles.routePoints(index, target, 1f, false, 10f);
            assertEquals(0, route[route.length - 1].distanceTo(target), 1.0e-9);
        }
    }

    @Test
    void farTargetIsCappedInsteadOfStretchingThroughTheBody() {
        Vec3 far = new Vec3(0, 1.1, 20);
        for (int index = 0; index < 4; index++) {
            Vec3 capped = ProceduralTentacles.capReach(index, far);
            assertEquals(ProceduralTentacles.MAX_REACH,
                    capped.distanceTo(ProceduralTentacles.gatePoint(index)), 1.0e-9);
            Vec3[] route = ProceduralTentacles.routePoints(index, far, 1f, false, 10f);
            assertTrue(ProceduralTentacles.radiusScale(route) < 1.0);
            assertTrue(ProceduralTentacles.radiusScale(route) >= 0.58);
        }
    }

    @Test
    void spiderGatesSitOutsideTheSilhouette() {
        for (int index = 0; index < 4; index++) {
            Vec3 gate = ProceduralTentacles.gatePoint(index);
            assertTrue(Math.abs(gate.x) >= 0.88);
            if (ProceduralTentacles.isTop(index)) assertTrue(gate.y > 1.92); // acima da cabeça/ombro
            else assertTrue(gate.y < 0.95); // lateral do quadril
            assertTrue(!insideBody(gate));
            assertTrue(!insideBody(ProceduralTentacles.idleTip(index, 25f)));
        }
    }

    @Test
    void idleWanderIsVisibleAndAsymmetric() {
        ProceduralTentacles.stateAmp = 1.0;
        ProceduralTentacles.stateSpeed = 0.85;
        ProceduralTentacles.stateDrag = 0.0;
        ProceduralTentacles.stateSpread = 1.0;
        double range = 0;
        Vec3 first = ProceduralTentacles.idleTip(0, 0f);
        for (float age = 0; age < 400; age += 5)
            range = Math.max(range, first.distanceTo(ProceduralTentacles.idleTip(0, age)));
        assertTrue(range > 0.25, "wander visivel, nao estatua: " + range);
        // esquerda nao e espelho exato da direita
        Vec3 left = ProceduralTentacles.idleTip(0, 37f);
        Vec3 right = ProceduralTentacles.idleTip(1, 37f);
        assertTrue(Math.abs(left.y - right.y) > 0.01 || Math.abs(left.z - right.z) > 0.01);
    }

    @Test
    void verletTipLagsThenConvergesAndBaseStaysFixed() {
        Vec3[] desiredA = ProceduralTentacles.routePoints(0, null, 0f, false, 10f);
        Vec3[] desiredB = ProceduralTentacles.routePoints(0, new Vec3(0, 1.1, 4.0), 1f, false, 10f);
        ProceduralTentacles.SimState sim = new ProceduralTentacles.SimState();
        ProceduralTentacles.simulateStep(sim, desiredA, 1.0, 0.85, 0.86);
        Vec3[] afterOne = ProceduralTentacles.simulateStep(sim, desiredB, 1.0, 0.85, 0.86);
        double lag = afterOne[afterOne.length - 1].distanceTo(desiredB[desiredB.length - 1]);
        assertTrue(lag > 0.2, "ponta atrasa (inercia): " + lag);
        Vec3[] settled = afterOne;
        for (int i = 0; i < 120; i++)
            settled = ProceduralTentacles.simulateStep(sim, desiredB, 1.0, 0.85, 0.86);
        assertTrue(settled[settled.length - 1].distanceTo(desiredB[desiredB.length - 1]) < 0.05);
        assertEquals(0, settled[0].distanceTo(desiredB[0]), 1.0e-9);
    }

    @Test
    void radiusProfileIsThickBaseThinTip() {
        double[] profile = ProceduralTentacles.radiusProfile(0, 10f, 1.0);
        assertTrue(profile[0] > 0.95);
        assertTrue(profile[profile.length / 2] < profile[0]);
        assertTrue(profile[profile.length - 1] < 0.25);
        assertTrue(profile[profile.length - 1] > 0.05);
    }

    @Test
    void pointingTentaclesAimWithoutPiercing() {
        Vec3 target = new Vec3(0, 1.1, 4.0);
        Vec3[] idle = ProceduralTentacles.routePoints(0, null, 0f, false, 10f);
        Vec3[] pointing = ProceduralTentacles.routePoints(0, target, 0f, true, 10f);
        double idleDist = idle[idle.length - 1].distanceTo(target);
        double pointingDist = pointing[pointing.length - 1].distanceTo(target);
        assertTrue(pointingDist < idleDist);
        assertTrue(pointingDist > 1.0); // aponta, não perfura
    }
}
