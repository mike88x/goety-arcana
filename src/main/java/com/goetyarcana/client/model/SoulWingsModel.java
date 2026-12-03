package com.goetyarcana.client.model;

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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 灵魂套专属「半透明灵魂光翼」3D 模型（MC 1.20.1 / Forge 原生）。
 * 支持三态自动丝滑过渡：
 * - 陆地静止/行走：双翼优雅半折收拢于背后，缓慢呼吸微张（不遮视野）；
 * - 滞空/疾跑：双翼微抬蓄势；
 * - 鞘翅滑翔（isFallFlying）：双翼全幅展开至 ~2.2 格翼展，随航速柔和振翅微颤！
 */
public class SoulWingsModel<T extends LivingEntity> extends EntityModel<T> {

    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation("goetyarcana", "soul_wings"), "main");

    private final ModelPart root;
    private final ModelPart wingLeftInner;
    private final ModelPart wingLeftOuter;
    private final ModelPart wingRightInner;
    private final ModelPart wingRightOuter;

    public SoulWingsModel(ModelPart rootPart) {
        this.root = rootPart.getChild("root");
        this.wingLeftInner = this.root.getChild("wing_left_inner");
        this.wingLeftOuter = this.wingLeftInner.getChild("wing_left_outer");
        this.wingRightInner = this.root.getChild("wing_right_inner");
        this.wingRightOuter = this.wingRightInner.getChild("wing_right_outer");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        PartDefinition root = partdefinition.addOrReplaceChild("root", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-2.0F, -1.5F, -0.8F, 4.0F, 4.0F, 2.0F),
                PartPose.offset(0.00F, 2.50F, 2.60F));

        PartDefinition wing_left_inner = root.addOrReplaceChild("wing_left_inner", CubeListBuilder.create()
                .texOffs(16, 0).addBox(0.0F, -1.2F, -0.5F, 15.0F, 2.0F, 2.0F)
                .texOffs(0, 10).addBox(0.0F, 0.0F, 0.0F, 15.0F, 13.0F, 1.0F)
                .texOffs(36, 10).addBox(1.5F, 1.0F, 0.6F, 12.0F, 8.0F, 1.0F),
                PartPose.offsetAndRotation(1.80F, 0.00F, 0.20F, 0.080F, -0.350F, -0.250F));

        PartDefinition wing_left_outer = wing_left_inner.addOrReplaceChild("wing_left_outer", CubeListBuilder.create()
                .texOffs(54, 0).addBox(0.0F, -0.8F, -0.2F, 18.0F, 1.0F, 1.0F)
                .texOffs(0, 28).addBox(0.0F, -0.2F, 0.0F, 22.0F, 16.0F, 1.0F),
                PartPose.offsetAndRotation(14.50F, -0.20F, 0.20F, 0.040F, -0.280F, 0.180F));

        PartDefinition wing_right_inner = root.addOrReplaceChild("wing_right_inner", CubeListBuilder.create()
                .texOffs(16, 0).mirror().addBox(-15.0F, -1.2F, -0.5F, 15.0F, 2.0F, 2.0F)
                .texOffs(0, 10).mirror().addBox(-15.0F, 0.0F, 0.0F, 15.0F, 13.0F, 1.0F)
                .texOffs(36, 10).mirror().addBox(-13.5F, 1.0F, 0.6F, 12.0F, 8.0F, 1.0F),
                PartPose.offsetAndRotation(-1.80F, 0.00F, 0.20F, 0.080F, 0.350F, 0.250F));

        PartDefinition wing_right_outer = wing_right_inner.addOrReplaceChild("wing_right_outer", CubeListBuilder.create()
                .texOffs(54, 0).mirror().addBox(-18.0F, -0.8F, -0.2F, 18.0F, 1.0F, 1.0F)
                .texOffs(0, 28).mirror().addBox(-22.0F, -0.2F, 0.0F, 22.0F, 16.0F, 1.0F),
                PartPose.offsetAndRotation(-14.50F, -0.20F, 0.20F, 0.040F, 0.280F, -0.180F));

        return LayerDefinition.create(meshdefinition, 128, 64);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        this.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch,
                entity.isFallFlying() ? 1.0F : 0.0F);
    }

    /**
     * 带显现进度（appearProgress: 0.0 = 隐形收拢起手 -> 0.5 = 半透明展翼 -> 1.0 = 全幅凝实展翼）的姿态插值。
     * 落地消散时平滑向后微收，不会在离开滑翔那一帧瞬间弹回陆地角度。
     */
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch, float appearProgress) {
        float spread = Mth.clamp(appearProgress, 0.0F, 1.0F);
        // 展开缓动：在半透明阶段前就舒展大部分翼幅，视觉最舒展
        float unfold = spread * spread * (3.0F - 2.0F * spread);

        // 1) 收拢起手/消散态角度
        float breathe = Mth.sin(ageInTicks * 0.14F);
        float foldInnerX = entity.isCrouching() ? 0.34F : 0.12F;
        float foldInnerY = -0.74F + breathe * 0.03F;
        float foldInnerZ = -0.30F + breathe * 0.03F;
        float foldOuterY = -0.34F;
        float foldOuterZ = 0.66F - breathe * 0.03F;

        // 2) 全幅滑翔态角度：高昂拱形 M 型大翼展 + 柔和气流滞后振翅 + 俯冲微后掠
        Vec3 vel = entity.getDeltaMovement();
        float speed = (float) vel.length();
        float sweep = Mth.clamp(speed * 0.12F, 0.0F, 0.22F);
        float glideWave = Mth.sin(ageInTicks * 0.42F);
        float glideLag = Mth.sin(ageInTicks * 0.42F - 0.75F);

        float openInnerX = 0.24F;
        float openInnerY = -0.20F - sweep;
        float openInnerZ = -0.40F + glideWave * 0.16F;
        float openOuterY = -0.14F - sweep * 0.5F;
        float openOuterZ = 0.30F + glideLag * 0.20F;

        float innerX = Mth.lerp(unfold, foldInnerX, openInnerX);
        float innerY = Mth.lerp(unfold, foldInnerY, openInnerY);
        float innerZ = Mth.lerp(unfold, foldInnerZ, openInnerZ);
        float outerY = Mth.lerp(unfold, foldOuterY, openOuterY);
        float outerZ = Mth.lerp(unfold, foldOuterZ, openOuterZ);

        this.root.y = entity.isCrouching() ? 4.8F : 2.5F;

        this.wingLeftInner.xRot = innerX;
        this.wingLeftInner.yRot = innerY;
        this.wingLeftInner.zRot = innerZ;
        this.wingLeftOuter.yRot = outerY;
        this.wingLeftOuter.zRot = outerZ;

        this.wingRightInner.xRot = innerX;
        this.wingRightInner.yRot = -innerY;
        this.wingRightInner.zRot = -innerZ;
        this.wingRightOuter.yRot = -outerY;
        this.wingRightOuter.zRot = -outerZ;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight,
                               int packedOverlay, float red, float green, float blue, float alpha) {
        this.root.render(poseStack, buffer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
