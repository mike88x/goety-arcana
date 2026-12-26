package com.goetyarcana.client.model;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.DreamMimicEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 百相模仿者 V3「千面瓷傀」128x128 嵌套骨骼雕塑模型（0% 星环、0% 大眼）。
 */
public class DreamMimicModel extends EntityModel<DreamMimicEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "dream_mimic"), "main");

    private final ModelPart root;
    private final ModelPart body, head, maskL, maskR, maskJaw, cross, trophyL, trophyR;
    private final ModelPart armL, armR, forearmL, forearmR;

    public DreamMimicModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.head = this.body.getChild("head");
        this.maskL = this.head.getChild("mask_l");
        this.maskR = this.head.getChild("mask_r");
        this.maskJaw = this.head.getChild("mask_jaw");
        this.cross = this.body.getChild("marionette_cross");
        this.trophyL = this.body.getChild("trophy_l");
        this.trophyR = this.body.getChild("trophy_r");
        this.armL = this.body.getChild("left_arm");
        this.armR = this.body.getChild("right_arm");
        this.forearmL = this.armL.getChild("left_forearm");
        this.forearmR = this.armR.getChild("right_forearm");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition partDef = mesh.getRoot();
        PartDefinition body = partDef.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(23, 1).addBox(-3.0F, -10.0F, -2.0F, 6.0F, 10.0F, 4.0F)
                        .texOffs(99, 17).addBox(-4.0F, -9.0F, -2.5F, 8.0F, 2.0F, 5.0F)
                        .texOffs(1, 29).addBox(-3.5F, -1.0F, -2.5F, 7.0F, 2.0F, 5.0F)
                , PartPose.offsetAndRotation(0.0F, 10.0F, 0.0F, 0.08F, 0.00F, 0.03F));
        body.addOrReplaceChild("skirt_f",
                CubeListBuilder.create()
                        .texOffs(97, 1).addBox(-3.0F, 0.0F, -0.5F, 6.0F, 11.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, -2.0F, -0.08F, 0.00F, 0.00F));
        body.addOrReplaceChild("skirt_b",
                CubeListBuilder.create()
                        .texOffs(44, 1).addBox(-3.5F, 0.0F, -0.5F, 7.0F, 13.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 2.0F, 0.16F, 0.00F, 0.00F));
        body.addOrReplaceChild("skirt_l",
                CubeListBuilder.create()
                        .texOffs(1, 1).addBox(-0.5F, 0.0F, -2.0F, 1.0F, 11.0F, 4.0F)
                , PartPose.offsetAndRotation(3.2F, 0.0F, 0.0F, 0.00F, 0.00F, -0.14F));
        body.addOrReplaceChild("skirt_r",
                CubeListBuilder.create()
                        .texOffs(12, 1).addBox(-0.5F, 0.0F, -2.0F, 1.0F, 11.0F, 4.0F)
                , PartPose.offsetAndRotation(-3.2F, 0.0F, 0.0F, 0.00F, 0.00F, 0.14F));
        body.addOrReplaceChild("marionette_cross",
                CubeListBuilder.create()
                        .texOffs(46, 29).addBox(-8.0F, -1.0F, -1.0F, 16.0F, 2.0F, 2.0F)
                        .texOffs(10, 17).addBox(-1.0F, -1.0F, -4.0F, 2.0F, 2.0F, 8.0F)
                        .texOffs(67, 17).addBox(-6.0F, 1.0F, -0.5F, 1.0F, 8.0F, 1.0F)
                        .texOffs(72, 17).addBox(5.0F, 1.0F, -0.5F, 1.0F, 8.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -18.5F, 2.6F, -0.12F, 0.00F, 0.05F));
        body.addOrReplaceChild("trophy_l",
                CubeListBuilder.create()
                        .texOffs(77, 17).addBox(-2.0F, -3.5F, -0.5F, 4.0F, 7.0F, 1.0F)
                        .texOffs(103, 29).addBox(-3.0F, -5.5F, -0.5F, 1.0F, 3.0F, 1.0F)
                        .texOffs(108, 29).addBox(2.0F, -5.5F, -0.5F, 1.0F, 3.0F, 1.0F)
                , PartPose.offsetAndRotation(6.8F, -10.5F, 2.0F, 0.08F, -0.52F, -0.16F));
        body.addOrReplaceChild("trophy_r",
                CubeListBuilder.create()
                        .texOffs(88, 17).addBox(-2.0F, -3.5F, -0.5F, 4.0F, 7.0F, 1.0F)
                        .texOffs(94, 29).addBox(-1.0F, -0.5F, -2.5F, 2.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(-6.8F, -9.5F, 2.0F, -0.06F, 0.56F, 0.18F));
        PartDefinition head = body.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(61, 1).addBox(-3.0F, -7.0F, -3.0F, 6.0F, 7.0F, 6.0F)
                , PartPose.offsetAndRotation(0.0F, -10.4F, -0.4F, 0.04F, 0.00F, -0.06F));
        head.addOrReplaceChild("mask_l",
                CubeListBuilder.create()
                        .texOffs(49, 17).addBox(-3.0F, -4.0F, -0.5F, 3.0F, 8.0F, 1.0F)
                , PartPose.offsetAndRotation(-0.4F, -3.5F, -3.2F, 0.00F, 0.22F, -0.05F));
        head.addOrReplaceChild("mask_r",
                CubeListBuilder.create()
                        .texOffs(58, 17).addBox(0.0F, -4.0F, -0.5F, 3.0F, 8.0F, 1.0F)
                , PartPose.offsetAndRotation(0.4F, -3.8F, -3.2F, 0.00F, -0.24F, 0.07F));
        head.addOrReplaceChild("mask_jaw",
                CubeListBuilder.create()
                        .texOffs(83, 29).addBox(-2.0F, 0.0F, -0.5F, 4.0F, 3.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -0.4F, -3.0F, 0.16F, 0.00F, 0.00F));
        PartDefinition right_arm = body.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(112, 1).addBox(-2.0F, -1.0F, -1.5F, 2.0F, 9.0F, 3.0F)
                , PartPose.offsetAndRotation(-4.6F, -8.5F, 0.0F, -0.32F, 0.12F, 0.18F));
        right_arm.addOrReplaceChild("right_forearm",
                CubeListBuilder.create()
                        .texOffs(31, 17).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 8.0F, 2.0F)
                        .texOffs(26, 29).addBox(-2.0F, 8.0F, -1.5F, 1.0F, 4.0F, 1.0F)
                        .texOffs(31, 29).addBox(0.0F, 8.5F, -1.5F, 1.0F, 4.0F, 1.0F)
                , PartPose.offsetAndRotation(-1.0F, 7.6F, -0.2F, -0.38F, 0.00F, -0.06F));
        PartDefinition left_arm = body.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(86, 1).addBox(0.0F, -1.0F, -1.5F, 2.0F, 10.0F, 3.0F)
                , PartPose.offsetAndRotation(4.6F, -8.2F, 0.0F, -0.20F, -0.14F, -0.22F));
        left_arm.addOrReplaceChild("left_forearm",
                CubeListBuilder.create()
                        .texOffs(1, 17).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 9.0F, 2.0F)
                        .texOffs(40, 17).addBox(-1.0F, 2.0F, 0.8F, 3.0F, 9.0F, 1.0F)
                        .texOffs(36, 29).addBox(-1.0F, 9.0F, -1.5F, 1.0F, 4.0F, 1.0F)
                        .texOffs(41, 29).addBox(1.0F, 9.0F, -1.5F, 1.0F, 4.0F, 1.0F)
                , PartPose.offsetAndRotation(1.0F, 8.5F, 0.0F, -0.28F, 0.00F, 0.08F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(DreamMimicEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        // 铁律：共用模型实例每帧显式复位全部受控通道
        this.body.y = 10.0F + Mth.sin(ageInTicks * 0.08F) * 0.65F;
        this.body.xRot = 0.08F;
        this.body.yRot = 0.0F;
        this.body.zRot = 0.03F;
        this.head.yRot = netHeadYaw * ((float) Math.PI / 180.0F) * 0.7F;
        this.head.xRot = 0.04F + headPitch * ((float) Math.PI / 180.0F) * 0.5F;
        this.maskL.yRot = 0.22F;
        this.maskR.yRot = -0.24F;
        this.maskJaw.xRot = 0.16F;
        this.cross.y = -18.5F;
        this.cross.yRot = 0.0F;
        this.cross.zRot = 0.05F + Mth.sin(ageInTicks * 0.06F) * 0.08F;
        this.trophyL.x = 6.8F;
        this.trophyL.y = -10.5F + Mth.sin(ageInTicks * 0.09F) * 0.9F;
        this.trophyL.z = 2.0F;
        this.trophyL.yRot = -0.52F;
        this.trophyR.x = -6.8F;
        this.trophyR.y = -9.5F + Mth.sin(ageInTicks * 0.09F + 2.2F) * 0.9F;
        this.trophyR.z = 2.0F;
        this.trophyR.yRot = 0.56F;
        this.armR.xRot = -0.32F + Mth.cos(limbSwing * 0.6662F) * 0.35F * limbSwingAmount;
        this.armR.yRot = 0.12F;
        this.armR.zRot = 0.18F;
        this.armL.xRot = -0.20F - Mth.cos(limbSwing * 0.6662F) * 0.35F * limbSwingAmount;
        this.armL.yRot = -0.14F;
        this.armL.zRot = -0.22F;
        this.forearmR.xRot = -0.38F + Mth.sin(ageInTicks * 0.10F) * 0.08F;
        this.forearmL.xRot = -0.28F - Mth.sin(ageInTicks * 0.10F) * 0.08F;

        int st = entity.getShiftTicks();
        if (st > 0) {
            // 两阶段真身脱壳爆裂旋身（30 -> 15 全剧展开，14 -> 1 亦保持裂面张力）
            float p = st >= 15
                    ? Mth.clamp((30.0F - st) / 15.0F, 0.0F, 1.0F)
                    : Mth.clamp(st / 14.0F, 0.0F, 1.0F);
            float env = Mth.sin(p * (float) Math.PI);
            this.body.y = 10.0F - env * 3.8F;
            this.body.yRot = p * ((float) Math.PI * 2.0F);
            this.maskL.yRot = 0.22F + env * 1.12F;
            this.maskR.yRot = -0.24F - env * 1.12F;
            this.maskJaw.xRot = 0.16F + env * 0.92F;
            this.cross.y = -18.5F - env * 2.6F;
            this.cross.yRot = -p * ((float) Math.PI * 3.0F);
            this.armR.xRot = -0.32F - env * 1.83F;
            this.armL.xRot = -0.20F - env * 1.95F;
            this.armR.zRot = 0.18F + env * 0.78F;
            this.armL.zRot = -0.22F - env * 0.78F;
            this.forearmR.xRot = -0.38F - env * 0.47F;
            this.forearmL.xRot = -0.28F - env * 0.57F;
            float orbit = p * ((float) Math.PI * 4.0F);
            float rad = 6.8F - env * 2.0F;
            this.trophyL.x = Mth.cos(orbit) * rad;
            this.trophyL.z = Mth.sin(orbit) * rad;
            this.trophyL.yRot = -orbit;
            this.trophyR.x = -Mth.cos(orbit) * rad;
            this.trophyR.z = -Mth.sin(orbit) * rad;
            this.trophyR.yRot = -orbit + (float) Math.PI;
        } else {
            this.maskL.yRot = 0.22F + Mth.sin(ageInTicks * 0.22F) * 0.05F;
            this.maskR.yRot = -0.24F - Mth.sin(ageInTicks * 0.22F) * 0.05F;
            this.maskJaw.xRot = 0.16F + Mth.sin(ageInTicks * 0.20F) * 0.07F;
        }
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
