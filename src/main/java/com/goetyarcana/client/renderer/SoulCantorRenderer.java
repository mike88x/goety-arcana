package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.model.SoulCantorModel;
import com.goetyarcana.entity.SoulCantorEntity;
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
 * 蚀魂咏者（goetyarcana:soul_cantor）V3 渲染器（128x128 + 独立全亮发光层，零 RenderType.eyes / 零 ADDITIVE）。
 */
public final class SoulCantorRenderer extends MobRenderer<SoulCantorEntity, SoulCantorModel> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/soul_cantor.png");
    private static final ResourceLocation GLOW =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/soul_cantor_glow.png");

    public SoulCantorRenderer(EntityRendererProvider.Context context) {
        super(context, new SoulCantorModel(context.bakeLayer(SoulCantorModel.LAYER_LOCATION)), 0.45F);
        this.addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                               SoulCantorEntity entity, float limbSwing, float limbSwingAmount,
                               float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
                VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(GLOW));
                this.getParentModel().renderToBuffer(poseStack, vc, LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
            }
        });
    }

    @Override
    protected void scale(SoulCantorEntity entity, PoseStack poseStack, float partialTick) {
        poseStack.scale(1.04F, 1.04F, 1.04F);
    }

    @Override
    public ResourceLocation getTextureLocation(SoulCantorEntity entity) {
        return TEXTURE;
    }
}
