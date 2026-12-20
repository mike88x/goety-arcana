package com.goetyarcana.entity;

import net.minecraft.nbt.CompoundTag;
import com.goetyarcana.registry.ModDamageTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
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
import net.minecraft.world.phys.Vec3;

public final class SoulBulwarkEntity extends SanctumGuardianEntity {
    private static final EntityDataAccessor<Boolean> BROKEN =
            SynchedEntityData.defineId(SoulBulwarkEntity.class, EntityDataSerializers.BOOLEAN);
    private int staggerTicks;
    private static final EntityDataAccessor<Integer> GUARD_FLASH =
            SynchedEntityData.defineId(SoulBulwarkEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SLAM_TICKS =
            SynchedEntityData.defineId(SoulBulwarkEntity.class, EntityDataSerializers.INT);
    private int slamCooldown;
    private float hitHealthFloor;

    public SoulBulwarkEntity(EntityType<? extends SoulBulwarkEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 130)
                .add(Attributes.ARMOR, 15).add(Attributes.ARMOR_TOUGHNESS, 15)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.7)
                .add(Attributes.MOVEMENT_SPEED, 0.24).add(Attributes.ATTACK_DAMAGE, 8)
                .add(Attributes.ATTACK_KNOCKBACK, 0.5).add(Attributes.FOLLOW_RANGE, 28);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(BROKEN, false);
        entityData.define(GUARD_FLASH, 0);
        entityData.define(SLAM_TICKS, 0);
    }

    public int getGuardFlashTicks() { return entityData.get(GUARD_FLASH); }
    public int getSlamTicks() { return entityData.get(SLAM_TICKS); }
    public void triggerGuardFlash() { entityData.set(GUARD_FLASH, 8); }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        float previous = hitHealthFloor;
        boolean bypass = source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || source.getDirectEntity() instanceof VoidCreeperServant || source.is(ModDamageTypes.VINE_POISON);
        // Cap actual HP loss, including Forge damage adjustments, without weakening armor.
        hitHealthFloor = bypass ? 0 : Math.max(previous, getHealth() - 30.0F);
        try {
            return super.hurt(source, amount);
        } finally {
            hitHealthFloor = previous;
        }
    }

    @Override
    public void setHealth(float health) {
        super.setHealth(Math.max(hitHealthFloor, health));
    }

    @Override
    protected void onEnrage() {
        staggerTicks = 0;
        entityData.set(BROKEN, false);
        entityData.set(GUARD_FLASH, 0);
    }

    private boolean canMelee() {
        return !shieldBroken() && getSlamTicks() == 0 && getEnrageAnimTicks() == 0;
    }

    public boolean shieldBroken() {
        return entityData.get(BROKEN);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.05, true) {
            private int nextIntercept;

            @Override public boolean canUse() { return canMelee() && super.canUse(); }
            @Override public boolean canContinueToUse() { return canMelee() && super.canContinueToUse(); }

            @Override
            public void tick() {
                LivingEntity enemy = getTarget();
                SanctumGuardianEntity cantor = partner();
                // Leave room for path nodes snapping to the block grid near hammer range.
                if (enemy != null && cantor != null && distanceToSqr(enemy) > 3 * 3) {
                    Vec3 towardCantor = cantor.position().subtract(enemy.position()).multiply(1, 0, 1);
                    Vec3 offset = position().subtract(enemy.position()).multiply(1, 0, 1);
                    Vec3 axis = towardCantor.normalize();
                    double depth = offset.dot(axis);
                    // Cut in front if she is exposed, then hand pursuit and swing timing back to vanilla.
                    if (depth < 0 || depth + 1.5 > towardCantor.length()
                            || offset.subtract(axis.scale(depth)).lengthSqr() > 2.5 * 2.5) {
                        getLookControl().setLookAt(enemy, 35, 30);
                        if (tickCount >= nextIntercept) {
                            nextIntercept = tickCount + 8;
                            Vec3 point = enemy.position().add(axis.scale(Math.min(1.8, towardCantor.length() * 0.5)));
                            var path = getNavigation().createPath(point.x, point.y, point.z, 0);
                            if (path == null || !path.canReach() || !getNavigation().moveTo(path, 1.35))
                                getNavigation().moveTo(enemy, 1.35);
                        }
                        return;
                    }
                }
                super.tick();
            }
        });
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        return canMelee() && !isProtectedPlayer(target) && super.doHurtTarget(target);
    }

    @Override
    protected void interrupt() {
        if (shieldBroken() || !isAlive()) return;
        staggerTicks = isEnraged() ? 50 : 110;
        entityData.set(SLAM_TICKS, 0);
        entityData.set(BROKEN, true);
        unlink();
        getNavigation().stop();
        playSound(SoundEvents.SHIELD_BREAK, 1, 0.75F);
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel server && isAlive()) {
            countDown(GUARD_FLASH);
            if (staggerTicks > 0 && --staggerTicks == 0) entityData.set(BROKEN, false);
            if (partner() == null) unlink();
            if (slamCooldown > 0) slamCooldown--;
            if (!isEnraged() || shieldBroken() || getEnrageAnimTicks() > 0) return;
            LivingEntity target = getTarget();
            if (getSlamTicks() > 0) {
                getNavigation().stop();
                if (target != null) getLookControl().setLookAt(target, 45, 30);
                countDown(SLAM_TICKS);
                if (getSlamTicks() == 8) slam(server);
            } else if (slamCooldown == 0 && target != null && target.isAlive()
                    && position().subtract(target.position()).horizontalDistanceSqr() <= 4.5 * 4.5
                    && Math.abs(target.getY() - getY()) <= 4.2) {
                getNavigation().stop();
                entityData.set(SLAM_TICKS, 20);
                slamCooldown = 80;
            }
        }
    }

    private void slam(ServerLevel server) {
        ring(server, position(), 4.2, 44);
        playSound(SoundEvents.ANVIL_LAND, 1, 0.75F);
        playSound(SoundEvents.GENERIC_EXPLODE, 0.8F, 0.85F);
        for (var victim : server.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(4.2),
                e -> !isAlliedTo(e) && canAttack(e) && distanceToSqr(e) <= 4.2 * 4.2 && hasLineOfSight(e))) {
            victim.hurt(damageSources().mobAttack(this), 11);
            victim.knockback(1.3, getX() - victim.getX(), getZ() - victim.getZ());
            victim.hurtMarked = true;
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
