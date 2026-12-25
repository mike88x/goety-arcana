package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.model.SanctumWardenMageModel;
import com.goetyarcana.client.model.SanctumWardenRangerModel;
import com.goetyarcana.client.model.SanctumWardenSummonerModel;
import com.goetyarcana.client.model.SanctumWardenWarriorModel;
import com.goetyarcana.entity.SanctumWardenEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * 圣殿四职守卫 V3.2 渲染器：全部 4 职统一走原版 LivingEntityRenderer 管线，
 * 修复非战士职业朝向反向（180°）、缺失平滑转身插值及死亡僵直站立问题。
 * （严格纯原生：零 RenderType.eyes / 零 ADDITIVE_TRANSPARENCY / 零 disableBlend / 零 Mixin）
 */
public final class SanctumWardenRenderer extends MobRenderer<SanctumWardenEntity, EntityModel<SanctumWardenEntity>> {

    private static final ResourceLocation[] TEX = {
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/sanctum_warden_warrior.png"),
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/sanctum_warden_mage.png"),
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/sanctum_warden_summoner.png"),
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/sanctum_warden_ranger.png")
    };
    private static final ResourceLocation[] RUNE = {
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/sanctum_warden_warrior_rune.png"),
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/sanctum_warden_mage_rune.png"),
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/sanctum_warden_summoner_rune.png"),
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/sanctum_warden_ranger_rune.png")
    };

    private final EntityModel<SanctumWardenEntity>[] models;

    @SuppressWarnings("unchecked")
    public SanctumWardenRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new SanctumWardenWarriorModel(ctx.bakeLayer(SanctumWardenWarriorModel.LAYER_LOCATION)), 0.56F);
        this.models = new EntityModel[]{
                this.model,
                new SanctumWardenMageModel(ctx.bakeLayer(SanctumWardenMageModel.LAYER_LOCATION)),
                new SanctumWardenSummonerModel(ctx.bakeLayer(SanctumWardenSummonerModel.LAYER_LOCATION)),
                new SanctumWardenRangerModel(ctx.bakeLayer(SanctumWardenRangerModel.LAYER_LOCATION))
        };
        this.addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack ps, MultiBufferSource buf, int light, SanctumWardenEntity entity,
                               float limbSwing, float limbSwingAmount, float partialTick,
                               float ageInTicks, float netHeadYaw, float headPitch) {
                int idx = entity.getWardenClass().ordinal();
                int rgb = entity.getActiveFaction().rgb;
                float r = ((rgb >> 16) & 0xFF) / 255.0F;
                float g = ((rgb >> 8) & 0xFF) / 255.0F;
                float b = (rgb & 0xFF) / 255.0F;
                VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(RUNE[idx]));
                this.getParentModel().renderToBuffer(ps, vc, LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY, r, g, b, 0.96F);
            }
        });
    }

    @Override
    public void render(SanctumWardenEntity entity, float entityYaw, float partialTick, PoseStack ps,
                       MultiBufferSource buf, int packedLight) {
        this.model = models[entity.getWardenClass().ordinal()];
        super.render(entity, entityYaw, partialTick, ps, buf, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(SanctumWardenEntity entity) {
        return TEX[entity.getWardenClass().ordinal()];
    }
}
