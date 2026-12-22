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
    private final int lifetime = 240 + random.nextInt(61);
    private enum Stage { IDLE, LOCKED, LURKING, JUMPSCARE }
    private Stage stage = Stage.IDLE;
    private int idle, stageTicks, fading;
    private UUID targetPlayer;
    private float lurkStartYaw;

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
                || distanceToSqr(player) > 48 * 48) {
            discard();
            return;
        }
        stageTicks++;
        switch (stage) {
            case LOCKED -> tickLocked(player);
            case LURKING -> tickLurking(player);
            case JUMPSCARE -> {
                if (stageTicks >= 8) discard();
            }
        }
    }

    private void tickIdle(ServerLevel server) {
        idle++;
        watching.replaceAll((id, ticks) -> ticks - 1);
        ServerPlayer focus = null;
        int longest = 0;
        for (ServerPlayer player : server.players()) {
            if (player.isSpectator() || !player.isAlive() || distanceToSqr(player) > 32 * 32) continue;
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
        entityData.set(STARE, longest / 16F);
        if (focus != null) face(focus);
        if (longest >= 16) {
            targetPlayer = focus.getUUID();
            watching.clear();
            stage = Stage.LOCKED;
            stageTicks = 0;
            tickLocked(focus);
        } else if (idle >= lifetime) fading = 50;
    }

    private void face(ServerPlayer player) {
        lookAt(player, 180, 90);
        yBodyRot = yHeadRot = getYRot();
    }

    private void tickLocked(ServerPlayer player) {
        if (stageTicks >= 60) {
            stage = Stage.LURKING;
            stageTicks = 0;
            lurkStartYaw = player.getYRot();
            player.playNotifySound(ModSounds.DREAM_GAZER_VANISH_EERIE.get(), getSoundSource(), 1, 1);
            setInvisible(true);
            tickLurking(player);
            return;
        }
        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 destination = player.getEyePosition().add(forward.yRot(0.32F * Mth.sin(stageTicks * 0.09F))
                .scale(5.5 + Math.sin(stageTicks * 0.1))).add(0, -getBbHeight() / 2, 0);
        move(MoverType.SELF, destination.subtract(position()).scale(0.18));
        face(player);
        if (stageTicks % 22 == 0) new DreamAbyssFxPacket(4, blockPosition(), false).send(player);
        if (stageTicks % 16 == 0) {
            int pct = 40 + stageTicks * 52 / 48;
            new DreamAbyssFxPacket(3, new BlockPos(pct, 0, 0), false).send(player);
        }
        if (stageTicks == 20 || stageTicks == 44)
            player.playNotifySound(ModSounds.DREAM_GAZER_STARE.get(), getSoundSource(), 1, 1);
    }

    private void tickLurking(ServerPlayer player) {
        if (stageTicks >= 160 || Math.abs(Mth.wrapDegrees(player.getYRot() - lurkStartYaw)) >= 60F) {
            jumpscare(player);
            return;
        }
        Vec3 behind = player.getEyePosition().subtract(Vec3.directionFromRotation(0, player.getYRot()).scale(3.2));
        setPos(behind.add(0, -getBbHeight() / 2, 0));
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
