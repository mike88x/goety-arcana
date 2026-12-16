package com.goetyarcana.client.model;

import com.goetyarcana.client.fx.FrostEliteFX;
import com.goetyarcana.event.FrostEliteVisuals;
import net.minecraft.client.model.HierarchicalModel;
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
import net.minecraft.world.entity.Mob;

/**
 * 「凛冬霜巫（Rimecaster Lich）」V1.5 霸气君主重塑 3D 模型与大法师全套动作（128x128）。
 * <p>严格保留原有 128×128 UV 与几何布局；新增双肩与法杖 {@code staffRoot} 动态联动、
 * 鲜活悬浮呼吸、8 枚背刃径向呼吸伸缩与波浪倾摆、五大技能三段式大开大合施法、
 * 受击后仰甩头、弹反震杖外扩，以及破盾重弯腰与死亡过载爆发演出。</p>
 */
public class RimecasterLichModel<T extends Mob> extends HierarchicalModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation("goetyarcana", "rimecaster_lich"), "main");

    private static final float BASE_PRISM_RADIUS = 13.5F;
    private static final float[] PRISM_ANGLES = new float[8];

    static {
        for (int i = 0; i < 8; i++) {
            PRISM_ANGLES[i] = i * Mth.TWO_PI / 8.0F;
        }
    }

    private final ModelPart root;
    private final ModelPart bodyPivot;
    private final ModelPart headPivot;
    private final ModelPart torso;
    private final ModelPart leftShoulder;
    private final ModelPart rightShoulder;
    private final ModelPart robeFront;
    private final ModelPart robeBack;
    private final ModelPart robeLeft;
    private final ModelPart robeRight;
    private final ModelPart cape;
    private final ModelPart leftArm;
    private final ModelPart rightArm;
    private final ModelPart staffRoot;
    private final ModelPart staffCore;
    private final ModelPart prismRing;
    private final ModelPart[] prisms = new ModelPart[8];

    public RimecasterLichModel(ModelPart root) {
        this.root = root;
        this.bodyPivot = root.getChild("body_pivot");
        this.headPivot = this.bodyPivot.getChild("head_pivot");
        this.torso = this.bodyPivot.getChild("torso");
        this.leftShoulder = this.bodyPivot.getChild("left_shoulder");
        this.rightShoulder = this.bodyPivot.getChild("right_shoulder");
        this.robeFront = this.bodyPivot.getChild("robe_front");
        this.robeBack = this.bodyPivot.getChild("robe_back");
        this.robeLeft = this.bodyPivot.getChild("robe_left");
        this.robeRight = this.bodyPivot.getChild("robe_right");
        this.cape = this.bodyPivot.getChild("cape");
        this.leftArm = this.bodyPivot.getChild("left_arm");
        this.rightArm = this.bodyPivot.getChild("right_arm");
        this.staffRoot = this.rightArm.getChild("staff_root");
        this.staffCore = this.staffRoot.getChild("staff_core");
        this.prismRing = this.bodyPivot.getChild("prism_ring");
        for (int i = 0; i < 8; i++) {
            this.prisms[i] = this.prismRing.getChild("prism_" + i);
        }
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // 高悬霸气君主基准枢轴
        PartDefinition bodyPivot = root.addOrReplaceChild("body_pivot",
                CubeListBuilder.create(),
                PartPose.offset(0.0F, -4.5F, 0.0F));

        // 1. 宽厚深兜帽 + 虚空双眸内脸 + 五叉高耸极冰锯齿王冠
        PartDefinition headPivot = bodyPivot.addOrReplaceChild("head_pivot",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-5.5F, -11.0F, -5.5F, 11.0F, 11.0F, 11.0F)
                        .texOffs(44, 0).addBox(-4.0F, -9.2F, -4.6F, 8.0F, 8.0F, 8.0F)
                        .texOffs(76, 0).addBox(-3.0F, -9.8F, 5.0F, 6.0F, 6.0F, 7.0F)
                        .texOffs(44, 16).addBox(-5.0F, -12.6F, -5.0F, 10.0F, 3.0F, 10.0F)
                        .texOffs(84, 16).addBox(-1.0F, -19.5F, -5.5F, 2.0F, 8.0F, 2.0F),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        headPivot.addOrReplaceChild("crown_side_l",
                CubeListBuilder.create().texOffs(92, 16).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 2.0F),
                PartPose.offsetAndRotation(3.6F, -11.5F, -3.8F, 0.14F, 0.0F, 0.24F));
        headPivot.addOrReplaceChild("crown_side_r",
                CubeListBuilder.create().texOffs(92, 16).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 2.0F),
                PartPose.offsetAndRotation(-3.6F, -11.5F, -3.8F, 0.14F, 0.0F, -0.24F));
        headPivot.addOrReplaceChild("crown_wing_bl",
                CubeListBuilder.create().texOffs(100, 16).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F),
                PartPose.offsetAndRotation(4.0F, -11.5F, 3.4F, -0.18F, 0.0F, 0.28F));
        headPivot.addOrReplaceChild("crown_wing_br",
                CubeListBuilder.create().texOffs(100, 16).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F),
                PartPose.offsetAndRotation(-4.0F, -11.5F, 3.4F, -0.18F, 0.0F, -0.28F));

        // 2. 三面高耸外翻寒铁大立领（烘托君主上位威严）
        bodyPivot.addOrReplaceChild("high_collar_back",
                CubeListBuilder.create().texOffs(0, 22).addBox(-6.0F, -6.5F, -1.0F, 12.0F, 7.0F, 2.0F),
                PartPose.offsetAndRotation(0.0F, -0.5F, 4.2F, -0.22F, 0.0F, 0.0F));
        bodyPivot.addOrReplaceChild("high_collar_l",
                CubeListBuilder.create().texOffs(104, 0).addBox(-1.0F, -6.5F, -3.0F, 2.0F, 7.0F, 6.0F),
                PartPose.offsetAndRotation(5.6F, -0.5F, 1.2F, -0.14F, 0.0F, 0.26F));
        bodyPivot.addOrReplaceChild("high_collar_r",
                CubeListBuilder.create().texOffs(104, 0).addBox(-1.0F, -6.5F, -3.0F, 2.0F, 7.0F, 6.0F),
                PartPose.offsetAndRotation(-5.6F, -0.5F, 1.2F, -0.14F, 0.0F, -0.26F));

        // 3. 强壮胸甲 + 胸前大型极冰法核 + 寒铁重腰带
        bodyPivot.addOrReplaceChild("torso",
                CubeListBuilder.create()
                        .texOffs(0, 32).addBox(-4.5F, 0.0F, -3.0F, 9.0F, 14.0F, 6.0F)
                        .texOffs(30, 32).addBox(-2.0F, 2.0F, -3.8F, 4.0F, 6.0F, 2.0F)
                        .texOffs(44, 32).addBox(-5.0F, 10.0F, -3.5F, 10.0F, 3.0F, 7.0F),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        // 4. 宽阔双层寒铁护肩 + 长短交错冰川巨棘
        PartDefinition lShoulder = bodyPivot.addOrReplaceChild("left_shoulder",
                CubeListBuilder.create().texOffs(78, 32).addBox(-4.0F, -3.0F, -4.0F, 8.0F, 5.0F, 8.0F),
                PartPose.offsetAndRotation(7.5F, 1.0F, 0.0F, 0.0F, 0.0F, -0.18F));
        lShoulder.addOrReplaceChild("left_shoulder_spike_main",
                CubeListBuilder.create().texOffs(110, 32).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 2.0F),
                PartPose.offsetAndRotation(2.6F, -2.0F, 0.0F, 0.0F, 0.0F, 0.34F));
        lShoulder.addOrReplaceChild("left_shoulder_spike_sub",
                CubeListBuilder.create().texOffs(118, 32).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F),
                PartPose.offsetAndRotation(0.4F, -2.4F, 1.6F, -0.26F, 0.0F, 0.16F));

        PartDefinition rShoulder = bodyPivot.addOrReplaceChild("right_shoulder",
                CubeListBuilder.create().texOffs(78, 32).addBox(-4.0F, -3.0F, -4.0F, 8.0F, 5.0F, 8.0F),
                PartPose.offsetAndRotation(-7.5F, 1.0F, 0.0F, 0.0F, 0.0F, 0.18F));
        rShoulder.addOrReplaceChild("right_shoulder_spike_main",
                CubeListBuilder.create().texOffs(110, 32).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 2.0F),
                PartPose.offsetAndRotation(-2.6F, -2.0F, 0.0F, 0.0F, 0.0F, -0.34F));
        rShoulder.addOrReplaceChild("right_shoulder_spike_sub",
                CubeListBuilder.create().texOffs(118, 32).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F),
                PartPose.offsetAndRotation(-0.4F, -2.4F, 1.6F, -0.26F, 0.0F, -0.16F));

        // 5. 大外扩冰裂长袍下摆 + 宽长裂尾君主披风
        bodyPivot.addOrReplaceChild("robe_front",
                CubeListBuilder.create().texOffs(0, 52).addBox(-5.5F, 0.0F, -0.5F, 11.0F, 15.0F, 1.0F),
                PartPose.offset(0.0F, 12.2F, -3.1F));
        bodyPivot.addOrReplaceChild("robe_back",
                CubeListBuilder.create().texOffs(0, 52).addBox(-5.5F, 0.0F, -0.5F, 11.0F, 15.0F, 1.0F),
                PartPose.offset(0.0F, 12.2F, 3.1F));
        bodyPivot.addOrReplaceChild("robe_left",
                CubeListBuilder.create().texOffs(24, 52).addBox(-0.5F, 0.0F, -3.5F, 1.0F, 15.0F, 7.0F),
                PartPose.offset(5.1F, 12.2F, 0.0F));
        bodyPivot.addOrReplaceChild("robe_right",
                CubeListBuilder.create().texOffs(24, 52).addBox(-0.5F, 0.0F, -3.5F, 1.0F, 15.0F, 7.0F),
                PartPose.offset(-5.1F, 12.2F, 0.0F));

        bodyPivot.addOrReplaceChild("cape",
                CubeListBuilder.create().texOffs(42, 52).addBox(-7.0F, 0.0F, 0.0F, 14.0F, 23.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 0.8F, 3.6F, 0.16F, 0.0F, 0.0F));

        // 6. 双臂宽大法师垂袖 + 同源新版深渊寒铁大法杖
        bodyPivot.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(74, 52).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                        .texOffs(90, 52).addBox(-3.0F, 3.0F, -3.0F, 6.0F, 10.0F, 6.0F),
                PartPose.offset(7.4F, 1.4F, 0.0F));

        PartDefinition rightArm = bodyPivot.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(74, 52).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F)
                        .texOffs(90, 52).addBox(-3.0F, 3.0F, -3.0F, 6.0F, 10.0F, 6.0F),
                PartPose.offset(-7.4F, 1.4F, 0.0F));

        PartDefinition staffRoot = rightArm.addOrReplaceChild("staff_root",
                CubeListBuilder.create()
                        .texOffs(0, 76).addBox(-1.0F, -18.0F, -1.0F, 2.0F, 30.0F, 2.0F, new CubeDeformation(-0.25F))
                        .texOffs(8, 76).addBox(-2.5F, -20.5F, -2.5F, 5.0F, 3.0F, 5.0F)
                        .texOffs(50, 76).addBox(-1.0F, 11.5F, -1.0F, 2.0F, 5.0F, 2.0F),
                PartPose.offsetAndRotation(0.0F, 10.5F, -1.4F, 1.38F, 0.0F, 0.0F));

        staffRoot.addOrReplaceChild("staff_prong_l",
                CubeListBuilder.create().texOffs(28, 76).addBox(-0.5F, -5.5F, -0.5F, 1.0F, 6.0F, 1.0F),
                PartPose.offsetAndRotation(2.2F, -19.8F, 0.0F, 0.0F, 0.0F, 0.26F));
        staffRoot.addOrReplaceChild("staff_prong_r",
                CubeListBuilder.create().texOffs(28, 76).addBox(-0.5F, -5.5F, -0.5F, 1.0F, 6.0F, 1.0F),
                PartPose.offsetAndRotation(-2.2F, -19.8F, 0.0F, 0.0F, 0.0F, -0.26F));
        staffRoot.addOrReplaceChild("staff_prong_f",
                CubeListBuilder.create().texOffs(28, 76).addBox(-0.5F, -5.5F, -0.5F, 1.0F, 6.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, -19.8F, 2.2F, -0.26F, 0.0F, 0.0F));
        staffRoot.addOrReplaceChild("staff_prong_b",
                CubeListBuilder.create().texOffs(28, 76).addBox(-0.5F, -5.5F, -0.5F, 1.0F, 6.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, -19.8F, -2.2F, 0.26F, 0.0F, 0.0F));
        staffRoot.addOrReplaceChild("staff_core",
                CubeListBuilder.create().texOffs(34, 76).addBox(-2.0F, -3.5F, -2.0F, 4.0F, 7.0F, 4.0F),
                PartPose.offset(0.0F, -23.5F, 0.0F));

        // 7. 背后悬浮公转的 8 枚长短交错极冰锋刃环
        PartDefinition prismRing = bodyPivot.addOrReplaceChild("prism_ring",
                CubeListBuilder.create(),
                PartPose.offset(0.0F, 5.0F, 8.2F));
        for (int i = 0; i < 8; i++) {
            float ang = i * Mth.TWO_PI / 8.0F;
            float px = Mth.sin(ang) * 13.5F;
            float py = -Mth.cos(ang) * 13.5F;
            if (i % 2 == 0) {
                prismRing.addOrReplaceChild("prism_" + i,
                        CubeListBuilder.create().texOffs(62, 76).addBox(-1.5F, -6.0F, -1.0F, 3.0F, 12.0F, 2.0F),
                        PartPose.offsetAndRotation(px, py, 0.0F, 0.0F, 0.0F, ang));
            } else {
                prismRing.addOrReplaceChild("prism_" + i,
                        CubeListBuilder.create().texOffs(74, 76).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 8.0F, 2.0F),
                        PartPose.offsetAndRotation(px, py, 0.0F, 0.0F, 0.0F, ang));
            }
        }

        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public ModelPart root() {
        return this.root;
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        this.root().getAllParts().forEach(ModelPart::resetPose);

        FrostEliteFX.LichClientState st = FrostEliteFX.getState(entity.getId());
        boolean p2 = st != null && st.phase2;

        // 1. 鲜活大法师悬浮呼吸与御风前倾（二阶段全程略高悬浮）
        float breath = Mth.sin(ageInTicks * 0.085F);
        float hover = breath * 2.8F;
        float baseY = p2 ? -9.2F : -5.6F;
        float moveTilt = Math.min(0.28F, limbSwingAmount * 0.42F);

        this.bodyPivot.y = baseY + hover;
        this.bodyPivot.xRot = moveTilt;
        this.bodyPivot.zRot = Mth.sin(ageInTicks * 0.055F) * 0.045F;
        this.bodyPivot.yRot = Mth.sin(ageInTicks * 0.045F) * 0.05F;

        this.headPivot.yRot = Mth.clamp(netHeadYaw, -38.0F, 38.0F) * Mth.DEG_TO_RAD * 0.62F;
        this.headPivot.xRot = Mth.clamp(headPitch, -28.0F, 28.0F) * Mth.DEG_TO_RAD * 0.50F - moveTilt * 0.42F;

        // 2. 双肩随呼吸开合微抬 + 大外扩长袍与宽披风御风猎猎飞扬
        this.leftShoulder.zRot = -0.18F - breath * 0.06F;
        this.rightShoulder.zRot = 0.18F + breath * 0.06F;
        this.leftShoulder.y = 1.0F - breath * 0.35F;
        this.rightShoulder.y = 1.0F - breath * 0.35F;

        float wind = 0.20F + 0.10F * Mth.sin(ageInTicks * 0.15F);
        float moveSweep = Math.min(0.45F, limbSwingAmount * 0.52F);
        this.cape.xRot = wind + moveSweep;
        this.robeBack.xRot = wind * 0.95F + moveSweep * 0.90F;
        this.robeFront.xRot = -0.12F - 0.06F * Mth.sin(ageInTicks * 0.11F) + moveSweep * 0.38F;
        this.robeLeft.zRot = -0.16F - 0.06F * Mth.cos(ageInTicks * 0.12F);
        this.robeRight.zRot = 0.16F + 0.06F * Mth.cos(ageInTicks * 0.12F);

        // 3. 背后 8 枚背刃径向呼吸伸缩与波浪倾摆 + 杖芯自转（二阶段常驻展开）
        float ringRadius = (p2 ? 17.2F : BASE_PRISM_RADIUS) + breath * (p2 ? 1.4F : 1.1F);
        this.setPrismsRing(ringRadius, p2 ? 0.24F : 0.0F, p2 ? 0.22F : 0.16F, ageInTicks, p2 ? 0.075F : 0.032F);
        this.staffCore.yRot = ageInTicks * (p2 ? 0.12F : 0.08F);

        // 4. 默认大法师冷酷握杖 + 左手虚托寒气仪态
        this.rightArm.xRot = -0.45F + Mth.sin(ageInTicks * 0.075F) * 0.12F;
        this.rightArm.zRot = 0.12F + Mth.cos(ageInTicks * 0.06F) * 0.06F;
        this.staffRoot.xRot = 1.38F + Mth.cos(ageInTicks * 0.075F) * 0.10F;
        this.staffRoot.zRot = Mth.sin(ageInTicks * 0.06F) * 0.08F;

        this.leftArm.xRot = -0.38F - Mth.sin(ageInTicks * 0.08F) * 0.14F;
        this.leftArm.zRot = -0.18F - Mth.cos(ageInTicks * 0.07F) * 0.08F;

        int actionId = st != null ? st.actionId : FrostEliteVisuals.ACTION_NONE;
        if (st != null && actionId != FrostEliteVisuals.ACTION_NONE) {
            float p = Mth.clamp(st.actionTick / (float) Math.max(1, st.actionDuration), 0.0F, 1.0F);
            switch (actionId) {
                case FrostEliteVisuals.ACTION_INTRO -> {
                    // 破冰浮空降临：低垂蓄势 → easeOutCubic 极速拔升仰首大张展杖 → 威严回落
                    if (p < 0.30F) {
                        float t = easeInOutSine(p / 0.30F);
                        this.bodyPivot.y = -2.2F - t * 1.0F;
                        this.bodyPivot.xRot = 0.25F * t;
                        this.headPivot.xRot = 0.42F * t;
                        this.rightArm.xRot = Mth.lerp(t, -0.45F, -0.85F);
                        this.rightArm.zRot = -0.30F * t;
                        this.leftArm.xRot = Mth.lerp(t, -0.38F, -0.95F);
                        this.leftArm.zRot = 0.32F * t;
                        this.setPrismsRing(10.8F, -0.25F, 0.08F, ageInTicks, 0.03F);
                    } else if (p < 0.75F) {
                        float t = easeOutCubic((p - 0.30F) / 0.45F);
                        this.bodyPivot.y = -3.2F - t * 6.8F;
                        this.bodyPivot.xRot = Mth.lerp(t, 0.25F, -0.18F);
                        this.headPivot.xRot = Mth.lerp(t, 0.42F, -0.28F);
                        this.rightArm.xRot = Mth.lerp(t, -0.85F, -1.95F);
                        this.rightArm.zRot = Mth.lerp(t, -0.30F, 0.65F);
                        this.staffRoot.xRot = Mth.lerp(t, 1.38F, 0.72F);
                        this.leftArm.xRot = Mth.lerp(t, -0.95F, -1.85F);
                        this.leftArm.zRot = Mth.lerp(t, 0.32F, -0.78F);
                        this.leftShoulder.zRot = -0.34F * t;
                        this.rightShoulder.zRot = 0.34F * t;
                        this.setPrismsRing(Mth.lerp(t, 10.8F, 18.2F), 0.35F * t, 0.28F, ageInTicks, 0.14F);
                    } else {
                        float t = easeInOutSine((p - 0.75F) / 0.25F);
                        this.bodyPivot.y = Mth.lerp(t, -10.0F, baseY + hover);
                        this.bodyPivot.xRot = Mth.lerp(t, -0.18F, 0.0F);
                        this.headPivot.xRot = Mth.lerp(t, -0.28F, 0.0F);
                        this.rightArm.xRot = Mth.lerp(t, -1.95F, -0.45F);
                        this.rightArm.zRot = Mth.lerp(t, 0.65F, 0.12F);
                        this.staffRoot.xRot = Mth.lerp(t, 0.72F, 1.38F);
                        this.leftArm.xRot = Mth.lerp(t, -1.85F, -0.38F);
                        this.leftArm.zRot = Mth.lerp(t, -0.78F, -0.18F);
                        this.setPrismsRing(Mth.lerp(t, 18.2F, ringRadius), 0.35F * (1.0F - t), 0.18F, ageInTicks, 0.09F);
                    }
                }
                case FrostEliteVisuals.ACTION_CAST_ICICLE -> {
                    // 天降冰锥：仰天高举法杖指苍穹 → 轰然前劈下挥 → 收势
                    if (p < 0.42F) {
                        float t = easeOutCubic(p / 0.42F);
                        this.bodyPivot.y = baseY + hover - t * 2.4F;
                        this.bodyPivot.xRot = -0.20F * t;
                        this.headPivot.xRot = -0.36F * t;
                        this.rightArm.xRot = Mth.lerp(t, -0.45F, -2.65F);
                        this.rightArm.zRot = Mth.lerp(t, 0.12F, -0.18F);
                        this.staffRoot.xRot = Mth.lerp(t, 1.38F, 0.55F);
                        this.leftArm.xRot = Mth.lerp(t, -0.38F, -1.25F);
                        this.leftArm.zRot = Mth.lerp(t, -0.18F, -0.48F);
                        this.setPrismsRing(ringRadius + 2.2F * t, -0.25F * t, 0.20F, ageInTicks, 0.09F);
                    } else if (p < 0.68F) {
                        float t = easeOutCubic((p - 0.42F) / 0.26F);
                        this.bodyPivot.y = baseY + hover - 2.4F * (1.0F - t);
                        this.bodyPivot.xRot = Mth.lerp(t, -0.20F, 0.24F);
                        this.headPivot.xRot = Mth.lerp(t, -0.36F, 0.08F);
                        this.rightArm.xRot = Mth.lerp(t, -2.65F, -0.55F);
                        this.rightArm.zRot = Mth.lerp(t, -0.18F, 0.22F);
                        this.staffRoot.xRot = Mth.lerp(t, 0.55F, 1.75F);
                        this.leftArm.xRot = Mth.lerp(t, -1.25F, -0.75F);
                        this.setPrismsRing(ringRadius + 3.0F, 0.35F * t, 0.26F, ageInTicks, 0.13F);
                    } else {
                        float t = easeInOutSine((p - 0.68F) / 0.32F);
                        this.bodyPivot.xRot = 0.24F * (1.0F - t);
                        this.rightArm.xRot = Mth.lerp(t, -0.55F, -0.45F);
                        this.staffRoot.xRot = Mth.lerp(t, 1.75F, 1.38F);
                        this.leftArm.xRot = Mth.lerp(t, -0.75F, -0.38F);
                        this.setPrismsRing(ringRadius + 3.0F * (1.0F - t), 0.35F * (1.0F - t), 0.16F, ageInTicks, 0.07F);
                    }
                }
                case FrostEliteVisuals.ACTION_CAST_FROST_ORB -> {
                    // 极寒霜球：扭身右转左臂回拉蓄球 → 躯干猛甩向左掌全力前推甩球 → 回正
                    if (p < 0.38F) {
                        float t = easeOutCubic(p / 0.38F);
                        this.bodyPivot.yRot = 0.35F * t;
                        this.bodyPivot.zRot = -0.10F * t;
                        this.leftArm.xRot = Mth.lerp(t, -0.38F, -0.85F);
                        this.leftArm.yRot = 0.45F * t;
                        this.leftArm.zRot = Mth.lerp(t, -0.18F, -0.55F);
                        this.rightArm.xRot = Mth.lerp(t, -0.45F, -0.95F);
                        this.rightArm.zRot = 0.35F * t;
                        this.setPrismsRing(ringRadius - 0.8F * t, -0.15F, 0.16F, ageInTicks, 0.08F);
                    } else if (p < 0.72F) {
                        float t = easeOutCubic((p - 0.38F) / 0.34F);
                        this.bodyPivot.yRot = Mth.lerp(t, 0.35F, -0.42F);
                        this.bodyPivot.xRot = 0.16F * t;
                        this.headPivot.yRot += 0.24F * t;
                        this.leftArm.xRot = Mth.lerp(t, -0.85F, -1.68F);
                        this.leftArm.yRot = Mth.lerp(t, 0.45F, -0.22F);
                        this.leftArm.zRot = Mth.lerp(t, -0.55F, 0.08F);
                        this.rightArm.xRot = -0.70F;
                        this.staffRoot.xRot = 1.55F;
                        this.setPrismsRing(ringRadius + 2.4F * t, 0.28F * t, 0.25F, ageInTicks, 0.14F);
                    } else {
                        float t = easeInOutSine((p - 0.72F) / 0.28F);
                        this.bodyPivot.yRot = -0.42F * (1.0F - t);
                        this.bodyPivot.xRot = 0.16F * (1.0F - t);
                        this.leftArm.xRot = Mth.lerp(t, -1.68F, -0.38F);
                        this.leftArm.zRot = Mth.lerp(t, 0.08F, -0.18F);
                        this.rightArm.xRot = Mth.lerp(t, -0.70F, -0.45F);
                        this.staffRoot.xRot = Mth.lerp(t, 1.55F, 1.38F);
                        this.setPrismsRing(ringRadius + 2.4F * (1.0F - t), 0.28F * (1.0F - t), 0.16F, ageInTicks, 0.06F);
                    }
                }
                case FrostEliteVisuals.ACTION_CAST_GLACIER_SPIKE -> {
                    // 追踪冰刺：拔高仰身竖擎法杖 → 身形下压竖杖猛力贯地（背刃前指）→ 抽杖回位
                    if (p < 0.40F) {
                        float t = easeOutCubic(p / 0.40F);
                        this.bodyPivot.y = baseY + hover - 3.2F * t;
                        this.bodyPivot.xRot = -0.22F * t;
                        this.headPivot.xRot = -0.25F * t;
                        this.rightArm.xRot = Mth.lerp(t, -0.45F, -2.35F);
                        this.staffRoot.xRot = Mth.lerp(t, 1.38F, 0.90F);
                        this.leftArm.xRot = Mth.lerp(t, -0.38F, -1.55F);
                        this.leftArm.zRot = -0.35F * t;
                        this.setPrismsRing(ringRadius + 1.8F * t, -0.35F * t, 0.18F, ageInTicks, 0.09F);
                    } else if (p < 0.66F) {
                        float t = easeOutCubic((p - 0.40F) / 0.26F);
                        this.bodyPivot.y = baseY + hover - 3.2F * (1.0F - t) + 2.2F * t;
                        this.bodyPivot.xRot = Mth.lerp(t, -0.22F, 0.26F);
                        this.headPivot.xRot = Mth.lerp(t, -0.25F, 0.14F);
                        this.rightArm.xRot = Mth.lerp(t, -2.35F, -0.35F);
                        this.staffRoot.xRot = Mth.lerp(t, 0.90F, 1.88F);
                        this.leftArm.xRot = Mth.lerp(t, -1.55F, -1.05F);
                        this.setPrismsRing(ringRadius + 2.8F, 0.45F * t, 0.26F, ageInTicks, 0.13F);
                    } else {
                        float t = easeInOutSine((p - 0.66F) / 0.34F);
                        this.bodyPivot.y = baseY + hover + 2.2F * (1.0F - t);
                        this.bodyPivot.xRot = 0.26F * (1.0F - t);
                        this.rightArm.xRot = Mth.lerp(t, -0.35F, -0.45F);
                        this.staffRoot.xRot = Mth.lerp(t, 1.88F, 1.38F);
                        this.leftArm.xRot = Mth.lerp(t, -1.05F, -0.38F);
                        this.setPrismsRing(ringRadius + 2.8F * (1.0F - t), 0.45F * (1.0F - t), 0.16F, ageInTicks, 0.06F);
                    }
                }
                case FrostEliteVisuals.ACTION_CAST_ICE_WALL -> {
                    // 远距冰墙：双臂胸前交叉蓄障 → 120° 宏大横展拉墙（身形拔高昂首、背刃大张）→ 收回
                    if (p < 0.38F) {
                        float t = easeOutCubic(p / 0.38F);
                        this.bodyPivot.xRot = 0.16F * t;
                        this.headPivot.xRot = 0.14F * t;
                        this.rightArm.xRot = Mth.lerp(t, -0.45F, -1.15F);
                        this.rightArm.zRot = Mth.lerp(t, 0.12F, -0.55F);
                        this.leftArm.xRot = Mth.lerp(t, -0.38F, -1.15F);
                        this.leftArm.zRot = Mth.lerp(t, -0.18F, 0.55F);
                        this.setPrismsRing(ringRadius - 1.8F * t, 0.0F, 0.10F, ageInTicks, 0.05F);
                    } else if (p < 0.72F) {
                        float t = easeOutCubic((p - 0.38F) / 0.34F);
                        this.bodyPivot.y = baseY + hover - 2.6F * t;
                        this.bodyPivot.xRot = Mth.lerp(t, 0.16F, -0.16F);
                        this.headPivot.xRot = Mth.lerp(t, 0.14F, -0.22F);
                        this.rightArm.xRot = -1.28F;
                        this.rightArm.zRot = Mth.lerp(t, -0.55F, 1.25F);
                        this.staffRoot.xRot = 0.85F;
                        this.leftArm.xRot = -1.28F;
                        this.leftArm.zRot = Mth.lerp(t, 0.55F, -1.25F);
                        this.leftShoulder.zRot = -0.38F * t;
                        this.rightShoulder.zRot = 0.38F * t;
                        this.setPrismsRing(ringRadius + 4.2F * t, 0.22F * t, 0.30F, ageInTicks, 0.14F);
                    } else {
                        float t = easeInOutSine((p - 0.72F) / 0.28F);
                        this.bodyPivot.y = baseY + hover - 2.6F * (1.0F - t);
                        this.bodyPivot.xRot = -0.16F * (1.0F - t);
                        this.rightArm.xRot = Mth.lerp(t, -1.28F, -0.45F);
                        this.rightArm.zRot = Mth.lerp(t, 1.25F, 0.12F);
                        this.staffRoot.xRot = Mth.lerp(t, 0.85F, 1.38F);
                        this.leftArm.xRot = Mth.lerp(t, -1.28F, -0.38F);
                        this.leftArm.zRot = Mth.lerp(t, -1.25F, -0.18F);
                        this.setPrismsRing(ringRadius + 4.2F * (1.0F - t), 0.22F * (1.0F - t), 0.16F, ageInTicks, 0.06F);
                    }
                }
                case FrostEliteVisuals.ACTION_CAST_SUMMON -> {
                    // 暴雪唤灵：右手举杖两周旋杖 + 左掌平伸画阵 + 8 刃交替起伏疾旋
                    float env = Mth.sin(p * Mth.PI);
                    this.bodyPivot.y = baseY + hover - 2.2F * env;
                    this.headPivot.xRot = -0.20F * env;
                    this.rightArm.xRot = -1.55F * env - 0.45F * (1.0F - env);
                    this.rightArm.zRot = 0.32F * env;
                    this.staffRoot.xRot = Mth.lerp(env, 1.38F, 0.65F);
                    this.staffRoot.yRot = p * Mth.TWO_PI * 2.0F;
                    this.leftArm.xRot = -1.15F * env - 0.38F * (1.0F - env);
                    this.leftArm.zRot = -0.58F * env;
                    this.leftArm.yRot = -0.30F * env;
                    this.setPrismsRing(ringRadius + 2.8F * env, 0.15F, 0.35F, ageInTicks, 0.16F);
                }
                case FrostEliteVisuals.ACTION_SHIELD_STAGGER -> {
                    // 破盾大硬直易伤期：下坠 6px + 41° 弓背低头 + 双肩垮塌 + 脱力垂杖 + 8 刃失重下垂剧颤
                    float stagger = p < 0.18F ? easeOutCubic(p / 0.18F)
                            : (p > 0.75F ? 1.0F - easeInOutSine((p - 0.75F) / 0.25F) : 1.0F);
                    float tremor = Mth.sin(ageInTicks * 2.1F) * 0.08F * stagger;
                    this.bodyPivot.y = baseY + 6.0F * stagger + hover * 0.35F;
                    this.bodyPivot.xRot = 0.72F * stagger;
                    this.bodyPivot.zRot = tremor;
                    this.headPivot.xRot = 0.62F * stagger;
                    this.leftShoulder.zRot = 0.14F * stagger;
                    this.rightShoulder.zRot = -0.14F * stagger;
                    this.rightArm.xRot = Mth.lerp(stagger, -0.45F, 0.45F);
                    this.rightArm.zRot = 0.28F * stagger;
                    this.staffRoot.xRot = Mth.lerp(stagger, 1.38F, 1.95F);
                    this.leftArm.xRot = Mth.lerp(stagger, -0.38F, 0.32F);
                    this.leftArm.zRot = -0.32F * stagger;
                    this.prismRing.zRot = tremor * 0.7F;
                    for (int i = 0; i < 8; i++) {
                        float ang = PRISM_ANGLES[i];
                        float r = 12.2F;
                        this.prisms[i].x = Mth.sin(ang) * r;
                        this.prisms[i].y = -Mth.cos(ang) * r + 2.2F * stagger;
                        this.prisms[i].xRot = 0.48F * stagger + tremor * ((i % 2 == 0) ? 1.0F : -1.0F);
                    }
                }
                case FrostEliteVisuals.ACTION_PHASE2_ASCEND -> {
                    // 二阶段飞升展环觉醒：缓缓浮升竖杖收环聚能 → 拔升仰首张臂花瓣展环 → 落定高悬常驻态
                    if (p < 0.42F) {
                        float t = easeInOutSine(p / 0.42F);
                        this.bodyPivot.y = Mth.lerp(t, -5.6F + hover, -11.5F);
                        this.bodyPivot.xRot = 0.14F * t;
                        this.headPivot.xRot = 0.24F * t;
                        this.rightArm.xRot = Mth.lerp(t, -0.45F, -1.25F);
                        this.rightArm.zRot = Mth.lerp(t, 0.12F, -0.25F);
                        this.staffRoot.xRot = Mth.lerp(t, 1.38F, 0.45F);
                        this.leftArm.xRot = Mth.lerp(t, -0.38F, -1.18F);
                        this.leftArm.zRot = Mth.lerp(t, -0.18F, 0.28F);
                        this.setPrismsRing(Mth.lerp(t, BASE_PRISM_RADIUS, 10.2F), -0.18F * t, 0.12F, ageInTicks, 0.09F);
                    } else if (p < 0.78F) {
                        float t = easeOutCubic((p - 0.42F) / 0.36F);
                        this.bodyPivot.y = Mth.lerp(t, -11.5F, -16.5F);
                        this.bodyPivot.xRot = Mth.lerp(t, 0.14F, -0.22F);
                        this.headPivot.xRot = Mth.lerp(t, 0.24F, -0.46F);
                        this.rightArm.xRot = Mth.lerp(t, -1.25F, -2.15F);
                        this.rightArm.zRot = Mth.lerp(t, -0.25F, 0.85F);
                        this.staffRoot.xRot = Mth.lerp(t, 0.45F, 0.62F);
                        this.leftArm.xRot = Mth.lerp(t, -1.18F, -2.05F);
                        this.leftArm.zRot = Mth.lerp(t, 0.28F, -0.92F);
                        this.leftShoulder.zRot = -0.44F * t;
                        this.rightShoulder.zRot = 0.44F * t;
                        this.setPrismsRing(Mth.lerp(t, 10.2F, 22.8F), 0.55F * t, 0.30F, ageInTicks, 0.18F);
                    } else {
                        float t = easeInOutSine((p - 0.78F) / 0.22F);
                        this.bodyPivot.y = Mth.lerp(t, -16.5F, -9.2F + hover);
                        this.bodyPivot.xRot = -0.22F * (1.0F - t);
                        this.headPivot.xRot = -0.46F * (1.0F - t);
                        this.rightArm.xRot = Mth.lerp(t, -2.15F, -0.45F);
                        this.rightArm.zRot = Mth.lerp(t, 0.85F, 0.12F);
                        this.staffRoot.xRot = Mth.lerp(t, 0.62F, 1.38F);
                        this.leftArm.xRot = Mth.lerp(t, -2.05F, -0.38F);
                        this.leftArm.zRot = Mth.lerp(t, -0.92F, -0.18F);
                        this.leftShoulder.zRot = Mth.lerp(t, -0.44F, -0.18F);
                        this.rightShoulder.zRot = Mth.lerp(t, 0.44F, 0.18F);
                        this.setPrismsRing(Mth.lerp(t, 22.8F, 17.2F), Mth.lerp(t, 0.55F, 0.24F), 0.22F, ageInTicks, 0.085F);
                    }
                }
                case FrostEliteVisuals.ACTION_STAFF_SHOVE -> {
                    // 近身法杖肘击/横扫：向右拧腰蓄力 → 猛力左旋横扫顶撞（背刃外弹）→ 回正
                    if (p < 0.30F) {
                        float t = easeOutCubic(p / 0.30F);
                        this.bodyPivot.yRot = 0.52F * t;
                        this.bodyPivot.zRot = -0.10F * t;
                        this.rightArm.xRot = Mth.lerp(t, -0.45F, -0.95F);
                        this.rightArm.zRot = Mth.lerp(t, 0.12F, 0.55F);
                        this.staffRoot.xRot = Mth.lerp(t, 1.38F, 1.25F);
                        this.leftArm.xRot = Mth.lerp(t, -0.38F, -0.75F);
                    } else if (p < 0.65F) {
                        float t = easeOutCubic((p - 0.30F) / 0.35F);
                        this.bodyPivot.yRot = Mth.lerp(t, 0.52F, -0.68F);
                        this.bodyPivot.xRot = 0.24F * t;
                        this.headPivot.yRot += 0.35F * t;
                        this.rightArm.xRot = Mth.lerp(t, -0.95F, -1.25F);
                        this.rightArm.zRot = Mth.lerp(t, 0.55F, -0.75F);
                        this.staffRoot.xRot = Mth.lerp(t, 1.25F, 1.68F);
                        this.staffRoot.zRot = -0.85F * t;
                        this.leftArm.xRot = -0.90F;
                        this.leftArm.zRot = -0.52F * t;
                        this.setPrismsRing(ringRadius + 3.2F * Mth.sin(t * Mth.PI), 0.28F, 0.22F, ageInTicks, 0.14F);
                    } else {
                        float t = easeInOutSine((p - 0.65F) / 0.35F);
                        this.bodyPivot.yRot = -0.68F * (1.0F - t);
                        this.bodyPivot.xRot = 0.24F * (1.0F - t);
                        this.rightArm.xRot = Mth.lerp(t, -1.25F, -0.45F);
                        this.rightArm.zRot = Mth.lerp(t, -0.75F, 0.12F);
                        this.staffRoot.xRot = Mth.lerp(t, 1.68F, 1.38F);
                        this.staffRoot.zRot = -0.85F * (1.0F - t);
                        this.leftArm.xRot = Mth.lerp(t, -0.90F, -0.38F);
                        this.leftArm.zRot = Mth.lerp(t, -0.52F, -0.18F);
                    }
                }
                case FrostEliteVisuals.ACTION_DYING -> {
                    // 10秒临别冰雨绝唱：前 15% 极速拔升展环 → 中段 70% 高空吟唱持续挥杖降冰雨 → 末段 15% 过载狂震崩解
                    float rise = easeOutCubic(Mth.clamp(p / 0.15F, 0.0F, 1.0F));
                    float shakeAmp = Mth.clamp((p - 0.85F) / 0.15F, 0.0F, 1.0F);
                    float floatPulse = (p >= 0.15F && p < 0.85F) ? Mth.sin(ageInTicks * 0.45F) * 1.4F : 0.0F;
                    float castWave = (p >= 0.15F && p < 0.85F) ? Mth.sin(ageInTicks * 0.55F) : 0.0F;
                    float tremorX = Mth.sin(ageInTicks * 2.8F) * 0.14F * shakeAmp;
                    float tremorZ = Mth.cos(ageInTicks * 3.3F) * 0.12F * shakeAmp;

                    this.bodyPivot.y = baseY - 12.0F * rise + floatPulse;
                    this.bodyPivot.x = tremorX * 6.5F;
                    this.bodyPivot.xRot = -0.18F * rise + castWave * 0.08F;
                    this.bodyPivot.zRot = tremorZ;
                    this.headPivot.xRot = -0.58F * rise + castWave * 0.12F;
                    this.rightArm.xRot = -2.25F * rise + castWave * 0.38F;
                    this.rightArm.zRot = 0.88F * rise;
                    this.staffRoot.xRot = Mth.lerp(rise, 1.38F, 0.55F);
                    this.staffRoot.yRot = (p >= 0.15F && p < 0.85F) ? ageInTicks * 0.32F : 0.0F;
                    this.leftArm.xRot = -2.25F * rise - castWave * 0.34F;
                    this.leftArm.zRot = -0.88F * rise;
                    this.leftShoulder.zRot = -0.45F * rise;
                    this.rightShoulder.zRot = 0.45F * rise;

                    float expandR = p < 0.85F
                            ? Mth.lerp(rise, ringRadius, 20.5F) + 2.4F * Mth.sin(ageInTicks * 0.35F) * rise
                            : Mth.lerp((p - 0.85F) / 0.15F, 20.5F, 26.5F);
                    this.prismRing.zRot = ageInTicks * (p < 0.85F ? 0.18F : (0.22F + shakeAmp * 0.25F));
                    for (int i = 0; i < 8; i++) {
                        float ang = PRISM_ANGLES[i];
                        this.prisms[i].x = Mth.sin(ang) * expandR;
                        this.prisms[i].y = -Mth.cos(ang) * expandR;
                        this.prisms[i].xRot = 0.45F * rise + Mth.sin(ageInTicks * 0.45F + i) * (0.25F + 0.35F * shakeAmp);
                    }
                }
                default -> {
                }
            }
        }

        // 5. 实时受击与冰盾弹反叠加反馈（死亡、破盾硬直与飞升无敌期不叠加）
        if (actionId != FrostEliteVisuals.ACTION_DYING
                && actionId != FrostEliteVisuals.ACTION_SHIELD_STAGGER
                && actionId != FrostEliteVisuals.ACTION_PHASE2_ASCEND) {
            if (entity.hurtTime > 0) {
                float hurtP = Mth.sin(Mth.clamp(entity.hurtTime / 10.0F, 0.0F, 1.0F) * Mth.PI);
                float snapSign = (entity.tickCount % 2 == 0) ? 1.0F : -1.0F;
                this.bodyPivot.xRot -= 0.28F * hurtP;
                this.headPivot.xRot -= 0.32F * hurtP;
                this.headPivot.yRot += 0.26F * hurtP * snapSign;
                this.leftShoulder.zRot -= 0.14F * hurtP;
                this.rightShoulder.zRot += 0.14F * hurtP;
            }
            if (st != null && st.lastShieldHitTicks > 0) {
                float defP = st.lastShieldHitTicks / 10.0F;
                float kick = Mth.sin(defP * Mth.PI);
                this.rightArm.zRot += 0.24F * kick;
                this.staffRoot.xRot -= 0.18F * kick;
                for (int i = 0; i < 8; i++) {
                    float ang = PRISM_ANGLES[i];
                    float curR = Mth.sqrt(this.prisms[i].x * this.prisms[i].x + this.prisms[i].y * this.prisms[i].y);
                    float nextR = curR + 3.2F * kick;
                    this.prisms[i].x = Mth.sin(ang) * nextR;
                    this.prisms[i].y = -Mth.cos(ang) * nextR;
                }
            }
        }
    }

    private void setPrismsRing(float radius, float tiltX, float waveAmp, float ageInTicks, float spinSpeed) {
        this.prismRing.zRot = ageInTicks * spinSpeed;
        for (int i = 0; i < 8; i++) {
            float ang = PRISM_ANGLES[i];
            this.prisms[i].x = Mth.sin(ang) * radius;
            this.prisms[i].y = -Mth.cos(ang) * radius;
            this.prisms[i].xRot = tiltX + Mth.sin(ageInTicks * 0.16F + i * 0.85F) * waveAmp;
        }
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - inv * inv * inv;
    }

    private static float easeInOutSine(float t) {
        return 0.5F - 0.5F * Mth.cos(Mth.clamp(t, 0.0F, 1.0F) * Mth.PI);
    }
}
