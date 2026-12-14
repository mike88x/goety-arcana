package com.goetyarcana.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * 「凛冬寒晶杖（Rimecaster Glacial Staff）」原生 3D 手持模型（64x64）。
 */
public class RimecasterStaffModel extends Model {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation("goetyarcana", "rimecaster_staff"), "main");

    private final ModelPart root;
    private final ModelPart crystalCore;
    private final ModelPart haloA;
    private final ModelPart haloB;

    public RimecasterStaffModel(ModelPart root) {
        super(RenderType::entityTranslucent);
        this.root = root;
        this.crystalCore = root.getChild("crystal_core");
        this.haloA = root.getChild("halo_shard_a");
        this.haloB = root.getChild("halo_shard_b");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        root.addOrReplaceChild("shaft",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.0F, -18.0F, -1.0F, 2.0F, 30.0F, 2.0F, new CubeDeformation(-0.22F)),
                PartPose.ZERO);

        root.addOrReplaceChild("collar_ring",
                CubeListBuilder.create().texOffs(8, 12).addBox(-2.0F, -17.5F, -2.0F, 4.0F, 2.0F, 4.0F),
                PartPose.ZERO);

        root.addOrReplaceChild("claw_base",
                CubeListBuilder.create().texOffs(8, 0).addBox(-2.5F, -21.0F, -2.5F, 5.0F, 3.0F, 5.0F),
                PartPose.ZERO);

        root.addOrReplaceChild("claw_prong_l",
                CubeListBuilder.create().texOffs(28, 0).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 2.0F),
                PartPose.offsetAndRotation(2.4F, -20.0F, 0.0F, 0.0F, 0.0F, 0.25F));

        root.addOrReplaceChild("claw_prong_r",
                CubeListBuilder.create().texOffs(28, 0).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 2.0F),
                PartPose.offsetAndRotation(-2.4F, -20.0F, 0.0F, 0.0F, 0.0F, -0.25F));

        root.addOrReplaceChild("crystal_core",
                CubeListBuilder.create().texOffs(36, 0).addBox(-2.0F, -3.5F, -2.0F, 4.0F, 7.0F, 4.0F),
                PartPose.offset(0.0F, -25.0F, 0.0F));

        root.addOrReplaceChild("halo_shard_a",
                CubeListBuilder.create().texOffs(24, 12).addBox(-1.0F, -2.0F, -0.5F, 2.0F, 4.0F, 1.0F),
                PartPose.offset(4.2F, -25.0F, 0.0F));

        root.addOrReplaceChild("halo_shard_b",
                CubeListBuilder.create().texOffs(24, 12).addBox(-1.0F, -2.0F, -0.5F, 2.0F, 4.0F, 1.0F),
                PartPose.offset(-4.2F, -25.0F, 0.0F));

        root.addOrReplaceChild("bottom_spike",
                CubeListBuilder.create().texOffs(52, 0).addBox(-1.0F, 11.5F, -1.0F, 2.0F, 5.0F, 2.0F),
                PartPose.ZERO);

        return LayerDefinition.create(mesh, 64, 64);
    }

    public void setupSpin(float timeTicks) {
        this.crystalCore.yRot = timeTicks * 0.07F;
        this.haloA.y = -25.0F + (float) Math.sin(timeTicks * 0.14F) * 0.8F;
        this.haloB.y = -25.0F - (float) Math.sin(timeTicks * 0.14F) * 0.8F;
        this.haloA.yRot = timeTicks * 0.09F;
        this.haloB.yRot = -timeTicks * 0.09F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight,
                               int packedOverlay, float red, float green, float blue, float alpha) {
        this.root.render(poseStack, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
