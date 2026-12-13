package com.goetyarcana.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 独特异形武器「骸啸裂颚（Shriekmaw）」活体可变形 3D 骨骼模型（128x128，V12 六肋绞合筋腱长鞭牵引态）。
 * <p>配合 {@code ShriekmawItemRenderer} 实现 60fps 平滑无级变形：</p>
 * <ul>
 *   <li>左键挥鞭：上下裂颚大幅张开露幽火腔，6 根骨肋前倾张爪牵引 6 股魂筋，向世界空间绞合射出高密柔韧筋腱长鞭；</li>
 *   <li>短按右键套臂骸骨重炮：6 根黑铁骨肋向 +Z 后方反折扣紧前臂、裂颚张开成宽口径炮口；</li>
 *   <li>长按右键可移动魂盾 + 举盾冲撞：6 根铁肋扇形展开或前倾化作冲撞尖锥骨刺。</li>
 * </ul>
 */
public class ShriekmawModel extends Model {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation("goetyarcana", "shriekmaw"), "main");

    private final ModelPart root;
    private final ModelPart pommel;
    private final ModelPart grip;
    private final ModelPart coreGuard;
    private final ModelPart jawUpper;
    private final ModelPart sinewU1;
    private final ModelPart bladeU1;
    private final ModelPart sinewU2;
    private final ModelPart bladeU2;
    private final ModelPart sinewU3;
    private final ModelPart bladeU3;
    private final ModelPart jawLower;
    private final ModelPart sinewL1;
    private final ModelPart bladeL1;
    private final ModelPart sinewL2;
    private final ModelPart bladeL2;
    private final ModelPart ribL1;
    private final ModelPart ribL2;
    private final ModelPart ribL3;
    private final ModelPart ribR1;
    private final ModelPart ribR2;
    private final ModelPart ribR3;

    public ShriekmawModel(ModelPart rootPart) {
        super(RenderType::entityCutoutNoCull);
        this.root = rootPart.getChild("root");
        this.pommel = this.root.getChild("pommel");
        this.grip = this.root.getChild("grip");
        this.coreGuard = this.root.getChild("core_guard");
        this.jawUpper = this.coreGuard.getChild("jaw_upper");
        this.sinewU1 = this.jawUpper.getChild("sinew_u1");
        this.bladeU1 = this.jawUpper.getChild("blade_u1");
        this.sinewU2 = this.bladeU1.getChild("sinew_u2");
        this.bladeU2 = this.bladeU1.getChild("blade_u2");
        this.sinewU3 = this.bladeU2.getChild("sinew_u3");
        this.bladeU3 = this.bladeU2.getChild("blade_u3");
        this.jawLower = this.coreGuard.getChild("jaw_lower");
        this.sinewL1 = this.jawLower.getChild("sinew_l1");
        this.bladeL1 = this.jawLower.getChild("blade_l1");
        this.sinewL2 = this.bladeL1.getChild("sinew_l2");
        this.bladeL2 = this.bladeL1.getChild("blade_l2");
        this.ribL1 = this.coreGuard.getChild("rib_l1");
        this.ribL2 = this.coreGuard.getChild("rib_l2");
        this.ribL3 = this.coreGuard.getChild("rib_l3");
        this.ribR1 = this.coreGuard.getChild("rib_r1");
        this.ribR2 = this.coreGuard.getChild("rib_r2");
        this.ribR3 = this.coreGuard.getChild("rib_r3");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition meshRoot = mesh.getRoot();

        PartDefinition rootDef = meshRoot.addOrReplaceChild("root",
                CubeListBuilder.create(),
                PartPose.offset(0.00F, 0.00F, 0.00F));
        PartDefinition pommelDef = rootDef.addOrReplaceChild("pommel",
                CubeListBuilder.create()
                .texOffs(0, 0).addBox(-1.5F, -1.5F, 0.0F, 3.0F, 3.0F, 4.0F),
                PartPose.offset(0.00F, 0.00F, 10.00F));
        PartDefinition gripDef = rootDef.addOrReplaceChild("grip",
                CubeListBuilder.create()
                .texOffs(15, 0).addBox(-1.0F, -1.5F, 0.0F, 2.0F, 3.0F, 8.0F),
                PartPose.offset(0.00F, 0.00F, 2.00F));
        PartDefinition coreGuardDef = rootDef.addOrReplaceChild("core_guard",
                CubeListBuilder.create()
                .texOffs(36, 0).addBox(-3.5F, -4.0F, -2.0F, 7.0F, 8.0F, 5.0F)
                .texOffs(61, 0).addBox(-2.0F, -2.0F, -3.0F, 4.0F, 4.0F, 2.0F),
                PartPose.offset(0.00F, 0.00F, -2.00F));
        PartDefinition jawUpperDef = coreGuardDef.addOrReplaceChild("jaw_upper",
                CubeListBuilder.create()
                .texOffs(74, 0).addBox(-2.0F, -2.5F, -12.0F, 4.0F, 3.0F, 12.0F)
                .texOffs(107, 0).addBox(-1.0F, -4.5F, -10.0F, 2.0F, 2.0F, 8.0F),
                PartPose.offset(0.00F, -1.50F, -2.00F));
        PartDefinition sinewU1Def = jawUpperDef.addOrReplaceChild("sinew_u1",
                CubeListBuilder.create()
                .texOffs(0, 16).addBox(-0.5F, -0.5F, -4.0F, 1.0F, 1.0F, 4.0F),
                PartPose.offset(0.00F, -0.50F, -11.50F));
        PartDefinition bladeU1Def = jawUpperDef.addOrReplaceChild("blade_u1",
                CubeListBuilder.create()
                .texOffs(11, 16).addBox(-0.5F, -1.5F, -4.5F, 1.0F, 3.0F, 5.0F),
                PartPose.offset(0.00F, -0.50F, -12.00F));
        PartDefinition sinewU2Def = bladeU1Def.addOrReplaceChild("sinew_u2",
                CubeListBuilder.create()
                .texOffs(24, 16).addBox(-0.5F, -0.5F, -4.0F, 1.0F, 1.0F, 4.0F),
                PartPose.offset(0.00F, 0.00F, -4.00F));
        PartDefinition bladeU2Def = bladeU1Def.addOrReplaceChild("blade_u2",
                CubeListBuilder.create()
                .texOffs(35, 16).addBox(-0.5F, -1.5F, -4.5F, 1.0F, 3.0F, 5.0F),
                PartPose.offset(0.00F, 0.00F, -4.50F));
        PartDefinition sinewU3Def = bladeU2Def.addOrReplaceChild("sinew_u3",
                CubeListBuilder.create()
                .texOffs(48, 16).addBox(-0.5F, -0.5F, -4.0F, 1.0F, 1.0F, 4.0F),
                PartPose.offset(0.00F, 0.00F, -4.00F));
        PartDefinition bladeU3Def = bladeU2Def.addOrReplaceChild("blade_u3",
                CubeListBuilder.create()
                .texOffs(59, 16).addBox(-0.5F, -1.2F, -4.5F, 1.0F, 2.0F, 5.0F),
                PartPose.offset(0.00F, 0.00F, -4.50F));
        PartDefinition jawLowerDef = coreGuardDef.addOrReplaceChild("jaw_lower",
                CubeListBuilder.create()
                .texOffs(72, 16).addBox(-1.5F, -0.5F, -11.0F, 3.0F, 3.0F, 11.0F),
                PartPose.offset(0.00F, 1.50F, -2.00F));
        PartDefinition sinewL1Def = jawLowerDef.addOrReplaceChild("sinew_l1",
                CubeListBuilder.create()
                .texOffs(101, 16).addBox(-0.5F, -0.5F, -4.0F, 1.0F, 1.0F, 4.0F),
                PartPose.offset(0.00F, 0.50F, -10.50F));
        PartDefinition bladeL1Def = jawLowerDef.addOrReplaceChild("blade_l1",
                CubeListBuilder.create()
                .texOffs(112, 16).addBox(-0.5F, -1.0F, -4.0F, 1.0F, 2.0F, 4.0F),
                PartPose.offset(0.00F, 0.50F, -11.00F));
        PartDefinition sinewL2Def = bladeL1Def.addOrReplaceChild("sinew_l2",
                CubeListBuilder.create()
                .texOffs(0, 31).addBox(-0.5F, -0.5F, -3.5F, 1.0F, 1.0F, 4.0F),
                PartPose.offset(0.00F, 0.00F, -3.50F));
        PartDefinition bladeL2Def = bladeL1Def.addOrReplaceChild("blade_l2",
                CubeListBuilder.create()
                .texOffs(11, 31).addBox(-0.5F, -1.0F, -4.5F, 1.0F, 2.0F, 5.0F),
                PartPose.offset(0.00F, 0.00F, -4.00F));
        PartDefinition ribL1Def = coreGuardDef.addOrReplaceChild("rib_l1",
                CubeListBuilder.create()
                .texOffs(24, 31).addBox(0.0F, -1.0F, -1.0F, 8.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(2.00F, -3.00F, -2.50F, 0.140F, 1.120F, -0.220F));
        PartDefinition ribL2Def = coreGuardDef.addOrReplaceChild("rib_l2",
                CubeListBuilder.create()
                .texOffs(45, 31).addBox(0.0F, -1.0F, -1.0F, 9.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(2.20F, 0.00F, -2.50F, 0.000F, 1.180F, 0.000F));
        PartDefinition ribL3Def = coreGuardDef.addOrReplaceChild("rib_l3",
                CubeListBuilder.create()
                .texOffs(68, 31).addBox(0.0F, -1.0F, -1.0F, 8.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(2.00F, 3.00F, -2.50F, -0.140F, 1.120F, 0.220F));
        PartDefinition ribR1Def = coreGuardDef.addOrReplaceChild("rib_r1",
                CubeListBuilder.create()
                .texOffs(89, 31).addBox(-8.0F, -1.0F, -1.0F, 8.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(-2.00F, -3.00F, -2.50F, 0.140F, -1.120F, 0.220F));
        PartDefinition ribR2Def = coreGuardDef.addOrReplaceChild("rib_r2",
                CubeListBuilder.create()
                .texOffs(0, 39).addBox(-9.0F, -1.0F, -1.0F, 9.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(-2.20F, 0.00F, -2.50F, 0.000F, -1.180F, 0.000F));
        PartDefinition ribR3Def = coreGuardDef.addOrReplaceChild("rib_r3",
                CubeListBuilder.create()
                .texOffs(23, 39).addBox(-8.0F, -1.0F, -1.0F, 8.0F, 2.0F, 2.0F),
                PartPose.offsetAndRotation(-2.00F, 3.00F, -2.50F, -0.140F, -1.120F, -0.220F));

        return LayerDefinition.create(mesh, 128, 128);
    }

    /**
     * V1/V2 兼容入口：按当前变形权重刷新武器骨骼姿态。
     */
    public void applyMorphPose(float whipT, float cannonT, float shieldT, float bashT,
                               boolean parryCharged, float ageTicks) {
        applyMorphPose(whipT, whipT, 1, cannonT, shieldT, bashT, parryCharged, ageTicks);
    }

    /**
     * V3 增强入口：每帧根据 4 个平滑权重 + 2 段交替甩鞭连段相位实时变形。
     * @param whipT 断面蛇腹鞭刃总权重 (0..1)
     * @param whipPhase 挥鞭时间轴进度 (0..1)
     * @param comboDir 左右交替连段方向 (+1 / -1)
     * @param cannonT 套臂骸骨重炮反折度 (0..1)
     * @param shieldT 肋骨扇形展开护盾度 (0..1)
     * @param bashT 举盾尖锥冲撞前倾度 (0..1)
     * @param parryCharged 是否已蓄满反噬炮充能
     * @param ageTicks 客户端连续时间（用于活体呼吸脉动）
     */
    public void applyMorphPose(float whipT, float whipPhase, int comboDir,
                               float cannonT, float shieldT, float bashT,
                               boolean parryCharged, float ageTicks) {
        this.root.setPos(0.00F, 0.00F, 0.00F); this.root.xRot = 0.000F; this.root.yRot = 0.000F; this.root.zRot = 0.000F; this.root.xScale = 1.0F; this.root.yScale = 1.0F; this.root.zScale = 1.0F;
        this.pommel.setPos(0.00F, 0.00F, 10.00F); this.pommel.xRot = 0.000F; this.pommel.yRot = 0.000F; this.pommel.zRot = 0.000F; this.pommel.xScale = 1.0F; this.pommel.yScale = 1.0F; this.pommel.zScale = 1.0F;
        this.grip.setPos(0.00F, 0.00F, 2.00F); this.grip.xRot = 0.000F; this.grip.yRot = 0.000F; this.grip.zRot = 0.000F; this.grip.xScale = 1.0F; this.grip.yScale = 1.0F; this.grip.zScale = 1.0F;
        this.coreGuard.setPos(0.00F, 0.00F, -2.00F); this.coreGuard.xRot = 0.000F; this.coreGuard.yRot = 0.000F; this.coreGuard.zRot = 0.000F; this.coreGuard.xScale = 1.0F; this.coreGuard.yScale = 1.0F; this.coreGuard.zScale = 1.0F;
        this.jawUpper.setPos(0.00F, -1.50F, -2.00F); this.jawUpper.xRot = 0.000F; this.jawUpper.yRot = 0.000F; this.jawUpper.zRot = 0.000F; this.jawUpper.xScale = 1.0F; this.jawUpper.yScale = 1.0F; this.jawUpper.zScale = 1.0F;
        this.sinewU1.setPos(0.00F, -0.50F, -11.50F); this.sinewU1.xRot = 0.000F; this.sinewU1.yRot = 0.000F; this.sinewU1.zRot = 0.000F; this.sinewU1.xScale = 1.0F; this.sinewU1.yScale = 1.0F; this.sinewU1.zScale = 1.0F;
        this.bladeU1.setPos(0.00F, -0.50F, -12.00F); this.bladeU1.xRot = 0.000F; this.bladeU1.yRot = 0.000F; this.bladeU1.zRot = 0.000F; this.bladeU1.xScale = 1.0F; this.bladeU1.yScale = 1.0F; this.bladeU1.zScale = 1.0F;
        this.sinewU2.setPos(0.00F, 0.00F, -4.00F); this.sinewU2.xRot = 0.000F; this.sinewU2.yRot = 0.000F; this.sinewU2.zRot = 0.000F; this.sinewU2.xScale = 1.0F; this.sinewU2.yScale = 1.0F; this.sinewU2.zScale = 1.0F;
        this.bladeU2.setPos(0.00F, 0.00F, -4.50F); this.bladeU2.xRot = 0.000F; this.bladeU2.yRot = 0.000F; this.bladeU2.zRot = 0.000F; this.bladeU2.xScale = 1.0F; this.bladeU2.yScale = 1.0F; this.bladeU2.zScale = 1.0F;
        this.sinewU3.setPos(0.00F, 0.00F, -4.00F); this.sinewU3.xRot = 0.000F; this.sinewU3.yRot = 0.000F; this.sinewU3.zRot = 0.000F; this.sinewU3.xScale = 1.0F; this.sinewU3.yScale = 1.0F; this.sinewU3.zScale = 1.0F;
        this.bladeU3.setPos(0.00F, 0.00F, -4.50F); this.bladeU3.xRot = 0.000F; this.bladeU3.yRot = 0.000F; this.bladeU3.zRot = 0.000F; this.bladeU3.xScale = 1.0F; this.bladeU3.yScale = 1.0F; this.bladeU3.zScale = 1.0F;
        this.jawLower.setPos(0.00F, 1.50F, -2.00F); this.jawLower.xRot = 0.000F; this.jawLower.yRot = 0.000F; this.jawLower.zRot = 0.000F; this.jawLower.xScale = 1.0F; this.jawLower.yScale = 1.0F; this.jawLower.zScale = 1.0F;
        this.sinewL1.setPos(0.00F, 0.50F, -10.50F); this.sinewL1.xRot = 0.000F; this.sinewL1.yRot = 0.000F; this.sinewL1.zRot = 0.000F; this.sinewL1.xScale = 1.0F; this.sinewL1.yScale = 1.0F; this.sinewL1.zScale = 1.0F;
        this.bladeL1.setPos(0.00F, 0.50F, -11.00F); this.bladeL1.xRot = 0.000F; this.bladeL1.yRot = 0.000F; this.bladeL1.zRot = 0.000F; this.bladeL1.xScale = 1.0F; this.bladeL1.yScale = 1.0F; this.bladeL1.zScale = 1.0F;
        this.sinewL2.setPos(0.00F, 0.00F, -3.50F); this.sinewL2.xRot = 0.000F; this.sinewL2.yRot = 0.000F; this.sinewL2.zRot = 0.000F; this.sinewL2.xScale = 1.0F; this.sinewL2.yScale = 1.0F; this.sinewL2.zScale = 1.0F;
        this.bladeL2.setPos(0.00F, 0.00F, -4.00F); this.bladeL2.xRot = 0.000F; this.bladeL2.yRot = 0.000F; this.bladeL2.zRot = 0.000F; this.bladeL2.xScale = 1.0F; this.bladeL2.yScale = 1.0F; this.bladeL2.zScale = 1.0F;
        this.ribL1.setPos(2.00F, -3.00F, -2.50F); this.ribL1.xRot = 0.140F; this.ribL1.yRot = 1.120F; this.ribL1.zRot = -0.220F; this.ribL1.xScale = 1.0F; this.ribL1.yScale = 1.0F; this.ribL1.zScale = 1.0F;
        this.ribL2.setPos(2.20F, 0.00F, -2.50F); this.ribL2.xRot = 0.000F; this.ribL2.yRot = 1.180F; this.ribL2.zRot = 0.000F; this.ribL2.xScale = 1.0F; this.ribL2.yScale = 1.0F; this.ribL2.zScale = 1.0F;
        this.ribL3.setPos(2.00F, 3.00F, -2.50F); this.ribL3.xRot = -0.140F; this.ribL3.yRot = 1.120F; this.ribL3.zRot = 0.220F; this.ribL3.xScale = 1.0F; this.ribL3.yScale = 1.0F; this.ribL3.zScale = 1.0F;
        this.ribR1.setPos(-2.00F, -3.00F, -2.50F); this.ribR1.xRot = 0.140F; this.ribR1.yRot = -1.120F; this.ribR1.zRot = 0.220F; this.ribR1.xScale = 1.0F; this.ribR1.yScale = 1.0F; this.ribR1.zScale = 1.0F;
        this.ribR2.setPos(-2.20F, 0.00F, -2.50F); this.ribR2.xRot = 0.000F; this.ribR2.yRot = -1.180F; this.ribR2.zRot = 0.000F; this.ribR2.xScale = 1.0F; this.ribR2.yScale = 1.0F; this.ribR2.zScale = 1.0F;
        this.ribR3.setPos(-2.00F, 3.00F, -2.50F); this.ribR3.xRot = -0.140F; this.ribR3.yRot = -1.120F; this.ribR3.zRot = -0.220F; this.ribR3.xScale = 1.0F; this.ribR3.yScale = 1.0F; this.ribR3.zScale = 1.0F;

        // 平时活体裂颚微呼吸起伏
        float pulse = Mth.sin(ageTicks * 0.14F);
        float idleBreathe = (parryCharged ? 0.07F : 0.03F) * (0.5F + 0.5F * pulse);
        this.jawUpper.xRot -= idleBreathe;
        this.jawLower.xRot += idleBreathe;

        // 三态严格单态主导权重隔离，根治连招快切时 6 根骨肋与裂颚多态叠加拧麻花
        float shieldW = Mth.clamp(Math.max(shieldT, bashT), 0.0F, 1.0F);
        float cannonW = Mth.clamp(cannonT * (1.0F - shieldW), 0.0F, 1.0F);
        float whipMask = Mth.clamp(1.0F - Math.max(shieldW, cannonW) * 1.4F, 0.0F, 1.0F);

        // 1. 左键：裂颚张口露幽火腔，5 节主刃紧凑微弹蓄势，6 根骨肋前倾张爪
        if (whipMask > 0.01F && (whipT > 0.001F || (whipPhase > 0.001F && whipPhase < 0.999F))) {
            float p = Mth.clamp(whipPhase, 0.0F, 1.0F);
            boolean usePhase = whipPhase > 0.001F && whipPhase < 0.999F;
            float jawEnv = (usePhase ? whipSegEnv(p, 0.00F) : Mth.clamp(whipT, 0.0F, 1.0F)) * whipMask;

            this.jawUpper.xRot -= 0.36F * jawEnv;
            this.jawLower.xRot += 0.38F * jawEnv;
            this.sinewU1.z -= 1.2F * jawEnv; this.sinewU1.zScale = 1.0F + 0.45F * jawEnv;
            this.bladeU1.z -= 1.5F * jawEnv;
            this.bladeU2.z -= 1.2F * jawEnv;
            this.bladeU3.z -= 1.0F * jawEnv;
            this.sinewL1.z -= 1.1F * jawEnv; this.sinewL1.zScale = 1.0F + 0.45F * jawEnv;
            this.bladeL1.z -= 1.4F * jawEnv;
            this.bladeL2.z -= 1.1F * jawEnv;

            // 护手两侧 6 根骨肋前倾张爪（与世界空间骨鞭咬合）
            float ribFwd = 1.8F * jawEnv;
            this.ribL1.z -= ribFwd; this.ribL1.yRot = Mth.lerp(jawEnv, 1.120F, 1.34F); this.ribL1.zRot -= 0.08F * jawEnv;
            this.ribL2.z -= ribFwd; this.ribL2.yRot = Mth.lerp(jawEnv, 1.180F, 1.36F);
            this.ribL3.z -= ribFwd; this.ribL3.yRot = Mth.lerp(jawEnv, 1.120F, 1.34F); this.ribL3.zRot += 0.08F * jawEnv;
            this.ribR1.z -= ribFwd; this.ribR1.yRot = -Mth.lerp(jawEnv, 1.120F, 1.34F); this.ribR1.zRot += 0.08F * jawEnv;
            this.ribR2.z -= ribFwd; this.ribR2.yRot = -Mth.lerp(jawEnv, 1.180F, 1.36F);
            this.ribR3.z -= ribFwd; this.ribR3.yRot = -Mth.lerp(jawEnv, 1.120F, 1.34F); this.ribR3.zRot -= 0.08F * jawEnv;
        }

        // 2. 短按右键：反折骸骨臂炮（握柄隐入袖内，6 根铁肋向 +Z 后方紧抱小臂，裂颚张开成炮口）
        if (cannonW > 0.001F) {
            float c = cannonW;
            float shrink = Mth.lerp(c, 1.0F, 0.05F);
            this.pommel.xScale = shrink; this.pommel.yScale = shrink; this.pommel.zScale = shrink;
            this.grip.xScale = shrink; this.grip.yScale = shrink; this.grip.zScale = shrink;

            this.jawUpper.xRot -= 0.48F * c;
            this.jawLower.xRot += 0.46F * c;
            this.bladeU1.z += 1.2F * c; this.bladeU1.xRot += 0.22F * c;
            this.bladeU2.z += 1.4F * c; this.bladeU2.xRot += 0.16F * c;
            this.bladeU3.z += 1.4F * c;
            this.bladeL1.z += 1.2F * c; this.bladeL1.xRot -= 0.20F * c;
            this.bladeL2.z += 1.4F * c; this.bladeL2.xRot -= 0.14F * c;

            // 铁肋反折向后紧箍抓紧前臂/盔甲袖筒
            this.ribL1.x -= 0.15F * c; this.ribL1.y += 0.8F * c; this.ribL1.z += 2.8F * c;
            this.ribL1.yRot -= 2.46F * c; this.ribL1.zRot += 0.20F * c;
            this.ribL2.x -= 0.15F * c; this.ribL2.z += 2.8F * c; this.ribL2.yRot -= 2.50F * c;
            this.ribL3.x -= 0.15F * c; this.ribL3.y -= 0.8F * c; this.ribL3.z += 2.8F * c;
            this.ribL3.yRot -= 2.46F * c; this.ribL3.zRot -= 0.20F * c;

            this.ribR1.x += 0.15F * c; this.ribR1.y += 0.8F * c; this.ribR1.z += 2.8F * c;
            this.ribR1.yRot += 2.46F * c; this.ribR1.zRot -= 0.20F * c;
            this.ribR2.x += 0.15F * c; this.ribR2.z += 2.8F * c; this.ribR2.yRot += 2.50F * c;
            this.ribR3.x += 0.15F * c; this.ribR3.y -= 0.8F * c; this.ribR3.z += 2.8F * c;
            this.ribR3.yRot += 2.46F * c; this.ribR3.zRot += 0.20F * c;
        }

        // 3. 长按右键：可移动肋骨魂盾 + 举盾冲撞尖锥突刺收拢
        if (shieldW > 0.001F) {
            float b = Mth.clamp(bashT, 0.0F, 1.0F);
            float bashFold = 0.42F * b;
            this.jawUpper.xRot -= 0.26F * shieldW - 0.18F * b;
            this.jawLower.xRot += 0.26F * shieldW - 0.18F * b;

            this.ribL1.z -= 1.6F * b;
            this.ribL2.z -= 2.0F * b;
            this.ribL3.z -= 1.6F * b;
            this.ribR1.z -= 1.6F * b;
            this.ribR2.z -= 2.0F * b;
            this.ribR3.z -= 1.6F * b;

            this.ribL1.yRot -= (0.86F - bashFold) * shieldW; this.ribL1.zRot -= 0.16F * shieldW;
            this.ribL2.yRot -= (0.94F - bashFold) * shieldW;
            this.ribL3.yRot -= (0.86F - bashFold) * shieldW; this.ribL3.zRot += 0.16F * shieldW;

            this.ribR1.yRot += (0.86F - bashFold) * shieldW; this.ribR1.zRot += 0.16F * shieldW;
            this.ribR2.yRot += (0.94F - bashFold) * shieldW;
            this.ribR3.yRot += (0.86F - bashFold) * shieldW; this.ribR3.zRot -= 0.16F * shieldW;
        }
    }

    private static float whipSegEnv(float p, float delay) {
        if (p <= delay) {
            return 0.0F;
        }
        float u = Mth.clamp((p - delay) / (1.0F - delay), 0.0F, 1.0F);
        float base = Mth.sin((float) Math.pow(u, 0.72D) * (float) Math.PI);
        float rebound = u > 0.58F ? 0.06F * Mth.sin((u - 0.58F) * 14.0F) * (1.0F - u) : 0.0F;
        return Mth.clamp(base + rebound, 0.0F, 1.05F);
    }

    private static float smoothWindow(float p, float inStart, float inEnd, float outStart, float outEnd) {
        if (p <= inStart || p >= outEnd) {
            return 0.0F;
        }
        if (p < inEnd) {
            float u = Mth.clamp((p - inStart) / Math.max(0.001F, inEnd - inStart), 0.0F, 1.0F);
            return u * u * (3.0F - 2.0F * u);
        }
        if (p > outStart) {
            float u = Mth.clamp((outEnd - p) / Math.max(0.001F, outEnd - outStart), 0.0F, 1.0F);
            return u * u * (3.0F - 2.0F * u);
        }
        return 1.0F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight,
                               int packedOverlay, float red, float green, float blue, float alpha) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
