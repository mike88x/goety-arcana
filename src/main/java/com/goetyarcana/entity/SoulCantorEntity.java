package com.goetyarcana.entity;

import net.minecraft.core.particles.DustParticleOptions;
import com.goetyarcana.registry.ModDamageTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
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
    private static final DustParticleOptions HEAL = new DustParticleOptions(new Vector3f(0.70F, 1, 1), 0.95F);
    private static final EntityDataAccessor<Integer> CAST_TICKS =
            SynchedEntityData.defineId(SoulCantorEntity.class, EntityDataSerializers.INT);
    private int burstCooldown, stepCooldown, warningTicks;
    private Vec3 burstPoint;
    private int healCooldown;
    private int enrageRegenTicks;
    private int shotCooldown;
    private boolean sharing;

    public SoulCantorEntity(EntityType<? extends SoulCantorEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 90).add(Attributes.ARMOR_TOUGHNESS, 0)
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
        entityData.define(CAST_TICKS, 0);
    }

    public int getCastTicks() { return entityData.get(CAST_TICKS); }

    @Override
    protected void onEnrage() {
        finishChant();
        entityData.set(CAST_TICKS, 0);
        shotCooldown = 0;
    }

    public boolean isChanting() {
        return entityData.get(CHANTING);
    }

    private SoulBulwarkEntity guard() {
        return partner() instanceof SoulBulwarkEntity b && !b.shieldBroken() ? b : null;
    }

    @Override
    public void tick() {
        if (level() instanceof ServerLevel server && isAlive() && !stoneBound()) {
            countDown(CAST_TICKS);
            if (burstCooldown > 0) burstCooldown--;
            if (stepCooldown > 0) stepCooldown--;
            if (warningTicks > 0) tickBurst(server);
            SoulBulwarkEntity patient = guard();
            if (healCooldown > 0) {
                healCooldown--;
                // Recover one extra tick every four ticks while the bonded guard is below 40% HP.
                if (healCooldown > 0 && tickCount % 4 == 0 && patient != null
                        && patient.getHealth() < patient.getMaxHealth() * 0.4F) healCooldown--;
            }
            if (shotCooldown > 0) shotCooldown--;
            if (!isEnraged() && patient == null) {
                unlink();
                finishChant();
                level().getEntitiesOfClass(SoulBulwarkEntity.class, getBoundingBox().inflate(RANGE),
                        b -> b.isAlive() && !b.stoneBound() && !b.isEnraged() && !b.shieldBroken()
                                && distanceToSqr(b) <= RANGE * RANGE
                                && b.partner() == null)
                        .stream().min(Comparator.comparingDouble(this::distanceToSqr)).ifPresent(this::bind);
            }
        }
        super.tick();
        if (!level().isClientSide && isAlive() && isEnraged() && getEnrageAnimTicks() == 0
                && ++enrageRegenTicks >= 20) {
            enrageRegenTicks = 0;
            if (getHealth() < getMaxHealth()) heal(1.0F);
        }
        if (level().isClientSide && isAlive() && !stoneBound() && !isEnraged()) showBond();
    }

    private void showBond() {
        if (tickCount % 5 == 0)
            level().addParticle(ParticleTypes.SOUL, getX(), getY() + 0.2, getZ(), 0, 0.015, 0);
        SoulBulwarkEntity b = guard();
        if (b == null || (!isChanting() && tickCount % 5 != 0)) return;
        Vec3 from = position().add(0, 1.45, 0);
        Vec3 to = b.position().add(0, 1.4, 0);
        double length = from.distanceTo(to);
        if (length < 0.8) return;
        int count = isChanting() ? Mth.clamp((int) (length * 4), 10, 42) : 5;
        for (int i = 0; i < count; i++) {
            double t = (i + tickCount % 10 * 0.1) / count;
            Vec3 p = from.lerp(to, Mth.lerp(t, 0.7 / length, 1.0));
            level().addParticle(isChanting() ? HEAL : LINK, p.x, p.y, p.z, 0, 0, 0);
            if (isChanting() && (i + tickCount) % 13 == 0)
                level().addParticle(i % 2 == 0 ? ParticleTypes.END_ROD : ParticleTypes.SOUL_FIRE_FLAME,
                        p.x, p.y, p.z, 0, 0.015, 0);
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
                if (b.hurt(source, amount * 0.6F)) b.triggerGuardFlash();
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
                float missing = Mth.clamp(1 - patient.getHealth() / patient.getMaxHealth(), 0, 1);
                patient.heal(4 + missing * 10);
                if (patient.isAlive()) patient.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 25, 0));
            }
            if (elapsed >= 60) finishChant();
        }
    }

    private class HarassGoal extends Goal {
        private int nextReposition;
        private boolean takingCover;

        HarassGoal() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }
        @Override public boolean requiresUpdateEveryTick() { return true; }
        @Override public boolean canUse() { return getTarget() != null && getTarget().isAlive(); }
        @Override public void stop() {
            getNavigation().stop();
            takingCover = false;
            nextReposition = 0;
        }

        private boolean takeCover(SoulBulwarkEntity guard, LivingEntity enemy, boolean visible) {
            if (tickCount < nextReposition) return takingCover;
            nextReposition = tickCount + 8;
            takingCover = findCover(guard, enemy, visible);
            return takingCover;
        }

        private boolean findCover(SoulBulwarkEntity guard, LivingEntity enemy, boolean visible) {
            Vec3 axis = guard.position().subtract(enemy.position()).multiply(1, 0, 1);
            double distance = axis.length();
            if (distance < 0.5 || distance > 9.5) return false;
            axis = axis.normalize();
            Vec3 side = new Vec3(-axis.z, 0, axis.x);
            Vec3 offset = position().subtract(guard.position());
            double lateral = offset.dot(side);
            double behind = offset.dot(axis);
            if (visible && behind >= 2 && behind <= 6 && Math.abs(lateral) <= 2.2
                    && distanceToSqr(enemy) <= 12 * 12) {
                getNavigation().stop();
                return true;
            }
            // Keep a shooting lane on the nearer shoulder. Try the opposite side around pillars.
            Vec3 rear = guard.position().add(axis.scale(Mth.clamp(8 - distance, 2.5, 5)));
            double shoulder = lateral < 0 ? -1.35 : 1.35;
            for (double shift : new double[]{shoulder, -shoulder, 0}) {
                Vec3 point = rear.add(side.scale(shift));
                if (!fitsRoom(getBoundingBox().move(point.subtract(position())))) continue;
                if (point.distanceToSqr(enemy.position()) > 12 * 12) continue;
                if (!visible && distanceToSqr(point) < 2.25) continue;
                var path = getNavigation().createPath(point.x, point.y, point.z, 0);
                if (path != null && path.canReach() && getNavigation().moveTo(path, 1.15))
                    return true;
            }
            return false;
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target == null || !target.isAlive() || getEnrageAnimTicks() > 0) return;
            getLookControl().setLookAt(target, 30, 30);
            double range = distanceToSqr(target);
            boolean visible = hasLineOfSight(target);
            if (isEnraged() && level() instanceof ServerLevel server) {
                if (range < 3.5 * 3.5 && stepCooldown == 0 && stepBack(server, target)) return;
                if (visible && burstCooldown == 0 && getCastTicks() == 0) {
                    burstPoint = target.position();
                    warningTicks = 24;
                    burstCooldown = 100;
                    entityData.set(CAST_TICKS, 14);
                    ring(server, burstPoint, 2.6, 26);
                    return;
                }
            }
            SoulBulwarkEntity protector = guard();
            if (protector != null && takeCover(protector, target, visible)) {
                if (!visible || range > 12 * 12) return;
            } else if (range > 12 * 12 || !visible) {
                if (tickCount % 8 == 0) getNavigation().moveTo(target, 1);
                return;
            } else {
                getNavigation().stop();
                if (range < 6 * 6) getMoveControl().strafe(-0.65F, 0);
            }
            if (shotCooldown > 0 || getCastTicks() > 0) return;
            entityData.set(CAST_TICKS, 14);
            shootArrow(target, 0);
            if (isEnraged()) {
                shootArrow(target, -10);
                shootArrow(target, 10);
            }
            playSound(SoundEvents.SKELETON_SHOOT, 0.8F, 0.8F);
            shotCooldown = isEnraged() ? 30 : 40;
        }

        private void shootArrow(LivingEntity target, int degrees) {
            SoulArrowEntity arrow = new SoulArrowEntity(level(), SoulCantorEntity.this);
            arrow.setPos(arrow.position().add(0, 0.35, 0));
            arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
            arrow.setBaseDamage(3.0D);
            Vec3 delta = target.getBoundingBox().getCenter().subtract(arrow.position()).yRot(degrees * Mth.DEG_TO_RAD);
            arrow.shoot(delta.x, delta.y + delta.horizontalDistance() * 0.12, delta.z, 1.5F, isEnraged() ? 0 : 3);
            level().addFreshEntity(arrow);
        }
    }

    private boolean stepBack(ServerLevel server, LivingEntity target) {
        Vec3 away = position().subtract(target.position()).multiply(1, 0, 1).normalize();
        if (away.lengthSqr() == 0) away = Vec3.directionFromRotation(0, getYRot()).reverse();
        Vec3 destination = position().add(away.scale(4.5));
        for (int dy : new int[]{0, 1, -1}) {
            BlockPos feet = BlockPos.containing(destination).above(dy);
            if (!server.hasChunkAt(feet) || !server.getWorldBorder().isWithinBounds(feet)
                    || !server.getBlockState(feet.below()).isCollisionShapeFullBlock(server, feet.below())
                    || server.getBlockState(feet).is(Blocks.POWDER_SNOW)) continue;
            AABB box = getBoundingBox().move(destination.x - getX(), feet.getY() - getY(), destination.z - getZ());
            if (!fitsRoom(box) || !server.noCollision(this, box) || server.containsAnyLiquid(box)) continue;
            server.sendParticles(CRIMSON, getX(), getY() + 1, getZ(), 22, 0.4, 0.7, 0.4, 0.06);
            server.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 1, getZ(), 12, 0.3, 0.6, 0.3, 0.03);
            getNavigation().stop();
            teleportTo(destination.x, feet.getY(), destination.z);
            stepCooldown = 70;
            return true;
        }
        return false;
    }

    private void tickBurst(ServerLevel server) {
        if (--warningTicks > 0) {
            if (warningTicks % 4 == 0) ring(server, burstPoint, 2.6, 26);
            return;
        }
        Vec3 p = burstPoint;
        burstPoint = null;
        for (var victim : server.getEntitiesOfClass(LivingEntity.class, new AABB(p, p).inflate(2.6),
                e -> !isAlliedTo(e) && canAttack(e) && e.distanceToSqr(p) <= 2.6 * 2.6)) {
            victim.hurt(ModDamageTypes.source(server, ModDamageTypes.SOUL, this, this), 5.5F);
        }
        server.sendParticles(CRIMSON, p.x, p.y + 1.6, p.z, 52, 0.55, 1.1, 0.55, 0.12);
        server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.x, p.y + 1.2, p.z, 30, 0.7, 0.9, 0.7, 0.06);
        server.playSound(null, BlockPos.containing(p), SoundEvents.GENERIC_EXPLODE, getSoundSource(), 0.8F, 1.3F);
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
