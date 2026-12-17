package com.goetyarcana.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/** 追踪冰刺：纯 Entity 视觉+短促伤害，不阻挡不刷血条。 */
public class GlacierSpikeEntity extends Entity {

    private LivingEntity shooter;
    private java.util.UUID shooterId;
    private int life = 60;
    private boolean damaged = false;

    public GlacierSpikeEntity(EntityType<? extends GlacierSpikeEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public GlacierSpikeEntity(ServerLevel level, double x, double y, double z,
                              LivingEntity owner, int life) {
        this(com.goetyarcana.registry.ModEntities.GLACIER_SPIKE.get(), level);
        this.setPos(x, y, z);
        this.life = life;
        this.shooter = owner;
        this.shooterId = owner == null ? null : owner.getUUID();
    }

    /** Ring damage is applied once by RimefallSpell, even when several spikes overlap. */
    public void makeVisualOnly() {
        this.damaged = true;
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
        if (this.shooter == null && this.shooterId != null && this.level() instanceof ServerLevel server) {
            if (!(server.getEntity(this.shooterId) instanceof LivingEntity owner)) {
                this.discard();
                return;
            }
            this.shooter = owner;
        }
        if (!this.damaged && this.tickCount >= 6) {
            this.damaged = true;
            if (this.level() instanceof ServerLevel server) {
                FallingIcicleEntity.hitArea(server, this, this.shooter, 1.1D, 7.0F, 80, 1);
            }
        }
        if (--this.life <= 0) {
            this.discard();
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.shooterId = tag.hasUUID("Shooter") ? tag.getUUID("Shooter") : null;
        this.life = tag.getInt("life");
        this.damaged = tag.getBoolean("damaged");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (this.shooterId != null) tag.putUUID("Shooter", this.shooterId);
        tag.putInt("life", this.life);
        tag.putBoolean("damaged", this.damaged);
    }
}
