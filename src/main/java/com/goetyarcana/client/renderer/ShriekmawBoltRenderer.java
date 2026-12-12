package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.fx.ShriekPhase3FX;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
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
 * 「骸啸裂颚（Shriekmaw）」重炮弹通用 3D 渲染器（V7 巨型黑铁爪幽冥鬼火重制版）。
 * <p>采用泛型 {@code <T extends Entity>} 零耦合实现，可直接注册到任意炮弹实体类：</p>
 * <ul>
 *   <li>基础体量放大至 1.75 倍（充能态 2.25 倍），远距弹道醒目霸气；</li>
 *   <li>6 片 6 面体实心黑铁古铜枯骨抓爪合抱双层反向自旋幽冥鬼火巨球；</li>
 *   <li>8 段翻涌黑紫魂烟裹幽青鬼火彗星拖尾（充能态叠加氧化暗金+炽紫交叉咒环）。</li>
 * </ul>
 */
public class ShriekmawBoltRenderer<T extends Entity> extends EntityRenderer<T> {

    private static final ResourceLocation SHELL_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/item/shriekmaw_3d.png");
    private static final ResourceLocation GLOW_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/item/shriekmaw_3d_glow.png");

    private static final int FULL_LIGHT = 0xF000F0;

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
        float scale = charged ? 2.25F : 1.75F;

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

        // 1. 实心 6 片 6 面体黑铁古铜枯骨抓爪包裹外壳（带真实方块纹理与爪尖前抱）
        VertexConsumer texVc = buffer.getBuffer(RenderType.entityCutoutNoCull(SHELL_TEX));
        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(-age * 14.0F));
        emitIronBoneClaws(texVc, poseStack, packedLight);
        poseStack.popPose();

        VertexConsumer glowVc = buffer.getBuffer(RenderType.eyes(GLOW_TEX));
        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(-age * 14.0F));
        emitIronBoneClaws(glowVc, poseStack, FULL_LIGHT);
        poseStack.popPose();

        // 2. 翻涌彗星尾焰 + 双层反向自旋幽冥鬼火巨核 + Goety 咒环
        VertexConsumer lightVc = buffer.getBuffer(ShriekPhase3FX.getPureLightningType());
        renderTailFlame(lightVc, poseStack.last().pose(), charged, age);

        // 外层幽冥鬼火八面体（顺时针自旋）
        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(age * 24.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(age * 10.0F));
        renderSoulOctahedron(lightVc, poseStack.last().pose(), 0.26F, 0.34F, charged, false);
        poseStack.popPose();

        // 内芯高能魂核（反向高速自旋）
        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(-age * 32.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(age * 16.0F));
        renderSoulOctahedron(lightVc, poseStack.last().pose(), 0.15F, 0.22F, charged, true);
        poseStack.popPose();

        // 环抱鬼火涡流环（充能态叠炽紫+氧化暗金双交叉大环）
        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(age * 18.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(72.0F));
        emitEnergyRing(lightVc, poseStack.last().pose(), 0.42F, 0.065F,
                charged ? 0.78F : 0.28F, charged ? 0.40F : 0.78F, 0.90F, 0.92F);
        poseStack.popPose();

        if (charged) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(52.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(-age * 22.0F));
            emitEnergyRing(lightVc, poseStack.last().pose(), 0.52F, 0.075F,
                    0.86F, 0.68F, 0.34F, 0.90F);
            poseStack.popPose();

            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(-52.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(age * 26.0F));
            emitEnergyRing(lightVc, poseStack.last().pose(), 0.48F, 0.065F,
                    0.74F, 0.34F, 0.90F, 0.88F);
            poseStack.popPose();
        }

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void emitIronBoneClaws(VertexConsumer vc, PoseStack poseStack, int packedLight) {
        for (int i = 0; i < 6; i++) {
            float deg = i * 60.0F;
            poseStack.pushPose();
            poseStack.mulPose(Axis.ZP.rotationDegrees(deg));
            poseStack.translate(0.0F, 0.28F, 0.02F);
            poseStack.mulPose(Axis.XP.rotationDegrees(-24.0F));
            // 黑铁古铜抓臂主体
            ShriekPhase3FX.emitTexturedBox(vc, poseStack.last().pose(), poseStack.last().normal(),
                    0.048F, 0.052F, 0.24F,
                    41.0F / 128.0F, 5.0F / 128.0F, 48.0F / 128.0F, 13.0F / 128.0F, packedLight);

            // 前抱收拢的泛黄枯骨爪尖
            poseStack.pushPose();
            poseStack.translate(0.0F, -0.045F, 0.22F);
            poseStack.mulPose(Axis.XP.rotationDegrees(-32.0F));
            ShriekPhase3FX.emitTexturedBox(vc, poseStack.last().pose(), poseStack.last().normal(),
                    0.036F, 0.036F, 0.14F,
                    17.0F / 128.0F, 21.0F / 128.0F, 22.0F / 128.0F, 24.0F / 128.0F, packedLight);
            poseStack.popPose();

            poseStack.popPose();
        }
    }

    private static void renderSoulOctahedron(VertexConsumer vc, Matrix4f mat, float rXy, float rZ,
                                             boolean charged, boolean inner) {
        int cr;
        int cg;
        int cb;
        int er;
        int eg;
        int eb;
        if (inner) {
            cr = charged ? 242 : 178;
            cg = charged ? 204 : 244;
            cb = charged ? 128 : 252;
            er = charged ? 216 : 92;
            eg = charged ? 140 : 216;
            eb = charged ? 236 : 234;
        } else {
            cr = charged ? 204 : 74;
            cg = charged ? 112 : 196;
            cb = charged ? 238 : 222;
            er = charged ? 128 : 24;
            eg = charged ? 54 : 112;
            eb = charged ? 186 : 156;
        }
        int alphaTop = inner ? 248 : 195;
        int alphaMid = inner ? 235 : 170;

        float[][] dirs = {
                {1.0F, 0.0F}, {0.0F, 1.0F}, {-1.0F, 0.0F}, {0.0F, -1.0F}
        };
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) & 3;
            float x0 = dirs[i][0] * rXy, y0 = dirs[i][1] * rXy;
            float x1 = dirs[j][0] * rXy, y1 = dirs[j][1] * rXy;

            vc.vertex(mat, 0.0F, 0.0F, rZ).color(cr, cg, cb, alphaTop).endVertex();
            vc.vertex(mat, x0, y0, 0.0F).color(er, eg, eb, alphaMid).endVertex();
            vc.vertex(mat, x1, y1, 0.0F).color(er, eg, eb, alphaMid).endVertex();
            vc.vertex(mat, x1, y1, 0.0F).color(er, eg, eb, alphaMid).endVertex();

            vc.vertex(mat, 0.0F, 0.0F, -rZ * 0.85F).color(er, eg, eb, alphaMid).endVertex();
            vc.vertex(mat, x1, y1, 0.0F).color(cr, cg, cb, alphaTop).endVertex();
            vc.vertex(mat, x0, y0, 0.0F).color(cr, cg, cb, alphaTop).endVertex();
            vc.vertex(mat, x0, y0, 0.0F).color(cr, cg, cb, alphaTop).endVertex();
        }
    }

    private static void renderTailFlame(VertexConsumer vc, Matrix4f mat, boolean charged, float age) {
        int segs = 8;
        float zStart = -0.18F;
        float zEnd = -2.40F;
        int outR = charged ? 174 : 104;
        int outG = charged ? 72 : 48;
        int outB = charged ? 216 : 156;
        int inR = charged ? 222 : 76;
        int inG = charged ? 176 : 204;
        int inB = charged ? 92 : 228;

        for (int s = 0; s < segs; s++) {
            float t0 = s / (float) segs;
            float t1 = (s + 1) / (float) segs;
            float z0 = Mth.lerp(t0, zStart, zEnd);
            float z1 = Mth.lerp(t1, zStart, zEnd);

            float jitter0 = 1.0F + 0.14F * Mth.sin(age * 0.85F + s * 1.4F);
            float jitter1 = 1.0F + 0.14F * Mth.sin(age * 0.85F + (s + 1) * 1.4F);
            float rOut0 = 0.32F * (1.0F - t0 * 0.86F) * jitter0;
            float rOut1 = 0.32F * (1.0F - t1 * 0.86F) * jitter1;
            float rIn0 = 0.15F * (1.0F - t0 * 0.90F);
            float rIn1 = 0.15F * (1.0F - t1 * 0.90F);

            int aOut0 = Mth.clamp(Math.round((1.0F - t0) * 185.0F), 0, 255);
            int aOut1 = Mth.clamp(Math.round((1.0F - t1) * 185.0F), 0, 255);
            int aIn0 = Mth.clamp(Math.round((1.0F - t0) * 240.0F), 0, 255);
            int aIn1 = Mth.clamp(Math.round((1.0F - t1) * 240.0F), 0, 255);

            // 十字交错宽厚黑紫魂烟尾流
            vc.vertex(mat, -rOut0, 0.0F, z0).color(outR, outG, outB, aOut0).endVertex();
            vc.vertex(mat, rOut0, 0.0F, z0).color(outR, outG, outB, aOut0).endVertex();
            vc.vertex(mat, rOut1, 0.0F, z1).color(outR, outG, outB, aOut1).endVertex();
            vc.vertex(mat, -rOut1, 0.0F, z1).color(outR, outG, outB, aOut1).endVertex();

            vc.vertex(mat, 0.0F, -rOut0, z0).color(outR, outG, outB, aOut0).endVertex();
            vc.vertex(mat, 0.0F, rOut0, z0).color(outR, outG, outB, aOut0).endVertex();
            vc.vertex(mat, 0.0F, rOut1, z1).color(outR, outG, outB, aOut1).endVertex();
            vc.vertex(mat, 0.0F, -rOut1, z1).color(outR, outG, outB, aOut1).endVertex();

            // 幽冥鬼火炽亮内焰芯
            vc.vertex(mat, -rIn0, 0.0F, z0).color(inR, inG, inB, aIn0).endVertex();
            vc.vertex(mat, rIn0, 0.0F, z0).color(inR, inG, inB, aIn0).endVertex();
            vc.vertex(mat, rIn1, 0.0F, z1).color(inR, inG, inB, aIn1).endVertex();
            vc.vertex(mat, -rIn1, 0.0F, z1).color(inR, inG, inB, aIn1).endVertex();

            vc.vertex(mat, 0.0F, -rIn0, z0).color(inR, inG, inB, aIn0).endVertex();
            vc.vertex(mat, 0.0F, rIn0, z0).color(inR, inG, inB, aIn0).endVertex();
            vc.vertex(mat, 0.0F, rIn1, z1).color(inR, inG, inB, aIn1).endVertex();
            vc.vertex(mat, 0.0F, -rIn1, z1).color(inR, inG, inB, aIn1).endVertex();
        }
    }

    private static void emitEnergyRing(VertexConsumer vc, Matrix4f mat, float radius, float width,
                                       float r, float g, float b, float a) {
        int segs = 22;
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
