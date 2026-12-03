package com.goetyarcana.client.renderer;

import com.goetyarcana.client.model.SoulWingsModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import java.util.function.Predicate;

/**
 * 灵魂套专属「半透明灵魂光翼」玩家渲染层（MC 1.20.1 / Forge）。
 *
 * 接入方式（EntityRenderersEvent.AddLayers 中挂到 "default" 与 "slim" 玩家皮肤上）：
 *     skin.addLayer(new SoulWingsLayer<>(skin, event.getEntityModels(), SoulArmorHelper::hasFullSoulArmor));
 *
 * 特性：
 * - 陆地收拢时为柔和半透明灵纱（alpha ~0.68，不抢戏）；
 * - 鞘翅滑翔时亮度与不透明度提升（alpha ~0.88）+ 叠一层 1.05x 灵魂青柔光外晕！
 */
public class SoulWingsLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("goetyarcana", "textures/entity/soul_wings.png");

    private final SoulWingsModel<T> wingsModel;
    private final Predicate<T> shouldRenderPredicate;

    public SoulWingsLayer(RenderLayerParent<T, M> parent, EntityModelSet modelSet,
                          Predicate<T> shouldRenderPredicate) {
        super(parent);
        this.wingsModel = new SoulWingsModel<>(modelSet.bakeLayer(SoulWingsModel.LAYER_LOCATION));
        this.shouldRenderPredicate = shouldRenderPredicate;
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
                       T entity, float limbSwing, float limbSwingAmount, float partialTick,
                       float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity.isInvisible() || !this.shouldRenderPredicate.test(entity)) {
            return;
        }

        boolean gliding = entity.isFallFlying();
        float pulse = 0.5F + 0.5F * Mth.sin(ageInTicks * (gliding ? 0.28F : 0.12F));
        // 更轻盈通透的半透明灵纱质感（陆地 0.48~0.56，滑翔 0.68~0.76）
        float mainAlpha = gliding ? (0.68F + 0.08F * pulse) : (0.48F + 0.08F * pulse);

        poseStack.pushPose();
        // 跟随玩家躯干（含潜行前倾与鞘翅水平俯冲姿态！）
        this.getParentModel().body.translateAndRotate(poseStack);

        this.wingsModel.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);

        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));

        // Pass 1：半透明全亮灵魂光翼主体
        this.wingsModel.renderToBuffer(
                poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                0.92F, 0.98F, 1.0F, mainAlpha
        );

        // Pass 2：滑翔时额外叠一层柔和灵魂青外光晕，视觉气势瞬间拉满！
        if (gliding) {
            poseStack.pushPose();
            poseStack.scale(1.05F, 1.05F, 1.05F);
            this.wingsModel.renderToBuffer(
                    poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    0.45F, 0.92F, 1.0F, 0.18F + 0.06F * pulse
            );
            poseStack.popPose();
        }

        poseStack.popPose();
    }
}
