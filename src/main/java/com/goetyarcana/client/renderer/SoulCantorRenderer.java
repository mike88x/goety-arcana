package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.model.SoulCantorModel;
import com.goetyarcana.entity.SoulCantorEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public final class SoulCantorRenderer extends MobRenderer<SoulCantorEntity, SoulCantorModel> {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/soul_cantor.png");

    public SoulCantorRenderer(EntityRendererProvider.Context context) {
        super(context, new SoulCantorModel(context.bakeLayer(SoulCantorModel.LAYER_LOCATION)), 0.4F);
    }

    @Override
    public ResourceLocation getTextureLocation(SoulCantorEntity entity) {
        return TEXTURE;
    }
}
