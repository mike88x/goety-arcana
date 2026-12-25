package com.goetyarcana.entity;

import com.goetyarcana.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 百相模仿者（goetyarcana:dream_mimic）— Phase 3B 圣殿驻军
 * <ul>
 *   <li>血量固定 55.0D（Attributes.MAX_HEALTH），不随拟态生物变化；</li>
 *   <li>伤害严格随变成的生物（从 DefaultAttributes 读取并做 [3.0, 18.0] 安全钳位防模组秒杀怪）；</li>
 *   <li>动态扫描 ForgeRegistries.ENTITY_TYPES 收录所有非 Boss / 非特殊机制敌对生物，开战每 8~12s 或每掉血 >= 15 随机切换形态；</li>
 *   <li>附带守印锚点防跌落回锚机制。</li>
 * </ul>
 */
public class DreamMimicEntity extends Monster {

    public static final double FIXED_MAX_HEALTH = 55.0D;
    private static final double MIN_MIMIC_DAMAGE = 3.0D;
    private static final double MAX_MIMIC_DAMAGE = 18.0D;

    private static final EntityDataAccessor<String> DATA_DISGUISE_ID =
            SynchedEntityData.defineId(DreamMimicEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_SHIFT_TICKS =
            SynchedEntityData.defineId(DreamMimicEntity.class, EntityDataSerializers.INT);

    private static final Set<String> EXCLUDED_IDS = Set.of(
            "minecraft:ender_dragon", "minecraft:wither", "minecraft:warden", "minecraft:elder_guardian",
            "minecraft:creeper", "minecraft:enderman", "minecraft:shulker", "minecraft:vex",
            "minecraft:phantom", "minecraft:ghast", "minecraft:silverfish", "minecraft:endermite",
            "minecraft:giant", "minecraft:illusioner",
            "goetyarcana:dream_gazer", "goetyarcana:soul_trickster", "goetyarcana:dream_mimic",
            "goetyarcana:sanctum_warden", "goetyarcana:void_creeper", "goetyarcana:void_creeper_servant",
            "goetyarcana:enchanted_void_creeper_servant", "goetyarcana:rimecaster_lich",
            "goetyarcana:soul_bulwark", "goetyarcana:soul_cantor", "goetyarcana:shriek_amalgam"
    );
    private static final String[] BOSS_KEYWORDS = {
            "boss", "apostle", "vizier", "minister", "crone", "redstone_monstrosity", "ender_keeper", "wither", "dragon"
    };
    private static final List<ResourceLocation> FALLBACK_POOL = List.of(
            new ResourceLocation("minecraft", "zombie"),
            new ResourceLocation("minecraft", "husk"),
            new ResourceLocation("minecraft", "skeleton"),
            new ResourceLocation("minecraft", "stray"),
            new ResourceLocation("minecraft", "wither_skeleton"),
            new ResourceLocation("minecraft", "pillager"),
            new ResourceLocation("minecraft", "vindicator"),
            new ResourceLocation("minecraft", "blaze"),
            new ResourceLocation("minecraft", "piglin_brute"),
            new ResourceLocation("minecraft", "spider")
    );
    private static List<ResourceLocation> cachedPool;

    private int shiftCooldown = 160;
    private int rangedCooldown = 50;
    private float dmgSinceShift = 0.0F;
    @Nullable private BlockPos anchorPos;
    private String garrisonTag = "";

    public DreamMimicEntity(EntityType<? extends DreamMimicEntity> type, Level level) {
        super(type, level);
        this.xpReward = 14;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, FIXED_MAX_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, 0.28D)
                .add(Attributes.ATTACK_DAMAGE, 5.0D)
                .add(Attributes.ARMOR, 4.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.25D)
                .add(Attributes.FOLLOW_RANGE, 24.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_DISGUISE_ID, "");
        this.entityData.define(DATA_SHIFT_TICKS, 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15D, true));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.85D));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    public String getDisguiseId() {
        return this.entityData.get(DATA_DISGUISE_ID);
    }

    public int getShiftTicks() {
        return this.entityData.get(DATA_SHIFT_TICKS);
    }

    public void setAnchor(@Nullable BlockPos pos, String tag) {
        this.anchorPos = pos == null ? null : pos.immutable();
        this.garrisonTag = tag == null ? "" : tag;
        if (pos != null) {
            this.setPersistenceRequired();
        }
    }

    public String getGarrisonTag() {
        return this.garrisonTag;
    }

    private static List<ResourceLocation> getDisguisePool() {
        if (cachedPool != null && !cachedPool.isEmpty()) return cachedPool;
        List<ResourceLocation> pool = new ArrayList<>();
        for (EntityType<?> type : ForgeRegistries.ENTITY_TYPES.getValues()) {
            if (type.getCategory() != MobCategory.MONSTER) continue;
            ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(type);
            if (id == null) continue;
            String key = id.toString();
            if (EXCLUDED_IDS.contains(key)) continue;
            String lower = key.toLowerCase(Locale.ROOT);
            boolean banned = false;
            for (String kw : BOSS_KEYWORDS) {
                if (lower.contains(kw)) {
                    banned = true;
                    break;
                }
            }
            if (!banned) pool.add(id);
        }
        cachedPool = pool.isEmpty() ? new ArrayList<>(FALLBACK_POOL) : pool;
        return cachedPool;
    }

    private boolean isRangedDisguise(String id) {
        return id.contains("skeleton") || id.contains("stray") || id.contains("pillager")
                || id.contains("blaze") || id.contains("witch") || id.contains("evoker");
    }

    /** 切换随机拟态形态，并将本体攻击力同步为该生物的攻击力（血量始终锁定 55）。 */
    public void shiftDisguise() {
        if (this.level().isClientSide) return;
        List<ResourceLocation> pool = getDisguisePool();
        String current = getDisguiseId();
        ResourceLocation next = pool.get(this.random.nextInt(pool.size()));
        for (int i = 0; i < 4 && next.toString().equals(current) && pool.size() > 1; i++) {
            next = pool.get(this.random.nextInt(pool.size()));
        }
        applyDisguise(next);
        this.entityData.set(DATA_SHIFT_TICKS, 20);
        this.shiftCooldown = 160 + this.random.nextInt(81);
        this.dmgSinceShift = 0.0F;
        if (this.level() instanceof ServerLevel sl) {
            sl.playSound(null, this.blockPosition(), ModSounds.DREAM_MIMIC_SHIFT.get(), SoundSource.HOSTILE, 0.9F,
                    0.92F + this.random.nextFloat() * 0.16F);
            sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.0, this.getZ(), 22, 0.45, 0.65, 0.45, 0.35);
            sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.0, this.getZ(), 10, 0.35, 0.55, 0.35, 0.06);
        }
    }

    private void applyDisguise(ResourceLocation id) {
        this.entityData.set(DATA_DISGUISE_ID, id.toString());
        double mappedDmg = resolveDisguiseDamage(id);
        AttributeInstance atk = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atk != null) atk.setBaseValue(mappedDmg);
        AttributeInstance hp = this.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null && Math.abs(hp.getBaseValue() - FIXED_MAX_HEALTH) > 0.01D) {
            hp.setBaseValue(FIXED_MAX_HEALTH);
        }
    }

    @SuppressWarnings("unchecked")
    private double resolveDisguiseDamage(ResourceLocation id) {
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(id);
        double dmg = 5.0D;
        if (type != null) {
            try {
                if (DefaultAttributes.hasSupplier((EntityType<? extends LivingEntity>) type)) {
                    var sup = DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) type);
                    if (sup.hasAttribute(Attributes.ATTACK_DAMAGE)) {
                        dmg = sup.getValue(Attributes.ATTACK_DAMAGE);
                    } else if (isRangedDisguise(id.toString())) {
                        dmg = id.toString().contains("blaze") ? 6.0D : 5.0D;
                    }
                }
            } catch (Throwable ignored) {
                dmg = 5.0D;
            }
        }
        return Mth.clamp(dmg, MIN_MIMIC_DAMAGE, MAX_MIMIC_DAMAGE);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide || !isAlive()) return;

        int st = getShiftTicks();
        if (st > 0) this.entityData.set(DATA_SHIFT_TICKS, st - 1);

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

        LivingEntity target = this.getTarget();
        if (target != null && target.isAlive() && canAttack(target)) {
            if (getDisguiseId().isEmpty()) {
                shiftDisguise();
            } else if (--this.shiftCooldown <= 0 || this.dmgSinceShift >= 15.0F) {
                shiftDisguise();
            }
            // 远程拟态形态自动补发投射物（不拆块）
            if (isRangedDisguise(getDisguiseId()) && --this.rangedCooldown <= 0 && this.hasLineOfSight(target)) {
                double distSq = this.distanceToSqr(target);
                if (distSq >= 25.0D && distSq <= 256.0D) {
                    fireDisguiseProjectile(target);
                    this.rangedCooldown = 48 + this.random.nextInt(20);
                }
            }
        }
    }

    private void fireDisguiseProjectile(LivingEntity target) {
        String id = getDisguiseId();
        double dx = target.getX() - this.getX();
        double dy = target.getY(0.5D) - this.getEyeY();
        double dz = target.getZ() - this.getZ();
        double dmg = resolveDisguiseDamage(new ResourceLocation(id));
        if (id.contains("blaze")) {
            SmallFireball fb = new SmallFireball(this.level(), this, dx, dy, dz);
            fb.setPos(this.getX(), this.getEyeY() - 0.1D, this.getZ());
            this.level().addFreshEntity(fb);
        } else {
            Arrow arrow = new Arrow(this.level(), this);
            arrow.setBaseDamage(Math.max(2.0D, dmg * 0.65D));
            arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
            arrow.shoot(dx, dy + Math.hypot(dx, dz) * 0.16D, dz, 1.55F, 5.0F);
            this.level().addFreshEntity(arrow);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        float before = getHealth();
        boolean ok = super.hurt(source, amount);
        if (ok && !this.level().isClientSide && amount > 0) {
            this.dmgSinceShift += Math.max(0, before - getHealth());
        }
        return ok;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("DisguiseId", getDisguiseId());
        tag.putInt("ShiftCooldown", this.shiftCooldown);
        tag.putFloat("DamageSinceShift", dmgSinceShift);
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
        String id = tag.getString("DisguiseId");
        if (!id.isEmpty()) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl != null) applyDisguise(rl);
        }
        if (tag.contains("ShiftCooldown")) this.shiftCooldown = tag.getInt("ShiftCooldown");
        dmgSinceShift = tag.getFloat("DamageSinceShift");
        this.garrisonTag = tag.getString("GarrisonTag");
        if (tag.contains("AnchorX")) {
            this.anchorPos = new BlockPos(tag.getInt("AnchorX"), tag.getInt("AnchorY"), tag.getInt("AnchorZ"));
        }
        this.setHealth(Math.min(this.getHealth(), (float) FIXED_MAX_HEALTH));
    }

    @Nullable @Override protected SoundEvent getAmbientSound() { return ModSounds.DREAM_MIMIC_AMBIENT.get(); }
    @Nullable @Override protected SoundEvent getHurtSound(DamageSource src) { return ModSounds.SANCTUM_WARDEN_HURT.get(); }
    @Nullable @Override protected SoundEvent getDeathSound() { return ModSounds.SANCTUM_WARDEN_DEATH.get(); }
}
