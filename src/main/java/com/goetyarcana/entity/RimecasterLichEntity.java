package com.goetyarcana.entity;

import com.goetyarcana.event.FrostEliteVisuals;
import com.goetyarcana.registry.ModDamageTypes;
import com.goetyarcana.registry.ModItems;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.Items;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 寒冷群系精英：凛冬霜巫（Rimecaster Lich）。 */
public class RimecasterLichEntity extends Monster {

    public static final int ACTION_IDLE = 0;
    public static final int ACTION_INTRO = FrostEliteVisuals.ACTION_INTRO;
    public static final int ACTION_CAST_ICICLE = FrostEliteVisuals.ACTION_CAST_ICICLE;
    public static final int ACTION_CAST_ICE_WALL = FrostEliteVisuals.ACTION_CAST_ICE_WALL;
    public static final int ACTION_CAST_FROST_ORB = FrostEliteVisuals.ACTION_CAST_FROST_ORB;
    public static final int ACTION_CAST_GLACIER_SPIKE = FrostEliteVisuals.ACTION_CAST_GLACIER_SPIKE;
    public static final int ACTION_CAST_SUMMON = FrostEliteVisuals.ACTION_CAST_SUMMON;
    public static final int ACTION_SHIELD_STAGGER = FrostEliteVisuals.ACTION_SHIELD_STAGGER;
    public static final int ACTION_DYING = FrostEliteVisuals.ACTION_DYING;

    private static final float MAX_HIT = 17.0F;
    private long lastHitTime = Long.MIN_VALUE;
    private float pendingRemainder;
    private boolean resolvingHit;
    private float hitHealthFloor;

    private int actionId = ACTION_INTRO;
    private int actionTick = 0;
    private int actionDuration = 60;
    private float shieldHp = 60.0F;
    private boolean phase2 = false;
    private boolean shieldActive = true;
    private int deathTicks = 0;
    private boolean dying = false;
    private int nextMoveTick;
    private int stuckTicks;
    private int blinkCooldown;
    private final Vec3[] movementHistory = new Vec3[15];
    private int movementSamples;
    private int skillCooldown = 40;
    private long shieldReforgeAt = 0L;
    private int icicleTick = 0;

    public RimecasterLichEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 120;
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 190.0D)
                .add(Attributes.ARMOR, 8.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.24D)
                .add(Attributes.FOLLOW_RANGE, 48.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    public int getActionId() {
        return this.actionId;
    }

    public int getActionTick() {
        return this.actionTick;
    }

    public int getActionDuration() {
        return this.actionDuration;
    }

    public float getMaxShieldHp() {
        return this.phase2 ? 40.0F : 60.0F;
    }

    public float getShieldHp() {
        return this.shieldHp;
    }

    public boolean isDying() {
        return this.dying;
    }

    public boolean isPhase2() {
        return this.phase2;
    }

    public boolean hasShield() {
        return this.shieldActive;
    }

    public void setAction(int id, int duration) {
        this.actionId = id;
        this.actionTick = 0;
        this.actionDuration = duration;
    }

    @Override
    protected void tickDeath() {
        // The server tick owns the full 60-tick death sequence.
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        if (this.dying) {
            this.deathTicks++;
            this.actionTick++;
            this.setDeltaMovement(Vec3.ZERO);
            this.syncVisual(server);
            if (this.deathTicks == 1) {
                for (var stray : server.getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                        this.getBoundingBox().inflate(40.0D),
                        m -> m.getPersistentData().getBoolean("goetyarcana.rime_summon"))) {
                    stray.discard();
                }
                FrostEliteVisuals.onDeathShatter(this.getId(), this.getX(), this.getY(), this.getZ());
                server.playSound(null, this.blockPosition(), ModSounds.FROST_RIMECASTER_DEATH.get(),
                        SoundSource.HOSTILE, 1.2F, 1.0F);
            }
            if (this.deathTicks >= 60) {
                this.discard();
            }
            return;
        }
        this.actionTick++;
        if (this.actionId == ACTION_INTRO) {
            this.setDeltaMovement(Vec3.ZERO);
            if (this.actionTick == 1) {
                FrostEliteVisuals.onIntroBurst(this.getId(), this.getX(), this.getY(), this.getZ());
                server.playSound(null, this.blockPosition(), ModSounds.FROST_RIMECASTER_INTRO.get(),
                        SoundSource.HOSTILE, 1.2F, 1.0F);
            }
            if (this.actionTick >= this.actionDuration) {
                this.setAction(ACTION_IDLE, 0);
                this.shieldActive = true;
                this.shieldHp = this.getMaxShieldHp();
            }
            this.syncVisual(server);
            return;
        }
        if (this.actionId == ACTION_SHIELD_STAGGER) {
            this.movementSamples = 0;
            this.setDeltaMovement(Vec3.ZERO);
            if (this.actionTick >= this.actionDuration) {
                this.shieldActive = false;
                this.shieldHp = 0.0F;
                this.setAction(ACTION_IDLE, 0);
            }
            this.syncVisual(server);
            return;
        }
        if (this.blinkCooldown > 0) this.blinkCooldown--;
        if (!this.shieldActive && this.shieldReforgeAt > 0L
                && server.getGameTime() >= this.shieldReforgeAt) {
            this.reforgeShield(server);
        }
        Player target = server.getNearestPlayer(this, 48.0D);
        if (target != null && (target.isCreative() || target.isSpectator())) target = null;
        if (target == null) {
            this.getNavigation().stop();
            this.stuckTicks = 0;
            this.movementSamples = 0;
        } else {
            double distance = this.distanceTo(target);
            if (!this.tryUnstuck(server, target, distance)) {
                this.updateSpacing(server, target, distance);
            }
        }
        if (this.actionId == ACTION_CAST_FROST_ORB || this.actionId == ACTION_CAST_ICICLE || this.actionId == ACTION_CAST_ICE_WALL
                || this.actionId == ACTION_CAST_GLACIER_SPIKE || this.actionId == ACTION_CAST_SUMMON) {
            if (this.actionTick >= this.actionDuration) {
                this.execAction(server);
                this.setAction(ACTION_IDLE, 0);
                this.skillCooldown = 40;
            }
            this.syncVisual(server);
            return;
        }
        // idle：转向最近玩家 + 选技能
        if (target == null) {
            this.syncVisual(server);
            return;
        }
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);
        this.faceTarget(target);
        if (--this.skillCooldown > 0) {
            this.syncVisual(server);
            return;
        }
        double dist = this.distanceTo(target);
        if (dist > 15.0D) {
            this.setAction(ACTION_CAST_ICE_WALL, 20);
        } else if (dist < 10.0D && this.random.nextFloat() < 0.6F) {
            this.setAction(ACTION_CAST_FROST_ORB, 16);
        } else if (this.getHealth() < this.getMaxHealth() * 0.8F && this.countMinions(server) < 3) {
            this.setAction(ACTION_CAST_SUMMON, 24);
        } else if (this.random.nextBoolean()) {
            this.setAction(ACTION_CAST_ICICLE, 24);
        } else {
            this.setAction(ACTION_CAST_GLACIER_SPIKE, 22);
        }
        this.syncVisual(server);
    }

    private void updateSpacing(ServerLevel server, Player target, double dist) {
        if (this.tickCount >= this.nextMoveTick) {
            this.nextMoveTick = this.tickCount + 7;
            if (dist < 7.0D) {
                Vec3 away = new Vec3(this.getX() - target.getX(), 0, this.getZ() - target.getZ());
                if (away.lengthSqr() < 1.0E-4D) away = new Vec3(1, 0, 0);
                Vec3 retreat = away.normalize().yRot(this.random.nextBoolean() ? 0.25F : -0.25F).scale(4.5D);
                this.getNavigation().stop();
                float side = (float) Math.toRadians(75.0D);
                if (!this.tryRetreat(server, retreat) && !this.tryRetreat(server, retreat.yRot(side))) {
                    this.tryRetreat(server, retreat.yRot(-side));
                }
            } else if (dist <= 14.0D) {
                this.getNavigation().stop();
            } else {
                this.getNavigation().moveTo(target, 0.85D);
            }
        }
    }

    private boolean tryRetreat(ServerLevel server, Vec3 offset) {
        // Check the ground between us and the destination as well as the final block.
        BlockPos landing = null;
        for (int i = 1; i <= 9; i++) {
            landing = safeSurface(server, this.getX() + offset.x * i / 9, this.getZ() + offset.z * i / 9);
            if (landing == null || landing.getY() < this.getY() - 2.0D) return false;
        }
        return this.getNavigation().moveTo(landing.getX() + 0.5D, landing.getY(), landing.getZ() + 0.5D, 1.05D);
    }

    private static BlockPos safeSurface(ServerLevel server, double x, double z) {
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        if (!server.hasChunkAt(new BlockPos(bx, 0, bz))) return null;
        int y = server.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
        BlockPos feet = new BlockPos(bx, y, bz);
        BlockPos floor = feet.below();
        if (!server.getWorldBorder().isWithinBounds(feet) || !server.getFluidState(floor).isEmpty()
                || server.getBlockState(floor).is(Blocks.POWDER_SNOW)
                || !server.getBlockState(floor).isFaceSturdy(server, floor, net.minecraft.core.Direction.UP)) return null;
        return feet;
    }

    private boolean tryUnstuck(ServerLevel server, Player target, double distance) {
        boolean stalled = false;
        if (distance < 7.0D || distance > 14.0D) {
            int slot = this.movementSamples % this.movementHistory.length;
            if (this.movementSamples >= this.movementHistory.length) {
                stalled = this.position().subtract(this.movementHistory[slot]).horizontalDistanceSqr() < 0.35D * 0.35D;
            }
            this.movementHistory[slot] = this.position();
            this.movementSamples++;
        } else {
            this.movementSamples = 0;
        }
        if (stalled || Math.abs(target.getY() - this.getY()) > 3.5D || !this.hasLineOfSight(target)) {
            this.stuckTicks++;
        } else {
            this.stuckTicks = Math.max(0, this.stuckTicks - 1);
        }
        if (this.stuckTicks < 45 || this.blinkCooldown > 0) return false;

        for (int i = 0; i < 12; i++) {
            double angle = this.random.nextDouble() * Math.PI * 2;
            double radius = 8.0D + this.random.nextDouble() * 4.0D;
            BlockPos feet = safeSurface(server, target.getX() + Math.cos(angle) * radius,
                    target.getZ() + Math.sin(angle) * radius);
            if (feet == null) continue;
            Vec3 dest = Vec3.atBottomCenterOf(feet);
            double rangeSq = dest.subtract(target.position()).horizontalDistanceSqr();
            if (rangeSq < 64 || rangeSq > 144 || !server.noCollision(this, new AABB(feet).expandTowards(0, 2, 0))) continue;

            Vec3 old = this.position();
            this.getNavigation().stop();
            this.teleportTo(dest.x, dest.y, dest.z);
            this.setDeltaMovement(Vec3.ZERO);
            this.fallDistance = 0;
            this.stuckTicks = 0;
            this.movementSamples = 0;
            this.blinkCooldown = 100;
            this.faceTarget(target);
            this.blinkEffects(server, old);
            this.blinkEffects(server, dest);
            return true;
        }
        this.stuckTicks = 40; // Retry after five obstructed ticks if no safe surface was found.
        return false;
    }

    private void blinkEffects(ServerLevel server, Vec3 pos) {
        server.sendParticles(ParticleTypes.SNOWFLAKE, pos.x, pos.y + 1.4D, pos.z, 32, 0.5D, 0.9D, 0.5D, 0.06D);
        server.sendParticles(ParticleTypes.CLOUD, pos.x, pos.y + 0.5D, pos.z, 10, 0.4D, 0.3D, 0.4D, 0.03D);
        server.playSound(null, pos.x, pos.y, pos.z, ModSounds.FROST_RIMECASTER_SHIELD_DEFLECT.get(),
                SoundSource.HOSTILE, 0.8F, 0.6F);
    }

    private void faceTarget(LivingEntity target) {
        double dx = target.getX() - this.getX();
        double dz = target.getZ() - this.getZ();
        float yaw = (float) (Math.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        this.setYRot(yaw);
        this.yBodyRot = yaw;
        this.yHeadRot = yaw;
    }

    private int countMinions(ServerLevel server) {
        return server.getEntitiesOfClass(Monster.class, this.getBoundingBox().inflate(20.0D),
                m -> m.isAlive() && m.getPersistentData().getBoolean("goetyarcana.rime_summon")).size();
    }

    private void execAction(ServerLevel server) {
        Player target = server.getNearestPlayer(this, 32.0D);
        if (target == null) {
            return;
        }
        switch (this.actionId) {
            case ACTION_CAST_FROST_ORB -> {
                server.playSound(null, this.blockPosition(), ModSounds.FROST_RIMECASTER_ORB.get(),
                        SoundSource.HOSTILE, 1.0F, 1.0F);
                Vec3 aim = target.getBoundingBox().getCenter().subtract(this.getEyePosition());
                int count = 1 + this.random.nextInt(3);
                for (int i = 0; i < count; i++) {
                    Vec3 dir = aim.yRot((i - (count - 1) * 0.5F) * 0.10F);
                    FrostOrbEntity orb = new FrostOrbEntity(server, this);
                    orb.shoot(dir.x, dir.y, dir.z, 1.4F, 0.0F);
                    server.addFreshEntity(orb);
                }
            }
            case ACTION_CAST_ICICLE -> {
                server.playSound(null, this.blockPosition(),
                        ModSounds.FROST_RIMECASTER_ICICLE_CAST.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
                int count = 2 + this.random.nextInt(3);
                for (int i = 0; i < count; i++) {
                    double ox = target.getX() + (this.random.nextDouble() - 0.5D) * 4.0D;
                    double oz = target.getZ() + (this.random.nextDouble() - 0.5D) * 4.0D;
                    int groundY = server.getHeight(
                            net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                            (int) ox, (int) oz);
                    FallingIcicleEntity icicle = new FallingIcicleEntity(server,
                            ox, this.getY() + 14.0D, oz, this);
                    icicle.setTargetY(groundY);
                    server.addFreshEntity(icicle);
                    FrostEliteVisuals.onIcicleTelegraph(ox, groundY, oz, 1.4F, 18);
                }
            }
            case ACTION_CAST_ICE_WALL -> {
                server.playSound(null, this.blockPosition(),
                        ModSounds.FROST_RIMECASTER_ICE_WALL.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
                Vec3 dir = target.position().subtract(this.position());
                Vec3 flat = new Vec3(dir.x, 0.0D, dir.z);
                if (flat.lengthSqr() < 1.0E-4D) {
                    flat = new Vec3(1.0D, 0.0D, 0.0D);
                }
                flat = flat.normalize();
                Vec3 perp = new Vec3(-flat.z, 0.0D, flat.x);
                Vec3 center = target.position().add(flat.scale(3.0D));
                float yaw = (float) (Math.atan2(flat.x, flat.z) * (180.0D / Math.PI));
                for (int i = -2; i <= 2; i++) {
                    Vec3 p = center.add(perp.scale(i * 1.2D));
                    IceBarrierPillarEntity pillar = new IceBarrierPillarEntity(server, p.x, p.y, p.z, this);
                    server.addFreshEntity(pillar);
                    FrostEliteVisuals.onIceWallRise(p.x, p.y, p.z, yaw, 120);
                }
            }
            case ACTION_CAST_GLACIER_SPIKE -> {
                server.playSound(null, this.blockPosition(),
                        ModSounds.FROST_RIMECASTER_SPIKE.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
                Vec3 dir = target.position().subtract(this.position());
                Vec3 flat = new Vec3(dir.x, 0.0D, dir.z);
                if (flat.lengthSqr() < 1.0E-4D) {
                    flat = new Vec3(1.0D, 0.0D, 0.0D);
                }
                flat = flat.normalize().scale(1.4D);
                for (int i = 0; i < 6; i++) {
                    Vec3 p = target.position().subtract(flat.scale(1.4D * (5 - i)));
                    GlacierSpikeEntity spike = new GlacierSpikeEntity(server, p.x, p.y, p.z, this, 60);
                    server.addFreshEntity(spike);
                    FrostEliteVisuals.onGlacierSpikeErupt(p.x, p.y, p.z);
                }
            }
            case ACTION_CAST_SUMMON -> {
                FrostEliteVisuals.onSummonCircle(this.getX(), this.getY(), this.getZ(), 4.0F, 40);
                int n = 2 + this.random.nextInt(2);
                for (int i = 0; i < n; i++) {
                    Vec3 p = this.position().add((this.random.nextDouble() - 0.5D) * 6.0D, 0.0D,
                            (this.random.nextDouble() - 0.5D) * 6.0D);
                    var mob = EntityType.STRAY.create(server);
                    if (mob != null) {
                        mob.moveTo(p.x, p.y, p.z, this.random.nextFloat() * 360.0F, 0.0F);
                        mob.finalizeSpawn(server, server.getCurrentDifficultyAt(mob.blockPosition()),
                                MobSpawnType.MOB_SUMMONED, null, null);
                        if (mob.getMainHandItem().isEmpty()) {
                            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
                        }
                        mob.reassessWeaponGoal();
                        mob.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
                        mob.getPersistentData().putBoolean("goetyarcana.rime_summon", true);
                        server.addFreshEntity(mob);
                    }
                }
            }
            default -> {
            }
        }
    }

    private void syncVisual(ServerLevel server) {
        FrostEliteVisuals.syncLichState(this.getId(), this.actionId, this.actionTick,
                Math.max(1, this.actionDuration), this.getHealth() / this.getMaxHealth(),
                Mth.clamp(this.shieldHp / this.getMaxShieldHp(), 0.0F, 1.0F), this.shieldActive, this.phase2,
                40);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide()) {
            return false;
        }
        this.pendingRemainder = 0.0F;
        if (source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD)) {
            return this.resolveHit(source, amount, 0.0F);
        }
        this.lastHitTime = this.level().getGameTime();
        if (this.actionId == ACTION_INTRO || this.dying || !(amount > 0.0F)) {
            return false;
        }
        if (this.shieldActive) {
            if (!this.isIceRelatedDamage(source)) {
                FrostEliteVisuals.onShieldDeflect(this.getId(), this.getX(), this.getY() + 1.2D, this.getZ());
                if (this.level() instanceof ServerLevel server) {
                    server.playSound(null, this.blockPosition(),
                            ModSounds.FROST_RIMECASTER_SHIELD_DEFLECT.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
                }
                return false;
            }
            float dmg = source.getDirectEntity() instanceof Snowball ? 12.0F : amount;
            this.shieldHp -= dmg;
            if (this.level() instanceof ServerLevel server) {
                if (this.shieldHp <= 0.0F) {
                    this.shieldHp = 0.0F;
                    this.shieldActive = false;
                    this.shieldReforgeAt = server.getGameTime() + this.reforgeDelayTicks();
                    this.setAction(ACTION_SHIELD_STAGGER, 40);
                    FrostEliteVisuals.onShieldBreak(this.getId(), this.getX(), this.getY() + 1.2D, this.getZ());
                    server.playSound(null, this.blockPosition(),
                            ModSounds.FROST_RIMECASTER_SHIELD_BREAK.get(), SoundSource.HOSTILE, 1.2F, 1.0F);
                } else {
                    this.syncVisual(server);
                }
            }
            return false;
        }
        // Nested damage and direct health writes during this attack share one budget.
        float floor = this.resolvingHit ? this.hitHealthFloor : this.getHealth() - MAX_HIT;
        if (!this.phase2 && this.getHealth() >= this.getMaxHealth() * 0.5F) {
            floor = Math.max(1.0F, floor);
        }
        float before = this.getHealth();
        boolean hurt = this.resolveHit(source, Math.min(amount, MAX_HIT), floor);
        this.checkPhase2();
        // These two callers immediately settle the unmitigated remainder via setHealth.
        if (!this.resolvingHit && !this.shieldActive && !this.dying
                && (source.getDirectEntity() instanceof VoidCreeperServant || source.is(ModDamageTypes.VINE_POISON))) {
            this.pendingRemainder = amount - Math.max(0.0F, before - this.getHealth());
        }
        return hurt;
    }

    private boolean resolveHit(DamageSource source, float amount, float floor) {
        boolean previousHit = this.resolvingHit;
        float previousFloor = this.hitHealthFloor;
        this.resolvingHit = true;
        this.hitHealthFloor = floor;
        try {
            return super.hurt(source, amount);
        } finally {
            this.hitHealthFloor = previousFloor;
            this.resolvingHit = previousHit;
        }
    }

    @Override
    public void setHealth(float health) {
        if (this.resolvingHit) {
            health = Math.max(health, this.hitHealthFloor);
        } else if (this.lastHitTime != Long.MIN_VALUE && this.level().getGameTime() == this.lastHitTime
                && health < this.getHealth()) {
            float remainder = this.pendingRemainder;
            this.pendingRemainder = 0.0F;
            if (remainder <= 0.01F || this.shieldActive || this.actionId == ACTION_INTRO || this.dying) return;
            health = Math.max(health, this.getHealth() - remainder);
            super.setHealth(this.phase2 ? health : Math.max(1.0F, health));
            this.checkPhase2();
            return;
        }
        super.setHealth(health);
    }

    /** 半血二阶段：只触发一次，重凝 40 盾（无盾/有盾都检查）。 */
    private void checkPhase2() {
        if (this.dying || !this.isAlive()) return;
        if (!this.phase2 && this.getHealth() < this.getMaxHealth() * 0.5F
                && this.level() instanceof ServerLevel server) {
            this.phase2 = true;
            if (this.actionId == ACTION_SHIELD_STAGGER) {
                this.setAction(ACTION_IDLE, 0);
            }
            this.reforgeShield(server);
            this.syncVisual(server);
        }
    }

    private long reforgeDelayTicks() {
        float hpRatio = Mth.clamp(this.getHealth() / this.getMaxHealth(), 0.0F, 1.0F);
        return Math.round(Mth.lerp(hpRatio, 200.0F, 400.0F));
    }

    private void reforgeShield(ServerLevel server) {
        this.shieldActive = true;
        this.shieldHp = this.getMaxShieldHp();
        this.shieldReforgeAt = 0L;
        server.playSound(null, this.blockPosition(),
                ModSounds.FROST_RIMECASTER_SHIELD_DEFLECT.get(), SoundSource.HOSTILE, 0.8F, 0.6F);
        for (int i = 0; i < 24; i++) {
            double angle = i * Math.PI * 2.0D / 24;
            server.sendParticles(ParticleTypes.SNOWFLAKE, this.getX() + 1.88D * Math.cos(angle),
                    this.getY() + 1.58D, this.getZ() + 1.88D * Math.sin(angle), 1, 0, 0, 0, 0.03D);
        }
    }

    private boolean isIceRelatedDamage(DamageSource source) {
        if (source.is(DamageTypeTags.IS_FREEZING)) {
            return true;
        }
        if (source.getDirectEntity() instanceof Snowball) {
            return true;
        }
        if (source.getEntity() instanceof LivingEntity le) {
            var weapon = le.getMainHandItem();
            if (weapon.is(com.goetyarcana.registry.ModItems.RIMECASTER_STAFF.get())
                    || net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(
                            com.goetyarcana.registry.ModEnchantments.FROSTBRAND.get(), weapon) > 0) {
                return true;
            }
        }
        String id = source.getMsgId().toLowerCase();
        return id.contains("frost") || id.contains("ice") || id.contains("cold")
                || id.contains("snow") || id.contains("freez");
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        this.spawnAtLocation(new ItemStack(com.goetyarcana.registry.ModItems.RIMECASTER_CORE.get(),
                1 + this.random.nextInt(2)));
    }

    @Override
    public void die(DamageSource source) {
        // Some direct-damage callers invoke die() even if setHealth(0) was clamped.
        if (this.dying || this.getHealth() > 0.0F) {
            return;
        }
        this.dying = true;
        this.deathTicks = 0;
        this.setAction(ACTION_DYING, 60);
        this.setHealth(0.0F);
        this.setDeltaMovement(Vec3.ZERO);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("shieldHp", this.shieldHp);
        tag.putBoolean("shieldActive", this.shieldActive);
        tag.putBoolean("phase2", this.phase2);
        tag.putBoolean("dying", this.dying);
        tag.putLong("shieldReforgeAt", this.shieldReforgeAt);
        tag.putInt("deathTicks", this.deathTicks);
        tag.putInt("actionId", this.actionId);
        tag.putInt("actionTick", this.actionTick);
        tag.putInt("actionDuration", this.actionDuration);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.shieldActive = tag.getBoolean("shieldActive");
        this.phase2 = tag.getBoolean("phase2");
        this.shieldHp = Mth.clamp(tag.getFloat("shieldHp"), 0.0F, this.getMaxShieldHp());
        this.dying = tag.getBoolean("dying");
        this.shieldReforgeAt = tag.getLong("shieldReforgeAt");
        this.deathTicks = tag.getInt("deathTicks");
        this.actionId = tag.getInt("actionId");
        this.actionTick = tag.getInt("actionTick");
        // Older saves only scheduled a reforge after stagger ended.
        if (this.actionId == ACTION_SHIELD_STAGGER && this.shieldReforgeAt == 0L) {
            this.shieldReforgeAt = this.level().getGameTime() + this.reforgeDelayTicks() - this.actionTick;
        }
        this.actionDuration = Math.max(1, tag.getInt("actionDuration"));
    }
}
