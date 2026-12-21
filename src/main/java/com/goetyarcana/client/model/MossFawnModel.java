package com.goetyarcana.client.model;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.MossFawnEntity;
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
 * MossFawn（goetyarcana:moss_fawn）— 陆地花角梅花鹿
 * 由 build_dream_phase2b_client_java.py 与 128x128 贴图同源生成，整数盒体尺寸杜绝 Box-UV 误差。
 */
public class MossFawnModel extends EntityModel<MossFawnEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "moss_fawn"), "main");

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart neck;
    private final ModelPart head;
    private final ModelPart earL;
    private final ModelPart earR;
    private final ModelPart antlerL;
    private final ModelPart antlerR;
    private final ModelPart legFl;
    private final ModelPart legFr;
    private final ModelPart legBl;
    private final ModelPart legBr;

    public MossFawnModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.neck = this.body.getChild("neck");
        this.head = this.neck.getChild("head");
        this.earL = this.head.getChild("ear_l");
        this.earR = this.head.getChild("ear_r");
        this.antlerL = this.head.getChild("antler_l");
        this.antlerR = this.head.getChild("antler_r");
        this.legFl = this.body.getChild("leg_fl");
        this.legFr = this.body.getChild("leg_fr");
        this.legBl = this.body.getChild("leg_bl");
        this.legBr = this.body.getChild("leg_br");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition partDef = mesh.getRoot();
        PartDefinition body = partDef.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(1, 1).addBox(-3.0F, -3.0F, -6.0F, 7.0F, 6.0F, 12.0F)
                        .texOffs(1, 20).addBox(-2.0F, -1.0F, -7.0F, 5.0F, 4.0F, 2.0F)
                        .texOffs(26, 20).addBox(-1.0F, -3.0F, 6.0F, 2.0F, 3.0F, 2.0F)
                , PartPose.offset(0.0F, 12.0F, 0.0F));
        PartDefinition neck = body.addOrReplaceChild("neck",
                CubeListBuilder.create()
                        .texOffs(40, 1).addBox(-2.0F, -6.0F, -2.0F, 4.0F, 7.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, -2.0F, -5.0F, 0.3F, 0.0F, 0.0F));
        PartDefinition head = neck.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(93, 1).addBox(-2.0F, -4.0F, -4.0F, 5.0F, 4.0F, 5.0F)
                        .texOffs(49, 20).addBox(-1.0F, -2.0F, -6.0F, 3.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -6.0F, -1.0F, -0.22F, 0.0F, 0.0F));
        head.addOrReplaceChild("ear_l",
                CubeListBuilder.create()
                        .texOffs(35, 20).addBox(0.0F, -3.0F, -1.0F, 1.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(3.0F, -3.0F, 0.0F, 0.12F, 0.0F, -0.68F));
        head.addOrReplaceChild("ear_r",
                CubeListBuilder.create()
                        .texOffs(42, 20).addBox(-1.0F, -3.0F, -1.0F, 1.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(-2.0F, -3.0F, 0.0F, 0.12F, 0.0F, 0.68F));
        head.addOrReplaceChild("antler_l",
                CubeListBuilder.create()
                        .texOffs(16, 20).addBox(0.0F, -5.0F, 0.0F, 1.0F, 5.0F, 1.0F)
                        .texOffs(78, 20).addBox(1.0F, -4.0F, -1.0F, 2.0F, 1.0F, 1.0F)
                        .texOffs(60, 20).addBox(2.0F, -6.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(2.0F, -4.0F, 0.0F, -0.1F, 0.0F, -0.34F));
        head.addOrReplaceChild("antler_r",
                CubeListBuilder.create()
                        .texOffs(21, 20).addBox(-1.0F, -5.0F, 0.0F, 1.0F, 5.0F, 1.0F)
                        .texOffs(85, 20).addBox(-3.0F, -3.0F, 0.0F, 2.0F, 1.0F, 1.0F)
                        .texOffs(69, 20).addBox(-4.0F, -5.0F, 0.0F, 2.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(-1.0F, -4.0F, 0.0F, -0.1F, 0.0F, 0.34F));
        body.addOrReplaceChild("leg_fl",
                CubeListBuilder.create()
                        .texOffs(57, 1).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 9.0F, 2.0F)
                , PartPose.offset(2.0F, 3.0F, -4.0F));
        body.addOrReplaceChild("leg_fr",
                CubeListBuilder.create()
                        .texOffs(66, 1).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 9.0F, 2.0F)
                , PartPose.offset(-1.0F, 3.0F, -4.0F));
        body.addOrReplaceChild("leg_bl",
                CubeListBuilder.create()
                        .texOffs(75, 1).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 9.0F, 2.0F)
                , PartPose.offset(2.0F, 3.0F, 4.0F));
        body.addOrReplaceChild("leg_br",
                CubeListBuilder.create()
                        .texOffs(84, 1).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 9.0F, 2.0F)
                , PartPose.offset(-1.0F, 3.0F, 4.0F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(MossFawnEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        this.body.resetPose();
        this.neck.resetPose();
        this.head.resetPose();
        this.earL.resetPose();
        this.earR.resetPose();
        this.antlerL.resetPose();
        this.antlerR.resetPose();
        this.legFl.resetPose();
        this.legFr.resetPose();
        this.legBl.resetPose();
        this.legBr.resetPose();
        this.neck.yRot += netHeadYaw * ((float) Math.PI / 180.0F) * 0.45F;
        this.head.yRot += netHeadYaw * ((float) Math.PI / 180.0F) * 0.45F;
        this.head.xRot += headPitch * ((float) Math.PI / 180.0F) * 0.55F;
        float walk = Mth.cos(limbSwing * 0.6662F) * 1.15F * limbSwingAmount;
        this.legFl.xRot += walk;
        this.legBr.xRot += walk;
        this.legFr.xRot -= walk;
        this.legBl.xRot -= walk;
        this.earL.zRot += Mth.sin(ageInTicks * 0.08F) * 0.05F;
        this.earR.zRot -= Mth.sin(ageInTicks * 0.08F) * 0.05F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
