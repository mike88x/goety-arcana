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
 * 裂隙潜猎者（Rift Stalker）高精哥特 3D 实体模型（128x128 贴图，23 部件）。
 * <ul>
 *   <li>前胸厚实暗紫甲壳 + 收细腰腹 + 4 片锯齿斜插次元骨棘；</li>
 *   <li>寒青骨甲兽颅 + 后掠双角 + 三对复眼 + 可咬合獠牙下颌；</li>
 *   <li>四条双节反曲利爪猎腿 + 三段关节甩动鞭尾。</li>
 * </ul>
 */
public class RiftStalkerModel<T extends Mob> extends EntityModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation("goetyarcana", "rift_stalker"), "main");

    private final ModelPart root;
    private final ModelPart chest;
    private final ModelPart abdomen;
    private final ModelPart neck;
    private final ModelPart head;
    private final ModelPart jaw;
    private final ModelPart tail1;
    private final ModelPart tail2;
    private final ModelPart tail3;
    private final ModelPart frontLeftUpper;
    private final ModelPart frontLeftLower;
    private final ModelPart frontRightUpper;
    private final ModelPart frontRightLower;
    private final ModelPart backLeftUpper;
    private final ModelPart backLeftLower;
    private final ModelPart backRightUpper;
    private final ModelPart backRightLower;
    private float dissolveAlpha = 1.0F;

    public RiftStalkerModel(ModelPart rootPart) {
        this.root = rootPart.getChild("root");
        this.chest = this.root.getChild("chest");
        this.abdomen = this.chest.getChild("abdomen");
        this.neck = this.chest.getChild("neck");
        this.head = this.neck.getChild("head");
        this.jaw = this.head.getChild("jaw");
        this.tail1 = this.abdomen.getChild("tail_1");
        this.tail2 = this.tail1.getChild("tail_2");
        this.tail3 = this.tail2.getChild("tail_3");
        this.frontLeftUpper = this.root.getChild("front_left_upper");
        this.frontLeftLower = this.frontLeftUpper.getChild("front_left_lower");
        this.frontRightUpper = this.root.getChild("front_right_upper");
        this.frontRightLower = this.frontRightUpper.getChild("front_right_lower");
        this.backLeftUpper = this.root.getChild("back_left_upper");
        this.backLeftLower = this.backLeftUpper.getChild("back_left_lower");
        this.backRightUpper = this.root.getChild("back_right_upper");
        this.backRightLower = this.backRightUpper.getChild("back_right_lower");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition rootDef = mesh.getRoot();

        PartDefinition root = rootDef.addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offset(0.0F, 13.0F, 0.0F));

        PartDefinition chest = root.addOrReplaceChild("chest", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-4.5F, -4.0F, -4.5F, 9.0F, 8.0F, 9.0F),
                PartPose.offsetAndRotation(0.0F, -1.5F, -3.5F, 0.06F, 0.0F, 0.0F));

        PartDefinition abdomen = chest.addOrReplaceChild("abdomen", CubeListBuilder.create()
                        .texOffs(37, 0).addBox(-3.0F, -3.0F, 0.0F, 6.0F, 6.0F, 9.0F),
                PartPose.offsetAndRotation(0.0F, 0.5F, 4.5F, -0.08F, 0.0F, 0.0F));

        // 背脊 4 片锯齿斜插次元骨棘
        chest.addOrReplaceChild("spine_1", CubeListBuilder.create()
                        .texOffs(68, 0).addBox(-1.0F, -4.5F, -1.5F, 2.0F, 5.0F, 3.0F),
                PartPose.offsetAndRotation(0.0F, -3.5F, -1.5F, -0.46F, 0.0F, 0.0F));

        chest.addOrReplaceChild("spine_2", CubeListBuilder.create()
                        .texOffs(79, 0).addBox(-1.0F, -5.5F, -1.5F, 2.0F, 6.0F, 3.0F),
                PartPose.offsetAndRotation(0.0F, -3.5F, 2.5F, -0.55F, 0.0F, 0.0F));

        abdomen.addOrReplaceChild("spine_3", CubeListBuilder.create()
                        .texOffs(90, 0).addBox(-1.0F, -4.5F, -1.5F, 2.0F, 5.0F, 3.0F),
                PartPose.offsetAndRotation(0.0F, -2.5F, 2.5F, -0.62F, 0.0F, 0.0F));

        abdomen.addOrReplaceChild("spine_4", CubeListBuilder.create()
                        .texOffs(101, 0).addBox(-1.0F, -3.5F, -1.5F, 2.0F, 4.0F, 3.0F),
                PartPose.offsetAndRotation(0.0F, -2.2F, 6.2F, -0.70F, 0.0F, 0.0F));

        PartDefinition neck = chest.addOrReplaceChild("neck", CubeListBuilder.create()
                        .texOffs(0, 18).addBox(-2.5F, -2.5F, -4.0F, 5.0F, 5.0F, 5.0F),
                PartPose.offsetAndRotation(0.0F, -0.8F, -4.2F, -0.18F, 0.0F, 0.0F));

        PartDefinition head = neck.addOrReplaceChild("head", CubeListBuilder.create()
                        .texOffs(21, 18).addBox(-3.5F, -3.5F, -5.0F, 7.0F, 5.0F, 6.0F)
                        .texOffs(48, 18).addBox(-2.5F, -2.0F, -8.5F, 5.0F, 3.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, -0.5F, -3.5F, 0.18F, 0.0F, 0.0F));

        head.addOrReplaceChild("horn_l", CubeListBuilder.create()
                        .texOffs(67, 18).addBox(-1.0F, -1.0F, 0.0F, 2.0F, 2.0F, 7.0F),
                PartPose.offsetAndRotation(2.4F, -3.0F, -2.0F, 0.36F, 0.28F, 0.16F));

        head.addOrReplaceChild("horn_r", CubeListBuilder.create()
                        .texOffs(86, 18).addBox(-1.0F, -1.0F, 0.0F, 2.0F, 2.0F, 7.0F),
                PartPose.offsetAndRotation(-2.4F, -3.0F, -2.0F, 0.36F, -0.28F, -0.16F));

        head.addOrReplaceChild("jaw", CubeListBuilder.create()
                        .texOffs(0, 30).addBox(-2.5F, 0.0F, -7.0F, 5.0F, 2.0F, 7.0F),
                PartPose.offsetAndRotation(0.0F, 1.2F, -1.0F, 0.12F, 0.0F, 0.0F));

        PartDefinition tail1 = abdomen.addOrReplaceChild("tail_1", CubeListBuilder.create()
                        .texOffs(25, 30).addBox(-1.5F, -1.5F, 0.0F, 3.0F, 3.0F, 6.0F),
                PartPose.offsetAndRotation(0.0F, -1.0F, 8.5F, -0.22F, 0.0F, 0.0F));

        PartDefinition tail2 = tail1.addOrReplaceChild("tail_2", CubeListBuilder.create()
                        .texOffs(44, 30).addBox(-1.0F, -1.0F, 0.0F, 2.0F, 2.0F, 6.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 5.5F, 0.14F, 0.0F, 0.0F));

        tail2.addOrReplaceChild("tail_3", CubeListBuilder.create()
                        .texOffs(61, 30).addBox(-1.0F, -1.5F, 0.0F, 2.0F, 3.0F, 6.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 5.5F, 0.18F, 0.0F, 0.0F));

        // 四条反曲双节利爪猎腿
        PartDefinition frontLeftUpper = root.addOrReplaceChild("front_left_upper", CubeListBuilder.create()
                        .texOffs(78, 30).addBox(-1.5F, 0.0F, -2.0F, 3.0F, 6.0F, 4.0F),
                PartPose.offsetAndRotation(4.0F, -0.35F, -5.0F, 0.18F, 0.0F, 0.0F));

        frontLeftUpper.addOrReplaceChild("front_left_lower", CubeListBuilder.create()
                        .texOffs(93, 30).addBox(-1.0F, 0.0F, -1.5F, 2.0F, 6.0F, 3.0F),
                PartPose.offsetAndRotation(0.0F, 5.4F, 0.5F, -0.26F, 0.0F, 0.0F));

        PartDefinition frontRightUpper = root.addOrReplaceChild("front_right_upper", CubeListBuilder.create()
                        .texOffs(104, 30).addBox(-1.5F, 0.0F, -2.0F, 3.0F, 6.0F, 4.0F),
                PartPose.offsetAndRotation(-4.0F, -0.35F, -5.0F, 0.18F, 0.0F, 0.0F));

        frontRightUpper.addOrReplaceChild("front_right_lower", CubeListBuilder.create()
                        .texOffs(0, 41).addBox(-1.0F, 0.0F, -1.5F, 2.0F, 6.0F, 3.0F),
                PartPose.offsetAndRotation(0.0F, 5.4F, 0.5F, -0.26F, 0.0F, 0.0F));

        PartDefinition backLeftUpper = root.addOrReplaceChild("back_left_upper", CubeListBuilder.create()
                        .texOffs(11, 41).addBox(-2.0F, 0.0F, -2.5F, 4.0F, 7.0F, 5.0F),
                PartPose.offsetAndRotation(3.5F, -0.80F, 5.5F, -0.32F, 0.0F, 0.0F));

        backLeftUpper.addOrReplaceChild("back_left_lower", CubeListBuilder.create()
                        .texOffs(30, 41).addBox(-1.0F, 0.0F, -1.5F, 2.0F, 6.0F, 3.0F),
                PartPose.offsetAndRotation(0.0F, 6.2F, -0.6F, 0.42F, 0.0F, 0.0F));

        PartDefinition backRightUpper = root.addOrReplaceChild("back_right_upper", CubeListBuilder.create()
                        .texOffs(41, 41).addBox(-2.0F, 0.0F, -2.5F, 4.0F, 7.0F, 5.0F),
                PartPose.offsetAndRotation(-3.5F, -0.80F, 5.5F, -0.32F, 0.0F, 0.0F));

        backRightUpper.addOrReplaceChild("back_right_lower", CubeListBuilder.create()
                        .texOffs(60, 41).addBox(-1.0F, 0.0F, -1.5F, 2.0F, 6.0F, 3.0F),
                PartPose.offsetAndRotation(0.0F, 6.2F, -0.6F, 0.42F, 0.0F, 0.0F));

        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        // 顶部显式归位基础姿势，防止技能动作播放结束后部件残留偏移
        this.dissolveAlpha = 1.0F;
        this.root.y = 13.0F;
        this.neck.yRot = netHeadYaw * ((float) Math.PI / 180.0F) * 0.45F;
        this.neck.xRot = -0.18F;
        this.head.yRot = netHeadYaw * ((float) Math.PI / 180.0F) * 0.55F;
        this.head.xRot = 0.18F + headPitch * ((float) Math.PI / 180.0F);

        // 双节四足猎豹式疾奔步态
        float fl = Mth.cos(limbSwing * 0.85F) * 0.92F * limbSwingAmount;
        float fr = Mth.cos(limbSwing * 0.85F + 0.55F) * 0.92F * limbSwingAmount;
        float bl = Mth.cos(limbSwing * 0.85F + (float) Math.PI) * 0.96F * limbSwingAmount;
        float br = Mth.cos(limbSwing * 0.85F + (float) Math.PI + 0.55F) * 0.96F * limbSwingAmount;

        this.frontLeftUpper.xRot = 0.18F + fl;
        this.frontLeftLower.xRot = -0.26F - fl * 0.55F;
        this.frontRightUpper.xRot = 0.18F + fr;
        this.frontRightLower.xRot = -0.26F - fr * 0.55F;

        this.backLeftUpper.xRot = -0.32F + bl;
        this.backLeftLower.xRot = 0.42F - bl * 0.50F;
        this.backRightUpper.xRot = -0.32F + br;
        this.backRightLower.xRot = 0.42F - br * 0.50F;

        // 奔跑时前胸与腰腹俯冲起伏
        float strideBob = Mth.sin(limbSwing * 1.7F) * 0.75F * limbSwingAmount;
        this.chest.y = -1.5F + strideBob;
        this.chest.xRot = 0.06F + 0.08F * limbSwingAmount;
        this.abdomen.xRot = -0.08F - 0.10F * Mth.sin(limbSwing * 1.7F - 0.6F) * limbSwingAmount;

        // 攻击啃咬张颌 + 喘息微张
        float bite = Mth.sin(this.attackTime * (float) Math.PI);
        this.jaw.xRot = 0.12F + 0.06F * Mth.sin(ageInTicks * 0.25F) + bite * 0.60F;

        // 三段鞭尾波浪式上扬与横向甩动
        float wave = ageInTicks * 0.22F + limbSwing * 0.60F;
        float amp = 0.20F + 0.30F * limbSwingAmount;
        this.tail1.xRot = -0.06F + Mth.cos(ageInTicks * 0.14F) * 0.10F;
        this.tail1.yRot = Mth.sin(wave) * amp * 0.6F;
        this.tail2.xRot = 0.18F + Mth.sin(ageInTicks * 0.14F - 0.7F) * 0.12F;
        this.tail2.yRot = Mth.sin(wave - 0.8F) * amp * 0.85F;
        this.tail3.xRot = 0.22F + Mth.sin(ageInTicks * 0.14F - 1.4F) * 0.14F;
        this.tail3.yRot = Mth.sin(wave - 1.6F) * amp * 1.10F;

        // 技能前摇 / 施法动作叠加
        int act = ShriekPhase2BFX.getMobActionType(entity.getId());
        if (act != ShriekPhase2BVisuals.ACTION_NONE) {
            float p = ShriekPhase2BFX.getMobActionProgress(entity.getId());
            float e = Mth.sin(p * (float) Math.PI);
            if (act == ShriekPhase2BVisuals.ACTION_STALKER_LUNGE_PREP) {
                // 扑击伏地蓄力：整体压低深蹲 + 张颌嘶吼 + 三段鞭尾竖起紧绷细颤
                this.root.y += 2.6F * e;
                this.chest.xRot += 0.22F * e;
                this.frontLeftUpper.xRot -= 0.55F * e;
                this.frontLeftLower.xRot += 0.70F * e;
                this.frontRightUpper.xRot -= 0.55F * e;
                this.frontRightLower.xRot += 0.70F * e;
                this.backLeftUpper.xRot += 0.55F * e;
                this.backLeftLower.xRot -= 0.65F * e;
                this.backRightUpper.xRot += 0.55F * e;
                this.backRightLower.xRot -= 0.65F * e;
                this.jaw.xRot += 0.55F * e;
                float tremor = Mth.sin(ageInTicks * 1.6F) * 0.10F * e;
                this.tail1.xRot += 0.40F * e;
                this.tail2.xRot += 0.40F * e + tremor;
                this.tail3.xRot += 0.40F * e - tremor;
            } else if (act == ShriekPhase2BVisuals.ACTION_STALKER_DEVOUR) {
                // 俯首连啃吞噬残魂：压低前胸脖颈并连续撕咬 3 次
                float chomp = Math.abs(Mth.sin(p * (float) Math.PI * 3.0F));
                this.chest.xRot += 0.34F * e;
                this.neck.xRot += 0.52F * e + 0.22F * chomp;
                this.jaw.xRot += 0.65F * chomp;
            } else if (act == ShriekPhase2BVisuals.ACTION_BANISH_DISSOLVE) {
                // 魂归幽冥退场：四足渐收离地、脖颈微扬、下颌轻合、鞭尾舒缓上飘并同步淡出
                this.dissolveAlpha = Mth.clamp(1.0F - p * p, 0.0F, 1.0F);
                this.neck.xRot -= 0.28F * p;
                this.jaw.xRot *= (1.0F - p);
                this.frontLeftUpper.xRot += 0.42F * p;
                this.frontRightUpper.xRot += 0.42F * p;
                this.backLeftUpper.xRot += 0.46F * p;
                this.backRightUpper.xRot += 0.46F * p;
                this.tail1.xRot += 0.22F * p;
                this.tail2.xRot += 0.24F * p;
                this.tail3.xRot += 0.26F * p;
            }
        }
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
