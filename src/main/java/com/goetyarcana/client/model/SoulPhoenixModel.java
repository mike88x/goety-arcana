package com.goetyarcana.client.model;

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
import net.minecraft.world.entity.Entity;

/**
 * 灵魂凤凰（Soul Phoenix）弹射物 3D 模型（MC 1.20.1 / Forge 原生 EntityModel）。
 * 穿戴灵魂套后，满蓄灵魂长弓射出的灵质飞翔凤凰：
 * - 两段式相位滞后大翼振翅
 * - 三段主尾羽 + 两侧副飘带波浪翻卷
 * - 凤冠三翎高频微颤 + 躯干环绕灵魂符文环高速自转
 */
public class SoulPhoenixModel<T extends Entity> extends EntityModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation("goetyarcana", "soul_phoenix"), "main");

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart neck;
    private final ModelPart head;
    private final ModelPart crestCenter;
    private final ModelPart crestLeft;
    private final ModelPart crestRight;
    private final ModelPart wingLeftInner;
    private final ModelPart wingLeftOuter;
    private final ModelPart wingRightInner;
    private final ModelPart wingRightOuter;
    private final ModelPart tailCenter1;
    private final ModelPart tailCenter2;
    private final ModelPart tailCenter3;
    private final ModelPart tailLeft1;
    private final ModelPart tailLeft2;
    private final ModelPart tailRight1;
    private final ModelPart tailRight2;
    private final ModelPart auraRing;

    public SoulPhoenixModel(ModelPart rootPart) {
        this.root = rootPart.getChild("root");
        this.body = this.root.getChild("body");
        this.neck = this.body.getChild("neck");
        this.head = this.neck.getChild("head");
        this.crestCenter = this.head.getChild("crest_center");
        this.crestLeft = this.head.getChild("crest_left");
        this.crestRight = this.head.getChild("crest_right");
        this.wingLeftInner = this.body.getChild("wing_left_inner");
        this.wingLeftOuter = this.wingLeftInner.getChild("wing_left_outer");
        this.wingRightInner = this.body.getChild("wing_right_inner");
        this.wingRightOuter = this.wingRightInner.getChild("wing_right_outer");
        this.tailCenter1 = this.body.getChild("tail_center_1");
        this.tailCenter2 = this.tailCenter1.getChild("tail_center_2");
        this.tailCenter3 = this.tailCenter2.getChild("tail_center_3");
        this.tailLeft1 = this.body.getChild("tail_left_1");
        this.tailLeft2 = this.tailLeft1.getChild("tail_left_2");
        this.tailRight1 = this.body.getChild("tail_right_1");
        this.tailRight2 = this.tailRight1.getChild("tail_right_2");
        this.auraRing = this.root.getChild("aura_ring");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        PartDefinition root = partdefinition.addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offset(0.00F, 12.00F, 0.00F));

        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3.0F, -2.5F, -6.0F, 6.0F, 5.0F, 12.0F)
                .texOffs(36, 0).addBox(-2.0F, -1.0F, -7.2F, 4.0F, 3.0F, 6.0F)
                .texOffs(0, 18).addBox(-0.5F, -6.0F, -4.0F, 1.0F, 4.0F, 10.0F),
                PartPose.offset(0.00F, 0.00F, 0.00F));

        PartDefinition neck = body.addOrReplaceChild("neck", CubeListBuilder.create()
                .texOffs(24, 18).addBox(-2.0F, -2.0F, -6.5F, 4.0F, 4.0F, 7.0F)
                .texOffs(46, 18).addBox(-0.5F, -4.5F, -6.0F, 1.0F, 3.0F, 6.0F),
                PartPose.offsetAndRotation(0.00F, -1.00F, -6.00F, -0.280F, 0.000F, 0.000F));

        PartDefinition head = neck.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(58, 0).addBox(-2.0F, -2.5F, -4.8F, 4.0F, 4.0F, 5.0F)
                .texOffs(78, 0).addBox(-1.0F, -1.2F, -8.5F, 2.0F, 2.0F, 4.0F)
                .texOffs(92, 0).addBox(-0.5F, -0.5F, -9.8F, 1.0F, 2.0F, 2.0F)
                .texOffs(78, 8).addBox(-0.8F, 0.5F, -7.2F, 1.0F, 1.0F, 3.0F),
                PartPose.offsetAndRotation(0.00F, -0.50F, -6.20F, 0.220F, 0.000F, 0.000F));

        PartDefinition crest_center = head.addOrReplaceChild("crest_center", CubeListBuilder.create()
                .texOffs(62, 16).addBox(-0.5F, -1.2F, 0.0F, 1.0F, 2.0F, 10.0F),
                PartPose.offsetAndRotation(0.00F, -2.30F, -2.50F, 0.350F, 0.000F, 0.000F));

        PartDefinition crest_left = head.addOrReplaceChild("crest_left", CubeListBuilder.create()
                .texOffs(62, 29).addBox(-0.5F, -1.0F, 0.0F, 1.0F, 2.0F, 8.0F),
                PartPose.offsetAndRotation(1.40F, -2.00F, -2.20F, 0.280F, 0.280F, 0.180F));

        PartDefinition crest_right = head.addOrReplaceChild("crest_right", CubeListBuilder.create()
                .texOffs(62, 29).mirror().addBox(-0.5F, -1.0F, 0.0F, 1.0F, 2.0F, 8.0F),
                PartPose.offsetAndRotation(-1.40F, -2.00F, -2.20F, 0.280F, -0.280F, -0.180F));

        PartDefinition wing_left_inner = body.addOrReplaceChild("wing_left_inner", CubeListBuilder.create()
                .texOffs(0, 42).addBox(0.0F, -1.0F, -2.5F, 14.0F, 2.0F, 3.0F)
                .texOffs(0, 50).addBox(0.0F, -0.3F, -1.0F, 14.0F, 1.0F, 11.0F)
                .texOffs(0, 64).addBox(1.0F, -1.1F, 0.5F, 11.0F, 1.0F, 7.0F),
                PartPose.offsetAndRotation(2.80F, -1.50F, -2.50F, 0.000F, -0.120F, -0.150F));

        PartDefinition wing_left_outer = wing_left_inner.addOrReplaceChild("wing_left_outer", CubeListBuilder.create()
                .texOffs(0, 74).addBox(0.0F, -0.8F, -1.8F, 13.0F, 1.0F, 2.0F)
                .texOffs(0, 80).addBox(0.0F, -0.2F, -1.2F, 17.0F, 1.0F, 13.0F),
                PartPose.offsetAndRotation(13.60F, 0.00F, -0.50F, 0.000F, -0.220F, 0.100F));

        PartDefinition wing_right_inner = body.addOrReplaceChild("wing_right_inner", CubeListBuilder.create()
                .texOffs(0, 42).mirror().addBox(-14.0F, -1.0F, -2.5F, 14.0F, 2.0F, 3.0F)
                .texOffs(0, 50).mirror().addBox(-14.0F, -0.3F, -1.0F, 14.0F, 1.0F, 11.0F)
                .texOffs(0, 64).mirror().addBox(-12.0F, -1.1F, 0.5F, 11.0F, 1.0F, 7.0F),
                PartPose.offsetAndRotation(-2.80F, -1.50F, -2.50F, 0.000F, 0.120F, 0.150F));

        PartDefinition wing_right_outer = wing_right_inner.addOrReplaceChild("wing_right_outer", CubeListBuilder.create()
                .texOffs(0, 74).mirror().addBox(-13.0F, -0.8F, -1.8F, 13.0F, 1.0F, 2.0F)
                .texOffs(0, 80).mirror().addBox(-17.0F, -0.2F, -1.2F, 17.0F, 1.0F, 13.0F),
                PartPose.offsetAndRotation(-13.60F, 0.00F, -0.50F, 0.000F, 0.220F, -0.100F));

        PartDefinition tail_center_1 = body.addOrReplaceChild("tail_center_1", CubeListBuilder.create()
                .texOffs(56, 42).addBox(-2.0F, -0.5F, 0.0F, 4.0F, 1.0F, 10.0F),
                PartPose.offsetAndRotation(0.00F, -0.50F, 5.80F, -0.060F, 0.000F, 0.000F));

        PartDefinition tail_center_2 = tail_center_1.addOrReplaceChild("tail_center_2", CubeListBuilder.create()
                .texOffs(56, 55).addBox(-2.5F, -0.5F, 0.0F, 5.0F, 1.0F, 10.0F),
                PartPose.offsetAndRotation(0.00F, 0.00F, 9.60F, -0.050F, 0.000F, 0.000F));

        PartDefinition tail_center_3 = tail_center_2.addOrReplaceChild("tail_center_3", CubeListBuilder.create()
                .texOffs(56, 68).addBox(-3.5F, -0.5F, 0.0F, 7.0F, 1.0F, 10.0F),
                PartPose.offsetAndRotation(0.00F, 0.00F, 9.60F, 0.060F, 0.000F, 0.000F));

        PartDefinition tail_left_1 = body.addOrReplaceChild("tail_left_1", CubeListBuilder.create()
                .texOffs(88, 42).addBox(-1.5F, -0.5F, 0.0F, 3.0F, 1.0F, 10.0F),
                PartPose.offsetAndRotation(3.00F, 0.50F, 5.20F, -0.040F, 0.340F, 0.140F));

        PartDefinition tail_left_2 = tail_left_1.addOrReplaceChild("tail_left_2", CubeListBuilder.create()
                .texOffs(88, 55).addBox(-2.0F, -0.5F, 0.0F, 4.0F, 1.0F, 10.0F),
                PartPose.offsetAndRotation(0.00F, 0.00F, 9.60F, 0.040F, 0.140F, 0.000F));

        PartDefinition tail_right_1 = body.addOrReplaceChild("tail_right_1", CubeListBuilder.create()
                .texOffs(88, 42).mirror().addBox(-1.5F, -0.5F, 0.0F, 3.0F, 1.0F, 10.0F),
                PartPose.offsetAndRotation(-3.00F, 0.50F, 5.20F, -0.040F, -0.340F, -0.140F));

        PartDefinition tail_right_2 = tail_right_1.addOrReplaceChild("tail_right_2", CubeListBuilder.create()
                .texOffs(88, 55).mirror().addBox(-2.0F, -0.5F, 0.0F, 4.0F, 1.0F, 10.0F),
                PartPose.offsetAndRotation(0.00F, 0.00F, 9.60F, 0.040F, -0.140F, 0.000F));

        PartDefinition aura_ring = root.addOrReplaceChild("aura_ring", CubeListBuilder.create()
                .texOffs(56, 84).addBox(-3.0F, -7.5F, -0.5F, 6.0F, 1.0F, 1.0F)
                .texOffs(56, 84).addBox(-3.0F, 6.5F, -0.5F, 6.0F, 1.0F, 1.0F)
                .texOffs(56, 88).addBox(-7.5F, -3.0F, -0.5F, 1.0F, 6.0F, 1.0F)
                .texOffs(56, 88).addBox(6.5F, -3.0F, -0.5F, 1.0F, 6.0F, 1.0F)
                .texOffs(78, 84).addBox(4.2F, -5.8F, -0.5F, 2.0F, 2.0F, 1.0F)
                .texOffs(78, 84).addBox(-6.2F, -5.8F, -0.5F, 2.0F, 2.0F, 1.0F)
                .texOffs(78, 84).addBox(4.2F, 3.8F, -0.5F, 2.0F, 2.0F, 1.0F)
                .texOffs(78, 84).addBox(-6.2F, 3.8F, -0.5F, 2.0F, 2.0F, 1.0F),
                PartPose.offset(0.00F, 0.00F, -1.50F));

        return LayerDefinition.create(meshdefinition, 128, 128);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        // 疾速振翅主相位（每秒约 2.6 次有力振翅）
        float flapPhase = ageInTicks * 0.72F;
        float flapSin = Mth.sin(flapPhase);
        float flapLag = Mth.sin(flapPhase - 0.85F); // 外翼相位滞后，形成真实柔韧扑翼波浪

        // 躯干随振翅轻微上下起伏与优雅小幅滚转
        this.root.y = 12.0F - flapSin * 0.9F;
        this.body.zRot = Mth.sin(ageInTicks * 0.28F) * 0.12F;
        this.body.xRot = flapSin * 0.06F;

        // 昂首破风微动 + 凤冠三翎随风飘颤
        this.neck.xRot = -0.28F - flapSin * 0.05F;
        this.head.xRot = 0.22F + flapSin * 0.05F;
        float crestFlutter = Mth.sin(ageInTicks * 1.15F) * 0.12F;
        this.crestCenter.xRot = 0.35F + crestFlutter;
        this.crestLeft.xRot = 0.28F + Mth.sin(ageInTicks * 1.15F - 0.6F) * 0.14F;
        this.crestRight.xRot = 0.28F + Mth.sin(ageInTicks * 1.15F - 0.6F) * 0.14F;

        // 两段式大翼展翅拍击（内翼大幅度 + 外翼滞后翻卷）
        this.wingLeftInner.zRot = -0.10F + flapSin * 0.56F;
        this.wingRightInner.zRot = 0.10F - flapSin * 0.56F;
        this.wingLeftInner.yRot = -0.12F - flapSin * 0.10F;
        this.wingRightInner.yRot = 0.12F + flapSin * 0.10F;

        this.wingLeftOuter.zRot = 0.08F + flapLag * 0.52F;
        this.wingRightOuter.zRot = -0.08F - flapLag * 0.52F;

        // 三段主凤尾：行进波正弦翻卷，越靠尾尖振幅越大
        float tailFreq = ageInTicks * 0.65F;
        this.tailCenter1.xRot = -0.06F + Mth.sin(tailFreq) * 0.14F;
        this.tailCenter2.xRot = -0.05F + Mth.sin(tailFreq - 0.95F) * 0.24F;
        this.tailCenter3.xRot =  0.06F + Mth.sin(tailFreq - 1.90F) * 0.32F;

        // 两侧副飘带尾羽：交错相位上下柔波 + 立体丝带轻微摆动
        this.tailLeft1.xRot = -0.04F + Mth.sin(tailFreq - 0.5F) * 0.18F;
        this.tailLeft1.yRot =  0.34F + Mth.cos(tailFreq - 0.5F) * 0.08F;
        this.tailLeft2.xRot =  0.04F + Mth.sin(tailFreq - 1.5F) * 0.28F;
        this.tailLeft2.yRot =  0.14F + Mth.cos(tailFreq - 1.5F) * 0.10F;
        this.tailRight1.xRot = -0.04F + Mth.sin(tailFreq - 0.8F) * 0.18F;
        this.tailRight1.yRot = -0.34F - Mth.cos(tailFreq - 0.8F) * 0.08F;
        this.tailRight2.xRot =  0.04F + Mth.sin(tailFreq - 1.8F) * 0.28F;
        this.tailRight2.yRot = -0.14F - Mth.cos(tailFreq - 1.8F) * 0.10F;

        // 环绕灵魂法阵光环高速自转 + 轻微倾斜
        this.auraRing.zRot = ageInTicks * 0.32F;
        this.auraRing.yRot = Mth.sin(ageInTicks * 0.2F) * 0.15F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight,
                               int packedOverlay, float red, float green, float blue, float alpha) {
        this.root.render(poseStack, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
