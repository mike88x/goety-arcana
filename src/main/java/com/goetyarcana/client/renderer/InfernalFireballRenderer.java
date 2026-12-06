package com.goetyarcana.client.renderer;

import com.goetyarcana.client.fx.InfernalFireballVisualHelper;
import com.goetyarcana.entity.InfernalFireballEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

/** 狱火陨弹渲染：交给 InfernalFireballVisualHelper 画立体核心 + 曳光。 */
public class InfernalFireballRenderer extends EntityRenderer<InfernalFireballEntity> {

    public InfernalFireballRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(InfernalFireballEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }

    @Override
    public void render(InfernalFireballEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        InfernalFireballVisualHelper.render(poseStack, bufferSource,
                entity.getDeltaMovement(), entity.tickCount + partialTick, entity.isUnholy());
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }
}
