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
 * 蚀魂重卫（goetyarcana:soul_bulwark）V3 雕塑级原生 1.20.1 模型。
 * 贴图：soul_bulwark.png + soul_bulwark_glow.png (128x128，零 UV 重叠)
 */
public class SoulBulwarkModel extends EntityModel<SoulBulwarkEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "soul_bulwark"), "main");

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart cape;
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
        this.cape = this.body.getChild("cape");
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
        this.rightLeg.xRot = Mth.cos(limbSwing * 0.6662F) * 0.85F * limbSwingAmount;
        this.leftLeg.xRot = Mth.cos(limbSwing * 0.6662F + Mth.PI) * 0.85F * limbSwingAmount;
        this.body.y = 11.0F + Mth.sin(ageInTicks * 0.08F) * 0.35F;
        this.cape.xRot = 0.16F + limbSwingAmount * 0.35F + Mth.sin(ageInTicks * 0.07F) * 0.05F;

        boolean broken = entity.shieldBroken();
        if (broken) {
            // 破盾硬直：身躯前俯、塔盾歪斜下垂、重锤低垂微颤
            this.body.xRot = 0.34F;
            this.leftArm.xRot = 0.38F + Mth.sin(ageInTicks * 0.45F) * 0.05F;
            this.leftArm.zRot = -0.18F;
            this.shield.yRot = 0.25F;
            this.rightArm.xRot = 0.22F;
            this.hammer.xRot = 0.45F;
        } else {
            this.body.xRot = 0.04F;
            this.leftArm.xRot = -0.32F + Mth.sin(ageInTicks * 0.06F) * 0.05F;
            this.leftArm.zRot = 0.0F;
            this.shield.yRot = -0.22F;
            this.rightArm.xRot = -0.18F + Mth.cos(limbSwing * 0.6662F + Mth.PI) * 0.55F * limbSwingAmount;
            this.hammer.xRot = 0.72F;
            if (this.attackTime > 0.0F) {
                float swing = Mth.sin(Mth.sqrt(this.attackTime) * Mth.PI);
                this.rightArm.xRot -= swing * 1.85F;
                this.body.yRot = -swing * 0.28F;
            } else {
                this.body.yRot = 0.0F;
            }
        }
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight,
                               int packedOverlay, float red, float green, float blue, float alpha) {
        this.root.render(poseStack, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
