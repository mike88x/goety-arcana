package com.goetyarcana.client.model;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.DreamJellyEntity;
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
 * DreamJelly（goetyarcana:dream_jelly）— 冥海上空半透明通体荧光水母
 * 由 build_dream_phase2b_client_java.py 与 128x128 贴图同源生成，整数盒体尺寸杜绝 Box-UV 误差。
 */
public class DreamJellyModel extends EntityModel<DreamJellyEntity> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(GoetyArcanaMod.MOD_ID, "dream_jelly"), "main");

    private final ModelPart root;
    private final ModelPart bell;
    private final ModelPart tFL;
    private final ModelPart tFR;
    private final ModelPart tBL;
    private final ModelPart tBR;
    private final ModelPart oralL;
    private final ModelPart oralR;

    public DreamJellyModel(ModelPart root) {
        this.root = root;
        this.bell = root.getChild("bell");
        this.tFL = this.bell.getChild("t_fl");
        this.tFR = this.bell.getChild("t_fr");
        this.tBL = this.bell.getChild("t_bl");
        this.tBR = this.bell.getChild("t_br");
        this.oralL = this.bell.getChild("oral_l");
        this.oralR = this.bell.getChild("oral_r");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition partDef = mesh.getRoot();
        PartDefinition bell = partDef.addOrReplaceChild("bell",
                CubeListBuilder.create()
                        .texOffs(1, 17).addBox(-3.0F, -7.0F, -3.0F, 6.0F, 2.0F, 6.0F)
                        .texOffs(1, 1).addBox(-5.0F, -5.0F, -5.0F, 10.0F, 5.0F, 10.0F)
                        .texOffs(76, 1).addBox(-4.0F, 0.0F, -4.0F, 8.0F, 1.0F, 8.0F)
                        .texOffs(26, 17).addBox(-2.0F, -4.0F, -2.0F, 4.0F, 4.0F, 4.0F)
                , PartPose.offset(0.0F, 10.0F, 0.0F));
        bell.addOrReplaceChild("t_fl",
                CubeListBuilder.create()
                        .texOffs(59, 1).addBox(0.0F, 0.0F, 0.0F, 1.0F, 10.0F, 1.0F)
                , PartPose.offsetAndRotation(3.0F, 1.0F, -3.0F, -0.05F, 0.0F, -0.06F));
        bell.addOrReplaceChild("t_fr",
                CubeListBuilder.create()
                        .texOffs(42, 1).addBox(-1.0F, 0.0F, 0.0F, 1.0F, 12.0F, 1.0F)
                , PartPose.offsetAndRotation(-3.0F, 1.0F, -3.0F, -0.08F, 0.0F, 0.05F));
        bell.addOrReplaceChild("t_bl",
                CubeListBuilder.create()
                        .texOffs(47, 1).addBox(0.0F, 0.0F, -1.0F, 1.0F, 11.0F, 1.0F)
                , PartPose.offsetAndRotation(3.0F, 1.0F, 3.0F, 0.06F, 0.0F, -0.05F));
        bell.addOrReplaceChild("t_br",
                CubeListBuilder.create()
                        .texOffs(71, 1).addBox(-1.0F, 0.0F, -1.0F, 1.0F, 9.0F, 1.0F)
                , PartPose.offsetAndRotation(-3.0F, 1.0F, 3.0F, 0.05F, 0.0F, 0.07F));
        bell.addOrReplaceChild("oral_l",
                CubeListBuilder.create()
                        .texOffs(64, 1).addBox(0.0F, 0.0F, -1.0F, 1.0F, 8.0F, 2.0F)
                , PartPose.offsetAndRotation(1.0F, 1.0F, 0.0F, 0.03F, 0.0F, -0.04F));
        bell.addOrReplaceChild("oral_r",
                CubeListBuilder.create()
                        .texOffs(52, 1).addBox(-1.0F, 0.0F, -1.0F, 1.0F, 9.0F, 2.0F)
                , PartPose.offsetAndRotation(-1.0F, 1.0F, 0.0F, -0.03F, 0.0F, 0.04F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(DreamJellyEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        this.bell.resetPose();
        this.tFL.resetPose();
        this.tFR.resetPose();
        this.tBL.resetPose();
        this.tBR.resetPose();
        this.oralL.resetPose();
        this.oralR.resetPose();
        // 个体错峰相位，避免海面多只水母同步做体操
        float phaseOffset = (entity.getId() * 17 % 31) * 0.21F;
        // 非对称“快收慢放”脉冲周期（48 ticks ≈ 2.4s）
        float phaseTicks = ageInTicks + phaseOffset * 8.0F;
        float cycle = ((phaseTicks % 48.0F) + 48.0F) % 48.0F / 48.0F;
        float squeeze;
        if (cycle < 0.34F) {
            float t = cycle / 0.34F;
            squeeze = Mth.sin(t * ((float) Math.PI * 0.5F));
        } else {
            float t = (cycle - 0.34F) / 0.66F;
            squeeze = 0.5F * (1.0F + Mth.cos(t * (float) Math.PI));
        }
        // 滞后 10.5 ticks 的推进/触手响应曲线
        float lagCycle = (((phaseTicks - 10.5F) % 48.0F) + 48.0F) % 48.0F / 48.0F;
        float lagSqueeze;
        if (lagCycle < 0.34F) {
            float t = lagCycle / 0.34F;
            lagSqueeze = Mth.sin(t * ((float) Math.PI * 0.5F));
        } else {
            float t = (lagCycle - 0.34F) / 0.66F;
            lagSqueeze = 0.5F * (1.0F + Mth.cos(t * (float) Math.PI));
        }

        // 伞盖弹性收缩与推进上浮（模型空间 +Y 向下，滞后一拍向上窜升）
        float bellScaleXZ = 1.13F - 0.28F * squeeze;
        float bellScaleY = 0.88F + 0.28F * squeeze;
        this.bell.xScale = bellScaleXZ;
        this.bell.yScale = bellScaleY;
        this.bell.zScale = bellScaleXZ;
        this.bell.y += -(lagSqueeze - 0.45F) * 2.4F + Mth.sin(ageInTicks * 0.055F + phaseOffset) * 0.6F;

        // 随水平移动方向微倾 + 极轻自然漂摆
        float bodyYawRad = entity.yBodyRot * ((float) Math.PI / 180.0F);
        double mx = entity.getDeltaMovement().x;
        double mz = entity.getDeltaMovement().z;
        float localFwd = (float) (-mx * Mth.sin(bodyYawRad) + mz * Mth.cos(bodyYawRad));
        float localSide = (float) (mx * Mth.cos(bodyYawRad) + mz * Mth.sin(bodyYawRad));
        float tiltPitch = Mth.clamp(localFwd * 2.4F, -0.22F, 0.22F);
        float tiltRoll = Mth.clamp(localSide * 2.4F, -0.22F, 0.22F);
        this.bell.xRot += tiltPitch + Mth.sin(ageInTicks * 0.05F + phaseOffset) * 0.045F;
        this.bell.zRot += tiltRoll + Mth.cos(ageInTicks * 0.045F + phaseOffset) * 0.045F;

        // 6 根触手反向缩放补偿，避免被伞盖压扁拉胖
        float invXZ = 1.0F / bellScaleXZ;
        float invY = Mth.lerp(0.85F, 1.0F, 1.0F / bellScaleY);
        this.tFL.xScale = invXZ;
        this.tFL.yScale = invY;
        this.tFL.zScale = invXZ;
        this.tFR.xScale = invXZ;
        this.tFR.yScale = invY;
        this.tFR.zScale = invXZ;
        this.tBL.xScale = invXZ;
        this.tBL.yScale = invY;
        this.tBL.zScale = invXZ;
        this.tBR.xScale = invXZ;
        this.tBR.yScale = invY;
        this.tBR.zScale = invXZ;
        this.oralL.xScale = invXZ;
        this.oralL.yScale = invY;
        this.oralL.zScale = invXZ;
        this.oralR.xScale = invXZ;
        this.oralR.yScale = invY;
        this.oralR.zScale = invXZ;

        // 滞后径向开合（上冲收拢、下沉外绽）+ 错相柔波 + 速度反向拖曳
        float spread = (1.0F - lagSqueeze) * 0.26F - 0.08F;
        float dragX = -tiltPitch * 0.85F;
        float dragZ = -tiltRoll * 0.85F;
        this.tFL.xRot += -spread + dragX + Mth.sin(ageInTicks * 0.085F + phaseOffset) * 0.09F;
        this.tFL.zRot += -spread + dragZ + Mth.cos(ageInTicks * 0.075F + phaseOffset + 0.5F) * 0.07F;
        this.tFR.xRot += -spread + dragX + Mth.cos(ageInTicks * 0.085F + phaseOffset + 0.9F) * 0.09F;
        this.tFR.zRot += spread + dragZ + Mth.sin(ageInTicks * 0.075F + phaseOffset + 1.4F) * 0.07F;
        this.tBL.xRot += spread + dragX + Mth.sin(ageInTicks * 0.080F + phaseOffset + 1.8F) * 0.10F;
        this.tBL.zRot += -spread + dragZ + Mth.cos(ageInTicks * 0.072F + phaseOffset + 2.3F) * 0.07F;
        this.tBR.xRot += spread + dragX + Mth.cos(ageInTicks * 0.082F + phaseOffset + 2.7F) * 0.10F;
        this.tBR.zRot += spread + dragZ + Mth.sin(ageInTicks * 0.074F + phaseOffset + 3.2F) * 0.07F;

        // 内圈口腕做延迟更大的柔和丝带摇曳
        float oralDragX = dragX * 1.15F;
        float oralDragZ = dragZ * 1.15F;
        this.oralL.xRot += oralDragX + Mth.sin(ageInTicks * 0.095F + phaseOffset - 0.8F) * 0.16F;
        this.oralL.zRot += -spread * 0.35F + oralDragZ + Mth.cos(ageInTicks * 0.070F + phaseOffset - 0.6F) * 0.11F;
        this.oralR.xRot += oralDragX + Mth.cos(ageInTicks * 0.095F + phaseOffset - 1.1F) * 0.16F;
        this.oralR.zRot += spread * 0.35F + oralDragZ + Mth.sin(ageInTicks * 0.070F + phaseOffset - 0.9F) * 0.11F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer,
                               int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        this.root.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
