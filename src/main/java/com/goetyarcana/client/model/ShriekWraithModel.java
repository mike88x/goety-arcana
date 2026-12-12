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
 * 幽鸣怨灵（Shriek Wraith）高精哥特 3D 实体模型（128x128 贴图，20 部件）。
 * <ul>
 *   <li>高耸破损哥特立领 + 尖角护肩 + 立体哀嚎骷髅骨面具 + 脑后三断碑悬空光环；</li>
 *   <li>枯骨双臂 + 锯齿破损广袖 + 三叉撕裂飘带魂尾随风波动；</li>
 *   <li>双肩外侧悬浮两枚菱形镇魂骨片环绕起伏。</li>
 * </ul>
 */
public class ShriekWraithModel<T extends Mob> extends EntityModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation("goetyarcana", "shriek_wraith"), "main");

    private final ModelPart root;
    private final ModelPart torso;
    private final ModelPart collarBack;
    private final ModelPart head;
    private final ModelPart haloTop;
    private final ModelPart haloLeft;
    private final ModelPart haloRight;
    private final ModelPart tailCenter;
    private final ModelPart tailLeft;
    private final ModelPart tailRight;
    private final ModelPart rightArm;
    private final ModelPart rightSleeve;
    private final ModelPart leftArm;
    private final ModelPart leftSleeve;
    private final ModelPart shardLeft;
    private final ModelPart shardRight;
    private float dissolveAlpha = 1.0F;

    public ShriekWraithModel(ModelPart rootPart) {
        this.root = rootPart.getChild("root");
        this.torso = this.root.getChild("torso");
        this.collarBack = this.torso.getChild("collar_back");
        this.head = this.torso.getChild("head");
        this.haloTop = this.head.getChild("halo_top");
        this.haloLeft = this.head.getChild("halo_l");
        this.haloRight = this.head.getChild("halo_r");
        this.tailCenter = this.torso.getChild("tail_center");
        this.tailLeft = this.torso.getChild("tail_l");
        this.tailRight = this.torso.getChild("tail_r");
        this.rightArm = this.torso.getChild("right_arm");
        this.rightSleeve = this.rightArm.getChild("right_sleeve");
        this.leftArm = this.torso.getChild("left_arm");
        this.leftSleeve = this.leftArm.getChild("left_sleeve");
        this.shardLeft = this.root.getChild("shard_l");
        this.shardRight = this.root.getChild("shard_r");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition rootDef = mesh.getRoot();

        PartDefinition root = rootDef.addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offset(0.0F, 4.0F, 0.0F));

        PartDefinition torso = root.addOrReplaceChild("torso", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-3.5F, -5.0F, -2.0F, 7.0F, 10.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.06F, 0.0F, 0.0F));

        torso.addOrReplaceChild("collar_back", CubeListBuilder.create()
                        .texOffs(23, 0).addBox(-5.5F, -6.0F, -1.5F, 11.0F, 7.0F, 3.0F),
                PartPose.offsetAndRotation(0.0F, -4.5F, 1.5F, -0.24F, 0.0F, 0.0F));

        torso.addOrReplaceChild("shoulder_l", CubeListBuilder.create()
                        .texOffs(52, 0).addBox(0.0F, -1.0F, -3.0F, 5.0F, 4.0F, 6.0F),
                PartPose.offsetAndRotation(3.2F, -4.5F, 0.0F, 0.0F, 0.0F, -0.26F));

        torso.addOrReplaceChild("shoulder_r", CubeListBuilder.create()
                        .texOffs(75, 0).addBox(-5.0F, -1.0F, -3.0F, 5.0F, 4.0F, 6.0F),
                PartPose.offsetAndRotation(-3.2F, -4.5F, 0.0F, 0.0F, 0.0F, 0.26F));

        PartDefinition head = torso.addOrReplaceChild("head", CubeListBuilder.create()
                        .texOffs(98, 0).addBox(-3.5F, -7.5F, -3.5F, 7.0F, 8.0F, 7.0F),
                PartPose.offset(0.0F, -5.5F, 0.0F));

        head.addOrReplaceChild("mask_plate", CubeListBuilder.create()
                        .texOffs(0, 16).addBox(-4.0F, -4.5F, -1.0F, 8.0F, 9.0F, 2.0F),
                PartPose.offset(0.0F, -3.5F, -3.8F));

        head.addOrReplaceChild("hood_drape", CubeListBuilder.create()
                        .texOffs(21, 16).addBox(-3.5F, 0.0F, 0.0F, 7.0F, 6.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, -5.5F, 3.0F, -0.35F, 0.0F, 0.0F));

        head.addOrReplaceChild("halo_top", CubeListBuilder.create()
                        .texOffs(44, 16).addBox(-1.0F, -4.0F, -0.5F, 2.0F, 5.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, -9.8F, 2.2F, 0.15F, 0.0F, 0.0F));

        head.addOrReplaceChild("halo_l", CubeListBuilder.create()
                        .texOffs(51, 16).addBox(-1.0F, -4.0F, -0.5F, 2.0F, 5.0F, 1.0F),
                PartPose.offsetAndRotation(5.2F, -7.8F, 2.4F, 0.12F, -0.15F, 0.52F));

        head.addOrReplaceChild("halo_r", CubeListBuilder.create()
                        .texOffs(58, 16).addBox(-1.0F, -4.0F, -0.5F, 2.0F, 5.0F, 1.0F),
                PartPose.offsetAndRotation(-5.2F, -7.8F, 2.4F, 0.12F, 0.15F, -0.52F));

        torso.addOrReplaceChild("tail_center", CubeListBuilder.create()
                        .texOffs(65, 16).addBox(-2.5F, 0.0F, -1.5F, 5.0F, 10.0F, 3.0F),
                PartPose.offsetAndRotation(0.0F, 4.8F, 0.2F, 0.16F, 0.0F, 0.0F));

        torso.addOrReplaceChild("tail_l", CubeListBuilder.create()
                        .texOffs(82, 16).addBox(-1.5F, 0.0F, -1.0F, 3.0F, 9.0F, 2.0F),
                PartPose.offsetAndRotation(2.4F, 4.5F, 0.4F, 0.22F, 0.0F, -0.14F));

        torso.addOrReplaceChild("tail_r", CubeListBuilder.create()
                        .texOffs(93, 16).addBox(-1.5F, 0.0F, -1.0F, 3.0F, 9.0F, 2.0F),
                PartPose.offsetAndRotation(-2.4F, 4.5F, 0.4F, 0.22F, 0.0F, 0.14F));

        PartDefinition rightArm = torso.addOrReplaceChild("right_arm", CubeListBuilder.create()
                        .texOffs(104, 16).addBox(-2.5F, -1.0F, -1.5F, 3.0F, 10.0F, 3.0F),
                PartPose.offsetAndRotation(-4.2F, -3.8F, 0.0F, -0.55F, 0.0F, 0.14F));

        rightArm.addOrReplaceChild("right_sleeve", CubeListBuilder.create()
                        .texOffs(0, 30).addBox(-1.5F, 0.0F, -2.5F, 3.0F, 8.0F, 5.0F),
                PartPose.offsetAndRotation(-1.0F, 2.0F, 0.0F, 0.0F, 0.0F, 0.08F));

        PartDefinition leftArm = torso.addOrReplaceChild("left_arm", CubeListBuilder.create()
                        .texOffs(17, 30).addBox(-0.5F, -1.0F, -1.5F, 3.0F, 10.0F, 3.0F),
                PartPose.offsetAndRotation(4.2F, -3.8F, 0.0F, -0.55F, 0.0F, -0.14F));

        leftArm.addOrReplaceChild("left_sleeve", CubeListBuilder.create()
                        .texOffs(30, 30).addBox(-1.5F, 0.0F, -2.5F, 3.0F, 8.0F, 5.0F),
                PartPose.offsetAndRotation(1.0F, 2.0F, 0.0F, 0.0F, 0.0F, -0.08F));

        root.addOrReplaceChild("shard_l", CubeListBuilder.create()
                        .texOffs(47, 30).addBox(-1.0F, -3.5F, -0.5F, 2.0F, 7.0F, 1.0F),
                PartPose.offsetAndRotation(9.8F, -4.5F, -1.2F, 0.12F, -0.32F, 0.22F));

        root.addOrReplaceChild("shard_r", CubeListBuilder.create()
                        .texOffs(54, 30).addBox(-1.0F, -3.5F, -0.5F, 2.0F, 7.0F, 1.0F),
                PartPose.offsetAndRotation(-9.8F, -4.5F, -1.2F, -0.12F, 0.32F, -0.22F));

        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        // 顶部显式归位基础姿势，防止技能动作播放结束后部件残留偏移
        this.dissolveAlpha = 1.0F;
        this.head.yRot = netHeadYaw * ((float) Math.PI / 180.0F);
        this.head.xRot = headPitch * ((float) Math.PI / 180.0F);

        // 浮空起伏与前倾
        this.root.y = 4.0F + Mth.sin(ageInTicks * 0.12F) * 1.4F;
        this.torso.xRot = 0.06F + Math.min(0.26F, limbSwingAmount * 0.35F);
        this.collarBack.xRot = -0.24F + Mth.sin(ageInTicks * 0.08F) * 0.04F;

        // 三断碑光环微弱呼吸浮动
        float haloBreath = Mth.sin(ageInTicks * 0.11F);
        this.haloTop.y = -9.8F + haloBreath * 0.45F;
        this.haloLeft.x = 5.2F;
        this.haloLeft.y = -7.8F - haloBreath * 0.35F;
        this.haloRight.x = -5.2F;
        this.haloRight.y = -7.8F - haloBreath * 0.35F;

        // 三叉魂尾相位波浪飘动
        float tailWave = ageInTicks * 0.16F;
        this.tailCenter.xRot = 0.16F + Mth.sin(tailWave) * 0.15F + limbSwingAmount * 0.28F;
        this.tailCenter.zRot = Mth.cos(ageInTicks * 0.11F) * 0.06F;
        this.tailLeft.xRot = 0.22F + Mth.sin(tailWave - 0.8F) * 0.18F + limbSwingAmount * 0.24F;
        this.tailRight.xRot = 0.22F + Mth.sin(tailWave - 1.4F) * 0.18F + limbSwingAmount * 0.24F;

        // 双臂施法抬手 + 广袖滞后微摆
        float attack = Mth.sin(this.attackTime * (float) Math.PI);
        this.rightArm.xRot = -0.55F + Mth.sin(ageInTicks * 0.09F) * 0.10F - attack * 0.92F;
        this.rightArm.zRot = 0.14F;
        this.leftArm.xRot = -0.55F - Mth.sin(ageInTicks * 0.09F) * 0.10F - attack * 0.92F;
        this.leftArm.zRot = -0.14F;
        this.rightSleeve.zRot = 0.08F + Mth.sin(ageInTicks * 0.14F) * 0.08F;
        this.leftSleeve.zRot = -0.08F - Mth.sin(ageInTicks * 0.14F) * 0.08F;

        float orbitSpeed = 0.085F;
        float orbitRadiusX = 9.8F;
        float orbitRadiusZ = 5.2F;

        // 技能前摇 / 施法动作叠加
        int act = ShriekPhase2BFX.getMobActionType(entity.getId());
        if (act != ShriekPhase2BVisuals.ACTION_NONE) {
            float p = ShriekPhase2BFX.getMobActionProgress(entity.getId());
            if (act == ShriekPhase2BVisuals.ACTION_WRAITH_SHRIEK) {
                if (p < 0.65F) {
                    // 蓄力阶段：猛仰鬼面 + 广袖双臂大张高举 + 断碑外扩震颤
                    float w = Mth.sin((p / 0.65F) * ((float) Math.PI * 0.5F));
                    float shake = Mth.sin(ageInTicks * 1.4F) * 0.35F * w;
                    this.head.xRot -= 0.55F * w;
                    this.torso.xRot -= 0.24F * w;
                    this.rightArm.zRot += 0.95F * w;
                    this.leftArm.zRot -= 0.95F * w;
                    this.rightArm.xRot -= 0.75F * w;
                    this.leftArm.xRot -= 0.75F * w;
                    this.haloTop.y -= 1.8F * w + shake;
                    this.haloLeft.x += 1.8F * w;
                    this.haloLeft.y -= 1.0F * w - shake;
                    this.haloRight.x -= 1.8F * w;
                    this.haloRight.y -= 1.0F * w - shake;
                } else {
                    // 喷发阶段：躯干与鬼面猛向前俯冲 + 双臂前推
                    float s = Mth.sin(((p - 0.65F) / 0.35F) * (float) Math.PI);
                    this.torso.xRot += 0.38F * s;
                    this.head.xRot += 0.30F * s;
                    this.rightArm.xRot -= 1.05F * s;
                    this.leftArm.xRot -= 1.05F * s;
                }
            } else if (act == ShriekPhase2BVisuals.ACTION_WRAITH_SHIELD) {
                // 跨空补盾祈祷：双臂前聚 + 镇魂骨片加速内收环绕
                float e = Mth.sin(p * (float) Math.PI);
                this.rightArm.xRot -= 0.75F * e;
                this.leftArm.xRot -= 0.75F * e;
                this.rightArm.zRot -= 0.32F * e;
                this.leftArm.zRot += 0.32F * e;
                orbitSpeed = 0.085F + 0.14F * e;
                orbitRadiusX = 9.8F - 2.5F * e;
                orbitRadiusZ = 5.2F - 1.4F * e;
            } else if (act == ShriekPhase2BVisuals.ACTION_BANISH_DISSOLVE) {
                // 魂归幽冥退场：仰首卸力、双臂舒展微垂、三断碑上浮扩散、骨片向上收拢并同步淡出
                this.dissolveAlpha = Mth.clamp(1.0F - p * p, 0.0F, 1.0F);
                this.head.xRot -= 0.38F * p;
                this.torso.xRot -= 0.14F * p;
                this.rightArm.xRot += 0.35F * p;
                this.leftArm.xRot += 0.35F * p;
                this.rightArm.zRot += 0.45F * p;
                this.leftArm.zRot -= 0.45F * p;
                this.haloTop.y -= 2.4F * p;
                this.haloLeft.x += 1.6F * p;
                this.haloLeft.y -= 1.6F * p;
                this.haloRight.x -= 1.6F * p;
                this.haloRight.y -= 1.6F * p;
                orbitSpeed = 0.22F;
                orbitRadiusX = 9.8F * (1.0F - 0.55F * p);
                orbitRadiusZ = 5.2F * (1.0F - 0.55F * p);
            }
        }

        // 双肩外侧镇魂骨片环绕公转
        float orbit = ageInTicks * orbitSpeed;
        this.shardLeft.x = Mth.cos(orbit) * orbitRadiusX;
        this.shardLeft.z = Mth.sin(orbit) * orbitRadiusZ - 0.8F;
        this.shardLeft.y = -4.5F + Mth.sin(ageInTicks * 0.15F) * 1.5F;
        this.shardLeft.yRot = -orbit - 0.32F;

        this.shardRight.x = -Mth.cos(orbit) * orbitRadiusX;
        this.shardRight.z = -Mth.sin(orbit) * orbitRadiusZ - 0.8F;
        this.shardRight.y = -4.5F - Mth.sin(ageInTicks * 0.15F) * 1.5F;
        this.shardRight.yRot = -orbit + 0.32F;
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
