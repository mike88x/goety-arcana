package com.goetyarcana.entity;

import com.goetyarcana.registry.ModItems;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;
import java.util.UUID;

public final class DreamMantaEntity extends Mob {
    private static final EntityDataAccessor<Optional<UUID>> OWNER =
            SynchedEntityData.defineId(DreamMantaEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> LANDING =
            SynchedEntityData.defineId(DreamMantaEntity.class, EntityDataSerializers.BOOLEAN);
    private int landingTicks;
    private float course;

    public DreamMantaEntity(EntityType<? extends DreamMantaEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 24).add(Attributes.MOVEMENT_SPEED, 0.32);
    }

    @Override protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(OWNER, Optional.empty());
        entityData.define(LANDING, false);
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        entityData.get(OWNER).ifPresent(id -> tag.putUUID("Owner", id));
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Owner")) entityData.set(OWNER, Optional.of(tag.getUUID("Owner")));
    }

    @Override protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (entityData.get(OWNER).isEmpty() && stack.is(ModItems.DREAM_BLOOM.get())) {
            if (level() instanceof ServerLevel server) {
                entityData.set(OWNER, Optional.of(player.getUUID()));
                setPersistenceRequired();
                if (!player.getAbilities().instabuild) stack.shrink(1);
                server.sendParticles(ParticleTypes.HEART, getX(), getY() + 1, getZ(), 8, 0.6, 0.3, 0.6, 0);
                playSound(ModSounds.DREAM_MANTA_CALL.get(), 1, 1);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (stack.isEmpty() && !isVehicle() && entityData.get(OWNER).filter(player.getUUID()::equals).isPresent()) {
            if (!level().isClientSide) player.startRiding(this);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    @Override public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof Player p ? p : null;
    }

    @Override public boolean removeWhenFarAway(double distanceSquared) {
        return entityData.get(OWNER).isEmpty() && distanceSquared > 160 * 160;
    }

    @Override public boolean checkSpawnObstruction(LevelReader level) { return level.isUnobstructed(this); }
    public boolean isGliding() { return !onGround() && !isInWater(); }
    @Override public boolean causeFallDamage(float distance, float multiplier, DamageSource source) { return false; }
    @Override public boolean canBreatheUnderwater() { return true; }

    // Renewed by the temple boundary while inside. Sync to the controlling client.
    public void requireLanding() {
        landingTicks = 10;
        entityData.set(LANDING, true);
    }

    @Override public void tick() {
        super.tick();
        fallDistance = 0;
        if (!level().isClientSide) {
            if (landingTicks > 0 && --landingTicks == 0) entityData.set(LANDING, false);
            if (isVehicle() && isGliding() && tickCount % 50 == 0)
                playSound(ModSounds.DREAM_MANTA_FLAP.get(), 0.4F, 1);
        }
    }

    // Stop at the first solid floor so water below an island cannot lift a rider.
    private double waterGap() {
        for (int i = 0; i <= 5; i++) {
            BlockPos pos = blockPosition().below(i);
            if (level().getFluidState(pos).is(FluidTags.WATER)) return getY() - pos.getY() - 1;
            if (!level().getBlockState(pos).getCollisionShape(level(), pos).isEmpty()) break;
        }
        return Double.POSITIVE_INFINITY;
    }

    private double groundOrWaterGap() {
        for (int i = 0; i <= 14; i++) {
            BlockPos pos = blockPosition().below(i);
            if (level().getFluidState(pos).is(FluidTags.WATER)
                    || !level().getBlockState(pos).getCollisionShape(level(), pos).isEmpty())
                return getY() - pos.getY() - 1;
        }
        return getY() - level().getSeaLevel();
    }

    private Player findBloomPlayer() {
        Player best = null;
        double bestDist = 24.0 * 24.0;
        for (Player p : level().players()) {
            if (!p.isAlive() || p.isSpectator()) continue;
            if (!p.getMainHandItem().is(ModItems.DREAM_BLOOM.get())
                    && !p.getOffhandItem().is(ModItems.DREAM_BLOOM.get())) continue;
            double d = p.distanceToSqr(this);
            if (d <= bestDist) {
                bestDist = d;
                best = p;
            }
        }
        return best;
    }

    @Override public void travel(Vec3 input) {
        if (!isControlledByLocalInstance() || !isAlive()) return;
        boolean landing = entityData.get(LANDING);
        double gap = waterGap();
        boolean sea = gap <= 3;
        double lift = sea ? Mth.clamp((1.6 - gap) * 0.16, -0.12, 0.22) : -0.055;
        Vec3 horizontal;
        if (getControllingPassenger() instanceof Player player) {
            setYRot(player.getYRot());
            setXRot(player.getXRot() * 0.25F);
            double speed = landing ? 0.20 : sea ? 1.05 : 0.72;
            horizontal = new Vec3(player.xxa * 0.65, 0, player.zza).scale(speed)
                    .yRot(-getYRot() * Mth.DEG_TO_RAD);
            if (!landing && level().isClientSide && com.goetyarcana.client.ClientEvents.mantaAscending())
                lift = 0.34;
        } else {
            Player lured = !landing ? findBloomPlayer() : null;
            if (lured != null) {
                Vec3 target = new Vec3(lured.getX(), lured.getEyeY() + 1.0, lured.getZ());
                Vec3 to = target.subtract(position());
                double horizDist = Math.hypot(to.x, to.z);
                float dstYaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0F;
                setYRot(Mth.rotLerp(0.14F, getYRot(), dstYaw));
                horizontal = horizDist > 2.8
                        ? new Vec3(to.x, 0, to.z).normalize().scale(0.28)
                        : Vec3.ZERO;
                lift = Mth.clamp(to.y * 0.18, -0.18, 0.22);
                if (level() instanceof ServerLevel server && to.lengthSqr() <= 3.2 * 3.2 && tickCount % 45 == 0) {
                    playSound(ModSounds.DREAM_MANTA_CALL.get(), 0.45F, 1.12F);
                    server.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 0.4, getZ(), 2, 0.4, 0.2, 0.4, 0.01);
                }
            } else {
                if (tickCount % 80 == 1 || horizontalCollision) course = random.nextFloat() * 360;
                setYRot(Mth.rotLerp(0.08F, getYRot(), course));
                boolean wild = entityData.get(OWNER).isEmpty();
                horizontal = Vec3.directionFromRotation(0, getYRot()).scale(wild ? 0.16 : 0);
                if (wild && !landing) {
                    double alt = groundOrWaterGap();
                    if (alt < 6.0) lift = 0.10;
                    else if (alt > 10.0) lift = -0.06;
                    else lift = 0.02 * Math.sin(tickCount * 0.06);
                }
            }
        }
        if (landing) lift = gap <= 1 ? Math.max(0, lift) : -0.16;
        yBodyRot = yHeadRot = getYRot();
        Vec3 velocity = getDeltaMovement().lerp(horizontal.add(0, lift, 0), 0.32);
        double dy = Math.min(velocity.y, Math.max(-0.16, 155 - getY()));
        setDeltaMovement(velocity.x, dy, velocity.z);
        move(MoverType.SELF, getDeltaMovement());
        calculateEntityAnimation(true);
    }
}
