package com.goetyarcana.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;

/** 追踪冰刺：从地面升起、短暂伤害并消失。 */
public class GlacierSpikeEntity extends Monster {

    private int life = 60;
    private boolean damaged = false;

    public GlacierSpikeEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.setNoAi(true);
        this.setNoGravity(true);
    }

    public GlacierSpikeEntity(ServerLevel level, double x, double y, double z, net.minecraft.world.entity.LivingEntity owner, int life) {
        this(com.goetyarcana.registry.ModEntities.GLACIER_SPIKE.get(), level);
        this.moveTo(x, y, z, 0.0F, 0.0F);
        this.life = life;
    }

    private net.minecraft.world.entity.LivingEntity ownerRef;

    public GlacierSpikeEntity(ServerLevel level, double x, double y, double z, net.minecraft.world.entity.LivingEntity owner, int life, boolean ignored) {
        this(level, x, y, z, owner, life);
    }

    public void setOwnerRef(net.minecraft.world.entity.LivingEntity owner) {
        this.ownerRef = owner;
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
        if (!this.damaged && this.tickCount >= 6) {
            this.damaged = true;
            for (Player p : server.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(1.1D))) {
                p.hurt(server.damageSources().magic(), 7.0F);
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 80, 1));
            }
        }
        if (--this.life <= 0) {
            this.discard();
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("life", this.life);
        tag.putBoolean("damaged", this.damaged);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.life = tag.getInt("life");
        this.damaged = tag.getBoolean("damaged");
    }
}
