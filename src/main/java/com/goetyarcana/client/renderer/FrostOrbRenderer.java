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
 * 「极寒雪球（Rime Frost Orb）」纯原生 3D 双层旋转棱晶寒球渲染器。
 */
public class FrostOrbRenderer<T extends Entity> extends EntityRenderer<T> {

    private static final ResourceLocation WHITE_TEX =
            new ResourceLocation("minecraft", "textures/misc/white.png");

    public FrostOrbRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float time = entity.tickCount + partialTick;
        float radius = entity.getBbWidth() > 0.7F ? 0.55F : 0.30F;
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(WHITE_TEX));

        // 内核白青结晶立方体
        poseStack.pushPose();
        poseStack.translate(0.0D, entity.getBbHeight() * 0.5D, 0.0D);
        poseStack.mulPose(Axis.YP.rotation(time * 0.25F));
        poseStack.mulPose(Axis.XP.rotation(time * 0.19F));
        drawOctahedron(poseStack, vc, radius * 0.68F, 225, 252, 255, 240);
        poseStack.popPose();

        // 外层半透明逆旋寒霜壳
        poseStack.pushPose();
        poseStack.translate(0.0D, entity.getBbHeight() * 0.5D, 0.0D);
        poseStack.mulPose(Axis.YP.rotation(-time * 0.18F));
        poseStack.mulPose(Axis.ZP.rotation(time * 0.15F));
        drawOctahedron(poseStack, vc, radius * 1.15F, 72, 204, 255, 110);
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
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
        for (int[] q : quads) {
            for (int idx : q) {
                float[] p = pts[idx];
                vc.vertex(m4, p[0], p[1], p[2])
                        .color(r, g, b, a)
                        .uv(0.5F, 0.5F)
                        .overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(light)
                        .normal(m3, p[0], p[1], p[2])
                        .endVertex();
            }
        }
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return WHITE_TEX;
    }
}
