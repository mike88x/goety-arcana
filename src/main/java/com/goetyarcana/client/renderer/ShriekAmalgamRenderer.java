package com.goetyarcana.client.renderer;

import com.goetyarcana.client.fx.ShriekPhase2BFX;
import com.goetyarcana.client.fx.ShriekPhase3FX;
import com.goetyarcana.client.model.ShriekAmalgamModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

/**
 * 尖啸之夜 Phase 3 限定精英怪「尖啸拼骸（Shriek Amalgam）」原生 3D 渲染器（256x256）。
 * <p>挂载支持核心熄灭衰减的全亮发光层，取消死亡侧翻并联动 55t 独立散架消散演出。</p>
 */
public class ShriekAmalgamRenderer<T extends Mob> extends MobRenderer<T, ShriekAmalgamModel<T>> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("goetyarcana", "textures/entity/shriek_amalgam.png");
    private static final RenderType GLOW = RenderType.eyes(
            new ResourceLocation("goetyarcana", "textures/entity/shriek_amalgam_glow.png"));

    public ShriekAmalgamRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new ShriekAmalgamModel<>(ctx.bakeLayer(ShriekAmalgamModel.LAYER_LOCATION)), 0.85F);
        this.addLayer(new EyesLayer<>(this) {
            @Override
            public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, T entity,
                               float limbSwing, float limbSwingAmount, float partialTicks,
                               float ageInTicks, float netHeadYaw, float headPitch) {
                ShriekAmalgamModel<T> model = this.getParentModel();
                float glow = model.getCoreGlowIntensity();
                float alpha = model.getRenderAlpha();
                if (glow * alpha <= 0.02F) {
                    return;
                }
                VertexConsumer vc = buffer.getBuffer(this.renderType());
                model.renderToBuffer(poseStack, vc, 15728640, OverlayTexture.NO_OVERLAY,
                        glow, glow, glow, glow);
            }

            @Override
            public RenderType renderType() {
                return GLOW;
            }
        });
    }

    @Override
    protected float getFlipDegrees(T entity) {
        return 0.0F;
    }

    @Override
    protected RenderType getRenderType(T entity, boolean bodyVisible, boolean translucent, boolean glowing) {
        if (bodyVisible && (ShriekPhase3FX.isAmalgamIntroTranslucent(entity.getId())
                || ShriekPhase3FX.isAmalgamDeathTranslucent(entity.getId())
                || entity.deathTime > 0
                || ShriekPhase2BFX.getBanishDissolveProgress(entity.getId()) >= 0.0F)) {
            return RenderType.entityTranslucent(this.getTextureLocation(entity));
        }
        return super.getRenderType(entity, bodyVisible, translucent, glowing);
    }

    @Override
    protected void scale(T entity, PoseStack poseStack, float partialTick) {
        float dp = ShriekPhase2BFX.getBanishDissolveProgress(entity.getId());
        if (dp >= 0.0F) {
            float ease = dp * dp;
            poseStack.translate(0.0F, -ease * 0.90F, 0.0F);
            float sxz = Mth.lerp(ease, 1.0F, 0.20F);
            float sy = Mth.lerp(ease, 1.0F, 1.18F) * Mth.lerp(dp * dp * dp, 1.0F, 0.24F);
            poseStack.scale(sxz, sy, sxz);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return TEXTURE;
    }
}
