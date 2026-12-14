package com.goetyarcana.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** 寒冰封路壁柱：纯 Entity 碰撞体（可挡住行走），限时碎裂，不破坏方块。 */
public class IceBarrierPillarEntity extends Entity {

    private int life = 120;

    public IceBarrierPillarEntity(EntityType<? extends IceBarrierPillarEntity> type, Level level) {
        super(type, level);
        this.noPhysics = false;
    }

    public IceBarrierPillarEntity(net.minecraft.server.level.ServerLevel level, double x, double y, double z,
                                  net.minecraft.world.entity.LivingEntity owner) {
        this(com.goetyarcana.registry.ModEntities.ICE_BARRIER_PILLAR.get(), level);
        this.setPos(x, y, z);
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
        if (--this.life <= 0) {
            this.discard();
        }
    }

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.life = tag.getInt("life");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("life", this.life);
    }
}
