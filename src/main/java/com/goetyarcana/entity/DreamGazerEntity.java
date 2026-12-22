package com.goetyarcana.entity;

import com.goetyarcana.network.DreamAbyssFxPacket;
import com.goetyarcana.registry.ModEffects;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

// Natural spawning and the supplied MobRenderer require a Mob. Its health never participates in combat.
public final class DreamGazerEntity extends Mob {

    /** Mob 默认返回 false；这两个敌对生物是 Mob 直系，需要显式声明才会在和平模式被清除。 */
    @Override
    protected boolean shouldDespawnInPeaceful() {
        return true;
    }
    private static final EntityDataAccessor<Float> STARE =
            SynchedEntityData.defineId(DreamGazerEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> FADE =
            SynchedEntityData.defineId(DreamGazerEntity.class, EntityDataSerializers.FLOAT);
    private final Map<UUID, Integer> watching = new HashMap<>();
    private final int lifetime = 600 + random.nextInt(301);
    private enum Stage { IDLE, STALKING, CREEPING, PRESSURE, LURKING, JUMPSCARE }
    private Stage stage = Stage.IDLE;
    private int idle, stageTicks, fading;
    private UUID targetPlayer;
    private boolean lurkArmed;
    private float lurkArmedYaw;

    public DreamGazerEntity(EntityType<? extends DreamGazerEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() { return Mob.createMobAttributes(); }
    @Override protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(STARE, 0F);
        entityData.define(FADE, 1F);
    }

    public float getStareIntensity() { return entityData.get(STARE); }
    public boolean isActiveHaunt() { return stage != Stage.IDLE; }
    @Override public boolean removeWhenFarAway(double distanceSquared) {
        return !isActiveHaunt() && distanceSquared > 64 * 64;
    }
    public float getFadeAlpha() { return entityData.get(FADE); }
    @Override public boolean isInvulnerable() { return true; }
    @Override public boolean isAttackable() { return false; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean shouldBeSaved() { return stage == Stage.IDLE && super.shouldBeSaved(); }
    @Override public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) { return false; }
    @Override public void setHealth(float ignored) { super.setHealth(getMaxHealth()); }
    @Override public void kill() { discard(); }
    @Override public void die(DamageSource source) { hurt(source, 0); }
    @Override public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD)) discard();
        return false;
    }

    @Override public void travel(Vec3 input) { setDeltaMovement(Vec3.ZERO); }

    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server) || isRemoved()) return;
        if (fading > 0) {
            entityData.set(FADE, --fading / 50F);
            if (fading == 0) {
                playSound(ModSounds.DREAM_GAZER_VANISH.get(), 1, 1);
                discard();
            }
            return;
        }
        if (stage == Stage.IDLE) {
            tickIdle(server);
            return;
        }
        ServerPlayer player = server.getServer().getPlayerList().getPlayer(targetPlayer);
        if (player == null || player.level() != server || !player.isAlive() || player.isSpectator()
                || distanceToSqr(player) > 64 * 64) {
            discard();
            return;
        }
        stageTicks++;
        switch (stage) {
            case STALKING -> tickStalking(player);
            case CREEPING -> tickCreeping(player);
            case PRESSURE -> tickPressure(player);
            case LURKING -> tickLurking(player);
            case JUMPSCARE -> {
                if (stageTicks >= 10) discard();
            }
        }
    }

    private void tickIdle(ServerLevel server) {
        idle++;
        watching.replaceAll((id, ticks) -> ticks - 1);
        ServerPlayer focus = null;
        int longest = 0;
        for (ServerPlayer player : server.players()) {
            if (player.isSpectator() || !player.isAlive() || distanceToSqr(player) > 36 * 36
                    || player.hasEffect(ModEffects.DREAM_GLITCH.get())) continue;
            Vec3 direction = getBoundingBox().getCenter().subtract(player.getEyePosition()).normalize();
            if (player.getLookAngle().dot(direction) <= 0.965 || !player.hasLineOfSight(this)) continue;
            idle = 0;
            // Undo this tick's decay and add one for each player still watching.
            int ticks = watching.getOrDefault(player.getUUID(), -1) + 2;
            watching.put(player.getUUID(), ticks);
            if (ticks > longest) {
                longest = ticks;
                focus = player;
            }
        }
        watching.values().removeIf(t -> t <= 0);
        entityData.set(STARE, 0.15F * longest / 20F);
        if (focus != null) face(focus);
        if (longest >= 20) {
            var nearby = server.getEntitiesOfClass(DreamGazerEntity.class, getBoundingBox().inflate(144));
            if (nearby.stream().anyMatch(DreamGazerEntity::isActiveHaunt)) {
                discard();
                return;
            }
            for (DreamGazerEntity other : nearby) {
                if (other != this) other.discard();
            }
            targetPlayer = focus.getUUID();
            watching.clear();
            stage = Stage.STALKING;
            stageTicks = 0;
        } else if (idle >= lifetime) fading = 50;
    }

    private void face(ServerPlayer player) {
        lookAt(player, 180, 90);
        yBodyRot = yHeadRot = getYRot();
    }

    private void followFront(ServerPlayer player, double distance, double sway, double speed, double lerp) {
        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 destination = player.getEyePosition().add(forward.yRot((float) (sway * Math.sin(stageTicks * speed)))
                .scale(distance)).add(0, -getBbHeight() / 2, 0);
        move(MoverType.SELF, destination.subtract(position()).scale(lerp));
        face(player);
    }

    private void signal(ServerPlayer player, int pct, int mode) {
        new DreamAbyssFxPacket(3, new BlockPos(pct, mode, 0), false).send(player);
    }

    private void tickStalking(ServerPlayer player) {
        followFront(player, 12.5 + 1.5 * Math.sin(stageTicks * 0.04), 0.55, 0.03, 0.10);
        entityData.set(STARE, 0.15F + 0.20F * stageTicks / 240F);
        if (stageTicks == 20 || stageTicks == 90 || stageTicks == 160 || stageTicks == 220)
            signal(player, 16 + (stageTicks / 70) * 6, 3);
        if (stageTicks == 180) {
            player.playNotifySound(ModSounds.DREAM_GAZER_STARE.get(), getSoundSource(), 0.45F, 0.85F);
            signal(player, 32, 2);
        }
        if (stageTicks >= 240) {
            stage = Stage.CREEPING;
            stageTicks = 0;
            signal(player, 38, 2);
        }
    }

    private void tickCreeping(ServerPlayer player) {
        followFront(player, 9.0 + 1.5 * Math.sin(stageTicks * 0.06), 0.45, 0.05, 0.13);
        entityData.set(STARE, 0.35F + 0.33F * stageTicks / 320F);
        if (stageTicks % 28 == 0)
            signal(player, 38 + stageTicks * 24 / 308, stageTicks % 56 == 0 ? 2 : 0);
        if (stageTicks == 80 || stageTicks == 190 || stageTicks == 280)
            new DreamAbyssFxPacket(4, blockPosition(), false).send(player);
        if (stageTicks == 60 || stageTicks == 180 || stageTicks == 290) {
            float volume = 0.65F + 0.20F * (stageTicks - 60) / 230F;
            player.playNotifySound(ModSounds.DREAM_GAZER_STARE.get(), getSoundSource(), volume, 0.92F);
        }
        if (stageTicks >= 320) {
            stage = Stage.PRESSURE;
            stageTicks = 0;
            tickPressure(player);
        }
    }

    private void tickPressure(ServerPlayer player) {
        if (stageTicks >= 320) {
            stage = Stage.LURKING;
            stageTicks = 0;
            lurkArmed = false;
            signal(player, 0, 3);
            player.playNotifySound(ModSounds.DREAM_GAZER_VANISH_EERIE.get(), getSoundSource(), 1, 1);
            setInvisible(true);
            tickLurking(player);
            return;
        }
        followFront(player, 5.2 + Math.sin(stageTicks * 0.09), 0.32, 0.09, 0.18);
        entityData.set(STARE, 0.68F + 0.32F * stageTicks / 320F);
        if (stageTicks % 20 == 0) signal(player, 68 + stageTicks * 27 / 300, 0);
        if (stageTicks % 32 == 0) new DreamAbyssFxPacket(4, blockPosition(), false).send(player);
        if (stageTicks % 80 == 0)
            player.playNotifySound(ModSounds.DREAM_GAZER_STARE.get(), getSoundSource(), 1, 1);
    }

    private void tickLurking(ServerPlayer player) {
        Vec3 behind = player.getEyePosition().subtract(Vec3.directionFromRotation(0, player.getYRot()).scale(3.0));
        setPos(behind.add(0, -getBbHeight() / 2, 0));
        if (!lurkArmed && stageTicks >= 80) {
            lurkArmed = true;
            lurkArmedYaw = player.getYRot();
        }
        if (stageTicks == 150 || stageTicks == 240) signal(player, 20, 3);
        if (lurkArmed && (Math.abs(Mth.wrapDegrees(player.getYRot() - lurkArmedYaw)) >= 55F || stageTicks >= 360))
            jumpscare(player);
    }

    private void jumpscare(ServerPlayer player) {
        stage = Stage.JUMPSCARE;
        stageTicks = 0;
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 wall = level().clip(new ClipContext(eye, eye.add(look.scale(1.9)), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player)).getLocation();
        // In very tight spaces keep the eye on the player's side of the wall.
        Vec3 center = eye.add(look.scale(Math.min(1.3, Math.max(0, eye.distanceTo(wall) - 0.3))));
        for (double distance : new double[]{1.9, 1.6, 1.3}) {
            if (distance > eye.distanceTo(wall) + 0.001) continue;
            Vec3 point = eye.add(look.scale(distance));
            var box = getBoundingBox().move(point.subtract(getBoundingBox().getCenter()));
            if (level().getWorldBorder().isWithinBounds(box) && !level().getBlockCollisions(this, box).iterator().hasNext()) {
                center = point;
                break;
            }
        }
        teleportTo(center.x, center.y - getBbHeight() / 2, center.z);
        setInvisible(false);
        face(player);
        new DreamAbyssFxPacket(4, BlockPos.containing(center), true).send(player);
        new DreamAbyssFxPacket(3, new BlockPos(100, 1, 0), true).send(player);
        player.playNotifySound(ModSounds.DREAM_GAZER_JUMPSCARE.get(), getSoundSource(), 1, 1);
        player.addEffect(new MobEffectInstance(ModEffects.DREAM_GLITCH.get(), 600 + random.nextInt(1801)), this);
    }
}
