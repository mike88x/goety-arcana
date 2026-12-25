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

/** 苍月圣殿守卫 V3 — 黑魂哥特 128x128 嵌套骨骼模型：SanctumWardenMageModel */
public class SanctumWardenMageModel extends EntityModel<SanctumWardenEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "sanctum_warden_mage"), "main");

    private final ModelPart root;

    public SanctumWardenMageModel(ModelPart root) {
        this.root = root;
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition partDef = mesh.getRoot();
        PartDefinition body = partDef.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(63, 1).addBox(-4.0F, -12.0F, -2.5F, 8.0F, 12.0F, 5.0F)
                        .texOffs(14, 62).addBox(-4.5F, -2.0F, -3.0F, 9.0F, 2.0F, 6.0F)
                        .texOffs(59, 73).addBox(-1.5F, -9.5F, -3.2F, 3.0F, 4.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 10.5F, 0.0F, 0.00F, 0.00F, 0.00F));
        body.addOrReplaceChild("collar_b",
                CubeListBuilder.create()
                        .texOffs(80, 62).addBox(-5.5F, -5.0F, -0.5F, 11.0F, 5.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -12.0F, 2.8F, -0.20F, 0.00F, 0.00F));
        body.addOrReplaceChild("collar_l",
                CubeListBuilder.create()
                        .texOffs(106, 47).addBox(-0.5F, -4.5F, -2.5F, 1.0F, 5.0F, 5.0F)
                , PartPose.offsetAndRotation(4.6F, -11.8F, 0.8F, -0.10F, 0.00F, 0.22F));
        body.addOrReplaceChild("collar_r",
                CubeListBuilder.create()
                        .texOffs(1, 62).addBox(-0.5F, -4.5F, -2.5F, 1.0F, 5.0F, 5.0F)
                , PartPose.offsetAndRotation(-4.6F, -11.8F, 0.8F, -0.10F, 0.00F, -0.22F));
        body.addOrReplaceChild("robe_f",
                CubeListBuilder.create()
                        .texOffs(79, 32).addBox(-4.5F, 0.0F, -0.5F, 9.0F, 13.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, -2.8F, -0.06F, 0.00F, 0.00F));
        body.addOrReplaceChild("robe_b",
                CubeListBuilder.create()
                        .texOffs(90, 1).addBox(-4.5F, 0.0F, -0.5F, 9.0F, 14.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 2.8F, 0.14F, 0.00F, 0.00F));
        body.addOrReplaceChild("robe_l",
                CubeListBuilder.create()
                        .texOffs(37, 1).addBox(-0.5F, 0.0F, -2.5F, 1.0F, 13.0F, 5.0F)
                , PartPose.offsetAndRotation(4.2F, 0.0F, 0.0F, 0.00F, 0.00F, -0.10F));
        body.addOrReplaceChild("robe_r",
                CubeListBuilder.create()
                        .texOffs(50, 1).addBox(-0.5F, 0.0F, -2.5F, 1.0F, 13.0F, 5.0F)
                , PartPose.offsetAndRotation(-4.2F, 0.0F, 0.0F, 0.00F, 0.00F, 0.10F));
        body.addOrReplaceChild("cape",
                CubeListBuilder.create()
                        .texOffs(10, 1).addBox(-6.0F, 0.0F, 0.0F, 12.0F, 20.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -11.5F, 3.2F, 0.16F, 0.00F, 0.00F));
        PartDefinition head = body.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(50, 32).addBox(-3.5F, -7.5F, -3.5F, 7.0F, 7.0F, 7.0F)
                        .texOffs(1, 32).addBox(-6.0F, -8.5F, -6.0F, 12.0F, 2.0F, 12.0F)
                , PartPose.offsetAndRotation(0.0F, -12.4F, 0.0F, 0.00F, 0.00F, 0.00F));
        PartDefinition hat_mid = head.addOrReplaceChild("hat_mid",
                CubeListBuilder.create()
                        .texOffs(18, 47).addBox(-3.5F, -6.0F, -3.5F, 7.0F, 6.0F, 7.0F)
                , PartPose.offsetAndRotation(0.0F, -8.5F, 0.4F, -0.16F, 0.00F, 0.10F));
        hat_mid.addOrReplaceChild("hat_tip",
                CubeListBuilder.create()
                        .texOffs(89, 47).addBox(-2.0F, -6.0F, -2.0F, 4.0F, 6.0F, 4.0F)
                , PartPose.offsetAndRotation(0.4F, -5.8F, 0.8F, -0.44F, 0.00F, 0.22F));
        PartDefinition right_arm = body.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(100, 32).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 10.0F, 4.0F)
                        .texOffs(47, 47).addBox(-2.5F, 3.0F, -2.5F, 5.0F, 6.0F, 5.0F)
                        .texOffs(33, 73).addBox(-1.5F, 8.2F, -1.5F, 3.0F, 2.0F, 3.0F)
                , PartPose.offsetAndRotation(-5.8F, -10.5F, 0.0F, -0.42F, 0.00F, 0.16F));
        right_arm.addOrReplaceChild("astral_staff",
                CubeListBuilder.create()
                        .texOffs(1, 1).addBox(-1.0F, -15.0F, -1.0F, 2.0F, 28.0F, 2.0F)
                        .texOffs(62, 62).addBox(-4.0F, -19.0F, -1.0F, 2.0F, 6.0F, 2.0F)
                        .texOffs(71, 62).addBox(2.0F, -19.0F, -1.0F, 2.0F, 6.0F, 2.0F)
                        .texOffs(68, 73).addBox(-3.0F, -14.0F, -1.0F, 6.0F, 1.0F, 2.0F)
                        .texOffs(20, 73).addBox(-1.5F, -19.5F, -1.5F, 3.0F, 3.0F, 3.0F)
                , PartPose.offsetAndRotation(-0.3F, 9.2F, -0.4F, 0.52F, 0.00F, -0.28F));
        PartDefinition left_arm = body.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(1, 47).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 10.0F, 4.0F)
                        .texOffs(68, 47).addBox(-2.5F, 3.0F, -2.5F, 5.0F, 6.0F, 5.0F)
                        .texOffs(46, 73).addBox(-1.5F, 8.2F, -1.5F, 3.0F, 2.0F, 3.0F)
                , PartPose.offsetAndRotation(5.8F, -10.5F, 0.0F, -0.46F, -0.14F, -0.12F));
        PartDefinition grimoire = left_arm.addOrReplaceChild("grimoire",
                CubeListBuilder.create()
                        .texOffs(45, 62).addBox(-1.0F, -1.0F, -3.0F, 2.0F, 2.0F, 6.0F)
                , PartPose.offsetAndRotation(1.0F, 8.4F, -4.0F, 0.62F, -0.24F, 0.08F));
        grimoire.addOrReplaceChild("page_l",
                CubeListBuilder.create()
                        .texOffs(105, 62).addBox(-4.0F, -0.5F, -2.5F, 4.0F, 1.0F, 5.0F)
                , PartPose.offsetAndRotation(-1.0F, 0.0F, 0.0F, 0.00F, 0.00F, 0.24F));
        grimoire.addOrReplaceChild("page_r",
                CubeListBuilder.create()
                        .texOffs(1, 73).addBox(0.0F, -0.5F, -2.5F, 4.0F, 1.0F, 5.0F)
                , PartPose.offsetAndRotation(1.0F, 0.0F, 0.0F, 0.00F, 0.00F, -0.24F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(SanctumWardenEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        ModelPart body = this.root.getChild("body");
        body.y = 10.5F + Mth.sin(ageInTicks * 0.08F) * 0.65F;
        ModelPart h = body.getChild("head");
        h.yRot = Mth.clamp(netHeadYaw, -60.0F, 60.0F) * ((float) Math.PI / 180.0F);
        h.xRot = headPitch * ((float) Math.PI / 180.0F);
        int ct = entity.getCastTicks();
        float cast = ct > 0 ? Mth.sin(Mth.clamp(ct / 22.0F, 0.0F, 1.0F) * (float) Math.PI) : 0.0F;
        body.getChild("right_arm").xRot = -0.42F - cast * 0.85F + Mth.sin(ageInTicks * 0.09F) * 0.05F;
        ModelPart tome = body.getChild("left_arm").getChild("grimoire");
        tome.y = 8.4F + Mth.sin(ageInTicks * 0.11F) * 0.55F - cast * 0.7F;
        tome.yRot = -0.24F + Mth.sin(ageInTicks * 0.06F) * 0.18F;
        float pageFlutter = 0.24F + cast * 0.26F + Mth.sin(ageInTicks * 0.22F) * (0.04F + cast * 0.14F);
        tome.getChild("page_l").zRot = pageFlutter;
        tome.getChild("page_r").zRot = -pageFlutter;
        body.getChild("cape").xRot = 0.16F + Mth.sin(ageInTicks * 0.09F) * 0.08F + limbSwingAmount * 0.30F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
