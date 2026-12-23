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
        float hide = Mth.clamp(entity.getHideProgress(Mth.clamp(ageInTicks - entity.tickCount, 0.0F, 1.0F)), 0.0F, 1.0F);
        float moveScale = 1.0F - hide;
        float glide = Mth.sin(ageInTicks * 0.12F) * (0.25F + limbSwingAmount * 0.35F) * moveScale;
        this.shell.xRot += glide * 0.05F;
        this.stalkL.xRot += Mth.sin(ageInTicks * 0.09F) * 0.12F * moveScale;
        this.stalkL.zRot += Mth.cos(ageInTicks * 0.07F) * 0.08F * moveScale;
        this.stalkR.xRot += Mth.cos(ageInTicks * 0.09F) * 0.12F * moveScale;
        this.stalkR.zRot -= Mth.sin(ageInTicks * 0.07F) * 0.08F * moveScale;
        if (hide > 0.001F) {
            float fx = Mth.lerp(hide, 1.0F, 0.80F);
            float fy = Mth.lerp(hide, 1.0F, 0.55F);
            float fz = Mth.lerp(hide, 1.0F, 0.48F);
            this.foot.xScale = fx;
            this.foot.yScale = fy;
            this.foot.zScale = fz;
            this.foot.y += hide * 1.1F;
            this.foot.z += hide * 1.2F;
            this.shell.xScale = 1.0F / fx;
            this.shell.yScale = 1.0F / fy;
            this.shell.zScale = 1.0F / fz;
            this.shell.y += hide * 1.2F;
            this.shell.z -= hide * 0.9F;
            this.shell.xRot += hide * 0.22F;
            float stScale = Mth.lerp(hide, 1.0F, 0.12F);
            this.stalkL.y += hide * 2.2F;
            this.stalkL.z += hide * 3.8F;
            this.stalkL.xRot = Mth.lerp(hide, this.stalkL.xRot, -1.4F);
            this.stalkL.xScale = stScale;
            this.stalkL.yScale = stScale;
            this.stalkL.zScale = stScale;
            this.stalkR.y += hide * 2.2F;
            this.stalkR.z += hide * 3.8F;
            this.stalkR.xRot = Mth.lerp(hide, this.stalkR.xRot, -1.4F);
            this.stalkR.xScale = stScale;
            this.stalkR.yScale = stScale;
            this.stalkR.zScale = stScale;
        } else {
            this.foot.xScale = 1.0F;
            this.foot.yScale = 1.0F;
            this.foot.zScale = 1.0F;
            this.shell.xScale = 1.0F;
            this.shell.yScale = 1.0F;
            this.shell.zScale = 1.0F;
            this.stalkL.xScale = 1.0F;
            this.stalkL.yScale = 1.0F;
            this.stalkL.zScale = 1.0F;
            this.stalkR.xScale = 1.0F;
            this.stalkR.yScale = 1.0F;
            this.stalkR.zScale = 1.0F;
        }
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
