package com.goetyarcana.entity;

import com.goetyarcana.event.FrostEliteVisuals;
import com.goetyarcana.registry.ModEntities;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/** 极寒雪球：命中造成魔法伤害 + 5 秒缓慢。 */
public class FrostOrbEntity extends ThrowableProjectile {

    private float damage = 8.0F;

    public FrostOrbEntity(EntityType<? extends ThrowableProjectile> type, Level level) {
        super(type, level);
    }

    public FrostOrbEntity(Level level, LivingEntity owner) {
        super(ModEntities.FROST_ORB.get(), level);
        this.setOwner(owner);
        this.setPos(owner.getX(), owner.getEyeY(), owner.getZ());
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    protected float getGravity() {
        return 0.02F;
    }

    @Override
    protected boolean canHitEntity(Entity e) {
        Entity owner = this.getOwner();
        return super.canHitEntity(e) && e instanceof LivingEntity && e != owner
                && !(e instanceof RimecasterLichEntity) && !OmniforgeGuests.allied(owner, e)
                && (owner == null || (!owner.isAlliedTo(e) && !e.isAlliedTo(owner)))
                && !e.getPersistentData().getBoolean("goetyarcana.rime_summon");
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (this.level().isClientSide()) {
            return;
        }
        var source = OmniforgeGuests.guest(getOwner()) ? com.goetyarcana.registry.ModDamageTypes.source(
                level(), com.goetyarcana.registry.ModDamageTypes.FROST_SPLASH, this, getOwner()) : damageSources().magic();
        if (result.getEntity() instanceof LivingEntity p && p.hurt(source, this.damage)) {
            Entity owner = this.getOwner();
            if (owner != null && owner.distanceToSqr(p) < 49.0D) {
                p.knockback(0.35D, owner.getX() - p.getX(), owner.getZ() - p.getZ());
            }
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 1));
            p.setTicksFrozen(Math.min(300, p.getTicksFrozen() + 120));
        }
        this.discard();
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!this.level().isClientSide()) {
            FrostEliteVisuals.onIcicleImpact(this.getX(), this.getY(), this.getZ());
            this.discard();
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }
}
