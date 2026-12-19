package com.redfu.symbiote.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.redfu.symbiote.SymbioteNutrition;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Ao terminar de comer: o simbionte ganha pelo stack realmente
 * comido (carne crua/assada/prato bom, SymbioteNutrition). Se a
 * fome vanilla ja estava cheia, o FoodData.eat vanilla e pulado
 * para nao subir saturacao do jogador - a comida alimenta so o
 * simbionte (revogacao da ficha 1, 2026-12-17). Abaixo de cheia,
 * o eat vanilla roda intacto.
 */
@Mixin(FoodProperties.class)
public abstract class FoodPropertiesMixin {
    @WrapOperation(method = "onConsume", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/food/FoodData;eat(Lnet/minecraft/world/food/FoodProperties;)V"))
    private void symbiote$feedSymbiote(FoodData data, FoodProperties food,
                                       Operation<Void> original,
                                       Level level, LivingEntity entity, ItemStack stack,
                                       Consumable consumable) {
        if (entity instanceof ServerPlayer player) {
            boolean skipVanilla = SymbioteNutrition.shouldSkipVanillaEat(
                    player, stack, data.getFoodLevel());
            SymbioteNutrition.onFoodConsumed(player, stack);
            if (skipVanilla) return;
        }
        original.call(data, food);
    }
}
