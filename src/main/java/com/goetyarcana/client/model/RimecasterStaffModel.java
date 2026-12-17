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
 * 「凛冬寒晶杖（Rimecaster Glacial Staff）」V1.4 Boss 同款 1:1 复刻原生 3D 模型（64x64）。
 * <p>1:1 复刻 {@code RimecasterLichModel} 大法杖结构与比例，分为 {@code body_group}
 * （深渊寒铁法杖本体与四合抱爪，吃真实场景光影）与 {@code crystal_group}（杖首极冰棱晶核，走独立全自发光通道）双子树。</p>
 */
public class RimecasterStaffModel extends Model {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation("goetyarcana", "rimecaster_staff"), "main");

    private final ModelPart root;
    private final ModelPart bodyGroup;
    private final ModelPart crystalGroup;
    private final ModelPart crystalCore;

    public RimecasterStaffModel(ModelPart root) {
        super(RenderType::entityCutoutNoCull);
        this.root = root;
        this.bodyGroup = root.getChild("body_group");
        this.crystalGroup = root.getChild("crystal_group");
        this.crystalCore = this.crystalGroup.getChild("crystal_core");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        PartDefinition body = root.addOrReplaceChild("body_group", CubeListBuilder.create(), PartPose.ZERO);

        body.addOrReplaceChild("shaft",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.0F, -18.0F, -1.0F, 2.0F, 30.0F, 2.0F,
                        new CubeDeformation(-0.25F)),
                PartPose.ZERO);

        body.addOrReplaceChild("crown_base",
                CubeListBuilder.create().texOffs(8, 0).addBox(-2.5F, -20.5F, -2.5F, 5.0F, 3.0F, 5.0F),
                PartPose.ZERO);

        // 四根向内微收再张开的弧形寒铁爪，托起自发光晶核（1:1 复刻 Boss 法杖）
        body.addOrReplaceChild("prong_l",
                CubeListBuilder.create().texOffs(28, 0).addBox(-0.5F, -5.5F, -0.5F, 1.0F, 6.0F, 1.0F),
                PartPose.offsetAndRotation(2.2F, -19.8F, 0.0F, 0.0F, 0.0F, 0.26F));

        body.addOrReplaceChild("prong_r",
                CubeListBuilder.create().texOffs(28, 0).addBox(-0.5F, -5.5F, -0.5F, 1.0F, 6.0F, 1.0F),
                PartPose.offsetAndRotation(-2.2F, -19.8F, 0.0F, 0.0F, 0.0F, -0.26F));

        body.addOrReplaceChild("prong_f",
                CubeListBuilder.create().texOffs(28, 0).addBox(-0.5F, -5.5F, -0.5F, 1.0F, 6.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, -19.8F, 2.2F, -0.26F, 0.0F, 0.0F));

        body.addOrReplaceChild("prong_b",
                CubeListBuilder.create().texOffs(28, 0).addBox(-0.5F, -5.5F, -0.5F, 1.0F, 6.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, -19.8F, -2.2F, 0.26F, 0.0F, 0.0F));

        body.addOrReplaceChild("bottom_spike",
                CubeListBuilder.create().texOffs(50, 0).addBox(-1.0F, 11.5F, -1.0F, 2.0F, 5.0F, 2.0F),
                PartPose.ZERO);

        PartDefinition crystal = root.addOrReplaceChild("crystal_group", CubeListBuilder.create(), PartPose.ZERO);

        crystal.addOrReplaceChild("crystal_core",
                CubeListBuilder.create().texOffs(34, 0).addBox(-2.0F, -3.5F, -2.0F, 4.0F, 7.0F, 4.0F),
                PartPose.offset(0.0F, -23.5F, 0.0F));

        return LayerDefinition.create(mesh, 64, 64);
    }

    public void setupSpin(float timeTicks) {
        setupSpin(timeTicks, false);
    }

    public void setupSpin(float timeTicks, boolean casting) {
        float speedMul = casting ? 3.4F : 1.0F;
        float spin = timeTicks * 0.08F * speedMul;
        float bob = Mth.sin(timeTicks * 0.14F * (casting ? 1.8F : 1.0F)) * (casting ? 0.90F : 0.45F);

        this.crystalCore.yRot = spin;
        this.crystalCore.y = -23.5F + bob * 0.35F;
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
