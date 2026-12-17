package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.combat.InfernalVisuals;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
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
 * 硫火暴雨聚晶落地 3D 摇曳火焰龙卷世界渲染器（v2 实机精修版）：
 * <ul>
 *   <li>5 段纵向曲面 + 顶部顶点 Alpha 严格归零，彻底消灭平头交通锥切口；</li>
 *   <li>底部柔和炙热内涡取代过曝白灯管，保持 3×3 真实伤害地环且通透看清怪物；</li>
 *   <li>全部渲染状态显式开启 {@code COLOR_WRITE} + {@code LEQUAL_DEPTH_TEST}，10–20 根叠放零切割。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class InfernalPillarFX {

    public static final int VARIANT_NORMAL = InfernalVisuals.VARIANT_NORMAL;
    public static final int VARIANT_UNHOLY = InfernalVisuals.VARIANT_UNHOLY;

    private static final ResourceLocation FLAME_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/infernal_pillar_flame.png");
    private static final ResourceLocation RING_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/infernal_pillar_ring.png");
    private static final ResourceLocation UNHOLY_FLAME_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/unholy_pillar_flame.png");
    private static final ResourceLocation UNHOLY_RING_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/unholy_pillar_ring.png");

    private static final int FULL_LIGHT = 0xF000F0;
    private static final int MAX_CONCURRENT = 64;
    private static final List<ActivePillar> ACTIVE = new ArrayList<>();

    private InfernalPillarFX() {
    }

    /** 在客户端世界坐标 (x, y, z) 生成一根 3D 立体火柱。 */
    public static void spawn(double x, double y, double z, int variant, int durationTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        int clampedVariant = variant == VARIANT_UNHOLY ? VARIANT_UNHOLY : VARIANT_NORMAL;
        int maxAge = Math.max(20, Math.min(200, durationTicks));
        long bits = Double.doubleToRawLongBits(x * 37.0 + z * 19.0 + y * 11.0);
        float seed = Math.abs((float) (bits % 1000L)) / 1000.0F;

        synchronized (ACTIVE) {
            if (ACTIVE.size() >= MAX_CONCURRENT) {
                ACTIVE.remove(0);
            }
            ACTIVE.add(new ActivePillar(x, y, z, clampedVariant, maxAge, seed));
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            synchronized (ACTIVE) {
                ACTIVE.clear();
            }
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        synchronized (ACTIVE) {
            Iterator<ActivePillar> it = ACTIVE.iterator();
            while (it.hasNext()) {
                ActivePillar p = it.next();
                if (++p.age >= p.maxAge) {
                    it.remove();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        List<ActivePillar> snapshot;
        synchronized (ACTIVE) {
            if (ACTIVE.isEmpty()) {
                return;
            }
            snapshot = new ArrayList<>(ACTIVE);
        }

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float partial = event.getPartialTick();

        // 先在未平移 pose 上绘制所有贴地熔岩环（避免双重相机偏移）
        for (ActivePillar p : snapshot) {
            float ageF = p.age + partial;
            if (ageF >= p.maxAge) {
                continue;
            }
            renderPillarGroundRings(level, pose, cam, buffers, p, ageF);
        }

        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);

        for (ActivePillar p : snapshot) {
            float ageF = p.age + partial;
            if (ageF >= p.maxAge) {
                continue;
            }
            renderPillar(pose, buffers, p, ageF);
        }

        pose.popPose();
        buffers.endBatch();
    }

    private static void renderPillarGroundRings(ClientLevel level, PoseStack pose, Vec3 cam,
                                                MultiBufferSource buffers, ActivePillar p, float ageF) {
        boolean unholy = p.variant == VARIANT_UNHOLY;
        float life = ageF / (float) p.maxAge;
        float erupt = smoothstep(0.0F, 5.0F, ageF);
        float fadeOut = 1.0F - smoothstep(0.74F, 1.0F, life);
        float baseRadius = unholy ? (1.44F + 0.10F * p.seed) : (1.35F + 0.10F * p.seed);
        float rotBase = p.seed * 360.0F + ageF * (unholy ? 4.8F : 3.6F);
        ResourceLocation ringTex = unholy ? UNHOLY_RING_TEX : RING_TEX;

        // 1) 地面熔岩 / 暗绯锯齿裂环（精确贴齐 3×3 边界且贴合薄雪与缓坡）
        float ringRadius = (unholy ? 1.62F : 1.54F) * (0.76F + 0.24F * erupt) * (0.48F + 0.52F * fadeOut);
        float ringAlpha = (0.35F + 0.65F * erupt) * fadeOut;
        if (ringAlpha > 0.02F) {
            GroundSigilRenderHelper.emitTerrainFittedDisc(level, pose, cam,
                    buffers.getBuffer(InfernalRenderType.translucent(ringTex)),
                    p.x, p.y, p.z, ringRadius, rotBase * 0.6F * Mth.DEG_TO_RAD, 0.055D,
                    1.0F, 1.0F, 1.0F, ringAlpha);
        }

        // 2) T0 贴地低矮冲击扩张环
        if (ageF < 6.0F) {
            float flashT = 1.0F - ageF / 6.0F;
            float blastR = baseRadius * (0.75F + 0.85F * (1.0F - flashT));
            GroundSigilRenderHelper.emitTerrainFittedDisc(level, pose, cam,
                    buffers.getBuffer(InfernalRenderType.translucent(ringTex)),
                    p.x, p.y, p.z, blastR, -rotBase * 1.4F * Mth.DEG_TO_RAD, 0.078D,
                    1.0F, unholy ? 0.50F : 0.78F, unholy ? 0.45F : 0.40F, flashT * 0.42F);
        }
    }

    private static void renderPillar(PoseStack pose, MultiBufferSource buffers,
                                     ActivePillar p, float ageF) {
        boolean unholy = p.variant == VARIANT_UNHOLY;
        float life = ageF / (float) p.maxAge;

        // 0.25s 拔地冲起，中段持续摇曳炽燃，末 26% 柔和收束消散
        float erupt = smoothstep(0.0F, 5.0F, ageF);
        float fadeOut = 1.0F - smoothstep(0.74F, 1.0F, life);
        float pulse = 0.92F + 0.08F * Mth.sin(ageF * 0.42F + p.seed * Mth.TWO_PI);

        float baseHeight = unholy ? (4.80F + 1.00F * p.seed) : (4.20F + 0.90F * p.seed);
        float baseRadius = unholy ? (1.44F + 0.10F * p.seed) : (1.35F + 0.10F * p.seed);
        float curHeight = baseHeight * (0.25F + 0.75F * erupt) * (0.35F + 0.65F * fadeOut);
        float curRadius = baseRadius * (0.90F + 0.10F * pulse) * (0.32F + 0.68F * fadeOut);
        float rotBase = p.seed * 360.0F + ageF * (unholy ? 4.8F : 3.6F);

        pose.pushPose();
        pose.translate(p.x, p.y, p.z);

        // 3) 5 段摇曳火焰龙卷曲面（顶端 Alpha=0 柔和消散，彻底消灭平头切口）
        ResourceLocation ringTex = unholy ? UNHOLY_RING_TEX : RING_TEX;
        ResourceLocation flameTex = unholy ? UNHOLY_FLAME_TEX : FLAME_TEX;
        float vScroll = ageF * (unholy ? 0.088F : 0.075F);
        float uScroll = ageF * 0.018F;
        float swayPhase = ageF * 0.18F + p.seed * Mth.TWO_PI;

        // 外层 16 边形摇曳螺旋火幕
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(rotBase));
        VertexConsumer outerVc = buffers.getBuffer(InfernalRenderType.translucent(flameTex));
        emitTaperedFlameVortex(pose, outerVc, 16, 5, curRadius, curRadius * 0.42F, curHeight,
                curRadius * 0.14F, swayPhase, uScroll, vScroll,
                1.0F, 1.0F, 1.0F, fadeOut * 0.72F, 0.42F);
        pose.popPose();

        // 不洁使徒态追加一层反向慢旋暗绯黑烟外筒
        if (unholy) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-rotBase * 0.75F + 24.0F));
            VertexConsumer outerDarkVc = buffers.getBuffer(InfernalRenderType.translucent(UNHOLY_FLAME_TEX));
            emitTaperedFlameVortex(pose, outerDarkVc, 12, 5, curRadius * 1.12F, curRadius * 0.50F, curHeight * 0.90F,
                    curRadius * 0.12F, -swayPhase * 0.8F, -uScroll * 1.4F, vScroll * 0.80F,
                    0.48F, 0.08F, 0.12F, fadeOut * 0.44F, 0.40F);
            pose.popPose();
        }

        // 中层 12 边形反向摇曳火舌柱
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-rotBase * 0.85F + 15.0F));
        VertexConsumer midVc = buffers.getBuffer(InfernalRenderType.translucent(flameTex));
        emitTaperedFlameVortex(pose, midVc, 12, 5, curRadius * 0.54F, curRadius * 0.24F, curHeight * 0.88F,
                curRadius * 0.09F, swayPhase + 1.6F, -uScroll * 1.1F, vScroll * 1.12F,
                1.0F, 1.0F, 1.0F, fadeOut * 0.64F, 0.38F);
        pose.popPose();

        // 4) 内层底部柔和炙热内涡（使用火焰纹理+低透加法+暖金/深绯染色，彻底告别死白灯管）
        float cr = unholy ? 0.88F : 0.95F;
        float cg = unholy ? 0.14F : 0.46F;
        float cb = unholy ? 0.18F : 0.10F;

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(rotBase * 1.25F));
        VertexConsumer coreVc = buffers.getBuffer(InfernalRenderType.additive(flameTex));
        emitTaperedFlameVortex(pose, coreVc, 8, 5, curRadius * 0.22F, curRadius * 0.05F, curHeight * 0.56F,
                curRadius * 0.05F, swayPhase * 1.3F, uScroll * 1.5F, vScroll * 1.30F,
                cr, cg, cb, fadeOut * 0.36F, 0.20F);
        pose.popPose();

        // 5) 两道沿 3×3 外圈盘升的柔和热浪环（改用 translucent，不再叠成过曝白环）
        float ringTintR = unholy ? 0.92F : 1.00F;
        float ringTintG = unholy ? 0.28F : 0.68F;
        float ringTintB = unholy ? 0.28F : 0.24F;
        for (int i = 0; i < 2; i++) {
            float cycle = (ageF * 0.045F + i * 0.5F + p.seed) % 1.0F;
            float ringY = curHeight * (0.12F + 0.66F * cycle);
            float wRadius = curRadius * (0.84F + 0.20F * cycle);
            float wAlpha = (1.0F - cycle) * fadeOut * 0.42F;
            if (wAlpha > 0.02F) {
                pose.pushPose();
                pose.translate(0.0D, ringY, 0.0D);
                pose.mulPose(Axis.YP.rotationDegrees(rotBase * 1.8F + i * 90.0F));
                VertexConsumer waveVc = buffers.getBuffer(InfernalRenderType.translucent(ringTex));
                emitFlatQuad(pose, waveVc, wRadius, ringTintR, ringTintG, ringTintB, wAlpha);
                pose.popPose();
            }
        }

        pose.popPose();
    }

    /**
     * 多段摇曳收尖火龙卷网格：
     * <ul>
     *   <li>沿高度分为 {@code rings} 段，带轻微自然鼓腹收尖与水平 S 型火舌摇曳；</li>
     *   <li>根部柔化 {@code 0.75}，顶部从 {@code topFadeStart} 至 {@code 1.0} 强制归零 {@code 0.0}，杜绝平头切口。</li>
     * </ul>
     */
    private static void emitTaperedFlameVortex(PoseStack pose, VertexConsumer vc, int segs, int rings,
                                               float bottomR, float topR, float height,
                                               float swayAmp, float swayPhase,
                                               float uOff, float vOff,
                                               float r, float g, float b,
                                               float alpha, float topFadeStart) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        int cr = Math.round(r * 255.0F);
        int cg = Math.round(g * 255.0F);
        int cb = Math.round(b * 255.0F);

        for (int ring = 0; ring < rings; ring++) {
            float t0 = ring / (float) rings;
            float t1 = (ring + 1) / (float) rings;

            float y0 = height * t0;
            float y1 = height * t1;

            // 自然轻微鼓腹收拢曲线
            float rad0 = Mth.lerp((float) Math.pow(t0, 0.85D), bottomR, topR)
                    * (1.0F + 0.08F * Mth.sin(t0 * Mth.PI));
            float rad1 = Mth.lerp((float) Math.pow(t1, 0.85D), bottomR, topR)
                    * (1.0F + 0.08F * Mth.sin(t1 * Mth.PI));

            // 高度越高摇曳越明显，基座稳稳锚在地面
            float ox0 = Mth.sin(swayPhase + t0 * 4.2F) * swayAmp * t0;
            float oz0 = Mth.cos(swayPhase * 0.85F + t0 * 3.8F) * swayAmp * t0;
            float ox1 = Mth.sin(swayPhase + t1 * 4.2F) * swayAmp * t1;
            float oz1 = Mth.cos(swayPhase * 0.85F + t1 * 3.8F) * swayAmp * t1;

            float a0 = alpha * ringAlphaFactor(t0, topFadeStart);
            float a1 = alpha * ringAlphaFactor(t1, topFadeStart);
            int ca0 = Mth.clamp(Math.round(a0 * 255.0F), 0, 255);
            int ca1 = Mth.clamp(Math.round(a1 * 255.0F), 0, 255);

            float v0 = 1.0F - t0 + vOff;
            float v1 = 1.0F - t1 + vOff;

            for (int i = 0; i < segs; i++) {
                float ang0 = (i / (float) segs) * Mth.TWO_PI;
                float ang1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
                float u0 = (i / (float) segs) + uOff;
                float u1 = ((i + 1) / (float) segs) + uOff;

                float bx0 = ox0 + Mth.cos(ang0) * rad0;
                float bz0 = oz0 + Mth.sin(ang0) * rad0;
                float bx1 = ox0 + Mth.cos(ang1) * rad0;
                float bz1 = oz0 + Mth.sin(ang1) * rad0;

                float tx0 = ox1 + Mth.cos(ang0) * rad1;
                float tz0 = oz1 + Mth.sin(ang0) * rad1;
                float tx1 = ox1 + Mth.cos(ang1) * rad1;
                float tz1 = oz1 + Mth.sin(ang1) * rad1;

                // 双面绘制保证任意环视与内视角度都饱满连贯
                vertex(vc, m, n, bx0, y0, bz0, u0, v0, cr, cg, cb, ca0);
                vertex(vc, m, n, bx1, y0, bz1, u1, v0, cr, cg, cb, ca0);
                vertex(vc, m, n, tx1, y1, tz1, u1, v1, cr, cg, cb, ca1);
                vertex(vc, m, n, tx0, y1, tz0, u0, v1, cr, cg, cb, ca1);

                vertex(vc, m, n, tx0, y1, tz0, u0, v1, cr, cg, cb, ca1);
                vertex(vc, m, n, tx1, y1, tz1, u1, v1, cr, cg, cb, ca1);
                vertex(vc, m, n, bx1, y0, bz1, u1, v0, cr, cg, cb, ca0);
                vertex(vc, m, n, bx0, y0, bz0, u0, v0, cr, cg, cb, ca0);
            }
        }
    }

    private static float ringAlphaFactor(float t, float topFadeStart) {
        if (t <= 0.001F) {
            return 0.75F;
        }
        if (t < 0.20F) {
            return Mth.lerp(t / 0.20F, 0.75F, 1.0F);
        }
        if (t <= topFadeStart) {
            return 1.0F;
        }
        if (t >= 0.999F) {
            return 0.0F;
        }
        return 1.0F - smoothstep(topFadeStart, 1.0F, t);
    }

    private static void emitFlatQuad(PoseStack pose, VertexConsumer vc, float radius,
                                     float r, float g, float b, float alpha) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        int cr = Math.round(r * 255.0F);
        int cg = Math.round(g * 255.0F);
        int cb = Math.round(b * 255.0F);
        int ca = Mth.clamp(Math.round(alpha * 255.0F), 0, 255);

        vertex(vc, m, n, -radius, 0.0F, radius, 0.0F, 1.0F, cr, cg, cb, ca);
        vertex(vc, m, n, radius, 0.0F, radius, 1.0F, 1.0F, cr, cg, cb, ca);
        vertex(vc, m, n, radius, 0.0F, -radius, 1.0F, 0.0F, cr, cg, cb, ca);
        vertex(vc, m, n, -radius, 0.0F, -radius, 0.0F, 0.0F, cr, cg, cb, ca);

        vertex(vc, m, n, -radius, 0.0F, -radius, 0.0F, 0.0F, cr, cg, cb, ca);
        vertex(vc, m, n, radius, 0.0F, -radius, 1.0F, 0.0F, cr, cg, cb, ca);
        vertex(vc, m, n, radius, 0.0F, radius, 1.0F, 1.0F, cr, cg, cb, ca);
        vertex(vc, m, n, -radius, 0.0F, radius, 0.0F, 1.0F, cr, cg, cb, ca);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Matrix3f n,
                               float x, float y, float z, float u, float v,
                               int r, int g, int b, int a) {
        vc.vertex(m, x, y, z)
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(FULL_LIGHT)
                .normal(n, 0.0F, 1.0F, 0.0F)
                .endVertex();
    }

    private static float smoothstep(float e0, float e1, float x) {
        float t = Mth.clamp((x - e0) / (e1 - e0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    /**
     * 仅写颜色、不写深度（COLOR_WRITE + LEQUAL_DEPTH_TEST）的自定义 RenderType，确保多柱叠放不互相切洞。
     */
    private static final class InfernalRenderType extends RenderType {

        private static final Map<ResourceLocation, RenderType> ADDITIVE_CACHE = new ConcurrentHashMap<>();
        private static final Map<ResourceLocation, RenderType> TRANSLUCENT_CACHE = new ConcurrentHashMap<>();

        private InfernalRenderType(String name, VertexFormat format, VertexFormat.Mode mode,
                                   int bufferSize, boolean affectsCrumbling, boolean sortOnUpload,
                                   Runnable setupState, Runnable clearState) {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
        }

        private static RenderType additive(ResourceLocation texture) {
            return ADDITIVE_CACHE.computeIfAbsent(texture, tex -> RenderType.create(
                    "goetyarcana_infernal_add_" + tex.getPath(),
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                            .setTextureState(new TextureStateShard(tex, false, false))
                            .setTransparencyState(LIGHTNING_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            ));
        }

        private static RenderType translucent(ResourceLocation texture) {
            return TRANSLUCENT_CACHE.computeIfAbsent(texture, tex -> RenderType.create(
                    "goetyarcana_infernal_trans_" + tex.getPath(),
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                            .setTextureState(new TextureStateShard(tex, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            ));
        }
    }

    private static final class ActivePillar {
        final double x;
        final double y;
        final double z;
        final int variant;
        final int maxAge;
        final float seed;
        int age;

        private ActivePillar(double x, double y, double z, int variant, int maxAge, float seed) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.variant = variant;
            this.maxAge = maxAge;
            this.seed = seed;
        }
    }
}
