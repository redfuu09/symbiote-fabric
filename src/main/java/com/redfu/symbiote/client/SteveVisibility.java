package com.redfu.symbiote.client;

import com.redfu.symbiote.SymbioteMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * fabric.36 (adendo do Davi): durante a transformação o Steve continua
 * visível sendo coberto pela casca; ao destransformar, ele reaparece
 * imediatamente no frame inicial, enquanto a casca ainda recua.
 * Na morte o hospedeiro também volta a aparecer.
 *
 * fabric.51 (P0, print fabric.50): esconder tudo só com progresso=1
 * vazava o Steve vermelho por dentro da casca (a pose da casca difere
 * da pose do Steve, ele espeta para fora). Agora esconde POR PARTE,
 * conforme o clip de transformação cobre cada parte: torso/pernas/
 * braços com scale=1 até ~1,83s (progresso 0,42), cabeça só quando o
 * capuz fecha ~3,35s (progresso 0,78) -- sem momento sem cabeça.
 */
public final class SteveVisibility {
    private SteveVisibility() {}

    static final float BODY_COVERED = 0.42f;
    static final float HEAD_COVERED = 0.78f;

    /** Progresso de transformação, ou -1 sem vínculo/armadura morta. */
    private static float progress(Player player, float ageInTicks) {
        if (player == null) return -1f;
        int[] info = SymbioteMod.clientArmorState(player);
        if (info[0] < 0) return -1f; // sem vínculo: Steve normal
        boolean armor = info[1] == 1;
        float progress = ArmorTransition.forPlayer(player)
                .update(ageInTicks, armor && player.isAlive());
        // Destransformando (armor=false) ou morto: Steve visível já.
        if (!armor || !player.isAlive()) return -1f;
        return progress;
    }

    /** Mão preta em 1ª pessoa quando os braços já estão cobertos. */
    public static boolean hideSteve(Player player, float ageInTicks) {
        return progress(player, ageInTicks) >= BODY_COVERED;
    }

    /**
     * Aplica a visibilidade por parte no fim do setupAnim (o render
     * diferido chama setupAnim de novo; mexer fora daqui é resetado).
     * A raiz continua visível: a pose viva segue alimentando a casca.
     */
    public static void apply(AvatarRenderState state, PlayerModel model) {
        Minecraft mc = Minecraft.getInstance();
        float progress = -1f;
        if (mc.level != null && state != null) {
            Entity entity = mc.level.getEntity(state.id);
            if (entity instanceof Player player)
                progress = progress(player, state.ageInTicks);
        }
        model.root().visible = true;
        if (progress < 0f) {
            // setupAnim vanilla restaura corpo/braços/pernas/overlays,
            // mas NUNCA head.visible (erro fabric.37: Steve sem cabeça).
            model.head.visible = true;
            model.hat.visible = true;
            return;
        }
        if (progress >= BODY_COVERED) {
            for (ModelPart part : new ModelPart[]{model.body, model.jacket,
                    model.rightArm, model.leftArm, model.rightSleeve,
                    model.leftSleeve, model.rightLeg, model.leftLeg,
                    model.rightPants, model.leftPants})
                part.visible = false;
        }
        if (progress >= HEAD_COVERED) {
            model.head.visible = false;
            model.hat.visible = false;
        } else {
            model.head.visible = true;
            model.hat.visible = true;
        }
    }
}
