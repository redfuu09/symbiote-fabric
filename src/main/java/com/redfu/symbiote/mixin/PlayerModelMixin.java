package com.redfu.symbiote.mixin;

import com.redfu.symbiote.client.SteveVisibility;
import com.redfu.symbiote.client.VanillaPose;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * fabric.36: esconde as partes do Steve (e da armadura vanilla, que usa
 * o mesmo PlayerModel) só com a transformação completa. O hook fica no
 * fim do setupAnim porque o render diferido (ModelFeatureRenderer)
 * chama setupAnim de novo na hora de desenhar — mexer em visible fora
 * daqui seria resetado. A raiz continua visível: a pose viva do Steve
 * segue alimentando a casca/procedural/morphs, só o desenho some.
 */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V",
            at = @At("TAIL"))
    private void symbiote$hideSteveWhenComplete(AvatarRenderState state, CallbackInfo ci) {
        // fabric.72: captura a pose vanilla recem-calculada
        // (bater/nadar/pular/usar item) pro traje seguir o Minecraft.
        VanillaPose.capture(state, (PlayerModel) (Object) this);
        // fabric.51: visibilidade por parte conforme a casca cobre
        // (corpo 0,42 / cabeca 0,78), sem vazar Steve vermelho.
        SteveVisibility.apply(state, (PlayerModel) (Object) this);
    }
}
