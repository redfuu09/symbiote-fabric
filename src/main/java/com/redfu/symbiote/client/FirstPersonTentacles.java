package com.redfu.symbiote.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.redfu.symbiote.SymbioteMod;
import com.redfu.symbiote.entity.TendrilFxEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;

/**
 * fabric.44 (aprovado pelo Davi): em 1a pessoa os tentaculos ficam
 * INVISIVEIS no idle e so aparecem atacando, nas tres variantes
 * (perfurante, enrola/puxa, esmaga chao). Centro limpo.
 * fabric.48 (ordem do Davi no video): os tentaculos da 1a pessoa
 * sao os 3D do modelo Blockbench (clips de ataque), nao mais os
 * tubos procedurais.
 */
public final class FirstPersonTentacles {
    private FirstPersonTentacles() {}

    public static void submit(float partialTick, PoseStack pose, SubmitNodeCollector collector,
                              PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState hands) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || playerState.avatarRenderState == null || hands.isScoping
                || playerState.avatarRenderState.isInvisible
                || playerState.avatarRenderState.isSpectator) return;
        int[] info = SymbioteMod.clientArmorState(mc.player);
        if (info[0] < 0) { ArmorTransition.remove(mc.player); return; }
        if (info[1] != 1 || !mc.player.isAlive()) return;
        float age = playerState.avatarRenderState.ageInTicks;
        int light = playerState.avatarRenderState.lightCoords;
        TendrilFxEntity[] attacks = TendrilFxRenderer.activeAttacks(mc.player, partialTick);
        for (TendrilFxEntity active : attacks) {
            if (active == null) continue;
            int variant = active.whipVariant();
            String clip = variant == TendrilFxEntity.WHIP_GROUND
                    ? "animation.simbionte.tentaculo_chao_onda_v002"
                    : variant == TendrilFxEntity.WHIP_WRAP
                    ? "animation.simbionte.tentaculo_enrola_puxa_v001"
                    : "animation.simbionte.tentaculo_perfuracao_v001";
            GeckoSymbiote.renderFirstPersonTentacles(mc.player, pose, collector,
                    light, partialTick, clip, age);
            return; // um render do grupo 3D cobre os tentaculos
        }
    }
}
