package com.goetyarcana.entity;

import com.goetyarcana.registry.ModDamageTypes;
import com.goetyarcana.registry.ModEntities;
import com.goetyarcana.registry.ModParticles;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

/** 虚空套击杀飞弹。沿用原技能的锁定和穿墙规则，不参与弩箭碰撞、穿透与爆炸。 */
public final class VoidMissileEntity extends Entity {
    private Player owner;
    private LivingEntity target;
    private float damage;
    private Vec3 arc;
    private int duration;
    private Vec3 pendingPosition;

    public VoidMissileEntity(EntityType<? extends VoidMissileEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public VoidMissileEntity(ServerLevel level, Player owner, LivingEntity victim, LivingEntity target, int index) {
        this(ModEntities.VOID_MISSILE.get(), level);
        this.owner = owner;
        this.target = target;
        damage = target.getMaxHealth() * 0.42F;
        setPos(victim.getBoundingBox().getCenter());
        duration = Mth.clamp(Mth.ceil(distanceTo(target) * 1.25F), 6, 24);
        double angle = index * 2.4D;
        arc = new Vec3(Math.cos(angle) * 0.55D, 0.85D, Math.sin(angle) * 0.55D);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server)) {
            if (pendingPosition != null) {
                setPos(pendingPosition);
                pendingPosition = null;
            }
            return;
        }
        if (owner == null || owner.isRemoved() || owner.level() != server
                || target == null || !target.isAlive() || target.level() != server || tickCount > 40) {
            discard();
            return;
        }

        // 先扣掉上帧弧线偏移，再按剩余时间追向当前目标。限制瞬移后的追赶速度。
        int remaining = Math.max(1, duration - tickCount + 1);
        Vec3 center = target.getBoundingBox().getCenter();
        Vec3 base = position().subtract(offset(tickCount - 1));
        Vec3 next = base.lerp(center, 1.0D / remaining).add(offset(tickCount));
        Vec3 step = next.subtract(position());
        if (step.lengthSqr() > 2.25D) {
            setPos(position().add(step.normalize().scale(1.5D)));
            return;
        }
        setPos(next);
        if (remaining > 1) return;

        discard();
        target.invulnerableTime = 0;
        target.hurt(ModDamageTypes.source(server, ModDamageTypes.VOID_BLAST, owner, owner), damage);
        server.sendParticles(ModParticles.VOID_FLAME.get(), center.x, center.y, center.z,
                12, 0.4D, 0.5D, 0.4D, 0.04D);
    }

    private Vec3 offset(int age) {
        if (age <= 0 || age >= duration) return Vec3.ZERO;
        double t = (double) age / duration;
        return arc.scale(4.0D * t * (1.0D - t));
    }

    // 每 tick 同步位置，留到客户端 tick 内移动，让渲染器在前后坐标间插值。
    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps, boolean teleport) {
        pendingPosition = new Vec3(x, y, z);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override protected void defineSynchedData() {}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
