package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.FrostBossBannerHud;
import com.goetyarcana.event.FrostEliteVisuals;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「凛冬霜巫（Rimecaster Lich）」纯原生 3D 世界特效与音效控制中心（零 Mixin）。
 * <p>V1.1 全面采用 {@code entityTranslucentEmissive} 消除夕阳发黄脏色，升级 36 段平滑贴地六芒星法阵、
 * 破盾双层冲击波、地刺破雪碎冰、双层纵向渐隐螺旋死亡霜柱，以及「凛冬冰核」掉落星芒光柱。</p>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class FrostEliteFX {

    private static final ResourceLocation WHITE_TEX =
            new ResourceLocation("minecraft", "textures/misc/white.png");

    public static final class LichClientState {
        public int entityId;
        public int actionId = FrostEliteVisuals.ACTION_NONE;
        public int prevActionId = FrostEliteVisuals.ACTION_NONE;
        public int actionTick = 0;
        public int actionDuration = 1;
        public float hpRatio = 1.0F;
        public float shieldRatio = 1.0F;
        public boolean shieldActive = false;
        public boolean phase2 = false;
        public int ttl = 40;
        public int lastShieldHitTicks = 0;
    }

    private enum FxKind {
        RIME_CALLER_PILLAR,
        INTRO_VORTEX,
        PHASE2_ASCEND,
        SHIELD_DEFLECT,
        RING_BURST,
        SHIELD_BREAK_BURST,
        ICICLE_TELEGRAPH,
        SUMMON_CIRCLE,
        DEATH_OVERLOAD,
        LOOT_BEACON
    }

    private static final class WorldFx {
        final FxKind kind;
        final int entityId;
        double x, y, z;
        final float radius;
        final int duration;
        final boolean groundFitted;
        int age = 0;
        boolean burstFired = false;

        WorldFx(FxKind kind, double x, double y, double z, float radius, int duration) {
            this(kind, -1, x, y, z, radius, duration, true);
        }

        WorldFx(FxKind kind, double x, double y, double z, float radius, int duration, boolean groundFitted) {
            this(kind, -1, x, y, z, radius, duration, groundFitted);
        }

        WorldFx(FxKind kind, int entityId, double x, double y, double z, float radius, int duration) {
            this(kind, entityId, x, y, z, radius, duration, true);
        }

        WorldFx(FxKind kind, int entityId, double x, double y, double z, float radius, int duration, boolean groundFitted) {
            this.kind = kind;
            this.entityId = entityId;
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = radius;
            this.duration = Math.max(1, duration);
            this.groundFitted = groundFitted;
        }
    }

    private static final class IceShard {
        double x, y, z;
        double vx, vy, vz;
        float size, rot, rotSpd;
        int age = 0;
        final int maxAge;
        final int r, g, b;

        IceShard(double x, double y, double z, double vx, double vy, double vz,
                 float size, int maxAge, int r, int g, int b) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.size = size;
            this.maxAge = maxAge;
            this.r = r;
            this.g = g;
            this.b = b;
            this.rot = (float) ((x * 13.0 + z * 7.0) % 6.28);
            this.rotSpd = 0.24F;
        }
    }

    private static final Map<Integer, LichClientState> STATES = new ConcurrentHashMap<>();
    private static final List<WorldFx> FX_LIST = new ArrayList<>();
    private static final List<IceShard> SHARDS = new ArrayList<>();
    private static long clientTicks = 0L;

    static {
        FrostEliteVisuals.bindFrostEliteSinks(
                (entityId, actionId, actionTick, actionDuration, hpRatio, shieldRatio, shieldActive, phase2, ttl) ->
                        Minecraft.getInstance().execute(() -> {
                            if (ttl <= 0) {
                                STATES.remove(entityId);
                                FrostBossBannerHud.updateBanner(entityId, 0, 0, false, false, false, 0);
                                return;
                            }
                            LichClientState st = STATES.computeIfAbsent(entityId, id -> {
                                LichClientState s = new LichClientState();
                                s.entityId = id;
                                return s;
                            });
                            st.prevActionId = st.actionId;
                            st.actionId = actionId;
                            st.actionTick = actionTick;
                            st.actionDuration = Math.max(1, actionDuration);
                            st.hpRatio = Mth.clamp(hpRatio, 0.0F, 1.0F);
                            st.shieldRatio = Mth.clamp(shieldRatio, 0.0F, 1.0F);
                            st.shieldActive = shieldActive;
                            st.phase2 = phase2;
                            st.ttl = Math.max(st.ttl, ttl);

                            boolean switchedAction = (st.prevActionId != actionId);
                            if (switchedAction) {
                                ClientLevel lvl = Minecraft.getInstance().level;
                                Entity ent = (lvl != null) ? lvl.getEntity(entityId) : null;
                                if (ent != null) {
                                    double ex = ent.getX();
                                    double ey = ent.getY();
                                    double ez = ent.getZ();
                                    if (actionId == FrostEliteVisuals.ACTION_PHASE2_ASCEND) {
                                        synchronized (FX_LIST) {
                                            FX_LIST.add(new WorldFx(FxKind.PHASE2_ASCEND, entityId, ex, ey, ez, 4.8F, Math.max(40, actionDuration)));
                                        }
                                        playFrostSound(ex, ey, ez, "frost.rimecaster_intro", SoundEvents.PLAYER_HURT_FREEZE, 1.25F, 1.12F);
                                        spawnFrostParticles(ex, ey + 1.2D, ez, 32, 0.28D);
                                    } else if (actionId == FrostEliteVisuals.ACTION_STAFF_SHOVE) {
                                        synchronized (FX_LIST) {
                                            FX_LIST.add(new WorldFx(FxKind.RING_BURST, ex, ey + 1.15D, ez, 2.4F, 12, false));
                                        }
                                        spawnBurstShards(ex, ey + 1.25D, ez, 14, 0.28D, 0.14F, 16);
                                        playFrostSound(ex, ey, ez, "frost.rimecaster_shield_deflect", SoundEvents.AMETHYST_BLOCK_HIT, 1.0F, 0.78F);
                                    } else if (actionId == FrostEliteVisuals.ACTION_DYING) {
                                        synchronized (FX_LIST) {
                                            if (!hasEntityFx(entityId, FxKind.DEATH_OVERLOAD)) {
                                                FX_LIST.add(new WorldFx(FxKind.DEATH_OVERLOAD, entityId, ex, ey, ez, 4.4F, Math.max(65, actionDuration + 5)));
                                            }
                                        }
                                    }
                                }
                            }

                            boolean intro = (actionId == FrostEliteVisuals.ACTION_INTRO);
                            boolean dying = (actionId == FrostEliteVisuals.ACTION_DYING);
                            boolean ascending = (actionId == FrostEliteVisuals.ACTION_PHASE2_ASCEND);
                            float actionProgress = Mth.clamp(actionTick / (float) Math.max(1, actionDuration), 0.0F, 1.0F);
                            FrostBossBannerHud.updateBanner(entityId, st.hpRatio, st.shieldRatio,
                                    shieldActive, intro, dying, phase2, ttl, ascending, actionProgress);
                        }),
                (x, y, z) -> Minecraft.getInstance().execute(() -> {
                    synchronized (FX_LIST) {
                        FX_LIST.add(new WorldFx(FxKind.RIME_CALLER_PILLAR, x, y, z, 2.2F, 52));
                    }
                    playFrostSound(x, y, z, "frost.rime_caller_activate", SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 1.0F);
                    spawnFrostParticles(x, y + 0.8D, z, 28, 0.24D);
                }),
                (entityId, x, y, z) -> Minecraft.getInstance().execute(() -> {
                    synchronized (FX_LIST) {
                        FX_LIST.add(new WorldFx(FxKind.INTRO_VORTEX, x, y, z, 3.6F, 60));
                    }
                    playFrostSound(x, y, z, "frost.rimecaster_intro", SoundEvents.PLAYER_HURT_FREEZE, 1.25F, 0.88F);
                    spawnFrostParticles(x, y + 1.1D, z, 38, 0.28D);
                }),
                (entityId, hx, hy, hz) -> Minecraft.getInstance().execute(() -> {
                    LichClientState st = STATES.get(entityId);
                    if (st != null) {
                        st.lastShieldHitTicks = 10;
                    }
                    FrostBossBannerHud.notifyShieldDeflect();
                    synchronized (FX_LIST) {
                        FX_LIST.add(new WorldFx(FxKind.SHIELD_DEFLECT, hx, hy, hz, 1.20F, 14, false));
                    }
                    playFrostSound(hx, hy, hz, "frost.rimecaster_shield_deflect", SoundEvents.AMETHYST_BLOCK_HIT, 0.9F, 1.25F);
                }),
                (entityId, x, y, z) -> Minecraft.getInstance().execute(() -> {
                    synchronized (FX_LIST) {
                        FX_LIST.add(new WorldFx(FxKind.SHIELD_BREAK_BURST, x, y + 0.9D, z, 4.6F, 24, false));
                    }
                    spawnBurstShards(x, y + 1.1D, z, 48, 0.40D, 0.22F, 36);
                    playFrostSound(x, y, z, "frost.rimecaster_shield_break", SoundEvents.GLASS_BREAK, 1.35F, 0.82F);
                    spawnFrostParticles(x, y + 1.1D, z, 48, 0.36D);
                }),
                (x, y, z, radius, delayTicks) -> Minecraft.getInstance().execute(() -> {
                    synchronized (FX_LIST) {
                        FX_LIST.add(new WorldFx(FxKind.ICICLE_TELEGRAPH, x, y, z, Math.max(1.0F, radius), Math.max(8, delayTicks)));
                    }
                    playFrostSound(x, y, z, "frost.rimecaster_icicle_cast", SoundEvents.SNOW_BREAK, 0.65F, 1.35F);
                }),
                (x, y, z) -> Minecraft.getInstance().execute(() -> {
                    synchronized (FX_LIST) {
                        FX_LIST.add(new WorldFx(FxKind.RING_BURST, x, y, z, 1.9F, 14, true));
                    }
                    spawnBurstShards(x, y + 0.25D, z, 12, 0.22D, 0.13F, 18);
                    playFrostSound(x, y, z, "frost.rimecaster_shield_deflect", SoundEvents.GLASS_BREAK, 0.6F, 1.45F);
                }),
                (x, y, z, yawDeg, lifeTicks) -> Minecraft.getInstance().execute(() -> {
                    synchronized (FX_LIST) {
                        FX_LIST.add(new WorldFx(FxKind.RING_BURST, x, y, z, 2.8F, 20, true));
                    }
                    playFrostSound(x, y, z, "frost.rimecaster_ice_wall", SoundEvents.GLASS_BREAK, 1.15F, 0.72F);
                    spawnFrostParticles(x, y + 0.8D, z, 24, 0.22D);
                }),
                (x, y, z) -> Minecraft.getInstance().execute(() -> {
                    synchronized (FX_LIST) {
                        FX_LIST.add(new WorldFx(FxKind.RING_BURST, x, y, z, 1.8F, 16, true));
                    }
                    spawnBurstShards(x, y + 0.25D, z, 6, 0.18D, 0.12F, 16);
                    spawnFrostParticles(x, y + 0.35D, z, 14, 0.20D);
                    playFrostSound(x, y, z, "frost.rimecaster_spike", SoundEvents.GLASS_BREAK, 0.85F, 1.15F);
                }),
                (x, y, z, radius, durationTicks) -> Minecraft.getInstance().execute(() -> {
                    synchronized (FX_LIST) {
                        FX_LIST.add(new WorldFx(FxKind.SUMMON_CIRCLE, x, y, z, Math.max(1.8F, radius), Math.max(20, durationTicks)));
                    }
                    playFrostSound(x, y, z, "frost.rimecaster_orb", SoundEvents.EVOKER_CAST_SPELL, 1.0F, 1.2F);
                }),
                (entityId, x, y, z) -> Minecraft.getInstance().execute(() -> {
                    synchronized (FX_LIST) {
                        if (!hasEntityFx(entityId, FxKind.DEATH_OVERLOAD)) {
                            LichClientState st = STATES.get(entityId);
                            int dur = (st != null && st.actionId == FrostEliteVisuals.ACTION_DYING)
                                    ? Math.max(65, st.actionDuration + 5) : 65;
                            FX_LIST.add(new WorldFx(FxKind.DEATH_OVERLOAD, entityId, x, y, z, 4.4F, dur));
                        }
                    }
                    playFrostSound(x, y, z, "frost.rimecaster_death", SoundEvents.WITHER_DEATH, 1.3F, 1.35F);
                })
        );
    }

    private FrostEliteFX() {
    }

    public static LichClientState getState(int entityId) {
        return STATES.get(entityId);
    }

    public static boolean isLichIntroTranslucent(int entityId) {
        LichClientState st = STATES.get(entityId);
        return st != null && st.actionId == FrostEliteVisuals.ACTION_INTRO && st.actionTick < 20;
    }

    public static float getLichIntroAlpha(int entityId, float partialTick) {
        LichClientState st = STATES.get(entityId);
        if (st == null || st.actionId != FrostEliteVisuals.ACTION_INTRO) {
            return 1.0F;
        }
        return Mth.clamp((st.actionTick + partialTick) / 20.0F, 0.08F, 1.0F);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            STATES.clear();
            synchronized (FX_LIST) {
                FX_LIST.clear();
            }
            synchronized (SHARDS) {
                SHARDS.clear();
            }
            FrostBossBannerHud.clear();
            return;
        }
        if (mc.isPaused()) {
            return;
        }

        clientTicks++;
        FrostBossBannerHud.tickClient();

        Iterator<Map.Entry<Integer, LichClientState>> sit = STATES.entrySet().iterator();
        while (sit.hasNext()) {
            LichClientState st = sit.next().getValue();
            if (st.lastShieldHitTicks > 0) {
                st.lastShieldHitTicks--;
            }
            if (--st.ttl <= 0) {
                sit.remove();
            }
        }

        List<WorldFx> spawnAfter = null;
        synchronized (FX_LIST) {
            Iterator<WorldFx> fit = FX_LIST.iterator();
            while (fit.hasNext()) {
                WorldFx fx = fit.next();
                fx.age++;
                if (fx.entityId >= 0) {
                    Entity ent = level.getEntity(fx.entityId);
                    if (ent != null) {
                        fx.x = ent.getX();
                        fx.y = ent.getY();
                        fx.z = ent.getZ();
                    }
                }
                if (fx.kind == FxKind.PHASE2_ASCEND) {
                    float ascP = fx.age / (float) fx.duration;
                    if (fx.age % 2 == 0) {
                        double ang = fx.age * 0.48D;
                        double r = 1.45D - ascP * 0.4D;
                        level.addParticle(ParticleTypes.SNOWFLAKE,
                                fx.x + Math.cos(ang) * r,
                                fx.y + 0.3D + ascP * 2.5D,
                                fx.z + Math.sin(ang) * r,
                                0.0D, 0.08D, 0.0D);
                    }
                    if (!fx.burstFired && ascP >= 0.55F) {
                        fx.burstFired = true;
                        spawnBurstShards(fx.x, fx.y + 1.5D, fx.z, 36, 0.38D, 0.20F, 28);
                        spawnFrostParticles(fx.x, fx.y + 1.5D, fx.z, 40, 0.34D);
                        playFrostSound(fx.x, fx.y, fx.z, "frost.rimecaster_shield_break", SoundEvents.GLASS_BREAK, 1.05F, 1.15F);
                    }
                } else if (fx.kind == FxKind.DEATH_OVERLOAD) {
                    float dp = fx.age / (float) fx.duration;
                    boolean entityGone = (fx.entityId >= 0 && level.getEntity(fx.entityId) == null);
                    int burstAge = Math.max(45, (int) (fx.duration * 0.94F));
                    if (!fx.burstFired && fx.age < burstAge) {
                        if (fx.age % 2 == 0) {
                            double ang = fx.age * 0.55D;
                            double r = 0.75D + 0.55D * (1.0D - dp);
                            level.addParticle(ParticleTypes.SNOWFLAKE,
                                    fx.x + Math.cos(ang) * r,
                                    fx.y + 0.4D + dp * 2.6D,
                                    fx.z + Math.sin(ang) * r,
                                    -Math.sin(ang) * 0.06D, 0.14D, Math.cos(ang) * 0.06D);
                        }
                        if (entityGone && fx.age >= 45) {
                            fx.age = burstAge;
                        }
                    }
                    if (!fx.burstFired && fx.age >= burstAge) {
                        fx.burstFired = true;
                        spawnBurstShards(fx.x, fx.y + 1.2D, fx.z, 120, 0.56D, 0.28F, 56);
                        spawnFrostParticles(fx.x, fx.y + 1.2D, fx.z, 80, 0.45D);
                        playFrostSound(fx.x, fx.y + 1.2D, fx.z, "frost.rimecaster_shield_break", SoundEvents.GLASS_BREAK, 1.35F, 0.78F);
                        if (spawnAfter == null) {
                            spawnAfter = new ArrayList<>(1);
                        }
                        spawnAfter.add(new WorldFx(FxKind.LOOT_BEACON, fx.x, fx.y, fx.z, 0.48F, 120));
                    }
                }
                if (fx.age >= fx.duration) {
                    fit.remove();
                }
            }
            if (spawnAfter != null) {
                FX_LIST.addAll(spawnAfter);
            }
        }

        synchronized (SHARDS) {
            Iterator<IceShard> shIt = SHARDS.iterator();
            while (shIt.hasNext()) {
                IceShard s = shIt.next();
                s.x += s.vx;
                s.y += s.vy;
                s.z += s.vz;
                s.vx *= 0.94D;
                s.vz *= 0.94D;
                s.vy = s.vy * 0.94D - 0.012D;
                s.rot += s.rotSpd;
                if (++s.age >= s.maxAge) {
                    shIt.remove();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        ClientLevel level = mc.level;
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType fxType = RenderType.entityTranslucentEmissive(WHITE_TEX);
        VertexConsumer vc = buffers.getBuffer(fxType);
        float pt = event.getPartialTick();
        float spinTime = (clientTicks + pt) * 0.025F;

        pose.pushPose();
        synchronized (FX_LIST) {
            for (WorldFx fx : FX_LIST) {
                float p = Mth.clamp((fx.age + pt) / fx.duration, 0.0F, 1.0F);
                double rx = fx.x - cam.x;
                double ry = fx.y - cam.y;
                double rz = fx.z - cam.z;
                switch (fx.kind) {
                    case RIME_CALLER_PILLAR -> {
                        // 冲天唤雪仪式：脚下扩散六芒星环（贴地采样） + 头顶 2.4 格起步螺旋射线 + 高空极光云环
                        float env = p < 0.16F ? (p / 0.16F) : (p > 0.62F ? Mth.clamp((1.0F - p) / 0.38F, 0.0F, 1.0F) : 1.0F);
                        GroundSigilRenderHelper.emitTerrainFittedTexturedRing(level, pose, cam, vc,
                                fx.x, fx.y, fx.z, 1.2F + 5.8F * p, 0.32F, 36, 0.065D, env * 0.90F, 108, 232, 255);
                        GroundSigilRenderHelper.emitTerrainFittedTexturedHexagram(level, pose, cam, vc,
                                fx.x, fx.y, fx.z, 1.4F + 3.0F * p, 0.06F, spinTime * 1.8F + p * 2.0F, 0.085D, env * 0.85F, 215, 252, 255);
                        renderHelicalPillar(pose, vc, rx, ry + 2.4D, rz, 0.68F, 26.0F, spinTime * 2.2F, 110, 234, 255, (int) (env * 165.0F));
                        renderHelicalPillar(pose, vc, rx, ry + 2.4D, rz, 0.24F, 26.0F, -spinTime * 2.8F, 235, 254, 255, (int) (env * 215.0F));
                        renderRing(pose, vc, rx, ry + 18.0D, rz, 1.5F + 9.5F * p, 0.55F, env * 0.82F, 155, 245, 255);
                    }
                    case INTRO_VORTEX -> {
                        float fade = (1.0F - p) * 0.92F;
                        GroundSigilRenderHelper.emitTerrainFittedTexturedRing(level, pose, cam, vc,
                                fx.x, fx.y, fx.z, fx.radius * p, 0.34F, 36, 0.065D, fade, 110, 232, 255);
                        GroundSigilRenderHelper.emitTerrainFittedTexturedHexagram(level, pose, cam, vc,
                                fx.x, fx.y, fx.z, fx.radius * (0.45F + 0.45F * p), 0.055F, spinTime * 1.4F, 0.085D, fade, 215, 252, 255);
                        renderHelicalPillar(pose, vc, rx, ry, rz, 1.25F, 16.0F, p, 85, 210, 255, (int) (fade * 150.0F));
                        renderHelicalPillar(pose, vc, rx, ry, rz, 0.42F, 16.0F, -p * 1.4F, 225, 252, 255, (int) (fade * 195.0F));
                    }
                    case PHASE2_ASCEND -> renderPhase2Ascend(level, pose, vc, cam, fx.x, fx.y, fx.z, rx, ry, rz, fx.radius, p, spinTime);
                    case SHIELD_DEFLECT -> renderRing(pose, vc, rx, ry, rz, 0.35F + fx.radius * p, 0.22F, (1.0F - p) * 0.95F, 195, 250, 255);
                    case RING_BURST -> {
                        if (fx.groundFitted) {
                            GroundSigilRenderHelper.emitTerrainFittedTexturedRing(level, pose, cam, vc,
                                    fx.x, fx.y, fx.z, fx.radius * p, 0.34F, 36, 0.065D, (1.0F - p) * 0.90F, 125, 236, 255);
                        } else {
                            renderRing(pose, vc, rx, ry, rz, fx.radius * p, 0.34F, (1.0F - p) * 0.90F, 125, 236, 255);
                        }
                    }
                    case SHIELD_BREAK_BURST -> {
                        float fast = Mth.clamp(p * 1.4F, 0.0F, 1.0F);
                        renderRing(pose, vc, rx, ry, rz, fx.radius * fast, 0.28F, (1.0F - fast) * 0.98F, 245, 255, 255);
                        renderRing(pose, vc, rx, ry, rz, fx.radius * 0.85F * p, 0.42F, (1.0F - p) * 0.90F, 95, 225, 255);
                    }
                    case ICICLE_TELEGRAPH -> renderIcicleTelegraph(level, pose, vc, cam, fx.x, fx.y, fx.z, fx.radius, p, spinTime);
                    case SUMMON_CIRCLE -> {
                        float fade = (1.0F - p) * 0.88F;
                        GroundSigilRenderHelper.emitTerrainFittedTexturedRing(level, pose, cam, vc,
                                fx.x, fx.y, fx.z, fx.radius, 0.16F, 36, 0.055D, fade, 78, 206, 255);
                        GroundSigilRenderHelper.emitTerrainFittedTexturedRing(level, pose, cam, vc,
                                fx.x, fx.y, fx.z, fx.radius * (0.48F + 0.32F * Mth.sin(p * Mth.PI)), 0.13F, 32, 0.068D, fade * 0.9F, 215, 252, 255);
                        GroundSigilRenderHelper.emitTerrainFittedTexturedHexagram(level, pose, cam, vc,
                                fx.x, fx.y, fx.z, fx.radius * 0.88F, 0.05F, spinTime, 0.082D, fade, 165, 245, 255);
                    }
                    case DEATH_OVERLOAD -> renderDeathOverload(level, pose, vc, cam, fx.x, fx.y, fx.z, rx, ry, rz, p, spinTime);
                    case LOOT_BEACON -> {
                        float fade = p < 0.15F ? (p / 0.15F) : (1.0F - (p - 0.15F) / 0.85F);
                        renderHelicalPillar(pose, vc, rx, ry, rz, fx.radius, 9.5F, spinTime * 0.65F, 150, 244, 255, (int) (fade * 145.0F));
                        GroundSigilRenderHelper.emitTerrainFittedTexturedRing(level, pose, cam, vc,
                                fx.x, fx.y, fx.z, 0.72F + 0.14F * Mth.sin(spinTime * 4.0F), 0.12F, 28, 0.065D, fade * 0.85F, 220, 254, 255);
                        renderStarCross3D(pose, vc, rx, ry + 0.65D, rz, 0.56F + 0.08F * Mth.sin(spinTime * 5.0F), spinTime * 1.8F, fade);
                    }
                }
            }
        }

        synchronized (SHARDS) {
            for (IceShard s : SHARDS) {
                double dx = s.x - cam.x;
                double dy = s.y - cam.y;
                double dz = s.z - cam.z;
                if (dx * dx + dy * dy + dz * dz < 3.24D) {
                    continue;
                }
                float p = Mth.clamp((s.age + pt) / s.maxAge, 0.0F, 1.0F);
                int a = (int) ((1.0F - p) * 240.0F);
                pose.pushPose();
                pose.translate(dx, dy, dz);
                pose.mulPose(Axis.YP.rotation(s.rot + pt * s.rotSpd));
                pose.mulPose(Axis.XP.rotation(s.rot * 0.7F));
                drawDiamondShard(pose, vc, s.size, s.r, s.g, s.b, a);
                pose.popPose();
            }
        }
        pose.popPose();
        buffers.endBatch(fxType);
    }

    private static void renderIcicleTelegraph(ClientLevel level, PoseStack pose, VertexConsumer vc, Vec3 cam,
                                              double wx, double wy, double wz, float r, float p, float spinTime) {
        // 36 段贴地冰青警戒环 + 内缩高亮环 + 旋转六芒星印记（贴合薄雪与地形起伏）
        float outerAlpha = 0.42F + 0.48F * p;
        GroundSigilRenderHelper.emitTerrainFittedTexturedRing(level, pose, cam, vc, wx, wy, wz, r, 0.12F, 36, 0.055D, outerAlpha, 72, 210, 255);
        GroundSigilRenderHelper.emitTerrainFittedTexturedRing(level, pose, cam, vc, wx, wy, wz, r * Math.max(0.12F, 1.0F - p), 0.14F, 32, 0.068D, 0.92F, 228, 254, 255);
        GroundSigilRenderHelper.emitTerrainFittedTexturedHexagram(level, pose, cam, vc, wx, wy, wz, r * 0.76F, 0.042F, spinTime * 1.6F + p * 1.2F, 0.082D, outerAlpha * 0.85F, 165, 245, 255);
    }

    private static boolean hasEntityFx(int entityId, FxKind kind) {
        for (WorldFx fx : FX_LIST) {
            if (fx.entityId == entityId && fx.kind == kind) {
                return true;
            }
        }
        return false;
    }

    private static void renderPhase2Ascend(ClientLevel level, PoseStack pose, VertexConsumer vc, Vec3 cam,
                                          double wx, double wy, double wz,
                                          double rx, double ry, double rz, float maxR, float p, float spinTime) {
        float fade = p < 0.18F ? (p / 0.18F) : (p > 0.78F ? Mth.clamp((1.0F - p) / 0.22F, 0.0F, 1.0F) : 1.0F);
        GroundSigilRenderHelper.emitTerrainFittedTexturedRing(level, pose, cam, vc, wx, wy, wz, 1.2F + (maxR - 1.2F) * p, 0.28F, 36, 0.065D, fade * 0.90F, 125, 238, 255);
        GroundSigilRenderHelper.emitTerrainFittedTexturedHexagram(level, pose, cam, vc, wx, wy, wz, 1.3F + maxR * 0.62F * p, 0.055F, spinTime * 2.1F, 0.080D, fade * 0.88F, 225, 253, 255);
        GroundSigilRenderHelper.emitTerrainFittedTexturedHexagram(level, pose, cam, vc, wx, wy, wz, 0.9F + maxR * 0.42F * p, 0.042F, -spinTime * 2.8F, 0.095D, fade * 0.75F, 110, 228, 255);
        for (int k = 0; k < 2; k++) {
            float rp = (p * 2.2F + k * 0.5F) % 1.0F;
            renderRing(pose, vc, rx, ry + 0.25D + rp * 3.0D, rz, 2.2F - rp * 0.9F, 0.18F, Mth.sin(rp * Mth.PI) * fade * 0.92F, 200, 250, 255);
        }
        if (p >= 0.52F) {
            float bp = Mth.clamp((p - 0.52F) / 0.28F, 0.0F, 1.0F);
            renderRing(pose, vc, rx, ry + 1.4D, rz, 0.8F + bp * 5.2F, 0.36F, (1.0F - bp) * 0.95F, 240, 255, 255);
        }
    }

    private static void renderDeathOverload(ClientLevel level, PoseStack pose, VertexConsumer vc, Vec3 cam,
                                            double wx, double wy, double wz,
                                            double rx, double ry, double rz, float p, float spinTime) {
        if (p < 0.94F) {
            float up = p / 0.94F;
            float over = p >= 0.80F ? Mth.clamp((p - 0.80F) / 0.14F, 0.0F, 1.0F) : 0.0F;
            float pulse = 0.88F + 0.12F * Mth.sin(spinTime * (6.5F + over * 8.0F));
            float pinch = 1.0F - over * 0.45F;
            // 三层高对比螺旋霜柱（深极青护边 + 电冰青中壳 + 炽白亮核），白天暴雪背景依然高对比通透
            renderHelicalPillar(pose, vc, rx, ry, rz, (1.42F + up * 0.72F) * pinch, 16.0F + up * 8.0F, up * 2.2F, 38, 178, 255, (int) (165 * pulse));
            renderHelicalPillar(pose, vc, rx, ry, rz, (0.95F + up * 0.55F) * pinch, 15.0F + up * 8.0F, up * 3.1F, 135, 240, 255, (int) (210 * pulse));
            renderHelicalPillar(pose, vc, rx, ry, rz, (0.42F + up * 0.20F) * pinch, 14.0F + up * 7.0F, -up * 3.8F, 248, 255, 255, (int) ((240 + over * 15.0F) * pulse));
            for (int k = 0; k < 3; k++) {
                float phase = (up * 3.6F + k / 3.0F) % 1.0F;
                float ringR = Mth.lerp(phase, 2.8F, 0.55F) * pinch;
                double ringY = ry + 0.20D + phase * 4.2D;
                float ringA = Mth.sin(phase * Mth.PI) * 0.96F;
                renderRing(pose, vc, rx, ringY, rz, ringR, 0.22F, ringA, 225, 254, 255);
            }
            GroundSigilRenderHelper.emitTerrainFittedTexturedHexagram(level, pose, cam, vc,
                    wx, wy, wz, (2.7F - up * 0.5F) * (1.0F + over * 0.25F), 0.070F, spinTime * (2.8F + over * 4.5F), 0.075D, 0.96F, 210, 253, 255);
        } else {
            // 第 94% 节点三层最高 9.0 格极冰大爆碎冲击波
            float boom = (p - 0.94F) / 0.06F;
            renderRing(pose, vc, rx, ry + 1.2D, rz, 0.9F + boom * 9.0F, 0.56F, (1.0F - boom) * 0.99F, 248, 255, 255);
            renderRing(pose, vc, rx, ry + 1.1D, rz, 1.2F + boom * 6.8F, 0.68F, (1.0F - boom) * 0.95F, 130, 240, 255);
            renderRing(pose, vc, rx, ry + 1.0D, rz, 1.5F + boom * 4.8F, 0.78F, (1.0F - boom) * 0.90F, 42, 182, 255);
        }
    }

    private static void renderHelicalPillar(PoseStack pose, VertexConsumer vc,
                                            double rx, double ry, double rz,
                                            float baseR, float height, float phase,
                                            int r, int g, int b, int peakAlpha) {
        if (peakAlpha <= 2) {
            return;
        }
        int segs = 16;
        int stacks = 8;
        PoseStack.Pose last = pose.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;

        for (int s = 0; s < stacks; s++) {
            float t0 = s / (float) stacks;
            float t1 = (s + 1) / (float) stacks;
            float y0 = (float) ry + t0 * height;
            float y1 = (float) ry + t1 * height;
            float rad0 = baseR * (1.0F + t0 * 0.28F);
            float rad1 = baseR * (1.0F + t1 * 0.28F);
            // 底部 0.14 区间柔滑渐入，中段过渡细腻无接缝，顶部平滑归零
            float bf0 = Mth.clamp(t0 / 0.14F, 0.0F, 1.0F);
            float bf1 = Mth.clamp(t1 / 0.14F, 0.0F, 1.0F);
            int a0 = (int) (peakAlpha * bf0 * (1.0F - t0) * (1.0F - t0));
            int a1 = (int) (peakAlpha * bf1 * (1.0F - t1) * (1.0F - t1));
            float twist0 = phase * 3.4F + t0 * 1.4F;
            float twist1 = phase * 3.4F + t1 * 1.4F;

            for (int i = 0; i < segs; i++) {
                float ang0 = i * Mth.TWO_PI / segs;
                float ang1 = (i + 1) * Mth.TWO_PI / segs;
                float x00 = (float) rx + Mth.cos(ang0 + twist0) * rad0;
                float z00 = (float) rz + Mth.sin(ang0 + twist0) * rad0;
                float x10 = (float) rx + Mth.cos(ang1 + twist0) * rad0;
                float z10 = (float) rz + Mth.sin(ang1 + twist0) * rad0;
                float x01 = (float) rx + Mth.cos(ang0 + twist1) * rad1;
                float z01 = (float) rz + Mth.sin(ang0 + twist1) * rad1;
                float x11 = (float) rx + Mth.cos(ang1 + twist1) * rad1;
                float z11 = (float) rz + Mth.sin(ang1 + twist1) * rad1;

                // 正反双面绕序绘制，内外视角均清晰
                vc.vertex(m4, x00, y0, z00).color(r, g, b, a0).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
                vc.vertex(m4, x10, y0, z10).color(r, g, b, a0).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
                vc.vertex(m4, x11, y1, z11).color(220, 252, 255, a1).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
                vc.vertex(m4, x01, y1, z01).color(220, 252, 255, a1).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();

                vc.vertex(m4, x10, y0, z10).color(r, g, b, a0).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
                vc.vertex(m4, x00, y0, z00).color(r, g, b, a0).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
                vc.vertex(m4, x01, y1, z01).color(220, 252, 255, a1).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
                vc.vertex(m4, x11, y1, z11).color(220, 252, 255, a1).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            }
        }
    }

    private static void renderStarCross3D(PoseStack pose, VertexConsumer vc,
                                          double rx, double ry, double rz,
                                          float scale, float rotY, float alphaF) {
        int a = (int) (Mth.clamp(alphaF, 0.0F, 1.0F) * 235.0F);
        if (a <= 2) {
            return;
        }
        pose.pushPose();
        pose.translate(rx, ry, rz);
        pose.mulPose(Axis.YP.rotation(rotY));
        PoseStack.Pose last = pose.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;

        float h = scale * 1.15F;
        float w = scale * 0.24F;
        // 纵向主星芒十字两片（正反双面）+ 横向耀光菱片
        for (int p = 0; p < 2; p++) {
            float dx = (p == 0) ? w : 0.0F;
            float dz = (p == 0) ? 0.0F : w;
            vc.vertex(m4, 0, h, 0).color(245, 255, 255, a).uv(0.5F, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, dx, 0, dz).color(140, 240, 255, a).uv(1, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, 0, -h, 0).color(95, 224, 255, a).uv(0.5F, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, -dx, 0, -dz).color(140, 240, 255, a).uv(0, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();

            vc.vertex(m4, 0, h, 0).color(245, 255, 255, a).uv(0.5F, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, -dx, 0, -dz).color(140, 240, 255, a).uv(0, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, 0, -h, 0).color(95, 224, 255, a).uv(0.5F, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, dx, 0, dz).color(140, 240, 255, a).uv(1, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
        }
        float hw = scale * 0.85F;
        float tw = scale * 0.18F;
        for (int p = 0; p < 2; p++) {
            float ax = (p == 0) ? hw : 0.0F;
            float az = (p == 0) ? 0.0F : hw;
            float bx = (p == 0) ? 0.0F : tw;
            float bz = (p == 0) ? tw : 0.0F;
            vc.vertex(m4, ax, 0, az).color(230, 255, 255, a).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, bx, 0, bz).color(155, 244, 255, a).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, -ax, 0, -az).color(230, 255, 255, a).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, -bx, 0, -bz).color(155, 244, 255, a).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();

            vc.vertex(m4, bx, 0, bz).color(155, 244, 255, a).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, ax, 0, az).color(230, 255, 255, a).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, -bx, 0, -bz).color(155, 244, 255, a).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, -ax, 0, -az).color(230, 255, 255, a).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
        }
        pose.popPose();
    }

    private static void renderRing(PoseStack pose, VertexConsumer vc,
                                   double rx, double ry, double rz,
                                   float radius, float width, float alphaF, int r, int g, int b) {
        int a = (int) (Mth.clamp(alphaF, 0.0F, 1.0F) * 255.0F);
        if (a <= 2) {
            return;
        }
        PoseStack.Pose last = pose.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;
        int segs = 36;
        float rIn = Math.max(0.05F, radius - width * 0.5F);
        float rOut = radius + width * 0.5F;
        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs;
            float a1 = (i + 1) * Mth.TWO_PI / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.vertex(m4, (float) rx + c0 * rIn, (float) ry, (float) rz + s0 * rIn).color(r, g, b, a).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, (float) rx + c1 * rIn, (float) ry, (float) rz + s1 * rIn).color(r, g, b, a).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, (float) rx + c1 * rOut, (float) ry, (float) rz + s1 * rOut).color(r, g, b, 0).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, (float) rx + c0 * rOut, (float) ry, (float) rz + s0 * rOut).color(r, g, b, 0).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
        }
    }

    private static void renderHexStar(PoseStack pose, VertexConsumer vc,
                                      double rx, double ry, double rz,
                                      float radius, float halfWidth, float rotRad,
                                      float alphaF, int r, int g, int b) {
        int a = (int) (Mth.clamp(alphaF, 0.0F, 1.0F) * 230.0F);
        if (a <= 2 || radius <= 0.1F) {
            return;
        }
        PoseStack.Pose last = pose.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;

        for (int tri = 0; tri < 2; tri++) {
            float baseAngle = rotRad + tri * (Mth.PI / 3.0F);
            for (int e = 0; e < 3; e++) {
                float a0 = baseAngle + e * (Mth.TWO_PI / 3.0F);
                float a1 = baseAngle + ((e + 1) % 3) * (Mth.TWO_PI / 3.0F);
                float x0 = (float) rx + Mth.cos(a0) * radius;
                float z0 = (float) rz + Mth.sin(a0) * radius;
                float x1 = (float) rx + Mth.cos(a1) * radius;
                float z1 = (float) rz + Mth.sin(a1) * radius;

                float dx = x1 - x0;
                float dz = z1 - z0;
                float len = Mth.sqrt(dx * dx + dz * dz);
                if (len < 1.0E-4F) {
                    continue;
                }
                float nx = -dz / len * halfWidth;
                float nz = dx / len * halfWidth;
                float fy = (float) ry;

                vc.vertex(m4, x0 - nx, fy, z0 - nz).color(r, g, b, a).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
                vc.vertex(m4, x0 + nx, fy, z0 + nz).color(r, g, b, a).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
                vc.vertex(m4, x1 + nx, fy, z1 + nz).color(r, g, b, a).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
                vc.vertex(m4, x1 - nx, fy, z1 - nz).color(r, g, b, a).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            }
        }
    }

    private static void drawDiamondShard(PoseStack pose, VertexConsumer vc, float s, int r, int g, int b, int a) {
        PoseStack.Pose last = pose.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;
        vc.vertex(m4, 0, s * 1.4F, 0).color(240, 255, 255, a).uv(0.5F, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
        vc.vertex(m4, -s * 0.65F, 0, s * 0.65F).color(r, g, b, a).uv(0, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, 1).endVertex();
        vc.vertex(m4, 0, -s * 1.4F, 0).color(40, 145, 220, a).uv(0.5F, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
        vc.vertex(m4, s * 0.65F, 0, -s * 0.65F).color(r, g, b, a).uv(1, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, -1).endVertex();

        vc.vertex(m4, 0, s * 1.4F, 0).color(240, 255, 255, a).uv(0.5F, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
        vc.vertex(m4, s * 0.65F, 0, -s * 0.65F).color(r, g, b, a).uv(1, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, -1).endVertex();
        vc.vertex(m4, 0, -s * 1.4F, 0).color(40, 145, 220, a).uv(0.5F, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
        vc.vertex(m4, -s * 0.65F, 0, s * 0.65F).color(r, g, b, a).uv(0, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, 1).endVertex();
    }

    private static void spawnBurstShards(double x, double y, double z, int count, double speed, float size, int life) {
        synchronized (SHARDS) {
            for (int i = 0; i < count; i++) {
                double ang = (i * 2.39996D) + (clientTicks * 0.1D);
                double elev = ((i % 7) - 2.0D) * 0.18D;
                double sp = speed * (0.55D + (i % 5) * 0.14D);
                boolean whiteShard = (i % 3 == 0);
                SHARDS.add(new IceShard(
                        x, y, z,
                        Math.cos(ang) * sp,
                        Math.abs(elev) + 0.12D,
                        Math.sin(ang) * sp,
                        size * (0.75F + (i % 4) * 0.15F),
                        life + (i % 8),
                        whiteShard ? 235 : 135,
                        whiteShard ? 253 : 238,
                        255
                ));
            }
        }
    }

    private static void spawnFrostParticles(double x, double y, double z, int count, double spreadSpeed) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        for (int i = 0; i < count; i++) {
            double ang = (i * 2.39996D);
            double vx = Math.cos(ang) * spreadSpeed * (0.4D + level.random.nextDouble() * 0.7D);
            double vy = (level.random.nextDouble() - 0.1D) * spreadSpeed;
            double vz = Math.sin(ang) * spreadSpeed * (0.4D + level.random.nextDouble() * 0.7D);
            level.addParticle(ParticleTypes.SNOWFLAKE, x, y, z, vx, vy, vz);
        }
    }

    private static void playFrostSound(double x, double y, double z, String path,
                                       SoundEvent fallback, float volume, float pitch) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        SoundEvent se = BuiltInRegistries.SOUND_EVENT.getOptional(new ResourceLocation("goetyarcana", path))
                .orElse(fallback);
        level.playLocalSound(x, y, z, se, SoundSource.HOSTILE, volume, pitch, false);
    }
}
