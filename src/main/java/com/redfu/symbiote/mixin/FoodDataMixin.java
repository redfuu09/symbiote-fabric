package com.redfu.symbiote.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.redfu.symbiote.SymbioteNutrition;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FoodData.class)
public abstract class FoodDataMixin {
    @Shadow private int foodLevel;

    @Inject(method = "tick", at = @At("HEAD"))
    private void symbiote$preventStarvationWithReserve(ServerPlayer player, CallbackInfo ci) {
        if (foodLevel == 0 && SymbioteNutrition.consumeReserve(player)) foodLevel = 1;
    }

    @WrapOperation(method = "tick", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/food/FoodData;foodLevel:I", opcode = Opcodes.PUTFIELD))
    private void symbiote$useReserveFirst(FoodData food, int newLevel, Operation<Void> original,
                                          ServerPlayer player) {
        boolean useReserve = newLevel < foodLevel && SymbioteNutrition.consumeReserve(player);
        original.call(food, useReserve ? foodLevel : newLevel);
    }
}
