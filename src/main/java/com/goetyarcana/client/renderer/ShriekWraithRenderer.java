package com.goetyarcana.client.renderer;

import com.goetyarcana.client.fx.ShriekPhase2BFX;
import com.goetyarcana.client.model.ShriekWraithModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

/**
 * 幽鸣怨灵（Shriek Wraith）高精哥特原生渲染器（128x128 贴图）：深板岩破损广袖黑袍 + 独立全亮鬼面/断碑/骨片发光层。
 */
public class ShriekWraithRenderer<T extends Mob> extends MobRenderer<T, ShriekWraithModel<T>> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("goetyarcana", "textures/entity/shriek_wraith.png");
    private static final RenderType GLOW = RenderType.eyes(
            new ResourceLocation("goetyarcana", "textures/entity/shriek_wraith_glow.png"));

    public ShriekWraithRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new ShriekWraithModel<>(ctx.bakeLayer(ShriekWraithModel.LAYER_LOCATION)), 0.42F);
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
        // 模型自身已带约 0.32 格悬空偏移；在 scale 阶段 Y 负方向为世界向上，微调轻微悬浮感即可
        float hover = 0.06F + 0.04F * Mth.sin((entity.tickCount + partialTick) * 0.12F);
        poseStack.translate(0.0F, -hover, 0.0F);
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
