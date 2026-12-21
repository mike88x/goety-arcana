package com.goetyarcana.client.model;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.DreamMantaEntity;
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
 * DreamManta（goetyarcana:dream_manta）— 宽翼展天空功能坐骑
 * 由 build_dream_phase2b_client_java.py 与 128x128 贴图同源生成，整数盒体尺寸杜绝 Box-UV 误差。
 */
public class DreamMantaModel extends EntityModel<DreamMantaEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "dream_manta"), "main");

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart cephalicL;
    private final ModelPart cephalicR;
    private final ModelPart wingLIn;
    private final ModelPart wingLOut;
    private final ModelPart wingRIn;
    private final ModelPart wingROut;
    private final ModelPart tail1;
    private final ModelPart tail2;
    private final ModelPart streamerL;
    private final ModelPart streamerR;

    public DreamMantaModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.cephalicL = this.body.getChild("cephalic_l");
        this.cephalicR = this.body.getChild("cephalic_r");
        this.wingLIn = this.body.getChild("wing_l_in");
        this.wingLOut = this.wingLIn.getChild("wing_l_out");
        this.wingRIn = this.body.getChild("wing_r_in");
        this.wingROut = this.wingRIn.getChild("wing_r_out");
        this.tail1 = this.body.getChild("tail_1");
        this.tail2 = this.tail1.getChild("tail_2");
        this.streamerL = this.body.getChild("streamer_l");
        this.streamerR = this.body.getChild("streamer_r");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition partDef = mesh.getRoot();
        PartDefinition body = partDef.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(1, 1).addBox(-6.0F, -2.0F, -9.0F, 12.0F, 4.0F, 18.0F)
                        .texOffs(1, 53).addBox(-4.0F, -3.0F, -5.0F, 8.0F, 1.0F, 9.0F)
                , PartPose.offset(0.0F, 14.0F, 0.0F));
        body.addOrReplaceChild("cephalic_l",
                CubeListBuilder.create()
                        .texOffs(36, 53).addBox(-1.0F, -1.0F, -5.0F, 3.0F, 2.0F, 5.0F)
                , PartPose.offsetAndRotation(5.0F, 0.0F, -9.0F, 0.08F, 0.24F, -0.06F));
        body.addOrReplaceChild("cephalic_r",
                CubeListBuilder.create()
                        .texOffs(53, 53).addBox(-2.0F, -1.0F, -5.0F, 3.0F, 2.0F, 5.0F)
                , PartPose.offsetAndRotation(-5.0F, 0.0F, -9.0F, 0.08F, -0.24F, 0.06F));
        PartDefinition wing_l_in = body.addOrReplaceChild("wing_l_in",
                CubeListBuilder.create()
                        .texOffs(62, 1).addBox(0.0F, -1.0F, -7.0F, 10.0F, 2.0F, 14.0F)
                , PartPose.offsetAndRotation(6.0F, -1.0F, -1.0F, 0.0F, -0.06F, -0.1F));
        wing_l_in.addOrReplaceChild("wing_l_out",
                CubeListBuilder.create()
                        .texOffs(1, 41).addBox(0.0F, -1.0F, -5.0F, 8.0F, 1.0F, 10.0F)
                , PartPose.offsetAndRotation(10.0F, 0.0F, 1.0F, 0.0F, -0.1F, -0.2F));
        PartDefinition wing_r_in = body.addOrReplaceChild("wing_r_in",
                CubeListBuilder.create()
                        .texOffs(1, 24).addBox(-10.0F, -1.0F, -7.0F, 10.0F, 2.0F, 14.0F)
                , PartPose.offsetAndRotation(-6.0F, -1.0F, -1.0F, 0.0F, 0.06F, 0.1F));
        wing_r_in.addOrReplaceChild("wing_r_out",
                CubeListBuilder.create()
                        .texOffs(38, 41).addBox(-8.0F, -1.0F, -5.0F, 8.0F, 1.0F, 10.0F)
                , PartPose.offsetAndRotation(-10.0F, 0.0F, 1.0F, 0.0F, 0.1F, 0.2F));
        PartDefinition tail_1 = body.addOrReplaceChild("tail_1",
                CubeListBuilder.create()
                        .texOffs(50, 24).addBox(-1.0F, -1.0F, 0.0F, 2.0F, 2.0F, 10.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 9.0F, -0.06F, 0.0F, 0.0F));
        tail_1.addOrReplaceChild("tail_2",
                CubeListBuilder.create()
                        .texOffs(75, 41).addBox(-1.0F, 0.0F, 0.0F, 1.0F, 1.0F, 10.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 10.0F, -0.1F, 0.0F, 0.0F));
        body.addOrReplaceChild("streamer_l",
                CubeListBuilder.create()
                        .texOffs(75, 24).addBox(-1.0F, 0.0F, 0.0F, 1.0F, 1.0F, 11.0F)
                , PartPose.offsetAndRotation(4.0F, 1.0F, 9.0F, -0.1F, 0.16F, -0.08F));
        body.addOrReplaceChild("streamer_r",
                CubeListBuilder.create()
                        .texOffs(100, 24).addBox(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 11.0F)
                , PartPose.offsetAndRotation(-4.0F, 1.0F, 9.0F, -0.1F, -0.16F, 0.08F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(DreamMantaEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        this.body.resetPose();
        this.cephalicL.resetPose();
        this.cephalicR.resetPose();
        this.wingLIn.resetPose();
        this.wingLOut.resetPose();
        this.wingRIn.resetPose();
        this.wingROut.resetPose();
        this.tail1.resetPose();
        this.tail2.resetPose();
        this.streamerL.resetPose();
        this.streamerR.resetPose();
        boolean gliding = entity.isGliding();
        float speed = gliding ? 0.095F : 0.18F;
        float amp = gliding ? 0.16F : 0.34F;
        float phase = ageInTicks * speed;

        this.body.y += Mth.sin(phase) * (gliding ? 0.55F : 0.85F);
        // 左右两级大翼带相位差优雅扇动
        float innerFlap = Mth.sin(phase) * amp;
        float outerFlap = Mth.sin(phase - 0.85F) * (amp * 1.25F);
        this.wingLIn.zRot -= innerFlap;
        this.wingLOut.zRot -= outerFlap;
        this.wingRIn.zRot += innerFlap;
        this.wingROut.zRot += outerFlap;

        // 头鳍轻微呼吸起伏
        this.cephalicL.xRot += Mth.sin(phase + 0.5F) * 0.08F;
        this.cephalicR.xRot += Mth.sin(phase + 0.5F) * 0.08F;

        // 主尾与双侧飘带柔和波浪拖曳
        this.tail1.yRot += Mth.sin(ageInTicks * 0.14F) * 0.10F;
        this.tail1.xRot += Mth.cos(ageInTicks * 0.12F) * 0.08F;
        this.tail2.yRot += Mth.sin(ageInTicks * 0.14F - 0.8F) * 0.14F;
        this.streamerL.yRot += Mth.sin(ageInTicks * 0.13F + 0.4F) * 0.12F;
        this.streamerR.yRot += Mth.cos(ageInTicks * 0.13F + 0.4F) * 0.12F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
