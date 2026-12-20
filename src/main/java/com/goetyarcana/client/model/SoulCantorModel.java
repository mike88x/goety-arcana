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
 * 蚀魂咏者（goetyarcana:soul_cantor）V5「垂纱古祭司 · 提炉颂典者」原生 1.20.1 模型。
 * 贴图：soul_cantor.png + soul_cantor_glow.png + soul_cantor_glow_enraged.png (128x128，零 UV 重叠，0 撞脸凛冬霜巫)
 * 支持：S 形悬浮律动、二阶波浪飘带、挥炉施法、吟唱回血、狂暴悲鸣变身。
 */
public class SoulCantorModel extends EntityModel<SoulCantorEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "soul_cantor"), "main");

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart shawlLeft;
    private final ModelPart shawlRight;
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
    private final ModelPart censerRod;
    private final ModelPart censerChain;
    private final ModelPart leftArm;
    private final ModelPart grimoire;
    private final ModelPart bookPageL;
    private final ModelPart bookPageR;

    public SoulCantorModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.shawlLeft = this.body.getChild("shawl_left");
        this.shawlRight = this.body.getChild("shawl_right");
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
        this.censerRod = this.rightArm.getChild("censer_rod");
        this.censerChain = this.censerRod.getChild("censer_chain");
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
                , PartPose.offsetAndRotation(2.2F, 4.6F, -6.8F, 1.22F, -0.22F, 0.0F));
        grimoire.addOrReplaceChild("book_page_l",
                CubeListBuilder.create()
                        .texOffs(78, 44).addBox(-4.0F, -3.0F, -1.0F, 4.0F, 6.0F, 1.0F)
                , PartPose.offsetAndRotation(-1.0F, 0.0F, 0.0F, 0.0F, 0.42F, 0.0F));
        grimoire.addOrReplaceChild("book_page_r",
                CubeListBuilder.create()
                        .texOffs(89, 44).addBox(0.0F, -3.0F, -1.0F, 4.0F, 6.0F, 1.0F)
                , PartPose.offsetAndRotation(1.0F, 0.0F, 0.0F, 0.0F, -0.42F, 0.0F));

        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(SoulCantorEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        this.head.yRot = netHeadYaw * ((float) Math.PI / 180.0F);
        this.head.xRot = headPitch * ((float) Math.PI / 180.0F);

        boolean chanting = entity.isChanting();
        boolean enraged = entity.isEnraged();
        int enrageAnim = entity.getEnrageAnimTicks();
        int castTicks = entity.getCastTicks();

        float walkAmt = Math.min(1.0F, limbSwingAmount);
        float tempo = enraged ? 0.22F : 0.11F;
        float hover = Mth.sin(ageInTicks * tempo) * (enraged ? 1.45F : 1.15F)
                + (enraged ? -1.0F : 0.0F) + (chanting ? -1.2F : 0.0F);

        // 优雅 S 形悬浮 + 轻微侧倾 + 移动前倾
        this.body.y = 10.0F + hover;
        this.body.yRot = Mth.sin(ageInTicks * (tempo * 0.65F)) * 0.07F;
        this.body.zRot = Mth.cos(ageInTicks * (tempo * 0.85F)) * (enraged ? 0.085F : 0.055F);
        this.body.xRot = walkAmt * 0.16F + (enraged ? 0.06F : 0.0F);
        this.shawlLeft.zRot = -0.28F - Mth.sin(ageInTicks * tempo) * 0.08F;
        this.shawlRight.zRot = 0.28F + Mth.sin(ageInTicks * tempo) * 0.08F;

        // 垂纱头巾轻盈后飘
        float swayAmp = enraged ? 0.16F : 0.10F;
        float sway = Mth.sin(ageInTicks * (tempo * 1.15F)) * swayAmp + walkAmt * 0.28F;
        this.veilBack.xRot = 0.22F + sway + (chanting || enraged ? 0.22F : 0.0F);
        this.veilBack.zRot = Mth.cos(ageInTicks * tempo) * 0.09F;
        this.veilLeft.zRot = -0.16F - Math.abs(sway) * 0.65F;
        this.veilRight.zRot = 0.16F + Math.abs(sway) * 0.65F;

        // 二阶波浪祭司经幡飘带：加大上下段相位差与侧摆，彻底消除硬板感
        float rt = ageInTicks * (enraged ? 0.26F : 0.15F);
        float ribLift = (enraged ? 0.28F : 0.0F) + (chanting ? 0.34F : 0.0F) + walkAmt * 0.34F;
        this.ribbonLUpper.xRot = 0.28F + ribLift + Mth.sin(rt) * (enraged ? 0.24F : 0.17F);
        this.ribbonLUpper.yRot = -0.18F + Mth.cos(rt * 0.75F) * 0.18F;
        this.ribbonLUpper.zRot = -0.16F - Mth.sin(rt * 0.9F) * 0.14F;
        this.ribbonLLower.xRot = 0.18F + Mth.sin(rt - 1.35F) * (enraged ? 0.38F : 0.28F);
        this.ribbonLLower.zRot = Mth.cos(rt - 1.35F) * 0.18F;

        this.ribbonRUpper.xRot = 0.28F + ribLift + Mth.sin(rt + 0.9F) * (enraged ? 0.24F : 0.17F);
        this.ribbonRUpper.yRot = 0.18F - Mth.cos(rt * 0.75F + 0.9F) * 0.18F;
        this.ribbonRUpper.zRot = 0.16F + Mth.sin(rt * 0.9F + 0.9F) * 0.14F;
        this.ribbonRLower.xRot = 0.18F + Mth.sin(rt + 0.9F - 1.35F) * (enraged ? 0.38F : 0.28F);
        this.ribbonRLower.zRot = -Mth.cos(rt + 0.9F - 1.35F) * 0.18F;

        // 收尖幽灵长裙摆与尾雾轻摆
        this.skirtFront.xRot = -0.06F + sway * 0.45F - walkAmt * 0.08F;
        this.skirtBack.xRot = 0.16F + sway * 1.15F + walkAmt * 0.16F;
        this.skirtLeft.zRot = -0.10F - Math.abs(sway) * 0.55F;
        this.skirtRight.zRot = 0.10F + Math.abs(sway) * 0.55F;
        this.spiritTail.xRot = 0.35F + Mth.sin(ageInTicks * (tempo * 1.4F)) * 0.24F;
        this.spiritTail.zRot = Mth.cos(ageInTicks * tempo) * 0.14F;

        // 默认复位手臂、香炉杆与圣典倾角
        this.rightArm.yRot = 0.0F;
        this.rightArm.zRot = 0.08F;
        this.censerRod.xRot = 0.52F;
        this.leftArm.yRot = 0.0F;
        this.leftArm.zRot = -0.10F;
        this.grimoire.xRot = 1.22F;
        this.grimoire.yRot = -0.22F;

        // 1. 殉情狂暴变身演出（24 -> 0）：浮高仰首悲鸣、双臂外展、飘带狂舞、书页剧烈翻动
        if (enrageAnim > 0) {
            float p = Mth.sin((1.0F - enrageAnim / 24.0F) * Mth.PI);
            this.body.y = 9.0F - 2.2F * p;
            this.body.xRot = -0.22F * p;
            this.head.xRot = -0.48F * p;
            this.rightArm.xRot = -1.65F * p - 0.35F;
            this.rightArm.zRot = 0.48F * p;
            this.censerChain.xRot = 0.35F + Mth.sin(ageInTicks * 0.65F) * 0.48F;
            this.censerChain.zRot = Mth.cos(ageInTicks * 0.58F) * 0.36F;
            this.leftArm.xRot = -1.52F * p - 0.35F;
            this.leftArm.zRot = -0.48F * p;
            this.grimoire.y = 2.4F + Mth.sin(ageInTicks * 0.55F) * 0.85F;
            this.grimoire.xRot = 1.22F + 1.15F * p;
            float flap = 0.28F + Mth.sin(ageInTicks * 0.72F) * 0.32F;
            this.bookPageL.yRot = flap;
            this.bookPageR.yRot = -flap;
            this.ribbonLUpper.xRot += 0.42F * p;
            this.ribbonRUpper.xRot += 0.42F * p;
            this.veilBack.xRot += 0.35F * p;
            return;
        }

        // 2. 挥炉施法（14 -> 0）：发射蚀魂矢 / 香炉爆
        if (castTicks > 0) {
            float ct = castTicks / 14.0F;
            float arc = Mth.sin(ct * Mth.PI);
            this.body.yRot += -0.22F * arc;
            this.body.xRot += 0.14F * arc;
            this.rightArm.xRot = -0.52F - 1.12F * arc;
            this.rightArm.yRot = -0.18F * arc;
            this.censerRod.xRot = 0.52F + 0.36F * arc;
            this.censerChain.xRot = 0.55F * arc + Mth.sin(ageInTicks * 0.45F) * 0.28F;
            this.censerChain.zRot = Mth.cos(ageInTicks * 0.38F) * 0.24F;
            this.leftArm.xRot = -0.92F - 0.22F * arc;
            this.grimoire.y = 3.2F - 0.65F * arc;
            this.grimoire.xRot = 1.48F + 0.16F * arc;
            float flap = 0.18F + Mth.sin(ageInTicks * 0.48F) * 0.24F;
            this.bookPageL.yRot = flap;
            this.bookPageR.yRot = -flap;
            return;
        }

        // 3. 吟唱回血：升空仰首、高举香炉与展开悬浮圣典
        if (chanting) {
            this.body.xRot = -0.08F;
            this.head.xRot -= 0.14F;
            this.rightArm.xRot = -1.24F + Mth.sin(ageInTicks * 0.18F) * 0.11F;
            this.censerChain.xRot = 0.42F + Mth.sin(ageInTicks * 0.26F) * 0.34F;
            this.censerChain.zRot = Mth.cos(ageInTicks * 0.22F) * 0.26F;
            this.leftArm.xRot = -1.10F + Mth.cos(ageInTicks * 0.16F) * 0.08F;
            this.grimoire.y = 2.8F + Mth.sin(ageInTicks * 0.24F) * 0.75F;
            this.grimoire.xRot = 1.58F;
            float flap = 0.22F + Mth.sin(ageInTicks * 0.28F) * 0.22F;
            this.bookPageL.yRot = flap;
            this.bookPageR.yRot = -flap;
            return;
        }

        // 4. 常态 / 狂暴待机：狂暴时香炉与圣典躁动不安
        float idleSpd = enraged ? 0.28F : 0.13F;
        float idleAmp = enraged ? 0.26F : 0.16F;
        this.rightArm.xRot = (enraged ? -0.78F : -0.52F) + Mth.sin(ageInTicks * idleSpd) * (enraged ? 0.14F : 0.08F);
        this.censerChain.xRot = 0.08F + Mth.sin(ageInTicks * (idleSpd * 1.1F)) * idleAmp;
        this.censerChain.zRot = Mth.cos(ageInTicks * idleSpd) * (idleAmp * 0.75F);
        this.leftArm.xRot = (enraged ? -0.82F : -0.62F) + Mth.cos(ageInTicks * idleSpd) * (enraged ? 0.12F : 0.07F);
        this.grimoire.y = (enraged ? 3.7F : 4.5F) + Mth.sin(ageInTicks * idleSpd) * (enraged ? 0.65F : 0.40F);
        float flap = (enraged ? 0.28F : 0.42F) + Mth.sin(ageInTicks * (idleSpd * 0.9F)) * (enraged ? 0.18F : 0.08F);
        this.bookPageL.yRot = flap;
        this.bookPageR.yRot = -flap;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight,
                               int packedOverlay, float red, float green, float blue, float alpha) {
        this.root.render(poseStack, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
