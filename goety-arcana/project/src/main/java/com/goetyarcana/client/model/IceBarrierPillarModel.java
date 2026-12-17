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
 * 「玄冰壁柱（Glacial Barrier Pillar）」远距封路临时障碍实体模型（64x64）。
 */
public class IceBarrierPillarModel<T extends Entity> extends HierarchicalModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation("goetyarcana", "ice_barrier_pillar"), "main");

    private final ModelPart root;
    private final ModelPart pillar;

    public IceBarrierPillarModel(ModelPart root) {
        this.root = root;
        this.pillar = root.getChild("pillar");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        PartDefinition pillar = root.addOrReplaceChild("pillar",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-8.0F, -8.0F, -5.0F, 16.0F, 8.0F, 10.0F)
                        .texOffs(0, 18).addBox(-7.0F, -32.0F, -4.0F, 14.0F, 24.0F, 8.0F)
                        .texOffs(0, 50).addBox(-5.0F, -40.0F, -2.0F, 10.0F, 8.0F, 4.0F),
                PartPose.ZERO);

        pillar.addOrReplaceChild("side_shard_l",
                CubeListBuilder.create().texOffs(28, 50).addBox(-2.0F, -10.0F, -2.0F, 4.0F, 10.0F, 4.0F),
                PartPose.offsetAndRotation(6.5F, -22.0F, 0.0F, 0.0F, 0.0F, 0.24F));
        pillar.addOrReplaceChild("side_shard_r",
                CubeListBuilder.create().texOffs(28, 50).addBox(-2.0F, -10.0F, -2.0F, 4.0F, 10.0F, 4.0F),
                PartPose.offsetAndRotation(-6.5F, -24.0F, 0.0F, 0.0F, 0.0F, -0.24F));

        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public ModelPart root() {
        return this.root;
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        // 拔地而起及退场震颤由 IceBarrierPillarRenderer 统一控制缩放与抖动
    }
}
