package com.goetyarcana.client.model;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.DreamMimicEntity;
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

/**
 * 百相模仿者「无相镜核」同源 Box-UV 模型（64x64）。
 */
public class DreamMimicModel extends EntityModel<DreamMimicEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "dream_mimic"), "main");

    private final ModelPart root;
    private final ModelPart core;
    private final ModelPart ringA;
    private final ModelPart ringB;
    private final ModelPart shardL;
    private final ModelPart shardR;

    public DreamMimicModel(ModelPart root) {
        this.root = root;
        this.core = root.getChild("core");
        this.ringA = root.getChild("outer_ring_a");
        this.ringB = root.getChild("outer_ring_b");
        this.shardL = root.getChild("shard_l");
        this.shardR = root.getChild("shard_r");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition partDef = mesh.getRoot();
        partDef.addOrReplaceChild("core",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-4.0F, -4.0F, -4.0F, 8.0F, 8.0F, 8.0F)
                , PartPose.offsetAndRotation(0.0F, 12.0F, 0.0F, 0.05F, 0.00F, 0.04F));
        partDef.addOrReplaceChild("outer_ring_a",
                CubeListBuilder.create()
                        .texOffs(0, 17).addBox(-8.0F, -1.0F, -8.0F, 16.0F, 2.0F, 2.0F)
                        .texOffs(0, 22).addBox(-8.0F, -1.0F, 6.0F, 16.0F, 2.0F, 2.0F)
                        .texOffs(0, 27).addBox(-8.0F, -1.0F, -6.0F, 2.0F, 2.0F, 12.0F)
                        .texOffs(30, 27).addBox(6.0F, -1.0F, -6.0F, 2.0F, 2.0F, 12.0F)
                , PartPose.offsetAndRotation(0.0F, 12.0F, 0.0F, 0.38F, 0.25F, -0.45F));
        partDef.addOrReplaceChild("outer_ring_b",
                CubeListBuilder.create()
                        .texOffs(33, 0).addBox(-6.0F, -1.0F, -6.0F, 12.0F, 1.0F, 1.0F)
                        .texOffs(33, 3).addBox(-6.0F, -1.0F, 5.0F, 12.0F, 1.0F, 1.0F)
                        .texOffs(33, 6).addBox(-6.0F, -1.0F, -5.0F, 1.0F, 1.0F, 10.0F)
                        .texOffs(33, 18).addBox(5.0F, -1.0F, -5.0F, 1.0F, 1.0F, 10.0F)
                , PartPose.offsetAndRotation(0.0F, 12.0F, 0.0F, -0.52F, -0.35F, 0.62F));
        partDef.addOrReplaceChild("shard_l",
                CubeListBuilder.create()
                        .texOffs(0, 42).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 6.0F, 2.0F)
                , PartPose.offsetAndRotation(-7.5F, 9.0F, 1.5F, 0.22F, 0.35F, 0.35F));
        partDef.addOrReplaceChild("shard_r",
                CubeListBuilder.create()
                        .texOffs(10, 42).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 6.0F, 2.0F)
                , PartPose.offsetAndRotation(7.5F, 14.0F, -1.5F, -0.25F, -0.40F, -0.30F));
        partDef.addOrReplaceChild("drape_back",
                CubeListBuilder.create()
                        .texOffs(20, 42).addBox(-4.0F, 0.0F, 0.0F, 8.0F, 7.0F, 1.0F)
                        .texOffs(40, 42).addBox(-2.0F, 7.0F, 0.0F, 4.0F, 3.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 15.0F, 4.5F, 0.22F, 0.00F, 0.00F));
        partDef.addOrReplaceChild("eye_crest",
                CubeListBuilder.create()
                        .texOffs(0, 52).addBox(-2.0F, -1.0F, -2.0F, 4.0F, 2.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, 6.0F, 0.0F, 0.00F, 0.00F, 0.00F));
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(DreamMimicEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        this.core.resetPose();
        this.ringA.resetPose();
        this.ringB.resetPose();
        this.shardL.resetPose();
        this.shardR.resetPose();
        float boost = 1.0F + (entity.getShiftTicks() > 0 ? 3.5F : 0.0F);
        float bob = Mth.sin(ageInTicks * 0.1F) * 1.1F;
        this.core.y += bob;
        this.core.yRot += netHeadYaw * ((float) Math.PI / 180.0F) * 0.5F;
        this.ringA.y += bob * 0.8F;
        this.ringA.yRot += ageInTicks * 0.04F * boost;
        this.ringA.xRot += ageInTicks * 0.025F * boost;
        this.ringB.y += bob * 0.9F;
        this.ringB.zRot -= ageInTicks * 0.048F * boost;
        this.ringB.yRot -= ageInTicks * 0.032F * boost;
        this.shardL.y += Mth.sin(ageInTicks * 0.13F + 1.0F) * 1.3F;
        this.shardR.y += Mth.sin(ageInTicks * 0.13F + 3.2F) * 1.3F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
