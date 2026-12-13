package com.goetyarcana.client;

import com.goetyarcana.client.fx.ShriekPhase3FX;
import com.goetyarcana.event.ShriekPhase3Visuals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 「骸啸裂颚（Shriekmaw）」第三人称玩家原生手臂动作驱动器（零 Mixin）。
 * <p>基于 Forge {@link HumanoidModel.ArmPose#create} 实时读取 {@code ShriekPhase3FX.sampleWeaponAnim}，
 * 联动驱动四套第三人称动作：常态重刃、8 长条交替斜抽甩鞭、套臂重炮平举（含后坐力）、巨型法阵架盾与前倾顶盾冲撞。</p>
 */
public final class ShriekmawArmPose {

    public static final HumanoidModel.ArmPose SHRIEKMAW_POSE =
            HumanoidModel.ArmPose.create("GOETYARCANA_SHRIEKMAW", false, ShriekmawArmPose::transformArm);

    private ShriekmawArmPose() {
    }

    /**
     * 供 {@code HumanoidModelMixin} 在 {@code setupAnim} 末尾调用（兼容保留，避免枚举越界）。
     * 仅作用于真正持握骸啸裂颚的手臂，绝不误改副手。
     */
    public static void applyIfHolding(HumanoidModel<?> model, LivingEntity entity) {
        if (!(entity instanceof Player player)) {
            return;
        }
        if (isShriekmaw(player.getMainHandItem())) {
            transformArm(model, player, player.getMainArm());
        }
        if (isShriekmaw(player.getOffhandItem())) {
            transformArm(model, player, player.getMainArm().getOpposite());
        }
    }

    private static boolean isShriekmaw(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && stack.getItem().getClass().getSimpleName().contains("Shriekmaw");
    }

    /**
     * 供 {@code ShriekmawItem.initializeClient -> IClientItemExtensions.getArmPose} 调用。
     */
    public static HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
        if (entity instanceof Player && isShriekmaw(stack)) {
            return SHRIEKMAW_POSE;
        }
        return HumanoidModel.ArmPose.EMPTY;
    }

    private static void transformArm(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm) {
        if (!(entity instanceof Player player)) {
            return;
        }
        boolean isRight = (arm == HumanoidArm.RIGHT);
        boolean armIsMain = (player.getMainArm() == arm);
        ItemStack stack = armIsMain ? player.getMainHandItem() : player.getOffhandItem();
        if (!isShriekmaw(stack)) {
            return;
        }

        float partialTick = Minecraft.getInstance().getFrameTime();
        ShriekPhase3FX.WeaponAnimSnapshot snap = ShriekPhase3FX.sampleWeaponAnim(player, stack, partialTick);

        CompoundTag tag = stack.getTag();
        int nbtMode = tag != null ? tag.getInt("shriekmaw_mode") : ShriekPhase3Visuals.WEAPON_STATE_IDLE;
        float cannonT = Math.max(snap.cannonT, nbtMode == ShriekPhase3Visuals.WEAPON_STATE_CANNON ? 1.0F : 0.0F);
        float bashT = Math.max(snap.bashT, nbtMode == ShriekPhase3Visuals.WEAPON_STATE_BASH ? 1.0F : 0.0F);
        float shieldT = Math.max(snap.shieldT,
                (nbtMode == ShriekPhase3Visuals.WEAPON_STATE_SHIELD || bashT > 0.05F) ? 1.0F : 0.0F);

        ModelPart mainArm = isRight ? model.rightArm : model.leftArm;
        ModelPart offArm = isRight ? model.leftArm : model.rightArm;
        float side = isRight ? 1.0F : -1.0F;

        // 1. 常态重刃持握底姿（保留少量行走摆臂生机感）
        float targetX = Mth.lerp(0.65F, mainArm.xRot, -0.34F);
        float targetY = -0.08F * side;
        float targetZ = 0.04F * side;

        // 头部视角人体工学安全钳位 + 严格单态主导优先级（guard > cannon > whip > idle）
        float safeHeadX = Mth.clamp(model.head.xRot, -0.48F, 0.55F);
        float safeHeadY = Mth.clamp(model.head.yRot, -0.45F, 0.45F);
        float guard = Mth.clamp(Math.max(shieldT, bashT), 0.0F, 1.0F);

        if (guard > 0.05F) {
            // 举盾 / 冲撞：高位平举护胸口与头肩
            float b = Mth.clamp(bashT, 0.0F, 1.0F);
            float shieldX = Mth.lerp(b, -1.52F, -1.62F);
            float shieldY = Mth.lerp(b, -0.42F * side, -0.20F * side);
            float shieldZ = Mth.lerp(b, 0.10F * side, 0.06F * side);
            targetX = Mth.lerp(guard, targetX, shieldX);
            targetY = Mth.lerp(guard, targetY, shieldY);
            targetZ = Mth.lerp(guard, targetZ, shieldZ);
            if (b > 0.05F) {
                offArm.xRot = Mth.lerp(b, offArm.xRot, 0.65F);
                offArm.zRot = Mth.lerp(b, offArm.zRot, -0.28F * side);
            }
        } else if (cannonT > 0.05F) {
            // 套臂重炮：温和后坐力并严控抬臂上限，杜绝举过头顶插脑袋
            float cannonX = Mth.clamp(safeHeadX - 1.46F - 0.16F * snap.recoilT, -1.78F, -0.85F);
            float cannonY = safeHeadY - 0.06F * side;
            float cannonZ = -0.04F * side;
            targetX = Mth.lerp(cannonT, targetX, cannonX);
            targetY = Mth.lerp(cannonT, targetY, cannonY);
            targetZ = Mth.lerp(cannonT, targetZ, cannonZ);
        } else if (snap.whipPhase > 0.001F && snap.whipPhase < 0.999F) {
            // 左键挥鞭：沿视角自然前甩并严格限定摆角，杜绝拧肩/横甩出肩
            float p = snap.whipPhase;
            float dir = snap.whipCombo >= 0 ? 1.0F : -1.0F;
            float aimX = Mth.clamp(safeHeadX - 1.42F, -1.72F, -0.85F);
            float aimY = safeHeadY - 0.06F * side;
            float backX = Math.max(-1.82F, aimX - 0.24F);
            float wX;
            float wY;
            float wZ;
            float balance;
            if (p < 0.20F) {
                float s = smoothstep(p / 0.20F);
                wX = Mth.lerp(s, targetX, backX);
                wY = Mth.lerp(s, targetY, aimY - 0.08F * dir * side);
                wZ = Mth.lerp(s, targetZ, -0.06F * dir);
                balance = s * 0.36F;
            } else if (p < 0.48F) {
                float s = smoothstep((p - 0.20F) / 0.28F);
                wX = Mth.lerp(s, backX, aimX + 0.04F);
                wY = Mth.lerp(s, aimY - 0.08F * dir * side, aimY + 0.04F * dir * side);
                wZ = Mth.lerp(s, -0.06F * dir, 0.04F * dir);
                balance = 0.36F + 0.40F * Mth.sin(s * (float) Math.PI);
            } else {
                float s = smoothstep((p - 0.48F) / 0.52F);
                wX = Mth.lerp(s, aimX + 0.04F, targetX);
                wY = Mth.lerp(s, aimY + 0.04F * dir * side, targetY);
                wZ = Mth.lerp(s, 0.04F * dir, targetZ);
                balance = 0.36F * (1.0F - s);
            }
            targetX = wX;
            targetY = wY;
            targetZ = wZ;
            offArm.xRot = Mth.lerp(balance, offArm.xRot, 0.36F);
            offArm.zRot = Mth.lerp(balance, offArm.zRot, -0.16F * side);
        }

        mainArm.xRot = Mth.clamp(targetX, -1.85F, 0.85F);
        mainArm.yRot = Mth.clamp(targetY, -0.78F, 0.78F);
        mainArm.zRot = Mth.clamp(targetZ, -0.45F, 0.45F);
    }

    private static float smoothstep(float u) {
        float t = Mth.clamp(u, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }
}
