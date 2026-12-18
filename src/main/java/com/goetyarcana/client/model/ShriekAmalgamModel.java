package com.goetyarcana.client.model;

import com.goetyarcana.client.fx.ShriekPhase2BFX;
import com.goetyarcana.client.fx.ShriekPhase3FX;
import com.goetyarcana.event.ShriekPhase3Visuals;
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
import net.minecraft.world.entity.Mob;

/**
 * 尖啸之夜 Phase 3 限定精英怪「尖啸拼骸（Shriek Amalgam）」42 部件原生 3D 模型（256x256）。
 * <p>内嵌黑铁骨肋囚笼核心、分裂双半面主颅、右肩潜猎三眼副颅、左提灯枯骨臂、右虚空重甲爪与三段鞭尾；
 * 完整支持 1B 三怪撕裂现场拼接开场动画、4 组预留技能动作及「魂归幽冥」无敌退场渐隐。</p>
 */
public class ShriekAmalgamModel<T extends Mob> extends EntityModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation("goetyarcana", "shriek_amalgam"), "main");

    private final ModelPart root;
    private final ModelPart legLUpper;
    private final ModelPart legLLower;
    private final ModelPart legRUpper;
    private final ModelPart legRLower;
    private final ModelPart torso;
    private final ModelPart robeTailC;
    private final ModelPart robeTailL;
    private final ModelPart robeTailR;
    private final ModelPart tail1;
    private final ModelPart tail2;
    private final ModelPart tail3;
    private final ModelPart chestCore;
    private final ModelPart ribL1;
    private final ModelPart ribL2;
    private final ModelPart ribL3;
    private final ModelPart ribR1;
    private final ModelPart ribR2;
    private final ModelPart ribR3;
    private final ModelPart spine1;
    private final ModelPart spine2;
    private final ModelPart spine3;
    private final ModelPart spine4;
    private final ModelPart headMain;
    private final ModelPart hatMid;
    private final ModelPart hatTip;
    private final ModelPart haloTop;
    private final ModelPart haloL;
    private final ModelPart haloR;
    private final ModelPart subNeck;
    private final ModelPart subHead;
    private final ModelPart subHornL;
    private final ModelPart subHornR;
    private final ModelPart subJaw;
    private final ModelPart leftShoulder;
    private final ModelPart leftArm;
    private final ModelPart lanternPole;
    private final ModelPart lanternChain;
    private final ModelPart rightArmUpper;
    private final ModelPart rightArmFore;
    private final ModelPart shardL;
    private final ModelPart shardR;
    private float renderAlpha = 1.0F;
    private float soulTint = 0.0F;
    private float coreGlowIntensity = 1.0F;

    public ShriekAmalgamModel(ModelPart rootPart) {
        this.root = rootPart.getChild("root");
        this.legLUpper = this.root.getChild("leg_l_upper");
        this.legLLower = this.legLUpper.getChild("leg_l_lower");
        this.legRUpper = this.root.getChild("leg_r_upper");
        this.legRLower = this.legRUpper.getChild("leg_r_lower");
        this.torso = this.root.getChild("torso");
        this.robeTailC = this.torso.getChild("robe_tail_c");
        this.robeTailL = this.torso.getChild("robe_tail_l");
        this.robeTailR = this.torso.getChild("robe_tail_r");
        this.tail1 = this.torso.getChild("tail_1");
        this.tail2 = this.tail1.getChild("tail_2");
        this.tail3 = this.tail2.getChild("tail_3");
        this.chestCore = this.torso.getChild("chest_core");
        this.ribL1 = this.torso.getChild("rib_l1");
        this.ribL2 = this.torso.getChild("rib_l2");
        this.ribL3 = this.torso.getChild("rib_l3");
        this.ribR1 = this.torso.getChild("rib_r1");
        this.ribR2 = this.torso.getChild("rib_r2");
        this.ribR3 = this.torso.getChild("rib_r3");
        this.spine1 = this.torso.getChild("spine_1");
        this.spine2 = this.torso.getChild("spine_2");
        this.spine3 = this.torso.getChild("spine_3");
        this.spine4 = this.torso.getChild("spine_4");
        this.headMain = this.torso.getChild("head_main");
        this.hatMid = this.headMain.getChild("hat_mid");
        this.hatTip = this.hatMid.getChild("hat_tip");
        this.haloTop = this.headMain.getChild("halo_top");
        this.haloL = this.headMain.getChild("halo_l");
        this.haloR = this.headMain.getChild("halo_r");
        this.subNeck = this.torso.getChild("sub_neck");
        this.subHead = this.subNeck.getChild("sub_head");
        this.subHornL = this.subHead.getChild("sub_horn_l");
        this.subHornR = this.subHead.getChild("sub_horn_r");
        this.subJaw = this.subHead.getChild("sub_jaw");
        this.leftShoulder = this.torso.getChild("left_shoulder");
        this.leftArm = this.leftShoulder.getChild("left_arm");
        this.lanternPole = this.leftArm.getChild("lantern_pole");
        this.lanternChain = this.lanternPole.getChild("lantern_chain");
        this.rightArmUpper = this.torso.getChild("right_arm_upper");
        this.rightArmFore = this.rightArmUpper.getChild("right_arm_fore");
        this.shardL = this.root.getChild("shard_l");
        this.shardR = this.root.getChild("shard_r");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition meshRoot = mesh.getRoot();

        PartDefinition rootDef = meshRoot.addOrReplaceChild("root",
                CubeListBuilder.create(),
                PartPose.offset(0.00F, 2.00F, 0.00F));
        PartDefinition legLUpperDef = rootDef.addOrReplaceChild("leg_l_upper",
                CubeListBuilder.create()
                .texOffs(0, 0).addBox(-2.0F, 0.0F, -2.5F, 4.0F, 8.0F, 5.0F),
                PartPose.offsetAndRotation(4.20F, 6.20F, 1.20F, -0.340F, 0.000F, -0.050F));
        PartDefinition legLLowerDef = legLUpperDef.addOrReplaceChild("leg_l_lower",
                CubeListBuilder.create()
                .texOffs(19, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 8.0F, 3.0F)
                .texOffs(32, 0).addBox(-2.0F, 6.5F, -3.5F, 4.0F, 2.0F, 5.0F),
                PartPose.offsetAndRotation(0.00F, 7.60F, -0.40F, 0.340F, 0.000F, 0.050F));
        PartDefinition legRUpperDef = rootDef.addOrReplaceChild("leg_r_upper",
                CubeListBuilder.create()
                .texOffs(51, 0).addBox(-2.0F, 0.0F, -2.5F, 4.0F, 8.0F, 5.0F),
                PartPose.offsetAndRotation(-4.20F, 6.20F, 0.80F, -0.280F, 0.000F, 0.050F));
        PartDefinition legRLowerDef = legRUpperDef.addOrReplaceChild("leg_r_lower",
                CubeListBuilder.create()
                .texOffs(70, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 8.0F, 3.0F)
                .texOffs(83, 0).addBox(-2.0F, 6.6F, -3.5F, 4.0F, 2.0F, 5.0F),
                PartPose.offsetAndRotation(0.00F, 7.60F, -0.40F, 0.280F, 0.000F, -0.050F));
        PartDefinition torsoDef = rootDef.addOrReplaceChild("torso",
                CubeListBuilder.create()
                .texOffs(102, 0).addBox(-5.5F, -14.0F, -3.5F, 11.0F, 14.0F, 7.0F)
                .texOffs(139, 0).addBox(-4.5F, -13.5F, -4.2F, 9.0F, 4.0F, 2.0F),
                PartPose.offsetAndRotation(0.00F, 6.20F, 0.00F, 0.140F, 0.000F, -0.050F));
        PartDefinition robeTailCDef = torsoDef.addOrReplaceChild("robe_tail_c",
                CubeListBuilder.create()
                .texOffs(162, 0).addBox(-3.5F, 0.0F, -1.5F, 7.0F, 13.0F, 3.0F),
                PartPose.offsetAndRotation(0.00F, -0.50F, 2.20F, 0.200F, 0.000F, 0.000F));
        PartDefinition robeTailLDef = torsoDef.addOrReplaceChild("robe_tail_l",
                CubeListBuilder.create()
                .texOffs(183, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 12.0F, 3.0F),
                PartPose.offsetAndRotation(4.20F, -0.50F, 1.40F, 0.160F, 0.000F, -0.180F));
        PartDefinition robeTailRDef = torsoDef.addOrReplaceChild("robe_tail_r",
                CubeListBuilder.create()
                .texOffs(196, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 12.0F, 3.0F),
                PartPose.offsetAndRotation(-4.20F, -0.50F, 1.40F, 0.160F, 0.000F, 0.180F));
        PartDefinition tail1Def = torsoDef.addOrReplaceChild("tail_1",
                CubeListBuilder.create()
                .texOffs(209, 0).addBox(-1.5F, -1.5F, 0.0F, 3.0F, 3.0F, 7.0F),
                PartPose.offsetAndRotation(0.00F, -1.20F, 3.60F, -0.280F, 0.000F, 0.000F));
        PartDefinition tail2Def = tail1Def.addOrReplaceChild("tail_2",
                CubeListBuilder.create()
                .texOffs(230, 0).addBox(-1.0F, -1.0F, 0.0F, 2.0F, 2.0F, 7.0F),
                PartPose.offsetAndRotation(0.00F, 0.00F, 6.40F, 0.180F, 0.000F, 0.000F));
        PartDefinition tail3Def = tail2Def.addOrReplaceChild("tail_3",
                CubeListBuilder.create()
                .texOffs(0, 22).addBox(-1.0F, -2.0F, 0.0F, 2.0F, 4.0F, 7.0F),
                PartPose.offsetAndRotation(0.00F, 0.00F, 6.40F, 0.260F, 0.000F, 0.000F));
        PartDefinition chestCoreDef = torsoDef.addOrReplaceChild("chest_core",
                CubeListBuilder.create()
                .texOffs(19, 22).addBox(-2.0F, -2.0F, -1.0F, 4.0F, 4.0F, 2.0F),
                PartPose.offsetAndRotation(0.00F, -7.80F, -2.30F, 0.000F, 0.000F, 0.780F));
        PartDefinition ribL1Def = torsoDef.addOrReplaceChild("rib_l1",
                CubeListBuilder.create()
                .texOffs(32, 22).addBox(-5.6F, -1.0F, -2.4F, 6.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(5.60F, -10.40F, -3.20F, 0.100F, -0.360F, 0.140F));
        PartDefinition ribL2Def = torsoDef.addOrReplaceChild("rib_l2",
                CubeListBuilder.create()
                .texOffs(49, 22).addBox(-5.8F, -1.0F, -2.5F, 6.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(5.80F, -7.80F, -3.40F, 0.040F, -0.400F, 0.020F));
        PartDefinition ribL3Def = torsoDef.addOrReplaceChild("rib_l3",
                CubeListBuilder.create()
                .texOffs(66, 22).addBox(-5.0F, -1.0F, -2.2F, 5.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(5.20F, -5.00F, -3.10F, -0.060F, -0.320F, -0.060F));
        PartDefinition ribR1Def = torsoDef.addOrReplaceChild("rib_r1",
                CubeListBuilder.create()
                .texOffs(81, 22).addBox(-0.4F, -1.0F, -2.4F, 6.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(-5.60F, -10.40F, -3.20F, 0.100F, 0.360F, -0.140F));
        PartDefinition ribR2Def = torsoDef.addOrReplaceChild("rib_r2",
                CubeListBuilder.create()
                .texOffs(98, 22).addBox(-0.2F, -1.0F, -2.5F, 6.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(-5.80F, -7.80F, -3.40F, 0.040F, 0.400F, -0.020F));
        PartDefinition ribR3Def = torsoDef.addOrReplaceChild("rib_r3",
                CubeListBuilder.create()
                .texOffs(115, 22).addBox(0.0F, -1.0F, -2.2F, 5.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(-5.20F, -5.00F, -3.10F, -0.060F, 0.320F, 0.060F));
        PartDefinition spine1Def = torsoDef.addOrReplaceChild("spine_1",
                CubeListBuilder.create()
                .texOffs(130, 22).addBox(-1.0F, -6.0F, -1.5F, 2.0F, 6.0F, 3.0F),
                PartPose.offsetAndRotation(0.00F, -12.80F, 3.20F, -0.650F, 0.000F, 0.000F));
        PartDefinition spine2Def = torsoDef.addOrReplaceChild("spine_2",
                CubeListBuilder.create()
                .texOffs(141, 22).addBox(-1.0F, -7.0F, -1.5F, 2.0F, 7.0F, 3.0F),
                PartPose.offsetAndRotation(0.00F, -9.20F, 3.40F, -0.750F, 0.000F, 0.000F));
        PartDefinition spine3Def = torsoDef.addOrReplaceChild("spine_3",
                CubeListBuilder.create()
                .texOffs(152, 22).addBox(-1.0F, -5.5F, -1.5F, 2.0F, 6.0F, 3.0F),
                PartPose.offsetAndRotation(0.00F, -5.60F, 3.30F, -0.820F, 0.000F, 0.000F));
        PartDefinition spine4Def = torsoDef.addOrReplaceChild("spine_4",
                CubeListBuilder.create()
                .texOffs(163, 22).addBox(-1.0F, -4.5F, -1.5F, 2.0F, 5.0F, 3.0F),
                PartPose.offsetAndRotation(0.00F, -2.40F, 3.20F, -0.900F, 0.000F, 0.000F));
        PartDefinition headMainDef = torsoDef.addOrReplaceChild("head_main",
                CubeListBuilder.create()
                .texOffs(174, 22).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F)
                .texOffs(207, 22).addBox(-4.5F, -8.5F, -4.6F, 9.0F, 9.0F, 2.0F),
                PartPose.offsetAndRotation(0.60F, -14.40F, -0.60F, 0.040F, 0.060F, 0.080F));
        PartDefinition hatMidDef = headMainDef.addOrReplaceChild("hat_mid",
                CubeListBuilder.create()
                .texOffs(0, 39).addBox(-4.0F, -5.0F, -4.0F, 8.0F, 5.0F, 8.0F),
                PartPose.offsetAndRotation(0.00F, -8.20F, 0.40F, -0.200F, 0.000F, 0.140F));
        PartDefinition hatTipDef = hatMidDef.addOrReplaceChild("hat_tip",
                CubeListBuilder.create()
                .texOffs(33, 39).addBox(-2.0F, -6.0F, -2.0F, 4.0F, 6.0F, 4.0F),
                PartPose.offsetAndRotation(0.50F, -4.80F, 1.00F, -0.480F, 0.000F, 0.260F));
        PartDefinition haloTopDef = headMainDef.addOrReplaceChild("halo_top",
                CubeListBuilder.create()
                .texOffs(50, 39).addBox(-1.5F, -5.0F, -0.5F, 3.0F, 6.0F, 1.0F),
                PartPose.offsetAndRotation(0.00F, -14.80F, 3.00F, 0.160F, 0.000F, 0.000F));
        PartDefinition haloLDef = headMainDef.addOrReplaceChild("halo_l",
                CubeListBuilder.create()
                .texOffs(59, 39).addBox(-1.5F, -4.5F, -0.5F, 3.0F, 5.0F, 1.0F),
                PartPose.offsetAndRotation(6.80F, -10.50F, 2.80F, 0.140F, -0.180F, 0.560F));
        PartDefinition haloRDef = headMainDef.addOrReplaceChild("halo_r",
                CubeListBuilder.create()
                .texOffs(68, 39).addBox(-1.5F, -4.5F, -0.5F, 3.0F, 5.0F, 1.0F),
                PartPose.offsetAndRotation(-6.80F, -10.50F, 2.80F, 0.140F, 0.180F, -0.560F));
        PartDefinition subNeckDef = torsoDef.addOrReplaceChild("sub_neck",
                CubeListBuilder.create()
                .texOffs(77, 39).addBox(-2.5F, -5.5F, -2.5F, 5.0F, 6.0F, 5.0F),
                PartPose.offsetAndRotation(-7.40F, -12.40F, -0.40F, 0.160F, -0.280F, -0.640F));
        PartDefinition subHeadDef = subNeckDef.addOrReplaceChild("sub_head",
                CubeListBuilder.create()
                .texOffs(98, 39).addBox(-3.5F, -4.5F, -5.5F, 7.0F, 5.0F, 6.0F)
                .texOffs(125, 39).addBox(-2.5F, -2.5F, -9.0F, 5.0F, 3.0F, 4.0F),
                PartPose.offsetAndRotation(-0.60F, -4.80F, -1.00F, 0.160F, -0.300F, 0.340F));
        PartDefinition subHornLDef = subHeadDef.addOrReplaceChild("sub_horn_l",
                CubeListBuilder.create()
                .texOffs(144, 39).addBox(-1.0F, -1.0F, 0.0F, 2.0F, 2.0F, 6.0F),
                PartPose.offsetAndRotation(2.20F, -4.00F, -2.00F, 0.380F, 0.280F, 0.160F));
        PartDefinition subHornRDef = subHeadDef.addOrReplaceChild("sub_horn_r",
                CubeListBuilder.create()
                .texOffs(161, 39).addBox(-1.0F, -1.0F, 0.0F, 2.0F, 2.0F, 6.0F),
                PartPose.offsetAndRotation(-2.20F, -4.00F, -2.00F, 0.380F, -0.280F, -0.160F));
        PartDefinition subJawDef = subHeadDef.addOrReplaceChild("sub_jaw",
                CubeListBuilder.create()
                .texOffs(178, 39).addBox(-2.5F, 0.0F, -6.5F, 5.0F, 2.0F, 7.0F),
                PartPose.offsetAndRotation(0.00F, 0.60F, -1.20F, 0.440F, 0.000F, 0.000F));
        PartDefinition leftShoulderDef = torsoDef.addOrReplaceChild("left_shoulder",
                CubeListBuilder.create()
                .texOffs(203, 39).addBox(0.0F, -1.5F, -3.0F, 5.0F, 5.0F, 6.0F),
                PartPose.offsetAndRotation(5.80F, -12.80F, 0.00F, 0.000F, 0.000F, -0.220F));
        PartDefinition leftArmDef = leftShoulderDef.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                .texOffs(226, 39).addBox(-1.5F, -1.0F, -2.0F, 3.0F, 12.0F, 4.0F)
                .texOffs(0, 56).addBox(-2.0F, 0.0F, -3.0F, 4.0F, 9.0F, 6.0F),
                PartPose.offsetAndRotation(3.00F, 1.50F, 0.00F, -0.750F, 0.000F, -0.080F));
        PartDefinition lanternPoleDef = leftArmDef.addOrReplaceChild("lantern_pole",
                CubeListBuilder.create()
                .texOffs(21, 56).addBox(-0.5F, -10.0F, -0.5F, 1.0F, 13.0F, 1.0F)
                .texOffs(26, 56).addBox(-0.5F, -10.5F, -5.5F, 1.0F, 1.0F, 6.0F),
                PartPose.offsetAndRotation(0.00F, 10.20F, -1.50F, 0.750F, 0.000F, 0.000F));
        PartDefinition lanternChainDef = lanternPoleDef.addOrReplaceChild("lantern_chain",
                CubeListBuilder.create()
                .texOffs(41, 56).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 3.0F, 1.0F)
                .texOffs(46, 56).addBox(-2.5F, 3.0F, -2.5F, 5.0F, 2.0F, 5.0F)
                .texOffs(67, 56).addBox(-4.0F, 5.0F, -4.0F, 8.0F, 1.0F, 8.0F)
                .texOffs(100, 56).addBox(-3.5F, 6.0F, -3.5F, 7.0F, 8.0F, 7.0F)
                .texOffs(129, 56).addBox(-4.0F, 14.0F, -4.0F, 8.0F, 1.0F, 8.0F),
                PartPose.offset(0.00F, -9.50F, -5.00F));
        PartDefinition rightArmUpperDef = torsoDef.addOrReplaceChild("right_arm_upper",
                CubeListBuilder.create()
                .texOffs(162, 56).addBox(-3.5F, -2.0F, -2.5F, 4.0F, 10.0F, 5.0F),
                PartPose.offsetAndRotation(-6.20F, -8.50F, 0.20F, -0.280F, 0.000F, 0.240F));
        PartDefinition rightArmForeDef = rightArmUpperDef.addOrReplaceChild("right_arm_fore",
                CubeListBuilder.create()
                .texOffs(181, 56).addBox(-2.5F, 0.0F, -3.0F, 5.0F, 10.0F, 6.0F)
                .texOffs(204, 56).addBox(-2.5F, 9.6F, -2.0F, 1.0F, 7.0F, 2.0F)
                .texOffs(211, 56).addBox(-0.5F, 10.0F, -2.5F, 1.0F, 8.0F, 2.0F)
                .texOffs(218, 56).addBox(1.5F, 9.6F, -2.0F, 1.0F, 7.0F, 2.0F),
                PartPose.offsetAndRotation(-1.50F, 7.20F, -0.50F, -0.650F, 0.000F, -0.080F));
        PartDefinition shardLDef = rootDef.addOrReplaceChild("shard_l",
                CubeListBuilder.create()
                .texOffs(225, 56).addBox(-1.0F, -4.0F, -0.5F, 2.0F, 8.0F, 1.0F),
                PartPose.offsetAndRotation(13.00F, -5.00F, -1.50F, 0.140F, -0.350F, 0.220F));
        PartDefinition shardRDef = rootDef.addOrReplaceChild("shard_r",
                CubeListBuilder.create()
                .texOffs(232, 56).addBox(-1.0F, -4.0F, -0.5F, 2.0F, 8.0F, 1.0F),
                PartPose.offsetAndRotation(-13.00F, -4.50F, -1.50F, -0.140F, 0.350F, -0.220F));

        return LayerDefinition.create(mesh, 256, 256);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        // 每次先严格复位全部 42 个部位，杜绝动作结束残留偏差
        this.renderAlpha = 1.0F;
        this.soulTint = 0.0F;
        this.coreGlowIntensity = 1.0F;
        this.root.setPos(0.00F, 2.00F, 0.00F); this.root.xRot = 0.000F; this.root.yRot = 0.000F; this.root.zRot = 0.000F;
        this.legLUpper.setPos(4.20F, 6.20F, 1.20F); this.legLUpper.xRot = -0.340F; this.legLUpper.yRot = 0.000F; this.legLUpper.zRot = -0.050F;
        this.legLLower.setPos(0.00F, 7.60F, -0.40F); this.legLLower.xRot = 0.340F; this.legLLower.yRot = 0.000F; this.legLLower.zRot = 0.050F;
        this.legRUpper.setPos(-4.20F, 6.20F, 0.80F); this.legRUpper.xRot = -0.280F; this.legRUpper.yRot = 0.000F; this.legRUpper.zRot = 0.050F;
        this.legRLower.setPos(0.00F, 7.60F, -0.40F); this.legRLower.xRot = 0.280F; this.legRLower.yRot = 0.000F; this.legRLower.zRot = -0.050F;
        this.torso.setPos(0.00F, 6.20F, 0.00F); this.torso.xRot = 0.140F; this.torso.yRot = 0.000F; this.torso.zRot = -0.050F;
        this.robeTailC.setPos(0.00F, -0.50F, 2.20F); this.robeTailC.xRot = 0.200F; this.robeTailC.yRot = 0.000F; this.robeTailC.zRot = 0.000F;
        this.robeTailL.setPos(4.20F, -0.50F, 1.40F); this.robeTailL.xRot = 0.160F; this.robeTailL.yRot = 0.000F; this.robeTailL.zRot = -0.180F;
        this.robeTailR.setPos(-4.20F, -0.50F, 1.40F); this.robeTailR.xRot = 0.160F; this.robeTailR.yRot = 0.000F; this.robeTailR.zRot = 0.180F;
        this.tail1.setPos(0.00F, -1.20F, 3.60F); this.tail1.xRot = -0.280F; this.tail1.yRot = 0.000F; this.tail1.zRot = 0.000F;
        this.tail2.setPos(0.00F, 0.00F, 6.40F); this.tail2.xRot = 0.180F; this.tail2.yRot = 0.000F; this.tail2.zRot = 0.000F;
        this.tail3.setPos(0.00F, 0.00F, 6.40F); this.tail3.xRot = 0.260F; this.tail3.yRot = 0.000F; this.tail3.zRot = 0.000F;
        this.chestCore.setPos(0.00F, -7.80F, -2.30F); this.chestCore.xRot = 0.000F; this.chestCore.yRot = 0.000F; this.chestCore.zRot = 0.780F;
        this.ribL1.setPos(5.60F, -10.40F, -3.20F); this.ribL1.xRot = 0.100F; this.ribL1.yRot = -0.360F; this.ribL1.zRot = 0.140F;
        this.ribL2.setPos(5.80F, -7.80F, -3.40F); this.ribL2.xRot = 0.040F; this.ribL2.yRot = -0.400F; this.ribL2.zRot = 0.020F;
        this.ribL3.setPos(5.20F, -5.00F, -3.10F); this.ribL3.xRot = -0.060F; this.ribL3.yRot = -0.320F; this.ribL3.zRot = -0.060F;
        this.ribR1.setPos(-5.60F, -10.40F, -3.20F); this.ribR1.xRot = 0.100F; this.ribR1.yRot = 0.360F; this.ribR1.zRot = -0.140F;
        this.ribR2.setPos(-5.80F, -7.80F, -3.40F); this.ribR2.xRot = 0.040F; this.ribR2.yRot = 0.400F; this.ribR2.zRot = -0.020F;
        this.ribR3.setPos(-5.20F, -5.00F, -3.10F); this.ribR3.xRot = -0.060F; this.ribR3.yRot = 0.320F; this.ribR3.zRot = 0.060F;
        this.spine1.setPos(0.00F, -12.80F, 3.20F); this.spine1.xRot = -0.650F; this.spine1.yRot = 0.000F; this.spine1.zRot = 0.000F;
        this.spine2.setPos(0.00F, -9.20F, 3.40F); this.spine2.xRot = -0.750F; this.spine2.yRot = 0.000F; this.spine2.zRot = 0.000F;
        this.spine3.setPos(0.00F, -5.60F, 3.30F); this.spine3.xRot = -0.820F; this.spine3.yRot = 0.000F; this.spine3.zRot = 0.000F;
        this.spine4.setPos(0.00F, -2.40F, 3.20F); this.spine4.xRot = -0.900F; this.spine4.yRot = 0.000F; this.spine4.zRot = 0.000F;
        this.headMain.setPos(0.60F, -14.40F, -0.60F); this.headMain.xRot = 0.040F; this.headMain.yRot = 0.060F; this.headMain.zRot = 0.080F;
        this.hatMid.setPos(0.00F, -8.20F, 0.40F); this.hatMid.xRot = -0.200F; this.hatMid.yRot = 0.000F; this.hatMid.zRot = 0.140F;
        this.hatTip.setPos(0.50F, -4.80F, 1.00F); this.hatTip.xRot = -0.480F; this.hatTip.yRot = 0.000F; this.hatTip.zRot = 0.260F;
        this.haloTop.setPos(0.00F, -14.80F, 3.00F); this.haloTop.xRot = 0.160F; this.haloTop.yRot = 0.000F; this.haloTop.zRot = 0.000F;
        this.haloL.setPos(6.80F, -10.50F, 2.80F); this.haloL.xRot = 0.140F; this.haloL.yRot = -0.180F; this.haloL.zRot = 0.560F;
        this.haloR.setPos(-6.80F, -10.50F, 2.80F); this.haloR.xRot = 0.140F; this.haloR.yRot = 0.180F; this.haloR.zRot = -0.560F;
        this.subNeck.setPos(-7.40F, -12.40F, -0.40F); this.subNeck.xRot = 0.160F; this.subNeck.yRot = -0.280F; this.subNeck.zRot = -0.640F;
        this.subHead.setPos(-0.60F, -4.80F, -1.00F); this.subHead.xRot = 0.160F; this.subHead.yRot = -0.300F; this.subHead.zRot = 0.340F;
        this.subHornL.setPos(2.20F, -4.00F, -2.00F); this.subHornL.xRot = 0.380F; this.subHornL.yRot = 0.280F; this.subHornL.zRot = 0.160F;
        this.subHornR.setPos(-2.20F, -4.00F, -2.00F); this.subHornR.xRot = 0.380F; this.subHornR.yRot = -0.280F; this.subHornR.zRot = -0.160F;
        this.subJaw.setPos(0.00F, 0.60F, -1.20F); this.subJaw.xRot = 0.440F; this.subJaw.yRot = 0.000F; this.subJaw.zRot = 0.000F;
        this.leftShoulder.setPos(5.80F, -12.80F, 0.00F); this.leftShoulder.xRot = 0.000F; this.leftShoulder.yRot = 0.000F; this.leftShoulder.zRot = -0.220F;
        this.leftArm.setPos(3.00F, 1.50F, 0.00F); this.leftArm.xRot = -0.750F; this.leftArm.yRot = 0.000F; this.leftArm.zRot = -0.080F;
        this.lanternPole.setPos(0.00F, 10.20F, -1.50F); this.lanternPole.xRot = 0.750F; this.lanternPole.yRot = 0.000F; this.lanternPole.zRot = 0.000F;
        this.lanternChain.setPos(0.00F, -9.50F, -5.00F); this.lanternChain.xRot = 0.000F; this.lanternChain.yRot = 0.000F; this.lanternChain.zRot = 0.000F;
        this.rightArmUpper.setPos(-6.20F, -8.50F, 0.20F); this.rightArmUpper.xRot = -0.280F; this.rightArmUpper.yRot = 0.000F; this.rightArmUpper.zRot = 0.240F;
        this.rightArmFore.setPos(-1.50F, 7.20F, -0.50F); this.rightArmFore.xRot = -0.650F; this.rightArmFore.yRot = 0.000F; this.rightArmFore.zRot = -0.080F;
        this.rightArmFore.visible = true;
        this.shardL.setPos(13.00F, -5.00F, -1.50F); this.shardL.xRot = 0.140F; this.shardL.yRot = -0.350F; this.shardL.zRot = 0.220F;
        this.shardR.setPos(-13.00F, -4.50F, -1.50F); this.shardR.xRot = -0.140F; this.shardR.yRot = 0.350F; this.shardR.zRot = -0.220F;

        // 1. 基础待机呼吸、主副双首凝视与沉重步态
        float breath = Mth.sin(ageInTicks * 0.08F);
        this.torso.xRot += breath * 0.025F;
        this.chestCore.zRot += ageInTicks * 0.035F;
        this.headMain.yRot += netHeadYaw * ((float) Math.PI / 180.0F) * 0.65F;
        this.headMain.xRot += headPitch * ((float) Math.PI / 180.0F) * 0.65F;
        this.hatTip.xRot += breath * 0.06F;

        // 右肩潜猎副颅呼吸咆哮张合
        this.subHead.yRot += Mth.sin(ageInTicks * 0.11F) * 0.08F;
        this.subJaw.xRot += 0.08F + Math.max(0.0F, Mth.sin(ageInTicks * 0.16F)) * 0.16F;

        // 反曲双腿与撕裂布摆沉重步态
        float stride = Mth.cos(limbSwing * 0.56F) * 0.68F * limbSwingAmount;
        float strideOpp = Mth.cos(limbSwing * 0.56F + (float) Math.PI) * 0.68F * limbSwingAmount;
        this.legLUpper.xRot += stride;
        this.legLLower.xRot -= stride * 0.55F;
        this.legRUpper.xRot += strideOpp;
        this.legRLower.xRot -= strideOpp * 0.55F;
        this.robeTailC.xRot += 0.08F * limbSwingAmount + breath * 0.04F;
        this.robeTailL.zRot -= 0.06F * breath;
        this.robeTailR.zRot += 0.06F * breath;

        // 三段甩尾与体侧悬浮双骨片
        this.tail1.yRot += Mth.sin(ageInTicks * 0.12F) * 0.14F;
        this.tail2.yRot += Mth.sin(ageInTicks * 0.12F - 0.9F) * 0.18F;
        this.tail3.yRot += Mth.sin(ageInTicks * 0.12F - 1.8F) * 0.24F;
        this.shardL.y += Mth.sin(ageInTicks * 0.10F) * 1.1F;
        this.shardR.y += Mth.cos(ageInTicks * 0.10F) * 1.1F;

        // 挥击重爪与提灯重力钟摆
        float attack = Mth.sin(this.attackTime * (float) Math.PI);
        this.rightArmUpper.xRot += stride * 0.45F - attack * 0.95F;
        this.rightArmFore.xRot -= attack * 0.55F;
        float leftLift = -0.75F + strideOpp * 0.25F + breath * 0.04F;
        this.leftArm.xRot = leftLift;
        this.lanternPole.xRot = -leftLift - 0.14F;
        this.lanternChain.xRot = Mth.sin(limbSwing * 0.56F) * 0.22F * limbSwingAmount + Mth.sin(ageInTicks * 0.10F) * 0.05F;
        this.lanternChain.zRot = Mth.cos(ageInTicks * 0.08F) * 0.08F;

        // 1.5. 独立死亡动画（优先接管，不与待机/破笼/锁血抢帧）
        float dpCheck = ShriekPhase2BFX.getBanishDissolveProgress(entity.getId());
        int p3Act = ShriekPhase3FX.getAmalgamActionType(entity.getId());
        if (p3Act == ShriekPhase3Visuals.ACTION_AMALGAM_DEATH || entity.deathTime > 0) {
            float deathP = p3Act == ShriekPhase3Visuals.ACTION_AMALGAM_DEATH
                    ? ShriekPhase3FX.getAmalgamActionProgress(entity.getId())
                    : Mth.clamp((entity.deathTime + (ageInTicks - entity.tickCount)) / 20.0F, 0.0F, 1.0F);
            applyDeathCollapseAnim(deathP, ageInTicks);
            return;
        }

        // 2. <33% 破笼裸核狂啸常驻态（非开场/退场期）：6 根暗铁肋骨常驻撑开 + 核心前突狂旋 + 火冠脉动
        boolean coreExposed = (entity.getMaxHealth() > 0.0F
                && (entity.getHealth() / entity.getMaxHealth()) <= 0.33F)
                || ShriekPhase3FX.isAmalgamCoreExposed(entity.getId());
        if (coreExposed && dpCheck < 0.0F && p3Act != ShriekPhase3Visuals.ACTION_AMALGAM_INTRO_ASSEMBLE) {
            float cageJitter = Mth.sin(ageInTicks * 0.55F) * 0.05F;
            this.ribL1.yRot -= 0.48F + cageJitter;
            this.ribL2.yRot -= 0.60F + cageJitter;
            this.ribL3.yRot -= 0.48F + cageJitter;
            this.ribR1.yRot += 0.48F + cageJitter;
            this.ribR2.yRot += 0.60F + cageJitter;
            this.ribR3.yRot += 0.48F + cageJitter;
            this.chestCore.z -= 1.25F;
            this.chestCore.zRot += ageInTicks * 0.090F;
            float haloLift = 1.2F + Mth.sin(ageInTicks * 0.22F) * 0.55F;
            this.haloTop.y -= haloLift;
            this.haloL.y -= haloLift * 0.85F;
            this.haloR.y -= haloLift * 0.85F;
        }

        // 2. Phase 3 开场拼装与分阶段蓄力技能动作槽
        if (p3Act != ShriekPhase3Visuals.ACTION_AMALGAM_NONE) {
            float p = ShriekPhase3FX.getAmalgamActionProgress(entity.getId());
            if (p3Act == ShriekPhase3Visuals.ACTION_AMALGAM_INTRO_ASSEMBLE) {
                applyIntroAssembleAnim(p, ageInTicks);
            } else if (p3Act == ShriekPhase3Visuals.ACTION_AMALGAM_CLAW_CLEAVE) {
                // 0..0.42 后扭蓄力 -> 0.42..0.68 猛劈横扫 -> 0.68..1.0 收势
                float w = p < 0.42F
                        ? -Mth.sin((p / 0.42F) * ((float) Math.PI * 0.5F)) * 0.72F
                        : (p < 0.68F
                        ? Mth.lerp((p - 0.42F) / 0.26F, -0.72F, 1.08F)
                        : Mth.lerp((p - 0.68F) / 0.32F, 1.08F, 0.0F));
                float swing = p < 0.42F ? (p / 0.42F) * 0.35F
                        : (p < 0.68F ? 1.0F : 1.0F - (p - 0.68F) / 0.32F);
                this.torso.yRot -= w * 0.62F;
                this.rightArmUpper.xRot -= 1.25F * swing;
                this.rightArmUpper.yRot += w * 0.85F;
                this.rightArmUpper.zRot += 0.48F * swing;
                this.rightArmFore.xRot -= 0.48F * swing;
            } else if (p3Act == ShriekPhase3Visuals.ACTION_AMALGAM_LANTERN_SLAM) {
                // 0..0.45 仰身高举提灯蓄势 -> 0.45..0.65 俯身重砸 -> 0.65..1.0 回正
                if (p < 0.45F) {
                    float w = Mth.sin((p / 0.45F) * ((float) Math.PI * 0.5F));
                    this.torso.xRot -= 0.22F * w;
                    this.leftArm.xRot -= 1.38F * w;
                    this.lanternPole.xRot += 0.45F * w;
                } else {
                    float slam = p < 0.65F
                            ? Mth.sin(((p - 0.45F) / 0.20F) * ((float) Math.PI * 0.5F))
                            : 1.0F - (p - 0.65F) / 0.35F;
                    this.torso.xRot += 0.46F * slam;
                    this.leftArm.xRot += 0.72F * slam;
                    this.lanternChain.xRot -= 0.62F * slam;
                }
            } else if (p3Act == ShriekPhase3Visuals.ACTION_AMALGAM_CORE_BURST) {
                // 0..0.62 蓄力撑笼暴核前摇（可打断窗口）-> 0.62..0.82 仰首狂爆 -> 0.82..1.0 回拢
                float open = p < 0.62F
                        ? Mth.sin((p / 0.62F) * ((float) Math.PI * 0.5F))
                        : (p < 0.82F ? 1.0F : 1.0F - (p - 0.82F) / 0.18F);
                float vib = p < 0.62F ? Mth.sin(ageInTicks * 1.45F) * 0.08F : 0.0F;
                float burstFlare = (p >= 0.62F && p <= 0.82F)
                        ? Mth.sin(((p - 0.62F) / 0.20F) * (float) Math.PI)
                        : 0.0F;
                this.torso.xRot += burstFlare * 0.42F - 0.30F * open;
                this.ribL1.yRot -= (0.76F + vib) * open + 0.18F * burstFlare;
                this.ribL2.yRot -= (0.88F + vib) * open + 0.22F * burstFlare;
                this.ribL3.yRot -= (0.76F + vib) * open + 0.18F * burstFlare;
                this.ribR1.yRot += (0.76F + vib) * open + 0.18F * burstFlare;
                this.ribR2.yRot += (0.88F + vib) * open + 0.22F * burstFlare;
                this.ribR3.yRot += (0.76F + vib) * open + 0.18F * burstFlare;
                this.chestCore.z -= 2.2F * open + 0.6F * burstFlare;
                this.chestCore.zRot += ageInTicks * 0.22F * open;
                this.headMain.xRot -= 0.48F * open + 0.25F * burstFlare;
                this.subHead.xRot -= 0.42F * burstFlare;
                this.subJaw.xRot += 0.65F * burstFlare;
                this.leftArm.zRot -= 0.62F * burstFlare;
                this.rightArmUpper.zRot += 0.62F * burstFlare;
                this.soulTint = Math.max(this.soulTint, 0.55F * Math.max(open * 0.6F, burstFlare));
            } else if (p3Act == ShriekPhase3Visuals.ACTION_AMALGAM_SUBHEAD_BITE) {
                // 0..0.35 后仰蓄颌 -> 0.35..0.62 猛扑合颌咬下 -> 0.62..1.0 缩回
                if (p < 0.35F) {
                    float w = p / 0.35F;
                    this.subNeck.xRot -= 0.25F * w;
                    this.subJaw.xRot += 0.72F * w;
                } else if (p < 0.62F) {
                    float bite = (p - 0.35F) / 0.27F;
                    this.subNeck.xRot += 0.65F * bite;
                    this.subNeck.zRot += 0.48F * bite;
                    this.subHead.xRot -= 0.24F * bite;
                    this.subJaw.xRot += 0.72F * (1.0F - bite);
                } else {
                    float rec = 1.0F - (p - 0.62F) / 0.38F;
                    this.subNeck.xRot += 0.40F * rec;
                    this.subNeck.zRot += 0.48F * rec;
                }
            } else if (p3Act == ShriekPhase3Visuals.ACTION_AMALGAM_VOID_SCREAM) {
                // 远程虚空尖啸：右肩兽首前探昂首、双耳后压、下颌极大张裂震颤
                float e = Mth.sin(p * (float) Math.PI);
                float screamVib = Mth.sin(ageInTicks * 1.9F) * 0.12F;
                this.torso.yRot += 0.34F * e;
                this.headMain.yRot -= 0.25F * e;
                this.subNeck.z -= 3.2F * e;
                this.subNeck.y -= 1.8F * e;
                this.subNeck.xRot -= 0.42F * e;
                this.subNeck.zRot += 0.46F * e;
                this.subHead.xRot -= 0.34F * e;
                this.subHornL.xRot -= 0.48F * e;
                this.subHornR.xRot -= 0.48F * e;
                this.subJaw.xRot += (1.18F + screamVib) * e;
                this.soulTint = Math.max(this.soulTint, 0.30F * e);
            } else if (p3Act == ShriekPhase3Visuals.ACTION_AMALGAM_CORE_STAGGER) {
                // 破核打断硬直：跪沉低头、双臂下垂、6 肋外翻露核抽颤
                float e = Mth.sin(p * (float) Math.PI);
                float shudder = Mth.sin(ageInTicks * 1.35F) * 0.06F;
                this.root.y += 3.2F * e;
                this.torso.xRot += (0.55F + shudder) * e;
                this.headMain.xRot += 0.58F * e;
                this.subHead.xRot += 0.42F * e;
                this.leftArm.xRot += 0.65F * e;
                this.rightArmUpper.xRot += 0.65F * e;
                this.ribL1.yRot -= 0.85F * e;
                this.ribL2.yRot -= 0.95F * e;
                this.ribL3.yRot -= 0.85F * e;
                this.ribR1.yRot += 0.85F * e;
                this.ribR2.yRot += 0.95F * e;
                this.ribR3.yRot += 0.85F * e;
                this.chestCore.z -= 1.8F * e;
                this.soulTint = Math.max(this.soulTint, 0.45F * e);
            } else if (p3Act == ShriekPhase3Visuals.ACTION_AMALGAM_CLAW_GRAB) {
                // V19.4 实心巨爪脱鞘衔接（26 ticks 三拍节奏）：0..0.12 后蓄 -> 0.12..0.88 右前臂脱鞘隐身（由 3D 实心骨铁飞爪无缝接管） -> 0.88..1.00 收臂归鞘
                if (p < 0.12F) {
                    float w = p / 0.12F;
                    this.torso.yRot -= 0.34F * w;
                    this.rightArmUpper.xRot += 0.32F * w;
                    this.rightArmUpper.zRot += 0.28F * w;
                } else {
                    if (p <= 0.88F) {
                        this.rightArmFore.visible = false;
                    }
                    if (p < 0.46F) {
                        float ext = Mth.sin(((p - 0.12F) / 0.34F) * ((float) Math.PI * 0.5F));
                        this.torso.yRot += 0.22F * ext;
                        this.rightArmUpper.xRot -= 1.38F * ext;
                        this.rightArmUpper.yRot -= 0.18F * ext;
                    } else if (p <= 0.88F) {
                        float pull = (p - 0.46F) / 0.42F;
                        float swing = Mth.sin(pull * (float) Math.PI);
                        this.torso.yRot -= 0.78F * swing;
                        this.rightArmUpper.xRot -= 1.15F * (1.0F - pull * 0.55F);
                        this.rightArmUpper.yRot += 0.85F * swing;
                    } else {
                        float rec = 1.0F - (p - 0.88F) / 0.12F;
                        this.torso.yRot -= 0.18F * rec;
                        this.rightArmUpper.xRot -= 0.40F * rec;
                    }
                }
            } else if (p3Act == ShriekPhase3Visuals.ACTION_AMALGAM_LANTERN_SUMMON) {
                // 提灯唤灵：左臂高举摇铃唤魂、三断碑光环上浮旋转、主颅低吟
                float e = Mth.sin(p * (float) Math.PI);
                float sway = Mth.sin(ageInTicks * 0.72F) * 0.24F * e;
                this.leftShoulder.zRot -= 0.28F * e;
                this.leftArm.xRot = -2.15F * e + (1.0F - e) * this.leftArm.xRot;
                this.lanternPole.xRot = 1.45F * e + sway * 0.45F;
                this.lanternChain.xRot += sway * 1.4F;
                this.lanternChain.zRot += Mth.cos(ageInTicks * 0.65F) * 0.35F * e;
                this.haloTop.y -= 2.2F * e;
                this.haloL.y -= 1.8F * e;
                this.haloR.y -= 1.8F * e;
                this.haloTop.yRot += ageInTicks * 0.16F * e;
                this.headMain.xRot += 0.28F * e;
                this.soulTint = Math.max(this.soulTint, 0.32F * e);
            } else if (p3Act == ShriekPhase3Visuals.ACTION_AMALGAM_CORE_LASER) {
                // 33% 胸口持续扫射激光：0..0.25 蓄能锁敌 -> 0.25..0.90 强力射束抵后坐 -> 0.90..1.0 收束
                float open = p < 0.25F
                        ? Mth.sin((p / 0.25F) * ((float) Math.PI * 0.5F))
                        : (p < 0.90F ? 1.0F : 1.0F - (p - 0.90F) / 0.10F);
                boolean firing = p >= 0.25F && p < 0.90F;
                float vib = firing ? Mth.sin(ageInTicks * 2.4F) * 0.06F : Mth.sin(ageInTicks * 1.5F) * 0.04F;
                this.torso.xRot -= (firing ? 0.34F : 0.20F) * open + vib * 0.4F;
                this.ribL1.yRot -= (0.90F + vib) * open;
                this.ribL2.yRot -= (1.02F + vib) * open;
                this.ribL3.yRot -= (0.90F + vib) * open;
                this.ribR1.yRot += (0.90F + vib) * open;
                this.ribR2.yRot += (1.02F + vib) * open;
                this.ribR3.yRot += (0.90F + vib) * open;
                this.chestCore.z -= (firing ? 2.6F : 2.1F) * open;
                this.chestCore.zRot += ageInTicks * (firing ? 0.36F : 0.18F) * open;
                if (firing) {
                    this.leftArm.xRot += 0.48F * open;
                    this.leftArm.zRot -= 0.58F * open;
                    this.rightArmUpper.xRot += 0.48F * open;
                    this.rightArmUpper.zRot += 0.58F * open;
                    this.headMain.xRot -= 0.52F * open;
                    this.subHead.xRot -= 0.36F * open;
                    this.subJaw.xRot += 0.54F * open;
                }
                this.soulTint = Math.max(this.soulTint, (firing ? 0.42F : 0.28F) * open);
            } else if (p3Act == ShriekPhase3Visuals.ACTION_AMALGAM_PHASE_LOCK) {
                // 66%/33% 破钉锁血 7 秒无敌转阶段：0..0.28 破钉炸裂怒吼 -> 0.28..1.00 悬浮威压护盾
                if (p < 0.28F) {
                    float roar = Mth.sin((p / 0.28F) * (float) Math.PI);
                    this.torso.xRot -= 0.36F * roar;
                    this.headMain.xRot -= 0.56F * roar;
                    this.subHead.xRot -= 0.44F * roar;
                    this.subJaw.xRot += 0.85F * roar;
                    this.leftArm.zRot -= 0.82F * roar;
                    this.rightArmUpper.zRot += 0.82F * roar;
                    this.ribL2.yRot -= 0.68F * roar;
                    this.ribR2.yRot += 0.68F * roar;
                    this.soulTint = Math.max(this.soulTint, 0.62F * roar);
                } else {
                    float hold = p < 0.90F ? 1.0F : (1.0F - (p - 0.90F) / 0.10F);
                    this.root.y -= (1.4F + Mth.sin(ageInTicks * 0.24F) * 0.5F) * hold;
                    this.haloTop.y -= 2.4F * hold;
                    this.haloL.y -= 2.0F * hold;
                    this.haloR.y -= 2.0F * hold;
                    this.haloTop.yRot += ageInTicks * 0.14F * hold;
                    this.leftArm.zRot -= 0.32F * hold;
                    this.rightArmUpper.zRot += 0.32F * hold;
                    this.soulTint = Math.max(this.soulTint, 0.24F * hold);
                }
            } else if (p3Act == ShriekPhase3Visuals.ACTION_AMALGAM_EVADE) {
                // 侧滑幽步闪避：躯干大幅侧倾压低 + 双臂内收
                float e = Mth.sin(p * (float) Math.PI);
                this.root.y += 2.2F * e;
                this.torso.zRot += 0.42F * e;
                this.torso.xRot += 0.18F * e;
                this.leftArm.zRot += 0.34F * e;
                this.rightArmUpper.zRot -= 0.34F * e;
                this.soulTint = Math.max(this.soulTint, 0.45F * e);
            } else if (p3Act == ShriekPhase3Visuals.ACTION_AMALGAM_AMBUSH) {
                // 暗影突袭：0..0.35 低伏蓄势 -> 0.35..1.00 猛扑挥爪
                if (p < 0.35F) {
                    float w = p / 0.35F;
                    this.root.y += 2.8F * w;
                    this.torso.xRot += 0.44F * w;
                    this.rightArmUpper.xRot += 0.55F * w;
                    this.subJaw.xRot += 0.68F * w;
                } else {
                    float dash = 1.0F - (p - 0.35F) / 0.65F;
                    this.torso.xRot -= 0.18F * dash;
                    this.rightArmUpper.xRot -= 1.38F * dash;
                    this.rightArmUpper.yRot += 0.42F * dash;
                    this.rightArmFore.xRot -= 0.48F * dash;
                    this.soulTint = Math.max(this.soulTint, 0.48F * dash);
                }
            }
        }

        // 3. 兼容 Phase 2B 通用「魂归幽冥」退场消散
        float dp = dpCheck;
        if (dp >= 0.0F) {
            this.renderAlpha = Mth.clamp(1.0F - dp * dp, 0.0F, 1.0F);
            this.soulTint = Math.max(this.soulTint, dp);
            this.headMain.xRot -= 0.35F * dp;
            this.subHead.xRot -= 0.35F * dp;
            this.leftArm.zRot -= 0.35F * dp;
            this.rightArmUpper.zRot += 0.35F * dp;
        }
    }

    /**
     * 1B 三魂撕裂现场拼接开场动画（60 ticks）：
     * 0.00~0.34 散飞裂解抽扯 -> 0.34~0.72 三拍卡榫咬合 -> 0.72~1.00 砸地双首战吼。
     */
    private void applyIntroAssembleAnim(float p, float ageTicks) {
        float jitter = Mth.sin(ageTicks * 1.9F);
        if (p < 0.72F) {
            this.renderAlpha = Mth.clamp(0.28F + (p / 0.55F) * 0.72F, 0.28F, 1.0F);
            this.soulTint = Mth.clamp(1.0F - p / 0.72F, 0.0F, 1.0F) * 0.75F;
        }

        // 第 1 拍：下盘与躯干铁笼肋合拢 (0.34..0.50)
        float b1 = Mth.clamp((p - 0.34F) / 0.16F, 0.0F, 1.0F);
        float spread1 = 1.0F - easeOutBack(b1);
        this.root.y -= 10.0F * spread1;
        this.legLUpper.x += 12.0F * spread1;
        this.legLUpper.y -= 5.5F * spread1;
        this.legLUpper.zRot -= 0.42F * spread1;
        this.legLLower.xRot += 0.48F * spread1;
        this.legRUpper.x -= 12.0F * spread1;
        this.legRUpper.y -= 5.5F * spread1;
        this.legRUpper.zRot += 0.42F * spread1;
        this.legRLower.xRot += 0.48F * spread1;
        this.ribL1.x += 10.0F * spread1; this.ribL1.yRot -= 0.8F * spread1;
        this.ribL2.x += 12.0F * spread1; this.ribL2.yRot -= 0.9F * spread1;
        this.ribL3.x += 10.0F * spread1; this.ribL3.yRot -= 0.8F * spread1;
        this.ribR1.x -= 10.0F * spread1; this.ribR1.yRot += 0.8F * spread1;
        this.ribR2.x -= 12.0F * spread1; this.ribR2.yRot += 0.9F * spread1;
        this.ribR3.x -= 10.0F * spread1; this.ribR3.yRot += 0.8F * spread1;

        // 第 2 拍：左右畸变臂与右肩潜猎兽首砸入 (0.46..0.62)
        float b2 = Mth.clamp((p - 0.46F) / 0.16F, 0.0F, 1.0F);
        float spread2 = 1.0F - easeOutBack(b2);
        this.leftShoulder.x += 18.0F * spread2;
        this.leftShoulder.y -= (14.0F + jitter * 1.4F) * spread2;
        this.leftShoulder.zRot -= 0.7F * spread2;
        this.rightArmUpper.x -= 18.0F * spread2;
        this.rightArmUpper.y -= (12.0F - jitter * 1.4F) * spread2;
        this.rightArmUpper.zRot += 0.7F * spread2;
        this.subNeck.x -= 16.0F * spread2;
        this.subNeck.y -= 18.0F * spread2;
        this.subJaw.xRot += 0.5F * spread2;

        // 第 3 拍：分裂主颅、巫帽与三断碑光环扣顶 (0.58..0.72)
        float b3 = Mth.clamp((p - 0.58F) / 0.14F, 0.0F, 1.0F);
        float spread3 = 1.0F - easeOutBack(b3);
        this.headMain.y -= (20.0F + jitter * 1.2F) * spread3;
        this.hatMid.y -= 10.0F * spread3;
        this.haloTop.y -= 14.0F * spread3;
        this.haloL.x += 10.0F * spread3;
        this.haloR.x -= 10.0F * spread3;
        this.tail1.z += 12.0F * spread3;

        // 0.72..1.00 砸地重震双首齐啸
        if (p >= 0.72F) {
            float roarP = (p - 0.72F) / 0.28F;
            float roar = Mth.sin(roarP * (float) Math.PI);
            this.root.y += Mth.sin(roarP * (float) Math.PI * 2.0F) * 1.5F;
            this.torso.xRot -= 0.22F * roar;
            this.headMain.xRot -= 0.42F * roar;
            this.subHead.xRot -= 0.35F * roar;
            this.subJaw.xRot += 0.58F * roar;
            this.leftArm.xRot -= 0.65F * roar;
            this.leftArm.zRot -= 0.45F * roar;
            this.rightArmUpper.xRot -= 0.35F * roar;
            this.rightArmUpper.zRot += 0.45F * roar;
        }
    }

    private static float easeOutBack(float t) {
        float c1 = 1.70158F;
        float c3 = c1 + 1.0F;
        float tm1 = t - 1.0F;
        return 1.0F + c3 * tm1 * tm1 * tm1 + c1 * tm1 * tm1;
    }

    public float getCoreGlowIntensity() {
        return this.coreGlowIntensity;
    }

    public float getRenderAlpha() {
        return this.renderAlpha;
    }

    /**
     * 55 ticks 独立死亡崩塌演出：
     * 0.00~0.30 核爆过载崩肋仰啸 -> 0.30~0.72 核心彻底熄灭、42 骨骼逐节脱榫坠地 -> 0.72~1.00 魂灰消散。
     */
    private void applyDeathCollapseAnim(float p, float ageTicks) {
        if (p < 0.30F) {
            float k = p / 0.30F;
            float twitch = Mth.sin(ageTicks * 2.1F);
            this.coreGlowIntensity = 0.25F + 0.75F * Math.abs(Mth.cos(ageTicks * 1.85F));
            this.torso.xRot -= 0.32F * k + twitch * 0.08F;
            this.ribL1.yRot -= 0.92F * k;
            this.ribL2.yRot -= 1.06F * k;
            this.ribL3.yRot -= 0.92F * k;
            this.ribR1.yRot += 0.92F * k;
            this.ribR2.yRot += 1.06F * k;
            this.ribR3.yRot += 0.92F * k;
            this.chestCore.z -= 2.4F * k + twitch * 0.5F;
            this.chestCore.zRot += ageTicks * 0.45F;
            this.headMain.xRot -= 0.55F * k;
            this.subHead.xRot -= 0.46F * k;
            this.subJaw.xRot += 0.95F * k;
            this.leftArm.xRot -= 0.55F * k;
            this.leftArm.zRot -= 0.65F * k;
            this.rightArmUpper.xRot -= 0.45F * k;
            this.rightArmUpper.zRot += 0.65F * k;
            this.soulTint = 0.35F * k;
        } else if (p < 0.72F) {
            float k = (p - 0.30F) / 0.42F;
            float fall = k * k;
            this.coreGlowIntensity = Mth.clamp((1.0F - k * 2.0F) * 0.55F, 0.0F, 0.55F);
            this.soulTint = 0.35F + 0.25F * k;

            // 下盘跪塌、躯干前瘫、铁肋崩折垂落
            this.root.y += 13.5F * fall;
            this.legLUpper.xRot -= 1.05F * fall;
            this.legLLower.xRot += 1.72F * fall;
            this.legRUpper.xRot -= 0.95F * fall;
            this.legRLower.xRot += 1.65F * fall;
            this.torso.xRot += 0.96F * fall;
            this.torso.zRot -= 0.14F * fall;

            this.ribL1.yRot -= 0.95F; this.ribL1.zRot -= 0.62F * fall;
            this.ribL2.yRot -= 1.08F; this.ribL2.zRot -= 0.75F * fall;
            this.ribL3.yRot -= 0.95F; this.ribL3.zRot -= 0.62F * fall;
            this.ribR1.yRot += 0.95F; this.ribR1.zRot += 0.62F * fall;
            this.ribR2.yRot += 1.08F; this.ribR2.zRot += 0.75F * fall;
            this.ribR3.yRot += 0.95F; this.ribR3.zRot += 0.62F * fall;
            this.chestCore.z -= 2.4F - 1.2F * fall;
            this.chestCore.y += 3.2F * fall;

            // 双首、帽冠、三断碑、左右臂与双悬骨片逐节脱榫坠地
            this.headMain.y += 5.0F * fall;
            this.headMain.xRot += 0.95F * fall;
            this.headMain.zRot += 0.38F * fall;
            this.hatMid.xRot += 0.45F * fall;
            this.hatTip.xRot += 0.52F * fall;

            this.subNeck.x -= 4.5F * fall;
            this.subNeck.y += 8.0F * fall;
            this.subNeck.zRot -= 0.65F * fall;
            this.subJaw.xRot += 0.78F * (1.0F - fall * 0.4F);

            this.leftShoulder.x += 5.5F * fall;
            this.leftShoulder.y += 9.5F * fall;
            this.leftArm.xRot = Mth.lerp(fall, this.leftArm.xRot, 0.32F);
            this.leftArm.zRot -= 0.95F * fall;
            this.lanternPole.xRot += 0.65F * fall;
            this.lanternChain.zRot += 0.85F * fall;

            this.rightArmUpper.x -= 5.0F * fall;
            this.rightArmUpper.y += 8.5F * fall;
            this.rightArmUpper.xRot += 0.58F * fall;
            this.rightArmUpper.zRot += 0.88F * fall;
            this.rightArmFore.xRot += 0.65F * fall;

            this.haloTop.y += 20.0F * fall;
            this.haloTop.xRot += 1.25F * fall;
            this.haloL.x += 5.0F * fall; this.haloL.y += 18.0F * fall; this.haloL.zRot += 0.95F * fall;
            this.haloR.x -= 5.0F * fall; this.haloR.y += 18.0F * fall; this.haloR.zRot -= 0.95F * fall;
            this.shardL.x += 4.0F * fall; this.shardL.y += 17.0F * fall; this.shardL.zRot += 1.15F * fall;
            this.shardR.x -= 4.0F * fall; this.shardR.y += 17.0F * fall; this.shardR.zRot -= 1.15F * fall;
            this.tail1.xRot += 0.55F * fall;
            this.tail2.xRot += 0.42F * fall;
            this.tail3.xRot += 0.45F * fall;
        } else {
            // 0.72~1.00：保持散架倒地姿势并化灰消散
            float fadeK = Mth.clamp((p - 0.72F) / 0.28F, 0.0F, 1.0F);
            this.coreGlowIntensity = 0.0F;
            this.renderAlpha = Mth.clamp(1.0F - fadeK, 0.0F, 1.0F);
            this.soulTint = 0.60F + 0.25F * fadeK;

            this.root.y += 13.5F - fadeK * 2.5F;
            this.legLUpper.xRot -= 1.05F; this.legLLower.xRot += 1.72F;
            this.legRUpper.xRot -= 0.95F; this.legRLower.xRot += 1.65F;
            this.torso.xRot += 0.96F; this.torso.zRot -= 0.14F;
            this.ribL1.yRot -= 0.95F; this.ribL1.zRot -= 0.62F;
            this.ribL2.yRot -= 1.08F; this.ribL2.zRot -= 0.75F;
            this.ribL3.yRot -= 0.95F; this.ribL3.zRot -= 0.62F;
            this.ribR1.yRot += 0.95F; this.ribR1.zRot += 0.62F;
            this.ribR2.yRot += 1.08F; this.ribR2.zRot += 0.75F;
            this.ribR3.yRot += 0.95F; this.ribR3.zRot += 0.62F;
            this.chestCore.z -= 1.2F; this.chestCore.y += 3.2F;
            this.headMain.y += 5.0F; this.headMain.xRot += 0.95F; this.headMain.zRot += 0.38F;
            this.hatMid.xRot += 0.45F; this.hatTip.xRot += 0.52F;
            this.subNeck.x -= 4.5F; this.subNeck.y += 8.0F; this.subNeck.zRot -= 0.65F;
            this.subJaw.xRot += 0.468F;
            this.leftShoulder.x += 5.5F; this.leftShoulder.y += 9.5F;
            this.leftArm.xRot = 0.32F; this.leftArm.zRot -= 0.95F;
            this.lanternPole.xRot += 0.65F;
            this.lanternChain.zRot += 0.85F;
            this.rightArmUpper.x -= 5.0F; this.rightArmUpper.y += 8.5F;
            this.rightArmUpper.xRot += 0.58F; this.rightArmUpper.zRot += 0.88F;
            this.rightArmFore.xRot += 0.65F;
            this.haloTop.y += 20.0F; this.haloTop.xRot += 1.25F;
            this.haloL.x += 5.0F; this.haloL.y += 18.0F; this.haloL.zRot += 0.95F;
            this.haloR.x -= 5.0F; this.haloR.y += 18.0F; this.haloR.zRot -= 0.95F;
            this.shardL.x += 4.0F; this.shardL.y += 17.0F; this.shardL.zRot += 1.15F;
            this.shardR.x -= 4.0F; this.shardR.y += 17.0F; this.shardR.zRot -= 1.15F;
            this.tail1.xRot += 0.55F;
            this.tail2.xRot += 0.42F;
            this.tail3.xRot += 0.45F;
        }
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight,
                               int packedOverlay, float red, float green, float blue, float alpha) {
        float finalAlpha = alpha * this.renderAlpha;
        if (finalAlpha <= 0.01F) {
            return;
        }
        float cr = Mth.clamp(red * (1.0F - 0.48F * this.soulTint), 0.0F, 1.0F);
        float cg = Mth.clamp(green * (1.0F + 0.10F * this.soulTint), 0.0F, 1.0F);
        float cb = Mth.clamp(blue * (1.0F + 0.22F * this.soulTint), 0.0F, 1.0F);
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, cr, cg, cb, finalAlpha);
    }
}
