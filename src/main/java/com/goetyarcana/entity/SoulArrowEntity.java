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
        if (!(target instanceof LivingEntity living)) {
            this.discard();
            return;
        }
        DamageSource source = soulSource(living);
        double base = this.getBaseDamage();
        boolean wrath = living.hasEffect(com.goetyarcana.registry.ModEffects.PHOENIX_WRATH.get());
        if (wrath) {
            base *= 1.35D;
            var inst = living.getEffect(com.goetyarcana.registry.ModEffects.PHOENIX_WRATH.get());
            int amp = inst == null ? 0 : inst.getAmplifier();
            living.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    com.goetyarcana.registry.ModEffects.PHOENIX_WRATH.get(),
                    (inst == null ? 0 : inst.getDuration()) + 40, amp, false, true, true));
        }
        living.hurt(source, (float) base);
        this.playSound(SoundEvents.ARROW_HIT, 1.0F, 1.25F);

        // 2.2 格青蓝溅射：40% 箭伤，仅伤敌对
        float splash = (float) (base * 0.4D);
        Entity owner = this.getOwner();
        for (LivingEntity e : this.level().getEntitiesOfClass(LivingEntity.class,
                living.getBoundingBox().inflate(2.2D),
                e -> e != living && e.isAlive() && !(owner != null && owner.isAlliedTo(e)))) {
            e.hurt(source, splash);
        }
        com.goetyarcana.network.ModNetwork.sendVoidSoulFx(
                (net.minecraft.server.level.ServerLevel) this.level(),
                living.getX(), living.getY(), living.getZ(),
                new com.goetyarcana.network.ModNetwork.VoidSoulFxPacket(5, owner != null ? owner.getId() : -1,
                        living.getX(), living.getY(), living.getZ(), 0, 0, 0, wrath, 0.0F));

        // 周边凤凰立刻集火
        if (owner instanceof net.minecraft.world.entity.player.Player player) {
            for (SoulPhoenixEntity phoenix : this.level().getEntitiesOfClass(SoulPhoenixEntity.class,
                    player.getBoundingBox().inflate(32.0D),
                    p -> p.getOwner() == player)) {
                phoenix.setPriorityTarget(living);
            }
        }

        if (this.getPierceLevel() > 0) {
            this.setPierceLevel((byte) (this.getPierceLevel() - 1));
        } else {
            this.discard();
        }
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
