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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * 「玄冰壁柱（Glacial Barrier Pillar）」远距封路障碍实体渲染器（64x64）。
 */
public class IceBarrierPillarRenderer<T extends Entity> extends EntityRenderer<T> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("goetyarcana", "textures/entity/ice_barrier_pillar.png");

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

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - Mth.lerp(partialTick, entity.yRotO, entity.getYRot())));
        poseStack.scale(1.10F, 1.15F * ease, 1.10F);

        this.model.setupAnim(entity, 0.0F, 0.0F, age, 0.0F, 0.0F);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(TEXTURE));
        this.model.renderToBuffer(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 0.92F);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return TEXTURE;
    }
}
