package com.redfu.symbiote;

import com.redfu.symbiote.audio.SymbioteSounds;
import com.redfu.symbiote.block.CapsuleBlock;
import com.redfu.symbiote.block.SymbioteBlocks;
import com.redfu.symbiote.config.SymbioteConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;

import static com.redfu.symbiote.SymbioteAbilities.*;
import static com.redfu.symbiote.SymbioteMod.*;
import static com.redfu.symbiote.SymbiotePersonality.*;
import static com.redfu.symbiote.SymbioteSkills.active;

/**
 * Fichas 1/2/4/8 (fabric.71): dreno B mantido (base+armadura+morph
 * = 2,67/min), criativo gasta tambem, passivas so do Preto transformado,
 * legado congelado nao age sozinho, tentaculos batem automaticamente
 * em hostil proximo com ritmo limitado, furia gasta fome bem mais rapido.
 */
final class SymbiotePlayerTicker {
    private SymbiotePlayerTicker() {}

    static void tick(ServerPlayer p) {
        grappleTick(p);
        if (tickCounter % 200 == 0) meteorTick(p);
        if (tickCounter % 2 == 0) meteorJumpTick(p);
        SymbioteConversation.tick(p);
        SymbioteState s = get(p);
        // fabric.84 anti-softlock: casulo destruido nao pode travar
        // vinculo novo pra sempre. So invalida com chunk carregado,
        // na mesma dimensao, e bloco/BE sem simbionte guardado.
        if (tickCounter % 200 == 0 && s.hasPendingCocoon()
                && s.cocoonDim.equals(p.level().dimension().identifier().toString())) {
            BlockPos cp = new BlockPos(s.cocoonX, s.cocoonY, s.cocoonZ);
            if (p.level().hasChunkAt(cp)
                    && !(p.level().getBlockEntity(cp) instanceof SymbioteBlocks.CocoonBlockEntity cocoon
                            && cocoon.hasSymbiote())) {
                s.clearCocoonPointer();
                set(p, s);
                msg(p, "§5O casulo se perdeu... o vínculo antigo se desfez.");
            }
        }
        if (tickCounter % 5 == 0) SymbioteWeapons.reconcile(p);
        SymbioteSkillEffects.tick(p); // fabric.90
        if (!s.bonded() || p.isSpectator()) return;
        boolean changed = false;

        // Congela legado ativo de save antigo sem apagar o dado guardado.
        if (s.arms || s.horror || s.cling || s.mantle != 0 || s.directive != 0
                || s.desire != 0 || tickCounter < s.bloomUntil || tickCounter < s.roarUntil) {
            s.arms = false; s.horror = false; s.cling = false; s.mantle = 0;
            s.directive = 0; s.desire = 0; s.bloomUntil = 0; s.roarUntil = 0;
            changed = true;
        }
        if (s.morph == 4) { s.morph = 0; s.shield = true; changed = true; }
        if (s.strain != STRAIN_BLACK && (s.armor || s.morph > 0 || s.shield)) {
            s.clearActiveForms();
            changed = true;
        }
        boolean black = s.strain == STRAIN_BLACK;

        // Dreno B (inclusive no criativo, ficha 4).
        if (tickCounter % SymbioteConfig.INSTANCE.hungerDrainTicks == 0 && s.hunger > 0) { s.hunger--; changed = true; }
        if (s.armor && tickCounter % SymbioteConfig.INSTANCE.armorDrainTicks == 0 && s.hunger > 0) { s.hunger--; changed = true; }
        if (s.morph > 0 && tickCounter % SymbioteConfig.INSTANCE.morphDrainTicks == 0 && s.hunger > 0) { s.hunger--; changed = true; }
        // Furia/apice: bem mais forte, fome cai bem mais rapido (-12/min extra).
        if (tickCounter < s.frenzyUntil && tickCounter % 100 == 0 && s.hunger > 0) { s.hunger--; changed = true; }

        if (black && tickCounter % 2400 == 0 && s.hunger >= 30
                && p.getDeltaMovement().horizontalDistanceSqr() > 0.001) {
            long day = p.level().getOverworldClockTime() / 24000;
            if (s.adaptActiveDay != day) { s.adaptActiveDay = day; s.adaptActiveToday = 0; }
            if (s.adaptActiveToday < 10) { s.adaptation++; s.adaptActiveToday++; changed = true; }
        }
        if (black && s.evolutionReady() && tickCounter % 6000 == 0)
            SymbioteConversation.say(p, s, "evolve_ready");
        boolean frenzyNow = tickCounter < s.frenzyUntil;
        boolean frenzyFlipped = s.frenzyActive != frenzyNow;
        if (frenzyFlipped) changed = true;
        if (s.roarActive) { s.roarActive = false; changed = true; }
        if (changed) set(p, s);
        // fabric.79: barra de furia (60s) precisa do restante/total no
        // cliente -- re-sincroniza 1x/s durante a furia e na virada
        // (liga/desliga), sem depender do throttle de sync().
        if (frenzyFlipped || (frenzyNow && tickCounter % 20 == 0)) syncNow(p, s);
        if (!black) return;

        if (tickCounter % 40 == 0) {
            int stage = s.stage();
            if (s.armor) {
                // fabric.96 progressao lenta (plano Davi): o poder
                // gratis da .94 SAIU -- sem Resistencia II, sem
                // absorcao base por estagio, sem Forca III no DNA
                // 85. Defesa vem de Casca/Protecoes/Pele compradas
                // e vida extra do Coracao Extra (SkillEffects).
                // Forca da forma: base por estagio (I no E1, II no
                // E2+) e a skill Forca Viva soma +1 nivel.
                p.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 100,
                        (stage >= 2 ? 1 : 0)
                                + (active(s, "armor_strength") ? 1 : 0),
                        true, false));
                p.addEffect(new MobEffectInstance(MobEffects.SPEED, 100, 0, true, false));
                p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 300, 0, true, false));
            }
            switch (s.morph) {
                case 1 -> {
                    p.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 100, 0, true, false));
                    p.addEffect(new MobEffectInstance(MobEffects.SPEED, 100, 0, true, false));
                }
                case 2 -> p.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 100, 1, true, false));
                case 3 -> {
                    p.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 100, 2, true, false));
                    p.addEffect(new MobEffectInstance(MobEffects.HASTE, 100, 0, true, false));
                    p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 0, true, false));
                }
                default -> { }
            }
            if (s.shield && p.isBlocking())
                p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 1, true, false));
            if (tickCounter < s.frenzyUntil) {
                // Mais dano/forca, sem invulnerabilidade.
                p.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 100, 2, true, false));
                p.addEffect(new MobEffectInstance(MobEffects.SPEED, 100, 1, true, false));
                p.addEffect(new MobEffectInstance(MobEffects.HASTE, 100, 1, true, false));
                p.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 100, 1, true, false));
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0, true, false));
                particles(p, 2);
            }
        }

        Long slamAt = SLAM_ARMED.get(p.getUUID());
        if (slamAt != null) {
            if (tickCounter - slamAt > 100) SLAM_ARMED.remove(p.getUUID());
            else if (tickCounter - slamAt > 8 && p.onGround()) {
                SLAM_ARMED.remove(p.getUUID());
                slamImpact(p);
            }
        }
        if (tickCounter % 100 == 0) personalityTick(p);

        // fabric.79 (Davi): tentaculos SO protegem o hospedeiro, ativos
        // em volta dele. A cada 2s, um tentaculo por ameaca DISTINTA
        // (dano 4 cada, antes so o 1o alvo tomava dano e o resto era
        // visual), sem cacar longe: ameaca = quem ja bateu no jogador
        // (ultimos 5s), quem esta mirando nele (target == jogador) ou
        // hostil colado (<=4 blocos, ainda sem alvo). Passivo/neutro
        // que nao ameaca nao apanha. Enquanto o jogador bate num alvo,
        // esse alvo e pulado se houver outra ameaca -- a defesa nao
        // para toda no mesmo mob (se for a unica ameaca, 1 tentaculo
        // ajuda nele). Custo com teto -1 fome/5s se algum golpe saiu.
        if (s.armor && s.hunger > 0 && p.isAlive() && tickCounter % 40 == 0) {
            double radius = tickCounter < s.frenzyUntil ? 10.0 : 8.0;
            LivingEntity lastAttacker = p.tickCount - p.getLastHurtByMobTimestamp() <= 100
                    ? p.getLastHurtByMob() : null;
            java.util.List<LivingEntity> threats = new java.util.ArrayList<>(
                    p.level().getEntitiesOfClass(LivingEntity.class,
                            p.getBoundingBox().inflate(radius),
                            e -> e != p && e.isAlive()
                                    && e.distanceToSqr(p) <= radius * radius
                                    && p.hasLineOfSight(e)
                                    && (e == lastAttacker
                                            || (e instanceof Mob mob && mob.getTarget() == p)
                                            || (e instanceof Enemy
                                                    && e.distanceToSqr(p) <= 16.0))));
            threats.sort(java.util.Comparator
                    .comparingInt((LivingEntity e) -> e == lastAttacker ? 0
                            : e instanceof Mob mob && mob.getTarget() == p ? 1 : 2)
                    .thenComparingDouble(e -> e.distanceToSqr(p)));
            java.util.UUID manualId = SymbioteCombat.lastManualTargetId(p);
            if (manualId != null && threats.size() > 1)
                threats.removeIf(e -> e.getUUID().equals(manualId));
            if (!threats.isEmpty()) {
                int count = tickCounter < s.frenzyUntil ? 6 : s.stage() >= 3 ? 4 : s.stage() == 2 ? 2 : 1;
                boolean anyHit = false;
                for (int i = 0; i < Math.min(count, threats.size()); i++)
                    anyHit |= spawnReflexTendril(p, s, threats.get(i), 4f, i);
                if (anyHit && abilityReady(p, "autonomous-cost", 100)) {
                    SymbioteState cur = get(p);
                    cur.hunger = Math.max(0, cur.hunger - 1);
                    set(p, cur);
                    particles(p, 14);
                }
            }
        }
        if (tickCounter % 100 == 0 && s.armor)
            SymbioteSounds.play(p, SymbioteSounds.HEARTBEAT, 0.55f, 1f);
    }

    // fabric.74: o pulo da pedra v004 leva 3,6s (sai da rocha, estica e
    // agarra no hospedeiro); o vínculo só fecha no fim da animação.
    private static final java.util.Map<String, Long> METEOR_JUMP_START =
            new java.util.HashMap<>();

    /** Ficha 9: chegar perto da pedra do meteoro, o Preto pula no hospedeiro. */
    private static void meteorJumpTick(ServerPlayer p) {
        SymbioteState cur = get(p);
        if (p.isSpectator() || cur.bonded() || cur.hasPendingCocoon()) return;
        BlockPos origin = p.blockPosition();
        for (int dx = -3; dx <= 3; dx++)
            for (int dy = -2; dy <= 2; dy++)
                for (int dz = -3; dz <= 3; dz++) {
                    BlockPos pos = origin.offset(dx, dy, dz);
                    if (p.level().getBlockEntity(pos) instanceof CapsuleBlock.CapsuleBlockEntity capsule
                            && capsule.unchosen
                            && p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) <= 12.25) {
                        String key = p.getUUID() + "@" + pos.asLong();
                        long start = METEOR_JUMP_START.computeIfAbsent(key, k -> (long) tickCounter);
                        if (tickCounter - start >= 60) {
                            METEOR_JUMP_START.remove(key);
                            SymbioteSelection.jumpFromMeteor(p, capsule);
                        }
                        return;
                    }
                }
        METEOR_JUMP_START.keySet().removeIf(k -> k.startsWith(p.getUUID().toString()));
    }
}
