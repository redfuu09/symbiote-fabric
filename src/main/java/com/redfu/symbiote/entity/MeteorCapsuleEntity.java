package com.redfu.symbiote.entity;

import com.redfu.symbiote.SymbioteMod;
import com.redfu.symbiote.audio.SymbioteSounds;
import com.redfu.symbiote.block.CapsuleBlock;
import com.redfu.symbiote.worldgen.SymbioteWorldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * fabric.17: meteoro do simbionte caindo pelo mundo (100–200 blocos do
 * jogador, aprovado). Cápsula redonda viva em chamas; ao tocar o chão
 * abre cratera e vira a cápsula guardando a linhagem. Clean-room.
 */
public class MeteorCapsuleEntity extends Entity {
    private static final EntityDataAccessor<Integer> STRAIN =
            SynchedEntityData.defineId(MeteorCapsuleEntity.class, EntityDataSerializers.INT);

    public MeteorCapsuleEntity(EntityType<? extends MeteorCapsuleEntity> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    public void setup(int strain, Vec3 velocity) {
        this.entityData.set(STRAIN, SymbioteMod.STRAIN_BLACK); // pedra do meteoro: Preto 100%
        this.setDeltaMovement(velocity);
    }

    public int strain() { return this.entityData.get(STRAIN); }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STRAIN, SymbioteMod.STRAIN_BLACK);
    }

    @Override public void tick() {
        super.tick();
        Vec3 dm = this.getDeltaMovement();
        // Acelera para baixo com leve arrasto: queda de meteoro, não pedra.
        this.setDeltaMovement(dm.x * 0.995, Math.max(-1.6, dm.y - 0.045), dm.z * 0.995);
        this.move(net.minecraft.world.entity.MoverType.SELF, this.getDeltaMovement());
        if (this.level() instanceof ServerLevel lvl) {
            lvl.sendParticles(ParticleTypes.FLAME, getX(), getY() + 0.4, getZ(),
                    14, 0.35, 0.35, 0.35, 0.02);
            lvl.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.6, getZ(),
                    8, 0.3, 0.3, 0.3, 0.01);
            lvl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + 0.2, getZ(),
                    5, 0.25, 0.25, 0.25, 0.01);
            if (this.tickCount % 8 == 0)
                lvl.playSound(null, blockPosition(), SoundEvents.FIRE_AMBIENT,
                        SoundSource.BLOCKS, 1.2f, 0.6f);
            boolean hitGround = this.onGround() || this.horizontalCollision
                    || !lvl.getBlockState(blockPosition().below()).isAir()
                    && this.getDeltaMovement().y < 0 && getY() - Math.floor(getY()) < 0.4;
            if ((hitGround && this.tickCount > 10) || this.tickCount > 1200) {
                land(lvl);
            }
        }
    }

    private void land(ServerLevel lvl) {
        BlockPos center = blockPosition();
        SymbioteWorldgen.placeCrater(lvl, center, lvl.getRandom());
        // Cápsula redonda viva no centro da cratera, com a linhagem dentro.
        BlockPos capsulePos = center.above(1);
        lvl.setBlock(capsulePos, SymbioteMod.CAPSULE.defaultBlockState(), 3);
        if (lvl.getBlockEntity(capsulePos) instanceof CapsuleBlock.CapsuleBlockEntity capsule)
            capsule.setNewStrain(SymbioteMod.STRAIN_BLACK);
        lvl.explode(null, getX(), getY(), getZ(), 2.2f, Level.ExplosionInteraction.NONE);
        lvl.playSound(null, center, SoundEvents.GENERIC_EXPLODE.value(),
                SoundSource.BLOCKS, 2.0f, 0.7f);
        SymbioteSounds.playAt(lvl, center, SymbioteSounds.TENDRIL_ERUPT, 1.2f, 0.7f);
        lvl.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.5, getZ(),
                3, 0.6, 0.4, 0.6, 0.0);
        this.discard();
    }

    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }

    @Override protected void readAdditionalSaveData(ValueInput input) {
        this.entityData.set(STRAIN, SymbioteMod.STRAIN_BLACK);
    }

    @Override protected void addAdditionalSaveData(ValueOutput output) {
        output.putInt("strain", strain());
    }
}
