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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;

/** 天降冰锥：纯 Entity（无 AI、无假血条），手动下落；落地后停留 1.5 秒，玩家靠近/触碰即碎。 */
public class FallingIcicleEntity extends Entity {

    private static final EntityDataAccessor<Float> CORE_IMPACT_Y =
            SynchedEntityData.defineId(FallingIcicleEntity.class, EntityDataSerializers.FLOAT);
    private static final byte CORE_IMPACT = 61;
    private static final DustParticleOptions ICE_DUST =
            new DustParticleOptions(new Vector3f(0.28F, 0.82F, 1.0F), 1.35F);

    private boolean launched;
    private float rimefallDamage;
    private double targetY = 64.0D;
    private boolean landed = false;
    private int landedTicks = 0;
    private int life = 80;
    private LivingEntity shooter;
    private java.util.UUID shooterId;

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
            var source = playerCast ? ModDamageTypes.source(server, ModDamageTypes.FROST_SPLASH, impact, owner)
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
            return;
        }
        if (this.shooter == null && this.shooterId != null && this.level() instanceof ServerLevel server) {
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
        if (this.launched && this.level() instanceof ServerLevel server) {
            this.tickLaunched(server);
            return;
        }
        if (!this.landed) {
            // Eleven ticks of flight keep the impact inside the initial 25-tick slow.
            double ny = this.getY() - (this.rimefallDamage > 0 ? 1.1D : 0.9D);
            if (ny <= this.targetY + 0.2D) {
                this.setPos(this.getX(), this.targetY, this.getZ());
                this.landed = true;
                this.landedTicks = 0;
                if (this.level() instanceof ServerLevel server) {
                    FrostEliteVisuals.onIcicleImpact(this.getX(), this.getY(), this.getZ());
                    server.playSound(null, this.blockPosition(),
                            ModSounds.FROST_RIMECASTER_ICICLE_CAST.get(), SoundSource.HOSTILE, 0.8F, 1.2F);
                    if (this.rimefallDamage > 0) {
                        if (this.isRimefallCore()) server.broadcastEntityEvent(this, CORE_IMPACT);
                        hitArea(server, this, this.shooter, 4.2D, this.rimefallDamage, 100, 2);
                    } else {
                        hitArea(server, this, this.shooter, 1.6D, 5.0F, 60, 0);
                    }
                    if (this.rimefallDamage > 0 || this.shooter instanceof Player) this.discard();
                }
            } else {
                this.setPos(this.getX(), ny, this.getZ());
            }
            return;
        }
        this.landedTicks++;
        if (this.level() instanceof ServerLevel server && this.landedTicks > 8) {
            // 玩家靠近可敲碎（对附近霜巫造成寒冰飞溅削盾）
            boolean broken = this.shooter instanceof RimecasterLichEntity && !server.getEntitiesOfClass(Player.class,
                    this.getBoundingBox().inflate(1.3D)).isEmpty();
            if (broken || this.landedTicks > this.life) {
                if (broken) {
                    for (RimecasterLichEntity lich : server.getEntitiesOfClass(
                            RimecasterLichEntity.class, new AABB(this.position(), this.position()).inflate(4.0D))) {
                        lich.hurt(ModDamageTypes.source(server, ModDamageTypes.FROST_SPLASH, null, null), 15.0F);
                    }
                }
                this.discard();
            }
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
    }
}
