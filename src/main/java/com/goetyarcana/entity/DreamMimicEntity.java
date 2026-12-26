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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 百相模仿者「千面影偶」（goetyarcana:dream_mimic）— Phase 3B V2
 * 血量固定 55.0D，伤害严格随变成的生物（钳位 [3.0, 18.0]），战斗每 8~12s 或掉血 >= 15 自动随机切换形态。
 */
public class DreamMimicEntity extends Monster {

    public static final double FIXED_MAX_HEALTH = 55.0D;
    private static final double MIN_MIMIC_DAMAGE = 3.0D;
    private static final double MAX_MIMIC_DAMAGE = 18.0D;

    private static final EntityDataAccessor<String> DATA_DISGUISE_ID =
            SynchedEntityData.defineId(DreamMimicEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_SHIFT_TICKS =
            SynchedEntityData.defineId(DreamMimicEntity.class, EntityDataSerializers.INT);
    private static final int SHIFT_ANIM_TICKS = 30;
    private static final int SHIFT_SWAP_TICK = 15;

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
    private int rangedCooldown = 48;
    private float dmgSinceShift = 0.0F;
    @Nullable private ResourceLocation pendingDisguise;
    @Nullable private BlockPos anchorPos;
    private String garrisonTag = "";

    public DreamMimicEntity(EntityType<? extends DreamMimicEntity> type, Level level) {
        super(type, level);
        this.xpReward = 14;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, FIXED_MAX_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, 0.31D)
                .add(Attributes.ATTACK_DAMAGE, 5.0D)
                .add(Attributes.ARMOR, 4.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.45D)
                .add(Attributes.FOLLOW_RANGE, 26.0D);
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
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        if (super.isAlliedTo(other)) return true;
        if (other instanceof SanctumWardenEntity || other instanceof DreamMimicEntity) return true;
        return other.getTags().stream().anyMatch(t -> t.startsWith("goetyarcana_warden_minion:"));
    }

    public String getDisguiseId() { return this.entityData.get(DATA_DISGUISE_ID); }
    public int getShiftTicks() { return this.entityData.get(DATA_SHIFT_TICKS); }
    public String getGarrisonTag() { return this.garrisonTag; }

    public void setAnchor(@Nullable BlockPos pos, String tag) {
        this.anchorPos = pos == null ? null : pos.immutable();
        this.garrisonTag = tag == null ? "" : tag;
        if (pos != null) this.setPersistenceRequired();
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
                if (lower.contains(kw)) { banned = true; break; }
            }
            if (!banned) pool.add(id);
        }
        cachedPool = pool.isEmpty() ? new ArrayList<>(FALLBACK_POOL) : pool;
        return cachedPool;
    }

    private boolean isRangedDisguise(String id) {
        String s = id.toLowerCase(Locale.ROOT);
        return s.contains("skeleton") || s.contains("stray") || s.contains("pillager")
                || s.contains("blaze") || s.contains("witch") || s.contains("evoker")
                || s.contains("necromancer") || s.contains("warlock") || s.contains("heretic")
                || s.contains("mage") || s.contains("caster") || s.contains("cryologer")
                || s.contains("geomancer") || s.contains("wind_caller") || s.contains("wraith")
                || s.contains("ghast") || s.contains("shulker") || s.contains("guardian")
                || s.contains("archer") || s.contains("ranger") || s.contains("illusioner")
                || s.contains("drowned");
    }

    public void shiftDisguise() {
        if (this.level().isClientSide) return;
        List<ResourceLocation> pool = getDisguisePool();
        String current = getDisguiseId();
        ResourceLocation next = pool.get(this.random.nextInt(pool.size()));
        for (int i = 0; i < 4 && next.toString().equals(current) && pool.size() > 1; i++) {
            next = pool.get(this.random.nextInt(pool.size()));
        }
        this.shiftCooldown = 160 + this.random.nextInt(81);
        this.dmgSinceShift = 0.0F;
        if (current.isEmpty()) {
            // 首次刷出直接应用伪装并播短入场动画（避免呆站 1.5s）
            applyDisguise(next);
            this.pendingDisguise = null;
            this.entityData.set(DATA_SHIFT_TICKS, 14);
            if (this.level() instanceof ServerLevel sl) {
                sl.playSound(null, this.blockPosition(), ModSounds.DREAM_MIMIC_SHIFT.get(), SoundSource.HOSTILE, 0.70F, 1.15F);
                sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.0, this.getZ(), 26, 0.45, 0.6, 0.45, 0.30);
                sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.0, this.getZ(), 12, 0.36, 0.55, 0.36, 0.08);
            }
            return;
        }
        // 战斗中两阶段变身：30->15 暴露「千面瓷傀」真身开裂旋身，第 15 tick 爆发换壳，14->1 旋入新伪装
        this.pendingDisguise = next;
        this.entityData.set(DATA_SHIFT_TICKS, SHIFT_ANIM_TICKS);
        if (this.level() instanceof ServerLevel sl) {
            sl.playSound(null, this.blockPosition(), ModSounds.DREAM_MIMIC_AMBIENT.get(), SoundSource.HOSTILE, 0.75F, 1.32F);
            sl.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY() + 1.0, this.getZ(), 14, 0.4, 0.6, 0.4, 0.12);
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
        if (this.level().isClientSide) return;
        int st = getShiftTicks();
        if (st > 0) {
            int nextSt = st - 1;
            this.entityData.set(DATA_SHIFT_TICKS, nextSt);
            if (nextSt > 10) {
                Vec3 v = this.getDeltaMovement();
                this.setDeltaMovement(v.x * 0.35D, v.y, v.z * 0.35D);
            }
            if (nextSt == SHIFT_SWAP_TICK && this.pendingDisguise != null) {
                applyDisguise(this.pendingDisguise);
                this.pendingDisguise = null;
                if (this.level() instanceof ServerLevel sl) {
                    sl.playSound(null, this.blockPosition(), ModSounds.DREAM_MIMIC_SHIFT.get(), SoundSource.HOSTILE, 0.95F,
                            0.92F + this.random.nextFloat() * 0.16F);
                    sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.0, this.getZ(), 28, 0.5, 0.7, 0.5, 0.4);
                    sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.0, this.getZ(), 14, 0.38, 0.58, 0.38, 0.08);
                }
            }
            if (nextSt > 0 && this.pendingDisguise != null && nextSt % 3 == 0 && this.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.0, this.getZ(), 4, 0.35, 0.5, 0.35, 0.15);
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

        LivingEntity target = this.getTarget();
        this.setAggressive(target != null && target.isAlive());
        if (target != null && target.isAlive()) {
            if (getDisguiseId().isEmpty() || (getShiftTicks() == 0 && (--this.shiftCooldown <= 0 || this.dmgSinceShift >= 20.0F))) {
                shiftDisguise();
            }
            if (getShiftTicks() == 0 && isRangedDisguise(getDisguiseId()) && --this.rangedCooldown <= 0 && this.hasLineOfSight(target)) {
                double distSq = this.distanceToSqr(target);
                if (distSq >= 4.0D && distSq <= 256.0D) {
                    fireDisguiseProjectile(target);
                    this.rangedCooldown = 34 + this.random.nextInt(17);
                }
            }
        }
    }

    private void fireDisguiseProjectile(LivingEntity target) {
        this.swing(InteractionHand.MAIN_HAND);
        String id = getDisguiseId();
        String lower = id.toLowerCase(Locale.ROOT);
        Vec3 eye = this.getEyePosition();
        Vec3 dir = target.getBoundingBox().getCenter().subtract(eye).normalize();
        double dmg = resolveDisguiseDamage(new ResourceLocation(id));
        if (lower.contains("blaze") || lower.contains("ghast")) {
            InfernalFireballEntity fb = new InfernalFireballEntity(this.level(), this, eye, dir.scale(0.85D), false);
            this.level().addFreshEntity(fb);
            this.playSound(SoundEvents.BLAZE_SHOOT, 0.90F, 1.0F);
        } else if (lower.contains("cryologer") || lower.contains("stray")) {
            FrostOrbEntity orb = new FrostOrbEntity(this.level(), this);
            orb.shoot(dir.x, dir.y + 0.04D, dir.z, 1.35F, 2.5F);
            this.level().addFreshEntity(orb);
            this.playSound(SoundEvents.SNOW_GOLEM_SHOOT, 0.90F, 0.88F);
        } else if (lower.contains("necromancer") || lower.contains("warlock") || lower.contains("heretic")
                || lower.contains("mage") || lower.contains("caster") || lower.contains("wraith")
                || lower.contains("witch") || lower.contains("evoker") || lower.contains("illusioner")) {
            SoulBurstEntity burst = new SoulBurstEntity(this.level(), this, eye, dir);
            this.level().addFreshEntity(burst);
            this.playSound(ModSounds.SANCTUM_WARDEN_CAST.get(), 0.80F, 1.12F);
        } else {
            Arrow arrow = new Arrow(this.level(), this);
            arrow.setBaseDamage(Math.max(2.5D, dmg * 0.65D));
            arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
            arrow.shoot(dir.x, dir.y + 0.08D, dir.z, 1.55F, 4.5F);
            this.level().addFreshEntity(arrow);
            this.playSound(SoundEvents.ARROW_SHOOT, 0.90F, 1.0F);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean ok = super.hurt(source, amount);
        if (ok && !this.level().isClientSide && amount > 0) this.dmgSinceShift += amount;
        return ok;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("DisguiseId", getDisguiseId());
        tag.putInt("ShiftCooldown", this.shiftCooldown);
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
