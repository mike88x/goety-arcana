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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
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
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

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
    private int blazeBurstLeft = 0;
    private int blazeBurstDelay = 0;
    private float dmgSinceShift = 0.0F;
    @Nullable private UUID mimicMinionUuid;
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

    private boolean hasActiveSignatureSkill(String id) {
        if (isRangedDisguise(id)) return true;
        String s = id.toLowerCase(Locale.ROOT);
        return s.contains("spider") || s.contains("void") || s.contains("rift") || s.contains("stalker")
                || s.contains("wild") || s.contains("vine") || s.contains("moss") || s.contains("whisper")
                || s.contains("frost") || s.contains("ice") || s.contains("rime")
                || s.contains("shriek") || s.contains("storm")
                || s.contains("nether") || s.contains("pyro") || s.contains("infernal")
                || s.contains("cultist") || s.contains("lich");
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
        if (this.mimicMinionUuid != null && this.tickCount % 40 == 0 && this.level() instanceof ServerLevel sl) {
            Entity m = sl.getEntity(this.mimicMinionUuid);
            if (m == null || !m.isAlive()) {
                this.mimicMinionUuid = null;
            } else if (m.tickCount > 220) {
                m.discard();
                this.mimicMinionUuid = null;
            }
        }
        if (target != null && target.isAlive()) {
            if (getDisguiseId().isEmpty() || (getShiftTicks() == 0 && (--this.shiftCooldown <= 0 || this.dmgSinceShift >= 20.0F))) {
                shiftDisguise();
            }
            if (this.blazeBurstLeft > 0 && getShiftTicks() == 0 && this.level() instanceof ServerLevel sl) {
                if (--this.blazeBurstDelay <= 0) {
                    Vec3 eye = this.getEyePosition();
                    Vec3 dir = target.getBoundingBox().getCenter().subtract(eye).normalize();
                    sl.addFreshEntity(new InfernalFireballEntity(sl, this, eye, dir.scale(0.88D), false));
                    this.playSound(SoundEvents.BLAZE_SHOOT, 0.85F, 1.04F);
                    this.blazeBurstLeft--;
                    this.blazeBurstDelay = 6;
                }
            }
            if (getShiftTicks() == 0 && hasActiveSignatureSkill(getDisguiseId()) && --this.rangedCooldown <= 0 && this.hasLineOfSight(target)) {
                double distSq = this.distanceToSqr(target);
                if (distSq >= 3.2D && distSq <= 256.0D) {
                    performDisguiseSignatureSkill(target);
                    this.rangedCooldown = 38 + this.random.nextInt(18);
                }
            }
        }
    }

    /** 根据当前伪装形态施放原版 / Goety 对应招牌绝活（零崩溃风险，绝不拆圣殿）。 */
    private void performDisguiseSignatureSkill(LivingEntity target) {
        if (!(this.level() instanceof ServerLevel sl)) return;
        this.swing(InteractionHand.MAIN_HAND);
        String id = getDisguiseId();
        String lower = id.toLowerCase(Locale.ROOT);
        Vec3 eye = this.getEyePosition();
        Vec3 dir = target.getBoundingBox().getCenter().subtract(eye).normalize();
        double dmg = resolveDisguiseDamage(new ResourceLocation(id));

        if (lower.contains("evoker")) {
            // 唤魔者：沿目标方向召唤 5 枚原版尖牙地刺
            Vec3 flat = new Vec3(target.getX() - this.getX(), 0.0D, target.getZ() - this.getZ());
            if (flat.lengthSqr() < 1.0E-4D) flat = new Vec3(0.0D, 0.0D, 1.0D);
            else flat = flat.normalize();
            float yaw = (float) Math.atan2(flat.z, flat.x);
            for (int i = 0; i < 5; i++) {
                double d = 1.4D + i * 1.35D;
                sl.addFreshEntity(new EvokerFangs(sl, this.getX() + flat.x * d, target.getY(),
                        this.getZ() + flat.z * d, yaw, i * 2, this));
            }
            this.playSound(SoundEvents.EVOKER_PREPARE_ATTACK, 0.90F, 1.08F);
        } else if (lower.contains("witch")) {
            // 女巫：投掷真正的喷溅药水（缓慢 / 剧毒 / 虚弱 / 瞬伤）
            Potion potion = !target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) ? Potions.SLOWNESS
                    : (!target.hasEffect(MobEffects.POISON) ? Potions.POISON
                    : (this.random.nextBoolean() ? Potions.WEAKNESS : Potions.HARMING));
            ThrownPotion tp = new ThrownPotion(sl, this);
            tp.setItem(PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION), potion));
            double dx = target.getX() - this.getX();
            double dy = target.getY(0.333D) - tp.getY();
            double dz = target.getZ() - this.getZ();
            double horiz = Math.sqrt(dx * dx + dz * dz);
            tp.shoot(dx, dy + horiz * 0.2D, dz, 0.78F, 6.0F);
            sl.addFreshEntity(tp);
            this.playSound(SoundEvents.WITCH_THROW, 0.95F, 0.90F + this.random.nextFloat() * 0.2F);
        } else if (lower.contains("blaze")) {
            // 烈焰人：经典三连发小火球
            sl.addFreshEntity(new InfernalFireballEntity(sl, this, eye, dir.scale(0.88D), false));
            this.playSound(SoundEvents.BLAZE_SHOOT, 0.90F, 1.0F);
            this.blazeBurstLeft = 2;
            this.blazeBurstDelay = 6;
        } else if (lower.contains("spider")) {
            // 蜘蛛 / 洞穴蜘蛛：猛扑跳跃
            double distSq = this.distanceToSqr(target);
            if (this.onGround() && distSq >= 6.25D && distSq <= 56.25D) {
                Vec3 flat = new Vec3(target.getX() - this.getX(), 0.0D, target.getZ() - this.getZ()).normalize();
                this.setDeltaMovement(flat.x * 0.56D, 0.42D, flat.z * 0.56D);
                this.hurtMarked = true;
                this.playSound(SoundEvents.SPIDER_AMBIENT, 0.85F, 1.15F);
                sl.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.2D, this.getZ(), 6, 0.25D, 0.1D, 0.25D, 0.04D);
            }
        } else if (lower.contains("void") || lower.contains("rift") || lower.contains("stalker")) {
            // 虚空系：安全闪步背刺 + 短暂致盲
            for (int attempt = 0; attempt < 3; attempt++) {
                Vec3 back = target.position().subtract(target.getLookAngle().scale(2.2D));
                double tx = back.x + (attempt == 0 ? 0.0D : (this.random.nextDouble() - 0.5D) * 2.0D);
                double tz = back.z + (attempt == 0 ? 0.0D : (this.random.nextDouble() - 0.5D) * 2.0D);
                if (sl.noCollision(this, this.getBoundingBox().move(tx - this.getX(), target.getY() - this.getY(), tz - this.getZ()))) {
                    this.teleportTo(tx, target.getY(), tz);
                    break;
                }
            }
            sl.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.0D, this.getZ(), 16, 0.4D, 0.55D, 0.4D, 0.25D);
            this.playSound(SoundEvents.ENDERMAN_TELEPORT, 0.80F, 1.12F);
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 35, 0));
        } else if (lower.contains("cryologer") || lower.contains("frost") || lower.contains("ice")
                || lower.contains("rime") || lower.contains("stray")) {
            // 寒霜系：霜球 + 冰刺
            FrostOrbEntity orb = new FrostOrbEntity(sl, this);
            orb.shoot(dir.x, dir.y + 0.04D, dir.z, 1.35F, 2.5F);
            sl.addFreshEntity(orb);
            sl.addFreshEntity(new GlacierSpikeEntity(sl, target.getX(), target.getY(), target.getZ(), this, 45));
            this.playSound(SoundEvents.SNOW_GOLEM_SHOOT, 0.90F, 0.88F);
        } else if (lower.contains("wild") || lower.contains("geomancer") || lower.contains("vine")
                || lower.contains("moss") || lower.contains("whisper")) {
            // 荒野 / 地卜系：荆棘缠绕
            if (this.distanceToSqr(target) <= 144.0D) {
                sl.addFreshEntity(new BrambleVinesEntity(sl, target, 45, true));
                sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, target.getX(), target.getY() + 0.6D, target.getZ(), 10, 0.4D, 0.4D, 0.4D, 0.04D);
                this.playSound(SoundEvents.GRASS_BREAK, 0.95F, 0.72F);
            }
        } else if (lower.contains("shriek") || lower.contains("wraith") || lower.contains("wind_caller") || lower.contains("storm")) {
            // 幽啸 / 音波系：轻量音波脉冲
            this.playSound(SoundEvents.WARDEN_SONIC_BOOM, 0.50F, 1.55F);
            Set<UUID> hit = new HashSet<>();
            for (double d = 1.8D; d <= 10.2D; d += 1.4D) {
                Vec3 p = eye.add(dir.scale(d));
                sl.sendParticles(ParticleTypes.SCULK_SOUL, p.x, p.y, p.z, 2, 0.16D, 0.16D, 0.16D, 0.02D);
                if (Math.abs(d - 6.0D) < 0.75D) {
                    sl.sendParticles(ParticleTypes.SONIC_BOOM, p.x, p.y, p.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
                }
                AABB box = new AABB(p.x - 1.4D, p.y - 1.4D, p.z - 1.4D, p.x + 1.4D, p.y + 1.4D, p.z + 1.4D);
                for (Player pl : sl.getEntitiesOfClass(Player.class, box, LivingEntity::isAlive)) {
                    if (hit.add(pl.getUUID())) {
                        pl.hurt(this.damageSources().indirectMagic(this, this), Math.max(4.0F, (float) dmg * 0.85F));
                        pl.knockback(0.50D, -dir.x, -dir.z);
                        pl.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 50, 0));
                    }
                }
            }
        } else if (lower.contains("necromancer") || lower.contains("warlock") || lower.contains("heretic")
                || lower.contains("cultist") || lower.contains("lich")) {
            // 死灵 / 邪教系：苍魂弹 + 临时 10 血小骷髅（上限 1 只）
            sl.addFreshEntity(new SoulBurstEntity(sl, this, eye, dir));
            this.playSound(ModSounds.SANCTUM_WARDEN_CAST.get(), 0.82F, 1.08F);
            boolean hasAlive = this.mimicMinionUuid != null && sl.getEntity(this.mimicMinionUuid) instanceof LivingEntity le && le.isAlive();
            if (!hasAlive) {
                Mob skel = EntityType.SKELETON.create(sl);
                if (skel != null) {
                    double sx = this.getX();
                    double sy = this.getY() + 0.1D;
                    double sz = this.getZ();
                    for (int attempt = 0; attempt < 6; attempt++) {
                        double ang = this.random.nextDouble() * Math.PI * 2.0D;
                        double r = 1.4D + this.random.nextDouble() * 1.2D;
                        double cx = this.getX() + Math.cos(ang) * r;
                        double cy = this.getY() + 0.2D;
                        double cz = this.getZ() + Math.sin(ang) * r;
                        skel.setPos(cx, cy, cz);
                        if (sl.noCollision(skel, skel.getBoundingBox().deflate(0.02D))) {
                            sx = cx; sy = cy; sz = cz;
                            break;
                        }
                    }
                    skel.setPos(sx, sy, sz);
                    if (skel.getAttribute(Attributes.MAX_HEALTH) != null) skel.getAttribute(Attributes.MAX_HEALTH).setBaseValue(10.0D);
                    skel.setHealth(10.0F);
                    skel.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.WOODEN_SWORD));
                    skel.getPersistentData().putBoolean("goetyarcana_no_loot", true);
                    skel.addTag("goetyarcana_warden_minion:" + this.getUUID());
                    skel.setTarget(target);
                    sl.addFreshEntity(skel);
                    this.mimicMinionUuid = skel.getUUID();
                }
            }
        } else if (lower.contains("ghast") || lower.contains("nether") || lower.contains("pyro") || lower.contains("infernal")) {
            sl.addFreshEntity(new InfernalFireballEntity(sl, this, eye, dir.scale(0.85D), false));
            this.playSound(SoundEvents.BLAZE_SHOOT, 0.90F, 0.96F);
        } else if (lower.contains("mage") || lower.contains("caster") || lower.contains("illusioner")) {
            sl.addFreshEntity(new SoulBurstEntity(sl, this, eye, dir));
            this.playSound(ModSounds.SANCTUM_WARDEN_CAST.get(), 0.80F, 1.12F);
        } else {
            // 兜底远程：精准箭矢
            Arrow arrow = new Arrow(sl, this);
            arrow.setBaseDamage(Math.max(2.5D, dmg * 0.65D));
            arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
            arrow.shoot(dir.x, dir.y + 0.08D, dir.z, 1.55F, 4.5F);
            sl.addFreshEntity(arrow);
            this.playSound(SoundEvents.ARROW_SHOOT, 0.90F, 1.0F);
        }
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean ok = super.doHurtTarget(target);
        if (ok && target instanceof LivingEntity le) {
            String lower = getDisguiseId().toLowerCase(Locale.ROOT);
            if (lower.contains("zoglin") || lower.contains("ravager") || lower.contains("hoglin") || lower.contains("iron_golem")) {
                le.setDeltaMovement(le.getDeltaMovement().add(0.0D, 0.48D, 0.0D));
                le.hurtMarked = true;
                this.playSound(SoundEvents.ZOGLIN_ATTACK, 0.95F, 0.95F);
            } else if (lower.contains("cave_spider")) {
                le.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0));
            } else if (lower.contains("wither_skeleton")) {
                le.addEffect(new MobEffectInstance(MobEffects.WITHER, 90, 0));
            } else if (lower.contains("husk")) {
                le.addEffect(new MobEffectInstance(MobEffects.HUNGER, 100, 0));
            } else if (lower.contains("stray")) {
                le.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1));
            } else if (lower.contains("vindicator") || lower.contains("piglin_brute")) {
                le.hurt(this.damageSources().mobAttack(this), 2.0F);
                if (this.level() instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.CRIT, le.getX(), le.getY() + 1.0D, le.getZ(), 8, 0.3D, 0.3D, 0.3D, 0.1D);
                }
                this.playSound(SoundEvents.PLAYER_ATTACK_CRIT, 0.90F, 0.92F);
            }
        }
        return ok;
    }

    @Override
    public void die(DamageSource cause) {
        super.die(cause);
        if (this.mimicMinionUuid != null && this.level() instanceof ServerLevel sl) {
            Entity m = sl.getEntity(this.mimicMinionUuid);
            if (m != null && m.isAlive()) m.discard();
            this.mimicMinionUuid = null;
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
