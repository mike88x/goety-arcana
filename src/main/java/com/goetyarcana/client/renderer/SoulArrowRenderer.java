package com.goetyarcana.client.renderer;

import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.projectile.AbstractArrow;

/**
 * 灵魂箭实体渲染器（直接继承原版 ArrowRenderer，UV 100% 兼容，附带全亮自发光）。
 */
public class SoulArrowRenderer<T extends AbstractArrow> extends ArrowRenderer<T> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("goetyarcana", "textures/entity/projectiles/soul_arrow.png");

    public SoulArrowRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return TEXTURE;
    }

    @Override
    protected int getBlockLightLevel(T entity, BlockPos pos) {
        return 15; // 黑夜/末地保持灵魂冰蓝微光，不变黑
    }
}
