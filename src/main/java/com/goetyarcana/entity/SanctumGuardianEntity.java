package com.goetyarcana.entity;

import com.goetyarcana.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.ToolActions;

public abstract class SanctumGuardianEntity extends Monster {
    private static final EntityDataAccessor<Integer> PARTNER =
            SynchedEntityData.defineId(SanctumGuardianEntity.class, EntityDataSerializers.INT);
    static final double RANGE = 14.0;
    private static final EntityDataAccessor<Boolean> DORMANT =
            SynchedEntityData.defineId(SanctumGuardianEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> AWAKEN_TICKS =
            SynchedEntityData.defineId(SanctumGuardianEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DEATH_ANIM =
            SynchedEntityData.defineId(SanctumGuardianEntity.class, EntityDataSerializers.INT);
    private long awakenStartedAt = Long.MIN_VALUE;
    private SanctumRoom room;
    private boolean checkedRoom;

    private void locateRoom(ServerLevel server) {
        if (checkedRoom) return;
        room = SanctumRoom.find(server, this);
        checkedRoom = true;
    }
    private static final EntityDataAccessor<Boolean> ENRAGED =
            SynchedEntityData.defineId(SanctumGuardianEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> ENRAGE_ANIM =
            SynchedEntityData.defineId(SanctumGuardianEntity.class, EntityDataSerializers.INT);
    protected static final DustParticleOptions CRIMSON =
            new DustParticleOptions(new Vector3f(1, 0.23F, 0.44F), 1.6F);
    private static final UUID RAGE_SPEED = UUID.fromString("53cfc179-2762-43ea-9212-b12cae8738ab");
    private static final UUID RAGE_ATTACK = UUID.fromString("6eb29a52-f90b-4998-a825-b1af81f1a663");

    protected SanctumGuardianEntity(EntityType<? extends SanctumGuardianEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        xpReward = 12;
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(PARTNER, -1);
        entityData.define(DORMANT, false);
        entityData.define(AWAKEN_TICKS, 0);
        entityData.define(DEATH_ANIM, 0);
        entityData.define(ENRAGED, false);
        entityData.define(ENRAGE_ANIM, 0);
    }

    public boolean isEnraged() { return entityData.get(ENRAGED); }
    public boolean isDormant() { return entityData.get(DORMANT); }
    public int getAwakenTicks() { return entityData.get(AWAKEN_TICKS); }
    public int getDeathAnimTicks() { return entityData.get(DEATH_ANIM); }
    protected boolean stoneBound() { return isDormant() || getAwakenTicks() > 0; }

    public void setDormant(boolean dormant) {
        entityData.set(DORMANT, dormant);
        entityData.set(AWAKEN_TICKS, 0);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType reason, SpawnGroupData data, CompoundTag tag) {
        SpawnGroupData result = super.finalizeSpawn(level, difficulty, reason, data, tag);
        if (reason == MobSpawnType.STRUCTURE) setDormant(true);
        return result;
    }

    private void awakenWithPartner(ServerLevel server) {
        if (!isDormant() || !isAlive()) return;
        awaken(server);
        for (var other : companions()) {
            if (!other.isDormant()) continue;
            other.locateRoom(server);
            if (java.util.Objects.equals(room, other.room)) other.awaken(server);
        }
        if (room != null) room.seal(server, false);
        playSound(SoundEvents.WITHER_SPAWN, 0.7F, 0.6F);
        announce(server, "message.goetyarcana.sanctum.awaken");
    }

    private void awaken(ServerLevel server) {
        entityData.set(DORMANT, false);
        entityData.set(AWAKEN_TICKS, 36);
        awakenStartedAt = server.getGameTime();
        playSound(SoundEvents.DEEPSLATE_BREAK, 1, 0.7F);
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DEEPSLATE_BRICKS.defaultBlockState()),
                getX(), getY() + 1.2, getZ(), 48, 0.45, 0.75, 0.45, 0.12);
    }

    private void tickStatue(ServerLevel server) {
        if (isDormant()) {
            locateRoom(server);
            boolean entered = room != null ? room.occupied(server, true)
                    : server.getNearestPlayer(getX(), getY(), getZ(), 11.5,
                    e -> e.isAlive() && !isProtectedPlayer(e)) != null;
            if (entered) awakenWithPartner(server);
        } else if (server.getGameTime() != awakenStartedAt) {
            // The other guardian may tick later in the same server frame.
            countDown(AWAKEN_TICKS);
            if (getAwakenTicks() == 22) {
                for (int i = 0; i < 24; i++) {
                    double angle = i * Math.PI / 12;
                    server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, getX() + Math.cos(angle),
                            getY() + 0.8, getZ() + Math.sin(angle), 2, 0.05, 0.2, 0.05, 0.07);
                }
            }
        }
    }

    @Override
    public boolean isEffectiveAi() {
        return super.isEffectiveAi() && !stoneBound();
    }

    @Override
    public boolean isPushable() {
        return !stoneBound() && super.isPushable();
    }

    @Override
    public void push(Entity other) {
        if (!stoneBound()) super.push(other);
    }

    @Override
    public void push(double x, double y, double z) {
        if (!stoneBound()) super.push(x, y, z);
    }
    public int getEnrageAnimTicks() { return entityData.get(ENRAGE_ANIM); }

    protected void countDown(EntityDataAccessor<Integer> timer) {
        int ticks = entityData.get(timer);
        if (ticks > 0) entityData.set(timer, ticks - 1);
    }

    static boolean isProtectedPlayer(Entity entity) {
        return entity instanceof Player player && (player.isCreative() || player.isSpectator());
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return !stoneBound() && !outsideBattle(target) && super.canAttack(target);
    }

    private boolean outsideBattle(Entity target) {
        return isProtectedPlayer(target) || (room != null && target instanceof Player p && !room.inBattle(p));
    }

    @Override
    public void setTarget(LivingEntity target) {
        if (target == null || (!stoneBound() && !outsideBattle(target))) super.setTarget(target);
    }

    protected boolean fitsRoom(AABB box) {
        return room == null || room.fits(box);
    }

    @Override
    public void move(MoverType type, Vec3 delta) {
        if (room != null && isAlive()) delta = room.limitMovement(getBoundingBox(), delta);
        super.move(type, delta);
    }

    @Override
    public void tick() {
        // A mode change can invalidate a target between goal selector updates.
        if (!level().isClientSide && (stoneBound() || outsideBattle(getTarget()))) {
            if (getTarget() != null) setTarget(null);
            getNavigation().stop();
        }
        if (stoneBound()) setDeltaMovement(0, getDeltaMovement().y, 0);
        super.tick();
        if (stoneBound() && isAlive() && level() instanceof ServerLevel server) tickStatue(server);
        if (room != null && !isDormant() && isAlive() && level() instanceof ServerLevel server) {
            if (!room.fits(getBoundingBox())) room.returnToFloor(server, this);
            if (room.occupied(server, false)) room.seal(server, isEnraged());
        }
        if (!isAlive() || !isEnraged()) return;
        if (level() instanceof ServerLevel server) {
            countDown(ENRAGE_ANIM);
            int elapsed = 32 - getEnrageAnimTicks();
            if (elapsed <= 8 && elapsed % 2 == 0) ring(server, position(), elapsed * 0.5, 28);
        } else if (tickCount % 3 == 0) {
            for (double y : new double[]{0.15, getBbHeight() * 0.77}) {
                level().addParticle(CRIMSON, getRandomX(0.95), getY() + y, getRandomZ(0.95), 0, 0.06, 0);
            }
        }
    }

    protected static void ring(ServerLevel server, Vec3 center, double radius, int count) {
        for (int i = 0; i < count; i++) {
            double angle = 2 * Math.PI * i / count;
            server.sendParticles(CRIMSON, center.x + radius * Math.cos(angle), center.y + 0.12,
                    center.z + radius * Math.sin(angle), 1, 0, 0, 0, 0);
        }
    }

    private void announce(ServerLevel server, String key) {
        for (var player : server.players())
            if (distanceToSqr(player) <= 24 * 24) player.displayClientMessage(Component.translatable(key), true);
    }

    private void updateModifiers() {
        var speed = getAttribute(Attributes.MOVEMENT_SPEED);
        var attack = getAttribute(Attributes.ATTACK_DAMAGE);
        speed.removeModifier(RAGE_SPEED);
        attack.removeModifier(RAGE_ATTACK);
        if (!isEnraged()) return;
        boolean heavy = this instanceof SoulBulwarkEntity;
        speed.addTransientModifier(new AttributeModifier(RAGE_SPEED, "Sanctum rage speed",
                heavy ? 0.30 : 0.25, AttributeModifier.Operation.MULTIPLY_TOTAL));
        if (heavy) attack.addTransientModifier(new AttributeModifier(RAGE_ATTACK, "Sanctum rage attack",
                4, AttributeModifier.Operation.ADDITION));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Enraged", isEnraged());
        tag.putBoolean("Dormant", isDormant());
        if (room != null) {
            tag.putLong("SanctumKey", room.key().asLong());
            tag.putBoolean("SanctumDoorsX", room.doorsAlongX());
        }
        tag.putInt("AwakenTicks", getAwakenTicks());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(ENRAGED, tag.getBoolean("Enraged"));
        setDormant(tag.getBoolean("Dormant"));
        room = tag.contains("SanctumKey") ? new SanctumRoom(BlockPos.of(tag.getLong("SanctumKey")),
                tag.getBoolean("SanctumDoorsX")) : null;
        checkedRoom = room != null;
        if (!isDormant()) entityData.set(AWAKEN_TICKS, Math.min(36, Math.max(0, tag.getInt("AwakenTicks"))));
        updateModifiers();
    }

    protected abstract void onEnrage();

    public void triggerEnrage() {
        if (!(level() instanceof ServerLevel server) || !isAlive() || isEnraged()) return;
        entityData.set(ENRAGED, true);
        setDormant(false);
        entityData.set(ENRAGE_ANIM, 32);
        for (var effect : List.copyOf(getActiveEffects()))
            if (!effect.getEffect().isBeneficial()) removeEffect(effect.getEffect());
        setHealth(getMaxHealth());
        unlink();
        getNavigation().stop();
        onEnrage();
        updateModifiers();
        server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + 1, getZ(), 32, 0.6, 0.7, 0.6, 0.1);
        playSound(SoundEvents.WITHER_SPAWN, 0.8F, 1.35F);
        playSound(SoundEvents.SOUL_ESCAPE, 1, 0.85F);
        announce(server, this instanceof SoulBulwarkEntity ? "message.goetyarcana.soul_bulwark.enrage"
                : "message.goetyarcana.soul_cantor.enrage");
    }

    private List<SanctumGuardianEntity> companions() {
        return level().getEntitiesOfClass(SanctumGuardianEntity.class, getBoundingBox().inflate(24),
                e -> e.getType() != getType() && e.isAlive() && distanceToSqr(e) <= 24 * 24);
    }

    @Override
    public void die(DamageSource source) {
        boolean wasDead = dead;
        int bound = entityData.get(PARTNER);
        super.die(source);
        if (wasDead || !dead || level().isClientSide) return;
        unlink();
        companions().stream().filter(e -> !e.isEnraged())
                .min(Comparator.comparingDouble(e -> e.getId() == bound ? -1 : distanceToSqr(e)))
                .ifPresent(SanctumGuardianEntity::triggerEnrage);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 12));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, SanctumGuardianEntity.class));
        targetSelector.addGoal(2, new PartnerTargetGoal());
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // One guardian can alert the other across the altar. Do not relay stale targets back and forth.
    private final class PartnerTargetGoal extends TargetGoal {
        private final TargetingConditions shared = TargetingConditions.forCombat().ignoreLineOfSight();

        PartnerTargetGoal() {
            super(SanctumGuardianEntity.this, true);
            setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            SanctumGuardianEntity ally = partner();
            if (ally == null || mob.getTarget() != null) return false;
            LivingEntity threat = ally.getTarget();
            if (threat == null || !ally.getSensing().hasLineOfSight(threat)
                    || !canAttack(threat, shared.range(getFollowDistance()))) return false;
            targetMob = threat;
            return true;
        }

        @Override
        public void start() {
            mob.setTarget(targetMob);
            super.start();
        }
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        return other instanceof SanctumGuardianEntity || super.isAlliedTo(other);
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.is(DamageTypes.IN_WALL) || source.getEntity() instanceof SanctumGuardianEntity
                || super.isInvulnerableTo(source);
    }

    protected SanctumGuardianEntity partner() {
        int id = entityData.get(PARTNER);
        if (id < 0 || !isAlive()) return null;
        if (level().getEntity(id) instanceof SanctumGuardianEntity other && other.isAlive()
                && other.entityData.get(PARTNER) == getId() && distanceToSqr(other) <= RANGE * RANGE)
            return other;
        return null;
    }

    public void bind(SanctumGuardianEntity other) {
        if (isEnraged() || other.isEnraged() || getType() == other.getType()) return;
        entityData.set(PARTNER, other.getId());
        other.entityData.set(PARTNER, getId());
    }

    protected void unlink() {
        int id = entityData.get(PARTNER);
        if (id < 0) return;
        entityData.set(PARTNER, -1);
        if (level().getEntity(id) instanceof SanctumGuardianEntity other && other.entityData.get(PARTNER) == getId())
            other.entityData.set(PARTNER, -1);
    }

    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        // Cantor splits first. Each recipient applies these multipliers exactly once.
        if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (source.is(DamageTypeTags.WITCH_RESISTANT_TO)
                    || source.getMsgId().toLowerCase(Locale.ROOT).contains("magic")) amount *= 0.34F;
            if (source.is(DamageTypeTags.IS_EXPLOSION)) amount *= 0.67F;
        }
        super.actuallyHurt(source, amount);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (stoneBound()) {
            if (isDormant() && source.getEntity() instanceof Player player && !isProtectedPlayer(player)
                    && level() instanceof ServerLevel server) {
                locateRoom(server);
                if (room == null || room.inside(player)) awakenWithPartner(server);
            }
            if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        }
        boolean hit = super.hurt(source, amount);
        if (hit && !level().isClientSide && amount >= 8.0F && source.getDirectEntity() instanceof Player player
                && player.getMainHandItem().canPerformAction(ToolActions.AXE_DIG)) interrupt();
        return hit;
    }

    @Override
    public void knockback(double strength, double x, double z) {
        if (stoneBound()) return;
        super.knockback(strength, x, z);
        if (!level().isClientSide && strength >= 0.5D) interrupt();
    }

    protected abstract void interrupt();

    @Override
    protected void tickDeath() {
        if (!(level() instanceof ServerLevel server)) return;
        int age = getDeathAnimTicks() + 1;
        entityData.set(DEATH_ANIM, age);
        if (!isEnraged()) {
            server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + 0.3 + age * 0.05,
                    getZ(), 3, 0.32, 0.25, 0.32, 0.015);
        } else if (age <= 24) {
            server.sendParticles(CRIMSON, getX(), getY() + 1.1, getZ(), 9, 0.45, 0.7, 0.45, 0.08);
        } else if (age == 38) {
            ring(server, position(), 2.4, 40);
            server.sendParticles(CRIMSON, getX(), getY() + 1, getZ(), 48, 0.6, 0.65, 0.6, 0.18);
            playSound(SoundEvents.DEEPSLATE_BREAK, 1, 0.55F);
        }
        if (age >= (isEnraged() ? 48 : 36)) remove(Entity.RemovalReason.KILLED);
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        unlink();
        if (level() instanceof ServerLevel server && companions().isEmpty()
                && spawnAtLocation(ModItems.SOUL_RIFT_KEY.get()) != null) {
            for (int i = 0; i < 16; i++)
                server.sendParticles(i % 3 == 0 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.END_ROD,
                        getX(), getY() + i * 0.2, getZ(), 2, 0.07, 0.08, 0.07, 0.01);
            playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 1, 0.65F);
            playSound(SoundEvents.TOTEM_USE, 1, 0.7F);
            announce(server, "message.goetyarcana.sanctum.key_drop");
        }
    }
}
