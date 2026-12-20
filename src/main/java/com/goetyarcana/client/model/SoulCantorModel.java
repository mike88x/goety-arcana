package com.goetyarcana.client.model;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.SoulCantorEntity;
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
 * 蚀魂咏者（goetyarcana:soul_cantor）V4「垂纱古祭司 · 提炉颂典者」原生 1.20.1 模型。
 * 贴图：soul_cantor.png + soul_cantor_glow.png (128x128，零 UV 重叠，0 撞脸凛冬霜巫)
 */
public class SoulCantorModel extends EntityModel<SoulCantorEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "soul_cantor"), "main");

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart veilBack;
    private final ModelPart veilLeft;
    private final ModelPart veilRight;
    private final ModelPart ribbonLUpper;
    private final ModelPart ribbonLLower;
    private final ModelPart ribbonRUpper;
    private final ModelPart ribbonRLower;
    private final ModelPart skirtFront;
    private final ModelPart skirtBack;
    private final ModelPart skirtLeft;
    private final ModelPart skirtRight;
    private final ModelPart spiritTail;
    private final ModelPart rightArm;
    private final ModelPart censerChain;
    private final ModelPart leftArm;
    private final ModelPart grimoire;
    private final ModelPart bookPageL;
    private final ModelPart bookPageR;

    public SoulCantorModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.head = this.body.getChild("head");
        this.veilBack = this.head.getChild("veil_back");
        this.veilLeft = this.head.getChild("veil_left");
        this.veilRight = this.head.getChild("veil_right");
        this.ribbonLUpper = this.body.getChild("ribbon_l_upper");
        this.ribbonLLower = this.ribbonLUpper.getChild("ribbon_l_lower");
        this.ribbonRUpper = this.body.getChild("ribbon_r_upper");
        this.ribbonRLower = this.ribbonRUpper.getChild("ribbon_r_lower");
        this.skirtFront = this.body.getChild("skirt_front");
        this.skirtBack = this.body.getChild("skirt_back");
        this.skirtLeft = this.body.getChild("skirt_left");
        this.skirtRight = this.body.getChild("skirt_right");
        this.spiritTail = this.body.getChild("spirit_tail");
        this.rightArm = this.body.getChild("right_arm");
        this.censerChain = this.rightArm.getChild("censer_rod").getChild("censer_chain");
        this.leftArm = this.body.getChild("left_arm");
        this.grimoire = this.leftArm.getChild("grimoire");
        this.bookPageL = this.grimoire.getChild("book_page_l");
        this.bookPageR = this.grimoire.getChild("book_page_r");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition partDef = mesh.getRoot();

        PartDefinition body = partDef.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(20, 1).addBox(-3.0F, -12.0F, -2.0F, 6.0F, 12.0F, 4.0F)
                        .texOffs(67, 33).addBox(-4.0F, -2.0F, -3.0F, 8.0F, 2.0F, 6.0F)
                , PartPose.offset(0.0F, 10.0F, 0.0F));
        body.addOrReplaceChild("shawl_left",
                CubeListBuilder.create()
                        .texOffs(96, 33).addBox(-1.0F, -1.0F, -3.0F, 4.0F, 2.0F, 6.0F)
                , PartPose.offsetAndRotation(3.5F, -11.5F, 0.0F, 0.0F, 0.0F, -0.28F));
        body.addOrReplaceChild("shawl_right",
                CubeListBuilder.create()
                        .texOffs(1, 44).addBox(-3.0F, -1.0F, -3.0F, 4.0F, 2.0F, 6.0F)
                , PartPose.offsetAndRotation(-3.5F, -11.5F, 0.0F, 0.0F, 0.0F, 0.28F));
        PartDefinition head = body.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(1, 19).addBox(-3.0F, -7.0F, -3.0F, 6.0F, 7.0F, 6.0F)
                , PartPose.offset(0.0F, -12.2F, 0.0F));
        PartDefinition mitre_base = head.addOrReplaceChild("mitre_base",
                CubeListBuilder.create()
                        .texOffs(1, 33).addBox(-3.0F, -5.0F, -2.0F, 6.0F, 5.0F, 5.0F)
                , PartPose.offsetAndRotation(0.0F, -7.0F, 0.0F, -0.06F, 0.0F, 0.0F));
        mitre_base.addOrReplaceChild("mitre_tip",
                CubeListBuilder.create()
                        .texOffs(50, 44).addBox(-2.0F, -4.0F, -1.0F, 4.0F, 4.0F, 3.0F)
                        .texOffs(47, 53).addBox(-1.0F, -6.0F, 0.0F, 2.0F, 2.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -5.0F, 0.2F, -0.1F, 0.0F, 0.0F));
        head.addOrReplaceChild("veil_back",
                CubeListBuilder.create()
                        .texOffs(1, 1).addBox(-4.0F, 0.0F, 0.0F, 8.0F, 16.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -7.2F, 2.8F, 0.2F, 0.0F, 0.0F));
        head.addOrReplaceChild("veil_left",
                CubeListBuilder.create()
                        .texOffs(67, 1).addBox(0.0F, 0.0F, -2.0F, 1.0F, 12.0F, 4.0F)
                , PartPose.offsetAndRotation(3.2F, -6.8F, 0.2F, 0.08F, 0.0F, -0.16F));
        head.addOrReplaceChild("veil_right",
                CubeListBuilder.create()
                        .texOffs(78, 1).addBox(-1.0F, 0.0F, -2.0F, 1.0F, 12.0F, 4.0F)
                , PartPose.offsetAndRotation(-3.2F, -6.8F, 0.2F, 0.08F, 0.0F, 0.16F));
        PartDefinition ribbon_l_upper = body.addOrReplaceChild("ribbon_l_upper",
                CubeListBuilder.create()
                        .texOffs(52, 19).addBox(-1.0F, 0.0F, 0.0F, 3.0F, 12.0F, 1.0F)
                , PartPose.offsetAndRotation(3.6F, -10.8F, 2.8F, 0.28F, -0.18F, -0.16F));
        ribbon_l_upper.addOrReplaceChild("ribbon_l_lower",
                CubeListBuilder.create()
                        .texOffs(61, 19).addBox(-1.0F, 0.0F, 0.0F, 3.0F, 12.0F, 1.0F)
                , PartPose.offsetAndRotation(0.5F, 11.6F, 0.0F, 0.18F, 0.0F, 0.0F));
        PartDefinition ribbon_r_upper = body.addOrReplaceChild("ribbon_r_upper",
                CubeListBuilder.create()
                        .texOffs(70, 19).addBox(-2.0F, 0.0F, 0.0F, 3.0F, 12.0F, 1.0F)
                , PartPose.offsetAndRotation(-3.6F, -10.8F, 2.8F, 0.28F, 0.18F, 0.16F));
        ribbon_r_upper.addOrReplaceChild("ribbon_r_lower",
                CubeListBuilder.create()
                        .texOffs(79, 19).addBox(-2.0F, 0.0F, 0.0F, 3.0F, 12.0F, 1.0F)
                , PartPose.offsetAndRotation(-0.5F, 11.6F, 0.0F, 0.18F, 0.0F, 0.0F));
        body.addOrReplaceChild("skirt_front",
                CubeListBuilder.create()
                        .texOffs(88, 19).addBox(-3.0F, 0.0F, -1.0F, 6.0F, 11.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -0.4F, -2.2F, -0.06F, 0.0F, 0.0F));
        body.addOrReplaceChild("skirt_back",
                CubeListBuilder.create()
                        .texOffs(89, 1).addBox(-3.0F, 0.0F, 0.0F, 6.0F, 13.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -0.4F, 2.2F, 0.16F, 0.0F, 0.0F));
        body.addOrReplaceChild("skirt_left",
                CubeListBuilder.create()
                        .texOffs(41, 1).addBox(0.0F, 0.0F, -2.0F, 1.0F, 11.0F, 5.0F)
                , PartPose.offsetAndRotation(3.2F, -0.4F, 0.0F, 0.0F, 0.0F, -0.1F));
        body.addOrReplaceChild("skirt_right",
                CubeListBuilder.create()
                        .texOffs(54, 1).addBox(-1.0F, 0.0F, -2.0F, 1.0F, 11.0F, 5.0F)
                , PartPose.offsetAndRotation(-3.2F, -0.4F, 0.0F, 0.0F, 0.0F, 0.1F));
        body.addOrReplaceChild("spirit_tail",
                CubeListBuilder.create()
                        .texOffs(65, 44).addBox(-2.0F, 0.0F, -1.0F, 4.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 10.2F, 1.2F, 0.35F, 0.0F, 0.0F));
        PartDefinition right_arm = body.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(26, 19).addBox(-2.0F, -1.0F, -2.0F, 3.0F, 10.0F, 3.0F)
                        .texOffs(24, 33).addBox(-3.0F, 5.0F, -2.0F, 4.0F, 5.0F, 5.0F)
                , PartPose.offsetAndRotation(-4.2F, -10.6F, 0.0F, -0.52F, 0.0F, 0.08F));
        PartDefinition censer_rod = right_arm.addOrReplaceChild("censer_rod",
                CubeListBuilder.create()
                        .texOffs(103, 19).addBox(-1.0F, -1.0F, -8.0F, 1.0F, 1.0F, 10.0F)
                        .texOffs(54, 53).addBox(-1.0F, -2.0F, -9.0F, 1.0F, 2.0F, 1.0F)
                , PartPose.offsetAndRotation(-1.2F, 8.5F, -1.5F, 0.52F, 0.18F, 0.0F));
        PartDefinition censer_chain = censer_rod.addOrReplaceChild("censer_chain",
                CubeListBuilder.create()
                        .texOffs(62, 33).addBox(-1.0F, 0.0F, -1.0F, 1.0F, 8.0F, 1.0F)
                , PartPose.offset(-0.5F, 0.0F, -8.5F));
        censer_chain.addOrReplaceChild("censer_bowl",
                CubeListBuilder.create()
                        .texOffs(29, 44).addBox(-2.0F, 3.0F, -2.0F, 5.0F, 2.0F, 5.0F)
                        .texOffs(27, 53).addBox(-2.0F, 0.0F, -2.0F, 1.0F, 3.0F, 1.0F)
                        .texOffs(32, 53).addBox(2.0F, 0.0F, -2.0F, 1.0F, 3.0F, 1.0F)
                        .texOffs(37, 53).addBox(-2.0F, 0.0F, 2.0F, 1.0F, 3.0F, 1.0F)
                        .texOffs(42, 53).addBox(2.0F, 0.0F, 2.0F, 1.0F, 3.0F, 1.0F)
                        .texOffs(1, 53).addBox(-1.0F, 1.0F, -1.0F, 3.0F, 2.0F, 3.0F)
                        .texOffs(100, 44).addBox(-2.0F, -1.0F, -2.0F, 5.0F, 1.0F, 5.0F)
                        .texOffs(14, 53).addBox(-1.0F, -2.0F, -1.0F, 3.0F, 1.0F, 3.0F)
                , PartPose.offset(-0.5F, 8.0F, -0.5F));
        PartDefinition left_arm = body.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(39, 19).addBox(-1.0F, -1.0F, -2.0F, 3.0F, 10.0F, 3.0F)
                        .texOffs(43, 33).addBox(-1.0F, 5.0F, -2.0F, 4.0F, 5.0F, 5.0F)
                , PartPose.offsetAndRotation(4.2F, -10.6F, 0.0F, -0.62F, 0.0F, -0.1F));
        PartDefinition grimoire = left_arm.addOrReplaceChild("grimoire",
                CubeListBuilder.create()
                        .texOffs(22, 44).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 7.0F, 1.0F)
                , PartPose.offsetAndRotation(2.2F, 4.6F, -6.8F, 1.22F, 0.18F, 0.0F));
        grimoire.addOrReplaceChild("book_page_l",
                CubeListBuilder.create()
                        .texOffs(78, 44).addBox(-4.0F, -3.0F, -1.0F, 4.0F, 6.0F, 1.0F)
                , PartPose.offsetAndRotation(-1.0F, 0.0F, 0.0F, 0.0F, -0.42F, 0.0F));
        grimoire.addOrReplaceChild("book_page_r",
                CubeListBuilder.create()
                        .texOffs(89, 44).addBox(0.0F, -3.0F, -1.0F, 4.0F, 6.0F, 1.0F)
                , PartPose.offsetAndRotation(1.0F, 0.0F, 0.0F, 0.0F, 0.42F, 0.0F));

        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(SoulCantorEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        this.head.yRot = netHeadYaw * ((float) Math.PI / 180.0F);
        this.head.xRot = headPitch * ((float) Math.PI / 180.0F);
        boolean chanting = entity.isChanting();

        float hover = Mth.sin(ageInTicks * 0.1F) * 0.9F + (chanting ? -1.1F : 0.0F);
        this.body.y = 10.0F + hover;

        // 垂纱头巾轻盈后飘
        float sway = Mth.sin(ageInTicks * 0.11F) * 0.07F + limbSwingAmount * 0.22F;
        this.veilBack.xRot = 0.20F + sway + (chanting ? 0.18F : 0.0F);
        this.veilLeft.zRot = -0.16F - sway * 0.5F;
        this.veilRight.zRot = 0.16F + sway * 0.5F;

        // 双肩祭司经幡长飘带：波浪拂动，吟唱时后扬
        float ribWave = Mth.sin(ageInTicks * 0.13F);
        float ribLift = chanting ? 0.34F : 0.0F;
        this.ribbonLUpper.xRot = 0.28F + ribLift + ribWave * 0.09F + limbSwingAmount * 0.28F;
        this.ribbonLLower.xRot = 0.18F + Mth.cos(ageInTicks * 0.13F) * 0.14F;
        this.ribbonRUpper.xRot = 0.28F + ribLift - ribWave * 0.09F + limbSwingAmount * 0.28F;
        this.ribbonRLower.xRot = 0.18F + Mth.sin(ageInTicks * 0.13F + 1.0F) * 0.14F;

        // 收尖幽灵长裙摆与尾雾轻摆
        this.skirtFront.xRot = -0.06F + sway * 0.35F;
        this.skirtBack.xRot = 0.16F + sway;
        this.skirtLeft.zRot = -0.10F - sway * 0.45F;
        this.skirtRight.zRot = 0.10F + sway * 0.45F;
        this.spiritTail.xRot = 0.35F + Mth.sin(ageInTicks * 0.14F) * 0.16F;

        // 右手魂火香炉：平时柔和钟摆晃动，吟唱时高举大幅摆动
        if (chanting) {
            this.rightArm.xRot = -1.18F + Mth.sin(ageInTicks * 0.16F) * 0.08F;
            this.censerChain.xRot = 0.45F + Mth.sin(ageInTicks * 0.24F) * 0.28F;
            this.censerChain.zRot = Mth.cos(ageInTicks * 0.20F) * 0.22F;
            // 左手颂魂圣典上浮并扇动书页
            this.leftArm.xRot = -1.05F + Mth.cos(ageInTicks * 0.15F) * 0.06F;
            this.grimoire.y = 3.0F + Mth.sin(ageInTicks * 0.22F) * 0.65F;
            float flap = 0.22F + Mth.sin(ageInTicks * 0.26F) * 0.18F;
            this.bookPageL.yRot = -flap;
            this.bookPageR.yRot = flap;
        } else {
            this.rightArm.xRot = -0.52F + Mth.sin(ageInTicks * 0.08F) * 0.06F;
            this.censerChain.xRot = 0.06F + Mth.sin(ageInTicks * 0.12F) * 0.12F;
            this.censerChain.zRot = Mth.cos(ageInTicks * 0.10F) * 0.08F;
            this.leftArm.xRot = -0.62F + Mth.cos(ageInTicks * 0.08F) * 0.06F;
            this.grimoire.y = 4.6F + Mth.sin(ageInTicks * 0.12F) * 0.35F;
            float flap = 0.42F + Mth.sin(ageInTicks * 0.10F) * 0.06F;
            this.bookPageL.yRot = -flap;
            this.bookPageR.yRot = flap;
        }
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight,
                               int packedOverlay, float red, float green, float blue, float alpha) {
        this.root.render(poseStack, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
