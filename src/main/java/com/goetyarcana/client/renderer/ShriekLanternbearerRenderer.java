package com.goetyarcana.client.renderer;

import com.goetyarcana.client.fx.ShriekPhase2BFX;
import com.goetyarcana.client.model.ShriekLanternbearerModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

/**
 * 提灯招魂俑（Shriek Lanternbearer）高精哥特原生渲染器（128x128 贴图）：深兜帽巫师长袍 + 独立全亮幽鸣魂火提灯/双瞳发光层。
 */
public class ShriekLanternbearerRenderer<T extends Mob> extends MobRenderer<T, ShriekLanternbearerModel<T>> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("goetyarcana", "textures/entity/shriek_lanternbearer.png");
    private static final RenderType GLOW = RenderType.eyes(
            new ResourceLocation("goetyarcana", "textures/entity/shriek_lanternbearer_glow.png"));

    public ShriekLanternbearerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new ShriekLanternbearerModel<>(ctx.bakeLayer(ShriekLanternbearerModel.LAYER_LOCATION)), 0.50F);
        this.addLayer(new EyesLayer<>(this) {
            @Override
            public RenderType renderType() {
                return GLOW;
            }
        });
    }

    @Override
    protected RenderType getRenderType(T entity, boolean bodyVisible, boolean translucent, boolean glowing) {
        if (bodyVisible && ShriekPhase2BFX.getBanishDissolveProgress(entity.getId()) >= 0.0F) {
            return RenderType.entityTranslucent(this.getTextureLocation(entity));
        }
        return super.getRenderType(entity, bodyVisible, translucent, glowing);
    }

    @Override
    protected void scale(T entity, PoseStack poseStack, float partialTick) {
        float dp = ShriekPhase2BFX.getBanishDissolveProgress(entity.getId());
        if (dp >= 0.0F) {
            float ease = dp * dp;
            poseStack.translate(0.0F, -ease * 0.72F, 0.0F);
            float sxz = Mth.lerp(ease, 1.0F, 0.24F);
            float sy = Mth.lerp(ease, 1.0F, 1.16F) * Mth.lerp(dp * dp * dp, 1.0F, 0.28F);
            poseStack.scale(sxz, sy, sxz);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return TEXTURE;
    }
}
