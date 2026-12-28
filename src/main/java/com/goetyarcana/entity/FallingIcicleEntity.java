package com.goetyarcana.entity;

import com.goetyarcana.event.FrostEliteVisuals;
import com.goetyarcana.event.FrostPhase2Visuals;
import com.goetyarcana.registry.ModDamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import org.joml.Vector3f;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** 普通冰锥落地即碎，带盾霜巫可留下供玩家反击的冰桩。 */
public class FallingIcicleEntity extends Entity {

    private static final EntityDataAccessor<Float> CORE_IMPACT_Y =
            SynchedEntityData.defineId(FallingIcicleEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Byte> MODE =
            SynchedEntityData.defineId(FallingIcicleEntity.class, EntityDataSerializers.BYTE);
    private static final byte NORMAL = 0, READY = 1, RETURNING = 2;
    private static final int STAKE_LIFETIME = 100;
    private static final float COUNTER_DAMAGE = 10.0F;
    private static final double COUNTER_SPEED = 1.45D;
    // FallingIcicleRenderer translates the pivot up before rotating the 14-pixel tip.
    private static final double PIVOT_Y = 0.95D;
    private static final double TIP_LENGTH = 14.0D / 16.0D * 1.55D;
    private static final byte CORE_IMPACT = 61;
    private static final DustParticleOptions ICE_DUST =
            new DustParticleOptions(new Vector3f(0.28F, 0.82F, 1.0F), 1.35F);

    private boolean launched;
    private float rimefallDamage;
    private double targetY = 64.0D;
    private boolean landed = false;
    private int landedTicks = 0;
    private boolean counterable;
    private RimecasterLichEntity counterTarget;
    private Player counterPlayer;
    private UUID counterTargetId;
    private UUID counterPlayerId;
    private int counterTicks;
    private LivingEntity shooter;
    private UUID shooterId;

    public FallingIcicleEntity(EntityType<? extends FallingIcicleEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public FallingIcicleEntity(ServerLevel level, double x, double y, double z, LivingEntity owner) {
        this(com.goetyarcana.registry.ModEntities.FALLING_ICICLE.get(), level);
        this.setPos(x, y, z);
        this.shooter = owner;
        this.shooterId = owner == null ? null : owner.getUUID();
    }

    static void hitArea(ServerLevel server, Entity impact, LivingEntity owner, double radius,
                        float damage, int slowTicks, int slowLevel) {
        boolean core = impact instanceof FallingIcicleEntity ice && ice.rimefallDamage > 0;
        boolean playerCast = owner instanceof Player || core;
        boolean shattered = false;
        for (LivingEntity e : server.getEntitiesOfClass(LivingEntity.class, impact.getBoundingBox().inflate(radius))) {
            if (!e.isAlive() || e == owner || (owner != null && (owner.isAlliedTo(e) || e.isAlliedTo(owner)))) continue;
            if ((owner == null || owner instanceof RimecasterLichEntity)
                    && (e instanceof RimecasterLichEntity || e.getPersistentData().getBoolean("goetyarcana.rime_summon"))) continue;

            if (core && e.getBoundingBox().distanceToSqr(impact.position()) > radius * radius) continue;
            boolean shatter = playerCast && (e.getTicksFrozen() > 0 || e.hasEffect(MobEffects.MOVEMENT_SLOWDOWN));
            if (OmniforgeGuests.allied(owner, e)) continue;
            var source = playerCast || OmniforgeGuests.guest(owner) ? ModDamageTypes.source(server, ModDamageTypes.FROST_SPLASH, impact, owner)
                    : server.damageSources().magic();
            float shield = e instanceof RimecasterLichEntity lich ? lich.getShieldHp() : 0.0F;
            boolean hurt = e.hurt(source, damage + (shatter ? 3.0F : 0.0F));
            // Shield absorption returns false even when the hit removed shield HP.
            if (!hurt && !(e instanceof RimecasterLichEntity lich && lich.getShieldHp() < shield)) continue;
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, slowTicks, slowLevel));
            if (playerCast) {
                e.setTicksFrozen(Math.min(300, e.getTicksFrozen() + 100));
                if (shatter) {
                    shattered = true;
                    FrostPhase2Visuals.onShatterBurst(e.getX(), e.getY() + 0.8D, e.getZ(), 2.6F);
                }
            }
        }
        if (core && shattered) {
            server.playSound(null, impact.blockPosition(), ModSounds.FROST_SHATTER_BURST.get(),
                    SoundSource.PLAYERS, 1.0F, 1.0F);
        }
    }

    public void launch(Vec3 velocity) {
        this.launched = true;
        this.aim(velocity);
    }

    private void aim(Vec3 velocity) {
        this.setDeltaMovement(velocity);
        this.setYRot((float) Math.toDegrees(Math.atan2(velocity.x, velocity.z)));
        this.setXRot((float) -Math.toDegrees(Math.atan2(velocity.horizontalDistance(), -velocity.y)));
    }

    private void tickLaunched(ServerLevel server) {
        Vec3 start = this.position();
        Vec3 velocity = this.getDeltaMovement();
        Vec3 end = start.add(velocity);
        if (!server.hasChunkAt(net.minecraft.core.BlockPos.containing(end)) || this.tickCount > 30) {
            this.discard();
            return;
        }
        var hit = server.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        this.setPos(hit.getLocation());
        if (hit.getType() == HitResult.Type.BLOCK) {
            FrostEliteVisuals.onIcicleImpact(this.getX(), this.getY(), this.getZ());
            hitArea(server, this, this.shooter, 1.6D, 5.0F, 60, 0);
            this.discard();
        } else {
            this.launch(velocity.add(0, -0.025D, 0));
        }
    }

    public void setRimefallTarget(double y, int potency) {
        this.targetY = y;
        this.rimefallDamage = 11.0F + potency * 2.0F;
        if (this.shooter instanceof Player) this.entityData.set(CORE_IMPACT_Y, (float) y);
    }

    public void setTargetY(double y) {
        this.targetY = y;
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(CORE_IMPACT_Y, Float.NaN);
        this.entityData.define(MODE, NORMAL);
    }

    public void setCounterable(boolean counterable) {
        this.counterable = counterable;
    }

    public boolean isCounterable() {
        return this.counterable && !this.isRemoved();
    }

    @Override
    public boolean isPickable() {
        // READY is set only after landing. The client has no local landing simulation.
        return this.entityData.get(MODE) == READY && !this.isRemoved();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.isPickable() || !(source.getDirectEntity() instanceof Player player)
                || !player.isAlive() || player.isSpectator()) return false;
        if (this.level() instanceof ServerLevel server) {
            if (this.landedTicks < 5) return false;
            this.startCounter(server, player);
        }
        return true;
    }

    private void startCounter(ServerLevel server, Player player) {
        if (this.shooter == null && this.shooterId != null
                && server.getEntity(this.shooterId) instanceof LivingEntity owner) this.shooter = owner;
        RimecasterLichEntity target = null;
        if (this.shooter instanceof RimecasterLichEntity lich && lich.isAlive() && !lich.isDying()
                && lich.level() == server && this.distanceToSqr(lich) <= 28 * 28) {
            target = lich;
        } else {
            double best = 28 * 28;
            for (var other : server.getEntitiesOfClass(RimecasterLichEntity.class, this.getBoundingBox().inflate(28))) {
                double d = this.distanceToSqr(other);
                if (other.isAlive() && !other.isDying() && d <= best) {
                    best = d;
                    target = other;
                }
            }
        }
        server.playSound(null, this.blockPosition(), ModSounds.FROST_SHATTER_BURST.get(),
                SoundSource.PLAYERS, 0.9F, 1.25F);
        FrostEliteVisuals.onIcicleImpact(this.getX(), this.getY() + 0.5D, this.getZ());
        if (target == null) {
            server.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 0.5D, this.getZ(),
                    16, 0.35D, 0.45D, 0.35D, 0.08D);
            this.discard();
            return;
        }
        this.counterable = false;
        this.counterTarget = target;
        this.counterTargetId = target.getUUID();
        this.counterPlayer = player;
        this.counterPlayerId = player.getUUID();
        this.counterTicks = 0;
        this.entityData.set(MODE, RETURNING);
        this.setPos(this.getX(), this.getY() + 0.85D, this.getZ());
        this.aim(this.toChest().normalize().scale(COUNTER_SPEED));
        this.hasImpulse = true;
    }

    private Vec3 toChest() {
        return this.counterTarget.position().add(0, 1.4D, 0).subtract(this.position().add(0, PIVOT_Y, 0));
    }

    private void tickCounter(ServerLevel server) {
        if (this.counterTarget == null && this.counterTargetId != null
                && server.getEntity(this.counterTargetId) instanceof RimecasterLichEntity lich) {
            this.counterTarget = lich;
        }
        if (this.counterPlayer == null && this.counterPlayerId != null) {
            this.counterPlayer = server.getPlayerByUUID(this.counterPlayerId);
        }
        RimecasterLichEntity target = this.counterTarget;
        if (target == null || target.level() != server || !target.isAlive() || target.isDying()) {
            this.discard();
            return;
        }
        this.counterTicks++;
        Vec3 delta = this.toChest();
        double remaining = delta.length() - TIP_LENGTH;
        if (remaining > 0) {
            Vec3 velocity = delta.normalize().scale(Math.min(remaining, COUNTER_SPEED));
            this.aim(velocity);
            this.setPos(this.position().add(velocity));
            this.hasImpulse = true;
        }
        if (remaining <= COUNTER_SPEED) {
            Vec3 impact = target.position().add(0, 1.4D, 0);
            target.hurt(ModDamageTypes.source(server, ModDamageTypes.FROST_SPLASH, this, this.counterPlayer), COUNTER_DAMAGE);
            server.playSound(null, impact.x, impact.y, impact.z, ModSounds.FROST_SHATTER_BURST.get(),
                    SoundSource.PLAYERS, 0.9F, 1.25F);
            FrostPhase2Visuals.onShatterBurst(impact.x, impact.y, impact.z, 2.2F);
            this.discard();
        } else if (this.counterTicks >= 30) {
            this.discard();
        }
    }

    private void advanceCounterVisual() {
        // Plain Entity has no projectile motion between server updates. Keep the renderer
        // in its airborne pose and point the tip down the actual velocity vector.
        Vec3 velocity = this.getDeltaMovement();
        if (velocity.lengthSqr() < 1.0E-6D) return;
        this.aim(velocity);
        this.yRotO = this.getYRot();
        this.xRotO = this.getXRot();
        this.setPos(this.position().add(velocity));
    }

    private void counterParticles(byte mode) {
        boolean flying = mode == RETURNING;
        if (!flying && this.tickCount % 3 != 0) return;
        Vec3 base = this.position().add(0, flying ? PIVOT_Y : 0.35D, 0);
        if (flying) base = base.subtract(this.getDeltaMovement().normalize().scale(0.55D));
        int count = flying ? 4 : 2 + this.random.nextInt(2);
        for (int i = 0; i < count; i++) {
            double dx = (this.random.nextDouble() - 0.5D) * 0.8D;
            double dz = (this.random.nextDouble() - 0.5D) * 0.8D;
            this.level().addParticle(ICE_DUST, base.x + dx, base.y + this.random.nextDouble() * 0.6D,
                    base.z + dz, 0, 0.09D, 0);
        }
        this.level().addParticle(ParticleTypes.SNOWFLAKE, base.x, base.y, base.z, 0, 0.12D, 0);
    }

    public boolean isRimefallCore() {
        return Float.isFinite(this.entityData.get(CORE_IMPACT_Y));
    }

    private void trail() {
        for (int i = 0; i < 6; i++) {
            double angle = (this.tickCount + i) * 1.05D;
            double dx = Math.cos(angle);
            double dz = Math.sin(angle);
            this.level().addParticle(i % 3 == 0 ? ParticleTypes.SNOWFLAKE : ICE_DUST,
                    this.getX() + dx * 0.64D, this.getY() + 3.7D + this.random.nextDouble() * 1.8D,
                    this.getZ() + dz * 0.64D, dx * 0.04D, 0.12D, dz * 0.04D);
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id != CORE_IMPACT) {
            super.handleEntityEvent(id);
            return;
        }
        // One event per impact. Each tracking client draws the expanding ring locally.
        for (int i = 0; i < 48; i++) {
            double angle = Math.PI * 2.0D * i / 48;
            double dx = Math.cos(angle);
            double dz = Math.sin(angle);
            double x = this.getX() + dx * 0.65D;
            double z = this.getZ() + dz * 0.65D;
            this.level().addParticle(ParticleTypes.SNOWFLAKE, x, this.entityData.get(CORE_IMPACT_Y) + 0.25D, z,
                    dx * 0.46D, 0.08D, dz * 0.46D);
            this.level().addParticle(ICE_DUST, x, this.entityData.get(CORE_IMPACT_Y) + 0.25D, z,
                    dx * 0.52D, 0.03D, dz * 0.52D);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            if (this.isRimefallCore()) this.trail();
            byte mode = this.entityData.get(MODE);
            if (mode == RETURNING) this.advanceCounterVisual();
            if (mode == READY || mode == RETURNING) this.counterParticles(mode);
            return;
        }
        if (!(this.level() instanceof ServerLevel server)) return;
        if (this.entityData.get(MODE) == RETURNING) {
            this.tickCounter(server);
            return;
        }
        if (this.landed) {
            if (!this.isPickable() || ++this.landedTicks >= STAKE_LIFETIME) {
                this.discard();
                return;
            }
            return;
        }
        if (this.shooter == null && this.shooterId != null) {
            if (!(server.getEntity(this.shooterId) instanceof LivingEntity owner)) {
                this.discard();
                return;
            }
            this.shooter = owner;
        }
        if (this.tickCount > 200) {
            this.discard();
            return;
        }
        if (this.launched) {
            this.tickLaunched(server);
            return;
        }
        // Eleven ticks of flight keep the impact inside the initial 25-tick slow.
        double ny = this.getY() - (this.rimefallDamage > 0 ? 1.1D : 0.9D);
        if (ny <= this.targetY + 0.2D) {
            this.setPos(this.getX(), this.targetY, this.getZ());
            this.landed = true;
            this.landedTicks = 0;
            FrostEliteVisuals.onIcicleImpact(this.getX(), this.getY(), this.getZ());
            server.playSound(null, this.blockPosition(),
                    ModSounds.FROST_RIMECASTER_ICICLE_CAST.get(), SoundSource.HOSTILE, 0.8F, 1.2F);
            if (this.rimefallDamage > 0) {
                if (this.isRimefallCore()) server.broadcastEntityEvent(this, CORE_IMPACT);
                hitArea(server, this, this.shooter, 4.2D, this.rimefallDamage, 100, 2);
            } else {
                hitArea(server, this, this.shooter, 1.6D, 5.0F, 60, 0);
            }
            if (this.counterable && this.shooter instanceof RimecasterLichEntity lich
                    && lich.isAlive() && !lich.isDying() && lich.hasShield()) {
                this.entityData.set(MODE, READY);
            } else {
                this.discard();
            }
        } else {
            this.setPos(this.getX(), ny, this.getZ());
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.shooterId = tag.hasUUID("Shooter") ? tag.getUUID("Shooter") : null;
        this.launched = tag.getBoolean("launched");
        this.rimefallDamage = tag.getFloat("RimefallDamage");
        this.targetY = tag.getDouble("targetY");
        if (tag.getBoolean("RimefallCore")) this.entityData.set(CORE_IMPACT_Y, (float) this.targetY);
        this.landed = tag.getBoolean("landed");
        this.landedTicks = tag.getInt("landedTicks");
        this.counterable = tag.getBoolean("counterable");
        this.counterTicks = tag.getInt("counterTicks");
        this.counterTargetId = tag.hasUUID("counterTarget") ? tag.getUUID("counterTarget") : null;
        this.counterPlayerId = tag.hasUUID("counterPlayer") ? tag.getUUID("counterPlayer") : null;
        if (this.counterTargetId != null) this.entityData.set(MODE, RETURNING);
        else if (this.landed && this.counterable) this.entityData.set(MODE, READY);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (this.shooterId != null) tag.putUUID("Shooter", this.shooterId);
        tag.putBoolean("launched", this.launched);
        tag.putFloat("RimefallDamage", this.rimefallDamage);
        tag.putBoolean("RimefallCore", this.isRimefallCore());
        tag.putDouble("targetY", this.targetY);
        tag.putBoolean("landed", this.landed);
        tag.putInt("landedTicks", this.landedTicks);
        tag.putBoolean("counterable", this.counterable);
        tag.putInt("counterTicks", this.counterTicks);
        if (this.counterTargetId != null) tag.putUUID("counterTarget", this.counterTargetId);
        if (this.counterPlayerId != null) tag.putUUID("counterPlayer", this.counterPlayerId);
    }
}
