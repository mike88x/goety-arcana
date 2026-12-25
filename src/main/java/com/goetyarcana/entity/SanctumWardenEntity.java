package com.goetyarcana.entity;

import com.Polarice3.Goety.utils.SEHelper;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 苍月圣殿守卫（goetyarcana:sanctum_warden）— 四职 × 五派系（首版，支持 T3 双派系轮换）
 */
public class SanctumWardenEntity extends Monster {

    public enum WardenClass {
        WARRIOR(65.0D, 10.0D, 8.5D, 0.30D, "战士"),
        MAGE(48.0D, 4.0D, 6.0D, 0.26D, "法师"),
        SUMMONER(46.0D, 4.0D, 5.0D, 0.26D, "召唤师"),
        RANGER(52.0D, 6.0D, 6.5D, 0.31D, "射手");

        public final double maxHp, armor, damage, speed;
        public final String zhName;

        WardenClass(double maxHp, double armor, double damage, double speed, String zhName) {
            this.maxHp = maxHp; this.armor = armor; this.damage = damage; this.speed = speed; this.zhName = zhName;
        }
        public static WardenClass byId(int id) {
            WardenClass[] v = values();
            return v[Mth.clamp(id, 0, v.length - 1)];
        }
    }

    public enum WardenFaction {
        SOUL(0x5CEEFF, "苍魂"),
        VOID(0xB86BFF, "虚空"),
        FROST(0xA6F0FF, "寒霜"),
        NETHER(0xFF7A3D, "狱火"),
        WILD(0x68F09B, "荒野");

        public final int rgb;
        public final String zhName;

        WardenFaction(int rgb, String zhName) { this.rgb = rgb; this.zhName = zhName; }
        public static WardenFaction byId(int id) {
            WardenFaction[] v = values();
            return v[Mth.clamp(id, 0, v.length - 1)];
        }
    }

    private static final EntityDataAccessor<Integer> DATA_CLASS =
            SynchedEntityData.defineId(SanctumWardenEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_FACTION =
            SynchedEntityData.defineId(SanctumWardenEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SECONDARY_FACTION =
            SynchedEntityData.defineId(SanctumWardenEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_USING_SECONDARY =
            SynchedEntityData.defineId(SanctumWardenEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_CAST_TICKS =
            SynchedEntityData.defineId(SanctumWardenEntity.class, EntityDataSerializers.INT);

    private int skillCooldown = 45;
    private int swapTimer = 200;
    private int rangerShots = 0;
    private final List<UUID> activeMinions = new ArrayList<>();
    @Nullable private BlockPos anchorPos;
    private String garrisonTag = "";

    public SanctumWardenEntity(EntityType<? extends SanctumWardenEntity> type, Level level) {
        super(type, level);
        this.xpReward = 16;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 65.0D)
                .add(Attributes.ARMOR, 6.0D)
                .add(Attributes.ATTACK_DAMAGE, 7.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.28D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.30D)
                .add(Attributes.FOLLOW_RANGE, 26.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_CLASS, 0);
        this.entityData.define(DATA_FACTION, 0);
        this.entityData.define(DATA_SECONDARY_FACTION, -1);
        this.entityData.define(DATA_USING_SECONDARY, false);
        this.entityData.define(DATA_CAST_TICKS, 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.12D, true) {
            @Override public boolean canUse() {
                return getWardenClass() == WardenClass.WARRIOR && super.canUse();
            }
            @Override public boolean canContinueToUse() {
                return getWardenClass() == WardenClass.WARRIOR && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8D));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    public void configure(WardenClass role, WardenFaction primary, @Nullable WardenFaction secondary,
                          @Nullable BlockPos anchor, String tag) {
        this.entityData.set(DATA_CLASS, role.ordinal());
        this.entityData.set(DATA_FACTION, primary.ordinal());
        this.entityData.set(DATA_SECONDARY_FACTION, secondary == null ? -1 : secondary.ordinal());
        this.anchorPos = anchor == null ? null : anchor.immutable();
        this.garrisonTag = tag == null ? "" : tag;
        if (anchor != null) this.setPersistenceRequired();

        this.getAttribute(Attributes.MAX_HEALTH).setBaseValue(role.maxHp);
        this.getAttribute(Attributes.ARMOR).setBaseValue(role.armor);
        this.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(role.damage);
        this.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(role.speed);
        this.setHealth((float) role.maxHp);
        String prefix = secondary == null ? primary.zhName : (primary.zhName + "·" + secondary.zhName);
        this.setCustomName(Component.literal(prefix + "圣殿" + role.zhName));
        this.setCustomNameVisible(false);
    }

    public WardenClass getWardenClass() { return WardenClass.byId(this.entityData.get(DATA_CLASS)); }
    public WardenFaction getActiveFaction() {
        int sec = this.entityData.get(DATA_SECONDARY_FACTION);
        if (sec >= 0 && this.entityData.get(DATA_USING_SECONDARY)) return WardenFaction.byId(sec);
        return WardenFaction.byId(this.entityData.get(DATA_FACTION));
    }
    public int getCastTicks() { return this.entityData.get(DATA_CAST_TICKS); }
    public String getGarrisonTag() { return this.garrisonTag; }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide || !isAlive()) return;

        int ct = getCastTicks();
        if (ct > 0) this.entityData.set(DATA_CAST_TICKS, ct - 1);

        // 守印防跌落回锚
        if (this.anchorPos != null && this.tickCount % 5 == 0) {
            double dy = this.anchorPos.getY() - this.getY();
            if (dy > 12.0D || this.distanceToSqr(Vec3.atCenterOf(this.anchorPos)) > 15.0D * 15.0D) {
                this.getNavigation().stop();
                this.teleportTo(this.anchorPos.getX() + 0.5, this.anchorPos.getY() + 0.2, this.anchorPos.getZ() + 0.5);
                this.fallDistance = 0;
                this.setDeltaMovement(Vec3.ZERO);
            }
        }

        // 双派系高阶守卫每 10s 自动轮换主副派系
        if (this.entityData.get(DATA_SECONDARY_FACTION) >= 0 && --this.swapTimer <= 0) {
            this.entityData.set(DATA_USING_SECONDARY, !this.entityData.get(DATA_USING_SECONDARY));
            this.swapTimer = 200;
            if (this.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.ENCHANT, this.getX(), this.getY() + 1.2, this.getZ(), 16, 0.4, 0.5, 0.4, 0.2);
            }
        }

        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive() || !canAttack(target)) return;

        WardenClass role = getWardenClass();
        double distSq = this.distanceToSqr(target);
        if (role != WardenClass.WARRIOR) {
            this.getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (distSq > 144.0D || !this.hasLineOfSight(target)) {
                if (this.tickCount % 10 == 0) this.getNavigation().moveTo(target, 1.0D);
            } else {
                this.getNavigation().stop();
            }
        }
        if (role != WardenClass.WARRIOR && distSq < 36.0D && this.hasLineOfSight(target)) {
            // 远程/法系/召唤职业尽量拉扯风筝
            Vec3 away = this.position().subtract(target.position()).normalize();
            this.getMoveControl().setWantedPosition(this.getX() + away.x * 5.0D, this.getY(), this.getZ() + away.z * 5.0D, 1.0D);
        }

        if (--this.skillCooldown <= 0 && this.hasLineOfSight(target)) {
            performClassSkill(role, getActiveFaction(), target);
        }
    }

    private void performClassSkill(WardenClass role, WardenFaction faction, LivingEntity target) {
        this.entityData.set(DATA_CAST_TICKS, 18);
        switch (role) {
            case WARRIOR -> {
                this.skillCooldown = 100;
                this.playSound(ModSounds.SANCTUM_WARDEN_SLASH.get(), 1.0F, 1.0F);
                Vec3 dir = target.position().subtract(this.position()).normalize();
                this.setDeltaMovement(dir.x * 0.85D, 0.16D, dir.z * 0.85D);
                AABB arc = this.getBoundingBox().inflate(2.8D, 1.0D, 2.8D);
                for (LivingEntity e : this.level().getEntitiesOfClass(LivingEntity.class, arc, x -> x instanceof Player && x.isAlive() && canAttack(x))) {
                    e.hurt(this.damageSources().mobAttack(this), (float) role.damage * 0.9F);
                    applyFactionEffect(e, faction);
                }
                spawnFactionBurst(faction, 18);
            }
            case MAGE -> {
                this.skillCooldown = 52;
                this.playSound(ModSounds.SANCTUM_WARDEN_CAST.get(), 1.0F, 1.05F);
                double dx = target.getX() - this.getX();
                double dy = target.getY(0.5D) - this.getEyeY();
                double dz = target.getZ() - this.getZ();
                SmallFireball orb = new SmallFireball(this.level(), this, dx, dy, dz);
                orb.setPos(this.getX(), this.getEyeY() - 0.15D, this.getZ());
                this.level().addFreshEntity(orb);
                if (this.distanceToSqr(target) <= 196.0D) {
                    applyFactionEffect(target, faction);
                }
                spawnFactionBurst(faction, 14);
            }
            case SUMMONER -> {
                this.skillCooldown = 160;
                this.playSound(ModSounds.SANCTUM_WARDEN_CAST.get(), 1.0F, 0.82F);
                cleanupMinions();
                if (this.activeMinions.size() < 2 && this.level() instanceof ServerLevel sl) {
                    Monster m = faction == WardenFaction.VOID || faction == WardenFaction.SOUL
                            ? new Vex(EntityType.VEX, sl)
                            : new Zombie(EntityType.ZOMBIE, sl);
                    m.setPos(this.getX() + (this.random.nextDouble() - 0.5) * 2.0, this.getY() + 0.5,
                            this.getZ() + (this.random.nextDouble() - 0.5) * 2.0);
                    m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(14.0D);
                    m.setHealth(14.0F);
                    m.getPersistentData().putBoolean("goetyarcana_no_loot", true);
                    m.setTarget(target);
                    m.addTag("goetyarcana_warden_minion:" + this.getUUID());
                    sl.addFreshEntity(m);
                    this.activeMinions.add(m.getUUID());
                }
                spawnFactionBurst(faction, 20);
            }
            case RANGER -> {
                this.skillCooldown = 44;
                this.rangerShots++;
                int volley = (this.rangerShots % 3 == 0) ? 3 : 1;
                double dx = target.getX() - this.getX();
                double dy = target.getY(0.5D) - this.getEyeY();
                double dz = target.getZ() - this.getZ();
                for (int i = 0; i < volley; i++) {
                    Arrow arrow = new Arrow(this.level(), this);
                    arrow.setBaseDamage(role.damage * 0.72D);
                    arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
                    float spread = volley == 1 ? 3.0F : (i - 1) * 9.0F;
                    arrow.shoot(dx, dy + Math.hypot(dx, dz) * 0.16D, dz, 1.75F, Math.abs(spread) + 1.5F);
                    this.level().addFreshEntity(arrow);
                }
                spawnFactionBurst(faction, 10);
            }
        }
    }

    private void applyFactionEffect(LivingEntity target, WardenFaction faction) {
        switch (faction) {
            case SOUL -> {
                if (target instanceof ServerPlayer sp) SEHelper.decreaseSoulsNoDiscount(sp, 8);
                target.addEffect(new MobEffectInstance(MobEffects.WITHER, 45, 0));
            }
            case VOID -> {
                target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0));
                if (this.random.nextFloat() < 0.35F) {
                    double dx = (random.nextDouble() - 0.5) * 4.0;
                    double dz = (random.nextDouble() - 0.5) * 4.0;
                    if (level().noCollision(this, getBoundingBox().move(dx, 0, dz))
                            && !level().noCollision(this, getBoundingBox().move(dx, -0.4, dz)))
                        teleportTo(getX() + dx, getY(), getZ() + dz);
                }
            }
            case FROST -> target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 1));
            case NETHER -> target.setSecondsOnFire(4);
            case WILD -> {
                target.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0));
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 2));
            }
        }
    }

    private void spawnFactionBurst(WardenFaction faction, int count) {
        if (!(this.level() instanceof ServerLevel sl)) return;
        var pt = switch (faction) {
            case SOUL -> ParticleTypes.SOUL_FIRE_FLAME;
            case VOID -> ParticleTypes.PORTAL;
            case FROST -> ParticleTypes.SNOWFLAKE;
            case NETHER -> ParticleTypes.FLAME;
            case WILD -> ParticleTypes.HAPPY_VILLAGER;
        };
        sl.sendParticles(pt, this.getX(), this.getY() + 1.1, this.getZ(), count, 0.5, 0.5, 0.5, 0.06);
    }

    private void cleanupMinions() {
        if (!(this.level() instanceof ServerLevel sl)) return;
        this.activeMinions.removeIf(uuid -> {
            Entity e = sl.getEntity(uuid);
            return e == null || !e.isAlive();
        });
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean ok = super.doHurtTarget(target);
        if (ok && target instanceof LivingEntity le) {
            applyFactionEffect(le, getActiveFaction());
            if (getWardenClass() == WardenClass.WARRIOR) {
                this.playSound(ModSounds.SANCTUM_WARDEN_SLASH.get(), 0.85F, 1.0F);
            }
        }
        return ok;
    }

    @Override
    public void die(DamageSource cause) {
        super.die(cause);
        if (this.level() instanceof ServerLevel sl) {
            for (UUID uuid : this.activeMinions) {
                Entity e = sl.getEntity(uuid);
                if (e != null && e.isAlive()) e.discard();
            }
            this.activeMinions.clear();
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("WardenClass", this.entityData.get(DATA_CLASS));
        tag.putInt("PrimaryFaction", this.entityData.get(DATA_FACTION));
        tag.putInt("SecondaryFaction", this.entityData.get(DATA_SECONDARY_FACTION));
        tag.putBoolean("UsingSecondary", entityData.get(DATA_USING_SECONDARY));
        tag.putInt("SwapTimer", swapTimer);
        tag.putInt("SkillCooldown", skillCooldown);
        tag.putInt("RangerShots", rangerShots);
        for (int i = 0; i < activeMinions.size(); i++) tag.putUUID("Minion" + i, activeMinions.get(i));
        tag.putString("GarrisonTag", this.garrisonTag);
        if (this.anchorPos != null) {
            tag.putInt("AnchorX", this.anchorPos.getX());
            tag.putInt("AnchorY", this.anchorPos.getY());
            tag.putInt("AnchorZ", this.anchorPos.getZ());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        WardenClass role = WardenClass.byId(tag.getInt("WardenClass"));
        WardenFaction pri = WardenFaction.byId(tag.getInt("PrimaryFaction"));
        int secId = tag.contains("SecondaryFaction") ? tag.getInt("SecondaryFaction") : -1;
        WardenFaction sec = secId >= 0 ? WardenFaction.byId(secId) : null;
        BlockPos anc = tag.contains("AnchorX")
                ? new BlockPos(tag.getInt("AnchorX"), tag.getInt("AnchorY"), tag.getInt("AnchorZ"))
                : null;
        configure(role, pri, sec, anc, tag.getString("GarrisonTag"));
        if (tag.contains("Health")) setHealth(tag.getFloat("Health"));
        entityData.set(DATA_USING_SECONDARY, sec != null && tag.getBoolean("UsingSecondary"));
        if (tag.contains("SwapTimer")) swapTimer = Mth.clamp(tag.getInt("SwapTimer"), 1, 200);
        if (tag.contains("SkillCooldown")) skillCooldown = tag.getInt("SkillCooldown");
        rangerShots = tag.getInt("RangerShots");
        activeMinions.clear();
        for (int i = 0; i < 2; i++) if (tag.hasUUID("Minion" + i)) activeMinions.add(tag.getUUID("Minion" + i));
    }

    @Nullable @Override protected SoundEvent getHurtSound(DamageSource src) { return ModSounds.SANCTUM_WARDEN_HURT.get(); }
    @Nullable @Override protected SoundEvent getDeathSound() { return ModSounds.SANCTUM_WARDEN_DEATH.get(); }
}
