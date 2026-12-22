package com.goetyarcana.entity;

import com.goetyarcana.network.DreamAbyssFxPacket;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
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
    private int idle, cooldown, fading;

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
        if (cooldown > 0) cooldown--;
        idle++;
        // Negative entries expire unless the same player is still looking this tick.
        watching.replaceAll((id, ticks) -> -ticks);
        int longest = 0;
        ServerPlayer focus = null;
        for (ServerPlayer p : server.players()) {
            if (p.isSpectator() || !p.isAlive() || distanceToSqr(p) > 32 * 32) continue;
            Vec3 toEye = getBoundingBox().getCenter().subtract(p.getEyePosition()).normalize();
            if (p.getLookAngle().dot(toEye) <= 0.985 || !p.hasLineOfSight(this)) continue;
            idle = 0;
            if (cooldown > 0) continue;
            int ticks = 1 - watching.getOrDefault(p.getUUID(), 0);
            watching.put(p.getUUID(), ticks);
            if (ticks >= 20 && ticks <= 64 && ticks % 4 == 0) {
                int pct = 25 + (ticks - 20) * 70 / 44;
                new DreamAbyssFxPacket(3, new BlockPos(pct, 0, 0), false).send(p);
            }
            if (ticks == 20 || ticks == 48) {
                p.playNotifySound(ModSounds.DREAM_GAZER_STARE.get(), getSoundSource(), 1, 1);
            }
            if (ticks > longest) {
                longest = ticks;
                focus = p;
            }
        }
        watching.values().removeIf(t -> t < 0);
        entityData.set(STARE, Math.min(1F, Math.max(0, longest - 15) / 50F));
        if (focus != null) {
            lookAt(focus, 90, 90);
            yBodyRot = getYRot();
            if (longest >= 65 && startle(focus)) {
                new DreamAbyssFxPacket(3, new BlockPos(100, 0, 0), true).send(focus);
                watching.clear();
                cooldown = 120;
            }
        }
        if (idle >= lifetime) fading = 50;
    }

    private boolean startle(ServerPlayer player) {
        Vec3 look = player.getLookAngle();
        for (double d : new double[]{3, 2.5, 3.5}) {
            Vec3 dest = player.getEyePosition().add(look.scale(d)).add(0, -getBbHeight() / 2, 0);
            var box = getBoundingBox().move(dest.subtract(position()));
            if (!level().getWorldBorder().isWithinBounds(box) || !level().noCollision(this, box)
                    || level().containsAnyLiquid(box)) continue;
            teleportTo(dest.x, dest.y, dest.z);
            if (!player.isCreative()) {
                player.push(-0.36 * look.x, 0.15, -0.36 * look.z);
                player.hurtMarked = true;
            }
            return true;
        }
        return false;
    }
}
