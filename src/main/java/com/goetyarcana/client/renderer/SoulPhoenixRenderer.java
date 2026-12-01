package com.goetyarcana.client.renderer;

import com.goetyarcana.client.model.SoulPhoenixModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * 灵魂凤凰（Soul Phoenix）弹射物渲染器（MC 1.20.1 / Forge）。
 * 特性：
 * - 自动按弹射物偏航/俯仰角（yRot / xRot）对齐破空飞行方向；
 * - 射出前 5 tick 从箭矢形态迅猛展翼绽放（0.35x -> 1.0x 弹性过渡）；
 * - 双层全亮自发光渲染：内层炽亮灵魂实体 + 外层 1.07x 柔和半透明灵焰光罩。
 */
public class SoulPhoenixRenderer<T extends Entity> extends EntityRenderer<T> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("goetyarcana", "textures/entity/soul_phoenix.png");

    private final SoulPhoenixModel<T> model;

    public SoulPhoenixRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.model = new SoulPhoenixModel<>(ctx.bakeLayer(SoulPhoenixModel.LAYER_LOCATION));
        this.shadowRadius = 0.0F; // 灵质光影弹体不投射地面黑圆影
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        poseStack.pushPose();

        // 1) 对齐弹射物飞行方向（兼容 AbstractArrow / Projectile 的 yRot 与 xRot）
        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
        // MC 模型默认朝 -Z，按速度方向旋转对齐
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 180.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));

        // 2) 射出前 5 tick 迅猛展翼绽放缩放（easeOutBack 质感）
        float age = entity.tickCount + partialTick;
        float spawnT = Mth.clamp(age / 5.0F, 0.0F, 1.0F);
        float baseScale = 1.05F * (0.35F + 0.65F * (1.0F - (1.0F - spawnT) * (1.0F - spawnT)));
        // EntityModel 坐标系 Y 向下，翻转使背部朝上
        poseStack.scale(-baseScale, -baseScale, baseScale);
        poseStack.translate(0.0F, -0.75F, 0.0F);

        // 驱动骨骼动画
        this.model.setupAnim(entity, 0.0F, 0.0F, age, 0.0F, 0.0F);

        // 3) Pass 1：主灵质凤凰（全亮自发光，通透锐利）
        VertexConsumer mainVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));
        this.model.renderToBuffer(
                poseStack, mainVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                1.0F, 1.0F, 1.0F, 0.94F
        );

        // 4) Pass 2：外层灵焰光晕罩（轻微放大 + 柔和灵魂青脉动透明层）
        float haloPulse = 0.24F + 0.08F * Mth.sin(age * 0.65F);
        poseStack.pushPose();
        poseStack.scale(1.07F, 1.07F, 1.07F);
        this.model.renderToBuffer(
                poseStack, mainVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                0.55F, 0.92F, 1.0F, haloPulse
        );
        poseStack.popPose();

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return TEXTURE;
    }
}
