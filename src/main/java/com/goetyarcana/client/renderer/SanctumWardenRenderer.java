package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.model.SanctumWardenModel;
import com.goetyarcana.entity.SanctumWardenEntity;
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
 * 圣殿四职守卫渲染器：按职业切底图，并用 RenderType.entityTranslucent + FULL_BRIGHT 实时按派系 RGB 染符文层。
 * （严格纯原生：零 RenderType.eyes / 零 ADDITIVE_TRANSPARENCY / 零 disableBlend / 零 Mixin）
 */
public final class SanctumWardenRenderer extends MobRenderer<SanctumWardenEntity, SanctumWardenModel> {

    private static final ResourceLocation TEX_WARRIOR =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/sanctum_warden_warrior.png");
    private static final ResourceLocation TEX_MAGE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/sanctum_warden_mage.png");
    private static final ResourceLocation TEX_SUMMONER =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/sanctum_warden_summoner.png");
    private static final ResourceLocation TEX_RANGER =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/sanctum_warden_ranger.png");
    private static final ResourceLocation RUNE_OVERLAY =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/sanctum_warden_rune_overlay.png");

    public SanctumWardenRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new SanctumWardenModel(ctx.bakeLayer(SanctumWardenModel.LAYER_LOCATION)), 0.52F);
        this.addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack ps, MultiBufferSource buf, int light, SanctumWardenEntity entity,
                               float limbSwing, float limbSwingAmount, float partialTick,
                               float ageInTicks, float netHeadYaw, float headPitch) {
                int rgb = entity.getActiveFaction().rgb;
                float r = ((rgb >> 16) & 0xFF) / 255.0F;
                float g = ((rgb >> 8) & 0xFF) / 255.0F;
                float b = (rgb & 0xFF) / 255.0F;
                VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucent(RUNE_OVERLAY));
                this.getParentModel().renderToBuffer(ps, vc, LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY, r, g, b, 0.94F);
            }
        });
    }

    @Override
    public ResourceLocation getTextureLocation(SanctumWardenEntity entity) {
        return switch (entity.getWardenClass()) {
            case WARRIOR -> TEX_WARRIOR;
            case MAGE -> TEX_MAGE;
            case SUMMONER -> TEX_SUMMONER;
            case RANGER -> TEX_RANGER;
        };
    }
}
