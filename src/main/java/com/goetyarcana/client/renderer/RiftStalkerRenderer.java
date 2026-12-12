package com.goetyarcana.client.renderer;

import com.goetyarcana.client.model.RiftStalkerModel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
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
    public ResourceLocation getTextureLocation(T entity) {
        return TEXTURE;
    }
}
