package com.goetyarcana.entity;

import com.goetyarcana.BrimstoneRainBalance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * 硫火暴雨落地后的 3×3 火柱伤害区：不可见（画面由 InfernalPillarFX 播），
 * 每 10 tick 对范围内生物造成火焰伤害并点燃。
 */
public class InfernalPillarEntity extends Entity {

    private int life;
    private boolean unholy;
    private int damageTick;

    public InfernalPillarEntity(EntityType<? extends InfernalPillarEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public InfernalPillarEntity(Level level, double x, double y, double z, boolean unholy, int life) {
        this(com.goetyarcana.registry.ModEntities.INFERNAL_PILLAR.get(), level);
        this.setPos(x, y, z);
        this.unholy = unholy;
        this.life = life;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        if (--this.life <= 0) {
            this.discard();
            return;
        }
        if (this.tickCount % 10 == 0 && this.level() instanceof net.minecraft.server.level.ServerLevel server) {
            float damage = this.unholy ? BrimstoneRainBalance.UNHOLY_DAMAGE : BrimstoneRainBalance.DAMAGE;
            damage *= 0.25F; // 火柱是持续伤害，每次跳 1/4
            AABB area = this.getBoundingBox().inflate(BrimstoneRainBalance.PILLAR_RADIUS);
            for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class, area)) {
                if (victim.fireImmune()) {
                    continue;
                }
                victim.hurt(server.damageSources().onFire(), damage);
                victim.setSecondsOnFire(3);
            }
        }
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.life = tag.getInt("Life");
        this.unholy = tag.getBoolean("Unholy");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Life", this.life);
        tag.putBoolean("Unholy", this.unholy);
    }
}
