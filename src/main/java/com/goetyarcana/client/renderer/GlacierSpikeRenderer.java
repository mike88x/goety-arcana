package com.goetyarcana.client.renderer;

import com.goetyarcana.client.model.GlacierSpikeModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 「凛冬冰刺（Glacier Spike）」地面突刺实体渲染器（32x32）。
 * <p>修复 Y 轴翻转确保粗壮多棱冰刺簇自地面破雪拔出，前 4 ticks 极速窜出，50 ticks 后平滑缩回消散；
 * 若在空中释放（下方无支撑方块），自动在脚下渲染立体倒锥冰晶基座与发光旋转寒冰法阵。</p>
 */
public class GlacierSpikeRenderer<T extends Entity> extends EntityRenderer<T> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("goetyarcana", "textures/entity/glacier_spike.png");
    private static final ResourceLocation WHITE_TEX =
            new ResourceLocation("minecraft", "textures/misc/white.png");

    private final GlacierSpikeModel<T> model;

    public GlacierSpikeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.model = new GlacierSpikeModel<>(ctx.bakeLayer(GlacierSpikeModel.LAYER_LOCATION));
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float age = entity.tickCount + partialTick;
        float emerge = Mth.clamp(age / 4.0F, 0.08F, 1.0F);
        float shrink = age > 50.0F ? Mth.clamp(1.0F - (age - 50.0F) / 10.0F, 0.05F, 1.0F) : 1.0F;
        float sy = emerge * shrink;

        poseStack.pushPose();
        poseStack.scale(-1.45F, -1.75F * sy, 1.45F);
        this.model.setupAnim(entity, 0.0F, 0.0F, age, 0.0F, 0.0F);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));
        this.model.renderToBuffer(poseStack, vc, 0x00F000F0, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 0.96F);
        poseStack.popPose();

        if (isAirborne(entity)) {
            poseStack.pushPose();
            renderAirborneBase(poseStack, buffer, entity.getId(), age, emerge, shrink, sy);
            poseStack.popPose();
        }
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    /** 实体下方 0.12~0.55 格均无碰撞箱时判定为悬空释放。 */
    private static boolean isAirborne(Entity entity) {
        BlockPos near = BlockPos.containing(entity.getX(), entity.getY() - 0.12D, entity.getZ());
        BlockPos deep = BlockPos.containing(entity.getX(), entity.getY() - 0.55D, entity.getZ());
        return entity.level().getBlockState(near).getCollisionShape(entity.level(), near).isEmpty()
                && entity.level().getBlockState(deep).getCollisionShape(entity.level(), deep).isEmpty();
    }

    /** 悬空时绘制 8 棱倒锥浮空冰基座 + 旋转寒冰六芒星法阵。 */
    private static void renderAirborneBase(PoseStack poseStack, MultiBufferSource buffer,
                                           int entityId, float age, float emerge, float shrink, float sy) {
        float radial = Mth.clamp(emerge, 0.20F, 1.0F) * (0.45F + 0.55F * shrink);
        float alpha = Mth.clamp(emerge * shrink, 0.08F, 1.0F);
        int baseA = (int) (alpha * 220.0F);
        int runeA = (int) (alpha * 210.0F);
        if (baseA <= 4 && runeA <= 4) {
            return;
        }

        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(WHITE_TEX));
        PoseStack.Pose pose = poseStack.last();
        Matrix4f m4 = pose.pose();
        Matrix3f m3 = pose.normal();

        // 1. 立体 8 棱倒锥浮空冰基座（顶盖圆盘 + 冰台棱环 + 下收倒锥尖）
        int sides = 8;
        float rTop = 0.56F * radial;
        float rBezel = 0.58F * radial;
        float rMid = 0.50F * radial;
        float yTop = 0.04F;
        float yMid = -0.09F;
        float yTip = -0.56F * sy;
        for (int i = 0; i < sides; i++) {
            float a0 = i * Mth.TWO_PI / sides;
            float a1 = (i + 1) * Mth.TWO_PI / sides;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            // 顶盖
            emitDoubleQuad(vc, m4, m3,
                    0.0F, yTop, 0.0F, 225, 250, 255, baseA,
                    c0 * rTop, yTop, s0 * rTop, 110, 210, 250, baseA,
                    c1 * rTop, yTop, s1 * rTop, 110, 210, 250, baseA,
                    0.0F, yTop, 0.0F, 225, 250, 255, baseA,
                    0.0F, 1.0F, 0.0F);
            // 冰台棱环
            emitDoubleQuad(vc, m4, m3,
                    c0 * rBezel, yTop, s0 * rBezel, 130, 225, 255, baseA,
                    c1 * rBezel, yTop, s1 * rBezel, 130, 225, 255, baseA,
                    c1 * rMid, yMid, s1 * rMid, 48, 135, 210, baseA,
                    c0 * rMid, yMid, s0 * rMid, 48, 135, 210, baseA,
                    c0, 0.25F, s0);
            // 倒锥尖身（深冰蓝向尖端极冰亮白渐变）
            emitDoubleQuad(vc, m4, m3,
                    c0 * rMid, yMid, s0 * rMid, 45, 128, 205, baseA,
                    c1 * rMid, yMid, s1 * rMid, 45, 128, 205, baseA,
                    0.0F, yTip, 0.0F, 232, 252, 255, baseA,
                    0.0F, yTip, 0.0F, 232, 252, 255, baseA,
                    c0 * 0.7F, -0.7F, s0 * 0.7F);
        }

        // 2. 底座表面发光旋转寒冰法阵（24 段双环 + 六芒星）
        float runeY = 0.015F;
        float rot = age * 0.05F + (entityId % 7) * 0.6F;
        renderRuneRing(vc, m4, m3, runeY, 0.64F * radial, 0.74F * radial, 24, 150, 235, 255, runeA);
        renderRuneRing(vc, m4, m3, runeY, 0.53F * radial, 0.57F * radial, 24, 210, 248, 255, runeA);
        renderRuneHexagram(vc, m4, m3, runeY, 0.68F * radial, 0.042F * radial, rot, 215, 250, 255, runeA);
    }

    private static void renderRuneRing(VertexConsumer vc, Matrix4f m4, Matrix3f m3,
                                       float y, float rIn, float rOut, int segs,
                                       int r, int g, int b, int a) {
        if (a <= 4 || rOut <= 0.05F) {
            return;
        }
        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs;
            float a1 = (i + 1) * Mth.TWO_PI / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            emitDoubleQuad(vc, m4, m3,
                    c0 * rIn, y, s0 * rIn, r, g, b, a,
                    c0 * rOut, y, s0 * rOut, r, g, b, a,
                    c1 * rOut, y, s1 * rOut, r, g, b, a,
                    c1 * rIn, y, s1 * rIn, r, g, b, a,
                    0.0F, 1.0F, 0.0F);
        }
    }

    private static void renderRuneHexagram(VertexConsumer vc, Matrix4f m4, Matrix3f m3,
                                           float y, float radius, float lineWidth, float rot,
                                           int r, int g, int b, int a) {
        if (a <= 4 || radius <= 0.05F) {
            return;
        }
        float halfW = lineWidth * 0.5F;
        for (int tri = 0; tri < 2; tri++) {
            float base = rot + tri * (Mth.PI / 3.0F);
            for (int e = 0; e < 3; e++) {
                float a0 = base + e * (Mth.TWO_PI / 3.0F);
                float a1 = base + ((e + 1) % 3) * (Mth.TWO_PI / 3.0F);
                float x0 = Mth.cos(a0) * radius;
                float z0 = Mth.sin(a0) * radius;
                float x1 = Mth.cos(a1) * radius;
                float z1 = Mth.sin(a1) * radius;
                float dx = x1 - x0;
                float dz = z1 - z0;
                float len = Mth.sqrt(dx * dx + dz * dz);
                if (len < 1.0E-4F) {
                    continue;
                }
                float nx = -dz / len * halfW;
                float nz = dx / len * halfW;
                emitDoubleQuad(vc, m4, m3,
                        x0 - nx, y, z0 - nz, r, g, b, a,
                        x0 + nx, y, z0 + nz, r, g, b, a,
                        x1 + nx, y, z1 + nz, r, g, b, a,
                        x1 - nx, y, z1 - nz, r, g, b, a,
                        0.0F, 1.0F, 0.0F);
            }
        }
    }

    private static void emitDoubleQuad(VertexConsumer vc, Matrix4f m4, Matrix3f m3,
                                       float x0, float y0, float z0, int r0, int g0, int b0, int a0,
                                       float x1, float y1, float z1, int r1, int g1, int b1, int a1,
                                       float x2, float y2, float z2, int r2, int g2, int b2, int a2,
                                       float x3, float y3, float z3, int r3, int g3, int b3, int a3,
                                       float nx, float ny, float nz) {
        int light = 0x00F000F0;
        vc.vertex(m4, x0, y0, z0).color(r0, g0, b0, a0).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, nx, ny, nz).endVertex();
        vc.vertex(m4, x1, y1, z1).color(r1, g1, b1, a1).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, nx, ny, nz).endVertex();
        vc.vertex(m4, x2, y2, z2).color(r2, g2, b2, a2).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, nx, ny, nz).endVertex();
        vc.vertex(m4, x3, y3, z3).color(r3, g3, b3, a3).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, nx, ny, nz).endVertex();

        vc.vertex(m4, x3, y3, z3).color(r3, g3, b3, a3).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, -nx, -ny, -nz).endVertex();
        vc.vertex(m4, x2, y2, z2).color(r2, g2, b2, a2).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, -nx, -ny, -nz).endVertex();
        vc.vertex(m4, x1, y1, z1).color(r1, g1, b1, a1).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, -nx, -ny, -nz).endVertex();
        vc.vertex(m4, x0, y0, z0).color(r0, g0, b0, a0).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, -nx, -ny, -nz).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return TEXTURE;
    }
}
