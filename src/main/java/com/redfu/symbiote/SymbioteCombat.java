package com.redfu.symbiote;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.redfu.symbiote.entity.TendrilFxEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

public final class SymbioteCombat {
    private SymbioteCombat() {}

    // fabric.79 (Davi): ultimo alvo que o JOGADOR bateu (5s). A defesa
    // autonoma (SymbiotePlayerTicker) pula esse alvo quando ha outra
    // ameaca -- tentaculos nao param todos no mesmo mob, continuam
    // protegendo em volta enquanto o jogador luta.
    private record ManualTarget(java.util.UUID targetId, long tick) {}
    private static final java.util.Map<java.util.UUID, ManualTarget> LAST_MANUAL =
            new java.util.HashMap<>();

    static java.util.UUID lastManualTargetId(ServerPlayer player) {
        ManualTarget last = LAST_MANUAL.get(player.getUUID());
        return last != null && SymbioteMod.tickCounter - last.tick() <= 100
                ? last.targetId() : null;
    }

    public static void clearManualTarget(java.util.UUID playerId) {
        LAST_MANUAL.remove(playerId);
    }

    public static boolean reflexEnabled(ServerPlayer player) {
        SymbioteState state = SymbioteMod.get(player);
        return state.bonded() && (state.armor || state.arms) && !player.isSpectator();
    }

    public static boolean manualAttack(Player player, Entity target, DamageSource source, float damage,
                                       Operation<Boolean> original) {
        SymbioteState state = player instanceof ServerPlayer && target instanceof LivingEntity
                && !player.isSpectator() && !player.isAutoSpinAttack() ? SymbioteMod.get(player) : null;
        boolean active = state != null && state.bonded() && (state.armor || state.arms) && state.hunger > 0;
        // fabric.79: bater junto = +2 de dano no golpe do jogador com o
        // tentaculo visual acompanhando (sem segundo golpe atrasado).
        boolean hit = original.call(target, source, active ? damage + 2f : damage);
        if (hit && active) {
            LAST_MANUAL.put(player.getUUID(),
                    new ManualTarget(target.getUUID(), SymbioteMod.tickCounter));
            SymbioteAbilities.spawnTendrils((ServerPlayer) player, state, (LivingEntity) target, null,
                    TendrilFxEntity.MODE_GRAB);
        }
        return hit;
    }
}
