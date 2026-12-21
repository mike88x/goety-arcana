package com.goetyarcana.client.model;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.LunarHareEntity;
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

/**
 * LunarHare（goetyarcana:lunar_hare）— 陆地星绒月兔
 * 由 build_dream_phase2b_client_java.py 与 128x128 贴图同源生成，整数盒体尺寸杜绝 Box-UV 误差。
 */
public class LunarHareModel extends EntityModel<LunarHareEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "lunar_hare"), "main");

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart earL;
    private final ModelPart earR;

    public LunarHareModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.head = this.body.getChild("head");
        this.earL = this.head.getChild("ear_l");
        this.earR = this.head.getChild("ear_r");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition partDef = mesh.getRoot();
        PartDefinition body = partDef.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(1, 1).addBox(-3.0F, -3.0F, -4.0F, 6.0F, 5.0F, 8.0F)
                        .texOffs(63, 1).addBox(-1.0F, -2.0F, 4.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(98, 1).addBox(1.0F, 2.0F, -3.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(107, 1).addBox(-3.0F, 2.0F, -3.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(76, 1).addBox(1.0F, 2.0F, 1.0F, 2.0F, 2.0F, 3.0F)
                        .texOffs(87, 1).addBox(-3.0F, 2.0F, 1.0F, 2.0F, 2.0F, 3.0F)
                , PartPose.offset(0.0F, 20.0F, 0.0F));
        PartDefinition head = body.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(30, 1).addBox(-2.0F, -4.0F, -3.0F, 5.0F, 4.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, -2.0F, -4.0F, 0.04F, 0.0F, 0.0F));
        head.addOrReplaceChild("ear_l",
                CubeListBuilder.create()
                        .texOffs(49, 1).addBox(0.0F, -7.0F, 0.0F, 2.0F, 7.0F, 1.0F)
                , PartPose.offsetAndRotation(1.0F, -4.0F, -1.0F, -0.26F, 0.0F, -0.18F));
        head.addOrReplaceChild("ear_r",
                CubeListBuilder.create()
                        .texOffs(56, 1).addBox(-2.0F, -7.0F, 0.0F, 2.0F, 7.0F, 1.0F)
                , PartPose.offsetAndRotation(-1.0F, -4.0F, -1.0F, -0.34F, 0.0F, 0.22F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(LunarHareEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        this.body.resetPose();
        this.head.resetPose();
        this.earL.resetPose();
        this.earR.resetPose();
        this.head.yRot += netHeadYaw * ((float) Math.PI / 180.0F) * 0.75F;
        this.head.xRot += headPitch * ((float) Math.PI / 180.0F) * 0.55F;
        float hop = Mth.sin(limbSwing * 0.9F) * 0.25F * limbSwingAmount;
        this.body.xRot += hop;
        this.earL.xRot += Mth.sin(ageInTicks * 0.10F) * 0.08F + hop * 0.7F;
        this.earR.xRot += Mth.cos(ageInTicks * 0.10F) * 0.08F + hop * 0.7F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
