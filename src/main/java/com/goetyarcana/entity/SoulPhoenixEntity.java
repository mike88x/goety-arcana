package com.goetyarcana.entity;

import com.goetyarcana.registry.ModEffects;
import com.goetyarcana.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 灵魂凤凰：穿齐灵魂套时，满蓄灵魂长弓射出的飞行灵体。
 *
 * <ul>
 *   <li>沿视线匀速飞行，持续 {@link #LIFETIME} tick（10 秒），不受重力、可穿墙；</li>
 *   <li>掠过敌人：施加「凤凰的惩戒」（受伤转为灵魂伤害、禁止复活）；</li>
 *   <li>掠过盟友（主人 / 队友 / 已驯服）：施加「凤凰的恩赐」（+70% 速度、40% 复活）；</li>
 *   <li>玩家不能获得这两种效果；同一目标只结算一次。</li>
 * </ul>
 */
public class SoulPhoenixEntity extends Projectile {

    public static final int LIFETIME = 240;
    public static final double SPEED = 0.85D;
    public static final int EFFECT_TICKS = 200;
    /** 掠过敌人时造成的一次性灵魂伤害。 */
    public static final float PHOENIX_DAMAGE = 8.0F;

    private final Set<UUID> touched = new HashSet<>();
    private UUID priorityTargetUUID;
    private int swoopCooldown;

    public void setPriorityTarget(LivingEntity target) {
        this.priorityTargetUUID = target.getUUID();
        this.swoopCooldown = 0;
    }

    public UUID getPriorityTargetUUID() {
        return this.priorityTargetUUID;
    }

    public SoulPhoenixEntity(EntityType<? extends SoulPhoenixEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public SoulPhoenixEntity(Level level, LivingEntity owner) {
        this(ModEntities.SOUL_PHOENIX.get(), level);
        this.setOwner(owner);
        this.setPos(owner.getEyePosition().add(owner.getViewVector(1.0F).scale(0.6D)));
        this.setDeltaMovement(owner.getViewVector(1.0F).normalize().scale(SPEED));
        this.setYRot(owner.getYRot());
        this.setXRot(owner.getXRot());
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    public void tick() {
        super.tick();
        // Projectile 基类不会自己移动，这里按恒定速度手动推进
        Vec3 velocity = this.getDeltaMovement();
        if (velocity.lengthSqr() < 1.0E-6D) {
            velocity = this.getLookAngle();
        }
        velocity = velocity.normalize().scale(SPEED);
        this.setDeltaMovement(velocity);
        this.setPos(this.getX() + velocity.x, this.getY() + velocity.y, this.getZ() + velocity.z);
        if (!level().isClientSide) {
            if (this.tickCount > LIFETIME) {
                this.discard();
                return;
            }
            // 保持恒定速度（Projectile.tick 会按 deltaMovement 移动）
            Vec3 dir = this.getDeltaMovement();
            if (dir.lengthSqr() < 1.0E-6D) {
                dir = this.getLookAngle();
            }
            this.setDeltaMovement(dir.normalize().scale(SPEED));
            applyToNearby();
        } else {
            spawnTrail();
        }
        alignRotation();
    }

    private void applyToNearby() {
        AABB box = this.getBoundingBox().inflate(1.4D);
        LivingEntity owner = this.getOwner() instanceof LivingEntity living ? living : null;
        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (target == owner || !target.isAlive()) {
                continue;
            }
            if (target instanceof Player) {
                continue; // 玩家不能获得这两种效果
            }
            if (!this.touched.add(target.getUUID())) {
                continue;
            }
            boolean ally = isAllyOf(owner, target);
            MobEffectInstance effect = ally
                    ? new MobEffectInstance(ModEffects.PHOENIX_GRACE.get(), EFFECT_TICKS, 0, false, true, true)
                    : new MobEffectInstance(ModEffects.PHOENIX_WRATH.get(), EFFECT_TICKS, 0, false, true, true);
            target.addEffect(effect);
            if (!ally) {
                // 掠过敌人时造成一次灵魂伤害（惩戒挂上后再打，后续伤害也会转灵魂）
                var registry = level().registryAccess()
                        .registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE);
                var source = new net.minecraft.world.damagesource.DamageSource(
                        registry.getHolderOrThrow(com.goetyarcana.registry.ModDamageTypes.SOUL),
                        this, owner);
                target.hurt(source, PHOENIX_DAMAGE);
            }
            com.goetyarcana.log.ArcanaLog.debug(com.goetyarcana.log.ArcanaLog.Cat.DEV,
                    "phoenix pass %s ally=%s", target.getName().getString(), ally);
        }
    }

    private static boolean isAllyOf(LivingEntity owner, LivingEntity target) {
        if (owner == null) {
            return false;
        }
        if (target.isAlliedTo(owner)) {
            return true;
        }
        if (target instanceof TamableAnimal tame && tame.isTame()) {
            return tame.getOwnerUUID() != null && tame.getOwnerUUID().equals(owner.getUUID());
        }
        if (target instanceof OwnableEntity ownable) {
            return ownable.getOwnerUUID() != null && ownable.getOwnerUUID().equals(owner.getUUID());
        }
        // Goety 的仆从大多实现 isAlliedTo / 拥有 owner，兜底用 Monster 判断敌人
        return !(target instanceof Mob);
    }

    private void alignRotation() {
        Vec3 motion = this.getDeltaMovement();
        double horizontal = motion.horizontalDistance();
        if (horizontal > 1.0E-5D) {
            this.setYRot((float) (Mth.atan2(motion.x, motion.z) * (180.0D / Math.PI)));
        }
        if (motion.lengthSqr() > 1.0E-5D) {
            this.setXRot((float) (-Mth.atan2(motion.y, horizontal) * (180.0D / Math.PI)));
        }
    }

    private void spawnTrail() {
        Vec3 motion = this.getDeltaMovement().normalize();
        Vec3 side = new Vec3(-motion.z, 0.0D, motion.x).normalize().scale(1.1D);
        Vec3 pos = this.position();
        for (Vec3 offset : new Vec3[]{side, side.scale(-1.0D), motion.scale(-0.6D)}) {
            level().addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                    pos.x + offset.x, pos.y + offset.y + 0.2D, pos.z + offset.z,
                    0.0D, 0.01D, 0.0D);
        }
        if (this.tickCount % 3 == 0) {
            level().addParticle(ParticleTypes.SOUL, pos.x, pos.y + 0.3D, pos.z, 0.0D, 0.02D, 0.0D);
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
