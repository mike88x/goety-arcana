package com.goetyarcana.entity;

import com.goetyarcana.combat.CombatAllies;
import com.goetyarcana.BrimstoneRainBalance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 硫火暴雨的齐射控制器：每 2 tick 抛出一枚陨弹，直到弹数用完。
 *
 * <p>服务端逻辑实体，客户端用 NoopRenderer 渲染；没有它就只能靠跨 tick 调度，
 * 容易因为 TickTask 语义差异只发射一枚。</p>
 */
public class BrimstoneRainEntity extends Entity {

    private Vec3 aim = Vec3.ZERO;
    private int remaining;
    private int delay;
    private boolean unholy;
    private java.util.UUID ownerId;

    public BrimstoneRainEntity(EntityType<? extends BrimstoneRainEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public BrimstoneRainEntity(Level level, LivingEntity caster, Vec3 aim, int count, boolean unholy) {
        this(com.goetyarcana.registry.ModEntities.BRIMSTONE_RAIN.get(), level);
        this.setPos(caster.getX(), caster.getY(), caster.getZ());
        this.aim = aim;
        this.remaining = Math.max(1, count);
        this.delay = 0;
        this.unholy = unholy;
        this.ownerId = caster.getUUID();
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        Entity owner = ownerId == null ? null : server.getEntity(ownerId);
        if (!(owner instanceof LivingEntity living) || !living.isAlive() || this.remaining <= 0) {
            this.discard();
            return;
        }
        if (--this.delay > 0) {
            return;
        }
        this.delay = 4;
        this.remaining--;

        Vec3 look = owner.getViewVector(1.0F);
        Vec3 eye = owner.getEyePosition(1.0F);
        // 每发都按「当前」准星重新取点，弹幕会跟着视角走
        Vec3 aimNow = eye.add(look.scale(32.0D));
        var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getHitResultOnViewVector(
                owner, e -> e instanceof LivingEntity && !CombatAllies.isAlly(owner, e), 32.0D);
        if (hit != null) {
            aimNow = hit.getLocation();
        }
        Vec3 spawn = eye.add(look.scale(0.6D)).add(
                (server.random.nextDouble() - 0.5D) * 0.5D,
                (server.random.nextDouble() - 0.5D) * 0.4D,
                (server.random.nextDouble() - 0.5D) * 0.5D);
        Vec3 dir = aimNow.subtract(spawn);
        if (dir.lengthSqr() < 1.0E-4D) {
            return;
        }
        Vec3 shot = dir.normalize().scale(1.15D).add(
                (server.random.nextDouble() - 0.5D) * 0.10D,
                (server.random.nextDouble() - 0.5D) * 0.06D,
                (server.random.nextDouble() - 0.5D) * 0.10D);
        server.addFreshEntity(new InfernalFireballEntity(server, living, spawn, shot, this.unholy));
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.remaining = tag.getInt("Remaining");
        this.unholy = tag.getBoolean("Unholy");
        this.ownerId = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        this.aim = new Vec3(tag.getDouble("AX"), tag.getDouble("AY"), tag.getDouble("AZ"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Remaining", this.remaining);
        tag.putBoolean("Unholy", this.unholy);
        if (ownerId != null) tag.putUUID("Owner", ownerId);
        tag.putDouble("AX", this.aim.x);
        tag.putDouble("AY", this.aim.y);
        tag.putDouble("AZ", this.aim.z);
    }
}
