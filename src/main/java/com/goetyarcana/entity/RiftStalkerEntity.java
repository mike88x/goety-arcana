package com.goetyarcana.entity;

import com.goetyarcana.event.ShriekPhase2BVisuals;
import com.goetyarcana.event.ShriekNightManager;
import com.goetyarcana.network.ModNetwork;
import com.goetyarcana.registry.ModEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 裂隙潜猎者：高速突袭，扑咬挂侵蚀，吞残魂回血 + 狂暴。 */
public class RiftStalkerEntity extends Monster {

        private boolean shriekNightBound = false;
    private int banishTicks = -1;
    private int lungeCooldown = 60;
    private int devourCooldown = 150;
    private boolean wardUsed = false;

    public RiftStalkerEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 12;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 40.0D)
                .add(Attributes.ARMOR, 6.0D)
                .add(Attributes.ATTACK_DAMAGE, 7.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.36D)
                .add(Attributes.FOLLOW_RANGE, 40.0D);
    }

    public boolean wardUsed() {
        return wardUsed;
    }

    public void markWardUsed() {
        wardUsed = true;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (this.level().isClientSide()) {
            return;
        }
        ServerLevel server = (ServerLevel) this.level();
        if (ShriekNightManager.isActive(server)) {
            this.shriekNightBound = true;
        } else if (this.shriekNightBound && this.banishTicks < 0) {
            this.banishTicks = 40;
            this.setTarget(null);
            this.getNavigation().stop();
            this.setDeltaMovement(Vec3.ZERO);
            ModNetwork.sendShriekPhase2BAction(server, this.getId(),
                    ShriekPhase2BVisuals.ACTION_BANISH_DISSOLVE, 40);
        }
        if (this.banishTicks >= 0) {
            this.setTarget(null);
            this.getNavigation().stop();
            this.setDeltaMovement(Vec3.ZERO);
            if (--this.banishTicks <= 0) {
                this.discard();
            }
            return;
        }
        if (this.tickCount % 20 == 0) {
            Player nearest = server.getNearestPlayer(this, 28.0D);
            if (nearest != null && !nearest.isCreative() && !nearest.isSpectator()) {
                this.setTarget(nearest);
            }
        }
        LivingEntity target = this.getTarget();
        if (target instanceof Player p && (p.isCreative() || p.isSpectator())) {
            this.setTarget(null);
            target = null;
        }
        if (target != null && target.isAlive()) {
            this.getNavigation().moveTo(target, 1.0D);
            if (--this.lungeCooldown == 12) {
                ModNetwork.sendShriekPhase2BAction(server, this.getId(),
                        ShriekPhase2BVisuals.ACTION_STALKER_LUNGE_PREP, 12);
            }
            if (this.lungeCooldown <= 0 && this.distanceToSqr(target) < 100.0D) {
                this.lungeCooldown = 95;
                Vec3 dir = target.position().subtract(this.position()).normalize().scale(0.55D);
                this.setDeltaMovement(dir.x, 0.25D, dir.z);
                this.hurtMarked = true;
                ModNetwork.sendShriekPhase2BBurst(server, ShriekPhase2BVisuals.EVENT_STALKER_LUNGE,
                        this.getX(), this.getY() + 0.6D, this.getZ(), dir.x, 0.2D, dir.z);
            }
            if (this.distanceToSqr(target) < 4.0D && this.tickCount % 20 == 0) {
                target.hurt(this.damageSources().mobAttack(this), 7.0F);
                target.addEffect(new MobEffectInstance(ModEffects.SHRIEK_EROSION.get(), 160, 0,
                        false, true, true));
            }
        }
        if (--this.devourCooldown <= 0) {
            this.devourCooldown = 150;
            tryDevour(server);
        }
    }

    private void tryDevour(ServerLevel server) {
        var echoes = server.getEntitiesOfClass(Monster.class, this.getBoundingBox().inflate(10.0D),
                e -> e != this && e.isAlive()
                        && e.getPersistentData().getBoolean("goetyarcana.shriek_echo"));
        if (echoes.isEmpty()) {
            return;
        }
        Monster echo = echoes.get(0);
        ModNetwork.sendShriekPhase2BBeam(server, ShriekPhase2BVisuals.BEAM_STALKER_HUNT,
                this.getX(), this.getY() + 0.6D, this.getZ(),
                echo.getX(), echo.getY() + echo.getBbHeight() * 0.5D, echo.getZ(), 16);
        ModNetwork.sendShriekPhase2BAction(server, this.getId(),
                ShriekPhase2BVisuals.ACTION_STALKER_DEVOUR, 18);
        ModNetwork.sendShriekPhase2BBurst(server, ShriekPhase2BVisuals.EVENT_STALKER_DEVOUR,
                echo.getX(), echo.getY() + 0.6D, echo.getZ(), 0, 1, 0);
        echo.discard();
        this.heal(this.getMaxHealth() * 0.25F);
        this.addEffect(new MobEffectInstance(ModEffects.SHRIEK_FRENZY.get(), 300, 0,
                false, true, true));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.banishTicks >= 0
                && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("shriekNightBound", this.shriekNightBound);
        tag.putInt("banishTicks", this.banishTicks);
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.shriekNightBound = tag.getBoolean("shriekNightBound");
        this.banishTicks = tag.getInt("banishTicks");
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getAmbientSound() {
        return com.goetyarcana.registry.ModSounds.SHRIEK_STALKER_LUNGE.get();
    }
}
