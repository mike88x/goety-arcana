package com.goetyarcana.entity;

import com.goetyarcana.event.ShriekPhase2BVisuals;
import com.goetyarcana.event.ShriekNightManager;
import com.goetyarcana.event.ShriekPhase3Visuals;
import com.goetyarcana.registry.ModItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 尖啸之夜限定精英：尖啸拼骸。开场献祭 3 只小怪拼装，四套技能，天亮无敌消散。 */
public class ShriekAmalgamEntity extends Monster {

    private int introTicks = 60;
    private int clawCooldown = 80;
    private int slamCooldown = 140;
    private int coreCooldown = 200;
    private int biteCooldown = 120;
    private boolean bound = false;
    private int banishTicks = -1;
    private boolean introAnnounced = false;

    public ShriekAmalgamEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 120;
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 220.0D)
                .add(Attributes.ARMOR, 12.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 8.0D)
                .add(Attributes.ATTACK_DAMAGE, 13.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.23D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.9D)
                .add(Attributes.FOLLOW_RANGE, 48.0D);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        if (ShriekNightManager.isActive(server)) {
            this.bound = true;
        } else if (this.bound && this.banishTicks < 0) {
            this.banishTicks = 60;
            this.setTarget(null);
            this.getNavigation().stop();
            ShriekPhase2BVisuals.triggerMobAction(this.getId(),
                    ShriekPhase2BVisuals.ACTION_BANISH_DISSOLVE, 40);
            ShriekPhase3Visuals.clearBossBanner(this.getId());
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

        if (this.introTicks > 0) {
            this.setDeltaMovement(Vec3.ZERO);
            this.getNavigation().stop();
            this.setInvulnerable(true);
            if (!this.introAnnounced) {
                this.introAnnounced = true;
                sacrificeNearby(server);
            }
            this.introTicks--;
            if (this.introTicks == 0) {
                this.setInvulnerable(false);
            }
            ShriekPhase3Visuals.updateBossBanner(this.getId(),
                    this.getHealth() / this.getMaxHealth(), 0.0F, true, 40);
            return;
        }

        if (this.tickCount % 10 == 0) {
            ShriekPhase3Visuals.updateBossBanner(this.getId(),
                    this.getHealth() / this.getMaxHealth(), 0.0F, false, 30);
        }

        if (this.tickCount % 20 == 0) {
            Player nearest = server.getNearestPlayer(this, 48.0D);
            if (nearest != null && !nearest.isCreative() && !nearest.isSpectator()) {
                this.setTarget(nearest);
            }
        }
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()) {
            this.getNavigation().stop();
            return;
        }
        this.getNavigation().moveTo(target, 1.0D);
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);

        if (this.distanceToSqr(target) < 12.0D) {
            if (--this.clawCooldown <= 0) {
                this.clawCooldown = 80;
                ShriekPhase3Visuals.triggerAmalgamAction(this.getId(),
                        ShriekPhase3Visuals.ACTION_AMALGAM_CLAW_CLEAVE, 18);
                target.hurt(this.damageSources().mobAttack(this), 13.0F);
                target.knockback(0.8D, this.getX() - target.getX(), this.getZ() - target.getZ());
            }
            if (--this.biteCooldown <= 0) {
                this.biteCooldown = 120;
                ShriekPhase3Visuals.triggerAmalgamAction(this.getId(),
                        ShriekPhase3Visuals.ACTION_AMALGAM_SUBHEAD_BITE, 16);
                target.hurt(this.damageSources().mobAttack(this), 9.0F);
            }
        }
        if (--this.slamCooldown <= 0) {
            this.slamCooldown = 140;
            ShriekPhase3Visuals.triggerAmalgamAction(this.getId(),
                    ShriekPhase3Visuals.ACTION_AMALGAM_LANTERN_SLAM, 20);
            server.playSound(null, this.blockPosition(),
                    com.goetyarcana.registry.ModSounds.SHRIEK_AMALGAM_SLAM.get(),
                    net.minecraft.sounds.SoundSource.HOSTILE, 1.2F, 0.8F);
            for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class,
                    this.getBoundingBox().inflate(5.0D),
                    e -> e != this && !(e instanceof Monster) && e.isAlive())) {
                victim.hurt(this.damageSources().mobAttack(this), 8.0F);
                victim.push(0.0D, 0.45D, 0.0D);
                victim.hurtMarked = true;
            }
        }
        if (--this.coreCooldown <= 0) {
            this.coreCooldown = 200;
            ShriekPhase3Visuals.triggerAmalgamAction(this.getId(),
                    ShriekPhase3Visuals.ACTION_AMALGAM_CORE_BURST, 26);
            for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class,
                    this.getBoundingBox().inflate(8.0D),
                    e -> e != this && !(e instanceof Monster) && e.isAlive())) {
                victim.hurt(this.damageSources().magic(), 10.0F);
            }
        }
    }

    private void sacrificeNearby(ServerLevel server) {
        var victims = server.getEntitiesOfClass(Mob.class, this.getBoundingBox().inflate(12.0D),
                e -> e != this && e.isAlive()
                        && (e instanceof ShriekWraithEntity
                        || e instanceof ShriekLanternbearerEntity
                        || e instanceof RiftStalkerEntity));
        double[] sx = new double[3];
        double[] sy = new double[3];
        double[] sz = new double[3];
        boolean[] has = new boolean[3];
        int i = 0;
        for (Mob victim : victims) {
            if (i >= 3) {
                break;
            }
            sx[i] = victim.getX();
            sy[i] = victim.getY();
            sz[i] = victim.getZ();
            has[i] = true;
            victim.discard();
            i++;
        }
        ShriekPhase3Visuals.triggerAmalgamIntroSacrifice(this.getId(),
                this.getX(), this.getY(), this.getZ(), 60,
                sx[0], sy[0], sz[0], has[0],
                sx[1], sy[1], sz[1], has[1],
                sx[2], sy[2], sz[2], has[2]);
        ShriekPhase3Visuals.updateBossBanner(this.getId(), 1.0F, 0.0F, true, 90);
        server.playSound(null, this.blockPosition(),
                com.goetyarcana.registry.ModSounds.SHRIEK_AMALGAM_INTRO.get(),
                net.minecraft.sounds.SoundSource.HOSTILE, 1.4F, 0.8F);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.banishTicks >= 0
                && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        if (this.introTicks > 0) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        this.spawnAtLocation(new ItemStack(ModItems.AMALGAM_HEART.get()));
    }

    @Override
    public void die(DamageSource source) {
        ShriekPhase3Visuals.clearBossBanner(this.getId());
        if (this.level() instanceof ServerLevel server) {
            server.playSound(null, this.blockPosition(),
                    com.goetyarcana.registry.ModSounds.SHRIEK_AMALGAM_DEATH.get(),
                    net.minecraft.sounds.SoundSource.HOSTILE, 1.4F, 0.85F);
        }
        super.die(source);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return com.goetyarcana.registry.ModSounds.SHRIEK_AMALGAM_HURT.get();
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("bound", this.bound);
        tag.putInt("banishTicks", this.banishTicks);
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.bound = tag.getBoolean("bound");
        this.banishTicks = tag.getInt("banishTicks");
        this.introTicks = 0;
    }
}
