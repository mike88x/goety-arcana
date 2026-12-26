package com.goetyarcana.client.model;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.SanctumWardenEntity;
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

/** 苍月圣殿守卫 V3 — 黑魂哥特 128x128 嵌套骨骼模型：SanctumWardenSummonerModel */
public class SanctumWardenSummonerModel extends EntityModel<SanctumWardenEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "sanctum_warden_summoner"), "main");

    private final ModelPart root;

    public SanctumWardenSummonerModel(ModelPart root) {
        this.root = root;
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition partDef = mesh.getRoot();
        PartDefinition body = partDef.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(10, 1).addBox(-3.5F, -12.0F, -2.2F, 7.0F, 12.0F, 4.0F)
                        .texOffs(113, 31).addBox(-2.5F, -11.5F, -2.7F, 1.0F, 10.0F, 1.0F)
                        .texOffs(118, 31).addBox(1.5F, -11.5F, -2.7F, 1.0F, 10.0F, 1.0F)
                        .texOffs(35, 45).addBox(-4.0F, -2.0F, -2.8F, 8.0F, 2.0F, 6.0F)
                        .texOffs(121, 56).addBox(-1.0F, -9.5F, -2.9F, 2.0F, 4.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, 0.00F, 0.00F, 0.00F));
        body.addOrReplaceChild("shawl_l",
                CubeListBuilder.create()
                        .texOffs(64, 45).addBox(-1.0F, -1.0F, -3.0F, 4.0F, 2.0F, 6.0F)
                , PartPose.offsetAndRotation(3.8F, -11.6F, 0.0F, 0.00F, 0.00F, -0.24F));
        body.addOrReplaceChild("shawl_r",
                CubeListBuilder.create()
                        .texOffs(85, 45).addBox(-3.0F, -1.0F, -3.0F, 4.0F, 2.0F, 6.0F)
                , PartPose.offsetAndRotation(-3.8F, -11.6F, 0.0F, 0.00F, 0.00F, 0.24F));
        body.addOrReplaceChild("skirt_f",
                CubeListBuilder.create()
                        .texOffs(1, 45).addBox(-3.5F, 0.0F, -0.5F, 7.0F, 9.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -0.2F, -2.4F, -0.06F, 0.00F, 0.00F));
        body.addOrReplaceChild("skirt_b",
                CubeListBuilder.create()
                        .texOffs(23, 31).addBox(-3.5F, 0.0F, -0.5F, 7.0F, 11.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -0.2F, 2.2F, 0.12F, 0.00F, 0.00F));
        body.addOrReplaceChild("skirt_l",
                CubeListBuilder.create()
                        .texOffs(1, 31).addBox(-0.5F, 0.0F, -2.0F, 1.0F, 9.0F, 4.0F)
                , PartPose.offsetAndRotation(3.6F, -0.2F, 0.0F, 0.00F, 0.00F, -0.08F));
        body.addOrReplaceChild("skirt_r",
                CubeListBuilder.create()
                        .texOffs(12, 31).addBox(-0.5F, 0.0F, -2.0F, 1.0F, 9.0F, 4.0F)
                , PartPose.offsetAndRotation(-3.6F, -0.2F, 0.0F, 0.00F, 0.00F, 0.08F));
        body.addOrReplaceChild("reliquary_back",
                CubeListBuilder.create()
                        .texOffs(96, 31).addBox(-3.0F, -4.5F, -1.0F, 6.0F, 9.0F, 2.0F)
                        .texOffs(66, 65).addBox(-3.5F, -5.0F, -1.2F, 7.0F, 1.0F, 2.0F)
                        .texOffs(85, 65).addBox(-3.5F, 4.5F, -1.2F, 7.0F, 1.0F, 2.0F)
                        .texOffs(104, 65).addBox(-2.5F, -7.0F, -0.5F, 1.0F, 2.0F, 1.0F)
                        .texOffs(51, 65).addBox(-0.5F, -7.8F, -0.5F, 1.0F, 3.0F, 1.0F)
                        .texOffs(109, 65).addBox(1.5F, -7.0F, -0.5F, 1.0F, 2.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -7.8F, 3.4F, 0.08F, 0.00F, 0.00F));
        PartDefinition head = body.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(63, 1).addBox(-3.5F, -7.5F, -3.5F, 7.0F, 7.0F, 7.0F)
                        .texOffs(40, 31).addBox(-4.2F, -8.2F, -4.4F, 8.0F, 2.0F, 9.0F)
                , PartPose.offsetAndRotation(0.0F, -12.4F, 0.0F, 0.02F, 0.00F, 0.00F));
        head.addOrReplaceChild("hood_tail",
                CubeListBuilder.create()
                        .texOffs(18, 45).addBox(-2.5F, -1.0F, -1.0F, 5.0F, 6.0F, 3.0F)
                        .texOffs(71, 56).addBox(-1.5F, 4.5F, -0.5F, 3.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -7.8F, 3.6F, 0.38F, 0.00F, 0.00F));
        PartDefinition horn_l = head.addOrReplaceChild("horn_l",
                CubeListBuilder.create()
                        .texOffs(1, 65).addBox(-0.5F, -3.0F, -0.5F, 1.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(3.6F, -6.5F, -1.2F, 0.24F, 0.00F, 0.42F));
        horn_l.addOrReplaceChild("horn_l_tip",
                CubeListBuilder.create()
                        .texOffs(56, 65).addBox(-0.5F, -2.5F, -0.5F, 1.0F, 3.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -2.8F, -0.2F, 0.34F, 0.00F, -0.26F));
        PartDefinition horn_r = head.addOrReplaceChild("horn_r",
                CubeListBuilder.create()
                        .texOffs(8, 65).addBox(-0.5F, -3.0F, -0.5F, 1.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(-3.6F, -6.5F, -1.2F, 0.24F, 0.00F, -0.42F));
        horn_r.addOrReplaceChild("horn_r_tip",
                CubeListBuilder.create()
                        .texOffs(61, 65).addBox(-0.5F, -2.5F, -0.5F, 1.0F, 3.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -2.8F, -0.2F, 0.34F, 0.00F, 0.26F));
        PartDefinition right_arm = body.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(92, 1).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 9.0F, 4.0F)
                        .texOffs(37, 56).addBox(-2.2F, 6.0F, -2.2F, 4.0F, 2.0F, 4.0F)
                        .texOffs(82, 56).addBox(-1.5F, 8.0F, -1.5F, 3.0F, 2.0F, 3.0F)
                , PartPose.offsetAndRotation(-5.4F, -10.6F, 0.0F, -0.46F, 0.00F, 0.16F));
        PartDefinition censer_staff = right_arm.addOrReplaceChild("censer_staff",
                CubeListBuilder.create()
                        .texOffs(1, 1).addBox(-1.0F, -15.0F, -1.0F, 2.0F, 27.0F, 2.0F)
                        .texOffs(25, 65).addBox(-6.0F, -16.5F, -2.5F, 6.0F, 2.0F, 2.0F)
                        .texOffs(42, 65).addBox(-6.5F, -15.5F, -2.5F, 2.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(-0.3F, 9.2F, -0.4F, 0.52F, 0.00F, -0.20F));
        censer_staff.addOrReplaceChild("lantern_cage",
                CubeListBuilder.create()
                        .texOffs(15, 65).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 4.0F, 1.0F)
                        .texOffs(75, 31).addBox(-2.5F, 4.0F, -2.5F, 5.0F, 6.0F, 5.0F)
                , PartPose.offsetAndRotation(-5.5F, -14.0F, -1.5F, -0.06F, 0.00F, 0.04F));
        PartDefinition left_arm = body.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(109, 1).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 9.0F, 4.0F)
                        .texOffs(54, 56).addBox(-2.2F, 6.0F, -2.2F, 4.0F, 2.0F, 4.0F)
                        .texOffs(95, 56).addBox(-1.5F, 8.0F, -1.5F, 3.0F, 2.0F, 3.0F)
                , PartPose.offsetAndRotation(5.4F, -10.6F, 0.0F, -0.52F, 0.12F, -0.10F));
        left_arm.addOrReplaceChild("necro_bell",
                CubeListBuilder.create()
                        .texOffs(20, 65).addBox(-0.5F, -2.5F, -0.5F, 1.0F, 4.0F, 1.0F)
                        .texOffs(108, 56).addBox(-1.5F, 1.5F, -1.5F, 3.0F, 2.0F, 3.0F)
                        .texOffs(20, 56).addBox(-2.0F, 3.5F, -2.0F, 4.0F, 3.0F, 4.0F)
                        .texOffs(114, 65).addBox(-0.5F, 5.5F, -0.5F, 1.0F, 2.0F, 1.0F)
                , PartPose.offsetAndRotation(0.4F, 9.0F, -1.0F, 0.56F, 0.00F, 0.08F));
        partDef.addOrReplaceChild("right_leg",
                CubeListBuilder.create()
                        .texOffs(33, 1).addBox(-1.8F, 0.0F, -1.8F, 3.0F, 12.0F, 4.0F)
                        .texOffs(106, 45).addBox(-2.0F, 8.5F, -2.5F, 4.0F, 3.0F, 5.0F)
                , PartPose.offsetAndRotation(-2.2F, 11.0F, 0.0F, 0.00F, 0.00F, 0.00F));
        partDef.addOrReplaceChild("left_leg",
                CubeListBuilder.create()
                        .texOffs(48, 1).addBox(-1.8F, 0.0F, -1.8F, 3.0F, 12.0F, 4.0F)
                        .texOffs(1, 56).addBox(-2.0F, 8.5F, -2.5F, 4.0F, 3.0F, 5.0F)
                , PartPose.offsetAndRotation(2.2F, 11.0F, 0.0F, 0.00F, 0.00F, 0.00F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(SanctumWardenEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        ModelPart body = this.root.getChild("body");
        ModelPart h = body.getChild("head");
        ModelPart ar = body.getChild("right_arm");
        ModelPart staff = ar.getChild("censer_staff");
        ModelPart lantern = staff.getChild("lantern_cage");
        ModelPart al = body.getChild("left_arm");
        ModelPart bell = al.getChild("necro_bell");

        float legSw = Mth.cos(limbSwing * 0.6662F) * 0.58F * limbSwingAmount;
        // 铁律：每帧复位所有受控骨骼通道
        body.y = 11.0F + Mth.sin(ageInTicks * 0.07F) * 0.24F;
        body.xRot = 0.0F;
        body.yRot = 0.0F;
        h.yRot = Mth.clamp(netHeadYaw, -60.0F, 60.0F) * ((float) Math.PI / 180.0F);
        h.xRot = 0.02F + headPitch * ((float) Math.PI / 180.0F);
        this.root.getChild("right_leg").xRot = legSw;
        this.root.getChild("left_leg").xRot = -legSw;
        ar.xRot = -0.46F - legSw * 0.28F;
        ar.zRot = 0.16F;
        staff.xRot = 0.52F;
        staff.zRot = -0.20F;
        lantern.xRot = -0.06F + Mth.cos(ageInTicks * 0.09F) * 0.08F + limbSwingAmount * 0.15F;
        lantern.zRot = 0.04F + Mth.sin(ageInTicks * 0.11F) * 0.14F;
        al.xRot = -0.52F + legSw * 0.28F;
        al.yRot = 0.12F;
        al.zRot = -0.10F;
        bell.xRot = 0.56F;
        bell.zRot = 0.08F + Mth.sin(ageInTicks * 0.09F) * 0.07F;

        int ct = entity.getCastTicks();
        if (ct > 0) {
            if (ct >= 20) {
                // 第一段 (30 -> 20)：高举提灯聚魂，提灯自然垂直下垂且幅度显著
                float p = Mth.clamp((30.0F - ct) / 10.0F, 0.0F, 1.0F);
                body.xRot = -0.12F * p;
                ar.xRot = Mth.lerp(p, -0.46F, -2.20F);
                ar.zRot = Mth.lerp(p, 0.16F, 0.22F);
                staff.xRot = Mth.lerp(p, 0.52F, 2.15F);
                staff.zRot = -0.20F;
                lantern.zRot = 0.04F + Mth.sin(ageInTicks * 0.28F) * 0.26F;
                al.xRot = Mth.lerp(p, -0.52F, -1.48F);
                bell.xRot = Mth.lerp(p, 0.56F, 1.35F);
            } else if (ct >= 11) {
                // 第二段 (20 -> 11)：稳住高举的提灯，左手高举急促三连摇铃
                body.xRot = -0.10F;
                ar.xRot = -2.20F;
                ar.zRot = 0.22F;
                staff.xRot = 2.15F;
                staff.zRot = -0.20F;
                lantern.zRot = 0.04F + Mth.sin(ageInTicks * 0.24F) * 0.28F;
                al.xRot = -1.92F;
                al.yRot = 0.16F;
                al.zRot = -0.22F + Mth.sin(ageInTicks * 1.75F) * 0.24F;
                bell.xRot = 1.76F + Mth.cos(ageInTicks * 2.15F) * 0.20F;
                bell.zRot = Mth.sin(ageInTicks * 2.15F) * 0.68F;
            } else if (ct >= 9) {
                // 第三段 A (11 -> 9)：2 tick 迅猛砸落顿杖，于 ct == 9 砸底瞬间与服务端刷怪完全同帧
                float p = Mth.clamp((11.0F - ct) / 2.0F, 0.0F, 1.0F);
                body.xRot = Mth.lerp(p, -0.10F, 0.26F);
                ar.xRot = Mth.lerp(p, -2.20F, -0.35F);
                ar.zRot = 0.22F;
                staff.xRot = Mth.lerp(p, 2.15F, 0.35F);
                staff.zRot = -0.20F;
                lantern.zRot = 0.04F + 0.52F * p;
                al.xRot = Mth.lerp(p, -1.92F, -1.10F);
                bell.xRot = Mth.lerp(p, 1.76F, 1.05F);
                bell.zRot = Mth.lerp(p, 0.20F, 0.08F);
            } else if (ct >= 5) {
                // 第三段 B (9 -> 5)：顿杖重压定格 4 tick，提灯剧烈余摆
                body.xRot = 0.26F;
                ar.xRot = -0.35F;
                ar.zRot = 0.22F;
                staff.xRot = 0.35F;
                staff.zRot = -0.20F;
                lantern.zRot = 0.04F + Mth.sin(ageInTicks * 0.65F) * 0.48F;
                al.xRot = -1.10F;
                bell.xRot = 1.05F;
                bell.zRot = 0.08F + Mth.sin(ageInTicks * 0.55F) * 0.16F;
            } else {
                // 第三段 C (5 -> 1)：4 tick 平滑归位
                float p = Mth.clamp((5.0F - ct) / 4.0F, 0.0F, 1.0F);
                body.xRot = Mth.lerp(p, 0.26F, 0.0F);
                ar.xRot = Mth.lerp(p, -0.35F, -0.46F);
                ar.zRot = Mth.lerp(p, 0.22F, 0.16F);
                staff.xRot = Mth.lerp(p, 0.35F, 0.52F);
                lantern.zRot = 0.04F + Mth.sin(ageInTicks * 0.48F) * (1.0F - p) * 0.30F;
                al.xRot = Mth.lerp(p, -1.10F, -0.52F);
                bell.xRot = Mth.lerp(p, 1.05F, 0.56F);
                bell.zRot = 0.08F;
            }
        }
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
