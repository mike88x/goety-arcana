package com.goetyarcana.client.model;

import com.goetyarcana.client.fx.ShriekPhase2BFX;
import com.goetyarcana.event.ShriekPhase2BVisuals;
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
 * 提灯招魂俑（Shriek Lanternbearer）高精哥特 3D 实体模型（128x128 贴图，16 部件）。
 * <ul>
 *   <li>镂空深兜帽外檐 + 歪斜尖顶哥特巫帽 + 宽大残破多层披肩；</li>
 *   <li>右手手持暗金招魂摇铃杖，左手高举铁钩挑灯杆；</li>
 *   <li>杆头悬挂哥特尖顶镂空魂火提灯，行进与施法时保持真实重力垂直钟摆晃荡。</li>
 * </ul>
 */
public class ShriekLanternbearerModel<T extends Mob> extends EntityModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation("goetyarcana", "shriek_lanternbearer"), "main");

    private final ModelPart root;
    private final ModelPart lowerRobe;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart hatTip;
    private final ModelPart rightArm;
    private final ModelPart bellStaff;
    private final ModelPart leftArm;
    private final ModelPart lanternPole;
    private final ModelPart lanternChain;
    private float dissolveAlpha = 1.0F;

    public ShriekLanternbearerModel(ModelPart rootPart) {
        this.root = rootPart.getChild("root");
        this.lowerRobe = this.root.getChild("lower_robe");
        this.rightLeg = this.root.getChild("right_leg");
        this.leftLeg = this.root.getChild("left_leg");
        this.body = this.root.getChild("body");
        this.head = this.body.getChild("head");
        ModelPart hatMid = this.head.getChild("hat_mid");
        this.hatTip = hatMid.getChild("hat_tip");
        this.rightArm = this.body.getChild("right_arm");
        this.bellStaff = this.rightArm.getChild("bell_staff");
        this.leftArm = this.body.getChild("left_arm");
        this.lanternPole = this.leftArm.getChild("lantern_pole");
        this.lanternChain = this.lanternPole.getChild("lantern_chain");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition rootDef = mesh.getRoot();

        PartDefinition root = rootDef.addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offset(0.0F, 13.0F, 0.0F));

        root.addOrReplaceChild("lower_robe", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-4.5F, 0.0F, -3.0F, 9.0F, 11.0F, 6.0F),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        root.addOrReplaceChild("right_leg", CubeListBuilder.create()
                        .texOffs(31, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 10.0F, 3.0F),
                PartPose.offset(-2.2F, 1.0F, 0.0F));

        root.addOrReplaceChild("left_leg", CubeListBuilder.create()
                        .texOffs(44, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 10.0F, 3.0F),
                PartPose.offset(2.2F, 1.0F, 0.0F));

        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                        .texOffs(57, 0).addBox(-4.5F, -12.0F, -3.0F, 9.0F, 12.0F, 6.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.16F, 0.0F, 0.0F));

        body.addOrReplaceChild("mantle", CubeListBuilder.create()
                        .texOffs(88, 0).addBox(-6.0F, 0.0F, -4.0F, 12.0F, 6.0F, 8.0F),
                PartPose.offset(0.0F, -11.8F, 0.0F));

        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create()
                        .texOffs(0, 19).addBox(-3.5F, -7.0F, -3.5F, 7.0F, 7.0F, 7.0F),
                PartPose.offsetAndRotation(0.0F, -12.0F, -1.2F, 0.08F, 0.0F, 0.0F));

        head.addOrReplaceChild("hood_brim", CubeListBuilder.create()
                        .texOffs(29, 19).addBox(-4.5F, -4.0F, -4.5F, 9.0F, 8.0F, 9.0F),
                PartPose.offset(0.0F, -3.5F, -0.3F));

        PartDefinition hatMid = head.addOrReplaceChild("hat_mid", CubeListBuilder.create()
                        .texOffs(66, 19).addBox(-3.5F, -5.0F, -3.5F, 7.0F, 5.0F, 7.0F),
                PartPose.offsetAndRotation(0.0F, -7.2F, 0.5F, -0.22F, 0.0F, 0.06F));

        hatMid.addOrReplaceChild("hat_tip", CubeListBuilder.create()
                        .texOffs(95, 19).addBox(-2.0F, -6.0F, -2.0F, 4.0F, 6.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, -4.5F, 0.8F, -0.52F, 0.0F, 0.22F));

        PartDefinition rightArm = body.addOrReplaceChild("right_arm", CubeListBuilder.create()
                        .texOffs(112, 19).addBox(-3.0F, -1.0F, -2.0F, 3.0F, 11.0F, 4.0F),
                PartPose.offsetAndRotation(-4.8F, -10.5F, 0.0F, -0.28F, 0.0F, 0.10F));

        rightArm.addOrReplaceChild("bell_staff", CubeListBuilder.create()
                        .texOffs(0, 37).addBox(-0.5F, -9.0F, -0.5F, 1.0F, 13.0F, 1.0F)
                        .texOffs(5, 37).addBox(-1.5F, -11.5F, -1.5F, 3.0F, 3.0F, 3.0F),
                PartPose.offsetAndRotation(-1.5F, 9.0F, -1.5F, 1.15F, 0.0F, 0.0F));

        PartDefinition leftArm = body.addOrReplaceChild("left_arm", CubeListBuilder.create()
                        .texOffs(18, 37).addBox(0.0F, -1.0F, -2.0F, 3.0F, 10.0F, 4.0F),
                PartPose.offsetAndRotation(4.8F, -10.5F, -0.5F, -0.85F, 0.0F, -0.06F));

        PartDefinition lanternPole = leftArm.addOrReplaceChild("lantern_pole", CubeListBuilder.create()
                        .texOffs(33, 37).addBox(-0.5F, -8.0F, -0.5F, 1.0F, 10.0F, 1.0F)
                        .texOffs(38, 37).addBox(-0.5F, -8.5F, -4.5F, 1.0F, 1.0F, 5.0F),
                PartPose.offsetAndRotation(1.5F, 8.2F, -1.0F, 0.85F, 0.0F, 0.0F));

        PartDefinition lanternChain = lanternPole.addOrReplaceChild("lantern_chain", CubeListBuilder.create()
                        .texOffs(51, 37).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 3.0F, 1.0F),
                PartPose.offset(0.0F, -7.5F, -4.0F));

        lanternChain.addOrReplaceChild("lantern_body", CubeListBuilder.create()
                        .texOffs(56, 37).addBox(-2.0F, -2.0F, -2.0F, 4.0F, 2.0F, 4.0F)
                        .texOffs(73, 37).addBox(-3.5F, 0.0F, -3.5F, 7.0F, 1.0F, 7.0F)
                        .texOffs(102, 37).addBox(-3.0F, 1.0F, -3.0F, 6.0F, 7.0F, 6.0F)
                        .texOffs(0, 52).addBox(-3.5F, 8.0F, -3.5F, 7.0F, 1.0F, 7.0F),
                PartPose.offset(0.0F, 3.0F, 0.0F));

        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        // 顶部显式归位基础姿势，防止技能动作播放结束后部件残留偏移
        this.dissolveAlpha = 1.0F;
        this.body.xRot = 0.16F;
        this.head.yRot = netHeadYaw * ((float) Math.PI / 180.0F);
        this.head.xRot = 0.08F + headPitch * ((float) Math.PI / 180.0F);
        this.hatTip.xRot = -0.52F + Mth.sin(ageInTicks * 0.09F) * 0.05F;

        // 袍下迈步 + 下摆微随步态前后轻摆
        this.rightLeg.xRot = Mth.cos(limbSwing * 0.6662F) * 0.85F * limbSwingAmount;
        this.leftLeg.xRot = Mth.cos(limbSwing * 0.6662F + (float) Math.PI) * 0.85F * limbSwingAmount;
        this.lowerRobe.xRot = 0.04F * limbSwingAmount + Mth.sin(limbSwing * 1.33F) * 0.05F * limbSwingAmount;

        // 右手摇铃杖随步态或施法摇动
        float attack = Mth.sin(this.attackTime * (float) Math.PI);
        this.rightArm.xRot = -0.28F + Mth.cos(limbSwing * 0.6662F + (float) Math.PI) * 0.55F * limbSwingAmount - attack * 0.85F;
        this.rightArm.zRot = 0.10F;
        this.bellStaff.xRot = 1.15F;
        this.bellStaff.zRot = Mth.sin(ageInTicks * 0.24F) * (0.04F + 0.16F * attack);

        // 左手高举挑灯杆，确保杆体近似竖直并让提灯沿重力自然钟摆
        float armLift = -0.85F - attack * 0.35F + Mth.sin(ageInTicks * 0.08F) * 0.05F;
        this.leftArm.zRot = -0.06F;
        float chainExtraZ = 0.0F;
        float chainExtraX = 0.0F;

        // 技能前摇 / 施法动作叠加
        int act = ShriekPhase2BFX.getMobActionType(entity.getId());
        if (act != ShriekPhase2BVisuals.ACTION_NONE) {
            float p = ShriekPhase2BFX.getMobActionProgress(entity.getId());
            float e = Mth.sin(p * (float) Math.PI);
            if (act == ShriekPhase2BVisuals.ACTION_LANTERN_DRAIN) {
                // 抽魂吟唱：高举提灯过头晃动 + 右手高频急摇招魂金铃 + 巫帽微颤
                armLift -= 1.05F * e;
                chainExtraZ = Mth.sin(ageInTicks * 0.55F) * 0.28F * e;
                this.rightArm.xRot -= 0.65F * e;
                this.bellStaff.zRot += Mth.sin(ageInTicks * 1.15F) * 0.45F * e;
                this.hatTip.xRot += Mth.sin(ageInTicks * 0.85F) * 0.12F * e;
            } else if (act == ShriekPhase2BVisuals.ACTION_LANTERN_PULSE) {
                // 铜钟脉冲爆发：挺胸后仰 + 双臂猛向两侧震开 + 提灯外甩
                this.body.xRot -= 0.18F * e;
                this.rightArm.zRot += 0.78F * e;
                this.leftArm.zRot -= 0.72F * e;
                chainExtraX = -0.35F * e;
                chainExtraZ = 0.30F * e;
            } else if (act == ShriekPhase2BVisuals.ACTION_BANISH_DISSOLVE) {
                // 魂归幽冥退场：停止迈步、提灯轻收靠胸、头微微上仰并同步淡出
                this.dissolveAlpha = Mth.clamp(1.0F - p * p, 0.0F, 1.0F);
                this.rightLeg.xRot *= (1.0F - p);
                this.leftLeg.xRot *= (1.0F - p);
                this.head.xRot -= 0.32F * p;
                this.body.xRot -= 0.10F * p;
                this.rightArm.xRot += 0.25F * p;
                this.rightArm.zRot -= 0.20F * p;
                armLift += 0.45F * p;
                this.leftArm.zRot += 0.22F * p;
                chainExtraX = 0.15F * p;
            }
        }

        this.leftArm.xRot = armLift;
        this.lanternPole.xRot = -armLift - 0.16F;
        this.lanternChain.xRot = chainExtraX + Mth.sin(limbSwing * 0.6662F) * 0.22F * limbSwingAmount
                + Mth.sin(ageInTicks * 0.11F) * 0.06F;
        this.lanternChain.zRot = chainExtraZ + Mth.cos(ageInTicks * 0.09F) * 0.08F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight,
                               int packedOverlay, float red, float green, float blue, float alpha) {
        float finalAlpha = alpha * this.dissolveAlpha;
        if (finalAlpha <= 0.01F) {
            return;
        }
        float tint = 1.0F - this.dissolveAlpha;
        float cr = Mth.clamp(red * (1.0F - 0.55F * tint), 0.0F, 1.0F);
        float cg = Mth.clamp(green * (1.0F + 0.08F * tint), 0.0F, 1.0F);
        float cb = Mth.clamp(blue * (1.0F + 0.18F * tint), 0.0F, 1.0F);
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, cr, cg, cb, finalAlpha);
    }
}
