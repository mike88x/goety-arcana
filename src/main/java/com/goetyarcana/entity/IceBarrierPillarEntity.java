package com.goetyarcana.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;

/** 寒冰封路壁柱：实体碰撞挡路，限时碎裂，不破坏方块。 */
public class IceBarrierPillarEntity extends Monster {

    private int life = 120;

    public IceBarrierPillarEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.setNoAi(true);
        this.setNoGravity(true);
        this.setPersistenceRequired();
    }

    public IceBarrierPillarEntity(ServerLevel level, double x, double y, double z, net.minecraft.world.entity.LivingEntity owner) {
        this(com.goetyarcana.registry.ModEntities.ICE_BARRIER_PILLAR.get(), level);
        this.moveTo(x, y, z, 0.0F, 0.0F);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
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
    public boolean hurt(DamageSource source, float amount) {
        return source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("life", this.life);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.life = tag.getInt("life");
    }
}
