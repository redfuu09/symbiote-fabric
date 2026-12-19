package com.redfu.symbiote.entity;

import com.redfu.symbiote.SymbioteCombat;
import com.redfu.symbiote.audio.SymbioteSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Entidade de efeito dos tentáculos 3D (etapa 2). Não tem física nem
 * colisão: segue as costas do dono, guarda alvo/linhagem sincronizados,
 * aplica o impacto dos reflexos no servidor e se descarta ao fim do ciclo.
 * Implementação própria (clean-room); nenhum asset/código do original.
 */
public class TendrilFxEntity extends Entity {
    // fabric.43: tres chicotadas aprovadas pelo Davi, variando sem
    // repetir a sequencia. A S rapido (padrao), B enrola e puxa,
    // C chao/onda (furia e area). Timings do relatorio A/B/C.
    public static final int WHIP_S = 0;
    public static final int WHIP_WRAP = 1;
    public static final int WHIP_GROUND = 2;
    public static final int WHIP_MANUAL = 3; // grab manual: timing/vida antigos
    public static final int LIFE_TICKS = 24;
    public static final int IMPACT_TICK = 8;

    public static int anticipationTicks(int variant) {
        return variant == WHIP_GROUND ? 6 : 5;
    }
    public static int impactTick(int variant) {
        return switch (variant) {
            case WHIP_WRAP -> 14;   // 5 S + 3 laco + 4 voltas + 2 aperta
            case WHIP_GROUND -> 9;  // 6 S alto + 3 descida
            default -> 8;           // 5 S + 3 estalo
        };
    }
    public static int lifeTicks(int variant) {
        return switch (variant) {
            case WHIP_WRAP, WHIP_MANUAL -> 24;
            case WHIP_GROUND -> 22;
            default -> 18;
        };
    }
    private ReflexAttack reflexAttack;
    private boolean reflexHit;

    private static final EntityDataAccessor<Integer> STRAIN =
            SynchedEntityData.defineId(TendrilFxEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> OWNER_ID =
            SynchedEntityData.defineId(TendrilFxEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TARGET_ID =
            SynchedEntityData.defineId(TendrilFxEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3fc> TARGET_POS =
            SynchedEntityData.defineId(TendrilFxEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> MODE =
            SynchedEntityData.defineId(TendrilFxEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TENDRIL_INDEX =
            SynchedEntityData.defineId(TendrilFxEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> WHIP_VARIANT =
            SynchedEntityData.defineId(TendrilFxEntity.class, EntityDataSerializers.INT);

    public static final int MODE_GRAB = 0;   // estende até o alvo e agarra
    public static final int MODE_BURST = 1;  // abre ao redor (ápice/parede)
    public static final int MODE_EMERGE = 2; // só surge e retrai (armadura)

    public TendrilFxEntity(EntityType<? extends TendrilFxEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    public void setup(LivingEntity owner, int strain, LivingEntity target, Vec3 targetPos, int mode, int tendrilIndex) {
        setup(owner, strain, target, targetPos, mode, tendrilIndex, WHIP_S);
    }

    public void setup(LivingEntity owner, int strain, LivingEntity target, Vec3 targetPos, int mode,
                      int tendrilIndex, int whipVariant) {
        this.entityData.set(STRAIN, strain);
        this.entityData.set(OWNER_ID, owner.getId());
        this.entityData.set(TARGET_ID, target != null ? target.getId() : -1);
        Vec3 tp = targetPos != null ? targetPos : target != null
                ? target.position().add(0, target.getBbHeight() * 0.6, 0)
                : owner.position().add(owner.getLookAngle().scale(6));
        this.entityData.set(TARGET_POS, new Vector3f((float) tp.x, (float) tp.y, (float) tp.z));
        this.entityData.set(MODE, mode);
        this.entityData.set(TENDRIL_INDEX, tendrilIndex);
        this.entityData.set(WHIP_VARIANT, whipVariant);
        Vec3 anchor = anchorOf(owner);
        this.setPos(anchor.x, anchor.y, anchor.z);
    }

    public static Vec3 anchorOf(LivingEntity owner) {
        Vec3 look = owner.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        if (flat.lengthSqr() < 1.0e-4) flat = new Vec3(0, 0, 1);
        flat = flat.normalize();
        return owner.position().add(0, owner.getBbHeight() * 0.72, 0).subtract(flat.scale(0.28));
    }

    public int strain() { return this.entityData.get(STRAIN); }
    public int ownerId() { return this.entityData.get(OWNER_ID); }
    public int targetId() { return this.entityData.get(TARGET_ID); }
    public int mode() { return this.entityData.get(MODE); }
    public int tendrilIndex() { return this.entityData.get(TENDRIL_INDEX); }
    public int whipVariant() { return this.entityData.get(WHIP_VARIANT); }
    public void setReflexAttack(LivingEntity target, float damage) {
        reflexAttack = new ReflexAttack(target.getUUID(), damage);
    }
    public Vec3 targetPos() {
        Vector3fc v = this.entityData.get(TARGET_POS);
        return new Vec3(v.x(), v.y(), v.z());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STRAIN, 5);
        builder.define(OWNER_ID, -1);
        builder.define(TARGET_ID, -1);
        builder.define(TARGET_POS, new Vector3f());
        builder.define(MODE, MODE_GRAB);
        builder.define(TENDRIL_INDEX, -1);
        builder.define(WHIP_VARIANT, WHIP_MANUAL);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide()) {
            Entity owner = this.level().getEntity(ownerId());
            if (owner instanceof LivingEntity living && living.isAlive()) {
                Vec3 anchor = anchorOf(living);
                this.setPos(anchor.x, anchor.y, anchor.z);
                if (reflexAttack != null && owner instanceof ServerPlayer player
                        && level().getEntity(targetId()) instanceof LivingEntity target) {
                    int variant = whipVariant();
                    int impact = impactTick(variant);
                    ServerLevel server = (ServerLevel) level();
                    if (tickCount == anticipationTicks(variant)) {
                        // whoosh do estalo, pitch varia por tentaculo
                        SymbioteSounds.play(player, SymbioteSounds.TENDRIL_EXTEND,
                                0.55f, 1.25f + Math.max(0, tendrilIndex()) * 0.07f);
                    }
                    if (tickCount == impact) {
                        boolean inReach = target.distanceToSqr(player) <= 81.0
                                && player.hasLineOfSight(target);
                        boolean hit = reflexAttack.attempt(tickCount, impact, target.getUUID(),
                                SymbioteCombat.reflexEnabled(player) && inReach,
                                target.isAlive(), () -> target.hurtServer(server,
                                        player.damageSources().playerAttack(player), reflexAttack.damage()));
                        reflexHit = hit;
                        if (hit) impactFx(server, player, target, variant);
                    }
                    // B: depois de apertar, arrasta o alvo por 6 ticks;
                    // solta perto do jogador, sem visao ou alvo morto.
                    if (variant == WHIP_WRAP && reflexHit && tickCount > impact && tickCount <= impact + 6
                            && target.isAlive() && SymbioteCombat.reflexEnabled(player)
                            && target.distanceToSqr(player) <= 81.0
                            && player.hasLineOfSight(target)) {
                        Vec3 to = player.position().add(0, 0.5, 0).subtract(target.position());
                        if (to.length() > 1.8) {
                            target.setDeltaMovement(to.normalize().scale(0.85).add(0, 0.16, 0));
                            target.syncVelocity = true;
                            target.fallDistance = 0;
                        }
                        if (tickCount == impact + 6)
                            SymbioteSounds.play(player, SymbioteSounds.TENDRIL_RETRACT, 0.7f, 1.1f);
                    }
                }
            } else { this.discard(); return; }
            if (this.tickCount >= (mode() == MODE_GRAB ? lifeTicks(whipVariant()) : LIFE_TICKS))
                this.discard();
        }
    }

    /** Impacto sincronizado com a ponta: particulas, som e knockback
     *  no mesmo tick do dano (hitstop visual fica no cliente). */
    private void impactFx(ServerLevel server, ServerPlayer player, LivingEntity target, int variant) {
        Vec3 center = target.position().add(0, target.getBbHeight() * 0.6, 0);
        float pitch = 0.95f + Math.max(0, tendrilIndex()) * 0.08f;
        if (variant == WHIP_GROUND) {
            Vec3 ground = new Vec3(target.getX(), target.getY() + 0.1, target.getZ());
            server.sendParticles(ParticleTypes.SQUID_INK, ground.x, ground.y, ground.z,
                    8, 0.9, 0.18, 0.9, 0.10);
            server.sendParticles(ParticleTypes.POOF, ground.x, ground.y, ground.z,
                    8, 1.1, 0.25, 1.1, 0.06);
            server.sendParticles(ParticleTypes.SQUID_INK, ground.x, ground.y + 0.4, ground.z,
                    4, 0.8, 0.4, 0.8, 0.12);
            SymbioteSounds.play(player, SymbioteSounds.SLAM, 1.0f, 0.85f);
            // onda de area: outros inimigos perto do ponto do chao
            for (LivingEntity other : server.getEntitiesOfClass(LivingEntity.class,
                    target.getBoundingBox().inflate(2.5),
                    e -> e != player && e != target && e.isAlive()
                            && e instanceof net.minecraft.world.entity.monster.Enemy)) {
                other.hurtServer(server, player.damageSources().playerAttack(player),
                        reflexAttack.damage() * 0.6f);
                Vec3 away = other.position().subtract(ground);
                if (away.lengthSqr() > 0.01)
                    other.setDeltaMovement(away.normalize().scale(0.85).add(0, 0.38, 0));
                other.syncVelocity = true;
            }
            if (target.isAlive()) {
                Vec3 away = target.position().subtract(player.position());
                if (away.lengthSqr() > 0.01)
                    target.setDeltaMovement(away.normalize().scale(0.75).add(0, 0.55, 0));
                target.syncVelocity = true;
            }
        } else if (variant == WHIP_WRAP) {
            server.sendParticles(ParticleTypes.SQUID_INK, center.x, center.y, center.z,
                    7, 0.55, 0.7, 0.55, 0.05);
            server.sendParticles(ParticleTypes.SQUID_INK, center.x, center.y, center.z,
                    3, 0.4, 0.5, 0.4, 0.08);
            SymbioteSounds.play(player, SymbioteSounds.TENDRIL_GRIP, 0.95f, pitch);
            // aperto: sem knockback pra fora, o puxao vem nos ticks seguintes
            target.setDeltaMovement(target.getDeltaMovement().scale(0.25));
            target.syncVelocity = true;
        } else {
            server.sendParticles(ParticleTypes.SQUID_INK, center.x, center.y, center.z,
                    6, 0.45, 0.55, 0.45, 0.09);
            server.sendParticles(ParticleTypes.SQUID_INK, center.x, center.y, center.z,
                    4, 0.35, 0.45, 0.35, 0.14);
            SymbioteSounds.play(player, SymbioteSounds.TENDRIL_STRIKE, 1.0f, pitch);
            if (target.isAlive()) {
                Vec3 away = target.position().subtract(player.position());
                if (away.lengthSqr() > 0.01)
                    target.setDeltaMovement(away.normalize().scale(1.05).add(0, 0.34, 0));
                target.syncVelocity = true;
            }
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean shouldBeSaved() { return false; }

    @Override protected void readAdditionalSaveData(ValueInput input) {}
    @Override protected void addAdditionalSaveData(ValueOutput output) {}
}
