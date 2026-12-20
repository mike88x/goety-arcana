package com.goetyarcana.client.model;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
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
import com.goetyarcana.entity.SoulCantorEntity;

/**
 * 蚀魂咏者（goetyarcana:soul_cantor）。
 * 贴图：assets/goetyarcana/textures/entity/soul_cantor.png (64x64)
 */
public class SoulCantorModel extends EntityModel<SoulCantorEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "soul_cantor"), "main");

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart crownOrb;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart skirt;
    private final ModelPart soulOrb;

    public SoulCantorModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.head = this.body.getChild("head");
        this.crownOrb = this.head.getChild("crown_orb");
        this.rightArm = this.body.getChild("right_arm");
        this.leftArm = this.body.getChild("left_arm");
        this.soulOrb = this.leftArm.getChild("soul_orb");
        this.skirt = root.getChild("skirt");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition partDef = mesh.getRoot();

        // 修长黑影躯干
        PartDefinition body = partDef.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(16, 16)
                        .addBox(-4.0F, -13.0F, -2.5F, 8.0F, 13.0F, 5.0F, CubeDeformation.NONE),
                PartPose.offset(0.0F, 10.0F, 0.0F));

        // 兜帽铁面具 + 悬空苍白鬼火冠核
        PartDefinition head = body.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(0, 0)
                        .addBox(-3.5F, -8.0F, -3.5F, 7.0F, 8.0F, 7.0F),
                PartPose.offset(0.0F, -13.0F, 0.0F));
        head.addOrReplaceChild("crown_orb",
                CubeListBuilder.create()
                        .texOffs(34, 34)
                        .addBox(-1.5F, -3.0F, -1.5F, 3.0F, 3.0F, 3.0F),
                PartPose.offset(0.0F, -10.5F, 0.0F));

        // 悬浮残破长袍下摆
        partDef.addOrReplaceChild("skirt",
                CubeListBuilder.create()
                        .texOffs(0, 32)
                        .addBox(-4.5F, 0.0F, -3.0F, 9.0F, 11.0F, 6.0F),
                PartPose.offset(0.0F, 10.0F, 0.0F));

        // 右臂 + 铁骨引魂祭杖
        PartDefinition rightArm = body.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(24, 32)
                        .addBox(-3.0F, -1.5F, -2.0F, 3.0F, 12.0F, 4.0F),
                PartPose.offset(-4.0F, -11.5F, 0.0F));
        rightArm.addOrReplaceChild("staff",
                CubeListBuilder.create()
                        .texOffs(26, 36)
                        .addBox(-0.75F, -14.0F, -0.75F, 1.5F, 26.0F, 1.5F)
                        .texOffs(34, 34)
                        .addBox(-1.75F, -18.0F, -1.75F, 3.5F, 3.5F, 3.5F),
                PartPose.offset(-1.5F, 8.5F, -2.5F));

        // 左臂 + 悬浮续魂光球
        PartDefinition leftArm = body.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(24, 32)
                        .addBox(0.0F, -1.5F, -2.0F, 3.0F, 12.0F, 4.0F),
                PartPose.offset(4.0F, -11.5F, 0.0F));
        leftArm.addOrReplaceChild("soul_orb",
                CubeListBuilder.create()
                        .texOffs(34, 34)
                        .addBox(-1.5F, -1.5F, -1.5F, 3.0F, 3.0F, 3.0F),
                PartPose.offset(2.2F, 5.5F, -4.5F));

        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(SoulCantorEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        this.head.yRot = netHeadYaw * ((float) Math.PI / 180.0F);
        this.head.xRot = headPitch * ((float) Math.PI / 180.0F);
        float hover = Mth.sin(ageInTicks * 0.1F) * 0.85F;
        this.body.y = 10.0F + hover;
        this.skirt.y = 10.0F + hover;
        this.skirt.xRot = 0.08F + limbSwingAmount * 0.25F;
        this.crownOrb.y = -10.5F + Mth.sin(ageInTicks * 0.16F) * 0.7F;
        this.crownOrb.yRot = ageInTicks * 0.08F;
        this.soulOrb.y = 5.5F + Mth.cos(ageInTicks * 0.14F) * 0.8F;
        this.soulOrb.yRot = -ageInTicks * 0.1F;
        this.rightArm.xRot = -0.28F + Mth.sin(ageInTicks * 0.09F) * 0.08F;
        this.leftArm.xRot = -0.38F + Mth.cos(ageInTicks * 0.09F) * 0.08F;
        if (entity.isChanting()) {
            this.leftArm.xRot -= 0.95F;
            this.rightArm.xRot -= 0.55F;
        }
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight,
                               int packedOverlay, float red, float green, float blue, float alpha) {
        this.root.render(poseStack, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
