package com.goetyarcana.client.model;

import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * 「凛冬冰刺（Glacier Spike）」原生 3D 突刺模型（32x32）。
 */
public class GlacierSpikeModel<T extends Entity> extends HierarchicalModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation("goetyarcana", "glacier_spike"), "main");

    private final ModelPart root;
    private final ModelPart spikeGroup;

    public GlacierSpikeModel(ModelPart root) {
        this.root = root;
        this.spikeGroup = root.getChild("spike_group");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        PartDefinition group = root.addOrReplaceChild("spike_group",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-3.5F, -4.0F, -3.5F, 7.0F, 4.0F, 7.0F),
                PartPose.ZERO);

        group.addOrReplaceChild("main_spike",
                CubeListBuilder.create().texOffs(0, 12).addBox(-2.0F, -16.0F, -2.0F, 4.0F, 14.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.14F, 0.0F, 0.08F));

        group.addOrReplaceChild("sub_spike_a",
                CubeListBuilder.create().texOffs(16, 12).addBox(-1.0F, -9.0F, -1.0F, 2.0F, 8.0F, 2.0F),
                PartPose.offsetAndRotation(2.2F, 0.0F, 1.5F, -0.28F, 0.3F, 0.32F));

        group.addOrReplaceChild("sub_spike_b",
                CubeListBuilder.create().texOffs(16, 12).addBox(-1.0F, -9.0F, -1.0F, 2.0F, 8.0F, 2.0F),
                PartPose.offsetAndRotation(-2.2F, 0.0F, -1.5F, 0.22F, -0.4F, -0.35F));

        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    public ModelPart root() {
        return this.root;
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        this.spikeGroup.yRot = (entity.getId() % 7) * 0.45F;
    }
}
