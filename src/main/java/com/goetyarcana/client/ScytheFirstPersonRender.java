package com.goetyarcana.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 虚空镰刀第一人称手持动画（RenderHandEvent）：
 * - 独立于第三人称，绝不让视角跟着转 360° 晕屏
 * - 配合 3D 重型裂隙战镰挂点，保持准星视野清爽同时保留边缘锋芒质感
 * - 平A：右侧斜扫过屏幕下方再回位，准星区域始终清爽
 * - 蓄力：靠右上抬架刀 + 随进度略前送 + 满蓄瞬间前顶脉冲反馈
 * - 松手前劈：从蓄力位直接干脆斜劈向左下方并短暂顿滞
 */
@Mod.EventBusSubscriber(modid = "goetyarcana", value = Dist.CLIENT)
public final class ScytheFirstPersonRender {

    private ScytheFirstPersonRender() {}

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        if (!ScytheAnimationState.isVoidScythe(event.getItemStack())) return;

        InteractionHand hand = event.getHand();
        float h = ScytheAnimationState.getHandSign(player, hand); // +1 右手 / -1 左手
        ScytheAnimationState.PlayerAnimData data = ScytheAnimationState.get(player);
        PoseStack pose = event.getPoseStack();
        // 原版 ItemInHandRenderer 已在外层包裹 pushPose/popPose，此处直接施加手部变换即可
        float pt = event.getPartialTick();

        // 松手首 tick 已经累加了 releaseTicks。先处理斩击，避免蓄力淡出吞掉起手。
        if (data.releasing) {
            float t = Mth.clamp((data.releaseTicks - 1.0F + pt)
                    / (ScytheAnimationState.RELEASE_DURATION - 1.0F), 0.0F, 1.0F);
            float slash = ScytheAnimationState.smoothstep(t / 0.34F);
            float weight = 1.0F - ScytheAnimationState.smoothstep((t - 0.68F) / 0.32F);
            applyScythePose(pose, h, weight, data.lastChargeProgress, slash, 0, 0);
            return;
        }

        float blend = Mth.lerp(pt, data.prevChargeBlend, data.chargeBlend);
        if (blend > 0.0F) {
            float c = data.wasCharging
                    ? Mth.clamp((data.lastChargeTicks - 1.0F + pt) / ScytheAnimationState.FULL_CHARGE_TICKS, 0, 1)
                    : data.lastChargeProgress;
            float age = player.tickCount + pt;
            float tremor = c >= 0.995F ? Mth.sin(age * 0.28F) * 0.005F
                    : Mth.sin(age * 2.2F) * 0.004F * Math.max(0, (c - 0.45F) / 0.55F);
            applyScythePose(pose, h, ScytheAnimationState.smoothstep(blend), c, 0,
                    tremor, data.fullChargePulse * 0.032F);
            return;
        }

        // 3. 平A 斜向横扫（14 tick）：重武器沉稳起势 + 扎实扫过 + 惯性收回
        if (data.spinning) {
            float t = data.getSpinProgress(pt);
            float dir = h * data.comboDir;
            float sweep;
            float fade;
            if (t < 0.22F) {
                float u = ScytheAnimationState.smoothstep(t / 0.22F);
                sweep = -0.25F * u;
                fade = u;
            } else if (t < 0.72F) {
                float u = (t - 0.22F) / 0.50F;
                sweep = Mth.lerp(ScytheAnimationState.easeOutCubic(u), -0.25F, 1.06F);
                fade = 1.0F;
            } else {
                float u = ScytheAnimationState.smoothstep((t - 0.72F) / 0.28F);
                sweep = 1.06F;
                fade = 1.0F - u;
            }

            float arc = Mth.sin(Mth.clamp(sweep, 0.0F, 1.0F) * Mth.PI);
            pose.translate(
                    Mth.lerp(sweep, 0.10F, -0.36F) * dir * fade,
                    (-0.16F - 0.06F * arc) * fade,
                    (-0.14F * arc) * fade
            );
            pose.mulPose(Axis.YP.rotationDegrees(Mth.lerp(sweep, -24.0F, 64.0F) * dir * fade));
            pose.mulPose(Axis.XP.rotationDegrees((-14.0F - 22.0F * arc) * fade));
            pose.mulPose(Axis.ZP.rotationDegrees((12.0F + 16.0F * sweep) * dir * fade));
        }
    }

    // RenderHandEvent 在原版手部平移之前触发。以手部挂点加上模型偏移为轴，
    // 避免绕相机旋转把整把镰刀甩到屏幕外。蓄力终点与斩击起点共用同一姿势。
    private static void applyScythePose(PoseStack pose, float h, float weight, float charge,
                                        float slash, float tremor, float pulse) {
        float gripX = (0.56F + 1.6F / 16.0F) * h;
        float gripY = -0.52F + 1.5F / 16.0F;
        float gripZ = -0.72F - 1.2F / 16.0F;
        float x = Mth.lerp(slash, -0.045F - 0.04F * charge, -0.32F);
        float y = Mth.lerp(slash, 0.065F + 0.05F * charge + tremor, -0.15F);
        float z = Mth.lerp(slash, -0.08F - 0.06F * charge - pulse, -0.12F);
        pose.translate(gripX + x * h * weight, gripY + y * weight, gripZ + z * weight);
        pose.mulPose(Axis.YP.rotationDegrees(Mth.lerp(slash, 2 + 3 * charge, 24) * h * weight));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(slash, 1 + 3 * charge, -38) * weight));
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(slash, 5 + 5 * charge, 47) * h * weight));
        pose.translate(-gripX, -gripY, -gripZ);
    }
}
