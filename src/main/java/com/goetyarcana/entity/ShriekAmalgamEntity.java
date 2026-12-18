package com.goetyarcana.entity;

import com.goetyarcana.event.ShriekNightManager;
import com.goetyarcana.event.ShriekPhase2BVisuals;
import com.goetyarcana.event.ShriekPhase3Visuals;
import com.goetyarcana.registry.ModEffects;
import com.goetyarcana.registry.ModEntities;
import com.goetyarcana.registry.ModItems;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 尖啸之夜限定精英：尖啸拼骸（V19 服务端重做）。 */
public class ShriekAmalgamEntity extends Monster {

    public static final String PHANTOM_TAG = "goetyarcana.amalgam_phantom";

    private static final int A_NONE = 0;
    private static final int A_CLAW = 1;
    private static final int A_BITE = 2;
    private static final int A_GRAB = 3;
    private static final int A_SUMMON = 4;
    private static final int A_SCREAM = 5;
    private static final int A_CORE = 6;
    private static final int A_LASER = 7;
    private static final int A_STAGGER = 8;
    private static final int A_EVADE = 9;
    private static final int A_AMBUSH = 10;

    private float lock66() {
        return this.getMaxHealth() * 0.66F;
    }

    private float lock33() {
        return this.getMaxHealth() * 0.33F;
    }
    private static final int LOCK_TICKS = 140;

    private int introTicks = 60;
    private boolean deathHandled = false;
    private int deathAnimTicks = 0;
    private boolean introAnnounced = false;
    private boolean bound = false;
    private int banishTicks = -1;
    private int lineage = ShriekPhase3Visuals.LINEAGE_NONE;
    private float tierScale = 1.0F;

    private boolean locked66 = false;
    private boolean locked33 = false;
    private int invulnTicks = 0;
    private boolean phaseSummoned = false;
    private boolean wasLock66 = false;

    private int action = A_NONE;
    private int actionTick = 0;
    private int actionDuration = 0;
    private int globalCooldown = 40;
    private int coreCooldown = 220;
    private boolean coreCharging = false;
    private int coreChargeTicks = 0;
    private boolean laserCharging = false;
    private int laserTicks = 0;
    private int laserSweepTicks = 0;
    private Vec3 laserDir = Vec3.ZERO;
    private int staggerTicks = 0;
    private int evadeCooldown = 0;
    private int ambushCooldown = 120;
    private Vec3 ambushTarget = null;
    private int ambushWindup = 0;
    private final Map<UUID, Integer> phantoms = new HashMap<>();
    private final List<UUID> phantomOrder = new ArrayList<>();

    public ShriekAmalgamEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 200;
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 288.0D)
                .add(Attributes.ARMOR, 14.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 9.0D)
                .add(Attributes.ATTACK_DAMAGE, 14.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.27D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.FOLLOW_RANGE, 64.0D);
    }

    private float dmg(float base) {
        float scale = switch (this.level() instanceof ServerLevel sl
                ? ShriekNightManager.getDifficultyTier(sl) : 2) {
            case 1 -> 0.80F;
            case 3 -> 1.15F;
            default -> 1.00F;
        };
        return base * scale * this.tierScale;
    }

    /** Ⅱ 阶温和版：216 HP / 0.78× 伤害。 */
    public void applyTier(int tier) {
        if (tier <= 2) {
            this.tierScale = 0.78F;
            var hp = this.getAttribute(Attributes.MAX_HEALTH);
            if (hp != null) {
                hp.setBaseValue(216.0D);
                this.setHealth(216.0F);
            }
        }
    }

    private boolean isShriekAlly(Entity e) {
        if (e == this) {
            return true;
        }
        if (e.getPersistentData().getBoolean(PHANTOM_TAG)
                || e.getPersistentData().getBoolean("goetyarcana.shriek_echo")) {
            return true;
        }
        return e instanceof ShriekWraithEntity
                || e instanceof ShriekLanternbearerEntity
                || e instanceof RiftStalkerEntity;
    }

    private static boolean isIgnoredPlayer(Entity e) {
        return e instanceof Player p && (p.isCreative() || p.isSpectator());
    }

    @Override
    public void aiStep() {
        if (this.isDeadOrDying()) {
            return;
        }
        super.aiStep();
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        tickPhantoms(server);
        tickNightLifecycle(server);
        if (this.banishTicks >= 0) {
            return;
        }
        if (this.tickCount % 10 == 0
                && this.invulnTicks <= 0
                && !this.coreCharging
                && !this.laserCharging
                && this.laserSweepTicks <= 0) {
            banner(false, false);
        }
        if (this.introTicks > 0) {
            tickIntro(server);
            return;
        }
        if (this.invulnTicks > 0) {
            tickPhaseLock(server);
            return;
        }
        if (this.staggerTicks > 0) {
            this.staggerTicks--;
            this.setDeltaMovement(0.0D, this.getDeltaMovement().y, 0.0D);
            this.getNavigation().stop();
            if (this.staggerTicks == 0) {
                this.action = A_NONE;
            }
            return;
        }
        if (this.coreCharging) {
            tickCoreCharge(server);
            return;
        }
        if (this.laserCharging || this.laserSweepTicks > 0) {
            tickLaser(server);
            return;
        }
        if (this.ambushWindup > 0) {
            tickAmbush(server);
            return;
        }
        if (this.action != A_NONE) {
            tickAction(server);
            return;
        }
        if (this.evadeCooldown > 0) {
            this.evadeCooldown--;
        }
        if (this.ambushCooldown > 0) {
            this.ambushCooldown--;
        }
        if (this.globalCooldown > 0) {
            this.globalCooldown--;
        }
        if (this.coreCooldown > 0) {
            this.coreCooldown--;
        }
        if (this.tickCount % 10 == 0) {
            banner(false, false);
        }
        if (this.tickCount % 20 == 0) {
            pickTarget(server);
        }
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive() || isIgnoredPlayer(target)) {
            if (target != null && isIgnoredPlayer(target)) {
                this.setTarget(null);
            }
            this.getNavigation().stop();
            return;
        }
        double dist = Math.sqrt(this.distanceToSqr(target));
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);
        if (dist <= 4.5D) {
            this.getNavigation().stop();
        } else {
            this.getNavigation().moveTo(target, 1.0D);
        }
        if (this.globalCooldown > 0) {
            return;
        }
        if (this.coreCooldown <= 0 && dist <= 10.0D) {
            this.coreCooldown = 220;
            if (this.getHealth() <= lock33()) {
                startLaser(server);
            } else {
                startCoreCharge(server);
            }
            return;
        }
        if (dist > 16.0D && this.ambushCooldown <= 0) {
            this.ambushCooldown = 200;
            startAmbush(server, target);
            return;
        }
        if (dist <= 4.5D) {
            startAction(server, this.random.nextBoolean() ? A_CLAW : A_BITE, 8);
        } else if (dist <= 9.5D) {
            startAction(server, A_GRAB, 10);
        } else if (dist <= 12.0D) {
            startAction(server, A_GRAB, 10);
        } else if (dist > 8.5D) {
            startAction(server, A_SCREAM, 10);
        } else {
            startAction(server, A_GRAB, 10);
        }
        if (this.random.nextFloat() < 0.10F) {
            startAction(server, A_SUMMON, 12);
        }
    }

    private boolean isCreeperTaunter(LivingEntity e) {
        if (e == null || !e.isAlive()) {
            return false;
        }
        return e instanceof VoidCreeperServant || e instanceof EnchantedVoidCreeperServant;
    }

    private void pickTarget(ServerLevel server) {
        LivingEntity current = this.getTarget();
        if (isCreeperTaunter(current) && this.distanceToSqr(current) <= 40.0D * 40.0D) {
            return;
        }
        Player nearestPlayer = null;
        double bestPlayerDist = Double.MAX_VALUE;
        for (Player p : server.getEntitiesOfClass(Player.class,
                this.getBoundingBox().inflate(48.0D),
                p -> p.isAlive() && !p.isCreative() && !p.isSpectator())) {
            double d = this.distanceToSqr(p);
            if (d < bestPlayerDist) {
                bestPlayerDist = d;
                nearestPlayer = p;
            }
        }
        if (nearestPlayer != null) {
            this.setTarget(nearestPlayer);
            return;
        }
        if (current != null && current.isAlive() && !isShriekAlly(current)
                && !(current instanceof Player cp && (cp.isCreative() || cp.isSpectator()))) {
            return;
        }
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : server.getEntitiesOfClass(LivingEntity.class,
                this.getBoundingBox().inflate(32.0D),
                e -> e.isAlive() && !isShriekAlly(e) && !e.isSpectator()
                        && !(e instanceof ShriekAmalgamEntity)
                        && !(e instanceof Player))) {
            if (isCreeperTaunter(e)) {
                this.setTarget(e);
                return;
            }
            double d = this.distanceToSqr(e);
            if (d < bestDist) {
                bestDist = d;
                best = e;
            }
        }
        if (best != null) {
            this.setTarget(best);
        } else if (isIgnoredPlayer(current)) {
            this.setTarget(null);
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
            banner(false, false);
        }
    }

    // ------------------------------------------------------------ 阶段锁血

    private void triggerPhaseLock(ServerLevel server, boolean below) {
        this.invulnTicks = LOCK_TICKS;
        this.phaseSummoned = false;
        this.wasLock66 = !below;
        if (!below) {
            this.locked66 = true;
        } else {
            this.locked33 = true;
        }
        this.action = A_NONE;
        this.coreCharging = false;
        this.laserCharging = false;
        this.laserSweepTicks = 0;
        this.setInvulnerable(true);
        this.setDeltaMovement(Vec3.ZERO);
        this.getNavigation().stop();
        ShriekPhase3Visuals.triggerAmalgamAction(this.getId(),
                ShriekPhase3Visuals.ACTION_AMALGAM_PHASE_LOCK, LOCK_TICKS);
        server.playSound(null, this.blockPosition(), ModSounds.SHRIEK_AMALGAM_SLAM.get(),
                SoundSource.HOSTILE, 1.3F, 0.7F);
    }

    private void tickPhaseLock(ServerLevel server) {
        this.setDeltaMovement(Vec3.ZERO);
        this.getNavigation().stop();
        this.getLookControl().setLookAt(
                this.getTarget() != null ? this.getTarget() : this, 20.0F, 20.0F);
        this.invulnTicks--;
        if (this.invulnTicks == LOCK_TICKS - 40 && !this.phaseSummoned) {
            this.phaseSummoned = true;
            summonPhantoms(server, this.wasLock66 ? 2 : 3);
        }
        banner(true, false);
        if (this.invulnTicks <= 0) {
            this.setInvulnerable(false);
            this.banner(false, false);
        }
    }

    // ------------------------------------------------------------ 分身召唤

    private void summonPhantoms(ServerLevel server, int count) {
        LivingEntity target = this.getTarget();
        int summons = count;
        if (this.lineage == ShriekPhase3Visuals.LINEAGE_TRINITY
                || this.lineage == ShriekPhase3Visuals.LINEAGE_LANTERN) {
            summons++;
        }
        for (int i = 0; i < summons; i++) {
            EntityType<?> type = pickPhantomType();
            Entity created = type.create(server);
            if (!(created instanceof Mob mob)) {
                continue;
            }
            double ox = (this.random.nextDouble() - 0.5D) * 6.0D;
            double oz = (this.random.nextDouble() - 0.5D) * 6.0D;
            mob.moveTo(this.getX() + ox, this.getY(), this.getZ() + oz,
                    this.random.nextFloat() * 360.0F, 0.0F);
            mob.getPersistentData().putBoolean(PHANTOM_TAG, true);
            mob.setInvulnerable(true);
            mob.setPersistenceRequired();
            if (target != null) {
                mob.setTarget(target);
            }
            server.addFreshEntity(mob);
            this.phantoms.put(mob.getUUID(), 120);
            this.phantomOrder.add(mob.getUUID());
        }
    }

    private EntityType<?> pickPhantomType() {
        int r = this.random.nextInt(100);
        if (this.lineage == ShriekPhase3Visuals.LINEAGE_WRAITH) {
            return r < 55 ? ModEntities.SHRIEK_WRAITH.get() : ModEntities.RIFT_STALKER.get();
        }
        if (this.lineage == ShriekPhase3Visuals.LINEAGE_LANTERN) {
            return r < 45 ? ModEntities.SHRIEK_LANTERNBEARER.get()
                    : ModEntities.SHRIEK_WRAITH.get();
        }
        if (this.lineage == ShriekPhase3Visuals.LINEAGE_STALKER) {
            return r < 55 ? ModEntities.RIFT_STALKER.get() : ModEntities.SHRIEK_WRAITH.get();
        }
        return r < 34 ? ModEntities.SHRIEK_WRAITH.get()
                : r < 67 ? ModEntities.SHRIEK_LANTERNBEARER.get()
                : ModEntities.RIFT_STALKER.get();
    }

    private void tickPhantoms(ServerLevel server) {
        if (this.phantoms.isEmpty()) {
            return;
        }
        int target = 0;
        if (this.getTarget() != null && this.getTarget().isAlive()) {
            target = this.getTarget().getId();
        }
        this.phantomOrder.removeIf(uuid -> {
            Integer left = this.phantoms.get(uuid);
            if (left == null) {
                return true;
            }
            Entity e = server.getEntity(uuid);
            if (e == null || !e.isAlive()) {
                this.phantoms.remove(uuid);
                return true;
            }
            if (left <= 0) {
                e.discard();
                this.phantoms.remove(uuid);
                return true;
            }
            if (e instanceof Mob mob && this.getTarget() != null) {
                mob.setTarget(this.getTarget());
            }
            this.phantoms.put(uuid, left - 1);
            return false;
        });
    }

    // ------------------------------------------------------------ 技能

    private void startAction(ServerLevel server, int type, int duration) {
        this.action = type;
        this.actionTick = 0;
        this.actionDuration = duration;
        int visuals = switch (type) {
            case A_CLAW -> ShriekPhase3Visuals.ACTION_AMALGAM_CLAW_CLEAVE;
            case A_BITE -> ShriekPhase3Visuals.ACTION_AMALGAM_SUBHEAD_BITE;
            case A_GRAB -> ShriekPhase3Visuals.ACTION_AMALGAM_CLAW_GRAB;
            case A_SUMMON -> ShriekPhase3Visuals.ACTION_AMALGAM_LANTERN_SUMMON;
            default -> ShriekPhase3Visuals.ACTION_AMALGAM_VOID_SCREAM;
        };
        ShriekPhase3Visuals.triggerAmalgamAction(this.getId(), visuals, duration + 10);
        if (type == A_GRAB && this.getTarget() != null) {
            Vec3 dir = this.getTarget().position().subtract(this.position()).normalize().scale(0.35D);
            this.push(dir.x, 0.1D, dir.z);
            this.hurtMarked = true;
        }
    }

    private void tickAction(ServerLevel server) {
        this.actionTick++;
        this.getNavigation().stop();
        LivingEntity target = this.getTarget();
        if (isIgnoredPlayer(target)) {
            this.setTarget(null);
            target = null;
        }
        if (target != null) {
            this.getLookControl().setLookAt(target, 40.0F, 40.0F);
        }
        if (this.actionTick < this.actionDuration) {
            return;
        }
        if (target != null && target.isAlive()) {
            double dist = Math.sqrt(this.distanceToSqr(target));
            switch (this.action) {
                case A_CLAW -> {
                    if (dist <= 5.5D) {
                        target.hurt(this.damageSources().mobAttack(this), dmg(12.0F));
                        target.knockback(0.8D, this.getX() - target.getX(),
                                this.getZ() - target.getZ());
                    }
                }
                case A_BITE -> {
                    if (dist <= 5.0D) {
                        target.hurt(this.damageSources().mobAttack(this), dmg(9.0F));
                        target.addEffect(new MobEffectInstance(ModEffects.SHRIEK_EROSION.get(),
                                200, 0, false, true, true));
                        this.heal(4.0F);
                    }
                }
                case A_GRAB -> {
                    double reach = this.lineage == ShriekPhase3Visuals.LINEAGE_STALKER ? 14.0D : 12.0D;
                    if (dist <= reach) {
                        Vec3 pull = this.position().subtract(target.position()).normalize().scale(0.9D);
                        target.setDeltaMovement(pull.x, 0.35D, pull.z);
                        target.hurtMarked = true;
                        target.hurt(this.damageSources().mobAttack(this), dmg(11.0F));
                        target.invulnerableTime = 0;
                        target.hurt(this.damageSources().mobAttack(this), dmg(5.0F));
                    }
                }
                case A_SUMMON -> summonPhantoms(server, 2);
                case A_SCREAM -> {
                    Vec3 from = this.getEyePosition();
                    Vec3 dir = target.getBoundingBox().getCenter().subtract(from).normalize();
                    for (int wave = 0; wave < 3; wave++) {
                        for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class,
                                this.getBoundingBox().inflate(20.0D),
                                e -> e.isAlive() && !isShriekAlly(e) && !isIgnoredPlayer(e))) {
                            Vec3 to = victim.getBoundingBox().getCenter().subtract(from);
                            if (to.length() <= 20.0D && to.normalize().dot(dir) > 0.90D) {
                                victim.hurt(this.damageSources().magic(), dmg(6.0F));
                            }
                        }
                    }
                }
                default -> {
                }
            }
        }
        this.action = A_NONE;
        this.globalCooldown = Math.max(16, this.random.nextInt(24) + 16);
    }

    private void startCoreCharge(ServerLevel server) {
        this.coreCharging = true;
        this.coreChargeTicks = 30;
        ShriekPhase3Visuals.triggerAmalgamAction(this.getId(),
                ShriekPhase3Visuals.ACTION_AMALGAM_CORE_BURST, 40);
        this.banner(false, true);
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
                this.getBoundingBox().inflate(8.0D), e -> e.isAlive() && !isShriekAlly(e) && !isIgnoredPlayer(e))) {
            victim.hurt(this.damageSources().magic(), dmg(12.0F));
        }
        this.globalCooldown = 40;
        this.banner(false, false);
    }

    private void startLaser(ServerLevel server) {
        this.laserCharging = true;
        this.laserTicks = 22;
        ShriekPhase3Visuals.triggerAmalgamAction(this.getId(),
                ShriekPhase3Visuals.ACTION_AMALGAM_CORE_LASER, 90);
        this.banner(false, true);
    }

    private void tickLaser(ServerLevel server) {
        if (this.laserCharging) {
            this.setDeltaMovement(0.0D, this.getDeltaMovement().y, 0.0D);
            this.getNavigation().stop();
            this.laserTicks--;
            if (this.laserTicks <= 0) {
                this.laserCharging = false;
                this.laserSweepTicks = 60;
                LivingEntity t = this.getTarget();
                this.laserDir = t != null
                        ? t.getBoundingBox().getCenter().subtract(this.getEyePosition()).normalize()
                        : this.getLookAngle();
            }
            return;
        }
        this.laserSweepTicks--;
        LivingEntity t = this.getTarget();
        if (t != null) {
            Vec3 want = t.getBoundingBox().getCenter().subtract(this.getEyePosition()).normalize();
            this.laserDir = this.laserDir.add(want.subtract(this.laserDir).scale(0.06D)).normalize();
        }
        Vec3 eye = this.getEyePosition();
        Vec3 lookAt = eye.add(this.laserDir.scale(10.0D));
        this.getLookControl().setLookAt(lookAt.x, lookAt.y, lookAt.z, 40.0F, 40.0F);
        if (this.laserSweepTicks % 10 == 0) {
            this.banner(true, true);
        }
        Vec3 end = eye.add(this.laserDir.scale(24.0D));
        HitResult hit = server.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this));
        double len = hit.getType() == HitResult.Type.MISS ? 24.0D
                : Math.sqrt(hit.getLocation().distanceToSqr(eye));
        if (this.laserSweepTicks % 4 == 0) {
            for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class,
                    this.getBoundingBox().inflate(24.0D), e -> e.isAlive() && !isShriekAlly(e) && !isIgnoredPlayer(e))) {
                Vec3 to = victim.getBoundingBox().getCenter().subtract(eye);
                double d = to.length();
                if (d <= len && d > 0.1D && to.normalize().dot(this.laserDir) > 0.985D) {
                    victim.hurt(this.damageSources().magic(), dmg(5.0F));
                }
            }
        }
        if (this.laserSweepTicks <= 0) {
            this.globalCooldown = 40;
            this.banner(false, false);
        }
    }

    private void stagger(ServerLevel server) {
        this.coreCharging = false;
        this.laserCharging = false;
        this.laserSweepTicks = 0;
        this.staggerTicks = 50;
        this.setInvulnerable(false);
        ShriekPhase3Visuals.triggerAmalgamAction(this.getId(),
                ShriekPhase3Visuals.ACTION_AMALGAM_CORE_STAGGER, 50);
        this.banner(true, false);
    }

    // ------------------------------------------------------------ 闪避 / 突袭

    private void tryEvade(ServerLevel server, DamageSource source) {
        if (this.evadeCooldown > 0 || this.coreCharging || this.laserCharging
                || this.laserSweepTicks > 0 || this.invulnTicks > 0 || this.introTicks > 0) {
            return;
        }
        boolean projectile = source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile;
        float chance = projectile ? 0.55F : 0.22F;
        if (this.random.nextFloat() > chance) {
            return;
        }
        Vec3 dir = new Vec3(this.random.nextDouble() - 0.5D, 0.0D,
                this.random.nextDouble() - 0.5D).normalize().scale(4.5D);
        Vec3 dest = this.position().add(dir);
        for (int i = 0; i < 4; i++) {
            if (server.noCollision(this, this.getBoundingBox().move(dest.subtract(this.position())))) {
                break;
            }
            dest = this.position().add(dir.scale(1.0D - i * 0.2D));
        }
        this.teleportTo(dest.x, dest.y, dest.z);
        this.evadeCooldown = this.lineage == ShriekPhase3Visuals.LINEAGE_WRAITH ? 60 : 100;
        this.action = A_NONE;
        ShriekPhase3Visuals.triggerAmalgamAction(this.getId(),
                ShriekPhase3Visuals.ACTION_AMALGAM_EVADE, 14);
    }

    private void startAmbush(ServerLevel server, LivingEntity target) {
        Vec3 behind = target.position().subtract(target.getLookAngle().scale(2.5D));
        this.ambushTarget = behind;
        this.ambushWindup = 12;
        ShriekPhase3Visuals.triggerAmalgamAction(this.getId(),
                ShriekPhase3Visuals.ACTION_AMALGAM_AMBUSH, 22);
    }

    private void tickAmbush(ServerLevel server) {
        this.setDeltaMovement(Vec3.ZERO);
        this.getNavigation().stop();
        this.ambushWindup--;
        if (this.ambushWindup > 0) {
            return;
        }
        if (this.ambushTarget != null) {
            this.teleportTo(this.ambushTarget.x, this.ambushTarget.y, this.ambushTarget.z);
        }
        LivingEntity t = this.getTarget();
        if (t != null) {
            t.hurt(this.damageSources().mobAttack(this), dmg(10.0F));
        }
        this.globalCooldown = 30;
        this.ambushTarget = null;
    }

    // ------------------------------------------------------------ 血统

    private void sacrificeNearby(ServerLevel server) {
        var victims = server.getEntitiesOfClass(Mob.class, this.getBoundingBox().inflate(28.0D),
                e -> e != this && e.isAlive()
                        && !e.getPersistentData().getBoolean(PHANTOM_TAG)
                        && !e.getPersistentData().getBoolean("goetyarcana.shriek_echo")
                        && (e instanceof ShriekWraithEntity
                        || e instanceof ShriekLanternbearerEntity
                        || e instanceof RiftStalkerEntity));
        double[] sx = new double[3];
        double[] sy = new double[3];
        double[] sz = new double[3];
        boolean[] has = new boolean[3];
        int wraith = 0;
        int lantern = 0;
        int stalker = 0;
        int i = 0;
        for (Mob victim : victims) {
            if (i >= 3) {
                break;
            }
            if (victim instanceof ShriekWraithEntity) {
                wraith++;
            } else if (victim instanceof ShriekLanternbearerEntity) {
                lantern++;
            } else {
                stalker++;
            }
            sx[i] = victim.getX();
            sy[i] = victim.getY();
            sz[i] = victim.getZ();
            has[i] = true;
            victim.discard();
            i++;
        }
        if (wraith > 0 && lantern > 0 && stalker > 0) {
            this.lineage = ShriekPhase3Visuals.LINEAGE_TRINITY;
        } else if (wraith >= lantern && wraith >= stalker && wraith > 0) {
            this.lineage = ShriekPhase3Visuals.LINEAGE_WRAITH;
        } else if (lantern >= stalker && lantern > 0) {
            this.lineage = ShriekPhase3Visuals.LINEAGE_LANTERN;
        } else if (stalker > 0) {
            this.lineage = ShriekPhase3Visuals.LINEAGE_STALKER;
        }
        if (this.lineage == ShriekPhase3Visuals.LINEAGE_NONE) {
            this.lineage = 1 + this.random.nextInt(4);
        }
        ShriekPhase3Visuals.triggerAmalgamIntroSacrifice(this.getId(),
                this.getX(), this.getY(), this.getZ(), 60,
                sx[0], sy[0], sz[0], has[0],
                sx[1], sy[1], sz[1], has[1],
                sx[2], sy[2], sz[2], has[2]);
        this.banner(false, false);
        server.playSound(null, this.blockPosition(), ModSounds.SHRIEK_AMALGAM_INTRO.get(),
                SoundSource.HOSTILE, 1.4F, 0.8F);
    }

    private void banner(boolean coreExposed, boolean coreCharging) {
        float shield = this.invulnTicks > 0 ? this.invulnTicks / (float) LOCK_TICKS : 0.0F;
        ShriekPhase3Visuals.updateBossBannerEx(this.getId(),
                this.getHealth() / this.getMaxHealth(), shield, this.lineage,
                coreExposed || this.getHealth() <= lock33(), coreCharging, false, 40);
    }

    // ------------------------------------------------------------ 受伤

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.isDeadOrDying()) {
            return false;
        }
        if (this.banishTicks >= 0
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        if (this.introTicks > 0) {
            return false;
        }
        if (this.invulnTicks > 0 && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            amount = Math.min(amount, 30.0F);
            float hp = this.getHealth();
            if (this.level() instanceof ServerLevel lockLevel) {
                if (!this.locked66 && hp > lock66() && hp - amount <= lock66()) {
                    this.setHealth(lock66());
                    this.triggerPhaseLock(lockLevel, false);
                    return true;
                }
                if (!this.locked33 && hp > lock33() && hp - amount <= lock33()) {
                    this.setHealth(lock33());
                    this.triggerPhaseLock(lockLevel, true);
                    return true;
                }
            }
        }
        if (this.staggerTicks > 0) {
            amount *= 1.35F;
        }
        Entity attacker = source.getEntity();
        if (attacker instanceof LivingEntity le && !this.isShriekAlly(le) && !isIgnoredPlayer(le)) {
            LivingEntity cur = this.getTarget();
            boolean attackerIsPlayer = le instanceof Player hp && !hp.isCreative() && !hp.isSpectator();
            boolean curIsCreeper = isCreeperTaunter(cur);
            boolean curIsPlayer = cur instanceof Player cp && cp.isAlive()
                    && !cp.isCreative() && !cp.isSpectator();
            if (isCreeperTaunter(le) || (attackerIsPlayer && !curIsCreeper)
                    || (!curIsCreeper && !curIsPlayer)) {
                this.setTarget(le);
            }
        }
        boolean hurt = super.hurt(source, amount);
        // 易伤/溢出兜底：super.hurt 之后若击穿锁血线，强锁并进入 140t 护盾
        if (hurt && this.isAlive() && this.level() instanceof ServerLevel lockLevel) {
            if (!this.locked66 && this.getHealth() <= lock66()) {
                this.setHealth(lock66());
                this.triggerPhaseLock(lockLevel, false);
            } else if (this.locked66 && !this.locked33 && this.getHealth() <= lock33()) {
                this.setHealth(lock33());
                this.triggerPhaseLock(lockLevel, true);
            }
        }
        if (hurt && (this.coreCharging || this.laserCharging)) {
            boolean bolt = source.getDirectEntity() instanceof ShriekmawBoltEntity;
            if (bolt || amount >= 20.0F) {
                if (this.level() instanceof ServerLevel server) {
                    this.stagger(server);
                }
            }
        }
        if (hurt && this.level() instanceof ServerLevel server) {
            this.tryEvade(server, source);
        }
        return hurt;
    }

    public void onCannonHit() {
        if (this.invulnTicks > 0) {
            return;
        }
        if ((this.coreCharging || this.laserCharging || this.laserSweepTicks > 0)
                && this.level() instanceof ServerLevel server) {
            this.stagger(server);
        }
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        this.spawnAtLocation(new ItemStack(ModItems.AMALGAM_HEART.get()));
    }

    @Override
    public void die(DamageSource source) {
        if (this.deathHandled) {
            return;
        }
        this.deathHandled = true;
        this.deathAnimTicks = 1;
        this.setInvulnerable(true);
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        ShriekPhase3Visuals.triggerAmalgamAction(this.getId(), ShriekPhase3Visuals.ACTION_AMALGAM_DEATH, 55);
        if (this.level() instanceof ServerLevel server) {
            server.playSound(null, this.blockPosition(), ModSounds.SHRIEK_AMALGAM_DEATH.get(),
                    SoundSource.HOSTILE, 1.4F, 0.85F);
            for (UUID uuid : this.phantomOrder) {
                Entity e = server.getEntity(uuid);
                if (e != null) {
                    e.discard();
                }
            }
            server.getServer().getPlayerList().broadcastSystemMessage(
                    Component.translatable("message.goetyarcana.shriek_night.amalgam_slain")
                            .withStyle(net.minecraft.ChatFormatting.AQUA), false);
            ShriekNightManager.stop(server, false);
        }
        super.die(source);
    }

    @Override
    protected void tickDeath() {
        this.setDeltaMovement(Vec3.ZERO);
        this.getNavigation().stop();
        if (!this.level().isClientSide() && ++this.deathAnimTicks >= 55) {
            ShriekPhase3Visuals.clearBossBanner(this.getId());
            this.remove(Entity.RemovalReason.KILLED);
        }
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.SHRIEK_AMALGAM_HURT.get();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("bound", this.bound);
        tag.putInt("banishTicks", this.banishTicks);
        tag.putInt("lineage", this.lineage);
        tag.putBoolean("locked66", this.locked66);
        tag.putBoolean("locked33", this.locked33);
        tag.putInt("invulnTicks", this.invulnTicks);
        tag.putInt("deathAnimTicks", this.deathAnimTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.bound = tag.getBoolean("bound");
        this.banishTicks = tag.getInt("banishTicks");
        this.lineage = tag.getInt("lineage");
        this.locked66 = tag.getBoolean("locked66");
        this.locked33 = tag.getBoolean("locked33");
        this.invulnTicks = tag.getInt("invulnTicks");
        this.deathAnimTicks = tag.getInt("deathAnimTicks");
        this.introTicks = 0;
        if (this.deathAnimTicks > 0) {
            this.discard();
        }
    }
}
