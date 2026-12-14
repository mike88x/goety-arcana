package com.goetyarcana.client.renderer;

import com.goetyarcana.client.model.GlacierSpikeModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * 「凛冬冰刺（Glacier Spike）」地面突刺实体渲染器（32x32）。
 * <p>前 4 ticks 极速破土窜出，末尾平滑缩回消散。</p>
 */
public class GlacierSpikeRenderer<T extends Entity> extends EntityRenderer<T> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("goetyarcana", "textures/entity/glacier_spike.png");

    private final GlacierSpikeModel<T> model;

    public GlacierSpikeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.model = new GlacierSpikeModel<>(ctx.bakeLayer(GlacierSpikeModel.LAYER_LOCATION));
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float age = entity.tickCount + partialTick;
        float emerge = Mth.clamp(age / 4.0F, 0.05F, 1.0F);
        float shrink = age > 22.0F ? Mth.clamp(1.0F - (age - 22.0F) / 8.0F, 0.05F, 1.0F) : 1.0F;
        float sy = emerge * shrink;

        poseStack.pushPose();
        poseStack.scale(1.15F, 1.25F * sy, 1.15F);
        this.model.setupAnim(entity, 0.0F, 0.0F, age, 0.0F, 0.0F);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(TEXTURE));
        this.model.renderToBuffer(poseStack, vc, 0x00F000F0, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 0.94F);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return TEXTURE;
    }
}
