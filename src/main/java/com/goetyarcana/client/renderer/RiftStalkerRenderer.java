package com.goetyarcana.client.renderer;

import com.goetyarcana.client.fx.ShriekPhase2BFX;
import com.goetyarcana.client.model.RiftStalkerModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

/**
 * 裂隙潜猎者（Rift Stalker）高精哥特原生渲染器（128x128 贴图）：虚空暗紫甲壳四足猎手 + 全亮复眼/背脊骨棘与次元裂痕层。
 */
public class RiftStalkerRenderer<T extends Mob> extends MobRenderer<T, RiftStalkerModel<T>> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("goetyarcana", "textures/entity/rift_stalker.png");
    private static final RenderType GLOW = RenderType.eyes(
            new ResourceLocation("goetyarcana", "textures/entity/rift_stalker_glow.png"));

    public RiftStalkerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new RiftStalkerModel<>(ctx.bakeLayer(RiftStalkerModel.LAYER_LOCATION)), 0.55F);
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
