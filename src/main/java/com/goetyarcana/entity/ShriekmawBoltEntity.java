package com.goetyarcana.entity;

import com.goetyarcana.network.ModNetwork;
import com.goetyarcana.registry.ModEntities;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 骸骨臂炮：高速无重力穿透弹，命中后范围魔法轰爆。 */
public class ShriekmawBoltEntity extends ThrowableProjectile {

    private static final EntityDataAccessor<Boolean> DATA_CHARGED =
            SynchedEntityData.defineId(ShriekmawBoltEntity.class, EntityDataSerializers.BOOLEAN);
    private int lifeTicks;

    public ShriekmawBoltEntity(EntityType<? extends ShriekmawBoltEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public ShriekmawBoltEntity(Level level, LivingEntity shooter, boolean charged) {
        this(ModEntities.SHRIEKMAW_BOLT.get(), level);
        this.setOwner(shooter);
        this.setPos(shooter.getX(), shooter.getEyeY() - 0.15D, shooter.getZ());
        this.setDeltaMovement(shooter.getLookAngle().scale(1.65D));
        this.getEntityData().set(DATA_CHARGED, charged);
        if (charged) {
            this.setGlowingTag(true);
        }
    }

    public boolean charged() {
        return this.getEntityData().get(DATA_CHARGED);
    }

    @Override
    protected void defineSynchedData() {
        this.getEntityData().define(DATA_CHARGED, false);
    }

    @Override
    protected float getGravity() {
        return 0.0F;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            return;
        }
        if (++this.lifeTicks > 16) {
            this.discard();
            return;
        }
        HitResult hit = this.level().clip(new ClipContext(this.position(),
                this.position().add(this.getDeltaMovement()),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (hit.getType() != HitResult.Type.MISS) {
            this.explode(hit.getLocation());
            return;
        }
        for (LivingEntity target : this.level().getEntitiesOfClass(LivingEntity.class,
                this.getBoundingBox().inflate(1.0D),
                e -> e != this.getOwner() && e.isAlive())) {
            this.explode(target.getBoundingBox().getCenter());
            return;
        }
    }

    private void explode(Vec3 at) {
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        boolean charged = this.charged();
        double radius = charged ? 4.0D : 2.5D;
        float damage = charged ? 18.0F : 10.0F;
        DamageSource source = server.damageSources().indirectMagic(this, this.getOwner());
        for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class,
                new AABB(at, at).inflate(radius),
                e -> e != this.getOwner() && e.isAlive())) {
            if (victim.position().distanceToSqr(at) > radius * radius) {
                continue;
            }
            victim.invulnerableTime = 0;
            victim.hurt(source, damage);
            if (charged) {
                Vec3 push = victim.position().subtract(at).normalize().scale(0.9D);
                victim.push(push.x, 0.35D, push.z);
                victim.hurtMarked = true;
            }
            if (victim instanceof ShriekAmalgamEntity amalgam) {
                amalgam.onCannonHit();
            }
        }
        int shooterId = this.getOwner() != null ? this.getOwner().getId() : -1;
        ModNetwork.sendShriekmawCannonImpact(server, shooterId, at.x, at.y, at.z, charged);
        server.playSound(null, at.x, at.y, at.z,
                com.goetyarcana.registry.ModSounds.SHRIEKMAW_CANNON_IMPACT.get(),
                net.minecraft.sounds.SoundSource.PLAYERS, 1.2F, charged ? 0.85F : 1.1F);
        this.discard();
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }
}
