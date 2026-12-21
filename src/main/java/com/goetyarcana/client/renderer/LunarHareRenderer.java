package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.model.LunarHareModel;
import com.goetyarcana.entity.LunarHareEntity;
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
 * LunarHare（goetyarcana:lunar_hare）原生 1.20.1 渲染器（零 Mixin / 零 RenderType.eyes / 零 ADDITIVE）。
 */
public final class LunarHareRenderer extends MobRenderer<LunarHareEntity, LunarHareModel> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/lunar_hare.png");
    private static final ResourceLocation GLOW =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/lunar_hare_glow.png");

    public LunarHareRenderer(EntityRendererProvider.Context context) {
        super(context, new LunarHareModel(context.bakeLayer(LunarHareModel.LAYER_LOCATION)), 0.28F);
        this.addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                               LunarHareEntity entity, float limbSwing, float limbSwingAmount,
                               float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
                float alpha = Mth.clamp(0.78F + 0.18F * Mth.sin(ageInTicks * 0.09F), 0.0F, 1.0F);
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
    public ResourceLocation getTextureLocation(LunarHareEntity entity) {
        return TEXTURE;
    }
}
