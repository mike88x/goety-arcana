package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.event.ShriekNightVisuals;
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
 * 尖啸之夜（Shriek Night）纯原生 3D 世界与天穹渲染器（零 Mixin、零第三方库）：
 * <ul>
 *   <li>{@code AFTER_SKY} 阶段：深寒幽青天穹 + 极光星屑 + 严格对齐原版月道坐标的「幽青灵魂裂月」与脉动外冕，
 *       并在末尾立即 {@code endBatch} 落盘，确保地形与建筑自然遮挡月亮，绝不穿帮透视；</li>
 *   <li>{@code ComputeFogColor / RenderFog}：幽青鬼雾调色与温和景深压近，保留战斗清晰视野；</li>
 *   <li>{@code AFTER_PARTICLES} 阶段：5×5×4 尖啸祭坛激活时的四柱能量汇流丝带、冲天尖啸光柱与扩散音波环；</li>
 *   <li>全图层显式使用 {@code COLOR_WRITE}，世界层使用 {@code LEQUAL_DEPTH_TEST}，天空层使用 {@code NO_DEPTH_TEST}。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class ShriekNightFX {

    private static final ResourceLocation MOON_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/shriek_moon.png");
    private static final ResourceLocation CORONA_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/shriek_moon_corona.png");
    private static final ResourceLocation WAVE_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/shriek_wave.png");

    private static final int FULL_LIGHT = 0xF000F0;
    private static final int MAX_ACTIVE_RITUALS = 8;

    private static final List<ActiveRitual> RITUALS = new ArrayList<>();

    private static volatile boolean nightActive = false;
    private static volatile float targetStrength = 0.0F;
    private static float currentStrength = 0.0F;
    private static float prevStrength = 0.0F;
    private static long clientAge = 0L;

    static {
        ShriekNightVisuals.bindNightStateSink(ShriekNightFX::setNightState);
        ShriekNightVisuals.bindAltarRitualSink(ShriekNightFX::spawnAltarRitual);
    }

    private ShriekNightFX() {
    }

    /** 设置客户端尖啸之夜状态；强度会在约 60 tick 内平滑淡入淡出。 */
    public static void setNightState(boolean active, float intensity) {
        nightActive = active;
        targetStrength = active ? Mth.clamp(intensity, 0.0F, 1.0F) : 0.0F;
    }

    /** 在悲鸣石碑方块坐标中心 (x, y, z) 触发祭坛激活光柱与四柱能量连线。 */
    public static void spawnAltarRitual(double x, double y, double z, int durationTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        int clamped = Math.max(40, Math.min(240, durationTicks));
        synchronized (RITUALS) {
            if (RITUALS.size() >= MAX_ACTIVE_RITUALS) {
                RITUALS.remove(0);
            }
            RITUALS.add(new ActiveRitual(x, y, z, clamped));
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
            nightActive = false;
            targetStrength = 0.0F;
            currentStrength = 0.0F;
            prevStrength = 0.0F;
            clientAge = 0L;
            synchronized (RITUALS) {
                RITUALS.clear();
            }
            return;
        }
        if (mc.isPaused()) {
            return;
        }

        clientAge++;
        prevStrength = currentStrength;
        float step = 1.0F / 60.0F;
        if (currentStrength < targetStrength) {
            currentStrength = Math.min(targetStrength, currentStrength + step);
        } else if (currentStrength > targetStrength) {
            currentStrength = Math.max(targetStrength, currentStrength - step);
        }

        synchronized (RITUALS) {
            Iterator<ActiveRitual> it = RITUALS.iterator();
            while (it.hasNext()) {
                ActiveRitual r = it.next();
                if (++r.age >= r.durationTicks) {
                    it.remove();
                }
            }
        }
    }

    private static float getDisplayStrength(ClientLevel level, float partialTick) {
        if (!level.dimensionType().hasSkyLight()) {
            return 0.0F;
        }
        return Mth.lerp(partialTick, prevStrength, currentStrength);
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }

        RenderLevelStageEvent.Stage stage = event.getStage();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float partialTick = event.getPartialTick();

        if (stage == RenderLevelStageEvent.Stage.AFTER_SKY) {
            float strength = getDisplayStrength(level, partialTick);
            if (strength > 0.005F) {
                renderShriekSkyAndMoon(poseStack, buffers, level, strength, partialTick);
            }
            return;
        }

        if (stage == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            List<ActiveRitual> snapshot;
            synchronized (RITUALS) {
                if (RITUALS.isEmpty()) {
                    return;
                }
                snapshot = new ArrayList<>(RITUALS);
            }
            Vec3 camPos = event.getCamera().getPosition();
            for (ActiveRitual ritual : snapshot) {
                renderAltarRitual(poseStack, buffers, camPos, ritual, partialTick);
            }
            buffers.endBatch();
        }
    }

    @SubscribeEvent
    public static void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        float strength = getDisplayStrength(level, (float) event.getPartialTick());
        if (strength <= 0.005F) {
            return;
        }
        float mix = Mth.clamp(strength * 0.80F, 0.0F, 0.84F);
        float targetR = 0.028F;
        float targetG = 0.112F;
        float targetB = 0.148F;
        event.setRed(Mth.lerp(mix, event.getRed(), targetR));
        event.setGreen(Mth.lerp(mix, event.getGreen(), targetG));
        event.setBlue(Mth.lerp(mix, event.getBlue(), targetB));
    }

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        float strength = getDisplayStrength(level, (float) event.getPartialTick());
        if (strength <= 0.02F) {
            return;
        }
        float nearScale = Mth.lerp(strength, 1.0F, 0.55F);
        float farScale = Mth.lerp(strength, 1.0F, 0.68F);
        event.scaleNearPlaneDistance(nearScale);
        event.scaleFarPlaneDistance(farScale);
        event.setCanceled(true);
    }

    // -----------------------------------------------------------------------
    // 1. AFTER_SKY：天穹压暗 + 极光星屑 + 幽青灵魂裂月（替换原版月亮）
    // -----------------------------------------------------------------------

    private static void renderShriekSkyAndMoon(PoseStack poseStack, MultiBufferSource.BufferSource buffers,
                                               ClientLevel level, float strength, float partialTick) {
        float time = clientAge + partialTick;
        final float skyRadius = 48.0F;

        poseStack.pushPose();
        Matrix4f domeMat = poseStack.last().pose();

        // [1] 深寒幽青紫天穹球壳
        VertexConsumer domeVc = buffers.getBuffer(ShriekRenderType.SKY_DOME);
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
                emitSkyVertex(domeVc, domeMat, skyRadius, cosPhi0 * Mth.cos(theta0), sinPhi0, cosPhi0 * Mth.sin(theta0), strength);
                emitSkyVertex(domeVc, domeMat, skyRadius, cosPhi0 * Mth.cos(theta1), sinPhi0, cosPhi0 * Mth.sin(theta1), strength);
                emitSkyVertex(domeVc, domeMat, skyRadius, cosPhi1 * Mth.cos(theta1), sinPhi1, cosPhi1 * Mth.sin(theta1), strength);
                emitSkyVertex(domeVc, domeMat, skyRadius, cosPhi1 * Mth.cos(theta0), sinPhi1, cosPhi1 * Mth.sin(theta0), strength);
            }
        }

        // [2] 高空幽青极光带与魂星
        VertexConsumer glowVc = buffers.getBuffer(ShriekRenderType.SKY_GLOW);
        renderAuroraBand(glowVc, domeMat, skyRadius * 0.96F, 0.36F, 0.64F,
                time * 0.011F, 0.14F, 0.85F, 0.94F, 0.18F * strength, time);
        renderAuroraBand(glowVc, domeMat, skyRadius * 0.94F, 0.56F, 0.82F,
                -time * 0.009F + 1.9F, 0.45F, 0.32F, 0.95F, 0.12F * strength, time + 18.0F);
        renderSkyStars(glowVc, domeMat, skyRadius * 0.92F, strength, time);

        poseStack.popPose();

        // [3] 幽青灵魂裂月（与原版 LevelRenderer 月亮轨道完全同角同向，近距球壳前渲染完全遮盖原版月面）
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-90.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(level.getTimeOfDay(partialTick) * 360.0F));

        Matrix4f moonMat = poseStack.last().pose();
        final float moonY = -44.0F;
        float pulse = 1.0F + 0.035F * Mth.sin(time * 0.07F);
        float moonHalf = 13.5F * pulse;
        float coronaHalf = 25.5F * (1.0F + 0.06F * Mth.sin(time * 0.05F + 1.0F));

        // 裂月本体（Translucent 遮盖原版月亮，四顶点全亮）
        VertexConsumer moonVc = buffers.getBuffer(ShriekRenderType.skyMoonTranslucent(MOON_TEX));
        int mAlpha = toByte(Mth.clamp(strength * 1.05F, 0.0F, 1.0F));
        moonVc.vertex(moonMat, -moonHalf, moonY, -moonHalf).color(235, 252, 255, mAlpha).uv(0.0F, 0.0F).endVertex();
        moonVc.vertex(moonMat, moonHalf, moonY, -moonHalf).color(235, 252, 255, mAlpha).uv(1.0F, 0.0F).endVertex();
        moonVc.vertex(moonMat, moonHalf, moonY, moonHalf).color(235, 252, 255, mAlpha).uv(1.0F, 1.0F).endVertex();
        moonVc.vertex(moonMat, -moonHalf, moonY, moonHalf).color(235, 252, 255, mAlpha).uv(0.0F, 1.0F).endVertex();

        // 裂月外冕光晕（绕月球法线 Y 轴缓慢自转）
        poseStack.pushPose();
        poseStack.translate(0.0F, moonY + 0.25F, 0.0F);
        poseStack.mulPose(Axis.YP.rotation(time * 0.008F));
        Matrix4f corMat = poseStack.last().pose();
        VertexConsumer corVc = buffers.getBuffer(ShriekRenderType.skyMoonAdditive(CORONA_TEX));
        int cAlpha = toByte(Mth.clamp(strength * 0.88F, 0.0F, 0.92F));
        corVc.vertex(corMat, -coronaHalf, 0.0F, -coronaHalf).color(180, 248, 255, cAlpha).uv(0.0F, 0.0F).endVertex();
        corVc.vertex(corMat, coronaHalf, 0.0F, -coronaHalf).color(180, 248, 255, cAlpha).uv(1.0F, 0.0F).endVertex();
        corVc.vertex(corMat, coronaHalf, 0.0F, coronaHalf).color(180, 248, 255, cAlpha).uv(1.0F, 1.0F).endVertex();
        corVc.vertex(corMat, -coronaHalf, 0.0F, coronaHalf).color(180, 248, 255, cAlpha).uv(0.0F, 1.0F).endVertex();
        poseStack.popPose();

        poseStack.popPose();

        // 在 AFTER_SKY 阶段内当场落盘，保证后续地形、山体、建筑自然遮挡天穹与裂月
        buffers.endBatch(ShriekRenderType.SKY_DOME);
        buffers.endBatch(ShriekRenderType.SKY_GLOW);
        buffers.endBatch(ShriekRenderType.skyMoonTranslucent(MOON_TEX));
        buffers.endBatch(ShriekRenderType.skyMoonAdditive(CORONA_TEX));
    }

    private static void emitSkyVertex(VertexConsumer vc, Matrix4f mat, float skyRadius,
                                      float nx, float ny, float nz, float strength) {
        float r;
        float g;
        float b;
        float baseAlpha;
        if (ny < 0.0F) {
            float below = Mth.clamp(-ny, 0.0F, 1.0F);
            r = Mth.lerp(below, 0.032F, 0.015F);
            g = Mth.lerp(below, 0.105F, 0.045F);
            b = Mth.lerp(below, 0.145F, 0.075F);
            baseAlpha = Mth.lerp(below, 0.72F, 0.55F);
        } else if (ny < 0.35F) {
            float k = ny / 0.35F;
            r = Mth.lerp(k, 0.032F, 0.022F);
            g = Mth.lerp(k, 0.105F, 0.055F);
            b = Mth.lerp(k, 0.145F, 0.105F);
            baseAlpha = Mth.lerp(k, 0.72F, 0.78F);
        } else {
            float k = Mth.clamp((ny - 0.35F) / 0.65F, 0.0F, 1.0F);
            r = Mth.lerp(k, 0.022F, 0.012F);
            g = Mth.lerp(k, 0.055F, 0.026F);
            b = Mth.lerp(k, 0.105F, 0.068F);
            baseAlpha = Mth.lerp(k, 0.78F, 0.84F);
        }
        float alpha = Mth.clamp(baseAlpha * strength, 0.0F, 0.88F);
        vc.vertex(mat, nx * skyRadius, ny * skyRadius, nz * skyRadius)
                .color(toByte(r), toByte(g), toByte(b), toByte(alpha))
                .endVertex();
    }

    private static void renderAuroraBand(VertexConsumer vc, Matrix4f mat, float radius,
                                         float phiLow, float phiHigh, float rotOffset,
                                         float r, float g, float b, float maxAlpha, float time) {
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
            float w0 = 0.55F + 0.45F * Mth.sin(a0 * 3.0F + time * 0.045F);
            float w1 = 0.55F + 0.45F * Mth.sin(a1 * 3.0F + time * 0.045F);
            int am0 = toByte(maxAlpha * w0);
            int am1 = toByte(maxAlpha * w1);

            float tilt0 = 0.07F * Mth.sin(a0 * 2.0F - rotOffset);
            float tilt1 = 0.07F * Mth.sin(a1 * 2.0F - rotOffset);

            float pL0 = phiLow + tilt0;
            float pL1 = phiLow + tilt1;
            float pM0 = phiMid + tilt0;
            float pM1 = phiMid + tilt1;
            float pH0 = phiHigh + tilt0;
            float pH1 = phiHigh + tilt1;

            vc.vertex(mat, Mth.cos(pL0) * Mth.cos(a0) * radius, Mth.sin(pL0) * radius, Mth.cos(pL0) * Mth.sin(a0) * radius)
                    .color(ri, gi, bi, 0).endVertex();
            vc.vertex(mat, Mth.cos(pL1) * Mth.cos(a1) * radius, Mth.sin(pL1) * radius, Mth.cos(pL1) * Mth.sin(a1) * radius)
                    .color(ri, gi, bi, 0).endVertex();
            vc.vertex(mat, Mth.cos(pM1) * Mth.cos(a1) * radius, Mth.sin(pM1) * radius, Mth.cos(pM1) * Mth.sin(a1) * radius)
                    .color(ri, gi, bi, am1).endVertex();
            vc.vertex(mat, Mth.cos(pM0) * Mth.cos(a0) * radius, Mth.sin(pM0) * radius, Mth.cos(pM0) * Mth.sin(a0) * radius)
                    .color(ri, gi, bi, am0).endVertex();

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

    private static void renderSkyStars(VertexConsumer vc, Matrix4f mat, float radius, float strength, float time) {
        final int starCount = 42;
        for (int i = 0; i < starCount; i++) {
            float h1 = fractSin((i + 1) * 14.371F);
            float h2 = fractSin((i + 1) * 71.913F);
            float h3 = fractSin((i + 1) * 33.619F);
            float theta = h1 * (float) (Math.PI * 2.0);
            float phi = 0.20F + h2 * 1.22F;
            float dx = Mth.cos(phi) * Mth.cos(theta);
            float dy = Mth.sin(phi);
            float dz = Mth.cos(phi) * Mth.sin(theta);

            float refX = Math.abs(dy) > 0.95F ? 1.0F : 0.0F;
            float refY = Math.abs(dy) > 0.95F ? 0.0F : 1.0F;
            float rx = refY * dz;
            float ry = -refX * dz;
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

            float twinkle = 0.45F + 0.55F * Mth.sin(time * (0.08F + 0.05F * h3) + i * 2.1F);
            float size = 0.20F + 0.22F * h3;
            float cx = dx * radius;
            float cy = dy * radius;
            float cz = dz * radius;
            float starAlpha = Mth.clamp((0.30F + 0.36F * twinkle) * strength, 0.0F, 0.85F);
            int ri = toByte(h3 > 0.65F ? 0.45F : 0.65F);
            int gi = toByte(h3 > 0.65F ? 0.95F : 0.72F);
            int bi = toByte(1.00F);
            int ai = toByte(starAlpha);

            vc.vertex(mat, cx + ux * size, cy + uy * size, cz + uz * size).color(ri, gi, bi, ai).endVertex();
            vc.vertex(mat, cx + rx * size, cy + ry * size, cz + rz * size).color(ri, gi, bi, ai).endVertex();
            vc.vertex(mat, cx - ux * size, cy - uy * size, cz - uz * size).color(ri, gi, bi, ai).endVertex();
            vc.vertex(mat, cx - rx * size, cy - ry * size, cz - rz * size).color(ri, gi, bi, ai).endVertex();
        }
    }

    // -----------------------------------------------------------------------
    // 2. AFTER_PARTICLES：5×5×4 尖啸祭坛点火能量汇流、冲天光柱与音波环
    // -----------------------------------------------------------------------

    private static void renderAltarRitual(PoseStack poseStack, MultiBufferSource buffers,
                                          Vec3 camPos, ActiveRitual r, float partialTick) {
        float ageF = r.age + partialTick;
        float progress = Mth.clamp(ageF / r.durationTicks, 0.0F, 1.0F);
        float fadeOut = progress > 0.78F ? Mth.clamp((1.0F - progress) / 0.22F, 0.0F, 1.0F) : 1.0F;
        float fadeIn = Mth.clamp(progress / 0.14F, 0.0F, 1.0F);
        float alpha = fadeIn * fadeOut;
        if (alpha <= 0.01F) {
            return;
        }

        poseStack.pushPose();
        poseStack.translate(r.x - camPos.x, r.y - camPos.y, r.z - camPos.z);

        // [1] 四角火盆 (±2, +2.75, ±2) -> 悲鸣石碑顶 (0, +1.05, 0) 的 4 条幽青紫能量丝带
        VertexConsumer lineVc = buffers.getBuffer(ShriekRenderType.WORLD_GLOW);
        Matrix4f mat = poseStack.last().pose();
        float[][] corners = {{-2.0F, -2.0F}, {2.0F, -2.0F}, {-2.0F, 2.0F}, {2.0F, 2.0F}};
        for (int c = 0; c < corners.length; c++) {
            float sx = corners[c][0];
            float sz = corners[c][1];
            renderEnergyArc(lineVc, mat, sx, 2.75F, sz, 0.0F, 1.05F, 0.0F, ageF, c * 1.57F, alpha);
        }

        // [2] 石碑顶部冲天尖啸光柱（分段多环柱，底顶 Alpha 严格渐隐）
        float beamHeight = Mth.lerp(Mth.clamp(progress / 0.35F, 0.0F, 1.0F), 2.5F, 34.0F);
        float beamRadius = 0.28F + 0.16F * Mth.sin(ageF * 0.28F);
        renderSkywardBeam(lineVc, mat, 0.95F, beamHeight, beamRadius, ageF, alpha);

        // [3] 蓄力中后段释放 3 道扩散尖啸音波环（使用 shriek_wave.png）
        VertexConsumer waveVc = buffers.getBuffer(ShriekRenderType.worldWaveAdditive(WAVE_TEX));
        for (int w = 0; w < 3; w++) {
            float triggerP = 0.32F + w * 0.16F;
            if (progress >= triggerP) {
                float wt = Mth.clamp((progress - triggerP) / 0.38F, 0.0F, 1.0F);
                float ease = 1.0F - (1.0F - wt) * (1.0F - wt);
                float waveR = Mth.lerp(ease, 0.8F, 7.5F);
                float waveY = 1.15F + wt * 2.2F;
                float waveA = (1.0F - wt) * alpha * 0.90F;
                renderHorizontalWave(poseStack, waveVc, waveY, waveR, ageF * (0.04F + w * 0.015F), waveA);
            }
        }

        poseStack.popPose();
    }

    private static void renderEnergyArc(VertexConsumer vc, Matrix4f mat,
                                        float sx, float sy, float sz,
                                        float ex, float ey, float ez,
                                        float time, float phase, float alpha) {
        final int steps = 14;
        for (int i = 0; i < steps; i++) {
            float f0 = (float) i / steps;
            float f1 = (float) (i + 1) / steps;
            float x0 = Mth.lerp(f0, sx, ex);
            float z0 = Mth.lerp(f0, sz, ez);
            float y0 = Mth.lerp(f0, sy, ey) + Mth.sin(f0 * Mth.PI) * 0.65F;
            float x1 = Mth.lerp(f1, sx, ex);
            float z1 = Mth.lerp(f1, sz, ez);
            float y1 = Mth.lerp(f1, sy, ey) + Mth.sin(f1 * Mth.PI) * 0.65F;

            float pulse0 = 0.55F + 0.45F * Mth.sin(f0 * 8.0F - time * 0.32F + phase);
            float pulse1 = 0.55F + 0.45F * Mth.sin(f1 * 8.0F - time * 0.32F + phase);
            float halfW0 = 0.085F * Mth.sin(f0 * Mth.PI) + 0.025F;
            float halfW1 = 0.085F * Mth.sin(f1 * Mth.PI) + 0.025F;

            int a0 = toByte(alpha * 0.78F * pulse0);
            int a1 = toByte(alpha * 0.78F * pulse1);

            vc.vertex(mat, x0, y0 - halfW0, z0).color(75, 238, 255, a0).endVertex();
            vc.vertex(mat, x0, y0 + halfW0, z0).color(165, 110, 255, a0).endVertex();
            vc.vertex(mat, x1, y1 + halfW1, z1).color(165, 110, 255, a1).endVertex();
            vc.vertex(mat, x1, y1 - halfW1, z1).color(75, 238, 255, a1).endVertex();

            vc.vertex(mat, x0 - halfW0, y0, z0 + halfW0).color(95, 248, 255, a0).endVertex();
            vc.vertex(mat, x0 + halfW0, y0, z0 - halfW0).color(150, 95, 255, a0).endVertex();
            vc.vertex(mat, x1 + halfW1, y1, z1 - halfW1).color(150, 95, 255, a1).endVertex();
            vc.vertex(mat, x1 - halfW1, y1, z1 + halfW1).color(95, 248, 255, a1).endVertex();
        }
    }

    private static void renderSkywardBeam(VertexConsumer vc, Matrix4f mat,
                                          float startY, float height, float baseRadius,
                                          float time, float alpha) {
        final int sides = 10;
        final int rings = 6;
        for (int s = 0; s < sides; s++) {
            float a0 = (float) (s * 2.0 * Math.PI / sides) + time * 0.04F;
            float a1 = (float) ((s + 1) * 2.0 * Math.PI / sides) + time * 0.04F;
            for (int k = 0; k < rings; k++) {
                float f0 = (float) k / rings;
                float f1 = (float) (k + 1) / rings;
                float y0 = startY + height * f0;
                float y1 = startY + height * f1;
                float r0 = baseRadius * (1.0F + f0 * 0.85F);
                float r1 = baseRadius * (1.0F + f1 * 0.85F);

                int al0 = (k == 0) ? 0 : toByte(alpha * 0.42F * (1.0F - f0 * 0.65F));
                int al1 = (k + 1 == rings) ? 0 : toByte(alpha * 0.42F * (1.0F - f1 * 0.65F));

                vc.vertex(mat, Mth.cos(a0) * r0, y0, Mth.sin(a0) * r0).color(72, 235, 255, al0).endVertex();
                vc.vertex(mat, Mth.cos(a1) * r0, y0, Mth.sin(a1) * r0).color(145, 95, 255, al0).endVertex();
                vc.vertex(mat, Mth.cos(a1) * r1, y1, Mth.sin(a1) * r1).color(145, 95, 255, al1).endVertex();
                vc.vertex(mat, Mth.cos(a0) * r1, y1, Mth.sin(a0) * r1).color(72, 235, 255, al1).endVertex();
            }
        }
    }

    private static void renderHorizontalWave(PoseStack poseStack, VertexConsumer vc,
                                             float yOffset, float radius, float spinRad, float alpha) {
        if (alpha <= 0.01F || radius <= 0.1F) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.0F, yOffset, 0.0F);
        poseStack.mulPose(Axis.YP.rotation(spinRad));
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();
        int ai = toByte(alpha);

        vc.vertex(mat, -radius, 0.0F, -radius).color(160, 245, 255, ai).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, -radius, 0.0F, radius).color(160, 245, 255, ai).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, radius, 0.0F, radius).color(160, 245, 255, ai).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, radius, 0.0F, -radius).color(160, 245, 255, ai).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        poseStack.popPose();
    }

    private static float fractSin(float seed) {
        double v = Math.sin(seed) * 43758.5453123D;
        return (float) (v - Math.floor(v));
    }

    private static int toByte(float v) {
        return Mth.clamp(Math.round(v * 255.0F), 0, 255);
    }

    // -----------------------------------------------------------------------
    // 3. 专用 RenderType（显式 COLOR_WRITE，天空层 NO_DEPTH_TEST，世界层 LEQUAL_DEPTH_TEST）
    // -----------------------------------------------------------------------

    private static final class ShriekRenderType extends RenderType {

        private static final Map<ResourceLocation, RenderType> SKY_MOON_TRANS_CACHE = new ConcurrentHashMap<>();
        private static final Map<ResourceLocation, RenderType> SKY_MOON_ADD_CACHE = new ConcurrentHashMap<>();
        private static final Map<ResourceLocation, RenderType> WORLD_WAVE_ADD_CACHE = new ConcurrentHashMap<>();

        private static final RenderType SKY_DOME = RenderType.create(
                "goetyarcana_shriek_sky_dome",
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
                "goetyarcana_shriek_sky_glow",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                256,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(ADDITIVE_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(NO_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false)
        );

        private static final RenderType WORLD_GLOW = RenderType.create(
                "goetyarcana_shriek_world_glow",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                256,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(ADDITIVE_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false)
        );

        private ShriekRenderType(String name, VertexFormat format, VertexFormat.Mode mode,
                                 int bufferSize, boolean affectsCrumbling, boolean sortOnUpload,
                                 Runnable setupState, Runnable clearState) {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
        }

        private static RenderType skyMoonTranslucent(ResourceLocation tex) {
            return SKY_MOON_TRANS_CACHE.computeIfAbsent(tex, t -> RenderType.create(
                    "goetyarcana_shriek_moon_trans_" + t.getPath(),
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(POSITION_COLOR_TEX_SHADER)
                            .setTextureState(new TextureStateShard(t, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setDepthTestState(NO_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            ));
        }

        private static RenderType skyMoonAdditive(ResourceLocation tex) {
            return SKY_MOON_ADD_CACHE.computeIfAbsent(tex, t -> RenderType.create(
                    "goetyarcana_shriek_moon_add_" + t.getPath(),
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(POSITION_COLOR_TEX_SHADER)
                            .setTextureState(new TextureStateShard(t, false, false))
                            .setTransparencyState(ADDITIVE_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setDepthTestState(NO_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            ));
        }

        private static RenderType worldWaveAdditive(ResourceLocation tex) {
            return WORLD_WAVE_ADD_CACHE.computeIfAbsent(tex, t -> RenderType.create(
                    "goetyarcana_shriek_wave_add_" + t.getPath(),
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                            .setTextureState(new TextureStateShard(t, false, false))
                            .setTransparencyState(ADDITIVE_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            ));
        }
    }

    private static final class ActiveRitual {
        final double x;
        final double y;
        final double z;
        final int durationTicks;
        int age;

        private ActiveRitual(double x, double y, double z, int durationTicks) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.durationTicks = durationTicks;
        }
    }
}
