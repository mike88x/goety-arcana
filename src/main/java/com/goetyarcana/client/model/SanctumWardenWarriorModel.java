package com.goetyarcana.client.model;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.SanctumWardenEntity;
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

/** 苍月圣殿守卫 V3 — 黑魂哥特 128x128 嵌套骨骼模型：SanctumWardenWarriorModel */
public class SanctumWardenWarriorModel extends EntityModel<SanctumWardenEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "sanctum_warden_warrior"), "main");

    private final ModelPart root;

    public SanctumWardenWarriorModel(ModelPart root) {
        this.root = root;
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition partDef = mesh.getRoot();
        PartDefinition body = partDef.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(35, 1).addBox(-5.0F, -12.5F, -3.0F, 10.0F, 12.0F, 6.0F)
                        .texOffs(100, 39).addBox(-5.5F, -11.5F, -3.8F, 11.0F, 8.0F, 2.0F)
                        .texOffs(63, 39).addBox(-5.5F, -1.5F, -3.5F, 11.0F, 3.0F, 7.0F)
                , PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, 0.00F, 0.00F, 0.00F));
        body.addOrReplaceChild("collar_back",
                CubeListBuilder.create()
                        .texOffs(50, 63).addBox(-5.5F, -4.0F, -1.0F, 11.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -12.5F, 3.2F, -0.22F, 0.00F, 0.00F));
        body.addOrReplaceChild("tasset_f",
                CubeListBuilder.create()
                        .texOffs(77, 63).addBox(-4.0F, 0.0F, -0.5F, 8.0F, 6.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.5F, -3.6F, -0.10F, 0.00F, 0.00F));
        body.addOrReplaceChild("tasset_b",
                CubeListBuilder.create()
                        .texOffs(22, 63).addBox(-4.0F, 0.0F, -0.5F, 8.0F, 7.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.5F, 3.6F, 0.14F, 0.00F, 0.00F));
        body.addOrReplaceChild("tasset_l",
                CubeListBuilder.create()
                        .texOffs(69, 22).addBox(-0.5F, 0.0F, -3.0F, 1.0F, 7.0F, 6.0F)
                , PartPose.offsetAndRotation(5.2F, 0.0F, 0.0F, 0.00F, 0.00F, -0.14F));
        body.addOrReplaceChild("tasset_r",
                CubeListBuilder.create()
                        .texOffs(84, 22).addBox(-0.5F, 0.0F, -3.0F, 1.0F, 7.0F, 6.0F)
                , PartPose.offsetAndRotation(-5.2F, 0.0F, 0.0F, 0.00F, 0.00F, 0.14F));
        body.addOrReplaceChild("cape",
                CubeListBuilder.create()
                        .texOffs(1, 1).addBox(-5.5F, 0.0F, 0.0F, 11.0F, 19.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -12.0F, 3.8F, 0.16F, 0.00F, 0.00F));
        PartDefinition head = body.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(68, 1).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F)
                        .texOffs(26, 39).addBox(-4.5F, -8.5F, -4.5F, 9.0F, 2.0F, 9.0F)
                        .texOffs(24, 52).addBox(-1.0F, -10.5F, -4.0F, 2.0F, 2.0F, 8.0F)
                , PartPose.offsetAndRotation(0.0F, -12.8F, 0.0F, 0.02F, 0.00F, 0.00F));
        PartDefinition wing_l_base = head.addOrReplaceChild("wing_l_base",
                CubeListBuilder.create()
                        .texOffs(96, 63).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(4.2F, -7.0F, -0.5F, -0.18F, 0.00F, 0.36F));
        wing_l_base.addOrReplaceChild("wing_l_tip",
                CubeListBuilder.create()
                        .texOffs(105, 63).addBox(-1.0F, -4.5F, -1.0F, 2.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -4.6F, 0.0F, -0.35F, 0.00F, -0.22F));
        PartDefinition wing_r_base = head.addOrReplaceChild("wing_r_base",
                CubeListBuilder.create()
                        .texOffs(114, 63).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(-4.2F, -7.0F, -0.5F, -0.18F, 0.00F, -0.36F));
        wing_r_base.addOrReplaceChild("wing_r_tip",
                CubeListBuilder.create()
                        .texOffs(1, 73).addBox(-1.0F, -4.5F, -1.0F, 2.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -4.6F, 0.0F, -0.35F, 0.00F, 0.22F));
        body.addOrReplaceChild("shoulder_l",
                CubeListBuilder.create()
                        .texOffs(99, 22).addBox(-2.5F, -2.0F, -3.5F, 5.0F, 5.0F, 7.0F)
                        .texOffs(10, 73).addBox(-0.5F, -5.5F, -1.0F, 2.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(6.8F, -11.5F, 0.0F, 0.00F, 0.00F, -0.16F));
        body.addOrReplaceChild("shoulder_r",
                CubeListBuilder.create()
                        .texOffs(1, 39).addBox(-2.5F, -2.0F, -3.5F, 5.0F, 5.0F, 7.0F)
                        .texOffs(19, 73).addBox(-1.5F, -5.5F, -1.0F, 2.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(-6.8F, -11.5F, 0.0F, 0.00F, 0.00F, 0.16F));
        PartDefinition right_arm = body.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(35, 22).addBox(-3.5F, -1.0F, -2.0F, 4.0F, 11.0F, 4.0F)
                        .texOffs(91, 52).addBox(-4.0F, 6.0F, -2.5F, 5.0F, 4.0F, 5.0F)
                , PartPose.offsetAndRotation(-6.4F, -10.8F, 0.0F, -0.46F, 0.00F, 0.14F));
        right_arm.addOrReplaceChild("oath_greatsword",
                CubeListBuilder.create()
                        .texOffs(41, 63).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 6.0F, 2.0F)
                        .texOffs(97, 73).addBox(-1.0F, 3.8F, -1.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(1, 52).addBox(-1.5F, -3.5F, -4.0F, 3.0F, 2.0F, 8.0F)
                        .texOffs(26, 1).addBox(-0.5F, -20.0F, -1.5F, 1.0F, 17.0F, 3.0F)
                        .texOffs(58, 73).addBox(-0.5F, -22.5F, -1.0F, 1.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(-1.6F, 9.2F, -0.4F, 1.02F, 0.22F, -0.14F));
        PartDefinition left_arm = body.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(52, 22).addBox(-0.5F, -1.0F, -2.0F, 4.0F, 11.0F, 4.0F)
                        .texOffs(1, 63).addBox(-1.0F, 6.0F, -2.5F, 5.0F, 4.0F, 5.0F)
                , PartPose.offsetAndRotation(6.4F, -10.8F, 0.0F, -0.56F, 0.22F, -0.06F));
        left_arm.addOrReplaceChild("kite_shield",
                CubeListBuilder.create()
                        .texOffs(101, 1).addBox(-4.5F, -6.0F, -1.0F, 9.0F, 14.0F, 2.0F)
                        .texOffs(65, 73).addBox(-3.0F, -7.5F, -1.0F, 6.0F, 2.0F, 2.0F)
                        .texOffs(82, 73).addBox(-2.5F, 8.0F, -1.0F, 5.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(2.2F, 8.2F, -3.4F, 0.50F, 0.14F, 0.00F));
        partDef.addOrReplaceChild("right_leg",
                CubeListBuilder.create()
                        .texOffs(1, 22).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                        .texOffs(28, 73).addBox(-2.5F, 3.0F, -2.8F, 5.0F, 3.0F, 2.0F)
                        .texOffs(45, 52).addBox(-2.5F, 9.0F, -3.2F, 5.0F, 3.0F, 6.0F)
                , PartPose.offsetAndRotation(-2.8F, 11.0F, 0.0F, 0.00F, 0.00F, 0.00F));
        partDef.addOrReplaceChild("left_leg",
                CubeListBuilder.create()
                        .texOffs(18, 22).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                        .texOffs(43, 73).addBox(-2.5F, 3.0F, -2.8F, 5.0F, 3.0F, 2.0F)
                        .texOffs(68, 52).addBox(-2.5F, 9.0F, -3.2F, 5.0F, 3.0F, 6.0F)
                , PartPose.offsetAndRotation(2.8F, 11.0F, 0.0F, 0.00F, 0.00F, 0.00F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(SanctumWardenEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        ModelPart body = this.root.getChild("body");
        body.y = 11.0F + Mth.sin(ageInTicks * 0.07F) * 0.28F;
        ModelPart h = body.getChild("head");
        h.yRot = Mth.clamp(netHeadYaw, -60.0F, 60.0F) * ((float) Math.PI / 180.0F);
        h.xRot = 0.02F + headPitch * ((float) Math.PI / 180.0F);
        float legSw = Mth.cos(limbSwing * 0.6662F) * 0.68F * limbSwingAmount;
        this.root.getChild("right_leg").xRot = legSw;
        this.root.getChild("left_leg").xRot = -legSw;
        float swing = this.attackTime > 0.0F ? Mth.sin(Mth.sqrt(this.attackTime) * (float) Math.PI) : 0.0F;
        ModelPart ar = body.getChild("right_arm");
        ModelPart al = body.getChild("left_arm");
        ar.xRot = -0.46F - legSw * 0.45F - (entity.getCastTicks() > 0 ? 0.78F : 0.0F) - swing * 1.15F;
        ar.yRot = swing * 0.38F;
        al.xRot = -0.56F + legSw * 0.30F - swing * 0.22F;
        body.getChild("cape").xRot = 0.16F + Mth.sin(ageInTicks * 0.08F) * 0.06F + limbSwingAmount * 0.32F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
