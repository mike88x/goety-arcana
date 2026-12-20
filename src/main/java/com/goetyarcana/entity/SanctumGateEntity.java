package com.goetyarcana.entity;

import com.goetyarcana.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A thin 3x3 doorway. Only live guardians with an occupied room renew it. */
public final class SanctumGateEntity extends Entity {
    private static final EntityDataAccessor<Boolean> ALONG_X =
            SynchedEntityData.defineId(SanctumGateEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> ENRAGED =
            SynchedEntityData.defineId(SanctumGateEntity.class, EntityDataSerializers.BOOLEAN);
    private boolean alongX;
    private long lastHeld;

    public SanctumGateEntity(EntityType<? extends SanctumGateEntity> type, Level level) {
        super(type, level);
    }

    static void hold(ServerLevel server, Vec3 door, boolean alongX, boolean enraged) {
        if (!server.hasChunkAt(net.minecraft.core.BlockPos.containing(door))) return;
        var existing = server.getEntitiesOfClass(SanctumGateEntity.class, new AABB(door, door).inflate(0.2),
                gate -> gate.distanceToSqr(door) < 0.01);
        if (!existing.isEmpty()) {
            var gate = existing.get(0);
            gate.lastHeld = server.getGameTime();
            if (enraged) gate.entityData.set(ENRAGED, true);
            return;
        }
        var gate = new SanctumGateEntity(ModEntities.SANCTUM_GATE.get(), server);
        gate.entityData.set(ALONG_X, alongX);
        gate.entityData.set(ENRAGED, enraged);
        gate.setPos(door);
        gate.lastHeld = server.getGameTime();
        if (server.addFreshEntity(gate)) gate.playSound(SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.65F, 0.7F);
    }

    @Override protected void defineSynchedData() {
        entityData.define(ALONG_X, false);
        entityData.define(ENRAGED, false);
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ALONG_X.equals(key)) {
            alongX = entityData.get(ALONG_X);
            setBoundingBox(makeBoundingBox());
        }
    }

    public boolean alongX() { return alongX; }
    public boolean enraged() { return entityData.get(ENRAGED); }

    @Override protected AABB makeBoundingBox() {
        double x = alongX ? 0.125 : 1.5;
        double z = alongX ? 1.5 : 0.125;
        return new AABB(getX() - x, getY(), getZ() - z, getX() + x, getY() + 3, getZ() + z);
    }

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide && level().getGameTime() - lastHeld > 1) {
            playSound(SoundEvents.AMETHYST_BLOCK_BREAK, 0.65F, 0.8F);
            discard();
        }
    }

    @Override public boolean canBeCollidedWith() { return true; }
    @Override public boolean isPickable() { return true; }
    @Override public boolean isPushable() { return false; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
