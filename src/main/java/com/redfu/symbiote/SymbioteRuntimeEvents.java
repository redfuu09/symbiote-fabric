package com.redfu.symbiote;

import com.redfu.symbiote.block.CapsuleBlock;
import com.redfu.symbiote.block.SymbioteBlocks.CocoonBlockEntity;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

import static com.redfu.symbiote.SymbioteAbilities.*;
import static com.redfu.symbiote.SymbioteMod.*;
import static com.redfu.symbiote.SymbiotePersonality.*;

final class SymbioteRuntimeEvents {
    private SymbioteRuntimeEvents() {}

    static void register() {
        net.fabricmc.fabric.api.message.v1.ServerMessageEvents.CHAT_MESSAGE.register(
                (message, sender, params) ->
                        SymbioteConversation.onPlayerChat(sender, message.signedContent()));
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            // fabric.83: capsula ocupada QUEBRA pra levar (design fabric.80);
            // o guard antigo tornava o drop com conteudo codigo morto.
            if (blockEntity instanceof CocoonBlockEntity cocoon && !cocoon.isEmpty()) {
                if (player instanceof ServerPlayer serverPlayer)
                    msg(serverPlayer, "§cAbra o casulo para pegar itens e simbionte; nao quebre.");
                return false;
            }
            return true;
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            setShieldBlocking(newPlayer, false);
            SymbioteWeapons.reconcile(newPlayer);
            clearTendrilSequence(newPlayer.getUUID());
            SymbioteCombat.clearManualTarget(newPlayer.getUUID());
            syncNow(newPlayer, get(newPlayer));
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            tickCounter++;
            for (ServerPlayer player : server.getPlayerList().getPlayers()) SymbiotePlayerTicker.tick(player);
            // fabric.93: snapshot — setBlock dispara update de bloco;
            // nada de efeito colateral dentro de removeIf (mesma
            // classe do crash CME do sangramento).
            for (java.util.Map.Entry<BlockPos, Long> entry
                    : new java.util.ArrayList<>(TEMP_WALLS.entrySet())) {
                if (tickCounter < entry.getValue()) continue;
                TEMP_WALLS.remove(entry.getKey(), entry.getValue());
                for (ServerLevel level : server.getAllLevels())
                    if (level.getBlockState(entry.getKey()).is(TENDRIL_BLOCK))
                        level.setBlock(entry.getKey(), Blocks.AIR.defaultBlockState(), 3);
            }
        });

        // Ficha 6: sem reviver. Nenhum ALLOW_DEATH segurando a morte.

        EntitySleepEvents.START_SLEEPING.register((entity, pos) -> {
            if (entity instanceof ServerPlayer player) {
                SymbioteState state = get(player);
                if (state.bonded() && state.hungerBand() == 2)
                    voiceLine(player, state, "sleep", false);
            }
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (source.getEntity() instanceof ServerPlayer player
                    && entity instanceof LivingEntity victim && !(victim instanceof ServerPlayer)) {
                SymbioteState state = get(player);
                if (state.bonded() && state.strain == STRAIN_BLACK) {
                    if (victim instanceof Enemy) {
                        // Ficha 1 conta dura: matar hostil +2 de fome, +1 DNA c/ teto.
                        state.hunger = Math.min(100, state.hunger + 2);
                        state.kills++;
                        // fabric.96: essencia por dificuldade do mob
                        // x estagio, com anti-farm (SkillEffects).
                        SymbioteSkillEffects.awardEssence(player, state, victim);
                        gainDnaKill(player, state);
                        if (state.adaptConsumes < 5) state.adaptConsumes++;
                        String type = entity.getType().toString();
                        if (type.contains("ender_dragon")) state.adaptation += 100;
                        else if (type.contains("warden") || type.contains("wither")) state.adaptation += 40;
                        else {
                            if (tickCounter > state.adaptKillWindowUntil) { state.adaptKillWindow = 0; state.adaptKillWindowUntil = tickCounter + 12000; }
                            if (state.adaptKillWindow < 30) { state.adaptKillWindow += 3; state.adaptation += 3; }
                        }
                        set(player, state);
                        if (state.evolutionReady())
                            SymbioteConversation.say(player, state, "evolve_ready");
                        else if (player.getRandom().nextFloat() < 0.18f)
                            SymbioteConversation.say(player, state, "kill");
                        if (player.getRandom().nextFloat()
                                < com.redfu.symbiote.config.SymbioteConfig.INSTANCE.biomassDropChance)
                            entity.spawnAtLocation((ServerLevel) entity.level(), new ItemStack(BIOMASS));
                    } else if (!entity.getType().toString().contains("villager")
                            && !entity.getType().toString().contains("armor_stand")) {
                        // Matar pacifico: +1 de fome (sem DNA).
                        state.hunger = Math.min(100, state.hunger + 1);
                        set(player, state);
                    }
                }
            }
            if (entity instanceof ServerPlayer player) {
                SymbioteState state = get(player);
                if (state.bonded() && player.level() instanceof ServerLevel level) {
                    // fabric.96: morte perde 10% da essencia nao
                    // gasta, ANTES do casulo guardar o estado (a
                    // essencia gasta em skills nao se perde).
                    int essenceLoss = state.strain == STRAIN_BLACK
                            ? state.essence / 10 : 0;
                    state.essence -= essenceLoss;
                    // Ficha 6: casulo onde caiu guarda itens + simbionte
                    // (estado completo, mesma fome/estagio/DNA). Respawn
                    // sem simbionte ate resgatar o casulo.
                    BlockPos pos = findCocoonPos(level, player.blockPosition());
                    if (pos != null) {
                        state.deaths++;
                        state.clearActiveForms();
                        SymbioteWeapons.removeVirtual(player); // forma nao vai pro casulo
                        level.setBlock(pos, DEATH_COCOON.defaultBlockState(), 3);
                        if (level.getBlockEntity(pos) instanceof CocoonBlockEntity cocoon) {
                            cocoon.storeFrom(player);
                            cocoon.storeSymbiote(state.encode());
                            SymbioteState detached = new SymbioteState();
                            detached.copyEquippedAbilitiesFrom(state);
                            // fabric.79 sentido DNA: posicao do casulo p/ sentir o caminho
                            detached.cocoonX = pos.getX(); detached.cocoonY = pos.getY();
                            detached.cocoonZ = pos.getZ();
                            detached.cocoonDim = level.dimension().identifier().toString();
                            detached.cocoonDna = state.trust;
                            // fabric.83: DNA/fome nao resetam na morte (status
                            // mostrava 50 padrao); escudo nasce desligado.
                            detached.trust = state.trust;
                            detached.hunger = state.hunger;
                            detached.shield = false; detached.morph = 0;
                            set(player, detached);
                            syncNow(player, detached);
                        }
                    } else if (essenceLoss > 0) {
                        // Sem lugar para o casulo: nao apaga nada
                        // (fallback seguro), mas a perda de essencia
                        // da morte vale e precisa persistir.
                        set(player, state);
                    }
                }
            }
        });

        // Escudo de gosma: bloqueio real igual escudo vanilla
        // (frente + segurando o direito + escudo ligado), server-side.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(entity instanceof ServerPlayer player
                        && tryShieldBlock(player, source, amount)));

        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> {
            if (entity instanceof ServerPlayer player) {
                SymbioteState state = get(player);
                if (state.bonded() && state.strain == STRAIN_BLACK
                        && damageTaken >= 12 && tickCounter > state.adaptBigDamageUntil) {
                    state.adaptation += 5; state.adaptBigDamageUntil = tickCounter + 12000; set(player, state);
                }
                if (state.bonded() && damageTaken >= 6 && player.getHealth() <= 10)
                    voiceLine(player, state, "lowhealth", false);
            }
            if (source.getEntity() instanceof ServerPlayer player && entity instanceof Enemy) {
                SymbioteState state = get(player);
                if (state.bonded() && state.morph > 0 && entity instanceof LivingEntity victim)
                    morphHit(player, state, victim);
            }
        });
    }

    private static BlockPos findCocoonPos(ServerLevel level, BlockPos origin) {
        for (int r = 0; r <= 2; r++)
            for (int dx = -r; dx <= r; dx++)
                for (int dy = -r; dy <= r; dy++)
                    for (int dz = -r; dz <= r; dz++) {
                        BlockPos pos = origin.offset(dx, dy, dz);
                        if (level.getBlockState(pos).isAir()) return pos;
                    }
        return null;
    }
}
