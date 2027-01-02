package com.goetyarcana.entity;

import com.goetyarcana.combat.CombatAllies;
import com.goetyarcana.combat.InfernalVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 硫火暴雨的狱火陨弹：带重力，命中生物造成 7 点（狱火 12）伤害 + 点燃；
 * 命中方块则 3×3 范围伤害并留下火柱。
 */
public class InfernalFireballEntity extends ThrowableProjectile {

    private static final EntityDataAccessor<Boolean> DATA_UNHOLY =
            SynchedEntityData.defineId(InfernalFireballEntity.class, EntityDataSerializers.BOOLEAN);

    public InfernalFireballEntity(EntityType<? extends InfernalFireballEntity> type, Level level) {
        super(type, level);
    }

    public InfernalFireballEntity(Level level, LivingEntity owner, Vec3 pos, Vec3 dir, boolean unholy) {
        super(com.goetyarcana.registry.ModEntities.INFERNAL_FIREBALL.get(), owner, level);
        this.setPos(pos.x, pos.y, pos.z);
        this.setDeltaMovement(dir);
        this.entityData.set(DATA_UNHOLY, unholy);
    }

    public boolean isUnholy() {
        return this.entityData.get(DATA_UNHOLY);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_UNHOLY, false);
    }

    @Override
    protected float getGravity() {
        return 0.035F;
    }

    @Override
    public void tick() {
        // Do not turn an orphaned volley into unowned area damage.
        if (!level().isClientSide && getOwner() == null) {
            discard();
            return;
        }
        super.tick();
        if (this.tickCount > 200) {
            this.discard();
        }
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return super.canHitEntity(target) && !CombatAllies.isAlly(getOwner(), target);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (CombatAllies.isAlly(getOwner(), result.getEntity())) return;
        super.onHitEntity(result);
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        Entity target = result.getEntity();
        float damage = isUnholy()
                ? com.goetyarcana.BrimstoneRainBalance.UNHOLY_DAMAGE
                : com.goetyarcana.BrimstoneRainBalance.DAMAGE;
        if (target instanceof LivingEntity living) {
            if (living.fireImmune()) {
                damage *= 1.5F;
            } else {
                living.setSecondsOnFire(isUnholy() ? 8 : 5);
            }
            var src = isUnholy()
                    ? com.Polarice3.Goety.utils.ModDamageSource.hellfire(this, this.getOwner())
                    : server.damageSources().indirectMagic(this, this.getOwner());
            living.hurt(src, damage);
            if (isUnholy()) {
                // 狱火形态：顺手挂几秒 Burn Hex，破掉目标的抗火
                living.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        com.Polarice3.Goety.common.effects.GoetyEffects.BURN_HEX.get(),
                        100, 0, false, true, true));
            }
            InfernalVisuals.onHitLiving(server, living.getX(), living.getY(0.5D), living.getZ(), isUnholy());
        }
        this.discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        Vec3 hit = result.getLocation();
        BlockPos pos = BlockPos.containing(hit);
        float damage = isUnholy()
                ? com.goetyarcana.BrimstoneRainBalance.UNHOLY_DAMAGE
                : com.goetyarcana.BrimstoneRainBalance.DAMAGE;
        AABB area = new AABB(pos).inflate(com.goetyarcana.BrimstoneRainBalance.PILLAR_RADIUS);
        for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class, area)) {
            if (CombatAllies.isAlly(getOwner(), victim)) {
                continue;
            }
            var src = isUnholy()
                    ? com.Polarice3.Goety.utils.ModDamageSource.hellfire(this, this.getOwner())
                    : server.damageSources().onFire();
            victim.hurt(src, damage);
            if (isUnholy()) {
                victim.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        com.Polarice3.Goety.common.effects.GoetyEffects.BURN_HEX.get(),
                        100, 0, false, true, true));
            }
            if (!victim.fireImmune()) {
                victim.setSecondsOnFire(isUnholy() ? 8 : 5);
            }
        }
        InfernalVisuals.spawnPillar(server, hit.x, hit.y, hit.z, isUnholy(),
                com.goetyarcana.BrimstoneRainBalance.PILLAR_TICKS);

        InfernalPillarEntity pillar = new InfernalPillarEntity(server, hit.x, hit.y, hit.z,
                isUnholy(), com.goetyarcana.BrimstoneRainBalance.PILLAR_TICKS,
                this.getOwner() instanceof LivingEntity o ? o : null);
        server.addFreshEntity(pillar);
        this.discard();
    }
}
