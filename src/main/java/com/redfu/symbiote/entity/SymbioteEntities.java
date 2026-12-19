package com.redfu.symbiote.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Etapa 8: entidades próprias (código e arte originais, clean-room).
 *  fabric.79 (Davi): removidas do jogo -- registro mantido so p/ save
 *  antigo carregar sem quebrar; no servidor cada uma se descarta no
 *  primeiro tick (some sem loot/morte, mesmo nomeada/persistente) e
 *  nao ha spawn natural nem /summon (SymbioteRegistries). */
public final class SymbioteEntities {
    private SymbioteEntities() {}

    /** Zumbi infectado: mais vida/dano que o vanilla, não queima no sol,
     *  regenera devagar e solta partículas negras. */
    public static class InfectedZombieEntity extends Zombie {
        public InfectedZombieEntity(EntityType<? extends Zombie> type, Level level) { super(type, level); }
        public static AttributeSupplier.Builder createAttributes() {
            return Zombie.createAttributes()
                    .add(Attributes.MAX_HEALTH, 34.0)
                    .add(Attributes.ATTACK_DAMAGE, 5.0)
                    .add(Attributes.MOVEMENT_SPEED, 0.27)
                    .add(Attributes.ARMOR, 4.0)
                    .add(Attributes.FOLLOW_RANGE, 48.0)
                    .add(Attributes.KNOCKBACK_RESISTANCE, 0.35);
        }
        @Override protected boolean isSunSensitive() { return false; }
        @Override public void tick() {
            if (!level().isClientSide()) { discard(); return; } // fabric.79 removido
            super.tick();
            if (!level().isClientSide() && isAlive()) {
                if (tickCount % 60 == 0 && getHealth() < getMaxHealth()) heal(1f);
                if (tickCount % 12 == 0 && level() instanceof ServerLevel sl)
                    sl.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 1.4, getZ(), 2, 0.3, 0.4, 0.3, 0.01);
            }
        }
        @Override public boolean doHurtTarget(ServerLevel level, net.minecraft.world.entity.Entity target) {
            boolean hit = super.doHurtTarget(level, target);
            if (hit && target instanceof LivingEntity le && getRandom().nextFloat() < 0.35f)
                le.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 0));
            return hit;
        }
    }

    /** Hospedeiro selvagem: humanoide tomado pelo simbionte preto, IA própria
     *  (vaga, caça jogadores e hostis, regenera, burst de tentáculos ao apanhar). */
    public static class WildHostEntity extends Monster {
        public WildHostEntity(EntityType<? extends Monster> type, Level level) { super(type, level); }
        public static AttributeSupplier.Builder createAttributes() {
            return Monster.createMonsterAttributes()
                    .add(Attributes.MAX_HEALTH, 44.0)
                    .add(Attributes.ATTACK_DAMAGE, 7.0)
                    .add(Attributes.MOVEMENT_SPEED, 0.32)
                    .add(Attributes.ARMOR, 6.0)
                    .add(Attributes.FOLLOW_RANGE, 56.0)
                    .add(Attributes.KNOCKBACK_RESISTANCE, 0.5);
        }
        @Override protected void registerGoals() {
            goalSelector.addGoal(0, new FloatGoal(this));
            goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true));
            goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.85));
            goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10f));
            goalSelector.addGoal(7, new RandomLookAroundGoal(this));
            targetSelector.addGoal(1, new HurtByTargetGoal(this));
            targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
            targetSelector.addGoal(3, new NearestAttackableTargetGoal<Monster>(this, Monster.class, 10, true, false,
                    (e, lvl) -> !(e instanceof WildHostEntity) && !(e instanceof InfectedZombieEntity)));
        }
        @Override public void tick() {
            if (!level().isClientSide()) { discard(); return; } // fabric.79 removido
            super.tick();
            if (!level().isClientSide() && isAlive()) {
                if (tickCount % 40 == 0 && getHealth() < getMaxHealth()) heal(1f);
                if (tickCount % 8 == 0 && level() instanceof ServerLevel sl)
                    sl.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 1.6, getZ(), 3, 0.35, 0.5, 0.35, 0.01);
                if (getTarget() != null && tickCount % 100 == 0)
                    addEffect(new MobEffectInstance(MobEffects.SPEED, 60, 0, true, false));
            }
        }
        @Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
            boolean hurt = super.hurtServer(level, source, amount);
            if (hurt && isAlive() && getRandom().nextFloat() < 0.3f) {
                level.playSound(null, blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 0.8f, 0.6f);
                level.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 1.2, getZ(), 24, 0.6, 0.7, 0.6, 0.08);
            }
            return hurt;
        }
    }

    /** Navegador: criaturinha flutuante que orbita o hospedeiro/jogador próximo
     *  e aponta (olha) para a amostra dormente mais perto, se houver. */
    public static class NavigatorEntity extends Monster {
        public NavigatorEntity(EntityType<? extends Monster> type, Level level) {
            super(type, level);
            setNoGravity(true);
        }
        public static AttributeSupplier.Builder createAttributes() {
            return Monster.createMonsterAttributes()
                    .add(Attributes.MAX_HEALTH, 12.0)
                    .add(Attributes.ATTACK_DAMAGE, 1.0)
                    .add(Attributes.MOVEMENT_SPEED, 0.35)
                    .add(Attributes.FLYING_SPEED, 0.6)
                    .add(Attributes.FOLLOW_RANGE, 40.0);
        }
        @Override protected void registerGoals() {
            goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.7));
            goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12f));
            goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        }
        @Override public void tick() {
            if (!level().isClientSide()) { discard(); return; } // fabric.79 removido
            super.tick();
            setNoGravity(true);
            if (level().isClientSide() || !isAlive()) return;
            // flutua e orbita devagar o jogador mais próximo
            Player p = level().getNearestPlayer(this, 24);
            double hover = Math.sin(tickCount * 0.12) * 0.02;
            if (p != null) {
                double ang = tickCount * 0.03;
                double tx = p.getX() + Math.cos(ang) * 2.2, tz = p.getZ() + Math.sin(ang) * 2.2;
                setDeltaMovement(getDeltaMovement().add(
                        (tx - getX()) * 0.02, (p.getY() + 2.1 - getY()) * 0.04 + hover, (tz - getZ()) * 0.02));
                getLookControl().setLookAt(p, 30f, 30f);
            } else {
                setDeltaMovement(getDeltaMovement().add(0, hover, 0));
            }
            if (tickCount % 16 == 0 && level() instanceof ServerLevel sl)
                sl.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 0.4, getZ(), 1, 0.15, 0.15, 0.15, 0.005);
        }
        @Override public boolean causeFallDamage(double fallDistance, float multiplier, DamageSource source) {
            return false;
        }
    }
}
