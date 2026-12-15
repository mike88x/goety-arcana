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
import net.minecraft.util.Mth;

/**
 * 「凛冬寒晶杖（Rimecaster Glacial Staff）」V1.1 重构原生 3D 模型（64x64）。
 * <p>分为 {@code body_group}（深渊寒铁法杖本体与四合抱爪，吃真实场景光影）与
 * {@code crystal_group}（杖首棱晶核与悬浮碎冰，走独立全自发光通道）双子树。</p>
 */
public class RimecasterStaffModel extends Model {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation("goetyarcana", "rimecaster_staff"), "main");

    private final ModelPart root;
    private final ModelPart bodyGroup;
    private final ModelPart crystalGroup;
    private final ModelPart crystalCore;
    private final ModelPart haloA;
    private final ModelPart haloB;

    public RimecasterStaffModel(ModelPart root) {
        super(RenderType::entityCutoutNoCull);
        this.root = root;
        this.bodyGroup = root.getChild("body_group");
        this.crystalGroup = root.getChild("crystal_group");
        this.crystalCore = this.crystalGroup.getChild("crystal_core");
        this.haloA = this.crystalGroup.getChild("halo_shard_a");
        this.haloB = this.crystalGroup.getChild("halo_shard_b");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        PartDefinition body = root.addOrReplaceChild("body_group", CubeListBuilder.create(), PartPose.ZERO);

        body.addOrReplaceChild("shaft",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.0F, -14.0F, -1.0F, 2.0F, 24.0F, 2.0F,
                        new CubeDeformation(-0.30F, 0.0F, -0.30F)),
                PartPose.ZERO);

        body.addOrReplaceChild("collar_low",
                CubeListBuilder.create().texOffs(8, 0).addBox(-1.5F, 5.5F, -1.5F, 3.0F, 2.0F, 3.0F,
                        new CubeDeformation(-0.20F, 0.0F, -0.20F)),
                PartPose.ZERO);

        body.addOrReplaceChild("collar_high",
                CubeListBuilder.create().texOffs(8, 0).addBox(-1.5F, -13.5F, -1.5F, 3.0F, 2.0F, 3.0F,
                        new CubeDeformation(-0.12F, 0.0F, -0.12F)),
                PartPose.ZERO);

        body.addOrReplaceChild("crown_base",
                CubeListBuilder.create().texOffs(8, 8).addBox(-2.0F, -16.0F, -2.0F, 4.0F, 3.0F, 4.0F,
                        new CubeDeformation(-0.15F, 0.0F, -0.15F)),
                PartPose.ZERO);

        // 四根向内微收再张开的弧形寒铁爪，托起自发光晶核
        body.addOrReplaceChild("prong_l",
                CubeListBuilder.create().texOffs(24, 0).addBox(-0.5F, -5.5F, -0.5F, 1.0F, 6.0F, 1.0F),
                PartPose.offsetAndRotation(1.9F, -15.5F, 0.0F, 0.0F, 0.0F, 0.26F));

        body.addOrReplaceChild("prong_r",
                CubeListBuilder.create().texOffs(24, 0).addBox(-0.5F, -5.5F, -0.5F, 1.0F, 6.0F, 1.0F),
                PartPose.offsetAndRotation(-1.9F, -15.5F, 0.0F, 0.0F, 0.0F, -0.26F));

        body.addOrReplaceChild("prong_f",
                CubeListBuilder.create().texOffs(24, 0).addBox(-0.5F, -5.5F, -0.5F, 1.0F, 6.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, -15.5F, 1.9F, -0.26F, 0.0F, 0.0F));

        body.addOrReplaceChild("prong_b",
                CubeListBuilder.create().texOffs(24, 0).addBox(-0.5F, -5.5F, -0.5F, 1.0F, 6.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, -15.5F, -1.9F, 0.26F, 0.0F, 0.0F));

        body.addOrReplaceChild("bottom_spike",
                CubeListBuilder.create().texOffs(50, 0).addBox(-1.0F, 9.5F, -1.0F, 2.0F, 5.0F, 2.0F,
                        new CubeDeformation(-0.35F, 0.0F, -0.35F)),
                PartPose.ZERO);

        PartDefinition crystal = root.addOrReplaceChild("crystal_group", CubeListBuilder.create(), PartPose.ZERO);

        crystal.addOrReplaceChild("crystal_core",
                CubeListBuilder.create().texOffs(30, 0).addBox(-1.5F, -3.0F, -1.5F, 3.0F, 6.0F, 3.0F),
                PartPose.offset(0.0F, -19.0F, 0.0F));

        crystal.addOrReplaceChild("halo_shard_a",
                CubeListBuilder.create().texOffs(44, 0).addBox(-0.5F, -1.5F, -0.5F, 1.0F, 3.0F, 1.0F),
                PartPose.offset(3.1F, -19.0F, 0.0F));

        crystal.addOrReplaceChild("halo_shard_b",
                CubeListBuilder.create().texOffs(44, 0).addBox(-0.5F, -1.5F, -0.5F, 1.0F, 3.0F, 1.0F),
                PartPose.offset(-3.1F, -19.0F, 0.0F));

        return LayerDefinition.create(mesh, 64, 64);
    }

    public void setupSpin(float timeTicks) {
        setupSpin(timeTicks, false);
    }

    public void setupSpin(float timeTicks, boolean casting) {
        float speedMul = casting ? 3.4F : 1.0F;
        float spin = timeTicks * 0.07F * speedMul;
        float bob = Mth.sin(timeTicks * 0.14F * (casting ? 1.8F : 1.0F)) * (casting ? 1.15F : 0.75F);
        float spread = casting ? 3.85F + 0.35F * Mth.sin(timeTicks * 0.35F) : 3.1F;

        this.crystalCore.yRot = spin;
        this.crystalCore.y = -19.0F + bob * 0.35F;

        this.haloA.x = spread;
        this.haloB.x = -spread;
        this.haloA.y = -19.0F + bob;
        this.haloB.y = -19.0F - bob;
        this.haloA.yRot = timeTicks * 0.09F * speedMul;
        this.haloB.yRot = -timeTicks * 0.09F * speedMul;
    }

    public void renderBodyToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight,
                                   int packedOverlay, float red, float green, float blue, float alpha) {
        this.bodyGroup.render(poseStack, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }

    public void renderCrystalToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight,
                                      int packedOverlay, float red, float green, float blue, float alpha) {
        this.crystalGroup.render(poseStack, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight,
                               int packedOverlay, float red, float green, float blue, float alpha) {
        this.root.render(poseStack, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
