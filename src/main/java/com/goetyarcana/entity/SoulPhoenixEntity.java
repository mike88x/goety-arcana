package com.goetyarcana.entity;

import com.goetyarcana.event.VoidSoulReworkEvents;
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
import net.minecraft.server.level.ServerPlayer;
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

    private Vec3 launchDir;
    private int orbitTicks;
    private int swoopTicks;

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            Vec3 cv = this.getDeltaMovement();
            this.setPos(this.getX() + cv.x, this.getY() + cv.y, this.getZ() + cv.z);
            this.spawnTrail();
            this.alignRotation();
            return;
        }
        if (this.tickCount > LIFETIME) {
            this.discard();
            return;
        }
        LivingEntity owner = this.getOwner() instanceof LivingEntity l ? l : null;
        Vec3 desired;
        double speed;
        if (this.tickCount <= 16) {
            if (this.launchDir == null) {
                Vec3 v = this.getDeltaMovement();
                this.launchDir = v.lengthSqr() < 1.0E-6D ? this.getLookAngle() : v.normalize();
            }
            desired = this.launchDir;
            speed = SPEED;
        } else if (this.swoopTicks > 0) {
            LivingEntity target = this.resolveTarget(owner);
            if (target == null) {
                this.swoopTicks = 0;
                desired = this.deltaMovementOrLook();
                speed = 0.60D;
            } else {
                double aimY = target.getY() + Math.max(1.0D, target.getBbHeight() * 0.65D);
                Vec3 aim = new Vec3(target.getX(), aimY, target.getZ());
                Vec3 to = aim.subtract(this.position());
                if (to.y < 0.0D) {
                    to = to.add(0.0D, target.getY() + 0.8D - this.getY(), 0.0D);
                }
                this.swoopTicks--;
                if (to.length() <= 2.6D) {
                    this.lotusBlast(target);
                    this.setDeltaMovement(this.getDeltaMovement().add(0.0D, 0.65D, 0.0D));
                    this.hasImpulse = true;
                    desired = this.deltaMovementOrLook().add(0.0D, 2.5D, 0.0D);
                    speed = 0.70D;
                } else {
                    desired = to;
                    speed = SPEED * 1.45D;
                }
            }
        } else {
            if (this.orbitTicks <= 0) {
                this.orbitTicks = 44;
                LivingEntity priority = this.resolveTarget(owner);
                if (priority != null && this.swoopCooldown <= 0) {
                    this.swoopTicks = 20;
                }
            } else {
                this.orbitTicks--;
            }
            Vec3 center = owner != null ? owner.position().add(0.0D, 6.0D, 0.0D) : this.position();
            double angle = (this.tickCount * 0.06D) + this.getId();
            Vec3 targetPos = center.add(Math.cos(angle) * 6.0D, 0.0D, Math.sin(angle) * 6.0D);
            int clearY = 0;
            while (clearY < 4 && !this.level().noCollision(this,
                    this.getBoundingBox().move(targetPos.subtract(this.position())))) {
                targetPos = targetPos.add(0.0D, 0.8D, 0.0D);
                clearY++;
            }
            desired = targetPos.subtract(this.position());
            speed = 0.58D;
        }
        if (this.swoopCooldown > 0) {
            this.swoopCooldown--;
        }
        // 前瞻探测：遇墙先抬头，头顶被挡则侧绕
        Vec3 fwd = desired.normalize();
        for (double ahead : new double[]{1.5D, 3.0D}) {
            Vec3 probe = this.position().add(fwd.scale(ahead));
            if (!this.level().noCollision(this,
                    this.getBoundingBox().move(probe.subtract(this.position())))) {
                Vec3 upTest = probe.add(0.0D, 1.2D, 0.0D);
                if (this.level().noCollision(this,
                        this.getBoundingBox().move(upTest.subtract(this.position())))) {
                    desired = desired.add(0.0D, 0.9D, 0.0D);
                } else {
                    desired = desired.add(-fwd.z * 0.9D, 0.4D, fwd.x * 0.9D);
                }
                break;
            }
        }
        // 速度平滑插值，避免鬼畜瞬移/甩头
        Vec3 cur = this.getDeltaMovement();
        Vec3 mix = cur.scale(0.55D).add(desired.normalize().scale(0.45D));
        if (mix.lengthSqr() < 1.0E-6D) {
            mix = desired.normalize();
        }
        Vec3 vel = mix.normalize().scale(speed);
        this.setDeltaMovement(vel);
        this.setPos(this.getX() + vel.x, this.getY() + vel.y, this.getZ() + vel.z);
        this.hasImpulse = true;
        this.applyToNearby();
        if (owner instanceof ServerPlayer sp && com.goetyarcana.combat.SoulArmor.hasSoulForm(sp)
                && this.position().distanceToSqr(sp.position()) < 9.0D) {
            VoidSoulReworkEvents.triggerRebirth(sp);
        }
        this.alignRotation();
    }

    private Vec3 deltaMovementOrLook() {
        Vec3 v = this.getDeltaMovement();
        return v.lengthSqr() < 1.0E-6D ? this.getLookAngle() : v;
    }

    private LivingEntity resolveTarget(LivingEntity owner) {
        if (this.priorityTargetUUID != null) {
            for (LivingEntity le : this.level().getEntitiesOfClass(LivingEntity.class,
                    this.getBoundingBox().inflate(64.0D),
                    e -> e.getUUID().equals(this.priorityTargetUUID))) {
                if (le.isAlive()) {
                    return le;
                }
            }
            this.priorityTargetUUID = null;
        }
        if (owner == null) {
            return null;
        }
        return this.level().getEntitiesOfClass(LivingEntity.class,
                owner.getBoundingBox().inflate(24.0D),
                e -> e.isAlive() && !isAllyOf(owner, e) && !(e instanceof Player))
                .stream().findFirst().orElse(null);
    }

    private void lotusBlast(LivingEntity target) {
        if (!(this.level() instanceof net.minecraft.server.level.ServerLevel server)) {
            return;
        }
        this.swoopTicks = 0;
        this.swoopCooldown = 28;
        this.priorityTargetUUID = null;
        LivingEntity owner = this.getOwner() instanceof LivingEntity l ? l : null;
        for (LivingEntity e : server.getEntitiesOfClass(LivingEntity.class,
                this.getBoundingBox().inflate(3.5D),
                e -> e.isAlive() && (owner == null || !isAllyOf(owner, e)) && !(e instanceof Player))) {
            e.hurt(com.goetyarcana.registry.ModDamageTypes.source(server,
                    com.goetyarcana.registry.ModDamageTypes.SOUL, this, owner), 10.0F);
            e.addEffect(new MobEffectInstance(ModEffects.PHOENIX_WRATH.get(), EFFECT_TICKS, 0,
                    false, true, true));
        }
        server.playSound(null, this.blockPosition(),
                com.goetyarcana.registry.ModSounds.SOUL_PHOENIX_CRY.get(),
                net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F);
        double tx = target.getX();
        double ty = target.getY();
        double tz = target.getZ();
        com.goetyarcana.network.ModNetwork.sendVoidSoulFx(server, tx, ty, tz,
                new com.goetyarcana.network.ModNetwork.VoidSoulFxPacket(6,
                        owner != null ? owner.getId() : -1,
                        tx, ty, tz, 0, 0, 0, false, 3.5F));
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

    public static boolean isAllyOf(LivingEntity owner, LivingEntity target) {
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
            float targetYaw = (float) (Mth.atan2(motion.x, motion.z) * (180.0D / Math.PI));
            this.setYRot(Mth.rotLerp(0.25F, this.getYRot(), targetYaw));
        }
        if (motion.lengthSqr() > 1.0E-5D) {
            float targetPitch = (float) (-Mth.atan2(motion.y, horizontal) * (180.0D / Math.PI));
            this.setXRot(Mth.rotLerp(0.25F, this.getXRot(), targetPitch));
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
