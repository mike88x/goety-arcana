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
 * 硫火暴雨聚晶落地 3D 立体火柱世界渲染器（精准对齐 3×3 判定范围，通透三层锥形火幕不挡视野）：
 * <ul>
 *   <li>全部渲染状态显式开启 {@code COLOR_WRITE} + {@code LEQUAL_DEPTH_TEST}，10–20 根火柱重叠不切割；</li>
 *   <li>常态（0）：底径 ~2.8–3.0 格、高 4.2–5.1 格的三层通透赤橙螺旋火柱，地环严丝合缝卡住 3×3 边界；</li>
 *   <li>不洁使徒态（1）：底径 ~3.0 格、高 4.8–5.8 格的暗绯红×焦黑狱火柱，外加反向旋升黑烟火筒。</li>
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
    private static final ResourceLocation CORE_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/infernal_pillar_core.png");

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
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float partial = event.getPartialTick();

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

    private static void renderPillar(PoseStack pose, MultiBufferSource buffers,
                                     ActivePillar p, float ageF) {
        boolean unholy = p.variant == VARIANT_UNHOLY;
        float life = ageF / (float) p.maxAge;

        // 0.25s 拔地冲起，中段持续炽燃，末 25% 收细消散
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

        // 1) 地面裂环严丝合缝卡死 3×3 伤害判定边界（直径约 3 格）
        float ringRadius = (unholy ? 1.62F : 1.54F) * (0.76F + 0.24F * erupt) * (0.48F + 0.52F * fadeOut);
        float ringAlpha = (0.35F + 0.65F * erupt) * fadeOut;
        if (ringAlpha > 0.02F) {
            ResourceLocation ringTex = unholy ? UNHOLY_RING_TEX : RING_TEX;
            pose.pushPose();
            pose.translate(0.0D, 0.035D, 0.0D);
            pose.mulPose(Axis.YP.rotationDegrees(rotBase * 0.6F));
            VertexConsumer ringVc = buffers.getBuffer(InfernalRenderType.translucent(ringTex));
            emitFlatQuad(pose, ringVc, ringRadius, 1.0F, 1.0F, 1.0F, ringAlpha);
            pose.popPose();
        }

        // 2) T0 砸地星芒爆闪（前 5 ticks，收敛缩放防贴脸遮屏）
        if (ageF < 5.5F) {
            float flashT = 1.0F - ageF / 5.5F;
            float flashSize = baseRadius * (0.90F + 0.42F * (1.0F - flashT));
            float fr = 1.00F;
            float fg = unholy ? 0.58F : 0.88F;
            float fb = unholy ? 0.52F : 0.52F;
            VertexConsumer flashVc = buffers.getBuffer(InfernalRenderType.additive(CORE_TEX));
            for (int k = 0; k < 3; k++) {
                pose.pushPose();
                pose.translate(0.0D, 0.35D, 0.0D);
                pose.mulPose(Axis.YP.rotationDegrees(rotBase + k * 60.0F));
                pose.mulPose(Axis.XP.rotationDegrees(28.0F));
                emitUprightQuad(pose, flashVc, flashSize * 0.65F, flashSize * 1.45F,
                        fr, fg, fb, flashT * 0.90F);
                pose.popPose();
            }
        }

        // 3) 三层通透 3D 螺旋火幕（16 边形顺滑外圈从 3×3 边界拔地收拢 + 中层核心火柱，既显范围又不糊怪）
        ResourceLocation flameTex = unholy ? UNHOLY_FLAME_TEX : FLAME_TEX;
        float vScroll = -ageF * (unholy ? 0.085F : 0.072F);
        float uScroll = ageF * 0.018F;

        // 外层 16 边形螺旋火幕筒（通透半透，透过火舌缝隙能看清火中怪物）
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(rotBase));
        VertexConsumer outerVc = buffers.getBuffer(InfernalRenderType.translucent(flameTex));
        emitCylinderCone(pose, outerVc, 16, curRadius, curRadius * 0.40F, curHeight,
                uScroll, vScroll, 1.0F, 1.0F, 1.0F, fadeOut * 0.68F);
        pose.popPose();

        // 不洁使徒态外层反向慢旋暗绯黑烟火筒
        if (unholy) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-rotBase * 0.75F + 24.0F));
            VertexConsumer outerDarkVc = buffers.getBuffer(InfernalRenderType.translucent(UNHOLY_FLAME_TEX));
            emitCylinderCone(pose, outerDarkVc, 12, curRadius * 1.10F, curRadius * 0.48F, curHeight * 0.90F,
                    -uScroll * 1.4F, vScroll * 0.80F, 0.72F, 0.14F, 0.20F, fadeOut * 0.44F);
            pose.popPose();
        }

        // 中层 10 边形核心旋升火柱（稳住 3×3 火柱视觉主体）
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-rotBase * 0.85F + 15.0F));
        VertexConsumer midVc = buffers.getBuffer(InfernalRenderType.translucent(flameTex));
        emitCylinderCone(pose, midVc, 10, curRadius * 0.50F, curRadius * 0.22F, curHeight * 0.94F,
                -uScroll * 1.1F, vScroll * 1.10F, 1.0F, 1.0F, 1.0F, fadeOut * 0.72F);
        pose.popPose();

        // 4) 内层 8 边形高亮炽白/绯白柱芯 + 2 道沿 3×3 外圈旋升的热浪火环
        float cr = 1.00F;
        float cg = unholy ? 0.42F : 0.84F;
        float cb = unholy ? 0.36F : 0.44F;

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-rotBase * 1.3F));
        VertexConsumer coreVc = buffers.getBuffer(InfernalRenderType.additive(CORE_TEX));
        emitCylinderCone(pose, coreVc, 8, curRadius * 0.26F, curRadius * 0.09F, curHeight * 0.86F,
                0.0F, vScroll * 1.25F, cr, cg, cb, fadeOut * 0.86F);
        pose.popPose();

        for (int i = 0; i < 2; i++) {
            float cycle = (ageF * 0.045F + i * 0.5F + p.seed) % 1.0F;
            float ringY = curHeight * (0.14F + 0.72F * cycle);
            float wRadius = curRadius * (0.84F + 0.24F * cycle);
            float wAlpha = (1.0F - cycle) * fadeOut * 0.55F;
            if (wAlpha > 0.02F) {
                pose.pushPose();
                pose.translate(0.0D, ringY, 0.0D);
                pose.mulPose(Axis.YP.rotationDegrees(rotBase * 1.8F + i * 90.0F));
                VertexConsumer waveVc = buffers.getBuffer(InfernalRenderType.additive(ringTex(unholy)));
                emitFlatQuad(pose, waveVc, wRadius, cr, cg, cb, wAlpha);
                pose.popPose();
            }
        }

        pose.popPose();
    }

    private static ResourceLocation ringTex(boolean unholy) {
        return unholy ? UNHOLY_RING_TEX : RING_TEX;
    }

    private static void emitCylinderCone(PoseStack pose, VertexConsumer vc, int segs,
                                         float bottomR, float topR, float height,
                                         float uOff, float vOff,
                                         float r, float g, float b, float alpha) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        int cr = Math.round(r * 255.0F);
        int cg = Math.round(g * 255.0F);
        int cb = Math.round(b * 255.0F);
        int ca = Mth.clamp(Math.round(alpha * 255.0F), 0, 255);
        int caTop = Mth.clamp(Math.round(alpha * 0.65F * 255.0F), 0, 255);

        float vBottom = 1.0F + vOff;
        float vTop = 0.0F + vOff;

        for (int i = 0; i < segs; i++) {
            float a0 = (i / (float) segs) * Mth.TWO_PI;
            float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
            float u0 = (i / (float) segs) + uOff;
            float u1 = ((i + 1) / (float) segs) + uOff;

            float bx0 = Mth.cos(a0) * bottomR;
            float bz0 = Mth.sin(a0) * bottomR;
            float bx1 = Mth.cos(a1) * bottomR;
            float bz1 = Mth.sin(a1) * bottomR;

            float tx0 = Mth.cos(a0) * topR;
            float tz0 = Mth.sin(a0) * topR;
            float tx1 = Mth.cos(a1) * topR;
            float tz1 = Mth.sin(a1) * topR;

            // 外面 + 内面双面绘制，任意角度环视都有饱满火柱体积感
            vertex(vc, m, n, bx0, 0.0F, bz0, u0, vBottom, cr, cg, cb, ca);
            vertex(vc, m, n, bx1, 0.0F, bz1, u1, vBottom, cr, cg, cb, ca);
            vertex(vc, m, n, tx1, height, tz1, u1, vTop, cr, cg, cb, caTop);
            vertex(vc, m, n, tx0, height, tz0, u0, vTop, cr, cg, cb, caTop);

            vertex(vc, m, n, tx0, height, tz0, u0, vTop, cr, cg, cb, caTop);
            vertex(vc, m, n, tx1, height, tz1, u1, vTop, cr, cg, cb, caTop);
            vertex(vc, m, n, bx1, 0.0F, bz1, u1, vBottom, cr, cg, cb, ca);
            vertex(vc, m, n, bx0, 0.0F, bz0, u0, vBottom, cr, cg, cb, ca);
        }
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

    private static void emitUprightQuad(PoseStack pose, VertexConsumer vc, float halfW, float height,
                                        float r, float g, float b, float alpha) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        int cr = Math.round(r * 255.0F);
        int cg = Math.round(g * 255.0F);
        int cb = Math.round(b * 255.0F);
        int ca = Mth.clamp(Math.round(alpha * 255.0F), 0, 255);

        vertex(vc, m, n, -halfW, -0.15F, 0.0F, 0.0F, 1.0F, cr, cg, cb, ca);
        vertex(vc, m, n, halfW, -0.15F, 0.0F, 1.0F, 1.0F, cr, cg, cb, ca);
        vertex(vc, m, n, halfW, height, 0.0F, 1.0F, 0.0F, cr, cg, cb, ca);
        vertex(vc, m, n, -halfW, height, 0.0F, 0.0F, 0.0F, cr, cg, cb, ca);

        vertex(vc, m, n, -halfW, height, 0.0F, 0.0F, 0.0F, cr, cg, cb, ca);
        vertex(vc, m, n, halfW, height, 0.0F, 1.0F, 0.0F, cr, cg, cb, ca);
        vertex(vc, m, n, halfW, -0.15F, 0.0F, 1.0F, 1.0F, cr, cg, cb, ca);
        vertex(vc, m, n, -halfW, -0.15F, 0.0F, 0.0F, 1.0F, cr, cg, cb, ca);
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
                            .setTransparencyState(ADDITIVE_TRANSPARENCY)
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
