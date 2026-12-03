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
 * 灵魂套专属「灵魂光翼」玩家渲染层（MC 1.20.1 / Forge）。
 *
 * 接入方式（EntityRenderersEvent.AddLayers 中挂到 "default" 与 "slim" 玩家皮肤上）：
 *     skin.addLayer(new SoulWingsLayer<>(skin, event.getEntityModels(), SoulArmorHelper::hasFullSoulArmor));
 *
 * 三段式「灵魂凝形 / 反向化雾」动态显现机制（全帧率无关）：
 * - 非飞行态：彻底隐藏，不挡视线、不与灵魂披风冲突、零渲染开销；
 * - 起飞滑翔（约 0.70 秒 / 14 tick）：
 *     1) 隐形 -> 半透明灵纱初凝（灵魂蓝外光晕先勾勒出翼形轮廓，双翼自背后舒展）；
 *     2) 半透明幽灵羽翼停驻（清晰可见通透灵纱层次）；
 *     3) 彻底凝实完全显现（冰银白蓝提纯 + 瞬间凝实柔光微闪，最终保持饱满自发光大翼）；
 * - 停止飞行（约 0.60 秒 / 12 tick）：
 *     严格反向演化：完全显现 -> 退回半透明灵纱 -> 外光晕微扩化雾 -> 彻底隐形并清理状态。
 */
public class SoulWingsLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("goetyarcana", "textures/entity/soul_wings.png");

    /** 起飞凝形总耗时（14 tick = 0.70 秒，清晰呈现 隐形 -> 半透明 -> 完全显现） */
    private static final float FADE_IN_TICKS = 14.0F;
    /** 落地消散总耗时（12 tick = 0.60 秒，丝滑反向退回半透明并化雾隐形） */
    private static final float FADE_OUT_TICKS = 12.0F;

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

        // 基于 ageInTicks 的帧率无关进度推进（60fps 与 800fps 过渡节奏完全一致）
        float dt = Mth.clamp(ageInTicks - state.lastAge, 0.0F, 2.0F);
        state.lastAge = ageInTicks;

        if (gliding) {
            state.progress = Math.min(1.0F, state.progress + dt / FADE_IN_TICKS);
        } else {
            state.progress = Math.max(0.0F, state.progress - dt / FADE_OUT_TICKS);
        }

        if (!gliding && state.progress <= 0.004F) {
            this.fadeStates.remove(id);
            return; // 已完全化雾隐形，清理状态
        }

        float p = state.progress;
        float pulse = 0.5F + 0.5F * Mth.sin(ageInTicks * 0.28F);

        // 三段式不透明度曲线：
        //   0.00 ~ 0.38：隐形 -> 半透明灵纱（0.00 -> 0.45）
        //   0.38 ~ 0.68：半透明灵纱柔缓停驻（0.45 -> 0.56），让半透明阶段肉眼清晰可见
        //   0.68 ~ 1.00：凝实完全显现（0.56 -> 0.96 + 轻呼吸脉动）
        float baseAlpha = computeThreeStageAlpha(p);
        float mainAlpha = Mth.clamp(baseAlpha + (p > 0.85F ? 0.04F * pulse : 0.0F), 0.0F, 1.0F);

        // 色彩提纯：半透明灵纱态偏幽冷灵蓝 -> 完全显现态提纯为晶透冰银白蓝
        float solidify = smoothstep(0.60F, 1.00F, p);
        float r = Mth.lerp(solidify, 0.64F, 0.95F);
        float g = Mth.lerp(solidify, 0.91F, 0.99F);
        float b = 1.00F;

        // 尺寸舒展：起飞时从 0.72x 顺滑舒展至 1.0x（落地消散时反向轻收）
        float scale = 0.72F + 0.28F * smoothstep(0.0F, 0.55F, p);

        // 外光晕演进：半透明阶段光晕略宽勾勒轮廓，跨越凝实点(p≈0.85)时柔和点亮一瞬，完全显现后回落为稳态柔光
        float haloAppear = smoothstep(0.0F, 0.30F, p);
        float dFlash = (p - 0.85F) / 0.13F;
        float condenseFlash = (float) Math.exp(-dFlash * dFlash) * 0.22F;
        float haloAlpha = Mth.clamp((0.22F * haloAppear * (1.0F - 0.30F * solidify)) + condenseFlash + (0.05F * pulse * solidify), 0.0F, 0.55F);
        float haloScale = Mth.lerp(solidify, 1.12F, 1.05F);
        if (!gliding) {
            // 消散退场时外光晕略微扩散化雾，增强消散仪式感
            haloScale += (1.0F - p) * 0.06F;
        }

        poseStack.pushPose();
        // 跟随玩家躯干（含鞘翅水平俯冲姿态）
        this.getParentModel().body.translateAndRotate(poseStack);
        poseStack.scale(scale, scale, scale);

        // 将显现进度同步传给模型：展开与收拢随进度丝滑插值，落地消散不生硬弹回
        this.wingsModel.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, p);

        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));

        // Pass 1：灵魂光翼主体（隐形 -> 半透明灵纱 -> 完全显现）
        this.wingsModel.renderToBuffer(
                poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                r, g, b, mainAlpha
        );

        // Pass 2：灵魂青外光晕（初凝勾边 / 凝实微闪 / 退场化雾）
        if (haloAlpha > 0.01F) {
            poseStack.pushPose();
            poseStack.scale(haloScale, haloScale, haloScale);
            this.wingsModel.renderToBuffer(
                    poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    0.45F, 0.92F, 1.0F, haloAlpha
            );
            poseStack.popPose();
        }

        poseStack.popPose();
    }

    private static float computeThreeStageAlpha(float p) {
        if (p <= 0.38F) {
            return 0.45F * smoothstep(0.0F, 0.38F, p);
        }
        if (p <= 0.68F) {
            float t = (p - 0.38F) / 0.30F;
            return Mth.lerp(t, 0.45F, 0.56F);
        }
        return Mth.lerp(smoothstep(0.68F, 1.00F, p), 0.56F, 0.96F);
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / (edge1 - edge0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static final class FadeState {
        float progress = 0.0F;
        float lastAge;

        FadeState(float startAge) {
            this.lastAge = startAge;
        }
    }
}
