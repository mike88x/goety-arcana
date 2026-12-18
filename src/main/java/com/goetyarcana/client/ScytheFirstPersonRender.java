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
 * - 蓄力：沉稳压低后拉斜横架镰，外展 3/4 裂隙弯月面，顶部碎晶稳落安全区内不顶屏
 * - 松手前劈：从蓄力终点零前摇爆发斜劈向左下方（13 tick：爆发斩落 + 低位顿滞 + 沉稳收回）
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

        // 松手首 tick 已经累加了 releaseTicks。先处理三段式前劈斩击，避免蓄力淡出吞掉起手。
        if (data.releasing) {
            float t = Mth.clamp((data.releaseTicks - 1.0F + pt)
                    / (ScytheAnimationState.RELEASE_DURATION - 1.0F), 0.0F, 1.0F);
            float slash;
            float weight;
            if (t < 0.28F) {
                slash = ScytheAnimationState.easeOutExpo(t / 0.28F);
                weight = 1.0F;
            } else if (t < 0.62F) {
                slash = 1.0F + 0.07F * ((t - 0.28F) / 0.34F);
                weight = 1.0F;
            } else {
                slash = 1.07F;
                weight = 1.0F - ScytheAnimationState.smoothstep((t - 0.62F) / 0.38F);
            }
            applyScythePose(pose, h, weight, data.lastChargeProgress, slash, 0.0F, 0.0F);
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
    // 沉稳压低后拉外展 3/4 裂隙弯月面（防顶部碎晶顶出屏幕上沿），蓄力终点与三段前劈起点精确衔接。
    private static void applyScythePose(PoseStack pose, float h, float weight, float charge,
                                        float slash, float tremor, float pulse) {
        float gripX = (0.56F + 1.6F / 16.0F) * h;
        float gripY = -0.52F + 1.5F / 16.0F;
        float gripZ = -0.72F - 1.2F / 16.0F;
        float x = Mth.lerp(slash, 0.015F + 0.035F * charge, -0.34F);
        float y = Mth.lerp(slash, -0.025F - 0.030F * charge, -0.22F) + tremor;
        float z = Mth.lerp(slash, 0.025F + 0.045F * charge, -0.22F) - pulse;
        pose.translate(gripX + x * h * weight, gripY + y * weight, gripZ + z * weight);
        pose.mulPose(Axis.YP.rotationDegrees(Mth.lerp(slash, -4.0F - 14.0F * charge, 36.0F) * h * weight));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(slash, 5.0F + 11.0F * charge, -56.0F) * weight));
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(slash, -5.0F - 11.0F * charge, 42.0F) * h * weight));
        pose.translate(-gripX, -gripY, -gripZ);
    }
}
