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
 * 虚空套 3D 盔甲完整模型（头盔 + 胸甲/肩甲/臂甲/战披 + 护腿/腰甲/护膝 + 重甲战靴）
 * 贴图尺寸：128x128，独立 Box UV，无跨部件重叠
 */
public class VoidArmorModel extends HumanoidModel<LivingEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            new ResourceLocation("goetyarcana", "void_armor"), "main");

    private final ModelPart voidCape;
    private final ModelPart voidCapeLower;

    public VoidArmorModel(ModelPart root) {
        super(root);
        this.voidCape = this.body.getChild("void_cape");
        this.voidCapeLower = this.voidCape.getChild("void_cape_lower");
    }

    @Override
    public void setupAnim(LivingEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        applyCapePhysics(entity, Minecraft.getInstance().getFrameTime());
    }

    /**
     * 两段式虚空战披物理飘动（厚重织锦质感：沉稳风阻抬升 + 延迟相位 S 型下摆波浪）。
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

            // 投影到角色朝向：前进风阻、左右转身甩尾、下落升力
            float forward = (float) Math.max(0.0, dx * sinYaw + dz * cosYaw);
            float side = (float) (dx * cosYaw - dz * sinYaw);
            verticalLift = Mth.clamp((float) dy * 0.45F, -0.10F, 0.55F);
            forwardLift = Mth.clamp(forward * 0.72F, 0.0F, 0.75F);
            sideSway = Mth.clamp(side * 0.45F, -0.32F, 0.32F);
        } else {
            // 非玩家实体（盔甲架/怪物）退化为行走速度 + 微风
            float speed = (float) entity.getDeltaMovement().horizontalDistance();
            forwardLift = Mth.clamp(speed * 2.2F, 0.0F, 0.60F);
            verticalLift = Mth.clamp((float) -entity.getDeltaMovement().y * 0.35F, -0.06F, 0.40F);
            sideSway = 0.0F;
        }

        // 厚重战披：低频微风 + 潜行防穿腿补偿
        float crouchBoost = entity.isCrouching() ? 0.22F : 0.0F;
        float windAmp = 0.035F + forwardLift * 0.10F;
        float waveTop = Mth.sin(age * 0.14F) * windAmp;
        float waveBottom = Mth.sin(age * 0.14F - 1.15F) * (windAmp * 1.65F);

        // 上段战披（基础角 0.21 rad ≈ 12°，最大抬升约 55°）
        this.voidCape.xRot = Mth.clamp(0.21F + forwardLift * 0.72F + verticalLift * 0.65F + crouchBoost + waveTop, 0.14F, 0.96F);
        this.voidCape.zRot = Mth.clamp(-sideSway * 0.55F + Mth.cos(age * 0.11F) * 0.025F, -0.26F, 0.26F);
        this.voidCape.yRot = Mth.clamp(sideSway * 0.30F, -0.18F, 0.18F);

        // 下摆（延迟相位更大弯折，跑动时拉出 S 形织锦拖尾）
        this.voidCapeLower.xRot = Mth.clamp(0.14F + forwardLift * 0.48F + verticalLift * 0.35F + waveBottom, 0.04F, 0.72F);
        this.voidCapeLower.zRot = Mth.clamp(-sideSway * 0.38F + Mth.cos(age * 0.11F - 1.15F) * 0.04F, -0.22F, 0.22F);
    }

    public static LayerDefinition createLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        // 原版头部骨骼（含已验收的虚空重盔主体与分层外甲）
        PartDefinition head = partdefinition.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(0.55F))
                        .texOffs(32, 0).addBox(-5.0F, -8.8F, -5.2F, 10.0F, 3.0F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(56, 0).addBox(-1.0F, -6.0F, -5.5F, 2.0F, 3.0F, 1.0F, new CubeDeformation(0.0F))
                        .texOffs(0, 16).addBox(-5.2F, -5.8F, -5.0F, 3.0F, 5.0F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(14, 16).addBox(2.2F, -5.8F, -5.0F, 3.0F, 5.0F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(32, 5).addBox(-2.0F, -2.0F, -5.1F, 4.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(28, 18).addBox(-5.2F, -8.2F, -1.0F, 1.0F, 7.0F, 6.0F, new CubeDeformation(0.0F))
                        .texOffs(42, 18).addBox(4.2F, -8.2F, -1.0F, 1.0F, 7.0F, 6.0F, new CubeDeformation(0.0F))
                        .texOffs(32, 9).addBox(-5.0F, -8.2F, 4.2F, 10.0F, 8.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        // 头顶中轴三段递进虚空冠脊，带暗铜脊棱与上沿高光
        PartDefinition void_crest = head.addOrReplaceChild("void_crest",
                CubeListBuilder.create()
                        .texOffs(0, 25).addBox(-1.0F, -2.0F, -5.0F, 2.0F, 2.0F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(12, 25).addBox(-1.0F, -3.2F, -1.0F, 2.0F, 3.0F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(54, 9).addBox(-1.0F, -2.4F, 3.0F, 2.0F, 3.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.0F, -8.5F, 0.0F));

        // 右侧额角虚空王冠巨角（向外张开并凌厉后掠）
        PartDefinition void_horn_r = head.addOrReplaceChild("void_horn_r",
                CubeListBuilder.create()
                        .texOffs(56, 15).addBox(-1.0F, -3.6F, -1.0F, 2.0F, 4.0F, 2.0F, new CubeDeformation(0.22F)),
                PartPose.offsetAndRotation(-4.3F, -7.8F, -1.6F, -0.384F, -0.2094F, -0.6632F));

        // 右角中段（饱满厚实、向后上方顺畅掠起）
        PartDefinition void_horn_r_mid = void_horn_r.addOrReplaceChild("void_horn_r_mid",
                CubeListBuilder.create()
                        .texOffs(110, 0).addBox(-1.0F, -3.6F, -1.0F, 2.0F, 4.0F, 2.0F, new CubeDeformation(-0.1F)),
                PartPose.offsetAndRotation(-0.1F, -3.2F, 0.25F, -0.3142F, 0.0F, 0.2094F));

        // 右角锋利尖端（修长后掠收尖）
        PartDefinition void_horn_r_tip = void_horn_r_mid.addOrReplaceChild("void_horn_r_tip",
                CubeListBuilder.create()
                        .texOffs(118, 0).addBox(-0.5F, -3.8F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.12F)),
                PartPose.offsetAndRotation(0.0F, -3.3F, 0.25F, -0.2793F, 0.0F, 0.1745F));

        // 左侧额角虚空王冠巨角（向外张开并凌厉后掠）
        PartDefinition void_horn_l = head.addOrReplaceChild("void_horn_l",
                CubeListBuilder.create()
                        .texOffs(110, 6).addBox(-1.0F, -3.6F, -1.0F, 2.0F, 4.0F, 2.0F, new CubeDeformation(0.22F)),
                PartPose.offsetAndRotation(4.3F, -7.8F, -1.6F, -0.384F, 0.2094F, 0.6632F));

        // 左角中段（饱满厚实、向后上方顺畅掠起）
        PartDefinition void_horn_l_mid = void_horn_l.addOrReplaceChild("void_horn_l_mid",
                CubeListBuilder.create()
                        .texOffs(110, 12).addBox(-1.0F, -3.6F, -1.0F, 2.0F, 4.0F, 2.0F, new CubeDeformation(-0.1F)),
                PartPose.offsetAndRotation(0.1F, -3.2F, 0.25F, -0.3142F, 0.0F, -0.2094F));

        // 左角锋利尖端（修长后掠收尖）
        PartDefinition void_horn_l_tip = void_horn_l_mid.addOrReplaceChild("void_horn_l_tip",
                CubeListBuilder.create()
                        .texOffs(118, 6).addBox(-0.5F, -3.8F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.12F)),
                PartPose.offsetAndRotation(0.0F, -3.3F, 0.25F, -0.2793F, 0.0F, -0.1745F));

        // 后颈外斜护板，拉长侧面重甲剪影
        PartDefinition void_nape = head.addOrReplaceChild("void_nape",
                CubeListBuilder.create()
                        .texOffs(44, 5).addBox(-4.0F, 0.0F, -0.5F, 8.0F, 3.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, -1.0F, 4.5F, 0.3142F, 0.0F, 0.0F));

        // 原版 hat 骨骼（预留）
        PartDefinition hat = partdefinition.addOrReplaceChild("hat",
                CubeListBuilder.create(),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        // 原版 body 骨骼（胸甲子组/肩甲/战披 + 护腿三片腰甲，支持分槽显隐）
        PartDefinition body = partdefinition.addOrReplaceChild("body",
                CubeListBuilder.create(),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        // 胸甲专属躯干子组（支持分槽显隐，避免与护腿腰甲混搭冲突）
        PartDefinition void_chest_armor = body.addOrReplaceChild("void_chest_armor",
                CubeListBuilder.create()
                        .texOffs(64, 0).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, new CubeDeformation(0.55F))
                        .texOffs(64, 16).addBox(-4.5F, 0.4F, -3.4F, 9.0F, 5.0F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(64, 23).addBox(-4.0F, 5.4F, -3.0F, 8.0F, 3.0F, 1.0F, new CubeDeformation(0.0F))
                        .texOffs(64, 27).addBox(-4.5F, 8.4F, -3.2F, 9.0F, 3.0F, 1.0F, new CubeDeformation(0.0F))
                        .texOffs(88, 0).addBox(-4.5F, -1.6F, 1.8F, 9.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
                        .texOffs(88, 3).addBox(-4.8F, -1.4F, -2.2F, 1.0F, 2.0F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(98, 3).addBox(3.8F, -1.4F, -2.2F, 1.0F, 2.0F, 4.0F, new CubeDeformation(0.0F))
                        .texOffs(88, 16).addBox(-4.5F, 0.4F, 2.2F, 9.0F, 8.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        // 右侧外扩分层重肩甲（挂在 body 下，比原版外扩 2px 并微上翘）
        PartDefinition void_pauldron_r = body.addOrReplaceChild("void_pauldron_r",
                CubeListBuilder.create()
                        .texOffs(64, 38).addBox(-5.0F, -0.6F, -3.0F, 5.0F, 5.0F, 6.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(-4.5F, 0.8F, 0.0F, 0.0F, 0.0F, 0.2443F));

        // 右侧肩甲上层外翘尖冠板（紧密咬合下层肩甲）
        PartDefinition void_pauldron_r_cap = void_pauldron_r.addOrReplaceChild("void_pauldron_r_cap",
                CubeListBuilder.create()
                        .texOffs(64, 31).addBox(-3.4F, -1.6F, -2.5F, 5.0F, 2.0F, 5.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(-1.6F, -0.5F, 0.0F, 0.0F, 0.0F, 0.2094F));

        // 左侧外扩分层重肩甲（挂在 body 下，比原版外扩 2px 并微上翘）
        PartDefinition void_pauldron_l = body.addOrReplaceChild("void_pauldron_l",
                CubeListBuilder.create()
                        .texOffs(86, 38).addBox(0.0F, -0.6F, -3.0F, 5.0F, 5.0F, 6.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(4.5F, 0.8F, 0.0F, 0.0F, 0.0F, -0.2443F));

        // 左侧肩甲上层外翘尖冠板（紧密咬合下层肩甲）
        PartDefinition void_pauldron_l_cap = void_pauldron_l.addOrReplaceChild("void_pauldron_l_cap",
                CubeListBuilder.create()
                        .texOffs(84, 31).addBox(-1.6F, -1.6F, -2.5F, 5.0F, 2.0F, 5.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(1.6F, -0.5F, 0.0F, 0.0F, 0.0F, -0.2094F));

        // 虚空暗紫长战披（挂在 body 下，紧接背甲上沿）
        PartDefinition void_cape = body.addOrReplaceChild("void_cape",
                CubeListBuilder.create()
                        .texOffs(64, 50).addBox(-4.5F, 0.0F, -0.5F, 9.0F, 10.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, 0.8F, 3.3F, 0.2094F, 0.0F, 0.0F));

        // 战披下摆（略宽且再微后飘，拉出重甲魔导背影）
        PartDefinition void_cape_lower = void_cape.addOrReplaceChild("void_cape_lower",
                CubeListBuilder.create()
                        .texOffs(64, 62).addBox(-5.0F, 0.0F, -0.5F, 10.0F, 7.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, 9.6F, 0.0F, 0.1396F, 0.0F, 0.0F));

        // 正中前裙甲/护裆垂片（向前微翻，嵌精致虚空符文与暗铜底边）
        PartDefinition void_tasset_c = body.addOrReplaceChild("void_tasset_c",
                CubeListBuilder.create()
                        .texOffs(0, 74).addBox(-2.0F, 0.0F, -0.5F, 4.0F, 6.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, 10.6F, -2.7F, -0.2443F, 0.0F, 0.0F));

        // 右侧外翻腰甲（挂在 body 下，护腿槽显示）
        PartDefinition void_tasset_r = body.addOrReplaceChild("void_tasset_r",
                CubeListBuilder.create()
                        .texOffs(12, 74).addBox(-0.5F, 0.0F, -3.0F, 1.0F, 6.0F, 6.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(-4.4F, 10.4F, 0.0F, 0.0F, 0.0F, 0.2793F));

        // 左侧外翻腰甲（挂在 body 下，护腿槽显示）
        PartDefinition void_tasset_l = body.addOrReplaceChild("void_tasset_l",
                CubeListBuilder.create()
                        .texOffs(28, 74).addBox(-0.5F, 0.0F, -3.0F, 1.0F, 6.0F, 6.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(4.4F, 10.4F, 0.0F, 0.0F, 0.0F, -0.2793F));

        // 原版 right_arm 骨骼（修身内袖 + 贴合前臂护腕 + 外侧护臂甲片）
        PartDefinition right_arm = partdefinition.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(0, 44).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, new CubeDeformation(0.4F))
                        .texOffs(16, 44).addBox(-3.0F, 4.0F, -2.0F, 4.0F, 5.0F, 4.0F, new CubeDeformation(0.62F))
                        .texOffs(16, 54).addBox(-4.1F, 3.8F, -1.5F, 1.0F, 5.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-5.0F, 2.0F, 0.0F));

        // 原版 left_arm 骨骼（修身内袖 + 贴合前臂护腕 + 外侧护臂甲片）
        PartDefinition left_arm = partdefinition.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(36, 44).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, new CubeDeformation(0.4F))
                        .texOffs(0, 60).addBox(-1.0F, 4.0F, -2.0F, 4.0F, 5.0F, 4.0F, new CubeDeformation(0.62F))
                        .texOffs(26, 54).addBox(3.1F, 3.8F, -1.5F, 1.0F, 5.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offset(5.0F, 2.0F, 0.0F));

        // 原版 right_leg 骨骼（含护腿大腿甲、立体护膝与重甲战靴）
        PartDefinition right_leg = partdefinition.addOrReplaceChild("right_leg",
                CubeListBuilder.create(),
                PartPose.offset(-1.9F, 12.0F, 0.0F));

        // 右大腿护甲（护腿槽显示）
        PartDefinition void_thigh_r = right_leg.addOrReplaceChild("void_thigh_r",
                CubeListBuilder.create()
                        .texOffs(44, 74).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 7.0F, 4.0F, new CubeDeformation(0.45F)),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        // 右腿立体护膝（护腿槽显示，挂在 right_leg 下）
        PartDefinition void_knee_r = right_leg.addOrReplaceChild("void_knee_r",
                CubeListBuilder.create()
                        .texOffs(0, 88).addBox(-1.5F, 0.0F, -0.5F, 3.0F, 3.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, 4.2F, -2.6F, -0.1396F, 0.0F, 0.0F));

        // 右脚重甲战靴（靴子槽显示：加厚靴筒 + 前突装甲鞋头 + 外侧脚踝护翼）
        PartDefinition void_boot_r = right_leg.addOrReplaceChild("void_boot_r",
                CubeListBuilder.create()
                        .texOffs(64, 74).addBox(-2.0F, 7.0F, -2.0F, 4.0F, 5.0F, 4.0F, new CubeDeformation(0.58F))
                        .texOffs(82, 74).addBox(-2.0F, 9.8F, -3.2F, 4.0F, 2.0F, 2.0F, new CubeDeformation(0.15F))
                        .texOffs(96, 74).addBox(-2.8F, 7.6F, -1.0F, 1.0F, 3.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        // 原版 left_leg 骨骼（含护腿大腿甲、立体护膝与重甲战靴）
        PartDefinition left_leg = partdefinition.addOrReplaceChild("left_leg",
                CubeListBuilder.create(),
                PartPose.offset(1.9F, 12.0F, 0.0F));

        // 左大腿护甲（护腿槽显示）
        PartDefinition void_thigh_l = left_leg.addOrReplaceChild("void_thigh_l",
                CubeListBuilder.create()
                        .texOffs(44, 86).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 7.0F, 4.0F, new CubeDeformation(0.45F)),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        // 左腿立体护膝（护腿槽显示，挂在 left_leg 下）
        PartDefinition void_knee_l = left_leg.addOrReplaceChild("void_knee_l",
                CubeListBuilder.create()
                        .texOffs(10, 88).addBox(-1.5F, 0.0F, -0.5F, 3.0F, 3.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offsetAndRotation(0.0F, 4.2F, -2.6F, -0.1396F, 0.0F, 0.0F));

        // 左脚重甲战靴（靴子槽显示：加厚靴筒 + 前突装甲鞋头 + 外侧脚踝护翼）
        PartDefinition void_boot_l = left_leg.addOrReplaceChild("void_boot_l",
                CubeListBuilder.create()
                        .texOffs(64, 86).addBox(-2.0F, 7.0F, -2.0F, 4.0F, 5.0F, 4.0F, new CubeDeformation(0.58F))
                        .texOffs(82, 86).addBox(-2.0F, 9.8F, -3.2F, 4.0F, 2.0F, 2.0F, new CubeDeformation(0.15F))
                        .texOffs(96, 86).addBox(1.8F, 7.6F, -1.0F, 1.0F, 3.0F, 3.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        return LayerDefinition.create(meshdefinition, 128, 128);
    }
}
