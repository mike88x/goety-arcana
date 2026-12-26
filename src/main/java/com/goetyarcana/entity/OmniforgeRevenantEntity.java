package com.goetyarcana.entity;

import com.goetyarcana.combat.SoulArmor;
import com.goetyarcana.arena.DreamArenaManager;
import com.goetyarcana.arena.DreamArenaSession;
import com.goetyarcana.registry.ModDimensions;
import com.goetyarcana.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.*;

public final class OmniforgeRevenantEntity extends Monster {
    public static final int INTRO = 0, COMBAT = 1, TRANSITION = 2, BANISHING = 3;
    public static final EntityDataAccessor<Integer> DATA_PHASE = key(EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> DATA_STATE = key(EntityDataSerializers.INT);
    public static final EntityDataAccessor<Float> DATA_REAL_HP = key(EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> DATA_MAX_HP = key(EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> DATA_PHASE_MIN_HP = key(EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> DATA_ADAPTIVE_DR = key(EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Boolean> DATA_HARD_INVULN = key(EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<Integer> DATA_WEAKNESS_MASK = key(EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> DATA_ATTACK_ID = key(EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> DATA_ATTACK_TICK = key(EntityDataSerializers.INT);
    private static final EntityDataAccessor<BlockPos> AIM = key(EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Optional<BlockPos>> COLUMN = key(EntityDataSerializers.OPTIONAL_BLOCK_POS);

    private static <T> EntityDataAccessor<T> key(EntityDataSerializer<T> serializer) {
        return SynchedEntityData.defineId(OmniforgeRevenantEntity.class, serializer);
    }

    private int instance = -1, elapsed, sequence, cooldown, nextColumn;
    private float snapshotMaxHealth = 1500, realHealth = 1500, adaptiveDr;
    private long hardInvulnUntilTick;
    private boolean initialized, banishFinished, devForcePurge;
    private int columnMask;
    private final Map<UUID, Long> hints = new HashMap<>();
    private record Resonance(int mask, long until) {}
    private final Map<UUID, Resonance> buffs = new HashMap<>();

    public OmniforgeRevenantEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setNoGravity(true);
        setNoAi(true);
        initialized = true;
    }

    public static AttributeSupplier.Builder createAttributes() {
        // Vanilla MAX_HEALTH is capped at 1024. Combat and the HUD use the uncapped private pool.
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 1024)
                .add(Attributes.ARMOR, 0).add(Attributes.ARMOR_TOUGHNESS, 0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.FOLLOW_RANGE, 96);
    }

    @Override protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DATA_PHASE, 1);
        entityData.define(DATA_STATE, INTRO);
        entityData.define(DATA_REAL_HP, 1500F);
        entityData.define(DATA_MAX_HP, 1500F);
        entityData.define(DATA_PHASE_MIN_HP, 1000F);
        entityData.define(DATA_ADAPTIVE_DR, 0F);
        entityData.define(DATA_HARD_INVULN, true);
        entityData.define(DATA_WEAKNESS_MASK, 1);
        entityData.define(DATA_ATTACK_ID, 0);
        entityData.define(DATA_ATTACK_TICK, 0);
        entityData.define(AIM, BlockPos.ZERO);
        entityData.define(COLUMN, Optional.empty());
    }

    public int phase() { return entityData.get(DATA_PHASE); }
    public int state() { return entityData.get(DATA_STATE); }
    public int actionTick() { return entityData.get(DATA_ATTACK_TICK); }
    public OmniforgeAttack attack() { return OmniforgeAttack.byId(entityData.get(DATA_ATTACK_ID)); }
    public Vec3 aim() { return Vec3.atBottomCenterOf(entityData.get(AIM)); }
    public Optional<BlockPos> column() { return entityData.get(COLUMN); }
    public String skyTheme(String fallback) {
        if (state() == BANISHING) return "BANISHING";
        return switch (phase()) {
            case 8 -> "BLOOD_ECLIPSE";
            case 7 -> "VOID_SINGULARITY";
            case 6 -> "STORM_ABYSS";
            default -> fallback;
        };
    }

    private ServerLevel arena() { return (ServerLevel) level(); }
    private DreamArenaSession.Instance slot() { return DreamArenaSession.get(arena()).instance(instance); }

    public static OmniforgeRevenantEntity find(ServerLevel level, int index) {
        if (index < 0 || level.dimension() != ModDimensions.DREAM_ARENA) return null;
        for (Entity entity : DreamArenaManager.participants(level, index))
            if (entity instanceof OmniforgeRevenantEntity boss) return boss;
        return null;
    }

    public static boolean summon(ServerPlayer player, int index) {
        ServerLevel level = player.serverLevel();
        if (level.dimension() != ModDimensions.DREAM_ARENA || index < 0) return false;
        var data = DreamArenaSession.get(level);
        var slot = data.instance(index);
        if (slot == null || slot.stage() == null || slot.fighting()) return false;
        if (!slot.stage().id().equals("pale_moon") && !DreamArenaManager.switchStage(level, index,
                "pale_moon", DreamArenaManager.participants(level, index))) return false;
        var boss = ModEntities.OMNIFORGE_REVENANT.get().create(level);
        if (boss == null) return false;
        boss.instance = index;
        boss.setPos(slot.stage().spawn(index));
        if (!level.addFreshEntity(boss)) return false;
        data.setBoss(index, boss.getUUID(), true);
        boss.refreshTheme();
        return true;
    }

    private List<ServerPlayer> players() {
        var data = DreamArenaSession.get(arena());
        return arena().players().stream().filter(p -> p.isAlive() && data.instanceOf(p.getUUID()) == instance).toList();
    }

    private void refreshTheme() {
        for (ServerPlayer p : players()) DreamArenaManager.sync(p, slot());
    }

    private void snapshot() {
        snapshotMaxHealth = OmniforgeLaws.snapshot(players().stream().mapToInt(SoulArmor::soulEnergy).max().orElse(0));
        realHealth = snapshotMaxHealth;
    }

    private void publish() {
        super.setHealth(Math.max(1, realHealth));
        entityData.set(DATA_MAX_HP, snapshotMaxHealth);
        entityData.set(DATA_REAL_HP, realHealth);
        entityData.set(DATA_PHASE_MIN_HP, OmniforgeLaws.floor(snapshotMaxHealth, phase()));
        entityData.set(DATA_WEAKNESS_MASK, OmniforgeLaws.weakness(phase()));
        entityData.set(DATA_ADAPTIVE_DR, adaptiveDr);
        entityData.set(DATA_HARD_INVULN, locked());
    }

    private boolean locked() {
        return state() != COMBAT || level().getGameTime() < hardInvulnUntilTick || DreamArenaManager.protectedNow(this);
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || locked() || !(amount > 0) || !(source.getEntity() instanceof LivingEntity attacker)
                || attacker == this || attacker.level() != level() || instance < 0 || slot() == null) return false;
        long now = level().getGameTime();
        if (attacker instanceof Player && DreamArenaSession.get(arena()).instanceOf(attacker.getUUID()) != instance)
            return false;
        int mask = OmniforgeLaws.weakness(phase());
        var buff = buffs.get(attacker.getUUID());
        if (!(buff != null && buff.until > now && (buff.mask & mask) != 0) && !OmniforgeLaws.matches(source, attacker, mask)) {
            if (hints.getOrDefault(attacker.getUUID(), 0L) <= now) {
                hints.put(attacker.getUUID(), now + 15);
                playSound(SoundEvents.ANVIL_LAND, .35F, 1.9F);
                arena().sendParticles(new DustParticleOptions(new Vector3f(.6F,.45F,.7F), 1.6F),
                        getX(),getY()+2,getZ(),22,.8,1,.8,.05);
                if (attacker instanceof ServerPlayer p)
                    p.displayClientMessage(Component.translatable("omniforge.goetyarcana.requires", OmniforgeLaws.types(mask)), true);
            }
            return false;
        }
        float before = realHealth;
        realHealth = OmniforgeLaws.remaining(realHealth, snapshotMaxHealth, phase(), amount, adaptiveDr);
        if (realHealth >= before) return false;
        hardInvulnUntilTick = now + 14;
        adaptiveDr = Math.min(.62F, adaptiveDr + .09F);
        playSound(SoundEvents.AMETHYST_BLOCK_BREAK, 1, .6F);
        arena().sendParticles(ParticleTypes.CRIT, getX(), getY()+2, getZ(), 12, .6, 1, .6, .1);
        if (realHealth <= OmniforgeLaws.floor(snapshotMaxHealth, phase())) {
            if (phase() == 8) banish();
            else transition(phase() < 5 ? 5 : 8, false);
        } else if (attack() != null && attack().heavy && before - realHealth >= snapshotMaxHealth / 60) {
            stagger();
        }
        publish();
        return true;
    }

    @Override protected void actuallyHurt(DamageSource source, float amount) {}
    @Override public void setHealth(float hp) { if (!initialized || level().isClientSide) super.setHealth(hp); }
    @Override public void kill() {}
    @Override public void die(DamageSource source) {}
    @Override public boolean isPushable() { return false; }
    @Override public boolean canChangeDimensions() { return false; }
    @Override public boolean canBeAffected(MobEffectInstance effect) { return false; }
    @Override public void remove(RemovalReason reason) {
        // Entity.discard() is final and delegates here. Never block chunk unload or client tracking removal.
        if (!level().isClientSide && !banishFinished && !devForcePurge
                && (reason == RemovalReason.KILLED || reason == RemovalReason.DISCARDED)) return;
        super.remove(reason);
    }

    private void resetAction(int delay) {
        entityData.set(DATA_ATTACK_ID, 0);
        entityData.set(DATA_ATTACK_TICK, 0);
        cooldown = delay;
    }

    // Debug arena switches must not leave a warning circle or a resonance on the previous map.
    public void onArenaSwitch() {
        if (state() == COMBAT) resetAction(25);
        entityData.set(COLUMN, Optional.empty());
        nextColumn = 30;
    }

    private void stagger() {
        adaptiveDr = 0;
        resetAction(45);
        playSound(SoundEvents.SHIELD_BREAK, 1, .7F);
        arena().sendParticles(ParticleTypes.END_ROD, getX(), getY()+2, getZ(), 45, 1, 1, 1, .2);
    }

    public boolean transition(int phase, boolean preview) {
        if (state() == BANISHING || phase < 1 || phase > 8) return false;
        int previous = phase();
        entityData.set(DATA_PHASE, phase);
        if (!DreamArenaManager.switchStage(arena(), instance, OmniforgeLaws.stage(phase),
                DreamArenaManager.participants(arena(), instance), 40)) {
            entityData.set(DATA_PHASE, previous);
            return false;
        }
        if (state() == INTRO) snapshot();
        if (preview) realHealth = phase < 5 ? snapshotMaxHealth : OmniforgeLaws.floor(snapshotMaxHealth, phase)
                + snapshotMaxHealth / 3;
        entityData.set(DATA_STATE, TRANSITION);
        elapsed = sequence = 0;
        adaptiveDr = 0;
        entityData.set(COLUMN, Optional.empty());
        buffs.clear();
        resetAction(20);
        playSound(SoundEvents.END_PORTAL_SPAWN, .7F, 1.3F);
        publish();
        return true;
    }

    public void banish() {
        if (state() == BANISHING) return;
        entityData.set(DATA_STATE, BANISHING);
        entityData.set(COLUMN, Optional.empty());
        realHealth = 0;
        elapsed = 0;
        resetAction(0);
        var center = slot().stage().spawn(instance);
        teleportTo(center.x, center.y, center.z);
        playSound(SoundEvents.BEACON_DEACTIVATE, 2, .5F);
        refreshTheme();
        publish();
    }

    public void purge() {
        devForcePurge = true;
        finish();
    }

    private void finish() {
        var data = DreamArenaSession.get(arena());
        data.removeBoss(getUUID());
        if (slot() != null && slot().stage() != null) refreshTheme();
        discard();
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide || isRemoved()) return;
        setDeltaMovement(Vec3.ZERO);
        if (level().dimension() != ModDimensions.DREAM_ARENA || instance < 0 || slot() == null || slot().stage() == null) {
            devForcePurge = true;
            discard();
            return;
        }
        if (tickCount == 1) refreshTheme();
        elapsed++;
        adaptiveDr = Math.max(0, adaptiveDr - .0028F);
        Vec3 center = slot().stage().spawn(instance);
        if (position().subtract(center).horizontalDistance() > slot().stage().safeRadius() || Math.abs(getY()-center.y) > 10)
            teleportTo(center.x, center.y, center.z);
        if (state() == COMBAT) {
            if (phase() != 8 && realHealth <= OmniforgeLaws.floor(snapshotMaxHealth, phase())) {
                if (elapsed % 20 == 0) transition(phase() < 5 ? 5 : 8, false);
            } else combat(center);
        } else {
            entityData.set(DATA_ATTACK_TICK, elapsed);
            if (state() == INTRO && elapsed == 1) playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 1.2F, .7F);
            if (state() == BANISHING) {
                if (elapsed >= 140) {
                    arena().sendParticles(ParticleTypes.END_ROD, getX(), getY()+6, getZ(), 300, 3, 3, 3, .4);
                    playSound(SoundEvents.END_PORTAL_SPAWN, 1, .75F);
                    spawnAtLocation(Items.NETHER_STAR);
                    banishFinished = true;
                    finish();
                    return;
                }
            } else if (elapsed >= (state() == INTRO ? 60 : 40)) {
                if (state() == INTRO) snapshot();
                entityData.set(DATA_STATE, COMBAT);
                elapsed = 0;
                resetAction(22);
                nextColumn = 30;
            }
        }
        publish();
    }

    private void combat(Vec3 center) {
        var contenders = players();
        if (contenders.isEmpty()) {
            if (attack() != null) resetAction(30);
            return;
        }
        if (elapsed == 2 && phase() < 8)
            DreamArenaManager.prewarmStage(arena(), instance, OmniforgeLaws.stage(phase() < 5 ? 5 : 8));
        resonance(center, contenders);
        var target = contenders.get(Math.floorMod(sequence, contenders.size()));
        OmniforgeAttack move = attack();
        if (move == null) {
            setYRot((float) Math.toDegrees(Math.atan2(getX() - target.getX(), target.getZ() - getZ())));
            setYHeadRot(getYRot());
            if (cooldown > 0) { cooldown--; return; }
            move = OmniforgeAttack.choose(phase(), sequence++);
            Vec3 point = move == OmniforgeAttack.POLAR_RING ? target.position().lerp(center, .3) : target.position();
            entityData.set(AIM, BlockPos.containing(point.x, center.y, point.z));
            entityData.set(DATA_ATTACK_ID, move.id);
            entityData.set(DATA_ATTACK_TICK, 0);
            playSound(move.heavy ? SoundEvents.WARDEN_SONIC_CHARGE : SoundEvents.EVOKER_PREPARE_ATTACK,
                    2.5F, move.heavy ? .8F : 1.35F);
            return;
        }
        entityData.set(DATA_ATTACK_TICK, actionTick() + 1);
        if (actionTick() < move.windup) return;
        var zones = move.zones(aim());
        playSound(move.heavy ? SoundEvents.WARDEN_SONIC_BOOM : SoundEvents.TRIDENT_HIT_GROUND, 2, .8F);
        for (var zone : zones) {
            Vec3 at = zone.center();
            arena().sendParticles(move.heavy ? ParticleTypes.END_ROD : ParticleTypes.ENCHANTED_HIT,
                    at.x, at.y+.3, at.z, 30, 1.2, .8, 1.2, .15);
        }
        AABB area = new AABB(aim(), aim()).inflate(15, 64, 15);
        for (LivingEntity e : arena().getEntitiesOfClass(LivingEntity.class, area,
                e -> e.isAlive() && !(e instanceof OmniforgeRevenantEntity))) {
            if (e instanceof Player && !contenders.contains(e)) continue;
            if (zones.stream().noneMatch(zone -> zone.contains(e.position()))) continue;
            OmniforgeLaws.strike(this, e, move.damage, move.heavy, move == OmniforgeAttack.ERASURE);
            if (move == OmniforgeAttack.RIME || move == OmniforgeAttack.POLAR_RING)
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
            if (move == OmniforgeAttack.EMBERS) e.setSecondsOnFire(3);
            if (move == OmniforgeAttack.MOON_CUT) e.knockback(.65, getX()-e.getX(), getZ()-e.getZ());
        }
        resetAction(phase() == 8 ? 16 : 24);
    }

    private void resonance(Vec3 center, List<ServerPlayer> contenders) {
        if (--nextColumn <= 0) {
            nextColumn = 360 + random.nextInt(81);
            double angle = random.nextDouble() * Math.PI * 2;
            double radius = slot().stage().safeRadius() - 3;
            entityData.set(COLUMN, Optional.of(BlockPos.containing(center.add(Math.cos(angle)*radius, 0, Math.sin(angle)*radius))));
            int mask = OmniforgeLaws.weakness(phase());
            columnMask = Integer.lowestOneBit(mask);
            if (Integer.bitCount(mask) > 1 && random.nextBoolean()) columnMask = Integer.highestOneBit(mask);
            playSound(SoundEvents.BEACON_ACTIVATE, 1.6F, 1.4F);
        }
        BlockPos column = column().orElse(null);
        if (column == null) return;
        Vec3 point = Vec3.atBottomCenterOf(column);
        if (tickCount % 3 == 0) {
            arena().sendParticles(ParticleTypes.END_ROD, point.x, point.y+2.5, point.z, 30, .12, 1.6, .12, .02);
            arena().sendParticles(ParticleTypes.WAX_ON, point.x, point.y+.1, point.z, 15, .7,.05,.7,.02);
        }
        var beam = new AABB(column).inflate(.35, 0, .35).expandTowards(0, 4, 0);
        for (ServerPlayer p : contenders) {
            if (p.isSpectator()) continue;
            boolean hit = p.swinging && p.swingTime == 1 && beam.clip(p.getEyePosition(),
                    p.getEyePosition().add(p.getLookAngle().scale(p.getBlockReach()))).isPresent();
            if (!hit && (p.position().subtract(point).horizontalDistance() > 1.55 || Math.abs(p.getY()-point.y) > 4)) continue;
            buffs.put(p.getUUID(), new Resonance(columnMask, level().getGameTime()+300));
            p.displayClientMessage(Component.translatable("omniforge.goetyarcana.resonance", OmniforgeLaws.types(columnMask)), true);
            arena().sendParticles(ParticleTypes.FIREWORK, point.x, point.y+1, point.z, 50, .3,.8,.3,.2);
            entityData.set(COLUMN, Optional.empty());
            stagger();
            break;
        }
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Instance", instance);
        tag.putInt("Phase", phase());
        tag.putInt("RitualState", state());
        tag.putInt("Elapsed", elapsed);
        tag.putFloat("SnapshotMaxHealth", snapshotMaxHealth);
        tag.putFloat("RealHealth", realHealth);
        tag.putFloat("AdaptiveDr", adaptiveDr);
        tag.putLong("InvulnUntil", hardInvulnUntilTick);
        tag.putInt("Sequence", sequence);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (!tag.contains("Instance")) return;
        instance = tag.getInt("Instance");
        entityData.set(DATA_PHASE, net.minecraft.util.Mth.clamp(tag.getInt("Phase"), 1, 8));
        entityData.set(DATA_STATE, net.minecraft.util.Mth.clamp(tag.getInt("RitualState"), 0, 3));
        elapsed = tag.getInt("Elapsed");
        snapshotMaxHealth = tag.getFloat("SnapshotMaxHealth");
        realHealth = tag.getFloat("RealHealth");
        adaptiveDr = tag.getFloat("AdaptiveDr");
        hardInvulnUntilTick = tag.getLong("InvulnUntil");
        sequence = tag.getInt("Sequence");
        // A reload must never resume a heavy strike without its complete telegraph.
        resetAction(30);
        nextColumn = 30;
        publish();
    }
}
