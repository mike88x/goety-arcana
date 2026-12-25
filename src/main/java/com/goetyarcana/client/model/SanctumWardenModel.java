package com.goetyarcana.client.model;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.SanctumWardenEntity;
import com.goetyarcana.entity.SanctumWardenEntity.WardenClass;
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
 * 苍月圣殿四职守卫同源 Box-UV 模型（64x64），按职业自动切换 4 套 3D 武器部件可见性。
 */
public class SanctumWardenModel extends EntityModel<SanctumWardenEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "sanctum_warden"), "main");

    private final ModelPart root;
    private final ModelPart head, body, cape, rightArm, leftArm, rightLeg, leftLeg;
    private final ModelPart wSword, wShield, mStaff, mTome, sStaff, sOrb, rBow, rQuiver;

    public SanctumWardenModel(ModelPart root) {
        this.root = root;
        this.head = root.getChild("head");
        this.body = root.getChild("body");
        this.cape = root.getChild("cape");
        this.rightArm = root.getChild("right_arm");
        this.leftArm = root.getChild("left_arm");
        this.rightLeg = root.getChild("right_leg");
        this.leftLeg = root.getChild("left_leg");
        this.wSword = root.getChild("warrior_greatsword");
        this.wShield = root.getChild("warrior_buckler");
        this.mStaff = root.getChild("mage_staff");
        this.mTome = root.getChild("mage_tome");
        this.sStaff = root.getChild("summoner_censer_staff");
        this.sOrb = root.getChild("summoner_wisp_orb");
        this.rBow = root.getChild("ranger_longbow");
        this.rQuiver = root.getChild("ranger_quiver");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition partDef = mesh.getRoot();
        partDef.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.00F, 0.00F, 0.00F));
        partDef.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(0, 17).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.00F, 0.00F, 0.00F));
        partDef.addOrReplaceChild("cape",
                CubeListBuilder.create()
                        .texOffs(25, 17).addBox(-4.0F, 0.0F, 0.0F, 8.0F, 14.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.5F, 2.2F, 0.16F, 0.00F, 0.00F));
        partDef.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(33, 0).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                , PartPose.offsetAndRotation(-5.0F, 2.0F, 0.0F, -0.15F, 0.00F, 0.08F));
        partDef.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(33, 0).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                , PartPose.offsetAndRotation(5.0F, 2.0F, 0.0F, 0.10F, 0.00F, -0.08F));
        partDef.addOrReplaceChild("right_leg",
                CubeListBuilder.create()
                        .texOffs(0, 34).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                , PartPose.offsetAndRotation(-2.0F, 12.0F, 0.0F, 0.00F, 0.00F, 0.00F));
        partDef.addOrReplaceChild("left_leg",
                CubeListBuilder.create()
                        .texOffs(0, 34).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                , PartPose.offsetAndRotation(2.0F, 12.0F, 0.0F, 0.00F, 0.00F, 0.00F));
        partDef.addOrReplaceChild("pauldron_r",
                CubeListBuilder.create()
                        .texOffs(44, 17).addBox(-3.0F, -2.0F, -3.0F, 4.0F, 4.0F, 6.0F)
                , PartPose.offsetAndRotation(-5.5F, 0.5F, 0.0F, 0.00F, 0.00F, -0.18F));
        partDef.addOrReplaceChild("pauldron_l",
                CubeListBuilder.create()
                        .texOffs(44, 17).addBox(-1.0F, -2.0F, -3.0F, 4.0F, 4.0F, 6.0F)
                , PartPose.offsetAndRotation(5.5F, 0.5F, 0.0F, 0.00F, 0.00F, 0.18F));
        partDef.addOrReplaceChild("warrior_greatsword",
                CubeListBuilder.create()
                        .texOffs(18, 34).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                        .texOffs(18, 41).addBox(-3.0F, -3.0F, -1.0F, 6.0F, 1.0F, 2.0F)
                        .texOffs(18, 45).addBox(-1.0F, -17.0F, -1.0F, 2.0F, 14.0F, 1.0F)
                , PartPose.offsetAndRotation(-6.0F, 9.0F, -2.0F, -0.85F, 0.00F, 0.05F));
        partDef.addOrReplaceChild("warrior_buckler",
                CubeListBuilder.create()
                        .texOffs(28, 34).addBox(-3.0F, -4.0F, -1.0F, 6.0F, 8.0F, 1.0F)
                , PartPose.offsetAndRotation(7.5F, 7.5F, -2.5F, -0.15F, 0.35F, 0.00F));
        partDef.addOrReplaceChild("mage_staff",
                CubeListBuilder.create()
                        .texOffs(50, 0).addBox(-1.0F, -14.0F, -1.0F, 2.0F, 22.0F, 1.0F)
                        .texOffs(28, 45).addBox(-2.0F, -18.0F, -2.0F, 4.0F, 4.0F, 3.0F)
                , PartPose.offsetAndRotation(-6.5F, 8.5F, -2.0F, -0.45F, 0.00F, 0.00F));
        partDef.addOrReplaceChild("mage_tome",
                CubeListBuilder.create()
                        .texOffs(43, 45).addBox(-3.0F, -2.0F, -1.0F, 6.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(8.5F, 4.0F, -3.5F, 0.35F, -0.45F, 0.20F));
        partDef.addOrReplaceChild("summoner_censer_staff",
                CubeListBuilder.create()
                        .texOffs(50, 0).addBox(-1.0F, -12.0F, -1.0F, 2.0F, 20.0F, 1.0F)
                        .texOffs(28, 45).addBox(-2.0F, -16.0F, -2.0F, 4.0F, 4.0F, 4.0F)
                , PartPose.offsetAndRotation(-6.5F, 8.0F, -2.0F, -0.35F, 0.00F, 0.00F));
        partDef.addOrReplaceChild("summoner_wisp_orb",
                CubeListBuilder.create()
                        .texOffs(43, 52).addBox(-2.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F)
                , PartPose.offsetAndRotation(9.0F, 1.5F, -2.0F, 0.25F, 0.55F, 0.15F));
        partDef.addOrReplaceChild("ranger_longbow",
                CubeListBuilder.create()
                        .texOffs(50, 0).addBox(-1.0F, -9.0F, -1.0F, 2.0F, 18.0F, 1.0F)
                        .texOffs(28, 34).addBox(-1.0F, -10.0F, -2.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(28, 34).addBox(-1.0F, 8.0F, -2.0F, 2.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(6.5F, 7.5F, -3.5F, -0.35F, 0.12F, 0.00F));
        partDef.addOrReplaceChild("ranger_quiver",
                CubeListBuilder.create()
                        .texOffs(18, 34).addBox(-2.0F, -5.0F, -1.0F, 4.0F, 10.0F, 2.0F)
                , PartPose.offsetAndRotation(2.0F, 4.5F, 3.2F, 0.00F, 0.00F, -0.48F));
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(SanctumWardenEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        this.head.yRot = netHeadYaw * ((float) Math.PI / 180.0F);
        this.head.xRot = headPitch * ((float) Math.PI / 180.0F);
        this.rightLeg.xRot = Mth.cos(limbSwing * 0.6662F) * 0.9F * limbSwingAmount;
        this.leftLeg.xRot = Mth.cos(limbSwing * 0.6662F + (float) Math.PI) * 0.9F * limbSwingAmount;
        this.rightArm.xRot = Mth.cos(limbSwing * 0.6662F + (float) Math.PI) * 0.7F * limbSwingAmount - 0.15F;
        this.leftArm.xRot = Mth.cos(limbSwing * 0.6662F) * 0.6F * limbSwingAmount + 0.08F;
        this.cape.xRot = 0.16F + Mth.sin(ageInTicks * 0.08F) * 0.06F + limbSwingAmount * 0.35F;

        if (entity.getCastTicks() > 0) {
            this.rightArm.xRot -= 0.75F;
        }

        WardenClass role = entity.getWardenClass();
        this.wSword.visible = role == WardenClass.WARRIOR;
        this.wShield.visible = role == WardenClass.WARRIOR;
        this.mStaff.visible = role == WardenClass.MAGE;
        this.mTome.visible = role == WardenClass.MAGE;
        this.sStaff.visible = role == WardenClass.SUMMONER;
        this.sOrb.visible = role == WardenClass.SUMMONER;
        this.rBow.visible = role == WardenClass.RANGER;
        this.rQuiver.visible = role == WardenClass.RANGER;

        this.mTome.y = 4.0F + Mth.sin(ageInTicks * 0.12F) * 1.1F;
        this.sOrb.y = 1.5F + Mth.sin(ageInTicks * 0.14F + 1.4F) * 1.3F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
