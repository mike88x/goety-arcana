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

/** 苍月圣殿守卫 V3 — 黑魂哥特 128x128 嵌套骨骼模型：SanctumWardenRangerModel */
public class SanctumWardenRangerModel extends EntityModel<SanctumWardenEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "sanctum_warden_ranger"), "main");

    private final ModelPart root;

    public SanctumWardenRangerModel(ModelPart root) {
        this.root = root;
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition partDef = mesh.getRoot();
        PartDefinition body = partDef.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(90, 1).addBox(-4.0F, -12.0F, -2.0F, 8.0F, 12.0F, 4.0F)
                        .texOffs(42, 59).addBox(-4.5F, -11.0F, -2.5F, 9.0F, 3.0F, 1.0F)
                        .texOffs(78, 49).addBox(-4.5F, -1.5F, -2.5F, 9.0F, 3.0F, 5.0F)
                , PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, 0.04F, 0.00F, 0.00F));
        body.addOrReplaceChild("coat_b",
                CubeListBuilder.create()
                        .texOffs(105, 20).addBox(-4.0F, 0.0F, -0.5F, 8.0F, 11.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 2.2F, 0.18F, 0.00F, 0.00F));
        body.addOrReplaceChild("coat_l",
                CubeListBuilder.create()
                        .texOffs(94, 20).addBox(-0.5F, 0.0F, -2.0F, 1.0F, 9.0F, 4.0F)
                , PartPose.offsetAndRotation(4.2F, 0.0F, 0.0F, 0.00F, 0.00F, -0.14F));
        body.addOrReplaceChild("coat_r",
                CubeListBuilder.create()
                        .texOffs(38, 37).addBox(-0.5F, 0.0F, -2.0F, 1.0F, 7.0F, 4.0F)
                , PartPose.offsetAndRotation(-4.2F, 0.0F, 0.0F, 0.00F, 0.00F, 0.10F));
        body.addOrReplaceChild("cape",
                CubeListBuilder.create()
                        .texOffs(1, 1).addBox(-4.5F, 0.0F, 0.0F, 9.0F, 17.0F, 1.0F)
                , PartPose.offsetAndRotation(1.2F, -11.5F, 2.8F, 0.20F, -0.16F, -0.06F));
        body.addOrReplaceChild("quiver",
                CubeListBuilder.create()
                        .texOffs(79, 20).addBox(-2.0F, -5.0F, -1.5F, 4.0F, 10.0F, 3.0F)
                        .texOffs(63, 59).addBox(-1.2F, -8.0F, -0.5F, 1.0F, 3.0F, 1.0F)
                        .texOffs(37, 59).addBox(0.4F, -8.5F, 0.0F, 1.0F, 4.0F, 1.0F)
                , PartPose.offsetAndRotation(-1.6F, -7.5F, 3.6F, 0.08F, 0.00F, 0.48F));
        body.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(57, 1).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F)
                        .texOffs(1, 37).addBox(-4.5F, -8.5F, -4.5F, 9.0F, 2.0F, 9.0F)
                        .texOffs(49, 37).addBox(-3.0F, -9.2F, 1.5F, 6.0F, 4.0F, 6.0F)
                , PartPose.offsetAndRotation(0.0F, -12.4F, 0.0F, 0.04F, 0.00F, 0.00F));
        body.addOrReplaceChild("shoulder_l",
                CubeListBuilder.create()
                        .texOffs(74, 37).addBox(-2.0F, -1.5F, -3.0F, 4.0F, 4.0F, 6.0F)
                        .texOffs(30, 59).addBox(-0.5F, -3.5F, -1.0F, 1.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(5.8F, -11.2F, 0.0F, 0.00F, 0.00F, -0.22F));
        PartDefinition left_arm = body.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(35, 20).addBox(-1.5F, -1.0F, -2.0F, 4.0F, 11.0F, 4.0F)
                        .texOffs(95, 37).addBox(-2.0F, 6.0F, -2.5F, 5.0F, 4.0F, 5.0F)
                , PartPose.offsetAndRotation(5.2F, -10.5F, 0.0F, -1.15F, -0.16F, -0.06F));
        PartDefinition recurve_bow = left_arm.addOrReplaceChild("recurve_bow",
                CubeListBuilder.create()
                        .texOffs(107, 49).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 6.0F, 2.0F)
                        .texOffs(22, 1).addBox(0.6F, -0.5F, -11.0F, 1.0F, 1.0F, 16.0F)
                        .texOffs(10, 59).addBox(0.1F, -1.0F, -13.0F, 2.0F, 2.0F, 3.0F)
                        .texOffs(21, 59).addBox(0.1F, -1.5F, 3.2F, 2.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(1.8F, 9.4F, -1.0F, 1.15F, 0.00F, -0.06F));
        PartDefinition bow_limb_u = recurve_bow.addOrReplaceChild("bow_limb_u",
                CubeListBuilder.create()
                        .texOffs(60, 49).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -3.0F, 0.0F, -0.28F, 0.00F, 0.00F));
        bow_limb_u.addOrReplaceChild("bow_tip_u",
                CubeListBuilder.create()
                        .texOffs(116, 49).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -6.8F, 0.0F, -0.20F, 0.00F, 0.00F));
        PartDefinition bow_limb_d = recurve_bow.addOrReplaceChild("bow_limb_d",
                CubeListBuilder.create()
                        .texOffs(69, 49).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 7.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 3.0F, 0.0F, 0.28F, 0.00F, 0.00F));
        bow_limb_d.addOrReplaceChild("bow_tip_d",
                CubeListBuilder.create()
                        .texOffs(1, 59).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 6.8F, 0.0F, 0.20F, 0.00F, 0.00F));
        recurve_bow.addOrReplaceChild("bow_string_u",
                CubeListBuilder.create()
                        .texOffs(69, 20).addBox(-0.5F, -12.6F, -0.5F, 1.0F, 13.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 4.2F, -0.06F, 0.00F, 0.00F));
        recurve_bow.addOrReplaceChild("bow_string_d",
                CubeListBuilder.create()
                        .texOffs(74, 20).addBox(-0.5F, -0.4F, -0.5F, 1.0F, 13.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 4.2F, 0.06F, 0.00F, 0.00F));
        body.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(52, 20).addBox(-2.5F, -1.0F, -2.0F, 4.0F, 11.0F, 4.0F)
                        .texOffs(1, 49).addBox(-3.0F, 6.0F, -2.5F, 5.0F, 4.0F, 5.0F)
                , PartPose.offsetAndRotation(-5.2F, -10.5F, 0.0F, -0.78F, 0.34F, 0.08F));
        partDef.addOrReplaceChild("right_leg",
                CubeListBuilder.create()
                        .texOffs(1, 20).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                        .texOffs(22, 49).addBox(-2.2F, 8.0F, -2.4F, 4.0F, 4.0F, 5.0F)
                , PartPose.offsetAndRotation(-2.2F, 11.0F, 0.0F, 0.00F, 0.00F, 0.00F));
        partDef.addOrReplaceChild("left_leg",
                CubeListBuilder.create()
                        .texOffs(18, 20).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                        .texOffs(41, 49).addBox(-2.2F, 8.0F, -2.4F, 4.0F, 4.0F, 5.0F)
                , PartPose.offsetAndRotation(2.2F, 11.0F, 0.0F, 0.00F, 0.00F, 0.00F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(SanctumWardenEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        ModelPart body = this.root.getChild("body");
        body.y = 11.0F + Mth.sin(ageInTicks * 0.08F) * 0.25F;
        ModelPart h = body.getChild("head");
        h.yRot = Mth.clamp(netHeadYaw, -60.0F, 60.0F) * ((float) Math.PI / 180.0F);
        float pitchRad = headPitch * ((float) Math.PI / 180.0F);
        h.xRot = 0.04F + pitchRad;
        float legSw = Mth.cos(limbSwing * 0.6662F) * 0.78F * limbSwingAmount;
        this.root.getChild("right_leg").xRot = legSw;
        this.root.getChild("left_leg").xRot = -legSw;
        ModelPart al = body.getChild("left_arm");
        ModelPart ar = body.getChild("right_arm");
        ModelPart bow = al.getChild("recurve_bow");
        int ct = entity.getCastTicks();
        float draw = ct > 7 ? Mth.clamp((22.0F - ct) / 14.0F, 0.0F, 1.0F) : (ct > 0 ? (ct / 7.0F) * 0.35F : 0.0F);
        if (entity.isAggressive() || ct > 0) {
            al.xRot = -1.32F - draw * 0.14F + pitchRad * 0.65F;
            al.yRot = -0.14F;
            ar.xRot = -1.22F - draw * 0.18F + pitchRad * 0.55F;
            ar.yRot = 0.52F - draw * 0.22F;
            ar.zRot = 0.08F + draw * 0.12F;
        } else {
            al.xRot = -0.58F - legSw * 0.35F + Mth.sin(ageInTicks * 0.07F) * 0.04F;
            al.yRot = -0.12F;
            ar.xRot = -0.18F + legSw * 0.55F;
            ar.yRot = 0.10F;
            ar.zRot = 0.08F;
        }
        bow.getChild("bow_string_u").xRot = -0.06F - draw * 0.14F;
        bow.getChild("bow_string_d").xRot = 0.06F + draw * 0.14F;
        body.getChild("cape").xRot = 0.20F + Mth.sin(ageInTicks * 0.11F) * 0.09F + limbSwingAmount * 0.35F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
