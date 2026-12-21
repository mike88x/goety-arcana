package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.model.LunarSnailModel;
import com.goetyarcana.entity.LunarSnailEntity;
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
 * LunarSnail（goetyarcana:lunar_snail）原生 1.20.1 渲染器（零 Mixin / 零 RenderType.eyes / 零 ADDITIVE）。
 */
public final class LunarSnailRenderer extends MobRenderer<LunarSnailEntity, LunarSnailModel> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/lunar_snail.png");
    private static final ResourceLocation GLOW =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/lunar_snail_glow.png");

    public LunarSnailRenderer(EntityRendererProvider.Context context) {
        super(context, new LunarSnailModel(context.bakeLayer(LunarSnailModel.LAYER_LOCATION)), 0.30F);
        this.addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                               LunarSnailEntity entity, float limbSwing, float limbSwingAmount,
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
    public ResourceLocation getTextureLocation(LunarSnailEntity entity) {
        return TEXTURE;
    }
}
