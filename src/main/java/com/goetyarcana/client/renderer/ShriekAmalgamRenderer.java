package com.goetyarcana.client.renderer;

import com.goetyarcana.client.fx.ShriekPhase2BFX;
import com.goetyarcana.client.fx.ShriekPhase3FX;
import com.goetyarcana.client.model.ShriekAmalgamModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

/**
 * 尖啸之夜 Phase 3 限定精英怪「尖啸拼骸（Shriek Amalgam）」原生 3D 渲染器（256x256）。
 * <p>挂载全亮发光眼层；在 1B 撕裂拼装开场期与晨光「魂归幽冥」退场期自动切为 {@code entityTranslucent} 实现同步渐显/淡出。</p>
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
            public RenderType renderType() {
                return GLOW;
            }
        });
    }

    @Override
    protected RenderType getRenderType(T entity, boolean bodyVisible, boolean translucent, boolean glowing) {
        if (bodyVisible && (ShriekPhase3FX.isAmalgamIntroTranslucent(entity.getId())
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
