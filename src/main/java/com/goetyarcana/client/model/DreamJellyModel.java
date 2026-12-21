package com.goetyarcana.client.model;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.DreamJellyEntity;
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
 * DreamJelly（goetyarcana:dream_jelly）— 冥海上空半透明通体荧光水母
 * 由 build_dream_phase2b_client_java.py 与 128x128 贴图同源生成，整数盒体尺寸杜绝 Box-UV 误差。
 */
public class DreamJellyModel extends EntityModel<DreamJellyEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "dream_jelly"), "main");

    private final ModelPart root;
    private final ModelPart bell;
    private final ModelPart tFL;
    private final ModelPart tFR;
    private final ModelPart tBL;
    private final ModelPart tBR;
    private final ModelPart oralL;
    private final ModelPart oralR;

    public DreamJellyModel(ModelPart root) {
        this.root = root;
        this.bell = root.getChild("bell");
        this.tFL = this.bell.getChild("t_fl");
        this.tFR = this.bell.getChild("t_fr");
        this.tBL = this.bell.getChild("t_bl");
        this.tBR = this.bell.getChild("t_br");
        this.oralL = this.bell.getChild("oral_l");
        this.oralR = this.bell.getChild("oral_r");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition partDef = mesh.getRoot();
        PartDefinition bell = partDef.addOrReplaceChild("bell",
                CubeListBuilder.create()
                        .texOffs(1, 17).addBox(-3.0F, -7.0F, -3.0F, 6.0F, 2.0F, 6.0F)
                        .texOffs(1, 1).addBox(-5.0F, -5.0F, -5.0F, 10.0F, 5.0F, 10.0F)
                        .texOffs(76, 1).addBox(-4.0F, 0.0F, -4.0F, 8.0F, 1.0F, 8.0F)
                        .texOffs(26, 17).addBox(-2.0F, -4.0F, -2.0F, 4.0F, 4.0F, 4.0F)
                , PartPose.offset(0.0F, 10.0F, 0.0F));
        bell.addOrReplaceChild("t_fl",
                CubeListBuilder.create()
                        .texOffs(59, 1).addBox(0.0F, 0.0F, 0.0F, 1.0F, 10.0F, 1.0F)
                , PartPose.offsetAndRotation(3.0F, 1.0F, -3.0F, -0.05F, 0.0F, -0.06F));
        bell.addOrReplaceChild("t_fr",
                CubeListBuilder.create()
                        .texOffs(42, 1).addBox(-1.0F, 0.0F, 0.0F, 1.0F, 12.0F, 1.0F)
                , PartPose.offsetAndRotation(-3.0F, 1.0F, -3.0F, -0.08F, 0.0F, 0.05F));
        bell.addOrReplaceChild("t_bl",
                CubeListBuilder.create()
                        .texOffs(47, 1).addBox(0.0F, 0.0F, -1.0F, 1.0F, 11.0F, 1.0F)
                , PartPose.offsetAndRotation(3.0F, 1.0F, 3.0F, 0.06F, 0.0F, -0.05F));
        bell.addOrReplaceChild("t_br",
                CubeListBuilder.create()
                        .texOffs(71, 1).addBox(-1.0F, 0.0F, -1.0F, 1.0F, 9.0F, 1.0F)
                , PartPose.offsetAndRotation(-3.0F, 1.0F, 3.0F, 0.05F, 0.0F, 0.07F));
        bell.addOrReplaceChild("oral_l",
                CubeListBuilder.create()
                        .texOffs(64, 1).addBox(0.0F, 0.0F, -1.0F, 1.0F, 8.0F, 2.0F)
                , PartPose.offsetAndRotation(1.0F, 1.0F, 0.0F, 0.03F, 0.0F, -0.04F));
        bell.addOrReplaceChild("oral_r",
                CubeListBuilder.create()
                        .texOffs(52, 1).addBox(-1.0F, 0.0F, -1.0F, 1.0F, 9.0F, 2.0F)
                , PartPose.offsetAndRotation(-1.0F, 1.0F, 0.0F, -0.03F, 0.0F, 0.04F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(DreamJellyEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        this.bell.resetPose();
        this.tFL.resetPose();
        this.tFR.resetPose();
        this.tBL.resetPose();
        this.tBR.resetPose();
        this.oralL.resetPose();
        this.oralR.resetPose();
        float pulse = Mth.sin(ageInTicks * 0.09F);
        this.bell.y += pulse * 1.25F;
        float sway = Mth.sin(ageInTicks * 0.10F);
        this.tFL.xRot += Mth.sin(ageInTicks * 0.08F) * 0.12F;
        this.tFL.zRot += sway * 0.08F;
        this.tFR.xRot += Mth.cos(ageInTicks * 0.09F) * 0.13F;
        this.tFR.zRot -= sway * 0.09F;
        this.tBL.xRot += Mth.sin(ageInTicks * 0.085F + 1.4F) * 0.12F;
        this.tBR.xRot += Mth.cos(ageInTicks * 0.085F + 1.4F) * 0.14F;
        this.oralL.xRot += Mth.sin(ageInTicks * 0.095F + 0.7F) * 0.16F;
        this.oralR.xRot += Mth.cos(ageInTicks * 0.095F + 0.7F) * 0.16F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
