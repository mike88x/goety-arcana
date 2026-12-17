package com.goetyarcana.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 「极寒雪球（Rime Frost Orb）」纯原生 3D 三层自发光旋转棱晶与交错冰环渲染器。
 */
public class FrostOrbRenderer<T extends Entity> extends EntityRenderer<T> {

    private static final ResourceLocation WHITE_TEX =
            new ResourceLocation("minecraft", "textures/misc/white.png");
    private static final float INV_SQRT3 = 0.57735026F;

    public FrostOrbRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float time = entity.tickCount + partialTick;
        float radius = entity.getBbWidth() > 0.7F ? 0.55F : 0.30F;
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(WHITE_TEX));

        // 1. 紧凑极亮冰白内核
        poseStack.pushPose();
        poseStack.translate(0.0D, entity.getBbHeight() * 0.5D, 0.0D);
        poseStack.mulPose(Axis.YP.rotation(time * 0.28F));
        poseStack.mulPose(Axis.XP.rotation(time * 0.21F));
        drawOctahedron(poseStack, vc, radius * 0.52F, 235, 253, 255, 250);
        poseStack.popPose();

        // 2. 逆旋清透冰青棱晶中壳
        poseStack.pushPose();
        poseStack.translate(0.0D, entity.getBbHeight() * 0.5D, 0.0D);
        poseStack.mulPose(Axis.YP.rotation(-time * 0.19F));
        poseStack.mulPose(Axis.ZP.rotation(time * 0.16F));
        drawOctahedron(poseStack, vc, radius * 0.92F, 64, 206, 255, 145);
        poseStack.popPose();

        // 3. 两条交叉倾斜（±35°）高速自转的 12 段双面纤细冰蓝光环
        for (int ring = 0; ring < 2; ring++) {
            float tiltZ = (ring == 0) ? 0.610865F : -0.610865F;
            float spinY = (ring == 0) ? time * 0.32F : -time * 0.36F;
            poseStack.pushPose();
            poseStack.translate(0.0D, entity.getBbHeight() * 0.5D, 0.0D);
            poseStack.mulPose(Axis.ZP.rotation(tiltZ));
            poseStack.mulPose(Axis.YP.rotation(spinY));
            drawHaloRing(poseStack, vc, radius * 1.10F, radius * 1.32F, 150, 238, 255, 175);
            poseStack.popPose();
        }

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void drawHaloRing(PoseStack poseStack, VertexConsumer vc,
                                     float rIn, float rOut, int r, int g, int b, int a) {
        PoseStack.Pose last = poseStack.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;
        int segs = 12;

        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * (Math.PI * 2.0D / segs));
            float a1 = (float) ((i + 1) * (Math.PI * 2.0D / segs));
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);

            // 正面（朝上）
            vc.vertex(m4, c0 * rIn, 0.0F, s0 * rIn).color(r, g, b, a).uv(0.5F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0.0F, 1.0F, 0.0F).endVertex();
            vc.vertex(m4, c0 * rOut, 0.0F, s0 * rOut).color(r, g, b, a).uv(0.5F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0.0F, 1.0F, 0.0F).endVertex();
            vc.vertex(m4, c1 * rOut, 0.0F, s1 * rOut).color(r, g, b, a).uv(0.5F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0.0F, 1.0F, 0.0F).endVertex();
            vc.vertex(m4, c1 * rIn, 0.0F, s1 * rIn).color(r, g, b, a).uv(0.5F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0.0F, 1.0F, 0.0F).endVertex();

            // 背面（朝下）
            vc.vertex(m4, c1 * rIn, 0.0F, s1 * rIn).color(r, g, b, a).uv(0.5F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0.0F, -1.0F, 0.0F).endVertex();
            vc.vertex(m4, c1 * rOut, 0.0F, s1 * rOut).color(r, g, b, a).uv(0.5F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0.0F, -1.0F, 0.0F).endVertex();
            vc.vertex(m4, c0 * rOut, 0.0F, s0 * rOut).color(r, g, b, a).uv(0.5F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0.0F, -1.0F, 0.0F).endVertex();
            vc.vertex(m4, c0 * rIn, 0.0F, s0 * rIn).color(r, g, b, a).uv(0.5F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0.0F, -1.0F, 0.0F).endVertex();
        }
    }

    private static void drawOctahedron(PoseStack poseStack, VertexConsumer vc,
                                       float s, int r, int g, int b, int a) {
        PoseStack.Pose last = poseStack.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;

        float[][] pts = {
                {0, s, 0}, {0, -s, 0},
                {s, 0, 0}, {-s, 0, 0},
                {0, 0, s}, {0, 0, -s}
        };
        int[][] quads = {
                {0, 4, 2, 0}, {0, 2, 5, 0}, {0, 5, 3, 0}, {0, 3, 4, 0},
                {1, 2, 4, 1}, {1, 5, 2, 1}, {1, 3, 5, 1}, {1, 4, 3, 1}
        };
        float[][] normals = {
                {INV_SQRT3, INV_SQRT3, INV_SQRT3},
                {INV_SQRT3, INV_SQRT3, -INV_SQRT3},
                {-INV_SQRT3, INV_SQRT3, -INV_SQRT3},
                {-INV_SQRT3, INV_SQRT3, INV_SQRT3},
                {INV_SQRT3, -INV_SQRT3, INV_SQRT3},
                {INV_SQRT3, -INV_SQRT3, -INV_SQRT3},
                {-INV_SQRT3, -INV_SQRT3, -INV_SQRT3},
                {-INV_SQRT3, -INV_SQRT3, INV_SQRT3},
        };
        for (int fi = 0; fi < quads.length; fi++) {
            int[] q = quads[fi];
            float[] n = normals[fi];
            for (int idx : q) {
                float[] p = pts[idx];
                vc.vertex(m4, p[0], p[1], p[2])
                        .color(r, g, b, a)
                        .uv(0.5F, 0.5F)
                        .overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(light)
                        .normal(m3, n[0], n[1], n[2])
                        .endVertex();
            }
        }
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return WHITE_TEX;
    }
}
