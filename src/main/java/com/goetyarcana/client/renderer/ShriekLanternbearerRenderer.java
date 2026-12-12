package com.goetyarcana.client.renderer;

import com.goetyarcana.client.model.ShriekLanternbearerModel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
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
    public ResourceLocation getTextureLocation(T entity) {
        return TEXTURE;
    }
}
