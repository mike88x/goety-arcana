package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.combat.VoidBlastVisuals;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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

/**
 * 虚空苦力怕一家子（普通仆从 / 野生 / 附魔仆从）纯原生 3D 立体爆炸世界渲染器：
 * <ul>
 *   <li>彻底取代原版灰白烟球 {@code EXPLOSION} 与音爆圈 {@code SONIC_BOOM}；</li>
 *   <li>{@link #VARIANT_NORMAL}（0）：<b>星渊奇点爆</b> —— 0.15s 奇点内吸 → 纯黑紫 3D 爆裂球壳 + 双环冲击波 + 6 道空间碎裂锋芒；</li>
 *   <li>{@link #VARIANT_WILD}（1）：<b>深渊裂隙爆发</b> —— 1.25× 尺度 + 3 道 120° 交错立体漆黑世界裂缝撕裂 + 双层震荡波；</li>
 *   <li>{@link #VARIANT_ENCHANTED}（2）：<b>虚空雷霆落爆</b> —— 14 格高空正交立体冰青紫白落雷劈落 + 双色电弧球壳 + 6 道双色裂芒四散；</li>
 *   <li>严格保持零新实体注册、零第三方库、{@code pushPose}/{@code popPose} 严密配对。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class VoidCreeperBlastFX {

    public static final int VARIANT_NORMAL = VoidBlastVisuals.VARIANT_NORMAL;
    public static final int VARIANT_WILD = VoidBlastVisuals.VARIANT_WILD;
    public static final int VARIANT_ENCHANTED = VoidBlastVisuals.VARIANT_ENCHANTED;

    private static final ResourceLocation RING_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/void_creeper_blast_ring.png");
    private static final ResourceLocation SHELL_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/void_creeper_blast_shell.png");
    private static final ResourceLocation RIFT_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/void_creeper_blast_rift.png");
    private static final ResourceLocation SHARD_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/void_creeper_blast_shard.png");
    private static final ResourceLocation BOLT_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/void_creeper_blast_bolt.png");

    private static final int FULL_LIGHT = 0xF000F0;
    private static final int MAX_CONCURRENT = 32;
    private static final float IMPLODE_TICKS = 3.0F;

    private static final List<ActiveBlast> ACTIVE = new ArrayList<>();

    private VoidCreeperBlastFX() {
    }

    /** 在客户端世界坐标 (x, y, z) 触发对应品阶的 3D 虚空爆炸演出。 */
    public static void spawn(double x, double y, double z, int variant) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        int clamped = Math.max(VARIANT_NORMAL, Math.min(VARIANT_ENCHANTED, variant));
        int maxAge = clamped == VARIANT_NORMAL ? 22 : 26;
        float seedAngle = (float) (((Math.abs(Double.doubleToRawLongBits(x * 31.0 + z * 17.0)) % 360L)));
        synchronized (ACTIVE) {
            if (ACTIVE.size() >= MAX_CONCURRENT) {
                ACTIVE.remove(0);
            }
            ACTIVE.add(new ActiveBlast(x, y, z, clamped, maxAge, seedAngle));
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
            Iterator<ActiveBlast> it = ACTIVE.iterator();
            while (it.hasNext()) {
                ActiveBlast b = it.next();
                if (++b.age >= b.maxAge) {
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
        List<ActiveBlast> snapshot;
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

        PoseStack pose = event.getPoseStack();
        Vec3 camPos = event.getCamera().getPosition();
        float pt = event.getPartialTick();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        RenderType ringType = GroundSigilRenderHelper.sigilTranslucent(RING_TEX);
        RenderType shellType = RenderType.entityTranslucent(SHELL_TEX);
        RenderType riftType = RenderType.entityTranslucent(RIFT_TEX);
        RenderType shardType = RenderType.entityTranslucentEmissive(SHARD_TEX);
        RenderType boltType = RenderType.entityTranslucentEmissive(BOLT_TEX);

        for (ActiveBlast b : snapshot) {
            float tAge = b.age + pt;
            if (tAge >= b.maxAge) {
                continue;
            }
            // 先在未平移 pose 上绘制贴地水平环（自适应雪层与起伏地形，零深度污染）
            renderGroundBlastRings(mc.level, pose, camPos, buffers.getBuffer(ringType), b, tAge);

            pose.pushPose();
            pose.translate(b.x - camPos.x, b.y - camPos.y, b.z - camPos.z);

            if (tAge < IMPLODE_TICKS) {
                renderImplodePhase(pose, buffers, ringType, shellType, b, tAge);
            } else {
                renderBurstPhase(pose, buffers, ringType, shellType, riftType, shardType, boltType, b, tAge);
            }

            pose.popPose();
        }

        buffers.endBatch(ringType);
        buffers.endBatch(shellType);
        buffers.endBatch(riftType);
        buffers.endBatch(shardType);
        buffers.endBatch(boltType);
    }

    private static void renderGroundBlastRings(ClientLevel level, PoseStack pose, Vec3 camPos,
                                               VertexConsumer ringVc, ActiveBlast b, float tAge) {
        float scaleMul = b.variant == VARIANT_WILD ? 1.22F : (b.variant == VARIANT_ENCHANTED ? 1.15F : 1.0F);
        if (tAge < IMPLODE_TICKS) {
            float t = Mth.clamp(tAge / IMPLODE_TICKS, 0.0F, 1.0F);
            float ease = t * t;
            float implodeR = Mth.lerp(ease, 2.80F * scaleMul, 0.30F);
            float ringAlpha = 0.40F + 0.60F * t;
            GroundSigilRenderHelper.emitTerrainFittedDisc(level, pose, camPos, ringVc,
                    b.x, b.y, b.z, implodeR, (-tAge * 26.0F + b.seedAngle) * Mth.DEG_TO_RAD, 0.06D,
                    0.90F, 0.72F, 1.0F, ringAlpha);
            return;
        }
        float burstDur = b.maxAge - IMPLODE_TICKS;
        float u = Mth.clamp((tAge - IMPLODE_TICKS) / burstDur, 0.0F, 1.0F);
        float easeOut = 1.0F - (1.0F - u) * (1.0F - u);
        float easeCubic = 1.0F - (float) Math.pow(1.0F - u, 3);
        float fade = 1.0F - Mth.clamp((u - 0.14F) / 0.86F, 0.0F, 1.0F);
        float mainR = Mth.lerp(easeCubic, 0.45F, 4.55F * scaleMul);
        if (b.variant == VARIANT_ENCHANTED) {
            GroundSigilRenderHelper.emitTerrainFittedDisc(level, pose, camPos, ringVc,
                    b.x, b.y, b.z, mainR, (tAge * 10.5F + b.seedAngle) * Mth.DEG_TO_RAD, 0.06D,
                    0.42F, 0.94F, 1.0F, fade);
            GroundSigilRenderHelper.emitTerrainFittedDisc(level, pose, camPos, ringVc,
                    b.x, b.y, b.z, mainR * 0.78F, (-tAge * 14.0F + b.seedAngle) * Mth.DEG_TO_RAD, 0.095D,
                    0.92F, 0.66F, 1.0F, fade * 0.90F);
        } else {
            GroundSigilRenderHelper.emitTerrainFittedDisc(level, pose, camPos, ringVc,
                    b.x, b.y, b.z, mainR, (tAge * 10.5F + b.seedAngle) * Mth.DEG_TO_RAD, 0.06D,
                    0.96F, 0.84F, 1.0F, fade);
            if (b.variant == VARIANT_WILD) {
                float secondR = Mth.lerp(easeOut, 0.30F, 3.55F);
                GroundSigilRenderHelper.emitTerrainFittedDisc(level, pose, camPos, ringVc,
                        b.x, b.y, b.z, secondR, (tAge * 17.0F + 40.0F) * Mth.DEG_TO_RAD, 0.11D,
                        0.82F, 0.48F, 1.0F, fade * 0.78F);
            }
        }
    }

    /** 前 0.15s 奇点内吸阶段：外圈快速向内收束 + 中心深渊内球急缩聚能。 */
    private static void renderImplodePhase(PoseStack pose, MultiBufferSource buffers,
                                           RenderType ringType, RenderType shellType,
                                           ActiveBlast b, float tAge) {
        float t = Mth.clamp(tAge / IMPLODE_TICKS, 0.0F, 1.0F);
        float ease = t * t;
        float scaleMul = b.variant == VARIANT_WILD ? 1.22F : (b.variant == VARIANT_ENCHANTED ? 1.15F : 1.0F);

        VertexConsumer ringVc = buffers.getBuffer(ringType);
        float implodeR = Mth.lerp(ease, 2.80F * scaleMul, 0.30F);
        float ringAlpha = 0.40F + 0.60F * t;
        drawTiltedRing(pose, ringVc, implodeR * 0.80F, b.seedAngle, 28.0F, tAge * 32.0F,
                0.78F, 0.52F, 1.0F, ringAlpha * 0.78F);

        // 内缩球壳
        VertexConsumer shellVc = buffers.getBuffer(shellType);
        float shellR = Mth.lerp(t, 1.45F * scaleMul, 0.24F);
        if (b.variant == VARIANT_ENCHANTED) {
            drawEnergySphere(pose, shellVc, shellR, -tAge * 22.0F, 0.35F, 0.92F, 1.0F, 0.65F + 0.30F * t);
        } else {
            drawEnergySphere(pose, shellVc, shellR, -tAge * 22.0F, 0.75F, 0.38F, 1.0F, 0.65F + 0.30F * t);
        }
    }

    /** 主爆裂阶段：球壳炸开 + 地面主环/倾斜环 + 空间碎裂锋芒 + 野生裂缝 / 附魔落雷。 */
    private static void renderBurstPhase(PoseStack pose, MultiBufferSource buffers,
                                         RenderType ringType, RenderType shellType,
                                         RenderType riftType, RenderType shardType, RenderType boltType,
                                         ActiveBlast b, float tAge) {
        float burstDur = b.maxAge - IMPLODE_TICKS;
        float u = Mth.clamp((tAge - IMPLODE_TICKS) / burstDur, 0.0F, 1.0F);
        float easeOut = 1.0F - (1.0F - u) * (1.0F - u);
        float easeCubic = 1.0F - (float) Math.pow(1.0F - u, 3);
        float fade = 1.0F - Mth.clamp((u - 0.14F) / 0.86F, 0.0F, 1.0F);
        float scaleMul = b.variant == VARIANT_WILD ? 1.22F : (b.variant == VARIANT_ENCHANTED ? 1.15F : 1.0F);

        // 1. 倾斜空间撕裂副环（地面主环已在 renderGroundBlastRings 中贴地绘制）
        VertexConsumer ringVc = buffers.getBuffer(ringType);
        float mainR = Mth.lerp(easeCubic, 0.45F, 4.55F * scaleMul);
        if (b.variant == VARIANT_ENCHANTED) {
            drawTiltedRing(pose, ringVc, mainR * 0.74F, b.seedAngle + 35.0F, 28.0F, -tAge * 16.0F,
                    0.60F, 0.92F, 1.0F, fade * 0.85F);
        } else {
            drawTiltedRing(pose, ringVc, mainR * 0.78F, b.seedAngle, 26.0F, -tAge * 14.5F,
                    0.88F, 0.64F, 1.0F, fade * 0.86F);
        }

        // 2. 3D 爆裂能量球壳（附魔双层嵌套：外紫白壳 + 内冰青电球）
        VertexConsumer shellVc = buffers.getBuffer(shellType);
        float shellAlpha = fade * 0.90F;
        if (shellAlpha > 0.02F) {
            float shellR = Mth.lerp(easeOut, 0.35F, 2.55F * scaleMul);
            if (b.variant == VARIANT_ENCHANTED) {
                drawEnergySphere(pose, shellVc, shellR, tAge * 9.0F + b.seedAngle,
                        0.84F, 0.46F, 1.0F, shellAlpha * 0.78F);
                drawEnergySphere(pose, shellVc, shellR * 0.82F, -tAge * 13.5F,
                        0.34F, 0.96F, 1.0F, shellAlpha * 0.95F);
            } else {
                drawEnergySphere(pose, shellVc, shellR, tAge * 9.0F + b.seedAngle,
                        0.86F, 0.52F, 1.0F, shellAlpha);
            }
        }

        // 3. 6 道空间碎裂锋芒四散射出
        VertexConsumer shardVc = buffers.getBuffer(shardType);
        float shardLife = 1.0F - Mth.clamp((u - 0.08F) / 0.72F, 0.0F, 1.0F);
        if (shardLife > 0.02F) {
            float travel = Mth.lerp(easeCubic, 0.35F, 3.65F * scaleMul);
            for (int i = 0; i < 6; i++) {
                float azim = b.seedAngle + i * 60.0F + (i % 2 == 0 ? 12.0F : -12.0F);
                float elev = 18.0F + (i % 3) * 18.0F;
                float sr;
                float sg;
                float sb;
                if (b.variant == VARIANT_ENCHANTED) {
                    boolean cyan = (i % 2 == 0);
                    sr = cyan ? 0.42F : 0.90F;
                    sg = cyan ? 0.96F : 0.62F;
                    sb = 1.0F;
                } else {
                    sr = 0.94F;
                    sg = 0.72F;
                    sb = 1.0F;
                }
                drawShardRay(pose, shardVc, azim, elev, travel, 0.42F * scaleMul, 1.35F * scaleMul,
                        sr, sg, sb, shardLife);
            }
        }

        // 4. 野生专属：3 道 120° 交错立体世界裂缝撕裂虚空
        if (b.variant == VARIANT_WILD && u < 0.95F) {
            VertexConsumer riftVc = buffers.getBuffer(riftType);
            float riftGrow = smoothstep(0.0F, 0.22F, u);
            float riftShrink = 1.0F - smoothstep(0.55F, 0.95F, u);
            float riftScale = riftGrow * riftShrink;
            if (riftScale > 0.02F) {
                for (int i = 0; i < 3; i++) {
                    float yawDeg = b.seedAngle + i * 120.0F;
                    float distOut = 0.75F * riftGrow;
                    float width = 1.55F * (0.45F + 0.55F * riftScale);
                    float height = 3.85F * (0.35F + 0.65F * riftGrow) * (0.4F + 0.6F * riftShrink);
                    drawWorldRift(pose, riftVc, yawDeg, distOut, width, height, 1.0F * riftShrink);
                }
            }
        }

        // 5. 附魔专属：前 6 tick 高空正交立体虚空落雷柱（闪电劈过！）
        if (b.variant == VARIANT_ENCHANTED && tAge < IMPLODE_TICKS + 6.5F) {
            float boltU = Mth.clamp((tAge - IMPLODE_TICKS) / 6.5F, 0.0F, 1.0F);
            float boltAlpha = 1.0F - boltU * boltU;
            float boltW = Mth.lerp(boltU, 2.35F, 0.75F);
            float jitterYaw = b.seedAngle + Mth.sin(tAge * 9.0F) * 14.0F;
            VertexConsumer boltVc = buffers.getBuffer(boltType);
            drawCrossLightningBolt(pose, boltVc, jitterYaw, boltW, 14.5F, boltAlpha);
        }
    }

    // ---------------------------------------------------------------- 基础几何发射器（pushPose/popPose 严密配对）

    private static void drawTiltedRing(PoseStack pose, VertexConsumer vc, float radius,
                                       float yawDeg, float tiltDeg, float spinDeg,
                                       float r, float g, float b, float alpha) {
        if (alpha <= 0.01F || radius <= 0.02F) {
            return;
        }
        pose.pushPose();
        pose.translate(0.0D, 0.45D, 0.0D);
        pose.mulPose(Axis.YP.rotationDegrees(yawDeg));
        pose.mulPose(Axis.XP.rotationDegrees(tiltDeg));
        pose.mulPose(Axis.YP.rotationDegrees(spinDeg));
        emitFlatQuad(pose, vc, radius, r, g, b, alpha);
        pose.popPose();
    }

    /** 绘制 8×14 双面经纬能量球壳（带中心微抬，不埋进地里）。 */
    private static void drawEnergySphere(PoseStack pose, VertexConsumer vc, float radius, float spinDeg,
                                         float r, float g, float b, float alpha) {
        if (alpha <= 0.01F || radius <= 0.02F) {
            return;
        }
        pose.pushPose();
        pose.translate(0.0D, Math.min(0.65D, radius * 0.45D), 0.0D);
        pose.mulPose(Axis.YP.rotationDegrees(spinDeg));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();

        int cr = Math.round(r * 255.0F);
        int cg = Math.round(g * 255.0F);
        int cb = Math.round(b * 255.0F);
        int ca = Mth.clamp(Math.round(alpha * 255.0F), 0, 255);

        final int latSegs = 8;
        final int lonSegs = 14;
        for (int i = 0; i < latSegs; i++) {
            float v0 = i / (float) latSegs;
            float v1 = (i + 1) / (float) latSegs;
            float phi0 = (v0 - 0.5F) * Mth.PI;
            float phi1 = (v1 - 0.5F) * Mth.PI;
            float y0 = radius * Mth.sin(phi0);
            float y1 = radius * Mth.sin(phi1);
            float c0 = radius * Mth.cos(phi0);
            float c1 = radius * Mth.cos(phi1);

            for (int j = 0; j < lonSegs; j++) {
                float u0 = j / (float) lonSegs;
                float u1 = (j + 1) / (float) lonSegs;
                float th0 = u0 * Mth.TWO_PI;
                float th1 = u1 * Mth.TWO_PI;

                float x00 = c0 * Mth.cos(th0);
                float z00 = c0 * Mth.sin(th0);
                float x01 = c0 * Mth.cos(th1);
                float z01 = c0 * Mth.sin(th1);
                float x10 = c1 * Mth.cos(th0);
                float z10 = c1 * Mth.sin(th0);
                float x11 = c1 * Mth.cos(th1);
                float z11 = c1 * Mth.sin(th1);

                // 正面与背面均提交，确保内外双面通透可见
                vertex(vc, m, n, x00, y0, z00, u0, v0, cr, cg, cb, ca);
                vertex(vc, m, n, x01, y0, z01, u1, v0, cr, cg, cb, ca);
                vertex(vc, m, n, x11, y1, z11, u1, v1, cr, cg, cb, ca);
                vertex(vc, m, n, x10, y1, z10, u0, v1, cr, cg, cb, ca);

                vertex(vc, m, n, x10, y1, z10, u0, v1, cr, cg, cb, ca);
                vertex(vc, m, n, x11, y1, z11, u1, v1, cr, cg, cb, ca);
                vertex(vc, m, n, x01, y0, z01, u1, v0, cr, cg, cb, ca);
                vertex(vc, m, n, x00, y0, z00, u0, v0, cr, cg, cb, ca);
            }
        }
        pose.popPose();
    }

    /** 绘制沿空间射出的十字立体刀芒裂片。 */
    private static void drawShardRay(PoseStack pose, VertexConsumer vc, float azimDeg, float elevDeg,
                                     float distOut, float halfW, float length,
                                     float r, float g, float b, float alpha) {
        if (alpha <= 0.01F) {
            return;
        }
        pose.pushPose();
        pose.translate(0.0D, 0.55D, 0.0D);
        pose.mulPose(Axis.YP.rotationDegrees(azimDeg));
        pose.mulPose(Axis.XP.rotationDegrees(-elevDeg));
        pose.translate(0.0D, 0.0D, distOut);
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();

        int cr = Math.round(r * 255.0F);
        int cg = Math.round(g * 255.0F);
        int cb = Math.round(b * 255.0F);
        int ca = Mth.clamp(Math.round(alpha * 255.0F), 0, 255);

        // 两片正交竖平面十字，360° 视角都不变扁（尖头指向 +Z 飞出方向，即贴图 v=0）
        emitVerticalDoubleQuad(vc, m, n, -halfW, halfW, 0.0F, length, 0.0F, cr, cg, cb, ca, true);
        pose.mulPose(Axis.ZP.rotationDegrees(90.0F));
        Matrix4f m2 = pose.last().pose();
        Matrix3f n2 = pose.last().normal();
        emitVerticalDoubleQuad(vc, m2, n2, -halfW, halfW, 0.0F, length, 0.0F, cr, cg, cb, ca, true);
        pose.popPose();
    }

    /** 野生专属：绕中心向外展开的竖直立体世界裂缝。 */
    private static void drawWorldRift(PoseStack pose, VertexConsumer vc, float yawDeg, float distOut,
                                      float width, float height, float alpha) {
        if (alpha <= 0.01F || width <= 0.02F || height <= 0.02F) {
            return;
        }
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(yawDeg));
        pose.translate(0.0D, height * 0.42D, distOut);
        pose.mulPose(Axis.XP.rotationDegrees(12.0F));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float hw = width * 0.5F;
        float hh = height * 0.5F;
        int ca = Mth.clamp(Math.round(alpha * 255.0F), 0, 255);

        // 正反双面，正中切线切面任意角度不隐身
        vertex(vc, m, n, -hw, -hh, 0.0F, 0.0F, 1.0F, 255, 255, 255, ca);
        vertex(vc, m, n, hw, -hh, 0.0F, 1.0F, 1.0F, 255, 255, 255, ca);
        vertex(vc, m, n, hw, hh, 0.0F, 1.0F, 0.0F, 255, 255, 255, ca);
        vertex(vc, m, n, -hw, hh, 0.0F, 0.0F, 0.0F, 255, 255, 255, ca);

        vertex(vc, m, n, -hw, hh, 0.0F, 0.0F, 0.0F, 255, 255, 255, ca);
        vertex(vc, m, n, hw, hh, 0.0F, 1.0F, 0.0F, 255, 255, 255, ca);
        vertex(vc, m, n, hw, -hh, 0.0F, 1.0F, 1.0F, 255, 255, 255, ca);
        vertex(vc, m, n, -hw, -hh, 0.0F, 0.0F, 1.0F, 255, 255, 255, ca);
        pose.popPose();
    }

    /** 附魔专属：90° 正交十字高空虚空落雷柱（保留贴图原汁原味冰青×紫白双色）。 */
    private static void drawCrossLightningBolt(PoseStack pose, VertexConsumer vc, float yawDeg,
                                               float width, float height, float alpha) {
        if (alpha <= 0.01F) {
            return;
        }
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(yawDeg));
        float hw = width * 0.5F;
        int ca = Mth.clamp(Math.round(alpha * 255.0F), 0, 255);

        for (int k = 0; k < 2; k++) {
            if (k == 1) {
                pose.mulPose(Axis.YP.rotationDegrees(90.0F));
            }
            Matrix4f m = pose.last().pose();
            Matrix3f n = pose.last().normal();
            // y 从 -0.2 到 height，v 从 1 (底落点) 到 0 (高空顶端)
            vertex(vc, m, n, -hw, -0.2F, 0.0F, 0.0F, 1.0F, 255, 255, 255, ca);
            vertex(vc, m, n, hw, -0.2F, 0.0F, 1.0F, 1.0F, 255, 255, 255, ca);
            vertex(vc, m, n, hw, height, 0.0F, 1.0F, 0.0F, 255, 255, 255, ca);
            vertex(vc, m, n, -hw, height, 0.0F, 0.0F, 0.0F, 255, 255, 255, ca);

            vertex(vc, m, n, -hw, height, 0.0F, 0.0F, 0.0F, 255, 255, 255, ca);
            vertex(vc, m, n, hw, height, 0.0F, 1.0F, 0.0F, 255, 255, 255, ca);
            vertex(vc, m, n, hw, -0.2F, 0.0F, 1.0F, 1.0F, 255, 255, 255, ca);
            vertex(vc, m, n, -hw, -0.2F, 0.0F, 0.0F, 1.0F, 255, 255, 255, ca);
        }
        pose.popPose();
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

    private static void emitVerticalDoubleQuad(VertexConsumer vc, Matrix4f m, Matrix3f n,
                                               float x0, float x1, float z0, float z1, float y,
                                               int cr, int cg, int cb, int ca, boolean tipForward) {
        float vTip = tipForward ? 0.0F : 1.0F;
        float vTail = tipForward ? 1.0F : 0.0F;
        vertex(vc, m, n, x0, y, z0, 0.0F, vTail, cr, cg, cb, ca);
        vertex(vc, m, n, x1, y, z0, 1.0F, vTail, cr, cg, cb, ca);
        vertex(vc, m, n, x1, y, z1, 1.0F, vTip, cr, cg, cb, ca);
        vertex(vc, m, n, x0, y, z1, 0.0F, vTip, cr, cg, cb, ca);

        vertex(vc, m, n, x0, y, z1, 0.0F, vTip, cr, cg, cb, ca);
        vertex(vc, m, n, x1, y, z1, 1.0F, vTip, cr, cg, cb, ca);
        vertex(vc, m, n, x1, y, z0, 1.0F, vTail, cr, cg, cb, ca);
        vertex(vc, m, n, x0, y, z0, 0.0F, vTail, cr, cg, cb, ca);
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

    private static final class ActiveBlast {
        final double x;
        final double y;
        final double z;
        final int variant;
        final int maxAge;
        final float seedAngle;
        int age;

        private ActiveBlast(double x, double y, double z, int variant, int maxAge, float seedAngle) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.variant = variant;
            this.maxAge = maxAge;
            this.seedAngle = seedAngle;
        }
    }
}
