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
import net.minecraft.util.Mth;

/**
 * 蚀魂咏者（goetyarcana:soul_cantor）V5 渲染器：
 * 128x128 + 常态青蓝呼吸发光层 + 狂暴炽烈绯紫/暗红脉冲发光层（零 RenderType.eyes / 零 ADDITIVE）。
 */
public final class SoulCantorRenderer extends MobRenderer<SoulCantorEntity, SoulCantorModel> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/soul_cantor.png");
    private static final ResourceLocation GLOW =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/soul_cantor_glow.png");
    private static final ResourceLocation GLOW_ENRAGED =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/soul_cantor_glow_enraged.png");

    public SoulCantorRenderer(EntityRendererProvider.Context context) {
        super(context, new SoulCantorModel(context.bakeLayer(SoulCantorModel.LAYER_LOCATION)), 0.45F);
        this.addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                               SoulCantorEntity entity, float limbSwing, float limbSwingAmount,
                               float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
                int enrageAnim = entity.getEnrageAnimTicks();
                if (enrageAnim > 0) {
                    float t = Mth.clamp(1.0F - enrageAnim / 24.0F, 0.0F, 1.0F);
                    renderGlow(poseStack, buffer, GLOW, 1.0F - t);
                    renderGlow(poseStack, buffer, GLOW_ENRAGED, t);
                    return;
                }
                if (entity.isEnraged()) {
                    float pulse = 0.78F + 0.22F * (0.5F + 0.5F * Mth.sin(ageInTicks * 0.35F));
                    float alpha = entity.getCastTicks() > 0 ? 1.0F : pulse;
                    renderGlow(poseStack, buffer, GLOW_ENRAGED, alpha);
                    return;
                }
                float alpha;
                if (entity.isChanting() || entity.getCastTicks() > 0) {
                    alpha = 1.0F;
                } else {
                    alpha = 0.78F + 0.16F * Mth.sin(ageInTicks * 0.11F);
                }
                renderGlow(poseStack, buffer, GLOW, Mth.clamp(alpha, 0.0F, 1.0F));
            }

            private void renderGlow(PoseStack poseStack, MultiBufferSource buffer, ResourceLocation tex, float alpha) {
                if (alpha <= 0.02F) return;
                VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucentEmissive(tex));
                this.getParentModel().renderToBuffer(poseStack, vc, LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, alpha);
            }
        });
    }

    @Override
    protected void scale(SoulCantorEntity entity, PoseStack poseStack, float partialTick) {
        float s = entity.isEnraged() ? 1.08F : 1.04F;
        poseStack.scale(s, s, s);
    }

    @Override
    public ResourceLocation getTextureLocation(SoulCantorEntity entity) {
        return TEXTURE;
    }
}
