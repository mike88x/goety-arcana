package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.model.SoulBulwarkModel;
import com.goetyarcana.entity.SoulBulwarkEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * 蚀魂重卫（goetyarcana:soul_bulwark）V3 渲染器（128x128 + 独立全亮发光层，零 RenderType.eyes / 零 ADDITIVE）。
 */
public final class SoulBulwarkRenderer extends MobRenderer<SoulBulwarkEntity, SoulBulwarkModel> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/soul_bulwark.png");
    private static final ResourceLocation GLOW =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/soul_bulwark_glow.png");

    public SoulBulwarkRenderer(EntityRendererProvider.Context context) {
        super(context, new SoulBulwarkModel(context.bakeLayer(SoulBulwarkModel.LAYER_LOCATION)), 0.68F);
        this.addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                               SoulBulwarkEntity entity, float limbSwing, float limbSwingAmount,
                               float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
                VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(GLOW));
                this.getParentModel().renderToBuffer(poseStack, vc, LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, entity.shieldBroken() ? 0.45F : 1.0F);
            }
        });
    }

    @Override
    protected void scale(SoulBulwarkEntity entity, PoseStack poseStack, float partialTick) {
        poseStack.scale(1.08F, 1.08F, 1.08F);
    }

    @Override
    public ResourceLocation getTextureLocation(SoulBulwarkEntity entity) {
        return TEXTURE;
    }
}
