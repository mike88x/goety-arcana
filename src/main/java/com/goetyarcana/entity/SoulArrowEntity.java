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
import net.minecraft.world.phys.Vec3;

/**
 * 灵魂箭：普通箭被灵魂能量转化后的形态。
 *
 * <p>命中时把伤害换成 {@code goetyarcana:soul}，外观沿用原版箭（后续可换专属贴图）。</p>
 */
public class SoulArrowEntity extends Arrow {

    private final java.util.Set<Integer> piercedIds = new java.util.HashSet<>();

    public SoulArrowEntity(EntityType<? extends SoulArrowEntity> type, Level level) {
        super(type, level);
    }

    public SoulArrowEntity(Level level, LivingEntity owner) {
        super(ModEntities.SOUL_ARROW.get(), level);
        this.setOwner(owner);
        this.setPos(owner.getX(), owner.getEyeY() - 0.1D, owner.getZ());
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        if (getOwner() instanceof SoulCantorEntity && (entity instanceof SanctumGuardianEntity
                || SanctumGuardianEntity.isProtectedPlayer(entity))) return false;
        return super.canHitEntity(entity)
                && entity != this.getOwner()
                && !this.piercedIds.contains(entity.getId());
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity firstTarget = result.getEntity();
        if (this.level().isClientSide()) {
            this.piercedIds.add(firstTarget.getId());
            if (this.getPierceLevel() <= 0) {
                this.discard();
            }
            return;
        }
        Entity target = result.getEntity();
        if (!(target instanceof LivingEntity living)) {
            this.discard();
            return;
        }
        Entity owner = this.getOwner();
        if (living == owner || !this.piercedIds.add(living.getId())) {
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
        for (LivingEntity e : this.level().getEntitiesOfClass(LivingEntity.class,
                living.getBoundingBox().inflate(2.2D),
                e -> e != living && e != owner && e.isAlive() && !(e instanceof net.minecraft.world.entity.player.Player)
                        && !(e instanceof net.minecraft.world.entity.TamableAnimal)
                        && !(owner instanceof LivingEntity lo && SoulPhoenixEntity.isAllyOf(lo, e)))) {
            e.hurt(source, splash);
        }
        if (this.level() instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            com.goetyarcana.network.ModNetwork.sendVoidSoulFx(serverLevel,
                    living.getX(), living.getY(), living.getZ(),
                    new com.goetyarcana.network.ModNetwork.VoidSoulFxPacket(5,
                            owner != null ? owner.getId() : -1,
                            living.getX(), living.getY(), living.getZ(), 0, 0, 0, wrath, 0.0F));
        }

        // 周边凤凰立刻集火
        if (owner instanceof net.minecraft.world.entity.player.Player player) {
            for (SoulPhoenixEntity phoenix : this.level().getEntitiesOfClass(SoulPhoenixEntity.class,
                    player.getBoundingBox().inflate(32.0D),
                    p -> p.getOwner() == player)) {
                phoenix.setPriorityTarget(living);
            }
        }

        // 穿透：剩余层数 > 0 时把箭向前推离目标碰撞箱，避免逐 tick 重复命中
        if (this.getPierceLevel() > 0) {
            this.setPierceLevel((byte) (this.getPierceLevel() - 1));
        } else {
            this.discard();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (inGround && inGroundTime >= 15 && level() instanceof net.minecraft.server.level.ServerLevel server
                && getOwner() instanceof SoulCantorEntity) {
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME,
                    getX(), getY(), getZ(), 3, 0.08, 0.08, 0.08, 0.01);
            discard();
            return;
        }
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
