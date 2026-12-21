package com.goetyarcana.client.model;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.LunarSnailEntity;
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
 * LunarSnail（goetyarcana:lunar_snail）— 陆地螺旋紫晶梦蜗
 * 由 build_dream_phase2b_client_java.py 与 128x128 贴图同源生成，整数盒体尺寸杜绝 Box-UV 误差。
 */
public class LunarSnailModel extends EntityModel<LunarSnailEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "lunar_snail"), "main");

    private final ModelPart root;
    private final ModelPart foot;
    private final ModelPart stalkL;
    private final ModelPart stalkR;
    private final ModelPart shell;

    public LunarSnailModel(ModelPart root) {
        this.root = root;
        this.foot = root.getChild("foot");
        this.stalkL = this.foot.getChild("stalk_l");
        this.stalkR = this.foot.getChild("stalk_r");
        this.shell = this.foot.getChild("shell");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition partDef = mesh.getRoot();
        PartDefinition foot = partDef.addOrReplaceChild("foot",
                CubeListBuilder.create()
                        .texOffs(26, 1).addBox(-2.0F, 0.0F, -4.0F, 4.0F, 2.0F, 9.0F)
                        .texOffs(88, 1).addBox(-2.0F, -1.0F, -5.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offset(0.0F, 22.0F, 0.0F));
        foot.addOrReplaceChild("stalk_l",
                CubeListBuilder.create()
                        .texOffs(78, 1).addBox(0.0F, -4.0F, 0.0F, 1.0F, 4.0F, 1.0F)
                        .texOffs(112, 1).addBox(0.0F, -5.0F, 0.0F, 1.0F, 1.0F, 1.0F)
                , PartPose.offsetAndRotation(1.0F, -1.0F, -4.0F, 0.36F, 0.0F, -0.22F));
        foot.addOrReplaceChild("stalk_r",
                CubeListBuilder.create()
                        .texOffs(83, 1).addBox(-1.0F, -4.0F, 0.0F, 1.0F, 4.0F, 1.0F)
                        .texOffs(117, 1).addBox(-1.0F, -5.0F, 0.0F, 1.0F, 1.0F, 1.0F)
                , PartPose.offsetAndRotation(-1.0F, -1.0F, -4.0F, 0.36F, 0.0F, 0.22F));
        foot.addOrReplaceChild("shell",
                CubeListBuilder.create()
                        .texOffs(1, 1).addBox(-3.0F, -4.0F, -3.0F, 6.0F, 6.0F, 6.0F)
                        .texOffs(53, 1).addBox(-4.0F, -3.0F, -2.0F, 8.0F, 4.0F, 4.0F)
                        .texOffs(101, 1).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 1.0F, 3.0F)
                , PartPose.offsetAndRotation(0.0F, -2.0F, 1.0F, -0.1F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(LunarSnailEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        this.foot.resetPose();
        this.stalkL.resetPose();
        this.stalkR.resetPose();
        this.shell.resetPose();
        float glide = Mth.sin(ageInTicks * 0.12F) * (0.25F + limbSwingAmount * 0.35F);
        this.shell.xRot += glide * 0.05F;
        this.stalkL.xRot += Mth.sin(ageInTicks * 0.09F) * 0.12F;
        this.stalkL.zRot += Mth.cos(ageInTicks * 0.07F) * 0.08F;
        this.stalkR.xRot += Mth.cos(ageInTicks * 0.09F) * 0.12F;
        this.stalkR.zRot -= Mth.sin(ageInTicks * 0.07F) * 0.08F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
