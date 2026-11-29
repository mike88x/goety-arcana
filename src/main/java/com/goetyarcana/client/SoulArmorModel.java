package com.goetyarcana.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/**
 * 灵魂套 3D 盔甲完整模型（兜帽环 + 圆形肩垫 + 灵质发光缝隙 + 长布披 + 分叉长袍裙摆 + 幽冥铁靴）
 * 贴图尺寸：128x128，独立 Box UV，无跨部件重叠
 */
public class SoulArmorModel extends HumanoidModel<LivingEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            new ResourceLocation("goetyarcana", "soul_armor"), "main");

    private final ModelPart soulClothTop;
    private final ModelPart soulClothBottom;

    public SoulArmorModel(ModelPart root) {
        super(root);
        this.soulClothTop = this.body.getChild("soul_cloth_top");
        this.soulClothBottom = this.soulClothTop.getChild("soul_cloth_bottom");
    }

    @Override
    public void setupAnim(LivingEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        applyCapePhysics(entity, Minecraft.getInstance().getFrameTime());
    }

    /**
     * 两段式灵魂长布披物理飘动（轻盈幽冥法袍质感：更高飘起幅度 + 柔顺微风呼吸 + S 型下摆波浪）。
     * 在 IClientItemExtensions#getHumanoidArmorModel 返回本模型前调用一次即可生效。
     */
    public void applyCapePhysics(LivingEntity entity, float partialTick) {
        if (entity == null) return;
        float age = entity.tickCount + partialTick;

        float forwardLift;
        float sideSway;
        float verticalLift;

        if (entity instanceof AbstractClientPlayer player) {
            double dx = Mth.lerp(partialTick, player.xCloakO, player.xCloak) - Mth.lerp(partialTick, player.xo, player.getX());
            double dy = Mth.lerp(partialTick, player.yCloakO, player.yCloak) - Mth.lerp(partialTick, player.yo, player.getY());
            double dz = Mth.lerp(partialTick, player.zCloakO, player.zCloak) - Mth.lerp(partialTick, player.zo, player.getZ());

            float bodyYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
            double sinYaw = Mth.sin(bodyYaw * Mth.DEG_TO_RAD);
            double cosYaw = -Mth.cos(bodyYaw * Mth.DEG_TO_RAD);

            float forward = (float) Math.max(0.0, dx * sinYaw + dz * cosYaw);
            float side = (float) (dx * cosYaw - dz * sinYaw);
            verticalLift = Mth.clamp((float) dy * 0.58F, -0.10F, 0.72F);
            forwardLift = Mth.clamp(forward * 0.90F, 0.0F, 0.95F);
            sideSway = Mth.clamp(side * 0.58F, -0.40F, 0.40F);
        } else {
            float speed = (float) entity.getDeltaMovement().horizontalDistance();
            forwardLift = Mth.clamp(speed * 2.6F, 0.0F, 0.78F);
            verticalLift = Mth.clamp((float) -entity.getDeltaMovement().y * 0.45F, -0.06F, 0.50F);
            sideSway = 0.0F;
        }

        // 轻盈法袍：静止也有柔和幽冥浮风 + 更灵动的下摆延迟波浪
        float crouchBoost = entity.isCrouching() ? 0.24F : 0.0F;
        float windAmp = 0.055F + forwardLift * 0.13F;
        float waveTop = Mth.sin(age * 0.18F) * windAmp;
        float waveBottom = Mth.sin(age * 0.18F - 1.25F) * (windAmp * 1.85F);

        // 上段长布披（基础角 0.175 rad ≈ 10°，最大抬升约 70°）
        this.soulClothTop.xRot = Mth.clamp(0.18F + forwardLift * 0.85F + verticalLift * 0.78F + crouchBoost + waveTop, 0.14F, 1.22F);
        this.soulClothTop.zRot = Mth.clamp(-sideSway * 0.68F + Mth.cos(age * 0.15F) * 0.04F, -0.34F, 0.34F);
        this.soulClothTop.yRot = Mth.clamp(sideSway * 0.38F, -0.22F, 0.22F);

        // 下摆（柔和大幅延迟波浪，跑动/浮空时极为飘逸）
        this.soulClothBottom.xRot = Mth.clamp(0.175F + forwardLift * 0.58F + verticalLift * 0.45F + waveBottom, 0.05F, 0.88F);
        this.soulClothBottom.zRot = Mth.clamp(-sideSway * 0.48F + Mth.cos(age * 0.15F - 1.25F) * 0.06F, -0.28F, 0.28F);
    }

    public static LayerDefinition createLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        // 原版头部骨骼（内层幽灵铁质半面甲 + 灵质发光眼缝 + soul_hood 兜帽环）
        PartDefinition head = partdefinition.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(0.45F))
                        .texOffs(32, 0).addBox(-3.0F, -3.2F, -4.8F, 6.0F, 3.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        // 灵魂兜帽环（挂在 head 下：深邃暗蓝尖拱帽檐 + 左右垂布檐 + 围脖环 + 下垂帽尾）
        PartDefinition soul_hood = head.addOrReplaceChild("soul_hood",
                CubeListBuilder.create()
                        .texOffs(0, 16).addBox(-5.0F, -9.8F, -5.5F, 10.0F, 2.0F, 11.0F, new CubeDeformation(0.0F))
                        .texOffs(0, 29).addBox(-3.0F, -10.8F, -4.5F, 6.0F, 1.0F, 9.0F, new CubeDeformation(0.0F))
                        .texOffs(32, 24).addBox(-5.4F, -8.2F, -5.4F, 2.0F, 8.0F, 10.0F, new CubeDeformation(0.0F))
                        .texOffs(56, 24).addBox(3.4F, -8.2F, -5.4F, 2.0F, 8.0F, 10.0F, new CubeDeformation(0.0F))
                        .texOffs(80, 24).addBox(-5.0F, -8.2F, 4.2F, 10.0F, 8.0F, 1.0F, new CubeDeformation(0.0F))
                        .texOffs(0, 40).addBox(-5.0F, -0.8F, -4.4F, 10.0F, 2.0F, 9.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        // 兜帽后脑自然下垂尖帽尾（打造神秘幽冥祭司侧面剪影）
        PartDefinition soul_hood_tail = soul_hood.addOrReplaceChild("soul_hood_tail",
                CubeListBuilder.create()
                        .texOffs(32, 16).addBox(-3.5F, -1.0F, 0.0F, 7.0F, 4.0F, 3.0F, new CubeDeformation(0.0F))
                        .texOffs(52, 16).addBox(-2.0F, 0.0F, 2.5F, 4.0F, 3.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, -7.2F, 4.5F, -0.4189F, 0.0F, 0.0F));

        // 原版 hat 骨骼占位
        PartDefinition hat = partdefinition.addOrReplaceChild("hat",
                CubeListBuilder.create(),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        // 原版 body 骨骼（胸甲子组/圆形肩垫/发光缝隙/长布披 + 护腿法袍裙摆）
        PartDefinition body = partdefinition.addOrReplaceChild("body",
                CubeListBuilder.create(),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        // 灵魂胸甲躯干子组（深海青蓝铁甲 + 冰银胸骨镶边 + 灵质核心裂隙）
        PartDefinition soul_chest_armor = body.addOrReplaceChild("soul_chest_armor",
                CubeListBuilder.create()
                        .texOffs(64, 0).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, new CubeDeformation(0.45F))
                        .texOffs(88, 0).addBox(-4.2F, 0.6F, -3.1F, 8.0F, 6.0F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(88, 10).addBox(-4.2F, 7.6F, -2.9F, 8.0F, 3.0F, 1.0F, new CubeDeformation(0.0F))
                        .texOffs(108, 0).addBox(-3.6F, 0.2F, -3.5F, 2.0F, 10.0F, 1.0F, new CubeDeformation(0.0F))
                        .texOffs(116, 0).addBox(1.6F, 0.2F, -3.5F, 2.0F, 10.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        // 右侧躯干灵质发光能量缝隙导轨（深暗铁框夹着灵质青发光缝）
        PartDefinition soul_seam_r = body.addOrReplaceChild("soul_seam_r",
                CubeListBuilder.create()
                        .texOffs(108, 12).addBox(-0.5F, 0.0F, -1.5F, 1.0F, 7.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(-4.65F, 1.6F, -0.8F, 0.0F, 0.0F, 0.0698F));

        // 左侧躯干灵质发光能量缝隙导轨（对称）
        PartDefinition soul_seam_l = body.addOrReplaceChild("soul_seam_l",
                CubeListBuilder.create()
                        .texOffs(116, 12).addBox(-0.5F, 0.0F, -1.5F, 1.0F, 7.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(4.65F, 1.6F, -0.8F, 0.0F, 0.0F, -0.0698F));

        // 右侧圆形肩垫（圆润三层弧面阶梯造型 + 冰银顶环与灵质缝）
        PartDefinition soul_pad_r = body.addOrReplaceChild("soul_pad_r",
                CubeListBuilder.create()
                        .texOffs(0, 52).addBox(-4.6F, -0.4F, -2.5F, 5.0F, 4.0F, 5.0F, new CubeDeformation(0.0F))
                        .texOffs(20, 52).addBox(-3.8F, -1.4F, -2.0F, 4.0F, 1.0F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(36, 52).addBox(-5.2F, 0.4F, -2.0F, 1.0F, 3.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(-4.4F, 0.8F, 0.0F, 0.0F, 0.0F, -0.1396F));

        // 左侧圆形肩垫（对称圆润三层弧面造型）
        PartDefinition soul_pad_l = body.addOrReplaceChild("soul_pad_l",
                CubeListBuilder.create()
                        .texOffs(46, 52).addBox(-0.4F, -0.4F, -2.5F, 5.0F, 4.0F, 5.0F, new CubeDeformation(0.0F))
                        .texOffs(66, 52).addBox(-0.2F, -1.4F, -2.0F, 4.0F, 1.0F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(82, 52).addBox(4.2F, 0.4F, -2.0F, 1.0F, 3.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(4.4F, 0.8F, 0.0F, 0.0F, 0.0F, 0.1396F));

        // 长布披上半段（含厚重披肩与后背灵质法纹长布，下接 soul_cloth_bottom）
        PartDefinition soul_cloth_top = body.addOrReplaceChild("soul_cloth_top",
                CubeListBuilder.create()
                        .texOffs(64, 62).addBox(-5.0F, -0.6F, -1.2F, 10.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(88, 62).addBox(-4.5F, 0.4F, -0.5F, 9.0F, 9.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, 0.4F, 2.8F, 0.1745F, 0.0F, 0.0F));

        // 长布披下摆（宽大飘逸，冰银符文底边 + 中央灵质发光竖纹）
        PartDefinition soul_cloth_bottom = soul_cloth_top.addOrReplaceChild("soul_cloth_bottom",
                CubeListBuilder.create()
                        .texOffs(64, 74).addBox(-5.5F, 0.0F, -0.5F, 11.0F, 9.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, 9.4F, 0.0F, 0.1745F, 0.0F, 0.0F));

        // 护腿专属长袍分叉裙摆组（左右微外张 A 字袍摆，挂在 body 下，护腿槽显示）
        PartDefinition soul_robe_skirt = body.addOrReplaceChild("soul_robe_skirt",
                CubeListBuilder.create(),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        // 右侧微外张法袍裙摆（A 字飘逸感）
        PartDefinition soul_robe_skirt_r = soul_robe_skirt.addOrReplaceChild("soul_robe_skirt_r",
                CubeListBuilder.create()
                        .texOffs(0, 66).addBox(-1.5F, 0.0F, -2.6F, 3.0F, 8.0F, 5.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(-3.0F, 10.5F, 0.0F, 0.0F, 0.0F, 0.1571F));

        // 左侧微外张法袍裙摆（A 字飘逸感）
        PartDefinition soul_robe_skirt_l = soul_robe_skirt.addOrReplaceChild("soul_robe_skirt_l",
                CubeListBuilder.create()
                        .texOffs(16, 66).addBox(-1.5F, 0.0F, -2.6F, 3.0F, 8.0F, 5.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(3.0F, 10.5F, 0.0F, 0.0F, 0.0F, -0.1571F));

        // 原版 right_arm 骨骼（深海法铠袖 + 冰银灵质束腕）
        PartDefinition right_arm = partdefinition.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(32, 66).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, new CubeDeformation(0.4F))
                        .texOffs(0, 80).addBox(-3.0F, 5.5F, -2.0F, 4.0F, 3.0F, 4.0F, new CubeDeformation(0.62F)),
                PartPose.offset(-5.0F, 2.0F, 0.0F));

        // 原版 left_arm 骨骼（深海法铠袖 + 冰银灵质束腕）
        PartDefinition left_arm = partdefinition.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(48, 66).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, new CubeDeformation(0.4F))
                        .texOffs(16, 80).addBox(-1.0F, 5.5F, -2.0F, 4.0F, 3.0F, 4.0F, new CubeDeformation(0.62F)),
                PartPose.offset(5.0F, 2.0F, 0.0F));

        // 原版 right_leg 骨骼（灵魂护腿 + 幽冥铁靴）
        PartDefinition right_leg = partdefinition.addOrReplaceChild("right_leg",
                CubeListBuilder.create(),
                PartPose.offset(-1.9F, 12.0F, 0.0F));

        // 右腿护腿（深海青蓝法袍内衬 + 纵向灵质光缝）
        PartDefinition soul_thigh_r = right_leg.addOrReplaceChild("soul_thigh_r",
                CubeListBuilder.create()
                        .texOffs(0, 90).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 7.0F, 4.0F, new CubeDeformation(0.42F)),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        // 右脚幽冥铁靴（修长冰银踝环靴筒 + 尖锐灵质鞋头）
        PartDefinition soul_boot_r = right_leg.addOrReplaceChild("soul_boot_r",
                CubeListBuilder.create()
                        .texOffs(32, 90).addBox(-2.0F, 7.0F, -2.0F, 4.0F, 5.0F, 4.0F, new CubeDeformation(0.55F))
                        .texOffs(50, 90).addBox(-1.5F, 9.8F, -3.4F, 3.0F, 2.0F, 2.0F, new CubeDeformation(0.1F)),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        // 原版 left_leg 骨骼（灵魂护腿 + 幽冥铁靴）
        PartDefinition left_leg = partdefinition.addOrReplaceChild("left_leg",
                CubeListBuilder.create(),
                PartPose.offset(1.9F, 12.0F, 0.0F));

        // 左腿护腿（深海青蓝法袍内衬 + 纵向灵质光缝）
        PartDefinition soul_thigh_l = left_leg.addOrReplaceChild("soul_thigh_l",
                CubeListBuilder.create()
                        .texOffs(16, 90).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 7.0F, 4.0F, new CubeDeformation(0.42F)),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        // 左脚幽冥铁靴（修长冰银踝环靴筒 + 尖锐灵质鞋头）
        PartDefinition soul_boot_l = left_leg.addOrReplaceChild("soul_boot_l",
                CubeListBuilder.create()
                        .texOffs(32, 100).addBox(-2.0F, 7.0F, -2.0F, 4.0F, 5.0F, 4.0F, new CubeDeformation(0.55F))
                        .texOffs(50, 100).addBox(-1.5F, 9.8F, -3.4F, 3.0F, 2.0F, 2.0F, new CubeDeformation(0.1F)),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        return LayerDefinition.create(meshdefinition, 128, 128);
    }
}
