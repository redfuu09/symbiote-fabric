package com.redfu.symbiote;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.redfu.symbiote.SymbioteMod.*;
import static com.redfu.symbiote.SymbioteSkills.active;
import static com.redfu.symbiote.SymbioteSkills.activeLevel;

/**
 * fabric.96: efeitos do catalogo v003 (nos por nivel base_N +
 * sequencias base/base2/base3, ON/OFF por no) e da progressao
 * lenta aprovada pelo Davi: nada de poder gratis da .94 (corte
 * DNA 50%, absorcao base por estagio, Resistencia II/Forca III
 * de graca) -- defesa/vida vem das skills compradas com
 * Essencia Simbiotica (awardEssence). Encantamentos vivos das
 * armas vivem em SymbioteSkills.applyEnchantments; aqui fica o
 * resto: area/vein, sangramento/execucao, impacto da maca,
 * protecoes/espinhos, flechas especiais, voo, armadura e o
 * freio de instant mine da paxel (capDestroySpeed, via mixin).
 * Publica so pro PlayerMixin (subpacote) alcancar o freio.
 */
public final class SymbioteSkillEffects {
    private SymbioteSkillEffects() {}

    /** Nivel de sequencia especifica (base=1, base2=2, base3=3):
     *  activeLevel so enxerga cadeia base_N, entao Pele/Regen/
     *  Coracao/Casca/Peso/Asa/Muralha/Vein/Sangramento leem aqui.
     *  ON/OFF por no: desligar o I e manter o II conta II. */
    static int seqLevel(SymbioteState s, String base) {
        int best = active(s, base) ? 1 : 0;
        for (int i = 2; i <= 5; i++)
            if (active(s, base + i)) best = i;
        return best;
    }

    private record Bleed(ServerPlayer attacker, int stacks, long until,
                         int dmgPerStack) {}
    private static final Map<UUID, Bleed> BLEED = new HashMap<>();
    private static final Map<UUID, LivingEntity> BLEED_TARGET = new HashMap<>();
    private static final Map<UUID, Double> MAX_FALL = new HashMap<>();
    private static final Map<UUID, Integer> BLOCK_DEBT = new HashMap<>();
    private static final Map<UUID, Long> BOOST_CD = new HashMap<>();
    private static final Map<UUID, Arrow> DEVOURER_ARROWS = new HashMap<>();
    private static final Set<UUID> HUNGRY_ARROWS = new HashSet<>();
    private static final Set<UUID> RECURSION = new HashSet<>();
    // fabric.96 sessao: combate/regen gradual + anti-farm essencia.
    private static final Map<UUID, Long> LAST_HURT = new HashMap<>();
    private static final Map<UUID, Long> LAST_COMBAT = new HashMap<>();
    private static final Map<UUID, Long> REGEN_NEXT = new HashMap<>();
    private static final Map<UUID, Float> REGEN_HUNGER_DEBT = new HashMap<>();
    private static final Map<String, ArrayDeque<Long>> KILL_WINDOW =
            new HashMap<>();

    static void register() {
        PlayerBlockBreakEvents.AFTER.register(SymbioteSkillEffects::afterBlockBreak);

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayer p) || RECURSION.contains(p.getUUID()))
                return true;
            SymbioteState s = get(p);
            if (!s.bonded() || s.strain != STRAIN_BLACK) return true;
            // fabric.96: dano recebido marca combate (pausa da
            // regen gradual), mesmo se reduzido/bloqueado depois.
            if (amount > 0) {
                LAST_HURT.put(p.getUUID(), tickCounter);
                LAST_COMBAT.put(p.getUUID(), tickCounter);
            }
            // Casca Absoluta: defendendo, explosao/fogo/queda quase nada.
            if (active(s, "shield_absolute") && SymbioteAbilities.isShieldBlocking(p)
                    && (source.is(DamageTypeTags.IS_EXPLOSION)
                        || source.is(DamageTypeTags.IS_FIRE)
                        || source.is(DamageTypeTags.IS_FALL))) {
                hurtGuarded(p, source, amount * 0.1f);
                return false;
            }
            // Queda: Manobra pousa suave; Peso Pena Vivo (cadeia
            // elytra_feather, -8%/nivel teto -80%) e Sangue Frio
            // (metade) multiplicam. Casca/protecoes nao valem
            // pra queda, igual encantamento vanilla.
            if (source.is(DamageTypeTags.IS_FALL)) {
                if (active(s, "elytra_maneuver") && s.elytra) return false;
                float factor = 1.0f;
                if (s.elytra)
                    factor *= 1.0f - Math.min(0.80f,
                            activeLevel(s, "elytra_feather") * 0.08f);
                if (s.armor && active(s, "armor_cold")) factor *= 0.5f;
                if (factor < 1.0f) {
                    hurtGuarded(p, source, amount * factor);
                    return false;
                }
                return true;
            }
            // fabric.96 progressao lenta: o corte gratis DNA x
            // 0,5% da .94 SAIU. Quem corta e a Casca Viva
            // comprada (I 15% / II 30%, inclusive sonico do
            // Warden, que ignora armadura equipada) vezes as
            // Protecoes Vivas tipo EPF vanilla (teto 20 pontos
            // = -80%): Protecao vale 4 pts/nivel (V fecha o
            // teto, e o conjunto inteiro), Fogo/Explosao/
            // Projetil 3 pts/nivel no dano do tipo. So com
            // armadura ligada e fome > 0; void/kill de fora.
            if (s.armor && s.hunger > 0
                    && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                int casca = seqLevel(s, "armor_casca");
                float factor = casca >= 2 ? 0.70f : casca == 1 ? 0.85f : 1.0f;
                int epf = activeLevel(s, "armor_protection") * 4;
                if (source.is(DamageTypeTags.IS_FIRE))
                    epf += activeLevel(s, "armor_fireprot") * 3;
                if (source.is(DamageTypeTags.IS_EXPLOSION))
                    epf += activeLevel(s, "armor_blastprot") * 3;
                if (source.is(DamageTypeTags.IS_PROJECTILE))
                    epf += activeLevel(s, "armor_projprot") * 3;
                factor *= 1.0f - Math.min(20, epf) * 0.04f;
                if (factor < 1.0f) {
                    hurtGuarded(p, source, amount * factor);
                    return false;
                }
            }
            return true;
        });

        ServerLivingEntityEvents.AFTER_DAMAGE.register(
                (entity, source, base, taken, blocked) -> {
                    if (taken <= 0 || !(entity instanceof LivingEntity victim)) return;
                    // Atacante = jogador do simbionte: espada/maca/flecha.
                    if (source.getEntity() instanceof ServerPlayer p
                            && !(victim instanceof ServerPlayer)
                            && !RECURSION.contains(victim.getUUID())) {
                        SymbioteState s = get(p);
                        if (s.bonded() && s.strain == STRAIN_BLACK) {
                            swordHit(p, s, victim, source);
                            maceHit(p, s, victim, source, taken);
                            arrowHit(p, s, victim, source);
                        }
                    }
                    // Atacante = jogador: marca combate (regen I
                    // so fora de combate).
                    if (source.getEntity() instanceof ServerPlayer p)
                        LAST_COMBAT.put(p.getUUID(), tickCounter);
                    // Vitima = jogador: espinhos por nivel.
                    // Corpo (skill especifica, 3) + Espinhos Vivos
                    // da pele (cadeia armor_thorns_ench, 1,5/nivel,
                    // IV = 6) com armadura ligada; Espinhos do
                    // escudo (cadeia shield_thorns, 1,5/nivel) so
                    // defendendo. Somam se os dois valerem.
                    if (victim instanceof ServerPlayer p
                            && source.getEntity() instanceof LivingEntity attacker
                            && attacker != p && attacker.isAlive()) {
                        SymbioteState s = get(p);
                        float thorns = 0;
                        if (s.armor) {
                            if (active(s, "armor_thorns")) thorns += 3.0f;
                            thorns += activeLevel(s, "armor_thorns_ench") * 1.5f;
                        }
                        if (SymbioteAbilities.isShieldBlocking(p))
                            thorns += activeLevel(s, "shield_thorns") * 1.5f;
                        if (thorns > 0)
                            hurtGuarded(attacker, p.damageSources().thorns(p), thorns);
                    }
                });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (source.getEntity() instanceof ServerPlayer p
                    && entity instanceof LivingEntity victim
                    && !(victim instanceof ServerPlayer)) {
                SymbioteState s = get(p);
                if (!s.bonded() || s.strain != STRAIN_BLACK) return;
                boolean fed = false;
                if (s.morph == 2 && active(s, "sword_hunger")) fed = true;
                if (source.getDirectEntity() != null
                        && HUNGRY_ARROWS.remove(source.getDirectEntity().getUUID()))
                    fed = true;
                if (fed && s.hunger < 100) {
                    s.hunger = Math.min(100, s.hunger + 3);
                    set(p, s);
                }
            }
            BLEED.remove(entity.getUUID());
            BLEED_TARGET.remove(entity.getUUID());
        });

        // Imortal Faminto: dano fatal com fome 50+ consome 50 de
        // fome e salva com 4 de vida, 1x por dia do jogo.
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayer p)) return true;
            SymbioteState s = get(p);
            if (!active(s, "armor_immortal") || s.hunger < 50) return true;
            long day = p.level().getOverworldClockTime() / 24000;
            if (s.immortalDay == day) return true;
            s.immortalDay = day;
            s.hunger = Math.max(0, s.hunger - 50);
            set(p, s); syncNow(p, s);
            p.setHealth(4.0f);
            p.removeAllEffects();
            voice(p, "Não. A gente não morre hoje. Mas eu vou cobrar a fome.");
            particles(p, 60);
            return false;
        });
    }

    private static void hurtGuarded(LivingEntity target, DamageSource source, float amount) {
        if (amount <= 0 || !target.isAlive()) return;
        if (!RECURSION.add(target.getUUID())) return;
        try {
            if (target.level() instanceof ServerLevel level)
                target.hurtServer(level, source, amount);
        } finally {
            RECURSION.remove(target.getUUID());
        }
    }

    // ---------- paxel: area / vein / auto-coleta ----------
    private static void afterBlockBreak(Level level, net.minecraft.world.entity.player.Player player,
                                        BlockPos pos, BlockState state, BlockEntity be) {
        if (!(player instanceof ServerPlayer p) || !(level instanceof ServerLevel server)) return;
        SymbioteState s = get(p);
        if (!s.bonded() || s.strain != STRAIN_BLACK || s.morph != 1
                || !p.getMainHandItem().is(BLACK_PAXEL) || p.isCreative()) return;
        // fabric.96: Area 5x5 e Vein II sao nos proprios;
        // Devorador nao concede area/vein, so tira o custo de
        // fome dos dois.
        boolean devourer = active(s, "paxel_devourer");
        int areaRadius = active(s, "paxel_area5") ? 2
                : active(s, "paxel_area") ? 1 : 0;
        boolean vein = seqLevel(s, "paxel_vein") > 0 && p.isShiftKeyDown();
        int broken = 0;
        if (vein) {
            int limit = active(s, "paxel_vein2") ? 256 : 64;
            Set<BlockPos> seen = new HashSet<>();
            ArrayDeque<BlockPos> queue = new ArrayDeque<>();
            queue.add(pos); seen.add(pos);
            while (!queue.isEmpty() && broken < limit) {
                BlockPos cur = queue.poll();
                for (Direction d : Direction.values()) {
                    BlockPos next = cur.relative(d);
                    if (!seen.add(next)) continue;
                    if (server.getBlockState(next).is(state.getBlock())) {
                        if (breakExtra(p, server, next)) broken++;
                        queue.add(next);
                        if (broken >= limit) break;
                    }
                }
            }
        } else if (areaRadius > 0) {
            int r = areaRadius;
            Vec3 look = p.getLookAngle();
            Direction.Axis axis = Math.abs(look.x) >= Math.abs(look.y)
                    && Math.abs(look.x) >= Math.abs(look.z) ? Direction.Axis.X
                    : Math.abs(look.y) >= Math.abs(look.z) ? Direction.Axis.Y
                    : Direction.Axis.Z;
            for (int a = -r; a <= r; a++)
                for (int b = -r; b <= r; b++) {
                    if (a == 0 && b == 0) continue;
                    BlockPos next = switch (axis) {
                        case X -> pos.offset(0, a, b);
                        case Y -> pos.offset(a, 0, b);
                        case Z -> pos.offset(a, b, 0);
                    };
                    if (breakExtra(p, server, next)) broken++;
                }
        }
        if (broken > 0 && !devourer) {
            // Fome baixa acumulando: 1 a cada 16 blocos extras.
            // Devorador de Montanha: area/vein sem custo.
            int debt = BLOCK_DEBT.getOrDefault(p.getUUID(), 0) + broken;
            if (debt >= 16 && s.hunger > 0) {
                s.hunger = Math.max(0, s.hunger - debt / 16);
                debt %= 16;
                set(p, s);
            }
            BLOCK_DEBT.put(p.getUUID(), debt);
        }
        if (active(s, "paxel_autocollect")) collectDrops(p, server, pos);
    }

    private static boolean breakExtra(ServerPlayer p, ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.getDestroySpeed(level, pos) < 0
                || level.getBlockEntity(pos) != null) return false;
        List<ItemStack> drops = Block.getDrops(state, level, pos, null, p,
                p.getMainHandItem());
        if (!level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR
                .defaultBlockState(), 3)) return false;
        for (ItemStack drop : drops) giveOrDrop(p, level, pos, drop);
        return true;
    }

    private static void collectDrops(ServerPlayer p, ServerLevel level, BlockPos pos) {
        for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class,
                new AABB(pos).inflate(3), e -> e.getAge() < 10))
            giveOrDrop(p, level, pos, drop.getItem().copy());
        for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class,
                new AABB(pos).inflate(3), e -> e.getAge() < 10))
            drop.discard();
    }

    private static void giveOrDrop(ServerPlayer p, ServerLevel level, BlockPos pos,
                                   ItemStack stack) {
        if (stack.isEmpty()) return;
        if (!p.getInventory().add(stack.copy()) || !stack.isEmpty())
            Block.popResource(level, pos, stack);
    }

    // ---------- espada ----------
    private static void swordHit(ServerPlayer p, SymbioteState s, LivingEntity victim,
                                 DamageSource source) {
        if (s.morph != 2 || !p.getMainHandItem().is(BLACK_SWORD)) return;
        int bleed = seqLevel(s, "sword_bleed");
        if (bleed > 0 && victim.isAlive()) {
            Bleed old = BLEED.get(victim.getUUID());
            int stacks = old != null && tickCounter < old.until()
                    ? Math.min(3, old.stacks() + 1) : 1;
            // Sangramento II dobra o dano/s por stack (2 em vez de 1).
            BLEED.put(victim.getUUID(), new Bleed(p, stacks,
                    tickCounter + 80, bleed >= 2 ? 2 : 1));
            BLEED_TARGET.put(victim.getUUID(), victim);
        }
        if (active(s, "sword_execution") && victim.isAlive()) {
            boolean boss = victim.getMaxHealth() >= 100
                    || victim.getType().toString().contains("ender_dragon")
                    || victim.getType().toString().contains("wither");
            if (!boss && victim.getHealth() <= victim.getMaxHealth() * 0.25f) {
                hurtGuarded(victim, p.damageSources().playerAttack(p), 1000.0f);
                particles(p, 20);
            } else if (boss) {
                hurtGuarded(victim, p.damageSources().playerAttack(p),
                        victim.getMaxHealth() * 0.02f);
            }
        }
    }

    // ---------- maca ----------
    private static void maceHit(ServerPlayer p, SymbioteState s, LivingEntity victim,
                                DamageSource source, float taken) {
        if (s.morph != 3 || !p.getMainHandItem().is(BLACK_MACE)) return;
        double fall = MAX_FALL.getOrDefault(p.getUUID(), 0.0);
        int weight = seqLevel(s, "mace_weight"); // I/II/III = +15/30/45%
        if (weight > 0 && victim.isAlive())
            hurtGuarded(victim, p.damageSources().playerAttack(p),
                    taken * 0.15f * weight);
        if (fall >= 1.5 && active(s, "mace_shockwave")) {
            for (LivingEntity near : p.level().getEntitiesOfClass(LivingEntity.class,
                    victim.getBoundingBox().inflate(3),
                    e -> e != p && e != victim && e.isAlive() && e instanceof Enemy)) {
                Vec3 away = near.position().subtract(victim.position());
                if (away.lengthSqr() > 0.01) {
                    Vec3 dir = away.normalize().scale(0.9);
                    near.setDeltaMovement(dir.x, 0.45, dir.z);
                }
                hurtGuarded(near, p.damageSources().playerAttack(p), 4.0f);
            }
            particles(p, 24);
        }
        if (fall >= 8 && active(s, "mace_meteor") && s.hunger > 0) {
            s.hunger = Math.max(0, s.hunger - 3);
            set(p, s);
            if (p.level() instanceof ServerLevel level)
                level.explode(p, victim.getX(), victim.getY(), victim.getZ(),
                        3.0f, Level.ExplosionInteraction.NONE);
        }
    }

    // ---------- flechas ----------
    static void trackArrow(Arrow arrow, boolean hungry, boolean devourer) {
        if (hungry) HUNGRY_ARROWS.add(arrow.getUUID());
        if (devourer) DEVOURER_ARROWS.put(arrow.getUUID(), arrow);
    }

    private static void arrowHit(ServerPlayer p, SymbioteState s, LivingEntity victim,
                                 DamageSource source) {
        Entity direct = source.getDirectEntity();
        if (direct == null) return;
        if (DEVOURER_ARROWS.remove(direct.getUUID()) != null
                && p.level() instanceof ServerLevel level)
            level.explode(p, victim.getX(), victim.getY(), victim.getZ(),
                    2.0f, Level.ExplosionInteraction.NONE);
    }

    // ---------- impulso da elytra (acao do cliente: espaco planando) ----------
    static void boost(ServerPlayer p) {
        SymbioteState s = get(p);
        if (!s.bonded() || s.strain != STRAIN_BLACK || !s.elytra || s.stage() < 4
                || !p.isFallFlying()) return;
        boolean rocket = p.isShiftKeyDown() && active(s, "elytra_rocket");
        if (!rocket && !active(s, "elytra_impulse")) return;
        if (tickCounter < BOOST_CD.getOrDefault(p.getUUID(), 0L)) return;
        if (s.hunger <= 0) { msg(p, "§cSem fome pra impulso."); return; }
        BOOST_CD.put(p.getUUID(), tickCounter + 40);
        s.hunger = Math.max(0, s.hunger - (rocket ? 2 : 1));
        set(p, s); syncNow(p, s);
        Vec3 look = p.getLookAngle();
        Vec3 dm = p.getDeltaMovement();
        p.setDeltaMovement(rocket
                ? dm.add(look.x * 0.6, 1.1, look.z * 0.6)
                : dm.add(look.x * 1.2, Math.max(0, look.y) * 0.5, look.z * 1.2));
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(p));
        particles(p, 16);
    }

    // ---------- essencia simbiotica (fabric.96) ----------
    /** Base por dificuldade do mob (plano aprovado). Id exato do
     *  registro, especifico antes do generico (wither_skeleton
     *  antes de wither, elder_guardian antes de guardian...). */
    private static int essenceBase(LivingEntity victim) {
        String id = net.minecraft.core.registries.BuiltInRegistries
                .ENTITY_TYPE.getKey(victim.getType()).getPath();
        return switch (id) {
            case "zombie", "zombie_villager", "husk", "drowned" -> 6;
            case "skeleton", "stray", "bogged", "spider", "cave_spider" -> 7;
            case "creeper" -> 9;
            case "witch", "pillager" -> 12;
            case "blaze", "wither_skeleton" -> 16;
            case "enderman" -> 18;
            case "piglin_brute", "ravager" -> 28;
            case "ghast" -> 35;
            case "elder_guardian" -> 120;
            case "wither" -> 300;
            case "warden" -> 400;
            case "ender_dragon" -> 800;
            default -> {
                // Generico hostil: vida + dano de ataque.
                AttributeInstance atk = victim.getAttribute(Attributes.ATTACK_DAMAGE);
                double dmg = atk != null ? atk.getValue() : 0;
                yield (int) Math.max(4, Math.min(60, Math.round(
                        4 + victim.getMaxHealth() * 0.15 + dmg * 0.8)));
            }
        };
    }

    /** Spawner detectavel: bloco spawner/trial a ate 6 blocos da
     *  morte (vanilla nao marca a origem no mob). Heuristica:
     *  mob natural colado numa dungeon tambem cai nos 25%. */
    private static boolean nearSpawner(LivingEntity victim) {
        if (!(victim.level() instanceof ServerLevel level)) return false;
        BlockPos c = victim.blockPosition();
        for (int dx = -6; dx <= 6; dx++)
            for (int dy = -6; dy <= 6; dy++)
                for (int dz = -6; dz <= 6; dz++) {
                    BlockState st = level.getBlockState(c.offset(dx, dy, dz));
                    if (st.is(net.minecraft.world.level.block.Blocks.SPAWNER)
                            || st.is(net.minecraft.world.level.block.Blocks.TRIAL_SPAWNER))
                        return true;
                }
        return false;
    }

    /** Credita essencia no estado (quem chama salva com set()).
     *  Multiplicador de estagio E1 x1 / E2 x1,25 / E3 x1,6 /
     *  E4 x2. Anti-farm: spawner 25%; mesmo tipo mais de 20x
     *  em 10min rende 50% (janela de sessao por jogador+tipo).
     *  Sem mensagem: nada de spam, o total vive no menu X.
     *  Criativo nao credita (progressao e do survival). */
    static void awardEssence(ServerPlayer p, SymbioteState s, LivingEntity victim) {
        if (p.isCreative()) return;
        double mult = switch (s.stage()) {
            case 2 -> 1.25;
            case 3 -> 1.6;
            case 4 -> 2.0;
            default -> 1.0;
        };
        String key = p.getUUID() + "|" + net.minecraft.core.registries
                .BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType());
        ArrayDeque<Long> window = KILL_WINDOW.computeIfAbsent(key,
                k -> new ArrayDeque<>());
        while (!window.isEmpty() && tickCounter - window.peekFirst() > 12000)
            window.pollFirst();
        double factor = window.size() >= 20 ? 0.5 : 1.0;
        window.addLast(tickCounter);
        if (nearSpawner(victim)) factor *= 0.25;
        int gain = Math.max(1, (int) Math.round(
                essenceBase(victim) * mult * factor));
        s.essence += gain;
    }

    // ---------- freio de instant mine da paxel (fabric.96) ----------
    /** Chamado pelo PlayerMixin no RETURN de
     *  Player.getDestroySpeed(BlockState), cliente e servidor
     *  (estado sincronizado). Com a paxel simbionte na mao e o
     *  instant mine DESLIGADO pra categoria do bloco
     *  (picareta/machado/pa/enxada, ordem do estado
     *  instantMine "1111"), limita a velocidade pra ~0,2s por
     *  bloco comum: progresso vanilla = speed/hardness/30 com
     *  ferramenta certa, entao 4 ticks = 0,25/tick pede
     *  speed = 7,5 x hardness. So freia, nunca acelera (bloco
     *  duro tipo obsidiana segue no ritmo vanilla), nao mexe
     *  em Steve sem paxel, criativo/espectador nem bloco sem
     *  tag de ferramenta / hardness 0 (tocha etc). Bloco em
     *  duas categorias com uma ligada: nao freia. */
    public static float capDestroySpeed(Player p, BlockState state, float speed) {
        if (speed <= 0 || p.isCreative() || p.isSpectator()
                || BLACK_PAXEL == null || !p.getMainHandItem().is(BLACK_PAXEL))
            return speed;
        boolean[] match = {
                state.is(BlockTags.MINEABLE_WITH_PICKAXE),
                state.is(BlockTags.MINEABLE_WITH_AXE),
                state.is(BlockTags.MINEABLE_WITH_SHOVEL),
                state.is(BlockTags.MINEABLE_WITH_HOE)};
        if (!match[0] && !match[1] && !match[2] && !match[3]) return speed;
        float hardness = state.getBlock().defaultDestroyTime();
        if (hardness <= 0) return speed;
        SymbioteState s = get(p);
        if (!s.bonded() || s.strain != STRAIN_BLACK || s.morph != 1)
            return speed;
        String bits = (s.instantMine + "1111").substring(0, 4);
        for (int i = 0; i < 4; i++)
            if (match[i] && bits.charAt(i) == '1') return speed;
        return Math.min(speed, 7.5f * hardness);
    }

    // ---------- tick por jogador ----------
    static void tick(ServerPlayer p) {
        SymbioteState s = get(p);
        if (!s.bonded() || s.strain != STRAIN_BLACK || p.isSpectator()) {
            clearArmor(p);
            setTrueFlight(p, false);
            return;
        }
        // Queda acumulada p/ maca (lida no acerto/pouso).
        if (!p.onGround() && p.getDeltaMovement().y < 0)
            MAX_FALL.merge(p.getUUID(), p.fallDistance, Math::max);
        else if (p.onGround()) {
            double fall = MAX_FALL.getOrDefault(p.getUUID(), 0.0);
            if (fall >= 1.5 && s.morph == 3 && active(s, "mace_quake")
                    && p.level() instanceof ServerLevel level) {
                BlockPos center = p.blockPosition();
                for (int dx = -2; dx <= 2; dx++)
                    for (int dz = -2; dz <= 2; dz++) {
                        BlockPos pos = center.offset(dx, -1, dz);
                        BlockState state = level.getBlockState(pos);
                        float speed = state.getDestroySpeed(level, pos);
                        if (speed >= 0 && speed <= 1.5f
                                && level.getBlockEntity(pos) == null)
                            level.destroyBlock(pos, true, p);
                    }
            }
            MAX_FALL.put(p.getUUID(), 0.0);
        }

        // Sangramento: 1 dano/s por stack.
        // fabric.93: snapshot antes de machucar — o dano pode matar o
        // alvo e o handler AFTER_DEATH remove a entrada de BLEED na
        // hora; dentro de removeIf isso era ConcurrentModification
        // (crash do Davi 2026-12-19 11:37). Nunca dano dentro de
        // predicado de removeIf/iterador.
        if (tickCounter % 20 == 0 && !BLEED.isEmpty()) {
            for (Map.Entry<UUID, Bleed> e : new java.util.ArrayList<>(BLEED.entrySet())) {
                LivingEntity target = BLEED_TARGET.get(e.getKey());
                if (target == null || !target.isAlive() || tickCounter > e.getValue().until()) {
                    BLEED.remove(e.getKey(), e.getValue());
                    BLEED_TARGET.remove(e.getKey());
                    continue;
                }
                if (BLEED.get(e.getKey()) != e.getValue()) continue;
                hurtGuarded(target, e.getValue().attacker().damageSources()
                        .playerAttack(e.getValue().attacker()),
                        e.getValue().stacks() * e.getValue().dmgPerStack());
            }
        }

        // Flecha devoradora persegue o hostil mais perto da trajetoria.
        // Snapshot igual ao sangramento: remover/guiar fora de iterador.
        for (Map.Entry<UUID, Arrow> e : new java.util.ArrayList<>(DEVOURER_ARROWS.entrySet())) {
            Arrow arrow = e.getValue();
            if (arrow.isRemoved() || arrow.onGround()) {
                DEVOURER_ARROWS.remove(e.getKey(), arrow);
                continue;
            }
            if (!(arrow.getOwner() instanceof ServerPlayer owner) || owner != p)
                continue;
            LivingEntity best = null;
            double bestDist = 144;
            for (LivingEntity near : arrow.level().getEntitiesOfClass(LivingEntity.class,
                    arrow.getBoundingBox().inflate(12),
                    en -> en instanceof Enemy && en.isAlive())) {
                double d = near.distanceToSqr(arrow);
                if (d < bestDist) { bestDist = d; best = near; }
            }
            if (best != null) {
                Vec3 want = best.position().add(0, best.getBbHeight() * 0.6, 0)
                        .subtract(arrow.position()).normalize()
                        .scale(Math.max(1.2, arrow.getDeltaMovement().length()));
                arrow.setDeltaMovement(arrow.getDeltaMovement().scale(0.7)
                        .add(want.scale(0.3)));
            }
        }

        // Armadura viva (atributos, so com armadura ligada):
        // Pele Grossa +3 armadura/+1,5 toughness por nivel
        // (max +9/+4,5) e as cadeias de encantamento de
        // armadura nos atributos vanilla equivalentes.
        int skin = s.armor ? seqLevel(s, "armor_skin") : 0;
        applyAttr(p, Attributes.ARMOR, "skill_skin", skin * 3.0);
        applyAttr(p, Attributes.ARMOR_TOUGHNESS, "skill_skin_tough", skin * 1.5);
        applyAttr(p, Attributes.OXYGEN_BONUS, "skill_respiration",
                s.armor ? activeLevel(s, "armor_respiration") * 1.0 : 0);
        // Afinidade: submerged_mining_speed base 0,2; +0,16/nivel
        // fecha 1,0 (normal) no V, teto BeyondEnchant.
        applyAttr(p, Attributes.SUBMERGED_MINING_SPEED, "skill_aqua",
                s.armor ? Math.min(0.8, activeLevel(s, "armor_aqua") * 0.16) : 0);
        // Passo Profundo: water_movement_efficiency 0..1, III = 1.
        applyAttr(p, Attributes.WATER_MOVEMENT_EFFICIENCY, "skill_depth",
                s.armor ? Math.min(1.0, activeLevel(s, "armor_depth") / 3.0) : 0);
        // Andar nas Almas: movement_efficiency, +0,15/nivel (VII ~1).
        applyAttr(p, Attributes.MOVEMENT_EFFICIENCY, "skill_soul",
                s.armor ? activeLevel(s, "armor_soul") * 0.15 : 0);
        // Furtividade: sneaking_speed base 0,3; +0,1/nivel, VII = 1,0.
        applyAttr(p, Attributes.SNEAKING_SPEED, "skill_swift",
                s.armor ? activeLevel(s, "armor_swift") * 0.1 : 0);
        if (s.armor && active(s, "armor_cold") && p.isOnFire()
                && tickCounter % 20 == 0)
            p.setRemainingFireTicks(Math.min(p.getRemainingFireTicks(), 40));

        // fabric.96 vida gradual, sem refill: a absorcao base
        // por estagio da .94 SAIU. Teto extra = Coracao Extra
        // I/II/III (4/8/12 HP) e enche no ritmo da regeneracao,
        // depois da vida normal, 1 coracao por vez:
        // Regen I +2HP/3s fora de combate, II +2/1,5s em
        // combate, III +2/0,75s; pausa 1s apos dano; fome <= 50
        // metade do ritmo; gasta 1 de fome a cada 8 HP curados;
        // fome 0 nao cura. Coracao sem Regen enche o extra no
        // ritmo do I (fora de combate), sem curar vida normal.
        // Com armadura ligada a absorcao e aparada no teto
        // (sobra da absorcao base .94 nao fica eterna), com
        // piso de 4 pra maca dourada continuar valendo sem
        // Coracao Extra -- mas acima do teto nao enche de novo.
        if (s.armor) {
            int heart = seqLevel(s, "armor_heart");
            float cap = heart * 4.0f;
            if (p.getAbsorptionAmount() > Math.max(cap, 4.0f))
                p.setAbsorptionAmount(Math.max(cap, 4.0f));
            int regen = seqLevel(s, "armor_regen");
            boolean needHealth = regen > 0 && p.getHealth() < p.getMaxHealth();
            boolean needExtra = p.getAbsorptionAmount() < cap;
            if ((needHealth || needExtra) && s.hunger > 0 && p.isAlive()
                    && tickCounter >= REGEN_NEXT.getOrDefault(p.getUUID(), 0L)) {
                long sinceHurt = tickCounter
                        - LAST_HURT.getOrDefault(p.getUUID(), -1000L);
                long sinceCombat = tickCounter
                        - LAST_COMBAT.getOrDefault(p.getUUID(), -1000L);
                if (sinceHurt < 20) {
                    REGEN_NEXT.put(p.getUUID(), tickCounter + (20 - sinceHurt));
                } else if (regen <= 1 && sinceCombat <= 100) {
                    REGEN_NEXT.put(p.getUUID(), tickCounter + 20);
                } else {
                    float healed = 0;
                    if (needHealth) {
                        healed = Math.min(2.0f, p.getMaxHealth() - p.getHealth());
                        p.heal(healed);
                    } else {
                        healed = Math.min(2.0f, cap - p.getAbsorptionAmount());
                        p.setAbsorptionAmount(p.getAbsorptionAmount() + healed);
                    }
                    long interval = regen >= 3 ? 15 : regen == 2 ? 30 : 60;
                    if (s.hunger <= 50) interval *= 2;
                    REGEN_NEXT.put(p.getUUID(), tickCounter + interval);
                    float debt = REGEN_HUNGER_DEBT.getOrDefault(p.getUUID(), 0f)
                            + healed;
                    if (debt >= 8.0f) {
                        debt -= 8.0f;
                        s.hunger = Math.max(0, s.hunger - 1);
                        set(p, s);
                    }
                    REGEN_HUNGER_DEBT.put(p.getUUID(), debt);
                }
            }
        }

        // Elytra: asa leve / manobra / voo de verdade.
        if (s.elytra && p.isFallFlying()) {
            int light = seqLevel(s, "elytra_light"); // Asa Leve I/II/III
            if (light > 0) {
                Vec3 dm = p.getDeltaMovement();
                Vec3 look = p.getLookAngle();
                p.setDeltaMovement(dm.x + look.x * 0.01 * light,
                        dm.y + 0.004 * light, dm.z + look.z * 0.01 * light);
            }
            if (active(s, "elytra_maneuver")) {
                Vec3 dm = p.getDeltaMovement();
                Vec3 look = p.getLookAngle();
                double speed = Math.max(0.6, dm.length());
                p.setDeltaMovement(dm.scale(0.92).add(look.scale(speed * 0.08)));
            }
        }
        boolean trueFlight = s.elytra && active(s, "elytra_true_flight")
                && !p.isCreative() && !p.isSpectator();
        setTrueFlight(p, trueFlight);
        if (trueFlight && p.getAbilities().flying && tickCounter % 40 == 0
                && s.hunger > 0) {
            s.hunger--;
            set(p, s);
            if (s.hunger <= 50) syncNow(p, s);
        }
    }

    private static void applyAttr(ServerPlayer p,
            net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr,
            String id, double want) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst == null) return;
        Identifier key = Identifier.fromNamespaceAndPath(MOD_ID, id);
        AttributeModifier current = inst.getModifier(key);
        if (want == 0 && current != null) inst.removeModifier(key);
        else if (want != 0 && (current == null || current.amount() != want)) {
            inst.removeModifier(key);
            inst.addTransientModifier(new AttributeModifier(key, want,
                    AttributeModifier.Operation.ADD_VALUE));
        }
    }

    private static void clearArmor(ServerPlayer p) {
        applyAttr(p, Attributes.ARMOR, "skill_skin", 0);
        applyAttr(p, Attributes.ARMOR_TOUGHNESS, "skill_skin_tough", 0);
        applyAttr(p, Attributes.OXYGEN_BONUS, "skill_respiration", 0);
        applyAttr(p, Attributes.SUBMERGED_MINING_SPEED, "skill_aqua", 0);
        applyAttr(p, Attributes.WATER_MOVEMENT_EFFICIENCY, "skill_depth", 0);
        applyAttr(p, Attributes.MOVEMENT_EFFICIENCY, "skill_soul", 0);
        applyAttr(p, Attributes.SNEAKING_SPEED, "skill_swift", 0);
    }

    private static void setTrueFlight(ServerPlayer p, boolean on) {
        if (p.isCreative() || p.isSpectator()) return;
        boolean changed = false;
        if (on && !p.getAbilities().mayfly) {
            p.getAbilities().mayfly = true;
            changed = true;
        } else if (!on && p.getAbilities().mayfly
                && !p.getAbilities().instabuild) {
            p.getAbilities().mayfly = false;
            p.getAbilities().flying = false;
            changed = true;
        }
        if (changed) p.onUpdateAbilities();
    }
}
