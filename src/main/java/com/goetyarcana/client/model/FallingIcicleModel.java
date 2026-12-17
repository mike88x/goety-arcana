package com.goetyarcana.client.model;

import com.goetyarcana.entity.FallingIcicleEntity;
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
 * 「天降冰锥（Falling Icicle）」原生 3D 棱晶模型（32x32）。
 */
public class FallingIcicleModel<T extends Entity> extends HierarchicalModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation("goetyarcana", "falling_icicle"), "main");

    private final ModelPart root;
    private final ModelPart body;

    public FallingIcicleModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        PartDefinition body = root.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-2.0F, -6.0F, -2.0F, 4.0F, 5.0F, 4.0F)
                        .texOffs(0, 10).addBox(-1.5F, -1.0F, -1.5F, 3.0F, 6.0F, 3.0F)
                        .texOffs(12, 10).addBox(-1.0F, 5.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                        .texOffs(12, 10).addBox(-0.6F, 10.0F, -0.6F, 1.2F, 4.0F, 1.2F),
                PartPose.ZERO);

        CubeDeformation finExtend = new CubeDeformation(0.85F, 1.35F, 0.0F);
        body.addOrReplaceChild("fin_a",
                CubeListBuilder.create().texOffs(16, 0).addBox(-2.5F, -6.0F, -0.5F, 5.0F, 5.0F, 1.0F, finExtend),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.7854F, 0.0F));
        body.addOrReplaceChild("fin_b",
                CubeListBuilder.create().texOffs(16, 0).addBox(-2.5F, -6.0F, -0.5F, 5.0F, 5.0F, 1.0F, finExtend),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, -0.7854F, 0.0F));

        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    public ModelPart root() {
        return this.root;
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        boolean core = entity instanceof FallingIcicleEntity ice && ice.isRimefallCore();
        boolean grounded = !core && entity.tickCount > 4
                && Math.abs(entity.getY() - entity.yo) < 0.01D
                && Math.abs(entity.getX() - entity.xo) < 0.01D
                && Math.abs(entity.getZ() - entity.zo) < 0.01D;
        if (grounded) {
            this.body.yRot = (entity.getId() * 1.37F) % ((float) Math.PI * 2.0F);
        } else {
            this.body.yRot = ageInTicks * 0.28F;
        }
    }
}
