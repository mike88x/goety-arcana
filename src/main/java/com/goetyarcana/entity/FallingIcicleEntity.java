package com.goetyarcana.entity;

import com.goetyarcana.event.FrostEliteVisuals;
import com.goetyarcana.registry.ModDamageTypes;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** 天降冰锥：坠落 → 落地停顿数秒可被敲碎 → 碎裂对周围霜巫溅射削盾。 */
public class FallingIcicleEntity extends Monster {

    private double targetY = 64.0D;
    private boolean landed = false;
    private int landedTicks = 0;
    private int life = 80;

    public FallingIcicleEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.setNoAi(true);
        this.setPersistenceRequired();
    }

    public FallingIcicleEntity(ServerLevel level, double x, double y, double z, LivingEntity owner) {
        this(com.goetyarcana.registry.ModEntities.FALLING_ICICLE.get(), level);
        this.moveTo(x, y, z, 0.0F, 0.0F);
        this.setOwner(owner);
        this.setDeltaMovement(0.0D, -0.9D, 0.0D);
    }

    private LivingEntity ownerRef;

    private void setOwner(LivingEntity owner) {
        this.ownerRef = owner;
    }

    public void setTargetY(double y) {
        this.targetY = y;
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
        ServerLevel server = (ServerLevel) this.level();
        if (!this.landed) {
            this.setDeltaMovement(0.0D, -0.9D, 0.0D);
            if (this.getY() <= this.targetY + 0.2D) {
                this.landed = true;
                this.setDeltaMovement(0.0D, 0.0D, 0.0D);
                FrostEliteVisuals.onIcicleImpact(this.getX(), this.getY(), this.getZ());
                server.playSound(null, this.blockPosition(), ModSounds.FROST_RIMECASTER_ICICLE_CAST.get(),
                        SoundSource.HOSTILE, 0.8F, 1.2F);
                for (var p : server.getEntitiesOfClass(net.minecraft.world.entity.player.Player.class,
                        this.getBoundingBox().inflate(1.6D))) {
                    p.hurt(server.damageSources().magic(), 5.0F);
                    p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 60, 0));
                }
            }
            return;
        }
        this.landedTicks++;
        if (this.landedTicks > this.life) {
            this.discard();
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide()) {
            return false;
        }
        if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) || amount > 0.0F) {
            if (this.level() instanceof ServerLevel server) {
                for (RimecasterLichEntity lich : server.getEntitiesOfClass(RimecasterLichEntity.class,
                        new AABB(this.position(), this.position()).inflate(4.0D))) {
                    lich.hurt(ModDamageTypes.source(server, ModDamageTypes.FROST_SPLASH, null, null), 15.0F);
                }
            }
            this.discard();
        }
        return false;
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putDouble("targetY", this.targetY);
        tag.putBoolean("landed", this.landed);
        tag.putInt("landedTicks", this.landedTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.targetY = tag.getDouble("targetY");
        this.landed = tag.getBoolean("landed");
        this.landedTicks = tag.getInt("landedTicks");
    }
}
