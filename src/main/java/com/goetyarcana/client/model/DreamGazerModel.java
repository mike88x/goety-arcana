package com.goetyarcana.client.model;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.DreamGazerEntity;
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
 * DreamGazer（goetyarcana:dream_gazer）— 纯悬空无血量异象
 * 由 build_dream_phase2b_client_java.py 与 128x128 贴图同源生成，整数盒体尺寸杜绝 Box-UV 误差。
 */
public class DreamGazerModel extends EntityModel<DreamGazerEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "dream_gazer"), "main");

    private final ModelPart root;
    private float fade = 1F;
    private final ModelPart core;
    private final ModelPart ringA;
    private final ModelPart shardA1;
    private final ModelPart ringB;
    private final ModelPart shardB1;
    private final ModelPart shardB2;
    private final ModelPart ringC;
    private final ModelPart float1;
    private final ModelPart float2;
    private final ModelPart float3;
    private final ModelPart float4;
    private final ModelPart float5;
    private final ModelPart float6;

    public DreamGazerModel(ModelPart root) {
        this.root = root;
        this.core = root.getChild("core");
        this.ringA = root.getChild("ring_a");
        this.shardA1 = this.ringA.getChild("shard_a1");
        this.ringB = root.getChild("ring_b");
        this.shardB1 = this.ringB.getChild("shard_b1");
        this.shardB2 = this.ringB.getChild("shard_b2");
        this.ringC = root.getChild("ring_c");
        this.float1 = root.getChild("float_1");
        this.float2 = root.getChild("float_2");
        this.float3 = root.getChild("float_3");
        this.float4 = root.getChild("float_4");
        this.float5 = root.getChild("float_5");
        this.float6 = root.getChild("float_6");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition partDef = mesh.getRoot();
        partDef.addOrReplaceChild("core",
                CubeListBuilder.create()
                        .texOffs(42, 1).addBox(-4.0F, -5.0F, -4.0F, 8.0F, 10.0F, 8.0F)
                        .texOffs(114, 22).addBox(-2.0F, -8.0F, -1.0F, 3.0F, 3.0F, 3.0F)
                        .texOffs(21, 37).addBox(1.0F, 5.0F, -2.0F, 3.0F, 2.0F, 3.0F)
                , PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, 0.04F, -0.06F, 0.08F));
        PartDefinition ring_a = partDef.addOrReplaceChild("ring_a",
                CubeListBuilder.create()
                        .texOffs(61, 37).addBox(-11.0F, -1.0F, -11.0F, 22.0F, 2.0F, 2.0F)
                        .texOffs(1, 44).addBox(-11.0F, -1.0F, 9.0F, 14.0F, 2.0F, 2.0F)
                        .texOffs(1, 1).addBox(-11.0F, -1.0F, -9.0F, 2.0F, 2.0F, 18.0F)
                        .texOffs(30, 22).addBox(9.0F, -1.0F, -9.0F, 2.0F, 2.0F, 11.0F)
                , PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, 0.42F, 0.25F, -0.58F));
        ring_a.addOrReplaceChild("shard_a1",
                CubeListBuilder.create()
                        .texOffs(103, 22).addBox(-2.0F, -3.0F, -1.0F, 4.0F, 6.0F, 1.0F)
                , PartPose.offsetAndRotation(10.0F, 0.0F, 7.0F, 0.35F, 0.6F, 0.22F));
        PartDefinition ring_b = partDef.addOrReplaceChild("ring_b",
                CubeListBuilder.create()
                        .texOffs(67, 44).addBox(-9.0F, -1.0F, -9.0F, 11.0F, 1.0F, 2.0F)
                        .texOffs(94, 44).addBox(3.0F, -1.0F, 7.0F, 6.0F, 1.0F, 2.0F)
                        .texOffs(75, 1).addBox(-9.0F, -1.0F, -7.0F, 2.0F, 1.0F, 16.0F)
                        .texOffs(57, 22).addBox(7.0F, -1.0F, -3.0F, 2.0F, 1.0F, 10.0F)
                , PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, -0.78F, -0.42F, 0.94F));
        ring_b.addOrReplaceChild("shard_b1",
                CubeListBuilder.create()
                        .texOffs(12, 37).addBox(-2.0F, -2.0F, -1.0F, 3.0F, 5.0F, 1.0F)
                , PartPose.offsetAndRotation(-8.0F, 1.0F, -8.0F, -0.3F, -0.5F, 0.8F));
        ring_b.addOrReplaceChild("shard_b2",
                CubeListBuilder.create()
                        .texOffs(1, 37).addBox(-1.0F, -4.0F, -1.0F, 3.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(6.0F, -3.0F, 5.0F, 0.6F, 0.2F, -0.4F));
        partDef.addOrReplaceChild("ring_c",
                CubeListBuilder.create()
                        .texOffs(1, 49).addBox(-7.0F, -1.0F, -7.0F, 14.0F, 1.0F, 1.0F)
                        .texOffs(32, 49).addBox(-7.0F, -1.0F, 6.0F, 8.0F, 1.0F, 1.0F)
                        .texOffs(82, 22).addBox(-7.0F, -1.0F, -6.0F, 1.0F, 1.0F, 9.0F)
                        .texOffs(1, 22).addBox(6.0F, -1.0F, -6.0F, 1.0F, 1.0F, 13.0F)
                , PartPose.offsetAndRotation(2.0F, 9.0F, -1.0F, 1.12F, 0.55F, 0.34F));
        partDef.addOrReplaceChild("float_1",
                CubeListBuilder.create()
                        .texOffs(54, 37).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 4.0F, 1.0F)
                , PartPose.offsetAndRotation(-11.0F, 5.0F, 4.0F, 0.28F, -0.55F, 0.42F));
        partDef.addOrReplaceChild("float_2",
                CubeListBuilder.create()
                        .texOffs(34, 37).addBox(-2.0F, -2.0F, -1.0F, 4.0F, 4.0F, 1.0F)
                , PartPose.offsetAndRotation(11.0F, 14.0F, -3.0F, -0.45F, 0.48F, -0.32F));
        partDef.addOrReplaceChild("float_3",
                CubeListBuilder.create()
                        .texOffs(58, 44).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 3.0F, 1.0F)
                , PartPose.offsetAndRotation(-7.0F, 2.0F, -6.0F, 0.62F, 0.3F, -0.5F));
        partDef.addOrReplaceChild("float_4",
                CubeListBuilder.create()
                        .texOffs(45, 37).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(8.0F, 3.0F, 5.0F, -0.36F, -0.65F, 0.4F));
        partDef.addOrReplaceChild("float_5",
                CubeListBuilder.create()
                        .texOffs(34, 44).addBox(-2.0F, -1.0F, -1.0F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(-9.0F, 16.0F, -2.0F, 0.5F, 0.4F, 0.72F));
        partDef.addOrReplaceChild("float_6",
                CubeListBuilder.create()
                        .texOffs(47, 44).addBox(-1.0F, -1.0F, -1.0F, 3.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(6.0F, 17.0F, 6.0F, -0.58F, 0.22F, -0.64F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(DreamGazerEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        this.fade = entity.getFadeAlpha();
        this.core.resetPose();
        this.ringA.resetPose();
        this.shardA1.resetPose();
        this.ringB.resetPose();
        this.shardB1.resetPose();
        this.shardB2.resetPose();
        this.ringC.resetPose();
        this.float1.resetPose();
        this.float2.resetPose();
        this.float3.resetPose();
        this.float4.resetPose();
        this.float5.resetPose();
        this.float6.resetPose();
        float stare = Mth.clamp(entity.getStareIntensity(), 0.0F, 1.0F);
        float bob = Mth.sin(ageInTicks * 0.085F) * 1.15F;
        float jitter = stare * 0.09F;
        this.core.y += bob;
        this.core.yRot += netHeadYaw * ((float) Math.PI / 180.0F) * 0.45F + Mth.sin(ageInTicks * 0.72F) * jitter;
        this.core.xRot += headPitch * ((float) Math.PI / 180.0F) * 0.35F + Mth.cos(ageInTicks * 0.61F) * jitter;

        // 三组碎晶框按非整数倍速异轴混乱自转，注视越久转速越躁动
        float spd = 1.0F + stare * 2.4F;
        this.ringA.y += bob * 0.85F;
        this.ringA.xRot += ageInTicks * 0.023F * spd;
        this.ringA.yRot += ageInTicks * 0.037F * spd;
        this.ringA.zRot += ageInTicks * 0.014F * spd;

        this.ringB.y += bob * 1.05F;
        this.ringB.xRot -= ageInTicks * 0.029F * spd;
        this.ringB.yRot += ageInTicks * 0.019F * spd;
        this.ringB.zRot -= ageInTicks * 0.041F * spd;

        this.ringC.y += bob * 0.75F;
        this.ringC.xRot += ageInTicks * 0.043F * spd;
        this.ringC.yRot -= ageInTicks * 0.031F * spd;

        // 6 块外围悬浮镜片各自独立缓慢错相漂浮
        this.float1.y += Mth.sin(ageInTicks * 0.11F + 0.4F) * 1.4F;
        this.float2.y += Mth.sin(ageInTicks * 0.09F + 1.9F) * 1.6F;
        this.float3.y += Mth.sin(ageInTicks * 0.13F + 3.1F) * 1.3F;
        this.float4.y += Mth.sin(ageInTicks * 0.10F + 4.2F) * 1.5F;
        this.float5.y += Mth.sin(ageInTicks * 0.12F + 2.3F) * 1.4F;
        this.float6.y += Mth.sin(ageInTicks * 0.08F + 5.0F) * 1.6F;
        this.float1.yRot += ageInTicks * 0.04F * spd;
        this.float2.yRot -= ageInTicks * 0.035F * spd;
        this.float3.zRot += ageInTicks * 0.03F * spd;
        this.float4.xRot += ageInTicks * 0.032F * spd;
        this.float5.yRot += ageInTicks * 0.028F * spd;
        this.float6.zRot -= ageInTicks * 0.045F * spd;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha * fade);
    }
}
