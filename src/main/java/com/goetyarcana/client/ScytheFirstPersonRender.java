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
 * - 针对 16×16 平面 item/handheld 图标叠加 ~20° Roll 倾角，防止挥砍时侧对镜头变成 1px 细线
 * - 平A：右侧斜扫过屏幕下方再回位，准星区域始终清爽
 * - 蓄力：靠右下压横架 + 随进度微后拉 + 满蓄瞬间脉冲反馈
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
        // 防止变换泄漏
        pose.pushPose();
        float pt = event.getPartialTick();

        // 1. 右键蓄力：靠右微抬架刀（让 3D 发光月牙刃稳稳留在右半屏余光里，不再沉出屏幕底部）
        if (data.chargeBlend > 0.01F) {
            float w = ScytheAnimationState.smoothstep(data.chargeBlend);
            float c = data.chargeProgress;
            float age = player.tickCount + pt;

            float tremor = (c >= 0.995F)
                    ? Mth.sin(age * 0.28F) * 0.008F
                    : (c >= 0.45F ? Mth.sin(age * 2.2F) * 0.006F * ((c - 0.45F) / 0.55F) : 0.0F);
            float pulse = data.fullChargePulse * 0.032F;

            pose.translate(
                    (0.06F + 0.04F * c) * h * w,
                    (0.03F + 0.03F * c + tremor) * w,
                    (0.04F + 0.06F * c - pulse) * w
            );
            pose.mulPose(Axis.YP.rotationDegrees((-14.0F - 8.0F * c) * h * w));
            pose.mulPose(Axis.XP.rotationDegrees((-8.0F - 6.0F * c) * w));
            pose.mulPose(Axis.ZP.rotationDegrees((-12.0F - 6.0F * c) * h * w));
            pose.popPose();
            return;
        }

        // 2. 满蓄松手前劈（9 tick）：从右上方蓄力位直接干脆斜劈向左下方 + 低位顿滞 + 回位
        if (data.releasing) {
            float t = data.getReleaseProgress(pt);
            float slash;
            float back;
            if (t < 0.34F) {
                slash = ScytheAnimationState.easeOutCubic(t / 0.34F);
                back = 1.0F;
            } else if (t < 0.68F) {
                slash = 1.0F + 0.06F * ((t - 0.34F) / 0.34F);
                back = 1.0F;
            } else {
                slash = 1.06F;
                back = 1.0F - ScytheAnimationState.smoothstep((t - 0.68F) / 0.32F);
            }

            float tx = Mth.lerp(slash, 0.10F, -0.32F) * h * back;
            float ty = Mth.lerp(slash, 0.06F, -0.28F) * back;
            float tz = Mth.lerp(slash, 0.10F, -0.20F) * back;

            pose.translate(tx, ty, tz);
            pose.mulPose(Axis.YP.rotationDegrees(Mth.lerp(slash, -22.0F, 48.0F) * h * back));
            pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(slash, -14.0F, -64.0F) * back));
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(slash, -18.0F, 26.0F) * h * back));
            pose.popPose();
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
        pose.popPose();
    }
}
