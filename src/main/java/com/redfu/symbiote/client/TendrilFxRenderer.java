package com.redfu.symbiote.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.redfu.symbiote.entity.TendrilFxEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * fabric.34: entidade so sincroniza ataques; quem desenha e o procedural
 * novo v009 preso ao Steve. Nenhum render do tentaculo antigo resta aqui.
 */
public class TendrilFxRenderer extends EntityRenderer<TendrilFxEntity, TendrilFxRenderer.State> {

    public static class State extends EntityRenderState {
        int strain = 5;
        int mode = TendrilFxEntity.MODE_GRAB;
        Vec3 targetRel = new Vec3(0, 0, 6);
    }

    // fabric.32: tentáculo sempre Preto, qualquer que seja a linhagem salva.
    private static final float BLACK_RADIUS = 0.09f;
    private static final int[] BLACK_TINT = {255, 255, 255};

    public TendrilFxRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    static float extendProgress(float age, int mode) {
        return extendProgress(age, mode, TendrilFxEntity.WHIP_MANUAL);
    }

    /** Progresso 0..1 da extensao. fabric.44 (C Predador rapido,
     *  aprovado pelo Davi): curva de velocidade CONTINUA -- a
     *  antecipacao ja move a ponta um pouco (sem platô em 0 que
     *  lia como salto a 30fps), o estalo entra com velocidade
     *  inicial casada e chega na maxima no impacto, hitstop
     *  cravado e recuo em onda que ja re-enrola pro proximo golpe.
     *  Timings de dano/impacto da fabric.43 intocados. */
    static float extendProgress(float age, int mode, int variant) {
        if (mode == TendrilFxEntity.MODE_EMERGE) {
            if (age < 6) return ease(age / 6f) * 0.45f;
            if (age < 14) return 0.45f;
            return 0.45f * (1f - ease((age - 14f) / 10f));
        }
        if (mode == TendrilFxEntity.MODE_BURST || variant == TendrilFxEntity.WHIP_MANUAL) {
            if (age < 2) return ease(age / 2f) * 0.25f;
            if (age < TendrilFxEntity.IMPACT_TICK)
                return 0.25f + ease((age - 2f) / (TendrilFxEntity.IMPACT_TICK - 2f)) * 0.75f;
            if (age < 12) return 1f;
            return Math.max(0f, 1f - ease((age - 12f) / 12f));
        }
        int anticipation = TendrilFxEntity.anticipationTicks(variant);
        int impact = TendrilFxEntity.impactTick(variant);
        int life = TendrilFxEntity.lifeTicks(variant);
        // antecipacao: enrola em S ja avancando 6% -- velocidade
        // nunca zera entre enrolar e estalar (sem degrau de tick)
        if (age < anticipation) {
            float t = Math.max(0f, age / anticipation);
            return 0.06f * t * t * (2f - t);
        }
        if (variant == TendrilFxEntity.WHIP_WRAP) {
            if (age < anticipation + 3) return 0.06f + 0.94f * whipEase((age - anticipation) / 3f);
            if (age < 20) return 1f; // voltas + aperta + puxa
            return Math.max(0f, 1f - ease((age - 20f) / (life - 20f)));
        }
        if (age < impact) return 0.06f + 0.94f * whipEase((age - anticipation) / 3f);
        if (age < impact + 2) return 1f; // hitstop
        return Math.max(0f, 1f - ease((age - impact - 2f) / (life - impact - 2f)));
    }

    /** Easing de chicote continuo (fabric.44): derivada inicial 0,04
     *  casa com o fim da antecipacao (0,06 em 5-6 ticks = ~0,012/tick;
     *  estalo: 0,94 x 0,04 / 3 ticks = ~0,013/tick, sem degrau) e
     *  derivada final 2,6 -- a ponta chega na velocidade maxima,
     *  oposto do smoothstep que desacelerava no alvo. Monotonica. */
    static float whipEase(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return 0.64f * t * t * t + 0.32f * t * t + 0.04f * t;
    }

    static TendrilFxEntity[] activeAttacks(Player owner, float partialTick) {
        TendrilFxEntity[] attacks = new TendrilFxEntity[6];
        for (TendrilFxEntity fx : owner.level().getEntitiesOfClass(TendrilFxEntity.class,
                owner.getBoundingBox().inflate(64),
                candidate -> candidate.ownerId() == owner.getId() && candidate.tendrilIndex() >= 0
                        && candidate.tendrilIndex() < 6 && candidate.mode() != TendrilFxEntity.MODE_EMERGE)) {
            // antecipacao em S tem progresso 0 mas precisa desenhar
            if (fx.mode() == TendrilFxEntity.MODE_GRAB
                    && fx.tickCount + partialTick >= TendrilFxEntity.lifeTicks(fx.whipVariant()))
                continue;
            int index = fx.tendrilIndex();
            TendrilFxEntity newest = attacks[index];
            if (newest == null || fx.tickCount < newest.tickCount
                    || (fx.tickCount == newest.tickCount && fx.getId() > newest.getId()))
                attacks[index] = fx;
        }
        return attacks;
    }

    static Vec3 targetInLocalSpace(PoseStack pose, TendrilFxEntity fx, Vec3 camera, float partialTick) {
        Entity targetEntity = fx.targetId() >= 0 ? fx.level().getEntity(fx.targetId()) : null;
        Vec3 target = targetEntity instanceof LivingEntity living
                ? living.getPosition(partialTick).add(0, living.getBbHeight() * 0.6, 0)
                : fx.targetPos();
        return worldToLocal(pose, target, camera);
    }

    static Vec3 worldToLocal(PoseStack pose, Vec3 target, Vec3 camera) {
        Vec3 relative = target.subtract(camera);
        Vector3f local = new Matrix4f(pose.last().pose()).invert()
                .transformPosition(new Vector3f((float) relative.x, (float) relative.y, (float) relative.z));
        return new Vec3(local.x, local.y, local.z);
    }

    private static float ease(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        // The entity synchronizes attacks; the player layer renders them.
    }

    /** fabric.29: tubo procedural sobre uma rota qualquer (híbrido). */
    static void submitTube(PoseStack pose, SubmitNodeCollector collector, int light,
                           int strain, Vec3[] points, double radiusScale, float age) {
        Identifier texture = Identifier.fromNamespaceAndPath("symbiote",
                "textures/entity/tendril_black.png");
        collector.submitCustomGeometry(pose, RenderTypes.entitySolid(texture),
                (poseEntry, consumer) -> draw(points, radiusScale, poseEntry, consumer, light,
                        null, BLACK_TINT, true, 1.0));
    }

    /** fabric.33: tubo procedural generico (lingua v009): perfil de raios
     *  por ponto, cor propria, sem garras, achatamento vertical. */
    static void submitProceduralTube(PoseStack pose, SubmitNodeCollector collector, int light,
                                     Vec3[] points, double[] radiusProfile, double baseRadius,
                                     int[] tint, boolean claws, double flatten) {
        submitProceduralTube(pose, collector, light, points, radiusProfile, baseRadius,
                tint, claws, flatten, "textures/entity/tendril_black.png");
    }

    /** fabric.37: textura propria por tubo. A lingua usa textura vermelha
     *  clara; com tendril_black (quase preto) o tint era multiplicado e
     *  a lingua saia sem cor em 1a e 3a pessoa (erro 2 do Davi). */
    static void submitProceduralTube(PoseStack pose, SubmitNodeCollector collector, int light,
                                     Vec3[] points, double[] radiusProfile, double baseRadius,
                                     int[] tint, boolean claws, double flatten, String texturePath) {
        Identifier texture = Identifier.fromNamespaceAndPath("symbiote", texturePath);
        collector.submitCustomGeometry(pose, RenderTypes.entitySolid(texture),
                (poseEntry, consumer) -> draw(points, baseRadius / BLACK_RADIUS, poseEntry,
                        consumer, light, radiusProfile, tint, claws, flatten));
    }

    private static void draw(Vec3[] points, double radiusScale,
                      PoseStack.Pose poseEntry, VertexConsumer consumer, int light,
                      double[] radiusProfile, int[] tint, boolean claws, double flatten) {
        float baseRadius = (float) (BLACK_RADIUS * radiusScale);
        Vec3 side = new Vec3(1, 0, 0);
        int segments = points.length - 1;
        Vec3 tip = points[segments];
        Vec3[] normals = new Vec3[points.length];
        Vec3[] binormals = new Vec3[points.length];
        Vec3 previousNormal = null;
        Vec3 previousTangent = new Vec3(0, 0, 1);
        for (int s = 0; s <= segments; s++) {
            Vec3 tangent = points[Math.min(s + 1, segments)].subtract(points[Math.max(0, s - 1)]);
            tangent = tangent.lengthSqr() < 1.0e-8 ? previousTangent : tangent.normalize();
            Vec3 normal = previousNormal == null ? Vec3.ZERO
                    : previousNormal.subtract(tangent.scale(previousNormal.dot(tangent)));
            if (normal.lengthSqr() < 1.0e-8) {
                Vec3 reference = Math.abs(tangent.y) > 0.9 ? side : new Vec3(0, 1, 0);
                normal = tangent.cross(reference);
            }
            normals[s] = normal.normalize();
            binormals[s] = tangent.cross(normals[s]).normalize();
            previousNormal = normals[s];
            previousTangent = tangent;
        }
        for (int s = 0; s < segments; s++) {
            float r0 = radiusProfile != null ? (float) (baseRadius * radiusProfile[s])
                    : baseRadius * (1f - 0.72f * (s / (float) segments));
            float r1 = radiusProfile != null ? (float) (baseRadius * radiusProfile[s + 1])
                    : baseRadius * (1f - 0.72f * ((s + 1) / (float) segments));
            tube(poseEntry, consumer, points[s], points[s + 1], normals[s], binormals[s],
                    normals[s + 1], binormals[s + 1], r0, r1, tint, light,
                    s / (float) segments, (s + 1) / (float) segments, flatten);
        }
        // fabric.34: sem garras do tentaculo antigo; ponta afunilada v009.
    }

    /** Tubo hexagonal entre dois pontos, afunilando de r0 para r1. */
    private static void tube(PoseStack.Pose poseEntry, VertexConsumer consumer, Vec3 a, Vec3 b,
                      float r0, float r1, int[] tint, int light, float vBase) {
        Vec3 axis = b.subtract(a);
        if (axis.lengthSqr() < 1.0e-8) return;
        axis = axis.normalize();
        Vec3 ref = Math.abs(axis.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 n1 = axis.cross(ref).normalize();
        Vec3 n2 = axis.cross(n1).normalize();
        tube(poseEntry, consumer, a, b, n1, n2, n1, n2, r0, r1, tint, light, vBase, vBase + 0.12f, 1.0);
    }

    private static void tube(PoseStack.Pose poseEntry, VertexConsumer consumer, Vec3 a, Vec3 b,
                      Vec3 n0, Vec3 b0, Vec3 n1, Vec3 b1, float r0, float r1,
                      int[] tint, int light, float v0, float v1, double flatten) {
        int sides = 6;
        for (int k = 0; k < sides; k++) {
            double a0 = k * Math.PI * 2 / sides;
            double a1 = (k + 1) * Math.PI * 2 / sides;
            Vec3 off00 = n0.scale(Math.cos(a0)).add(b0.scale(Math.sin(a0)));
            Vec3 off01 = n0.scale(Math.cos(a1)).add(b0.scale(Math.sin(a1)));
            Vec3 off10 = n1.scale(Math.cos(a0)).add(b1.scale(Math.sin(a0)));
            Vec3 off11 = n1.scale(Math.cos(a1)).add(b1.scale(Math.sin(a1)));
            Vec3 p00 = a.add(flat(off00, flatten).scale(r0));
            Vec3 p01 = a.add(flat(off01, flatten).scale(r0));
            Vec3 p11 = b.add(flat(off11, flatten).scale(r1));
            Vec3 p10 = b.add(flat(off10, flatten).scale(r1));
            float u0 = k / (float) sides, u1 = (k + 1) / (float) sides;
            vertex(poseEntry, consumer, p00, off00, tint, light, u0, v0);
            vertex(poseEntry, consumer, p01, off01, tint, light, u1, v0);
            vertex(poseEntry, consumer, p11, off11, tint, light, u1, v1);
            vertex(poseEntry, consumer, p10, off10, tint, light, u0, v1);
        }
    }

    private static Vec3 flat(Vec3 off, double flatten) {
        return flatten == 1.0 ? off : new Vec3(off.x, off.y * flatten, off.z);
    }

    private static void vertex(PoseStack.Pose poseEntry, VertexConsumer consumer, Vec3 pos, Vec3 normal,
                        int[] tint, int light, float u, float v) {
        consumer.addVertex(poseEntry, (float) pos.x, (float) pos.y, (float) pos.z)
                .setColor(tint[0], tint[1], tint[2], 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(poseEntry, (float) normal.x, (float) normal.y, (float) normal.z);
    }
}
