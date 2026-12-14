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
 * <p>覆盖：唤雪晶冲天寒柱、破冰开场旋涡、冰盾偏转波纹与破盾碎晶、
 * 天降冰锥地面霜环预警、远距封路冰墙地面裂纹、追踪冰刺、暴雪唤灵双环冰阵、
 * 以及专属死亡过载冰裂光柱与 60 枚飞散冰晶。</p>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class FrostEliteFX {

    private static final ResourceLocation WHITE_TEX =
            new ResourceLocation("minecraft", "textures/misc/white.png");

    public static final class LichClientState {
        public int entityId;
        public int actionId = FrostEliteVisuals.ACTION_NONE;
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
        SHIELD_DEFLECT,
        RING_BURST,
        ICICLE_TELEGRAPH,
        SUMMON_CIRCLE,
        DEATH_OVERLOAD
    }

    private static final class WorldFx {
        final FxKind kind;
        final double x, y, z;
        final float radius;
        final int duration;
        int age = 0;

        WorldFx(FxKind kind, double x, double y, double z, float radius, int duration) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = radius;
            this.duration = Math.max(1, duration);
        }
    }

    private static final class IceShard {
        double x, y, z;
        double vx, vy, vz;
        float size, rot, rotSpd;
        int age = 0;
        final int maxAge;

        IceShard(double x, double y, double z, double vx, double vy, double vz, float size, int maxAge) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.size = size;
            this.maxAge = maxAge;
            this.rot = (float) ((x * 13.0 + z * 7.0) % 6.28);
            this.rotSpd = 0.22F;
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
                            st.actionId = actionId;
                            st.actionTick = actionTick;
                            st.actionDuration = Math.max(1, actionDuration);
                            st.hpRatio = Mth.clamp(hpRatio, 0.0F, 1.0F);
                            st.shieldRatio = Mth.clamp(shieldRatio, 0.0F, 1.0F);
                            st.shieldActive = shieldActive;
                            st.phase2 = phase2;
                            st.ttl = Math.max(st.ttl, ttl);

                            boolean intro = (actionId == FrostEliteVisuals.ACTION_INTRO);
                            boolean dying = (actionId == FrostEliteVisuals.ACTION_DYING);
                            FrostBossBannerHud.updateBanner(entityId, st.hpRatio, st.shieldRatio,
                                    shieldActive, intro, dying, ttl);
                        }),
                (x, y, z) -> Minecraft.getInstance().execute(() -> {
                    synchronized (FX_LIST) {
                        FX_LIST.add(new WorldFx(FxKind.RIME_CALLER_PILLAR, x, y, z, 2.4F, 42));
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
                        FX_LIST.add(new WorldFx(FxKind.SHIELD_DEFLECT, hx, hy, hz, 1.15F, 14));
                    }
                    playFrostSound(hx, hy, hz, "frost.rimecaster_shield_deflect", SoundEvents.AMETHYST_BLOCK_HIT, 0.9F, 1.25F);
                }),
                (entityId, x, y, z) -> Minecraft.getInstance().execute(() -> {
                    synchronized (FX_LIST) {
                        FX_LIST.add(new WorldFx(FxKind.RING_BURST, x, y + 1.0D, z, 4.2F, 22));
                    }
                    spawnBurstShards(x, y + 1.2D, z, 36, 0.36D, 0.20F, 34);
                    playFrostSound(x, y, z, "frost.rimecaster_shield_break", SoundEvents.GLASS_BREAK, 1.35F, 0.82F);
                    spawnFrostParticles(x, y + 1.2D, z, 42, 0.34D);
                }),
                (x, y, z, radius, delayTicks) -> Minecraft.getInstance().execute(() -> {
                    synchronized (FX_LIST) {
                        FX_LIST.add(new WorldFx(FxKind.ICICLE_TELEGRAPH, x, y + 0.04D, z, Math.max(0.9F, radius), Math.max(8, delayTicks)));
                    }
                    playFrostSound(x, y, z, "frost.rimecaster_icicle_cast", SoundEvents.SNOW_BREAK, 0.65F, 1.35F);
                }),
                (x, y, z) -> Minecraft.getInstance().execute(() -> {
                    synchronized (FX_LIST) {
                        FX_LIST.add(new WorldFx(FxKind.RING_BURST, x, y + 0.1D, z, 1.8F, 14));
                    }
                    spawnBurstShards(x, y + 0.25D, z, 10, 0.20D, 0.12F, 18);
                    playFrostSound(x, y, z, "frost.rimecaster_shield_deflect", SoundEvents.GLASS_BREAK, 0.6F, 1.45F);
                }),
                (x, y, z, yawDeg, lifeTicks) -> Minecraft.getInstance().execute(() -> {
                    synchronized (FX_LIST) {
                        FX_LIST.add(new WorldFx(FxKind.RING_BURST, x, y + 0.15D, z, 2.8F, 20));
                    }
                    playFrostSound(x, y, z, "frost.rimecaster_ice_wall", SoundEvents.GLASS_BREAK, 1.15F, 0.72F);
                    spawnFrostParticles(x, y + 0.8D, z, 24, 0.22D);
                }),
                (x, y, z) -> Minecraft.getInstance().execute(() -> {
                    synchronized (FX_LIST) {
                        FX_LIST.add(new WorldFx(FxKind.RING_BURST, x, y + 0.12D, z, 1.6F, 16));
                    }
                    playFrostSound(x, y, z, "frost.rimecaster_spike", SoundEvents.GLASS_BREAK, 0.85F, 1.15F);
                }),
                (x, y, z, radius, durationTicks) -> Minecraft.getInstance().execute(() -> {
                    synchronized (FX_LIST) {
                        FX_LIST.add(new WorldFx(FxKind.SUMMON_CIRCLE, x, y + 0.05D, z, Math.max(1.8F, radius), Math.max(20, durationTicks)));
                    }
                    playFrostSound(x, y, z, "frost.rimecaster_orb", SoundEvents.EVOKER_CAST_SPELL, 1.0F, 1.2F);
                }),
                (entityId, x, y, z) -> Minecraft.getInstance().execute(() -> {
                    synchronized (FX_LIST) {
                        FX_LIST.add(new WorldFx(FxKind.DEATH_OVERLOAD, x, y, z, 3.8F, 65));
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
        if (mc.level == null) {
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

        synchronized (FX_LIST) {
            Iterator<WorldFx> fit = FX_LIST.iterator();
            while (fit.hasNext()) {
                WorldFx fx = fit.next();
                fx.age++;
                if (fx.kind == FxKind.DEATH_OVERLOAD && fx.age == 48) {
                    spawnBurstShards(fx.x, fx.y + 1.2D, fx.z, 60, 0.42D, 0.22F, 44);
                    spawnFrostParticles(fx.x, fx.y + 1.2D, fx.z, 55, 0.36D);
                }
                if (fx.age >= fx.duration) {
                    fit.remove();
                }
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

        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
        float pt = event.getPartialTick();

        pose.pushPose();
        synchronized (FX_LIST) {
            for (WorldFx fx : FX_LIST) {
                float p = Mth.clamp((fx.age + pt) / fx.duration, 0.0F, 1.0F);
                double rx = fx.x - cam.x;
                double ry = fx.y - cam.y;
                double rz = fx.z - cam.z;
                switch (fx.kind) {
                    case RIME_CALLER_PILLAR -> renderSkyPillar(pose, vc, rx, ry, rz, fx.radius, p, 95, 225, 255);
                    case INTRO_VORTEX -> {
                        renderRing(pose, vc, rx, ry + 0.1D, rz, fx.radius * p, 0.38F, (1.0F - p) * 0.85F, 110, 232, 255);
                        renderSkyPillar(pose, vc, rx, ry, rz, 1.6F, p, 70, 195, 255);
                    }
                    case SHIELD_DEFLECT -> renderRing(pose, vc, rx, ry, rz, 0.35F + fx.radius * p, 0.20F, (1.0F - p) * 0.95F, 180, 248, 255);
                    case RING_BURST -> renderRing(pose, vc, rx, ry, rz, fx.radius * p, 0.34F, (1.0F - p) * 0.90F, 125, 236, 255);
                    case ICICLE_TELEGRAPH -> renderIcicleTelegraph(pose, vc, rx, ry, rz, fx.radius, p);
                    case SUMMON_CIRCLE -> {
                        renderRing(pose, vc, rx, ry, rz, fx.radius, 0.18F, (1.0F - p) * 0.8F, 72, 198, 255);
                        renderRing(pose, vc, rx, ry + 0.04D, rz, fx.radius * (0.45F + 0.35F * Mth.sin(p * Mth.PI)), 0.14F, (1.0F - p) * 0.75F, 215, 250, 255);
                    }
                    case DEATH_OVERLOAD -> renderDeathOverload(pose, vc, rx, ry, rz, p);
                }
            }
        }

        synchronized (SHARDS) {
            for (IceShard s : SHARDS) {
                float p = Mth.clamp((s.age + pt) / s.maxAge, 0.0F, 1.0F);
                int a = (int) ((1.0F - p) * 235.0F);
                pose.pushPose();
                pose.translate(s.x - cam.x, s.y - cam.y, s.z - cam.z);
                pose.mulPose(Axis.YP.rotation(s.rot + pt * s.rotSpd));
                pose.mulPose(Axis.XP.rotation(s.rot * 0.7F));
                drawDiamondShard(pose, vc, s.size, 150, 242, 255, a);
                pose.popPose();
            }
        }
        pose.popPose();
        buffers.endBatch(RenderType.entityTranslucent(WHITE_TEX));
    }

    private static void renderIcicleTelegraph(PoseStack pose, VertexConsumer vc,
                                              double rx, double ry, double rz, float r, float p) {
        // 外圈固定锁定警戒圈 + 内圈向中心急剧收缩的高亮霜环
        int alphaOuter = (int) ((0.35F + 0.50F * p) * 255.0F);
        renderRing(pose, vc, rx, ry, rz, r, 0.12F, alphaOuter / 255.0F, 70, 205, 255);
        renderRing(pose, vc, rx, ry + 0.02D, rz, r * Math.max(0.12F, 1.0F - p), 0.14F, 0.90F, 225, 252, 255);
    }

    private static void renderDeathOverload(PoseStack pose, VertexConsumer vc,
                                            double rx, double ry, double rz, float p) {
        if (p < 0.75F) {
            float up = p / 0.75F;
            renderSkyPillar(pose, vc, rx, ry, rz, 0.9F + up * 1.1F, up * 0.85F, 140, 242, 255);
            renderRing(pose, vc, rx, ry + 0.1D + up * 1.4D, rz, 1.8F - up * 0.8F, 0.22F, 0.85F, 220, 252, 255);
        } else {
            float boom = (p - 0.75F) / 0.25F;
            renderRing(pose, vc, rx, ry + 1.0D, rz, 0.8F + boom * 5.2F, 0.45F, (1.0F - boom) * 0.95F, 185, 248, 255);
        }
    }

    private static void renderSkyPillar(PoseStack pose, VertexConsumer vc,
                                        double rx, double ry, double rz,
                                        float baseR, float p, int r, int g, int b) {
        float radius = baseR * (1.0F - p * 0.35F);
        float height = 18.0F + p * 12.0F;
        int alpha = (int) (Math.sin(p * Math.PI) * 165.0F);
        if (alpha <= 2) {
            return;
        }
        PoseStack.Pose last = pose.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;
        int segs = 10;
        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs + p * 2.5F;
            float a1 = (i + 1) * Mth.TWO_PI / segs + p * 2.5F;
            float x0 = (float) rx + Mth.cos(a0) * radius;
            float z0 = (float) rz + Mth.sin(a0) * radius;
            float x1 = (float) rx + Mth.cos(a1) * radius;
            float z1 = (float) rz + Mth.sin(a1) * radius;
            vc.vertex(m4, x0, (float) ry, z0).color(r, g, b, alpha).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, x1, (float) ry, z1).color(r, g, b, alpha).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, x1, (float) ry + height, z1).color(235, 252, 255, 0).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, x0, (float) ry + height, z0).color(235, 252, 255, 0).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
        }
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
        int segs = 24;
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

    private static void drawDiamondShard(PoseStack pose, VertexConsumer vc, float s, int r, int g, int b, int a) {
        PoseStack.Pose last = pose.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;
        vc.vertex(m4, 0, s * 1.4F, 0).color(240, 255, 255, a).uv(0.5F, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
        vc.vertex(m4, -s * 0.65F, 0, s * 0.65F).color(r, g, b, a).uv(0, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, 1).endVertex();
        vc.vertex(m4, 0, -s * 1.4F, 0).color(40, 145, 220, a).uv(0.5F, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
        vc.vertex(m4, s * 0.65F, 0, -s * 0.65F).color(r, g, b, a).uv(1, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, -1).endVertex();
    }

    private static void spawnBurstShards(double x, double y, double z, int count, double speed, float size, int life) {
        synchronized (SHARDS) {
            for (int i = 0; i < count; i++) {
                double ang = (i * 2.39996D) + (clientTicks * 0.1D);
                double elev = ((i % 7) - 2.0D) * 0.18D;
                double sp = speed * (0.55D + (i % 5) * 0.14D);
                SHARDS.add(new IceShard(
                        x, y, z,
                        Math.cos(ang) * sp,
                        Math.abs(elev) + 0.12D,
                        Math.sin(ang) * sp,
                        size * (0.75F + (i % 4) * 0.15F),
                        life + (i % 8)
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
