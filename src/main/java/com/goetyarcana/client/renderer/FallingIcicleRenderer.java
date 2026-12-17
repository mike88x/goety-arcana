package com.goetyarcana.client.renderer;

import com.goetyarcana.entity.FallingIcicleEntity;
import com.goetyarcana.client.model.FallingIcicleModel;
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
import net.minecraft.world.entity.Entity;

/**
 * 「天降冰锥（Falling Icicle）」实体渲染器（32x32）。
 * <p>采用负 X/Y 翻转使冰锥尖端锐利朝下砸落，并用 {@code entityTranslucentEmissive} 保持纯净冰蓝透亮感。</p>
 */
public class FallingIcicleRenderer<T extends Entity> extends EntityRenderer<T> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("goetyarcana", "textures/entity/falling_icicle.png");

    private final FallingIcicleModel<T> model;

    public FallingIcicleRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.model = new FallingIcicleModel<>(ctx.bakeLayer(FallingIcicleModel.LAYER_LOCATION));
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        boolean core = entity instanceof FallingIcicleEntity ice && ice.isRimefallCore();
        boolean grounded = !core && entity.tickCount > 4
                && Math.abs(entity.getY() - entity.yo) < 0.01D
                && Math.abs(entity.getX() - entity.xo) < 0.01D
                && Math.abs(entity.getZ() - entity.zo) < 0.01D;
        poseStack.pushPose();
        if (grounded) {
            poseStack.translate(0.0D, 0.56D, 0.0D);
            float fixedYaw = (entity.getId() * 73.0F) % 360.0F;
            float tilt = 11.0F + (Math.abs(entity.getId() * 7) % 7);
            poseStack.mulPose(Axis.YP.rotationDegrees(fixedYaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(tilt));
        } else {
            // The tip is 14 model pixels below the pivot. Keep it at the impact point.
            poseStack.translate(0.0D, core ? 14.0D / 16 * 1.55D * 2.8D : 0.95D, 0.0D);
            poseStack.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTick, entity.yRotO, entity.getYRot())));
            float xRot = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
            if (Math.abs(xRot) > 1.0F) {
                poseStack.mulPose(Axis.XP.rotationDegrees(xRot));
            }
        }
        if (core) poseStack.scale(3.5F, 2.8F, 3.5F);
        poseStack.scale(-1.35F, -1.55F, 1.35F);

        this.model.setupAnim(entity, 0.0F, 0.0F, entity.tickCount + partialTick, 0.0F, 0.0F);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));
        this.model.renderToBuffer(poseStack, vc, 0x00F000F0, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 0.95F);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return TEXTURE;
    }
}
