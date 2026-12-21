package com.goetyarcana.client.model;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.SoulTricksterEntity;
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
 * SoulTrickster（goetyarcana:soul_trickster）— 娇小瓷白微笑半面具幽灵
 * 由 build_dream_phase2b_client_java.py 与 128x128 贴图同源生成，整数盒体尺寸杜绝 Box-UV 误差。
 */
public class SoulTricksterModel extends EntityModel<SoulTricksterEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "soul_trickster"), "main");

    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart mask;
    private final ModelPart tuftL;
    private final ModelPart tuftR;
    private final ModelPart body;
    private final ModelPart hemF;
    private final ModelPart hemB;
    private final ModelPart hemL;
    private final ModelPart hemR;
    private final ModelPart ribbonL;
    private final ModelPart ribbonL2;
    private final ModelPart ribbonR;
    private final ModelPart ribbonR2;
    private final ModelPart armR;
    private final ModelPart armL;
    private final ModelPart lanternHandle;
    private final ModelPart lantern;

    public SoulTricksterModel(ModelPart root) {
        this.root = root;
        this.head = root.getChild("head");
        this.mask = this.head.getChild("mask");
        this.tuftL = this.head.getChild("tuft_l");
        this.tuftR = this.head.getChild("tuft_r");
        this.body = root.getChild("body");
        this.hemF = this.body.getChild("hem_f");
        this.hemB = this.body.getChild("hem_b");
        this.hemL = this.body.getChild("hem_l");
        this.hemR = this.body.getChild("hem_r");
        this.ribbonL = this.body.getChild("ribbon_l");
        this.ribbonL2 = this.ribbonL.getChild("ribbon_l2");
        this.ribbonR = this.body.getChild("ribbon_r");
        this.ribbonR2 = this.ribbonR.getChild("ribbon_r2");
        this.armR = this.body.getChild("arm_r");
        this.armL = this.body.getChild("arm_l");
        this.lanternHandle = this.armL.getChild("lantern_handle");
        this.lantern = this.lanternHandle.getChild("lantern");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition partDef = mesh.getRoot();
        PartDefinition head = partDef.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(1, 1).addBox(-3.0F, -5.0F, -3.0F, 6.0F, 5.0F, 6.0F)
                        .texOffs(39, 13).addBox(-2.0F, -7.0F, -2.0F, 4.0F, 2.0F, 4.0F)
                        .texOffs(93, 13).addBox(-1.0F, -9.0F, -1.0F, 2.0F, 2.0F, 3.0F)
                , PartPose.offsetAndRotation(0.0F, 10.0F, 0.0F, 0.04F, -0.06F, -0.08F));
        head.addOrReplaceChild("mask",
                CubeListBuilder.create()
                        .texOffs(56, 13).addBox(-3.0F, -3.0F, -1.0F, 6.0F, 5.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -2.0F, -3.0F, -0.06F, 0.0F, 0.14F));
        head.addOrReplaceChild("tuft_l",
                CubeListBuilder.create()
                        .texOffs(104, 13).addBox(0.0F, -3.0F, -1.0F, 2.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(3.0F, -5.0F, 0.0F, 0.1F, 0.0F, -0.45F));
        head.addOrReplaceChild("tuft_r",
                CubeListBuilder.create()
                        .texOffs(118, 13).addBox(-2.0F, -2.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(-3.0F, -5.0F, 0.0F, 0.1F, 0.0F, 0.35F));
        PartDefinition body = partDef.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(55, 1).addBox(-3.0F, 0.0F, -2.0F, 6.0F, 5.0F, 4.0F)
                        .texOffs(26, 1).addBox(-4.0F, 4.0F, -3.0F, 8.0F, 3.0F, 6.0F)
                        .texOffs(6, 21).addBox(-2.0F, 0.0F, -3.0F, 4.0F, 1.0F, 1.0F)
                , PartPose.offset(0.0F, 10.0F, 0.0F));
        body.addOrReplaceChild("hem_f",
                CubeListBuilder.create()
                        .texOffs(71, 13).addBox(-3.0F, 0.0F, -1.0F, 6.0F, 5.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 7.0F, -2.0F, -0.18F, 0.0F, 0.0F));
        body.addOrReplaceChild("hem_b",
                CubeListBuilder.create()
                        .texOffs(105, 1).addBox(-3.0F, 0.0F, 0.0F, 6.0F, 6.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 7.0F, 2.0F, 0.24F, 0.0F, 0.0F));
        body.addOrReplaceChild("hem_l",
                CubeListBuilder.create()
                        .texOffs(76, 1).addBox(0.0F, 0.0F, -2.0F, 1.0F, 5.0F, 4.0F)
                , PartPose.offsetAndRotation(3.0F, 7.0F, 0.0F, 0.0F, 0.0F, -0.22F));
        body.addOrReplaceChild("hem_r",
                CubeListBuilder.create()
                        .texOffs(87, 1).addBox(-1.0F, 0.0F, -2.0F, 1.0F, 5.0F, 4.0F)
                , PartPose.offsetAndRotation(-3.0F, 7.0F, 0.0F, 0.0F, 0.0F, 0.22F));
        PartDefinition ribbon_l = body.addOrReplaceChild("ribbon_l",
                CubeListBuilder.create()
                        .texOffs(98, 1).addBox(-1.0F, 0.0F, 0.0F, 2.0F, 7.0F, 1.0F)
                , PartPose.offsetAndRotation(2.0F, 1.0F, 3.0F, 0.34F, -0.12F, -0.18F));
        ribbon_l.addOrReplaceChild("ribbon_l2",
                CubeListBuilder.create()
                        .texOffs(86, 13).addBox(-1.0F, 0.0F, 0.0F, 2.0F, 5.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 7.0F, 0.0F, 0.22F, 0.0F, -0.15F));
        PartDefinition ribbon_r = body.addOrReplaceChild("ribbon_r",
                CubeListBuilder.create()
                        .texOffs(32, 13).addBox(-1.0F, 0.0F, 0.0F, 2.0F, 6.0F, 1.0F)
                , PartPose.offsetAndRotation(-2.0F, 2.0F, 3.0F, 0.42F, 0.16F, 0.2F));
        ribbon_r.addOrReplaceChild("ribbon_r2",
                CubeListBuilder.create()
                        .texOffs(113, 13).addBox(-1.0F, 0.0F, 0.0F, 1.0F, 4.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 6.0F, 0.0F, 0.28F, 0.0F, 0.18F));
        body.addOrReplaceChild("arm_r",
                CubeListBuilder.create()
                        .texOffs(14, 13).addBox(-2.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(-3.0F, 1.0F, 0.0F, -0.35F, 0.0F, 0.34F));
        PartDefinition arm_l = body.addOrReplaceChild("arm_l",
                CubeListBuilder.create()
                        .texOffs(23, 13).addBox(0.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(3.0F, 1.0F, 0.0F, -0.68F, 0.0F, -0.2F));
        PartDefinition lantern_handle = arm_l.addOrReplaceChild("lantern_handle",
                CubeListBuilder.create()
                        .texOffs(1, 21).addBox(0.0F, 0.0F, 0.0F, 1.0F, 2.0F, 1.0F)
                , PartPose.offsetAndRotation(1.0F, 5.0F, -1.0F, 0.68F, 0.0F, 0.1F));
        lantern_handle.addOrReplaceChild("lantern",
                CubeListBuilder.create()
                        .texOffs(1, 13).addBox(-1.0F, 0.0F, -1.0F, 3.0F, 4.0F, 3.0F)
                , PartPose.offset(0.0F, 2.0F, 0.0F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(SoulTricksterEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        this.head.resetPose();
        this.mask.resetPose();
        this.tuftL.resetPose();
        this.tuftR.resetPose();
        this.body.resetPose();
        this.hemF.resetPose();
        this.hemB.resetPose();
        this.hemL.resetPose();
        this.hemR.resetPose();
        this.ribbonL.resetPose();
        this.ribbonL2.resetPose();
        this.ribbonR.resetPose();
        this.ribbonR2.resetPose();
        this.armR.resetPose();
        this.armL.resetPose();
        this.lanternHandle.resetPose();
        this.lantern.resetPose();
        boolean fleeing = entity.isFleeing();
        boolean provoked = entity.isProvoked();
        float bob = Mth.sin(ageInTicks * (fleeing ? 0.34F : 0.11F)) * (fleeing ? 1.4F : 0.9F);
        this.head.y += bob;
        this.body.y += bob;
        this.head.yRot += netHeadYaw * ((float) Math.PI / 180.0F) * 0.65F;
        this.head.xRot += headPitch * ((float) Math.PI / 180.0F) * 0.45F;
        this.head.zRot += Mth.sin(ageInTicks * 0.09F) * 0.08F;

        if (fleeing) {
            this.body.xRot += 0.32F;
            this.armR.xRot -= 1.35F;
            this.armL.xRot -= 1.10F;
        } else if (provoked) {
            float sway = Mth.sin(ageInTicks * 0.42F) * 0.45F;
            this.body.xRot += 0.18F;
            this.armR.xRot += -0.85F + sway;
            this.armL.xRot += -0.65F - sway * 0.5F;
        } else {
            this.armR.zRot += Mth.sin(ageInTicks * 0.12F) * 0.12F;
            this.lanternHandle.zRot += Mth.sin(ageInTicks * 0.10F) * 0.14F;
            this.lanternHandle.xRot += Mth.cos(ageInTicks * 0.08F) * 0.08F;
        }

        // 双缎带与薄纱下摆柔和二阶波浪摆动
        float w = Mth.sin(ageInTicks * (fleeing ? 0.38F : 0.14F));
        this.ribbonL.xRot += w * 0.18F + (fleeing ? 0.38F : 0.0F);
        this.ribbonL2.xRot += Mth.sin(ageInTicks * 0.14F - 0.9F) * 0.24F;
        this.ribbonR.xRot += Mth.cos(ageInTicks * 0.13F) * 0.18F + (fleeing ? 0.42F : 0.0F);
        this.ribbonR2.xRot += Mth.cos(ageInTicks * 0.13F - 0.9F) * 0.24F;
        this.hemF.xRot += Mth.sin(ageInTicks * 0.11F) * 0.08F;
        this.hemB.xRot += Mth.cos(ageInTicks * 0.11F) * 0.12F + (fleeing ? 0.25F : 0.0F);
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
