package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.model.DreamGazerModel;
import com.goetyarcana.entity.DreamGazerEntity;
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
import javax.annotation.Nullable;

/**
 * DreamGazer（goetyarcana:dream_gazer）原生 1.20.1 渲染器（零 Mixin / 零 RenderType.eyes / 零 ADDITIVE）。
 */
public final class DreamGazerRenderer extends MobRenderer<DreamGazerEntity, DreamGazerModel> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/dream_gazer.png");
    private static final ResourceLocation GLOW =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/dream_gazer_glow.png");

    public DreamGazerRenderer(EntityRendererProvider.Context context) {
        super(context, new DreamGazerModel(context.bakeLayer(DreamGazerModel.LAYER_LOCATION)), 0.00F);
        this.addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                               DreamGazerEntity entity, float limbSwing, float limbSwingAmount,
                               float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
                float alpha = Mth.clamp(0.68F + 0.32F * entity.getStareIntensity(), 0.0F, 1.0F);
                if (alpha <= 0.02F) {
                    return;
                }
                VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(GLOW));
                this.getParentModel().renderToBuffer(poseStack, vc, LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, alpha);
            }
        });
    }

    @Nullable
    @Override
    protected RenderType getRenderType(DreamGazerEntity entity, boolean bodyVisible, boolean translucent, boolean glowing) {
        float fade = entity.getFadeAlpha();
        if (fade < 0.99F) {
            return RenderType.entityTranslucent(TEXTURE);
        }
        return super.getRenderType(entity, bodyVisible, translucent, glowing);
    }

    @Override
    public void render(DreamGazerEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        if (entity.isInvisible() || entity.getFadeAlpha() <= 0.02F) {
            return;
        }
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(DreamGazerEntity entity) {
        return TEXTURE;
    }
}
