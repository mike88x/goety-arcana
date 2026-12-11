package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.event.ShriekPhase2AVisuals;
import com.goetyarcana.registry.ModSounds;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 尖啸之夜 Phase 2A 纯原生 3D 客户端渲染与音效控制器（零 Mixin、零第三方库）：
 * <ul>
 *   <li><b>怪物灵魂盾</b>：实体外围 2~4 面公转的 3D 弧面六角晶盾 + 受击闪耀扩散环 + 破盾飞溅 3D 棱晶碎块；</li>
 *   <li><b>死亡半血残魂（方案 A）</b>：通用 {@code RenderLivingEvent.Pre} 半透明幽青染色接管（保留原怪模型与盔甲轮廓）
 *       + 脚底旋转魂雾环与升腾魂烟；</li>
 *   <li><b>跨维度 3D 传送裂隙（方案 A-v2 悬空可打爆）</b>：低空悬浮（不贴地）且三维度独立配色；平时收束成细长暗缝，
 *       刷怪前 0.8s 向两侧猛地撕宽，怪物带维度光丝拖尾钻出后再平滑闭合；带悬浮斜向 3D 血量环与击碎封口爆发；</li>
 *   <li>全图层显式 {@code COLOR_WRITE} + {@code LEQUAL_DEPTH_TEST}，全部发光层严格使用 {@code LIGHTNING_TRANSPARENCY}。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class ShriekPhase2AFX {

    private static final ResourceLocation SHIELD_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/shriek_soul_shield.png");
    private static final ResourceLocation SHARD_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/shriek_shield_shard.png");
    private static final ResourceLocation RIFT_CORE_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/shriek_rift_core.png");
    private static final ResourceLocation RIFT_TEAR_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/shriek_rift_tear.png");
    private static final ResourceLocation WAVE_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/shriek_wave.png");

    private static final int FULL_LIGHT = 0xF000F0;
    private static final int MAX_BURSTS = 48;
    private static final int MAX_SHARDS = 160;
    private static final int MAX_EMERGING_TRAILS = 32;
    private static final int MAX_ECHO_PARTICLES_PER_TICK = 22;

    private static final Map<Integer, EntityVisualState> ENTITY_STATES = new ConcurrentHashMap<>();
    private static final Map<Integer, RiftVisualState> RIFTS = new ConcurrentHashMap<>();
    private static final List<ShieldBurst> SHIELD_BURSTS = new ArrayList<>();
    private static final List<EchoBurst> ECHO_BURSTS = new ArrayList<>();
    private static final List<RiftBurst> RIFT_BURSTS = new ArrayList<>();
    private static final List<FlyingShard> SHARDS = new ArrayList<>();
    private static final List<EmergingTrail> EMERGING_TRAILS = new ArrayList<>();

    private static final ThreadLocal<Boolean> RENDERING_ECHO = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final Pattern TEXTURE_IN_RENDERTYPE = Pattern.compile("([a-z0-9_.-]+:[a-z0-9_./-]+\\.png)");

    private static long clientAge = 0L;

    static {
        ShriekPhase2AVisuals.bindEntityStateSink(ShriekPhase2AFX::syncEntityState);
        ShriekPhase2AVisuals.bindEntityBurstSink(ShriekPhase2AFX::spawnEntityBurst);
        ShriekPhase2AVisuals.bindRiftSyncSink(ShriekPhase2AFX::syncRiftState);
        ShriekPhase2AVisuals.bindRiftEventSink(ShriekPhase2AFX::spawnRiftEvent);
    }

    private ShriekPhase2AFX() {
    }

    // -----------------------------------------------------------------------
    // 网络收包入口（由 ShriekPhase2AVisuals 回调或客户端直接触发）
    // -----------------------------------------------------------------------

    public static void syncEntityState(int entityId, int flags, float shieldRatio, int ttlTicks) {
        int cleanFlags = flags & (ShriekPhase2AVisuals.FLAG_SOUL_SHIELD | ShriekPhase2AVisuals.FLAG_SHRIEK_ECHO);
        if (cleanFlags == ShriekPhase2AVisuals.FLAG_NONE || ttlTicks <= 0) {
            ENTITY_STATES.remove(entityId);
            return;
        }
        int clampedTtl = Math.min(200, ttlTicks);
        float cleanShield = ShriekPhase2AVisuals.clampRatio(shieldRatio);
        ENTITY_STATES.compute(entityId, (id, old) -> {
            if (old == null) {
                return new EntityVisualState(cleanFlags, cleanShield, clampedTtl);
            }
            old.flags = cleanFlags;
            old.shieldRatio = cleanShield;
            old.remainingTicks = clampedTtl;
            return old;
        });
    }

    public static void spawnEntityBurst(int burstType, int entityId, double x, double y, double z,
                                        float width, float height) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        float w = Math.max(0.55F, width);
        float h = Math.max(0.90F, height);
        double cy = y + h * 0.52D;

        if (burstType == ShriekPhase2AVisuals.BURST_SHIELD_HIT) {
            EntityVisualState state = ENTITY_STATES.get(entityId);
            if (state != null) {
                state.shieldHitTicks = 8;
            }
            synchronized (SHIELD_BURSTS) {
                if (SHIELD_BURSTS.size() >= MAX_BURSTS) {
                    SHIELD_BURSTS.remove(0);
                }
                SHIELD_BURSTS.add(new ShieldBurst(false, x, cy, z, w, h, 8));
            }
            float pitch = 0.94F + level.random.nextFloat() * 0.16F;
            level.playLocalSound(x, cy, z, ModSounds.SHRIEK_SHIELD_HIT.get(),
                    SoundSource.HOSTILE, 0.85F, pitch, false);
        } else if (burstType == ShriekPhase2AVisuals.BURST_SHIELD_BREAK) {
            EntityVisualState state = ENTITY_STATES.get(entityId);
            if (state != null) {
                state.flags &= ~ShriekPhase2AVisuals.FLAG_SOUL_SHIELD;
                state.shieldRatio = 0.0F;
                state.shieldHitTicks = 0;
                if (state.flags == ShriekPhase2AVisuals.FLAG_NONE) {
                    ENTITY_STATES.remove(entityId);
                }
            }
            synchronized (SHIELD_BURSTS) {
                if (SHIELD_BURSTS.size() >= MAX_BURSTS) {
                    SHIELD_BURSTS.remove(0);
                }
                SHIELD_BURSTS.add(new ShieldBurst(true, x, cy, z, w, h, 22));
            }
            spawnShards(level, x, cy, z, 14, 0.20F + w * 0.08F,
                    0.38F, 0.95F, 1.00F, 0.65F, 0.48F, 1.00F);
            level.playLocalSound(x, cy, z, ModSounds.SHRIEK_SHIELD_BREAK.get(),
                    SoundSource.HOSTILE, 1.05F, 0.96F + level.random.nextFloat() * 0.08F, false);
        } else if (burstType == ShriekPhase2AVisuals.BURST_ECHO_SPAWN) {
            synchronized (ECHO_BURSTS) {
                if (ECHO_BURSTS.size() >= MAX_BURSTS) {
                    ECHO_BURSTS.remove(0);
                }
                ECHO_BURSTS.add(new EchoBurst(x, y, z, w, h, 18));
            }
            level.playLocalSound(x, cy, z, ModSounds.SHRIEK_ECHO_SPAWN.get(),
                    SoundSource.HOSTILE, 0.92F, 0.95F + level.random.nextFloat() * 0.12F, false);
        }
    }

    public static void syncRiftState(int riftId, int dimType, double x, double y, double z,
                                     float hpRatio, float lifeRatio, boolean remove) {
        if (remove) {
            RIFTS.remove(riftId);
            return;
        }
        int dim = ShriekPhase2AVisuals.normalizeRiftDim(dimType);
        float cleanHp = ShriekPhase2AVisuals.clampRatio(hpRatio);
        float cleanLife = ShriekPhase2AVisuals.clampRatio(lifeRatio);
        RIFTS.compute(riftId, (id, old) -> {
            if (old == null) {
                RiftVisualState r = new RiftVisualState(riftId, dim, x, y, z, cleanHp, cleanLife);
                r.remainingTicks = ShriekPhase2AVisuals.DEFAULT_RIFT_TTL_TICKS;
                return r;
            }
            old.dimType = dim;
            old.x = x;
            old.y = y;
            old.z = z;
            old.hpRatio = cleanHp;
            old.lifeRatio = cleanLife;
            old.remainingTicks = ShriekPhase2AVisuals.DEFAULT_RIFT_TTL_TICKS;
            return old;
        });
    }

    public static void spawnRiftEvent(int eventType, int riftId, int dimType, double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        int dim = ShriekPhase2AVisuals.normalizeRiftDim(dimType);
        RiftPalette pal = paletteForDim(dim);
        RiftVisualState rift = RIFTS.get(riftId);

        switch (eventType) {
            case ShriekPhase2AVisuals.RIFT_EVENT_OPEN -> {
                if (rift != null) {
                    rift.openTicks = 0;
                    rift.jawOpen = 0.72F;
                    rift.prevJawOpen = 0.25F;
                    rift.wideHoldTicks = 12;
                }
                addRiftBurst(new RiftBurst(eventType, dim, x, y, z, 20));
                level.playLocalSound(x, y + 1.25D, z, ModSounds.SHRIEK_RIFT_OPEN.get(),
                        SoundSource.HOSTILE, 1.10F, 0.96F + level.random.nextFloat() * 0.08F, false);
            }
            case ShriekPhase2AVisuals.RIFT_EVENT_PREPARE_SPAWN -> {
                if (rift != null) {
                    rift.prepareTicks = ShriekPhase2AVisuals.RIFT_SPAWN_PREPARE_TICKS;
                    rift.wideHoldTicks = 0;
                }
                level.playLocalSound(x, y + 1.25D, z, ModSounds.SHRIEK_RIFT_OPEN.get(),
                        SoundSource.HOSTILE, 0.48F, 1.35F + level.random.nextFloat() * 0.12F, false);
            }
            case ShriekPhase2AVisuals.RIFT_EVENT_SPAWN_MOB -> {
                if (rift != null) {
                    rift.prepareTicks = 0;
                    rift.wideHoldTicks = 28;
                    rift.jawOpen = Math.max(rift.jawOpen, 1.08F);
                    rift.spawnPulseTicks = 14;
                    rift.scanSpawnWindowTicks = 6;
                }
                addRiftBurst(new RiftBurst(eventType, dim, x, y, z, 16));
                spawnShards(level, x, y + 1.25D, z, 8, 0.22F,
                        pal.coreR, pal.coreG, pal.coreB, pal.edgeR, pal.edgeG, pal.edgeB);
                captureEmergingMobs(level, dim, x, y, z);
                level.playLocalSound(x, y + 1.25D, z, ModSounds.SHRIEK_RIFT_SPAWN.get(),
                        SoundSource.HOSTILE, 0.88F, 0.92F + level.random.nextFloat() * 0.16F, false);
            }
            case ShriekPhase2AVisuals.RIFT_EVENT_HIT -> {
                if (rift != null) {
                    rift.hitTicks = 10;
                }
                addRiftBurst(new RiftBurst(eventType, dim, x, y, z, 10));
                spawnShards(level, x, y + 1.25D, z, 10, 0.18F,
                        1.00F, 0.92F, 0.90F, pal.coreR, pal.coreG, pal.coreB);
                level.playLocalSound(x, y + 1.25D, z, ModSounds.SHRIEK_SHIELD_HIT.get(),
                        SoundSource.HOSTILE, 0.85F, 0.76F + level.random.nextFloat() * 0.14F, false);
            }
            case ShriekPhase2AVisuals.RIFT_EVENT_DESTROYED -> {
                RIFTS.remove(riftId);
                addRiftBurst(new RiftBurst(eventType, dim, x, y, z, 28));
                spawnShards(level, x, y + 1.25D, z, 20, 0.28F,
                        pal.coreR, pal.coreG, pal.coreB, 0.95F, 0.96F, 1.00F);
                level.playLocalSound(x, y + 1.25D, z, ModSounds.SHRIEK_RIFT_CLOSE.get(),
                        SoundSource.HOSTILE, 1.15F, 1.00F, false);
            }
            case ShriekPhase2AVisuals.RIFT_EVENT_EXPIRED -> {
                RIFTS.remove(riftId);
                addRiftBurst(new RiftBurst(eventType, dim, x, y, z, 20));
                level.playLocalSound(x, y + 1.25D, z, ModSounds.SHRIEK_RIFT_CLOSE.get(),
                        SoundSource.HOSTILE, 0.65F, 0.80F, false);
            }
            default -> {
            }
        }
    }

    private static void captureEmergingMobs(ClientLevel level, int dim, double rx, double ry, double rz) {
        double cx = rx;
        double cy = ry + 1.25D;
        double cz = rz;
        AABB box = new AABB(cx - 3.6D, cy - 3.2D, cz - 3.6D, cx + 3.6D, cy + 3.2D, cz + 3.6D);
        List<LivingEntity> nearby = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> !(e instanceof Player) && e.isAlive() && e.tickCount <= 14);
        if (nearby.isEmpty()) {
            return;
        }
        synchronized (EMERGING_TRAILS) {
            for (LivingEntity mob : nearby) {
                boolean alreadyTracked = false;
                for (EmergingTrail t : EMERGING_TRAILS) {
                    if (t.entityId == mob.getId()) {
                        alreadyTracked = true;
                        break;
                    }
                }
                if (alreadyTracked) {
                    continue;
                }
                if (EMERGING_TRAILS.size() >= MAX_EMERGING_TRAILS) {
                    EMERGING_TRAILS.remove(0);
                }
                EMERGING_TRAILS.add(new EmergingTrail(
                        mob.getId(), dim, cx, cy, cz,
                        mob.getX(), mob.getY() + mob.getBbHeight() * 0.55D, mob.getZ(), 16));
            }
        }
    }

    private static void addRiftBurst(RiftBurst burst) {
        synchronized (RIFT_BURSTS) {
            if (RIFT_BURSTS.size() >= MAX_BURSTS) {
                RIFT_BURSTS.remove(0);
            }
            RIFT_BURSTS.add(burst);
        }
    }

    private static void spawnShards(ClientLevel level, double x, double y, double z, int count, float speed,
                                    float r1, float g1, float b1, float r2, float g2, float b2) {
        synchronized (SHARDS) {
            for (int i = 0; i < count; i++) {
                if (SHARDS.size() >= MAX_SHARDS) {
                    SHARDS.remove(0);
                }
                double ang = (Math.PI * 2.0D * i / count) + (level.random.nextDouble() - 0.5D) * 0.45D;
                double elev = (level.random.nextDouble() - 0.18D) * 0.85D;
                double sp = speed * (0.65D + level.random.nextDouble() * 0.75D);
                float vx = (float) (Math.cos(ang) * sp);
                float vy = (float) (0.09D + Math.max(-0.04D, elev * sp));
                float vz = (float) (Math.sin(ang) * sp);
                boolean alt = (i & 1) == 1;
                SHARDS.add(new FlyingShard(
                        x + Math.cos(ang) * 0.25D,
                        y + (level.random.nextDouble() - 0.5D) * 0.45D,
                        z + Math.sin(ang) * 0.25D,
                        vx, vy, vz,
                        alt ? r2 : r1, alt ? g2 : g1, alt ? b2 : b1,
                        0.12F + level.random.nextFloat() * 0.08F,
                        level.random.nextFloat() * 360.0F,
                        14 + level.random.nextInt(10)
                ));
            }
        }
    }

    // -----------------------------------------------------------------------
    // Tick 更新与登出清理
    // -----------------------------------------------------------------------

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clearAll();
    }

    private static void clearAll() {
        ENTITY_STATES.clear();
        RIFTS.clear();
        synchronized (SHIELD_BURSTS) {
            SHIELD_BURSTS.clear();
        }
        synchronized (ECHO_BURSTS) {
            ECHO_BURSTS.clear();
        }
        synchronized (RIFT_BURSTS) {
            RIFT_BURSTS.clear();
        }
        synchronized (SHARDS) {
            SHARDS.clear();
        }
        synchronized (EMERGING_TRAILS) {
            EMERGING_TRAILS.clear();
        }
        clientAge = 0L;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            clearAll();
            return;
        }
        if (mc.isPaused()) {
            return;
        }

        clientAge++;

        // 1. 实体状态 TTL & 残魂脚底粒子
        int emittedEchoParticles = 0;
        Player localPlayer = mc.player;
        Iterator<Map.Entry<Integer, EntityVisualState>> stIt = ENTITY_STATES.entrySet().iterator();
        while (stIt.hasNext()) {
            Map.Entry<Integer, EntityVisualState> entry = stIt.next();
            EntityVisualState st = entry.getValue();
            if (--st.remainingTicks <= 0) {
                stIt.remove();
                continue;
            }
            if (st.shieldHitTicks > 0) {
                st.shieldHitTicks--;
            }
            if ((st.flags & ShriekPhase2AVisuals.FLAG_SHRIEK_ECHO) != 0
                    && emittedEchoParticles < MAX_ECHO_PARTICLES_PER_TICK
                    && (clientAge + entry.getKey()) % 2L == 0L
                    && localPlayer != null) {
                Entity ent = level.getEntity(entry.getKey());
                if (ent != null && ent.isAlive() && ent.distanceToSqr(localPlayer) <= 40.0D * 40.0D) {
                    double ang = level.random.nextDouble() * Math.PI * 2.0D;
                    double rad = ent.getBbWidth() * (0.28D + level.random.nextDouble() * 0.36D);
                    double px = ent.getX() + Math.cos(ang) * rad;
                    double py = ent.getY() + 0.08D + level.random.nextDouble() * 0.26D;
                    double pz = ent.getZ() + Math.sin(ang) * rad;
                    level.addParticle(
                            level.random.nextInt(3) == 0 ? ParticleTypes.SOUL : ParticleTypes.SOUL_FIRE_FLAME,
                            px, py, pz,
                            (level.random.nextDouble() - 0.5D) * 0.015D,
                            0.028D + level.random.nextDouble() * 0.032D,
                            (level.random.nextDouble() - 0.5D) * 0.015D);
                    emittedEchoParticles++;
                }
            }
        }

        // 2. 传送裂隙 TTL、细缝<->张开插值推进与悬空环境微粒
        Iterator<Map.Entry<Integer, RiftVisualState>> rIt = RIFTS.entrySet().iterator();
        while (rIt.hasNext()) {
            RiftVisualState r = rIt.next().getValue();
            if (--r.remainingTicks <= 0) {
                rIt.remove();
                continue;
            }
            if (r.openTicks < 18) {
                r.openTicks++;
            }
            if (r.hitTicks > 0) {
                r.hitTicks--;
            }
            if (r.spawnPulseTicks > 0) {
                r.spawnPulseTicks--;
            }

            r.prevJawOpen = r.jawOpen;
            float targetJaw = 0.0F;
            if (r.prepareTicks > 0) {
                r.prepareTicks--;
                if (r.prepareTicks > 10) {
                    targetJaw = 0.08F;
                } else {
                    float u = (10.0F - r.prepareTicks) / 10.0F;
                    targetJaw = Mth.lerp(u * u, 0.08F, 0.96F);
                }
            } else if (r.wideHoldTicks > 0) {
                r.wideHoldTicks--;
                if (r.wideHoldTicks >= 14) {
                    targetJaw = 1.06F;
                } else {
                    float u = r.wideHoldTicks / 14.0F;
                    targetJaw = u * u;
                }
            }
            r.jawOpen = Mth.lerp(0.38F, r.jawOpen, targetJaw);

            if (r.scanSpawnWindowTicks > 0) {
                r.scanSpawnWindowTicks--;
                captureEmergingMobs(level, r.dimType, r.x, r.y, r.z);
            }

            if (localPlayer != null && localPlayer.distanceToSqr(r.x, r.y + 1.25D, r.z) <= 48.0D * 48.0D
                    && (clientAge + r.riftId) % 3L == 0L) {
                double ang = level.random.nextDouble() * Math.PI * 2.0D;
                double dist = 0.40D + level.random.nextDouble() * 0.65D;
                double py = r.y + 0.35D + level.random.nextDouble() * 1.85D;
                var pType = switch (r.dimType) {
                    case ShriekPhase2AVisuals.RIFT_DIM_NETHER -> ParticleTypes.FLAME;
                    case ShriekPhase2AVisuals.RIFT_DIM_END -> ParticleTypes.PORTAL;
                    default -> ParticleTypes.SOUL_FIRE_FLAME;
                };
                level.addParticle(pType,
                        r.x + Math.cos(ang) * dist, py, r.z + Math.sin(ang) * dist,
                        -Math.cos(ang) * 0.03D, 0.025D, -Math.sin(ang) * 0.03D);
            }
        }

        // 3. 推进爆发、怪物钻出拖尾与飞溅晶块
        tickShieldBursts();
        tickEchoBursts();
        tickRiftBursts();
        tickEmergingTrails(level);
        tickShards();
    }

    private static void tickShieldBursts() {
        synchronized (SHIELD_BURSTS) {
            Iterator<ShieldBurst> it = SHIELD_BURSTS.iterator();
            while (it.hasNext()) {
                ShieldBurst b = it.next();
                if (++b.age >= b.maxAge) {
                    it.remove();
                }
            }
        }
    }

    private static void tickEchoBursts() {
        synchronized (ECHO_BURSTS) {
            Iterator<EchoBurst> it = ECHO_BURSTS.iterator();
            while (it.hasNext()) {
                EchoBurst b = it.next();
                if (++b.age >= b.maxAge) {
                    it.remove();
                }
            }
        }
    }

    private static void tickRiftBursts() {
        synchronized (RIFT_BURSTS) {
            Iterator<RiftBurst> it = RIFT_BURSTS.iterator();
            while (it.hasNext()) {
                RiftBurst b = it.next();
                if (++b.age >= b.maxAge) {
                    it.remove();
                }
            }
        }
    }

    private static void tickEmergingTrails(ClientLevel level) {
        synchronized (EMERGING_TRAILS) {
            Iterator<EmergingTrail> it = EMERGING_TRAILS.iterator();
            while (it.hasNext()) {
                EmergingTrail tr = it.next();
                Entity ent = level.getEntity(tr.entityId);
                if (ent != null && ent.isAlive()) {
                    tr.mobX = ent.getX();
                    tr.mobY = ent.getY() + ent.getBbHeight() * 0.55D;
                    tr.mobZ = ent.getZ();
                }
                if (++tr.age >= tr.maxAge) {
                    it.remove();
                }
            }
        }
    }

    private static void tickShards() {
        synchronized (SHARDS) {
            Iterator<FlyingShard> it = SHARDS.iterator();
            while (it.hasNext()) {
                FlyingShard s = it.next();
                s.prevX = s.x;
                s.prevY = s.y;
                s.prevZ = s.z;
                s.x += s.vx;
                s.y += s.vy;
                s.z += s.vz;
                s.vx *= 0.94F;
                s.vz *= 0.94F;
                s.vy = s.vy * 0.96F - 0.022F;
                s.spin += 18.0F;
                if (++s.age >= s.maxAge) {
                    it.remove();
                }
            }
        }
    }

    // -----------------------------------------------------------------------
    // 1. 通用半血残魂：零 Mixin 原生模型幽青半透明着色
    // -----------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> event) {
        if (RENDERING_ECHO.get()) {
            return;
        }
        LivingEntity entity = event.getEntity();
        if (entity instanceof Player || entity.deathTime > 4) {
            return;
        }
        EntityVisualState state = ENTITY_STATES.get(entity.getId());
        if (state == null || (state.flags & ShriekPhase2AVisuals.FLAG_SHRIEK_ECHO) == 0) {
            return;
        }

        event.setCanceled(true);
        RENDERING_ECHO.set(Boolean.TRUE);
        try {
            renderEchoModel(event.getRenderer(), entity, event.getPartialTick(),
                    event.getPoseStack(), event.getMultiBufferSource());
        } finally {
            RENDERING_ECHO.set(Boolean.FALSE);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T extends LivingEntity, M extends EntityModel<T>> void renderEchoModel(
            LivingEntityRenderer renderer, LivingEntity rawEntity, float partialTick,
            PoseStack poseStack, MultiBufferSource buffers) {
        T entity = (T) rawEntity;
        float pt = partialTick;
        float yaw = Mth.rotLerp(pt, entity.yRotO, entity.getYRot());
        float age = entity.tickCount + pt;
        float pulseAlpha = 0.50F + 0.07F * Mth.sin(age * 0.16F);
        float hurtFlash = entity.hurtTime > 0 ? Mth.clamp(entity.hurtTime / 10.0F, 0.0F, 1.0F) : 0.0F;

        float tr = Mth.lerp(hurtFlash, 0.44F, 0.88F);
        float tg = Mth.lerp(hurtFlash, 0.94F, 0.99F);
        float tb = 1.00F;
        float alpha = Mth.clamp(pulseAlpha + hurtFlash * 0.20F, 0.25F, 0.85F);

        ResourceLocation fallbackTex = renderer.getTextureLocation(entity);
        MultiBufferSource echoBuffers = new EchoMultiBufferSource(buffers, fallbackTex, tr, tg, tb, alpha);
        renderer.render(entity, yaw, pt, poseStack, echoBuffers, LightTexture.FULL_BRIGHT);
    }

    private static final class EchoMultiBufferSource implements MultiBufferSource {

        private static final Map<RenderType, RenderType> TRANSLUCENT_REMAP = new ConcurrentHashMap<>();

        private final MultiBufferSource delegate;
        private final ResourceLocation fallbackTexture;
        private final float tintR;
        private final float tintG;
        private final float tintB;
        private final float alphaScale;

        private EchoMultiBufferSource(MultiBufferSource delegate, ResourceLocation fallbackTexture,
                                      float tintR, float tintG, float tintB, float alphaScale) {
            this.delegate = delegate;
            this.fallbackTexture = fallbackTexture;
            this.tintR = tintR;
            this.tintG = tintG;
            this.tintB = tintB;
            this.alphaScale = alphaScale;
        }

        @Override
        public VertexConsumer getBuffer(RenderType renderType) {
            if (renderType.format() != DefaultVertexFormat.NEW_ENTITY) {
                return delegate.getBuffer(renderType);
            }
            RenderType mapped = resolveEchoRenderType(renderType);
            return new EchoTintVertexConsumer(delegate.getBuffer(mapped), tintR, tintG, tintB, alphaScale);
        }

        private RenderType resolveEchoRenderType(RenderType original) {
            String desc = original.toString();
            if (desc.contains("eyes") || desc.contains("energy_swirl") || desc.contains("translucent")) {
                return original;
            }
            return TRANSLUCENT_REMAP.computeIfAbsent(original, rt -> {
                ResourceLocation tex = extractTexture(rt.toString(), fallbackTexture);
                return RenderType.entityTranslucent(tex);
            });
        }

        private static ResourceLocation extractTexture(String desc, ResourceLocation fallback) {
            Matcher m = TEXTURE_IN_RENDERTYPE.matcher(desc);
            if (m.find()) {
                ResourceLocation parsed = ResourceLocation.tryParse(m.group(1));
                if (parsed != null) {
                    return parsed;
                }
            }
            return fallback;
        }
    }

    private static final class EchoTintVertexConsumer implements VertexConsumer {

        private final VertexConsumer delegate;
        private final float tintR;
        private final float tintG;
        private final float tintB;
        private final float alphaScale;

        private EchoTintVertexConsumer(VertexConsumer delegate, float tintR, float tintG, float tintB, float alphaScale) {
            this.delegate = delegate;
            this.tintR = tintR;
            this.tintG = tintG;
            this.tintB = tintB;
            this.alphaScale = alphaScale;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            delegate.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            // 对暗色原皮肤适当提亮底灰，保留纹路细节的同时通体染成冷幽青
            float r = Mth.lerp(0.28F, red / 255.0F, 1.0F) * tintR;
            float g = Mth.lerp(0.28F, green / 255.0F, 1.0F) * tintG;
            float b = Mth.lerp(0.28F, blue / 255.0F, 1.0F) * tintB;
            float a = (alpha / 255.0F) * alphaScale;
            delegate.color(toByte(r), toByte(g), toByte(b), toByte(a));
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            delegate.uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            delegate.overlayCoords(u, v);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            delegate.uv2(LightTexture.FULL_BRIGHT);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            delegate.normal(x, y, z);
            return this;
        }

        @Override
        public void endVertex() {
            delegate.endVertex();
        }

        @Override
        public void defaultColor(int defaultR, int defaultG, int defaultB, int defaultA) {
            float r = Mth.lerp(0.28F, defaultR / 255.0F, 1.0F) * tintR;
            float g = Mth.lerp(0.28F, defaultG / 255.0F, 1.0F) * tintG;
            float b = Mth.lerp(0.28F, defaultB / 255.0F, 1.0F) * tintB;
            float a = (defaultA / 255.0F) * alphaScale;
            delegate.defaultColor(toByte(r), toByte(g), toByte(b), toByte(a));
        }

        @Override
        public void unsetDefaultColor() {
            delegate.unsetDefaultColor();
        }

        @Override
        public void vertex(float x, float y, float z, float red, float green, float blue, float alpha,
                           float texU, float texV, int overlayUV, int lightmapUV,
                           float normalX, float normalY, float normalZ) {
            float r = Mth.lerp(0.28F, red, 1.0F) * tintR;
            float g = Mth.lerp(0.28F, green, 1.0F) * tintG;
            float b = Mth.lerp(0.28F, blue, 1.0F) * tintB;
            float a = alpha * alphaScale;
            delegate.vertex(x, y, z, r, g, b, a, texU, texV, overlayUV, LightTexture.FULL_BRIGHT,
                    normalX, normalY, normalZ);
        }
    }

    // -----------------------------------------------------------------------
    // 2. 世界 3D 渲染总控：灵魂盾 / 残魂脚底魂烟 / 三维度传送裂隙 / 碎晶爆发
    // -----------------------------------------------------------------------

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }

        List<ShieldBurst> shieldBurstSnap;
        synchronized (SHIELD_BURSTS) {
            shieldBurstSnap = SHIELD_BURSTS.isEmpty() ? List.of() : new ArrayList<>(SHIELD_BURSTS);
        }
        List<EchoBurst> echoBurstSnap;
        synchronized (ECHO_BURSTS) {
            echoBurstSnap = ECHO_BURSTS.isEmpty() ? List.of() : new ArrayList<>(ECHO_BURSTS);
        }
        List<RiftBurst> riftBurstSnap;
        synchronized (RIFT_BURSTS) {
            riftBurstSnap = RIFT_BURSTS.isEmpty() ? List.of() : new ArrayList<>(RIFT_BURSTS);
        }
        List<FlyingShard> shardSnap;
        synchronized (SHARDS) {
            shardSnap = SHARDS.isEmpty() ? List.of() : new ArrayList<>(SHARDS);
        }
        List<EmergingTrail> trailSnap;
        synchronized (EMERGING_TRAILS) {
            trailSnap = EMERGING_TRAILS.isEmpty() ? List.of() : new ArrayList<>(EMERGING_TRAILS);
        }

        if (ENTITY_STATES.isEmpty() && RIFTS.isEmpty()
                && shieldBurstSnap.isEmpty() && echoBurstSnap.isEmpty()
                && riftBurstSnap.isEmpty() && shardSnap.isEmpty() && trailSnap.isEmpty()) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Vec3 camPos = event.getCamera().getPosition();
        Quaternionf camRot = event.getCamera().rotation();
        float partialTick = event.getPartialTick();
        float time = (clientAge & 0xFFFFFL) + partialTick;
        boolean renderedAnything = false;

        // A. 实体常驻 3D 灵魂盾 + 残魂脚底魂烟
        if (!ENTITY_STATES.isEmpty()) {
            double r = ShriekPhase2AVisuals.SYNC_RADIUS;
            AABB box = new AABB(camPos.x - r, camPos.y - r, camPos.z - r,
                    camPos.x + r, camPos.y + r, camPos.z + r);
            List<LivingEntity> entities = level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> e.isAlive() && !e.isSpectator() && e.distanceToSqr(camPos) <= r * r);
            for (LivingEntity entity : entities) {
                EntityVisualState state = ENTITY_STATES.get(entity.getId());
                if (state == null) {
                    continue;
                }
                double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
                double ey = Mth.lerp(partialTick, entity.yo, entity.getY());
                double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());

                boolean hasShield = (state.flags & ShriekPhase2AVisuals.FLAG_SOUL_SHIELD) != 0
                        && state.shieldRatio > 0.001F;
                boolean isEcho = (state.flags & ShriekPhase2AVisuals.FLAG_SHRIEK_ECHO) != 0;
                boolean isFirstPersonSelf = (entity == mc.player) && mc.options.getCameraType().isFirstPerson();

                if (hasShield && !isFirstPersonSelf) {
                    float hitRatio = state.shieldHitTicks > 0
                            ? Mth.clamp((state.shieldHitTicks - partialTick) / 8.0F, 0.0F, 1.0F)
                            : 0.0F;
                    renderEntitySoulShield(poseStack, buffers, camPos, entity, ex, ey, ez,
                            state.shieldRatio, hitRatio, time);
                    renderedAnything = true;
                }
                if (isEcho && !isFirstPersonSelf) {
                    renderEchoFootSmoke(poseStack, buffers, camPos, entity, ex, ey, ez, time);
                    renderedAnything = true;
                }
            }
        }

        // B. 跨维度 3D 传送裂隙
        if (!RIFTS.isEmpty()) {
            double maxDistSq = ShriekPhase2AVisuals.RIFT_SYNC_RADIUS * ShriekPhase2AVisuals.RIFT_SYNC_RADIUS;
            for (RiftVisualState rift : RIFTS.values()) {
                if (camPos.distanceToSqr(rift.x, rift.y, rift.z) > maxDistSq) {
                    continue;
                }
                renderRift(poseStack, buffers, camPos, camRot, rift, partialTick, time);
                renderedAnything = true;
            }
        }

        // C. 灵魂盾受击/破盾爆发、残魂凝形爆发、裂隙事件爆发与飞溅碎晶
        for (ShieldBurst b : shieldBurstSnap) {
            if (camPos.distanceToSqr(b.x, b.y, b.z) <= 64.0D * 64.0D) {
                renderShieldBurst(poseStack, buffers, camPos, b, partialTick);
                renderedAnything = true;
            }
        }
        for (EchoBurst b : echoBurstSnap) {
            if (camPos.distanceToSqr(b.x, b.y, b.z) <= 64.0D * 64.0D) {
                renderEchoBurst(poseStack, buffers, camPos, b, partialTick);
                renderedAnything = true;
            }
        }
        for (RiftBurst b : riftBurstSnap) {
            if (camPos.distanceToSqr(b.x, b.y + 1.25D, b.z) <= 96.0D * 96.0D) {
                renderRiftBurst(poseStack, buffers, camPos, camRot, b, partialTick);
                renderedAnything = true;
            }
        }
        if (!trailSnap.isEmpty()) {
            renderEmergingTrails(poseStack, buffers, camPos, trailSnap, partialTick, time);
            renderedAnything = true;
        }
        if (!shardSnap.isEmpty()) {
            renderFlyingShards(poseStack, buffers, camPos, camRot, shardSnap, partialTick);
            renderedAnything = true;
        }

        if (renderedAnything) {
            buffers.endBatch();
        }
    }

    // -----------------------------------------------------------------------
    // 2A. 怪物「灵魂盾」3D 环绕弧面晶盾
    // -----------------------------------------------------------------------

    private static void renderEntitySoulShield(PoseStack poseStack, MultiBufferSource buffers, Vec3 camPos,
                                               LivingEntity entity, double ex, double ey, double ez,
                                               float shieldRatio, float hitFlash, float time) {
        float orbitRadius = Math.max(0.62F, entity.getBbWidth() * 0.72F + 0.24F) + hitFlash * 0.14F;
        float shieldY = Math.max(0.55F, entity.getBbHeight() * 0.52F);
        float panelHalf = Mth.clamp(entity.getBbHeight() * 0.24F, 0.28F, 0.65F);

        int count = shieldRatio > 0.68F ? 4 : (shieldRatio > 0.34F ? 3 : 2);
        float spinSpeed = 0.042F + hitFlash * 0.06F;
        float jitterAmp = (shieldRatio < 0.30F ? 0.025F : 0.0F) + hitFlash * 0.03F;
        float seed = (entity.getId() * 0.61F) % 6.283F;

        float r = Mth.lerp(hitFlash, 0.78F, 1.00F);
        float g = Mth.lerp(hitFlash, 0.96F, 1.00F);
        float b = 1.00F;
        float baseAlpha = (0.52F + 0.30F * shieldRatio) + hitFlash * 0.22F;

        poseStack.pushPose();
        poseStack.translate(ex - camPos.x, ey + shieldY - camPos.y, ez - camPos.z);

        VertexConsumer transVc = buffers.getBuffer(Phase2ARenderType.translucent(SHIELD_TEX));
        VertexConsumer addVc = buffers.getBuffer(Phase2ARenderType.lightning(SHIELD_TEX));

        for (int i = 0; i < count; i++) {
            float angle = seed + time * spinSpeed + i * ((float) Math.PI * 2.0F / count);
            float bob = 0.07F * Mth.sin(time * 0.11F + i * 1.7F);
            float jitter = jitterAmp > 0.0F ? jitterAmp * Mth.sin(time * 0.95F + i * 3.1F) : 0.0F;
            float dist = orbitRadius + jitter;

            poseStack.pushPose();
            poseStack.translate(Mth.cos(angle) * dist, bob, Mth.sin(angle) * dist);
            poseStack.mulPose(Axis.YP.rotation(-angle + (float) (Math.PI * 0.5D)));
            poseStack.mulPose(Axis.XP.rotation(0.10F * Mth.sin(time * 0.08F + i)));

            Matrix4f mat = poseStack.last().pose();
            Matrix3f norm = poseStack.last().normal();
            emitCurvedShieldQuad(transVc, mat, norm, panelHalf, panelHalf * 1.28F, 0.06F,
                    r, g, b, Mth.clamp(baseAlpha, 0.0F, 0.92F));
            emitCurvedShieldQuad(addVc, mat, norm, panelHalf * 1.05F, panelHalf * 1.34F, 0.07F,
                    0.55F, 0.96F, 1.00F, Mth.clamp(0.32F + hitFlash * 0.45F, 0.0F, 0.85F));
            poseStack.popPose();
        }

        poseStack.popPose();
    }

    /** 3x1 分段微弯立面盾片（中心略外凸），增强 3D 包裹感。 */
    private static void emitCurvedShieldQuad(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                             float hw, float hh, float bowZ,
                                             float r, float g, float b, float a) {
        int ir = toByte(r);
        int ig = toByte(g);
        int ib = toByte(b);
        int ia = toByte(a);
        float[] xs = {-hw, -hw * 0.34F, hw * 0.34F, hw};
        float[] zs = {-bowZ * 0.45F, bowZ * 0.85F, bowZ * 0.85F, -bowZ * 0.45F};
        float[] us = {0.0F, 0.33F, 0.67F, 1.0F};
        for (int s = 0; s < 3; s++) {
            float x0 = xs[s], x1 = xs[s + 1];
            float z0 = zs[s], z1 = zs[s + 1];
            float u0 = us[s], u1 = us[s + 1];
            vc.vertex(mat, x0, -hh, z0).color(ir, ig, ib, ia).uv(u0, 1.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
            vc.vertex(mat, x1, -hh, z1).color(ir, ig, ib, ia).uv(u1, 1.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
            vc.vertex(mat, x1, hh, z1).color(ir, ig, ib, ia).uv(u1, 0.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
            vc.vertex(mat, x0, hh, z0).color(ir, ig, ib, ia).uv(u0, 0.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        }
    }

    // -----------------------------------------------------------------------
    // 2B. 残魂脚底魂烟（旋转魂雾环 + 3 缕轻薄幽青魂丝）
    // -----------------------------------------------------------------------

    private static void renderEchoFootSmoke(PoseStack poseStack, MultiBufferSource buffers, Vec3 camPos,
                                            LivingEntity entity, double ex, double ey, double ez, float time) {
        float footR = Math.max(0.55F, entity.getBbWidth() * 0.78F);
        float seed = (entity.getId() * 0.47F) % 6.283F;
        float pulse = 0.85F + 0.15F * Mth.sin(time * 0.14F + seed);

        poseStack.pushPose();
        poseStack.translate(ex - camPos.x, ey + 0.05D - camPos.y, ez - camPos.z);

        // 贴地旋转幽青魂雾光环
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotation(-time * 0.04F + seed));
        VertexConsumer waveVc = buffers.getBuffer(Phase2ARenderType.lightning(WAVE_TEX));
        emitHorizontalQuad(waveVc, poseStack.last().pose(), poseStack.last().normal(),
                footR * 1.15F * pulse, 0.36F, 0.94F, 1.00F, 0.42F);
        poseStack.popPose();

        // 脚底绕身升腾的 3 缕轻薄幽青魂烟丝
        VertexConsumer colorVc = buffers.getBuffer(Phase2ARenderType.PURE_COLOR_LIGHTNING);
        Matrix4f mat = poseStack.last().pose();
        for (int i = 0; i < 3; i++) {
            float phase = (time * 0.032F + i / 3.0F + seed * 0.19F) % 1.0F;
            float ang = time * 0.055F + i * ((float) Math.PI * 2.0F / 3.0F) + seed;
            float px = Mth.cos(ang) * footR * (0.65F + 0.22F * phase);
            float pz = Mth.sin(ang) * footR * (0.65F + 0.22F * phase);
            float py = phase * Math.min(0.85F, entity.getBbHeight() * 0.48F);
            float fade = Mth.sin(phase * (float) Math.PI) * 0.56F;
            emitDiamondSprite(colorVc, mat, px, py, pz, 0.07F, 0.38F, 0.95F, 1.00F, fade);
        }

        poseStack.popPose();
    }

    // -----------------------------------------------------------------------
    // 2C. 跨维度可打爆悬空 3D 传送裂隙（三维度配色 + 细缝<->撕宽 + 斜向悬浮血量光环）
    // -----------------------------------------------------------------------

    private static void renderRift(PoseStack poseStack, MultiBufferSource buffers,
                                   Vec3 camPos, Quaternionf camRot,
                                   RiftVisualState rift, float partialTick, float time) {
        RiftPalette pal = paletteForDim(rift.dimType);
        float openU = Mth.clamp((rift.openTicks + partialTick) / 18.0F, 0.0F, 1.0F);
        float openEase = 1.0F - (float) Math.pow(1.0D - openU, 3.0D);
        float jaw = Mth.clamp(Mth.lerp(partialTick, rift.prevJawOpen, rift.jawOpen), 0.0F, 1.15F);
        float spawnBoost = rift.spawnPulseTicks > 0
                ? Mth.sin(Mth.clamp((rift.spawnPulseTicks - partialTick) / 14.0F, 0.0F, 1.0F) * Mth.PI) * 0.22F
                : 0.0F;
        float hitFlash = rift.hitTicks > 0
                ? Mth.clamp((rift.hitTicks - partialTick) / 10.0F, 0.0F, 1.0F)
                : 0.0F;
        float prepShake = rift.prepareTicks > 0 ? 0.055F * Mth.sin(time * 2.8F) : 0.0F;
        float lowHpWarn = rift.hpRatio < 0.40F
                ? (0.5F + 0.5F * Mth.sin(time * 0.78F)) * (1.0F - rift.hpRatio / 0.40F)
                : 0.0F;

        float jitterX = (hitFlash > 0.01F ? Mth.sin(time * 2.4F) * 0.18F * hitFlash : 0.0F) + prepShake;
        float jitterZ = (hitFlash > 0.01F ? Mth.cos(time * 2.7F) * 0.18F * hitFlash : 0.0F) - prepShake * 0.7F;
        float scale = (0.42F + 0.58F * openEase) * (1.0F + spawnBoost);
        float bobY = 0.10F * Mth.sin(time * 0.08F);

        float flashMix = Math.max(hitFlash * 0.92F, lowHpWarn * 0.48F);
        float cr = Mth.lerp(flashMix, pal.coreR, 1.00F);
        float cg = Mth.lerp(flashMix, pal.coreG, hitFlash > 0.05F ? 0.78F : 0.94F);
        float cb = Mth.lerp(flashMix, pal.coreB, hitFlash > 0.05F ? 0.76F : 0.92F);

        // 统一锚定于悬空裂隙中心 (rift.y + 1.25D + bobY)，彻底脱离地面
        poseStack.pushPose();
        poseStack.translate(rift.x - camPos.x + jitterX, rift.y + 1.25D + bobY - camPos.y, rift.z - camPos.z + jitterZ);

        // [1] 围绕裂核中部的倾斜悬浮 3D 血量进度光环（深暗底槽 + 加粗残血亮弧，一眼看出掉血缺口）
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotation(time * 0.022F));
        poseStack.mulPose(Axis.XP.rotation(0.38F));
        float hpRingR = (0.98F + 0.24F * jaw) * scale;
        VertexConsumer trackVc = buffers.getBuffer(Phase2ARenderType.PURE_COLOR_TRANS);
        emitProgressRing(trackVc, poseStack.last().pose(), hpRingR, 0.072F, 1.0F,
                0.06F, 0.08F, 0.12F, 0.62F);
        VertexConsumer ringVc = buffers.getBuffer(Phase2ARenderType.PURE_COLOR_LIGHTNING);
        float barWarn = Math.max(hitFlash * 0.85F, lowHpWarn);
        float barR = Mth.lerp(barWarn, pal.coreR, 1.00F);
        float barG = Mth.lerp(barWarn, pal.coreG, hitFlash > 0.05F ? 0.62F : 0.86F);
        float barB = Mth.lerp(barWarn, pal.coreB, hitFlash > 0.05F ? 0.56F : 0.64F);
        emitProgressRing(ringVc, poseStack.last().pose(), hpRingR, 0.105F, Math.max(0.04F, rift.hpRatio),
                barR, barG, barB, 0.94F);
        poseStack.popPose();

        // [2] 3 片 60° 交叉竖向撕裂空间幕布：待机收成细暗缝，出怪前猛地向两侧撕宽
        VertexConsumer tearTrans = buffers.getBuffer(Phase2ARenderType.translucent(RIFT_TEAR_TEX));
        VertexConsumer tearAdd = buffers.getBuffer(Phase2ARenderType.lightning(RIFT_TEAR_TEX));
        float tearHalfW = (0.24F + 0.74F * jaw) * scale;
        float tearHalfH = (1.38F + 0.18F * jaw) * scale;
        for (int p = 0; p < 3; p++) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotation(p * ((float) Math.PI / 3.0F) + time * 0.014F));
            Matrix4f mat = poseStack.last().pose();
            Matrix3f norm = poseStack.last().normal();
            emitVerticalQuad(tearTrans, mat, norm, tearHalfW, tearHalfH, cr, cg, cb, 0.84F + 0.14F * Math.min(1.0F, jaw));
            emitVerticalQuad(tearAdd, mat, norm, tearHalfW * 1.12F, tearHalfH * 1.04F,
                    pal.edgeR, pal.edgeG, pal.edgeB, 0.42F + 0.44F * Math.min(1.0F, jaw) + hitFlash * 0.30F);
            poseStack.popPose();
        }

        // [3] 面朝相机的旋转漩涡核心（待机微弱暗核，撕宽出怪时剧烈绽放）
        poseStack.pushPose();
        poseStack.mulPose(camRot);
        poseStack.mulPose(Axis.ZP.rotation(-time * (0.045F + 0.065F * jaw)));
        float swirlHalf = (0.24F + 0.76F * jaw) * scale * (1.0F + 0.06F * Mth.sin(time * 0.16F));
        float swirlAlpha = Mth.clamp(0.26F + 0.66F * Math.min(1.0F, jaw) + hitFlash * 0.22F, 0.0F, 1.0F);
        VertexConsumer coreVc = buffers.getBuffer(Phase2ARenderType.lightning(RIFT_CORE_TEX));
        emitBillboardQuad(coreVc, poseStack.last().pose(), poseStack.last().normal(),
                swirlHalf, cr, cg, cb, swirlAlpha);
        poseStack.popPose();

        // [4] 中央悬浮自转 3D 裂核八面体（受击或撕宽时膨胀泛亮）
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotation(-time * 0.085F));
        poseStack.mulPose(Axis.XP.rotation(0.28F * Mth.sin(time * 0.06F)));
        float gemXZ = (0.11F + 0.14F * jaw) * scale * (1.0F + hitFlash * 0.35F);
        float gemY = (0.34F + 0.12F * jaw) * scale * (1.0F + hitFlash * 0.35F);
        VertexConsumer gemTrans = buffers.getBuffer(Phase2ARenderType.PURE_COLOR_TRANS);
        emitOctahedronFaces(gemTrans, poseStack.last().pose(), gemXZ, gemY,
                toByte(cr * 0.35F), toByte(cg * 0.35F), toByte(cb * 0.35F), 215);
        VertexConsumer gemGlow = buffers.getBuffer(Phase2ARenderType.PURE_COLOR_LIGHTNING_TRI);
        emitOctahedronFaces(gemGlow, poseStack.last().pose(), gemXZ * 1.25F, gemY * 1.18F,
                toByte(pal.edgeR), toByte(pal.edgeG), toByte(pal.edgeB),
                toByte(Mth.clamp(0.42F + 0.38F * Math.min(1.0F, jaw) + hitFlash * 0.40F, 0.0F, 1.0F)));
        poseStack.popPose();

        poseStack.popPose();
    }

    // -----------------------------------------------------------------------
    // 2D. 爆发特效与 3D 飞溅晶块
    // -----------------------------------------------------------------------

    private static void renderShieldBurst(PoseStack poseStack, MultiBufferSource buffers, Vec3 camPos,
                                          ShieldBurst b, float partialTick) {
        float t = Mth.clamp((b.age + partialTick) / b.maxAge, 0.0F, 1.0F);
        if (t >= 1.0F) {
            return;
        }
        float ease = 1.0F - (1.0F - t) * (1.0F - t);
        float alpha = (t < 0.16F) ? (t / 0.16F) : (1.0F - (t - 0.16F) / 0.84F);
        alpha = Mth.clamp(alpha, 0.0F, 1.0F);

        poseStack.pushPose();
        poseStack.translate(b.x - camPos.x, b.y - camPos.y, b.z - camPos.z);

        VertexConsumer ringVc = buffers.getBuffer(Phase2ARenderType.PURE_COLOR_LIGHTNING);
        float baseR = Math.max(0.65F, b.width * 0.85F);
        if (b.isBreak) {
            // 破盾双层冲击波环
            emitProgressRing(ringVc, poseStack.last().pose(), Mth.lerp(ease, baseR * 0.65F, baseR * 2.45F),
                    0.14F * (1.0F - t * 0.5F), 1.0F, 0.56F, 0.96F, 1.00F, 0.90F * alpha);
            emitProgressRing(ringVc, poseStack.last().pose(), Mth.lerp(ease, baseR * 0.40F, baseR * 1.75F),
                    0.09F, 1.0F, 0.72F, 0.52F, 1.00F, 0.78F * alpha);
        } else {
            emitProgressRing(ringVc, poseStack.last().pose(), Mth.lerp(ease, baseR * 0.85F, baseR * 1.45F),
                    0.08F, 1.0F, 0.76F, 0.98F, 1.00F, 0.78F * alpha);
        }

        poseStack.popPose();
    }

    private static void renderEchoBurst(PoseStack poseStack, MultiBufferSource buffers, Vec3 camPos,
                                        EchoBurst b, float partialTick) {
        float t = Mth.clamp((b.age + partialTick) / b.maxAge, 0.0F, 1.0F);
        if (t >= 1.0F) {
            return;
        }
        float ease = 1.0F - (1.0F - t) * (1.0F - t);
        float alpha = Mth.clamp((t < 0.2F ? t / 0.2F : 1.0F - (t - 0.2F) / 0.8F), 0.0F, 1.0F);

        poseStack.pushPose();
        poseStack.translate(b.x - camPos.x, b.y + 0.08D - camPos.y, b.z - camPos.z);

        // 脚底聚魂收缩环 + 上升魂火环
        VertexConsumer ringVc = buffers.getBuffer(Phase2ARenderType.PURE_COLOR_LIGHTNING);
        float rOuter = Mth.lerp(ease, b.width * 1.6F, b.width * 0.55F);
        emitProgressRing(ringVc, poseStack.last().pose(), rOuter, 0.09F, 1.0F,
                0.38F, 0.94F, 1.00F, 0.85F * alpha);

        poseStack.pushPose();
        poseStack.translate(0.0F, ease * Math.max(1.2F, b.height * 0.95F), 0.0F);
        emitProgressRing(ringVc, poseStack.last().pose(), b.width * (0.45F + 0.40F * (1.0F - t)),
                0.08F, 1.0F, 0.68F, 0.98F, 1.00F, 0.78F * alpha);
        poseStack.popPose();

        poseStack.popPose();
    }

    private static void renderRiftBurst(PoseStack poseStack, MultiBufferSource buffers, Vec3 camPos, Quaternionf camRot,
                                        RiftBurst b, float partialTick) {
        float t = Mth.clamp((b.age + partialTick) / b.maxAge, 0.0F, 1.0F);
        if (t >= 1.0F) {
            return;
        }
        RiftPalette pal = paletteForDim(b.dimType);
        float ease = 1.0F - (1.0F - t) * (1.0F - t);
        float alpha = Mth.clamp((t < 0.14F ? t / 0.14F : 1.0F - (t - 0.14F) / 0.86F), 0.0F, 1.0F);

        poseStack.pushPose();
        poseStack.translate(b.x - camPos.x, b.y + 1.25D - camPos.y, b.z - camPos.z);

        VertexConsumer ringVc = buffers.getBuffer(Phase2ARenderType.PURE_COLOR_LIGHTNING);
        if (b.eventType == ShriekPhase2AVisuals.RIFT_EVENT_DESTROYED) {
            // 打爆封口：悬空中心剧烈内吸 -> 倾斜交叉金青奖励冲击波扩散
            if (t < 0.24F) {
                float u = t / 0.24F;
                poseStack.pushPose();
                poseStack.mulPose(Axis.XP.rotation(0.45F));
                emitProgressRing(ringVc, poseStack.last().pose(), Mth.lerp(u, 2.0F, 0.22F),
                        0.14F, 1.0F, 1.00F, 0.96F, 0.82F, 0.95F);
                poseStack.popPose();
            } else {
                float u = (t - 0.24F) / 0.76F;
                float uEase = 1.0F - (1.0F - u) * (1.0F - u);
                float a = 1.0F - u;
                poseStack.pushPose();
                poseStack.mulPose(Axis.XP.rotation(0.42F));
                emitProgressRing(ringVc, poseStack.last().pose(), Mth.lerp(uEase, 0.35F, 3.65F),
                        0.20F * a, 1.0F, 0.42F, 0.96F, 1.00F, 0.95F * a);
                poseStack.popPose();

                poseStack.pushPose();
                poseStack.mulPose(Axis.ZP.rotation(0.48F));
                emitProgressRing(ringVc, poseStack.last().pose(), Mth.lerp(uEase, 0.25F, 2.65F),
                        0.14F * a, 1.0F, 1.00F, 0.88F, 0.52F, 0.85F * a);
                poseStack.popPose();
            }
            poseStack.pushPose();
            poseStack.mulPose(camRot);
            VertexConsumer waveVc = buffers.getBuffer(Phase2ARenderType.lightning(WAVE_TEX));
            emitBillboardQuad(waveVc, poseStack.last().pose(), poseStack.last().normal(),
                    Mth.lerp(ease, 0.45F, 2.45F), 0.75F, 0.98F, 1.00F, 0.85F * alpha);
            poseStack.popPose();
        } else if (b.eventType == ShriekPhase2AVisuals.RIFT_EVENT_OPEN) {
            poseStack.pushPose();
            poseStack.mulPose(camRot);
            poseStack.mulPose(Axis.XP.rotation((float) (Math.PI * 0.5D)));
            emitProgressRing(ringVc, poseStack.last().pose(), Mth.lerp(ease, 0.25F, 2.20F),
                    0.15F * alpha, 1.0F, pal.edgeR, pal.edgeG, pal.edgeB, 0.88F * alpha);
            poseStack.popPose();
        } else if (b.eventType == ShriekPhase2AVisuals.RIFT_EVENT_SPAWN_MOB) {
            // 生物从悬空裂隙跃出：推出 2 道面朝镜头的扩张次元门波环
            for (int w = 0; w < 2; w++) {
                float wt = Mth.clamp((t - w * 0.14F) / (1.0F - w * 0.14F), 0.0F, 1.0F);
                float wa = (1.0F - wt) * alpha;
                if (wa <= 0.01F) {
                    continue;
                }
                poseStack.pushPose();
                poseStack.mulPose(camRot);
                poseStack.translate(0.0F, 0.0F, wt * (0.45F + w * 0.25F));
                poseStack.mulPose(Axis.XP.rotation((float) (Math.PI * 0.5D)));
                emitProgressRing(ringVc, poseStack.last().pose(), Mth.lerp(wt, 0.35F, 1.85F),
                        0.11F * wa, 1.0F, pal.edgeR, pal.edgeG, pal.edgeB, 0.84F * wa);
                poseStack.popPose();
            }
        } else if (b.eventType == ShriekPhase2AVisuals.RIFT_EVENT_HIT) {
            // 受击瞬间：面向镜头快速扩张一道炽白微红冲击波环，强化斩中手感
            poseStack.pushPose();
            poseStack.mulPose(camRot);
            poseStack.mulPose(Axis.XP.rotation((float) (Math.PI * 0.5D)));
            emitProgressRing(ringVc, poseStack.last().pose(), Mth.lerp(ease, 0.35F, 1.95F),
                    0.12F * alpha, 1.0F, 1.00F, 0.76F, 0.72F, 0.92F * alpha);
            poseStack.popPose();
        } else {
            poseStack.pushPose();
            poseStack.mulPose(Axis.XP.rotation(0.45F));
            emitProgressRing(ringVc, poseStack.last().pose(), Mth.lerp(ease, 1.55F, 0.16F),
                    0.12F * alpha, 1.0F, pal.coreR, pal.coreG, pal.coreB, 0.72F * alpha);
            poseStack.popPose();
        }

        poseStack.popPose();
    }

    /** 绘制怪物从悬空裂隙中心钻出时的维度光丝牵引拖尾与躯干涌出光环。 */
    private static void renderEmergingTrails(PoseStack poseStack, MultiBufferSource buffers, Vec3 camPos,
                                             List<EmergingTrail> trails, float partialTick, float time) {
        VertexConsumer vc = buffers.getBuffer(Phase2ARenderType.PURE_COLOR_LIGHTNING);
        Matrix4f mat = poseStack.last().pose();

        for (EmergingTrail tr : trails) {
            double rx = tr.riftX - camPos.x;
            double ry = tr.riftY - camPos.y;
            double rz = tr.riftZ - camPos.z;
            if (rx * rx + ry * ry + rz * rz > 64.0D * 64.0D) {
                continue;
            }
            float t = Mth.clamp((tr.age + partialTick) / tr.maxAge, 0.0F, 1.0F);
            if (t >= 1.0F) {
                continue;
            }
            float alpha = (1.0F - t * t) * 0.90F;
            RiftPalette pal = paletteForDim(tr.dimType);

            double mx = tr.mobX - camPos.x;
            double my = tr.mobY - camPos.y;
            double mz = tr.mobZ - camPos.z;

            // 2 条螺旋维度光丝从裂隙核心牵引到新生怪物躯干
            final int segs = 10;
            for (int strand = 0; strand < 2; strand++) {
                float phase = strand * (float) Math.PI + time * 0.18F;
                float halfW = (strand == 0 ? 0.065F : 0.042F) * (1.0F - t * 0.45F);
                float r = strand == 0 ? pal.edgeR : pal.coreR;
                float g = strand == 0 ? pal.edgeG : pal.coreG;
                float b = strand == 0 ? pal.edgeB : pal.coreB;

                for (int i = 0; i < segs; i++) {
                    float f0 = i / (float) segs;
                    float f1 = (i + 1) / (float) segs;
                    float swirl0 = Mth.sin(f0 * Mth.PI) * 0.22F;
                    float swirl1 = Mth.sin(f1 * Mth.PI) * 0.22F;

                    float x0 = (float) Mth.lerp(f0, rx, mx) + Mth.cos(phase + f0 * 5.0F) * swirl0;
                    float y0 = (float) Mth.lerp(f0, ry, my) + Mth.sin(f0 * Mth.PI) * 0.16F;
                    float z0 = (float) Mth.lerp(f0, rz, mz) + Mth.sin(phase + f0 * 5.0F) * swirl0;

                    float x1 = (float) Mth.lerp(f1, rx, mx) + Mth.cos(phase + f1 * 5.0F) * swirl1;
                    float y1 = (float) Mth.lerp(f1, ry, my) + Mth.sin(f1 * Mth.PI) * 0.16F;
                    float z1 = (float) Mth.lerp(f1, rz, mz) + Mth.sin(phase + f1 * 5.0F) * swirl1;

                    float env0 = Mth.sin(f0 * Mth.PI);
                    float env1 = Mth.sin(f1 * Mth.PI);
                    int ir = toByte(r), ig = toByte(g), ib = toByte(b);
                    int a0 = toByte(alpha * (0.25F + 0.75F * env0));
                    int a1 = toByte(alpha * (0.25F + 0.75F * env1));

                    vc.vertex(mat, x0, y0 - halfW, z0).color(ir, ig, ib, a0).endVertex();
                    vc.vertex(mat, x0, y0 + halfW, z0).color(ir, ig, ib, a0).endVertex();
                    vc.vertex(mat, x1, y1 + halfW, z1).color(ir, ig, ib, a1).endVertex();
                    vc.vertex(mat, x1, y1 - halfW, z1).color(ir, ig, ib, a1).endVertex();

                    vc.vertex(mat, x0 - halfW, y0, z0 + halfW).color(ir, ig, ib, a0).endVertex();
                    vc.vertex(mat, x0 + halfW, y0, z0 - halfW).color(ir, ig, ib, a0).endVertex();
                    vc.vertex(mat, x1 + halfW, y1, z1 - halfW).color(ir, ig, ib, a1).endVertex();
                    vc.vertex(mat, x1 - halfW, y1, z1 + halfW).color(ir, ig, ib, a1).endVertex();
                }
            }

            // 怪物躯干外围的渐消维度破门光环
            poseStack.pushPose();
            poseStack.translate(mx, my, mz);
            emitProgressRing(vc, poseStack.last().pose(), Mth.lerp(t, 0.35F, 1.15F),
                    0.075F * (1.0F - t), 1.0F, pal.edgeR, pal.edgeG, pal.edgeB, alpha * 0.85F);
            poseStack.popPose();
        }
    }

    private static void renderFlyingShards(PoseStack poseStack, MultiBufferSource buffers,
                                           Vec3 camPos, Quaternionf camRot,
                                           List<FlyingShard> shards, float partialTick) {
        VertexConsumer vc = buffers.getBuffer(Phase2ARenderType.lightning(SHARD_TEX));
        for (FlyingShard s : shards) {
            double sx = Mth.lerp(partialTick, s.prevX, s.x);
            double sy = Mth.lerp(partialTick, s.prevY, s.y);
            double sz = Mth.lerp(partialTick, s.prevZ, s.z);
            if (camPos.distanceToSqr(sx, sy, sz) > 64.0D * 64.0D) {
                continue;
            }
            float t = Mth.clamp((s.age + partialTick) / s.maxAge, 0.0F, 1.0F);
            float alpha = 1.0F - t * t;
            float size = s.size * (1.0F - 0.35F * t);

            poseStack.pushPose();
            poseStack.translate(sx - camPos.x, sy - camPos.y, sz - camPos.z);
            poseStack.mulPose(camRot);
            poseStack.mulPose(Axis.ZP.rotationDegrees(s.spin + partialTick * 18.0F));
            emitBillboardQuad(vc, poseStack.last().pose(), poseStack.last().normal(),
                    size, s.r, s.g, s.b, 0.95F * alpha);
            poseStack.popPose();
        }
    }

    // -----------------------------------------------------------------------
    // 几何图元辅助与维度色板
    // -----------------------------------------------------------------------

    private static void emitHorizontalQuad(VertexConsumer vc, Matrix4f mat, Matrix3f norm, float half,
                                           float r, float g, float b, float a) {
        int ir = toByte(r), ig = toByte(g), ib = toByte(b), ia = toByte(a);
        vc.vertex(mat, -half, 0.0F, -half).color(ir, ig, ib, ia).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, -half, 0.0F, half).color(ir, ig, ib, ia).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, half, 0.0F, half).color(ir, ig, ib, ia).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, half, 0.0F, -half).color(ir, ig, ib, ia).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
    }

    private static void emitVerticalQuad(VertexConsumer vc, Matrix4f mat, Matrix3f norm, float hw, float hh,
                                         float r, float g, float b, float a) {
        int ir = toByte(r), ig = toByte(g), ib = toByte(b), ia = toByte(a);
        vc.vertex(mat, -hw, -hh, 0.0F).color(ir, ig, ib, ia).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, hw, -hh, 0.0F).color(ir, ig, ib, ia).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, hw, hh, 0.0F).color(ir, ig, ib, ia).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, -hw, hh, 0.0F).color(ir, ig, ib, ia).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
    }

    private static void emitBillboardQuad(VertexConsumer vc, Matrix4f mat, Matrix3f norm, float half,
                                          float r, float g, float b, float a) {
        emitVerticalQuad(vc, mat, norm, half, half, r, g, b, a);
    }

    private static void emitProgressRing(VertexConsumer vc, Matrix4f mat, float radius, float thickness,
                                         float arcFraction, float r, float g, float b, float a) {
        final int totalSegs = 28;
        int activeSegs = Mth.clamp(Math.round(totalSegs * arcFraction), 1, totalSegs);
        float rIn = Math.max(0.02F, radius - thickness * 0.5F);
        float rOut = radius + thickness * 0.5F;
        int ir = toByte(r), ig = toByte(g), ib = toByte(b), ia = toByte(a);
        for (int i = 0; i < activeSegs; i++) {
            float a0 = (float) (i * 2.0D * Math.PI / totalSegs);
            float a1 = (float) ((i + 1) * 2.0D * Math.PI / totalSegs);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.vertex(mat, c0 * rIn, 0.0F, s0 * rIn).color(ir, ig, ib, ia).endVertex();
            vc.vertex(mat, c0 * rOut, 0.0F, s0 * rOut).color(ir, ig, ib, 0).endVertex();
            vc.vertex(mat, c1 * rOut, 0.0F, s1 * rOut).color(ir, ig, ib, 0).endVertex();
            vc.vertex(mat, c1 * rIn, 0.0F, s1 * rIn).color(ir, ig, ib, ia).endVertex();
        }
    }

    private static void emitDiamondSprite(VertexConsumer vc, Matrix4f mat,
                                          float x, float y, float z, float size,
                                          float r, float g, float b, float a) {
        int ir = toByte(r), ig = toByte(g), ib = toByte(b), ia = toByte(a);
        vc.vertex(mat, x - size, y, z).color(ir, ig, ib, ia).endVertex();
        vc.vertex(mat, x, y - size, z).color(ir, ig, ib, ia).endVertex();
        vc.vertex(mat, x + size, y, z).color(ir, ig, ib, ia).endVertex();
        vc.vertex(mat, x, y + size, z).color(ir, ig, ib, ia).endVertex();

        vc.vertex(mat, x, y, z - size).color(ir, ig, ib, ia).endVertex();
        vc.vertex(mat, x, y - size, z).color(ir, ig, ib, ia).endVertex();
        vc.vertex(mat, x, y, z + size).color(ir, ig, ib, ia).endVertex();
        vc.vertex(mat, x, y + size, z).color(ir, ig, ib, ia).endVertex();
    }

    private static void emitOctahedronFaces(VertexConsumer vc, Matrix4f mat,
                                            float r, float h, int cr, int cg, int cb, int ca) {
        float[][] eq = {{r, 0.0F, 0.0F}, {0.0F, 0.0F, r}, {-r, 0.0F, 0.0F}, {0.0F, 0.0F, -r}};
        for (int i = 0; i < 4; i++) {
            float[] a = eq[i];
            float[] b = eq[(i + 1) & 3];
            vc.vertex(mat, 0.0F, h, 0.0F).color(Math.min(255, cr + 30), Math.min(255, cg + 30), Math.min(255, cb + 30), ca).endVertex();
            vc.vertex(mat, a[0], a[1], a[2]).color(cr, cg, cb, ca).endVertex();
            vc.vertex(mat, b[0], b[1], b[2]).color(cr, cg, cb, ca).endVertex();

            vc.vertex(mat, 0.0F, -h, 0.0F).color(cr / 2, cg / 2, cb / 2, ca).endVertex();
            vc.vertex(mat, b[0], b[1], b[2]).color(cr, cg, cb, ca).endVertex();
            vc.vertex(mat, a[0], a[1], a[2]).color(cr, cg, cb, ca).endVertex();
        }
    }

    private static RiftPalette paletteForDim(int dimType) {
        return switch (dimType) {
            case ShriekPhase2AVisuals.RIFT_DIM_NETHER -> new RiftPalette(1.00F, 0.36F, 0.14F, 1.00F, 0.58F, 0.20F);
            case ShriekPhase2AVisuals.RIFT_DIM_END -> new RiftPalette(0.68F, 0.32F, 1.00F, 0.88F, 0.52F, 1.00F);
            default -> new RiftPalette(0.24F, 0.86F, 1.00F, 0.52F, 0.96F, 1.00F);
        };
    }

    private static int toByte(float v) {
        return Mth.clamp(Math.round(v * 255.0F), 0, 255);
    }

    // -----------------------------------------------------------------------
    // 专用 RenderType（显式 COLOR_WRITE + LEQUAL_DEPTH_TEST + LIGHTNING_TRANSPARENCY）
    // -----------------------------------------------------------------------

    private static final class Phase2ARenderType extends RenderType {

        private static final Map<ResourceLocation, RenderType> TRANS_CACHE = new ConcurrentHashMap<>();
        private static final Map<ResourceLocation, RenderType> LIGHT_CACHE = new ConcurrentHashMap<>();

        private static final RenderType PURE_COLOR_LIGHTNING = RenderType.create(
                "goetyarcana_p2a_color_lightning",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                256,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false)
        );

        private static final RenderType PURE_COLOR_TRANS = RenderType.create(
                "goetyarcana_p2a_color_trans",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.TRIANGLES,
                256,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false)
        );

        private static final RenderType PURE_COLOR_LIGHTNING_TRI = RenderType.create(
                "goetyarcana_p2a_color_lightning_tri",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.TRIANGLES,
                256,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false)
        );

        private Phase2ARenderType(String name, VertexFormat format, VertexFormat.Mode mode,
                                  int bufferSize, boolean affectsCrumbling, boolean sortOnUpload,
                                  Runnable setupState, Runnable clearState) {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
        }

        private static RenderType translucent(ResourceLocation tex) {
            return TRANS_CACHE.computeIfAbsent(tex, t -> RenderType.create(
                    "goetyarcana_p2a_trans_" + t.getPath(),
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                            .setTextureState(new TextureStateShard(t, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            ));
        }

        private static RenderType lightning(ResourceLocation tex) {
            return LIGHT_CACHE.computeIfAbsent(tex, t -> RenderType.create(
                    "goetyarcana_p2a_light_" + t.getPath(),
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                            .setTextureState(new TextureStateShard(t, false, false))
                            .setTransparencyState(LIGHTNING_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            ));
        }
    }

    // -----------------------------------------------------------------------
    // 内部状态数据结构
    // -----------------------------------------------------------------------

    private record RiftPalette(float coreR, float coreG, float coreB, float edgeR, float edgeG, float edgeB) {
    }

    private static final class EntityVisualState {
        int flags;
        float shieldRatio;
        int remainingTicks;
        int shieldHitTicks;

        private EntityVisualState(int flags, float shieldRatio, int remainingTicks) {
            this.flags = flags;
            this.shieldRatio = shieldRatio;
            this.remainingTicks = remainingTicks;
        }
    }

    private static final class RiftVisualState {
        final int riftId;
        int dimType;
        double x, y, z;
        float hpRatio;
        float lifeRatio;
        int remainingTicks;
        int openTicks = 18;
        int hitTicks = 0;
        int spawnPulseTicks = 0;
        int prepareTicks = 0;
        int wideHoldTicks = 0;
        int scanSpawnWindowTicks = 0;
        float jawOpen = 0.0F;
        float prevJawOpen = 0.0F;

        private RiftVisualState(int riftId, int dimType, double x, double y, double z,
                                float hpRatio, float lifeRatio) {
            this.riftId = riftId;
            this.dimType = dimType;
            this.x = x;
            this.y = y;
            this.z = z;
            this.hpRatio = hpRatio;
            this.lifeRatio = lifeRatio;
        }
    }

    private static final class ShieldBurst {
        final boolean isBreak;
        final double x, y, z;
        final float width, height;
        final int maxAge;
        int age;

        private ShieldBurst(boolean isBreak, double x, double y, double z, float width, float height, int maxAge) {
            this.isBreak = isBreak;
            this.x = x;
            this.y = y;
            this.z = z;
            this.width = width;
            this.height = height;
            this.maxAge = maxAge;
        }
    }

    private static final class EchoBurst {
        final double x, y, z;
        final float width, height;
        final int maxAge;
        int age;

        private EchoBurst(double x, double y, double z, float width, float height, int maxAge) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.width = width;
            this.height = height;
            this.maxAge = maxAge;
        }
    }

    private static final class RiftBurst {
        final int eventType;
        final int dimType;
        final double x, y, z;
        final int maxAge;
        int age;

        private RiftBurst(int eventType, int dimType, double x, double y, double z, int maxAge) {
            this.eventType = eventType;
            this.dimType = dimType;
            this.x = x;
            this.y = y;
            this.z = z;
            this.maxAge = maxAge;
        }
    }

    private static final class EmergingTrail {
        final int entityId;
        final int dimType;
        final double riftX, riftY, riftZ;
        double mobX, mobY, mobZ;
        final int maxAge;
        int age;

        private EmergingTrail(int entityId, int dimType, double riftX, double riftY, double riftZ,
                              double mobX, double mobY, double mobZ, int maxAge) {
            this.entityId = entityId;
            this.dimType = dimType;
            this.riftX = riftX;
            this.riftY = riftY;
            this.riftZ = riftZ;
            this.mobX = mobX;
            this.mobY = mobY;
            this.mobZ = mobZ;
            this.maxAge = maxAge;
        }
    }

    private static final class FlyingShard {
        double x, y, z;
        double prevX, prevY, prevZ;
        float vx, vy, vz;
        final float r, g, b;
        final float size;
        float spin;
        final int maxAge;
        int age;

        private FlyingShard(double x, double y, double z, float vx, float vy, float vz,
                            float r, float g, float b, float size, float spin, int maxAge) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.prevX = x;
            this.prevY = y;
            this.prevZ = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.r = r;
            this.g = g;
            this.b = b;
            this.size = size;
            this.spin = spin;
            this.maxAge = maxAge;
        }
    }
}
