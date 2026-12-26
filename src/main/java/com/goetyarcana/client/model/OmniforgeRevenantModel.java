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

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * TODO 10 终极 Boss「万法织骸（Omniforge Revenant）」多形态原生 3D 雕塑模型（256x256）。
 * <p>V2 丝滑动画核心：partialTick 连续插值 + 增量积分转环（零抽搐）+ 客户端关节指数阻尼过渡（零硬弹回）
 * + 两档兼容 160t 庞大开场 + 两段式无缝破茧变身。</p>
 */
public class OmniforgeRevenantModel extends EntityModel<OmniforgeRevenantEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "omniforge_revenant"), "main");

    /** 每实体客户端连续动画缓存（主Pass与GlowLayer同帧共享同一阻尼姿态，零重影错位）。 */
    private static final class AnimState {
        int lastTickCount = -1;
        float lastAge = -1.0F;
        float lastSeenAge = 0.0F;
        int lastCombatPhase = 1;
        int lastRenderedPhase = -1;
        int lastState = -1;
        int lastAttackId = 0;
        float morphElapsed = 0.0F;
        float recoveryTimer = 0.0F;
        int recoveryAtkId = 0;
        boolean seeded = false;

        // 增量积分旋转角（彻底消除 ageInTicks * 变化速率 导致的暴跳抽搐）
        float heraldHaloAngle = 0.0F;
        float maskOrbitAngle = 0.0F;
        float finalRingAngle = 0.0F;
        float finalCrownAngle = 0.0F;
        float banishRigAngle = 0.0F;

        // 关键关节平滑姿态缓存
        float rootX = 0.0F, rootY = 0.0F, rootZRot = 0.0F;
        float heraldTorsoX = 0.04F, heraldTorsoY = 0.0F;
        float heraldArmLX = -0.14F, heraldArmLZ = -0.10F, heraldArmRX = -0.18F, heraldArmRZ = 0.10F;
        float heraldHaloX = 0.0F;
        float rivenTorsoX = 0.06F, rivenTorsoY = 0.0F;
        float rivenArmLX = -0.28F, rivenArmLZ = -0.14F, rivenArmRX = -0.22F, rivenArmRZ = 0.14F;
        float rivenWingLY = -0.22F, rivenWingRY = 0.22F;
        float finalCoreX = 0.0F, finalRingX = 0.22F, finalLimbsZ = 0.0F, finalTendrilsX = 0.10F;
    }

    private static final Map<Integer, AnimState> ANIM_STATES = new ConcurrentHashMap<>();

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
                        .texOffs(1, 46).addBox(-5.0F, -8.0F, -3.0F, 10.0F, 14.0F, 6.0F)
                        .texOffs(1, 83).addBox(-4.0F, 6.0F, -3.0F, 8.0F, 6.0F, 5.0F)
                        .texOffs(153, 105).addBox(-2.0F, -5.0F, -4.0F, 4.0F, 7.0F, 1.0F)
                        .texOffs(143, 83).addBox(-3.0F, -6.0F, -4.0F, 1.0F, 9.0F, 1.0F)
                        .texOffs(148, 83).addBox(2.0F, -6.0F, -4.0F, 1.0F, 9.0F, 1.0F)
                        .texOffs(197, 95).addBox(-4.0F, -9.0F, -3.0F, 8.0F, 2.0F, 6.0F)
                        .texOffs(100, 67).addBox(-11.0F, -9.0F, -4.0F, 6.0F, 4.0F, 8.0F)
                        .texOffs(164, 105).addBox(-12.0F, -10.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                        .texOffs(129, 67).addBox(5.0F, -9.0F, -4.0F, 6.0F, 4.0F, 8.0F)
                        .texOffs(181, 105).addBox(8.0F, -10.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, -4.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_skirt = p_herald_torso.addOrReplaceChild("herald_skirt",
                CubeListBuilder.create()
                        .texOffs(114, 46).addBox(-5.0F, 0.0F, -4.0F, 4.0F, 16.0F, 2.0F)
                        .texOffs(127, 46).addBox(1.0F, 0.0F, -4.0F, 4.0F, 16.0F, 2.0F)
                        .texOffs(60, 67).addBox(-2.0F, 0.0F, -4.0F, 4.0F, 14.0F, 1.0F)
                        .texOffs(176, 1).addBox(-6.0F, 0.0F, -2.0F, 2.0F, 17.0F, 5.0F)
                        .texOffs(191, 1).addBox(4.0F, 0.0F, -2.0F, 2.0F, 17.0F, 5.0F)
                        .texOffs(66, 46).addBox(-5.0F, 0.0F, 3.0F, 10.0F, 17.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 10.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_head = p_herald_torso.addOrReplaceChild("herald_head",
                CubeListBuilder.create()
                        .texOffs(140, 46).addBox(-4.0F, -9.0F, -4.0F, 8.0F, 9.0F, 8.0F)
                        .texOffs(86, 105).addBox(-3.0F, -8.0F, -5.0F, 6.0F, 7.0F, 1.0F)
                        .texOffs(226, 67).addBox(-1.0F, -19.0F, -2.0F, 2.0F, 10.0F, 2.0F)
                        .texOffs(144, 150).addBox(-1.0F, -16.0F, -3.0F, 2.0F, 2.0F, 1.0F)
                        .texOffs(242, 83).addBox(-4.0F, -15.0F, -2.0F, 2.0F, 7.0F, 2.0F)
                        .texOffs(1, 95).addBox(2.0F, -15.0F, -2.0F, 2.0F, 7.0F, 2.0F)
                        .texOffs(89, 114).addBox(-6.0F, -13.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                        .texOffs(98, 114).addBox(4.0F, -13.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -9.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_arm_r = p_herald_torso.addOrReplaceChild("herald_arm_r",
                CubeListBuilder.create()
                        .texOffs(221, 46).addBox(-3.0F, -1.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                        .texOffs(153, 83).addBox(-4.0F, 9.0F, -3.0F, 5.0F, 4.0F, 5.0F)
                        .texOffs(1, 1).addBox(-3.0F, -18.0F, -8.0F, 2.0F, 42.0F, 2.0F)
                        .texOffs(226, 95).addBox(-5.0F, -24.0F, -10.0F, 6.0F, 2.0F, 6.0F)
                        .texOffs(55, 83).addBox(-6.0F, -22.0F, -9.0F, 2.0F, 7.0F, 4.0F)
                        .texOffs(68, 83).addBox(0.0F, -22.0F, -9.0F, 2.0F, 7.0F, 4.0F)
                        .texOffs(1, 105).addBox(-4.0F, -22.0F, -9.0F, 4.0F, 4.0F, 4.0F)
                , PartPose.offsetAndRotation(-8.0F, -5.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_arm_l = p_herald_torso.addOrReplaceChild("herald_arm_l",
                CubeListBuilder.create()
                        .texOffs(238, 46).addBox(-1.0F, -1.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                        .texOffs(174, 83).addBox(-1.0F, 9.0F, -3.0F, 5.0F, 4.0F, 5.0F)
                        .texOffs(174, 129).addBox(-1.0F, 5.0F, -9.0F, 4.0F, 1.0F, 4.0F)
                        .texOffs(27, 150).addBox(0.0F, 2.0F, -8.0F, 2.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(8.0F, -5.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_halo = p_herald_torso.addOrReplaceChild("herald_halo",
                CubeListBuilder.create()
                        .texOffs(232, 105).addBox(11.0F, -3.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(243, 105).addBox(7.0F, 5.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(1, 114).addBox(-1.0F, 9.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(12, 114).addBox(-9.0F, 5.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(23, 114).addBox(-13.0F, -3.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(34, 114).addBox(-9.0F, -11.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(45, 114).addBox(-1.0F, -15.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(56, 114).addBox(7.0F, -11.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -6.0F, 6.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_bone_arms = p_herald_torso.addOrReplaceChild("herald_bone_arms",
                CubeListBuilder.create()
                        .texOffs(205, 129).addBox(-20.0F, -4.0F, -1.0F, 14.0F, 2.0F, 2.0F)
                        .texOffs(101, 105).addBox(-23.0F, -6.0F, -3.0F, 3.0F, 5.0F, 3.0F)
                        .texOffs(34, 135).addBox(-18.0F, 4.0F, -1.0F, 12.0F, 2.0F, 2.0F)
                        .texOffs(114, 105).addBox(-21.0F, 2.0F, -3.0F, 3.0F, 5.0F, 3.0F)
                        .texOffs(1, 135).addBox(6.0F, -4.0F, -1.0F, 14.0F, 2.0F, 2.0F)
                        .texOffs(127, 105).addBox(20.0F, -6.0F, -3.0F, 3.0F, 5.0F, 3.0F)
                        .texOffs(63, 135).addBox(6.0F, 4.0F, -1.0F, 12.0F, 2.0F, 2.0F)
                        .texOffs(140, 105).addBox(18.0F, 2.0F, -3.0F, 3.0F, 5.0F, 3.0F)
                , PartPose.offsetAndRotation(0.0F, -3.0F, 4.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_mask_shards = p_herald_torso.addOrReplaceChild("herald_mask_shards",
                CubeListBuilder.create()
                        .texOffs(212, 83).addBox(-15.0F, -4.0F, -6.0F, 5.0F, 7.0F, 2.0F)
                        .texOffs(227, 83).addBox(10.0F, -2.0F, -6.0F, 5.0F, 7.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -8.0F, -1.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_form_riven = p_omniforge_root.addOrReplaceChild("form_riven",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_torso = p_form_riven.addOrReplaceChild("riven_torso",
                CubeListBuilder.create()
                        .texOffs(59, 1).addBox(1.0F, -9.0F, -4.0F, 7.0F, 16.0F, 7.0F)
                        .texOffs(88, 1).addBox(-8.0F, -9.0F, -4.0F, 7.0F, 16.0F, 7.0F)
                        .texOffs(190, 46).addBox(-1.0F, -7.0F, -2.0F, 2.0F, 13.0F, 4.0F)
                        .texOffs(92, 135).addBox(-4.0F, -6.0F, -5.0F, 8.0F, 2.0F, 2.0F)
                        .texOffs(113, 135).addBox(-4.0F, -2.0F, -5.0F, 8.0F, 2.0F, 2.0F)
                        .texOffs(134, 135).addBox(-4.0F, 2.0F, -5.0F, 8.0F, 2.0F, 2.0F)
                        .texOffs(155, 135).addBox(-4.0F, 5.0F, -5.0F, 8.0F, 2.0F, 2.0F)
                        .texOffs(117, 1).addBox(1.0F, 7.0F, -3.0F, 6.0F, 17.0F, 6.0F)
                        .texOffs(142, 1).addBox(-7.0F, 7.0F, -3.0F, 6.0F, 17.0F, 6.0F)
                , PartPose.offsetAndRotation(0.0F, -4.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_head = p_riven_torso.addOrReplaceChild("riven_head",
                CubeListBuilder.create()
                        .texOffs(1, 67).addBox(1.0F, -8.0F, -4.0F, 4.0F, 8.0F, 7.0F)
                        .texOffs(24, 67).addBox(-5.0F, -8.0F, -4.0F, 4.0F, 8.0F, 7.0F)
                        .texOffs(151, 150).addBox(2.0F, -5.0F, -5.0F, 2.0F, 2.0F, 1.0F)
                        .texOffs(158, 150).addBox(-4.0F, -5.0F, -5.0F, 2.0F, 2.0F, 1.0F)
                        .texOffs(10, 95).addBox(3.0F, -15.0F, -2.0F, 2.0F, 7.0F, 2.0F)
                        .texOffs(107, 114).addBox(5.0F, -19.0F, -2.0F, 2.0F, 5.0F, 2.0F)
                        .texOffs(19, 95).addBox(-5.0F, -15.0F, -2.0F, 2.0F, 7.0F, 2.0F)
                        .texOffs(116, 114).addBox(-7.0F, -19.0F, -2.0F, 2.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -10.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_arm_l = p_riven_torso.addOrReplaceChild("riven_arm_l",
                CubeListBuilder.create()
                        .texOffs(91, 46).addBox(-1.0F, -1.0F, -3.0F, 5.0F, 13.0F, 6.0F)
                        .texOffs(195, 83).addBox(0.0F, 10.0F, -2.0F, 4.0F, 5.0F, 4.0F)
                , PartPose.offsetAndRotation(9.0F, -6.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_frost_sword = p_riven_arm_l.addOrReplaceChild("riven_frost_sword",
                CubeListBuilder.create()
                        .texOffs(94, 83).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 9.0F, 2.0F)
                        .texOffs(198, 105).addBox(-2.0F, 6.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                        .texOffs(36, 150).addBox(-1.0F, 9.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(71, 67).addBox(-2.0F, -6.0F, -5.0F, 4.0F, 3.0F, 10.0F)
                        .texOffs(67, 114).addBox(-1.0F, -9.0F, -7.0F, 2.0F, 4.0F, 3.0F)
                        .texOffs(78, 114).addBox(-1.0F, -9.0F, 4.0F, 2.0F, 4.0F, 3.0F)
                        .texOffs(215, 105).addBox(-2.0F, -6.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                        .texOffs(173, 46).addBox(-1.0F, -17.0F, -3.0F, 2.0F, 11.0F, 6.0F)
                        .texOffs(81, 83).addBox(-2.0F, -16.0F, -1.0F, 4.0F, 9.0F, 2.0F)
                        .texOffs(191, 129).addBox(-1.0F, -15.0F, -4.0F, 2.0F, 4.0F, 1.0F)
                        .texOffs(198, 129).addBox(-1.0F, -15.0F, 3.0F, 2.0F, 4.0F, 1.0F)
                        .texOffs(47, 67).addBox(-1.0F, -28.0F, -2.0F, 2.0F, 11.0F, 4.0F)
                        .texOffs(125, 114).addBox(-1.0F, -33.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                        .texOffs(110, 122).addBox(0.0F, -37.0F, -1.0F, 1.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(2.5F, 12.0F, -2.0F, 1.1F, 0.3F, 0.2F));
        PartDefinition p_riven_arm_r = p_riven_torso.addOrReplaceChild("riven_arm_r",
                CubeListBuilder.create()
                        .texOffs(34, 46).addBox(-4.0F, -1.0F, -3.0F, 5.0F, 14.0F, 6.0F)
                        .texOffs(28, 83).addBox(-5.0F, 11.0F, -4.0F, 6.0F, 4.0F, 7.0F)
                        .texOffs(46, 95).addBox(-6.0F, 13.0F, -5.0F, 1.0F, 7.0F, 2.0F)
                        .texOffs(129, 83).addBox(-5.0F, 15.0F, -3.0F, 1.0F, 8.0F, 2.0F)
                        .texOffs(235, 67).addBox(-3.0F, 15.0F, -5.0F, 1.0F, 10.0F, 2.0F)
                        .texOffs(136, 83).addBox(0.0F, 14.0F, -2.0F, 1.0F, 8.0F, 2.0F)
                , PartPose.offsetAndRotation(-9.0F, -6.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_wing_l = p_riven_torso.addOrReplaceChild("riven_wing_l",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(6.0F, -6.0F, 4.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_wl_0 = p_riven_wing_l.addOrReplaceChild("riven_wl_0",
                CubeListBuilder.create()
                        .texOffs(211, 122).addBox(0.0F, -1.0F, -1.0F, 18.0F, 3.0F, 2.0F)
                        .texOffs(176, 135).addBox(15.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -7.0F, 0.0F, 0.0F, 0.0F, -0.6F));
        PartDefinition p_riven_wl_1 = p_riven_wing_l.addOrReplaceChild("riven_wl_1",
                CubeListBuilder.create()
                        .texOffs(117, 122).addBox(0.0F, -1.0F, -1.0F, 21.0F, 3.0F, 2.0F)
                        .texOffs(189, 135).addBox(18.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -2.0F, 0.0F, 0.0F, 0.0F, -0.2F));
        PartDefinition p_riven_wl_2 = p_riven_wing_l.addOrReplaceChild("riven_wl_2",
                CubeListBuilder.create()
                        .texOffs(42, 129).addBox(0.0F, -1.0F, -1.0F, 16.0F, 3.0F, 2.0F)
                        .texOffs(202, 135).addBox(13.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 3.0F, 0.0F, 0.0F, 0.0F, 0.1F));
        PartDefinition p_riven_wl_3 = p_riven_wing_l.addOrReplaceChild("riven_wl_3",
                CubeListBuilder.create()
                        .texOffs(116, 129).addBox(0.0F, -1.0F, -1.0F, 12.0F, 3.0F, 2.0F)
                        .texOffs(215, 135).addBox(9.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 7.0F, 0.0F, 0.0F, 0.0F, 0.5F));
        PartDefinition p_riven_wing_r = p_riven_torso.addOrReplaceChild("riven_wing_r",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(-6.0F, -6.0F, 4.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_wr_0 = p_riven_wing_r.addOrReplaceChild("riven_wr_0",
                CubeListBuilder.create()
                        .texOffs(1, 129).addBox(-18.0F, -1.0F, -1.0F, 18.0F, 3.0F, 2.0F)
                        .texOffs(228, 135).addBox(-19.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -7.0F, 0.0F, 0.0F, 0.0F, 0.6F));
        PartDefinition p_riven_wr_1 = p_riven_wing_r.addOrReplaceChild("riven_wr_1",
                CubeListBuilder.create()
                        .texOffs(164, 122).addBox(-21.0F, -1.0F, -1.0F, 21.0F, 3.0F, 2.0F)
                        .texOffs(241, 135).addBox(-22.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -2.0F, 0.0F, 0.0F, 0.0F, 0.2F));
        PartDefinition p_riven_wr_2 = p_riven_wing_r.addOrReplaceChild("riven_wr_2",
                CubeListBuilder.create()
                        .texOffs(79, 129).addBox(-16.0F, -1.0F, -1.0F, 16.0F, 3.0F, 2.0F)
                        .texOffs(1, 140).addBox(-17.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 3.0F, 0.0F, 0.0F, 0.0F, -0.1F));
        PartDefinition p_riven_wr_3 = p_riven_wing_r.addOrReplaceChild("riven_wr_3",
                CubeListBuilder.create()
                        .texOffs(145, 129).addBox(-12.0F, -1.0F, -1.0F, 12.0F, 3.0F, 2.0F)
                        .texOffs(14, 140).addBox(-13.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 7.0F, 0.0F, 0.0F, 0.0F, -0.5F));
        PartDefinition p_form_final = p_omniforge_root.addOrReplaceChild("form_final",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(0.0F, -4.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_final_core = p_form_final.addOrReplaceChild("final_core",
                CubeListBuilder.create()
                        .texOffs(10, 1).addBox(-7.0F, -9.0F, -5.0F, 14.0F, 18.0F, 10.0F)
                        .texOffs(206, 1).addBox(-8.0F, -10.0F, -6.0F, 2.0F, 20.0F, 2.0F)
                        .texOffs(215, 1).addBox(6.0F, -10.0F, -6.0F, 2.0F, 20.0F, 2.0F)
                        .texOffs(224, 1).addBox(-8.0F, -10.0F, 4.0F, 2.0F, 20.0F, 2.0F)
                        .texOffs(233, 1).addBox(6.0F, -10.0F, 4.0F, 2.0F, 20.0F, 2.0F)
                        .texOffs(112, 83).addBox(-3.0F, -4.0F, -7.0F, 6.0F, 8.0F, 2.0F)
                        .texOffs(152, 114).addBox(-7.0F, -8.0F, -7.0F, 4.0F, 4.0F, 2.0F)
                        .texOffs(165, 114).addBox(3.0F, -8.0F, -7.0F, 4.0F, 4.0F, 2.0F)
                        .texOffs(178, 114).addBox(-7.0F, 4.0F, -7.0F, 4.0F, 4.0F, 2.0F)
                        .texOffs(191, 114).addBox(3.0F, 4.0F, -7.0F, 4.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_final_crown = p_form_final.addOrReplaceChild("final_crown",
                CubeListBuilder.create()
                        .texOffs(92, 122).addBox(-9.0F, -4.0F, -2.0F, 2.0F, 4.0F, 2.0F)
                        .texOffs(134, 114).addBox(-7.0F, -5.0F, -2.0F, 2.0F, 5.0F, 2.0F)
                        .texOffs(28, 95).addBox(-4.0F, -7.0F, -3.0F, 2.0F, 7.0F, 2.0F)
                        .texOffs(103, 83).addBox(-1.0F, -9.0F, -3.0F, 2.0F, 9.0F, 2.0F)
                        .texOffs(37, 95).addBox(2.0F, -7.0F, -3.0F, 2.0F, 7.0F, 2.0F)
                        .texOffs(143, 114).addBox(5.0F, -5.0F, -2.0F, 2.0F, 5.0F, 2.0F)
                        .texOffs(101, 122).addBox(7.0F, -4.0F, -2.0F, 2.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -14.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_final_limbs = p_form_final.addOrReplaceChild("final_limbs",
                CubeListBuilder.create()
                        .texOffs(53, 95).addBox(-22.0F, -9.0F, -2.0F, 14.0F, 4.0F, 4.0F)
                        .texOffs(158, 67).addBox(-16.0F, -10.0F, -3.0F, 2.0F, 6.0F, 6.0F)
                        .texOffs(18, 105).addBox(-25.0F, -11.0F, -3.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(90, 95).addBox(8.0F, -7.0F, -2.0F, 14.0F, 4.0F, 4.0F)
                        .texOffs(175, 67).addBox(14.0F, -8.0F, -3.0F, 2.0F, 6.0F, 6.0F)
                        .texOffs(35, 105).addBox(22.0F, -9.0F, -3.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(127, 95).addBox(-21.0F, 2.0F, -2.0F, 13.0F, 4.0F, 4.0F)
                        .texOffs(192, 67).addBox(-16.0F, 1.0F, -3.0F, 2.0F, 6.0F, 6.0F)
                        .texOffs(52, 105).addBox(-24.0F, 4.0F, -3.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(162, 95).addBox(8.0F, 3.0F, -2.0F, 13.0F, 4.0F, 4.0F)
                        .texOffs(209, 67).addBox(13.0F, 2.0F, -3.0F, 2.0F, 6.0F, 6.0F)
                        .texOffs(69, 105).addBox(21.0F, 5.0F, -3.0F, 4.0F, 4.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_final_ring = p_form_final.addOrReplaceChild("final_ring",
                CubeListBuilder.create()
                        .texOffs(204, 114).addBox(22.0F, -1.0F, -1.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(45, 150).addBox(17.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(217, 114).addBox(18.0F, 9.0F, 2.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(54, 150).addBox(14.0F, 7.0F, 1.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(230, 114).addBox(9.0F, 15.0F, 4.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(63, 150).addBox(6.0F, 12.0F, 3.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(243, 114).addBox(-4.0F, 17.0F, 4.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(72, 150).addBox(-4.0F, 13.0F, 3.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(1, 122).addBox(-16.0F, 13.0F, 3.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(81, 150).addBox(-13.0F, 10.0F, 2.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(14, 122).addBox(-23.0F, 4.0F, 0.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(90, 150).addBox(-18.0F, 3.0F, 0.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(27, 122).addBox(-23.0F, -6.0F, -2.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(99, 150).addBox(-18.0F, -5.0F, -2.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(40, 122).addBox(-16.0F, -15.0F, -5.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(108, 150).addBox(-13.0F, -12.0F, -4.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(53, 122).addBox(-4.0F, -19.0F, -6.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(117, 150).addBox(-4.0F, -15.0F, -5.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(66, 122).addBox(9.0F, -17.0F, -6.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(126, 150).addBox(6.0F, -14.0F, -5.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(79, 122).addBox(18.0F, -11.0F, -4.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(135, 150).addBox(14.0F, -9.0F, -3.0F, 2.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 1.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_final_tendrils = p_form_final.addOrReplaceChild("final_tendrils",
                CubeListBuilder.create()
                        .texOffs(203, 46).addBox(-7.0F, 0.0F, -1.0F, 2.0F, 15.0F, 2.0F)
                        .texOffs(242, 1).addBox(-4.0F, 0.0F, -1.0F, 2.0F, 19.0F, 2.0F)
                        .texOffs(167, 1).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 21.0F, 2.0F)
                        .texOffs(57, 46).addBox(2.0F, 0.0F, -1.0F, 2.0F, 18.0F, 2.0F)
                        .texOffs(212, 46).addBox(5.0F, 0.0F, -1.0F, 2.0F, 15.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 10.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_banish_rig = p_omniforge_root.addOrReplaceChild("banish_rig",
                CubeListBuilder.create()
                        .texOffs(27, 140).addBox(-20.0F, -17.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(40, 140).addBox(-17.0F, -14.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(53, 140).addBox(-14.0F, -11.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(66, 140).addBox(-10.0F, -8.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(79, 140).addBox(-7.0F, -5.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(92, 140).addBox(16.0F, -17.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(105, 140).addBox(13.0F, -14.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(118, 140).addBox(10.0F, -11.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(131, 140).addBox(6.0F, -8.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(144, 140).addBox(3.0F, -5.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(157, 140).addBox(-20.0F, 11.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(170, 140).addBox(-17.0F, 9.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(183, 140).addBox(-14.0F, 7.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(196, 140).addBox(-10.0F, 5.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(209, 140).addBox(-7.0F, 2.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(222, 140).addBox(16.0F, 11.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(235, 140).addBox(13.0F, 9.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(1, 145).addBox(10.0F, 7.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(14, 145).addBox(6.0F, 5.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(27, 145).addBox(3.0F, 2.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(40, 145).addBox(14.0F, -15.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(53, 145).addBox(6.0F, -15.0F, 13.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(66, 145).addBox(-10.0F, -15.0F, 13.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(79, 145).addBox(-18.0F, -15.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(92, 145).addBox(-10.0F, -15.0F, -15.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(105, 145).addBox(6.0F, -15.0F, -15.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(118, 145).addBox(19.0F, -1.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(131, 145).addBox(9.0F, -1.0F, 17.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(144, 145).addBox(-12.0F, -1.0F, 17.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(157, 145).addBox(-23.0F, -1.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(170, 145).addBox(-13.0F, -1.0F, -19.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(183, 145).addBox(8.0F, -1.0F, -19.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(196, 145).addBox(12.0F, 11.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(209, 145).addBox(5.0F, 11.0F, 11.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(222, 145).addBox(-9.0F, 11.0F, 11.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(235, 145).addBox(-16.0F, 11.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(1, 150).addBox(-9.0F, 11.0F, -13.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(14, 150).addBox(5.0F, 11.0F, -13.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -4.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, 256, 256);
    }

    private static float easeOutCubic(float t) {
        float x = Mth.clamp(t, 0.0F, 1.0F);
        float inv = 1.0F - x;
        return 1.0F - inv * inv * inv;
    }

    private static float easeInOutCubic(float t) {
        float x = Mth.clamp(t, 0.0F, 1.0F);
        return x < 0.5F ? 4.0F * x * x * x : 1.0F - (float) Math.pow(-2.0F * x + 2.0F, 3.0D) * 0.5F;
    }

    private static float easeOutBack(float t) {
        float x = Mth.clamp(t, 0.0F, 1.0F);
        float c1 = 1.70158F;
        float c3 = c1 + 1.0F;
        return 1.0F + c3 * (float) Math.pow(x - 1.0F, 3.0D) + c1 * (float) Math.pow(x - 1.0F, 2.0D);
    }

    @Override
    public void setupAnim(OmniforgeRevenantEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        int phase = Mth.clamp(entity.phase(), 1, 8);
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

        float pt = Mth.clamp(ageInTicks - entity.tickCount, 0.0F, 1.0F);
        float smoothTick = entity.actionTick() + pt;
        float bob = Mth.sin(ageInTicks * 0.08F) * 1.15F;
        float yawRad = netHeadYaw * ((float) Math.PI / 180.0F) * 0.55F;
        float pitchRad = headPitch * ((float) Math.PI / 180.0F) * 0.45F;

        AnimState st = ANIM_STATES.computeIfAbsent(entity.getId(), k -> new AnimState());
        boolean resetClock = st.lastTickCount < 0 || entity.tickCount < st.lastTickCount;
        float dt = resetClock ? 1.0F : Mth.clamp(ageInTicks - st.lastAge, 0.0F, 2.0F);
        st.lastTickCount = entity.tickCount;
        st.lastSeenAge = ageInTicks;

        // 同帧二次调用（例如 GlowLayer）直接复用刚计算完的平滑姿态，保证零重影重合
        if (st.seeded && dt <= 0.0001F && st.lastRenderedPhase == phase && st.lastState == state) {
            applyCachedPose(st, bob, yawRad, pitchRad, ageInTicks, showHerald, showRiven, showFinal, isBanishing);
            return;
        }
        st.lastAge = ageInTicks;

        // 定期清理过期实体状态
        if (ANIM_STATES.size() > 24 && (entity.tickCount % 80 == 0)) {
            ANIM_STATES.entrySet().removeIf(e -> Math.abs(ageInTicks - e.getValue().lastSeenAge) > 400.0F);
        }

        boolean snapPose = !st.seeded || st.lastRenderedPhase != phase;

        // 跟踪转场与收招状态
        OmniforgeAttack atk = (state == OmniforgeRevenantEntity.COMBAT) ? entity.attack() : null;
        int curAtkId = atk == null ? 0 : atk.id;
        if (state != OmniforgeRevenantEntity.TRANSITION) {
            st.lastCombatPhase = phase;
            st.morphElapsed = 0.0F;
        } else {
            if (st.lastState != OmniforgeRevenantEntity.TRANSITION || st.lastRenderedPhase != phase) {
                st.morphElapsed = 0.0F;
            } else {
                st.morphElapsed += dt;
            }
        }
        if (state == OmniforgeRevenantEntity.COMBAT && st.lastAttackId > 0 && curAtkId == 0) {
            st.recoveryTimer = 10.0F;
            st.recoveryAtkId = st.lastAttackId;
        } else if (curAtkId > 0 || state != OmniforgeRevenantEntity.COMBAT) {
            st.recoveryTimer = 0.0F;
        } else if (st.recoveryTimer > 0.0F) {
            st.recoveryTimer = Math.max(0.0F, st.recoveryTimer - dt);
        }
        st.lastAttackId = curAtkId;
        st.lastState = state;
        st.lastRenderedPhase = phase;

        // 1. 计算基础待机目标姿态
        float tRootX = 0.0F, tRootY = bob, tRootZRot = 0.0F;
        float tHTorsoX = 0.04F, tHTorsoY = 0.0F;
        float tHArmLX = -0.14F - Mth.sin(ageInTicks * 0.07F) * 0.08F, tHArmLZ = -0.10F;
        float tHArmRX = -0.18F + Mth.sin(ageInTicks * 0.07F) * 0.08F, tHArmRZ = 0.10F;
        float tHHaloX = 0.0F;

        float tRTorsoX = 0.06F, tRTorsoY = 0.0F;
        float tRArmLX = -0.28F + Mth.sin(ageInTicks * 0.08F) * 0.10F, tRArmLZ = -0.14F;
        float tRArmRX = -0.22F - Mth.sin(ageInTicks * 0.08F) * 0.10F, tRArmRZ = 0.14F;
        float tRWingLY = -0.22F - Mth.sin(ageInTicks * 0.09F) * 0.22F;
        float tRWingRY = 0.22F + Mth.sin(ageInTicks * 0.09F) * 0.22F;

        float tFCoreX = Mth.sin(ageInTicks * 0.05F) * 0.08F;
        float tFRingX = 0.22F;
        float tFLimbsZ = Mth.sin(ageInTicks * 0.06F) * 0.08F;
        float tFTendrilsX = 0.10F + Mth.sin(ageInTicks * 0.16F) * 0.22F;

        // 转环角速度（全部走增量积分，平滑加速无抽搐）
        float haloSpeed = 0.024F;
        float ringSpeed = 0.018F;
        float crownSpeed = -0.025F;
        float maskSpeed = 0.035F;
        float banishSpeed = 0.12F;
        float blendRate = 0.42F;

        // 2. 战斗三段式动作曲线（蓄力 -> 爆发释放 -> 惯性收招缓冲）
        if (state == OmniforgeRevenantEntity.COMBAT && atk != null) {
            float p = Mth.clamp(smoothTick / (float) Math.max(1, atk.windup), 0.0F, 1.0F);
            float ease = easeInOutCubic(p);
            float snap = p > 0.78F ? Mth.sin((p - 0.78F) / 0.22F * (float) Math.PI) : 0.0F;
            blendRate = p > 0.75F ? 0.85F : 0.56F;
            switch (atk.animation()) {
                case MOON_CUT -> {
                    tHArmRX = Mth.lerp(ease, -0.2F, -2.20F) + snap * 2.42F;
                    tHTorsoY = -ease * 0.50F + snap * 0.86F;
                    tHTorsoX = 0.04F + snap * 0.24F;
                    haloSpeed = 0.06F + ease * 0.14F;
                }
                case CONSTELLATION -> {
                    tHArmLX = -ease * 1.68F;
                    tHArmRX = -ease * 1.68F;
                    tHArmLZ = -0.46F * ease;
                    tHArmRZ = 0.46F * ease;
                    haloSpeed = 0.06F + ease * 0.28F;
                    ringSpeed = 0.06F + ease * 0.30F;
                    tFLimbsZ = Mth.sin(ageInTicks * 0.35F) * 0.20F * ease;
                }
                case ECLIPSE -> {
                    tRootY = bob - ease * 10.0F;
                    tHArmRX = -2.08F * ease;
                    tHArmLX = -2.08F * ease;
                    tHArmRZ = 0.40F * ease;
                    tHArmLZ = -0.40F * ease;
                    tHHaloX = ease * 0.46F;
                    haloSpeed = 0.08F + ease * 0.34F;
                }
                case RIME -> {
                    tRArmLX = -2.18F * ease + snap * 2.48F;
                    tRWingLY = -0.22F - ease * 0.84F + snap * 0.32F;
                    tRTorsoX = 0.06F + snap * 0.28F;
                    tRTorsoY = -ease * 0.30F + snap * 0.52F;
                }
                case EMBERS -> {
                    tRArmRX = -2.18F * ease + snap * 2.48F;
                    tRWingRY = 0.22F + ease * 0.84F - snap * 0.32F;
                    tRTorsoX = 0.06F + snap * 0.28F;
                    tRTorsoY = ease * 0.30F - snap * 0.52F;
                }
                case POLAR_RING -> {
                    tRootY = bob - ease * 5.5F;
                    tRWingLY = -0.22F - ease * 0.94F;
                    tRWingRY = 0.22F + ease * 0.94F;
                    tRArmLZ = -0.90F * ease;
                    tRArmRZ = 0.90F * ease;
                    tRArmLX = -0.68F * ease;
                    tRArmRX = -0.68F * ease;
                }
                case CONFLUENCE -> {
                    tRootY = bob - ease * 11.5F;
                    tRArmLX = -1.98F * ease;
                    tRArmRX = -1.98F * ease;
                    tRArmLZ = -0.36F * ease;
                    tRArmRZ = 0.36F * ease;
                    tRWingLY = -0.35F - Mth.sin(ageInTicks * 0.52F) * 0.42F * ease;
                    tRWingRY = 0.35F + Mth.sin(ageInTicks * 0.52F) * 0.42F * ease;
                    tRTorsoY = Mth.sin(p * 12.0F) * 0.14F * ease;
                }
                case ERASURE -> {
                    tRootY = bob - ease * 12.5F;
                    tFCoreX = -ease * 0.34F;
                    tFRingX = 0.22F + ease * 1.12F;
                    ringSpeed = 0.10F + ease * 0.38F;
                    crownSpeed = -0.09F - ease * 0.24F;
                    tFLimbsZ = Mth.sin(ageInTicks * 0.48F) * 0.34F * ease;
                    tFTendrilsX = 0.16F + Mth.sin(ageInTicks * 0.44F) * 0.32F * ease;
                }
            }
        } else if (state == OmniforgeRevenantEntity.COMBAT && st.recoveryTimer > 0.0F) {
            // 惯性收招缓冲：余势自然回弹，避免 1 帧硬跳回待机
            float rec = st.recoveryTimer / 10.0F;
            blendRate = 0.28F;
            if (st.recoveryAtkId == OmniforgeAttack.MOON_CUT.id) {
                tHArmRX = Mth.lerp(rec, tHArmRX, 0.22F);
                tHTorsoY = 0.28F * rec;
                tHTorsoX = 0.04F + 0.10F * rec;
            } else if (st.recoveryAtkId == OmniforgeAttack.RIME.id) {
                tRArmLX = Mth.lerp(rec, tRArmLX, 0.28F);
                tRTorsoY = 0.22F * rec;
                tRTorsoX = 0.06F + 0.12F * rec;
            } else if (st.recoveryAtkId == OmniforgeAttack.EMBERS.id) {
                tRArmRX = Mth.lerp(rec, tRArmRX, 0.28F);
                tRTorsoY = -0.22F * rec;
                tRTorsoX = 0.06F + 0.12F * rec;
            }
        } else if (state == OmniforgeRevenantEntity.INTRO) {
            // 两档兼容庞大开场：0..55t 凝核压降到位（兼容旧 60t），55..160t 延长威压高潮
            blendRate = 0.55F;
            if (smoothTick <= 55.0F) {
                float p = Mth.clamp(smoothTick / 55.0F, 0.0F, 1.0F);
                float e = easeOutCubic(p);
                float inv = 1.0F - e;
                tRootY = -28.0F * inv + bob * e;
                tHArmLZ = Mth.lerp(e, 0.22F, -0.58F);
                tHArmRZ = Mth.lerp(e, -0.22F, 0.58F);
                tHArmLX = Mth.lerp(e, -1.15F, -0.45F);
                tHArmRX = Mth.lerp(e, -1.15F, -0.45F);
                haloSpeed = 0.05F + 0.22F * inv;
            } else if (smoothTick <= 115.0F) {
                float p = (smoothTick - 55.0F) / 60.0F;
                float swell = easeInOutCubic(p);
                tRootY = bob - swell * 7.5F;
                tHTorsoX = -0.10F * swell;
                tHArmLX = -0.45F - 1.35F * swell;
                tHArmRX = -0.45F - 1.55F * swell;
                tHArmLZ = -0.58F + 0.22F * swell;
                tHArmRZ = 0.58F - 0.22F * swell;
                tHHaloX = 0.28F * swell;
                haloSpeed = 0.06F + 0.24F * swell;
            } else if (smoothTick <= 138.0F) {
                // 权杖顿虚空威压爆鸣段
                float p = (smoothTick - 115.0F) / 23.0F;
                float snap = Mth.sin(p * (float) Math.PI);
                tRootY = bob - (7.5F * (1.0F - p * 0.65F));
                tHTorsoX = -0.16F + snap * 0.42F;
                tHArmRX = -2.05F + snap * 2.10F;
                tHArmLX = -1.80F + snap * 1.45F;
                tHArmRZ = 0.42F + snap * 0.34F;
                tHArmLZ = -0.42F - snap * 0.34F;
                tHHaloX = 0.28F + snap * 0.30F;
                haloSpeed = 0.34F;
                blendRate = 0.80F;
            } else {
                float p = Mth.clamp((smoothTick - 138.0F) / 22.0F, 0.0F, 1.0F);
                float e = easeInOutCubic(p);
                tRootY = bob - 2.6F * (1.0F - e);
                tHTorsoX = Mth.lerp(e, -0.04F, 0.04F);
                tHArmLZ = Mth.lerp(e, -0.42F, -0.10F);
                tHArmRZ = Mth.lerp(e, 0.42F, 0.10F);
                haloSpeed = Mth.lerp(e, 0.18F, 0.024F);
            }
        } else if (state == OmniforgeRevenantEntity.TRANSITION) {
            // 两段式无缝兼容变身：同阶段为旧舞台裂解蜷缩，切阶段后为新形态弹性破茧
            boolean preSwitch = (phase == st.lastCombatPhase);
            blendRate = 0.62F;
            haloSpeed = 0.26F;
            ringSpeed = 0.30F;
            crownSpeed = -0.22F;
            maskSpeed = 0.28F;
            if (preSwitch) {
                float p = Mth.clamp(st.morphElapsed / 45.0F, 0.0F, 1.0F);
                float env = easeInOutCubic(p);
                tRootX = Mth.sin(ageInTicks * 2.0F) * (1.2F * env);
                tRootY = bob - env * 6.5F;
                tHTorsoX = -0.24F * env;
                tHArmLZ = 0.26F * env;
                tHArmRZ = -0.26F * env;
                tHArmLX = -0.95F * env;
                tHArmRX = -0.95F * env;
                tRTorsoX = -0.22F * env;
                tRWingLY = Mth.lerp(env, -0.22F, 0.35F);
                tRWingRY = Mth.lerp(env, 0.22F, -0.35F);
                tFCoreX = -0.18F * env;
            } else {
                float mp = Mth.clamp(st.morphElapsed / 18.0F, 0.0F, 1.0F);
                float burst = easeOutBack(mp);
                float settle = Mth.clamp((st.morphElapsed - 18.0F) / 27.0F, 0.0F, 1.0F);
                float openAmt = (1.0F - easeInOutCubic(settle)) * burst;
                tRootX = Mth.sin(ageInTicks * 1.6F) * (0.8F * (1.0F - settle));
                tRootY = bob - (1.0F - easeOutCubic(settle)) * 4.5F;
                tHTorsoX = -0.16F * openAmt;
                tHArmLZ = -0.10F - 0.56F * openAmt;
                tHArmRZ = 0.10F + 0.56F * openAmt;
                tRTorsoX = -0.18F * openAmt;
                tRWingLY = -0.22F - 0.85F * openAmt;
                tRWingRY = 0.22F + 0.85F * openAmt;
                tRArmLZ = -0.14F - 0.52F * openAmt;
                tRArmRZ = 0.14F + 0.52F * openAmt;
                tFCoreX = -0.22F * openAmt;
                tFRingX = 0.22F + 0.65F * openAmt;
                tFLimbsZ = Mth.sin(ageInTicks * 0.45F) * 0.22F * openAmt;
            }
        } else if (isBanishing) {
            // 升空轨迹统一交给 OmniforgeRenderer.scale() 精确控制，确保世界锁链锚点 100% 对齐躯干
            float p = Mth.clamp(smoothTick / 140.0F, 0.0F, 1.0F);
            tRootY = bob * (1.0F - p);
            tRootX = Mth.sin(ageInTicks * 2.4F) * (1.6F * (1.0F - p * 0.35F));
            tRootZRot = Mth.sin(ageInTicks * 1.5F) * 0.14F * (1.0F - p * 0.3F);
            tFCoreX = -0.22F + Mth.sin(ageInTicks * 1.3F) * 0.18F;
            tFTendrilsX = 0.25F + Mth.sin(ageInTicks * 0.85F) * 0.35F;
            banishSpeed = 0.12F + p * 0.34F;
            blendRate = 0.60F;
        }

        // 3. 推进增量积分转环角度
        st.heraldHaloAngle += haloSpeed * dt;
        st.maskOrbitAngle += maskSpeed * dt;
        st.finalRingAngle += ringSpeed * dt;
        st.finalCrownAngle += crownSpeed * dt;
        if (isBanishing) {
            st.banishRigAngle -= banishSpeed * dt;
        }

        // 4. 指数阻尼平滑更新关节姿态（切形态瞬帧直接 snap 杜绝残影错位）
        float alpha = snapPose ? 1.0F : (1.0F - (float) Math.exp(-dt * blendRate));
        st.rootX = Mth.lerp(alpha, st.rootX, tRootX);
        st.rootY = Mth.lerp(alpha, st.rootY, tRootY);
        st.rootZRot = Mth.lerp(alpha, st.rootZRot, tRootZRot);

        st.heraldTorsoX = Mth.lerp(alpha, st.heraldTorsoX, tHTorsoX);
        st.heraldTorsoY = Mth.lerp(alpha, st.heraldTorsoY, tHTorsoY);
        st.heraldArmLX = Mth.lerp(alpha, st.heraldArmLX, tHArmLX);
        st.heraldArmLZ = Mth.lerp(alpha, st.heraldArmLZ, tHArmLZ);
        st.heraldArmRX = Mth.lerp(alpha, st.heraldArmRX, tHArmRX);
        st.heraldArmRZ = Mth.lerp(alpha, st.heraldArmRZ, tHArmRZ);
        st.heraldHaloX = Mth.lerp(alpha, st.heraldHaloX, tHHaloX);

        st.rivenTorsoX = Mth.lerp(alpha, st.rivenTorsoX, tRTorsoX);
        st.rivenTorsoY = Mth.lerp(alpha, st.rivenTorsoY, tRTorsoY);
        st.rivenArmLX = Mth.lerp(alpha, st.rivenArmLX, tRArmLX);
        st.rivenArmLZ = Mth.lerp(alpha, st.rivenArmLZ, tRArmLZ);
        st.rivenArmRX = Mth.lerp(alpha, st.rivenArmRX, tRArmRX);
        st.rivenArmRZ = Mth.lerp(alpha, st.rivenArmRZ, tRArmRZ);
        st.rivenWingLY = Mth.lerp(alpha, st.rivenWingLY, tRWingLY);
        st.rivenWingRY = Mth.lerp(alpha, st.rivenWingRY, tRWingRY);

        st.finalCoreX = Mth.lerp(alpha, st.finalCoreX, tFCoreX);
        st.finalRingX = Mth.lerp(alpha, st.finalRingX, tFRingX);
        st.finalLimbsZ = Mth.lerp(alpha, st.finalLimbsZ, tFLimbsZ);
        st.finalTendrilsX = Mth.lerp(alpha, st.finalTendrilsX, tFTendrilsX);
        st.seeded = true;

        applyCachedPose(st, bob, yawRad, pitchRad, ageInTicks, showHerald, showRiven, showFinal, isBanishing);
    }

    private void applyCachedPose(AnimState st, float bob, float yawRad, float pitchRad, float ageInTicks,
                                 boolean showHerald, boolean showRiven, boolean showFinal, boolean isBanishing) {
        this.root.x = st.rootX;
        this.root.y = st.rootY;
        this.root.z = 0.0F;
        this.root.xRot = 0.0F;
        this.root.yRot = 0.0F;
        this.root.zRot = st.rootZRot;

        if (showHerald) {
            this.heraldTorso.xRot = st.heraldTorsoX;
            this.heraldTorso.yRot = st.heraldTorsoY;
            this.heraldTorso.zRot = 0.0F;
            this.heraldHead.yRot = yawRad;
            this.heraldHead.xRot = pitchRad;
            this.heraldSkirt.xRot = 0.05F + Mth.sin(ageInTicks * 0.09F) * 0.07F;
            this.heraldArmL.xRot = st.heraldArmLX;
            this.heraldArmL.zRot = st.heraldArmLZ;
            this.heraldArmR.xRot = st.heraldArmRX;
            this.heraldArmR.zRot = st.heraldArmRZ;
            this.heraldHalo.xRot = st.heraldHaloX;
            this.heraldHalo.zRot = st.heraldHaloAngle;
            this.heraldBoneArms.zRot = Mth.sin(ageInTicks * 0.11F) * 0.09F;
            this.heraldMaskShards.y = -8.0F + Mth.sin(ageInTicks * 0.12F) * 1.4F;
            this.heraldMaskShards.yRot = st.maskOrbitAngle;
        }
        if (showRiven) {
            this.rivenTorso.xRot = st.rivenTorsoX;
            this.rivenTorso.yRot = st.rivenTorsoY;
            this.rivenHead.yRot = yawRad;
            this.rivenHead.xRot = pitchRad;
            this.rivenArmL.xRot = st.rivenArmLX;
            this.rivenArmL.zRot = st.rivenArmLZ;
            this.rivenArmR.xRot = st.rivenArmRX;
            this.rivenArmR.zRot = st.rivenArmRZ;
            this.rivenWingL.yRot = st.rivenWingLY;
            this.rivenWingR.yRot = st.rivenWingRY;
        }
        if (showFinal) {
            this.finalCore.xRot = st.finalCoreX;
            this.finalCore.yRot = yawRad * 0.45F + Mth.sin(ageInTicks * 0.04F) * 0.12F;
            this.finalCrown.y = -14.0F + Mth.sin(ageInTicks * 0.11F) * 1.1F;
            this.finalCrown.yRot = st.finalCrownAngle;
            this.finalLimbs.zRot = st.finalLimbsZ;
            this.finalRing.xRot = st.finalRingX;
            this.finalRing.yRot = st.finalRingAngle * 1.35F;
            this.finalRing.zRot = st.finalRingAngle;
            this.finalTendrils.xRot = st.finalTendrilsX;
            this.finalTendrils.zRot = Mth.cos(ageInTicks * 0.11F) * 0.10F;
        }
        if (isBanishing) {
            this.banishRig.yRot = st.banishRigAngle;
            this.banishRig.xRot = Mth.sin(ageInTicks * 0.35F) * 0.16F;
        }
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.root.render(poseStack, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
