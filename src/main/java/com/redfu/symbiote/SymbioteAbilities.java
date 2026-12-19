package com.redfu.symbiote;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.redfu.symbiote.audio.SymbioteSounds;
import com.redfu.symbiote.config.SymbioteConfig;
import com.redfu.symbiote.entity.TendrilFxEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static com.redfu.symbiote.SymbioteMod.*;
import static com.redfu.symbiote.SymbiotePersonality.*;

final class SymbioteAbilities {
    private static final Map<UUID, Integer> NEXT_TENDRIL = new HashMap<>();
    private static final Map<UUID, Integer> LAST_WHIP = new HashMap<>();
    private SymbioteAbilities() {}

    /** Ficha 2: so o Preto e jogavel; outra linhagem salva fica congelada. */
    static boolean requireBlack(ServerPlayer p, SymbioteState s) {
        if (!require(p, s)) return false;
        if (s.strain != STRAIN_BLACK) {
            msg(p, "§5Essa linhagem esta congelada. O kit jogavel e o do Preto.");
            return false;
        }
        return true;
    }

    private static void frozen(ServerPlayer p) {
        msg(p, "§5Fora do kit do Preto: isso esta congelado.");
    }

    static void armor(ServerPlayer p) {
        SymbioteState s = get(p); if (!requireBlack(p, s)) return;
        // fabric.51: destransformar nunca e recusado (sair da casca
        // nao pode parecer tecla quebrada); recusa so ao transformar.
        if (!s.armor && s.stage() == 1) { voice(p, "Ainda é cedo: ele sussurra, mas não cobre o corpo. Falta: " + s.evolutionMissing()); return; }
        if (!s.armor && s.stage() == 2) { // parcial humano: garra no braco, sem armadura
            if (s.morph != 1 && refused(p, s, "transformar")) return;
            s.morph = s.morph == 1 ? 0 : 1; set(p, s); SymbioteWeapons.reconcile(p);
            voice(p, s.morph == 1 ? "A paxel preta nasce na mao humana." : "A paxel recolhe para a pele.");
            spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_EMERGE); particles(p, 24); return;
        }
        if (!s.armor && refused(p, s, "transformar")) return; // destransformar nunca recusado
        s.armor = !s.armor;
        if (!s.armor) { s.morph = 0; s.shield = false; s.elytra = false; s.frenzyUntil = 0; s.frenzyTotalTicks = 0; s.apexUntil = 0; }
        set(p, s); SymbioteWeapons.reconcile(p);
        voice(p, s.armor ? "A carapaça viva se fecha sobre a pele." : "A carapaça recua para debaixo da pele.");
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_EMERGE);
        SymbioteSounds.play(p, s.armor ? SymbioteSounds.ARMOR_ON : SymbioteSounds.ARMOR_OFF, 0.9f, 1f);
        particles(p, 30);
        if (s.armor) award(p, "living_armor");
    }

    /**
     * fabric.79 (Davi): Puxao removido junto da barra de slots/tecla F.
     * Codigo preservado congelado abaixo, sem entrada jogavel.
     */
    static void yank(ServerPlayer p) {
        if (p != null) { frozen(p); return; } // removido (fabric.79)
        SymbioteState s = get(p); if (!requireBlack(p, s)) return;
        if (!s.armor) { msg(p, "§cOs slots so funcionam transformado em simbionte."); return; }
        if (s.stage() < 2) { msg(p, "§co puxao exige estagio 2 (voce esta no estagio " + s.stage() + ")."); return; }
        LivingEntity best = lookTarget(p, 14, 0.85);
        if (best == null || best instanceof Player) {
            voice(p, "O tentaculo alcanca o vazio. Nada cobrado.");
            return;
        }
        int cost = SymbioteConfig.INSTANCE.yankHungerCost;
        if (s.hunger < cost) { msg(p, "§cFome " + s.hunger + "/" + cost + " para o puxao: mate um mob ou coma carne."); return; }
        if (!abilityReady(p, "yank", 120)) {
            long last = LAST_ABILITY.getOrDefault(p.getUUID() + ":yank", tickCounter);
            msg(p, "§co puxao recarregando: aguarde "
                    + String.format(java.util.Locale.ROOT, "%.1f", Math.max(0, 120 - (tickCounter - last)) / 20.0) + "s.");
            return;
        }
        s.hunger -= cost; set(p, s);
        GRAPPLES.put(p.getUUID(), new Grapple(null, best.getId(), tickCounter + 30));
        best.hurtServer((ServerLevel) p.level(), p.damageSources().playerAttack(p),
                s.stage() >= 3 ? 9f : 7f);
        spawnTendrils(p, s, best, null, TendrilFxEntity.MODE_GRAB);
        voice(p, "O tentaculo agarra e puxa.");
        SymbioteSounds.play(p, SymbioteSounds.TENDRIL_GRIP, 0.85f, 1f);
        particles(p, 24);
    }

    /** fabric.16: aplica o puxao sustentado do yank a cada tick. */
    static void grappleTick(ServerPlayer p) {
        Grapple g = GRAPPLES.get(p.getUUID());
        if (g == null) return;
        if (tickCounter > g.until()) { GRAPPLES.remove(p.getUUID()); return; }
        if (g.entityId() >= 0) {
            Entity e = p.level().getEntity(g.entityId());
            if (!(e instanceof LivingEntity target) || !target.isAlive()) { GRAPPLES.remove(p.getUUID()); return; }
            Vec3 to = p.position().add(0, 0.5, 0).subtract(target.position());
            if (to.length() < 1.8) { GRAPPLES.remove(p.getUUID()); return; }
            target.setDeltaMovement(to.normalize().scale(1.15).add(0, 0.18, 0));
            target.syncVelocity = true;
            target.fallDistance = 0;
        } else {
            GRAPPLES.remove(p.getUUID()); // grapple em bloco fora do Preto 100%
        }
    }

    static void wall(ServerPlayer p) {
        if (p != null) { frozen(p); return; } // congelado (ficha 2), codigo preservado abaixo
        SymbioteState s = get(p); if (!require(p, s)) return;
        if (refused(p, s)) return;
        if (s.stage() < 2) { voice(p, "A parede exige estágio 2."); return; }
        if (s.hunger < SymbioteConfig.INSTANCE.wallHungerCost) { voice(p, "Sem força para tecer a parede."); return; }
        s.hunger -= SymbioteConfig.INSTANCE.wallHungerCost; set(p, s);
        Direction dir = p.getDirection();
        BlockPos center = p.blockPosition().relative(dir, 2);
        Direction side = dir.getClockWise();
        ServerLevel lvl = (ServerLevel) p.level();
        for (int dx = -1; dx <= 1; dx++) for (int dy = 0; dy < 3; dy++) {
            BlockPos pos = center.relative(side, dx).above(dy);
            if (lvl.getBlockState(pos).isAir()) {
                lvl.setBlock(pos, TENDRIL_BLOCK.defaultBlockState(), 3);
                TEMP_WALLS.put(pos.immutable(), tickCounter + 240);
            }
        }
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_BURST);
        voice(p, "Carne e tendão sobem como um muro.");
        particles(p, 36);
    }

    /** fabric.67 (Davi): forma apice e furia sao a mesma coisa.
     *  Sem habilidade/custo separados: "apex" antigo so chama a furia. */
    static void apex(ServerPlayer p) { frenzy(p); }

    /** Etapa 2: dispara a entidade FX dos tentáculos 3D procedurais. */
    static void spawnTendrils(ServerPlayer p, SymbioteState s, LivingEntity target, Vec3 targetPos, int mode) {
        spawnTendrils(p, s, target, targetPos, mode, 0f);
    }

    static boolean spawnReflexTendril(ServerPlayer p, SymbioteState s, LivingEntity target, float damage) {
        return spawnTendrils(p, s, target, null, TendrilFxEntity.MODE_GRAB, damage);
    }

    /** fabric.41: golpe autonomo com tentaculo explicito (multi-alvo). */
    static boolean spawnReflexTendril(ServerPlayer p, SymbioteState s, LivingEntity target,
                                      float damage, int tendrilIndex) {
        return spawnTendrils(p, s, target, null, TendrilFxEntity.MODE_GRAB, damage, tendrilIndex);
    }

    private static boolean spawnTendrils(ServerPlayer p, SymbioteState s, LivingEntity target, Vec3 targetPos,
                                         int mode, float reflexDamage) {
        return spawnTendrils(p, s, target, targetPos, mode, reflexDamage, -2);
    }

    private static boolean spawnTendrils(ServerPlayer p, SymbioteState s, LivingEntity target, Vec3 targetPos,
                                         int mode, float reflexDamage, int forcedIndex) {
        if (!(p.level() instanceof ServerLevel lvl)) {
            System.getLogger(SymbioteAbilities.class.getName()).log(System.Logger.Level.WARNING,
                    "Cannot spawn tendril outside a server level for " + p.getUUID());
            return false;
        }
        TendrilFxEntity fx = new TendrilFxEntity(TENDRIL_FX, lvl);
        int count = tickCounter < s.frenzyUntil ? 6 : 4;
        int index = mode == TendrilFxEntity.MODE_EMERGE ? -1
                : forcedIndex >= 0 ? forcedIndex : nextTendril(p.getUUID(), count);
        // fabric.43: golpe autonomo varia A/B/C sem repetir a
        // sequencia; C (chao/onda) pesa mais em furia.
        int variant = reflexDamage > 0 && target != null
                ? nextWhip(p.getUUID(), tickCounter < s.frenzyUntil, p.getRandom().nextInt(100))
                : TendrilFxEntity.WHIP_MANUAL;
        fx.setup(p, s.strain, target, targetPos, mode, index, variant);
        if (reflexDamage > 0 && target != null) fx.setReflexAttack(target, reflexDamage);
        if (!lvl.addFreshEntity(fx)) {
            System.getLogger(SymbioteAbilities.class.getName()).log(System.Logger.Level.WARNING,
                    "Could not spawn tendril for " + p.getUUID());
            return false;
        }
        SymbioteSounds.play(p, SymbioteSounds.TENDRIL_ERUPT, 0.75f, 1f);
        SymbioteSounds.play(p, SymbioteSounds.TENDRIL_EXTEND, 0.6f, 1f);
        return true;
    }

    static int nextTendril(UUID owner) {
        return nextTendril(owner, 4);
    }

    static int nextTendril(UUID owner, int count) {
        int index = NEXT_TENDRIL.getOrDefault(owner, 0) % count;
        NEXT_TENDRIL.put(owner, (index + 1) % count);
        return index;
    }

    static void clearTendrilSequence(UUID owner) {
        NEXT_TENDRIL.remove(owner);
        LAST_WHIP.remove(owner);
    }

    /** Escolhe a proxima chicotada: A padrao, B enrola/puxa,
     *  C chao/onda (mais em furia). Nunca repete a anterior do
     *  mesmo jogador -- nem na mesma salva multi-alvo. */
    static int nextWhip(UUID owner, boolean fury, int roll) {
        int last = LAST_WHIP.getOrDefault(owner, -1);
        int[] weights = fury ? new int[]{35, 25, 40} : new int[]{55, 30, 15};
        int total = 0;
        for (int v = 0; v < 3; v++) if (v != last) total += weights[v];
        int pick = Math.floorMod(roll, total);
        int chosen = TendrilFxEntity.WHIP_S;
        for (int v = 0; v < 3; v++) {
            if (v == last) continue;
            if (pick < weights[v]) { chosen = v; break; }
            pick -= weights[v];
        }
        LAST_WHIP.put(owner, chosen);
        return chosen;
    }

    /** Etapa 4: comandos do menu radial (caçar/proteger/esconder). */
    static void radial(ServerPlayer p, int directive) {
        if (p != null) { frozen(p); return; } // congelado (ficha 2), codigo preservado abaixo
        SymbioteState s = get(p); if (!require(p, s)) return;
        s.directive = directive;
        switch (directive) {
            case 1 -> { s.mood += 3; s.aggression = Math.min(100, s.aggression + 1); set(p, s);
                spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_BURST);
                voice(p, "Caçar. Ele fareja o ar e mostra os dentes."); }
            case 2 -> { s.armor = true; s.mood += 2; set(p, s);
                spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_EMERGE);
                voice(p, "Proteger. A carapaça se fecha ao redor do corpo."); }
            case 3 -> { s.armor = false; set(p, s);
                p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 200, 0, true, false));
                spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_EMERGE);
                voice(p, "Esconder. Ele recolhe tudo e some com o corpo."); }
            default -> set(p, s);
        }
        particles(p, 24);
    }

    // ---------- Etapa 5: braços adicionais + enxerto + morphs + muda ----------

    static void toggleArms(ServerPlayer p) {
        if (p != null) { frozen(p); return; } // congelado (ficha 2), codigo preservado abaixo
        SymbioteState s = get(p); if (!require(p, s)) return;
        if (!s.arms && refused(p, s)) return;
        if (!s.arms && s.stage() < 2) { voice(p, "Os braços extras exigem estágio 2."); return; }
        if (!s.arms && s.hunger < 10) { voice(p, "Fome demais para sustentar braços extras."); return; }
        s.arms = !s.arms; set(p, s);
        voice(p, s.arms ? "Quatro braços rasgam as costas e se abrem." : "Os braços extras recolhem para dentro do corpo.");
        if (!s.arms) SymbioteSounds.play(p, SymbioteSounds.TENDRIL_RETRACT, 0.8f, 1f);
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_EMERGE);
        particles(p, 36);
    }

    /** Parede de braços: empurra hostis ao redor e fecha a guarda. */
    static void armWall(ServerPlayer p) {
        if (p != null) { frozen(p); return; } // congelado (ficha 2), codigo preservado abaixo
        SymbioteState s = get(p); if (!require(p, s)) return;
        if (!s.arms) { voice(p, "Os braços extras estão recolhidos."); return; }
        if (s.hunger < 8) { voice(p, "Sem força para erguer a parede de braços."); return; }
        s.hunger -= 8; set(p, s);
        double radius = 4.5 + s.graftArm * 0.5;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class,
                p.getBoundingBox().inflate(radius), e -> e != p && e.isAlive() && e instanceof Enemy)) {
            Vec3 away = e.position().subtract(p.position());
            if (away.lengthSqr() > 0.01)
                e.setDeltaMovement(away.normalize().scale(1.3).add(0, 0.4, 0));
            e.hurtServer((ServerLevel) p.level(), p.damageSources().playerAttack(p), 2f + s.graftArm);
        }
        p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 100, 1, true, false));
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_BURST);
        voice(p, "Os braços se cruzam numa parede viva.");
        particles(p, 40);
    }

    static void cycleMorph(ServerPlayer p) {
        SymbioteState s = get(p); if (!requireBlack(p, s)) return;
        for (int i = 1; i <= 4; i++) {
            int next = (s.morph + i) % 6; // 0,1,2,3,5; escudo/elytra liga-desliga
            if (next == 4) next = 5;
            if (morphUnlocked(s, next)) { setMorph(p, next); return; }
        }
        voice(p, "A mao ainda nao sabe mudar de forma (estagio 1).");
    }

    static boolean morphUnlocked(SymbioteState s, int morph) {
        return morph == 0 || (morph == 1 && s.stage() >= 2)
                || ((morph == 2 || morph == 3 || morph == 5) && s.stage() >= 3);
    }

    static void setMorph(ServerPlayer p, int morph) {
        SymbioteState s = get(p); if (!requireBlack(p, s)) return;
        if (morph == 4) { toggleShield(p); return; }
        if (morph == 6) { toggleElytra(p); return; }
        if (!morphUnlocked(s, morph)) {
            msg(p, "§cMorph travado: essa forma exige estagio "
                    + ((morph == 2 || morph == 3 || morph == 5) ? 3 : 2) + " (voce esta no estagio "
                    + s.stage() + ").");
            return;
        }
        if ((morph == 2 || morph == 3 || morph == 5) && !s.armor) {
            msg(p, "§cEspada/maca/arco so transformado em simbionte completo.");
            return;
        }
        // fabric.86 (reporte Davi): arco e de duas maos -- selecionar
        // arco recolhe o escudo, senao so o escudo aparece na tela.
        if (morph == 5 && s.shield) { s.shield = false; setShieldBlocking(p, false); }
        if (morph != 0 && !SymbioteWeapons.freeMainHand(p)) {
            msg(p, "§cInventario cheio: libera um slot pra forma aparecer na mao.");
            return;
        }
        s.morph = morph; set(p, s); SymbioteWeapons.reconcile(p); syncNow(p, s);
        voice(p, morph == 0 ? "A mao volta a ser so mao."
                : "A mao se refaz: " + MORPH_PT[morph] + ".");
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_EMERGE);
        particles(p, 24);
    }

    // ---- Bloqueio REAL do escudo (ficha 5, print/video Davi
    // 2026-12-17 15:01: "nao esta bloqueando os ataques"). Antes
    // ninguem ligava isBlocking (so escudo vanilla de item liga) e
    // o direito nao fazia nada no servidor: defesa era so visual
    // no cliente + Resistance que nunca disparava. Agora o cliente
    // avisa segurar/soltar o direito (shield:block:1/0) e o dano e
    // barrado aqui, server-side, igual escudo do Minecraft:
    // so de frente, so dano que escudo bloqueia, levanta em 5
    // ticks igual vanilla, machado desabilita por 5s igual vanilla,
    // empurrao reduzido em vez de dano. Sem invulnerabilidade:
    // costas, queda, fogo, magia e dano que fura escudo passam.
    private static final Map<UUID, Long> SHIELD_BLOCK_SINCE = new HashMap<>();
    private static final Map<UUID, Long> SHIELD_DISABLED_UNTIL = new HashMap<>();

    static boolean isShieldBlocking(ServerPlayer p) {
        Long since = SHIELD_BLOCK_SINCE.get(p.getUUID());
        return since != null && tickCounter - since >= 5
                && tickCounter >= SHIELD_DISABLED_UNTIL.getOrDefault(p.getUUID(), 0L);
    }

    static void setShieldBlocking(ServerPlayer p, boolean holding) {
        if (holding) SHIELD_BLOCK_SINCE.putIfAbsent(p.getUUID(), tickCounter);
        else SHIELD_BLOCK_SINCE.remove(p.getUUID());
    }

    /** true = dano barrado pelo escudo (nao aplicar). */
    static boolean tryShieldBlock(ServerPlayer p, DamageSource source, float amount) {
        Long since = SHIELD_BLOCK_SINCE.get(p.getUUID());
        if (since == null || tickCounter - since < 5) return false; // levantando
        if (tickCounter < SHIELD_DISABLED_UNTIL.getOrDefault(p.getUUID(), 0L))
            return false; // machado quebrou a defesa, recarregando
        SymbioteState s = get(p);
        if (!s.bonded() || s.strain != STRAIN_BLACK || !s.shield || s.stage() < 2
                || !p.isAlive() || p.isSpectator()
                // fabric.83: escudo preto virtual FICA na 2a mao (antes a
                // condicao exigia mao vazia = codigo morto, quem bloqueava
                // era so o ShieldItem vanilla). Item real na 2a mao esconde;
                // arma virtual/mao vazia na principal defende junto.
                || !(p.getOffhandItem().isEmpty() || p.getOffhandItem().is(BLACK_SHIELD))
                || !(p.getMainHandItem().isEmpty() || SymbioteWeapons.isVirtual(p.getMainHandItem())))
            return false;
        if (amount <= 0 || source.is(DamageTypeTags.BYPASSES_SHIELD)) return false;
        Vec3 from = source.getSourcePosition();
        if (from == null) return false; // queda/afogamento/magia sem origem: nao bloqueia
        Vec3 toSource = from.subtract(p.position());
        Vec3 look = p.getLookAngle();
        double horizontal = Math.sqrt(toSource.x * toSource.x + toSource.z * toSource.z);
        if (horizontal < 0.001) return false;
        // De frente = hemisferio frontal, igual a regra do escudo vanilla.
        double dot = (look.x * toSource.x + look.z * toSource.z) / horizontal;
        // fabric.90 Parede de Tentaculos: costas cobertas tambem.
        if (dot <= 0 && !SymbioteSkills.active(s, "shield_tentacles")) return false;
        // Empurrao reduzido pra tras (escudo vanilla empurra pouco),
        // sem dano. Machado: desabilita a defesa por 5s, igual vanilla.
        boolean axe = source.getEntity() instanceof LivingEntity attacker
                && BuiltInRegistries.ITEM.getKey(attacker.getMainHandItem().getItem())
                        .getPath().endsWith("_axe");
        // fabric.90 Muralha Viva: empurrao menor por nivel.
        int wall = SymbioteSkills.active(s, "shield_wall3") ? 3
                : SymbioteSkills.active(s, "shield_wall2") ? 2
                : SymbioteSkills.active(s, "shield_wall") ? 1 : 0;
        double push = (axe ? 0.55 : 0.28) * (1.0 - wall * 0.22);
        Vec3 dm = p.getDeltaMovement();
        p.setDeltaMovement(dm.x - toSource.x / horizontal * push,
                Math.max(dm.y, 0.08), dm.z - toSource.z / horizontal * push);
        if (axe) {
            int disableTicks = Math.max(20, 100 - wall * 25);
            SHIELD_DISABLED_UNTIL.put(p.getUUID(), tickCounter + disableTicks);
            SHIELD_BLOCK_SINCE.remove(p.getUUID());
            // fabric.84: feedback visual igual vanilla (cooldown no
            // icone + modelo volta idle); sem isso parecia nao desabilitar.
            if (BLACK_SHIELD != null) p.getCooldowns().addCooldown(new ItemStack(BLACK_SHIELD), disableTicks);
            p.stopUsingItem();
            voice(p, "O machado quebra a defesa. O escudo precisa se refazer.");
        }
        SymbioteSounds.play(p, SymbioteSounds.DEFLECT, 0.8f, 0.9f);
        particles(p, 10);
        // fabric.96: Espinhos do escudo por nivel em SkillEffects.
        if (SymbioteSkills.active(s, "shield_reflect")
                && source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile proj) {
            Vec3 back = proj.getDeltaMovement().scale(-1.1);
            proj.setDeltaMovement(back.x, Math.abs(back.y) * 0.5 + 0.1, back.z);
            proj.setOwner(p);
        }
        return true;
    }

    /** Ficha 5: escudo liga/desliga proprio, junto de qualquer arma. */
    static void toggleShield(ServerPlayer p) {
        SymbioteState s = get(p); if (!requireBlack(p, s)) return;
        if (!s.shield && s.stage() < 2) {
            msg(p, "§co escudo exige estagio 2 (voce esta no estagio " + s.stage() + ").");
            return;
        }
        // Ligar escudo com arco na mao recolhe o arco (duas maos).
        if (!s.shield && s.morph == 5) s.morph = 0;
        s.shield = !s.shield; set(p, s); SymbioteWeapons.reconcile(p); syncNow(p, s);
        if (!s.shield) setShieldBlocking(p, false);
        voice(p, s.shield ? "O escudo preto se forma na outra mao."
                : "O escudo recolhe e a mao volta ao normal.");
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_EMERGE);
        particles(p, 24);
    }

    /** fabric.85: elytra simbionte so no estagio 4 novo. */
    static void toggleElytra(ServerPlayer p) {
        SymbioteState s = get(p); if (!requireBlack(p, s)) return;
        if (!s.elytra && s.stage() < 4) {
            msg(p, "§ca elytra simbionte exige estagio 4 (voce esta no estagio " + s.stage() + ").");
            return;
        }
        if (!s.elytra && !s.armor) {
            msg(p, "§cAs asas so nascem transformado em simbionte completo.");
            return;
        }
        // fabric.87: asas nao ocupam slot de armadura; peitoral fica.
        s.elytra = !s.elytra; set(p, s); SymbioteWeapons.reconcile(p); syncNow(p, s);
        voice(p, s.elytra ? "As asas pretas se abrem nas costas."
                : "As asas se dobram e recolhem para a pele.");
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_EMERGE);
        particles(p, 24);
    }

    static void graftStatus(ServerPlayer p) {
        SymbioteState s = get(p); if (!require(p, s)) return;
        msg(p, "§5Enxerto §7| braço §f" + s.graftArm + "/3 §7· garra §f" + s.graftClaw
                + "/3 §7· placa §f" + s.graftPlate + "/3 §7| morph §f" + MORPH_PT[s.morph]
                + " §7| braços §f" + (s.arms ? "abertos" : "recolhidos") + " §7| mudas §f" + s.molts);
        msg(p, "§7Slots dos braços: §f" + String.join(" §7| §f", s.armSlots));
        msg(p, "§7/symbiote graft upgrade <arm|claw|plate> (custa biomassa) · armslot <1-4> guarda/pega");
    }

    static void graftUpgrade(ServerPlayer p, int slot) {
        if (p != null) { frozen(p); return; } // congelado (ficha 2), codigo preservado abaixo
        SymbioteState s = get(p); if (!require(p, s)) return;
        int level = slot == 0 ? s.graftArm : slot == 1 ? s.graftClaw : s.graftPlate;
        String name = slot == 0 ? "braço" : slot == 1 ? "garra" : "placa";
        if (level >= 3) { voice(p, "O enxerto de " + name + " já está completo."); return; }
        int cost = level + 1;
        if (!p.isCreative() && !consumeBiomass(p, cost)) {
            voice(p, "O enxerto pede " + cost + " biomassa.");
            return;
        }
        if (slot == 0) s.graftArm++; else if (slot == 1) s.graftClaw++; else s.graftPlate++;
        s.instability += 4; s.bond += 10; set(p, s);
        voice(p, "O enxerto de " + name + " cresce para o nível " + (level + 1) + ".");
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_EMERGE);
        particles(p, 40);
    }

    static boolean consumeBiomass(ServerPlayer p, int amount) {
        int have = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack st = p.getInventory().getItem(i);
            if (st.is(BIOMASS)) have += st.getCount();
        }
        if (have < amount) return false;
        int left = amount;
        for (int i = 0; i < p.getInventory().getContainerSize() && left > 0; i++) {
            ItemStack st = p.getInventory().getItem(i);
            if (st.is(BIOMASS)) {
                int take = Math.min(left, st.getCount());
                st.shrink(take); left -= take;
            }
        }
        return true;
    }

    /** Muda: troca a pele, limpa instabilidade e costura o corpo, cobrando fome. */
    static void molt(ServerPlayer p) {
        if (p != null) { frozen(p); return; } // congelado (ficha 2), codigo preservado abaixo
        SymbioteState s = get(p); if (!require(p, s)) return;
        if (s.hunger < 50) { voice(p, "A muda pede o corpo bem alimentado (fome 50+)."); return; }
        s.hunger -= 40; s.molts++; s.instability = Math.max(0, s.instability - 25);
        s.mood += 5; s.trust += 3; set(p, s);
        p.removeAllEffects();
        p.heal(10f);
        p.spawnAtLocation((ServerLevel) p.level(), new ItemStack(BIOMASS));
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_BURST);
        voice(p, "A pele velha cai. Por baixo, tudo novo e faminto.");
        particles(p, 60);
    }

    /** Slot de braço: guarda a pilha da mão principal ou devolve a guardada. */
    static void armSlot(ServerPlayer p, int slot) {
        if (p != null) { frozen(p); return; } // congelado (ficha 2), codigo preservado abaixo
        SymbioteState s = get(p); if (!require(p, s)) return;
        if (slot < 0 || slot > 3) return;
        String stored = s.armSlots[slot];
        if ("-".equals(stored)) {
            ItemStack hand = p.getMainHandItem();
            if (hand.isEmpty()) { msg(p, "§5Mão vazia: nada para o braço guardar."); return; }
            s.armSlots[slot] = encodeStack(p, hand);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            set(p, s);
            voice(p, "Um braço extra guarda o item no slot " + (slot + 1) + ".");
        } else {
            ItemStack stack = decodeStack(p, stored);
            s.armSlots[slot] = "-";
            set(p, s);
            if (!stack.isEmpty() && !p.getInventory().add(stack))
                p.spawnAtLocation((ServerLevel) p.level(), stack);
            voice(p, "O braço devolve o item do slot " + (slot + 1) + ".");
        }
        particles(p, 16);
    }

    static String encodeStack(ServerPlayer p, ItemStack stack) {
        try {
            var ops = p.registryAccess().createSerializationContext(JsonOps.INSTANCE);
            String json = ItemStack.CODEC.encodeStart(ops, stack).result()
                    .map(Object::toString).orElse("");
            if (!json.isBlank())
                return "b64:" + Base64.getUrlEncoder().withoutPadding()
                        .encodeToString(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
        return BuiltInRegistries.ITEM.getKey(stack.getItem()) + "#" + stack.getCount();
    }
    static ItemStack decodeStack(ServerPlayer p, String stored) {
        try {
            if (stored.startsWith("b64:")) {
                String json = new String(Base64.getUrlDecoder().decode(stored.substring(4)),
                        java.nio.charset.StandardCharsets.UTF_8);
                var ops = p.registryAccess().createSerializationContext(JsonOps.INSTANCE);
                return ItemStack.CODEC.parse(ops, JsonParser.parseString(json)).result()
                        .orElse(ItemStack.EMPTY);
            }
            String[] parts = stored.split("#");
            Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(parts[0]));
            return item == null ? ItemStack.EMPTY
                    : new ItemStack(item, parts.length > 1 ? Integer.parseInt(parts[1]) : 1);
        } catch (Exception e) { return ItemStack.EMPTY; }
    }

    /** Forma horror completa: carapaça maior, braços e morph forçados (estágio 2). */
    static void horror(ServerPlayer p) {
        if (p != null) { frozen(p); return; } // congelado (ficha 2), codigo preservado abaixo
        SymbioteState s = get(p); if (!require(p, s)) return;
        if (!s.horror && s.stage() < 3) { voice(p, "A forma horror exige estágio 3."); return; }
        if (!s.horror && refused(p, s)) return;
        s.horror = !s.horror;
        if (s.horror) {
            s.armor = true; s.arms = true;
            if (s.morph == 0) s.morph = 1;
            s.instability += 6;
        }
        set(p, s);
        voice(p, s.horror ? "Forma horror. O corpo vira outra coisa."
                : "A forma horror recolhe para debaixo da pele.");
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_BURST);
        SymbioteSounds.play(p, SymbioteSounds.OVERRIDE, 0.9f, 0.8f);
        particles(p, 70);
    }

    /** Manto vivo (mantle): estilo da carapaça nas costas, 0-3. */
    static void mantle(ServerPlayer p, int style) {
        if (p != null) { frozen(p); return; } // congelado (ficha 2), codigo preservado abaixo
        SymbioteState s = get(p); if (!require(p, s)) return;
        s.mantle = style < 0 ? (s.mantle + 1) % 4 : clamp(style, 0, 3);
        if (s.mantle > 0) s.armor = true;
        set(p, s);
        voice(p, "Manto vivo: " + new String[]{"recolhido", "curto", "longo", "espinhoso"}[s.mantle] + ".");
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_EMERGE);
        particles(p, 30);
    }

    /** Cenas scriptadas: salto, tentáculo e despedida do vazio. */
    static void scene(ServerPlayer p, String kind) {
        if (p != null) { frozen(p); return; } // congelado (ficha 2), codigo preservado abaixo
        SymbioteState s = get(p); if (!require(p, s)) return;
        s.scenes++; s.armor = true; set(p, s);
        switch (kind) {
            case "leap" -> {
                Vec3 look = p.getLookAngle();
                p.setDeltaMovement(look.x * 1.4, 1.0, look.z * 1.4);
                p.resetFallDistance();
                spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_BURST);
                voice(p, "Cena do salto: ele empurra o corpo pelo ar.");
            }
            case "void" -> {
                p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 200, 0, true, false));
                p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 120, 0, true, false));
                spawnTendrils(p, s, null, p.position().add(0, -6, 0), TendrilFxEntity.MODE_GRAB);
                voice(p, "Despedida do vazio: tentáculos seguram a queda.");
            }
            default -> {
                Vec3 target = p.getEyePosition().add(p.getLookAngle().scale(8));
                spawnTendrils(p, s, null, target, TendrilFxEntity.MODE_GRAB);
                voice(p, "Cena do tentáculo: surgir, estender, agarrar, retrair.");
            }
        }
        SymbioteSounds.play(p, SymbioteSounds.TENDRIL_ERUPT, 0.9f, 1f);
        particles(p, 60);
    }

    /** Coloca amostra dormente da linhagem pedida aos pés (teste/worldgen). */

    // ---------- Etapa 7: combate e mobilidade ----------

    static boolean abilityReady(ServerPlayer p, String name) {
        return abilityReady(p, name, SymbioteConfig.INSTANCE.abilityCooldownTicks);
    }
    static boolean abilityReady(ServerPlayer p, String name, int cooldownTicks) {
        String key = p.getUUID() + ":" + name;
        long last = LAST_ABILITY.getOrDefault(key, -100000L);
        if (tickCounter - last < cooldownTicks) return false;
        LAST_ABILITY.put(key, tickCounter);
        return true;
    }

    /** Portão comum: vínculo, estágio, fome, recusa e cooldown.
     *  fabric.51: toda trava diz o motivo com numero (msg visivel),
     *  sem mudar nenhum numero de balanceamento. */
    static SymbioteState abilityGate(ServerPlayer p, String name, int minStage, int hungerCost) {
        return abilityGate(p, name, minStage, hungerCost, SymbioteConfig.INSTANCE.abilityCooldownTicks);
    }

    static SymbioteState abilityGate(ServerPlayer p, String name, int minStage, int hungerCost,
                                     int cooldownTicks) {
        SymbioteState s = get(p); if (!requireBlack(p, s)) return null;
        String label = switch (name) {
            case "frenzy" -> "a fúria";
            case "scream" -> "o rugido";
            case "lash" -> "a chicotada";
            case "slam" -> "o esmagamento";
            case "burst" -> "a explosão de tentáculos";
            case "charge" -> "a investida";
            case "bloom" -> "o florescer";
            case "sense" -> "o sentido predador";
            case "consume" -> "o consumir";
            default -> name;
        };
        if (s.stage() < minStage) {
            msg(p, "§c" + label + " exige estágio " + minStage
                    + " (você está no estágio " + s.stage() + ").");
            return null;
        }
        if (s.hunger < hungerCost) {
            msg(p, "§cFome " + s.hunger + "/" + hungerCost + " para "
                    + label + ": mate um mob ou coma carne.");
            return null;
        }
        if (refused(p, s, label)) return null;
        if (!abilityReady(p, name, cooldownTicks)) {
            long last = LAST_ABILITY.getOrDefault(p.getUUID() + ":" + name, tickCounter);
            long wait = cooldownTicks - (tickCounter - last);
            msg(p, "§c" + label + " recarregando: aguarde "
                    + String.format(java.util.Locale.ROOT, "%.1f", Math.max(0, wait) / 20.0)
                    + "s.");
            return null;
        }
        s.hunger -= hungerCost;
        return s;
    }

    static LivingEntity lookTarget(ServerPlayer p, double range, double dotMin) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        AABB box = p.getBoundingBox().expandTowards(look.scale(range)).inflate(1.5);
        LivingEntity best = null; double bestDist = 1e9;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != p && e.isAlive())) {
            Vec3 to = e.position().add(0, e.getBbHeight() / 2, 0).subtract(eye);
            if (to.length() <= range && to.normalize().dot(look) > dotMin && to.length() < bestDist) {
                best = e; bestDist = to.length();
            }
        }
        return best;
    }

    /** Chicotada de tentáculo: dano e empurrão lateral no alvo mirado. */
    static void lash(ServerPlayer p) {
        if (p != null) { frozen(p); return; } // congelado (ficha 2), codigo preservado abaixo
        SymbioteState s = abilityGate(p, "lash", 1, SymbioteConfig.INSTANCE.lashHungerCost);
        if (s == null) return;
        LivingEntity target = lookTarget(p, 11, 0.90);
        s.bond += 1; set(p, s);
        if (target != null) {
            Vec3 side = p.getLookAngle().cross(new Vec3(0, 1, 0)).normalize().scale(1.1);
            target.setDeltaMovement(side.add(0, 0.35, 0));
            target.hurtServer((ServerLevel) p.level(), p.damageSources().playerAttack(p),
                    5f + s.stage() * 2 + s.graftClaw);
            spawnTendrils(p, s, target, null, TendrilFxEntity.MODE_GRAB);
            voice(p, "A chicotada estala e joga o alvo de lado.");
            SymbioteSounds.play(p, SymbioteSounds.TENDRIL_STRIKE, 0.9f, 1f);
        } else {
            spawnTendrils(p, s, null,
                    p.getEyePosition().add(p.getLookAngle().scale(9)), TendrilFxEntity.MODE_GRAB);
            voice(p, "A chicotada corta o ar.");
        }
        particles(p, 20);
    }

    /** Consumir: devora alvo enfraquecido à frente; senão, morde. */
    static void consume(ServerPlayer p) {
        if (p != null) { frozen(p); return; } // congelado (ficha 2), codigo preservado abaixo
        SymbioteState s = abilityGate(p, "consume", 1, 0);
        if (s == null) return;
        LivingEntity target = lookTarget(p, 4.5, 0.80);
        if (target == null) { set(p, s); voice(p, "Nada perto o bastante para consumir."); return; }
        float threshold = 6f + s.stage() * 4 + s.graftClaw * 2;
        spawnTendrils(p, s, target, null, TendrilFxEntity.MODE_GRAB);
        if (target.getHealth() <= threshold && !(target instanceof Player)) {
            target.hurtServer((ServerLevel) p.level(), p.damageSources().playerAttack(p), 1000f);
            s.consumes++; s.hunger += 25; s.trust += 2; if (s.adaptConsumes < 5) { s.adaptConsumes++; s.adaptation += 4; } s.mood += 5; s.memories += 3;
            s.rejection = Math.max(0, s.rejection - 8);
            if (s.desire == 1 || s.desire == 2) s.desire = 0;
            set(p, s);
            p.heal(6f);
            voice(p, "Consumido. Ele se alimenta direto da fonte.");
            SymbioteSounds.play(p, SymbioteSounds.CONSUME, 1f, 0.9f);
        } else {
            target.hurtServer((ServerLevel) p.level(), p.damageSources().playerAttack(p),
                    4f + s.stage() * 2);
            s.hunger += 5; set(p, s);
            voice(p, "Ele morde, mas o alvo ainda resiste.");
        }
        particles(p, 36);
    }

    /** Agarrar parede (wall cling): liga/desliga; escalar olhando para cima/baixo. */
    static void toggleCling(ServerPlayer p) {
        if (p != null) { frozen(p); return; } // congelado (ficha 2), codigo preservado abaixo
        SymbioteState s = get(p); if (!require(p, s)) return;
        if (!s.cling && s.stage() < 2) { voice(p, "Agarrar parede exige estágio 2."); return; }
        if (!s.cling && refused(p, s)) return;
        s.cling = !s.cling; set(p, s);
        if (!s.cling) applyReach(p, 0);
        voice(p, s.cling ? "Garras e tentáculos prendem na parede. Olha para cima para subir."
                : "Ele solta a parede.");
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_EMERGE);
        particles(p, 20);
    }

    static void clingTick(ServerPlayer p, SymbioteState s) {
        if (p.onGround() || p.isInWater()) return;
        Direction dir = p.getDirection();
        BlockPos front = p.blockPosition().relative(dir);
        boolean wall = !p.level().getBlockState(front).isAir()
                || !p.level().getBlockState(front.above()).isAir()
                || p.horizontalCollision;
        if (!wall) return;
        double lookY = p.getLookAngle().y;
        double vy = lookY > 0.35 ? 0.28 : (lookY < -0.35 || p.isShiftKeyDown() ? -0.22 : 0.0);
        Vec3 dm = p.getDeltaMovement();
        p.setDeltaMovement(dm.x * 0.4, vy, dm.z * 0.4);
        p.resetFallDistance();
        p.addEffect(new MobEffectInstance(MobEffects.HASTE, 60, 0, true, false));
        if (tickCounter % 300 == 0 && s.hunger > 0) { s.hunger--; set(p, s); }
        if (tickCounter % 20 == 0) particles(p, 3);
        // Alcance estendido enquanto agarrado (braços de gosma alcançam longe).
        applyReach(p, 2.5 + s.graftArm * 0.5);
    }

    static final Identifier REACH_ID = Identifier.fromNamespaceAndPath(MOD_ID, "cling_reach");
    static void applyReach(ServerPlayer p, double bonus) {
        for (var attr : new net.minecraft.core.Holder[]{Attributes.BLOCK_INTERACTION_RANGE,
                Attributes.ENTITY_INTERACTION_RANGE}) {
            var inst = p.getAttribute(attr);
            if (inst == null) continue;
            if (bonus <= 0) inst.removeModifier(REACH_ID);
            else inst.addOrUpdateTransientModifier(new AttributeModifier(
                    REACH_ID, bonus, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    /** fabric.79 (Davi): Batidao removido junto da barra de slots/tecla
     *  F. Codigo preservado congelado abaixo, sem entrada jogavel. */
    static void slam(ServerPlayer p) {
        if (p != null) { frozen(p); return; } // removido (fabric.79)
        SymbioteState cur = get(p);
        if (cur.bonded() && !cur.armor) { msg(p, "§cOs slots so funcionam transformado em simbionte."); return; }
        SymbioteState s = abilityGate(p, "slam", 3, SymbioteConfig.INSTANCE.slamHungerCost, 160);
        if (s == null) return;
        set(p, s);
        SLAM_ARMED.put(p.getUUID(), tickCounter);
        if (p.onGround()) {
            Vec3 look = p.getLookAngle();
            p.setDeltaMovement(look.x * 0.9, 1.15, look.z * 0.9);
            voice(p, "Ele se lança para cima, pesado como pedra viva.");
        } else {
            p.setDeltaMovement(0, -2.2, 0);
            voice(p, "Ele despenca como um meteoro de carne.");
        }
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_BURST);
        particles(p, 40);
    }

    static void slamImpact(ServerPlayer p) {
        SymbioteState s = get(p); if (!s.bonded()) return;
        s.slams++; s.bond += 3; set(p, s);
        p.resetFallDistance();
        double radius = 8.0; // Batidao: raio 8, dano 17, so hostis, sem destruir bloco
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class,
                p.getBoundingBox().inflate(radius),
                e -> e != p && e.isAlive() && e instanceof Enemy
                        && e.distanceToSqr(p) <= radius * radius)) {
            Vec3 away = e.position().subtract(p.position());
            if (away.lengthSqr() > 0.01)
                e.setDeltaMovement(away.normalize().scale(1.4).add(0, 0.55, 0));
            e.hurtServer((ServerLevel) p.level(), p.damageSources().playerAttack(p), 17f);
        }
        p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 1, true, false));
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_BURST);
        voice(p, "O chão treme. Impacto meteoro.");
        SymbioteSounds.play(p, SymbioteSounds.SLAM, 1f, 1f);
        particles(p, 90);
    }

    /** Ataque radial: tentáculos em todas as direções ao redor. */
    static void burst(ServerPlayer p) {
        if (p != null) { frozen(p); return; } // congelado (ficha 2), codigo preservado abaixo
        SymbioteState s = abilityGate(p, "burst", 3, SymbioteConfig.INSTANCE.burstHungerCost);
        if (s == null) return;
        set(p, s);
        double radius = 5.5 + s.graftArm * 0.5;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class,
                p.getBoundingBox().inflate(radius), e -> e != p && e.isAlive() && e instanceof Enemy)) {
            Vec3 away = e.position().subtract(p.position());
            if (away.lengthSqr() > 0.01)
                e.setDeltaMovement(away.normalize().scale(1.2).add(0, 0.45, 0));
            e.hurtServer((ServerLevel) p.level(), p.damageSources().playerAttack(p),
                    6f + s.stage() * 2 + s.graftClaw);
            spawnTendrils(p, s, e, null, TendrilFxEntity.MODE_GRAB);
        }
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_BURST);
        voice(p, "Tentáculos explodem para todos os lados.");
        particles(p, 60);
    }

    /** Grito sônico: atordoa e empurra quem está perto. */
    static void scream(ServerPlayer p) {
        if (p != null) { frozen(p); return; } // congelado (ficha 2), codigo preservado abaixo
        SymbioteState s = abilityGate(p, "scream", 3, SymbioteConfig.INSTANCE.screamHungerCost);
        if (s == null) return;
        s.roarUntil = tickCounter + 40; // leque dos tentaculos, sincronizado
        set(p, s);
        double radius = s.strain == 4 ? 11 : 8;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class,
                p.getBoundingBox().inflate(radius), e -> e != p && e.isAlive())) {
            Vec3 away = e.position().subtract(p.position());
            if (away.lengthSqr() > 0.01)
                e.setDeltaMovement(away.normalize().scale(1.0).add(0, 0.3, 0));
            e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 2, true, false));
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 1, true, false));
            e.hurtServer((ServerLevel) p.level(), p.damageSources().playerAttack(p),
                    3f + s.stage());
        }
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_BURST);
        voice(p, "O grito sai de duas gargantas ao mesmo tempo.");
        particles(p, 70);
    }

    /** Frenesi: força e velocidade por um tempo, cobrando fome. */
    static void frenzy(ServerPlayer p) {
        SymbioteState cur = get(p);
        if (cur.bonded() && tickCounter < cur.frenzyUntil) {
            msg(p, "§cA fúria já está ativa por mais "
                    + String.format(java.util.Locale.ROOT, "%.1f",
                            (cur.frenzyUntil - tickCounter) / 20.0) + "s.");
            return;
        }
        if (!cur.armor) { msg(p, "§cA furia so transformado em simbionte completo."); return; }
        SymbioteState s = abilityGate(p, "frenzy", 3, SymbioteConfig.INSTANCE.frenzyHungerCost,
                SymbioteConfig.INSTANCE.frenzyDurationTicks + 600);
        if (s == null) return;
        // fabric.79: 60s (config). Conta: custo inicial 12 inalterado +
        // dreno extra -1/5s durante (ticker) -- taxa igual, total sobe
        // so porque dura mais; cooldown = duracao + 30s (abilityGate).
        s.frenzyUntil = tickCounter + SymbioteConfig.INSTANCE.frenzyDurationTicks;
        s.frenzyTotalTicks = SymbioteConfig.INSTANCE.frenzyDurationTicks;
        s.apexUntil = s.frenzyUntil; // furia = forma apice (uma coisa so)
        set(p, s);
        syncNow(p, s); // barra de furia nasce cheia, sem esperar o throttle
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_BURST);
        SymbioteConversation.marco(p, s, "fury");
        particles(p, 60);
    }

    /** Investida coroada: avanço rápido que atropela hostis no caminho. */
    static void charge(ServerPlayer p) {
        if (p != null) { frozen(p); return; } // congelado (ficha 2), codigo preservado abaixo
        SymbioteState s = abilityGate(p, "charge", 3, SymbioteConfig.INSTANCE.chargeHungerCost);
        if (s == null) return;
        set(p, s);
        Vec3 look = p.getLookAngle();
        double power = s.strain == 3 ? 2.4 : 1.9;
        p.setDeltaMovement(look.x * power, Math.max(0.25, look.y * 0.8), look.z * power);
        p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 1, true, false));
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class,
                p.getBoundingBox().expandTowards(look.scale(7)).inflate(1.2),
                e -> e != p && e.isAlive() && e instanceof Enemy)) {
            e.setDeltaMovement(look.scale(1.3).add(0, 0.5, 0));
            e.hurtServer((ServerLevel) p.level(), p.damageSources().playerAttack(p),
                    7f + s.stage() * 2 + (s.strain == 3 ? 3 : 0));
            spawnTendrils(p, s, e, null, TendrilFxEntity.MODE_GRAB);
        }
        voice(p, "Investida. Nada fica de pé no caminho.");
        particles(p, 50);
    }

    /** Florescer (bloom/aegis): escudo vivo de absorção e regeneração. */
    static void bloom(ServerPlayer p) {
        if (p != null) { frozen(p); return; } // congelado (ficha 2), codigo preservado abaixo
        SymbioteState s = abilityGate(p, "bloom", 3, SymbioteConfig.INSTANCE.bloomHungerCost);
        if (s == null) return;
        s.bloomUntil = tickCounter + SymbioteConfig.INSTANCE.bloomDurationTicks;
        s.armor = true; set(p, s);
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_BURST);
        voice(p, "Ele floresce ao redor do corpo, uma égide viva.");
        particles(p, 70);
    }

    /** Sentido de predador + farejar: revela hostis e puxa biomassa caída. */
    static void sense(ServerPlayer p) {
        if (p != null) { frozen(p); return; } // congelado (ficha 2), codigo preservado abaixo
        SymbioteState s = abilityGate(p, "sense", 1, SymbioteConfig.INSTANCE.senseHungerCost);
        if (s == null) return;
        set(p, s);
        double radius = s.strain == 2 ? 32 : 24;
        int found = 0;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class,
                p.getBoundingBox().inflate(radius), e -> e != p && e.isAlive() && e instanceof Enemy)) {
            e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 160, 0, true, false));
            found++;
        }
        int pulled = 0;
        for (ItemEntity item : p.level().getEntitiesOfClass(ItemEntity.class,
                p.getBoundingBox().inflate(12), i -> i.getItem().is(BIOMASS))) {
            item.setDeltaMovement(p.position().add(0, 0.5, 0).subtract(item.position())
                    .normalize().scale(0.7));
            pulled++;
        }
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_EMERGE);
        if (s.strain == 4) sendEffect(p, "sculk_glow");
        voice(p, "Ele fareja: " + found + " presas marcadas"
                + (pulled > 0 ? ", biomassa vindo para perto." : "."));
        particles(p, 40);
    }

    /**
     * Ficha 8: dano extra do morph sobre o clique (combate ja soma +2
     * do soco/garra). Espada/paxel sao item vanilla; maca preta +4 a mais com empurrao e
     * respingo nos hostis colados. Sem custo de fome por clique normal.
     */
    static void morphHit(ServerPlayer p, SymbioteState s, LivingEntity victim) {
        if (s.strain != STRAIN_BLACK || s.morph == 0) return;
        if (!abilityReady(p, "morph-hit", 10)) return;
        switch (s.morph) {
            case 3 -> {
                victim.hurtServer((ServerLevel) p.level(),
                        p.damageSources().playerAttack(p), 4f);
                Vec3 away = victim.position().subtract(p.position());
                if (away.lengthSqr() > 0.01)
                    victim.setDeltaMovement(away.normalize().scale(1.2).add(0, 0.4, 0));
                for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class,
                        victim.getBoundingBox().inflate(2.0),
                        e -> e != p && e != victim && e.isAlive() && e instanceof Enemy))
                    e.hurtServer((ServerLevel) p.level(), p.damageSources().playerAttack(p), 3f);
            }
            default -> { }
        }
    }

    // fabric.65 controles A: mouse = corpo; servidor resolve contexto
    static void evolve(ServerPlayer p) {
        SymbioteState s = get(p); if (!requireBlack(p, s)) return;
        if (s.stage() >= 4) { voice(p, "Ele já está completo."); return; }
        if (!s.evolutionReady()) { msg(p, "§cMuda ainda não: falta " + s.evolutionMissing() + "."); return; }
        if (s.hunger < 50) { msg(p, "§cA muda pede fome 50+ (atual " + s.hunger + "). Alimenta e confirma de novo."); return; }
        s.stageLevel++; s.adaptFeeds = 0; s.adaptConsumes = 0; s.molts++; s.trust = Math.min(100, s.trust + 5); // muda: +5 DNA
        if (s.stage() == 2) s.morph = 1; else s.armor = true;
        if (s.stage() == 4) s.elytra = true; // E4 nasce com asas abertas
        set(p, s); SymbioteWeapons.reconcile(p); award(p, "stage_" + s.stage());
        SymbioteConversation.marco(p, s, "evolved");
        spawnTendrils(p, s, null, null, TendrilFxEntity.MODE_BURST); particles(p, 80);
    }
    static void contextPrimary(ServerPlayer p, boolean sneak, boolean sprint, boolean jump) {
        // Clique esquerdo = ataque vanilla; tentaculos ajudam no combate.
    }
    static void contextSecondary(ServerPlayer p, boolean sneak, boolean senseHold) {
        // Botao direito 100% vanilla; escudo ligado defende igual vanilla.
    }
    static void defend(ServerPlayer p) {
        SymbioteState s = get(p); if (!require(p, s)) return;
        p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 30, s.morph == 4 ? 2 : 1, true, false));
        p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 30, 0, true, false));
        spawnTendrils(p, s, null, p.getEyePosition().add(p.getLookAngle().scale(2)), TendrilFxEntity.MODE_GRAB);
    }
}
