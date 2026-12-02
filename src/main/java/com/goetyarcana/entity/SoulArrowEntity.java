package com.goetyarcana.entity;

import com.goetyarcana.registry.ModDamageTypes;
import com.goetyarcana.registry.ModEntities;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

/**
 * 灵魂箭：普通箭被灵魂能量转化后的形态。
 *
 * <p>命中时把伤害换成 {@code goetyarcana:soul}，外观沿用原版箭（后续可换专属贴图）。</p>
 */
public class SoulArrowEntity extends Arrow {

    public SoulArrowEntity(EntityType<? extends SoulArrowEntity> type, Level level) {
        super(type, level);
    }

    public SoulArrowEntity(Level level, LivingEntity owner) {
        super(ModEntities.SOUL_ARROW.get(), level);
        this.setOwner(owner);
        this.setPos(owner.getX(), owner.getEyeY() - 0.1D, owner.getZ());
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity target = result.getEntity();
        if (target instanceof LivingEntity living) {
            DamageSource source = soulSource(living);
            living.hurt(source, (float) this.getBaseDamage());
            this.playSound(SoundEvents.ARROW_HIT, 1.0F, 1.25F);
        }
        this.discard();
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide && this.tickCount % 2 == 0) {
            this.level().addParticle(net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME,
                    this.getX(), this.getY() + 0.1D, this.getZ(), 0.0D, 0.0D, 0.0D);
        }
    }

    private DamageSource soulSource(LivingEntity target) {
        var registry = target.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
        Entity owner = this.getOwner();
        return new DamageSource(registry.getHolderOrThrow(ModDamageTypes.SOUL), this, owner);
    }
}
