package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.model.SoulBulwarkModel;
import com.goetyarcana.entity.SoulBulwarkEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public final class SoulBulwarkRenderer extends MobRenderer<SoulBulwarkEntity, SoulBulwarkModel> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/soul_bulwark.png");

    public SoulBulwarkRenderer(EntityRendererProvider.Context context) {
        super(context, new SoulBulwarkModel(context.bakeLayer(SoulBulwarkModel.LAYER_LOCATION)), 0.55F);
    }

    @Override
    public ResourceLocation getTextureLocation(SoulBulwarkEntity entity) {
        return TEXTURE;
    }
}
