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
 * 「骸啸裂颚（Shriekmaw）」重炮弹通用 3D 渲染器（V8 暗黑哥特黑铁鬼火炮弹版）。
 * <p>采用泛型 {@code <T extends Entity>} 零耦合实现，可直接注册到任意炮弹实体类：</p>
 * <ul>
 *   <li>出生前 2 tick 做平滑缩放入场（{@code spawnEase}），彻底杜绝出膛贴脸全屏白闪；</li>
 *   <li>45° 交错自旋实心深炭黑铁/咒纹方块内核 + 6 片厚重黑铁古铜枯骨前抱抓爪，在白天背景下保持极强暗黑轮廓；</li>
 *   <li>标准 Alpha 半透明深幽蓝/暗紫鬼火包裹层 + 极小内芯高光 + 6 枚翻滚暗黑魂烟立方体拖尾。</li>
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
        // 出生前 2 tick 平滑缩放入场，彻底消除近距离怼脸白闪
        float spawnEase = Mth.clamp(age / 2.2F, 0.25F, 1.0F);
        float scale = (charged ? 1.85F : 1.45F) * spawnEase;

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

        // 1. 实心黑铁咒纹双核 + 6 片厚重前抱黑铁古铜枯骨抓爪（放慢旋转让轮廓清晰可读）
        VertexConsumer texVc = buffer.getBuffer(RenderType.entityCutoutNoCull(SHELL_TEX));
        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(age * 16.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(age * 9.0F));
        ShriekPhase3FX.emitTexturedBox(texVc, poseStack.last().pose(), poseStack.last().normal(),
                0.16F, 0.16F, 0.16F,
                41.0F / 128.0F, 5.0F / 128.0F, 48.0F / 128.0F, 13.0F / 128.0F, packedLight);
        poseStack.mulPose(Axis.YP.rotationDegrees(45.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(45.0F));
        ShriekPhase3FX.emitTexturedBox(texVc, poseStack.last().pose(), poseStack.last().normal(),
                0.15F, 0.15F, 0.15F,
                37.0F / 128.0F, 1.0F / 128.0F, 42.0F / 128.0F, 6.0F / 128.0F, packedLight);
        poseStack.popPose();

        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(-age * 9.0F));
        emitIronBoneClaws(texVc, poseStack, packedLight);
        poseStack.popPose();

        // 极克制暗爪缝微光（仅作夜间轮廓点缀，绝不过曝）
        VertexConsumer glowVc = buffer.getBuffer(RenderType.eyes(GLOW_TEX));
        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(-age * 9.0F));
        emitIronBoneClaws(glowVc, poseStack, FULL_LIGHT);
        poseStack.popPose();

        // 2. 深邃 Alpha 半透明幽冥鬼火包裹层 + 翻滚暗黑魂烟立方块拖尾
        VertexConsumer smokeVc = buffer.getBuffer(ShriekPhase3FX.getPureTranslucentType());
        renderTailSmoke(smokeVc, poseStack, charged, age);

        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(age * 20.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(age * 10.0F));
        renderSoulOctahedron(smokeVc, poseStack.last().pose(), 0.24F, 0.30F, charged, false);
        poseStack.popPose();

        // 3. 极小内芯幽青/暗金高光点 + 克制流丝与环抱咒环
        VertexConsumer lightVc = buffer.getBuffer(ShriekPhase3FX.getPureLightningType());
        renderTailFilaments(lightVc, poseStack.last().pose(), charged, age);

        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(-age * 28.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(age * 14.0F));
        renderSoulOctahedron(lightVc, poseStack.last().pose(), 0.11F, 0.16F, charged, true);
        poseStack.popPose();

        poseStack.pushPose();
        poseStack.mulPose(Axis.ZP.rotationDegrees(age * 15.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(72.0F));
        emitEnergyRing(lightVc, poseStack.last().pose(), 0.38F, 0.045F,
                charged ? 0.78F : 0.26F, charged ? 0.40F : 0.76F, 0.88F, 0.82F);
        poseStack.popPose();

        if (charged) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(52.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(-age * 20.0F));
            emitEnergyRing(lightVc, poseStack.last().pose(), 0.48F, 0.055F,
                    0.84F, 0.66F, 0.32F, 0.85F);
            poseStack.popPose();

            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(-52.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(age * 24.0F));
            emitEnergyRing(lightVc, poseStack.last().pose(), 0.44F, 0.050F,
                    0.68F, 0.30F, 0.86F, 0.82F);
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
            poseStack.translate(0.0F, 0.30F, 0.02F);
            poseStack.mulPose(Axis.XP.rotationDegrees(-24.0F));
            // 黑铁古铜抓臂主体
            ShriekPhase3FX.emitTexturedBox(vc, poseStack.last().pose(), poseStack.last().normal(),
                    0.052F, 0.056F, 0.25F,
                    41.0F / 128.0F, 5.0F / 128.0F, 48.0F / 128.0F, 13.0F / 128.0F, packedLight);

            // 前抱收拢的泛黄枯骨爪尖
            poseStack.pushPose();
            poseStack.translate(0.0F, -0.045F, 0.23F);
            poseStack.mulPose(Axis.XP.rotationDegrees(-32.0F));
            ShriekPhase3FX.emitTexturedBox(vc, poseStack.last().pose(), poseStack.last().normal(),
                    0.038F, 0.038F, 0.14F,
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
            cr = charged ? 236 : 148;
            cg = charged ? 196 : 232;
            cb = charged ? 116 : 244;
            er = charged ? 196 : 64;
            eg = charged ? 124 : 190;
            eb = charged ? 222 : 214;
        } else {
            cr = charged ? 56 : 16;
            cg = charged ? 20 : 48;
            cb = charged ? 88 : 72;
            er = charged ? 32 : 10;
            eg = charged ? 12 : 28;
            eb = charged ? 54 : 46;
        }
        int alphaTop = inner ? 235 : 195;
        int alphaMid = inner ? 210 : 175;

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

    /** 6 枚沿 -Z 翻滚缩小的深墨黑/深暗紫半透明魂烟立方体（绝对紧凑 -0.22..-1.20，不穿模不捅脸）。 */
    private static void renderTailSmoke(VertexConsumer vc, PoseStack poseStack, boolean charged, float age) {
        int cubes = 6;
        for (int i = 0; i < cubes; i++) {
            float t = i / (float) (cubes - 1);
            float z = Mth.lerp(t, -0.22F, -1.20F);
            float wobble = age * 0.65F + i * 1.35F;
            float ox = Mth.cos(wobble) * 0.05F * (1.0F - t * 0.5F);
            float oy = Mth.sin(wobble * 1.2F) * 0.05F * (1.0F - t * 0.5F);
            float half = 0.145F * (1.0F - t * 0.62F);
            int r = charged ? (i % 2 == 0 ? 48 : 24) : (i % 2 == 0 ? 18 : 26);
            int g = charged ? (i % 2 == 0 ? 18 : 14) : (i % 2 == 0 ? 16 : 36);
            int b = charged ? (i % 2 == 0 ? 74 : 38) : (i % 2 == 0 ? 28 : 54);
            int a = Mth.clamp(Math.round((1.0F - t * 0.78F) * 185.0F), 0, 255);

            poseStack.pushPose();
            poseStack.translate(ox, oy, z);
            poseStack.mulPose(Axis.XP.rotationDegrees(age * (18.0F + i * 4.0F)));
            poseStack.mulPose(Axis.YP.rotationDegrees(age * (-14.0F + i * 3.0F)));
            ShriekPhase3FX.emitSolidColorBox(vc, poseStack.last().pose(), half, half, half, r, g, b, a);
            poseStack.popPose();
        }
    }

    /** 2 条极细克制的幽青/暗金鬼火尾流核心丝。 */
    private static void renderTailFilaments(VertexConsumer vc, Matrix4f mat, boolean charged, float age) {
        int segs = 6;
        float zStart = -0.18F;
        float zEnd = -1.18F;
        int inR = charged ? 216 : 68;
        int inG = charged ? 170 : 196;
        int inB = charged ? 88 : 222;

        for (int s = 0; s < segs; s++) {
            float t0 = s / (float) segs;
            float t1 = (s + 1) / (float) segs;
            float z0 = Mth.lerp(t0, zStart, zEnd);
            float z1 = Mth.lerp(t1, zStart, zEnd);
            float j0 = 1.0F + 0.12F * Mth.sin(age * 0.85F + s * 1.3F);
            float j1 = 1.0F + 0.12F * Mth.sin(age * 0.85F + (s + 1) * 1.3F);
            float r0 = 0.048F * (1.0F - t0 * 0.85F) * j0;
            float r1 = 0.048F * (1.0F - t1 * 0.85F) * j1;
            int a0 = Mth.clamp(Math.round((1.0F - t0) * 175.0F), 0, 255);
            int a1 = Mth.clamp(Math.round((1.0F - t1) * 175.0F), 0, 255);

            vc.vertex(mat, -r0, 0.0F, z0).color(inR, inG, inB, a0).endVertex();
            vc.vertex(mat, r0, 0.0F, z0).color(inR, inG, inB, a0).endVertex();
            vc.vertex(mat, r1, 0.0F, z1).color(inR, inG, inB, a1).endVertex();
            vc.vertex(mat, -r1, 0.0F, z1).color(inR, inG, inB, a1).endVertex();

            vc.vertex(mat, 0.0F, -r0, z0).color(inR, inG, inB, a0).endVertex();
            vc.vertex(mat, 0.0F, r0, z0).color(inR, inG, inB, a0).endVertex();
            vc.vertex(mat, 0.0F, r1, z1).color(inR, inG, inB, a1).endVertex();
            vc.vertex(mat, 0.0F, -r1, z1).color(inR, inG, inB, a1).endVertex();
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
