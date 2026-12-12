package com.goetyarcana.entity;

import com.goetyarcana.event.ShriekPhase2BVisuals;
import com.goetyarcana.event.ShriekNightManager;
import com.goetyarcana.event.ShriekPhase3Visuals;
import com.goetyarcana.registry.ModItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 尖啸之夜限定精英：尖啸拼骸（V2 智能 AI）。 */
public class ShriekAmalgamEntity extends Monster {

    private static final int ACTION_NONE = 0;
    private static final int ACTION_CLAW = 1;
    private static final int ACTION_BITE = 2;
    private static final int ACTION_SLAM = 3;
    private static final int ACTION_SCREAM = 4;
    private static final int ACTION_CORE = 5;
    private static final int ACTION_STAGGER = 6;

    private int introTicks = 60;
    private boolean introAnnounced = false;
    private int action = ACTION_NONE;
    private int actionTick = 0;
    private int actionDuration = 0;
    private int globalCooldown = 40;
    private int coreCooldown = 220;
    private boolean coreCharging = false;
    private int coreChargeTicks = 0;
    private int staggerTicks = 0;
    private boolean bound = false;
    private int banishTicks = -1;
    private int lineage = ShriekPhase3Visuals.LINEAGE_NONE;

    public ShriekAmalgamEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 150;
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 260.0D)
                .add(Attributes.ARMOR, 14.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 9.0D)
                .add(Attributes.ATTACK_DAMAGE, 14.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.27D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.FOLLOW_RANGE, 64.0D);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        tickNightLifecycle(server);
        if (this.banishTicks >= 0) {
            return;
        }
        if (this.introTicks > 0) {
            tickIntro(server);
            return;
        }
        if (this.staggerTicks > 0) {
            this.staggerTicks--;
            this.setDeltaMovement(0.0D, this.getDeltaMovement().y, 0.0D);
            this.getNavigation().stop();
            if (this.staggerTicks == 0) {
                this.action = ACTION_NONE;
            }
            return;
        }
        if (this.coreCharging) {
            tickCoreCharge(server);
            return;
        }
        if (this.action != ACTION_NONE) {
            tickAction(server);
            return;
        }
        if (this.globalCooldown > 0) {
            this.globalCooldown--;
        }
        if (this.tickCount % 10 == 0) {
            ShriekPhase3Visuals.updateBossBannerEx(this.getId(),
                    this.getHealth() / this.getMaxHealth(), 0.0F, this.lineage,
                    false, false, false, 40);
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
        double dist = Math.sqrt(this.distanceToSqr(target));
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);
        if (dist > 4.5D) {
            this.getNavigation().moveTo(target, 1.0D);
        } else {
            this.getNavigation().stop();
        }
        if (this.globalCooldown > 0) {
            return;
        }
        if (this.coreCooldown <= 0 && dist <= 10.0D) {
            this.coreCooldown = 220;
            startCoreCharge(server);
            return;
        }
        if (dist <= 4.5D) {
            startAction(server, this.random.nextBoolean() ? ACTION_CLAW : ACTION_BITE, 8);
        } else if (dist <= 10.0D) {
            startAction(server, ACTION_SLAM, 12);
        } else {
            startAction(server, ACTION_SCREAM, 10);
        }
    }

    private void tickNightLifecycle(ServerLevel server) {
        if (ShriekNightManager.isActive(server)) {
            this.bound = true;
        } else if (this.bound && this.banishTicks < 0) {
            this.banishTicks = 60;
            this.setTarget(null);
            this.getNavigation().stop();
            ShriekPhase2BVisuals.triggerMobAction(this.getId(),
                    ShriekPhase2BVisuals.ACTION_BANISH_DISSOLVE, 40);
            ShriekPhase3Visuals.clearBossBanner(this.getId());
            return;
        }
        if (this.banishTicks >= 0) {
            this.setTarget(null);
            this.getNavigation().stop();
            this.setDeltaMovement(Vec3.ZERO);
            if (--this.banishTicks <= 0) {
                this.discard();
            }
        }
    }

    private void tickIntro(ServerLevel server) {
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
            ShriekPhase3Visuals.updateBossBannerEx(this.getId(), 1.0F, 0.0F,
                    this.lineage, false, false, true, 60);
        }
    }

    private void startAction(ServerLevel server, int type, int duration) {
        this.action = type;
        this.actionTick = 0;
        this.actionDuration = duration;
        this.coreCharging = false;
        int visuals = switch (type) {
            case ACTION_CLAW -> ShriekPhase3Visuals.ACTION_AMALGAM_CLAW_CLEAVE;
            case ACTION_BITE -> ShriekPhase3Visuals.ACTION_AMALGAM_SUBHEAD_BITE;
            case ACTION_SLAM -> ShriekPhase3Visuals.ACTION_AMALGAM_LANTERN_SLAM;
            default -> ShriekPhase3Visuals.ACTION_AMALGAM_VOID_SCREAM;
        };
        ShriekPhase3Visuals.triggerAmalgamAction(this.getId(), visuals, duration + 10);
        if (type == ACTION_SLAM && this.getTarget() != null) {
            Vec3 dir = this.getTarget().position().subtract(this.position()).normalize().scale(0.45D);
            this.push(dir.x, 0.15D, dir.z);
            this.hurtMarked = true;
        }
    }

    private void tickAction(ServerLevel server) {
        this.actionTick++;
        this.getNavigation().stop();
        LivingEntity target = this.getTarget();
        if (target != null) {
            this.getLookControl().setLookAt(target, 40.0F, 40.0F);
        }
        if (this.actionTick < this.actionDuration) {
            return;
        }
        if (target != null && target.isAlive()) {
            double dist = Math.sqrt(this.distanceToSqr(target));
            switch (this.action) {
                case ACTION_CLAW -> {
                    if (dist <= 5.5D) {
                        target.hurt(this.damageSources().mobAttack(this), 12.0F);
                        target.knockback(0.8D, this.getX() - target.getX(), this.getZ() - target.getZ());
                    }
                }
                case ACTION_BITE -> {
                    if (dist <= 5.0D) {
                        target.hurt(this.damageSources().mobAttack(this), 9.0F);
                        target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                com.goetyarcana.registry.ModEffects.SHRIEK_EROSION.get(), 200, 0,
                                false, true, true));
                        this.heal(4.0F);
                    }
                }
                case ACTION_SLAM -> {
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
                case ACTION_SCREAM -> {
                    Vec3 from = this.getEyePosition();
                    Vec3 dir = target.getBoundingBox().getCenter().subtract(from).normalize();
                    for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class,
                            this.getBoundingBox().inflate(24.0D),
                            e -> e != this && !(e instanceof Monster) && e.isAlive())) {
                        Vec3 to = victim.getBoundingBox().getCenter().subtract(from);
                        if (to.length() <= 24.0D && to.normalize().dot(dir) > 0.94D) {
                            victim.hurt(this.damageSources().magic(), 7.0F);
                        }
                    }
                }
                default -> {
                }
            }
        }
        this.action = ACTION_NONE;
        this.globalCooldown = Math.max(20, this.random.nextInt(30) + 20);
        if (this.coreCooldown > 0) {
            this.coreCooldown--;
        }
    }

    private void startCoreCharge(ServerLevel server) {
        this.coreCharging = true;
        this.coreChargeTicks = 30;
        ShriekPhase3Visuals.triggerAmalgamAction(this.getId(),
                ShriekPhase3Visuals.ACTION_AMALGAM_CORE_BURST, 40);
        ShriekPhase3Visuals.updateBossBannerEx(this.getId(),
                this.getHealth() / this.getMaxHealth(), 0.0F, this.lineage,
                true, true, false, 40);
    }

    private void tickCoreCharge(ServerLevel server) {
        this.setDeltaMovement(0.0D, this.getDeltaMovement().y, 0.0D);
        this.getNavigation().stop();
        this.coreChargeTicks--;
        if (this.coreChargeTicks > 0) {
            return;
        }
        this.coreCharging = false;
        for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class,
                this.getBoundingBox().inflate(8.0D),
                e -> e != this && !(e instanceof Monster) && e.isAlive())) {
            victim.hurt(this.damageSources().magic(), 12.0F);
        }
        this.globalCooldown = 40;
        ShriekPhase3Visuals.updateBossBannerEx(this.getId(),
                this.getHealth() / this.getMaxHealth(), 0.0F, this.lineage,
                false, false, false, 40);
    }

    /** 骸啸裂颚臂炮命中：蓄力核心时直接打断。 */
    public void onCannonHit() {
        if (this.coreCharging && this.level() instanceof ServerLevel server) {
            stagger(server);
        }
    }

    private void stagger(ServerLevel server) {
        this.coreCharging = false;
        this.staggerTicks = 35;
        this.setInvulnerable(false);
        ShriekPhase3Visuals.triggerAmalgamAction(this.getId(),
                ShriekPhase3Visuals.ACTION_AMALGAM_CORE_STAGGER, 35);
        ShriekPhase3Visuals.updateBossBannerEx(this.getId(),
                this.getHealth() / this.getMaxHealth(), 0.0F, this.lineage,
                true, false, false, 40);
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
        boolean wraith = false;
        boolean lantern = false;
        boolean stalker = false;
        for (Mob victim : victims) {
            if (i >= 3) {
                break;
            }
            if (victim instanceof ShriekWraithEntity) {
                wraith = true;
            } else if (victim instanceof ShriekLanternbearerEntity) {
                lantern = true;
            } else {
                stalker = true;
            }
            sx[i] = victim.getX();
            sy[i] = victim.getY();
            sz[i] = victim.getZ();
            has[i] = true;
            victim.discard();
            i++;
        }
        if (wraith && lantern && stalker) {
            this.lineage = ShriekPhase3Visuals.LINEAGE_TRINITY;
        } else if (wraith) {
            this.lineage = ShriekPhase3Visuals.LINEAGE_WRAITH;
        } else if (lantern) {
            this.lineage = ShriekPhase3Visuals.LINEAGE_LANTERN;
        } else if (stalker) {
            this.lineage = ShriekPhase3Visuals.LINEAGE_STALKER;
        }
        ShriekPhase3Visuals.triggerAmalgamIntroSacrifice(this.getId(),
                this.getX(), this.getY(), this.getZ(), 60,
                sx[0], sy[0], sz[0], has[0],
                sx[1], sy[1], sz[1], has[1],
                sx[2], sy[2], sz[2], has[2]);
        ShriekPhase3Visuals.updateBossBannerEx(this.getId(), 1.0F, 0.0F, this.lineage,
                false, false, true, 90);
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
        if (!source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            amount = Math.min(amount, this.getMaxHealth() * 0.18F);
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && this.coreCharging) {
            if (amount >= 20.0F || source.getDirectEntity() instanceof com.goetyarcana.entity.RiftStalkerEntity) {
                if (this.level() instanceof ServerLevel server) {
                    stagger(server);
                }
            }
        }
        return hurt;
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
        tag.putInt("lineage", this.lineage);
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.bound = tag.getBoolean("bound");
        this.banishTicks = tag.getInt("banishTicks");
        this.lineage = tag.getInt("lineage");
        this.introTicks = 0;
    }
}
