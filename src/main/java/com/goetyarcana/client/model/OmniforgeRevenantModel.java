package com.goetyarcana.client.model;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.OmniforgeAttack;
import com.goetyarcana.entity.OmniforgeRevenantEntity;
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
 * TODO 10 终极 Boss「万法织骸（Omniforge Revenant）」多形态原生 3D 雕塑模型（256x256）。
 * <p>同一骨架内按 phase/state 实时切换 P1 苍月神使 / P2-P3 裂骨诡律 / P4-P7 霜烬双极 / P8 万法圣环 / 逆仪放逐锁链。</p>
 */
public class OmniforgeRevenantModel extends EntityModel<OmniforgeRevenantEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "omniforge_revenant"), "main");

    private final ModelPart root;
    private final ModelPart formHerald;
    private final ModelPart heraldTorso;
    private final ModelPart heraldSkirt;
    private final ModelPart heraldHead;
    private final ModelPart heraldArmR;
    private final ModelPart heraldArmL;
    private final ModelPart heraldHalo;
    private final ModelPart heraldBoneArms;
    private final ModelPart heraldMaskShards;

    private final ModelPart formRiven;
    private final ModelPart rivenTorso;
    private final ModelPart rivenHead;
    private final ModelPart rivenArmL;
    private final ModelPart rivenArmR;
    private final ModelPart rivenWingL;
    private final ModelPart rivenWingR;

    private final ModelPart formFinal;
    private final ModelPart finalCore;
    private final ModelPart finalCrown;
    private final ModelPart finalLimbs;
    private final ModelPart finalRing;
    private final ModelPart finalTendrils;

    private final ModelPart banishRig;

    public OmniforgeRevenantModel(ModelPart baked) {
        this.root = baked.getChild("omniforge_root");
        this.formHerald = this.root.getChild("form_herald");
        this.heraldTorso = this.formHerald.getChild("herald_torso");
        this.heraldSkirt = this.heraldTorso.getChild("herald_skirt");
        this.heraldHead = this.heraldTorso.getChild("herald_head");
        this.heraldArmR = this.heraldTorso.getChild("herald_arm_r");
        this.heraldArmL = this.heraldTorso.getChild("herald_arm_l");
        this.heraldHalo = this.heraldTorso.getChild("herald_halo");
        this.heraldBoneArms = this.heraldTorso.getChild("herald_bone_arms");
        this.heraldMaskShards = this.heraldTorso.getChild("herald_mask_shards");

        this.formRiven = this.root.getChild("form_riven");
        this.rivenTorso = this.formRiven.getChild("riven_torso");
        this.rivenHead = this.rivenTorso.getChild("riven_head");
        this.rivenArmL = this.rivenTorso.getChild("riven_arm_l");
        this.rivenArmR = this.rivenTorso.getChild("riven_arm_r");
        this.rivenWingL = this.rivenTorso.getChild("riven_wing_l");
        this.rivenWingR = this.rivenTorso.getChild("riven_wing_r");

        this.formFinal = this.root.getChild("form_final");
        this.finalCore = this.formFinal.getChild("final_core");
        this.finalCrown = this.formFinal.getChild("final_crown");
        this.finalLimbs = this.formFinal.getChild("final_limbs");
        this.finalRing = this.formFinal.getChild("final_ring");
        this.finalTendrils = this.formFinal.getChild("final_tendrils");

        this.banishRig = this.root.getChild("banish_rig");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition partDef = mesh.getRoot();
        PartDefinition p_omniforge_root = partDef.addOrReplaceChild("omniforge_root",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_form_herald = p_omniforge_root.addOrReplaceChild("form_herald",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_torso = p_form_herald.addOrReplaceChild("herald_torso",
                CubeListBuilder.create()
                        .texOffs(217, 1).addBox(-5.0F, -8.0F, -3.0F, 10.0F, 14.0F, 6.0F)
                        .texOffs(215, 67).addBox(-4.0F, 6.0F, -3.0F, 8.0F, 6.0F, 5.0F)
                        .texOffs(53, 113).addBox(-2.0F, -5.0F, -4.0F, 4.0F, 7.0F, 1.0F)
                        .texOffs(30, 83).addBox(-3.0F, -6.0F, -4.0F, 1.0F, 9.0F, 1.0F)
                        .texOffs(35, 83).addBox(2.0F, -6.0F, -4.0F, 1.0F, 9.0F, 1.0F)
                        .texOffs(108, 95).addBox(-4.0F, -9.0F, -3.0F, 8.0F, 2.0F, 6.0F)
                        .texOffs(53, 67).addBox(-11.0F, -9.0F, -4.0F, 6.0F, 4.0F, 8.0F)
                        .texOffs(71, 113).addBox(-12.0F, -10.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                        .texOffs(82, 67).addBox(5.0F, -9.0F, -4.0F, 6.0F, 4.0F, 8.0F)
                        .texOffs(88, 113).addBox(8.0F, -10.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, -4.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_skirt = p_herald_torso.addOrReplaceChild("herald_skirt",
                CubeListBuilder.create()
                        .texOffs(117, 46).addBox(-5.0F, 0.0F, -4.0F, 4.0F, 16.0F, 2.0F)
                        .texOffs(130, 46).addBox(1.0F, 0.0F, -4.0F, 4.0F, 16.0F, 2.0F)
                        .texOffs(24, 67).addBox(-2.0F, 0.0F, -4.0F, 4.0F, 14.0F, 1.0F)
                        .texOffs(178, 1).addBox(-6.0F, 0.0F, -2.0F, 2.0F, 17.0F, 5.0F)
                        .texOffs(193, 1).addBox(4.0F, 0.0F, -2.0F, 2.0F, 17.0F, 5.0F)
                        .texOffs(60, 46).addBox(-5.0F, 0.0F, 3.0F, 10.0F, 17.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 10.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_head = p_herald_torso.addOrReplaceChild("herald_head",
                CubeListBuilder.create()
                        .texOffs(152, 46).addBox(-4.0F, -9.0F, -4.0F, 8.0F, 9.0F, 8.0F)
                        .texOffs(222, 104).addBox(-3.0F, -8.0F, -5.0F, 6.0F, 7.0F, 1.0F)
                        .texOffs(206, 67).addBox(-1.0F, -19.0F, -2.0F, 2.0F, 10.0F, 2.0F)
                        .texOffs(82, 150).addBox(-1.0F, -16.0F, -3.0F, 2.0F, 2.0F, 1.0F)
                        .texOffs(129, 83).addBox(-4.0F, -15.0F, -2.0F, 2.0F, 7.0F, 2.0F)
                        .texOffs(138, 83).addBox(2.0F, -15.0F, -2.0F, 2.0F, 7.0F, 2.0F)
                        .texOffs(193, 113).addBox(-6.0F, -13.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                        .texOffs(202, 113).addBox(4.0F, -13.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -9.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_arm_r = p_herald_torso.addOrReplaceChild("herald_arm_r",
                CubeListBuilder.create()
                        .texOffs(198, 46).addBox(-3.0F, -1.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                        .texOffs(40, 83).addBox(-4.0F, 9.0F, -3.0F, 5.0F, 4.0F, 5.0F)
                        .texOffs(1, 1).addBox(-3.0F, -18.0F, -8.0F, 2.0F, 42.0F, 2.0F)
                        .texOffs(164, 95).addBox(-5.0F, -24.0F, -10.0F, 6.0F, 2.0F, 6.0F)
                        .texOffs(242, 67).addBox(-6.0F, -22.0F, -9.0F, 2.0F, 7.0F, 4.0F)
                        .texOffs(1, 83).addBox(0.0F, -22.0F, -9.0F, 2.0F, 7.0F, 4.0F)
                        .texOffs(189, 95).addBox(-4.0F, -22.0F, -9.0F, 4.0F, 4.0F, 4.0F)
                , PartPose.offsetAndRotation(-8.0F, -5.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_arm_l = p_herald_torso.addOrReplaceChild("herald_arm_l",
                CubeListBuilder.create()
                        .texOffs(215, 46).addBox(-1.0F, -1.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                        .texOffs(61, 83).addBox(-1.0F, 9.0F, -3.0F, 5.0F, 4.0F, 5.0F)
                        .texOffs(96, 129).addBox(-1.0F, 5.0F, -9.0F, 4.0F, 1.0F, 4.0F)
                        .texOffs(222, 145).addBox(0.0F, 2.0F, -8.0F, 2.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(8.0F, -5.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_halo = p_herald_torso.addOrReplaceChild("herald_halo",
                CubeListBuilder.create()
                        .texOffs(105, 113).addBox(11.0F, -3.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(116, 113).addBox(7.0F, 5.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(127, 113).addBox(-1.0F, 9.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(138, 113).addBox(-9.0F, 5.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(149, 113).addBox(-13.0F, -3.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(160, 113).addBox(-9.0F, -11.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(171, 113).addBox(-1.0F, -15.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(182, 113).addBox(7.0F, -11.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -6.0F, 6.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_bone_arms = p_herald_torso.addOrReplaceChild("herald_bone_arms",
                CubeListBuilder.create()
                        .texOffs(157, 129).addBox(-20.0F, -4.0F, -1.0F, 14.0F, 2.0F, 2.0F)
                        .texOffs(237, 104).addBox(-23.0F, -6.0F, -3.0F, 3.0F, 5.0F, 3.0F)
                        .texOffs(223, 129).addBox(-18.0F, 4.0F, -1.0F, 12.0F, 2.0F, 2.0F)
                        .texOffs(1, 113).addBox(-21.0F, 2.0F, -3.0F, 3.0F, 5.0F, 3.0F)
                        .texOffs(190, 129).addBox(6.0F, -4.0F, -1.0F, 14.0F, 2.0F, 2.0F)
                        .texOffs(14, 113).addBox(20.0F, -6.0F, -3.0F, 3.0F, 5.0F, 3.0F)
                        .texOffs(1, 135).addBox(6.0F, 4.0F, -1.0F, 12.0F, 2.0F, 2.0F)
                        .texOffs(27, 113).addBox(18.0F, 2.0F, -3.0F, 3.0F, 5.0F, 3.0F)
                , PartPose.offsetAndRotation(0.0F, -3.0F, 4.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_mask_shards = p_herald_torso.addOrReplaceChild("herald_mask_shards",
                CubeListBuilder.create()
                        .texOffs(99, 83).addBox(-15.0F, -4.0F, -6.0F, 5.0F, 7.0F, 2.0F)
                        .texOffs(114, 83).addBox(10.0F, -2.0F, -6.0F, 5.0F, 7.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -8.0F, -1.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_form_riven = p_omniforge_root.addOrReplaceChild("form_riven",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_torso = p_form_riven.addOrReplaceChild("riven_torso",
                CubeListBuilder.create()
                        .texOffs(70, 1).addBox(1.0F, -9.0F, -4.0F, 7.0F, 16.0F, 7.0F)
                        .texOffs(99, 1).addBox(-8.0F, -9.0F, -4.0F, 7.0F, 16.0F, 7.0F)
                        .texOffs(185, 46).addBox(-1.0F, -7.0F, -2.0F, 2.0F, 13.0F, 4.0F)
                        .texOffs(30, 135).addBox(-4.0F, -6.0F, -5.0F, 8.0F, 2.0F, 2.0F)
                        .texOffs(51, 135).addBox(-4.0F, -2.0F, -5.0F, 8.0F, 2.0F, 2.0F)
                        .texOffs(72, 135).addBox(-4.0F, 2.0F, -5.0F, 8.0F, 2.0F, 2.0F)
                        .texOffs(93, 135).addBox(-4.0F, 5.0F, -5.0F, 8.0F, 2.0F, 2.0F)
                        .texOffs(128, 1).addBox(1.0F, 7.0F, -3.0F, 6.0F, 17.0F, 6.0F)
                        .texOffs(153, 1).addBox(-7.0F, 7.0F, -3.0F, 6.0F, 17.0F, 6.0F)
                , PartPose.offsetAndRotation(0.0F, -4.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_head = p_riven_torso.addOrReplaceChild("riven_head",
                CubeListBuilder.create()
                        .texOffs(232, 46).addBox(1.0F, -8.0F, -4.0F, 4.0F, 8.0F, 7.0F)
                        .texOffs(1, 67).addBox(-5.0F, -8.0F, -4.0F, 4.0F, 8.0F, 7.0F)
                        .texOffs(89, 150).addBox(2.0F, -5.0F, -5.0F, 2.0F, 2.0F, 1.0F)
                        .texOffs(96, 150).addBox(-4.0F, -5.0F, -5.0F, 2.0F, 2.0F, 1.0F)
                        .texOffs(147, 83).addBox(3.0F, -15.0F, -2.0F, 2.0F, 7.0F, 2.0F)
                        .texOffs(211, 113).addBox(5.0F, -19.0F, -2.0F, 2.0F, 5.0F, 2.0F)
                        .texOffs(156, 83).addBox(-5.0F, -15.0F, -2.0F, 2.0F, 7.0F, 2.0F)
                        .texOffs(220, 113).addBox(-7.0F, -19.0F, -2.0F, 2.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -10.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_arm_l = p_riven_torso.addOrReplaceChild("riven_arm_l",
                CubeListBuilder.create()
                        .texOffs(85, 46).addBox(-1.0F, -1.0F, -3.0F, 5.0F, 13.0F, 6.0F)
                        .texOffs(82, 83).addBox(0.0F, 10.0F, -2.0F, 4.0F, 5.0F, 4.0F)
                        .texOffs(10, 1).addBox(0.0F, -10.0F, -9.0F, 3.0F, 34.0F, 2.0F)
                        .texOffs(137, 95).addBox(-2.0F, 8.0F, -11.0F, 7.0F, 2.0F, 6.0F)
                , PartPose.offsetAndRotation(9.0F, -6.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_arm_r = p_riven_torso.addOrReplaceChild("riven_arm_r",
                CubeListBuilder.create()
                        .texOffs(1, 46).addBox(-4.0F, -1.0F, -3.0F, 5.0F, 14.0F, 6.0F)
                        .texOffs(111, 67).addBox(-5.0F, 11.0F, -4.0F, 6.0F, 5.0F, 7.0F)
                        .texOffs(183, 83).addBox(-5.0F, 15.0F, -5.0F, 1.0F, 7.0F, 2.0F)
                        .texOffs(23, 83).addBox(-3.0F, 15.0F, -5.0F, 1.0F, 8.0F, 2.0F)
                        .texOffs(190, 83).addBox(-1.0F, 15.0F, -5.0F, 1.0F, 7.0F, 2.0F)
                        .texOffs(64, 113).addBox(-5.0F, 15.0F, -1.0F, 1.0F, 6.0F, 2.0F)
                , PartPose.offsetAndRotation(-9.0F, -6.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_wing_l = p_riven_torso.addOrReplaceChild("riven_wing_l",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(6.0F, -6.0F, 4.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_wl_0 = p_riven_wing_l.addOrReplaceChild("riven_wl_0",
                CubeListBuilder.create()
                        .texOffs(104, 122).addBox(0.0F, -1.0F, -1.0F, 18.0F, 3.0F, 2.0F)
                        .texOffs(114, 135).addBox(15.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -7.0F, 0.0F, 0.0F, 0.0F, -0.6F));
        PartDefinition p_riven_wl_1 = p_riven_wing_l.addOrReplaceChild("riven_wl_1",
                CubeListBuilder.create()
                        .texOffs(10, 122).addBox(0.0F, -1.0F, -1.0F, 21.0F, 3.0F, 2.0F)
                        .texOffs(127, 135).addBox(18.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -2.0F, 0.0F, 0.0F, 0.0F, -0.2F));
        PartDefinition p_riven_wl_2 = p_riven_wing_l.addOrReplaceChild("riven_wl_2",
                CubeListBuilder.create()
                        .texOffs(186, 122).addBox(0.0F, -1.0F, -1.0F, 16.0F, 3.0F, 2.0F)
                        .texOffs(140, 135).addBox(13.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 3.0F, 0.0F, 0.0F, 0.0F, 0.1F));
        PartDefinition p_riven_wl_3 = p_riven_wing_l.addOrReplaceChild("riven_wl_3",
                CubeListBuilder.create()
                        .texOffs(38, 129).addBox(0.0F, -1.0F, -1.0F, 12.0F, 3.0F, 2.0F)
                        .texOffs(153, 135).addBox(9.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 7.0F, 0.0F, 0.0F, 0.0F, 0.5F));
        PartDefinition p_riven_wing_r = p_riven_torso.addOrReplaceChild("riven_wing_r",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(-6.0F, -6.0F, 4.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_wr_0 = p_riven_wing_r.addOrReplaceChild("riven_wr_0",
                CubeListBuilder.create()
                        .texOffs(145, 122).addBox(-18.0F, -1.0F, -1.0F, 18.0F, 3.0F, 2.0F)
                        .texOffs(166, 135).addBox(-19.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -7.0F, 0.0F, 0.0F, 0.0F, 0.6F));
        PartDefinition p_riven_wr_1 = p_riven_wing_r.addOrReplaceChild("riven_wr_1",
                CubeListBuilder.create()
                        .texOffs(57, 122).addBox(-21.0F, -1.0F, -1.0F, 21.0F, 3.0F, 2.0F)
                        .texOffs(179, 135).addBox(-22.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -2.0F, 0.0F, 0.0F, 0.0F, 0.2F));
        PartDefinition p_riven_wr_2 = p_riven_wing_r.addOrReplaceChild("riven_wr_2",
                CubeListBuilder.create()
                        .texOffs(1, 129).addBox(-16.0F, -1.0F, -1.0F, 16.0F, 3.0F, 2.0F)
                        .texOffs(192, 135).addBox(-17.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 3.0F, 0.0F, 0.0F, 0.0F, -0.1F));
        PartDefinition p_riven_wr_3 = p_riven_wing_r.addOrReplaceChild("riven_wr_3",
                CubeListBuilder.create()
                        .texOffs(67, 129).addBox(-12.0F, -1.0F, -1.0F, 12.0F, 3.0F, 2.0F)
                        .texOffs(205, 135).addBox(-13.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 7.0F, 0.0F, 0.0F, 0.0F, -0.5F));
        PartDefinition p_form_final = p_omniforge_root.addOrReplaceChild("form_final",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(0.0F, -4.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_final_core = p_form_final.addOrReplaceChild("final_core",
                CubeListBuilder.create()
                        .texOffs(21, 1).addBox(-7.0F, -8.0F, -5.0F, 14.0F, 16.0F, 10.0F)
                        .texOffs(24, 46).addBox(-8.0F, -9.0F, -6.0F, 2.0F, 18.0F, 2.0F)
                        .texOffs(33, 46).addBox(6.0F, -9.0F, -6.0F, 2.0F, 18.0F, 2.0F)
                        .texOffs(42, 46).addBox(-8.0F, -9.0F, 4.0F, 2.0F, 18.0F, 2.0F)
                        .texOffs(51, 46).addBox(6.0F, -9.0F, 4.0F, 2.0F, 18.0F, 2.0F)
                        .texOffs(40, 113).addBox(-2.0F, -3.0F, -7.0F, 4.0F, 6.0F, 2.0F)
                        .texOffs(113, 129).addBox(-6.0F, -7.0F, -7.0F, 3.0F, 3.0F, 2.0F)
                        .texOffs(124, 129).addBox(3.0F, -1.0F, -7.0F, 3.0F, 3.0F, 2.0F)
                        .texOffs(135, 129).addBox(-6.0F, 3.0F, -7.0F, 3.0F, 3.0F, 2.0F)
                        .texOffs(146, 129).addBox(3.0F, -7.0F, -7.0F, 3.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_final_crown = p_form_final.addOrReplaceChild("final_crown",
                CubeListBuilder.create()
                        .texOffs(247, 113).addBox(-9.0F, -4.0F, -2.0F, 2.0F, 4.0F, 2.0F)
                        .texOffs(229, 113).addBox(-7.0F, -5.0F, -2.0F, 2.0F, 5.0F, 2.0F)
                        .texOffs(165, 83).addBox(-4.0F, -7.0F, -3.0F, 2.0F, 7.0F, 2.0F)
                        .texOffs(14, 83).addBox(-1.0F, -9.0F, -3.0F, 2.0F, 9.0F, 2.0F)
                        .texOffs(174, 83).addBox(2.0F, -7.0F, -3.0F, 2.0F, 7.0F, 2.0F)
                        .texOffs(238, 113).addBox(5.0F, -5.0F, -2.0F, 2.0F, 5.0F, 2.0F)
                        .texOffs(1, 122).addBox(7.0F, -4.0F, -2.0F, 2.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -14.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_final_limbs = p_form_final.addOrReplaceChild("final_limbs",
                CubeListBuilder.create()
                        .texOffs(197, 83).addBox(-22.0F, -9.0F, -2.0F, 14.0F, 4.0F, 4.0F)
                        .texOffs(138, 67).addBox(-16.0F, -10.0F, -3.0F, 2.0F, 6.0F, 6.0F)
                        .texOffs(206, 95).addBox(-25.0F, -11.0F, -3.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(1, 95).addBox(8.0F, -7.0F, -2.0F, 14.0F, 4.0F, 4.0F)
                        .texOffs(155, 67).addBox(14.0F, -8.0F, -3.0F, 2.0F, 6.0F, 6.0F)
                        .texOffs(223, 95).addBox(22.0F, -9.0F, -3.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(38, 95).addBox(-21.0F, 2.0F, -2.0F, 13.0F, 4.0F, 4.0F)
                        .texOffs(172, 67).addBox(-16.0F, 1.0F, -3.0F, 2.0F, 6.0F, 6.0F)
                        .texOffs(1, 104).addBox(-24.0F, 4.0F, -3.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(73, 95).addBox(8.0F, 3.0F, -2.0F, 13.0F, 4.0F, 4.0F)
                        .texOffs(189, 67).addBox(13.0F, 2.0F, -3.0F, 2.0F, 6.0F, 6.0F)
                        .texOffs(18, 104).addBox(21.0F, 5.0F, -3.0F, 4.0F, 4.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_final_ring = p_form_final.addOrReplaceChild("final_ring",
                CubeListBuilder.create()
                        .texOffs(35, 104).addBox(21.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(231, 145).addBox(17.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(52, 104).addBox(17.0F, 8.0F, 1.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(240, 145).addBox(14.0F, 7.0F, 1.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(69, 104).addBox(8.0F, 14.0F, 3.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(1, 150).addBox(6.0F, 12.0F, 3.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(86, 104).addBox(-5.0F, 16.0F, 3.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(10, 150).addBox(-4.0F, 13.0F, 3.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(103, 104).addBox(-17.0F, 12.0F, 2.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(19, 150).addBox(-13.0F, 10.0F, 2.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(120, 104).addBox(-24.0F, 3.0F, -1.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(28, 150).addBox(-18.0F, 3.0F, 0.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(137, 104).addBox(-24.0F, -7.0F, -3.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(37, 150).addBox(-18.0F, -5.0F, -2.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(154, 104).addBox(-17.0F, -16.0F, -6.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(46, 150).addBox(-13.0F, -12.0F, -4.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(171, 104).addBox(-5.0F, -20.0F, -7.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(55, 150).addBox(-4.0F, -15.0F, -5.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(188, 104).addBox(8.0F, -18.0F, -7.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(64, 150).addBox(6.0F, -14.0F, -5.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(205, 104).addBox(17.0F, -12.0F, -5.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(73, 150).addBox(14.0F, -9.0F, -3.0F, 2.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 1.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_final_tendrils = p_form_final.addOrReplaceChild("final_tendrils",
                CubeListBuilder.create()
                        .texOffs(35, 67).addBox(-7.0F, 0.0F, -1.0F, 2.0F, 13.0F, 2.0F)
                        .texOffs(108, 46).addBox(-4.0F, 0.0F, -1.0F, 2.0F, 17.0F, 2.0F)
                        .texOffs(208, 1).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 19.0F, 2.0F)
                        .texOffs(143, 46).addBox(2.0F, 0.0F, -1.0F, 2.0F, 16.0F, 2.0F)
                        .texOffs(44, 67).addBox(5.0F, 0.0F, -1.0F, 2.0F, 13.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 9.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_banish_rig = p_omniforge_root.addOrReplaceChild("banish_rig",
                CubeListBuilder.create()
                        .texOffs(218, 135).addBox(-20.0F, -17.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(231, 135).addBox(-17.0F, -14.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(1, 140).addBox(-14.0F, -11.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(14, 140).addBox(-10.0F, -8.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(27, 140).addBox(-7.0F, -5.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(40, 140).addBox(16.0F, -17.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(53, 140).addBox(13.0F, -14.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(66, 140).addBox(10.0F, -11.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(79, 140).addBox(6.0F, -8.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(92, 140).addBox(3.0F, -5.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(105, 140).addBox(-20.0F, 11.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(118, 140).addBox(-17.0F, 9.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(131, 140).addBox(-14.0F, 7.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(144, 140).addBox(-10.0F, 5.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(157, 140).addBox(-7.0F, 2.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(170, 140).addBox(16.0F, 11.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(183, 140).addBox(13.0F, 9.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(196, 140).addBox(10.0F, 7.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(209, 140).addBox(6.0F, 5.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(222, 140).addBox(3.0F, 2.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(235, 140).addBox(14.0F, -15.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(1, 145).addBox(6.0F, -15.0F, 13.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(14, 145).addBox(-10.0F, -15.0F, 13.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(27, 145).addBox(-18.0F, -15.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(40, 145).addBox(-10.0F, -15.0F, -15.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(53, 145).addBox(6.0F, -15.0F, -15.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(66, 145).addBox(19.0F, -1.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(79, 145).addBox(9.0F, -1.0F, 17.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(92, 145).addBox(-12.0F, -1.0F, 17.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(105, 145).addBox(-23.0F, -1.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(118, 145).addBox(-13.0F, -1.0F, -19.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(131, 145).addBox(8.0F, -1.0F, -19.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(144, 145).addBox(12.0F, 11.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(157, 145).addBox(5.0F, 11.0F, 11.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(170, 145).addBox(-9.0F, 11.0F, 11.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(183, 145).addBox(-16.0F, 11.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(196, 145).addBox(-9.0F, 11.0F, -13.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(209, 145).addBox(5.0F, 11.0F, -13.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -4.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, 256, 256);
    }

    @Override
    public void setupAnim(OmniforgeRevenantEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        int phase = entity.phase();
        int state = entity.state();
        boolean isBanishing = state == OmniforgeRevenantEntity.BANISHING;

        // 形态显隐（按阶段切换同一骨架子树）
        boolean showHerald = phase <= 3;
        boolean showRiven = phase >= 4 && phase <= 7;
        boolean showFinal = phase >= 8;
        this.formHerald.visible = showHerald;
        this.heraldBoneArms.visible = showHerald && (phase == 2 || phase == 3);
        this.heraldMaskShards.visible = showHerald && (phase == 2 || phase == 3);
        this.formRiven.visible = showRiven;
        this.formFinal.visible = showFinal;
        this.banishRig.visible = isBanishing;

        float bob = Mth.sin(ageInTicks * 0.08F) * 1.15F;
        float yawRad = netHeadYaw * ((float) Math.PI / 180.0F) * 0.55F;
        float pitchRad = headPitch * ((float) Math.PI / 180.0F) * 0.45F;

        // 复位基础姿态
        this.root.x = 0.0F;
        this.root.y = bob;
        this.root.z = 0.0F;
        this.root.xRot = 0.0F;
        this.root.yRot = 0.0F;
        this.root.zRot = 0.0F;

        // P1-P3 苍月神使呼吸与公转
        if (showHerald) {
            this.heraldTorso.xRot = 0.04F;
            this.heraldTorso.yRot = 0.0F;
            this.heraldTorso.zRot = 0.0F;
            this.heraldHead.yRot = yawRad;
            this.heraldHead.xRot = pitchRad;
            this.heraldSkirt.xRot = 0.05F + Mth.sin(ageInTicks * 0.09F) * 0.07F;
            this.heraldArmR.xRot = -0.18F + Mth.sin(ageInTicks * 0.07F) * 0.08F;
            this.heraldArmR.zRot = 0.10F;
            this.heraldArmL.xRot = -0.14F - Mth.sin(ageInTicks * 0.07F) * 0.08F;
            this.heraldArmL.zRot = -0.10F;
            this.heraldHalo.zRot = ageInTicks * 0.024F;
            this.heraldBoneArms.zRot = Mth.sin(ageInTicks * 0.11F) * 0.09F;
            this.heraldMaskShards.y = -8.0F + Mth.sin(ageInTicks * 0.12F) * 1.4F;
            this.heraldMaskShards.yRot = ageInTicks * 0.035F;
        }

        // P4-P7 双极撕裂形态呼吸与双翼扇动
        if (showRiven) {
            this.rivenTorso.xRot = 0.06F;
            this.rivenTorso.yRot = 0.0F;
            this.rivenHead.yRot = yawRad;
            this.rivenHead.xRot = pitchRad;
            this.rivenWingL.yRot = -0.22F - Mth.sin(ageInTicks * 0.09F) * 0.22F;
            this.rivenWingR.yRot = 0.22F + Mth.sin(ageInTicks * 0.09F) * 0.22F;
            this.rivenArmL.xRot = -0.28F + Mth.sin(ageInTicks * 0.08F) * 0.10F;
            this.rivenArmR.xRot = -0.22F - Mth.sin(ageInTicks * 0.08F) * 0.10F;
            this.rivenArmL.zRot = -0.14F;
            this.rivenArmR.zRot = 0.14F;
        }

        // P8 苍月终末万法圣环
        if (showFinal) {
            this.finalCore.xRot = Mth.sin(ageInTicks * 0.05F) * 0.08F;
            this.finalCore.yRot = yawRad * 0.45F + Mth.sin(ageInTicks * 0.04F) * 0.12F;
            this.finalCrown.y = -14.0F + Mth.sin(ageInTicks * 0.11F) * 1.1F;
            this.finalCrown.yRot = -ageInTicks * 0.025F;
            this.finalLimbs.zRot = Mth.sin(ageInTicks * 0.06F) * 0.08F;
            this.finalRing.xRot = 0.22F;
            this.finalRing.yRot = ageInTicks * 0.028F;
            this.finalRing.zRot = ageInTicks * 0.018F;
            this.finalTendrils.xRot = 0.08F + Mth.sin(ageInTicks * 0.13F) * 0.14F;
        }

        // 攻击蓄力与释放动作（响应全部 8 个 OmniforgeAttack）
        OmniforgeAttack atk = entity.attack();
        if (state == OmniforgeRevenantEntity.COMBAT && atk != null) {
            float p = Mth.clamp(entity.actionTick() / (float) Math.max(1, atk.windup), 0.0F, 1.0F);
            float ease = p * p;
            float snap = p > 0.85F ? Mth.sin((p - 0.85F) / 0.15F * (float) Math.PI) : 0.0F;
            switch (atk) {
                case MOON_CUT -> {
                    this.heraldArmR.xRot = Mth.lerp(ease, -0.2F, -1.65F) + snap * 1.9F;
                    this.heraldTorso.yRot = -ease * 0.35F + snap * 0.65F;
                }
                case CONSTELLATION -> {
                    this.heraldArmL.xRot = -ease * 1.4F;
                    this.heraldArmR.xRot = -ease * 1.1F;
                    this.heraldHalo.zRot = ageInTicks * (0.04F + ease * 0.20F);
                    this.finalRing.zRot = ageInTicks * (0.04F + ease * 0.24F);
                }
                case ECLIPSE -> {
                    this.root.y = bob - ease * 6.0F;
                    this.heraldArmR.xRot = -1.7F * ease;
                    this.heraldArmL.xRot = -1.7F * ease;
                    this.heraldHalo.zRot = ageInTicks * (0.05F + ease * 0.30F);
                }
                case RIME -> {
                    this.rivenArmL.xRot = -1.8F * ease + snap * 2.1F;
                    this.rivenWingL.yRot = -0.22F - ease * 0.55F;
                }
                case EMBERS -> {
                    this.rivenArmR.xRot = -1.6F * ease + snap * 2.0F;
                    this.rivenWingR.yRot = 0.22F + ease * 0.55F;
                }
                case POLAR_RING -> {
                    this.rivenWingL.yRot = -0.22F - ease * 0.72F;
                    this.rivenWingR.yRot = 0.22F + ease * 0.72F;
                    this.rivenArmL.zRot = -0.65F * ease;
                    this.rivenArmR.zRot = 0.65F * ease;
                }
                case CONFLUENCE -> {
                    this.root.y = bob - ease * 8.0F;
                    this.rivenArmL.xRot = -1.65F * ease;
                    this.rivenArmR.xRot = -1.65F * ease;
                    this.rivenTorso.yRot = Mth.sin(p * 12.0F) * 0.08F * ease;
                }
                case ERASURE -> {
                    this.root.y = bob - ease * 9.0F;
                    this.finalCore.xRot = -ease * 0.25F;
                    this.finalRing.xRot = 0.22F + ease * 0.90F;
                    this.finalRing.zRot = ageInTicks * (0.08F + ease * 0.38F);
                    this.finalLimbs.zRot = Mth.sin(ageInTicks * 0.5F) * 0.24F * ease;
                }
            }
        } else if (state == OmniforgeRevenantEntity.INTRO) {
            float p = Mth.clamp(entity.actionTick() / 60.0F, 0.0F, 1.0F);
            this.root.y = -24.0F * (1.0F - p) + bob * p;
            this.heraldHalo.zRot = ageInTicks * 0.12F;
        } else if (state == OmniforgeRevenantEntity.TRANSITION) {
            this.root.x = Mth.sin(ageInTicks * 1.9F) * 1.1F;
            this.heraldHalo.zRot = ageInTicks * 0.22F;
            this.finalRing.zRot = ageInTicks * 0.26F;
        } else if (isBanishing) {
            float p = Mth.clamp(entity.actionTick() / 140.0F, 0.0F, 1.0F);
            this.root.x = Mth.sin(ageInTicks * 2.4F) * (1.6F * (1.0F - p * 0.5F));
            this.root.y = -p * 14.0F;
            this.banishRig.yRot = ageInTicks * (0.08F + p * 0.24F);
            this.banishRig.xRot = Mth.sin(ageInTicks * 0.25F) * 0.10F;
        }
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.root.render(poseStack, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
