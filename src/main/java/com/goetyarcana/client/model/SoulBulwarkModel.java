package com.goetyarcana.client.model;

import com.goetyarcana.GoetyArcanaMod;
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
import com.goetyarcana.entity.SoulBulwarkEntity;

/**
 * 蚀魂重卫（goetyarcana:soul_bulwark）。
 * 贴图：assets/goetyarcana/textures/entity/soul_bulwark.png (64x64)
 */
public class SoulBulwarkModel extends EntityModel<SoulBulwarkEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "soul_bulwark"), "main");

    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private final ModelPart shield;
    private final ModelPart hammer;

    public SoulBulwarkModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.head = this.body.getChild("head");
        this.rightArm = this.body.getChild("right_arm");
        this.leftArm = this.body.getChild("left_arm");
        this.shield = this.leftArm.getChild("tower_shield");
        this.hammer = this.rightArm.getChild("war_hammer");
        this.rightLeg = root.getChild("right_leg");
        this.leftLeg = root.getChild("left_leg");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition partDef = mesh.getRoot();

        // 躯干（重型黑曜板甲）
        PartDefinition body = partDef.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(16, 16)
                        .addBox(-6.0F, -14.0F, -3.5F, 12.0F, 14.0F, 7.0F, CubeDeformation.NONE),
                PartPose.offset(0.0F, 10.0F, 0.0F));

        // 头部（黑铁头盔 + 冷白一字魂瞳 + 双角）
        PartDefinition head = body.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(0, 0)
                        .addBox(-4.5F, -8.0F, -4.0F, 9.0F, 8.0F, 8.0F, CubeDeformation.NONE),
                PartPose.offset(0.0F, -14.0F, 0.0F));
        head.addOrReplaceChild("horn_left",
                CubeListBuilder.create()
                        .texOffs(0, 0)
                        .addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F),
                PartPose.offsetAndRotation(-4.5F, -7.0F, 0.0F, 0.1F, 0.0F, -0.22F));
        head.addOrReplaceChild("horn_right",
                CubeListBuilder.create()
                        .texOffs(0, 0)
                        .addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F),
                PartPose.offsetAndRotation(4.5F, -7.0F, 0.0F, 0.1F, 0.0F, 0.22F));

        // 右臂 + 魂铁重锤
        PartDefinition rightArm = body.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(40, 16)
                        .addBox(-4.0F, -2.0F, -2.5F, 4.0F, 14.0F, 5.0F),
                PartPose.offset(-6.0F, -12.0F, 0.0F));
        rightArm.addOrReplaceChild("war_hammer",
                CubeListBuilder.create()
                        .texOffs(24, 32)
                        .addBox(-2.0F, -14.0F, -4.5F, 5.0F, 6.0F, 9.0F)
                        .texOffs(26, 36)
                        .addBox(-0.5F, -10.0F, -0.5F, 2.0F, 22.0F, 2.0F),
                PartPose.offsetAndRotation(-2.0F, 10.0F, -1.5F, 0.6F, 0.0F, 0.0F));

        // 左臂 + 巨型黑曜裂魂塔盾（替后排承伤）
        PartDefinition leftArm = body.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(0, 16)
                        .addBox(0.0F, -2.0F, -2.5F, 4.0F, 14.0F, 5.0F),
                PartPose.offset(6.0F, -12.0F, 0.0F));
        leftArm.addOrReplaceChild("tower_shield",
                CubeListBuilder.create()
                        .texOffs(0, 32)
                        .addBox(-6.0F, -10.0F, -1.5F, 12.0F, 24.0F, 3.0F),
                PartPose.offsetAndRotation(2.5F, 7.0F, -4.5F, 0.0F, -0.18F, 0.0F));

        // 双腿
        partDef.addOrReplaceChild("right_leg",
                CubeListBuilder.create()
                        .texOffs(0, 16)
                        .addBox(-2.5F, 0.0F, -2.5F, 5.0F, 14.0F, 5.0F),
                PartPose.offset(-3.0F, 10.0F, 0.0F));
        partDef.addOrReplaceChild("left_leg",
                CubeListBuilder.create()
                        .texOffs(40, 16)
                        .addBox(-2.5F, 0.0F, -2.5F, 5.0F, 14.0F, 5.0F),
                PartPose.offset(3.0F, 10.0F, 0.0F));

        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(SoulBulwarkEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        this.head.yRot = netHeadYaw * ((float) Math.PI / 180.0F);
        this.head.xRot = headPitch * ((float) Math.PI / 180.0F);
        this.rightLeg.xRot = Mth.cos(limbSwing * 0.6662F) * 0.9F * limbSwingAmount;
        this.leftLeg.xRot = Mth.cos(limbSwing * 0.6662F + (float) Math.PI) * 0.9F * limbSwingAmount;
        this.rightArm.xRot = Mth.cos(limbSwing * 0.6662F + (float) Math.PI) * 0.6F * limbSwingAmount;
        // 左臂常驻微抬护盾姿态；举盾格挡时可进一步向胸前收拢
        this.leftArm.xRot = -0.35F + Mth.sin(ageInTicks * 0.06F) * 0.04F;
        this.body.y = 10.0F + Mth.sin(ageInTicks * 0.08F) * 0.35F;
        boolean broken = entity.shieldBroken();
        this.body.xRot = broken ? 0.32F : 0.0F;
        if (broken) this.leftArm.xRot = 0.3F;
        else this.rightArm.xRot -= Mth.sin(Mth.sqrt(attackTime) * Mth.PI) * 1.75F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight,
                               int packedOverlay, float red, float green, float blue, float alpha) {
        this.root.render(poseStack, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
