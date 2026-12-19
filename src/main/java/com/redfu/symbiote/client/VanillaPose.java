package com.redfu.symbiote.client;

import com.geckolib.animation.state.BoneSnapshot;
import com.geckolib.renderer.base.BoneSnapshots;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * fabric.72 (ordem do Davi, 2026-12-17): animacoes proprias de
 * bater/nadar/pular descartadas e as que nao existiam (tomar pocao,
 * comer, arco etc.) passam a ser as do Minecraft mesmo.
 *
 * Como: o traje e um corpo inteiro GeckoLib com o Steve escondido,
 * entao "animacao vanilla" nao e trocar de clipe -- e dirigir os
 * ossos do traje pela pose que o PlayerModel vanilla acabou de
 * calcular no setupAnim (setupSwimAnimation, setupAttackAnimation,
 * pose de usar item e pernas/braco no ar ja vem prontos de la).
 * O clipe base continua idle/morph-hold so para olhos, aranha,
 * tentaculos e escala do morph seguirem vivos.
 *
 * Conversao: o geo e espelhado em X (export nativo) e o renderer
 * desfaz scale(-1,-1,1); rotacao vanilla (x,y,z) vira (-x,-y,z)
 * no osso. Nome de osso tambem e espelhado: o braco/perna
 * anatomicos direitos sao left_arm/left_leg no geo (o morph da
 * mao direita pendura no left_forearm).
 *
 * Conexao (2026-12-17, passo 2 da pesquisa): apply recebe o peso
 * da rampa (0..1, GeckoSymbiote.Suit.vanillaWeight) e mistura a
 * pose do clipe base com a vanilla em vez de sobrescrever seco.
 * Peso 1 = comportamento fabric.72 exato; peso 0 = clipe puro.
 * A mistura e angular pelo caminho curto (wrap em +-pi), para um
 * osso a 350 graus no clipe nao girar o caminho longo ate 0.
 */
public final class VanillaPose {
    private VanillaPose() {}

    private record Pose(float[] head, float[] body, float[] rightArm,
                        float[] leftArm, float[] rightLeg, float[] leftLeg) {}

    private static final Map<Integer, Pose> BY_ENTITY_ID = new ConcurrentHashMap<>();

    private static float[] rot(ModelPart part) {
        return new float[]{part.xRot, part.yRot, part.zRot};
    }

    /** Chamado no fim do PlayerModel.setupAnim (PlayerModelMixin). */
    public static void capture(AvatarRenderState state, PlayerModel model) {
        if (state == null || model == null) return;
        BY_ENTITY_ID.put(state.id, new Pose(rot(model.head), rot(model.body),
                rot(model.rightArm), rot(model.leftArm),
                rot(model.rightLeg), rot(model.leftLeg)));
    }

    /** Lerp angular pelo caminho curto, radianos. */
    private static float lerpAngle(float from, float to, float w) {
        float diff = (to - from) % (2f * (float) Math.PI);
        if (diff > Math.PI) diff -= 2f * (float) Math.PI;
        if (diff < -Math.PI) diff += 2f * (float) Math.PI;
        return from + diff * w;
    }

    private static void blend(BoneSnapshot s, float x, float y, float z,
                              float w) {
        // vanilla (x,y,z) -> osso do geo espelhado (-x,-y,z), radianos
        s.setRotation(lerpAngle(s.getRotX(), -x, w),
                lerpAngle(s.getRotY(), -y, w),
                lerpAngle(s.getRotZ(), z, w));
    }

    private static void set(BoneSnapshots snapshots, String bone,
                            float x, float y, float z, float w) {
        snapshots.ifPresent(bone, s -> blend(s, x, y, z, w));
    }

    private static void setLocal(BoneSnapshots snapshots, String bone,
                                 float[] part, float[] parent, float w) {
        // bracos/cabeca sao filhos do suit_torso no geo, mas no
        // vanilla sao filhos da raiz: local = parte - tronco.
        set(snapshots, bone, part[0] - parent[0], part[1] - parent[1],
                part[2] - parent[2], w);
    }

    /**
     * Aplica a pose vanilla capturada nos ossos do traje, misturada
     * com a pose do clipe base pelo peso da rampa (smoothstep).
     */
    static void apply(Player player, BoneSnapshots snapshots, float weight) {
        Pose pose = BY_ENTITY_ID.get(player.getId());
        if (pose == null) return;
        float clamped = Math.max(0f, Math.min(1f, weight));
        final float w = clamped * clamped * (3f - 2f * clamped);
        if (w <= 0.001f) return;
        // Raiz neutra com peso 1: sem o balanco do clipe idle por
        // baixo; na rampa o balanco sai/entram junto com o peso.
        snapshots.ifPresent("body_root", s -> {
            s.setRotation(lerpAngle(s.getRotX(), 0f, w),
                    lerpAngle(s.getRotY(), 0f, w),
                    lerpAngle(s.getRotZ(), 0f, w));
            s.setTranslation(s.getTranslateX() * (1f - w),
                    s.getTranslateY() * (1f - w),
                    s.getTranslateZ() * (1f - w));
        });
        set(snapshots, "suit_torso", pose.body()[0], pose.body()[1], pose.body()[2], w);
        setLocal(snapshots, "head_group", pose.head(), pose.body(), w);
        // Anatomia direita = left_* no geo espelhado, e vice-versa.
        setLocal(snapshots, "left_arm", pose.rightArm(), pose.body(), w);
        setLocal(snapshots, "right_arm", pose.leftArm(), pose.body(), w);
        set(snapshots, "left_leg", pose.rightLeg()[0], pose.rightLeg()[1],
                pose.rightLeg()[2], w);
        set(snapshots, "right_leg", pose.leftLeg()[0], pose.leftLeg()[1],
                pose.leftLeg()[2], w);
        // Vanilla nao tem cotovelo/joelho: antebraco e canela retos
        // com peso 1, sem a dobra que o clipe base (morph-hold)
        // deixaria; na rampa a dobra sai junto com o peso.
        for (String bone : new String[]{"left_forearm", "right_forearm",
                "left_shin", "right_shin"})
            snapshots.ifPresent(bone, s -> s.setRotation(
                    lerpAngle(s.getRotX(), 0f, w),
                    lerpAngle(s.getRotY(), 0f, w),
                    lerpAngle(s.getRotZ(), 0f, w)));
    }
}
