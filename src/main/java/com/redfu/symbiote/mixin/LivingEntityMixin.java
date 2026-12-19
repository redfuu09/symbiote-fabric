package com.redfu.symbiote.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    // fabric.88 (crash do Davi 2026-12-19): asas E4 planam pelo
    // estado, sem item planador equipado. O updateFallFlying
    // vanilla sorteia um slot com item planador a cada 20 ticks
    // pra gastar durabilidade; sem item, a lista e vazia e
    // Util.getRandom crasha (Bound must be positive). Lista
    // vazia devolve CHEST so pra nao crashar -- o dano abaixo
    // e pulado, peitoral real nao perde durabilidade.
    // fabric.89: Util.getRandom e generico, retorno apagado e
    // Object -- handler precisa declarar Object, senao o Mixin
    // rejeita a assinatura na abertura (crash fabric.88).
    @WrapOperation(method = "updateFallFlying", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/Util;getRandom(Ljava/util/List;Lnet/minecraft/util/RandomSource;)Ljava/lang/Object;"))
    private Object symbiote$safeGlideSlot(List<EquipmentSlot> slots, RandomSource random,
                                                  Operation<Object> original) {
        if (slots.isEmpty()) return EquipmentSlot.CHEST;
        return original.call(slots, random);
    }

    // So item planador de verdade gasta durabilidade planando.
    // Elytra real segue vanilla; asas do simbionte nao gastam
    // nada e o peitoral equipado fica intacto.
    @WrapOperation(method = "updateFallFlying", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;)V"))
    private void symbiote$noGlideDamageWithoutGlider(ItemStack stack, int amount,
                                                      LivingEntity entity, EquipmentSlot slot,
                                                      Operation<Void> original) {
        if (LivingEntity.canGlideUsing(stack, slot))
            original.call(stack, amount, entity, slot);
    }
}
