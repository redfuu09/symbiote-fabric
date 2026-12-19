package com.redfu.symbiote.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.redfu.symbiote.client.FirstPersonMorph;
import com.redfu.symbiote.client.FirstPersonTentacles;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class FirstPersonHandMixin {
    @Inject(method = "submitHandsWithItems", at = @At("TAIL"))
    private void symbiote$firstPersonTentacles(float partialTick, PoseStack pose, SubmitNodeCollector collector,
                                                PlayerRenderState state, FirstPersonHandsAndItemsRenderState hands,
                                                CallbackInfo ci) {
        // fabric.51: morph v103 tambem aqui (espaco de camera);
        // renderPlayerArm so roda com a mao principal vazia.
        FirstPersonMorph.submitFirstPerson(partialTick, pose, collector, state, hands);
        FirstPersonTentacles.submit(partialTick, pose, collector, state, hands);
    }

    // fabric.52: morph formado substitui mao+item vanilla daquela mao
    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void symbiote$hideMorphHandItem(PlayerRenderState state,
            FirstPersonHandsAndItemsRenderState hands, float partialTick,
            float pitch, InteractionHand hand, float swing, ItemStack stack,
            float equip, PoseStack pose, SubmitNodeCollector collector,
            int light, CallbackInfo ci) {
        if (FirstPersonMorph.hideVanillaHand(hand)) ci.cancel();
    }

    // fabric.36: mao do Steve em 1a pessoa some so com a transformacao
    // completa; destransformar mostra a mao imediatamente. Cancela so o
    // desenho da mao vanilla (renderPlayerHand) para o morph injetado no
    // RETURN de renderPlayerArm continuar rodando.
    @Inject(method = "renderPlayerHand", at = @At("HEAD"), cancellable = true)
    private void symbiote$hideSteveHand(PoseStack pose, SubmitNodeCollector collector, int light,
                                        HumanoidArm arm, PlayerRenderState state, CallbackInfo ci) {
        // fabric.37: desenha a mao preta do simbionte no lugar; so cancela
        // a vanilla quando a substituicao realmente desenhou.
        if (FirstPersonMorph.submitHand(pose, collector, light, arm, state)) {
            ci.cancel();
        }
    }

}
