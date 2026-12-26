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
                        .texOffs(1, 71).addBox(-4.5F, -11.0F, -2.5F, 9.0F, 3.0F, 1.0F)
                        .texOffs(10, 61).addBox(-4.5F, -1.5F, -2.5F, 9.0F, 3.0F, 5.0F)
                , PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, 0.04F, 0.00F, 0.00F));
        body.addOrReplaceChild("coat_b",
                CubeListBuilder.create()
                        .texOffs(1, 37).addBox(-4.0F, 0.0F, -0.5F, 8.0F, 11.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 2.2F, 0.18F, 0.00F, 0.00F));
        body.addOrReplaceChild("coat_l",
                CubeListBuilder.create()
                        .texOffs(108, 20).addBox(-0.5F, 0.0F, -2.0F, 1.0F, 9.0F, 4.0F)
                , PartPose.offsetAndRotation(4.2F, 0.0F, 0.0F, 0.00F, 0.00F, -0.14F));
        body.addOrReplaceChild("coat_r",
                CubeListBuilder.create()
                        .texOffs(57, 37).addBox(-0.5F, 0.0F, -2.0F, 1.0F, 7.0F, 4.0F)
                , PartPose.offsetAndRotation(-4.2F, 0.0F, 0.0F, 0.00F, 0.00F, 0.10F));
        body.addOrReplaceChild("cape",
                CubeListBuilder.create()
                        .texOffs(1, 1).addBox(-4.5F, 0.0F, 0.0F, 9.0F, 17.0F, 1.0F)
                , PartPose.offsetAndRotation(1.2F, -11.5F, 2.8F, 0.20F, -0.16F, -0.06F));
        body.addOrReplaceChild("quiver",
                CubeListBuilder.create()
                        .texOffs(93, 20).addBox(-2.0F, -5.0F, -1.5F, 4.0F, 10.0F, 3.0F)
                        .texOffs(22, 71).addBox(-1.2F, -8.0F, -0.5F, 1.0F, 3.0F, 1.0F)
                        .texOffs(113, 61).addBox(0.4F, -8.5F, 0.0F, 1.0F, 4.0F, 1.0F)
                , PartPose.offsetAndRotation(-1.6F, -7.5F, 3.6F, 0.08F, 0.00F, 0.48F));
        body.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(57, 1).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F)
                        .texOffs(20, 37).addBox(-4.5F, -8.5F, -4.5F, 9.0F, 2.0F, 9.0F)
                        .texOffs(68, 37).addBox(-3.0F, -9.2F, 1.5F, 6.0F, 4.0F, 6.0F)
                , PartPose.offsetAndRotation(0.0F, -12.4F, 0.0F, 0.04F, 0.00F, 0.00F));
        body.addOrReplaceChild("shoulder_l",
                CubeListBuilder.create()
                        .texOffs(93, 37).addBox(-2.0F, -1.5F, -3.0F, 4.0F, 4.0F, 6.0F)
                        .texOffs(106, 61).addBox(-0.5F, -3.5F, -1.0F, 1.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(5.8F, -11.2F, 0.0F, 0.00F, 0.00F, -0.22F));
        PartDefinition left_arm = body.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(66, 20).addBox(-1.5F, -1.0F, -2.0F, 4.0F, 11.0F, 4.0F)
                        .texOffs(18, 50).addBox(-2.0F, 6.0F, -2.5F, 5.0F, 4.0F, 5.0F)
                , PartPose.offsetAndRotation(5.2F, -10.5F, 0.0F, -1.28F, 0.22F, -0.04F));
        PartDefinition recurve_bow = left_arm.addOrReplaceChild("recurve_bow",
                CubeListBuilder.create()
                        .texOffs(39, 61).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 6.0F, 2.0F)
                , PartPose.offsetAndRotation(1.2F, 9.2F, -0.8F, 1.28F, 0.00F, -0.06F));
        recurve_bow.addOrReplaceChild("nocked_arrow",
                CubeListBuilder.create()
                        .texOffs(22, 1).addBox(0.6F, -0.5F, -11.0F, 1.0F, 1.0F, 16.0F)
                        .texOffs(66, 61).addBox(0.1F, -1.0F, -13.0F, 2.0F, 2.0F, 3.0F)
                        .texOffs(88, 61).addBox(0.1F, -1.5F, 3.2F, 2.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.00F, 0.00F, 0.00F));
        PartDefinition bow_limb_u = recurve_bow.addOrReplaceChild("bow_limb_u",
                CubeListBuilder.create()
                        .texOffs(115, 50).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -3.0F, 0.0F, -0.28F, 0.00F, 0.00F));
        bow_limb_u.addOrReplaceChild("bow_tip_u",
                CubeListBuilder.create()
                        .texOffs(48, 61).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -6.8F, 0.0F, -0.20F, 0.00F, 0.00F));
        PartDefinition bow_limb_d = recurve_bow.addOrReplaceChild("bow_limb_d",
                CubeListBuilder.create()
                        .texOffs(1, 61).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 7.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 3.0F, 0.0F, 0.28F, 0.00F, 0.00F));
        bow_limb_d.addOrReplaceChild("bow_tip_d",
                CubeListBuilder.create()
                        .texOffs(57, 61).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 6.8F, 0.0F, 0.20F, 0.00F, 0.00F));
        recurve_bow.addOrReplaceChild("bow_string_u",
                CubeListBuilder.create()
                        .texOffs(83, 20).addBox(-0.5F, -12.6F, -0.5F, 1.0F, 13.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 4.2F, 0.04F, 0.00F, 0.00F));
        recurve_bow.addOrReplaceChild("bow_string_d",
                CubeListBuilder.create()
                        .texOffs(88, 20).addBox(-0.5F, -0.4F, -0.5F, 1.0F, 13.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 4.2F, -0.04F, 0.00F, 0.00F));
        PartDefinition right_arm = body.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(1, 50).addBox(-2.5F, -1.0F, -2.0F, 4.0F, 6.0F, 4.0F)
                , PartPose.offsetAndRotation(-5.2F, -10.5F, 0.0F, -0.22F, -0.10F, 0.06F));
        PartDefinition right_forearm = right_arm.addOrReplaceChild("right_forearm",
                CubeListBuilder.create()
                        .texOffs(98, 50).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 5.0F, 4.0F)
                        .texOffs(39, 50).addBox(-2.5F, 1.0F, -2.5F, 5.0F, 4.0F, 5.0F)
                , PartPose.offsetAndRotation(-0.5F, 5.0F, 0.0F, -0.20F, 0.00F, 0.00F));
        right_forearm.addOrReplaceChild("hand_arrow",
                CubeListBuilder.create()
                        .texOffs(35, 20).addBox(-0.5F, -0.5F, -9.0F, 1.0F, 1.0F, 14.0F)
                        .texOffs(77, 61).addBox(-1.0F, -1.0F, -11.0F, 2.0F, 2.0F, 3.0F)
                        .texOffs(97, 61).addBox(-1.0F, -1.5F, 3.2F, 2.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 4.2F, -0.5F, 0.00F, 0.00F, 0.00F));
        partDef.addOrReplaceChild("right_leg",
                CubeListBuilder.create()
                        .texOffs(1, 20).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                        .texOffs(60, 50).addBox(-2.2F, 8.0F, -2.4F, 4.0F, 4.0F, 5.0F)
                , PartPose.offsetAndRotation(-2.2F, 11.0F, 0.0F, 0.00F, 0.00F, 0.00F));
        partDef.addOrReplaceChild("left_leg",
                CubeListBuilder.create()
                        .texOffs(18, 20).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                        .texOffs(79, 50).addBox(-2.2F, 8.0F, -2.4F, 4.0F, 4.0F, 5.0F)
                , PartPose.offsetAndRotation(2.2F, 11.0F, 0.0F, 0.00F, 0.00F, 0.00F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(SanctumWardenEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        ModelPart body = this.root.getChild("body");
        ModelPart h = body.getChild("head");
        ModelPart al = body.getChild("left_arm");
        ModelPart ar = body.getChild("right_arm");
        ModelPart forearmR = ar.getChild("right_forearm");
        ModelPart handArrow = forearmR.getChild("hand_arrow");
        ModelPart bow = al.getChild("recurve_bow");
        ModelPart arrow = bow.getChild("nocked_arrow");
        ModelPart limbU = bow.getChild("bow_limb_u");
        ModelPart limbD = bow.getChild("bow_limb_d");
        ModelPart strU = bow.getChild("bow_string_u");
        ModelPart strD = bow.getChild("bow_string_d");

        float headYawRad = Mth.clamp(netHeadYaw, -75.0F, 75.0F) * ((float) Math.PI / 180.0F);
        float pitchRad = headPitch * ((float) Math.PI / 180.0F);
        float legSw = Mth.cos(limbSwing * 0.6662F) * 0.78F * limbSwingAmount;

        // 铁律：共用模型实例每帧显式复位全部受控通道（仅 ct > 0 播放四段式射箭，待机斜下持弓）
        body.y = 11.0F + Mth.sin(ageInTicks * 0.08F) * 0.25F;
        body.xRot = 0.04F;
        body.yRot = 0.0F;
        h.xRot = 0.04F + pitchRad;
        h.yRot = headYawRad;
        this.root.getChild("right_leg").xRot = legSw;
        this.root.getChild("left_leg").xRot = -legSw;
        al.xRot = -0.58F - legSw * 0.35F + Mth.sin(ageInTicks * 0.07F) * 0.04F;
        al.yRot = 0.12F;
        al.zRot = -0.04F;
        bow.xRot = 1.28F;
        ar.y = -10.5F;
        ar.z = 0.0F;
        ar.xRot = -0.22F + legSw * 0.55F;
        ar.yRot = -0.10F;
        ar.zRot = 0.06F;
        forearmR.xRot = -0.20F;
        forearmR.yRot = 0.0F;
        limbU.xRot = -0.28F;
        limbD.xRot = 0.28F;
        strU.z = 4.2F;
        strD.z = 4.2F;
        strU.xRot = 0.04F;
        strD.xRot = -0.04F;
        arrow.visible = false;
        arrow.z = 0.0F;
        handArrow.visible = false;

        int ct = entity.getCastTicks();
        if (ct > 26) {
            // 第一段 (34 -> 26)：右手高举越肩探向背后箭袋抽箭
            float p = Mth.clamp((34.0F - ct) / 8.0F, 0.0F, 1.0F);
            float twist = 0.14F * p;
            body.yRot = headYawRad + twist;
            h.yRot = -twist;
            al.xRot = Mth.lerp(p, -0.58F, -1.12F);
            al.yRot = Mth.lerp(p, 0.12F, -0.12F);
            ar.xRot = Mth.lerp(p, -0.22F, -2.95F);
            ar.yRot = Mth.lerp(p, -0.10F, -0.06F);
            ar.zRot = Mth.lerp(p, 0.06F, 0.18F);
            forearmR.xRot = Mth.lerp(p, -0.20F, -0.78F);
            handArrow.visible = ct <= 30;
        } else if (ct > 20) {
            // 第二段 (26 -> 20)：侧身举弓瞄准（左肩 +X 向前 -> body.yRot 为正！），右手带箭搭弦
            float p = Mth.clamp((26.0F - ct) / 6.0F, 0.0F, 1.0F);
            float twist = Mth.lerp(p, 0.14F, 0.42F);
            body.yRot = headYawRad + twist;
            h.yRot = -twist;
            al.xRot = Mth.lerp(p, -1.12F, -1.48F) + pitchRad * 0.7F;
            al.yRot = Mth.lerp(p, -0.12F, -0.40F);
            bow.xRot = Mth.lerp(p, 1.28F, 1.48F);
            ar.xRot = Mth.lerp(p, -2.95F, -1.36F);
            ar.yRot = Mth.lerp(p, -0.06F, -0.62F);
            ar.zRot = Mth.lerp(p, 0.18F, 0.10F);
            forearmR.xRot = Mth.lerp(p, -0.78F, -0.25F);
            handArrow.visible = ct > 21;
            arrow.visible = ct <= 21;
        } else if (ct > 8) {
            // 第三段 (20 -> 8)：满月开弓，弓臂受压反曲、弓弦 V 字猛拉 6.2px、右肘折肘后拉
            float draw = Mth.clamp((20.0F - ct) / 12.0F, 0.0F, 1.0F);
            float pull = draw * 6.2F;
            float twist = Mth.lerp(draw, 0.42F, 0.56F);
            body.yRot = headYawRad + twist;
            h.yRot = -twist;
            al.xRot = -1.48F + pitchRad * 0.7F;
            al.yRot = Mth.lerp(draw, -0.40F, -0.52F);
            bow.xRot = 1.48F;
            ar.xRot = Mth.lerp(draw, -1.36F, -1.32F) + pitchRad * 0.45F;
            ar.yRot = Mth.lerp(draw, -0.62F, -0.22F);
            ar.zRot = Mth.lerp(draw, 0.10F, 0.34F);
            forearmR.xRot = Mth.lerp(draw, -0.25F, -1.38F);
            forearmR.yRot = Mth.lerp(draw, 0.0F, -0.34F);
            limbU.xRot = -0.28F - draw * 0.26F;
            limbD.xRot = 0.28F + draw * 0.26F;
            strU.z = 4.2F + pull;
            strD.z = 4.2F + pull;
            strU.xRot = 0.04F + draw * 0.34F;
            strD.xRot = -0.04F - draw * 0.34F;
            arrow.visible = true;
            arrow.z = pull;
        } else if (ct > 0) {
            // 第四段 (8 -> 1)：撒放甩手、左弓上扬后坐、箭矢消失、弓弦回弹震颤
            float recoil = ct / 8.0F;
            float twang = Mth.sin(ct * 2.8F) * 0.11F * recoil;
            float twist = 0.48F;
            body.yRot = headYawRad + twist;
            h.yRot = -twist;
            al.xRot = -1.48F + pitchRad * 0.7F - recoil * 0.22F;
            al.yRot = -0.46F;
            bow.xRot = 1.48F + recoil * 0.22F;
            ar.xRot = Mth.lerp(1.0F - recoil, -1.08F, -0.78F);
            ar.yRot = 0.48F;
            ar.zRot = 0.72F;
            forearmR.xRot = -0.32F;
            strU.z = 4.2F;
            strD.z = 4.2F;
            strU.xRot = 0.04F + twang;
            strD.xRot = -0.04F - twang;
            arrow.visible = false;
            handArrow.visible = false;
        }
        body.getChild("cape").xRot = 0.20F + Mth.sin(ageInTicks * 0.11F) * 0.09F + limbSwingAmount * 0.35F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
