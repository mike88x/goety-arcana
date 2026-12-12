package com.goetyarcana.mixin;

import com.goetyarcana.client.ScytheAnimationState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 虚空镰刀第三人称身体/双臂/双腿姿态 Mixin。
 * - 严格使用 SRG 字段名（remap = false），并同步 hat（避免头盔/兜帽不跟头转）
 * - 仅在 RenderPlayerEvent.Pre..Post 期间生效，彻底避免影响第一人称手臂与 UI 预览
 * - 副手持有物品（如盾牌）时自动退化为单手架势，避免副手穿模
 */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin<T extends LivingEntity> {

    @Shadow(remap = false) public ModelPart f_102808_; // head
    @Shadow(remap = false) public ModelPart f_102809_; // hat
    @Shadow(remap = false) public ModelPart f_102810_; // body
    @Shadow(remap = false) public ModelPart f_102811_; // rightArm
    @Shadow(remap = false) public ModelPart f_102812_; // leftArm
    @Shadow(remap = false) public ModelPart f_102813_; // rightLeg
    @Shadow(remap = false) public ModelPart f_102814_; // leftLeg

    @Inject(
            method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
            at = @At("TAIL")
    )
    private void goetyArcana$applyScythePose(
            T entity,
            float limbSwing,
            float limbSwingAmount,
            float ageInTicks,
            float netHeadYaw,
            float headPitch,
            CallbackInfo ci
    ) {
        // 群魂汲取：在 setupAnim 结束后覆写头/双臂（放在最前，避免被下面的提前 return 跳过）
        com.goetyarcana.client.renderer.SoulSiphonPoseHandler.applyIfCasting(entity,
                (net.minecraft.client.model.HumanoidModel<?>) (Object) this);
        if (ScytheAnimationState.isRenderingThirdPerson()) {
            com.goetyarcana.client.ShriekmawArmPose.applyIfHolding(
                    (net.minecraft.client.model.HumanoidModel<?>) (Object) this, entity);
        }

        // 仅作用于正在第三人称渲染的玩家，严禁影响第一人称手臂
        if (!(entity instanceof Player player)) return;
        if (!ScytheAnimationState.isRenderingThirdPerson()) return;

        InteractionHand hand = ScytheAnimationState.getScytheHand(player);
        if (hand == null) return;

        ScytheAnimationState.PlayerAnimData data = ScytheAnimationState.get(player);
        float partialTick = Minecraft.getInstance().getFrameTime();
        float h = ScytheAnimationState.getHandSign(player, hand); // +1 右手 / -1 左手
        boolean twoHanded = (hand == InteractionHand.MAIN_HAND && player.getOffhandItem().isEmpty())
                || (hand == InteractionHand.OFF_HAND && player.getMainHandItem().isEmpty());

        if (data.chargeBlend > 0.01F) {
            goetyArcana$applyChargePose(data, ageInTicks, h, twoHanded);
        } else if (data.releasing) {
            goetyArcana$applyReleasePose(data, partialTick, h, twoHanded);
        } else if (data.spinning) {
            goetyArcana$applySpinPose(data, partialTick, h, twoHanded);
        } else {
            return;
        }

        // 同步头盔/兜帽层，防止与头部错位
        f_102809_.copyFrom(f_102808_);
    }

    /**
     * 右键蓄力姿态：
     * - 修正左右臂 yRot 正负号（右臂内收为负，左臂跨向右侧为正），让双手真正握在同一根柄上
     * - 身体前倾 + 转肩压低重心；45%-99% 微颤，100% 满蓄转为呼吸起伏
     */
    @Unique
    private void goetyArcana$applyChargePose(
            ScytheAnimationState.PlayerAnimData data,
            float ageInTicks,
            float h,
            boolean twoHanded
    ) {
        float w = ScytheAnimationState.smoothstep(data.chargeBlend);
        float c = data.chargeProgress;

        // 45%..99% 高频微颤，满蓄 100% 收敛为低频呼吸
        float tremor = 0.0F;
        if (c >= 0.995F) {
            tremor = Mth.sin(ageInTicks * 0.28F) * 0.025F;
        } else if (c >= 0.45F) {
            float k = (c - 0.45F) / 0.55F;
            tremor = Mth.sin(ageInTicks * 2.1F) * (0.012F * k);
        }

        // 蓄满瞬间轻微脉冲
        float pulse = data.fullChargePulse * 0.06F;

        ModelPart primary = (h > 0.0F) ? f_102811_ : f_102812_;
        ModelPart support = (h > 0.0F) ? f_102812_ : f_102811_;

        // 主手：向身体右外侧拉开（zRot 外张 +0.42*h，yRot 放松到 -0.16*h），让 3D 巨镰架在右肩外上方，不挡脸/胸口符文
        float pX = -1.16F - 0.22F * c + tremor - pulse;
        float pY = -0.16F * h;
        float pZ = 0.42F * h + tremor * 0.5F;
        primary.xRot = Mth.lerp(w, primary.xRot, pX);
        primary.yRot = Mth.lerp(w, primary.yRot, pY);
        primary.zRot = Mth.lerp(w, primary.zRot, pZ);

        // 副手：跨向主手侧下方握柄，配合主手外拉同步微调，保持真实双手握姿
        if (twoHanded) {
            float sX = -0.92F - 0.16F * c + tremor;
            float sY = 0.54F * h;
            float sZ = -0.22F * h;
            support.xRot = Mth.lerp(w, support.xRot, sX);
            support.yRot = Mth.lerp(w, support.yRot, sY);
            support.zRot = Mth.lerp(w, support.zRot, sZ);
        }

        // 躯干前倾压低 + 向主手侧加大转肩 (+0.34*h)，形成利落侧身架刀；头部反向补偿盯紧准星
        f_102810_.xRot = Mth.lerp(w, f_102810_.xRot, 0.22F + 0.08F * c);
        f_102810_.yRot = Mth.lerp(w, f_102810_.yRot, 0.34F * h);
        f_102808_.xRot = Mth.lerp(w, f_102808_.xRot, f_102808_.xRot - 0.14F);
        f_102808_.yRot = Mth.lerp(w, f_102808_.yRot, f_102808_.yRot - 0.24F * h);
    }

    /**
     * 松手前劈（9 tick）：
     * - 0..3 tick：直接从蓄力高架位零前摇猛劈向左下方（与剑气生成同帧）
     * - 3..6 tick：低位重武器惯性顿滞
     * - 6..9 tick：平滑收回站姿
     */
    @Unique
    private void goetyArcana$applyReleasePose(
            ScytheAnimationState.PlayerAnimData data,
            float partialTick,
            float h,
            boolean twoHanded
    ) {
        float t = data.getReleaseProgress(partialTick);
        float power = data.releasePower;

        float slash;   // 0=高架位, 1=低位斩落完成
        float weight;  // 姿态混合权重
        if (t < 0.34F) {
            slash = ScytheAnimationState.easeOutCubic(t / 0.34F);
            weight = 1.0F;
        } else if (t < 0.68F) {
            // 低位顿滞，仅微量惯性下沉
            float hold = (t - 0.34F) / 0.34F;
            slash = 1.0F + 0.06F * hold;
            weight = 1.0F;
        } else {
            slash = 1.06F;
            weight = 1.0F - ScytheAnimationState.smoothstep((t - 0.68F) / 0.32F);
        }

        ModelPart primary = (h > 0.0F) ? f_102811_ : f_102812_;
        ModelPart support = (h > 0.0F) ? f_102812_ : f_102811_;

        // 主手从右肩外上方 (-1.38) 零前摇斜劈向左下方 (-0.18)
        float pX = Mth.lerp(slash, -1.38F, -0.18F);
        float pY = Mth.lerp(slash, -0.16F * h, 0.36F * h);
        float pZ = Mth.lerp(slash, 0.42F * h, -0.18F * h);
        primary.xRot = Mth.lerp(weight, primary.xRot, pX);
        primary.yRot = Mth.lerp(weight, primary.yRot, pY);
        primary.zRot = Mth.lerp(weight, primary.zRot, pZ);

        if (twoHanded) {
            float sX = Mth.lerp(slash, -1.08F, -0.22F);
            float sY = Mth.lerp(slash, 0.54F * h, 0.16F * h);
            float sZ = Mth.lerp(slash, -0.22F * h, 0.12F * h);
            support.xRot = Mth.lerp(weight, support.xRot, sX);
            support.yRot = Mth.lerp(weight, support.yRot, sY);
            support.zRot = Mth.lerp(weight, support.zRot, sZ);
        }

        // 躯干随斜劈从右转 (+0.34*h) 甩向左转 (-0.36*h) 并下压
        float bodyX = Mth.lerp(slash, 0.28F, 0.34F * power);
        float bodyY = Mth.lerp(slash, 0.34F * h, -0.36F * h * power);
        f_102810_.xRot = Mth.lerp(weight, f_102810_.xRot, bodyX);
        f_102810_.yRot = Mth.lerp(weight, f_102810_.yRot, bodyY);
        f_102808_.yRot = Mth.lerp(weight, f_102808_.yRot, f_102808_.yRot - bodyY * 0.55F);
    }

    /**
     * 平A 360° 回旋斩身体姿态（10 tick）：
     * - 双手锁死在横扫延伸架势（不再和全身旋转叠加乱甩！）
     * - 叠加双腿跨步摆角，彻底消除“立正原地转陀螺”的违和感
     */
    @Unique
    private void goetyArcana$applySpinPose(
            ScytheAnimationState.PlayerAnimData data,
            float partialTick,
            float h,
            boolean twoHanded
    ) {
        float t = data.getSpinProgress(partialTick);
        float dir = h * data.comboDir;

        // 起势快速淡入，收势平滑淡出
        float weight;
        if (t < 0.16F) {
            weight = ScytheAnimationState.smoothstep(t / 0.16F);
        } else if (t > 0.76F) {
            weight = 1.0F - ScytheAnimationState.smoothstep((t - 0.76F) / 0.24F);
        } else {
            weight = 1.0F;
        }

        // 仅做小幅横扫延展，不和全身 360° 打架
        float sweep = Mth.sin(t * Mth.PI);

        ModelPart primary = (h > 0.0F) ? f_102811_ : f_102812_;
        ModelPart support = (h > 0.0F) ? f_102812_ : f_102811_;

        // 主手平举微斜向外延展（zRot 外张防虚空宽肩甲穿模）
        primary.xRot = Mth.lerp(weight, primary.xRot, -1.16F - 0.12F * sweep);
        primary.yRot = Mth.lerp(weight, primary.yRot, -0.22F * h);
        primary.zRot = Mth.lerp(weight, primary.zRot, 0.56F * h);

        if (twoHanded) {
            support.xRot = Mth.lerp(weight, support.xRot, -1.04F - 0.08F * sweep);
            support.yRot = Mth.lerp(weight, support.yRot, 0.56F * h);
            support.zRot = Mth.lerp(weight, support.zRot, -0.24F * h);
        }

        // 轻微拧腰 + 迈步跨腿（仅在地面时增强脚步动态，跳跃时减弱）
        f_102810_.xRot = Mth.lerp(weight, f_102810_.xRot, 0.16F * sweep);
        f_102810_.yRot = Mth.lerp(weight, f_102810_.yRot, -0.18F * dir * sweep);

        float stride = 0.42F * sweep * dir;
        f_102813_.xRot = Mth.lerp(weight, f_102813_.xRot, stride);
        f_102814_.xRot = Mth.lerp(weight, f_102814_.xRot, -stride);
    }
}
