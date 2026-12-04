package com.goetyarcana.client.renderer;

import com.goetyarcana.client.fx.SoulFormVisualHandler;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 灵魂濒死（灵魂形态 10 秒）零 Mixin 纯 Forge 事件版「渐隐残魂」渲染器！
 *
 * 优势：
 * - 100% 纯 Forge 公开 API（RenderPlayerEvent.Pre），彻底不需要任何 Mixin / Refmap，绝不会触发 Forge 安全模式！
 * - 玩家进入灵魂形态后，自动取消原版不透明模型绘制，改为绘制带幽蓝灵体染色的半透明残魂本体 + 流动残魂气场外晕；
 * - 随着 10 秒倒计时推进，本体不透明度从 1.00 -> 0.72 -> 0.26 -> 0.00 平滑消散，最后彻底消失不见！
 *
 * 接入方式：
 * - 直接放入客户端包即可自动注册（@Mod.EventBusSubscriber），无需修改 Mixin，也无需再挂 SoulFormAuraLayer。
 * - 只需确保启动时已调用 SoulFormVisualHandler.setRemainRatioProvider(...)。
 */
@Mod.EventBusSubscriber(modid = "goetyarcana", value = Dist.CLIENT)
public final class SoulFormGhostRenderer {

    private static final ResourceLocation AURA_TEX =
            new ResourceLocation("goetyarcana", "textures/entity/soul_form_aura.png");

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

        // Pass 1：带幽灵冰蓝染色的半透明渐隐残魂本体（随 10 秒倒计时平滑消散至 0！）
        boolean urgent = remain <= 0.30F;
        float r = urgent ? 0.85F : 0.65F;
        float g = urgent ? 0.97F : 0.92F;
        float b = 1.00F;
        VertexConsumer bodyVc = buffers.getBuffer(RenderType.entityTranslucent(renderer.getTextureLocation(player)));
        model.renderToBuffer(poseStack, bodyVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, r, g, b, alpha);

        // Pass 2：周身向上升腾的流动苍蓝残魂气场外晕（以脚底 y=1.50F 为锚点，随本体同步淡出）
        float auraFade = remain < 0.15F ? (remain / 0.15F) : 1.0F;
        if (auraFade > 0.01F) {
            float speed = urgent ? 0.055F : 0.025F;
            float scrollU = ageInTicks * 0.008F;
            float scrollV = -ageInTicks * speed;
            float pulse = 0.5F + 0.5F * Mth.sin(ageInTicks * (urgent ? 0.55F : 0.22F));
            float intensity = (0.46F + 0.22F * pulse) * auraFade;

            float expandXZ = 1.12F + (1.0F - remain) * 0.06F;
            float expandY = 1.04F + (1.0F - remain) * 0.03F;

            poseStack.pushPose();
            poseStack.translate(0.0F, 1.50F, 0.0F);
            poseStack.scale(expandXZ, expandY, expandXZ);
            poseStack.translate(0.0F, -1.50F, 0.0F);
            VertexConsumer auraVc = buffers.getBuffer(RenderType.energySwirl(AURA_TEX, scrollU, scrollV));
            model.renderToBuffer(poseStack, auraVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    (urgent ? 0.72F : 0.32F) * intensity,
                    (urgent ? 0.96F : 0.84F) * intensity,
                    1.00F * intensity,
                    1.0F);
            poseStack.popPose();
        }

        poseStack.popPose();
    }
}
