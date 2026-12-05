package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.VoidExplosionEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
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
 * 虚空爆炸立体演出（纯粹黑紫星渊坍缩 → 星渊爆裂）：
 * <ul>
 *   <li>彻底摆脱旧版 {@code void_bolt_white.png} 单像素染色平圈，改用专属黑紫锯齿冲击环与奇点裂隙贴图；</li>
 *   <li><b>前 24% 坍缩期</b>：地面星渊环高速旋转急缩，中心面向镜头的黑紫奇点收束蓄能；</li>
 *   <li><b>后 76% 爆裂期</b>：地面主冲击波环 + 24° 倾斜立体次环 + 内层余波环交错炸开，中心奇点星爆一闪即收（防糊屏）；</li>
 *   <li>纯 MC 1.20.1 原生管线绘制，零第三方依赖、零实体同步字段改动。</li>
 * </ul>
 */
public class VoidExplosionRenderer extends EntityRenderer<VoidExplosionEntity> {

    private static final ResourceLocation RING_TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/void_explosion_ring.png");
    private static final ResourceLocation CORE_TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/void_explosion_core.png");

    private static final int FULL_LIGHT = 0xF000F0;
    private static final float IMPLODE_END = 0.24F;

    public VoidExplosionRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(VoidExplosionEntity entity) {
        return RING_TEXTURE;
    }

    @Override
    public void render(VoidExplosionEntity entity, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        float age = entity.getAge() + partialTick;
        float progress = Mth.clamp(age / (float) VoidExplosionEntity.MAX_AGE, 0.0F, 1.0F);
        if (progress >= 1.0F) {
            return;
        }

        // 基于实体 ID 错开倾斜副环的偏航角，让每次爆炸的立体斜环朝向各不相同
        float tiltYaw = ((entity.getId() * 53) % 360);

        pose.pushPose();
        // 保持相对原点微抬 0.30 格，贴脸爆炸时环面不会包裹摄像机中心
        pose.translate(0.0D, 0.30D, 0.0D);

        VertexConsumer ringConsumer = buffers.getBuffer(RenderType.entityTranslucent(RING_TEXTURE));

        if (progress < IMPLODE_END) {
            float t = progress / IMPLODE_END;
            float easeIn = t * t;
            float implodeRadius = Mth.lerp(easeIn, 2.50F, 0.35F);
            float alpha = Mth.clamp(0.35F + 0.65F * t, 0.0F, 1.0F);
            float spinDeg = -age * 16.0F;

            // 收束主环（深紫微泛白亮）
            drawHorizontalRing(pose, ringConsumer, implodeRadius, spinDeg, 0.90F, 0.78F, 1.0F, alpha);
            // 同步收束的倾斜辅助环
            drawTiltedRing(pose, ringConsumer, implodeRadius * 0.78F, tiltYaw, 24.0F, -spinDeg * 1.25F,
                    0.76F, 0.56F, 1.0F, alpha * 0.72F);

            // 中心黑紫奇点蓄能收束
            VertexConsumer coreConsumer = buffers.getBuffer(RenderType.entityTranslucent(CORE_TEXTURE));
            float coreSize = Mth.lerp(t, 1.65F, 0.75F);
            drawCameraCore(pose, coreConsumer, coreSize, -spinDeg * 0.5F, 0.95F, 0.85F, 1.0F,
                    Mth.clamp(0.45F + 0.55F * t, 0.0F, 1.0F));
        } else {
            float t = (progress - IMPLODE_END) / (1.0F - IMPLODE_END);
            float easeOut = 1.0F - (1.0F - t) * (1.0F - t);
            float fade = 1.0F - Mth.clamp((t - 0.12F) / 0.88F, 0.0F, 1.0F);
            float spinDeg = age * 9.5F;

            // 1) 地面主星渊冲击波环（纯粹黑紫强对比）
            float mainRadius = Mth.lerp(easeOut, 0.45F, 3.60F);
            drawHorizontalRing(pose, ringConsumer, mainRadius, spinDeg, 1.0F, 1.0F, 1.0F, fade);

            // 2) 倾斜 24° 立体空间撕裂副环（反向旋转）
            float tiltedRadius = Mth.lerp(easeOut, 0.35F, 2.75F);
            drawTiltedRing(pose, ringConsumer, tiltedRadius, tiltYaw, 24.0F, -spinDeg * 1.35F,
                    0.92F, 0.78F, 1.0F, fade * 0.85F);

            // 3) 内层高速紫白余波环
            float innerRadius = Mth.lerp(easeOut, 0.25F, 2.15F);
            drawHorizontalRing(pose, ringConsumer, innerRadius, spinDeg * 1.8F + 45.0F,
                    1.0F, 0.92F, 1.0F, fade * 0.75F);

            // 4) 中心黑紫奇点裂隙星爆：前半段暴涨一闪即散，避免遮挡视野
            if (t < 0.55F) {
                float coreT = t / 0.55F;
                float coreSize = Mth.lerp(1.0F - (1.0F - coreT) * (1.0F - coreT), 0.85F, 2.85F);
                float coreAlpha = 1.0F - coreT * coreT;
                VertexConsumer coreConsumer = buffers.getBuffer(RenderType.entityTranslucent(CORE_TEXTURE));
                drawCameraCore(pose, coreConsumer, coreSize, spinDeg * 0.4F, 1.0F, 1.0F, 1.0F, coreAlpha);
            }
        }

        pose.popPose();
        super.render(entity, yaw, partialTick, pose, buffers, light);
    }

    private void drawHorizontalRing(PoseStack pose, VertexConsumer consumer, float radius, float spinDeg,
                                    float r, float g, float b, float alpha) {
        if (alpha <= 0.01F || radius <= 0.02F) {
            return;
        }
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(spinDeg));
        emitDoubleSidedQuad(pose, consumer, radius, r, g, b, alpha);
        pose.popPose();
    }

    private void drawTiltedRing(PoseStack pose, VertexConsumer consumer, float radius,
                                float yawDeg, float tiltDeg, float spinDeg,
                                float r, float g, float b, float alpha) {
        if (alpha <= 0.01F || radius <= 0.02F) {
            return;
        }
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(yawDeg));
        pose.mulPose(Axis.XP.rotationDegrees(tiltDeg));
        pose.mulPose(Axis.YP.rotationDegrees(spinDeg));
        emitDoubleSidedQuad(pose, consumer, radius, r, g, b, alpha);
        pose.popPose();
    }

    private void drawCameraCore(PoseStack pose, VertexConsumer consumer, float size, float rollDeg,
                                float r, float g, float b, float alpha) {
        if (alpha <= 0.01F || size <= 0.02F) {
            return;
        }
        pose.pushPose();
        pose.mulPose(this.entityRenderDispatcher.cameraOrientation());
        pose.mulPose(Axis.ZP.rotationDegrees(rollDeg));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float half = size * 0.5F;
        int cr = Math.round(r * 255.0F);
        int cg = Math.round(g * 255.0F);
        int cb = Math.round(b * 255.0F);
        int ca = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));

        // 面向镜头的双面正方形（避免旋转后剔除）
        vertex(consumer, m, n, -half, -half, 0.0F, 0.0F, 1.0F, cr, cg, cb, ca);
        vertex(consumer, m, n, half, -half, 0.0F, 1.0F, 1.0F, cr, cg, cb, ca);
        vertex(consumer, m, n, half, half, 0.0F, 1.0F, 0.0F, cr, cg, cb, ca);
        vertex(consumer, m, n, -half, half, 0.0F, 0.0F, 0.0F, cr, cg, cb, ca);
        pose.popPose();
    }

    private static void emitDoubleSidedQuad(PoseStack pose, VertexConsumer consumer, float radius,
                                            float r, float g, float b, float alpha) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        int cr = Math.round(r * 255.0F);
        int cg = Math.round(g * 255.0F);
        int cb = Math.round(b * 255.0F);
        int ca = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));

        // 正面（朝上 +Y）
        vertex(consumer, m, n, -radius, 0.0F, radius, 0.0F, 1.0F, cr, cg, cb, ca);
        vertex(consumer, m, n, radius, 0.0F, radius, 1.0F, 1.0F, cr, cg, cb, ca);
        vertex(consumer, m, n, radius, 0.0F, -radius, 1.0F, 0.0F, cr, cg, cb, ca);
        vertex(consumer, m, n, -radius, 0.0F, -radius, 0.0F, 0.0F, cr, cg, cb, ca);
        // 背面（朝下 -Y，确保仰视斜环或地面环永不被剔除）
        vertex(consumer, m, n, -radius, 0.0F, -radius, 0.0F, 0.0F, cr, cg, cb, ca);
        vertex(consumer, m, n, radius, 0.0F, -radius, 1.0F, 0.0F, cr, cg, cb, ca);
        vertex(consumer, m, n, radius, 0.0F, radius, 1.0F, 1.0F, cr, cg, cb, ca);
        vertex(consumer, m, n, -radius, 0.0F, radius, 0.0F, 1.0F, cr, cg, cb, ca);
    }

    private static void vertex(VertexConsumer consumer, Matrix4f m, Matrix3f n,
                               float x, float y, float z, float u, float v,
                               int r, int g, int b, int a) {
        consumer.vertex(m, x, y, z)
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(FULL_LIGHT)
                .normal(n, 0.0F, 1.0F, 0.0F)
                .endVertex();
    }
}
