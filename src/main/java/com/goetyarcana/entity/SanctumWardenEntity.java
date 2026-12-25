package com.goetyarcana.entity;

import com.Polarice3.Goety.utils.SEHelper;
import com.goetyarcana.registry.ModEntities;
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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * 苍月圣殿守卫 V3.2（goetyarcana:sanctum_warden）— 四独立剪影职业 × 六大真实派系法术技能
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
        WILD(0x68F09B, "荒野"),
        SHRIEK(0xFF4F8B, "幽啸");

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

    private int skillCooldown = 40;
    private int swapTimer = 200;
    private int rangerShots = 0;
    private boolean pendingRangedFire = false;
    private final List<UUID> activeMinions = new ArrayList<>();
    @Nullable private BlockPos anchorPos;
    private String garrisonTag = "";

    public SanctumWardenEntity(EntityType<? extends SanctumWardenEntity> type, Level level) {
        super(type, level);
        this.xpReward = 18;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 65.0D)
                .add(Attributes.ARMOR, 6.0D)
                .add(Attributes.ATTACK_DAMAGE, 7.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.28D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.32D)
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
            @Override public boolean canUse() { return getWardenClass() == WardenClass.WARRIOR && super.canUse(); }
            @Override public boolean canContinueToUse() { return getWardenClass() == WardenClass.WARRIOR && super.canContinueToUse(); }
        });
        this.goalSelector.addGoal(2, new WardenRangedStrafeGoal(this));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8D));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    /** 远程职业保持射程并侧向走位，绝不贴脸近战也不 180° 背对玩家。 */
    private static final class WardenRangedStrafeGoal extends Goal {
        private final SanctumWardenEntity mob;
        private int strafeTime = 0;
        private boolean strafingLeft = false;

        WardenRangedStrafeGoal(SanctumWardenEntity mob) {
            this.mob = mob;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = this.mob.getTarget();
            return this.mob.getWardenClass() != WardenClass.WARRIOR && t != null && t.isAlive();
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void start() {
            this.mob.setAggressive(true);
            this.strafingLeft = this.mob.getRandom().nextBoolean();
            this.strafeTime = 24;
        }

        @Override
        public void stop() {
            this.mob.setAggressive(false);
            this.mob.getMoveControl().strafe(0.0F, 0.0F);
        }

        @Override
        public void tick() {
            LivingEntity target = this.mob.getTarget();
            if (target == null) return;
            WardenClass role = this.mob.getWardenClass();
            double minDist = switch (role) {
                case MAGE -> 7.0D;
                case SUMMONER -> 8.5D;
                case RANGER -> 7.5D;
                default -> 2.5D;
            };
            double maxDist = switch (role) {
                case MAGE -> 14.0D;
                case SUMMONER -> 16.0D;
                case RANGER -> 15.0D;
                default -> 4.0D;
            };
            double distSq = this.mob.distanceToSqr(target);
            boolean hasLos = this.mob.getSensing().hasLineOfSight(target);
            this.mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (!hasLos || distSq > maxDist * maxDist) {
                this.mob.getMoveControl().strafe(0.0F, 0.0F);
                this.mob.getNavigation().moveTo(target, 1.02D);
                return;
            }
            this.mob.getNavigation().stop();
            if (--this.strafeTime <= 0) {
                if (this.mob.getRandom().nextFloat() < 0.45F) this.strafingLeft = !this.strafingLeft;
                this.strafeTime = 22 + this.mob.getRandom().nextInt(20);
            }
            float forward = distSq < minDist * minDist ? -0.65F : (distSq > (maxDist - 2.0D) * (maxDist - 2.0D) ? 0.45F : 0.0F);
            float strafe = this.strafingLeft ? 0.55F : -0.55F;
            this.mob.getMoveControl().strafe(forward, strafe);
        }
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        if (super.isAlliedTo(other)) return true;
        if (other instanceof SanctumWardenEntity || other instanceof DreamMimicEntity) return true;
        return other.getTags().stream().anyMatch(t -> t.startsWith("goetyarcana_warden_minion:"));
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
    }

    @Override
    protected Component getTypeName() {
        WardenClass role = getWardenClass();
        WardenFaction pri = WardenFaction.byId(this.entityData.get(DATA_FACTION));
        int secId = this.entityData.get(DATA_SECONDARY_FACTION);
        String prefix = secId >= 0 ? (pri.zhName + "·" + WardenFaction.byId(secId).zhName) : pri.zhName;
        return Component.literal(prefix + "圣殿" + role.zhName);
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType reason, @Nullable SpawnGroupData data, @Nullable CompoundTag tag) {
        SpawnGroupData res = super.finalizeSpawn(level, difficulty, reason, data, tag);
        if (this.garrisonTag.isEmpty() && reason != MobSpawnType.CONVERSION) {
            WardenClass[] roles = WardenClass.values();
            WardenFaction[] factions = WardenFaction.values();
            configure(roles[this.random.nextInt(roles.length)], factions[this.random.nextInt(factions.length)], null, null, "");
        }
        return res;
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
        if (this.level().isClientSide) return;

        int ct = getCastTicks();
        if (ct > 0) {
            int nextCt = ct - 1;
            this.entityData.set(DATA_CAST_TICKS, nextCt);
            if (nextCt == 8 && this.pendingRangedFire) {
                this.pendingRangedFire = false;
                LivingEntity t = this.getTarget();
                if (t != null && t.isAlive()) {
                    performClassSkill(getWardenClass(), getActiveFaction(), t);
                }
            }
        }

        if (this.anchorPos != null && this.tickCount % 20 == 0) {
            double dy = this.anchorPos.getY() - this.getY();
            if (dy > 12.0D || this.distanceToSqr(Vec3.atCenterOf(this.anchorPos)) > 26.0D * 26.0D) {
                this.teleportTo(this.anchorPos.getX() + 0.5, this.anchorPos.getY() + 0.2, this.anchorPos.getZ() + 0.5);
                this.fallDistance = 0;
                this.setDeltaMovement(Vec3.ZERO);
            }
        }

        // 双派系高阶守卫每 10s 轮换主副派系与符文色
        if (this.entityData.get(DATA_SECONDARY_FACTION) >= 0 && --this.swapTimer <= 0) {
            this.entityData.set(DATA_USING_SECONDARY, !this.entityData.get(DATA_USING_SECONDARY));
            this.swapTimer = 200;
            spawnFactionBurst(getActiveFaction(), 16);
        }

        // 定期清理超寿随从
        if (this.tickCount % 40 == 0 && this.level() instanceof ServerLevel sl) {
            this.activeMinions.removeIf(uuid -> {
                Entity e = sl.getEntity(uuid);
                if (e == null || !e.isAlive()) return true;
                if (e.tickCount > 400) { e.discard(); return true; }
                return false;
            });
        }

        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()) return;

        WardenClass role = getWardenClass();
        if (--this.skillCooldown <= 0 && !this.pendingRangedFire && this.hasLineOfSight(target)) {
            if (role == WardenClass.WARRIOR) {
                this.swing(InteractionHand.MAIN_HAND);
                performClassSkill(role, getActiveFaction(), target);
            } else {
                // 远程职业先播放举杖 / 摇铃 / 拉弓蓄力前摇，倒计时至 ct==8 时发射
                this.entityData.set(DATA_CAST_TICKS, 22);
                this.pendingRangedFire = true;
                this.skillCooldown = switch (role) {
                    case SUMMONER -> 150;
                    case MAGE -> 56;
                    default -> 46;
                };
            }
        }
    }

    private void performClassSkill(WardenClass role, WardenFaction faction, LivingEntity target) {
        if (role == WardenClass.WARRIOR) this.entityData.set(DATA_CAST_TICKS, 18);
        if (!(this.level() instanceof ServerLevel sl)) return;
        Vec3 eye = this.getEyePosition();
        Vec3 aim = target.getBoundingBox().getCenter().subtract(eye).normalize();

        switch (role) {
            case WARRIOR -> {
                this.skillCooldown = 96;
                this.playSound(ModSounds.SANCTUM_WARDEN_SLASH.get(), 1.0F, 1.0F);
                Vec3 dir = target.position().subtract(this.position()).normalize();
                this.setDeltaMovement(dir.x * 0.85D, 0.16D, dir.z * 0.85D);
                AABB arc = this.getBoundingBox().inflate(3.0D, 1.2D, 3.0D);
                for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, arc, x -> x instanceof Player && x.isAlive())) {
                    e.hurt(this.damageSources().mobAttack(this), (float) role.damage * 0.9F);
                    applyFactionEffect(e, faction);
                }
                // 真实派系近战大招
                switch (faction) {
                    case FROST -> {
                        for (int i = 0; i < 3; i++) {
                            double ang = i * (Math.PI * 2.0 / 3.0) + this.random.nextDouble() * 0.4;
                            sl.addFreshEntity(new GlacierSpikeEntity(sl,
                                    this.getX() + Math.cos(ang) * 2.6, this.getY(), this.getZ() + Math.sin(ang) * 2.6, this, 45));
                        }
                    }
                    case NETHER -> sl.addFreshEntity(new InfernalPillarEntity(sl, target.getX(), target.getY(), target.getZ(), false, 60, this));
                    case WILD -> sl.addFreshEntity(new BrambleVinesEntity(sl, target, 40, true));
                    case VOID -> {
                        Vec3 back = target.position().subtract(target.getLookAngle().scale(2.2));
                        this.teleportTo(back.x, target.getY(), back.z);
                        target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0));
                    }
                    case SHRIEK -> {
                        Vec3 push = target.position().subtract(this.position()).normalize();
                        target.knockback(1.1D, -push.x, -push.z);
                    }
                    case SOUL -> sl.addFreshEntity(new SoulBurstEntity(sl, this, eye, aim));
                }
                spawnFactionBurst(faction, 20);
            }
            case MAGE -> {
                this.skillCooldown = 56;
                this.playSound(ModSounds.SANCTUM_WARDEN_CAST.get(), 1.0F, 1.04F);
                switch (faction) {
                    case SOUL -> {
                        sl.addFreshEntity(new SoulBurstEntity(sl, this, eye, aim));
                        if (target instanceof ServerPlayer sp) SEHelper.decreaseSoulsNoDiscount(sp, 6);
                    }
                    case VOID -> {
                        for (int attempt = 0; attempt < 3; attempt++) {
                            double dx = (this.random.nextDouble() - 0.5) * 4.5;
                            double dz = (this.random.nextDouble() - 0.5) * 4.5;
                            if (sl.noCollision(this, this.getBoundingBox().move(dx, 0.0D, dz))) {
                                this.teleportTo(this.getX() + dx, this.getY(), this.getZ() + dz);
                                break;
                            }
                        }
                        VoidBoltEntity vb = new VoidBoltEntity(sl, this);
                        vb.shoot(aim.x, aim.y, aim.z, 1.65F, 2.0F);
                        sl.addFreshEntity(vb);
                        sl.addFreshEntity(new SoulBurstEntity(sl, this, eye, aim));
                    }
                    case FROST -> {
                        FrostOrbEntity orb = new FrostOrbEntity(sl, this);
                        orb.shoot(aim.x, aim.y, aim.z, 1.25F, 2.0F);
                        sl.addFreshEntity(orb);
                        sl.addFreshEntity(new GlacierSpikeEntity(sl, target.getX(), target.getY(), target.getZ(), this, 45));
                        sl.addFreshEntity(new FallingIcicleEntity(sl, target.getX(), target.getY() + 8.0, target.getZ(), this));
                    }
                    case NETHER -> {
                        sl.addFreshEntity(new InfernalFireballEntity(sl, this, eye, aim.scale(0.9D), false));
                        sl.addFreshEntity(new InfernalPillarEntity(sl, target.getX(), target.getY(), target.getZ(), false, 60, this));
                    }
                    case WILD -> {
                        BrambleSeedEntity seed = new BrambleSeedEntity(sl, this);
                        seed.configure(3.5D, 65, true, 4);
                        seed.shoot(aim.x, aim.y + 0.14D, aim.z, 1.15F, 3.0F);
                        sl.addFreshEntity(seed);
                        if (this.distanceToSqr(target) <= 100.0D) {
                            sl.addFreshEntity(new BrambleVinesEntity(sl, target, 50, true));
                        }
                    }
                    case SHRIEK -> {
                        ShriekmawBoltEntity sb = new ShriekmawBoltEntity(sl, this, true);
                        sb.setDeltaMovement(aim.scale(1.15D));
                        sl.addFreshEntity(sb);
                    }
                }
                spawnFactionBurst(faction, 16);
            }
            case SUMMONER -> {
                this.skillCooldown = 150;
                this.playSound(ModSounds.SANCTUM_WARDEN_CAST.get(), 1.0F, 0.82F);
                cleanupMinions(sl);
                if (this.activeMinions.size() < 2) {
                    Mob m = createFactionMinion(sl, faction);
                    if (m != null) {
                        m.setPos(this.getX() + (this.random.nextDouble() - 0.5) * 2.2, this.getY() + 0.4,
                                this.getZ() + (this.random.nextDouble() - 0.5) * 2.2);
                        m.getPersistentData().putBoolean("goetyarcana_no_loot", true);
                        m.addTag("goetyarcana_warden_minion:" + this.getUUID());
                        m.setTarget(target);
                        sl.addFreshEntity(m);
                        this.activeMinions.add(m.getUUID());
                    }
                }
                spawnFactionBurst(faction, 22);
            }
            case RANGER -> {
                this.skillCooldown = 46;
                this.rangerShots++;
                this.playSound(SoundEvents.ARROW_SHOOT, 1.0F, 1.0F + this.random.nextFloat() * 0.2F);
                int volley = (this.rangerShots % 3 == 0) ? 3 : 1;
                for (int i = 0; i < volley; i++) {
                    float spread = volley == 1 ? 2.0F : (i - 1) * 9.5F;
                    switch (faction) {
                        case SOUL -> {
                            SoulArrowEntity arr = new SoulArrowEntity(sl, this);
                            arr.setBaseDamage(role.damage * 0.72D);
                            arr.pickup = AbstractArrow.Pickup.DISALLOWED;
                            arr.shoot(aim.x, aim.y + 0.08D, aim.z, 1.85F, Math.abs(spread) + 1.0F);
                            sl.addFreshEntity(arr);
                        }
                        case VOID -> {
                            VoidBoltEntity vb = new VoidBoltEntity(sl, this);
                            vb.shoot(aim.x, aim.y + 0.05D, aim.z, 1.85F, Math.abs(spread) + 1.0F);
                            sl.addFreshEntity(vb);
                        }
                        case FROST -> {
                            FrostOrbEntity orb = new FrostOrbEntity(sl, this);
                            orb.shoot(aim.x, aim.y + 0.06D, aim.z, 1.45F, Math.abs(spread) + 1.5F);
                            sl.addFreshEntity(orb);
                        }
                        case NETHER -> sl.addFreshEntity(new InfernalFireballEntity(sl, this, eye, aim.scale(0.95D), false));
                        case WILD -> {
                            SoulArrowEntity arr = new SoulArrowEntity(sl, this);
                            arr.setBaseDamage(role.damage * 0.65D);
                            arr.pickup = AbstractArrow.Pickup.DISALLOWED;
                            arr.shoot(aim.x, aim.y + 0.08D, aim.z, 1.75F, Math.abs(spread) + 1.5F);
                            sl.addFreshEntity(arr);
                            if (i == 0 && volley == 3) sl.addFreshEntity(new BrambleVinesEntity(sl, target, 40, true));
                        }
                        case SHRIEK -> {
                            ShriekmawBoltEntity sb = new ShriekmawBoltEntity(sl, this, false);
                            sb.setDeltaMovement(aim.scale(1.18D));
                            sl.addFreshEntity(sb);
                        }
                    }
                }
                spawnFactionBurst(faction, 12);
            }
        }
    }

    @Nullable
    private Mob createFactionMinion(ServerLevel sl, WardenFaction faction) {
        Mob m = switch (faction) {
            case SOUL, SHRIEK -> ModEntities.SHRIEK_WRAITH.get().create(sl);
            case VOID -> ModEntities.RIFT_STALKER.get().create(sl);
            case FROST -> EntityType.STRAY.create(sl);
            case NETHER -> EntityType.WITHER_SKELETON.create(sl);
            case WILD -> EntityType.CAVE_SPIDER.create(sl);
        };
        if (m == null) return null;
        double hp = switch (faction) {
            case WILD -> 14.0D;
            case SOUL, SHRIEK, FROST -> 16.0D;
            case VOID, NETHER -> 18.0D;
        };
        if (m.getAttribute(Attributes.MAX_HEALTH) != null) m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
        m.setHealth((float) hp);
        if (faction == WardenFaction.FROST) {
            m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        } else if (faction == WardenFaction.NETHER) {
            ItemStack blade = new ItemStack(Items.IRON_SWORD);
            blade.enchant(Enchantments.FIRE_ASPECT, 1);
            m.setItemSlot(EquipmentSlot.MAINHAND, blade);
        }
        return m;
    }

    private void applyFactionEffect(LivingEntity target, WardenFaction faction) {
        switch (faction) {
            case SOUL -> {
                if (target instanceof ServerPlayer sp) SEHelper.decreaseSoulsNoDiscount(sp, 8);
                target.addEffect(new MobEffectInstance(MobEffects.WITHER, 45, 0));
            }
            case VOID -> target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0));
            case FROST -> target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 75, 1));
            case NETHER -> target.setSecondsOnFire(4);
            case WILD -> {
                target.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0));
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 2));
            }
            case SHRIEK -> target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0));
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
            case SHRIEK -> ParticleTypes.SONIC_BOOM;
        };
        sl.sendParticles(pt, this.getX(), this.getY() + 1.1, this.getZ(), faction == WardenFaction.SHRIEK ? 1 : count, 0.5, 0.5, 0.5, 0.06);
    }

    private void cleanupMinions(ServerLevel sl) {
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
    }

    @Nullable @Override protected SoundEvent getHurtSound(DamageSource src) { return ModSounds.SANCTUM_WARDEN_HURT.get(); }
    @Nullable @Override protected SoundEvent getDeathSound() { return ModSounds.SANCTUM_WARDEN_DEATH.get(); }
}
