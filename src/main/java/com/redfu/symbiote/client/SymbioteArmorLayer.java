package com.redfu.symbiote.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.redfu.symbiote.SymbioteMod;
import com.redfu.symbiote.entity.TendrilFxEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * fabric.33: modelo final v009 (casca/rosto/aranha aprovados + tentaculos e lingua procedurais) (modelo
 * antigo descartado por ordem do Davi). A linhagem salva só alimenta as
 * mecânicas; o visual não volta mais para os trajes antigos. A pose do
 * PlayerModel pai (Punchy! Moves) é somada nos bones via BoneUpdater.
 */
public class SymbioteArmorLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    public SymbioteArmorLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, int light,
                       AvatarRenderState state, float yRot, float xRot) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || state.isInvisible || state.isSpectator) return;
        Entity entity = mc.level.getEntity(state.id);
        if (!(entity instanceof Player player)) return;
        // fabric.76 (video do Davi): em 1a pessoa o traje inteiro
        // renderizava em volta da camera e os tentaculos viravam
        // cunhas pretas fixas nos cantos, atrapalhando a visao.
        // FP tem caminho proprio (mao preta + item + tentaculo de
        // ataque enquadrado); o traje e so 3a pessoa.
        if (player == mc.player && mc.options.getCameraType().isFirstPerson())
            return;
        int[] info = SymbioteMod.clientArmorState(player);
        int strain = info[0];
        boolean armor = info[1] == 1;
        boolean arms = info[2] == 1;
        if (strain < 0) { ArmorTransition.remove(player); return; }
        ArmorTransition transition = ArmorTransition.forPlayer(player);
        // fabric.47: morte vira gosminha (clip morte_gosma_v001) com a
        // casca presente; o hospedeiro volta a aparecer (SteveVisibility).
        boolean dead = !player.isAlive();
        float progress = transition.update(state.ageInTicks, armor);
        float tongueReveal = dead ? 0f : transition.tongueReveal();
        if (progress <= 0f && !armor && !arms) return;
        float partialTick = state.ageInTicks - (float) Math.floor(state.ageInTicks);
        TendrilFxEntity[] attacks = TendrilFxRenderer.activeAttacks(player, partialTick);
        int whipVariant = -1;
        for (TendrilFxEntity a : attacks)
            if (a != null) whipVariant = a.whipVariant();
        // fabric.48 (video do Davi: andar/correr nao tocavam):
        // deltaMovement no cliente oscila e o clip trocava
        // idle<->andar a cada frame, preso na transicao. A
        // velocidade de animacao vanilla e estavel.
        boolean moving = state.walkAnimationSpeed > 0.05f
                || player.getDeltaMovement().horizontalDistance() > 0.04;
        boolean roaring = info.length > 13 && info[13] == 1; // rugido sincronizado do servidor
        boolean fury = info.length > 12 && info[12] == 1; // furia sincronizada do servidor
        int morph = 0; // fabric.77: armas pretas sao item vanilla, sem morph do traje
        GeckoSymbiote.Suit suit = GeckoSymbiote.suit(player);
        suit.update(player, armor, moving, roaring, whipVariant, morph,
                info.length > 10 ? info[10] : 0, fury,
                info.length > 9 ? info[9] : 100,
                SymbioteUiState.parse(SymbioteClient.lastState).shieldOn()
                        && player.isBlocking(),
                state.swingAnimation > 0.01f, state.ageInTicks);

        // fabric.57: renderer proprio isolado do Steve. GeoArmorRenderer
        // e inviavel p/ este traje nao-item (exige Item+GeoItem e slot
        // de equipamento, ossos armorHead/armorBody/... do template e
        // copia a pose do HumanoidModel p/ cada segmento -- exatamente
        // a heranca indevida). Aqui NAO se aplica mais
        // parent.root().translateAndRotate(pose): nenhuma pose/escala
        // do PlayerModel entra no traje. O que resta da pose da camada
        // e so o anexo ao jogador (posicao, bodyRot, nadar/morte do
        // setupRotations vanilla e a escala do atributo do jogador),
        // e o SuitRenderer desfaz explicitamente o espelho
        // scale(-1,-1,1), o translate -1.501 e a escala 0.9375 do
        // AvatarRenderer -- geo em escala 1.0 exata, pes na origem.
        // fabric.47: tentaculos do modelo v103 animam nos clips;
        // os procedurais aprovados so aparecem destransformado com
        // arms aberto (referencia), sem duplicar no transformado.
        float growth = (!armor && arms) ? 1f : 0f;
        ProceduralTentacles.applyState(player, fury, roaring);
        pose.pushPose();
        // fabric.56 (ordem do Davi): camada ARMOR separada: v103 ultimo modelo, sem camada/pose do Steve --
        // escala 1.0 exata (sem uniforme x1,15 da .54, sem horror
        // x1,18; a mecanica horror do servidor fica, o visual nao
        // deforma), sem rotacao extra yRot do modelo inteiro (.55)
        // e sem pitch extra no head_group: o corpo segue o
        // yBodyRot vanilla e a cabeca segue o clip, como no
        // Blockbench. Risco declarado p/ o gate frontal: virando
        // so a cabeca o corpo pode ler de quina no F5 (era o que a
        // .55 corrigia) -- testar depois, nao reintroduzir sem o
        // Davi ver. Lingua procedural intocada (matriz da boca).
        boolean shellHidden = progress <= 0.001f && !armor;
        GeckoSymbiote.renderSuit(player, pose, collector, light, partialTick, tongueReveal,
                growth, state.ageInTicks, attacks, fury,
                (infoPass, snapshots) -> {
                    // fabric.56: nenhuma pose somada por cima do
                    // clip original (sem pitch/yaw extra de cabeca);
                    // so esconde a casca destransformado com
                    // tentaculos procedurais fora.
                    // fabric.72: bater/nadar/pular/usar item = pose
                    // do Minecraft nos ossos do traje (VanillaPose).
                    if (suit.vanillaPose && !shellHidden)
                        VanillaPose.apply(player, snapshots, suit.vanillaWeight);
                    if (shellHidden) {
                        for (String bone : new String[]{"suit_torso", "head_group",
                                "left_arm", "right_arm", "left_leg", "right_leg",
                                "tentacles_group"})
                            snapshots.ifPresent(bone, s -> s.skipRender(true).skipChildrenRender(true));
                    }
                    // Lingua/tentaculos procedurais: PerBoneRender em
                    // GeckoSymbiote.SuitRenderer (fabric.39/40).
                });
        pose.popPose();
        // fabric.40: tentaculos NAO sao mais submetidos aqui com
        // transform aproximado (root+body vanilla+rotacao do clip a
        // mao), que desconectava as bases do corpo em algumas
        // animacoes. Eles saem pelo PerBoneRender do osso
        // "suit_torso" dentro do renderSuit acima -- matriz exata do
        // torso renderizado, base fixa nas costas independente da
        // animacao. A lingua segue pelo osso "mouth" (fabric.39).
    }

    static boolean pushModelRoot(PoseStack pose, ModelPart root) {
        if (!root.visible) return false;
        pose.pushPose();
        root.translateAndRotate(pose);
        return true;
    }

    static void submitAttached(ModelPart part, ModelPart parent, PoseStack pose,
                               OrderedSubmitNodeCollector collector, RenderType renderType,
                               int light, int overlay) {
        if (!parent.visible) return;
        pose.pushPose();
        parent.translateAndRotate(pose);
        collector.submitModelPart(part, pose, renderType, light, overlay, null);
        pose.popPose();
    }
}
