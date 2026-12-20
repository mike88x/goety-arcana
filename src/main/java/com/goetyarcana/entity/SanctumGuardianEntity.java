package com.goetyarcana.entity;

import com.goetyarcana.registry.ModItems;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.ToolActions;

public abstract class SanctumGuardianEntity extends Monster {
    private static final EntityDataAccessor<Integer> PARTNER =
            SynchedEntityData.defineId(SanctumGuardianEntity.class, EntityDataSerializers.INT);
    static final double RANGE = 14.0;

    protected SanctumGuardianEntity(EntityType<? extends SanctumGuardianEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        xpReward = 12;
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(PARTNER, -1);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 12));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, SanctumGuardianEntity.class));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        return other instanceof SanctumGuardianEntity || super.isAlliedTo(other);
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.is(DamageTypes.IN_WALL) || source.getEntity() instanceof SanctumGuardianEntity
                || super.isInvulnerableTo(source);
    }

    protected SanctumGuardianEntity partner() {
        int id = entityData.get(PARTNER);
        if (id < 0 || !isAlive()) return null;
        if (level().getEntity(id) instanceof SanctumGuardianEntity other && other.isAlive()
                && other.entityData.get(PARTNER) == getId() && distanceToSqr(other) <= RANGE * RANGE)
            return other;
        return null;
    }

    protected void bind(SanctumGuardianEntity other) {
        entityData.set(PARTNER, other.getId());
        other.entityData.set(PARTNER, getId());
    }

    protected void unlink() {
        int id = entityData.get(PARTNER);
        if (id < 0) return;
        entityData.set(PARTNER, -1);
        if (level().getEntity(id) instanceof SanctumGuardianEntity other && other.entityData.get(PARTNER) == getId())
            other.entityData.set(PARTNER, -1);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hit = super.hurt(source, amount);
        if (hit && !level().isClientSide && amount >= 8.0F && source.getDirectEntity() instanceof Player player
                && player.getMainHandItem().canPerformAction(ToolActions.AXE_DIG)) interrupt();
        return hit;
    }

    @Override
    public void knockback(double strength, double x, double z) {
        super.knockback(strength, x, z);
        if (!level().isClientSide && strength >= 0.5D) interrupt();
    }

    protected abstract void interrupt();

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        unlink();
        if (level().getEntitiesOfClass(SanctumGuardianEntity.class, getBoundingBox().inflate(24),
                e -> e.getType() != getType() && e.isAlive() && distanceToSqr(e) <= 24 * 24).isEmpty()) {
            spawnAtLocation(ModItems.SOUL_RIFT_KEY.get());
        }
    }
}
