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

/** 提灯招魂俑：近战辅助，吸干残魂给友军回血 + 狂暴。 */
public class ShriekLanternbearerEntity extends Monster {

        private boolean shriekNightBound = false;
    private int banishTicks = -1;
    private int drainCooldown = 160;
    private int drainPendingTicks = -1;
    private Monster pendingDrainEcho;
    private boolean wardUsed = false;

    public ShriekLanternbearerEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 10;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 40.0D)
                .add(Attributes.ARMOR, 3.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.22D)
                .add(Attributes.ATTACK_DAMAGE, 5.0D)
                .add(Attributes.FOLLOW_RANGE, 32.0D);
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
            Player nearest = server.getNearestPlayer(this, 24.0D);
            if (nearest != null && !nearest.isCreative() && !nearest.isSpectator()) {
                this.setTarget(nearest);
            }
        }
        LivingEntity target = this.getTarget();
        if (target instanceof Player p && (p.isCreative() || p.isSpectator())) {
            this.setTarget(null);
            target = null;
        }
        if (target != null) {
            this.getNavigation().moveTo(target, 1.0D);
            if (this.distanceToSqr(target) < 4.0D && this.tickCount % 20 == 0) {
                target.hurt(this.damageSources().mobAttack(this), 5.0F);
            }
        }
        if (this.drainPendingTicks > 0) {
            if (--this.drainPendingTicks == 0) {
                finishDrain(server);
            }
        }
        if (--this.drainCooldown <= 0) {
            this.drainCooldown = 160;
            tryDrain(server);
        }
    }

    private void tryDrain(ServerLevel server) {
        var echoes = server.getEntitiesOfClass(Monster.class, this.getBoundingBox().inflate(16.0D),
                e -> e != this && e.isAlive()
                        && e.getPersistentData().getBoolean("goetyarcana.shriek_echo"));
        if (echoes.isEmpty()) {
            return;
        }
        Monster echo = echoes.get(0);
        ModNetwork.sendShriekPhase2BAction(server, this.getId(),
                ShriekPhase2BVisuals.ACTION_LANTERN_DRAIN, 22);
        ModNetwork.sendShriekPhase2BBeam(server, ShriekPhase2BVisuals.BEAM_LANTERN_DRAIN,
                this.getX(), this.getY() + 1.4D, this.getZ(),
                echo.getX(), echo.getY() + echo.getBbHeight() * 0.5D, echo.getZ(), 20);
        this.pendingDrainEcho = echo;
        this.drainPendingTicks = 20;
    }

    private void finishDrain(ServerLevel server) {
        if (this.pendingDrainEcho != null && this.pendingDrainEcho.isAlive()) {
            this.pendingDrainEcho.discard();
        }
        this.pendingDrainEcho = null;
        ModNetwork.sendShriekPhase2BAction(server, this.getId(),
                ShriekPhase2BVisuals.ACTION_LANTERN_PULSE, 14);
        ModNetwork.sendShriekPhase2BBurst(server, ShriekPhase2BVisuals.EVENT_LANTERN_PULSE,
                this.getX(), this.getY() + 1.2D, this.getZ(), 0, 1, 0);
        int buffed = 0;
        for (Monster ally : server.getEntitiesOfClass(Monster.class,
                this.getBoundingBox().inflate(8.0D),
                e -> e != this && e.isAlive()
                        && !e.getPersistentData().getBoolean("goetyarcana.shriek_echo"))) {
            if (buffed >= 3) {
                break;
            }
            ally.heal(6.0F);
            ally.addEffect(new MobEffectInstance(ModEffects.SHRIEK_FRENZY.get(), 200, 0,
                    false, true, true));
            buffed++;
        }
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
        return com.goetyarcana.registry.ModSounds.SHRIEK_LANTERN_CHANT.get();
    }
}
