package com.goetyarcana.entity;

import com.goetyarcana.registry.ModSounds;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class LunarSnailEntity extends DreamLandMob {
    private static final EntityDataAccessor<Boolean> HIDING =
            SynchedEntityData.defineId(LunarSnailEntity.class, EntityDataSerializers.BOOLEAN);
    private int hideHoldTicks;
    private float prevHideProgress;
    private float hideProgress;

    public LunarSnailEntity(EntityType<? extends LunarSnailEntity> type, Level level) { super(type, level); }
    public static AttributeSupplier.Builder createAttributes() { return attributes(8, 0.06); }

    @Override protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(HIDING, false);
    }

    public boolean isHiding() { return entityData.get(HIDING); }

    public float getHideProgress(float partialTick) {
        return Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), prevHideProgress, hideProgress);
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            prevHideProgress = hideProgress;
            float target = isHiding() ? 1.0F : 0.0F;
            float step = target > hideProgress ? 0.22F : 0.10F;
            hideProgress = Mth.clamp(hideProgress + Mth.clamp(target - hideProgress, -step, step), 0.0F, 1.0F);
            return;
        }
        if (tickCount % 4 == 0) {
            boolean threat = hurtTime > 0;
            boolean nearby = false;
            for (Player p : level().players()) {
                if (!p.isAlive() || p.isSpectator()) continue;
                double distance = p.distanceToSqr(this);
                double range = p.isShiftKeyDown() ? 2.2 : 4.2;
                if (distance <= 5.5 * 5.5) nearby = true;
                if (distance <= range * range) {
                    threat = true;
                    break;
                }
            }
            if (threat || (nearby && isHiding())) {
                hideHoldTicks = 40;
                entityData.set(HIDING, true);
            } else if (hideHoldTicks > 0) {
                hideHoldTicks = Math.max(0, hideHoldTicks - 4);
                if (hideHoldTicks == 0) entityData.set(HIDING, false);
            }
        }
    }

    @Override public void travel(Vec3 input) {
        if (isHiding()) {
            getNavigation().stop();
            setDeltaMovement(0.0, getDeltaMovement().y, 0.0);
            input = Vec3.ZERO;
        }
        super.travel(input);
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        boolean bypass = source.is(DamageTypeTags.BYPASSES_ARMOR) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        boolean protectedByShell = isHiding() && !bypass;
        boolean hit = super.hurt(source, protectedByShell ? amount * 0.5F : amount);
        if (hit && !level().isClientSide) {
            if (protectedByShell) playSound(ModSounds.LUNAR_SNAIL_CHIME.get(), 0.7F, 1.35F);
            hideHoldTicks = 40;
            entityData.set(HIDING, true);
        }
        return hit;
    }

    @Override protected net.minecraft.sounds.SoundEvent getAmbientSound() {
        return ModSounds.LUNAR_SNAIL_CHIME.get();
    }
}
