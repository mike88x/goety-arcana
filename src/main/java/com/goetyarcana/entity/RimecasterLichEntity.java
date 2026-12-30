package com.goetyarcana.entity;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.event.FrostEliteVisuals;
import com.goetyarcana.event.BlizzardSavedData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.PolarBear;
import net.minecraft.world.entity.monster.Stray;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.UUID;
import com.goetyarcana.registry.ModDamageTypes;
import com.goetyarcana.registry.ModItems;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.PatrollingMonster;
import net.minecraft.world.entity.raid.Raider;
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
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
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

    public static final int ACTION_PHASE2_ASCEND = FrostEliteVisuals.ACTION_PHASE2_ASCEND;
    public static final int ACTION_STAFF_SHOVE = FrostEliteVisuals.ACTION_STAFF_SHOVE;
    private static final String SUMMON = "goetyarcana.rime_summon";
    private static final String SUMMONER = "goetyarcana.rime_summoner";
    private static final String[] GOETY_POOL = {"icy_spider", "cryologer", "border_wraith"};
    private int evadeCooldown;
    private int shoveCooldown;
    private int icicleCooldown;
    private boolean phase2Triggered;
    private DamageSource resolvingSource;
    private DamageSource remainderSource;
    private DamageSource fatalSource;
    private UUID killerId;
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

    public RimecasterLichEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 120;
        this.setPersistenceRequired();
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new GroundPathNavigation(this, level) {
            @Override
            protected boolean canUpdatePath() {
                // Ground navigation normally refuses path updates while hovering.
                return super.canUpdatePath() || (RimecasterLichEntity.this.phase2
                        && !RimecasterLichEntity.this.dying && RimecasterLichEntity.this.isNoGravity());
            }
        };
    }

    @Override
    protected void registerGoals() {
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    private static boolean eligible(Player p) {
        return p.isAlive() && !p.isCreative() && !p.isSpectator();
    }

    private boolean validEnemy(LivingEntity e) {
        return e != null && e.isAlive() && e != this && !this.isAlliedTo(e)
                && !(e instanceof RimecasterLichEntity) && !e.getPersistentData().getBoolean(SUMMON)
                && (!(e instanceof Player p) || eligible(p));
    }

    private LivingEntity combatTarget(ServerLevel server) {
        LivingEntity current = this.getTarget();
        if (this.validEnemy(current) && this.distanceToSqr(current) <= 48 * 48) return current;
        return this.summonPlayerTarget(server);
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
        if (id == ACTION_SHIELD_STAGGER || id == ACTION_PHASE2_ASCEND
                || id == ACTION_DYING || id == ACTION_STAFF_SHOVE) {
            this.getNavigation().stop();
            this.setDeltaMovement(Vec3.ZERO);
            this.movementSamples = this.stuckTicks = 0;
            this.setNoGravity(id == ACTION_PHASE2_ASCEND || id == ACTION_DYING
                    || (id == ACTION_STAFF_SHOVE && this.phase2));
        }
        this.actionId = id;
        this.actionTick = 0;
        this.actionDuration = duration;
    }

    @Override
    protected void tickDeath() {
        // The server tick owns the delayed death sequence.
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        if (com.goetyarcana.event.UsurperField.skipTick(this)) return;
        if (this.icicleCooldown > 0) this.icicleCooldown--;
        if (this.dying) {
            this.tickFinale(server);
            return;
        }
        this.actionTick++;
        if (this.evadeCooldown > 0) this.evadeCooldown--;
        if (this.shoveCooldown > 0) this.shoveCooldown--;
        if (this.actionId == ACTION_PHASE2_ASCEND) {
            this.tickAscend(server);
            return;
        }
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
            this.setNoGravity(false);
            this.setDeltaMovement(0, Math.min(0, this.getDeltaMovement().y), 0);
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
        if (this.phase2) this.hover();
        if (com.goetyarcana.event.UsurperField.silenced(this)) {
            if (this.actionId != ACTION_IDLE) this.setAction(ACTION_IDLE, 0);
            this.syncVisual(server);
            return;
        }
        if (this.shoveCooldown == 0 && this.actionId != ACTION_STAFF_SHOVE) {
            Player close = server.getNearestPlayer(this.getX(), this.getY(), this.getZ(), 3.400001D,
                    p -> p instanceof Player player && eligible(player) && this.distanceToSqr(player) <= 3.4D * 3.4D);
            if (close != null) {
                this.faceTarget(close);
                this.setAction(ACTION_STAFF_SHOVE, 14);
                this.shoveCooldown = 50;
            }
        }
        if (this.actionId == ACTION_STAFF_SHOVE) {
            if (this.actionTick == 6) this.pushPlayers(server, true);
            if (this.actionTick >= 14) this.setAction(ACTION_IDLE, 0);
            this.syncVisual(server);
            return;
        }
        LivingEntity target = this.combatTarget(server);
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
                if (target != null) this.execAction(server, target);
                this.setAction(ACTION_IDLE, 0);
                this.skillCooldown = this.phase2 ? 29 : 40;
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
        if (this.phase2 ? this.random.nextFloat() < 0.32F : dist > 15.0D) {
            this.setAction(ACTION_CAST_ICE_WALL, 20);
        } else if (this.phase2 ? this.random.nextFloat() < 0.28F : (dist < 10.0D && this.random.nextFloat() < 0.6F)) {
            this.setAction(ACTION_CAST_FROST_ORB, 16);
        } else if (this.getHealth() < this.getMaxHealth() * 0.8F && (!this.phase2 || this.random.nextBoolean())
                && this.countMinions(server) < (this.phase2 ? 5 : 3)) {
            this.setAction(ACTION_CAST_SUMMON, 24);
        } else if (this.icicleCooldown <= 0 && this.random.nextBoolean()) {
            this.setAction(ACTION_CAST_ICICLE, 24);
        } else {
            this.setAction(ACTION_CAST_GLACIER_SPIKE, 22);
        }
        this.syncVisual(server);
    }

    private void updateSpacing(ServerLevel server, LivingEntity target, double dist) {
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

    private boolean tryUnstuck(ServerLevel server, LivingEntity target, double distance) {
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

    private void pushPlayers(ServerLevel server, boolean shove) {
        Vec3 front = Vec3.directionFromRotation(0, this.getYRot());
        for (Player player : server.players()) {
            double distSq = this.distanceToSqr(player);
            if (!eligible(player) || distSq > (shove ? 16 : 25)) continue;
            Vec3 away = player.position().subtract(this.position()).multiply(1, 0, 1).normalize();
            if (away.lengthSqr() < 0.001D) away = front;
            if (shove && distSq > 2.25D && away.dot(front) < 0.25D) continue;
            if (shove) player.hurt(this.damageSources().mobAttack(this), 4.0F);
            player.setDeltaMovement(away.x * 1.15D, Math.max(player.getDeltaMovement().y, 0.42D), away.z * 1.15D);
            player.hurtMarked = true;
        }
    }

    private void tryEvade(ServerLevel server, DamageSource source) {
        if (this.evadeCooldown > 0 || this.dying || this.actionId == ACTION_INTRO
                || this.actionId == ACTION_SHIELD_STAGGER || this.actionId == ACTION_PHASE2_ASCEND
                || this.actionId == ACTION_STAFF_SHOVE || this.actionId == ACTION_DYING) return;
        boolean projectile = source.getDirectEntity() instanceof Projectile || source.is(DamageTypeTags.IS_PROJECTILE);
        if (this.random.nextFloat() >= (projectile ? 0.50F : 0.22F)) return;
        Vec3 origin = this.position();
        Vec3 from = source.getSourcePosition();
        Vec3 away = from == null ? Vec3.ZERO : origin.subtract(from).multiply(1, 0, 1).normalize();
        if (away.lengthSqr() < 0.001D) away = Vec3.directionFromRotation(0, this.getYRot()).scale(-1);
        float sign = this.random.nextBoolean() ? 1 : -1;
        for (int i = 0; i < 6; i++, sign = -sign) {
            Vec3 offset = away.yRot(sign * (1.57F - (i / 2) * 0.36F)).scale(3.5D + this.random.nextDouble() * 1.5D);
            BlockPos feet = safeSurface(server, origin.x + offset.x, origin.z + offset.z);
            if (feet == null || Math.abs(feet.getY() - origin.y) > 2.5D) continue;
            Vec3 dest = new Vec3(origin.x + offset.x, feet.getY() + (this.phase2 ? 0.8D : 0), origin.z + offset.z);
            AABB box = this.getBoundingBox().move(dest.subtract(origin));
            if (!server.noCollision(this, box) || server.containsAnyLiquid(box)) continue;
            this.getNavigation().stop();
            this.teleportTo(dest.x, dest.y, dest.z);
            this.setDeltaMovement(Vec3.ZERO);
            this.fallDistance = 0;
            this.evadeCooldown = 75;
            this.stuckTicks = this.movementSamples = 0;
            this.blinkEffects(server, origin);
            this.blinkEffects(server, dest);
            return;
        }
    }

    private void rise(ServerLevel server, double step) {
        this.setNoGravity(true);
        this.setDeltaMovement(Vec3.ZERO);
        this.fallDistance = 0;
        if (server.noCollision(this, this.getBoundingBox().move(0, step, 0))) {
            this.setPos(this.getX(), this.getY() + step, this.getZ());
        }
    }

    private void tickAscend(ServerLevel server) {
        this.rise(server, this.actionTick <= 45 ? 0.042D : 0);
        if (this.actionTick == 50) {
            this.phase2 = true;
            this.reforgeShield(server);
            FrostEliteVisuals.onShieldBreak(this.getId(), this.getX(), this.getY() + 1.5D, this.getZ());
            this.pushPlayers(server, false);
        }
        if (this.actionTick >= 70) {
            this.setAction(ACTION_IDLE, 0);
            this.skillCooldown = 10;
        }
        this.syncVisual(server);
    }

    private void hover() {
        this.setNoGravity(true);
        this.fallDistance = 0;
        Vec3 pos = this.position();
        var floor = this.level().clip(new ClipContext(pos.add(0, 0.1D, 0), pos.add(0, -5, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        double error = floor.getType() == HitResult.Type.MISS ? -2 : floor.getLocation().y + 0.8D - pos.y;
        Vec3 v = this.getDeltaMovement();
        this.setDeltaMovement(v.x, Mth.clamp(0.45D * v.y + 0.16D * error, -0.20D, 0.16D), v.z);
    }

    private void faceTarget(LivingEntity target) {
        double dx = target.getX() - this.getX();
        double dz = target.getZ() - this.getZ();
        float yaw = (float) (Math.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        this.setYRot(yaw);
        this.yBodyRot = yaw;
        this.yHeadRot = yaw;
    }

    private boolean ownsMinion(Mob mob) {
        var data = mob.getPersistentData();
        return data.getBoolean(SUMMON) && (data.hasUUID(SUMMONER)
                ? this.getUUID().equals(data.getUUID(SUMMONER)) : this.distanceToSqr(mob) <= 40 * 40);
    }

    private Player summonPlayerTarget(ServerLevel server) {
        return server.getNearestPlayer(this.getX(), this.getY(), this.getZ(), 48,
                e -> e instanceof Player player && this.validEnemy(player));
    }

    private static boolean isFrostAlly(Entity entity) {
        return entity instanceof RimecasterLichEntity
                || (entity != null && entity.getPersistentData().getBoolean(SUMMON));
    }

    @SubscribeEvent
    public static void preventMinionBetrayal(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel server)
                || event.getNewTarget() == null || !mob.getPersistentData().getBoolean(SUMMON)
                || !isFrostAlly(event.getNewTarget())) return;

        if (mob instanceof PolarBear bear) {
            bear.setPersistentAngerTarget(null);
            bear.setRemainingPersistentAngerTime(0);
        }
        event.setNewTarget(server.getNearestPlayer(mob.getX(), mob.getY(), mob.getZ(), 48,
                e -> e instanceof Player p && eligible(p) && mob.canAttack(p)));
    }

    @SubscribeEvent
    public static void preventMinionFriendlyFire(LivingAttackEvent event) {
        // The causing entity is the shooter for arrows and other attributed projectiles.
        if (isFrostAlly(event.getSource().getEntity()) && isFrostAlly(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    private int countMinions(ServerLevel server) {
        // Count on skill selection/cast only. A blink must not free slots for distant summons.
        int count = 0;
        for (var entity : server.getAllEntities()) {
            if (entity instanceof Mob mob && mob.isAlive() && this.ownsMinion(mob)) count++;
        }
        return count;
    }

    private Mob createMinion(ServerLevel server) {
        int pick = this.random.nextInt(GOETY_POOL.length + 2);
        if (pick >= 2) {
            var type = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation("goety", GOETY_POOL[pick - 2]));
            if (type != null && type != EntityType.PIG && type.create(server) instanceof Mob mob) return mob;
            pick = this.random.nextInt(2);
        }
        return pick == 0 ? EntityType.STRAY.create(server) : EntityType.POLAR_BEAR.create(server);
    }

    private void summon(ServerLevel server, LivingEntity target) {
        FrostEliteVisuals.onSummonCircle(this.getX(), this.getY(), this.getZ(), 4.0F, 40);
        if (!(target instanceof Player)) {
            Player player = this.summonPlayerTarget(server);
            if (player != null) target = player;
        }
        int slots = (this.phase2 ? 5 : 3) - this.countMinions(server);
        int count = Math.min(slots, (this.phase2 ? 3 : 2) + this.random.nextInt(2));
        for (int i = 0; i < count; i++) {
            Mob mob = this.createMinion(server);
            if (mob == null) continue;
            for (int attempt = 0; attempt < 8; attempt++) {
                double angle = this.random.nextDouble() * Math.PI * 2;
                BlockPos feet = safeSurface(server, this.getX() + Math.cos(angle) * 3.5D,
                        this.getZ() + Math.sin(angle) * 3.5D);
                if (feet == null || Math.abs(feet.getY() - this.getY()) > 3) continue;
                mob.moveTo(feet.getX() + 0.5D, feet.getY(), feet.getZ() + 0.5D, this.random.nextFloat() * 360, 0);
                if (!server.noCollision(mob) || !server.isUnobstructed(mob)) continue;
                mob.finalizeSpawn(server, server.getCurrentDifficultyAt(feet), MobSpawnType.MOB_SUMMONED, null, null);
                if (mob instanceof PatrollingMonster patroller) patroller.setPatrolLeader(false);
                if (mob instanceof Raider raider) raider.setCanJoinRaid(false);
                if (mob.getItemBySlot(EquipmentSlot.HEAD).is(Items.WHITE_BANNER)) {
                    mob.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                }
                if (mob instanceof Stray stray) {
                    if (stray.getMainHandItem().isEmpty()) stray.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
                    stray.reassessWeaponGoal();
                }
                if (mob instanceof PolarBear bear) {
                    bear.setRemainingPersistentAngerTime(1200);
                    bear.setPersistentAngerTarget(target.getUUID());
                }
                for (EquipmentSlot slot : EquipmentSlot.values()) mob.setDropChance(slot, 0.0F);
                mob.getPersistentData().putBoolean(SUMMON, true);
                mob.getPersistentData().putUUID(SUMMONER, this.getUUID());
                OmniforgeGuests.inherit(this, mob);
                if (server.addFreshEntity(mob)) mob.setTarget(target);
                break;
            }
        }
    }

    private static Vec3 motion(LivingEntity target) {
        Vec3 v = target.getDeltaMovement().multiply(1, 0, 1);
        // Server players often expose zero velocity while walking.
        if (v.lengthSqr() < 0.0001D) v = new Vec3(target.getX() - target.xo, 0, target.getZ() - target.zo);
        return v.lengthSqr() > 0.36D ? v.normalize().scale(0.6D) : v;
    }

    private void dropIcicle(ServerLevel server, Vec3 point, boolean counterable) {
        int y = server.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(point.x), Mth.floor(point.z));
        var ice = new FallingIcicleEntity(server, point.x, y + 15.3D, point.z, this);
        ice.setTargetY(y);
        ice.setCounterable(counterable);
        server.addFreshEntity(ice);
        FrostEliteVisuals.onIcicleTelegraph(point.x, y, point.z, 1.4F, 18);
    }

    private void castWall(ServerLevel server, LivingEntity target) {
        Vec3 dir = motion(target);
        if (dir.lengthSqr() < 0.0001D) dir = target.getLookAngle().multiply(1, 0, 1);
        if (dir.lengthSqr() < 0.0001D) dir = Vec3.directionFromRotation(0, target.getYRot());
        dir = dir.normalize();
        int half = this.phase2 ? 4 : 3;
        for (int i = -half; i <= half; i++) {
            Vec3 ray = dir.yRot(i * 0.34F);
            Vec3 p = target.position().add(ray.scale((i & 1) == 0 ? 3.8D : 3.4D));
            int y = server.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(p.x), Mth.floor(p.z));
            double base = Math.abs(y - p.y) <= 2 ? y : p.y;
            server.addFreshEntity(new IceBarrierPillarEntity(server, p.x, base, p.z, this));
            FrostEliteVisuals.onIceWallRise(p.x, base, p.z, (float) Math.toDegrees(Math.atan2(ray.x, ray.z)), 120);
        }
    }

    private void spikeLine(ServerLevel server, Vec3 start, Vec3 step, int count) {
        for (int i = 0; i < count; i++) {
            Vec3 p = start.add(step.scale(i));
            server.addFreshEntity(new GlacierSpikeEntity(server, p.x, p.y, p.z, this, 60));
            FrostEliteVisuals.onGlacierSpikeErupt(p.x, p.y, p.z);
        }
    }

    private void execAction(ServerLevel server, LivingEntity target) {
        switch (this.actionId) {
            case ACTION_CAST_FROST_ORB -> {
                server.playSound(null, this.blockPosition(), ModSounds.FROST_RIMECASTER_ORB.get(),
                        SoundSource.HOSTILE, 1.0F, 1.0F);
                Vec3 aim = target.getBoundingBox().getCenter().subtract(this.getEyePosition());
                int count = this.phase2 ? 5 : 1 + this.random.nextInt(3);
                for (int i = 0; i < count; i++) {
                    Vec3 dir = aim.yRot((i - (count - 1) * 0.5F) * (this.phase2 ? 0.16F : 0.10F));
                    FrostOrbEntity orb = new FrostOrbEntity(server, this);
                    orb.shoot(dir.x, dir.y, dir.z, this.phase2 ? 1.65F : 1.4F, 0.0F);
                    server.addFreshEntity(orb);
                }
            }
            case ACTION_CAST_ICICLE -> {
                server.playSound(null, this.blockPosition(),
                        ModSounds.FROST_RIMECASTER_ICICLE_CAST.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
                int count = (this.phase2 ? 4 : 2) + this.random.nextInt(2);
                int slots = 0;
                if (this.shieldActive) {
                    int existing = server.getEntitiesOfClass(FallingIcicleEntity.class,
                            this.getBoundingBox().inflate(28.0D),
                            ice -> ice.isCounterable() && this.distanceToSqr(ice) <= 28 * 28).size();
                    slots = Math.max(0, 2 - existing);
                }
                Vec3 predicted = target.position().add(motion(target).scale(10));
                for (int i = 0; i < count; i++) {
                    if (this.phase2 && i >= count / 2) {
                        double angle = Math.PI * 2 * i / (count - count / 2);
                        this.dropIcicle(server, target.position().add(3 * Math.cos(angle), 0, 3 * Math.sin(angle)), i < slots);
                    } else {
                        double width = this.phase2 ? 2.5D : 4.0D;
                        this.dropIcicle(server, (this.phase2 ? predicted : target.position()).add(
                                (this.random.nextDouble() - 0.5D) * width, 0, (this.random.nextDouble() - 0.5D) * width), i < slots);
                    }
                }
                this.icicleCooldown = this.phase2 ? 110 : 140;
            }
            case ACTION_CAST_ICE_WALL -> {
                server.playSound(null, this.blockPosition(),
                        ModSounds.FROST_RIMECASTER_ICE_WALL.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
                this.castWall(server, target);
            }
            case ACTION_CAST_GLACIER_SPIKE -> {
                server.playSound(null, this.blockPosition(),
                        ModSounds.FROST_RIMECASTER_SPIKE.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
                Vec3 dir = target.position().subtract(this.position());
                Vec3 flat = new Vec3(dir.x, 0.0D, dir.z);
                if (flat.lengthSqr() < 1.0E-4D) {
                    flat = new Vec3(1.0D, 0.0D, 0.0D);
                }
                Vec3 step = flat.normalize().scale(1.96D);
                Vec3 start = target.position().subtract(step.scale(5));
                this.spikeLine(server, start, step, 6);
                if (this.phase2) {
                    float angle = (float) Math.toRadians(22);
                    this.spikeLine(server, start.add(step), step.yRot(angle), 4);
                    this.spikeLine(server, start.add(step), step.yRot(-angle), 4);
                }
            }
            case ACTION_CAST_SUMMON -> this.summon(server, target);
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
        if (this.dying || this.isRemoved()) return false;
        this.remainderSource = null;
        this.pendingRemainder = 0.0F;
        if (source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD)) {
            return this.resolveHit(source, amount, 0.0F);
        }
        this.lastHitTime = this.level().getGameTime();
        // Shields resolve before super.hurt() dispatches LivingAttackEvent.
        if (isFrostAlly(source.getEntity()) || OmniforgeGuests.allied(this, source.getEntity())) return false;
        if (this.actionId == ACTION_INTRO || this.actionId == ACTION_PHASE2_ASCEND || !(amount > 0.0F)) {
            return false;
        }
        if (source.getEntity() instanceof LivingEntity attacker && this.validEnemy(attacker)) {
            if (!(attacker instanceof Player) && this.shieldActive) this.setLastHurtByMob(attacker);
            if (attacker instanceof Player && this.shieldActive) this.tryEvade((ServerLevel) this.level(), source);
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
            if (OmniforgeGuests.guest(this)) dmg *= OmniforgeGuests.shieldMultiplier(this);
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
        if (hurt && !this.resolvingHit && !this.isRemoved()) this.tryEvade((ServerLevel) this.level(), source);
        // These two callers immediately settle the unmitigated remainder via setHealth.
        if (!this.resolvingHit && !this.shieldActive && !this.dying && this.actionId != ACTION_PHASE2_ASCEND
                && (source.getDirectEntity() instanceof VoidCreeperServant || source.is(ModDamageTypes.VINE_POISON))) {
            this.remainderSource = source;
            this.pendingRemainder = amount - Math.max(0.0F, before - this.getHealth());
        }
        return hurt;
    }

    private boolean resolveHit(DamageSource source, float amount, float floor) {
        DamageSource previousSource = this.resolvingSource;
        this.resolvingSource = source;
        boolean previousHit = this.resolvingHit;
        float previousFloor = this.hitHealthFloor;
        this.resolvingHit = true;
        this.hitHealthFloor = floor;
        try {
            return super.hurt(source, amount);
        } finally {
            this.resolvingSource = previousSource;
            this.hitHealthFloor = previousFloor;
            this.resolvingHit = previousHit;
        }
    }

    @Override
    public void setHealth(float health) {
        if (this.dying) return;
        DamageSource source = this.resolvingSource;
        boolean bypass = source != null && (source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD));
        if (!bypass && this.actionId == ACTION_PHASE2_ASCEND && health < this.getHealth()) return;
        boolean supplement = false;
        if (this.resolvingHit) {
            health = Math.max(health, this.hitHealthFloor);
        } else if (this.lastHitTime != Long.MIN_VALUE && this.level().getGameTime() == this.lastHitTime
                && health < this.getHealth()) {
            float remainder = this.pendingRemainder;
            this.pendingRemainder = 0.0F;
            if (remainder <= 0.01F || this.shieldActive || this.actionId == ACTION_INTRO) return;
            health = Math.max(health, this.getHealth() - remainder);
            if (!this.phase2) health = Math.max(1.0F, health);
            source = this.remainderSource;
            supplement = true;
        }
        if (health <= 0 && this.phase2 && !bypass && this.level() instanceof ServerLevel server) {
            this.beginFinale(server, source);
            return;
        }
        super.setHealth(health);
        if (supplement) this.checkPhase2();
    }

    private void checkPhase2() {
        if (this.phase2Triggered || this.dying || !this.isAlive()) return;
        if (this.getHealth() < this.getMaxHealth() * 0.5F && this.level() instanceof ServerLevel server) {
            this.phase2Triggered = true;
            this.shieldReforgeAt = 0L;
            this.pendingRemainder = 0;
            this.setAction(ACTION_PHASE2_ASCEND, 70);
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
            if (weapon.is(ModItems.RIMECASTER_STAFF.get())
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
        if (this.getPersistentData().hasUUID(OmniforgeEncounter.OWNER)) return;
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        this.spawnAtLocation(new ItemStack(ModItems.RIMECASTER_CORE.get(),
                1 + this.random.nextInt(2)));
    }

    void clearMinions(ServerLevel server) {
        java.util.List<Mob> summons = new java.util.ArrayList<>();
        for (var entity : server.getAllEntities()) {
            if (entity instanceof Mob mob && this.ownsMinion(mob)) summons.add(mob);
        }
        summons.forEach(Mob::discard);
    }

    private void beginFinale(ServerLevel server, DamageSource source) {
        super.setHealth(1.0F);
        this.dying = true;
        this.fatalSource = source != null ? source : this.damageSources().generic();
        Player killer = this.fatalSource.getEntity() instanceof Player p ? p : this.lastHurtByPlayer;
        this.killerId = killer == null ? null : killer.getUUID();
        this.shieldActive = false;
        this.shieldHp = 0;
        this.deathTicks = 0;
        this.setTarget(null);
        this.setAction(ACTION_DYING, 200);
        this.clearMinions(server);
        this.syncVisual(server);
        FrostEliteVisuals.onDeathShatter(this.getId(), this.getX(), this.getY(), this.getZ());
        server.playSound(null, this.blockPosition(), ModSounds.FROST_RIMECASTER_DEATH.get(),
                SoundSource.HOSTILE, 1.2F, 1.0F);
    }

    private void tickFinale(ServerLevel server) {
        this.actionTick = ++this.deathTicks;
        this.hurtTime = 0;
        this.rise(server, this.deathTicks <= 30 ? 0.125D : 0);
        if (this.deathTicks >= 31 && this.deathTicks <= 170) {
            if (this.deathTicks % 10 == 0) {
                for (Player player : server.players()) {
                    if (!eligible(player) || this.distanceToSqr(player) > 48 * 48) continue;
                    Vec3 point = player.position().add(motion(player).scale(10));
                    double angle = this.random.nextDouble() * Math.PI * 2;
                    Vec3 offset = new Vec3(Math.cos(angle), 0, Math.sin(angle)).scale(1.25D);
                    this.dropIcicle(server, point.add(offset), false);
                    this.dropIcicle(server, point.subtract(offset), false);
                }
            }
            if (this.deathTicks % 7 == 0) this.launchVolley(server);
        }
        this.syncVisual(server);
        if (this.deathTicks >= 200) {
            // A previously unloaded summon can return while the finale is playing.
            this.clearMinions(server);
            if (this.killerId != null) {
                this.lastHurtByPlayer = server.getServer().getPlayerList().getPlayer(this.killerId);
                this.lastHurtByPlayerTime = 100;
            }
            DamageSource source = this.fatalSource;
            if (source == null) source = this.lastHurtByPlayer == null ? this.damageSources().generic()
                    : this.damageSources().playerAttack(this.lastHurtByPlayer);
            this.finishDeath(server, source);
        }
    }

    private void launchVolley(ServerLevel server) {
        Player player = server.getNearestPlayer(this.getX(), this.getY(), this.getZ(), 48,
                e -> e instanceof Player p && eligible(p));
        Vec3 center = this.position().add(0, 1.6D, 0);
        Vec3 aim = player == null ? center.add(0, -6, 10) : player.position().add(motion(player).scale(6));
        float spin = this.deathTicks * 0.21F;
        int count = 2 + this.random.nextInt(2);
        for (int i = 0; i < count; i++) {
            Vec3 start = center.add(new Vec3(1.6D, 0, 0).yRot(spin + i * 2.1F));
            Vec3 end = i == 0 ? aim : center.add(new Vec3(0, -6, 11).yRot(spin + i * 0.85F));
            Vec3 delta = end.subtract(start);
            double travel = Math.max(1, delta.length() / 1.65D);
            var ice = new FallingIcicleEntity(server, start.x, start.y, start.z, this);
            ice.launch(delta.scale(1 / travel).add(0, 0.0125D * (travel - 1), 0));
            server.addFreshEntity(ice);
        }
    }

    @Override
    public void die(DamageSource source) {
        if (this.dying || this.getHealth() > 0 || !(this.level() instanceof ServerLevel server)) return;
        this.clearMinions(server);
        this.finishDeath(server, source);
    }

    private void finishDeath(ServerLevel server, DamageSource source) {
        super.setHealth(0.0F);
        if (getPersistentData().hasUUID(OmniforgeEncounter.OWNER)) {
            clearMinions(server);
            discard();
            return;
        }
        super.die(source);
        BlizzardSavedData data = BlizzardSavedData.get(server);
        data.nextNaturalSpawnAt = server.getGameTime() + 24000L;
        data.setDirty();
        this.discard();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("shieldHp", this.shieldHp);
        tag.putBoolean("shieldActive", this.shieldActive);
        tag.putBoolean("phase2", this.phase2);
        tag.putBoolean("dying", this.dying);
        if (this.killerId != null) tag.putUUID("finaleKiller", this.killerId);
        tag.putLong("shieldReforgeAt", this.shieldReforgeAt);
        tag.putInt("deathTicks", this.deathTicks);
        tag.putInt("icicleCooldown", this.icicleCooldown);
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
        this.icicleCooldown = tag.getInt("icicleCooldown");
        this.actionId = tag.getInt("actionId");
        this.actionTick = tag.getInt("actionTick");
        // Older saves only scheduled a reforge after stagger ended.
        if (this.actionId == ACTION_SHIELD_STAGGER && this.shieldReforgeAt == 0L) {
            this.shieldReforgeAt = this.level().getGameTime() + this.reforgeDelayTicks() - this.actionTick;
        }
        this.actionDuration = Math.max(1, tag.getInt("actionDuration"));
        this.phase2Triggered = this.phase2 || this.actionId == ACTION_PHASE2_ASCEND;
        if (this.dying) {
            this.killerId = tag.hasUUID("finaleKiller") ? tag.getUUID("finaleKiller") : null;
            super.setHealth(1.0F);
            this.actionId = ACTION_DYING;
            this.actionDuration = 200;
        }
    }
}
