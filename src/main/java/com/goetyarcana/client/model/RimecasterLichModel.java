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
 * 「凛冬霜巫（Rimecaster Lich）」原生 3D 分层骨骼模型（128x128）。
 * <p>全遮面宽大寒铁法师兜帽 + 冷冽幽青细眼眸 + 六棱冰晶王冠 + 垂袖寒铁法杖 + 背后 6 枚公转棱晶冰刃；
 * 严格遵循冷酷、克制、无情的冰霜大法师仪态。</p>
 */
public class RimecasterLichModel<T extends Mob> extends HierarchicalModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation("goetyarcana", "rimecaster_lich"), "main");

    private final ModelPart root;
    private final ModelPart bodyPivot;
    private final ModelPart headPivot;
    private final ModelPart torso;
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
    private final ModelPart[] prisms = new ModelPart[6];

    public RimecasterLichModel(ModelPart root) {
        this.root = root;
        this.bodyPivot = root.getChild("body_pivot");
        this.headPivot = this.bodyPivot.getChild("head_pivot");
        this.torso = this.bodyPivot.getChild("torso");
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
        for (int i = 0; i < 6; i++) {
            this.prisms[i] = this.prismRing.getChild("prism_" + i);
        }
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // 悬浮高挑体态，整体基准在地面上方约 4px
        PartDefinition bodyPivot = root.addOrReplaceChild("body_pivot",
                CubeListBuilder.create(),
                PartPose.offset(0.0F, -2.0F, 0.0F));

        // 1. 全遮面兜帽头部与冰晶王冠
        PartDefinition headPivot = bodyPivot.addOrReplaceChild("head_pivot",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-5.0F, -10.0F, -5.0F, 10.0F, 10.0F, 10.0F)
                        .texOffs(40, 0).addBox(-4.0F, -8.5F, -4.4F, 8.0F, 8.0F, 8.0F)
                        .texOffs(72, 0).addBox(-3.0F, -9.0F, 4.5F, 6.0F, 5.0F, 5.0F)
                        .texOffs(0, 20).addBox(-4.5F, -11.5F, -4.5F, 9.0F, 3.0F, 9.0F)
                        .texOffs(36, 20).addBox(-1.0F, -16.5F, -5.2F, 2.0F, 6.0F, 2.0F),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        headPivot.addOrReplaceChild("crown_spike_l",
                CubeListBuilder.create().texOffs(44, 20).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F),
                PartPose.offsetAndRotation(3.4F, -10.5F, -3.4F, 0.14F, 0.0F, 0.24F));
        headPivot.addOrReplaceChild("crown_spike_r",
                CubeListBuilder.create().texOffs(44, 20).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F),
                PartPose.offsetAndRotation(-3.4F, -10.5F, -3.4F, 0.14F, 0.0F, -0.24F));
        headPivot.addOrReplaceChild("crown_spike_bl",
                CubeListBuilder.create().texOffs(52, 20).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 3.0F, 2.0F),
                PartPose.offsetAndRotation(3.6F, -10.5F, 3.0F, -0.18F, 0.0F, 0.26F));
        headPivot.addOrReplaceChild("crown_spike_br",
                CubeListBuilder.create().texOffs(52, 20).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 3.0F, 2.0F),
                PartPose.offsetAndRotation(-3.6F, -10.5F, 3.0F, -0.18F, 0.0F, -0.26F));

        // 2. 躯干、符石与腰带
        bodyPivot.addOrReplaceChild("torso",
                CubeListBuilder.create()
                        .texOffs(0, 32).addBox(-4.0F, 0.0F, -2.5F, 8.0F, 13.0F, 5.0F)
                        .texOffs(26, 32).addBox(-2.0F, 2.0F, -3.1F, 4.0F, 5.0F, 1.0F)
                        .texOffs(72, 12).addBox(-4.5F, 9.0F, -3.0F, 9.0F, 2.0F, 6.0F),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        // 3. 尖锐寒铁护肩
        PartDefinition lShoulder = bodyPivot.addOrReplaceChild("left_shoulder",
                CubeListBuilder.create().texOffs(36, 32).addBox(-3.5F, -2.5F, -3.5F, 7.0F, 4.0F, 7.0F),
                PartPose.offsetAndRotation(6.0F, 1.0F, 0.0F, 0.0F, 0.0F, -0.18F));
        lShoulder.addOrReplaceChild("left_shoulder_spike",
                CubeListBuilder.create().texOffs(64, 32).addBox(-1.0F, -5.5F, -1.0F, 2.0F, 4.0F, 2.0F),
                PartPose.offsetAndRotation(2.2F, -1.5F, 0.0F, 0.0F, 0.0F, 0.35F));

        PartDefinition rShoulder = bodyPivot.addOrReplaceChild("right_shoulder",
                CubeListBuilder.create().texOffs(36, 32).addBox(-3.5F, -2.5F, -3.5F, 7.0F, 4.0F, 7.0F),
                PartPose.offsetAndRotation(-6.0F, 1.0F, 0.0F, 0.0F, 0.0F, 0.18F));
        rShoulder.addOrReplaceChild("right_shoulder_spike",
                CubeListBuilder.create().texOffs(64, 32).addBox(-1.0F, -5.5F, -1.0F, 2.0F, 4.0F, 2.0F),
                PartPose.offsetAndRotation(-2.2F, -1.5F, 0.0F, 0.0F, 0.0F, -0.35F));

        // 4. 分片垂落长袍下摆与披风
        bodyPivot.addOrReplaceChild("robe_front",
                CubeListBuilder.create().texOffs(72, 32).addBox(-4.5F, 0.0F, -0.5F, 9.0F, 12.0F, 1.0F),
                PartPose.offset(0.0F, 11.0F, -2.6F));
        bodyPivot.addOrReplaceChild("robe_back",
                CubeListBuilder.create().texOffs(72, 32).addBox(-4.5F, 0.0F, -0.5F, 9.0F, 12.0F, 1.0F),
                PartPose.offset(0.0F, 11.0F, 2.6F));
        bodyPivot.addOrReplaceChild("robe_left",
                CubeListBuilder.create().texOffs(92, 32).addBox(-0.5F, 0.0F, -3.0F, 1.0F, 12.0F, 6.0F),
                PartPose.offset(4.2F, 11.0F, 0.0F));
        bodyPivot.addOrReplaceChild("robe_right",
                CubeListBuilder.create().texOffs(92, 32).addBox(-0.5F, 0.0F, -3.0F, 1.0F, 12.0F, 6.0F),
                PartPose.offset(-4.2F, 11.0F, 0.0F));

        bodyPivot.addOrReplaceChild("cape",
                CubeListBuilder.create().texOffs(0, 52).addBox(-5.5F, 0.0F, 0.0F, 11.0F, 20.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 0.8F, 3.0F, 0.14F, 0.0F, 0.0F));

        // 5. 左右双臂 + 宽大垂袖 + 寒铁大法杖
        bodyPivot.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(24, 52).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 11.0F, 4.0F)
                        .texOffs(40, 52).addBox(-2.5F, 3.0F, -2.5F, 5.0F, 9.0F, 5.0F),
                PartPose.offset(6.2F, 1.2F, 0.0F));

        PartDefinition rightArm = bodyPivot.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(24, 52).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 11.0F, 4.0F)
                        .texOffs(40, 52).addBox(-2.5F, 3.0F, -2.5F, 5.0F, 9.0F, 5.0F),
                PartPose.offset(-6.2F, 1.2F, 0.0F));

        PartDefinition staffRoot = rightArm.addOrReplaceChild("staff_root",
                CubeListBuilder.create()
                        .texOffs(60, 52).addBox(-1.0F, -18.0F, -1.0F, 2.0F, 30.0F, 2.0F, new CubeDeformation(-0.25F))
                        .texOffs(68, 52).addBox(-2.5F, -20.5F, -2.5F, 5.0F, 3.0F, 5.0F)
                        .texOffs(112, 52).addBox(-1.0F, 11.5F, -1.0F, 2.0F, 4.0F, 2.0F),
                PartPose.offsetAndRotation(0.0F, 9.8F, -1.2F, 1.38F, 0.0F, 0.0F));

        staffRoot.addOrReplaceChild("staff_prong_l",
                CubeListBuilder.create().texOffs(88, 52).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F),
                PartPose.offsetAndRotation(2.2F, -19.5F, 0.0F, 0.0F, 0.0F, 0.28F));
        staffRoot.addOrReplaceChild("staff_prong_r",
                CubeListBuilder.create().texOffs(88, 52).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F),
                PartPose.offsetAndRotation(-2.2F, -19.5F, 0.0F, 0.0F, 0.0F, -0.28F));
        staffRoot.addOrReplaceChild("staff_core",
                CubeListBuilder.create().texOffs(96, 52).addBox(-2.0F, -26.5F, -2.0F, 4.0F, 6.0F, 4.0F),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        // 6. 背后悬浮公转的 6 枚棱晶冰刃环
        PartDefinition prismRing = bodyPivot.addOrReplaceChild("prism_ring",
                CubeListBuilder.create(),
                PartPose.offset(0.0F, 4.5F, 7.0F));
        for (int i = 0; i < 6; i++) {
            float ang = i * Mth.TWO_PI / 6.0F;
            float px = Mth.sin(ang) * 10.5F;
            float py = -Mth.cos(ang) * 10.5F;
            prismRing.addOrReplaceChild("prism_" + i,
                    CubeListBuilder.create().texOffs(0, 74).addBox(-1.5F, -5.0F, -1.0F, 3.0F, 10.0F, 2.0F),
                    PartPose.offsetAndRotation(px, py, 0.0F, 0.0F, 0.0F, ang));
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

        // 基础冷酷悬空呼吸 + 移动前倾飘逸（彻底告别弯腿大跨步）
        float hover = Mth.sin(ageInTicks * 0.08F) * 1.15F;
        float moveTilt = Math.min(0.18F, limbSwingAmount * 0.24F);
        this.bodyPivot.y = -4.2F + hover;
        this.bodyPivot.xRot = moveTilt;
        this.headPivot.yRot = Mth.clamp(netHeadYaw, -35.0F, 35.0F) * Mth.DEG_TO_RAD * 0.55F;
        this.headPivot.xRot = Mth.clamp(headPitch, -25.0F, 25.0F) * Mth.DEG_TO_RAD * 0.45F - moveTilt * 0.45F;

        // 袍摆与披风极寒疾风后飘
        float wind = 0.16F + 0.08F * Mth.sin(ageInTicks * 0.14F);
        float moveSweep = Math.min(0.36F, limbSwingAmount * 0.42F);
        this.cape.xRot = wind + moveSweep;
        this.robeBack.xRot = wind * 0.90F + moveSweep * 0.85F;
        this.robeFront.xRot = -0.06F - 0.04F * Mth.sin(ageInTicks * 0.11F) + moveSweep * 0.45F;
        this.robeLeft.zRot = -0.08F - 0.04F * Mth.cos(ageInTicks * 0.12F);
        this.robeRight.zRot = 0.08F + 0.04F * Mth.cos(ageInTicks * 0.12F);

        // 背后 6 枚棱晶环缓慢公转 + 杖芯微旋
        this.prismRing.zRot = ageInTicks * 0.025F;
        this.staffCore.yRot = ageInTicks * 0.06F;

        // 默认冷酷法杖握持姿态
        this.rightArm.xRot = -0.35F + Mth.sin(ageInTicks * 0.06F) * 0.04F;
        this.rightArm.zRot = 0.08F;
        this.leftArm.xRot = -0.15F - Mth.sin(ageInTicks * 0.06F) * 0.04F;
        this.leftArm.zRot = -0.10F;

        FrostEliteFX.LichClientState st = FrostEliteFX.getState(entity.getId());
        if (st == null || st.actionId == FrostEliteVisuals.ACTION_NONE) {
            return;
        }
        float p = Mth.clamp(st.actionTick / (float) Math.max(1, st.actionDuration), 0.0F, 1.0F);
        switch (st.actionId) {
            case FrostEliteVisuals.ACTION_INTRO -> {
                // 破冰浮空降临：先低头蓄势，随后傲然昂首、双臂展杖
                float lift = Mth.sin(p * Mth.PI);
                this.bodyPivot.y = -2.0F - lift * 4.0F;
                this.headPivot.xRot = Mth.lerp(p, 0.32F, -0.08F);
                this.rightArm.xRot = Mth.lerp(p, -0.25F, -1.65F);
                this.leftArm.xRot = Mth.lerp(p, -0.20F, -1.10F);
                this.leftArm.zRot = Mth.lerp(p, -0.10F, -0.55F);
                this.prismRing.zRot = ageInTicks * 0.08F;
            }
            case FrostEliteVisuals.ACTION_CAST_ICICLE -> {
                // 冷酷单手高举法杖引导天降冰锥
                float sway = Mth.sin(p * Mth.PI);
                this.rightArm.xRot = -1.78F - sway * 0.22F;
                this.rightArm.zRot = -0.12F;
                this.leftArm.xRot = -0.75F;
                this.headPivot.xRot = -0.16F;
                this.prismRing.zRot = ageInTicks * 0.07F;
            }
            case FrostEliteVisuals.ACTION_CAST_ICE_WALL -> {
                // 顿杖立壁：右臂高举后轰然下劈
                float slam = p < 0.4F ? Mth.lerp(p / 0.4F, -1.4F, -2.1F) : Mth.lerp((p - 0.4F) / 0.6F, -2.1F, -0.25F);
                this.rightArm.xRot = slam;
                this.leftArm.xRot = -1.15F;
                this.leftArm.zRot = -0.35F;
                this.bodyPivot.xRot = p < 0.4F ? -0.08F : 0.12F;
            }
            case FrostEliteVisuals.ACTION_CAST_FROST_ORB -> {
                // 冷漠平推法术球
                float thrust = Mth.sin(p * Mth.PI);
                this.leftArm.xRot = -1.35F * thrust - 0.2F;
                this.rightArm.xRot = -0.95F;
                this.bodyPivot.yRot = -0.18F * thrust;
            }
            case FrostEliteVisuals.ACTION_CAST_GLACIER_SPIKE -> {
                // 俯身前指唤出地面冰刺
                float fwd = Mth.sin(p * Mth.PI);
                this.rightArm.xRot = -1.15F - fwd * 0.35F;
                this.leftArm.xRot = -0.85F - fwd * 0.25F;
                this.bodyPivot.xRot = 0.14F * fwd;
            }
            case FrostEliteVisuals.ACTION_CAST_SUMMON -> {
                // 双臂优雅展开召怪
                float open = Mth.sin(p * Mth.PI);
                this.rightArm.xRot = -1.25F;
                this.rightArm.zRot = 0.45F * open;
                this.leftArm.xRot = -1.25F;
                this.leftArm.zRot = -0.45F * open;
                this.prismRing.zRot = ageInTicks * 0.09F;
            }
            case FrostEliteVisuals.ACTION_SHIELD_STAGGER -> {
                // 破盾大硬直易伤期：明显低头垂杖、双臂卸力、背后棱晶停旋外垂震颤
                float fade = 1.0F - p * 0.65F;
                float tremor = Mth.sin(ageInTicks * 1.8F) * 0.06F * (1.0F - p);
                this.bodyPivot.y = -2.8F + hover * 0.4F;
                this.bodyPivot.xRot = 0.22F * fade;
                this.bodyPivot.zRot = tremor;
                this.headPivot.xRot = 0.42F * fade;
                this.rightArm.xRot = 0.28F * fade;
                this.rightArm.zRot = 0.16F;
                this.leftArm.xRot = 0.12F * fade;
                this.leftArm.zRot = -0.18F;
                this.prismRing.zRot = tremor * 0.8F;
                for (int i = 0; i < 6; i++) {
                    this.prisms[i].xRot = 0.28F * fade + tremor * ((i % 2 == 0) ? 1.0F : -1.0F);
                }
            }
            case FrostEliteVisuals.ACTION_DYING -> {
                // 专属过载死前演出：持续拔高悬空 + 高频剧颤 + 仰首双臂大张 + 背后棱晶疾旋
                float tremorX = Mth.sin(ageInTicks * 2.6F) * 0.11F * p;
                float tremorZ = Mth.cos(ageInTicks * 3.1F) * 0.09F * p;
                this.bodyPivot.y = -4.2F - p * 10.5F;
                this.bodyPivot.x = tremorX * 6.5F;
                this.bodyPivot.zRot = tremorZ;
                this.headPivot.xRot = -0.48F * p;
                this.rightArm.xRot = -2.05F * p;
                this.rightArm.zRot = 0.62F * p;
                this.leftArm.xRot = -2.05F * p;
                this.leftArm.zRot = -0.62F * p;
                this.prismRing.zRot = ageInTicks * 0.24F;
            }
            default -> {
            }
        }
    }
}
