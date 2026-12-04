package com.goetyarcana.client.renderer;

import com.goetyarcana.client.fx.SoulFormVisualHandler;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 灵魂濒死（灵魂形态 10 秒）零 Mixin 纯 Forge 事件版「连同盔甲一起平滑渐隐」渲染器！
 *
 * 特点：
 * - 100% 纯 Forge 公开 API（RenderPlayerEvent.Pre），绝不需要 Mixin，彻底告别 Forge 安全模式；
 * - 去掉笨重外层方块蓝壳，只保留干净高级的幽灵冰蓝微光染色 + 蒸腾灵火粒子；
 * - 玩家本体 + 全身 4 件 3D 盔甲（含灵魂套兜帽/肩甲/动态长布披/靴子，通过 Forge IClientItemExtensions 自动获取）
 *   随 10 秒倒计时一起从 100% -> 72% -> 26% -> 0% 平滑半透明羽化，最后彻底消失不见！
 */
@Mod.EventBusSubscriber(modid = "goetyarcana", value = Dist.CLIENT)
public final class SoulFormGhostRenderer {

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private static HumanoidModel<LivingEntity> defaultInnerArmor;
    private static HumanoidModel<LivingEntity> defaultOuterArmor;

    private SoulFormGhostRenderer() {}

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer player)) {
            return;
        }
        float remain = SoulFormVisualHandler.getRemainRatio(player);
        if (remain < 0.0F) {
            return; // 非灵魂形态，走原版正常渲染
        }

        // 取消原版不透明绘制（零 Mixin 安全接管！）
        event.setCanceled(true);

        float alpha = SoulFormVisualHandler.getBodyAlpha(player);
        if (alpha <= 0.02F) {
            return; // 最后彻底消散直至没有！
        }

        float pt = event.getPartialTick();
        float ageInTicks = player.tickCount + pt;
        PlayerRenderer renderer = event.getRenderer();
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();

        float bodyYaw = Mth.rotLerp(pt, player.yBodyRotO, player.yBodyRot);
        float headYaw = Mth.rotLerp(pt, player.yHeadRotO, player.yHeadRot);
        float netHeadYaw = Mth.wrapDegrees(headYaw - bodyYaw);
        float headPitch = Mth.lerp(pt, player.xRotO, player.getXRot());

        float limbSwing = player.walkAnimation.position(pt);
        float limbSwingAmount = Math.min(1.0F, player.walkAnimation.speed(pt));

        poseStack.pushPose();
        // 与原版 LivingEntityRenderer 完全一致的身体朝向与滑翔姿态变换
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - bodyYaw));
        if (player.isFallFlying()) {
            float rollTicks = (float) player.getFallFlyingTicks() + pt;
            float glideFrac = Mth.clamp(rollTicks * rollTicks / 100.0F, 0.0F, 1.0F);
            poseStack.mulPose(Axis.XP.rotationDegrees(glideFrac * (-90.0F - headPitch)));
            Vec3 look = player.getViewVector(pt);
            Vec3 vel = player.getDeltaMovement();
            double d0 = vel.horizontalDistanceSqr();
            double d1 = look.horizontalDistanceSqr();
            if (d0 > 0.0 && d1 > 0.0) {
                double d2 = (vel.x * look.x + vel.z * look.z) / Math.sqrt(d0 * d1);
                double d3 = vel.x * look.z - vel.z * look.x;
                poseStack.mulPose(Axis.YP.rotation((float) (Math.signum(d3) * Math.acos(Mth.clamp(d2, -1.0, 1.0)))));
            }
        }

        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.scale(0.9375F, 0.9375F, 0.9375F);
        poseStack.translate(0.0F, -1.501F, 0.0F);

        model.attackTime = player.getAttackAnim(pt);
        model.riding = player.isPassenger();
        model.young = false;
        model.crouching = player.isCrouching();
        model.setAllVisible(true);
        model.prepareMobModel(player, limbSwing, limbSwingAmount, pt);
        model.setupAnim(player, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);

        // 幽灵冰蓝微光染色（最后 3 秒泛白灼亮羽化）
        boolean urgent = remain <= 0.30F;
        float r = urgent ? 0.88F : 0.72F;
        float g = urgent ? 0.98F : 0.94F;
        float b = 1.00F;

        // Pass 1：半透明渐隐玩家本体
        VertexConsumer bodyVc = buffers.getBuffer(RenderType.entityTranslucent(renderer.getTextureLocation(player)));
        model.renderToBuffer(poseStack, bodyVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, r, g, b, alpha);

        // Pass 2：同步半透明渐隐全身 4 件 3D 盔甲（含灵魂套头盔/肩甲/动态长布披/靴子）
        renderTranslucentArmor(poseStack, buffers, player, model, r, g, b, alpha);

        poseStack.popPose();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void renderTranslucentArmor(PoseStack poseStack, MultiBufferSource buffers,
                                               AbstractClientPlayer player,
                                               PlayerModel<AbstractClientPlayer> parentModel,
                                               float r, float g, float b, float alpha) {
        ensureDefaultArmorModels();
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.isEmpty() || !(stack.getItem() instanceof ArmorItem armorItem)) {
                continue;
            }
            if (armorItem.getEquipmentSlot() != slot) {
                continue;
            }

            boolean inner = (slot == EquipmentSlot.LEGS);
            HumanoidModel<LivingEntity> baseModel = inner ? defaultInnerArmor : defaultOuterArmor;
            ((HumanoidModel) parentModel).copyPropertiesTo(baseModel);
            setPartVisibility(baseModel, slot);

            Model armorModel = IClientItemExtensions.of(stack)
                    .getGenericArmorModel(player, stack, slot, baseModel);
            if (armorModel instanceof HumanoidModel<?> hm) {
                ((HumanoidModel) parentModel).copyPropertiesTo(hm);
                setPartVisibility(hm, slot);
            }

            ResourceLocation tex = resolveArmorTexture(player, stack, armorItem, slot);
            VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(tex));
            armorModel.renderToBuffer(poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    r, g, b, alpha);
        }
    }

    private static void ensureDefaultArmorModels() {
        if (defaultInnerArmor == null || defaultOuterArmor == null) {
            var models = Minecraft.getInstance().getEntityModels();
            defaultInnerArmor = new HumanoidModel<>(models.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR));
            defaultOuterArmor = new HumanoidModel<>(models.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR));
        }
    }

    private static void setPartVisibility(HumanoidModel<?> model, EquipmentSlot slot) {
        model.setAllVisible(false);
        switch (slot) {
            case HEAD -> {
                model.head.visible = true;
                model.hat.visible = true;
            }
            case CHEST -> {
                model.body.visible = true;
                model.rightArm.visible = true;
                model.leftArm.visible = true;
            }
            case LEGS -> {
                model.body.visible = true;
                model.rightLeg.visible = true;
                model.leftLeg.visible = true;
            }
            case FEET -> {
                model.rightLeg.visible = true;
                model.leftLeg.visible = true;
            }
            default -> {}
        }
    }

    private static ResourceLocation resolveArmorTexture(AbstractClientPlayer player, ItemStack stack,
                                                        ArmorItem item, EquipmentSlot slot) {
        String matName = item.getMaterial().getName();
        String domain = "minecraft";
        int idx = matName.indexOf(':');
        if (idx != -1) {
            domain = matName.substring(0, idx);
            matName = matName.substring(idx + 1);
        }
        String defaultPath = String.format("%s:textures/models/armor/%s_layer_%d.png",
                domain, matName, slot == EquipmentSlot.LEGS ? 2 : 1);
        String resolved = ForgeHooksClient.getArmorTexture(player, stack, defaultPath, slot, null);
        return new ResourceLocation(resolved);
    }
}
