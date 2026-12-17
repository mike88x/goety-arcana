package com.goetyarcana.client.renderer;

import com.goetyarcana.client.model.IceBarrierPillarModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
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
 * 「玄冰壁柱（Glacial Barrier Pillar）」远距封路障碍实体渲染器（64x64）。
 * <p>修复 Y 轴翻转使 ~3 格高玄冰巨柱拔地而起，临消散前（106 ticks 后）附带轻微崩碎震颤；
 * 若在空中释放（下方无支撑方块），自动在壁柱底部渲染椭圆倒锥玄冰基座与宽幅旋转寒冰法阵。</p>
 */
public class IceBarrierPillarRenderer<T extends Entity> extends EntityRenderer<T> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("goetyarcana", "textures/entity/ice_barrier_pillar.png");
    private static final ResourceLocation WHITE_TEX =
            new ResourceLocation("minecraft", "textures/misc/white.png");

    private final IceBarrierPillarModel<T> model;

    public IceBarrierPillarRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.model = new IceBarrierPillarModel<>(ctx.bakeLayer(IceBarrierPillarModel.LAYER_LOCATION));
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float age = entity.tickCount + partialTick;
        float rise = Mth.clamp(age / 6.0F, 0.08F, 1.0F);
        float ease = 1.0F - (1.0F - rise) * (1.0F - rise);

        double shakeX = 0.0D;
        double shakeZ = 0.0D;
        float shrink = 1.0F;
        if (age > 106.0F) {
            float decay = Mth.clamp((age - 106.0F) / 14.0F, 0.0F, 1.0F);
            shakeX = Mth.sin(age * 2.7F) * 0.05D * (1.0F - decay * 0.3F);
            shakeZ = Mth.cos(age * 3.1F) * 0.05D * (1.0F - decay * 0.3F);
            shrink = Mth.clamp(1.0F - decay * 0.85F, 0.10F, 1.0F);
        }

        poseStack.pushPose();
        poseStack.translate(shakeX, 0.0D, shakeZ);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - Mth.lerp(partialTick, entity.yRotO, entity.getYRot())));

        if (isAirborne(entity)) {
            poseStack.pushPose();
            renderAirborneBase(poseStack, buffer, entity.getId(), age, ease, shrink);
            poseStack.popPose();
        }

        poseStack.scale(-1.20F, -1.25F * ease * shrink, 1.20F);

        this.model.setupAnim(entity, 0.0F, 0.0F, age, 0.0F, 0.0F);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));
        this.model.renderToBuffer(poseStack, vc, 0x00F000F0, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 0.94F);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    /** 实体下方 0.12~0.55 格均无碰撞箱时判定为悬空释放。 */
    private static boolean isAirborne(Entity entity) {
        BlockPos near = BlockPos.containing(entity.getX(), entity.getY() - 0.12D, entity.getZ());
        BlockPos deep = BlockPos.containing(entity.getX(), entity.getY() - 0.55D, entity.getZ());
        return entity.level().getBlockState(near).getCollisionShape(entity.level(), near).isEmpty()
                && entity.level().getBlockState(deep).getCollisionShape(entity.level(), deep).isEmpty();
    }

    /** 悬空时绘制贴合壁柱 16x10 底面的椭圆形 8 棱倒锥玄冰基座 + 宽幅旋转寒冰法阵。 */
    private static void renderAirborneBase(PoseStack poseStack, MultiBufferSource buffer,
                                           int entityId, float age, float ease, float shrink) {
        float scaleY = ease * shrink;
        float radial = Mth.clamp(ease, 0.25F, 1.0F) * (0.45F + 0.55F * shrink);
        float alpha = Mth.clamp(ease * shrink, 0.08F, 1.0F);
        int baseA = (int) (alpha * 224.0F);
        int runeA = (int) (alpha * 208.0F);
        if (baseA <= 4 && runeA <= 4) {
            return;
        }

        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(WHITE_TEX));
        PoseStack.Pose pose = poseStack.last();
        Matrix4f m4 = pose.pose();
        Matrix3f m3 = pose.normal();

        // 1. 立体椭圆形 8 棱倒锥玄冰基座
        int sides = 8;
        float rxTop = 0.80F * radial;
        float rzTop = 0.56F * radial;
        float rxMid = 0.72F * radial;
        float rzMid = 0.48F * radial;
        float yTop = 0.04F;
        float yMid = -0.12F;
        float yTip = -0.78F * scaleY;
        for (int i = 0; i < sides; i++) {
            float a0 = i * Mth.TWO_PI / sides;
            float a1 = (i + 1) * Mth.TWO_PI / sides;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            // 顶盖
            emitDoubleQuad(vc, m4, m3,
                    0.0F, yTop, 0.0F, 215, 245, 255, baseA,
                    c0 * rxTop, yTop, s0 * rzTop, 92, 196, 242, baseA,
                    c1 * rxTop, yTop, s1 * rzTop, 92, 196, 242, baseA,
                    0.0F, yTop, 0.0F, 215, 245, 255, baseA,
                    0.0F, 1.0F, 0.0F);
            // 椭圆冰台棱环
            emitDoubleQuad(vc, m4, m3,
                    c0 * rxTop, yTop, s0 * rzTop, 115, 212, 248, baseA,
                    c1 * rxTop, yTop, s1 * rzTop, 115, 212, 248, baseA,
                    c1 * rxMid, yMid, s1 * rzMid, 36, 110, 188, baseA,
                    c0 * rxMid, yMid, s0 * rzMid, 36, 110, 188, baseA,
                    c0, 0.25F, s0);
            // 倒锥尖身（深玄冰渐变为下尖极冰亮白）
            emitDoubleQuad(vc, m4, m3,
                    c0 * rxMid, yMid, s0 * rzMid, 34, 105, 182, baseA,
                    c1 * rxMid, yMid, s1 * rzMid, 34, 105, 182, baseA,
                    0.0F, yTip, 0.0F, 232, 252, 255, baseA,
                    0.0F, yTip, 0.0F, 232, 252, 255, baseA,
                    c0 * 0.7F, -0.7F, s0 * 0.7F);
        }

        // 2. 底座表面宽幅发光旋转寒冰法阵（24 段双环 + 六芒星）
        float runeY = 0.015F;
        float rot = age * 0.035F + (entityId % 5) * 0.7F;
        renderRuneRing(vc, m4, m3, runeY, 0.82F * radial, 0.94F * radial, 24, 145, 230, 255, runeA);
        renderRuneRing(vc, m4, m3, runeY, 0.68F * radial, 0.72F * radial, 24, 210, 248, 255, runeA);
        renderRuneHexagram(vc, m4, m3, runeY, 0.88F * radial, 0.048F * radial, rot, 215, 250, 255, runeA);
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
