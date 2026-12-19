package com.redfu.symbiote.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Lingua procedural do modelo final v009, recalculada em codigo a cada
 * frame. Receita v009: 8 pontos, onda viajando base->ponta + harmonico
 * fora de fase, extensao respirando, raios [1,1,.98,.94,.87,.76,.60,.10]
 * com peristaltismo e ponta viva.
 *
 * fabric.38 (ordem do Davi): a lingua e FIXA no modelo 3D. Ela e
 * submetida como PerBoneRender do osso "mouth" do geo, ou seja, a pose
 * recebida ja e a matriz exata da boca renderizada (hierarquia
 * body_root -> suit_torso -> head_group -> mouth, com pose do Steve e
 * clip personalizado). A base fica ancorada rigida ao rosto: nao se
 * mexe com a camera, nao recebe rotacao/offset independente de
 * animacao de personagem nem de estado (rugido/furia/dano/nadar nao
 * deslocam mais a lingua). O unico movimento proprio e a onda
 * procedural v009 nos pontos relativos a boca.
 *
 * Eixos locais do osso (espaco geo): +x lado, +y cima, -z frente.
 * A receita v009 usa z pra frente e y negativo pra baixo, entao o
 * ponto local e (x, y, -z) a partir do pivo da boca.
 *
 * Timing (ArmorTransition): oculta durante a transformacao ate o
 * rosto 3D fechar, emerge gradualmente depois; ao destransformar
 * recolhe antes de o rosto abrir.
 */
final class ProceduralTongue {
    private ProceduralTongue() {}

    private static final int POINTS = 8;
    private static final int SEGMENTS = 28;
    private static final double[] BASE_RADII =
            {1.00, 1.00, 0.98, 0.94, 0.87, 0.76, 0.60, 0.10};
    private static final int[] TINT = {255, 255, 255}; // cor vem da textura vermelha

    /**
     * @param reveal 0..1 de ArmorTransition.tongueReveal(): 0 oculta,
     *               1 totalmente emergida. Escala comprimento e raio,
     *               entao a emergencia/recolhimento e gradual e a base
     *               nunca sai do pivo da boca.
     * @param pose   pose exata do osso "mouth" (PerBoneRender do GeckoLib)
     */
    static void submitAtMouth(Player player, float reveal, float age,
                       PoseStack pose, SubmitNodeCollector collector, int light) {
        if (reveal <= 0.01f) return;
        boolean dead = !player.isAlive(); // fabric.41: sem clip de morte
        double emerge = reveal * reveal * (3 - 2 * reveal); // smoothstep
        if (dead) emerge *= 0.25;
        if (emerge <= 0.01) return;

        double theta = 2.0 * Math.PI * age / 80.0; // loop v009: 96f@24fps
        double extension = 0.90 + 0.075 * Math.sin(2 * theta - 0.75)
                + 0.025 * Math.sin(3 * theta + 0.35);

        Vec3[] control = new Vec3[POINTS];
        double[] radii = new double[POINTS];
        for (int i = 0; i < POINTS; i++) {
            double s = i / (double) (POINTS - 1);
            double mobility = smoothstep(0.08, 1.0, s);
            double amp = (0.018 + 0.205 * Math.pow(s, 1.45)) * mobility;
            double x = amp * Math.sin(2 * theta - 2.35 * s + 0.25)
                    + 0.38 * amp * Math.sin(3 * theta - 3.40 * s - 0.65);
            double z = 0.78 * extension * Math.pow(s, 0.94)
                    + 0.018 * mobility * Math.sin(2 * theta - 1.8 * s);
            double y = -0.025 * s - 0.39 * Math.pow(s, 1.72)
                    + (0.018 + 0.105 * Math.pow(s, 1.55)) * mobility
                            * Math.cos(2 * theta - 2.05 * s - 0.45)
                    + 0.028 * mobility * Math.sin(4 * theta - 4.2 * s);
            if (i == POINTS - 1) { // ponta viva
                x += 0.035 * Math.sin(4 * theta - 1.1);
                y += 0.030 * Math.cos(3 * theta + 0.4);
            }
            control[i] = new Vec3(x * emerge, y * emerge, z * emerge);
            double pulse = 1.0 + 0.045 * mobility * Math.sin(3 * theta - 4.5 * s);
            radii[i] = BASE_RADII[i] * pulse;
        }

        Vec3[] points = new Vec3[SEGMENTS + 1];
        double[] pointRadii = new double[SEGMENTS + 1];
        for (int sIdx = 0; sIdx <= SEGMENTS; sIdx++) {
            double t = sIdx / (double) SEGMENTS;
            Vec3 local = catmullRom(control, t);
            // Relativo ao pivo da boca, eixos geo: frente -z, baixo -y.
            // Base levemente dentro da boca (+z) pra nunca flutuar fora
            // do rosto; o resto sai pela frente.
            points[sIdx] = new Vec3(local.x, local.y, 0.03 - local.z);
            pointRadii[sIdx] = sampleRadii(radii, t);
        }
        TendrilFxRenderer.submitProceduralTube(pose, collector, light, points,
                pointRadii, 0.095 * emerge, TINT, false, 0.62,
                "textures/entity/lingua_simbionte_preto.png");
    }

    private static double sampleRadii(double[] radii, double t) {
        double scaled = t * (radii.length - 1);
        int i = Math.min(radii.length - 2, (int) Math.floor(scaled));
        double u = scaled - i;
        return radii[i] * (1 - u) + radii[i + 1] * u;
    }

    private static double smoothstep(double a, double b, double x) {
        double t = Math.max(0, Math.min(1, (x - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }

    private static Vec3 catmullRom(Vec3[] control, double t) {
        double scaled = t * (control.length - 1);
        int i = Math.min(control.length - 2, (int) Math.floor(scaled));
        double u = scaled - i;
        Vec3 p0 = control[Math.max(0, i - 1)];
        Vec3 p1 = control[i];
        Vec3 p2 = control[i + 1];
        Vec3 p3 = control[Math.min(control.length - 1, i + 2)];
        double u2 = u * u, u3 = u2 * u;
        return p1.scale(2)
                .add(p2.subtract(p0).scale(u))
                .add(p0.scale(2).subtract(p1.scale(5)).add(p2.scale(4)).subtract(p3).scale(u2))
                .add(p3.subtract(p0).add(p1.scale(3)).subtract(p2.scale(3)).scale(u3))
                .scale(0.5);
    }
}
