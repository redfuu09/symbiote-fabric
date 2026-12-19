package com.redfu.symbiote.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.redfu.symbiote.SymbioteMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;

/**
 * ficha5: morphs em 1a pessoa. Garra/lamina/martelo na DIREITA
 * (lamina/martelo para cima, garra maior, bater curto e rapido);
 * escudo com liga/desliga proprio na ESQUERDA, junto de qualquer
 * arma, tamanho do escudo vanilla, defendendo ao segurar o direito
 * igual escudo do Minecraft. Item selecionado na hotbar ESCONDE o
 * morph daquela mao (so o item aparece -- correcao do Davi).
 * Estagio 2: antebraco coberto de gosma preta segurando o morph.
 * Sem morph: maos normais, sem mao preta gigante destransformado.
 */
public final class FirstPersonMorph {
    private FirstPersonMorph() {}

    private static SymbioteUiState ui() {
        return SymbioteUiState.parse(SymbioteClient.lastState);
    }

    /** fabric.76: so o martelo (3) segue morph Gecko em 1a pessoa;
     *  paxel (1), espada (2) e escudo sao item vanilla preto na mao. */
    private static int weaponMorph() {
        return 0; // fabric.77: paxel/espada/maca/escudo = item vanilla
    }

    /**
     * Mao preta de gosma so com a transformacao completa E sem morph
     * naquela mao (o morph ja traz o proprio antebraco). Com item na
     * mao, quem aparece e o item -- nunca esconder item/mao vanilla
     * por causa do morph (ficha5).
     */
    public static boolean submitHand(PoseStack pose, SubmitNodeCollector collector, int light,
                                     HumanoidArm arm, PlayerRenderState state) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || state.avatarRenderState == null) return false;
        boolean right = arm == HumanoidArm.RIGHT;
        boolean morphHere = mc.player.isAlive() && right
                && weaponMorph() > 0 && mc.player.getMainHandItem().isEmpty();
        // Morph nesta mao: o antebraco de gosma ancorado do morph E o
        // braco -- cancelar a mao vanilla (inclusive no estagio 2
        // parcial, sem armadura, onde hideSteve e falso). Devolver
        // false aqui era a causa do print do Davi: braco de pele
        // solto embaixo e o morph flutuando sem dono no alto da tela.
        if (morphHere) return true;
        if (!SteveVisibility.hideSteve(mc.player, state.avatarRenderState.ageInTicks))
            return false;
        PlayerModel model = mc.getEntityRenderDispatcher()
                .getRenderer(state.avatarRenderState).getModel();
        ModelPart armPart = arm == HumanoidArm.LEFT ? model.leftArm : model.rightArm;
        armPart.resetPose();
        armPart.visible = true;
        model.leftSleeve.visible = false;
        model.rightSleeve.visible = false;
        armPart.zRot = arm == HumanoidArm.LEFT ? -0.1f : 0.1f;
        collector.submitModelPart(armPart, pose,
                RenderTypes.entitySolid(Identifier.fromNamespaceAndPath("symbiote",
                        "textures/entity/mao_simbionte_preto.png")),
                light, OverlayTexture.NO_OVERLAY, null);
        return true;
    }

    /**
     * ficha5: NUNCA esconder mao/item vanilla. Item selecionado
     * (picareta etc.) esconde o morph na tela; o item aparece normal.
     * Mantido para o mixin nao precisar mudar de assinatura.
     */
    public static boolean hideVanillaHand(InteractionHand hand) {
        return false;
    }

    public static void submitFirstPerson(float partialTick, PoseStack pose,
                                         SubmitNodeCollector collector,
                                         PlayerRenderState state,
                                         FirstPersonHandsAndItemsRenderState hands) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || state.avatarRenderState == null || hands.isScoping
                || state.avatarRenderState.isInvisible
                || state.avatarRenderState.isSpectator
                || !mc.player.isAlive()) return;
        int[] info = SymbioteMod.clientArmorState(mc.player);
        if (info[0] < 0) return; // sem simbionte: nada
        SymbioteUiState s = ui();
        float age = state.avatarRenderState.ageInTicks;
        int light = state.avatarRenderState.lightCoords;
        // Estagio 2 parcial: antebraco de gosma preta forcado.
        boolean partial = s.stage() < 3 || info[1] != 1;

        int weapon = weaponMorph();
        if (weapon > 0 && mc.player.getMainHandItem().isEmpty()) {
            // Ficha 5: bater curto e rapido -- o arco vanilla do
            // Gecko completa em ~2/3 do swing e ja volta ao repouso,
            // sem antecipacao/lag (so encurta a curva, nao inventa
            // animacao nova).
            float swing = hands.attackHand == InteractionHand.MAIN_HAND
                    ? Math.min(1f, state.avatarRenderState.swingAnimation * 1.5f)
                    : 0f;
            GeckoSymbiote.renderFirstPersonMorph(mc.player, pose, collector,
                    light, partialTick, weapon, age, swing, false, partial);
        }
        // fabric.76: escudo preto e item vanilla na mao esquerda;
        // quem desenha e levanta pra bloquear e o proprio Minecraft.
    }
}
