package com.goetyarcana.client.renderer;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;

import java.util.function.ToDoubleFunction;

/**
 * 群魂汲取姿态（由 {@code HumanoidModelMixin} 在 {@code setupAnim} 的 TAIL 调用）。
 *
 * <p>不能放在 {@code RenderPlayerEvent.Pre}：那个时机早于原版 {@code setupAnim}，
 * 刚改完的角度会被立刻覆盖。现在改为在模型姿态计算完成后再覆写。</p>
 */
public final class SoulSiphonPoseHandler {

    /** 返回 < 0 表示未在施法；0.0~1.0 为引导进度。 */
    private static ToDoubleFunction<AbstractClientPlayer> casterProgressProvider = p -> -1.0;

    private SoulSiphonPoseHandler() {
    }

    public static void setCasterProgressProvider(ToDoubleFunction<AbstractClientPlayer> provider) {
        casterProgressProvider = provider != null ? provider : (p -> -1.0);
    }

    /** 供 Mixin 调用：如果该玩家正在引导，就覆写头与双臂姿态。 */
    public static void applyIfCasting(net.minecraft.world.entity.LivingEntity entity,
                                      HumanoidModel<?> model) {
        if (!(entity instanceof AbstractClientPlayer player)) {
            return;
        }
        if (!(model instanceof PlayerModel<?> raw)) {
            return;
        }
        double prog = casterProgressProvider.applyAsDouble(player);
        if (prog < 0.0) {
            return;
        }
        apply(player, raw, (float) Mth.clamp(prog, 0.0, 1.0), player.tickCount);
    }

    private static void apply(AbstractClientPlayer player, PlayerModel<?> model,
                              float p, float ageTicks) {
        float age = ageTicks + net.minecraft.client.Minecraft.getInstance().getFrameTime();
        float tremor = Mth.sin(age * 0.75F) * 0.03F;

        float headLift = -0.28F * Mth.sin(Mth.clamp(p * 3.5F, 0.0F, 1.0F) * Mth.HALF_PI);
        model.head.xRot = headLift;
        model.hat.xRot = headLift;

        float reachX;
        float spreadY;
        float flareZ;
        if (p < 0.25F) {
            float u = p / 0.25F;
            float ease = u * u * (3.0F - 2.0F * u);
            reachX = Mth.lerp(ease, -0.45F, -1.62F);
            spreadY = Mth.lerp(ease, 0.05F, 0.34F);
            flareZ = Mth.lerp(ease, 0.05F, 0.24F);
        } else {
            float u = (p - 0.25F) / 0.75F;
            float ease = u * u * (3.0F - 2.0F * u);
            reachX = Mth.lerp(ease, -1.62F, -1.08F);
            spreadY = Mth.lerp(ease, 0.34F, -0.32F);
            flareZ = Mth.lerp(ease, 0.24F, 0.08F);
        }

        model.rightArm.xRot = reachX + tremor;
        model.rightArm.yRot = -spreadY;
        model.rightArm.zRot = flareZ;
        model.rightSleeve.copyFrom(model.rightArm);

        model.leftArm.xRot = reachX - tremor;
        model.leftArm.yRot = spreadY;
        model.leftArm.zRot = -flareZ;
        model.leftSleeve.copyFrom(model.leftArm);
    }
}
