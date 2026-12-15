package com.goetyarcana.entity;

import com.goetyarcana.event.FrostEliteVisuals;
import com.goetyarcana.registry.ModDamageTypes;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** 天降冰锥：纯 Entity（无 AI、无假血条），手动下落；落地后停留 1.5 秒，玩家靠近/触碰即碎。 */
public class FallingIcicleEntity extends Entity {

    private double targetY = 64.0D;
    private boolean landed = false;
    private int landedTicks = 0;
    private int life = 80;
    private LivingEntity shooter;

    public FallingIcicleEntity(EntityType<? extends FallingIcicleEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public FallingIcicleEntity(ServerLevel level, double x, double y, double z, LivingEntity owner) {
        this(com.goetyarcana.registry.ModEntities.FALLING_ICICLE.get(), level);
        this.setPos(x, y, z);
        this.shooter = owner;
    }

    public void setTargetY(double y) {
        this.targetY = y;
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
        if (this.tickCount > 200) {
            this.discard();
            return;
        }
        if (!this.landed) {
            double ny = this.getY() - 0.9D;
            if (ny <= this.targetY + 0.2D) {
                this.setPos(this.getX(), this.targetY, this.getZ());
                this.landed = true;
                this.landedTicks = 0;
                if (this.level() instanceof ServerLevel server) {
                    FrostEliteVisuals.onIcicleImpact(this.getX(), this.getY(), this.getZ());
                    server.playSound(null, this.blockPosition(),
                            ModSounds.FROST_RIMECASTER_ICICLE_CAST.get(), SoundSource.HOSTILE, 0.8F, 1.2F);
                    for (LivingEntity p : server.getEntitiesOfClass(LivingEntity.class,
                            this.getBoundingBox().inflate(1.6D),
                            e -> e.isAlive() && !(e instanceof RimecasterLichEntity)
                                    && (this.shooter == null ||
                                    (!e.isAlliedTo(this.shooter) && e != this.shooter)))) {
                        p.hurt(server.damageSources().magic(), 5.0F);
                        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 60, 0));
                    }
                }
            } else {
                this.setPos(this.getX(), ny, this.getZ());
            }
            return;
        }
        this.landedTicks++;
        if (this.level() instanceof ServerLevel server && this.landedTicks > 8) {
            // 玩家靠近可敲碎（对附近霜巫造成寒冰飞溅削盾）
            boolean broken = !server.getEntitiesOfClass(Player.class,
                    this.getBoundingBox().inflate(1.3D)).isEmpty();
            if (broken || this.landedTicks > this.life) {
                if (broken) {
                    for (RimecasterLichEntity lich : server.getEntitiesOfClass(
                            RimecasterLichEntity.class, new AABB(this.position(), this.position()).inflate(4.0D))) {
                        lich.hurt(ModDamageTypes.source(server, ModDamageTypes.FROST_SPLASH, null, null), 15.0F);
                    }
                }
                this.discard();
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.targetY = tag.getDouble("targetY");
        this.landed = tag.getBoolean("landed");
        this.landedTicks = tag.getInt("landedTicks");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putDouble("targetY", this.targetY);
        tag.putBoolean("landed", this.landed);
        tag.putInt("landedTicks", this.landedTicks);
    }
}
