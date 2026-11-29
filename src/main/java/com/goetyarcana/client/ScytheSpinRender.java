package com.goetyarcana.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 第三人称全身渲染变换（RenderPlayerEvent.Pre / Post）：
 * - 仅影响渲染矩阵，不改动实体碰撞箱、朝向或攻击判定
 * - 平A 10 tick 曲线：
 *   0.00..0.18 起势反向蓄劲 (-18°)
 *   0.18..0.72 极速爆转横扫 (-18° -> +368° 轻微过冲) + 身体前倾/侧倾/下蹲压低重心
 *   0.72..1.00 惯性回正 (+368° -> 360°)
 * - 同时维护 RENDERING_THIRD_PERSON 标志，避免 HumanoidModelMixin 干扰第一人称手臂
 */
@Mod.EventBusSubscriber(modid = "goetyarcana", value = Dist.CLIENT)
public final class ScytheSpinRender {

    private ScytheSpinRender() {}

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        ScytheAnimationState.setRenderingThirdPerson(true);

        PoseStack poseStack = event.getPoseStack();
        // push/pop 必须成对，否则旋转会泄漏到其它渲染
        poseStack.pushPose();
        pushed = true;

        Player player = event.getEntity();
        InteractionHand hand = ScytheAnimationState.getScytheHand(player);
        if (hand == null) return;

        ScytheAnimationState.PlayerAnimData data = ScytheAnimationState.get(player);
        if (!data.spinning || ScytheAnimationState.isChargingScythe(player)) return;

        float t = data.getSpinProgress(event.getPartialTick());
        if (t <= 0.001F || t >= 0.999F) return;

        float h = ScytheAnimationState.getHandSign(player, hand) * data.comboDir;

        // 1. 分段非线性旋转角（双手重镰分量感：沉稳起势 -> 爆发横扫 -> 惯性过冲回正）
        float yawDeg;
        float leanIntensity;
        if (t < 0.22F) {
            // 起势：反向后拉蓄劲 -22°（约 3 tick，体现重武器惯性）
            float u = ScytheAnimationState.smoothstep(t / 0.22F);
            yawDeg = -22.0F * u;
            leanIntensity = 0.40F * u;
        } else if (t < 0.72F) {
            // 爆挥：easeOutCubic 扎实扫过整圈并惯性过冲 10°
            float u = (t - 0.22F) / 0.50F;
            float e = ScytheAnimationState.easeOutCubic(u);
            yawDeg = Mth.lerp(e, -22.0F, 370.0F);
            leanIntensity = Mth.sin(u * Mth.PI);
        } else {
            // 收势：过冲 10° 沉稳回正到 360°
            float u = ScytheAnimationState.smoothstep((t - 0.72F) / 0.28F);
            yawDeg = Mth.lerp(u, 370.0F, 360.0F);
            leanIntensity = 0.24F * (1.0F - u);
        }

        // 2. 重心下沉 + 微微前倾与侧倾（大镰刀甩出时的离心重心感）
        float crouchY = -0.09F * leanIntensity;
        float pitchDeg = 14.0F * leanIntensity;         // 向前压低重心
        float rollDeg = 9.0F * leanIntensity * h;       // 随挥砍方向倾斜

        poseStack.translate(0.0F, crouchY, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(yawDeg * h));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitchDeg));
        poseStack.mulPose(Axis.ZP.rotationDegrees(rollDeg));
    }

    private static boolean pushed;

    @SubscribeEvent
    public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        if (pushed) {
            event.getPoseStack().popPose();
            pushed = false;
        }
        ScytheAnimationState.setRenderingThirdPerson(false);
    }
}
