package com.goetyarcana.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** 追踪冰刺：纯 Entity 视觉+短促伤害，不阻挡不刷血条。 */
public class GlacierSpikeEntity extends Entity {

    private int life = 60;
    private boolean damaged = false;

    public GlacierSpikeEntity(EntityType<? extends GlacierSpikeEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public GlacierSpikeEntity(ServerLevel level, double x, double y, double z,
                              net.minecraft.world.entity.LivingEntity owner, int life) {
        this(com.goetyarcana.registry.ModEntities.GLACIER_SPIKE.get(), level);
        this.setPos(x, y, z);
        this.life = life;
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            return;
        }
        if (!this.damaged && this.tickCount >= 6) {
            this.damaged = true;
            if (this.level() instanceof ServerLevel server) {
                for (net.minecraft.world.entity.LivingEntity p : server.getEntitiesOfClass(
                        net.minecraft.world.entity.LivingEntity.class,
                        this.getBoundingBox().inflate(1.1D),
                        e -> e.isAlive() && !(e instanceof RimecasterLichEntity))) {
                    p.hurt(server.damageSources().magic(), 7.0F);
                    p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 80, 1));
                }
            }
        }
        if (--this.life <= 0) {
            this.discard();
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.life = tag.getInt("life");
        this.damaged = tag.getBoolean("damaged");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("life", this.life);
        tag.putBoolean("damaged", this.damaged);
    }
}
