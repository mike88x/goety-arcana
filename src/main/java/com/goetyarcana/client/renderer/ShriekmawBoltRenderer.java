package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.fx.ShriekPhase3FX;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * 「骸啸裂颚（Shriekmaw）」重炮弹通用 3D 渲染器（V5 新增）。
 * <p>采用泛型 {@code <T extends Entity>} 零耦合实现，可直接注册到任意炮弹实体类：</p>
 * <ul>
 *   <li>常规炮弹：黑铁暗紫 4 棱骸骨护壳 + 高速自旋炽白青高能魂核 + 涡流环 + 紫青彗星尾焰；</li>
 *   <li>格挡反噬充能弹（{@code isCurrentlyGlowing()} 或自动推断）：体积放大 1.42 倍，升级为炽紫暗金过载巨弹与双交叉电环。</li>
 * </ul>
 */
public class ShriekmawBoltRenderer<T extends Entity> extends EntityRenderer<T> {

    private static final ResourceLocation SHELL_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/item/shriekmaw_3d.png");

    public ShriekmawBoltRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return SHELL_TEX;
    }

    @Override
    protected int getBlockLightLevel(T entity, BlockPos pos) {
        return 15;
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        boolean charged = entity.isCurrentlyGlowing() || ShriekPhase3FX.inferBoltCharged(entity);
        float age = entity.tickCount + partialTick;
        float scale = charged ? 1.42F : 1.0F;

        Vec3 dir = entity.getDeltaMovement();
        if (dir.lengthSqr() < 1.0E-5D) {
            dir = entity.getViewVector(partialTick);
        }
        if (dir.lengthSqr() < 1.0E-5D) {
            dir = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            dir = dir.normalize();
        }
        Quaternionf align = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                (float) dir.x, (float) dir.y, (float) dir.z);

        poseStack.pushPose();
        poseStack.translate(0.0F, entity.getBbHeight() * 0.5F, 0.0F);
        poseStack.mulPose(align);
        poseStack.scale(scale, scale, scale);

        VertexConsumer lightVc = buffer.getBuffer(ShriekPhase3FX.getPureLightningType());
        VertexConsumer solidVc = buffer.getBuffer(ShriekPhase3FX.getSolidBladeType());

        // 1. 彗星尾焰拖尾（沿 -Z 后方绘制 6 段收束尾焰）
        renderTailFlame(lightVc, poseStack.last().pose(), charged, age);

        // 2. 高速自旋高能魂核（八面体，顺时针自旋）
        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(age * 28.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(age * 11.0F));
        renderSoulOctahedron(lightVc, poseStack.last().pose(), charged);
        poseStack.popPose();

        // 3. 反向旋转 4 片立体暗黑铁骸骨护棱/刃鳍
        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(-age * 16.0F));
        renderBoneShellFins(solidVc, lightVc, poseStack.last().pose(), charged);
        poseStack.popPose();

        // 4. 能量环晕（常规 1 圈倾斜青白涡流环；充能额外叠 2 圈交叉炽紫暗金过载环）
        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(age * 18.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(72.0F));
        emitEnergyRing(lightVc, poseStack.last().pose(), 0.34F, 0.055F,
                charged ? 0.96F : 0.45F, charged ? 0.52F : 0.96F, 1.0F, 0.90F);
        poseStack.popPose();

        if (charged) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(52.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(-age * 22.0F));
            emitEnergyRing(lightVc, poseStack.last().pose(), 0.44F, 0.065F,
                    1.00F, 0.80F, 0.32F, 0.88F);
            poseStack.popPose();

            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(-52.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(age * 26.0F));
            emitEnergyRing(lightVc, poseStack.last().pose(), 0.40F, 0.055F,
                    0.86F, 0.36F, 1.00F, 0.86F);
            poseStack.popPose();
        }

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void renderSoulOctahedron(VertexConsumer vc, Matrix4f mat, boolean charged) {
        float rXy = 0.16F;
        float rZ = 0.24F;
        int cr = charged ? 248 : 205;
        int cg = charged ? 175 : 252;
        int cb = 255;
        int er = charged ? 255 : 108;
        int eg = charged ? 210 : 238;
        int eb = charged ? 105 : 255;

        float[][] dirs = {
                {1.0F, 0.0F}, {0.0F, 1.0F}, {-1.0F, 0.0F}, {0.0F, -1.0F}
        };
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) & 3;
            float x0 = dirs[i][0] * rXy, y0 = dirs[i][1] * rXy;
            float x1 = dirs[j][0] * rXy, y1 = dirs[j][1] * rXy;

            // 前锥四面（+Z）
            vc.vertex(mat, 0.0F, 0.0F, rZ).color(cr, cg, cb, 250).endVertex();
            vc.vertex(mat, x0, y0, 0.0F).color(er, eg, eb, 235).endVertex();
            vc.vertex(mat, x1, y1, 0.0F).color(er, eg, eb, 235).endVertex();
            vc.vertex(mat, x1, y1, 0.0F).color(er, eg, eb, 235).endVertex();

            // 后锥四面（-Z）
            vc.vertex(mat, 0.0F, 0.0F, -rZ * 0.85F).color(er, eg, eb, 220).endVertex();
            vc.vertex(mat, x1, y1, 0.0F).color(cr, cg, cb, 235).endVertex();
            vc.vertex(mat, x0, y0, 0.0F).color(cr, cg, cb, 235).endVertex();
            vc.vertex(mat, x0, y0, 0.0F).color(cr, cg, cb, 235).endVertex();
        }
    }

    private static void renderBoneShellFins(VertexConsumer solidVc, VertexConsumer lightVc,
                                            Matrix4f mat, boolean charged) {
        int edgeR = charged ? 250 : 152;
        int edgeG = charged ? 165 : 246;
        int edgeB = 255;

        for (int i = 0; i < 4; i++) {
            float ang = i * ((float) Math.PI * 0.5F) + ((float) Math.PI * 0.25F);
            float ca = Mth.cos(ang), sa = Mth.sin(ang);
            float tx = -sa, ty = ca;

            float rIn = 0.14F, rOut = 0.30F, rMid = 0.23F;
            float zTip = 0.28F, zBack = -0.32F, zMid = 0.02F;
            float halfThick = 0.036F;

            // 骨棱外侧刃面（两片倾斜合脊）
            solidVc.vertex(mat, ca * rIn, sa * rIn, zTip).color(26, 18, 42, 240).endVertex();
            solidVc.vertex(mat, ca * rOut + tx * halfThick, sa * rOut + ty * halfThick, zMid).color(74, 96, 122, 240).endVertex();
            solidVc.vertex(mat, ca * rMid, sa * rMid, zBack).color(34, 30, 56, 240).endVertex();
            solidVc.vertex(mat, ca * rIn - tx * halfThick, sa * rIn - ty * halfThick, zMid).color(56, 70, 98, 240).endVertex();

            solidVc.vertex(mat, ca * rIn, sa * rIn, zTip).color(26, 18, 42, 240).endVertex();
            solidVc.vertex(mat, ca * rIn + tx * halfThick, sa * rIn + ty * halfThick, zMid).color(56, 70, 98, 240).endVertex();
            solidVc.vertex(mat, ca * rMid, sa * rMid, zBack).color(34, 30, 56, 240).endVertex();
            solidVc.vertex(mat, ca * rOut - tx * halfThick, sa * rOut - ty * halfThick, zMid).color(74, 96, 122, 240).endVertex();

            // 外刃发光细棱线
            lightVc.vertex(mat, ca * rIn, sa * rIn, zTip).color(edgeR, edgeG, edgeB, 240).endVertex();
            lightVc.vertex(mat, ca * (rOut + 0.025F), sa * (rOut + 0.025F), zMid).color(235, 252, 255, 245).endVertex();
            lightVc.vertex(mat, ca * rMid, sa * rMid, zBack).color(edgeR, edgeG, edgeB, 210).endVertex();
            lightVc.vertex(mat, ca * (rOut - 0.03F), sa * (rOut - 0.03F), zMid).color(edgeR, edgeG, edgeB, 140).endVertex();
        }
    }

    private static void renderTailFlame(VertexConsumer vc, Matrix4f mat, boolean charged, float age) {
        int segs = 6;
        float zStart = -0.15F;
        float zEnd = -1.75F;
        int outR = charged ? 215 : 148;
        int outG = charged ? 95 : 88;
        int inR = charged ? 255 : 196;
        int inG = charged ? 195 : 250;

        for (int s = 0; s < segs; s++) {
            float t0 = s / (float) segs;
            float t1 = (s + 1) / (float) segs;
            float z0 = Mth.lerp(t0, zStart, zEnd);
            float z1 = Mth.lerp(t1, zStart, zEnd);

            float jitter0 = 1.0F + 0.08F * Mth.sin(age * 0.9F + s * 1.6F);
            float jitter1 = 1.0F + 0.08F * Mth.sin(age * 0.9F + (s + 1) * 1.6F);
            float rOut0 = 0.21F * (1.0F - t0 * 0.88F) * jitter0;
            float rOut1 = 0.21F * (1.0F - t1 * 0.88F) * jitter1;
            float rIn0 = 0.095F * (1.0F - t0 * 0.92F);
            float rIn1 = 0.095F * (1.0F - t1 * 0.92F);

            int aOut0 = Mth.clamp(Math.round((1.0F - t0) * 170.0F), 0, 255);
            int aOut1 = Mth.clamp(Math.round((1.0F - t1) * 170.0F), 0, 255);
            int aIn0 = Mth.clamp(Math.round((1.0F - t0) * 235.0F), 0, 255);
            int aIn1 = Mth.clamp(Math.round((1.0F - t1) * 235.0F), 0, 255);

            // 十字交错外层紫电尾焰
            vc.vertex(mat, -rOut0, 0.0F, z0).color(outR, outG, 255, aOut0).endVertex();
            vc.vertex(mat, rOut0, 0.0F, z0).color(outR, outG, 255, aOut0).endVertex();
            vc.vertex(mat, rOut1, 0.0F, z1).color(outR, outG, 255, aOut1).endVertex();
            vc.vertex(mat, -rOut1, 0.0F, z1).color(outR, outG, 255, aOut1).endVertex();

            vc.vertex(mat, 0.0F, -rOut0, z0).color(outR, outG, 255, aOut0).endVertex();
            vc.vertex(mat, 0.0F, rOut0, z0).color(outR, outG, 255, aOut0).endVertex();
            vc.vertex(mat, 0.0F, rOut1, z1).color(outR, outG, 255, aOut1).endVertex();
            vc.vertex(mat, 0.0F, -rOut1, z1).color(outR, outG, 255, aOut1).endVertex();

            // 炽亮内芯尾焰
            vc.vertex(mat, -rIn0, 0.0F, z0).color(inR, inG, 255, aIn0).endVertex();
            vc.vertex(mat, rIn0, 0.0F, z0).color(inR, inG, 255, aIn0).endVertex();
            vc.vertex(mat, rIn1, 0.0F, z1).color(inR, inG, 255, aIn1).endVertex();
            vc.vertex(mat, -rIn1, 0.0F, z1).color(inR, inG, 255, aIn1).endVertex();

            vc.vertex(mat, 0.0F, -rIn0, z0).color(inR, inG, 255, aIn0).endVertex();
            vc.vertex(mat, 0.0F, rIn0, z0).color(inR, inG, 255, aIn0).endVertex();
            vc.vertex(mat, 0.0F, rIn1, z1).color(inR, inG, 255, aIn1).endVertex();
            vc.vertex(mat, 0.0F, -rIn1, z1).color(inR, inG, 255, aIn1).endVertex();
        }
    }

    private static void emitEnergyRing(VertexConsumer vc, Matrix4f mat, float radius, float width,
                                       float r, float g, float b, float a) {
        int segs = 20;
        float innerR = Math.max(0.03F, radius - width * 0.5F);
        float outerR = radius + width * 0.5F;
        int ir = Mth.clamp(Math.round(r * 255.0F), 0, 255);
        int ig = Mth.clamp(Math.round(g * 255.0F), 0, 255);
        int ib = Mth.clamp(Math.round(b * 255.0F), 0, 255);
        int ia = Mth.clamp(Math.round(a * 255.0F), 0, 255);
        for (int i = 0; i < segs; i++) {
            float a0 = (i / (float) segs) * ((float) Math.PI * 2.0F);
            float a1 = ((i + 1) / (float) segs) * ((float) Math.PI * 2.0F);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.vertex(mat, c0 * innerR, 0.0F, s0 * innerR).color(ir, ig, ib, ia).endVertex();
            vc.vertex(mat, c0 * outerR, 0.0F, s0 * outerR).color(ir, ig, ib, ia).endVertex();
            vc.vertex(mat, c1 * outerR, 0.0F, s1 * outerR).color(ir, ig, ib, ia).endVertex();
            vc.vertex(mat, c1 * innerR, 0.0F, s1 * innerR).color(ir, ig, ib, ia).endVertex();
        }
    }
}
