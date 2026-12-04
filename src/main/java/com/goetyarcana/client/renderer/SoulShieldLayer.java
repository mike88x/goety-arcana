package com.goetyarcana.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/**
 * 灵魂套「灵魂护盾」全身极薄半透明能量光罩 RenderLayer（MC 1.20.1 / Forge 原生，零第三方库）：
 *
 * - 使用原版 RenderType.energySwirl（流动加法能量罩），在盔甲外 1.06x 包裹极轻薄冰青网格流光，
 *   不挡第一人称、不抢盔甲颜值；
 * - 光罩亮度随护盾蓝心比例 (0.0~1.0) 平滑变化；
 * - 受击挡伤时调用 triggerHitFlash(...)：光罩 7 tick 爆亮冰白蓝一瞬 + 受击点刷出六角灵盾波纹；
 * - 护盾清零时调用 triggerBreakBurst(...)：炸出一圈冰银碎晶粒子。
 *
 * 接入方式（EntityRenderersEvent.AddLayers 中挂到 "default" 与 "slim" 玩家皮肤上）：
 *   renderer.addLayer(new SoulShieldLayer<>(renderer, player -> SoulArmor.getShieldHearts(player) / 20.0));
 */
public class SoulShieldLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {

    private static final ResourceLocation SHELL_TEX =
            new ResourceLocation("goetyarcana", "textures/entity/soul_shield_shell.png");

    /** 受击闪耀持续时间（tick） */
    private static final float HIT_FLASH_TICKS = 7.0F;
    private static final Map<Integer, Float> HIT_FLASH_END_AGE = new HashMap<>();

    private final ToDoubleFunction<T> shieldRatioProvider;

    public SoulShieldLayer(RenderLayerParent<T, M> parent, ToDoubleFunction<T> shieldRatioProvider) {
        super(parent);
        this.shieldRatioProvider = shieldRatioProvider;
    }

    /** 护盾受击吸收伤害时调用（客户端）：触发全身光罩爆亮一闪 + 受击六角盾波纹 */
    public static void triggerHitFlash(ClientLevel level, LivingEntity entity,
                                       @Nullable ParticleOptions hitParticle) {
        HIT_FLASH_END_AGE.put(entity.getId(), entity.tickCount + HIT_FLASH_TICKS);
        ParticleOptions p = hitParticle != null ? hitParticle : ParticleTypes.SOUL_FIRE_FLAME;
        double cx = entity.getX();
        double cy = entity.getY() + entity.getBbHeight() * 0.56;
        double cz = entity.getZ();
        // 在身体前方/受击面生成六角灵盾波纹
        double yawRad = Math.toRadians(entity.yBodyRot + 90.0F);
        double ox = Math.cos(yawRad) * 0.55;
        double oz = Math.sin(yawRad) * 0.55;
        level.addParticle(p, true, cx + ox, cy, cz + oz, 0.0, 0.01, 0.0);
    }

    /** 护盾蓝心归零破盾时调用（客户端）：炸出一圈 14 枚冰银碎晶 */
    public static void triggerBreakBurst(ClientLevel level, LivingEntity entity,
                                         @Nullable ParticleOptions shardParticle) {
        HIT_FLASH_END_AGE.remove(entity.getId());
        ParticleOptions p = shardParticle != null ? shardParticle : ParticleTypes.SOUL_FIRE_FLAME;
        RandomSource rng = level.random;
        double cx = entity.getX();
        double cy = entity.getY() + entity.getBbHeight() * 0.52;
        double cz = entity.getZ();
        for (int i = 0; i < 14; i++) {
            double ang = (Math.PI * 2.0 * i / 14.0) + (rng.nextDouble() - 0.5) * 0.3;
            double spd = 0.14 + rng.nextDouble() * 0.12;
            level.addParticle(p, true,
                    cx + Math.cos(ang) * 0.45,
                    cy + (rng.nextDouble() - 0.5) * 0.7,
                    cz + Math.sin(ang) * 0.45,
                    Math.cos(ang) * spd,
                    0.06 + rng.nextDouble() * 0.10,
                    Math.sin(ang) * spd);
        }
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
                       T entity, float limbSwing, float limbSwingAmount, float partialTick,
                       float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity.isInvisible()) return;

        float ratio = (float) Mth.clamp(this.shieldRatioProvider.applyAsDouble(entity), 0.0, 1.0);
        Float endAge = HIT_FLASH_END_AGE.get(entity.getId());
        float hitFlash = 0.0F;
        if (endAge != null) {
            float remain = endAge - ageInTicks;
            if (remain > 0.0F) {
                hitFlash = Mth.clamp(remain / HIT_FLASH_TICKS, 0.0F, 1.0F);
            } else {
                HIT_FLASH_END_AGE.remove(entity.getId());
            }
        }

        if (ratio <= 0.001F && hitFlash <= 0.001F) {
            return; // 无护盾且无受击闪耀，零渲染开销
        }

        // 流动光罩 UV 滚动（缓慢优雅，受击时略加速）
        float scrollU = ageInTicks * 0.012F;
        float scrollV = ageInTicks * 0.016F;
        float pulse = 0.5F + 0.5F * Mth.sin(ageInTicks * 0.18F);

        // 日常克制极薄（0.13~0.28，绝不过曝糊成蓝光，清晰透出菱格网与盔甲），受击瞬间爆亮至 0.92！
        float baseIntensity = (0.12F + 0.14F * ratio + 0.025F * pulse);
        float intensity = Mth.clamp(baseIntensity + hitFlash * 0.68F, 0.0F, 0.95F);

        float r = Mth.lerp(hitFlash, 0.28F, 0.80F) * intensity;
        float g = Mth.lerp(hitFlash, 0.80F, 0.97F) * intensity;
        float b = 1.00F * intensity;

        // 以脚底 (y=1.50F) 为锚点：脚底 0 像素穿地，X/Z 1.18x 完整包裹肩甲胸甲，Y 1.05x 柔和贴合头顶
        float expandXZ = 1.18F + hitFlash * 0.04F;
        float expandY = 1.05F + hitFlash * 0.02F;

        poseStack.pushPose();
        poseStack.translate(0.0F, 1.50F, 0.0F);
        poseStack.scale(expandXZ, expandY, expandXZ);
        poseStack.translate(0.0F, -1.50F, 0.0F);
        VertexConsumer vc = bufferSource.getBuffer(RenderType.energySwirl(SHELL_TEX, scrollU, scrollV));
        this.getParentModel().renderToBuffer(
                poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                r, g, b, 1.0F
        );
        poseStack.popPose();
    }
}
