package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.VoidScytheBalance;
import com.goetyarcana.entity.ScytheWaveEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 虚空镰刀右键蓄力波 3D 立体渲染器（A+B+C 合体版，零第三方库、零 Mixin）：
 *
 * <ul>
 *   <li>轻 / 中蓄（charge &lt; 0.85）：单道 3D 立体弯曲新月裂空刃（漆黑空间断层芯 + 跳动紫白电弧 + 暗紫残影）；</li>
 *   <li>满蓄终极态（charge &gt;= 0.85）：±35° 交错飞斩的 X 形双刃十字裂空波，交汇点爆开垂直双片十字星芒。</li>
 * </ul>
 */
public class ScytheWaveRenderer extends EntityRenderer<ScytheWaveEntity> {

    private static final ResourceLocation TEX_WAVE_CORE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/void_wave_core.png");
    private static final ResourceLocation TEX_WAVE_GLOW_STRIP =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/void_wave_glow_strip.png");
    private static final ResourceLocation TEX_WAVE_SPARK =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/void_wave_spark.png");

    private static final int WAVE_FRAMES = 4;
    private static final int WAVE_FRAME_TICKS = 2;
    private static final int CRESCENT_SEGMENTS = 18;
    private static final float FULL_CHARGE_THRESHOLD = 0.85F;

    public ScytheWaveRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(ScytheWaveEntity entity) {
        return TEX_WAVE_CORE;
    }

    @Override
    public void render(ScytheWaveEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        float tick = entity.tickCount + partialTick;
        float progress = Mth.clamp(tick / (float) VoidScytheBalance.WAVE_LIFETIME, 0.0F, 1.0F);
        float fade = 1.0F - progress * progress;
        // 起飞 2.5 tick 平滑淡入，避免贴脸闪现
        float appear = Mth.clamp(tick / 2.5F, 0.0F, 1.0F);
        float alphaScale = fade * appear;

        double distance = entity.position().distanceTo(
                Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
        alphaScale *= Mth.clamp((float) ((distance - 1.0D) / 2.0D), 0.0F, 1.0F);
        if (alphaScale <= 0.005F) {
            return;
        }

        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
        float width = (float) entity.getWaveWidth();
        float height = (float) entity.getWaveHeight();
        float pulse = 1.0F + 0.045F * Mth.sin(tick * 0.85F);

        float halfW = width * 0.56F * pulse;
        float arcDepth = Math.max(0.85F, width * 0.40F);
        float bladeDepth = Math.max(0.62F, width * 0.30F);
        // 压薄立体拱脊为锐利刀背，避免从正后方看像厚重的飞碟/贝壳横截面
        float ridgeH = Mth.clamp(height * 0.085F, 0.045F, 0.095F);

        int baseFrame = Mth.floor(tick / WAVE_FRAME_TICKS) % WAVE_FRAMES;
        boolean fullCharge = entity.getCharge() >= FULL_CHARGE_THRESHOLD;

        poseStack.pushPose();
        // 让 local +Z 对齐实体飞行正前方
        poseStack.mulPose(Axis.YP.rotationDegrees(-entityYaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));

        if (!fullCharge) {
            // 轻 / 中蓄：单道 A+B 3D 立体黑芯电弧新月，自带 ±22° 斜斩倾角（连发左右交替）
            float baseTilt = (entity.getId() % 2 == 0) ? 22.0F : -22.0F;
            float roll = baseTilt + 2.5F * Mth.sin(tick * 0.18F);
            renderSingleCrescent(
                    poseStack, bufferSource, roll,
                    halfW, arcDepth, bladeDepth, ridgeH,
                    baseFrame, alphaScale, 0.52F
            );
        } else {
            // 满蓄终极态：A+B+C ±35° X 形双刃十字裂空波（两刃电弧错帧更生动）
            float sway = 2.0F * Mth.sin(tick * 0.16F);
            renderSingleCrescent(
                    poseStack, bufferSource, 35.0F + sway,
                    halfW * 1.02F, arcDepth, bladeDepth, ridgeH,
                    baseFrame, alphaScale, 0.48F
            );
            renderSingleCrescent(
                    poseStack, bufferSource, -35.0F - sway,
                    halfW * 1.02F, arcDepth, bladeDepth, ridgeH,
                    (baseFrame + 2) % WAVE_FRAMES, alphaScale, 0.48F
            );

            // 双刃正前方交汇点炽白十字星芒 + 外放闪电片（XY + XZ 双交叉平面）
            float sparkSize = Math.max(0.68F, width * 0.30F) * (1.0F + 0.12F * Mth.sin(tick * 0.90F));
            float sparkZ = arcDepth * 0.88F;
            renderIntersectionSpark(poseStack, bufferSource, sparkZ, sparkSize, alphaScale);
        }

        poseStack.popPose();
    }

    /** 渲染单道完整 3D 立体新月波：暗紫残影 + Pass 1 漆黑裂隙芯 + Pass 2 跳动电弧与炽白外锋 */
    private static void renderSingleCrescent(PoseStack poseStack, MultiBufferSource bufferSource,
                                             float rollDeg, float halfW, float arcDepth,
                                             float bladeDepth, float ridgeH,
                                             int frame, float alphaScale, float trailBackOffset) {
        float v0 = frame / (float) WAVE_FRAMES;
        float v1 = (frame + 1) / (float) WAVE_FRAMES;

        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(rollDeg));

        // 0) 飞行后方暗紫残影新月，拉出高速破空残迹
        poseStack.pushPose();
        poseStack.translate(0.0F, 0.0F, -trailBackOffset);
        drawCrescentMesh(
                poseStack, bufferSource.getBuffer(RenderType.eyes(TEX_WAVE_GLOW_STRIP)),
                halfW * 0.88F, arcDepth * 0.88F, bladeDepth * 0.85F, ridgeH * 0.75F,
                v0, v1, 138, 72, 235, Mth.clamp((int) (alphaScale * 72.0F), 0, 255)
        );
        poseStack.popPose();

        // 1) Pass 1：漆黑吞光空间断层裂隙芯（entityTranslucent，强力压暗背景）
        drawCrescentMesh(
                poseStack, bufferSource.getBuffer(RenderType.entityTranslucent(TEX_WAVE_CORE)),
                halfW, arcDepth, bladeDepth, ridgeH,
                0.0F, 1.0F, 255, 255, 255, Mth.clamp((int) (alphaScale * 242.0F), 0, 255)
        );

        // 2) Pass 2：当前帧炽白亮紫外锋 + 跳动紫白电弧 + 脊线高光（eyes 纯黑底加法）
        drawCrescentMesh(
                poseStack, bufferSource.getBuffer(RenderType.eyes(TEX_WAVE_GLOW_STRIP)),
                halfW * 1.02F, arcDepth * 1.02F, bladeDepth * 1.05F, ridgeH * 1.08F,
                v0, v1, 255, 255, 255, Mth.clamp((int) (alphaScale * 250.0F), 0, 255)
        );

        poseStack.popPose();
    }

    /**
     * 构建 18 段双面 3D 立体弯曲新月曲面网格（上下双坡立体拱脊）。
     * UV 约定：u=0 左翼端 → u=1 右翼端；vTop 外刃前锋 → vBot 内缘尾迹。
     */
    private static void drawCrescentMesh(PoseStack poseStack, VertexConsumer vc,
                                         float halfW, float arcDepth, float maxBladeDepth, float ridgeHeight,
                                         float vTop, float vBot,
                                         int r, int g, int b, int a) {
        if (a <= 3) {
            return;
        }
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();

        for (int i = 0; i < CRESCENT_SEGMENTS; i++) {
            float u0 = i / (float) CRESCENT_SEGMENTS;
            float u1 = (i + 1) / (float) CRESCENT_SEGMENTS;

            float su0 = u0 * 2.0F - 1.0F;
            float su1 = u1 * 2.0F - 1.0F;

            float env0 = Math.max(0.02F, 1.0F - (float) Math.pow(Math.abs(su0), 1.65D));
            float env1 = Math.max(0.02F, 1.0F - (float) Math.pow(Math.abs(su1), 1.65D));

            float xF0 = su0 * halfW;
            float xF1 = su1 * halfW;
            float zF0 = (1.0F - su0 * su0) * arcDepth;
            float zF1 = (1.0F - su1 * su1) * arcDepth;

            float depth0 = Mth.lerp(env0, 0.12F, 1.0F) * maxBladeDepth;
            float depth1 = Mth.lerp(env1, 0.12F, 1.0F) * maxBladeDepth;
            float zB0 = zF0 - depth0;
            float zB1 = zF1 - depth1;

            float yR0 = ridgeHeight * env0;
            float yR1 = ridgeHeight * env1;

            // 上斜坡（前锋 y=0 → 后沿脊线 +yR），提交正反双面 Quad
            emitDualQuad(
                    vc, mat, norm,
                    xF0, 0.0F, zF0, u0, vTop,
                    xF1, 0.0F, zF1, u1, vTop,
                    xF1, yR1, zB1, u1, vBot,
                    xF0, yR0, zB0, u0, vBot,
                    r, g, b, a, 0.0F, 0.7071F, 0.7071F
            );

            // 下斜坡（前锋 y=0 → 后沿脊线 -yR），提交正反双面 Quad
            emitDualQuad(
                    vc, mat, norm,
                    xF0, 0.0F, zF0, u0, vTop,
                    xF1, 0.0F, zF1, u1, vTop,
                    xF1, -yR1, zB1, u1, vBot,
                    xF0, -yR0, zB0, u0, vBot,
                    r, g, b, a, 0.0F, -0.7071F, 0.7071F
            );
        }
    }

    /** 在 X 形双刃交汇正前方绘制 XY + XZ 正交双片炽白十字星芒 */
    private static void renderIntersectionSpark(PoseStack poseStack, MultiBufferSource bufferSource,
                                                float sparkZ, float halfSize, float alphaScale) {
        int a = Mth.clamp((int) (alphaScale * 252.0F), 0, 255);
        if (a <= 3) {
            return;
        }
        VertexConsumer vc = bufferSource.getBuffer(RenderType.eyes(TEX_WAVE_SPARK));

        poseStack.pushPose();
        poseStack.translate(0.0F, 0.0F, sparkZ);
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();

        // 1) XY 平面（正对/背对飞来方向可见）
        emitDualQuad(
                vc, mat, norm,
                -halfSize, -halfSize, 0.0F, 0.0F, 1.0F,
                halfSize, -halfSize, 0.0F, 1.0F, 1.0F,
                halfSize, halfSize, 0.0F, 1.0F, 0.0F,
                -halfSize, halfSize, 0.0F, 0.0F, 0.0F,
                255, 255, 255, a, 0.0F, 0.0F, 1.0F
        );

        // 2) XZ 平面（俯视/仰视/侧视可见）
        emitDualQuad(
                vc, mat, norm,
                -halfSize, 0.0F, -halfSize, 0.0F, 1.0F,
                halfSize, 0.0F, -halfSize, 1.0F, 1.0F,
                halfSize, 0.0F, halfSize, 1.0F, 0.0F,
                -halfSize, 0.0F, halfSize, 0.0F, 0.0F,
                255, 255, 255, a, 0.0F, 1.0F, 0.0F
        );

        poseStack.popPose();
    }

    private static void emitDualQuad(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                     float x0, float y0, float z0, float u0, float v0,
                                     float x1, float y1, float z1, float u1, float v1,
                                     float x2, float y2, float z2, float u2, float v2,
                                     float x3, float y3, float z3, float u3, float v3,
                                     int r, int g, int b, int a,
                                     float nx, float ny, float nz) {
        // 正面
        vertex(vc, mat, norm, x0, y0, z0, r, g, b, a, u0, v0, nx, ny, nz);
        vertex(vc, mat, norm, x1, y1, z1, r, g, b, a, u1, v1, nx, ny, nz);
        vertex(vc, mat, norm, x2, y2, z2, r, g, b, a, u2, v2, nx, ny, nz);
        vertex(vc, mat, norm, x3, y3, z3, r, g, b, a, u3, v3, nx, ny, nz);

        // 背面
        vertex(vc, mat, norm, x3, y3, z3, r, g, b, a, u3, v3, -nx, -ny, -nz);
        vertex(vc, mat, norm, x2, y2, z2, r, g, b, a, u2, v2, -nx, -ny, -nz);
        vertex(vc, mat, norm, x1, y1, z1, r, g, b, a, u1, v1, -nx, -ny, -nz);
        vertex(vc, mat, norm, x0, y0, z0, r, g, b, a, u0, v0, -nx, -ny, -nz);
    }

    private static void vertex(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                               float x, float y, float z,
                               int r, int g, int b, int a,
                               float u, float v,
                               float nx, float ny, float nz) {
        vc.vertex(mat, x, y, z)
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(norm, nx, ny, nz)
                .endVertex();
    }
}
