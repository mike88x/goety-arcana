package com.goetyarcana.client.model;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.SoulBulwarkEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 蚀魂重卫（goetyarcana:soul_bulwark）V5 雕塑级原生 1.20.1 模型。
 * 贴图：soul_bulwark.png + soul_bulwark_glow.png + soul_bulwark_glow_enraged.png (128x128，零 UV 重叠)
 * 支持：沉重踏步、滞空收腿、挡刀盾震、挥锤蓄力斜劈、裂地重锤砸地、殉情狂暴怒吼变身。
 */
public class SoulBulwarkModel extends EntityModel<SoulBulwarkEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "soul_bulwark"), "main");

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart tassetFront;
    private final ModelPart tassetBack;
    private final ModelPart tassetLeft;
    private final ModelPart tassetRight;
    private final ModelPart cape;
    private final ModelPart rightShoulder;
    private final ModelPart leftShoulder;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart shield;
    private final ModelPart hammer;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;

    public SoulBulwarkModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.head = this.body.getChild("head");
        this.tassetFront = this.body.getChild("tasset_front");
        this.tassetBack = this.body.getChild("tasset_back");
        this.tassetLeft = this.body.getChild("tasset_left");
        this.tassetRight = this.body.getChild("tasset_right");
        this.cape = this.body.getChild("cape");
        this.rightShoulder = this.body.getChild("right_shoulder");
        this.leftShoulder = this.body.getChild("left_shoulder");
        this.rightArm = this.body.getChild("right_arm");
        this.hammer = this.rightArm.getChild("war_hammer");
        this.leftArm = this.body.getChild("left_arm");
        this.shield = this.leftArm.getChild("tower_shield");
        this.rightLeg = root.getChild("right_leg");
        this.leftLeg = root.getChild("left_leg");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition partDef = mesh.getRoot();

        PartDefinition body = partDef.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(84, 1).addBox(-5.0F, -13.0F, -3.0F, 10.0F, 13.0F, 6.0F)
                        .texOffs(42, 63).addBox(-6.0F, -2.0F, -4.0F, 12.0F, 3.0F, 8.0F)
                        .texOffs(48, 108).addBox(-2.0F, -3.0F, -5.0F, 4.0F, 4.0F, 1.0F)
                , PartPose.offset(0.0F, 11.0F, 0.0F));
        body.addOrReplaceChild("chestplate",
                CubeListBuilder.create()
                        .texOffs(83, 63).addBox(-6.0F, -5.0F, -4.0F, 12.0F, 9.0F, 2.0F)
                        .texOffs(55, 76).addBox(-5.0F, -5.0F, 2.0F, 10.0F, 9.0F, 2.0F)
                , PartPose.offset(0.0F, -7.5F, 0.0F));
        body.addOrReplaceChild("collar_back",
                CubeListBuilder.create()
                        .texOffs(77, 88).addBox(-6.0F, -4.0F, -1.0F, 12.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -13.0F, 3.5F, -0.22F, 0.0F, 0.0F));
        body.addOrReplaceChild("tasset_front",
                CubeListBuilder.create()
                        .texOffs(106, 88).addBox(-4.0F, 0.0F, -1.0F, 8.0F, 6.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.5F, -4.0F, -0.1F, 0.0F, 0.0F));
        body.addOrReplaceChild("tasset_back",
                CubeListBuilder.create()
                        .texOffs(45, 88).addBox(-4.0F, 0.0F, 0.0F, 8.0F, 7.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.5F, 4.0F, 0.14F, 0.0F, 0.0F));
        body.addOrReplaceChild("tasset_left",
                CubeListBuilder.create()
                        .texOffs(76, 46).addBox(0.0F, 0.0F, -3.0F, 1.0F, 7.0F, 6.0F)
                , PartPose.offsetAndRotation(5.5F, 0.0F, 0.0F, 0.0F, 0.0F, -0.14F));
        body.addOrReplaceChild("tasset_right",
                CubeListBuilder.create()
                        .texOffs(91, 46).addBox(-1.0F, 0.0F, -3.0F, 1.0F, 7.0F, 6.0F)
                , PartPose.offsetAndRotation(-5.5F, 0.0F, 0.0F, 0.0F, 0.0F, 0.14F));
        body.addOrReplaceChild("cape",
                CubeListBuilder.create()
                        .texOffs(39, 1).addBox(-6.0F, 0.0F, 0.0F, 12.0F, 20.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -12.5F, 3.8F, 0.16F, 0.0F, 0.0F));
        PartDefinition head = body.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(43, 28).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F)
                        .texOffs(1, 63).addBox(-5.0F, -8.0F, -5.0F, 10.0F, 2.0F, 10.0F)
                        .texOffs(80, 76).addBox(-1.0F, -10.0F, -4.0F, 2.0F, 2.0F, 9.0F)
                , PartPose.offset(0.0F, -13.5F, 0.0F));
        PartDefinition horn_l_base = head.addOrReplaceChild("horn_l_base",
                CubeListBuilder.create()
                        .texOffs(1, 100).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(4.2F, -7.5F, -1.0F, -0.18F, 0.0F, 0.38F));
        horn_l_base.addOrReplaceChild("horn_l_tip",
                CubeListBuilder.create()
                        .texOffs(72, 100).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -4.8F, 0.0F, -0.38F, 0.0F, -0.22F));
        PartDefinition horn_r_base = head.addOrReplaceChild("horn_r_base",
                CubeListBuilder.create()
                        .texOffs(10, 100).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(-4.2F, -7.5F, -1.0F, -0.18F, 0.0F, -0.38F));
        horn_r_base.addOrReplaceChild("horn_r_tip",
                CubeListBuilder.create()
                        .texOffs(81, 100).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -4.8F, 0.0F, -0.38F, 0.0F, 0.22F));
        body.addOrReplaceChild("right_shoulder",
                CubeListBuilder.create()
                        .texOffs(18, 46).addBox(-3.0F, -2.0F, -4.0F, 6.0F, 5.0F, 8.0F)
                        .texOffs(90, 100).addBox(-2.0F, -6.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(-7.0F, -12.2F, 0.0F, 0.0F, 0.0F, 0.16F));
        body.addOrReplaceChild("left_shoulder",
                CubeListBuilder.create()
                        .texOffs(47, 46).addBox(-3.0F, -2.0F, -4.0F, 6.0F, 5.0F, 8.0F)
                        .texOffs(99, 100).addBox(0.0F, -6.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(7.0F, -12.2F, 0.0F, 0.0F, 0.0F, -0.16F));
        PartDefinition right_arm = body.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(109, 28).addBox(-4.0F, -1.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                        .texOffs(103, 76).addBox(-5.0F, 6.0F, -3.0F, 5.0F, 5.0F, 6.0F)
                , PartPose.offsetAndRotation(-6.5F, -11.5F, 0.0F, -0.18F, 0.0F, 0.0F));
        right_arm.addOrReplaceChild("war_hammer",
                CubeListBuilder.create()
                        .texOffs(1, 1).addBox(-1.0F, -12.0F, -1.0F, 2.0F, 24.0F, 2.0F)
                        .texOffs(114, 108).addBox(-1.0F, 12.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(24, 88).addBox(-2.0F, -11.0F, -3.0F, 4.0F, 2.0F, 6.0F)
                        .texOffs(76, 28).addBox(-3.0F, -17.0F, -5.0F, 6.0F, 6.0F, 10.0F)
                        .texOffs(19, 100).addBox(-4.0F, -16.0F, -6.0F, 8.0F, 4.0F, 2.0F)
                        .texOffs(40, 100).addBox(-4.0F, -16.0F, 4.0F, 8.0F, 4.0F, 2.0F)
                        .texOffs(64, 88).addBox(-1.0F, -16.0F, -2.0F, 2.0F, 4.0F, 4.0F)
                        .texOffs(108, 100).addBox(-1.0F, -21.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(-2.0F, 9.5F, -1.5F, 0.72F, 0.0F, 0.0F));
        PartDefinition left_arm = body.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(1, 46).addBox(0.0F, -1.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                        .texOffs(1, 88).addBox(0.0F, 6.0F, -3.0F, 5.0F, 5.0F, 6.0F)
                , PartPose.offsetAndRotation(6.5F, -11.5F, 0.0F, -0.32F, 0.0F, 0.0F));
        left_arm.addOrReplaceChild("tower_shield",
                CubeListBuilder.create()
                        .texOffs(10, 1).addBox(-6.0F, -10.0F, -1.0F, 12.0F, 20.0F, 2.0F)
                        .texOffs(59, 108).addBox(-4.0F, -12.0F, -1.0F, 8.0F, 2.0F, 2.0F)
                        .texOffs(101, 108).addBox(-2.0F, -14.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(80, 108).addBox(-4.0F, 10.0F, -1.0F, 8.0F, 2.0F, 2.0F)
                        .texOffs(35, 108).addBox(-2.0F, 12.0F, -1.0F, 4.0F, 3.0F, 2.0F)
                        .texOffs(66, 1).addBox(-7.0F, -9.0F, -2.0F, 1.0F, 18.0F, 3.0F)
                        .texOffs(75, 1).addBox(6.0F, -9.0F, -2.0F, 1.0F, 18.0F, 3.0F)
                        .texOffs(61, 100).addBox(-2.0F, -3.0F, -2.0F, 4.0F, 5.0F, 1.0F)
                        .texOffs(1, 114).addBox(-1.0F, -2.0F, -3.0F, 2.0F, 3.0F, 1.0F)
                , PartPose.offsetAndRotation(2.8F, 5.5F, -4.5F, 0.0F, -0.22F, 0.0F));
        partDef.addOrReplaceChild("right_leg",
                CubeListBuilder.create()
                        .texOffs(1, 28).addBox(-2.0F, 0.0F, -2.0F, 5.0F, 12.0F, 5.0F)
                        .texOffs(1, 108).addBox(-3.0F, 3.0F, -3.0F, 6.0F, 3.0F, 2.0F)
                        .texOffs(1, 76).addBox(-3.0F, 9.0F, -4.0F, 6.0F, 4.0F, 7.0F)
                , PartPose.offset(-3.2F, 11.0F, 0.0F));
        partDef.addOrReplaceChild("left_leg",
                CubeListBuilder.create()
                        .texOffs(22, 28).addBox(-3.0F, 0.0F, -2.0F, 5.0F, 12.0F, 5.0F)
                        .texOffs(18, 108).addBox(-3.0F, 3.0F, -3.0F, 6.0F, 3.0F, 2.0F)
                        .texOffs(28, 76).addBox(-3.0F, 9.0F, -4.0F, 6.0F, 4.0F, 7.0F)
                , PartPose.offset(3.2F, 11.0F, 0.0F));

        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(SoulBulwarkEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        this.head.yRot = netHeadYaw * ((float) Math.PI / 180.0F);
        this.head.xRot = headPitch * ((float) Math.PI / 180.0F);

        boolean broken = entity.shieldBroken();
        boolean enraged = entity.isEnraged();
        int enrageAnim = entity.getEnrageAnimTicks();
        int guardFlash = entity.getGuardFlashTicks();
        int slamTicks = entity.getSlamTicks();

        float walkAmt = Math.min(1.0F, limbSwingAmount);
        float gait = Mth.cos(limbSwing * 0.6662F);
        float stomp = Math.abs(Mth.sin(limbSwing * 0.6662F)) * walkAmt;
        float breathSpeed = enraged ? 0.17F : 0.085F;
        float breath = Mth.sin(ageInTicks * breathSpeed) * (enraged ? 0.55F : 0.35F);

        // 基础复位，避免状态切换残留
        this.body.yRot = 0.0F;
        this.body.zRot = gait * 0.065F * walkAmt;
        this.body.y = 11.0F + breath + stomp * 1.15F;
        this.rightArm.yRot = 0.0F;
        this.rightArm.zRot = 0.0F;
        this.leftArm.yRot = 0.0F;
        this.leftArm.zRot = 0.0F;
        this.shield.xRot = 0.0F;
        this.shield.yRot = -0.22F;
        this.shield.zRot = 0.0F;
        this.hammer.xRot = 0.72F;
        this.hammer.yRot = 0.0F;
        this.hammer.zRot = 0.0F;

        // 沉重踏步 & 滞空收腿（消除悬空立正）
        if (!entity.onGround()) {
            this.rightLeg.xRot = 0.42F;
            this.leftLeg.xRot = -0.28F;
            this.body.xRot = 0.16F;
        } else {
            this.rightLeg.xRot = gait * 0.92F * walkAmt;
            this.leftLeg.xRot = -gait * 0.92F * walkAmt;
            this.body.xRot = (enraged ? 0.14F : 0.06F) + walkAmt * 0.16F;
        }

        // 4 片腰甲 + 双肩甲 + 披风随重步甩动
        float tassetSwing = Math.abs(gait) * 0.24F * walkAmt;
        this.tassetFront.xRot = -0.10F - tassetSwing - (enraged ? 0.08F : 0.0F);
        this.tassetBack.xRot = 0.14F + tassetSwing + 0.06F * walkAmt;
        this.tassetLeft.zRot = -0.14F - gait * 0.14F * walkAmt;
        this.tassetRight.zRot = 0.14F + gait * 0.14F * walkAmt;
        this.rightShoulder.zRot = 0.16F - this.body.zRot * 0.8F;
        this.leftShoulder.zRot = -0.16F - this.body.zRot * 0.8F;
        this.cape.xRot = 0.18F + walkAmt * 0.46F + Mth.sin(ageInTicks * (enraged ? 0.18F : 0.08F)) * (enraged ? 0.10F : 0.055F);

        if (enrageAnim > 0) {
            // 殉情狂暴变身演出（24 -> 0）：仰首怒吼、双臂外展高举重锤
            float p = Mth.sin((1.0F - enrageAnim / 24.0F) * Mth.PI);
            this.body.xRot = -0.24F * p;
            this.body.y = 10.6F - 0.8F * p;
            this.head.xRot = -0.45F * p;
            this.rightArm.xRot = -0.25F - 2.15F * p;
            this.rightArm.zRot = 0.26F * p;
            this.hammer.xRot = 0.35F;
            this.leftArm.xRot = -0.42F - 0.65F * p;
            this.leftArm.zRot = -0.52F * p;
            this.shield.yRot = -0.48F * p;
            this.cape.xRot = 0.36F + 0.52F * p + Mth.sin(ageInTicks * 0.65F) * 0.12F;
            return;
        }

        if (broken) {
            // 破盾硬直：身躯前俯、塔盾歪斜下垂、重锤低垂微颤
            this.body.xRot = 0.36F;
            this.body.y = 11.7F + Mth.sin(ageInTicks * 0.25F) * 0.2F;
            this.leftArm.xRot = 0.42F + Mth.sin(ageInTicks * 0.48F) * 0.06F;
            this.leftArm.zRot = -0.20F;
            this.shield.yRot = 0.28F;
            this.rightArm.xRot = 0.26F;
            this.hammer.xRot = 0.45F;
            return;
        }

        // 常态持盾与重锤摆臂
        float shieldRaise = !entity.onGround() ? -0.48F : -0.34F;
        this.leftArm.xRot = shieldRaise - walkAmt * 0.16F + Mth.sin(ageInTicks * 0.07F) * 0.05F;
        this.leftArm.zRot = 0.06F;
        this.rightArm.xRot = -0.20F - (enraged ? 0.14F : 0.0F) - gait * 0.52F * walkAmt;

        // 挡刀盾震：替妻承伤瞬间塔盾内收微震
        if (guardFlash > 0) {
            float gf = guardFlash / 8.0F;
            float shake = Mth.sin(ageInTicks * 2.2F) * 0.11F * gf;
            this.leftArm.xRot -= 0.40F * gf;
            this.leftArm.zRot += 0.26F * gf;
            this.shield.yRot = -0.52F * gf + shake;
            this.shield.xRot = -0.14F * gf;
            this.body.xRot += 0.10F * gf;
        }

        // 狂暴「裂地重锤」（20 -> 0）：前 12t 后仰高举蓄力，后 8t 全身猛俯砸地
        if (slamTicks > 0) {
            if (slamTicks > 8) {
                float raise = (20 - slamTicks) / 12.0F;
                float ease = raise * raise;
                this.body.xRot = -0.28F * ease;
                this.body.yRot = -0.22F * ease;
                this.rightArm.xRot = -0.25F - 2.35F * ease;
                this.rightArm.zRot = 0.18F * ease;
                this.hammer.xRot = 0.72F - 0.55F * ease;
                this.leftArm.xRot = -0.62F * ease;
                this.leftArm.zRot = -0.28F * ease;
            } else {
                float smash = (8 - slamTicks) / 8.0F;
                float ease = Mth.sin(smash * Mth.PI * 0.5F);
                this.body.xRot = -0.28F + 0.80F * ease;
                this.body.yRot = -0.22F + 0.42F * ease;
                this.rightArm.xRot = -2.60F + 2.48F * ease;
                this.rightArm.zRot = 0.18F * (1.0F - ease);
                this.hammer.xRot = 0.17F + 0.98F * ease;
                this.leftArm.xRot = -0.62F + 0.58F * ease;
                this.leftArm.zRot = -0.28F + 0.08F * ease;
            }
            return;
        }

        // 常态挥锤：扭腰蓄力 → 猛力斜劈 + 锤头惯性 + 盾臂反向平衡
        if (this.attackTime > 0.0F) {
            float t = this.attackTime;
            float swing = Mth.sin(Mth.sqrt(t) * Mth.PI);
            float windup = Mth.sin(t * Mth.PI * 2.0F);
            this.body.yRot = -0.34F * swing + 0.18F * windup;
            this.body.xRot += 0.22F * swing;
            this.rightArm.xRot = -0.28F - 1.95F * swing + 0.35F * windup;
            this.rightArm.zRot = 0.22F * swing;
            this.hammer.xRot = 0.72F + 0.62F * swing;
            this.leftArm.xRot += 0.28F * swing;
            this.leftArm.zRot -= 0.16F * swing;
        }
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight,
                               int packedOverlay, float red, float green, float blue, float alpha) {
        this.root.render(poseStack, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
