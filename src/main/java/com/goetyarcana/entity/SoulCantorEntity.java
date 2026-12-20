package com.goetyarcana.entity;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.Comparator;
import java.util.EnumSet;

public final class SoulCantorEntity extends SanctumGuardianEntity {
    private static final EntityDataAccessor<Boolean> CHANTING =
            SynchedEntityData.defineId(SoulCantorEntity.class, EntityDataSerializers.BOOLEAN);
    private static final DustParticleOptions LINK = new DustParticleOptions(new Vector3f(0.25F, 0.91F, 1), 0.45F);
    private static final DustParticleOptions HEAL = new DustParticleOptions(new Vector3f(0.68F, 1, 1), 0.8F);
    private int healCooldown;
    private int shotCooldown;
    private boolean sharing;

    public SoulCantorEntity(EntityType<? extends SoulCantorEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 75)
                .add(Attributes.ARMOR, 4).add(Attributes.KNOCKBACK_RESISTANCE, 0.2)
                .add(Attributes.MOVEMENT_SPEED, 0.26).add(Attributes.FOLLOW_RANGE, 28);
    }

    @Override
    protected int calculateFallDamage(float distance, float multiplier) {
        return super.calculateFallDamage(distance, multiplier * 0.25F);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(CHANTING, false);
    }

    public boolean isChanting() {
        return entityData.get(CHANTING);
    }

    private SoulBulwarkEntity guard() {
        return partner() instanceof SoulBulwarkEntity b && !b.shieldBroken() ? b : null;
    }

    @Override
    public void tick() {
        if (!level().isClientSide && isAlive()) {
            if (healCooldown > 0) healCooldown--;
            if (shotCooldown > 0) shotCooldown--;
            if (guard() == null) {
                unlink();
                finishChant();
                level().getEntitiesOfClass(SoulBulwarkEntity.class, getBoundingBox().inflate(RANGE),
                        b -> b.isAlive() && !b.shieldBroken() && distanceToSqr(b) <= RANGE * RANGE
                                && b.partner() == null)
                        .stream().min(Comparator.comparingDouble(this::distanceToSqr)).ifPresent(this::bind);
            }
        }
        super.tick();
        if (level().isClientSide && isAlive()) showBond();
    }

    private void showBond() {
        if (tickCount % 5 == 0)
            level().addParticle(ParticleTypes.SOUL, getX(), getY() + 0.2, getZ(), 0, 0.015, 0);
        SoulBulwarkEntity b = guard();
        if (b == null || (!isChanting() && tickCount % 5 != 0)) return;
        Vec3 from = position().add(0, 1.45, 0);
        Vec3 to = b.position().add(0, 1.4, 0);
        int count = isChanting() ? 18 : 5;
        for (int i = 0; i < count; i++) {
            Vec3 p = from.lerp(to, (i + tickCount % 10 * 0.1) / count);
            level().addParticle(isChanting() ? HEAL : LINK, p.x, p.y, p.z, 0, 0, 0);
        }
    }

    // Split only accepted hits after vanilla invulnerability frames, before armor and resistance.
    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        SoulBulwarkEntity b = guard();
        if (sharing) return;
        if (b == null || amount <= 0 || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || !(level() instanceof ServerLevel server)) {
            super.actuallyHurt(source, amount);
            return;
        }
        sharing = true;
        try {
            int previous = b.invulnerableTime;
            b.invulnerableTime = 0;
            try {
                b.hurt(source, amount * 0.6F);
            } finally {
                b.invulnerableTime = previous;
            }
            server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, b.getX(), b.getY() + 1.4, b.getZ(),
                    6, 0.3, 0.25, 0.3, 0.015);
            super.actuallyHurt(source, amount * 0.4F);
        } finally {
            sharing = false;
        }
    }

    @Override
    protected void interrupt() {
        finishChant();
    }

    private void finishChant() {
        if (!isChanting()) return;
        entityData.set(CHANTING, false);
        healCooldown = 140;
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(1, new ChantGoal());
        goalSelector.addGoal(2, new HarassGoal());
    }

    private class ChantGoal extends Goal {
        private SoulBulwarkEntity patient;
        private int elapsed;

        ChantGoal() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }
        @Override public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public boolean canUse() {
            patient = guard();
            return healCooldown == 0 && patient != null && patient.getHealth() < patient.getMaxHealth() * 0.85F;
        }

        @Override
        public void start() {
            elapsed = 0;
            getNavigation().stop();
            entityData.set(CHANTING, true);
            playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1, 0.7F);
        }

        @Override public boolean canContinueToUse() { return isChanting() && patient == guard(); }
        @Override public void stop() { finishChant(); patient = null; }

        @Override
        public void tick() {
            if (!canContinueToUse()) return;
            getNavigation().stop();
            getLookControl().setLookAt(patient, 30, 30);
            if (++elapsed % 20 == 0) {
                patient.heal(5.0F);
                if (patient.isAlive()) patient.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 25, 0));
            }
            if (elapsed >= 60) finishChant();
        }
    }

    private class HarassGoal extends Goal {
        HarassGoal() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }
        @Override public boolean requiresUpdateEveryTick() { return true; }
        @Override public boolean canUse() { return getTarget() != null && getTarget().isAlive(); }
        @Override public void stop() { getNavigation().stop(); }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target == null || !target.isAlive()) return;
            getLookControl().setLookAt(target, 30, 30);
            double range = distanceToSqr(target);
            if (range > 12 * 12 || !hasLineOfSight(target)) {
                if (tickCount % 8 == 0) getNavigation().moveTo(target, 1);
                return;
            }
            getNavigation().stop();
            if (range < 6 * 6) getMoveControl().strafe(-0.65F, 0);
            if (shotCooldown > 0) return;
            SoulArrowEntity arrow = new SoulArrowEntity(level(), SoulCantorEntity.this);
            arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
            arrow.setBaseDamage(5);
            Vec3 delta = target.getBoundingBox().getCenter().subtract(arrow.position());
            arrow.shoot(delta.x, delta.y + delta.horizontalDistance() * 0.12, delta.z, 1.5F, 3);
            level().addFreshEntity(arrow);
            playSound(SoundEvents.SKELETON_SHOOT, 0.8F, 0.8F);
            shotCooldown = 40;
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("HealCooldown", isChanting() ? 140 : healCooldown);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        healCooldown = tag.getInt("HealCooldown");
    }
}
