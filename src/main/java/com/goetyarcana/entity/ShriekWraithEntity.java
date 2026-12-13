package com.goetyarcana.entity;

import com.goetyarcana.event.ShriekPhase2AVisuals;
import com.goetyarcana.event.ShriekPhase2BVisuals;
import com.goetyarcana.event.ShriekNightManager;
import com.goetyarcana.network.ModNetwork;
import com.goetyarcana.registry.ModEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 幽鸣怨灵：浮空远程，声波挂侵蚀，定期给友军补灵魂盾。 */
public class ShriekWraithEntity extends Monster {

        private boolean shriekNightBound = false;
    private int banishTicks = -1;
    private int shriekCooldown = 100;
    private int shieldCooldown = 180;
    private int actionTicks = 0;
    private boolean wardUsed = false;

    public ShriekWraithEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.xpReward = 8;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 40.0D)
                .add(Attributes.ARMOR, 2.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.26D)
                .add(Attributes.ATTACK_DAMAGE, 6.0D)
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
            Vec3 want = target.position().add(0.0D, 1.5D, 0.0D).subtract(this.position());
            if (want.lengthSqr() > 4.0D) {
                want = want.normalize().scale(0.12D);
                this.setDeltaMovement(this.getDeltaMovement().scale(0.6D).add(want));
                float wanted = (float) (net.minecraft.util.Mth.atan2(-want.x, want.z)
                        * (180.0D / Math.PI));
                this.setYRot(net.minecraft.util.Mth.rotLerp(0.25F, this.getYRot(), wanted));
                this.yBodyRot = net.minecraft.util.Mth.rotLerp(0.25F, this.yBodyRot, wanted);
                this.yHeadRot = net.minecraft.util.Mth.rotLerp(0.35F, this.yHeadRot, wanted);
            } else {
                this.setDeltaMovement(this.getDeltaMovement().scale(0.65D));
            }
            this.getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (--this.shriekCooldown == 12) {
                sendAction(server, ShriekPhase2BVisuals.ACTION_WRAITH_SHRIEK, 18);
            }
            if (this.shriekCooldown <= 0) {
                this.shriekCooldown = 100;
                shriek(server);
            }
        } else {
            this.setDeltaMovement(this.getDeltaMovement().scale(0.9D));
        }
        if (--this.shieldCooldown == 16) {
            sendAction(server, ShriekPhase2BVisuals.ACTION_WRAITH_SHIELD, 16);
        }
        if (this.shieldCooldown <= 0) {
            this.shieldCooldown = 180;
            shieldAllies(server);
        }
    }

    private void shriek(ServerLevel server) {
        var victims = server.getEntitiesOfClass(LivingEntity.class,
                this.getBoundingBox().inflate(6.0D),
                e -> e != this && !(e instanceof Monster) && e.isAlive()
                        && !(e instanceof Player p && (p.isCreative() || p.isSpectator())));
        for (LivingEntity victim : victims) {
            victim.hurt(this.damageSources().magic(), 6.0F);
            victim.addEffect(new MobEffectInstance(ModEffects.SHRIEK_EROSION.get(), 200, 0,
                    false, true, true));
            if (this.getTarget() == victim) {
                double dx = victim.getX() - this.getX();
                double dy = (victim.getY() + victim.getBbHeight() * 0.5D) - this.getEyeY();
                double dz = victim.getZ() - this.getZ();
                double len = Math.max(0.01D, Math.sqrt(dx * dx + dy * dy + dz * dz));
                ModNetwork.sendShriekPhase2BBurst(server,
                        ShriekPhase2BVisuals.EVENT_WRAITH_SHRIEK_WAVE,
                        this.getX(), this.getEyeY(), this.getZ(),
                        dx / len, dy / len, dz / len);
                ModNetwork.sendShriekPhase2BBurst(server,
                        ShriekPhase2BVisuals.EVENT_EROSION_APPLY,
                        victim.getX(), victim.getY() + victim.getBbHeight() * 0.5D, victim.getZ(),
                        0, 1, 0);
            }
        }
    }

    private void shieldAllies(ServerLevel server) {
        var allies = server.getEntitiesOfClass(Monster.class, this.getBoundingBox().inflate(12.0D),
                e -> e != this && e.isAlive()
                        && !(e instanceof ShriekWraithEntity)
                        && e.getType() != net.minecraft.world.entity.EntityType.SHULKER
                        && !e.getPersistentData().getBoolean("goetyarcana.shriek_echo"));
        int given = 0;
        for (Monster ally : allies) {
            if (given >= 2) {
                break;
            }
            var data = ally.getPersistentData();
            if (data.getFloat("goetyarcana.shriek_shield") > 0.0F) {
                continue;
            }
            float shield = (float) (ally.getMaxHealth() * 0.30D);
            data.putFloat("goetyarcana.shriek_shield", shield);
            data.putFloat("goetyarcana.shriek_shield_max", shield);
            given++;
            ModNetwork.sendShriekPhase2BBeam(server, ShriekPhase2BVisuals.BEAM_WRAITH_SHIELD,
                    this.getX(), this.getY() + 1.2D, this.getZ(),
                    ally.getX(), ally.getY() + ally.getBbHeight() * 0.5D, ally.getZ(), 14);
        }
    }

    private void sendAction(ServerLevel server, int action, int ticks) {
        ModNetwork.sendShriekPhase2BAction(server, this.getId(), action, ticks);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.banishTicks >= 0
                && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && this.level() instanceof ServerLevel server) {
            ModNetwork.sendShriekPhase2BBurst(server, ShriekPhase2BVisuals.EVENT_WRAITH_HURT,
                    this.getX(), this.getY() + 1.0D, this.getZ(), 0, 1, 0);
        }
        return hurt;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return com.goetyarcana.registry.ModSounds.SHRIEK_WRAITH_HURT.get();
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
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }
}
