package com.goetyarcana.event;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.ShriekRiftEntity;
import com.goetyarcana.network.ModNetwork;
import com.goetyarcana.registry.ModEntities;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerSleepInBedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * 尖啸之夜 Phase 2A 服务端逻辑：
 * <ul>
 *   <li>夜间怪物强化 25%~45%，30% 概率携带「灵魂盾」（护盾量 = 最大生命 45%）；</li>
 *   <li>破盾/受击特效与同步；</li>
 *   <li>怪物死亡 75% 原地凝结半血残魂（防套娃、无掉落）；</li>
 *   <li>禁止睡眠跳过尖啸之夜；</li>
 *   <li>夜间周期性撕开跨维度裂隙。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ShriekPhase2AHandler {

    private static final String TAG_SHIELD = "goetyarcana.shriek_shield";
    private static final String TAG_SHIELD_MAX = "goetyarcana.shriek_shield_max";
    private static final String TAG_ECHO = "goetyarcana.shriek_echo";
    private static final String TAG_BUFFED = "goetyarcana.shriek_buffed";
    private static final UUID HEALTH_UUID = UUID.fromString("8a51c1e0-3a3a-4b6e-9e7a-4c2c1b0e9f21");
    private static final UUID ATTACK_UUID = UUID.fromString("8a51c1e0-3a3a-4b6e-9e7a-4c2c1b0e9f22");
    private static final double SHIELD_RATIO = 0.30D;
    private static final float BUFF_MIN = 1.25F;
    private static final float BUFF_MAX = 1.45F;
    private static final float ECHO_CHANCE = 0.45F;

    private ShriekPhase2AHandler() {
    }

    private static boolean active(LivingEntity entity) {
        return entity.level() instanceof ServerLevel server && ShriekNightManager.isActive(server);
    }

    /** 夜间新加入的怪物：属性强化 + 概率灵魂盾。 */
    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Mob mob)) {
            return;
        }
        if (!(mob.level() instanceof ServerLevel server) || !ShriekNightManager.isActive(server)) {
            return;
        }
        if (!(mob instanceof Monster) || isEcho(mob)
                || isPhase2BMob(mob)
                || mob.getPersistentData().getBoolean(TAG_BUFFED)) {
            return;
        }
        mob.getPersistentData().putBoolean(TAG_BUFFED, true);
        int tier = ShriekNightManager.getDifficultyTier(server);
        float buffMin = switch (tier) {
            case 1 -> 1.10F;
            case 3 -> 1.30F;
            default -> 1.20F;
        };
        float buffMax = switch (tier) {
            case 1 -> 1.20F;
            case 3 -> 1.48F;
            default -> 1.35F;
        };
        float factor = buffMin + server.random.nextFloat() * (buffMax - buffMin);
        var health = mob.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.removeModifier(HEALTH_UUID);
            health.addPermanentModifier(new AttributeModifier(HEALTH_UUID,
                    "goetyarcana:shriek_health", factor - 1.0D,
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        var attack = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attack != null) {
            attack.removeModifier(ATTACK_UUID);
            attack.addPermanentModifier(new AttributeModifier(ATTACK_UUID,
                    "goetyarcana:shriek_attack", factor - 1.0D,
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        mob.setHealth(mob.getMaxHealth());
        float shieldChance = switch (tier) {
            case 1 -> 0.15F;
            case 3 -> 0.32F;
            default -> 0.24F;
        };
        float shieldRatio = switch (tier) {
            case 1 -> 0.25F;
            case 3 -> 0.40F;
            default -> 0.32F;
        };
        if (server.random.nextFloat() < shieldChance) {
            float shield = (float) (mob.getMaxHealth() * shieldRatio);
            mob.getPersistentData().putFloat(TAG_SHIELD, shield);
            mob.getPersistentData().putFloat(TAG_SHIELD_MAX, shield);
            syncState(mob);
        }
    }

    /** 定时同步护盾状态（盾值变化/破盾时即时发）。 */
    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel) || entity.tickCount % 10 != 0) {
            return;
        }
        if (entity.getPersistentData().getFloat(TAG_SHIELD) > 0.0F || isEcho(entity)) {
            syncState(entity);
        }
    }

    private static boolean isPhase2BMob(Mob mob) {
        return mob instanceof com.goetyarcana.entity.ShriekWraithEntity
                || mob instanceof com.goetyarcana.entity.ShriekLanternbearerEntity
                || mob instanceof com.goetyarcana.entity.RiftStalkerEntity
                || mob instanceof com.goetyarcana.entity.ShriekAmalgamEntity;
    }

    /** 灵魂盾抵伤。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHurt(LivingHurtEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        var data = entity.getPersistentData();
        float shield = data.getFloat(TAG_SHIELD);
        if (shield <= 0.0F) {
            return;
        }
        float amount = event.getAmount();
        float absorbed = Math.min(shield, amount);
        shield -= absorbed;
        data.putFloat(TAG_SHIELD, shield);
        event.setAmount(amount - absorbed);
        ServerLevel server = (ServerLevel) entity.level();
        if (shield <= 0.0F) {
            ModNetwork.sendShriekEntityBurst(server, ShriekPhase2AVisuals.BURST_SHIELD_BREAK,
                    entity.getId(), entity.getX(), entity.getY() + entity.getBbHeight() * 0.5D,
                    entity.getZ(), entity.getBbWidth(), entity.getBbHeight());
            // 破盾冲击波：无伤害炸退半径 4.5 格内的周围生物（不含自身）
            double radius = 4.5D;
            var targets = server.getEntitiesOfClass(LivingEntity.class,
                    entity.getBoundingBox().inflate(radius, 2.5D, radius),
                    t -> t != entity && t.isAlive() && !t.isSpectator()
                            && (!(t instanceof Player p) || !p.isCreative()));
            for (LivingEntity target : targets) {
                double dx = target.getX() - entity.getX();
                double dz = target.getZ() - entity.getZ();
                double dist = Math.hypot(dx, dz);
                if (dist > radius) {
                    continue;
                }
                if (dist < 1.0E-4D) {
                    double ang = server.random.nextDouble() * Math.PI * 2.0D;
                    dx = Math.cos(ang);
                    dz = Math.sin(ang);
                    dist = 1.0D;
                }
                double falloff = 1.0D - (dist / radius) * 0.55D;
                double resist = target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
                double scale = Math.max(0.15D, 1.0D - resist);
                double horiz = 1.05D * falloff * scale;
                double vert = 0.30D * falloff * scale;
                target.push((dx / dist) * horiz, vert, (dz / dist) * horiz);
                target.hurtMarked = true;
            }
        } else {
            ModNetwork.sendShriekEntityBurst(server, ShriekPhase2AVisuals.BURST_SHIELD_HIT,
                    entity.getId(), entity.getX(), entity.getY() + entity.getBbHeight() * 0.5D,
                    entity.getZ(), entity.getBbWidth(), entity.getBbHeight());
        }
        syncState(entity);
    }

    /** 死亡凝结半血残魂。 */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (!(dead.level() instanceof ServerLevel server) || !ShriekNightManager.isActive(server)) {
            return;
        }
        if (!(dead instanceof Mob mob) || isEcho(dead) || mob.isBaby()) {
            return;
        }
        // 专属怪与潜影贝不再出残魂
        if (isPhase2BMob(mob) || mob.getType() == EntityType.SHULKER) {
            return;
        }
        if (dead.getPersistentData().getBoolean("goetyarcana.echo_spawned")) {
            return;
        }
        dead.getPersistentData().putBoolean("goetyarcana.echo_spawned", true);
        float echoChance = switch (ShriekNightManager.getDifficultyTier(server)) {
            case 1 -> 0.35F;
            case 3 -> 0.60F;
            default -> 0.48F;
        };
        if (mob.getType().getCategory() == net.minecraft.world.entity.MobCategory.MONSTER
                && server.random.nextFloat() > echoChance) {
            return;
        }
        if (!mob.getType().getCategory().isFriendly() && !canEcho(mob)) {
            return;
        }
        EntityType<?> type = mob.getType();
        Entity echo = type.create(server);
        if (!(echo instanceof Mob echoMob)) {
            return;
        }
        echoMob.moveTo(mob.getX(), mob.getY(), mob.getZ(), mob.getYRot(), 0.0F);
        echoMob.getPersistentData().putBoolean(TAG_ECHO, true);
        echoMob.setHealth(echoMob.getMaxHealth() * 0.5F);
        var healthAttr = echoMob.getAttribute(Attributes.MAX_HEALTH);
        if (healthAttr != null) {
            healthAttr.setBaseValue(Math.max(1.0D, healthAttr.getBaseValue() * 0.5D));
        }
        var attackAttr = echoMob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attackAttr != null) {
            attackAttr.setBaseValue(Math.max(1.0D, attackAttr.getBaseValue() * 0.55D));
        }
        echoMob.setHealth(echoMob.getMaxHealth());
        echoMob.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,
                mob.getMainHandItem().copy());
        echoMob.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND,
                mob.getOffhandItem().copy());
        if (echoMob instanceof net.minecraft.world.entity.monster.AbstractSkeleton skel) {
            skel.reassessWeaponGoal();
        }
        echoMob.setDropChance(net.minecraft.world.entity.EquipmentSlot.MAINHAND, 0.0F);
        echoMob.setDropChance(net.minecraft.world.entity.EquipmentSlot.OFFHAND, 0.0F);
        echoMob.setDropChance(net.minecraft.world.entity.EquipmentSlot.HEAD, 0.0F);
        echoMob.setDropChance(net.minecraft.world.entity.EquipmentSlot.CHEST, 0.0F);
        echoMob.setDropChance(net.minecraft.world.entity.EquipmentSlot.LEGS, 0.0F);
        echoMob.setDropChance(net.minecraft.world.entity.EquipmentSlot.FEET, 0.0F);
        server.addFreshEntity(echoMob);
        ModNetwork.sendShriekEntityBurst(server, ShriekPhase2AVisuals.BURST_ECHO_SPAWN,
                echoMob.getId(), echoMob.getX(), echoMob.getY(), echoMob.getZ(),
                echoMob.getBbWidth(), echoMob.getBbHeight());
        syncState(echoMob);
    }

    /** 残魂不产出任何掉落（不依赖 setLootTable 的可见性）。 */
    @SubscribeEvent
    public static void onEchoDrops(net.minecraftforge.event.entity.living.LivingDropsEvent event) {
        if (event.getEntity().getPersistentData().getBoolean(TAG_ECHO)) {
            event.getDrops().clear();
        }
    }

    private static boolean canEcho(Mob mob) {
        // 排除 Boss、驯服/召唤物与已命名特殊怪
        return !mob.getType().getCategory().isFriendly()
                && !(mob instanceof net.minecraft.world.entity.OwnableEntity)
                && !mob.isPersistenceRequired();
    }

    private static boolean isEcho(LivingEntity entity) {
        return entity.getPersistentData().getBoolean(TAG_ECHO);
    }

    /** 阻止睡床跳过尖啸之夜。 */
    @SubscribeEvent
    public static void onSleep(PlayerSleepInBedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player
                && player.level() instanceof ServerLevel server
                && ShriekNightManager.isActive(server)) {
            event.setResult(Player.BedSleepingProblem.OTHER_PROBLEM);
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "message.goetyarcana.shriek_night.sleep_blocked"), true);
        }
    }

    private static void syncState(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel server)) {
            return;
        }
        var data = entity.getPersistentData();
        float max = data.getFloat(TAG_SHIELD_MAX);
        float shield = data.getFloat(TAG_SHIELD);
        int flags = ShriekPhase2AVisuals.packFlags(shield > 0.0F, isEcho(entity));
        ModNetwork.sendShriekEntityState(entity, flags,
                max > 0.0F ? shield / max : 0.0F, ShriekPhase2AVisuals.DEFAULT_ENTITY_TTL_TICKS);
    }

    /** 尖啸之夜：额外波次刷怪 + 周期性撕开裂隙。 */
    @SubscribeEvent
    public static void onServerTick(net.minecraftforge.event.TickEvent.ServerTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) {
            return;
        }
        var server = event.getServer();
        int interval = switch (ShriekNightManager.getDifficultyTier(server.overworld())) {
            case 1 -> 140;
            case 3 -> 85;
            default -> 105;
        };
        if (server.getTickCount() % interval != 0) {
            return;
        }
        ServerLevel level = server.overworld();
        if (!ShriekNightManager.isActive(level)) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            spawnWaveNear(player);
            if (server.getTickCount() % 600 == 0
                    && level.random.nextFloat() < 0.6F) {
                trySpawnRift(level, player);
            }
        }
    }

    private static void spawnWaveNear(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        int existing = level.getEntitiesOfClass(Monster.class,
                player.getBoundingBox().inflate(48.0D),
                m -> !m.getPersistentData().getBoolean("goetyarcana.amalgam_phantom")).size();
        int cap = switch (ShriekNightManager.getDifficultyTier((ServerLevel) player.level())) {
            case 1 -> 22;
            case 3 -> 38;
            default -> 30;
        };
        if (existing >= cap) {
            return;
        }
        int tier = ShriekNightManager.getDifficultyTier(level);
        long specialNearby = level.getEntitiesOfClass(Mob.class,
                player.getBoundingBox().inflate(48.0D),
                m -> isPhase2BMob(m)
                        && !m.getPersistentData().getBoolean("goetyarcana.amalgam_phantom")).size();
        int specialCap = switch (tier) {
            case 1 -> 4;
            case 3 -> 10;
            default -> 7;
        };
        boolean allowSpecial = specialNearby < specialCap;
        int count = switch (tier) {
            case 1 -> 1 + level.random.nextInt(2);
            case 3 -> 2 + level.random.nextInt(3);
            default -> 2 + level.random.nextInt(2);
        };
        for (int i = 0; i < count; i++) {
            double angle = level.random.nextDouble() * Math.PI * 2.0D;
            double dist = 22.0D + level.random.nextDouble() * 18.0D;
            int x = (int) (player.getX() + Math.cos(angle) * dist);
            int z = (int) (player.getZ() + Math.sin(angle) * dist);
            int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            var pos = new net.minecraft.core.BlockPos(x, y, z);
            if (!level.isLoaded(pos) || !level.canSeeSky(pos)) {
                continue;
            }
            EntityType<?> type;
            float specialChance = switch (tier) {
                case 1 -> 0.22F;
                case 3 -> 0.34F;
                default -> 0.28F;
            };
            if (allowSpecial && level.random.nextFloat() < specialChance) {
                int roll = level.random.nextInt(5);
                type = roll < 2 ? com.goetyarcana.registry.ModEntities.SHRIEK_WRAITH.get()
                        : roll < 3 ? com.goetyarcana.registry.ModEntities.SHRIEK_LANTERNBEARER.get()
                        : com.goetyarcana.registry.ModEntities.RIFT_STALKER.get();
            } else {
                type = switch (level.random.nextInt(4)) {
                    case 0 -> EntityType.ZOMBIE;
                    case 1 -> EntityType.SKELETON;
                    case 2 -> EntityType.SPIDER;
                    default -> EntityType.HUSK;
                };
            }
            Entity spawned = type.create(level);
            if (spawned == null) {
                continue;
            }
            spawned.moveTo(x + 0.5D, y, z + 0.5D, level.random.nextFloat() * 360.0F, 0.0F);
            if (spawned instanceof Mob spawnedMob) {
                spawnedMob.finalizeSpawn(level,
                        level.getCurrentDifficultyAt(spawnedMob.blockPosition()),
                        net.minecraft.world.entity.MobSpawnType.EVENT, null, null);
            }
            level.addFreshEntity(spawned);
        }
    }

    private static void trySpawnRift(ServerLevel level, ServerPlayer player) {
        long rifts = level.getEntitiesOfClass(ShriekRiftEntity.class,
                player.getBoundingBox().inflate(48.0D)).size();
        int riftCap = switch (ShriekNightManager.getDifficultyTier(level)) {
            case 1 -> 1;
            case 3 -> 3;
            default -> 2;
        };
        if (rifts >= riftCap) {
            return;
        }
        for (int attempt = 0; attempt < 8; attempt++) {
            double angle = level.random.nextDouble() * Math.PI * 2.0D;
            double dist = 18.0D + level.random.nextDouble() * 18.0D;
            int x = (int) (player.getX() + Math.cos(angle) * dist);
            int z = (int) (player.getZ() + Math.sin(angle) * dist);
            int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            var pos = new net.minecraft.core.BlockPos(x, y, z);
            if (!level.isLoaded(pos) || !level.canSeeSky(pos)) {
                continue;
            }
            int dim = level.random.nextInt(3);
            spawnRift(level, dim, x + 0.5D, y + ShriekPhase2AVisuals.RIFT_HOVER_OFFSET_Y, z + 0.5D);
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "message.goetyarcana.shriek_rift.opened"), true);
            return;
        }
    }

    /** dev / 后续阶段用：在指定坐标撕开裂隙。 */
    public static ShriekRiftEntity spawnRift(ServerLevel level, int dimType, double x, double y, double z) {
        ShriekRiftEntity rift = new ShriekRiftEntity(level, dimType, x, y, z);
        level.addFreshEntity(rift);
        ModNetwork.sendShriekRiftEvent(level, ShriekPhase2AVisuals.RIFT_EVENT_OPEN,
                rift.getId(), dimType, x, y, z);
        ModNetwork.sendShriekRiftSync(level, rift.getId(), dimType, x, y, z, 1.0F, 1.0F, false);
        return rift;
    }
}
