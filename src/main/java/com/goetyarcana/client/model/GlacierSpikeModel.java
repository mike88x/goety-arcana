package com.goetyarcana.client.model;

import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * 「凛冬冰刺（Glacier Spike）」原生 3D 突刺簇模型（32x32）。
 * <p>粗壮主刺配三向斜插副刺簇，配合 1.75 倍高度缩放直达 ~2.5 格凛冽突刺体量。</p>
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

        // 主刺通过 CubeDeformation 拉升至 20.0F 高，顶部接两级收窄锐利锥尖
        PartDefinition mainSpike = group.addOrReplaceChild("main_spike",
                CubeListBuilder.create().texOffs(0, 12).addBox(-2.0F, -17.0F, -2.0F, 4.0F, 14.0F, 4.0F,
                        new CubeDeformation(0.0F, 3.0F, 0.0F)),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.10F, 0.0F, 0.06F));
        mainSpike.addOrReplaceChild("main_tip_mid",
                CubeListBuilder.create().texOffs(16, 12).addBox(-1.2F, -4.2F, -1.2F, 2.4F, 4.5F, 2.4F),
                PartPose.offset(0.0F, -20.0F, 0.0F));
        mainSpike.addOrReplaceChild("main_tip_top",
                CubeListBuilder.create().texOffs(16, 12).addBox(-0.6F, -3.8F, -0.6F, 1.2F, 4.0F, 1.2F),
                PartPose.offset(0.0F, -24.2F, 0.0F));

        CubeDeformation subStretch = new CubeDeformation(0.2F, 1.5F, 0.2F);
        PartDefinition subA = group.addOrReplaceChild("sub_spike_a",
                CubeListBuilder.create().texOffs(16, 12).addBox(-1.0F, -9.5F, -1.0F, 2.0F, 8.0F, 2.0F, subStretch),
                PartPose.offsetAndRotation(2.4F, 0.0F, 1.6F, -0.32F, 0.35F, 0.36F));
        subA.addOrReplaceChild("sub_tip_a",
                CubeListBuilder.create().texOffs(16, 12).addBox(-0.5F, -3.2F, -0.5F, 1.0F, 3.5F, 1.0F),
                PartPose.offset(0.0F, -11.0F, 0.0F));

        PartDefinition subB = group.addOrReplaceChild("sub_spike_b",
                CubeListBuilder.create().texOffs(16, 12).addBox(-1.0F, -9.5F, -1.0F, 2.0F, 8.0F, 2.0F, subStretch),
                PartPose.offsetAndRotation(-2.4F, 0.0F, -1.6F, 0.26F, -0.45F, -0.38F));
        subB.addOrReplaceChild("sub_tip_b",
                CubeListBuilder.create().texOffs(16, 12).addBox(-0.5F, -3.2F, -0.5F, 1.0F, 3.5F, 1.0F),
                PartPose.offset(0.0F, -11.0F, 0.0F));

        PartDefinition subC = group.addOrReplaceChild("sub_spike_c",
                CubeListBuilder.create().texOffs(16, 12).addBox(-1.0F, -9.0F, -1.0F, 2.0F, 8.0F, 2.0F, subStretch),
                PartPose.offsetAndRotation(-0.8F, 0.0F, 2.5F, 0.38F, 1.15F, -0.18F));
        subC.addOrReplaceChild("sub_tip_c",
                CubeListBuilder.create().texOffs(16, 12).addBox(-0.5F, -3.2F, -0.5F, 1.0F, 3.5F, 1.0F),
                PartPose.offset(0.0F, -10.5F, 0.0F));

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
