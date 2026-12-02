package com.goetyarcana.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.projectile.AbstractArrow;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 灵魂箭（Soul Arrow）华丽自发光实体渲染器（MC 1.20.1 / Forge）。
 * 100% 复用原版 32x32 Arrow UV（textures/entity/projectiles/soul_arrow.png），
 * 升级为：
 * - 整体微放大 1.22x，比普通木箭更修长醒目；
 * - Pass 1：全亮半透明炽白灵魂箭芯（暗处/末地不发黑）；
 * - Pass 2：径向 1.38x 脉动灵魂青外光晕壳，飞过夜空如破空冰蓝光矛！
 */
public class SoulArrowRenderer<T extends AbstractArrow> extends EntityRenderer<T> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("goetyarcana", "textures/entity/projectiles/soul_arrow.png");

    public SoulArrowRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        poseStack.pushPose();

        // 与原版 ArrowRenderer 完全一致的飞行朝向与命中抖动
        poseStack.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTick, entity.yRotO, entity.getYRot()) - 90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partialTick, entity.xRotO, entity.getXRot())));
        float shake = (float) entity.shakeTime - partialTick;
        if (shake > 0.0F) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(-Mth.sin(shake * 3.0F) * shake));
        }
        poseStack.mulPose(Axis.XP.rotationDegrees(45.0F));

        // 基准缩放：比原版 0.05625F 放大 1.22x，更修长醒目
        float baseScale = 0.05625F * 1.22F;
        poseStack.scale(baseScale, baseScale, baseScale);
        poseStack.translate(-4.0F, 0.0F, 0.0F);

        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));

        // Pass 1：全亮灵魂箭本体（通透冰蓝白，alpha = 0.90）
        drawArrowMesh(poseStack, vc, 235, 250, 255, 230);

        // Pass 2：脉动灵魂青外光晕壳（径向扩张 1.38x，飞过夜空极醒目）
        float age = entity.tickCount + partialTick;
        int haloAlpha = (int) ((0.30F + 0.08F * Mth.sin(age * 0.9F)) * 255.0F);
        poseStack.pushPose();
        poseStack.scale(1.06F, 1.38F, 1.38F);
        drawArrowMesh(poseStack, vc, 110, 232, 255, haloAlpha);
        poseStack.popPose();

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    /** 绘制标准 32x32 Arrow UV 十字交叉箭片 + 十字箭尾端面 */
    private void drawArrowMesh(PoseStack poseStack, VertexConsumer vc, int r, int g, int b, int a) {
        PoseStack.Pose last = poseStack.last();
        Matrix4f mat = last.pose();
        Matrix3f norm = last.normal();

        // 箭尾十字端面 (UV: 0..5, 5..10)
        vertex(mat, norm, vc, -7, -2, -2, 0.0F,      0.15625F, -1, 0, 0, r, g, b, a);
        vertex(mat, norm, vc, -7, -2,  2, 0.15625F,  0.15625F, -1, 0, 0, r, g, b, a);
        vertex(mat, norm, vc, -7,  2,  2, 0.15625F,  0.3125F,  -1, 0, 0, r, g, b, a);
        vertex(mat, norm, vc, -7,  2, -2, 0.0F,      0.3125F,  -1, 0, 0, r, g, b, a);

        vertex(mat, norm, vc, -7,  2, -2, 0.0F,      0.15625F,  1, 0, 0, r, g, b, a);
        vertex(mat, norm, vc, -7,  2,  2, 0.15625F,  0.15625F,  1, 0, 0, r, g, b, a);
        vertex(mat, norm, vc, -7, -2,  2, 0.15625F,  0.3125F,   1, 0, 0, r, g, b, a);
        vertex(mat, norm, vc, -7, -2, -2, 0.0F,      0.3125F,   1, 0, 0, r, g, b, a);

        // 4 面正反交叉箭身片 (UV: 0..16, 0..5)
        for (int j = 0; j < 4; j++) {
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            last = poseStack.last();
            mat = last.pose();
            norm = last.normal();
            vertex(mat, norm, vc, -8, -2, 0, 0.0F, 0.0F,     0, 1, 0, r, g, b, a);
            vertex(mat, norm, vc,  8, -2, 0, 0.5F, 0.0F,     0, 1, 0, r, g, b, a);
            vertex(mat, norm, vc,  8,  2, 0, 0.5F, 0.15625F, 0, 1, 0, r, g, b, a);
            vertex(mat, norm, vc, -8,  2, 0, 0.0F, 0.15625F, 0, 1, 0, r, g, b, a);
        }
    }

    private static void vertex(Matrix4f mat, Matrix3f norm, VertexConsumer vc,
                               int x, int y, int z, float u, float v,
                               int nx, int ny, int nz, int r, int g, int b, int a) {
        vc.vertex(mat, (float) x, (float) y, (float) z)
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(norm, (float) nx, (float) ny, (float) nz)
                .endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return TEXTURE;
    }
}
