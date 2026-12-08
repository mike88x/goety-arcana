package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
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
 * 虚空镰刀处决「3D 月牙刀光网格 + 空间斩裂线」纯原生客户端参考实现（零第三方库、零 Mixin）：
 * <ul>
 *   <li>月牙网格按 {@code u ∈ [0,1]} 双端收尖并做首尾 Alpha 归零，彻底消除平切方形紫色塑料条感；</li>
 *   <li>外刃采用「黑紫速度拉丝主体 + 炽白紫电高光边」双层贴图叠放，白天晴天/红沙背景依旧锋利；</li>
 *   <li>空间斩裂线采用暗芯吞光黑缝 + 十字交叉立体撕裂面片，杜绝目标胸口实心白糊块；</li>
 *   <li>全管线显式采用 {@code COLOR_WRITE} + {@code LEQUAL_DEPTH_TEST}，零深度缓冲遮挡切割。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class ExecutionSlash3DFX {

    public static final ResourceLocation TEX_SLASH_BODY =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/exec_slash_body.png");
    public static final ResourceLocation TEX_SLASH_EDGE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/exec_slash_edge.png");
    public static final ResourceLocation TEX_SLASH_RIFT =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/exec_slash_rift.png");
    public static final ResourceLocation TEX_SIGIL_RING =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/exec_sigil_ring.png");

    private static final int FULL_LIGHT = 0xF000F0;
    private static final int TOTAL_TICKS = 16;
    private static final int MAX_CONCURRENT = 24;
    private static final List<ActiveSlash> ACTIVE = new ArrayList<>();

    private ExecutionSlash3DFX() {
    }

    /**
     * 在目标位置播放完整 16 tick（0.8s）处决 3D 刀光 + 空间斩裂演出。
     *
     * @param x            目标 X 坐标
     * @param y            目标脚底 Y 坐标
     * @param z            目标 Z 坐标
     * @param targetHeight 目标碰撞箱高度（用于自适配半径与裂隙长度）
     * @param slashYawDeg  斩击面向角（通常传面对相机或施法者的水平朝向）
     */
    public static void spawn(double x, double y, double z, float targetHeight, float slashYawDeg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        float h = Math.max(1.1F, Math.min(4.5F, targetHeight));
        long bits = Double.doubleToRawLongBits(x * 19.0 + z * 37.0 + y * 11.0);
        float rollJitter = ((Math.abs(bits % 200L) / 200.0F) - 0.5F) * 14.0F;

        synchronized (ACTIVE) {
            if (ACTIVE.size() >= MAX_CONCURRENT) {
                ACTIVE.remove(0);
            }
            ACTIVE.add(new ActiveSlash(x, y, z, h, slashYawDeg, 32.0F + rollJitter));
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
            Iterator<ActiveSlash> it = ACTIVE.iterator();
            while (it.hasNext()) {
                ActiveSlash s = it.next();
                if (++s.age >= TOTAL_TICKS) {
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
        List<ActiveSlash> snapshot;
        synchronized (ACTIVE) {
            if (ACTIVE.isEmpty()) {
                return;
            }
            snapshot = new ArrayList<>(ACTIVE);
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Vec3 camPos = event.getCamera().getPosition();
        float partialTick = event.getPartialTick();

        for (ActiveSlash slash : snapshot) {
            renderSlashSequence(poseStack, buffers, camPos, slash, partialTick);
        }
        buffers.endBatch();
    }

    private static void renderSlashSequence(PoseStack poseStack, MultiBufferSource buffers,
                                            Vec3 camPos, ActiveSlash s, float partialTick) {
        float ageF = Mth.clamp(s.age + partialTick, 0.0F, (float) TOTAL_TICKS);

        poseStack.pushPose();
        poseStack.translate(s.x - camPos.x, s.y - camPos.y, s.z - camPos.z);

        // 1. 脚下处决星渊锁定环（T0..T4 收束锁定 -> T5..T11 随爆斩外扩淡出）
        if (ageF < 11.5F) {
            float sigilR;
            float sigilAlpha;
            if (ageF < 4.5F) {
                float t = ageF / 4.5F;
                float ease = 1.0F - (1.0F - t) * (1.0F - t);
                sigilR = Mth.lerp(ease, 1.85F, 0.92F) * (s.height * 0.55F);
                sigilAlpha = Mth.clamp(t * 1.4F, 0.0F, 0.88F);
            } else {
                float t = (ageF - 4.5F) / 7.0F;
                float ease = 1.0F - (1.0F - t) * (1.0F - t);
                sigilR = Mth.lerp(ease, 0.92F, 2.25F) * (s.height * 0.55F);
                sigilAlpha = Math.max(0.0F, 0.88F * (1.0F - t));
            }
            renderGroundSigil(poseStack, buffers.getBuffer(AbyssalSlashRenderType.translucent(TEX_SIGIL_RING)),
                    0.04F, sigilR, ageF * 0.14F, 0.85F, 0.62F, 1.0F, sigilAlpha);
        }

        // 斜劈空间坐标系（对齐目标胸口中心）
        float midY = s.height * 0.54F;
        poseStack.pushPose();
        poseStack.translate(0.0F, midY, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-s.yawDeg));
        poseStack.mulPose(Axis.ZP.rotationDegrees(s.rollDeg));
        poseStack.mulPose(Axis.XP.rotationDegrees(18.0F));

        // 2. 3D 月牙收尖刀光主体 + 外刃炽白高光（T2.5 .. T10.5）
        if (ageF >= 2.5F && ageF <= 10.5F) {
            float u = (ageF - 2.5F) / 8.0F;
            float slashEase = 1.0F - (float) Math.pow(1.0D - Math.min(1.0D, u * 1.65D), 3.0D);
            float fade = u < 0.25F ? (u / 0.25F) : Math.max(0.0F, 1.0F - (u - 0.25F) / 0.75F);

            float headDeg = Mth.lerp(slashEase, -110.0F, 130.0F);
            float sweepSpanDeg = Mth.lerp(fade, 105.0F, 185.0F);
            float tailDeg = headDeg - sweepSpanDeg;

            float outerR = Math.max(1.75F, s.height * 1.02F) + slashEase * 0.35F;
            float maxW = (0.78F + 0.32F * fade) * Mth.clamp(s.height * 0.55F, 0.85F, 1.55F);

            renderCrescentSlashMesh(
                    poseStack,
                    buffers.getBuffer(AbyssalSlashRenderType.translucent(TEX_SLASH_BODY)),
                    outerR, maxW,
                    tailDeg * Mth.DEG_TO_RAD, headDeg * Mth.DEG_TO_RAD,
                    0.96F, 0.86F, 1.0F, fade * 0.95F
            );
            renderCrescentSlashMesh(
                    poseStack,
                    buffers.getBuffer(AbyssalSlashRenderType.additive(TEX_SLASH_EDGE)),
                    outerR + 0.03F, maxW * 0.92F,
                    tailDeg * Mth.DEG_TO_RAD, headDeg * Mth.DEG_TO_RAD,
                    1.0F, 0.92F, 1.0F, fade * 0.92F
            );
        }

        // 3. 暗芯空间斩裂线（T4.8 斩中瞬拉开 -> T8..T16 极速缩合消失，无任何实心白块）
        if (ageF >= 4.8F) {
            float rt = (ageF - 4.8F) / (TOTAL_TICKS - 4.8F);
            float lenScale;
            float thickScale;
            float riftAlpha;
            if (rt < 0.24F) {
                float k = rt / 0.24F;
                float ease = 1.0F - (1.0F - k) * (1.0F - k);
                lenScale = Mth.lerp(ease, 0.35F, 1.0F);
                thickScale = Mth.lerp(ease, 0.25F, 1.0F);
                riftAlpha = 0.98F;
            } else {
                float k = (rt - 0.24F) / 0.76F;
                lenScale = Mth.lerp(k, 1.0F, 0.62F);
                thickScale = Math.max(0.0F, 1.0F - k * k);
                riftAlpha = Math.max(0.0F, 1.0F - k * 1.10F);
            }

            if (riftAlpha > 0.02F && thickScale > 0.02F) {
                float riftLen = Math.max(3.2F, s.height * 1.75F) * lenScale;
                float riftHalfW = (0.34F * Math.max(1.0F, s.height * 0.55F)) * thickScale;
                renderSpatialRift(poseStack, buffers.getBuffer(AbyssalSlashRenderType.translucent(TEX_SLASH_RIFT)),
                        riftLen, riftHalfW, riftAlpha);
            }
        }

        poseStack.popPose();
        poseStack.popPose();
    }

    /**
     * 可直接拷贝复用的「28 段 3D 月牙收尖刀光网格」渲染方法：
     * <ul>
     *   <li>沿 {@code u ∈ [0,1]} 使用 {@code pow(u,0.55) * pow(1-u,0.35)} 收尖曲线，尾迹细长、刀尖锐利归零；</li>
     *   <li>内缘与外刃略微上下错位，形成立体倾角刀脊，侧视也不扁平；</li>
     *   <li>首尾顶点 Alpha 严格为 0，杜绝平切方形断口。</li>
     * </ul>
     */
    public static void renderCrescentSlashMesh(PoseStack poseStack, VertexConsumer vc,
                                               float outerRadius, float maxWidth,
                                               float tailAngleRad, float headAngleRad,
                                               float r, float g, float b, float alpha) {
        if (alpha <= 0.01F || outerRadius <= 0.1F || maxWidth <= 0.02F) {
            return;
        }
        final int segments = 28;
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();
        int ri = toByte(r);
        int gi = toByte(g);
        int bi = toByte(b);

        for (int i = 0; i < segments; i++) {
            float u0 = (float) i / segments;
            float u1 = (float) (i + 1) / segments;

            float a0 = Mth.lerp(u0, tailAngleRad, headAngleRad);
            float a1 = Mth.lerp(u1, tailAngleRad, headAngleRad);

            float taper0 = crescentWidthFactor(u0);
            float taper1 = crescentWidthFactor(u1);
            float w0 = maxWidth * taper0;
            float w1 = maxWidth * taper1;

            float rOut0 = outerRadius;
            float rOut1 = outerRadius;
            float rIn0 = Math.max(0.08F, outerRadius - w0);
            float rIn1 = Math.max(0.08F, outerRadius - w1);

            // 微立体刃脊高度：外刃略抬高、内尾略下沉，形成立体挥砍弧面
            float yLift0 = w0 * 0.08F;
            float yLift1 = w1 * 0.08F;

            int ai0 = (i == 0) ? 0 : toByte(alpha * crescentAlphaFactor(u0));
            int ai1 = (i + 1 == segments) ? 0 : toByte(alpha * crescentAlphaFactor(u1));

            float c0 = Mth.cos(a0);
            float s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1);
            float s1 = Mth.sin(a1);

            // v=0 对应贴图内缘透明拖尾；v=1 对应外刃亮紫白锋芒
            vc.vertex(mat, c0 * rIn0, -yLift0, s0 * rIn0)
                    .color(ri, gi, bi, ai0).uv(u0, 0.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
            vc.vertex(mat, c0 * rOut0, yLift0, s0 * rOut0)
                    .color(ri, gi, bi, ai0).uv(u0, 1.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
            vc.vertex(mat, c1 * rOut1, yLift1, s1 * rOut1)
                    .color(ri, gi, bi, ai1).uv(u1, 1.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
            vc.vertex(mat, c1 * rIn1, -yLift1, s1 * rIn1)
                    .color(ri, gi, bi, ai1).uv(u1, 0.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        }
    }

    private static float crescentWidthFactor(float u) {
        if (u <= 0.0F || u >= 1.0F) {
            return 0.0F;
        }
        // 尾迹渐宽 -> 靠前段 (u≈0.61) 最宽 -> 刀尖锐利收尖归零
        return (float) (Math.pow(u, 0.55D) * Math.pow(1.0F - u, 0.35D) * 1.88D);
    }

    private static float crescentAlphaFactor(float u) {
        float tail = Mth.clamp(u / 0.20F, 0.0F, 1.0F);
        float tip = Mth.clamp((1.0F - u) / 0.10F, 0.0F, 1.0F);
        return tail * tip;
    }

    /**
     * 双交叉十字立体空间斩裂线（绕切线轴互成 65° 交叉两片），无论相机从正/侧/俯视角度都不会薄成一条缝。
     */
    private static void renderSpatialRift(PoseStack poseStack, VertexConsumer vc,
                                          float length, float halfWidth, float alpha) {
        float halfLen = length * 0.5F;
        int ai = toByte(alpha);

        for (int pass = 0; pass < 2; pass++) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.XP.rotationDegrees(pass == 0 ? 12.0F : 77.0F));

            Matrix4f mat = poseStack.last().pose();
            Matrix3f norm = poseStack.last().normal();

            vc.vertex(mat, -halfLen, -halfWidth, 0.0F).color(255, 255, 255, ai).uv(0.0F, 0.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
            vc.vertex(mat, halfLen, -halfWidth, 0.0F).color(255, 255, 255, ai).uv(1.0F, 0.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
            vc.vertex(mat, halfLen, halfWidth, 0.0F).color(255, 255, 255, ai).uv(1.0F, 1.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
            vc.vertex(mat, -halfLen, halfWidth, 0.0F).color(255, 255, 255, ai).uv(0.0F, 1.0F)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();

            poseStack.popPose();
        }
    }

    private static void renderGroundSigil(PoseStack poseStack, VertexConsumer vc,
                                          float yOffset, float radius, float rotRad,
                                          float r, float g, float b, float alpha) {
        if (alpha <= 0.01F || radius <= 0.05F) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.0F, yOffset, 0.0F);
        poseStack.mulPose(Axis.YP.rotation(rotRad));

        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();
        int ri = toByte(r);
        int gi = toByte(g);
        int bi = toByte(b);
        int ai = toByte(alpha);

        vc.vertex(mat, -radius, 0.0F, -radius).color(ri, gi, bi, ai).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, -radius, 0.0F, radius).color(ri, gi, bi, ai).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, radius, 0.0F, radius).color(ri, gi, bi, ai).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, radius, 0.0F, -radius).color(ri, gi, bi, ai).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();

        poseStack.popPose();
    }

    private static int toByte(float v) {
        return Mth.clamp(Math.round(v * 255.0F), 0, 255);
    }

    private static final class AbyssalSlashRenderType extends RenderType {

        private static final Map<ResourceLocation, RenderType> ADDITIVE_CACHE = new ConcurrentHashMap<>();
        private static final Map<ResourceLocation, RenderType> TRANSLUCENT_CACHE = new ConcurrentHashMap<>();

        private AbyssalSlashRenderType(String name, VertexFormat format, VertexFormat.Mode mode,
                                       int bufferSize, boolean affectsCrumbling, boolean sortOnUpload,
                                       Runnable setupState, Runnable clearState) {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
        }

        private static RenderType additive(ResourceLocation texture) {
            return ADDITIVE_CACHE.computeIfAbsent(texture, tex -> RenderType.create(
                    "goetyarcana_exec_add_" + tex.getPath(),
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
                    "goetyarcana_exec_trans_" + tex.getPath(),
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

    private static final class ActiveSlash {
        final double x;
        final double y;
        final double z;
        final float height;
        final float yawDeg;
        final float rollDeg;
        int age;

        private ActiveSlash(double x, double y, double z, float height, float yawDeg, float rollDeg) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.height = height;
            this.yawDeg = yawDeg;
            this.rollDeg = rollDeg;
        }
    }
}
