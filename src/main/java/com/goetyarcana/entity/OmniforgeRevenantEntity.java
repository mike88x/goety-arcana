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
    private static final EntityDataAccessor<Integer> DATA_COLUMN_MASK = key(EntityDataSerializers.INT);

    private static <T> EntityDataAccessor<T> key(EntityDataSerializer<T> serializer) {
        return SynchedEntityData.defineId(OmniforgeRevenantEntity.class, serializer);
    }

    private int instance = -1, elapsed, sequence, cooldown, nextColumn;
    private float snapshotMaxHealth = 1500, realHealth = 1500, adaptiveDr;
    private long hardInvulnUntilTick;
    private boolean initialized, banishFinished, devForcePurge;
    private int columnMask, pendingPhase, absentTicks;
    private long retrackAt = -1;
    private boolean ritual, uninterrupted;
    private final OmniforgeEncounter encounter = new OmniforgeEncounter(this);

    public boolean breakCore(BlockPos pos) { return encounter.breakCore(pos); }
    Vec3 center() { return slot().stage().spawn(instance); }
    double radius() { return slot().stage().safeRadius(); }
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
        entityData.define(DATA_PHASE_MIN_HP, 1365F);
        entityData.define(DATA_ADAPTIVE_DR, 0F);
        entityData.define(DATA_HARD_INVULN, true);
        entityData.define(DATA_WEAKNESS_MASK, 1);
        entityData.define(DATA_ATTACK_ID, 0);
        entityData.define(DATA_ATTACK_TICK, 0);
        entityData.define(AIM, BlockPos.ZERO);
        entityData.define(COLUMN, Optional.empty());
        entityData.define(DATA_COLUMN_MASK, 0);
    }

    public int phase() { return entityData.get(DATA_PHASE); }
    public int state() { return entityData.get(DATA_STATE); }
    public int actionTick() { return entityData.get(DATA_ATTACK_TICK); }
    public OmniforgeAttack attack() { return OmniforgeAttack.byId(entityData.get(DATA_ATTACK_ID)); }
    public Vec3 aim() { return Vec3.atBottomCenterOf(entityData.get(AIM)); }
    public Optional<BlockPos> column() { return entityData.get(COLUMN); }
    public int columnMask() { return entityData.get(DATA_COLUMN_MASK); }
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
        return summon(player, index, 1, false);
    }

    public static boolean summon(ServerPlayer player, int index, int start, boolean ritual) {
        ServerLevel level = player.serverLevel();
        if (level.dimension() != ModDimensions.DREAM_ARENA || index < 0) return false;
        var data = DreamArenaSession.get(level);
        var slot = data.instance(index);
        if (slot == null || slot.stage() == null || slot.fighting()) return false;
        if (start != 1 && (!slot.canResume() || start != slot.checkpointPhase())) return false;
        String stage = OmniforgeLaws.stage(start);
        if (!slot.stage().id().equals(stage) && !DreamArenaManager.switchStage(level, index,
                stage, DreamArenaManager.participants(level, index))) return false;
        var boss = ModEntities.OMNIFORGE_REVENANT.get().create(level);
        if (boss == null) return false;
        boss.instance = index;
        boss.ritual = ritual;
        boss.uninterrupted = ritual && start == 1;
        boss.entityData.set(DATA_PHASE, start);
        boss.realHealth = OmniforgeLaws.floor(boss.snapshotMaxHealth, start - 1);
        boss.publish();
        boss.setPos(slot.stage().spawn(index));
        if (!level.addFreshEntity(boss)) return false;
        if (ritual) {
            if (start == 1) data.checkpoint(index, 0);
            else data.consumeCheckpoint(index);
        }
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
        realHealth = OmniforgeLaws.floor(snapshotMaxHealth, phase()-1);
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
        if (encounter.friendly(attacker)) return false;
        if (encounter.guarded()) amount *= .5F;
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
            else transition(phase()+1, false);
        } else if (attack() != null && attack().heavy && before - realHealth >= OmniforgeLaws.pool(snapshotMaxHealth,phase()) * .05F) {
            stagger();
        }
        publish();
        return true;
    }

    @Override protected void actuallyHurt(DamageSource source, float amount) {}
    @Override public void setHealth(float hp) { if (!initialized || level().isClientSide) super.setHealth(hp); }
    @Override public void kill() {}
    @Override public void die(DamageSource source) {}
    @Override public boolean startRiding(Entity vehicle, boolean force) { return false; }
    @Override public void push(Entity entity) {}
    @Override public void push(double x, double y, double z) {}
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean canBeLeashed(Player player) { return false; }
    @Override public boolean addEffect(MobEffectInstance effect, Entity source) { return false; }
    @Override public void forceAddEffect(MobEffectInstance effect, Entity source) {}
    @Override public boolean fireImmune() { return true; }
    @Override public boolean causeFallDamage(float dist, float mult, DamageSource src) { return false; }
    @Override public boolean isInWall() { return false; }
    @Override public boolean isPushable() { return false; }
    // The renderer also draws distant floor warnings, impact bursts and the resonance column.
    @Override public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(56, 36, 56);
    }
    @Override public boolean canChangeDimensions() { return false; }
    @Override public boolean canBeAffected(MobEffectInstance effect) { return false; }
    @Override public void remove(RemovalReason reason) {
        // Entity.discard() is final and delegates here. Never block chunk unload or client tracking removal.
        if (!level().isClientSide && !banishFinished && !devForcePurge
                && (reason == RemovalReason.KILLED || reason == RemovalReason.DISCARDED)) return;
        super.remove(reason);
    }

    private void resetAction(int delay) {
        if (!level().isClientSide) encounter.clearDecoys();
        entityData.set(DATA_ATTACK_ID, 0);
        entityData.set(DATA_ATTACK_TICK, 0);
        cooldown = delay;
    }

    // Debug arena switches must not leave a warning circle or a resonance on the previous map.
    public void onArenaSwitch(boolean changedStage) {
        encounter.clear();
        if (state() == COMBAT) resetAction(25);
        entityData.set(COLUMN, Optional.empty());
        nextColumn = 30;
        if (changedStage) {
            refreshTracking();
            retrackAt = arena().getGameTime() + 2;
        }
    }

    private void refreshTracking() {
        // Only rebuild the ChunkMap tracker. Never remove the boss from the world/session.
        if (!isAlive() || arena().getEntity(getUUID()) != this) return;
        var chunks = arena().getChunkSource();
        chunks.removeEntity(this);
        chunks.addEntity(this);
    }

    void stagger() { stagger(45); }

    void stagger(int duration) {
        adaptiveDr = 0;
        resetAction(duration);
        playSound(SoundEvents.SHIELD_BREAK, 1, .7F);
        arena().sendParticles(ParticleTypes.END_ROD, getX(), getY()+2, getZ(), 45, 1, 1, 1, .2);
    }

    void backlash() {
        arena().sendParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(),getY()+1,getZ(),90,1,1,1,.18);
        playSound(SoundEvents.GENERIC_EXPLODE,1.5F,.65F);
        stagger(80);
    }

    public boolean transition(int phase, boolean preview) {
        if (state() == BANISHING || phase < 1 || phase > 8) return false;
        if (state() == INTRO) snapshot();
        if (preview) ritual = uninterrupted = false;
        encounter.clear();
        pendingPhase = phase;
        entityData.set(DATA_STATE, TRANSITION);
        elapsed = sequence = 0;
        adaptiveDr = 0;
        entityData.set(COLUMN, Optional.empty());
        buffs.clear();
        resetAction(22);
        playSound(SoundEvents.BEACON_AMBIENT, 2, .55F);
        publish();
        return true;
    }

    private void foldStage() {
        int old = phase();
        entityData.set(DATA_PHASE, pendingPhase);
        String nextStage = OmniforgeLaws.stage(pendingPhase);
        if (!nextStage.equals(slot().stage().id()) && !DreamArenaManager.switchStage(arena(), instance, nextStage,
                DreamArenaManager.participants(arena(), instance), 24)) {
            entityData.set(DATA_PHASE, old);
            elapsed = 44;
            return;
        }
        realHealth = OmniforgeLaws.floor(snapshotMaxHealth, phase()-1);
        if (ritual && (phase() == 4 || phase() == 7))
            DreamArenaSession.get(arena()).checkpoint(instance, phase());
        for (ServerPlayer p : players()) OmniforgeLaws.replenish(p);
        playSound(SoundEvents.WARDEN_ROAR, 2, .85F);
        playSound(SoundEvents.ANVIL_BREAK, 2, .7F);
        refreshTheme();
    }

    public void debugBanish() {
        ritual = uninterrupted = false;
        banish();
    }

    private void banish() {
        encounter.clear();
        if (state() == BANISHING) return;
        entityData.set(DATA_STATE, BANISHING);
        entityData.set(COLUMN, Optional.empty());
        realHealth = 0;
        elapsed = 0;
        resetAction(0);
        var center = slot().stage().spawn(instance);
        teleportTo(center.x, center.y, center.z);
        for (ServerPlayer player : players()) player.clearFire();
        playSound(SoundEvents.CHAIN_PLACE, 2.0F, .65F);
        playSound(SoundEvents.BEACON_DEACTIVATE, 2, .5F);
        refreshTheme();
        publish();
    }

    public void purge() {
        encounter.clear();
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
        if (!level().isClientSide) {
            if (!getActiveEffects().isEmpty()) removeAllEffects();
            if (isLeashed()) dropLeash(true, false);
            setDeltaMovement(Vec3.ZERO);
        }
        super.tick();
        if (level().isClientSide || isRemoved()) return;
        setDeltaMovement(Vec3.ZERO);
        if (level().dimension() != ModDimensions.DREAM_ARENA || instance < 0 || slot() == null || slot().stage() == null) {
            devForcePurge = true;
            discard();
            return;
        }
        if (retrackAt >= 0 && arena().getGameTime() >= retrackAt) {
            retrackAt = -1;
            refreshTracking();
        }
        if (tickCount == 1) refreshTheme();
        if (state() != BANISHING && players().isEmpty()) {
            if (++absentTicks >= 40) purge();
            return;
        }
        absentTicks = 0;
        elapsed++;
        adaptiveDr = Math.max(0, adaptiveDr - .0028F);
        Vec3 center = slot().stage().spawn(instance);
        if (position().subtract(center).horizontalDistance() > slot().stage().safeRadius() || Math.abs(getY()-center.y) > 10)
            teleportTo(center.x, center.y, center.z);
        if (state() == COMBAT) {
            if (phase() != 8 && realHealth <= OmniforgeLaws.floor(snapshotMaxHealth, phase())) {
                if (elapsed % 20 == 0) transition(phase()+1, false);
            } else combat(center);
        } else {
            entityData.set(DATA_ATTACK_TICK, elapsed);
            ritualEffects();
            if (state() == BANISHING) {
                if (elapsed >= 140) {
                    arena().sendParticles(ParticleTypes.END_ROD, getX(), getY()+5, getZ(), 300, 3, 3, 3, .4);
                    playSound(SoundEvents.END_PORTAL_SPAWN, 1, .75F);
                    if (ritual) {
                        DreamArenaSession.get(arena()).checkpoint(instance, 0);
                        spawnAtLocation(Items.NETHER_STAR);
                        if (uninterrupted) trophy("unbroken");
                    }
                    banishFinished = true;
                    finish();
                    return;
                }
            } else if (elapsed >= (state() == INTRO ? 160 : 90)) {
                if (state() == INTRO) {
                    snapshot();
                    playSound(SoundEvents.BEACON_ACTIVATE, 2, .85F);
                } else {
                    playSound(SoundEvents.END_PORTAL_SPAWN, 1.6F, 1.3F);
                    particleRing(36, .85, .35, .39);
                }
                entityData.set(DATA_STATE, COMBAT);
                elapsed = 0;
                resetAction(22);
                nextColumn = 30;
            }
        }
        publish();
    }

    // A zero particle count sends one particle with an exact velocity instead of random spread.
    private void particleRing(int count, double radius, double height, double speed) {
        for (int i = 0; i < count; i++) {
            double angle = 2 * Math.PI * i / count + elapsed * .11;
            double x = Math.cos(angle), z = Math.sin(angle);
            arena().sendParticles(ParticleTypes.END_ROD, getX() + radius*x, getY() + height,
                    getZ() + radius*z, 0, speed*x, speed < 0 ? .075 : .035, speed*z, 1.0);
        }
    }

    void trophy(String name) {
        if (ritual) spawnAtLocation(new net.minecraft.world.item.ItemStack(Items.ECHO_SHARD)
                .setHoverName(Component.translatable("omniforge.goetyarcana." + name).withStyle(net.minecraft.ChatFormatting.GOLD)));
    }

    private void ritualEffects() {
        if (state() == INTRO) {
            if (elapsed == 1) playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 1.2F, .7F);
            if (elapsed == 118) {
                playSound(SoundEvents.WARDEN_ROAR, 2, .75F);
                particleRing(72, 1, .2, .8);
            }
            if (elapsed <= 115 && elapsed % 12 == 0) {
                playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 2F, .6F + elapsed * .011F);
                particleRing(20, 10, .25, -.42);
            }
        } else if (state() == TRANSITION) {
            if (elapsed == 2 && !OmniforgeLaws.stage(pendingPhase).equals(slot().stage().id()))
                DreamArenaManager.prewarmStage(arena(), instance, OmniforgeLaws.stage(pendingPhase));
            if (elapsed == 45) foldStage();
            if (elapsed % 4 == 0) particleRing(32, Math.abs(elapsed-45)*.65, .35, elapsed < 45 ? -.25 : .25);
        } else if (state() == BANISHING) {
            if (elapsed == 40 || elapsed == 80 || elapsed == 115) {
                playSound(SoundEvents.CHAIN_PLACE, 2F, .7F + elapsed * .008F);
                playSound(SoundEvents.ANVIL_USE, .8F, .55F + elapsed * .006F);
            }
            if (elapsed >= 120 && elapsed <= 138 && elapsed % 2 == 0) {
                float progress = (elapsed - 120) / 18F;
                playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.7F, 1F + progress);
                particleRing(10, 3.5 - 3 * progress, 5.0, -.29 + .25 * progress);
            }
        }
    }

    private void combat(Vec3 center) {
        var contenders = players();
        if (contenders.isEmpty()) {
            if (attack() != null) resetAction(30);
            return;
        }
        encounter.tick(contenders);
        resonance(center, contenders);
        var target = contenders.get(Math.floorMod(sequence, contenders.size()));
        OmniforgeAttack move = attack();
        if (move == null) {
            setYRot((float) Math.toDegrees(Math.atan2(getX() - target.getX(), target.getZ() - getZ())));
            setYHeadRot(getYRot());
            if (cooldown > 0) { cooldown--; return; }
            move = OmniforgeAttack.choose(phase(), sequence++, elapsed);
            Vec3 point = move.origin(center, target.position());
            if (move == OmniforgeAttack.DECOY) encounter.decoys(point);
            if (move == OmniforgeAttack.ERASURE) {
                point = center;
                Vec3 altar = target.position().lerp(center,.35);
                entityData.set(COLUMN, Optional.of(BlockPos.containing(altar.x+3,center.y,altar.z)));
                columnMask = Integer.lowestOneBit(OmniforgeLaws.weakness(phase()));
                entityData.set(DATA_COLUMN_MASK, columnMask);
                nextColumn = 120;
            }
            entityData.set(AIM, BlockPos.containing(point.x, center.y, point.z));
            entityData.set(DATA_ATTACK_ID, move.id);
            entityData.set(DATA_ATTACK_TICK, 0);
            playSound(move.heavy ? SoundEvents.WARDEN_SONIC_CHARGE : SoundEvents.EVOKER_PREPARE_ATTACK,
                    2.5F, move.heavy ? .8F : 1.35F);
            return;
        }
        entityData.set(DATA_ATTACK_TICK, actionTick() + 1);
        int frame = actionTick() - move.windup;
        var zones = move.zones(aim(), frame);
        encounter.field(move, aim(), frame, zones, contenders);
        if (!move.pulse(frame)) return;
        if (frame == 0) {
            playSound(move.heavy ? SoundEvents.WARDEN_SONIC_BOOM : SoundEvents.TRIDENT_HIT_GROUND, 2, .8F);
            if (!encounter.cast(move, aim(), target)) return;
        }
        for (var zone : zones) {
            Vec3 at = zone.center();
            arena().sendParticles(move.heavy ? ParticleTypes.END_ROD : ParticleTypes.ENCHANTED_HIT,
                    at.x, at.y+.3, at.z, zones.size()>6 ? 4 : 24, .8, .5, .8, .12);
        }
        AABB area = new AABB(center, center).inflate(radius()+10, 64, radius()+10);
        for (LivingEntity e : arena().getEntitiesOfClass(LivingEntity.class, area,
                e -> e.isAlive() && !(e instanceof OmniforgeRevenantEntity))) {
            if (encounter.friendly(e) || e instanceof Player && !contenders.contains(e)) continue;
            if (zones.stream().noneMatch(zone -> zone.contains(e.position()))) continue;
            if (move == OmniforgeAttack.WAVE && e.getY() > center.y + 6) continue;
            if (move == OmniforgeAttack.ERASURE) {
                var buff = buffs.get(e.getUUID());
                if (buff != null && buff.until > arena().getGameTime()) continue;
            }
            if (encounter.covered(move, e)) continue;
            if (!OmniforgeLaws.strike(this, e, move.damage, move.heavy, move == OmniforgeAttack.ERASURE)) continue;
            if (move == OmniforgeAttack.RIME || move == OmniforgeAttack.POLAR_RING)
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
            if (move == OmniforgeAttack.EMBERS || move == OmniforgeAttack.FIRESTORM) e.setSecondsOnFire(3);
            if (move == OmniforgeAttack.ROOTS) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,35,3));
            if (move == OmniforgeAttack.GUST || move == OmniforgeAttack.UNDERTOW) {
                Vec3 impulse = move == OmniforgeAttack.GUST ? new Vec3(1.25,.32,0)
                        : aim().subtract(e.position()).multiply(1,0,1).normalize().scale(.8);
                e.setDeltaMovement(impulse);
                e.hurtMarked = true;
            }
            if (move == OmniforgeAttack.GATES) {
                Vec3 dest = zones.get(e.getX() > aim().x ? 1 : 0).center();
                if (level().noCollision(e,e.getBoundingBox().move(dest.subtract(e.position())))
                        && level().getBlockState(BlockPos.containing(dest).below()).isSolid())
                    e.teleportTo(dest.x,dest.y,dest.z);
            }
            if (move == OmniforgeAttack.BRIARS || move == OmniforgeAttack.PRISON)
                e.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0));
            if (move == OmniforgeAttack.MOON_CUT || move == OmniforgeAttack.WAVE)
                e.knockback(.65, getX()-e.getX(), getZ()-e.getZ());
        }
        if (move == OmniforgeAttack.ERASURE) entityData.set(COLUMN, Optional.empty());
        if (frame >= move.duration()) resetAction(phase() == 8 ? 16 : 24);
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
            entityData.set(DATA_COLUMN_MASK, columnMask);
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
            if (attack() == OmniforgeAttack.ERASURE && buffs.containsKey(p.getUUID())
                    && buffs.get(p.getUUID()).until > arena().getGameTime()) continue;
            buffs.put(p.getUUID(), new Resonance(columnMask, level().getGameTime()+300));
            p.displayClientMessage(Component.translatable("omniforge.goetyarcana.resonance", OmniforgeLaws.types(columnMask)), true);
            arena().sendParticles(ParticleTypes.FIREWORK, point.x, point.y+1, point.z, 50, .3,.8,.3,.2);
            if (attack() == OmniforgeAttack.ERASURE) continue;
            entityData.set(COLUMN, Optional.empty());
            stagger();
            break;
        }
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        encounter.save(tag);
        tag.putBoolean("Ritual", ritual);
        tag.putBoolean("Uninterrupted", uninterrupted);
        tag.putInt("PendingPhase", pendingPhase);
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
        encounter.load(tag);
        ritual = tag.getBoolean("Ritual");
        uninterrupted = tag.getBoolean("Uninterrupted");
        pendingPhase = tag.contains("PendingPhase") ? tag.getInt("PendingPhase") : phase();
        if (state() == TRANSITION && !tag.contains("PendingPhase")) elapsed = 45;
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
