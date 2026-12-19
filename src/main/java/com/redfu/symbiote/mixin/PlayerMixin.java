package com.redfu.symbiote.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.redfu.symbiote.SymbioteCombat;
import com.redfu.symbiote.SymbioteMod;
import com.redfu.symbiote.SymbioteNutrition;
import com.redfu.symbiote.SymbioteSkillEffects;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerMixin {
    // Revogacao ficha 1 (2026-12-17): com simbionte, carne crua/
    // assada/prato bom na mao libera comer mesmo com a fome vanilla
    // cheia. So vira false->true; comida comum segue o vanilla.
    @Inject(method = "canEat", at = @At("RETURN"), cancellable = true)
    private void symbiote$canEatForSymbiote(boolean alwaysEat, CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValue() && SymbioteNutrition.canEatForSymbiote((Player) (Object) this))
            result.setReturnValue(true);
    }

    // fabric.87: asas E4 planam sem item no slot de peitoral.
    // So libera se o vanilla ja nao liberou (elytra real segue igual)
    // e respeita chao/passageiro/levitacao igual o canGlide vanilla.
    @Inject(method = "canGlide", at = @At("RETURN"), cancellable = true)
    private void symbiote$elytraWithoutChestplate(CallbackInfoReturnable<Boolean> result) {
        Player self = (Player) (Object) this;
        if (!result.getReturnValue() && SymbioteMod.symbioteElytraActive(self)
                && !self.onGround() && !self.isPassenger()
                && !self.hasEffect(net.minecraft.world.effect.MobEffects.LEVITATION))
            result.setReturnValue(true);
    }

    // fabric.96: freio de instant mine da paxel por categoria
    // (picareta/machado/pa/enxada desligados no menu X quebram
    // em ~0,2s em vez de instantaneo, pra construir sem furar
    // tudo num clique). Assinatura Mojang 26.3:
    // Player.getDestroySpeed(BlockState) -> float; handler com
    // o parametro exato + CallbackInfoReturnable<Float> (licao
    // .88: generico errado = jogo nem abre). Logica e guardas
    // (Steve/criativo/sem tag) em SymbioteSkillEffects.
    @Inject(method = "getDestroySpeed", at = @At("RETURN"), cancellable = true)
    private void symbiote$instantMineBrake(BlockState state,
                                           CallbackInfoReturnable<Float> result) {
        float capped = SymbioteSkillEffects.capDestroySpeed(
                (Player) (Object) this, state, result.getReturnValue());
        if (capped != result.getReturnValue()) result.setReturnValue(capped);
    }

    @WrapOperation(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurtOrSimulate(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean symbiote$manualAttack(Entity target, DamageSource source, float damage,
                                          Operation<Boolean> original) {
        return SymbioteCombat.manualAttack((Player) (Object) this, target, source, damage, original);
    }
}
