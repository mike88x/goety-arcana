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

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

/**
 * 灵魂套专属「半透明灵魂光翼」玩家渲染层（MC 1.20.1 / Forge）。
 *
 * 接入方式（EntityRenderersEvent.AddLayers 中挂到 "default" 与 "slim" 玩家皮肤上）：
 *     skin.addLayer(new SoulWingsLayer<>(skin, event.getEntityModels(), SoulArmorHelper::hasFullSoulArmor));
 *
 * 特性：
 * - 非飞行状态下彻底隐藏（不挡视线、不与灵魂披风冲突、零渲染开销）；
 * - 开始滑翔时（isFallFlying）在固定 0.25 秒（5 tick，帧率无关）内从背后灵魂凝形展翼；
 * - 结束滑翔落地后在固定 0.35 秒（7 tick）内柔和化雾淡出至隐形；
 * - 滑翔中保持通透半透明灵纱 + 1.05x 灵魂青柔光外晕！
 */
public class SoulWingsLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("goetyarcana", "textures/entity/soul_wings.png");

    /** 起飞凝形耗时（tick，5 tick = 0.25 秒） */
    private static final float FADE_IN_TICKS = 5.0F;
    /** 落地消散耗时（tick，7 tick = 0.35 秒） */
    private static final float FADE_OUT_TICKS = 7.0F;

    private final SoulWingsModel<T> wingsModel;
    private final Predicate<T> shouldRenderPredicate;
    private final Map<Integer, FadeState> fadeStates = new HashMap<>();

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
        int id = entity.getId();
        boolean eligible = !entity.isInvisible() && this.shouldRenderPredicate.test(entity);
        boolean gliding = eligible && entity.isFallFlying();

        FadeState state = this.fadeStates.get(id);
        if (!gliding && state == null) {
            return; // 非飞行且未激活，彻底隐藏、零开销
        }
        if (state == null) {
            state = new FadeState(ageInTicks);
            this.fadeStates.put(id, state);
        }

        // 基于 ageInTicks 的帧率无关平滑插值（60fps 与 600fps 过渡速度完全一致）
        float dt = Mth.clamp(ageInTicks - state.lastAge, 0.0F, 2.0F);
        state.lastAge = ageInTicks;

        if (gliding) {
            state.alpha = Math.min(1.0F, state.alpha + dt / FADE_IN_TICKS);
        } else {
            state.alpha = Math.max(0.0F, state.alpha - dt / FADE_OUT_TICKS);
        }

        if (!gliding && state.alpha <= 0.005F) {
            this.fadeStates.remove(id);
            return; // 已完全化雾隐形，清理状态
        }

        // 平滑缓动曲线（起飞舒展凝形、落地柔和淡出）
        float vis = state.alpha * state.alpha * (3.0F - 2.0F * state.alpha);
        float pulse = 0.5F + 0.5F * Mth.sin(ageInTicks * 0.28F);
        float mainAlpha = (0.68F + 0.08F * pulse) * vis;
        float scale = 0.55F + 0.45F * vis;

        poseStack.pushPose();
        // 跟随玩家躯干（含鞘翅水平俯冲姿态）
        this.getParentModel().body.translateAndRotate(poseStack);
        poseStack.scale(scale, scale, scale);

        this.wingsModel.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);

        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));

        // Pass 1：半透明全亮灵魂光翼主体
        this.wingsModel.renderToBuffer(
                poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                0.92F, 0.98F, 1.0F, mainAlpha
        );

        // Pass 2：柔和灵魂青外光晕
        poseStack.pushPose();
        poseStack.scale(1.05F, 1.05F, 1.05F);
        this.wingsModel.renderToBuffer(
                poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                0.45F, 0.92F, 1.0F, (0.18F + 0.06F * pulse) * vis
        );
        poseStack.popPose();

        poseStack.popPose();
    }

    private static final class FadeState {
        float alpha = 0.0F;
        float lastAge;

        FadeState(float startAge) {
            this.lastAge = startAge;
        }
    }
}
