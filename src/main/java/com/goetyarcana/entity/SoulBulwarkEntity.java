package com.goetyarcana.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;

public final class SoulBulwarkEntity extends SanctumGuardianEntity {
    private static final EntityDataAccessor<Boolean> BROKEN =
            SynchedEntityData.defineId(SoulBulwarkEntity.class, EntityDataSerializers.BOOLEAN);
    private int staggerTicks;

    public SoulBulwarkEntity(EntityType<? extends SoulBulwarkEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 110)
                .add(Attributes.ARMOR, 10).add(Attributes.KNOCKBACK_RESISTANCE, 0.65)
                .add(Attributes.MOVEMENT_SPEED, 0.24).add(Attributes.ATTACK_DAMAGE, 8)
                .add(Attributes.ATTACK_KNOCKBACK, 0.5).add(Attributes.FOLLOW_RANGE, 28);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(BROKEN, false);
    }

    public boolean shieldBroken() {
        return entityData.get(BROKEN);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.05, true) {
            @Override public boolean canUse() { return !shieldBroken() && super.canUse(); }
            @Override public boolean canContinueToUse() { return !shieldBroken() && super.canContinueToUse(); }
        });
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        return !shieldBroken() && super.doHurtTarget(target);
    }

    @Override
    protected void interrupt() {
        if (shieldBroken() || !isAlive()) return;
        staggerTicks = 110;
        entityData.set(BROKEN, true);
        unlink();
        getNavigation().stop();
        playSound(SoundEvents.SHIELD_BREAK, 1, 0.75F);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) {
            if (staggerTicks > 0 && --staggerTicks == 0) entityData.set(BROKEN, false);
            if (partner() == null) unlink();
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("StaggerTicks", staggerTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        staggerTicks = tag.getInt("StaggerTicks");
        entityData.set(BROKEN, staggerTicks > 0);
    }
}
