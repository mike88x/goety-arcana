package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.VoidMissileEntity;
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
import net.minecraft.world.phys.Vec3;

public final class VoidMissileRenderer extends EntityRenderer<VoidMissileEntity> {
    private static final ResourceLocation CORE = new ResourceLocation(GoetyArcanaMod.MOD_ID,
            "textures/entity/void_explosion_core.png");

    public VoidMissileRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(VoidMissileEntity entity) {
        return CORE;
    }

    @Override
    public void render(VoidMissileEntity entity, float yaw, float pt, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        Vec3 step = entity.position().subtract(entity.xo, entity.yo, entity.zo);
        if (step.lengthSqr() > 1.0D) step = step.normalize();
        float angle = (entity.tickCount + pt) * 15;
        for (int i = 3; i >= 0; i--) {
            pose.pushPose();
            pose.translate(-step.x * i * 0.19D, -step.y * i * 0.19D, -step.z * i * 0.19D);
            pose.mulPose(entityRenderDispatcher.cameraOrientation());
            drawCore(pose, buffers, angle, 0.31F - i * 0.065F, i == 0 ? 255 : 145 - i * 32);
            pose.popPose();
        }
    }

    static void drawCore(PoseStack pose, MultiBufferSource buffers, float angle, float size, int alpha) {
        pose.mulPose(Axis.ZP.rotationDegrees(angle));
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(CORE));
        vertex(vc, pose.last(), -size, -size, 0, 1, alpha);
        vertex(vc, pose.last(), size, -size, 1, 1, alpha);
        vertex(vc, pose.last(), size, size, 1, 0, alpha);
        vertex(vc, pose.last(), -size, size, 0, 0, alpha);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float u, float v, int a) {
        vc.vertex(pose.pose(), x, y, 0).color(255, 255, 255, a).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(pose.normal(), 0, 0, 1).endVertex();
    }
}
