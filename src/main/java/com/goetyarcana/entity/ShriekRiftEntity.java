package com.goetyarcana.entity;

import com.goetyarcana.event.ShriekPhase2AVisuals;
import com.goetyarcana.event.ShriekNightManager;
import com.goetyarcana.network.ModNetwork;
import com.goetyarcana.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * 尖啸之夜跨维度传送裂隙：可被玩家打爆提前封口并掉奖励，也会自然倒计时坍缩。
 * 3D 外观完全由客户端 {@code ShriekPhase2AFX} 绘制，这里只做服务端逻辑。
 */
public class ShriekRiftEntity extends Entity {

    private static final float MAX_HP = 50.0F;
    private static final int MAX_LIFE = 900;
    private static final int SPAWN_INTERVAL = 90;
    private static final int MAX_SPAWNS = 5;

    private float hp = MAX_HP;
    private int life = MAX_LIFE;
    private int dimType;
    private int spawnCooldown = SPAWN_INTERVAL;
    private int spawned;
    private int spawnedShulkerCount;

    public ShriekRiftEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setInvulnerable(false);
    }

    public ShriekRiftEntity(Level level, int dimType, double x, double y, double z) {
        this(ModEntities.SHRIEK_RIFT.get(), level);
        this.dimType = dimType;
        this.setPos(x, y, z);
    }

    public int dimType() {
        return this.dimType;
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public float getPickRadius() {
        return 0.35F;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel server)) {
            return;
        }
        if (--this.life <= 0) {
            expire(server);
            return;
        }
        if (this.tickCount % 15 == 0) {
            sync(server);
        }
        if (this.spawned < MAX_SPAWNS) {
            if (this.spawnCooldown == ShriekPhase2AVisuals.RIFT_SPAWN_PREPARE_TICKS) {
                ModNetwork.sendShriekRiftEvent(server,
                        ShriekPhase2AVisuals.RIFT_EVENT_PREPARE_SPAWN,
                        this.getId(), this.dimType, this.getX(), this.getY(), this.getZ());
            }
            if (--this.spawnCooldown <= 0) {
                spawnCooldown = SPAWN_INTERVAL;
                spawnMob(server);
            }
        }
        if (this.tickCount % 10 == 0) {
            server.sendParticles(ParticleTypes.REVERSE_PORTAL,
                    this.getX(), this.getY() + 1.2D, this.getZ(), 6, 0.5D, 1.0D, 0.5D, 0.05D);
        }
    }

    private void spawnMob(ServerLevel server) {
        EntityType<?> type = switch (this.dimType) {
            case ShriekPhase2AVisuals.RIFT_DIM_NETHER -> server.random.nextBoolean()
                    ? EntityType.BLAZE : EntityType.WITHER_SKELETON;
            case ShriekPhase2AVisuals.RIFT_DIM_END -> {
                int tier = ShriekNightManager.getDifficultyTier(server);
                boolean allow = tier >= 2
                        && this.spawnedShulkerCount < (tier >= 3 ? 2 : 1)
                        && server.random.nextFloat() < (tier >= 3 ? 0.30F : 0.20F);
                yield allow ? EntityType.SHULKER : EntityType.ENDERMAN;
            }
            default -> server.random.nextBoolean()
                    ? EntityType.SKELETON : EntityType.ZOMBIE;
        };
        if (type == EntityType.SHULKER) {
            this.spawnedShulkerCount++;
        }
        Entity spawnedEntity = type.create(server);
        if (spawnedEntity == null) {
            return;
        }
        spawnedEntity.moveTo(this.getX(), this.getY() + 0.35D, this.getZ(),
                server.random.nextFloat() * 360.0F, 0.0F);
        var nearest = server.getNearestPlayer(this, 36.0D);
        double dx = nearest != null ? (nearest.getX() - this.getX())
                : (server.random.nextDouble() - 0.5D);
        double dz = nearest != null ? (nearest.getZ() - this.getZ())
                : (server.random.nextDouble() - 0.5D);
        double len = Math.max(0.01D, Math.hypot(dx, dz));
        spawnedEntity.setDeltaMovement((dx / len) * 0.34D, 0.16D, (dz / len) * 0.34D);
        if (spawnedEntity instanceof Mob spawnedMob) {
            spawnedMob.finalizeSpawn(server,
                    server.getCurrentDifficultyAt(spawnedMob.blockPosition()),
                    net.minecraft.world.entity.MobSpawnType.EVENT, null, null);
        }
        server.addFreshEntity(spawnedEntity);
        this.spawned++;
        if (server.random.nextFloat() < 0.25F) {
            Entity stalker = com.goetyarcana.registry.ModEntities.RIFT_STALKER.get().create(server);
            if (stalker != null) {
                stalker.moveTo(this.getX(), this.getY() + 0.35D, this.getZ(),
                        server.random.nextFloat() * 360.0F, 0.0F);
                if (stalker instanceof Mob stalkerMob) {
                    stalkerMob.finalizeSpawn(server,
                            server.getCurrentDifficultyAt(stalkerMob.blockPosition()),
                            net.minecraft.world.entity.MobSpawnType.EVENT, null, null);
                }
                server.addFreshEntity(stalker);
            }
        }
        ModNetwork.sendShriekRiftEvent(server, ShriekPhase2AVisuals.RIFT_EVENT_SPAWN_MOB,
                this.getId(), this.dimType, this.getX(), this.getY(), this.getZ());
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!(this.level() instanceof ServerLevel server) || amount <= 0.0F) {
            return false;
        }
        if (!(source.getEntity() instanceof net.minecraft.world.entity.player.Player)) {
            return false;
        }
        this.hp -= amount;
        ModNetwork.sendShriekRiftEvent(server, ShriekPhase2AVisuals.RIFT_EVENT_HIT,
                this.getId(), this.dimType, this.getX(), this.getY(), this.getZ());
        sync(server);
        if (source.getEntity() instanceof net.minecraft.world.entity.player.Player player
                && this.hp > 0.0F) {
            int pct = Math.max(1, Math.round((this.hp / MAX_HP) * 100.0F));
            player.displayClientMessage(
                    net.minecraft.network.chat.Component.literal("\u00A7b\u88C2\u9699\u7A33\u5B9A\u6027\uFF1A" + pct + "%"),
                    true);
        }
        if (this.hp <= 0.0F) {
            destroy(server, source);
        }
        return true;
    }

    private void sync(ServerLevel server) {
        ModNetwork.sendShriekRiftSync(server, this.getId(), this.dimType,
                this.getX(), this.getY(), this.getZ(),
                Math.max(0.0F, this.hp / MAX_HP),
                Math.max(0.0F, this.life / (float) MAX_LIFE), false);
    }

    private void destroy(ServerLevel server, DamageSource source) {
        ModNetwork.sendShriekRiftEvent(server, ShriekPhase2AVisuals.RIFT_EVENT_DESTROYED,
                this.getId(), this.dimType, this.getX(), this.getY(), this.getZ());
        int tier = ShriekNightManager.getDifficultyTier(server);
        int min = tier >= 3 ? 3 : tier == 2 ? 2 : 1;
        int span = tier >= 3 ? 2 : tier == 2 ? 2 : 2;
        this.spawnAtLocation(new ItemStack(Items.ECHO_SHARD, min + server.random.nextInt(span)));
        this.spawnAtLocation(new ItemStack(Items.EXPERIENCE_BOTTLE, min + server.random.nextInt(span)));
        if (source.getEntity() instanceof net.minecraft.world.entity.player.Player player) {
            player.displayClientMessage(
                    net.minecraft.network.chat.Component.translatable(
                            "message.goetyarcana.shriek_rift.sealed"), true);
        }
        this.discard();
    }

    private void expire(ServerLevel server) {
        ModNetwork.sendShriekRiftEvent(server, ShriekPhase2AVisuals.RIFT_EVENT_EXPIRED,
                this.getId(), this.dimType, this.getX(), this.getY(), this.getZ());
        this.discard();
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.hp = tag.getFloat("hp");
        this.life = tag.getInt("life");
        this.dimType = tag.getInt("dimType");
        this.spawned = tag.getInt("spawned");
        this.spawnedShulkerCount = tag.getInt("spawnedShulkerCount");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("hp", this.hp);
        tag.putInt("life", this.life);
        tag.putInt("dimType", this.dimType);
        tag.putInt("spawned", this.spawned);
        tag.putInt("spawnedShulkerCount", this.spawnedShulkerCount);
    }
}
