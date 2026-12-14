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
 * <p>修复 Y 轴翻转使 ~3 格高玄冰巨柱拔地而起，临消散前（106 ticks 后）附带轻微崩碎震颤。</p>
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
        poseStack.scale(-1.20F, -1.25F * ease * shrink, 1.20F);

        this.model.setupAnim(entity, 0.0F, 0.0F, age, 0.0F, 0.0F);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));
        this.model.renderToBuffer(poseStack, vc, 0x00F000F0, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 0.94F);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return TEXTURE;
    }
}
