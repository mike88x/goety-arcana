package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.combat.AbyssalCollapseVisuals;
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
import net.minecraftforge.client.event.ViewportEvent;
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
 * 虚空套主动技「星渊坍缩（Abyssal Collapse）」纯原生 3D 世界渲染器：
 * <ul>
 *   <li>融合 A（定点八角星渊法阵 + 通透升腾紫雾边界光幕）与 B（悬空吞光黑核 + 光子环 + 双层倾斜螺旋吸积盘）；</li>
 *   <li>v3 新增纯原生「星渊日食」效果：仅在客户端天空与雾色阶段将天空压暗为深渊紫夜并附带微光极光星屑，零 Mixin、不改真实昼夜；</li>
 *   <li>全图层采用 {@code COLOR_WRITE} + {@code LEQUAL_DEPTH_TEST}，不写入深度缓冲，领域内怪物与队友零遮挡切割；</li>
 *   <li>边界紫雾光幕纵向 5 段且顶底环顶点 Alpha 严格归零，彻底杜绝平切方桶边。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class AbyssalCollapseFX {

    private static final ResourceLocation SIGIL_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/abyssal_domain_sigil.png");
    private static final ResourceLocation VEIL_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/abyssal_domain_veil.png");
    private static final ResourceLocation DISK_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/abyssal_accretion_disk.png");
    private static final ResourceLocation RING_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/abyssal_photon_ring.png");
    private static final ResourceLocation WAVE_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/abyssal_shockwave.png");

    private static final int FULL_LIGHT = 0xF000F0;
    private static final int MAX_CONCURRENT = 12;
    private static final List<ActiveDomain> ACTIVE = new ArrayList<>();

    private AbyssalCollapseFX() {
    }

    /** 在定点 (x, y, z) 展开一次「星渊坍缩」领域与悬空奇点渲染。 */
    public static void spawn(double x, double y, double z, float radius, int durationTicks) {
        spawn(x, y, z, radius, durationTicks, AbyssalCollapseVisuals.DEFAULT_CORE_HEIGHT);
    }

    /** 支持自定义悬空奇点高度的重载入口。 */
    public static void spawn(double x, double y, double z, float radius, int durationTicks, float coreHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        float clampedRadius = Math.max(3.0F, Math.min(20.0F, radius));
        int baseDuration = Math.max(40, Math.min(400, durationTicks));
        float clampedHeight = Math.max(1.2F, Math.min(6.0F, coreHeight));
        long bits = Double.doubleToRawLongBits(x * 41.0 + z * 23.0 + y * 13.0);
        float seed = Math.abs((float) (bits % 1000L)) / 1000.0F;

        synchronized (ACTIVE) {
            if (ACTIVE.size() >= MAX_CONCURRENT) {
                ACTIVE.remove(0);
            }
            ACTIVE.add(new ActiveDomain(x, y, z, clampedRadius, baseDuration, clampedHeight, seed));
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
            Iterator<ActiveDomain> it = ACTIVE.iterator();
            while (it.hasNext()) {
                ActiveDomain d = it.next();
                if (++d.age >= d.totalMaxAge) {
                    it.remove();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        RenderLevelStageEvent.Stage stage = event.getStage();
        if (stage != RenderLevelStageEvent.Stage.AFTER_SKY
                && stage != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        List<ActiveDomain> snapshot;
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

        if (stage == RenderLevelStageEvent.Stage.AFTER_SKY) {
            EclipseState eclipse = computeEclipseState(snapshot, camPos, partialTick);
            if (eclipse.strength > 0.005F) {
                renderEclipseSky(poseStack, buffers, eclipse);
            }
            return;
        }

        for (ActiveDomain domain : snapshot) {
            renderDomain(poseStack, buffers, event, mc.level, camPos, domain, partialTick);
        }
        buffers.endBatch();
    }

    @SubscribeEvent
    public static void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        List<ActiveDomain> snapshot;
        synchronized (ACTIVE) {
            if (ACTIVE.isEmpty()) {
                return;
            }
            snapshot = new ArrayList<>(ACTIVE);
        }

        Vec3 camPos = event.getCamera().getPosition();
        float partialTick = (float) event.getPartialTick();
        EclipseState eclipse = computeEclipseState(snapshot, camPos, partialTick);
        if (eclipse.strength <= 0.005F) {
            return;
        }

        float fogMix = Mth.clamp(eclipse.strength * 0.84F, 0.0F, 0.88F);
        float targetR = 0.055F + eclipse.flash * 0.16F;
        float targetG = 0.022F + eclipse.flash * 0.07F;
        float targetB = 0.115F + eclipse.flash * 0.24F;

        event.setRed(Mth.lerp(fogMix, event.getRed(), targetR));
        event.setGreen(Mth.lerp(fogMix, event.getGreen(), targetG));
        event.setBlue(Mth.lerp(fogMix, event.getBlue(), targetB));
    }

    private static void renderDomain(PoseStack poseStack, MultiBufferSource buffers, RenderLevelStageEvent event,
                                     ClientLevel level, Vec3 camPos, ActiveDomain d, float partialTick) {
        float ageF = d.age + partialTick;
        float progress = Mth.clamp(ageF / d.baseDuration, 0.0F, 1.0F);
        boolean detonating = ageF >= d.detonateStart;

        // 四阶段归一化时间轴（前 3 段严格对齐 baseDuration，终结爆破延长余韵）：
        // [0.00 - 0.10] 展开破空
        // [0.10 - 0.80] 领域压制 + 奇点稳定运转
        // [0.80 - 0.91] 向心极限坍缩蓄能
        // [detonateStart - totalMaxAge] 奇点爆裂 + 三重冲击波横扫清算
        float domainRadiusScale;
        float veilHeightScale;
        float coreScale;
        float diskScale;
        float domainAlpha;
        float spinMul;

        if (progress < 0.10F) {
            float t = progress / 0.10F;
            float ease = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
            domainRadiusScale = Mth.lerp(ease, 0.25F, 1.0F);
            veilHeightScale = ease;
            coreScale = ease;
            diskScale = ease;
            domainAlpha = ease;
            spinMul = 1.4F;
        } else if (progress < 0.80F) {
            float breath = 1.0F + 0.03F * Mth.sin(ageF * 0.20F + d.seed * 6.28F);
            domainRadiusScale = 1.0F;
            veilHeightScale = 1.0F;
            coreScale = breath;
            diskScale = breath;
            domainAlpha = 1.0F;
            spinMul = 1.0F;
        } else if (!detonating) {
            float t = Mth.clamp((progress - 0.80F) / 0.11F, 0.0F, 1.0F);
            float sq = t * t;
            domainRadiusScale = Mth.lerp(sq, 1.0F, 0.36F);
            veilHeightScale = Mth.lerp(t, 1.0F, 1.30F);
            coreScale = Mth.lerp(t, 1.0F, 1.32F);
            diskScale = Mth.lerp(sq, 1.0F, 0.42F);
            domainAlpha = 1.0F;
            spinMul = Mth.lerp(t, 1.0F, 3.2F);
        } else {
            float tDet = Mth.clamp((ageF - d.detonateStart) / d.waveDuration, 0.0F, 1.0F);
            domainRadiusScale = 0.0F;
            veilHeightScale = 0.0F;
            coreScale = Math.max(0.0F, 1.25F - tDet * 1.9F);
            diskScale = 0.0F;
            domainAlpha = Math.max(0.0F, 1.0F - tDet * 1.35F);
            spinMul = 3.2F;
        }

        float curRadius = d.radius * domainRadiusScale;
        float curTime = ageF + d.seed * 60.0F;

        // 1. A 地面巨型八角星渊法阵（深渊电紫主色 + 贴地自适应采样，越过薄雪与起伏地形）
        if (curRadius > 0.2F && domainAlpha > 0.02F) {
            float sigilAlpha = (progress > 0.80F ? 0.94F : 0.82F) * domainAlpha;
            GroundSigilRenderHelper.emitTerrainFittedDisc(level, poseStack, camPos,
                    buffers.getBuffer(AbyssalRenderType.translucent(SIGIL_TEX)),
                    d.x, d.y, d.z, curRadius, curTime * 0.018F, 0.055D,
                    0.80F, 0.52F, 1.0F, sigilAlpha);
            GroundSigilRenderHelper.emitTerrainFittedDisc(level, poseStack, camPos,
                    buffers.getBuffer(AbyssalRenderType.additive(SIGIL_TEX)),
                    d.x, d.y, d.z, curRadius * 0.98F, -curTime * 0.025F, 0.078D,
                    0.70F, 0.34F, 1.0F, sigilAlpha * (progress > 0.80F ? 0.36F : 0.22F));
        }

        poseStack.pushPose();
        poseStack.translate(d.x - camPos.x, d.y - camPos.y, d.z - camPos.z);

        // 2. A 领域边界通透升腾紫雾光幕（低 Alpha，绝不阻挡视野）
        if (curRadius > 0.3F && veilHeightScale > 0.05F && domainAlpha > 0.02F) {
            float veilH = 2.15F * veilHeightScale;
            float vScroll = -curTime * 0.032F;
            float veilAlpha = (progress > 0.80F ? 0.42F : 0.30F) * domainAlpha;
            renderDomainVeil(poseStack, buffers.getBuffer(AbyssalRenderType.translucent(VEIL_TEX)),
                    curRadius * 0.92F, veilH, vScroll, 0.76F, 0.40F, 1.0F, veilAlpha);
        }

        // 3. B 悬空吞光黑核 + 光子环 + 收拢凝练的双层倾斜螺旋吸积盘 + 螺旋向心流丝
        if (coreScale > 0.02F) {
            float bhY = d.coreHeight;

            // 3a. 悬空双层倾斜吸积盘（收紧半径与倾角，更凝练）
            if (diskScale > 0.02F) {
                float mainDiskR = Math.min(3.10F, d.radius * 0.32F) * diskScale;
                float subDiskR = mainDiskR * 0.80F;
                float diskSpin = curTime * 0.14F * spinMul;

                // 副吸积盘（温和交错倾角）
                renderTiltedDisc(poseStack, buffers.getBuffer(AbyssalRenderType.additive(DISK_TEX)),
                        bhY, subDiskR, -18.0F, 28.0F, -diskSpin * 1.25F,
                        0.76F, 0.38F, 1.0F, 0.36F * domainAlpha);

                // 主吸积盘
                renderTiltedDisc(poseStack, buffers.getBuffer(AbyssalRenderType.translucent(DISK_TEX)),
                        bhY, mainDiskR, 14.0F, -10.0F, diskSpin,
                        0.90F, 0.70F, 1.0F, 0.86F * domainAlpha);
            }

            // 3b. 吞光事件视界黑核 + 光子环（始终面向相机 Billboard）
            float coreSize = Math.min(1.95F, d.radius * 0.21F) * coreScale;
            poseStack.pushPose();
            poseStack.translate(0.0F, bhY, 0.0F);
            poseStack.mulPose(event.getCamera().rotation());
            renderBillboardQuad(poseStack, buffers.getBuffer(AbyssalRenderType.translucent(RING_TEX)),
                    coreSize, 1.0F, 0.95F, 1.0F, domainAlpha);
            if (progress >= 0.78F && (!detonating || (ageF - d.detonateStart) < d.waveDuration * 0.25F)) {
                float overcharge = 0.55F * domainAlpha;
                renderBillboardQuad(poseStack, buffers.getBuffer(AbyssalRenderType.additive(RING_TEX)),
                        coreSize * 1.22F, 0.95F, 0.78F, 1.0F, overcharge);
            }
            poseStack.popPose();

            // 3c. 从地面法阵螺旋卷升入悬空奇点的引力丝带（仅在领域运转与坍缩阶段）
            if (progress >= 0.06F && !detonating) {
                renderGravityStreams(poseStack, buffers.getBuffer(AbyssalRenderType.additive(VEIL_TEX)),
                        curRadius * 0.82F, bhY, curTime, spinMul, domainAlpha);
            }
        }

        // 4. 终结阶段 [detonateStart - totalMaxAge]：奇点高度冲击波（地面主/次余波在 popPose 后贴地绘制）
        if (detonating) {
            float tDet = Mth.clamp((ageF - d.detonateStart) / d.waveDuration, 0.0F, 1.0F);
            float waveEase = 1.0F - (1.0F - tDet) * (1.0F - tDet);
            float waveAlpha = Math.max(0.0F, (1.0F - tDet) * (1.0F - tDet * 0.35F));
            float waveR = d.radius * Mth.lerp(waveEase, 0.20F, 1.22F);

            renderHorizontalDisc(poseStack, buffers.getBuffer(AbyssalRenderType.additive(WAVE_TEX)),
                    d.coreHeight, waveR * 0.84F, -curTime * 0.05F, 0.98F, 0.84F, 1.0F, waveAlpha * 0.85F);
        }

        poseStack.popPose();

        // 地面主冲击波 + 滞后次级地面余波（贴合地面与薄雪）
        if (detonating) {
            float tDet = Mth.clamp((ageF - d.detonateStart) / d.waveDuration, 0.0F, 1.0F);
            float waveEase = 1.0F - (1.0F - tDet) * (1.0F - tDet);
            float waveAlpha = Math.max(0.0F, (1.0F - tDet) * (1.0F - tDet * 0.35F));
            float waveR = d.radius * Mth.lerp(waveEase, 0.20F, 1.22F);

            GroundSigilRenderHelper.emitTerrainFittedDisc(level, poseStack, camPos,
                    buffers.getBuffer(AbyssalRenderType.additive(WAVE_TEX)),
                    d.x, d.y, d.z, waveR, curTime * 0.04F, 0.065D,
                    0.94F, 0.72F, 1.0F, waveAlpha * 0.95F);

            if (tDet > 0.14F) {
                float tSub = (tDet - 0.14F) / 0.86F;
                float subEase = 1.0F - (1.0F - tSub) * (1.0F - tSub);
                float subAlpha = Math.max(0.0F, 1.0F - tSub);
                float subR = d.radius * Mth.lerp(subEase, 0.18F, 1.12F);
                GroundSigilRenderHelper.emitTerrainFittedDisc(level, poseStack, camPos,
                        buffers.getBuffer(AbyssalRenderType.additive(WAVE_TEX)),
                        d.x, d.y, d.z, subR, -curTime * 0.03F, 0.115D,
                        0.74F, 0.36F, 1.0F, subAlpha * 0.68F);
            }
        }
    }

    private static void renderHorizontalDisc(PoseStack poseStack, VertexConsumer vc,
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

    private static void renderTiltedDisc(PoseStack poseStack, VertexConsumer vc,
                                         float centerY, float radius, float tiltXDeg, float tiltZDeg, float spinRad,
                                         float r, float g, float b, float alpha) {
        if (alpha <= 0.01F || radius <= 0.05F) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.0F, centerY, 0.0F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(tiltZDeg));
        poseStack.mulPose(Axis.XP.rotationDegrees(tiltXDeg));
        poseStack.mulPose(Axis.YP.rotation(spinRad));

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

    private static void renderBillboardQuad(PoseStack poseStack, VertexConsumer vc, float halfSize,
                                            float r, float g, float b, float alpha) {
        if (alpha <= 0.01F || halfSize <= 0.02F) {
            return;
        }
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();
        int ri = toByte(r);
        int gi = toByte(g);
        int bi = toByte(b);
        int ai = toByte(alpha);

        vc.vertex(mat, -halfSize, -halfSize, 0.0F).color(ri, gi, bi, ai).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, halfSize, -halfSize, 0.0F).color(ri, gi, bi, ai).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, halfSize, halfSize, 0.0F).color(ri, gi, bi, ai).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, -halfSize, halfSize, 0.0F).color(ri, gi, bi, ai).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
    }

    /**
     * 领域边界 5 段通透升腾光幕：底环 (k=0) 与顶环 (k=rings) 顶点 Alpha 强制为 0，绝不切平边。
     */
    private static void renderDomainVeil(PoseStack poseStack, VertexConsumer vc,
                                         float radius, float height, float vScroll,
                                         float r, float g, float b, float alpha) {
        if (alpha <= 0.01F || radius <= 0.2F || height <= 0.1F) {
            return;
        }
        final int segments = 28;
        final int rings = 5;
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();
        int ri = toByte(r);
        int gi = toByte(g);
        int bi = toByte(b);

        for (int s = 0; s < segments; s++) {
            float a0 = (float) (s * 2.0 * Math.PI / segments);
            float a1 = (float) ((s + 1) * 2.0 * Math.PI / segments);
            float u0 = (float) s / segments * 3.0F;
            float u1 = (float) (s + 1) / segments * 3.0F;

            float nx = Mth.cos((a0 + a1) * 0.5F);
            float nz = Mth.sin((a0 + a1) * 0.5F);

            for (int k = 0; k < rings; k++) {
                float f0 = (float) k / rings;
                float f1 = (float) (k + 1) / rings;

                float y0 = height * f0;
                float y1 = height * f1;
                // 底环严格 0、中下部最柔和显形、顶环严格 0
                float af0 = Mth.sin(f0 * Mth.PI);
                float af1 = Mth.sin(f1 * Mth.PI);
                int ai0 = (k == 0) ? 0 : toByte(alpha * af0);
                int ai1 = (k + 1 == rings) ? 0 : toByte(alpha * af1);

                float rad0 = radius * (1.0F - 0.06F * f0);
                float rad1 = radius * (1.0F - 0.06F * f1);

                float v0 = f0 * 1.15F + vScroll;
                float v1 = f1 * 1.15F + vScroll;

                vc.vertex(mat, Mth.cos(a0) * rad0, y0, Mth.sin(a0) * rad0)
                        .color(ri, gi, bi, ai0).uv(u0, v0)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, nx, 0.0F, nz).endVertex();
                vc.vertex(mat, Mth.cos(a1) * rad0, y0, Mth.sin(a1) * rad0)
                        .color(ri, gi, bi, ai0).uv(u1, v0)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, nx, 0.0F, nz).endVertex();
                vc.vertex(mat, Mth.cos(a1) * rad1, y1, Mth.sin(a1) * rad1)
                        .color(ri, gi, bi, ai1).uv(u1, v1)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, nx, 0.0F, nz).endVertex();
                vc.vertex(mat, Mth.cos(a0) * rad1, y1, Mth.sin(a0) * rad1)
                        .color(ri, gi, bi, ai1).uv(u0, v1)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, nx, 0.0F, nz).endVertex();
            }
        }
    }

    /**
     * 8 条从地面八角法阵螺旋抽升卷入悬空奇点的向心引力丝带（12 段平滑扭转 + 动态 UV 卷吸，消除折线感）。
     */
    private static void renderGravityStreams(PoseStack poseStack, VertexConsumer vc,
                                             float startRadius, float targetY, float curTime,
                                             float spinMul, float alpha) {
        if (alpha <= 0.02F || startRadius <= 0.4F) {
            return;
        }
        final int streams = 8;
        final int steps = 12;
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();
        int ri = toByte(0.76F);
        int gi = toByte(0.44F);
        int bi = toByte(1.00F);

        for (int i = 0; i < streams; i++) {
            float baseAngle = (float) (i * 2.0 * Math.PI / streams) + curTime * 0.045F * spinMul;
            for (int s = 0; s < steps; s++) {
                float f0 = (float) s / steps;
                float f1 = (float) (s + 1) / steps;
                float r0 = Mth.lerp((float) Math.pow(f0, 0.85D), startRadius, 0.28F);
                float r1 = Mth.lerp((float) Math.pow(f1, 0.85D), startRadius, 0.28F);
                float a0 = baseAngle + f0 * 2.65F;
                float a1 = baseAngle + f1 * 2.65F;
                float y0 = Mth.lerp(f0 * f0 * (1.35F - 0.35F * f0), 0.08F, targetY);
                float y1 = Mth.lerp(f1 * f1 * (1.35F - 0.35F * f1), 0.08F, targetY);

                float w0 = Mth.lerp(f0, 0.095F, 0.022F);
                float w1 = Mth.lerp(f1, 0.095F, 0.022F);
                int ai0 = (s == 0) ? 0 : toByte(alpha * 0.28F * Mth.sin(f0 * Mth.PI));
                int ai1 = (s + 1 == steps) ? 0 : toByte(alpha * 0.28F * Mth.sin(f1 * Mth.PI));

                float x0 = Mth.cos(a0) * r0;
                float z0 = Mth.sin(a0) * r0;
                float x1 = Mth.cos(a1) * r1;
                float z1 = Mth.sin(a1) * r1;

                float px0 = -Mth.sin(a0) * w0;
                float pz0 = Mth.cos(a0) * w0;
                float wy0 = w0 * 0.50F;
                float px1 = -Mth.sin(a1) * w1;
                float pz1 = Mth.cos(a1) * w1;
                float wy1 = w1 * 0.50F;

                float v0 = f0 * 1.6F - curTime * 0.08F;
                float v1 = f1 * 1.6F - curTime * 0.08F;

                vc.vertex(mat, x0 - px0, y0 - wy0, z0 - pz0).color(ri, gi, bi, ai0).uv(0.2F, v0)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
                vc.vertex(mat, x0 + px0, y0 + wy0, z0 + pz0).color(ri, gi, bi, ai0).uv(0.8F, v0)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
                vc.vertex(mat, x1 + px1, y1 + wy1, z1 + pz1).color(ri, gi, bi, ai1).uv(0.8F, v1)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
                vc.vertex(mat, x1 - px1, y1 - wy1, z1 - pz1).color(ri, gi, bi, ai1).uv(0.2F, v1)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
            }
        }
    }

    private static EclipseState computeEclipseState(List<ActiveDomain> snapshot, Vec3 camPos, float partialTick) {
        float bestStrength = 0.0F;
        float bestFlash = 0.0F;
        float bestDirX = 0.0F;
        float bestDirY = 0.35F;
        float bestDirZ = 1.0F;
        float bestTime = 0.0F;

        for (ActiveDomain d : snapshot) {
            float ageF = d.age + partialTick;
            float progress = Mth.clamp(ageF / d.baseDuration, 0.0F, 1.0F);
            boolean detonating = ageF >= d.detonateStart;

            float timeStrength;
            float localFlash = 0.0F;
            if (progress < 0.10F) {
                float t = progress / 0.10F;
                float ease = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
                timeStrength = 0.88F * ease;
            } else if (progress < 0.80F) {
                timeStrength = 0.88F + 0.035F * Mth.sin(ageF * 0.18F + d.seed * 6.28F);
            } else if (!detonating) {
                float t = Mth.clamp((progress - 0.80F) / 0.11F, 0.0F, 1.0F);
                timeStrength = Mth.lerp(t, 0.88F, 1.00F);
            } else {
                float tDet = Mth.clamp((ageF - d.detonateStart) / d.waveDuration, 0.0F, 1.0F);
                float recover = Mth.clamp(tDet / 0.65F, 0.0F, 1.0F);
                float remain = 1.0F - recover;
                timeStrength = remain * remain;
                if (tDet < 0.22F) {
                    localFlash = (1.0F - tDet / 0.22F) * 0.35F;
                }
            }

            double dx = d.x - camPos.x;
            double dy = (d.y + d.coreHeight) - camPos.y;
            double dz = d.z - camPos.z;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double fullDist = Math.max(24.0D, d.radius * 3.0D);
            double fadeDist = fullDist + 24.0D;

            float distFade;
            if (dist <= fullDist) {
                distFade = 1.0F;
            } else if (dist >= fadeDist) {
                distFade = 0.0F;
            } else {
                double u = 1.0D - (dist - fullDist) / (fadeDist - fullDist);
                distFade = (float) (u * u * (3.0D - 2.0D * u));
            }

            float strength = timeStrength * distFade;
            float flash = localFlash * distFade;
            if (flash > bestFlash) {
                bestFlash = flash;
            }
            if (strength > bestStrength) {
                bestStrength = strength;
                bestTime = ageF + d.seed * 60.0F;
                if (dist > 0.001D) {
                    bestDirX = (float) (dx / dist);
                    bestDirY = (float) (dy / dist);
                    bestDirZ = (float) (dz / dist);
                }
            }
        }

        return new EclipseState(bestStrength, bestFlash, bestDirX, bestDirY, bestDirZ, bestTime);
    }

    /**
     * 在 {@code AFTER_SKY} 阶段绘制包裹相机原点的星渊日食天幕与微光星屑极光，
     * 并在末尾立即 {@code endBatch} 落盘，确保完全压暗蓝天太阳却零遮挡地形与生物。
     */
    private static void renderEclipseSky(PoseStack poseStack, MultiBufferSource.BufferSource buffers,
                                         EclipseState state) {
        float strength = state.strength;
        float flash = state.flash;
        float curTime = state.curTime;
        final float skyRadius = 48.0F;

        poseStack.pushPose();
        Matrix4f mat = poseStack.last().pose();

        // 1. 深渊暗紫吞光天穹球壳（天顶深黑紫，地平线带日食暮紫晕）
        VertexConsumer domeVc = buffers.getBuffer(AbyssalRenderType.SKY_DOME);
        final int slices = 20;
        final int stacks = 10;
        for (int i = 0; i < stacks; i++) {
            float phi0 = (float) (-Math.PI * 0.5 + i * Math.PI / stacks);
            float phi1 = (float) (-Math.PI * 0.5 + (i + 1) * Math.PI / stacks);
            float cosPhi0 = Mth.cos(phi0);
            float sinPhi0 = Mth.sin(phi0);
            float cosPhi1 = Mth.cos(phi1);
            float sinPhi1 = Mth.sin(phi1);

            for (int j = 0; j < slices; j++) {
                float theta0 = (float) (j * 2.0 * Math.PI / slices);
                float theta1 = (float) ((j + 1) * 2.0 * Math.PI / slices);

                emitSkyVertex(domeVc, mat, skyRadius, cosPhi0 * Mth.cos(theta0), sinPhi0, cosPhi0 * Mth.sin(theta0),
                        strength, flash, state);
                emitSkyVertex(domeVc, mat, skyRadius, cosPhi0 * Mth.cos(theta1), sinPhi0, cosPhi0 * Mth.sin(theta1),
                        strength, flash, state);
                emitSkyVertex(domeVc, mat, skyRadius, cosPhi1 * Mth.cos(theta1), sinPhi1, cosPhi1 * Mth.sin(theta1),
                        strength, flash, state);
                emitSkyVertex(domeVc, mat, skyRadius, cosPhi1 * Mth.cos(theta0), sinPhi1, cosPhi1 * Mth.sin(theta0),
                        strength, flash, state);
            }
        }

        // 2. 高空星渊极光带与星屑菱形（克制提气，不抢地面奇点主视觉）
        VertexConsumer glowVc = buffers.getBuffer(AbyssalRenderType.SKY_GLOW);
        renderSkyAuroraBand(glowVc, mat, skyRadius * 0.96F, 0.48F, 0.72F,
                curTime * 0.014F, 0.62F, 0.30F, 0.96F, 0.14F * strength, curTime);
        renderSkyAuroraBand(glowVc, mat, skyRadius * 0.95F, 0.68F, 0.90F,
                -curTime * 0.011F + 1.4F, 0.45F, 0.24F, 0.90F, 0.11F * strength, curTime + 20.0F);
        renderSkyStars(glowVc, mat, skyRadius * 0.93F, strength, flash, curTime);

        poseStack.popPose();

        buffers.endBatch(AbyssalRenderType.SKY_DOME);
        buffers.endBatch(AbyssalRenderType.SKY_GLOW);
    }

    private static void emitSkyVertex(VertexConsumer vc, Matrix4f mat, float skyRadius,
                                      float nx, float ny, float nz,
                                      float strength, float flash, EclipseState state) {
        float r;
        float g;
        float b;
        float baseAlpha;

        if (ny < 0.0F) {
            float below = Mth.clamp(-ny, 0.0F, 1.0F);
            r = Mth.lerp(below, 0.115F, 0.045F);
            g = Mth.lerp(below, 0.040F, 0.018F);
            b = Mth.lerp(below, 0.215F, 0.095F);
            baseAlpha = Mth.lerp(below, 0.78F, 0.62F);
        } else if (ny < 0.35F) {
            float k = ny / 0.35F;
            r = Mth.lerp(k, 0.115F, 0.068F);
            g = Mth.lerp(k, 0.040F, 0.025F);
            b = Mth.lerp(k, 0.215F, 0.145F);
            baseAlpha = Mth.lerp(k, 0.78F, 0.84F);
        } else {
            float k = Mth.clamp((ny - 0.35F) / 0.65F, 0.0F, 1.0F);
            r = Mth.lerp(k, 0.068F, 0.032F);
            g = Mth.lerp(k, 0.025F, 0.012F);
            b = Mth.lerp(k, 0.145F, 0.072F);
            baseAlpha = Mth.lerp(k, 0.84F, 0.88F);
        }

        // 朝向黑洞奇点的天空方向微微叠加暮紫日蚀光晕
        float dirDot = Math.max(0.0F, nx * state.dirX + ny * state.dirY + nz * state.dirZ);
        float halo = dirDot * dirDot * (1.0F - Math.abs(ny) * 0.45F);
        r = Mth.clamp(r + halo * 0.075F + flash * 0.30F, 0.0F, 1.0F);
        g = Mth.clamp(g + halo * 0.028F + flash * 0.16F, 0.0F, 1.0F);
        b = Mth.clamp(b + halo * 0.135F + flash * 0.42F, 0.0F, 1.0F);
        float alpha = Mth.clamp(baseAlpha * strength, 0.0F, 0.94F);

        vc.vertex(mat, nx * skyRadius, ny * skyRadius, nz * skyRadius)
                .color(toByte(r), toByte(g), toByte(b), toByte(alpha))
                .endVertex();
    }

    private static void renderSkyAuroraBand(VertexConsumer vc, Matrix4f mat, float radius,
                                            float phiLow, float phiHigh, float rotOffset,
                                            float r, float g, float b, float maxAlpha, float curTime) {
        if (maxAlpha <= 0.005F) {
            return;
        }
        final int segs = 24;
        float phiMid = (phiLow + phiHigh) * 0.5F;
        int ri = toByte(r);
        int gi = toByte(g);
        int bi = toByte(b);

        for (int s = 0; s < segs; s++) {
            float a0 = (float) (s * 2.0 * Math.PI / segs) + rotOffset;
            float a1 = (float) ((s + 1) * 2.0 * Math.PI / segs) + rotOffset;

            float wave0 = 0.55F + 0.45F * Mth.sin(a0 * 3.0F + curTime * 0.05F);
            float wave1 = 0.55F + 0.45F * Mth.sin(a1 * 3.0F + curTime * 0.05F);
            int am0 = toByte(maxAlpha * wave0);
            int am1 = toByte(maxAlpha * wave1);

            float tilt0 = 0.06F * Mth.sin(a0 * 2.0F - rotOffset);
            float tilt1 = 0.06F * Mth.sin(a1 * 2.0F - rotOffset);

            float pL0 = phiLow + tilt0;
            float pL1 = phiLow + tilt1;
            float pM0 = phiMid + tilt0;
            float pM1 = phiMid + tilt1;
            float pH0 = phiHigh + tilt0;
            float pH1 = phiHigh + tilt1;

            // 下半带（下缘 Alpha 严格归 0 -> 中线亮）
            vc.vertex(mat, Mth.cos(pL0) * Mth.cos(a0) * radius, Mth.sin(pL0) * radius, Mth.cos(pL0) * Mth.sin(a0) * radius)
                    .color(ri, gi, bi, 0).endVertex();
            vc.vertex(mat, Mth.cos(pL1) * Mth.cos(a1) * radius, Mth.sin(pL1) * radius, Mth.cos(pL1) * Mth.sin(a1) * radius)
                    .color(ri, gi, bi, 0).endVertex();
            vc.vertex(mat, Mth.cos(pM1) * Mth.cos(a1) * radius, Mth.sin(pM1) * radius, Mth.cos(pM1) * Mth.sin(a1) * radius)
                    .color(ri, gi, bi, am1).endVertex();
            vc.vertex(mat, Mth.cos(pM0) * Mth.cos(a0) * radius, Mth.sin(pM0) * radius, Mth.cos(pM0) * Mth.sin(a0) * radius)
                    .color(ri, gi, bi, am0).endVertex();

            // 上半带（中线亮 -> 上缘 Alpha 严格归 0）
            vc.vertex(mat, Mth.cos(pM0) * Mth.cos(a0) * radius, Mth.sin(pM0) * radius, Mth.cos(pM0) * Mth.sin(a0) * radius)
                    .color(ri, gi, bi, am0).endVertex();
            vc.vertex(mat, Mth.cos(pM1) * Mth.cos(a1) * radius, Mth.sin(pM1) * radius, Mth.cos(pM1) * Mth.sin(a1) * radius)
                    .color(ri, gi, bi, am1).endVertex();
            vc.vertex(mat, Mth.cos(pH1) * Mth.cos(a1) * radius, Mth.sin(pH1) * radius, Mth.cos(pH1) * Mth.sin(a1) * radius)
                    .color(ri, gi, bi, 0).endVertex();
            vc.vertex(mat, Mth.cos(pH0) * Mth.cos(a0) * radius, Mth.sin(pH0) * radius, Mth.cos(pH0) * Mth.sin(a0) * radius)
                    .color(ri, gi, bi, 0).endVertex();
        }
    }

    private static void renderSkyStars(VertexConsumer vc, Matrix4f mat, float radius,
                                       float strength, float flash, float curTime) {
        final int starCount = 36;
        for (int i = 0; i < starCount; i++) {
            float h1 = fractSin((i + 1) * 12.9898F);
            float h2 = fractSin((i + 1) * 78.233F);
            float h3 = fractSin((i + 1) * 39.425F);

            float theta = h1 * (float) (Math.PI * 2.0);
            float phi = 0.24F + h2 * 1.16F;
            float dx = Mth.cos(phi) * Mth.cos(theta);
            float dy = Mth.sin(phi);
            float dz = Mth.cos(phi) * Mth.sin(theta);

            // 切平面正交基
            float refX = Math.abs(dy) > 0.95F ? 1.0F : 0.0F;
            float refY = Math.abs(dy) > 0.95F ? 0.0F : 1.0F;
            float refZ = 0.0F;
            float rx = refY * dz - refZ * dy;
            float ry = refZ * dx - refX * dz;
            float rz = refX * dy - refY * dx;
            float rLen = Mth.sqrt(rx * rx + ry * ry + rz * rz);
            if (rLen < 0.001F) {
                continue;
            }
            rx /= rLen;
            ry /= rLen;
            rz /= rLen;

            float ux = dy * rz - dz * ry;
            float uy = dz * rx - dx * rz;
            float uz = dx * ry - dy * rx;

            float twinkle = 0.45F + 0.55F * Mth.sin(curTime * (0.09F + 0.06F * h3) + i * 1.7F);
            float size = 0.22F + 0.24F * h3;
            float cx = dx * radius;
            float cy = dy * radius;
            float cz = dz * radius;

            float starAlpha = Mth.clamp((0.28F + 0.36F * twinkle) * strength + flash * 0.25F, 0.0F, 0.85F);
            int ri = toByte(h3 > 0.65F ? 0.88F : 0.78F);
            int gi = toByte(h3 > 0.65F ? 0.82F : 0.56F);
            int bi = toByte(1.00F);
            int ai = toByte(starAlpha);

            vc.vertex(mat, cx + ux * size, cy + uy * size, cz + uz * size).color(ri, gi, bi, ai).endVertex();
            vc.vertex(mat, cx + rx * size, cy + ry * size, cz + rz * size).color(ri, gi, bi, ai).endVertex();
            vc.vertex(mat, cx - ux * size, cy - uy * size, cz - uz * size).color(ri, gi, bi, ai).endVertex();
            vc.vertex(mat, cx - rx * size, cy - ry * size, cz - rz * size).color(ri, gi, bi, ai).endVertex();
        }
    }

    private static float fractSin(float seed) {
        double v = Math.sin(seed) * 43758.5453123D;
        return (float) (v - Math.floor(v));
    }

    private static int toByte(float v) {
        return Mth.clamp(Math.round(v * 255.0F), 0, 255);
    }

    /**
     * 全部星渊渲染管线显式采用 {@code COLOR_WRITE} + {@code LEQUAL_DEPTH_TEST} + {@code NO_CULL}，
     * 确保领域内实体、粒子与多领域叠放时互不切割遮挡。
     */
    private static final class AbyssalRenderType extends RenderType {

        private static final Map<ResourceLocation, RenderType> ADDITIVE_CACHE = new ConcurrentHashMap<>();
        private static final Map<ResourceLocation, RenderType> TRANSLUCENT_CACHE = new ConcurrentHashMap<>();

        private static final RenderType SKY_DOME = RenderType.create(
                "goetyarcana_abyssal_eclipse_sky",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                256,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(NO_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false)
        );

        private static final RenderType SKY_GLOW = RenderType.create(
                "goetyarcana_abyssal_eclipse_glow",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                256,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(NO_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false)
        );

        private AbyssalRenderType(String name, VertexFormat format, VertexFormat.Mode mode,
                                  int bufferSize, boolean affectsCrumbling, boolean sortOnUpload,
                                  Runnable setupState, Runnable clearState) {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
        }

        private static RenderType additive(ResourceLocation texture) {
            return ADDITIVE_CACHE.computeIfAbsent(texture, tex -> RenderType.create(
                    "goetyarcana_abyssal_add_" + tex.getPath(),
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
                    "goetyarcana_abyssal_trans_" + tex.getPath(),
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

    private static final class EclipseState {
        final float strength;
        final float flash;
        final float dirX;
        final float dirY;
        final float dirZ;
        final float curTime;

        private EclipseState(float strength, float flash, float dirX, float dirY, float dirZ, float curTime) {
            this.strength = strength;
            this.flash = flash;
            this.dirX = dirX;
            this.dirY = dirY;
            this.dirZ = dirZ;
            this.curTime = curTime;
        }
    }

    private static final class ActiveDomain {
        final double x;
        final double y;
        final double z;
        final float radius;
        final int baseDuration;
        final float detonateStart;
        final float waveDuration;
        final int totalMaxAge;
        final float coreHeight;
        final float seed;
        int age;

        private ActiveDomain(double x, double y, double z, float radius,
                             int baseDuration, float coreHeight, float seed) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = radius;
            this.baseDuration = baseDuration;
            this.detonateStart = baseDuration * 0.91F;
            this.waveDuration = Math.max(16.0F, baseDuration * 0.14F);
            this.totalMaxAge = Math.max(baseDuration + 1, Math.round(detonateStart + waveDuration));
            this.coreHeight = coreHeight;
            this.seed = seed;
        }
    }
}
