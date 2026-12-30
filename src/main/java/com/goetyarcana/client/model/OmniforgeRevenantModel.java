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
        float lastAttackId = 0;
        float morphElapsed = 0.0F;
        float recoveryTimer = 0.0F;
        int recoveryAtkId = 0;
        float lastRealHp = -1.0F;
        float lastAdaptiveDr = 0.0F;
        float staggerTimer = 0.0F;
        boolean seeded = false;

        // 增量积分旋转角（彻底消除 ageInTicks * 变化速率 导致的暴跳抽搐）
        float heraldHaloAngle = 0.0F;
        float maskOrbitAngle = 0.0F;
        float ossianHaloAngle = 0.0F;
        float jesterMaskAngle = 0.0F;
        float oracleAstrolabeAngle = 0.0F;
        float tempestVortexAngle = 0.0F;
        float abyssCrownAngle = 0.0F;
        float finalRingAngle = 0.0F;
        float finalCrownAngle = 0.0F;
        float banishRigAngle = 0.0F;

        // 关键关节平滑姿态缓存
        float rootX = 0.0F, rootY = 0.0F, rootZRot = 0.0F;
        float heraldTorsoX = 0.04F, heraldTorsoY = 0.0F;
        float heraldArmLX = -0.14F, heraldArmLZ = -0.10F, heraldArmRX = -0.18F, heraldArmRZ = 0.10F;
        float heraldHaloX = 0.0F;
        float ossianTorsoX = 0.04F, ossianTorsoY = 0.0F, ossianArmLX = -0.22F, ossianArmLZ = -0.10F, ossianArmRX = -0.20F, ossianArmRZ = 0.12F;
        float jesterTorsoX = 0.04F, jesterTorsoY = 0.0F, jesterArmLX = -0.18F, jesterArmLZ = -0.10F, jesterArmRX = -0.18F, jesterArmRZ = 0.10F, jesterCrossZ = 0.0F;
        float oracleTorsoX = 0.04F, oracleTorsoY = 0.0F, oracleArmLX = -0.15F, oracleArmLZ = -0.10F, oracleArmRX = -0.20F, oracleArmRZ = 0.10F, oracleAntlersX = 0.0F;
        float rivenTorsoX = 0.06F, rivenTorsoY = 0.0F;
        float rivenArmLX = -0.28F, rivenArmLZ = -0.14F, rivenArmRX = -0.22F, rivenArmRZ = 0.14F;
        float rivenWingLY = -0.22F, rivenWingRY = 0.22F;
        float tempestTorsoX = 0.05F, tempestTorsoY = 0.0F, tempestArmLX = -0.20F, tempestArmLZ = -0.12F, tempestArmRX = -0.20F, tempestArmRZ = 0.12F;
        float tempestWingLY = -0.18F, tempestWingRY = 0.18F;
        float abyssGateX = 0.0F, abyssGateY = 0.0F, abyssTentLZ = 0.0F, abyssTentRZ = 0.0F;
        float finalCoreX = 0.0F, finalCoreY = 0.0F, finalRingX = 0.22F, finalLimbsZ = 0.0F, finalTendrilsX = 0.10F;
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

    private final ModelPart formOssian;
    private final ModelPart ossianTorso;
    private final ModelPart ossianSpineTail;
    private final ModelPart ossianHead;
    private final ModelPart ossianArmR;
    private final ModelPart ossianArmL;
    private final ModelPart ossianSubArms;
    private final ModelPart ossianHalo;

    private final ModelPart formJester;
    private final ModelPart jesterTorso;
    private final ModelPart jesterSkirt;
    private final ModelPart jesterHead;
    private final ModelPart jesterMasks;
    private final ModelPart jesterCross;
    private final ModelPart jesterArmR;
    private final ModelPart jesterArmL;

    private final ModelPart formOracle;
    private final ModelPart oracleTorso;
    private final ModelPart oracleAstrolabe;
    private final ModelPart oracleHead;
    private final ModelPart oracleArmR;
    private final ModelPart oracleArmL;
    private final ModelPart oracleAntlers;

    private final ModelPart formRiven;
    private final ModelPart rivenTorso;
    private final ModelPart rivenHead;
    private final ModelPart rivenArmL;
    private final ModelPart rivenArmR;
    private final ModelPart rivenWingL;
    private final ModelPart rivenWingR;

    private final ModelPart formTempest;
    private final ModelPart tempestTorso;
    private final ModelPart tempestVortex;
    private final ModelPart tempestHead;
    private final ModelPart tempestArmR;
    private final ModelPart tempestArmL;
    private final ModelPart tempestWingL;
    private final ModelPart tempestWingR;

    private final ModelPart formAbyss;
    private final ModelPart abyssGate;
    private final ModelPart abyssCrown;
    private final ModelPart abyssMaw;
    private final ModelPart abyssTentaclesL;
    private final ModelPart abyssTentaclesR;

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

        this.formOssian = this.root.getChild("form_ossian");
        this.ossianTorso = this.formOssian.getChild("ossian_torso");
        this.ossianSpineTail = this.ossianTorso.getChild("ossian_spine_tail");
        this.ossianHead = this.ossianTorso.getChild("ossian_head");
        this.ossianArmR = this.ossianTorso.getChild("ossian_arm_r");
        this.ossianArmL = this.ossianTorso.getChild("ossian_arm_l");
        this.ossianSubArms = this.ossianTorso.getChild("ossian_sub_arms");
        this.ossianHalo = this.ossianTorso.getChild("ossian_halo");

        this.formJester = this.root.getChild("form_jester");
        this.jesterTorso = this.formJester.getChild("jester_torso");
        this.jesterSkirt = this.jesterTorso.getChild("jester_skirt");
        this.jesterHead = this.jesterTorso.getChild("jester_head");
        this.jesterMasks = this.jesterTorso.getChild("jester_masks");
        this.jesterCross = this.jesterTorso.getChild("jester_cross");
        this.jesterArmR = this.jesterTorso.getChild("jester_arm_r");
        this.jesterArmL = this.jesterTorso.getChild("jester_arm_l");

        this.formOracle = this.root.getChild("form_oracle");
        this.oracleTorso = this.formOracle.getChild("oracle_torso");
        this.oracleAstrolabe = this.oracleTorso.getChild("oracle_astrolabe");
        this.oracleHead = this.oracleTorso.getChild("oracle_head");
        this.oracleArmR = this.oracleTorso.getChild("oracle_arm_r");
        this.oracleArmL = this.oracleTorso.getChild("oracle_arm_l");
        this.oracleAntlers = this.oracleTorso.getChild("oracle_antlers");

        this.formRiven = this.root.getChild("form_riven");
        this.rivenTorso = this.formRiven.getChild("riven_torso");
        this.rivenHead = this.rivenTorso.getChild("riven_head");
        this.rivenArmL = this.rivenTorso.getChild("riven_arm_l");
        this.rivenArmR = this.rivenTorso.getChild("riven_arm_r");
        this.rivenWingL = this.rivenTorso.getChild("riven_wing_l");
        this.rivenWingR = this.rivenTorso.getChild("riven_wing_r");

        this.formTempest = this.root.getChild("form_tempest");
        this.tempestTorso = this.formTempest.getChild("tempest_torso");
        this.tempestVortex = this.tempestTorso.getChild("tempest_vortex");
        this.tempestHead = this.tempestTorso.getChild("tempest_head");
        this.tempestArmR = this.tempestTorso.getChild("tempest_arm_r");
        this.tempestArmL = this.tempestTorso.getChild("tempest_arm_l");
        this.tempestWingL = this.tempestTorso.getChild("tempest_wing_l");
        this.tempestWingR = this.tempestTorso.getChild("tempest_wing_r");

        this.formAbyss = this.root.getChild("form_abyss");
        this.abyssGate = this.formAbyss.getChild("abyss_gate");
        this.abyssCrown = this.abyssGate.getChild("abyss_crown");
        this.abyssMaw = this.abyssGate.getChild("abyss_maw");
        this.abyssTentaclesL = this.abyssGate.getChild("abyss_tentacles_l");
        this.abyssTentaclesR = this.abyssGate.getChild("abyss_tentacles_r");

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
                        .texOffs(176, 50).addBox(-5.0F, -8.0F, -3.0F, 10.0F, 14.0F, 6.0F)
                        .texOffs(274, 122).addBox(-4.0F, 6.0F, -3.0F, 8.0F, 6.0F, 5.0F)
                        .texOffs(276, 168).addBox(-2.0F, -5.0F, -4.0F, 4.0F, 7.0F, 1.0F)
                        .texOffs(186, 147).addBox(-3.0F, -6.0F, -4.0F, 1.0F, 9.0F, 1.0F)
                        .texOffs(191, 147).addBox(2.0F, -6.0F, -4.0F, 1.0F, 9.0F, 1.0F)
                        .texOffs(315, 158).addBox(-4.0F, -9.0F, -3.0F, 8.0F, 2.0F, 6.0F)
                        .texOffs(481, 108).addBox(-11.0F, -9.0F, -4.0F, 6.0F, 4.0F, 8.0F)
                        .texOffs(365, 168).addBox(-12.0F, -10.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                        .texOffs(1, 122).addBox(5.0F, -9.0F, -4.0F, 6.0F, 4.0F, 8.0F)
                        .texOffs(382, 168).addBox(8.0F, -10.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, -4.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_skirt = p_herald_torso.addOrReplaceChild("herald_skirt",
                CubeListBuilder.create()
                        .texOffs(399, 50).addBox(-5.0F, 0.0F, -4.0F, 4.0F, 16.0F, 2.0F)
                        .texOffs(412, 50).addBox(1.0F, 0.0F, -4.0F, 4.0F, 16.0F, 2.0F)
                        .texOffs(238, 91).addBox(-2.0F, 0.0F, -4.0F, 4.0F, 14.0F, 1.0F)
                        .texOffs(39, 50).addBox(-6.0F, 0.0F, -2.0F, 2.0F, 17.0F, 5.0F)
                        .texOffs(54, 50).addBox(4.0F, 0.0F, -2.0F, 2.0F, 17.0F, 5.0F)
                        .texOffs(304, 50).addBox(-5.0F, 0.0F, 3.0F, 10.0F, 17.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 10.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_head = p_herald_torso.addOrReplaceChild("herald_head",
                CubeListBuilder.create()
                        .texOffs(451, 50).addBox(-4.0F, -9.0F, -4.0F, 8.0F, 9.0F, 8.0F)
                        .texOffs(196, 168).addBox(-3.0F, -8.0F, -5.0F, 6.0F, 7.0F, 1.0F)
                        .texOffs(211, 122).addBox(-1.0F, -19.0F, -2.0F, 2.0F, 10.0F, 2.0F)
                        .texOffs(404, 216).addBox(-1.0F, -16.0F, -3.0F, 2.0F, 2.0F, 1.0F)
                        .texOffs(101, 158).addBox(-4.0F, -15.0F, -2.0F, 2.0F, 7.0F, 2.0F)
                        .texOffs(110, 158).addBox(2.0F, -15.0F, -2.0F, 2.0F, 7.0F, 2.0F)
                        .texOffs(351, 177).addBox(-6.0F, -13.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                        .texOffs(360, 177).addBox(4.0F, -13.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -9.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_arm_r = p_herald_torso.addOrReplaceChild("herald_arm_r",
                CubeListBuilder.create()
                        .texOffs(440, 73).addBox(-3.0F, -1.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                        .texOffs(196, 147).addBox(-4.0F, 9.0F, -3.0F, 5.0F, 4.0F, 5.0F)
                        .texOffs(10, 1).addBox(-3.0F, -18.0F, -8.0F, 2.0F, 42.0F, 2.0F)
                        .texOffs(344, 158).addBox(-5.0F, -24.0F, -10.0F, 6.0F, 2.0F, 6.0F)
                        .texOffs(475, 122).addBox(-6.0F, -22.0F, -9.0F, 2.0F, 7.0F, 4.0F)
                        .texOffs(488, 122).addBox(0.0F, -22.0F, -9.0F, 2.0F, 7.0F, 4.0F)
                        .texOffs(26, 168).addBox(-4.0F, -22.0F, -9.0F, 4.0F, 4.0F, 4.0F)
                , PartPose.offsetAndRotation(-8.0F, -5.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_arm_l = p_herald_torso.addOrReplaceChild("herald_arm_l",
                CubeListBuilder.create()
                        .texOffs(457, 73).addBox(-1.0F, -1.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                        .texOffs(217, 147).addBox(-1.0F, 9.0F, -3.0F, 5.0F, 4.0F, 5.0F)
                        .texOffs(262, 199).addBox(-1.0F, 5.0F, -9.0F, 4.0F, 1.0F, 4.0F)
                        .texOffs(157, 216).addBox(0.0F, 2.0F, -8.0F, 2.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(8.0F, -5.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_halo = p_herald_torso.addOrReplaceChild("herald_halo",
                CubeListBuilder.create()
                        .texOffs(109, 177).addBox(11.0F, -3.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(120, 177).addBox(7.0F, 5.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(131, 177).addBox(-1.0F, 9.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(142, 177).addBox(-9.0F, 5.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(153, 177).addBox(-13.0F, -3.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(164, 177).addBox(-9.0F, -11.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(175, 177).addBox(-1.0F, -15.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(186, 177).addBox(7.0F, -11.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -6.0F, 6.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_bone_arms = p_herald_torso.addOrReplaceChild("herald_bone_arms",
                CubeListBuilder.create()
                        .texOffs(209, 205).addBox(-20.0F, -4.0F, -1.0F, 14.0F, 2.0F, 2.0F)
                        .texOffs(211, 168).addBox(-23.0F, -6.0F, -3.0F, 3.0F, 5.0F, 3.0F)
                        .texOffs(275, 205).addBox(-18.0F, 4.0F, -1.0F, 12.0F, 2.0F, 2.0F)
                        .texOffs(224, 168).addBox(-21.0F, 2.0F, -3.0F, 3.0F, 5.0F, 3.0F)
                        .texOffs(242, 205).addBox(6.0F, -4.0F, -1.0F, 14.0F, 2.0F, 2.0F)
                        .texOffs(237, 168).addBox(20.0F, -6.0F, -3.0F, 3.0F, 5.0F, 3.0F)
                        .texOffs(304, 205).addBox(6.0F, 4.0F, -1.0F, 12.0F, 2.0F, 2.0F)
                        .texOffs(250, 168).addBox(18.0F, 2.0F, -3.0F, 3.0F, 5.0F, 3.0F)
                , PartPose.offsetAndRotation(0.0F, -3.0F, 4.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_herald_mask_shards = p_herald_torso.addOrReplaceChild("herald_mask_shards",
                CubeListBuilder.create()
                        .texOffs(447, 147).addBox(-15.0F, -4.0F, -6.0F, 5.0F, 7.0F, 2.0F)
                        .texOffs(462, 147).addBox(10.0F, -2.0F, -6.0F, 5.0F, 7.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -8.0F, -1.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_form_riven = p_omniforge_root.addOrReplaceChild("form_riven",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_torso = p_form_riven.addOrReplaceChild("riven_torso",
                CubeListBuilder.create()
                        .texOffs(263, 1).addBox(1.0F, -9.0F, -4.0F, 7.0F, 16.0F, 7.0F)
                        .texOffs(292, 1).addBox(-8.0F, -9.0F, -4.0F, 7.0F, 16.0F, 7.0F)
                        .texOffs(142, 73).addBox(-1.0F, -7.0F, -2.0F, 2.0F, 13.0F, 4.0F)
                        .texOffs(358, 205).addBox(-4.0F, -6.0F, -5.0F, 8.0F, 2.0F, 2.0F)
                        .texOffs(379, 205).addBox(-4.0F, -2.0F, -5.0F, 8.0F, 2.0F, 2.0F)
                        .texOffs(400, 205).addBox(-4.0F, 2.0F, -5.0F, 8.0F, 2.0F, 2.0F)
                        .texOffs(421, 205).addBox(-4.0F, 5.0F, -5.0F, 8.0F, 2.0F, 2.0F)
                        .texOffs(321, 1).addBox(1.0F, 7.0F, -3.0F, 6.0F, 17.0F, 6.0F)
                        .texOffs(346, 1).addBox(-7.0F, 7.0F, -3.0F, 6.0F, 17.0F, 6.0F)
                , PartPose.offsetAndRotation(0.0F, -4.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_head = p_riven_torso.addOrReplaceChild("riven_head",
                CubeListBuilder.create()
                        .texOffs(130, 91).addBox(1.0F, -8.0F, -4.0F, 4.0F, 8.0F, 7.0F)
                        .texOffs(153, 91).addBox(-5.0F, -8.0F, -4.0F, 4.0F, 8.0F, 7.0F)
                        .texOffs(411, 216).addBox(2.0F, -5.0F, -5.0F, 2.0F, 2.0F, 1.0F)
                        .texOffs(418, 216).addBox(-4.0F, -5.0F, -5.0F, 2.0F, 2.0F, 1.0F)
                        .texOffs(119, 158).addBox(3.0F, -15.0F, -2.0F, 2.0F, 7.0F, 2.0F)
                        .texOffs(369, 177).addBox(5.0F, -19.0F, -2.0F, 2.0F, 5.0F, 2.0F)
                        .texOffs(128, 158).addBox(-5.0F, -15.0F, -2.0F, 2.0F, 7.0F, 2.0F)
                        .texOffs(378, 177).addBox(-7.0F, -19.0F, -2.0F, 2.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -10.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_arm_l = p_riven_torso.addOrReplaceChild("riven_arm_l",
                CubeListBuilder.create()
                        .texOffs(329, 50).addBox(-1.0F, -1.0F, -3.0F, 5.0F, 13.0F, 6.0F)
                        .texOffs(396, 147).addBox(0.0F, 10.0F, -2.0F, 4.0F, 5.0F, 4.0F)
                , PartPose.offsetAndRotation(9.0F, -6.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_frost_sword = p_riven_arm_l.addOrReplaceChild("riven_frost_sword",
                CubeListBuilder.create()
                        .texOffs(92, 135).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 9.0F, 2.0F)
                        .texOffs(399, 168).addBox(-2.0F, 6.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                        .texOffs(166, 216).addBox(-1.0F, 9.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(450, 91).addBox(-2.0F, -6.0F, -5.0F, 4.0F, 3.0F, 10.0F)
                        .texOffs(197, 177).addBox(-1.0F, -9.0F, -7.0F, 2.0F, 4.0F, 3.0F)
                        .texOffs(208, 177).addBox(-1.0F, -9.0F, 4.0F, 2.0F, 4.0F, 3.0F)
                        .texOffs(416, 168).addBox(-2.0F, -6.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                        .texOffs(125, 73).addBox(-1.0F, -17.0F, -3.0F, 2.0F, 11.0F, 6.0F)
                        .texOffs(1, 135).addBox(-2.0F, -16.0F, -1.0F, 4.0F, 9.0F, 2.0F)
                        .texOffs(28, 205).addBox(-1.0F, -15.0F, -4.0F, 2.0F, 4.0F, 1.0F)
                        .texOffs(35, 205).addBox(-1.0F, -15.0F, 3.0F, 2.0F, 4.0F, 1.0F)
                        .texOffs(225, 91).addBox(-1.0F, -28.0F, -2.0F, 2.0F, 11.0F, 4.0F)
                        .texOffs(387, 177).addBox(-1.0F, -33.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                        .texOffs(417, 192).addBox(0.0F, -37.0F, -1.0F, 1.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(2.5F, 12.0F, -2.0F, 1.1F, 0.3F, 0.2F));
        PartDefinition p_riven_arm_r = p_riven_torso.addOrReplaceChild("riven_arm_r",
                CubeListBuilder.create()
                        .texOffs(259, 50).addBox(-4.0F, -1.0F, -3.0F, 5.0F, 14.0F, 6.0F)
                        .texOffs(301, 122).addBox(-5.0F, 11.0F, -4.0F, 6.0F, 4.0F, 7.0F)
                        .texOffs(164, 158).addBox(-6.0F, 13.0F, -5.0F, 1.0F, 7.0F, 2.0F)
                        .texOffs(172, 147).addBox(-5.0F, 15.0F, -3.0F, 1.0F, 8.0F, 2.0F)
                        .texOffs(238, 122).addBox(-3.0F, 15.0F, -5.0F, 1.0F, 10.0F, 2.0F)
                        .texOffs(179, 147).addBox(0.0F, 14.0F, -2.0F, 1.0F, 8.0F, 2.0F)
                , PartPose.offsetAndRotation(-9.0F, -6.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_wing_l = p_riven_torso.addOrReplaceChild("riven_wing_l",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(6.0F, -6.0F, 4.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_wl_0 = p_riven_wing_l.addOrReplaceChild("riven_wl_0",
                CubeListBuilder.create()
                        .texOffs(48, 199).addBox(0.0F, -1.0F, -1.0F, 18.0F, 3.0F, 2.0F)
                        .texOffs(61, 211).addBox(15.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -7.0F, 0.0F, 0.0F, 0.0F, -0.6F));
        PartDefinition p_riven_wl_1 = p_riven_wing_l.addOrReplaceChild("riven_wl_1",
                CubeListBuilder.create()
                        .texOffs(424, 192).addBox(0.0F, -1.0F, -1.0F, 21.0F, 3.0F, 2.0F)
                        .texOffs(74, 211).addBox(18.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -2.0F, 0.0F, 0.0F, 0.0F, -0.2F));
        PartDefinition p_riven_wl_2 = p_riven_wing_l.addOrReplaceChild("riven_wl_2",
                CubeListBuilder.create()
                        .texOffs(130, 199).addBox(0.0F, -1.0F, -1.0F, 16.0F, 3.0F, 2.0F)
                        .texOffs(87, 211).addBox(13.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 3.0F, 0.0F, 0.0F, 0.0F, 0.1F));
        PartDefinition p_riven_wl_3 = p_riven_wing_l.addOrReplaceChild("riven_wl_3",
                CubeListBuilder.create()
                        .texOffs(204, 199).addBox(0.0F, -1.0F, -1.0F, 12.0F, 3.0F, 2.0F)
                        .texOffs(100, 211).addBox(9.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 7.0F, 0.0F, 0.0F, 0.0F, 0.5F));
        PartDefinition p_riven_wing_r = p_riven_torso.addOrReplaceChild("riven_wing_r",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(-6.0F, -6.0F, 4.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_riven_wr_0 = p_riven_wing_r.addOrReplaceChild("riven_wr_0",
                CubeListBuilder.create()
                        .texOffs(89, 199).addBox(-18.0F, -1.0F, -1.0F, 18.0F, 3.0F, 2.0F)
                        .texOffs(113, 211).addBox(-19.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -7.0F, 0.0F, 0.0F, 0.0F, 0.6F));
        PartDefinition p_riven_wr_1 = p_riven_wing_r.addOrReplaceChild("riven_wr_1",
                CubeListBuilder.create()
                        .texOffs(1, 199).addBox(-21.0F, -1.0F, -1.0F, 21.0F, 3.0F, 2.0F)
                        .texOffs(126, 211).addBox(-22.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -2.0F, 0.0F, 0.0F, 0.0F, 0.2F));
        PartDefinition p_riven_wr_2 = p_riven_wing_r.addOrReplaceChild("riven_wr_2",
                CubeListBuilder.create()
                        .texOffs(167, 199).addBox(-16.0F, -1.0F, -1.0F, 16.0F, 3.0F, 2.0F)
                        .texOffs(139, 211).addBox(-17.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 3.0F, 0.0F, 0.0F, 0.0F, -0.1F));
        PartDefinition p_riven_wr_3 = p_riven_wing_r.addOrReplaceChild("riven_wr_3",
                CubeListBuilder.create()
                        .texOffs(233, 199).addBox(-12.0F, -1.0F, -1.0F, 12.0F, 3.0F, 2.0F)
                        .texOffs(152, 211).addBox(-13.0F, -2.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 7.0F, 0.0F, 0.0F, 0.0F, -0.5F));
        PartDefinition p_form_final = p_omniforge_root.addOrReplaceChild("form_final",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(0.0F, -4.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_final_core = p_form_final.addOrReplaceChild("final_core",
                CubeListBuilder.create()
                        .texOffs(82, 1).addBox(-7.0F, -9.0F, -5.0F, 14.0F, 18.0F, 10.0F)
                        .texOffs(69, 50).addBox(-8.0F, -10.0F, -6.0F, 2.0F, 20.0F, 2.0F)
                        .texOffs(78, 50).addBox(6.0F, -10.0F, -6.0F, 2.0F, 20.0F, 2.0F)
                        .texOffs(87, 50).addBox(-8.0F, -10.0F, 4.0F, 2.0F, 20.0F, 2.0F)
                        .texOffs(96, 50).addBox(6.0F, -10.0F, 4.0F, 2.0F, 20.0F, 2.0F)
                        .texOffs(22, 147).addBox(-3.0F, -4.0F, -7.0F, 6.0F, 8.0F, 2.0F)
                        .texOffs(135, 192).addBox(-7.0F, -8.0F, -7.0F, 4.0F, 4.0F, 2.0F)
                        .texOffs(148, 192).addBox(3.0F, -8.0F, -7.0F, 4.0F, 4.0F, 2.0F)
                        .texOffs(161, 192).addBox(-7.0F, 4.0F, -7.0F, 4.0F, 4.0F, 2.0F)
                        .texOffs(174, 192).addBox(3.0F, 4.0F, -7.0F, 4.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_final_crown = p_form_final.addOrReplaceChild("final_crown",
                CubeListBuilder.create()
                        .texOffs(363, 192).addBox(-9.0F, -4.0F, -2.0F, 2.0F, 4.0F, 2.0F)
                        .texOffs(396, 177).addBox(-7.0F, -5.0F, -2.0F, 2.0F, 5.0F, 2.0F)
                        .texOffs(137, 158).addBox(-4.0F, -7.0F, -3.0F, 2.0F, 7.0F, 2.0F)
                        .texOffs(101, 135).addBox(-1.0F, -9.0F, -3.0F, 2.0F, 9.0F, 2.0F)
                        .texOffs(146, 158).addBox(2.0F, -7.0F, -3.0F, 2.0F, 7.0F, 2.0F)
                        .texOffs(405, 177).addBox(5.0F, -5.0F, -2.0F, 2.0F, 5.0F, 2.0F)
                        .texOffs(372, 192).addBox(7.0F, -4.0F, -2.0F, 2.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -14.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_final_limbs = p_form_final.addOrReplaceChild("final_limbs",
                CubeListBuilder.create()
                        .texOffs(171, 158).addBox(-22.0F, -9.0F, -2.0F, 14.0F, 4.0F, 4.0F)
                        .texOffs(130, 122).addBox(-16.0F, -10.0F, -3.0F, 2.0F, 6.0F, 6.0F)
                        .texOffs(43, 168).addBox(-25.0F, -11.0F, -3.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(208, 158).addBox(8.0F, -7.0F, -2.0F, 14.0F, 4.0F, 4.0F)
                        .texOffs(147, 122).addBox(14.0F, -8.0F, -3.0F, 2.0F, 6.0F, 6.0F)
                        .texOffs(60, 168).addBox(22.0F, -9.0F, -3.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(245, 158).addBox(-21.0F, 2.0F, -2.0F, 13.0F, 4.0F, 4.0F)
                        .texOffs(164, 122).addBox(-16.0F, 1.0F, -3.0F, 2.0F, 6.0F, 6.0F)
                        .texOffs(77, 168).addBox(-24.0F, 4.0F, -3.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(280, 158).addBox(8.0F, 3.0F, -2.0F, 13.0F, 4.0F, 4.0F)
                        .texOffs(181, 122).addBox(13.0F, 2.0F, -3.0F, 2.0F, 6.0F, 6.0F)
                        .texOffs(94, 168).addBox(21.0F, 5.0F, -3.0F, 4.0F, 4.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_final_ring = p_form_final.addOrReplaceChild("final_ring",
                CubeListBuilder.create()
                        .texOffs(187, 192).addBox(22.0F, -1.0F, -1.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(175, 216).addBox(17.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(200, 192).addBox(18.0F, 9.0F, 2.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(184, 216).addBox(14.0F, 7.0F, 1.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(213, 192).addBox(9.0F, 15.0F, 4.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(193, 216).addBox(6.0F, 12.0F, 3.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(226, 192).addBox(-4.0F, 17.0F, 4.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(202, 216).addBox(-4.0F, 13.0F, 3.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(239, 192).addBox(-16.0F, 13.0F, 3.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(211, 216).addBox(-13.0F, 10.0F, 2.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(252, 192).addBox(-23.0F, 4.0F, 0.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(220, 216).addBox(-18.0F, 3.0F, 0.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(265, 192).addBox(-23.0F, -6.0F, -2.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(229, 216).addBox(-18.0F, -5.0F, -2.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(278, 192).addBox(-16.0F, -15.0F, -5.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(238, 216).addBox(-13.0F, -12.0F, -4.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(291, 192).addBox(-4.0F, -19.0F, -6.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(247, 216).addBox(-4.0F, -15.0F, -5.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(304, 192).addBox(9.0F, -17.0F, -6.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(256, 216).addBox(6.0F, -14.0F, -5.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(317, 192).addBox(18.0F, -11.0F, -4.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(265, 216).addBox(14.0F, -9.0F, -3.0F, 2.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 1.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_final_tendrils = p_form_final.addOrReplaceChild("final_tendrils",
                CubeListBuilder.create()
                        .texOffs(194, 73).addBox(-7.0F, 0.0F, -1.0F, 2.0F, 15.0F, 2.0F)
                        .texOffs(157, 50).addBox(-4.0F, 0.0F, -1.0F, 2.0F, 19.0F, 2.0F)
                        .texOffs(396, 1).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 21.0F, 2.0F)
                        .texOffs(295, 50).addBox(2.0F, 0.0F, -1.0F, 2.0F, 18.0F, 2.0F)
                        .texOffs(203, 73).addBox(5.0F, 0.0F, -1.0F, 2.0F, 15.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 10.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_banish_rig = p_omniforge_root.addOrReplaceChild("banish_rig",
                CubeListBuilder.create()
                        .texOffs(165, 211).addBox(-20.0F, -17.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(178, 211).addBox(-17.0F, -14.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(191, 211).addBox(-14.0F, -11.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(204, 211).addBox(-10.0F, -8.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(217, 211).addBox(-7.0F, -5.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(230, 211).addBox(16.0F, -17.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(243, 211).addBox(13.0F, -14.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(256, 211).addBox(10.0F, -11.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(269, 211).addBox(6.0F, -8.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(282, 211).addBox(3.0F, -5.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(295, 211).addBox(-20.0F, 11.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(308, 211).addBox(-17.0F, 9.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(321, 211).addBox(-14.0F, 7.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(334, 211).addBox(-10.0F, 5.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(347, 211).addBox(-7.0F, 2.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(360, 211).addBox(16.0F, 11.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(373, 211).addBox(13.0F, 9.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(386, 211).addBox(10.0F, 7.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(399, 211).addBox(6.0F, 5.0F, 1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(412, 211).addBox(3.0F, 2.0F, -4.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(425, 211).addBox(14.0F, -15.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(438, 211).addBox(6.0F, -15.0F, 13.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(451, 211).addBox(-10.0F, -15.0F, 13.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(464, 211).addBox(-18.0F, -15.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(477, 211).addBox(-10.0F, -15.0F, -15.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(490, 211).addBox(6.0F, -15.0F, -15.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(1, 216).addBox(19.0F, -1.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(14, 216).addBox(9.0F, -1.0F, 17.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(27, 216).addBox(-12.0F, -1.0F, 17.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(40, 216).addBox(-23.0F, -1.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(53, 216).addBox(-13.0F, -1.0F, -19.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(66, 216).addBox(8.0F, -1.0F, -19.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(79, 216).addBox(12.0F, 11.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(92, 216).addBox(5.0F, 11.0F, 11.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(105, 216).addBox(-9.0F, 11.0F, 11.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(118, 216).addBox(-16.0F, 11.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(131, 216).addBox(-9.0F, 11.0F, -13.0F, 4.0F, 2.0F, 2.0F)
                        .texOffs(144, 216).addBox(5.0F, 11.0F, -13.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -4.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_form_ossian = p_omniforge_root.addOrReplaceChild("form_ossian",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_ossian_torso = p_form_ossian.addOrReplaceChild("ossian_torso",
                CubeListBuilder.create()
                        .texOffs(228, 1).addBox(-2.0F, -10.0F, 1.0F, 4.0F, 20.0F, 4.0F)
                        .texOffs(322, 108).addBox(-11.0F, -10.0F, -4.0F, 8.0F, 4.0F, 8.0F)
                        .texOffs(355, 108).addBox(3.0F, -10.0F, -4.0F, 8.0F, 4.0F, 8.0F)
                        .texOffs(1, 177).addBox(-10.0F, -12.0F, -2.0F, 3.0F, 3.0F, 4.0F)
                        .texOffs(16, 177).addBox(7.0F, -12.0F, -2.0F, 3.0F, 3.0F, 4.0F)
                        .texOffs(301, 147).addBox(-7.0F, -7.0F, -4.0F, 2.0F, 2.0F, 7.0F)
                        .texOffs(320, 147).addBox(5.0F, -7.0F, -4.0F, 2.0F, 2.0F, 7.0F)
                        .texOffs(406, 135).addBox(-6.0F, -3.0F, -5.0F, 2.0F, 2.0F, 8.0F)
                        .texOffs(427, 135).addBox(4.0F, -3.0F, -5.0F, 2.0F, 2.0F, 8.0F)
                        .texOffs(339, 147).addBox(-5.0F, 1.0F, -4.0F, 2.0F, 2.0F, 7.0F)
                        .texOffs(358, 147).addBox(3.0F, 1.0F, -4.0F, 2.0F, 2.0F, 7.0F)
                        .texOffs(378, 122).addBox(-3.0F, -5.0F, -2.0F, 6.0F, 7.0F, 4.0F)
                        .texOffs(100, 73).addBox(-5.0F, 5.0F, 2.0F, 10.0F, 15.0F, 2.0F)
                        .texOffs(369, 50).addBox(-6.0F, 5.0F, -2.0F, 2.0F, 13.0F, 5.0F)
                        .texOffs(384, 50).addBox(4.0F, 5.0F, -2.0F, 2.0F, 13.0F, 5.0F)
                , PartPose.offsetAndRotation(0.0F, -5.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_ossian_spine_tail = p_ossian_torso.addOrReplaceChild("ossian_spine_tail",
                CubeListBuilder.create()
                        .texOffs(111, 168).addBox(-2.0F, 0.0F, 0.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(31, 177).addBox(-2.0F, 5.0F, 1.0F, 3.0F, 4.0F, 3.0F)
                        .texOffs(44, 177).addBox(-2.0F, 10.0F, 3.0F, 3.0F, 4.0F, 3.0F)
                        .texOffs(381, 192).addBox(-1.0F, 15.0F, 4.0F, 2.0F, 4.0F, 2.0F)
                        .texOffs(212, 73).addBox(-5.0F, 2.0F, 1.0F, 2.0F, 16.0F, 1.0F)
                        .texOffs(219, 73).addBox(3.0F, 2.0F, 1.0F, 2.0F, 16.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 9.0F, 1.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_ossian_head = p_ossian_torso.addOrReplaceChild("ossian_head",
                CubeListBuilder.create()
                        .texOffs(1, 73).addBox(-4.0F, -9.0F, -4.0F, 8.0F, 9.0F, 8.0F)
                        .texOffs(413, 147).addBox(-3.0F, -8.0F, -4.0F, 6.0F, 7.0F, 2.0F)
                        .texOffs(425, 216).addBox(-2.0F, -6.0F, -5.0F, 2.0F, 2.0F, 1.0F)
                        .texOffs(432, 216).addBox(1.0F, -6.0F, -5.0F, 2.0F, 2.0F, 1.0F)
                        .texOffs(79, 158).addBox(-6.0F, -12.0F, -2.0F, 2.0F, 6.0F, 3.0F)
                        .texOffs(57, 177).addBox(-9.0F, -15.0F, -1.0F, 3.0F, 4.0F, 3.0F)
                        .texOffs(330, 192).addBox(-10.0F, -17.0F, -3.0F, 2.0F, 3.0F, 3.0F)
                        .texOffs(90, 158).addBox(4.0F, -12.0F, -2.0F, 2.0F, 6.0F, 3.0F)
                        .texOffs(70, 177).addBox(6.0F, -15.0F, -1.0F, 3.0F, 4.0F, 3.0F)
                        .texOffs(341, 192).addBox(8.0F, -17.0F, -3.0F, 2.0F, 3.0F, 3.0F)
                        .texOffs(320, 168).addBox(-1.0F, -15.0F, -2.0F, 2.0F, 6.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -10.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_ossian_arm_r = p_ossian_torso.addOrReplaceChild("ossian_arm_r",
                CubeListBuilder.create()
                        .texOffs(176, 91).addBox(-3.0F, -1.0F, -2.0F, 4.0F, 11.0F, 4.0F)
                        .texOffs(83, 177).addBox(-3.0F, 9.0F, -2.0F, 3.0F, 4.0F, 3.0F)
                , PartPose.offsetAndRotation(-9.0F, -7.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_ossian_scythe = p_ossian_arm_r.addOrReplaceChild("ossian_scythe",
                CubeListBuilder.create()
                        .texOffs(1, 1).addBox(-1.0F, -27.0F, -1.0F, 2.0F, 46.0F, 2.0F)
                        .texOffs(20, 192).addBox(-2.0F, -19.0F, -2.0F, 4.0F, 2.0F, 4.0F)
                        .texOffs(37, 192).addBox(-2.0F, -3.0F, -2.0F, 4.0F, 2.0F, 4.0F)
                        .texOffs(377, 147).addBox(-3.0F, -30.0F, -2.0F, 5.0F, 5.0F, 4.0F)
                        .texOffs(374, 185).addBox(-9.0F, -31.0F, -1.0F, 8.0F, 4.0F, 2.0F)
                        .texOffs(395, 185).addBox(-14.0F, -29.0F, -1.0F, 7.0F, 4.0F, 2.0F)
                        .texOffs(54, 192).addBox(-18.0F, -26.0F, -1.0F, 6.0F, 4.0F, 2.0F)
                        .texOffs(352, 192).addBox(-20.0F, -22.0F, -1.0F, 4.0F, 5.0F, 1.0F)
                        .texOffs(347, 199).addBox(2.0F, -29.0F, -1.0F, 5.0F, 3.0F, 2.0F)
                        .texOffs(395, 216).addBox(6.0F, -28.0F, -1.0F, 3.0F, 2.0F, 1.0F)
                        .texOffs(362, 199).addBox(1.0F, 14.0F, -1.0F, 5.0F, 3.0F, 2.0F)
                        .texOffs(390, 192).addBox(4.0F, 10.0F, -1.0F, 3.0F, 5.0F, 1.0F)
                , PartPose.offsetAndRotation(-1.5F, 11.0F, -2.0F, 0.7F, 0.2F, 0.1F));
        PartDefinition p_ossian_arm_l = p_ossian_torso.addOrReplaceChild("ossian_arm_l",
                CubeListBuilder.create()
                        .texOffs(193, 91).addBox(-1.0F, -1.0F, -2.0F, 4.0F, 11.0F, 4.0F)
                        .texOffs(96, 177).addBox(0.0F, 9.0F, -2.0F, 3.0F, 4.0F, 3.0F)
                        .texOffs(128, 168).addBox(-1.0F, 5.0F, -9.0F, 4.0F, 4.0F, 4.0F)
                , PartPose.offsetAndRotation(9.0F, -7.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_ossian_sub_arms = p_ossian_torso.addOrReplaceChild("ossian_sub_arms",
                CubeListBuilder.create()
                        .texOffs(442, 205).addBox(-15.0F, 0.0F, -4.0F, 7.0F, 2.0F, 2.0F)
                        .texOffs(279, 199).addBox(-17.0F, 2.0F, -5.0F, 4.0F, 1.0F, 4.0F)
                        .texOffs(399, 192).addBox(-16.0F, 3.0F, -4.0F, 2.0F, 4.0F, 2.0F)
                        .texOffs(296, 199).addBox(-17.0F, 7.0F, -5.0F, 4.0F, 1.0F, 4.0F)
                        .texOffs(461, 205).addBox(8.0F, 0.0F, -4.0F, 7.0F, 2.0F, 2.0F)
                        .texOffs(313, 199).addBox(13.0F, 2.0F, -5.0F, 4.0F, 1.0F, 4.0F)
                        .texOffs(408, 192).addBox(14.0F, 3.0F, -4.0F, 2.0F, 4.0F, 2.0F)
                        .texOffs(330, 199).addBox(13.0F, 7.0F, -5.0F, 4.0F, 1.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, 1.0F, -1.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_ossian_halo = p_ossian_torso.addOrReplaceChild("ossian_halo",
                CubeListBuilder.create()
                        .texOffs(477, 147).addBox(12.0F, -4.0F, -1.0F, 4.0F, 7.0F, 2.0F)
                        .texOffs(490, 147).addBox(5.0F, 8.0F, -1.0F, 4.0F, 7.0F, 2.0F)
                        .texOffs(1, 158).addBox(-9.0F, 8.0F, -1.0F, 4.0F, 7.0F, 2.0F)
                        .texOffs(14, 158).addBox(-16.0F, -4.0F, -1.0F, 4.0F, 7.0F, 2.0F)
                        .texOffs(27, 158).addBox(-9.0F, -16.0F, -1.0F, 4.0F, 7.0F, 2.0F)
                        .texOffs(40, 158).addBox(5.0F, -16.0F, -1.0F, 4.0F, 7.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -7.0F, 6.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_form_jester = p_omniforge_root.addOrReplaceChild("form_jester",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_jester_torso = p_form_jester.addOrReplaceChild("jester_torso",
                CubeListBuilder.create()
                        .texOffs(226, 73).addBox(-8.0F, -9.0F, -4.0F, 16.0F, 8.0F, 8.0F)
                        .texOffs(275, 73).addBox(-5.0F, -1.0F, -3.0F, 10.0F, 10.0F, 6.0F)
                        .texOffs(219, 177).addBox(-2.0F, -6.0F, -5.0F, 4.0F, 6.0F, 1.0F)
                        .texOffs(136, 108).addBox(-7.0F, -10.0F, -5.0F, 14.0F, 2.0F, 10.0F)
                        .texOffs(479, 91).addBox(-13.0F, -10.0F, -4.0F, 6.0F, 5.0F, 8.0F)
                        .texOffs(1, 108).addBox(7.0F, -10.0F, -4.0F, 6.0F, 5.0F, 8.0F)
                , PartPose.offsetAndRotation(0.0F, -5.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_jester_skirt = p_jester_torso.addOrReplaceChild("jester_skirt",
                CubeListBuilder.create()
                        .texOffs(155, 73).addBox(-6.0F, 0.0F, -4.0F, 4.0F, 15.0F, 2.0F)
                        .texOffs(282, 50).addBox(2.0F, 0.0F, -4.0F, 4.0F, 18.0F, 2.0F)
                        .texOffs(107, 108).addBox(-2.0F, 0.0F, -4.0F, 4.0F, 12.0F, 1.0F)
                        .texOffs(22, 50).addBox(-7.0F, 0.0F, -1.0F, 3.0F, 17.0F, 5.0F)
                        .texOffs(352, 50).addBox(4.0F, 0.0F, -1.0F, 3.0F, 14.0F, 5.0F)
                        .texOffs(405, 1).addBox(-5.0F, 0.0F, 3.0F, 10.0F, 20.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 8.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_jester_head = p_jester_torso.addOrReplaceChild("jester_head",
                CubeListBuilder.create()
                        .texOffs(308, 73).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F)
                        .texOffs(384, 216).addBox(-2.0F, -5.0F, -5.0F, 4.0F, 2.0F, 1.0F)
                        .texOffs(14, 135).addBox(-6.0F, -15.0F, -2.0F, 3.0F, 8.0F, 3.0F)
                        .texOffs(105, 192).addBox(-10.0F, -17.0F, -1.0F, 4.0F, 3.0F, 3.0F)
                        .texOffs(274, 216).addBox(-11.0F, -14.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(27, 135).addBox(3.0F, -15.0F, -2.0F, 3.0F, 8.0F, 3.0F)
                        .texOffs(120, 192).addBox(6.0F, -17.0F, -1.0F, 4.0F, 3.0F, 3.0F)
                        .texOffs(283, 216).addBox(9.0F, -14.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -11.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_jester_masks = p_jester_torso.addOrReplaceChild("jester_masks",
                CubeListBuilder.create()
                        .texOffs(399, 122).addBox(10.0F, -5.0F, -1.0F, 7.0F, 9.0F, 2.0F)
                        .texOffs(418, 122).addBox(-9.0F, -5.0F, 8.0F, 7.0F, 9.0F, 2.0F)
                        .texOffs(437, 122).addBox(-10.0F, -5.0F, -10.0F, 7.0F, 9.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -15.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_jester_cross = p_jester_torso.addOrReplaceChild("jester_cross",
                CubeListBuilder.create()
                        .texOffs(73, 1).addBox(-1.0F, -10.0F, -1.0F, 2.0F, 28.0F, 2.0F)
                        .texOffs(42, 205).addBox(-18.0F, -6.0F, -1.0F, 36.0F, 2.0F, 2.0F)
                        .texOffs(39, 147).addBox(-19.0F, -8.0F, -2.0F, 4.0F, 6.0F, 4.0F)
                        .texOffs(56, 147).addBox(15.0F, -8.0F, -2.0F, 4.0F, 6.0F, 4.0F)
                        .texOffs(166, 50).addBox(-14.0F, -4.0F, -1.0F, 1.0F, 20.0F, 1.0F)
                        .texOffs(249, 91).addBox(-7.0F, -4.0F, -1.0F, 1.0F, 14.0F, 1.0F)
                        .texOffs(254, 91).addBox(6.0F, -4.0F, -1.0F, 1.0F, 14.0F, 1.0F)
                        .texOffs(171, 50).addBox(13.0F, -4.0F, -1.0F, 1.0F, 20.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -18.0F, 6.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_jester_arm_r = p_jester_torso.addOrReplaceChild("jester_arm_r",
                CubeListBuilder.create()
                        .texOffs(474, 73).addBox(-3.0F, -1.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                        .texOffs(433, 168).addBox(-3.0F, 10.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                        .texOffs(30, 122).addBox(-2.0F, 10.0F, -9.0F, 2.0F, 2.0F, 10.0F)
                        .texOffs(425, 50).addBox(-2.0F, 3.0F, -12.0F, 2.0F, 14.0F, 4.0F)
                        .texOffs(99, 147).addBox(-2.0F, -2.0F, -14.0F, 2.0F, 7.0F, 3.0F)
                        .texOffs(287, 168).addBox(-2.0F, 16.0F, -13.0F, 2.0F, 5.0F, 3.0F)
                , PartPose.offsetAndRotation(-11.0F, -7.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_jester_arm_l = p_jester_torso.addOrReplaceChild("jester_arm_l",
                CubeListBuilder.create()
                        .texOffs(491, 73).addBox(-1.0F, -1.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                        .texOffs(450, 168).addBox(-1.0F, 10.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                        .texOffs(55, 122).addBox(0.0F, 10.0F, -9.0F, 2.0F, 2.0F, 10.0F)
                        .texOffs(438, 50).addBox(0.0F, 3.0F, -12.0F, 2.0F, 14.0F, 4.0F)
                        .texOffs(110, 147).addBox(0.0F, -2.0F, -14.0F, 2.0F, 7.0F, 3.0F)
                        .texOffs(298, 168).addBox(0.0F, 16.0F, -13.0F, 2.0F, 5.0F, 3.0F)
                , PartPose.offsetAndRotation(11.0F, -7.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_form_oracle = p_omniforge_root.addOrReplaceChild("form_oracle",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_oracle_torso = p_form_oracle.addOrReplaceChild("oracle_torso",
                CubeListBuilder.create()
                        .texOffs(131, 1).addBox(-10.0F, -10.0F, -5.0F, 6.0F, 18.0F, 10.0F)
                        .texOffs(164, 1).addBox(4.0F, -10.0F, -5.0F, 6.0F, 18.0F, 10.0F)
                        .texOffs(105, 50).addBox(-5.0F, -10.0F, 2.0F, 10.0F, 18.0F, 3.0F)
                        .texOffs(279, 108).addBox(-6.0F, -11.0F, -5.0F, 12.0F, 3.0F, 9.0F)
                        .texOffs(370, 91).addBox(-6.0F, 6.0F, -5.0F, 12.0F, 4.0F, 9.0F)
                        .texOffs(34, 73).addBox(-15.0F, -11.0F, -5.0F, 6.0F, 7.0F, 10.0F)
                        .texOffs(238, 147).addBox(-13.0F, -13.0F, -3.0F, 4.0F, 3.0F, 6.0F)
                        .texOffs(67, 73).addBox(9.0F, -11.0F, -5.0F, 6.0F, 7.0F, 10.0F)
                        .texOffs(259, 147).addBox(10.0F, -13.0F, -3.0F, 4.0F, 3.0F, 6.0F)
                        .texOffs(430, 1).addBox(-7.0F, 10.0F, -4.0F, 5.0F, 15.0F, 7.0F)
                        .texOffs(455, 1).addBox(2.0F, 10.0F, -4.0F, 5.0F, 15.0F, 7.0F)
                        .texOffs(341, 73).addBox(-8.0F, 18.0F, -5.0F, 7.0F, 7.0F, 9.0F)
                        .texOffs(374, 73).addBox(1.0F, 18.0F, -5.0F, 7.0F, 7.0F, 9.0F)
                , PartPose.offsetAndRotation(0.0F, -4.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_oracle_astrolabe = p_oracle_torso.addOrReplaceChild("oracle_astrolabe",
                CubeListBuilder.create()
                        .texOffs(145, 168).addBox(-2.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(333, 205).addBox(-5.0F, -1.0F, -1.0F, 10.0F, 2.0F, 2.0F)
                        .texOffs(220, 122).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 10.0F, 2.0F)
                        .texOffs(292, 216).addBox(-4.0F, -4.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(301, 216).addBox(2.0F, 2.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -2.0F, -1.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_oracle_head = p_oracle_torso.addOrReplaceChild("oracle_head",
                CubeListBuilder.create()
                        .texOffs(132, 50).addBox(-5.0F, -13.0F, -4.0F, 4.0F, 13.0F, 8.0F)
                        .texOffs(371, 1).addBox(1.0F, -15.0F, -4.0F, 4.0F, 15.0F, 8.0F)
                        .texOffs(210, 91).addBox(-1.0F, -11.0F, -3.0F, 2.0F, 10.0F, 5.0F)
                        .texOffs(309, 168).addBox(-4.0F, -16.0F, -2.0F, 2.0F, 5.0F, 3.0F)
                        .texOffs(230, 177).addBox(2.0F, -18.0F, -2.0F, 2.0F, 4.0F, 3.0F)
                , PartPose.offsetAndRotation(0.0F, -11.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_oracle_arm_r = p_oracle_torso.addOrReplaceChild("oracle_arm_r",
                CubeListBuilder.create()
                        .texOffs(209, 50).addBox(-5.0F, -1.0F, -3.0F, 6.0F, 14.0F, 6.0F)
                        .texOffs(388, 108).addBox(-6.0F, 11.0F, -4.0F, 7.0F, 4.0F, 8.0F)
                        .texOffs(154, 147).addBox(-7.0F, 13.0F, -6.0F, 2.0F, 8.0F, 2.0F)
                        .texOffs(229, 122).addBox(-5.0F, 15.0F, -4.0F, 2.0F, 10.0F, 2.0F)
                        .texOffs(118, 108).addBox(-2.0F, 15.0F, -6.0F, 2.0F, 11.0F, 2.0F)
                        .texOffs(110, 135).addBox(0.0F, 14.0F, -2.0F, 2.0F, 9.0F, 2.0F)
                , PartPose.offsetAndRotation(-13.0F, -5.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_oracle_arm_l = p_oracle_torso.addOrReplaceChild("oracle_arm_l",
                CubeListBuilder.create()
                        .texOffs(234, 50).addBox(-1.0F, -1.0F, -3.0F, 6.0F, 14.0F, 6.0F)
                        .texOffs(383, 135).addBox(0.0F, 11.0F, -3.0F, 5.0F, 4.0F, 6.0F)
                        .texOffs(480, 1).addBox(5.0F, -4.0F, -6.0F, 2.0F, 14.0F, 8.0F)
                        .texOffs(198, 122).addBox(6.0F, -1.0F, -4.0F, 2.0F, 8.0F, 4.0F)
                        .texOffs(456, 122).addBox(3.0F, 6.0F, -10.0F, 7.0F, 9.0F, 2.0F)
                        .texOffs(430, 147).addBox(4.0F, -9.0F, -4.0F, 6.0F, 7.0F, 2.0F)
                , PartPose.offsetAndRotation(13.0F, -5.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_oracle_antlers = p_oracle_torso.addOrReplaceChild("oracle_antlers",
                CubeListBuilder.create()
                        .texOffs(238, 185).addBox(-21.0F, -4.0F, -1.0F, 15.0F, 3.0F, 3.0F)
                        .texOffs(168, 73).addBox(-21.0F, -18.0F, -1.0F, 3.0F, 14.0F, 3.0F)
                        .texOffs(448, 135).addBox(-22.0F, -22.0F, -2.0F, 5.0F, 5.0F, 5.0F)
                        .texOffs(312, 185).addBox(-18.0F, 3.0F, -1.0F, 12.0F, 3.0F, 3.0F)
                        .texOffs(40, 135).addBox(-18.0F, -5.0F, -1.0F, 3.0F, 8.0F, 3.0F)
                        .texOffs(469, 135).addBox(-19.0F, -9.0F, -2.0F, 5.0F, 5.0F, 5.0F)
                        .texOffs(275, 185).addBox(6.0F, -4.0F, -1.0F, 15.0F, 3.0F, 3.0F)
                        .texOffs(181, 73).addBox(19.0F, -18.0F, -1.0F, 3.0F, 14.0F, 3.0F)
                        .texOffs(490, 135).addBox(18.0F, -22.0F, -2.0F, 5.0F, 5.0F, 5.0F)
                        .texOffs(343, 185).addBox(6.0F, 3.0F, -1.0F, 12.0F, 3.0F, 3.0F)
                        .texOffs(53, 135).addBox(16.0F, -5.0F, -1.0F, 3.0F, 8.0F, 3.0F)
                        .texOffs(1, 147).addBox(15.0F, -9.0F, -2.0F, 5.0F, 5.0F, 5.0F)
                , PartPose.offsetAndRotation(0.0F, -7.0F, 6.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_form_tempest = p_omniforge_root.addOrReplaceChild("form_tempest",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_tempest_torso = p_form_tempest.addOrReplaceChild("tempest_torso",
                CubeListBuilder.create()
                        .texOffs(1, 50).addBox(-3.0F, -10.0F, 1.0F, 6.0F, 18.0F, 4.0F)
                        .texOffs(419, 108).addBox(-11.0F, -10.0F, -4.0F, 7.0F, 4.0F, 8.0F)
                        .texOffs(450, 108).addBox(4.0F, -10.0F, -4.0F, 7.0F, 4.0F, 8.0F)
                        .texOffs(234, 108).addBox(-6.0F, -8.0F, -5.0F, 12.0F, 2.0F, 10.0F)
                        .texOffs(185, 108).addBox(-7.0F, -3.0F, -5.0F, 14.0F, 2.0F, 10.0F)
                        .texOffs(210, 135).addBox(-5.0F, 2.0F, -4.0F, 10.0F, 2.0F, 8.0F)
                        .texOffs(30, 108).addBox(-2.0F, -6.0F, -2.0F, 4.0F, 9.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, -5.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_tempest_vortex = p_tempest_torso.addOrReplaceChild("tempest_vortex",
                CubeListBuilder.create()
                        .texOffs(44, 91).addBox(-6.0F, 0.0F, -6.0F, 11.0F, 4.0F, 11.0F)
                        .texOffs(413, 91).addBox(-4.0F, 4.0F, -5.0F, 9.0F, 4.0F, 9.0F)
                        .texOffs(245, 122).addBox(-5.0F, 8.0F, -4.0F, 7.0F, 4.0F, 7.0F)
                        .texOffs(280, 147).addBox(-2.0F, 12.0F, -3.0F, 5.0F, 4.0F, 5.0F)
                        .texOffs(263, 168).addBox(-2.0F, 16.0F, -2.0F, 3.0F, 5.0F, 3.0F)
                , PartPose.offsetAndRotation(0.0F, 6.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_tempest_head = p_tempest_torso.addOrReplaceChild("tempest_head",
                CubeListBuilder.create()
                        .texOffs(407, 73).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F)
                        .texOffs(369, 216).addBox(-3.0F, -5.0F, -5.0F, 6.0F, 2.0F, 1.0F)
                        .texOffs(155, 158).addBox(-1.0F, -15.0F, -2.0F, 2.0F, 7.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -11.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_tempest_horn_r = p_tempest_head.addOrReplaceChild("tempest_horn_r",
                CubeListBuilder.create()
                        .texOffs(53, 158).addBox(-2.0F, -5.0F, -2.0F, 3.0F, 6.0F, 3.0F)
                        .texOffs(329, 168).addBox(-2.0F, -10.0F, -1.0F, 2.0F, 6.0F, 2.0F)
                        .texOffs(414, 177).addBox(-2.0F, -14.0F, -1.0F, 1.0F, 5.0F, 2.0F)
                        .texOffs(355, 216).addBox(-4.0F, -9.0F, -1.0F, 2.0F, 3.0F, 1.0F)
                , PartPose.offsetAndRotation(-4.0F, -7.0F, 0.0F, -0.4F, 0.0F, -0.4F));
        PartDefinition p_tempest_horn_l = p_tempest_head.addOrReplaceChild("tempest_horn_l",
                CubeListBuilder.create()
                        .texOffs(66, 158).addBox(-1.0F, -5.0F, -2.0F, 3.0F, 6.0F, 3.0F)
                        .texOffs(338, 168).addBox(0.0F, -10.0F, -1.0F, 2.0F, 6.0F, 2.0F)
                        .texOffs(421, 177).addBox(1.0F, -14.0F, -1.0F, 1.0F, 5.0F, 2.0F)
                        .texOffs(362, 216).addBox(2.0F, -9.0F, -1.0F, 2.0F, 3.0F, 1.0F)
                , PartPose.offsetAndRotation(4.0F, -7.0F, 0.0F, -0.4F, 0.0F, 0.4F));
        PartDefinition p_tempest_arm_r = p_tempest_torso.addOrReplaceChild("tempest_arm_r",
                CubeListBuilder.create()
                        .texOffs(1, 91).addBox(-3.0F, -1.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                        .texOffs(467, 168).addBox(-3.0F, 10.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                , PartPose.offsetAndRotation(-10.0F, -7.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_tempest_glaive_r = p_tempest_arm_r.addOrReplaceChild("tempest_glaive_r",
                CubeListBuilder.create()
                        .texOffs(245, 1).addBox(-1.0F, -10.0F, -1.0F, 2.0F, 22.0F, 2.0F)
                        .texOffs(71, 192).addBox(-2.0F, 11.0F, -2.0F, 4.0F, 2.0F, 4.0F)
                        .texOffs(455, 199).addBox(-1.0F, 13.0F, -1.0F, 2.0F, 3.0F, 2.0F)
                        .texOffs(328, 122).addBox(-2.0F, -12.0F, -4.0F, 4.0F, 3.0F, 8.0F)
                        .texOffs(241, 177).addBox(-1.0F, -15.0F, -6.0F, 2.0F, 4.0F, 3.0F)
                        .texOffs(252, 177).addBox(-1.0F, -15.0F, 3.0F, 2.0F, 4.0F, 3.0F)
                        .texOffs(162, 168).addBox(-2.0F, -13.0F, -2.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(47, 108).addBox(-1.0F, -20.0F, -4.0F, 2.0F, 8.0F, 5.0F)
                        .texOffs(62, 108).addBox(-1.0F, -26.0F, -6.0F, 2.0F, 8.0F, 5.0F)
                        .texOffs(66, 135).addBox(-1.0F, -31.0F, -8.0F, 2.0F, 7.0F, 4.0F)
                        .texOffs(347, 168).addBox(0.0F, -35.0F, -9.0F, 1.0F, 5.0F, 3.0F)
                        .texOffs(73, 147).addBox(-1.0F, -21.0F, 1.0F, 2.0F, 6.0F, 4.0F)
                        .texOffs(263, 177).addBox(-1.0F, -24.0F, 4.0F, 2.0F, 4.0F, 3.0F)
                , PartPose.offsetAndRotation(-1.5F, 11.0F, -2.5F, 0.9F, 0.2F, 0.2F));
        PartDefinition p_tempest_arm_l = p_tempest_torso.addOrReplaceChild("tempest_arm_l",
                CubeListBuilder.create()
                        .texOffs(18, 91).addBox(-1.0F, -1.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                        .texOffs(484, 168).addBox(-1.0F, 10.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                , PartPose.offsetAndRotation(10.0F, -7.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_tempest_glaive_l = p_tempest_arm_l.addOrReplaceChild("tempest_glaive_l",
                CubeListBuilder.create()
                        .texOffs(254, 1).addBox(-1.0F, -10.0F, -1.0F, 2.0F, 22.0F, 2.0F)
                        .texOffs(88, 192).addBox(-2.0F, 11.0F, -2.0F, 4.0F, 2.0F, 4.0F)
                        .texOffs(464, 199).addBox(-1.0F, 13.0F, -1.0F, 2.0F, 3.0F, 2.0F)
                        .texOffs(353, 122).addBox(-2.0F, -12.0F, -4.0F, 4.0F, 3.0F, 8.0F)
                        .texOffs(274, 177).addBox(-1.0F, -15.0F, -6.0F, 2.0F, 4.0F, 3.0F)
                        .texOffs(285, 177).addBox(-1.0F, -15.0F, 3.0F, 2.0F, 4.0F, 3.0F)
                        .texOffs(179, 168).addBox(-2.0F, -13.0F, -2.0F, 4.0F, 4.0F, 4.0F)
                        .texOffs(77, 108).addBox(-1.0F, -20.0F, -4.0F, 2.0F, 8.0F, 5.0F)
                        .texOffs(92, 108).addBox(-1.0F, -26.0F, -6.0F, 2.0F, 8.0F, 5.0F)
                        .texOffs(79, 135).addBox(-1.0F, -31.0F, -8.0F, 2.0F, 7.0F, 4.0F)
                        .texOffs(356, 168).addBox(0.0F, -35.0F, -9.0F, 1.0F, 5.0F, 3.0F)
                        .texOffs(86, 147).addBox(-1.0F, -21.0F, 1.0F, 2.0F, 6.0F, 4.0F)
                        .texOffs(296, 177).addBox(-1.0F, -24.0F, 4.0F, 2.0F, 4.0F, 3.0F)
                , PartPose.offsetAndRotation(1.5F, 11.0F, -2.5F, 0.9F, -0.2F, -0.2F));
        PartDefinition p_tempest_wing_l = p_tempest_torso.addOrReplaceChild("tempest_wing_l",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(6.0F, -6.0F, 5.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_tempest_wl_0 = p_tempest_wing_l.addOrReplaceChild("tempest_wl_0",
                CubeListBuilder.create()
                        .texOffs(58, 185).addBox(0.0F, -1.0F, -1.0F, 22.0F, 4.0F, 2.0F)
                        .texOffs(480, 205).addBox(19.0F, -2.0F, -1.0F, 5.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -8.0F, 0.0F, 0.0F, 0.0F, -0.5F));
        PartDefinition p_tempest_wl_1 = p_tempest_wing_l.addOrReplaceChild("tempest_wl_1",
                CubeListBuilder.create()
                        .texOffs(428, 177).addBox(0.0F, -1.0F, -1.0F, 26.0F, 4.0F, 2.0F)
                        .texOffs(495, 205).addBox(23.0F, -2.0F, -1.0F, 5.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -2.0F, 0.0F, 0.0F, 0.0F, -0.1F));
        PartDefinition p_tempest_wl_2 = p_tempest_wing_l.addOrReplaceChild("tempest_wl_2",
                CubeListBuilder.create()
                        .texOffs(156, 185).addBox(0.0F, -1.0F, -1.0F, 18.0F, 4.0F, 2.0F)
                        .texOffs(1, 211).addBox(15.0F, -2.0F, -1.0F, 5.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 4.0F, 0.0F, 0.0F, 0.0F, 0.3F));
        PartDefinition p_tempest_wing_r = p_tempest_torso.addOrReplaceChild("tempest_wing_r",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(-6.0F, -6.0F, 5.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_tempest_wr_0 = p_tempest_wing_r.addOrReplaceChild("tempest_wr_0",
                CubeListBuilder.create()
                        .texOffs(107, 185).addBox(-22.0F, -1.0F, -1.0F, 22.0F, 4.0F, 2.0F)
                        .texOffs(16, 211).addBox(-24.0F, -2.0F, -1.0F, 5.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -8.0F, 0.0F, 0.0F, 0.0F, 0.5F));
        PartDefinition p_tempest_wr_1 = p_tempest_wing_r.addOrReplaceChild("tempest_wr_1",
                CubeListBuilder.create()
                        .texOffs(1, 185).addBox(-26.0F, -1.0F, -1.0F, 26.0F, 4.0F, 2.0F)
                        .texOffs(31, 211).addBox(-28.0F, -2.0F, -1.0F, 5.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -2.0F, 0.0F, 0.0F, 0.0F, 0.1F));
        PartDefinition p_tempest_wr_2 = p_tempest_wing_r.addOrReplaceChild("tempest_wr_2",
                CubeListBuilder.create()
                        .texOffs(197, 185).addBox(-18.0F, -1.0F, -1.0F, 18.0F, 4.0F, 2.0F)
                        .texOffs(46, 211).addBox(-20.0F, -2.0F, -1.0F, 5.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 4.0F, 0.0F, 0.0F, 0.0F, -0.3F));
        PartDefinition p_form_abyss = p_omniforge_root.addOrReplaceChild("form_abyss",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(0.0F, -3.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_abyss_gate = p_form_abyss.addOrReplaceChild("abyss_gate",
                CubeListBuilder.create()
                        .texOffs(19, 1).addBox(-11.0F, -13.0F, -4.0F, 5.0F, 26.0F, 8.0F)
                        .texOffs(46, 1).addBox(6.0F, -13.0F, -4.0F, 5.0F, 26.0F, 8.0F)
                        .texOffs(320, 91).addBox(-12.0F, -16.0F, -5.0F, 10.0F, 4.0F, 10.0F)
                        .texOffs(89, 91).addBox(2.0F, -17.0F, -5.0F, 10.0F, 5.0F, 10.0F)
                        .texOffs(259, 91).addBox(-10.0F, 12.0F, -5.0F, 20.0F, 4.0F, 10.0F)
                        .texOffs(197, 1).addBox(-6.0F, -12.0F, -1.0F, 12.0F, 24.0F, 3.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_abyss_crown = p_abyss_gate.addOrReplaceChild("abyss_crown",
                CubeListBuilder.create()
                        .texOffs(119, 205).addBox(-10.0F, -2.0F, -6.0F, 20.0F, 2.0F, 2.0F)
                        .texOffs(164, 205).addBox(-10.0F, -2.0F, 4.0F, 20.0F, 2.0F, 2.0F)
                        .texOffs(80, 122).addBox(-10.0F, -2.0F, -5.0F, 2.0F, 2.0F, 10.0F)
                        .texOffs(105, 122).addBox(8.0F, -2.0F, -5.0F, 2.0F, 2.0F, 10.0F)
                , PartPose.offsetAndRotation(0.0F, -21.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_abyss_spire_0 = p_abyss_crown.addOrReplaceChild("abyss_spire_0",
                CubeListBuilder.create()
                        .texOffs(121, 147).addBox(-1.0F, -8.0F, -1.0F, 3.0F, 8.0F, 2.0F)
                        .texOffs(473, 199).addBox(-1.0F, -10.0F, -1.0F, 2.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(10.0F, -2.0F, 0.0F, 0.0F, 0.0F, -0.3F));
        PartDefinition p_abyss_spire_1 = p_abyss_crown.addOrReplaceChild("abyss_spire_1",
                CubeListBuilder.create()
                        .texOffs(307, 177).addBox(-1.0F, -5.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(482, 199).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(6.0F, -2.0F, 5.0F, 0.3F, 0.0F, -0.2F));
        PartDefinition p_abyss_spire_2 = p_abyss_crown.addOrReplaceChild("abyss_spire_2",
                CubeListBuilder.create()
                        .texOffs(318, 177).addBox(-1.0F, -5.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(491, 199).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(-2.0F, -2.0F, 6.0F, 0.3F, 0.0F, 0.1F));
        PartDefinition p_abyss_spire_3 = p_abyss_crown.addOrReplaceChild("abyss_spire_3",
                CubeListBuilder.create()
                        .texOffs(132, 147).addBox(-1.0F, -8.0F, -1.0F, 3.0F, 8.0F, 2.0F)
                        .texOffs(500, 199).addBox(-1.0F, -10.0F, -1.0F, 2.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(-9.0F, -2.0F, 3.0F, 0.1F, 0.0F, 0.3F));
        PartDefinition p_abyss_spire_4 = p_abyss_crown.addOrReplaceChild("abyss_spire_4",
                CubeListBuilder.create()
                        .texOffs(143, 147).addBox(-1.0F, -8.0F, -1.0F, 3.0F, 8.0F, 2.0F)
                        .texOffs(1, 205).addBox(-1.0F, -10.0F, -1.0F, 2.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(-9.0F, -2.0F, -3.0F, -0.1F, 0.0F, 0.3F));
        PartDefinition p_abyss_spire_5 = p_abyss_crown.addOrReplaceChild("abyss_spire_5",
                CubeListBuilder.create()
                        .texOffs(329, 177).addBox(-1.0F, -5.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(10, 205).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(-2.0F, -2.0F, -6.0F, -0.3F, 0.0F, 0.1F));
        PartDefinition p_abyss_spire_6 = p_abyss_crown.addOrReplaceChild("abyss_spire_6",
                CubeListBuilder.create()
                        .texOffs(340, 177).addBox(-1.0F, -5.0F, -1.0F, 3.0F, 5.0F, 2.0F)
                        .texOffs(19, 205).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(6.0F, -2.0F, -5.0F, -0.3F, 0.0F, -0.2F));
        PartDefinition p_abyss_maw = p_abyss_gate.addOrReplaceChild("abyss_maw",
                CubeListBuilder.create()
                        .texOffs(163, 147).addBox(-8.0F, 0.0F, -1.0F, 2.0F, 8.0F, 2.0F)
                        .texOffs(310, 216).addBox(-8.0F, 8.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(361, 91).addBox(-4.0F, 0.0F, -1.0F, 2.0F, 12.0F, 2.0F)
                        .texOffs(319, 216).addBox(-4.0F, 12.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(35, 91).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 14.0F, 2.0F)
                        .texOffs(328, 216).addBox(-1.0F, 14.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(127, 108).addBox(2.0F, 0.0F, -1.0F, 2.0F, 11.0F, 2.0F)
                        .texOffs(337, 216).addBox(2.0F, 11.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(119, 135).addBox(6.0F, 0.0F, -1.0F, 2.0F, 9.0F, 2.0F)
                        .texOffs(346, 216).addBox(6.0F, 9.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 16.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_abyss_tentacles_l = p_abyss_gate.addOrReplaceChild("abyss_tentacles_l",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(11.0F, -1.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_abyss_tl_0 = p_abyss_tentacles_l.addOrReplaceChild("abyss_tl_0",
                CubeListBuilder.create()
                        .texOffs(247, 135).addBox(0.0F, -2.0F, -2.0F, 12.0F, 5.0F, 5.0F)
                        .texOffs(369, 158).addBox(10.0F, -5.0F, -2.0F, 8.0F, 4.0F, 4.0F)
                        .texOffs(414, 185).addBox(16.0F, -8.0F, -2.0F, 6.0F, 3.0F, 3.0F)
                        .texOffs(377, 199).addBox(21.0F, -9.0F, -1.0F, 4.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -8.0F, 0.0F, 0.0F, 0.0F, -0.4F));
        PartDefinition p_abyss_tl_1 = p_abyss_tentacles_l.addOrReplaceChild("abyss_tl_1",
                CubeListBuilder.create()
                        .texOffs(128, 135).addBox(0.0F, -2.0F, -2.0F, 15.0F, 5.0F, 5.0F)
                        .texOffs(394, 158).addBox(13.0F, -5.0F, -2.0F, 8.0F, 4.0F, 4.0F)
                        .texOffs(433, 185).addBox(19.0F, -8.0F, -2.0F, 6.0F, 3.0F, 3.0F)
                        .texOffs(390, 199).addBox(24.0F, -9.0F, -1.0F, 4.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_abyss_tl_2 = p_abyss_tentacles_l.addOrReplaceChild("abyss_tl_2",
                CubeListBuilder.create()
                        .texOffs(317, 135).addBox(0.0F, -2.0F, -2.0F, 11.0F, 5.0F, 5.0F)
                        .texOffs(419, 158).addBox(9.0F, -5.0F, -2.0F, 8.0F, 4.0F, 4.0F)
                        .texOffs(452, 185).addBox(15.0F, -8.0F, -2.0F, 6.0F, 3.0F, 3.0F)
                        .texOffs(403, 199).addBox(20.0F, -9.0F, -1.0F, 4.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 8.0F, 0.0F, 0.0F, 0.0F, 0.5F));
        PartDefinition p_abyss_tentacles_r = p_abyss_gate.addOrReplaceChild("abyss_tentacles_r",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(-11.0F, -1.0F, 0.0F, 0.0F, 0.0F, 0.0F));
        PartDefinition p_abyss_tr_0 = p_abyss_tentacles_r.addOrReplaceChild("abyss_tr_0",
                CubeListBuilder.create()
                        .texOffs(282, 135).addBox(-12.0F, -2.0F, -2.0F, 12.0F, 5.0F, 5.0F)
                        .texOffs(444, 158).addBox(-18.0F, -5.0F, -2.0F, 8.0F, 4.0F, 4.0F)
                        .texOffs(471, 185).addBox(-22.0F, -8.0F, -2.0F, 6.0F, 3.0F, 3.0F)
                        .texOffs(416, 199).addBox(-25.0F, -9.0F, -1.0F, 4.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -8.0F, 0.0F, 0.0F, 0.0F, 0.4F));
        PartDefinition p_abyss_tr_1 = p_abyss_tentacles_r.addOrReplaceChild("abyss_tr_1",
                CubeListBuilder.create()
                        .texOffs(169, 135).addBox(-15.0F, -2.0F, -2.0F, 15.0F, 5.0F, 5.0F)
                        .texOffs(469, 158).addBox(-21.0F, -5.0F, -2.0F, 8.0F, 4.0F, 4.0F)
                        .texOffs(490, 185).addBox(-25.0F, -8.0F, -2.0F, 6.0F, 3.0F, 3.0F)
                        .texOffs(429, 199).addBox(-28.0F, -9.0F, -1.0F, 4.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -0.0F));
        PartDefinition p_abyss_tr_2 = p_abyss_tentacles_r.addOrReplaceChild("abyss_tr_2",
                CubeListBuilder.create()
                        .texOffs(350, 135).addBox(-11.0F, -2.0F, -2.0F, 11.0F, 5.0F, 5.0F)
                        .texOffs(1, 168).addBox(-17.0F, -5.0F, -2.0F, 8.0F, 4.0F, 4.0F)
                        .texOffs(1, 192).addBox(-21.0F, -8.0F, -2.0F, 6.0F, 3.0F, 3.0F)
                        .texOffs(442, 199).addBox(-24.0F, -9.0F, -1.0F, 4.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 8.0F, 0.0F, 0.0F, 0.0F, -0.5F));
        return LayerDefinition.create(mesh, 512, 512);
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

        // V4.0 真·8/8 完整独立形态显隐（每阶段唯一专属骨架子树）
        boolean showHerald = phase == 1;
        boolean showOssian = phase == 2;
        boolean showJester = phase == 3;
        boolean showOracle = phase == 4;
        boolean showRiven = phase == 5;
        boolean showTempest = phase == 6;
        boolean showAbyss = phase == 7;
        boolean showFinal = phase >= 8;
        this.formHerald.visible = showHerald;
        this.heraldBoneArms.visible = false;
        this.heraldMaskShards.visible = false;
        this.formOssian.visible = showOssian;
        this.formJester.visible = showJester;
        this.formOracle.visible = showOracle;
        this.formRiven.visible = showRiven;
        this.formTempest.visible = showTempest;
        this.formAbyss.visible = showAbyss;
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
            applyCachedPose(st, bob, yawRad, pitchRad, ageInTicks,
                    showHerald, showOssian, showJester, showOracle, showRiven, showTempest, showAbyss, showFinal, isBanishing);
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
            st.recoveryAtkId = (int) st.lastAttackId;
        } else if (curAtkId > 0 || state != OmniforgeRevenantEntity.COMBAT) {
            st.recoveryTimer = 0.0F;
        } else if (st.recoveryTimer > 0.0F) {
            st.recoveryTimer = Math.max(0.0F, st.recoveryTimer - dt);
        }
        // 纯客户端「破律踉跄」检测：监测 DATA_REAL_HP 骤降或动态减伤骤清
        float curRealHp = entity.getEntityData().get(OmniforgeRevenantEntity.DATA_REAL_HP);
        float maxHp = Math.max(1.0F, entity.getEntityData().get(OmniforgeRevenantEntity.DATA_MAX_HP));
        float curAdaptiveDr = entity.getEntityData().get(OmniforgeRevenantEntity.DATA_ADAPTIVE_DR);
        if (state == OmniforgeRevenantEntity.COMBAT && st.lastRenderedPhase == phase) {
            boolean heavyHit = st.lastRealHp > 0.0F && (st.lastRealHp - curRealHp) >= maxHp * 0.015F;
            boolean lawBroken = st.lastAdaptiveDr > 0.12F && curAdaptiveDr <= 0.001F && curAtkId == 0;
            if (heavyHit || lawBroken) {
                st.staggerTimer = 14.0F;
            }
        } else {
            st.staggerTimer = 0.0F;
        }
        if (st.staggerTimer > 0.0F) {
            st.staggerTimer = Math.max(0.0F, st.staggerTimer - dt);
        }
        st.lastRealHp = curRealHp;
        st.lastAdaptiveDr = curAdaptiveDr;

        st.lastAttackId = curAtkId;
        st.lastState = state;
        st.lastRenderedPhase = phase;

        // 1. 计算基础待机目标姿态
        float tRootX = 0.0F, tRootY = bob, tRootZRot = 0.0F;
        float tHTorsoX = 0.04F, tHTorsoY = 0.0F;
        float tHArmLX = -0.14F - Mth.sin(ageInTicks * 0.07F) * 0.08F, tHArmLZ = -0.10F;
        float tHArmRX = -0.18F + Mth.sin(ageInTicks * 0.07F) * 0.08F, tHArmRZ = 0.10F;
        float tHHaloX = 0.0F;

        float tOTorsoX = 0.04F, tOTorsoY = 0.0F;
        float tOArmLX = -0.22F + Mth.sin(ageInTicks * 0.07F) * 0.08F, tOArmLZ = -0.10F;
        float tOArmRX = -0.20F, tOArmRZ = 0.12F;
        float tJTorsoX = 0.04F, tJTorsoY = Mth.sin(ageInTicks * 0.06F) * 0.08F;
        float tJArmLX = -0.18F, tJArmLZ = -0.10F, tJArmRX = -0.18F, tJArmRZ = 0.10F;
        float tJCrossZ = Mth.sin(ageInTicks * 0.05F) * 0.06F;
        float tOrTorsoX = 0.04F, tOrTorsoY = 0.0F;
        float tOrArmLX = -0.15F, tOrArmLZ = -0.10F, tOrArmRX = -0.20F + Mth.sin(ageInTicks * 0.07F) * 0.06F, tOrArmRZ = 0.10F;
        float tOrAntlersX = 0.0F;

        float tRTorsoX = 0.06F, tRTorsoY = 0.0F;
        float tRArmLX = -0.28F + Mth.sin(ageInTicks * 0.08F) * 0.10F, tRArmLZ = -0.14F;
        float tRArmRX = -0.22F - Mth.sin(ageInTicks * 0.08F) * 0.10F, tRArmRZ = 0.14F;
        float tRWingLY = -0.22F - Mth.sin(ageInTicks * 0.09F) * 0.22F;
        float tRWingRY = 0.22F + Mth.sin(ageInTicks * 0.09F) * 0.22F;

        float tTTorsoX = 0.05F, tTTorsoY = 0.0F;
        float tTArmLX = -0.20F, tTArmLZ = -0.12F, tTArmRX = -0.20F, tTArmRZ = 0.12F;
        float tTWingLY = -0.18F - Mth.sin(ageInTicks * 0.11F) * 0.22F, tTWingRY = 0.18F + Mth.sin(ageInTicks * 0.11F) * 0.22F;
        float tAGateX = Mth.sin(ageInTicks * 0.05F) * 0.06F, tAGateY = 0.0F;
        float tATentLZ = Mth.sin(ageInTicks * 0.12F) * 0.14F, tATentRZ = -Mth.sin(ageInTicks * 0.12F) * 0.14F;

        float tFCoreX = Mth.sin(ageInTicks * 0.05F) * 0.08F, tFCoreY = 0.0F;
        float tFRingX = 0.22F;
        float tFLimbsZ = Mth.sin(ageInTicks * 0.06F) * 0.08F;
        float tFTendrilsX = 0.10F + Mth.sin(ageInTicks * 0.16F) * 0.22F;

        // 转环角速度（全部走增量积分，平滑加速无抽搐）
        float haloSpeed = 0.024F;
        float ossianSpeed = 0.026F;
        float jesterSpeed = 0.042F;
        float astroSpeed = 0.055F;
        float vortexSpeed = 0.20F;
        float abyssCrownSpeed = 0.028F;
        float ringSpeed = 0.018F;
        float crownSpeed = -0.025F;
        float maskSpeed = 0.035F;
        float banishSpeed = 0.12F;
        float blendRate = 0.42F;

        // 2. V4.6 战斗三段式 29/29 招完整专属动作库（全部联动 P8 form_final 骨骼）
        if (state == OmniforgeRevenantEntity.COMBAT && atk != null) {
            float p = Mth.clamp(smoothTick / (float) Math.max(1, atk.windup), 0.0F, 1.0F);
            float ease = easeInOutCubic(p);
            float snap = p > 0.78F ? Mth.sin((p - 0.78F) / 0.22F * (float) Math.PI) : 0.0F;
            blendRate = p > 0.75F ? 0.86F : 0.56F;
            switch (atk) {
                case MOON_CUT -> {
                    tHArmRX = Mth.lerp(ease, -0.2F, -2.20F) + snap * 2.42F;
                    tHTorsoY = -ease * 0.50F + snap * 0.86F;
                    tHTorsoX = 0.04F + snap * 0.24F;
                    haloSpeed = 0.06F + ease * 0.14F;
                    tJArmRX = -1.65F * ease + snap * 2.10F;
                    tJArmLX = -1.35F * ease + snap * 1.65F;
                    tJTorsoY = -ease * 0.42F + snap * 0.78F;
                    tFCoreY = -ease * 0.36F + snap * 0.72F;
                    tFRingX = 0.22F + ease * 0.58F - snap * 0.42F;
                    ringSpeed = 0.06F + ease * 0.20F;
                }
                case DIAL -> {
                    float sweep = p * (float) Math.PI * 1.5F;
                    tHArmRX = -1.25F * ease;
                    tHArmRZ = 0.28F + Mth.sin(sweep) * 0.55F * ease;
                    tHTorsoY = Mth.sin(sweep * 0.5F) * 0.38F * ease;
                    haloSpeed = 0.11F + ease * 0.18F;
                    tFCoreY = Mth.sin(sweep * 0.5F) * 0.45F * ease;
                    tFRingX = 0.22F + 0.36F * ease;
                    ringSpeed = 0.14F + ease * 0.24F;
                }
                case CONSTELLATION -> {
                    tHArmLX = -ease * 1.68F;
                    tHArmRX = -ease * 1.68F;
                    tHArmLZ = -0.46F * ease;
                    tHArmRZ = 0.46F * ease;
                    haloSpeed = 0.06F + ease * 0.28F;
                    tOArmLX = -1.55F * ease;
                    tOArmRX = -1.55F * ease;
                    ossianSpeed = 0.08F + ease * 0.24F;
                    ringSpeed = 0.06F + ease * 0.30F;
                    tFLimbsZ = Mth.sin(ageInTicks * 0.35F) * 0.20F * ease;
                }
                case ECLIPSE -> {
                    tRootY = bob - ease * 10.0F;
                    tHArmRX = -2.08F * ease;
                    tHArmLX = -2.08F * ease;
                    tHArmRZ = 0.40F * ease;
                    tHArmLZ = -0.40F * ease;
                    tHTorsoX = 0.04F - ease * 0.22F + snap * 0.46F;
                    tHHaloX = ease * 0.46F;
                    haloSpeed = 0.08F + ease * 0.34F;
                    tFCoreX = -0.26F * ease + snap * 0.42F;
                    tFRingX = 0.22F + ease * 0.88F;
                    ringSpeed = 0.10F + ease * 0.32F;
                }
                case TOMBS -> {
                    tOArmLX = -1.45F * ease + snap * 1.65F;
                    tOArmRX = -1.45F * ease + snap * 1.65F;
                    tOArmLZ = -0.44F * ease;
                    tOArmRZ = 0.44F * ease;
                    tOTorsoX = 0.04F + ease * 0.28F + snap * 0.18F;
                    ossianSpeed = 0.06F + ease * 0.18F;
                    tFCoreX = 0.22F * ease + snap * 0.16F;
                    tFTendrilsX = 0.34F * ease;
                }
                case HARVEST -> {
                    tOArmRX = -2.28F * ease + snap * 2.68F;
                    tOArmLX = -0.95F * ease + snap * 1.15F;
                    tOArmRZ = 0.46F * ease - snap * 0.56F;
                    tOTorsoY = -ease * 0.58F + snap * 0.96F;
                    tOTorsoX = 0.04F - ease * 0.16F + snap * 0.36F;
                    ossianSpeed = 0.09F + ease * 0.30F;
                    tFCoreY = -ease * 0.46F + snap * 0.86F;
                    tFCoreX = 0.10F + snap * 0.32F;
                    tFLimbsZ = -0.24F * ease + snap * 0.42F;
                }
                case HORN -> {
                    // 右手托举号角凑到假面嘴前昂首吹响，左手高举外挥令旗指挥灾厄军团
                    tJArmRX = -1.72F * ease;
                    tJArmRZ = -0.52F * ease;
                    tJArmLX = -1.25F * ease - snap * 0.65F;
                    tJArmLZ = -0.95F * ease;
                    tJTorsoX = -0.34F * ease + snap * 0.16F;
                    tJTorsoY = Mth.sin(ageInTicks * 0.32F) * 0.10F * ease;
                    tJCrossZ = Mth.sin(ageInTicks * 0.65F) * 0.22F * ease;
                    jesterSpeed = 0.10F + ease * 0.26F;
                    tFCoreX = -0.30F * ease;
                    crownSpeed = -0.06F - ease * 0.20F;
                }
                case DECOY -> {
                    tJTorsoY = Mth.sin(p * 14.0F) * 0.58F * ease;
                    tJTorsoX = Mth.cos(p * 10.0F) * 0.18F * ease;
                    tJArmRX = -1.48F * ease + snap * 1.98F;
                    tJArmLX = -0.82F * ease - snap * 0.96F;
                    tJArmRZ = 0.54F * ease - snap * 0.72F;
                    tJArmLZ = -0.54F * ease + snap * 0.72F;
                    tJCrossZ = Mth.sin(ageInTicks * 0.48F) * 0.26F * ease;
                    jesterSpeed = -0.18F - ease * 0.34F;
                    tFCoreY = Mth.sin(p * 14.0F) * 0.48F * ease;
                    tFLimbsZ = Mth.cos(p * 12.0F) * 0.28F * ease;
                }
                case CRYSTAL -> {
                    tOrArmLX = -1.18F * ease;
                    tOrArmLZ = -0.28F * ease;
                    tOrArmRX = -1.92F * ease + snap * 2.15F;
                    tOrTorsoY = -0.22F * ease + snap * 0.32F;
                    tOrAntlersX = 0.12F * ease;
                    astroSpeed = 0.14F + ease * 0.30F;
                    tFCoreX = -0.12F * ease + snap * 0.26F;
                    tFRingX = 0.22F + ease * 0.42F;
                }
                case BRIARS -> {
                    tOrArmLX = -1.35F * ease;
                    tOrArmRX = -1.35F * ease;
                    tOrArmLZ = -0.78F * ease + snap * 0.42F;
                    tOrArmRZ = 0.78F * ease - snap * 0.42F;
                    tOrTorsoX = 0.20F * ease;
                    tOrAntlersX = 0.30F * ease;
                    astroSpeed = 0.10F + ease * 0.24F;
                    tFLimbsZ = 0.26F * ease;
                    tFTendrilsX = 0.30F + ease * 0.32F;
                }
                case QUAKE -> {
                    tOrArmLX = -2.18F * ease + snap * 2.52F;
                    tOrArmRX = -2.18F * ease + snap * 2.52F;
                    tOrTorsoX = -0.20F * ease + snap * 0.52F;
                    tOrAntlersX = -0.14F * ease + snap * 0.34F;
                    tRootY = bob - ease * 4.5F + snap * 4.8F;
                    astroSpeed = 0.12F + ease * 0.28F;
                    tFCoreX = -0.22F * ease + snap * 0.46F;
                    tFRingX = 0.22F + snap * 0.65F;
                }
                case ROOTS -> {
                    tOrArmRX = -1.65F * ease + snap * 2.10F;
                    tOrArmLX = -0.65F * ease - ease * 0.85F;
                    tOrTorsoX = 0.14F * ease + snap * 0.18F;
                    tOrAntlersX = Mth.sin(ageInTicks * 0.95F) * 0.16F * ease + 0.16F * ease;
                    astroSpeed = 0.16F + ease * 0.32F;
                    tFTendrilsX = 0.42F * ease + Mth.sin(ageInTicks * 0.55F) * 0.24F * ease;
                }
                case PRISON -> {
                    float close = snap > 0.0F ? snap : ease * 0.22F;
                    tOrArmLX = -1.42F * ease;
                    tOrArmRX = -1.42F * ease;
                    tOrArmLZ = Mth.lerp(close, -0.96F * ease, 0.38F);
                    tOrArmRZ = Mth.lerp(close, 0.96F * ease, -0.38F);
                    tOrTorsoX = -0.12F * ease + snap * 0.28F;
                    tOrAntlersX = 0.24F * ease;
                    astroSpeed = p < 0.72F ? 0.02F : -0.44F;
                    tFRingX = 0.22F + ease * 0.96F;
                    ringSpeed = p < 0.72F ? 0.02F : -0.40F;
                }
                case RIME -> {
                    tRArmLX = -2.18F * ease + snap * 2.48F;
                    tRWingLY = -0.22F - ease * 0.84F + snap * 0.32F;
                    tRTorsoX = 0.06F + snap * 0.28F;
                    tRTorsoY = -ease * 0.30F + snap * 0.52F;
                    tFCoreY = -ease * 0.28F + snap * 0.46F;
                    tFCoreX = 0.08F + snap * 0.22F;
                }
                case EMBERS -> {
                    tRArmRX = -2.18F * ease + snap * 2.48F;
                    tRWingRY = 0.22F + ease * 0.84F - snap * 0.32F;
                    tRTorsoX = 0.06F + snap * 0.28F;
                    tRTorsoY = ease * 0.30F - snap * 0.52F;
                    tFCoreY = ease * 0.28F - snap * 0.46F;
                    tFCoreX = 0.08F + snap * 0.22F;
                }
                case FIRESTORM -> {
                    float alt = Mth.sin(ageInTicks * 0.65F) * ease;
                    tRArmLX = -1.65F * ease + alt * 0.62F;
                    tRArmRX = -1.65F * ease - alt * 0.62F;
                    tRWingLY = -0.30F - (0.55F + 0.42F * alt) * ease;
                    tRWingRY = 0.30F + (0.55F - 0.42F * alt) * ease;
                    tRTorsoX = 0.24F * ease;
                    tRTorsoY = alt * 0.24F;
                    tFLimbsZ = alt * 0.30F;
                    tFTendrilsX = 0.28F + Mth.sin(ageInTicks * 0.60F) * 0.28F * ease;
                }
                case POLAR_RING -> {
                    tRootY = bob - ease * 5.5F;
                    tRWingLY = -0.22F - ease * 0.94F;
                    tRWingRY = 0.22F + ease * 0.94F;
                    tRArmLZ = -0.90F * ease;
                    tRArmRZ = 0.90F * ease;
                    tRArmLX = -0.68F * ease;
                    tRArmRX = -0.68F * ease;
                    tFRingX = 0.22F + ease * 0.64F;
                    ringSpeed = 0.12F + ease * 0.26F;
                }
                case CONFLUENCE -> {
                    tRootY = bob - ease * 11.5F;
                    tRArmLX = -1.98F * ease;
                    tRArmRX = -1.98F * ease;
                    tRArmLZ = -0.36F * ease + snap * 0.56F;
                    tRArmRZ = 0.36F * ease - snap * 0.56F;
                    tRWingLY = -0.35F - Mth.sin(ageInTicks * 0.52F) * 0.42F * ease;
                    tRWingRY = 0.35F + Mth.sin(ageInTicks * 0.52F) * 0.42F * ease;
                    tRTorsoY = Mth.sin(p * 12.0F) * 0.14F * ease;
                    tFCoreX = -0.28F * ease + snap * 0.36F;
                    tFRingX = 0.22F + ease * 1.05F;
                    ringSpeed = 0.14F + ease * 0.36F;
                }
                case GALE -> {
                    tTArmRX = -1.90F * ease + snap * 2.15F;
                    tTArmRZ = 0.48F * ease - snap * 0.72F;
                    tTWingRY = 0.24F + ease * 0.88F;
                    tTTorsoY = -ease * 0.36F + snap * 0.68F;
                    vortexSpeed = 0.42F + ease * 0.36F;
                    tFCoreY = -ease * 0.34F + snap * 0.62F;
                }
                case GUST -> {
                    float push = snap > 0.0F ? snap : 0.0F;
                    tTArmLX = -1.15F * ease;
                    tTArmRX = -1.15F * ease;
                    tTArmLZ = Mth.lerp(push, 0.32F * ease, -0.96F);
                    tTArmRZ = Mth.lerp(push, -0.32F * ease, 0.96F);
                    tTWingLY = Mth.lerp(push, 0.20F * ease, -0.98F);
                    tTWingRY = Mth.lerp(push, -0.20F * ease, 0.98F);
                    tTTorsoX = -0.14F * ease + snap * 0.32F;
                    vortexSpeed = 0.32F + snap * 0.38F;
                    tFLimbsZ = push * 0.38F;
                }
                case GRID -> {
                    float cross = Mth.sin(p * 10.0F) * ease;
                    tTArmLX = -1.55F * ease;
                    tTArmRX = -1.55F * ease;
                    tTArmLZ = -0.45F * ease + cross * 0.55F;
                    tTArmRZ = 0.45F * ease + cross * 0.55F;
                    tTWingLY = -0.78F * ease;
                    tTWingRY = 0.78F * ease;
                    vortexSpeed = 0.28F + ease * 0.22F;
                    tFRingX = 0.22F + ease * 0.72F;
                }
                case THUNDER -> {
                    tTArmRX = -2.62F * ease + snap * 2.86F;
                    tTArmLX = -0.58F * ease;
                    tTTorsoX = -0.24F * ease + snap * 0.38F;
                    tTWingLY = -0.22F - ease * 0.65F;
                    tTWingRY = 0.22F + ease * 0.65F;
                    vortexSpeed = 0.38F + ease * 0.38F;
                    tFCoreX = -0.24F * ease + snap * 0.40F;
                }
                case EYE -> {
                    float burst = snap > 0.0F ? snap : 0.0F;
                    tRootY = bob - ease * 9.5F;
                    tTArmLX = -1.75F * ease;
                    tTArmRX = -1.75F * ease;
                    tTWingLY = Mth.lerp(burst, 0.46F * ease, -1.08F);
                    tTWingRY = Mth.lerp(burst, -0.46F * ease, 1.08F);
                    vortexSpeed = 0.52F + ease * 0.44F;
                    tFRingX = 0.22F + ease * 1.18F;
                    ringSpeed = 0.16F + ease * 0.34F;
                }
                case WAVE -> {
                    tRootY = bob - ease * 6.5F;
                    tAGateX = 0.28F * ease + snap * 0.26F;
                    tATentLZ = -0.68F * ease + snap * 0.92F;
                    tATentRZ = 0.68F * ease - snap * 0.92F;
                    abyssCrownSpeed = 0.10F + ease * 0.22F;
                    tFCoreX = 0.24F * ease + snap * 0.22F;
                    tFTendrilsX = 0.44F * ease;
                }
                case UNDERTOW -> {
                    tAGateX = -0.26F * ease;
                    tATentLZ = -0.82F * ease + snap * 1.08F;
                    tATentRZ = 0.82F * ease - snap * 1.08F;
                    abyssCrownSpeed = -0.10F - ease * 0.26F;
                    tFCoreX = -0.24F * ease;
                    tFTendrilsX = -0.28F * ease;
                }
                case VORTEX -> {
                    tRootY = bob - ease * 7.5F;
                    tAGateX = -0.10F * ease;
                    tAGateY = Mth.sin(ageInTicks * 0.28F) * 0.22F * ease;
                    tATentLZ = 0.56F * ease;
                    tATentRZ = -0.56F * ease;
                    abyssCrownSpeed = -0.18F - ease * 0.34F;
                    ringSpeed = -0.14F - ease * 0.36F;
                }
                case GATES -> {
                    tAGateY = Mth.sin(ageInTicks * 0.72F) * 0.18F * ease;
                    tATentLZ = -1.02F * ease;
                    tATentRZ = 1.02F * ease;
                    abyssCrownSpeed = 0.12F + ease * 0.24F;
                    tFLimbsZ = Mth.sin(ageInTicks * 0.55F) * 0.36F * ease;
                    tFCoreY = Mth.sin(ageInTicks * 0.65F) * 0.16F * ease;
                }
                case ERASURE -> {
                    tRootY = bob - ease * 12.5F;
                    tAGateX = -0.32F * ease;
                    tATentLZ = -0.88F * ease;
                    tATentRZ = 0.88F * ease;
                    abyssCrownSpeed = 0.14F + ease * 0.30F;
                    tFCoreX = -ease * 0.38F;
                    tFRingX = 0.22F + ease * 1.18F;
                    ringSpeed = 0.12F + ease * 0.40F;
                    crownSpeed = -0.10F - ease * 0.26F;
                    tFLimbsZ = Mth.sin(ageInTicks * 0.48F) * 0.34F * ease;
                    tFTendrilsX = 0.16F + Mth.sin(ageInTicks * 0.44F) * 0.32F * ease;
                }
                case JUDGMENT -> {
                    tRootY = bob - ease * 14.5F + snap * 6.5F;
                    tFCoreX = -0.44F * ease + snap * 0.82F;
                    tFRingX = 0.22F + ease * 1.23F;
                    ringSpeed = 0.18F + ease * 0.48F;
                    crownSpeed = -0.16F - ease * 0.34F;
                    tFLimbsZ = (0.42F * ease + Mth.sin(ageInTicks * 0.62F) * 0.18F * ease) * (1.0F - snap * 0.65F);
                    tFTendrilsX = -0.26F * ease + snap * 0.72F;
                }
            }
        } else if (state == OmniforgeRevenantEntity.COMBAT && st.recoveryTimer > 0.0F) {
            // V4.6 扩展惯性收招缓冲：覆盖全部斩击、重砸与大招余势
            float rec = st.recoveryTimer / 10.0F;
            blendRate = 0.28F;
            int rid = st.recoveryAtkId;
            if (rid == OmniforgeAttack.MOON_CUT.id) {
                tHArmRX = Mth.lerp(rec, tHArmRX, 0.24F);
                tHTorsoY = 0.30F * rec;
                tHTorsoX = 0.04F + 0.12F * rec;
                tFCoreY = 0.26F * rec;
            } else if (rid == OmniforgeAttack.HARVEST.id) {
                tOArmRX = Mth.lerp(rec, tOArmRX, 0.34F);
                tOTorsoY = 0.36F * rec;
                tOTorsoX = 0.04F + 0.18F * rec;
                tFCoreY = 0.32F * rec;
            } else if (rid == OmniforgeAttack.DECOY.id) {
                tJTorsoY = -0.26F * rec;
                tJArmRX = Mth.lerp(rec, tJArmRX, 0.24F);
                tJArmLX = Mth.lerp(rec, tJArmLX, -0.36F);
            } else if (rid == OmniforgeAttack.QUAKE.id) {
                tOrTorsoX = 0.28F * rec;
                tOrArmRX = Mth.lerp(rec, tOrArmRX, 0.30F);
                tOrArmLX = Mth.lerp(rec, tOrArmLX, 0.30F);
                tFCoreX = 0.26F * rec;
            } else if (rid == OmniforgeAttack.RIME.id) {
                tRArmLX = Mth.lerp(rec, tRArmLX, 0.28F);
                tRTorsoY = 0.22F * rec;
                tRTorsoX = 0.06F + 0.12F * rec;
            } else if (rid == OmniforgeAttack.EMBERS.id) {
                tRArmRX = Mth.lerp(rec, tRArmRX, 0.28F);
                tRTorsoY = -0.22F * rec;
                tRTorsoX = 0.06F + 0.12F * rec;
            } else if (rid == OmniforgeAttack.THUNDER.id) {
                tTArmRX = Mth.lerp(rec, tTArmRX, 0.28F);
                tTTorsoX = 0.22F * rec;
                tFCoreX = 0.20F * rec;
            } else if (rid == OmniforgeAttack.GUST.id) {
                tTArmLZ = -0.44F * rec;
                tTArmRZ = 0.44F * rec;
                tTWingLY = -0.46F * rec;
                tTWingRY = 0.46F * rec;
            } else if (rid == OmniforgeAttack.WAVE.id) {
                tAGateX = 0.20F * rec;
                tATentLZ = 0.32F * rec;
                tATentRZ = -0.32F * rec;
            } else if (rid == OmniforgeAttack.JUDGMENT.id || rid == OmniforgeAttack.ERASURE.id
                    || rid == OmniforgeAttack.ECLIPSE.id || rid == OmniforgeAttack.CONFLUENCE.id) {
                tRootY = bob + 2.4F * rec;
                tFCoreX = 0.34F * rec;
                tHTorsoX = 0.24F * rec;
                tRTorsoX = 0.22F * rec;
                tAGateX = 0.22F * rec;
                tFTendrilsX = 0.42F * rec;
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
                tOTorsoX = -0.22F * env;
                tOrTorsoX = -0.20F * env;
                tTTorsoX = -0.22F * env;
                tAGateX = -0.18F * env;
                tTWingLY = Mth.lerp(env, -0.18F, 0.36F);
                tTWingRY = Mth.lerp(env, 0.18F, -0.36F);
                tATentLZ = 0.35F * env;
                tATentRZ = -0.35F * env;
            } else {
                float mp = Mth.clamp(st.morphElapsed / 18.0F, 0.0F, 1.0F);
                float burst = easeOutBack(mp);
                float settle = Mth.clamp((st.morphElapsed - 18.0F) / 27.0F, 0.0F, 1.0F);
                float openAmt = (1.0F - easeInOutCubic(settle)) * burst;
                tRootX = Mth.sin(ageInTicks * 1.6F) * (0.8F * (1.0F - settle));
                tRootY = bob - (1.0F - easeOutCubic(settle)) * 4.5F;
                if (phase == 2) {
                    // P2 冥骨圣陵：转身甩镰 + 冥环疾旋献祭亮相
                    tOTorsoY = -0.58F * openAmt;
                    tOTorsoX = -0.14F * openAmt;
                    tOArmRX = -1.65F * openAmt;
                    tOArmRZ = 0.42F * openAmt;
                    tOArmLX = -1.05F * openAmt;
                    ossianSpeed = 0.26F * openAmt + 0.06F;
                } else if (phase == 3) {
                    // P3 诡律戏台：魔偶诡异歪头鞠躬 + 双铡大幅外展 + 提线十字架大摆
                    tRootZRot = 0.14F * openAmt;
                    tJTorsoX = 0.30F * openAmt;
                    tJTorsoY = Mth.sin(ageInTicks * 0.28F) * 0.26F * openAmt;
                    tJArmRX = -1.12F * openAmt;
                    tJArmLX = -1.12F * openAmt;
                    tJArmRZ = 0.72F * openAmt;
                    tJArmLZ = -0.72F * openAmt;
                    tJCrossZ = Mth.sin(ageInTicks * 0.34F) * 0.32F * openAmt;
                    jesterSpeed = 0.34F;
                } else if (phase == 4) {
                    // P4 盘根星占：鹿角昂首展开 + 星仪双轴狂旋 + 星杖压地
                    tOrTorsoX = -0.22F * openAmt;
                    tOrAntlersX = 0.36F * openAmt;
                    tOrArmRX = -0.85F * openAmt + 0.42F * openAmt;
                    tOrArmLX = -1.45F * openAmt;
                    astroSpeed = 0.38F;
                } else if (phase == 5) {
                    // P5 霜焰双极：冰火双翼错拍撕裂大张 + 双臂十字斩开
                    tRTorsoX = -0.20F * openAmt;
                    tRWingLY = -0.22F - 0.96F * openAmt;
                    tRWingRY = 0.22F + 0.96F * openAmt;
                    tRArmLX = -0.88F * openAmt;
                    tRArmRX = -0.88F * openAmt;
                    tRArmLZ = -0.76F * openAmt;
                    tRArmRZ = 0.76F * openAmt;
                } else if (phase == 6) {
                    // P6 风暴圣坛：风暴双翼雷刃高举 + 涡核高速轰鸣旋起
                    tRootY = bob - 5.2F * (1.0F - easeOutCubic(settle));
                    tTTorsoX = -0.18F * openAmt;
                    tTWingLY = -0.18F - 0.98F * openAmt;
                    tTWingRY = 0.18F + 0.98F * openAmt;
                    tTArmLX = -1.88F * openAmt;
                    tTArmRX = -1.88F * openAmt;
                    vortexSpeed = 0.56F;
                } else if (phase == 7) {
                    // P7 深渊门扉：门扉后仰大开 + 左右巨触浪式张开
                    tAGateX = -0.28F * openAmt;
                    tATentLZ = -0.88F * openAmt;
                    tATentRZ = 0.88F * openAmt;
                    abyssCrownSpeed = 0.24F;
                } else if (phase >= 8) {
                    // P8 万法终末圣穹：高悬抬升 + 圣环大仰角绽放 + 圣肢触须齐张
                    tRootY = bob - 8.5F * (1.0F - easeOutCubic(settle));
                    tFCoreX = -0.32F * openAmt;
                    tFRingX = 0.22F + 0.98F * openAmt;
                    tFLimbsZ = 0.34F * openAmt + Mth.sin(ageInTicks * 0.42F) * 0.16F * openAmt;
                    tFTendrilsX = 0.38F * openAmt;
                    ringSpeed = 0.44F;
                    crownSpeed = -0.34F;
                } else {
                    tHTorsoX = -0.16F * openAmt;
                    tHArmLZ = -0.10F - 0.56F * openAmt;
                    tHArmRZ = 0.10F + 0.56F * openAmt;
                }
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

        // 破律踉跄叠加（仅在无蓄力空窗期完整呈现，不破坏招式可读性）
        if (state == OmniforgeRevenantEntity.COMBAT && st.staggerTimer > 0.0F && curAtkId == 0) {
            float sg = Mth.sin((st.staggerTimer / 14.0F) * (float) Math.PI);
            blendRate = Math.max(blendRate, 0.72F);
            tRootX += Mth.sin(ageInTicks * 2.8F) * 1.1F * sg;
            tRootZRot += 0.14F * sg;
            tHTorsoX -= 0.28F * sg; tHArmLZ -= 0.34F * sg; tHArmRZ += 0.34F * sg;
            tOTorsoX -= 0.28F * sg; tOArmLZ -= 0.30F * sg; tOArmRZ += 0.30F * sg;
            tJTorsoX -= 0.28F * sg; tJArmLZ -= 0.34F * sg; tJArmRZ += 0.34F * sg;
            tOrTorsoX -= 0.28F * sg; tOrArmLZ -= 0.30F * sg; tOrArmRZ += 0.30F * sg;
            tRTorsoX -= 0.28F * sg; tRArmLZ -= 0.36F * sg; tRArmRZ += 0.36F * sg;
            tTTorsoX -= 0.28F * sg; tTArmLZ -= 0.36F * sg; tTArmRZ += 0.36F * sg;
            tAGateX -= 0.24F * sg; tATentLZ -= 0.30F * sg; tATentRZ += 0.30F * sg;
            tFCoreX -= 0.28F * sg; tFLimbsZ += 0.26F * sg;
        }

        // 3. 推进增量积分转环角度
        st.heraldHaloAngle += haloSpeed * dt;
        st.maskOrbitAngle += maskSpeed * dt;
        st.ossianHaloAngle += ossianSpeed * dt;
        st.jesterMaskAngle += jesterSpeed * dt;
        st.oracleAstrolabeAngle += astroSpeed * dt;
        st.tempestVortexAngle += vortexSpeed * dt;
        st.abyssCrownAngle += abyssCrownSpeed * dt;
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

        st.ossianTorsoX = Mth.lerp(alpha, st.ossianTorsoX, tOTorsoX);
        st.ossianTorsoY = Mth.lerp(alpha, st.ossianTorsoY, tOTorsoY);
        st.ossianArmLX = Mth.lerp(alpha, st.ossianArmLX, tOArmLX);
        st.ossianArmLZ = Mth.lerp(alpha, st.ossianArmLZ, tOArmLZ);
        st.ossianArmRX = Mth.lerp(alpha, st.ossianArmRX, tOArmRX);
        st.ossianArmRZ = Mth.lerp(alpha, st.ossianArmRZ, tOArmRZ);

        st.jesterTorsoX = Mth.lerp(alpha, st.jesterTorsoX, tJTorsoX);
        st.jesterTorsoY = Mth.lerp(alpha, st.jesterTorsoY, tJTorsoY);
        st.jesterArmLX = Mth.lerp(alpha, st.jesterArmLX, tJArmLX);
        st.jesterArmLZ = Mth.lerp(alpha, st.jesterArmLZ, tJArmLZ);
        st.jesterArmRX = Mth.lerp(alpha, st.jesterArmRX, tJArmRX);
        st.jesterArmRZ = Mth.lerp(alpha, st.jesterArmRZ, tJArmRZ);
        st.jesterCrossZ = Mth.lerp(alpha, st.jesterCrossZ, tJCrossZ);

        st.oracleTorsoX = Mth.lerp(alpha, st.oracleTorsoX, tOrTorsoX);
        st.oracleTorsoY = Mth.lerp(alpha, st.oracleTorsoY, tOrTorsoY);
        st.oracleArmLX = Mth.lerp(alpha, st.oracleArmLX, tOrArmLX);
        st.oracleArmLZ = Mth.lerp(alpha, st.oracleArmLZ, tOrArmLZ);
        st.oracleArmRX = Mth.lerp(alpha, st.oracleArmRX, tOrArmRX);
        st.oracleArmRZ = Mth.lerp(alpha, st.oracleArmRZ, tOrArmRZ);
        st.oracleAntlersX = Mth.lerp(alpha, st.oracleAntlersX, tOrAntlersX);

        st.rivenTorsoX = Mth.lerp(alpha, st.rivenTorsoX, tRTorsoX);
        st.rivenTorsoY = Mth.lerp(alpha, st.rivenTorsoY, tRTorsoY);
        st.rivenArmLX = Mth.lerp(alpha, st.rivenArmLX, tRArmLX);
        st.rivenArmLZ = Mth.lerp(alpha, st.rivenArmLZ, tRArmLZ);
        st.rivenArmRX = Mth.lerp(alpha, st.rivenArmRX, tRArmRX);
        st.rivenArmRZ = Mth.lerp(alpha, st.rivenArmRZ, tRArmRZ);
        st.rivenWingLY = Mth.lerp(alpha, st.rivenWingLY, tRWingLY);
        st.rivenWingRY = Mth.lerp(alpha, st.rivenWingRY, tRWingRY);

        st.tempestTorsoX = Mth.lerp(alpha, st.tempestTorsoX, tTTorsoX);
        st.tempestTorsoY = Mth.lerp(alpha, st.tempestTorsoY, tTTorsoY);
        st.tempestArmLX = Mth.lerp(alpha, st.tempestArmLX, tTArmLX);
        st.tempestArmLZ = Mth.lerp(alpha, st.tempestArmLZ, tTArmLZ);
        st.tempestArmRX = Mth.lerp(alpha, st.tempestArmRX, tTArmRX);
        st.tempestArmRZ = Mth.lerp(alpha, st.tempestArmRZ, tTArmRZ);
        st.tempestWingLY = Mth.lerp(alpha, st.tempestWingLY, tTWingLY);
        st.tempestWingRY = Mth.lerp(alpha, st.tempestWingRY, tTWingRY);

        st.abyssGateX = Mth.lerp(alpha, st.abyssGateX, tAGateX);
        st.abyssGateY = Mth.lerp(alpha, st.abyssGateY, tAGateY);
        st.abyssTentLZ = Mth.lerp(alpha, st.abyssTentLZ, tATentLZ);
        st.abyssTentRZ = Mth.lerp(alpha, st.abyssTentRZ, tATentRZ);

        st.finalCoreX = Mth.lerp(alpha, st.finalCoreX, tFCoreX);
        st.finalCoreY = Mth.lerp(alpha, st.finalCoreY, tFCoreY);
        st.finalRingX = Mth.lerp(alpha, st.finalRingX, tFRingX);
        st.finalLimbsZ = Mth.lerp(alpha, st.finalLimbsZ, tFLimbsZ);
        st.finalTendrilsX = Mth.lerp(alpha, st.finalTendrilsX, tFTendrilsX);
        st.seeded = true;

        applyCachedPose(st, bob, yawRad, pitchRad, ageInTicks,
                showHerald, showOssian, showJester, showOracle, showRiven, showTempest, showAbyss, showFinal, isBanishing);
    }

    private void applyCachedPose(AnimState st, float bob, float yawRad, float pitchRad, float ageInTicks,
                                 boolean showHerald, boolean showOssian, boolean showJester, boolean showOracle,
                                 boolean showRiven, boolean showTempest, boolean showAbyss, boolean showFinal, boolean isBanishing) {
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
        }
        if (showOssian) {
            this.ossianTorso.xRot = st.ossianTorsoX;
            this.ossianTorso.yRot = st.ossianTorsoY;
            this.ossianHead.yRot = yawRad;
            this.ossianHead.xRot = pitchRad;
            this.ossianSpineTail.xRot = 0.08F + Mth.sin(ageInTicks * 0.11F) * 0.10F;
            this.ossianArmL.xRot = st.ossianArmLX;
            this.ossianArmL.zRot = st.ossianArmLZ;
            this.ossianArmR.xRot = st.ossianArmRX;
            this.ossianArmR.zRot = st.ossianArmRZ;
            this.ossianSubArms.zRot = Mth.sin(ageInTicks * 0.10F) * 0.08F;
            this.ossianHalo.zRot = st.ossianHaloAngle;
        }
        if (showJester) {
            this.jesterTorso.xRot = st.jesterTorsoX;
            this.jesterTorso.yRot = st.jesterTorsoY;
            this.jesterHead.yRot = yawRad;
            this.jesterHead.xRot = pitchRad;
            this.jesterSkirt.xRot = 0.06F + Mth.sin(ageInTicks * 0.12F) * 0.09F;
            this.jesterMasks.yRot = st.jesterMaskAngle;
            this.jesterCross.zRot = st.jesterCrossZ;
            this.jesterArmL.xRot = st.jesterArmLX;
            this.jesterArmL.zRot = st.jesterArmLZ;
            this.jesterArmR.xRot = st.jesterArmRX;
            this.jesterArmR.zRot = st.jesterArmRZ;
        }
        if (showOracle) {
            this.oracleTorso.xRot = st.oracleTorsoX;
            this.oracleTorso.yRot = st.oracleTorsoY;
            this.oracleHead.yRot = yawRad * 0.7F;
            this.oracleHead.xRot = pitchRad * 0.6F;
            this.oracleAstrolabe.yRot = st.oracleAstrolabeAngle;
            this.oracleAstrolabe.zRot = st.oracleAstrolabeAngle * 0.72F;
            this.oracleArmL.xRot = st.oracleArmLX;
            this.oracleArmL.zRot = st.oracleArmLZ;
            this.oracleArmR.xRot = st.oracleArmRX;
            this.oracleArmR.zRot = st.oracleArmRZ;
            this.oracleAntlers.xRot = st.oracleAntlersX;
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
        if (showTempest) {
            this.tempestTorso.xRot = st.tempestTorsoX;
            this.tempestTorso.yRot = st.tempestTorsoY;
            this.tempestHead.yRot = yawRad;
            this.tempestHead.xRot = pitchRad;
            this.tempestVortex.yRot = st.tempestVortexAngle;
            this.tempestArmL.xRot = st.tempestArmLX;
            this.tempestArmL.zRot = st.tempestArmLZ;
            this.tempestArmR.xRot = st.tempestArmRX;
            this.tempestArmR.zRot = st.tempestArmRZ;
            this.tempestWingL.yRot = st.tempestWingLY;
            this.tempestWingR.yRot = st.tempestWingRY;
        }
        if (showAbyss) {
            this.abyssGate.xRot = st.abyssGateX;
            this.abyssGate.yRot = yawRad * 0.35F + st.abyssGateY;
            this.abyssCrown.yRot = st.abyssCrownAngle;
            this.abyssCrown.y = -21.0F + Mth.sin(ageInTicks * 0.09F) * 1.1F;
            this.abyssMaw.xRot = Mth.sin(ageInTicks * 0.14F) * 0.12F;
            this.abyssTentaclesL.zRot = st.abyssTentLZ;
            this.abyssTentaclesR.zRot = st.abyssTentRZ;
        }
        if (showFinal) {
            this.finalCore.xRot = st.finalCoreX;
            this.finalCore.yRot = yawRad * 0.45F + Mth.sin(ageInTicks * 0.04F) * 0.12F + st.finalCoreY;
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
