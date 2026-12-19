package com.redfu.symbiote.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.redfu.symbiote.SymbioteMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * fabric.44 (regra vigente do Davi): morph A gosma orgânica na mão
 * DIREITA (1 garra, 2 lâmina, 3 martelo); única exceção é o escudo
 * C espinhos (4), sempre na mão ESQUERDA.
 */
public class ExtraArmsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    public ExtraArmsLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, int light,
                       AvatarRenderState state, float yRot, float xRot) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || state.isInvisible || state.isSpectator) return;
        Entity entity = mc.level.getEntity(state.id);
        if (!(entity instanceof Player player)) return;
        int[] info = SymbioteMod.clientArmorState(player);
        int strain = info[0];
        int morph = info[3];
        SymbioteUiState ui = SymbioteUiState.parse(SymbioteClient.lastState);
        int weapon = 0; // fabric.77: paxel/espada/maca/escudo = item vanilla
        if (strain < 0 || weapon == 0) return;
        // fabric.47: transformado, o morph e do modelo v103 (clips
        // morph_*/ataque_*/defesa_*); a arma separada so aparece
        // destransformado, sem duplicar na mao.
        if (info[1] == 1) return;
        if (!SymbioteArmorLayer.pushModelRoot(pose, getParentModel().root())) return;
        float partialTick = state.ageInTicks - (float) Math.floor(state.ageInTicks);
        // ficha5: escudo independente junto de qualquer arma.
        int[] morphs = new int[]{weapon};
        for (int m : morphs) {
            GeckoSymbiote.weaponAnim(player).update(m, player.isSwinging(),
                    m == 4 && player.isBlocking(), state.ageInTicks);
            pose.pushPose();
            (m == 4 ? getParentModel().leftArm : getParentModel().rightArm)
                    .translateAndRotate(pose);
            pose.translate(0f, 10f / 16f, 0f); // ponta da mao do morph
            GeckoSymbiote.renderWeapon(player, m, pose, collector, light, partialTick);
            pose.popPose();
        }
        pose.popPose();
    }
}
