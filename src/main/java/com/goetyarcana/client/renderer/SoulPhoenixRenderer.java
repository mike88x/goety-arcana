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
 * - 通透半透明灵体质感（不再是实心不透明模型）；
 * - 越往前飞越透明，临近寿命终点时羽化膨胀、柔和淡出消失；
 * - 射出前 5 tick 从箭矢形态迅猛展翼凝形；
 * - 双层全亮自发光渲染：内层半透明灵魂本体 + 外层脉动灵魂青光罩。
 */
public class SoulPhoenixRenderer<T extends Entity> extends EntityRenderer<T> {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("goetyarcana", "textures/entity/soul_phoenix.png");

    /**
     * 灵魂凤凰预期最大飞行寿命（tick），用于计算“越飞越透明直至消散”的淡出曲线。
     * 请与服务端 SoulPhoenixEntity 的最大存活 tick 保持一致（例如 60 = 3秒，80 = 4秒）。
     */
    public static float MAX_LIFE_TICKS = com.goetyarcana.entity.SoulPhoenixEntity.LIFETIME;

    private final SoulPhoenixModel<T> model;

    public SoulPhoenixRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.model = new SoulPhoenixModel<>(ctx.bakeLayer(SoulPhoenixModel.LAYER_LOCATION));
        this.shadowRadius = 0.0F; // 灵体不投射地面黑圆影
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        float age = entity.tickCount + partialTick;
        float lifeRatio = Mth.clamp(age / Math.max(1.0F, MAX_LIFE_TICKS), 0.0F, 1.0F);

        // 1) 计算灵体透明度：前 4 tick 快速凝形 -> 中段随飞行持续变透明 -> 最后 25% 柔和羽化归零
        float fadeIn = Mth.clamp(age / 4.0F, 0.0F, 1.0F);
        float flightFade = 1.0F - 0.52F * lifeRatio; // 飞行中自然从 1.0 衰减到 0.48
        float endFade = lifeRatio > 0.75F
                ? 1.0F - smoothstep((lifeRatio - 0.75F) / 0.25F)
                : 1.0F;

        // 主体基准最高不透明度 0.72（通透灵魂体，透出背景星空/场景）
        float mainAlpha = 0.72F * fadeIn * flightFade * endFade;
        if (mainAlpha <= 0.015F) {
            return; // 已经完全消散，跳过绘制
        }

        poseStack.pushPose();

        // 2) 对齐弹射物飞行方向（AbstractArrow/Projectile 朝前需直接用 yaw 与 -pitch）
        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(-pitch));

        // 3) 前 5 tick 迅猛展翼绽放；末段消散时轻微羽化扩散
        float spawnT = Mth.clamp(age / 5.0F, 0.0F, 1.0F);
        float spawnScale = 0.35F + 0.65F * (1.0F - (1.0F - spawnT) * (1.0F - spawnT));
        float dissolveExpand = 1.0F + 0.12F * (1.0F - endFade);
        float baseScale = 1.05F * spawnScale * dissolveExpand;

        poseStack.scale(-baseScale, -baseScale, baseScale);
        poseStack.translate(0.0F, -0.75F, 0.0F);

        // 驱动骨骼动画
        this.model.setupAnim(entity, 0.0F, 0.0F, age, 0.0F, 0.0F);

        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));

        // 4) Pass 1：半透明全亮灵魂凤凰本体（微带冰青润色）
        this.model.renderToBuffer(
                poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                0.90F, 0.98F, 1.0F, mainAlpha
        );

        // 5) Pass 2：外层灵焰光晕罩（随寿命末期略微扩散化雾）
        float haloPulse = (0.24F + 0.07F * Mth.sin(age * 0.65F)) * fadeIn * flightFade * endFade;
        float haloScale = 1.08F + 0.16F * (1.0F - endFade);
        poseStack.pushPose();
        poseStack.scale(haloScale, haloScale, haloScale);
        this.model.renderToBuffer(
                poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                0.48F, 0.90F, 1.0F, haloPulse
        );
        poseStack.popPose();

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    private static float smoothstep(float x) {
        float t = Mth.clamp(x, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return TEXTURE;
    }
}
