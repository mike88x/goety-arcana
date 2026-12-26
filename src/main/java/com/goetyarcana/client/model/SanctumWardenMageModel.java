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
        ModelPart h = body.getChild("head");
        ModelPart hatMid = h.getChild("hat_mid");
        ModelPart hatTip = hatMid.getChild("hat_tip");
        ModelPart ar = body.getChild("right_arm");
        ModelPart staff = ar.getChild("astral_staff");
        ModelPart al = body.getChild("left_arm");
        ModelPart tome = al.getChild("grimoire");
        ModelPart cape = body.getChild("cape");

        // 铁律：每帧复位所有受控骨骼通道
        body.y = 10.5F + Mth.sin(ageInTicks * 0.08F) * 0.65F;
        body.xRot = 0.0F;
        body.yRot = 0.0F;
        h.yRot = Mth.clamp(netHeadYaw, -60.0F, 60.0F) * ((float) Math.PI / 180.0F);
        h.xRot = headPitch * ((float) Math.PI / 180.0F);
        hatMid.xRot = -0.16F + Mth.sin(ageInTicks * 0.08F) * 0.03F;
        hatTip.xRot = -0.44F + Mth.sin(ageInTicks * 0.08F + 1.0F) * 0.05F;
        ar.xRot = -0.42F + Mth.sin(ageInTicks * 0.09F) * 0.05F;
        ar.yRot = 0.0F;
        ar.zRot = 0.16F;
        staff.xRot = 0.52F;
        staff.yRot = 0.0F;
        staff.zRot = -0.28F;
        al.xRot = -0.46F;
        al.yRot = -0.14F;
        al.zRot = -0.12F;
        tome.y = 8.4F + Mth.sin(ageInTicks * 0.11F) * 0.55F;
        tome.xRot = 0.62F;
        tome.yRot = -0.24F + Mth.sin(ageInTicks * 0.06F) * 0.18F;
        float pageFlutter = 0.24F + Mth.sin(ageInTicks * 0.22F) * 0.04F;
        cape.xRot = 0.16F + Mth.sin(ageInTicks * 0.09F) * 0.08F + limbSwingAmount * 0.30F;

        int ct = entity.getCastTicks();
        if (ct > 0) {
            if (ct >= 16) {
                // 第一段 (26 -> 16)：腾空蓄能、法杖笔直高举擎天（净 rx ≈ 0，零穿胸/零穿魔典）、魔典高速翻页
                float p = Mth.clamp((26.0F - ct) / 10.0F, 0.0F, 1.0F);
                body.y = 10.5F - p * 2.1F + Mth.sin(ageInTicks * 0.25F) * 0.30F;
                body.xRot = -0.12F * p;
                ar.xRot = Mth.lerp(p, -0.42F, -1.75F);
                ar.yRot = Mth.lerp(p, 0.0F, 0.18F);
                ar.zRot = Mth.lerp(p, 0.16F, 0.16F);
                staff.xRot = Mth.lerp(p, 0.52F, 1.75F);
                staff.zRot = Mth.lerp(p, -0.28F, -0.16F);
                al.xRot = Mth.lerp(p, -0.46F, -1.24F);
                al.yRot = Mth.lerp(p, -0.14F, 0.24F);
                tome.y = 8.4F - p * 0.7F;
                pageFlutter = 0.46F + Mth.sin(ageInTicks * 0.85F) * 0.22F;
                hatTip.xRot = -0.44F + 0.12F * p;
            } else if (ct >= 11) {
                // 第二段 (16 -> 11)：迅猛压杖前指，于 ct == 11 到位瞬间同步发射法术
                float p = Mth.clamp((16.0F - ct) / 5.0F, 0.0F, 1.0F);
                body.y = 8.4F;
                body.xRot = Mth.lerp(p, -0.12F, 0.18F);
                ar.xRot = Mth.lerp(p, -1.75F, -1.42F);
                ar.yRot = Mth.lerp(p, 0.18F, 0.08F);
                ar.zRot = Mth.lerp(p, 0.16F, 0.18F);
                staff.xRot = Mth.lerp(p, 1.75F, 2.54F);
                staff.zRot = -0.14F;
                al.xRot = -1.24F;
                al.yRot = 0.24F;
                tome.y = 7.7F;
                tome.xRot = 0.55F;
                pageFlutter = 0.56F + Mth.sin(ageInTicks * 0.65F) * 0.10F;
                cape.xRot = 0.42F;
            } else if (ct >= 6) {
                // 第三段 (11 -> 6)：保持前指余势定格
                body.y = 8.4F;
                body.xRot = 0.18F;
                ar.xRot = -1.42F;
                ar.yRot = 0.08F;
                ar.zRot = 0.18F;
                staff.xRot = 2.54F;
                staff.zRot = -0.14F;
                al.xRot = -1.24F;
                al.yRot = 0.24F;
                tome.y = 7.7F;
                tome.xRot = 0.55F;
                pageFlutter = 0.56F + Mth.sin(ageInTicks * 0.65F) * 0.10F;
                cape.xRot = 0.42F;
            } else {
                // 第四段 (6 -> 1)：平滑收势归位
                float p = Mth.clamp((6.0F - ct) / 5.0F, 0.0F, 1.0F);
                body.y = Mth.lerp(p, 8.4F, 10.5F);
                body.xRot = Mth.lerp(p, 0.18F, 0.0F);
                ar.xRot = Mth.lerp(p, -1.42F, -0.42F);
                ar.yRot = Mth.lerp(p, 0.08F, 0.0F);
                ar.zRot = Mth.lerp(p, 0.18F, 0.16F);
                staff.xRot = Mth.lerp(p, 2.54F, 0.52F);
                staff.zRot = Mth.lerp(p, -0.14F, -0.28F);
                al.xRot = Mth.lerp(p, -1.24F, -0.46F);
                al.yRot = Mth.lerp(p, 0.24F, -0.14F);
                tome.y = Mth.lerp(p, 7.7F, 8.4F);
                tome.xRot = Mth.lerp(p, 0.55F, 0.62F);
                pageFlutter = Mth.lerp(p, 0.56F, 0.24F);
            }
        }
        tome.getChild("page_l").zRot = pageFlutter;
        tome.getChild("page_r").zRot = -pageFlutter;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
