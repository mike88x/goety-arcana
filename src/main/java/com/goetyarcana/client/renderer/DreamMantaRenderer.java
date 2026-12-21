package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.model.DreamMantaModel;
import com.goetyarcana.entity.DreamMantaEntity;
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
import net.minecraft.util.Mth;

/**
 * DreamManta（goetyarcana:dream_manta）原生 1.20.1 渲染器（零 Mixin / 零 RenderType.eyes / 零 ADDITIVE）。
 */
public final class DreamMantaRenderer extends MobRenderer<DreamMantaEntity, DreamMantaModel> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/dream_manta.png");
    private static final ResourceLocation GLOW =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/dream_manta_glow.png");

    public DreamMantaRenderer(EntityRendererProvider.Context context) {
        super(context, new DreamMantaModel(context.bakeLayer(DreamMantaModel.LAYER_LOCATION)), 0.85F);
        this.addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                               DreamMantaEntity entity, float limbSwing, float limbSwingAmount,
                               float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
                float alpha = Mth.clamp(0.74F + 0.22F * Mth.sin(ageInTicks * 0.08F), 0.0F, 1.0F);
                if (alpha <= 0.02F) {
                    return;
                }
                VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(GLOW));
                this.getParentModel().renderToBuffer(poseStack, vc, LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, alpha);
            }
        });
    }

    @Override
    protected void scale(DreamMantaEntity entity, PoseStack poseStack, float partialTick) {
        poseStack.scale(1.15F, 1.15F, 1.15F);
    }

    @Override
    public ResourceLocation getTextureLocation(DreamMantaEntity entity) {
        return TEXTURE;
    }
}
