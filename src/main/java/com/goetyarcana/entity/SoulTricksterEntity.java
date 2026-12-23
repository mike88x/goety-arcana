package com.goetyarcana.entity;

import com.Polarice3.Goety.utils.SEHelper;
import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.registry.ModEffects;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID)
public final class SoulTricksterEntity extends Mob {

    /** Mob 默认返回 false；这两个敌对生物是 Mob 直系，需要显式声明才会在和平模式被清除。 */
    @Override
    protected boolean shouldDespawnInPeaceful() {
        return true;
    }
    private static final EntityDataAccessor<Boolean> FLEEING =
            SynchedEntityData.defineId(SoulTricksterEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> PROVOKED =
            SynchedEntityData.defineId(SoulTricksterEntity.class, EntityDataSerializers.BOOLEAN);
    private final Map<UUID, Integer> stolen = new HashMap<>();
    private int stealCount;
    private int hits, fleeTicks, energy, attackTime;
    private long lastHitTick;
    private UUID pursuer;
    private ServerPlayer interest;
    private Vec3 waypoint;
    private boolean unrestricted;
    private long damageTick = Long.MIN_VALUE;
    private float floor;

    public SoulTricksterEntity(EntityType<? extends SoulTricksterEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 10.0D);
    }

    @Override protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(FLEEING, false);
        entityData.define(PROVOKED, false);
    }

    public boolean isFleeing() { return entityData.get(FLEEING); }
    public boolean isProvoked() { return entityData.get(PROVOKED); }

    // Custom execution/void damage can also carry BYPASSES_INVULNERABILITY.
    private static boolean exempt(DamageSource source) {
        return source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD);
    }

    @Override public void kill() {
        hurt(damageSources().genericKill(), Float.MAX_VALUE);
    }

    @Override public boolean canBeAffected(MobEffectInstance effect) {
        return effect.getEffect() != ModEffects.VOID_BLAST_CURSE.get()
                && effect.getEffect() != ModEffects.EXECUTION.get() && super.canBeAffected(effect);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void clampDamage(LivingDamageEvent event) {
        if (event.getEntity() instanceof SoulTricksterEntity && !exempt(event.getSource()))
            event.setAmount(event.getAmount() > 0 ? 1F : 0F);
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || !isAlive() || !(amount > 0)) return false;
        if (exempt(source)) {
            unrestricted = true;
            try { return super.hurt(source, amount); }
            finally { unrestricted = false; }
        }
        if (isInvulnerableTo(source)) return false;
        long now = level().getGameTime();
        if (damageTick == now) {
            // Soul form replaces a pending hit. Only the unspent part of the original roll remains.
            float remaining = getHealth() - floor;
            return remaining > 0 && super.hurt(source, Math.min(1F, remaining));
        }
        if (source.getEntity() instanceof LivingEntity attacker && !(attacker instanceof Player p && p.isCreative())) {
            lastHitTick = now;
            pursuer = attacker.getUUID();
            if (++hits < 3) {
                fleeTicks = 120 + random.nextInt(41);
                entityData.set(FLEEING, true);
                playSound(ModSounds.SOUL_TRICKSTER_FLEE.get(), 0.8F, 1);
            } else {
                fleeTicks = 0;
                entityData.set(FLEEING, false);
                entityData.set(PROVOKED, true);
            }
        }
        // Roll once. A direct health supplement in the same tick shares the result.
        damageTick = now;
        boolean hit = random.nextBoolean();
        floor = getHealth() - (hit ? 1 : 0);
        return hit && super.hurt(source, 1F);
    }

    @Override public void setHealth(float hp) {
        if (!unrestricted && hp < getHealth()) {
            if (damageTick != level().getGameTime()) {
                damageTick = level().getGameTime();
                floor = getHealth() - 1;
            }
            hp = Math.max(floor, hp);
        }
        super.setHealth(hp);
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Hits", hits);
        tag.putInt("StealCount", stealCount);
        tag.putLong("LastHitTick", lastHitTick);
        tag.putInt("Flee", fleeTicks);
        if (pursuer != null) tag.putUUID("Pursuer", pursuer);
        CompoundTag ledger = new CompoundTag();
        stolen.forEach((id, count) -> ledger.putInt(id.toString(), count));
        tag.put("StolenSouls", ledger);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        unrestricted = true;
        try { super.readAdditionalSaveData(tag); }
        finally { unrestricted = false; }
        // Existing saves can already contain these effects before immunity takes effect.
        removeEffect(ModEffects.VOID_BLAST_CURSE.get());
        removeEffect(ModEffects.EXECUTION.get());
        hits = tag.getInt("Hits");
        stealCount = tag.getInt("StealCount");
        lastHitTick = tag.getLong("LastHitTick");
        fleeTicks = tag.getInt("Flee");
        entityData.set(FLEEING, fleeTicks > 0);
        entityData.set(PROVOKED, hits >= 3);
        if (tag.hasUUID("Pursuer")) pursuer = tag.getUUID("Pursuer");
        CompoundTag ledger = tag.getCompound("StolenSouls");
        stolen.clear();
        int remaining = 100;
        for (String key : ledger.getAllKeys()) {
            int amount = Math.min(remaining, ledger.getInt(key));
            if (amount > 0) {
                stolen.put(UUID.fromString(key), amount);
                remaining -= amount;
            }
        }
    }

    @Override public void die(DamageSource source) {
        // Bramble vines can call die() even if setHealth(0) was clamped.
        if (getHealth() > 0 && !exempt(source)) return;
        super.die(source);
        if (dead && level() instanceof ServerLevel server) {
            stolen.forEach((id, count) -> {
                ServerPlayer owner = server.getServer().getPlayerList().getPlayer(id);
                if (owner != null) SEHelper.increaseSouls(owner, 2 * count);
                else if (source.getEntity() instanceof ServerPlayer killer) SEHelper.increaseSouls(killer, 2 * count);
            });
            stolen.clear();
        }
    }

    private boolean eligible(LivingEntity target) {
        return target != null && target.isAlive() && target.level() == level() && distanceToSqr(target) < 32 * 32
                && !target.isSpectator() && !(target instanceof Player p
                && (p.isCreative() || DreamGazerEntity.isPlayerInJumpscareProtection(p)));
    }

    private void findInterest(ServerLevel server) {
        interest = null;
        energy = 0;
        double best = 0;
        for (ServerPlayer p : server.players()) {
            if (!eligible(p) || !hasLineOfSight(p)) continue;
            int souls = SEHelper.getSoulAmountInt(p);
            double score = souls / (4 + distanceTo(p));
            if (score > best) {
                best = score;
                interest = p;
                energy = souls;
            }
        }
    }

    private Vec3 idleFlight() {
        if (waypoint == null || tickCount % 60 == 0 || horizontalCollision || verticalCollision)
            waypoint = position().add(random.nextInt(11) - 5, onGround() ? 2 : random.nextDouble() * 2 - 1,
                    random.nextInt(11) - 5);
        return waypoint.subtract(position()).normalize().scale(0.075);
    }

    private int totalStolen() {
        return Math.min(100, stolen.values().stream().mapToInt(Integer::intValue).sum());
    }

    private Vec3 approach(ServerPlayer p) {
        double eagerness = Math.min(1, energy / 500.0);
        double phase = (tickCount + getId() * 17.0) * 0.055;
        double r = 3.2 + 0.65 * Math.sin(phase * 1.7);
        Vec3 point = p.getEyePosition().add(r * Math.cos(phase), 0.75 + 0.45 * Math.sin(phase * 2.1), r * Math.sin(phase));
        if ((tickCount + getId()) % 120 == 0 && energy >= 300 && distanceToSqr(p) < 36
                && random.nextBoolean() && hasLineOfSight(p) && SEHelper.getSoulAmountInt(p) >= 300) {
            playSound(ModSounds.SOUL_TRICKSTER_GIGGLE.get(), 0.55F, 1);
            p.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 20), this);
        }
        if (tickCount % 96 == 0 && distanceToSqr(p) < 16 && hasLineOfSight(p)) {
            playSound(ModSounds.SOUL_TRICKSTER_GIGGLE.get(), 0.55F, 1);
            int before = SEHelper.getSoulAmountInt(p);
            int step = Math.min(before, Math.min(100 - totalStolen(), Math.min(20, 2 + stealCount * 2)));
            if (step > 0) {
                SEHelper.decreaseSoulsNoDiscount(p, step);
                int taken = before - SEHelper.getSoulAmountInt(p);
                if (taken > 0) {
                    stolen.merge(p.getUUID(), Math.min(step, taken), Integer::sum);
                    stealCount++;
                }
            }
        }
        // Take the short arc towards the moving waypoint instead of cutting through the player's face.
        Vec3 offset = position().subtract(p.getEyePosition());
        if (offset.horizontalDistanceSqr() > 0.001) {
            double angle = Math.atan2(offset.z, offset.x);
            double delta = Math.IEEEremainder(phase - angle, 2 * Math.PI);
            if (Math.abs(delta) > 0.45) {
                double step = angle + Math.copySign(0.45, delta);
                point = new Vec3(p.getX() + r * Math.cos(step), point.y, p.getZ() + r * Math.sin(step));
            }
        }
        return point.subtract(position()).normalize().scale(0.19 + eagerness * 0.14);
    }

    private Vec3 dive(LivingEntity target) {
        int cycle = tickCount % 36;
        Vec3 point = target.getEyePosition();
        if (cycle < 18) point = point.add(3 * Math.sin(tickCount * 0.1), 1.7, 3 * Math.cos(tickCount * 0.1));
        else if (cycle >= 27 && distanceToSqr(target) < 3 && hasLineOfSight(target) && attackTime == 0) {
            float chance = 0.10F + 0.75F * (totalStolen() / 100F);
            boolean pierce = random.nextFloat() < chance;
            DamageSource damage = pierce ? damageSources().indirectMagic(this, this) : damageSources().mobAttack(this);
            if (target.hurt(damage, 1F) && pierce && level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, target.getX(),
                        target.getY() + target.getBbHeight() * 0.6, target.getZ(), 4, 0.25, 0.25, 0.25, 0.04);
            }
            attackTime = 18;
        }
        return point.subtract(position()).normalize().scale(0.42);
    }

    @Override public void travel(Vec3 input) {
        if (!(level() instanceof ServerLevel server) || !isAlive()) return;
        if (attackTime > 0) attackTime--;
        if (hits > 0 && server.getGameTime() - lastHitTick >= 300L) {
            hits = fleeTicks = attackTime = 0;
            pursuer = null;
            entityData.set(FLEEING, false);
            entityData.set(PROVOKED, false);
        }
        LivingEntity threat = pursuer != null && server.getEntity(pursuer) instanceof LivingEntity e ? e : null;
        Vec3 motion;
        if (isFleeing()) {
            if (--fleeTicks <= 0) entityData.set(FLEEING, false);
            motion = eligible(threat) ? position().subtract(threat.position()).normalize().scale(0.45)
                    : idleFlight().scale(4);
        } else if (isProvoked()) {
            motion = eligible(threat) ? dive(threat) : idleFlight();
        } else {
            if (tickCount % 20 == 1) findInterest(server);
            motion = eligible(interest) ? approach(interest) : idleFlight();
        }
        if (horizontalCollision) motion = motion.yRot(1.3F).add(0, 0.14, 0);
        setDeltaMovement(getDeltaMovement().lerp(motion, 0.35));
        move(MoverType.SELF, getDeltaMovement());
        setYRot((float) Math.toDegrees(Math.atan2(-motion.x, motion.z)));
        yBodyRot = yHeadRot = getYRot();
    }
}
