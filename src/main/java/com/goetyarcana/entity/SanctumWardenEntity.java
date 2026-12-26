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
import net.minecraft.tags.DamageTypeTags;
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
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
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
 * 苍月圣殿守卫 V3.6（goetyarcana:sanctum_warden）— 四独立剪影职业 × 六大轻量派系技能 + 全同步动作状态机
 */
public class SanctumWardenEntity extends Monster {

    public static final int ACTION_NONE = 0;
    public static final int ACTION_WARRIOR_VERTICAL_CHOP = 1;
    public static final int ACTION_WARRIOR_HORIZONTAL_SLASH = 2;
    public static final int ACTION_WARRIOR_SHIELD_CHARGE = 3;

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
    private static final EntityDataAccessor<Integer> DATA_ACTION_TYPE =
            SynchedEntityData.defineId(SanctumWardenEntity.class, EntityDataSerializers.INT);

    private int skillCooldown = 40;
    private int swapTimer = 200;
    private int rangerShots = 0;
    private boolean pendingRangedFire = false;
    private boolean pendingWarriorSwing = false;
    private boolean pendingWarriorSkill = false;
    private int warriorMeleeCooldown = 0;
    private boolean warriorNextHorizontal = false;
    private boolean chargeHitDone = false;
    private int warriorSkillAction = ACTION_WARRIOR_VERTICAL_CHOP;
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
        this.entityData.define(DATA_ACTION_TYPE, ACTION_NONE);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new WarriorCombatGoal(this));
        this.goalSelector.addGoal(2, new WardenRangedStrafeGoal(this));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8D));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    /** 战士专属近战 AI：进入距离先起手挥剑前摇，伤害统一在劈落帧 (ct == 6) 结算，彻底消除先掉血后挥剑与背身。 */
    private static final class WarriorCombatGoal extends Goal {
        private final SanctumWardenEntity mob;

        WarriorCombatGoal(SanctumWardenEntity mob) {
            this.mob = mob;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = this.mob.getTarget();
            return this.mob.getWardenClass() == WardenClass.WARRIOR && t != null && t.isAlive();
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void start() {
            this.mob.setAggressive(true);
        }

        @Override
        public void stop() {
            this.mob.setAggressive(false);
            this.mob.getNavigation().stop();
        }

        @Override
        public void tick() {
            LivingEntity target = this.mob.getTarget();
            if (target == null) return;
            this.mob.lookAt(target, 40.0F, 40.0F);
            this.mob.getLookControl().setLookAt(target, 40.0F, 40.0F);
            int ct = this.mob.getCastTicks();
            int act = this.mob.getActionType();
            if (ct > 0) {
                this.mob.yBodyRot = this.mob.yHeadRot;
            }
            if (act == ACTION_WARRIOR_SHIELD_CHARGE && ct > 0) {
                this.mob.getNavigation().stop();
                return;
            }
            double distSq = this.mob.distanceToSqr(target);
            if (ct > 0 && distSq <= 6.25D) {
                this.mob.getNavigation().stop();
            } else if (distSq > 6.25D) {
                this.mob.getNavigation().moveTo(target, 1.14D);
            } else {
                this.mob.getNavigation().stop();
            }
            if (distSq <= 7.84D && ct == 0 && this.mob.warriorMeleeCooldown <= 0 && this.mob.hasLineOfSight(target)) {
                int nextAct = this.mob.warriorNextHorizontal ? ACTION_WARRIOR_HORIZONTAL_SLASH : ACTION_WARRIOR_VERTICAL_CHOP;
                this.mob.warriorNextHorizontal = !this.mob.warriorNextHorizontal;
                this.mob.entityData.set(DATA_ACTION_TYPE, nextAct);
                this.mob.entityData.set(DATA_CAST_TICKS, 18);
                this.mob.pendingWarriorSwing = true;
                this.mob.pendingWarriorSkill = false;
                this.mob.warriorMeleeCooldown = 26;
            }
        }
    }

    /** 远程职业保持射程、施法锁面向、碰墙自动侧绕脱困，绝不贴脸近战也不侧移拉歪射箭。 */
    private static final class WardenRangedStrafeGoal extends Goal {
        private final SanctumWardenEntity mob;
        private int strafeTime = 0;
        private int wallAvoidTicks = 0;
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
            int ct = this.mob.getCastTicks();
            this.mob.lookAt(target, 35.0F, 35.0F);
            this.mob.getLookControl().setLookAt(target, 35.0F, 35.0F);
            if (ct > 0) {
                this.mob.yBodyRot = this.mob.yHeadRot;
            }
            if (!hasLos || distSq > maxDist * maxDist) {
                this.mob.getMoveControl().strafe(0.0F, 0.0F);
                this.mob.getNavigation().moveTo(target, 1.02D);
                return;
            }
            this.mob.getNavigation().stop();
            if (this.mob.horizontalCollision) {
                this.strafingLeft = !this.strafingLeft;
                this.strafeTime = 24 + this.mob.getRandom().nextInt(16);
                this.wallAvoidTicks = 14;
            } else if (--this.strafeTime <= 0) {
                if (this.mob.getRandom().nextFloat() < 0.45F) this.strafingLeft = !this.strafingLeft;
                this.strafeTime = 22 + this.mob.getRandom().nextInt(20);
            }
            if (this.wallAvoidTicks > 0) this.wallAvoidTicks--;
            float forward = distSq < minDist * minDist ? -0.65F : (distSq > (maxDist - 2.0D) * (maxDist - 2.0D) ? 0.45F : 0.0F);
            float strafe = this.strafingLeft ? 0.55F : -0.55F;
            if (this.wallAvoidTicks > 0) {
                if (forward < 0.0F) forward = 0.38F;
                strafe = this.strafingLeft ? 0.70F : -0.70F;
            }
            if (role == WardenClass.RANGER && ct >= 8 && ct <= 26) {
                forward *= 0.35F;
                strafe *= 0.35F;
            }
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
    public int getActionType() { return this.entityData.get(DATA_ACTION_TYPE); }
    public String getGarrisonTag() { return this.garrisonTag; }

    @Override
    public void aiStep() {
        super.aiStep();
        if (getCastTicks() > 0) {
            this.yBodyRot = this.yHeadRot;
            this.yBodyRotO = this.yHeadRotO;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) return;

        if (this.warriorMeleeCooldown > 0) this.warriorMeleeCooldown--;
        WardenClass role = getWardenClass();
        int ct = getCastTicks();
        if (ct > 0) {
            int nextCt = ct - 1;
            int act = getActionType();
            this.entityData.set(DATA_CAST_TICKS, nextCt);

            // 分职业前摇音效、聚能粒子与击发节点
            if (role == WardenClass.RANGER) {
                if (nextCt == 20) {
                    this.playSound(SoundEvents.CROSSBOW_LOADING_START, 0.50F, 1.35F);
                } else if (nextCt == 8 && this.pendingRangedFire) {
                    this.pendingRangedFire = false;
                    LivingEntity t = this.getTarget();
                    if (t != null && t.isAlive()) performClassSkill(role, getActiveFaction(), t);
                }
            } else if (role == WardenClass.MAGE) {
                if (nextCt == 23 || nextCt == 19 || nextCt == 15) {
                    spawnFactionBurst(getActiveFaction(), 5);
                } else if (nextCt == 11 && this.pendingRangedFire) {
                    this.pendingRangedFire = false;
                    LivingEntity t = this.getTarget();
                    if (t != null && t.isAlive()) performClassSkill(role, getActiveFaction(), t);
                }
            } else if (role == WardenClass.SUMMONER) {
                if (nextCt == 18 || nextCt == 14) {
                    this.playSound(SoundEvents.BELL_BLOCK, 0.55F, 1.85F);
                    spawnFactionBurst(getActiveFaction(), 6);
                } else if (nextCt == 9 && this.pendingRangedFire) {
                    this.pendingRangedFire = false;
                    LivingEntity t = this.getTarget();
                    if (t != null && t.isAlive()) performClassSkill(role, getActiveFaction(), t);
                }
            } else if (role == WardenClass.WARRIOR) {
                LivingEntity faceT = this.getTarget();
                if (faceT != null && faceT.isAlive()) {
                    this.getLookControl().setLookAt(faceT, 40.0F, 40.0F);
                    this.yBodyRot = this.yHeadRot;
                }
                if (act == ACTION_WARRIOR_SHIELD_CHARGE && nextCt >= 7 && nextCt <= 20) {
                    if (faceT != null && faceT.isAlive() && this.level() instanceof ServerLevel sl) {
                        Vec3 diff = faceT.position().subtract(this.position());
                        Vec3 flat = new Vec3(diff.x, 0.0D, diff.z);
                        if (flat.lengthSqr() > 1.0E-4D) {
                            Vec3 dir = flat.normalize();
                            this.setDeltaMovement(dir.x * 0.58D, this.getDeltaMovement().y, dir.z * 0.58D);
                            if (nextCt % 2 == 0) spawnFactionBurst(getActiveFaction(), 3);
                            if (!this.chargeHitDone && this.distanceToSqr(faceT) <= 4.5D) {
                                this.chargeHitDone = true;
                                this.playSound(SoundEvents.SHIELD_BLOCK, 1.15F, 0.78F);
                                AABB bashBox = this.getBoundingBox().inflate(2.3D, 1.0D, 2.3D);
                                for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, bashBox,
                                        x -> x instanceof Player && x.isAlive())) {
                                    e.hurt(this.damageSources().mobAttack(this), (float) role.damage * 0.85F);
                                    e.knockback(1.05D, -dir.x, -dir.z);
                                    applyFactionEffect(e, getActiveFaction());
                                }
                                // 盾撞击退后无缝衔接一记竖劈前摇（伤害于 ct == 6 结算，不再同帧叠伤）
                                this.warriorSkillAction = ACTION_WARRIOR_VERTICAL_CHOP;
                                this.entityData.set(DATA_ACTION_TYPE, ACTION_WARRIOR_VERTICAL_CHOP);
                                this.entityData.set(DATA_CAST_TICKS, 16);
                                this.pendingWarriorSkill = true;
                                this.pendingWarriorSwing = false;
                                nextCt = 16;
                            }
                        }
                    }
                } else if (nextCt == 6) {
                    if (this.pendingWarriorSkill) {
                        this.pendingWarriorSkill = false;
                        this.pendingWarriorSwing = false;
                        if (faceT != null && faceT.isAlive()) performClassSkill(role, getActiveFaction(), faceT);
                    } else if (this.pendingWarriorSwing) {
                        this.pendingWarriorSwing = false;
                        performWarriorBasicSwing(act, getActiveFaction());
                    }
                }
            }

            if (nextCt == 0) {
                this.pendingRangedFire = false;
                this.pendingWarriorSwing = false;
                this.pendingWarriorSkill = false;
                this.entityData.set(DATA_ACTION_TYPE, ACTION_NONE);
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

        if (--this.skillCooldown <= 0 && !this.pendingRangedFire && getCastTicks() == 0 && this.hasLineOfSight(target)) {
            if (role == WardenClass.WARRIOR) {
                double distSq = this.distanceToSqr(target);
                if (distSq >= 10.24D && distSq <= 169.0D) {
                    // 中远距举盾冲刺（含正面减伤与撞击衔接竖劈）
                    this.pendingWarriorSwing = false;
                    this.pendingWarriorSkill = false;
                    this.entityData.set(DATA_ACTION_TYPE, ACTION_WARRIOR_SHIELD_CHARGE);
                    this.entityData.set(DATA_CAST_TICKS, 28);
                    this.chargeHitDone = false;
                    this.skillCooldown = 108;
                    this.playSound(SoundEvents.SHIELD_BLOCK, 0.95F, 1.15F);
                } else if (distSq <= 16.0D) {
                    // 近身重斩：竖劈与横砍交替，统一在 ct == 6 结算伤害
                    int act = this.warriorNextHorizontal ? ACTION_WARRIOR_HORIZONTAL_SLASH : ACTION_WARRIOR_VERTICAL_CHOP;
                    this.warriorNextHorizontal = !this.warriorNextHorizontal;
                    this.warriorSkillAction = act;
                    this.pendingWarriorSkill = true;
                    this.pendingWarriorSwing = false;
                    this.entityData.set(DATA_ACTION_TYPE, act);
                    this.entityData.set(DATA_CAST_TICKS, 18);
                    this.skillCooldown = 88;
                }
            } else if (role == WardenClass.RANGER) {
                // 射手四段式：34->26 探背抽箭, 26->20 举弓搭弦, 20->8 满月拉弓, 8->1 撒放甩手
                this.entityData.set(DATA_CAST_TICKS, 34);
                this.pendingRangedFire = true;
                this.skillCooldown = 54;
                this.playSound(SoundEvents.ARMOR_EQUIP_LEATHER, 0.55F, 1.35F);
            } else if (role == WardenClass.MAGE) {
                this.entityData.set(DATA_CAST_TICKS, 26);
                this.pendingRangedFire = true;
                this.skillCooldown = 60;
            } else {
                this.entityData.set(DATA_CAST_TICKS, 30);
                this.pendingRangedFire = true;
                this.skillCooldown = 150;
            }
        }
    }

    /** 战士平 A 挥剑结算（于模型劈落/横扫正中帧 ct == 6 调用，支持看前摇走位躲刀）。 */
    private void performWarriorBasicSwing(int act, WardenFaction faction) {
        if (!(this.level() instanceof ServerLevel sl)) return;
        boolean horizontal = (act == ACTION_WARRIOR_HORIZONTAL_SLASH);
        this.playSound(ModSounds.SANCTUM_WARDEN_SLASH.get(), 0.92F, horizontal ? 1.06F : 0.86F);
        Vec3 look = this.getLookAngle();
        Vec3 flatLook = new Vec3(look.x, 0.0D, look.z);
        if (flatLook.lengthSqr() < 1.0E-4D) {
            float rad = this.yHeadRot * ((float) Math.PI / 180.0F);
            flatLook = new Vec3(-Math.sin(rad), 0.0D, Math.cos(rad));
        } else {
            flatLook = flatLook.normalize();
        }
        AABB hitBox;
        if (horizontal) {
            hitBox = this.getBoundingBox().inflate(2.7D, 1.2D, 2.7D);
            sl.sendParticles(ParticleTypes.SWEEP_ATTACK, this.getX() + flatLook.x * 1.5D, this.getY() + 1.1D,
                    this.getZ() + flatLook.z * 1.5D, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        } else {
            Vec3 center = this.position().add(flatLook.scale(1.35D));
            hitBox = new AABB(center.x - 1.55D, this.getY() - 0.2D, center.z - 1.55D,
                    center.x + 1.55D, this.getY() + this.getBbHeight() + 0.6D, center.z + 1.55D);
            sl.sendParticles(ParticleTypes.CRIT, this.getX() + flatLook.x * 1.4D, this.getY() + 1.0D,
                    this.getZ() + flatLook.z * 1.4D, 10, 0.35D, 0.55D, 0.35D, 0.12D);
            spawnFactionBurst(faction, 6);
        }
        double maxDistSq = horizontal ? 11.5D : 9.6D;
        boolean hitPrimary = false;
        for (Player pl : sl.getEntitiesOfClass(Player.class, hitBox, LivingEntity::isAlive)) {
            if (this.distanceToSqr(pl) > maxDistSq) continue;
            Vec3 toPl = new Vec3(pl.getX() - this.getX(), 0.0D, pl.getZ() - this.getZ());
            if (toPl.lengthSqr() > 1.0E-4D && flatLook.dot(toPl.normalize()) <= -0.25D) continue;
            float dmg = (float) WardenClass.WARRIOR.damage * (hitPrimary ? 0.60F : 1.0F);
            if (!horizontal && hitPrimary) continue;
            pl.hurt(this.damageSources().mobAttack(this), dmg);
            applyFactionEffect(pl, faction);
            hitPrimary = true;
        }
    }

    private void performClassSkill(WardenClass role, WardenFaction faction, LivingEntity target) {
        if (!(this.level() instanceof ServerLevel sl)) return;
        Vec3 eye = this.getEyePosition();
        Vec3 aim = target.getBoundingBox().getCenter().subtract(eye).normalize();

        switch (role) {
            case WARRIOR -> {
                this.playSound(ModSounds.SANCTUM_WARDEN_SLASH.get(), 1.0F,
                        this.warriorSkillAction == ACTION_WARRIOR_VERTICAL_CHOP ? 0.85F : 1.08F);
                AABB arc = this.getBoundingBox().inflate(3.0D, 1.2D, 3.0D);
                if (this.warriorSkillAction == ACTION_WARRIOR_HORIZONTAL_SLASH) {
                    sl.sendParticles(ParticleTypes.SWEEP_ATTACK, this.getX() + aim.x * 1.6, this.getY() + 1.1,
                            this.getZ() + aim.z * 1.6, 1, 0.0, 0.0, 0.0, 0.0);
                } else {
                    sl.sendParticles(ParticleTypes.CRIT, this.getX() + aim.x * 1.4D, this.getY() + 1.0D,
                            this.getZ() + aim.z * 1.4D, 10, 0.35D, 0.55D, 0.35D, 0.12D);
                }
                for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, arc, x -> x instanceof Player && x.isAlive())) {
                    if (this.distanceToSqr(e) > 14.44D) continue;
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
                        if (sl.noCollision(this, this.getBoundingBox().move(back.x - this.getX(), target.getY() - this.getY(), back.z - this.getZ()))) {
                            this.teleportTo(back.x, target.getY(), back.z);
                        }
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
                this.skillCooldown = 60;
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
                        // 去越级：改用虚空强化 SoulBurstEntity，撤掉重型 VoidBoltEntity
                        SoulBurstEntity burst = new SoulBurstEntity(sl, this, this.getEyePosition(),
                                target.getBoundingBox().getCenter().subtract(this.getEyePosition()).normalize());
                        burst.setVoidCharged(true);
                        sl.addFreshEntity(burst);
                        sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.0, this.getZ(), 14, 0.45, 0.55, 0.45, 0.25);
                        if (this.distanceToSqr(target) <= 196.0D) {
                            sl.sendParticles(ParticleTypes.PORTAL, target.getX(), target.getY() + 1.0, target.getZ(), 8, 0.3, 0.4, 0.3, 0.15);
                        }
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
                        // 去越级：轻量幽啸音波脉冲，撤掉满蓄骸啸大炮
                        this.playSound(SoundEvents.WARDEN_SONIC_BOOM, 0.55F, 1.55F);
                        java.util.Set<UUID> hit = new java.util.HashSet<>();
                        for (double d = 1.8D; d <= 11.4D; d += 1.6D) {
                            Vec3 p = eye.add(aim.scale(d));
                            sl.sendParticles(ParticleTypes.SCULK_SOUL, p.x, p.y, p.z, 2, 0.18, 0.18, 0.18, 0.02);
                            if (Math.abs(d - 6.6D) < 0.85D) {
                                sl.sendParticles(ParticleTypes.SONIC_BOOM, p.x, p.y, p.z, 1, 0.0, 0.0, 0.0, 0.0);
                            }
                            AABB box = new AABB(p.x - 1.6D, p.y - 1.6D, p.z - 1.6D, p.x + 1.6D, p.y + 1.6D, p.z + 1.6D);
                            for (Player pl : sl.getEntitiesOfClass(Player.class, box, LivingEntity::isAlive)) {
                                if (hit.add(pl.getUUID())) {
                                    pl.hurt(this.damageSources().indirectMagic(this, this), (float) role.damage * 1.0F);
                                    pl.knockback(0.55D, -aim.x, -aim.z);
                                    pl.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0));
                                }
                            }
                        }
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
                        double baseAng = Math.atan2(aim.z, aim.x);
                        double spawnX = this.getX();
                        double spawnY = this.getY() + 0.1D;
                        double spawnZ = this.getZ();
                        for (int attempt = 0; attempt < 6; attempt++) {
                            double ang = baseAng + (this.random.nextDouble() - 0.5D) * 2.2D;
                            double r = 1.4D + this.random.nextDouble() * 1.2D;
                            double cx = this.getX() + Math.cos(ang) * r;
                            double cy = this.getY() + 0.2D;
                            double cz = this.getZ() + Math.sin(ang) * r;
                            m.setPos(cx, cy, cz);
                            if (sl.noCollision(m, m.getBoundingBox().deflate(0.02D))) {
                                spawnX = cx;
                                spawnY = cy;
                                spawnZ = cz;
                                break;
                            }
                        }
                        m.setPos(spawnX, spawnY, spawnZ);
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
                this.skillCooldown = 54;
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
                            // 去越级：轻量虚空暗影矢，彻底根治糊屏巨型暗灰方块
                            Arrow arr = new Arrow(sl, this);
                            arr.setBaseDamage(role.damage * 0.68D);
                            arr.pickup = AbstractArrow.Pickup.DISALLOWED;
                            arr.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 35, 0));
                            arr.shoot(aim.x, aim.y + 0.06D, aim.z, 1.85F, Math.abs(spread) + 1.0F);
                            sl.addFreshEntity(arr);
                            sl.sendParticles(ParticleTypes.PORTAL, eye.x, eye.y, eye.z, 6, 0.2, 0.2, 0.2, 0.12);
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
                            // 去越级：轻量幽啸鸣箭
                            Arrow arr = new Arrow(sl, this);
                            arr.setBaseDamage(role.damage * 0.68D);
                            arr.pickup = AbstractArrow.Pickup.DISALLOWED;
                            arr.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 55, 0));
                            arr.shoot(aim.x, aim.y + 0.06D, aim.z, 1.80F, Math.abs(spread) + 1.0F);
                            sl.addFreshEntity(arr);
                            if (i == 0) this.playSound(SoundEvents.SCULK_SHRIEKER_SHRIEK, 0.30F, 1.75F);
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
    public boolean hurt(DamageSource source, float amount) {
        if (getWardenClass() == WardenClass.WARRIOR
                && getActionType() == ACTION_WARRIOR_SHIELD_CHARGE
                && getCastTicks() >= 6
                && !source.is(DamageTypeTags.BYPASSES_SHIELD)) {
            amount *= 0.55F;
            this.playSound(SoundEvents.SHIELD_BLOCK, 0.9F, 1.05F);
        }
        return super.hurt(source, amount);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean ok = super.doHurtTarget(target);
        if (ok && target instanceof LivingEntity le) {
            applyFactionEffect(le, getActiveFaction());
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
