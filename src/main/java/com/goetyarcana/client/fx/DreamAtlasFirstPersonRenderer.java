package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.registry.ModDimensions;
import com.goetyarcana.registry.ModEffects;
import com.goetyarcana.registry.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import javax.annotation.Nullable;

/**
 * 「活体梦渊星图」原版地图风格第一人称手持渲染器（Phase 3A V3.2）
 * - 主手持星图且副手空着：复刻原版 renderTwoHandedMap，双手捧持暗星盘卷轴，随低头自动抬起
 * - 副手持星图（或另一手持物）：复刻原版 renderOneHandedMap，单手侧托卷轴
 * - 卷轴正上方直接浮起真 3D 星轨全息投影（周边真实 3D 地形/浮岛 或 V3 神殿 10 模块），无右下角重复小窗
 * - Shift+右键仍可随时展开全屏可交互 DreamAtlasScreen
 * - 零 Mixin / 零自定义 Shader / 零自发光渲染层 / 零关混色 / 零加法透明
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class DreamAtlasFirstPersonRenderer {

    private static final ResourceLocation TEX_BG =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/dream_atlas_bg.png");
    private static final ResourceLocation TEX_MIST =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/dream_atlas_mist.png");
    private static final ResourceLocation TEX_GLITCH =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/dream_atlas_glitch.png");

    private static final String UI = "gui.goetyarcana.dream_atlas.";

    private DreamAtlasFirstPersonRenderer() {}

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (event.isCanceled()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;

        boolean mainAtlas = player.getMainHandItem().is(ModItems.DREAM_ATLAS.get());
        boolean offAtlas = player.getOffhandItem().is(ModItems.DREAM_ATLAS.get());
        if (!mainAtlas && !offAtlas) return;

        boolean twoHanded = mainAtlas && player.getOffhandItem().isEmpty();
        InteractionHand hand = event.getHand();

        if (twoHanded) {
            // 双手捧持模式：只由 MAIN_HAND 绘制双臂 + 居中卷轴，取消副手避免空手重影
            if (hand == InteractionHand.OFF_HAND) {
                event.setCanceled(true);
                return;
            }
            event.setCanceled(true);
            renderTwoHandedAtlas(mc, player, event.getPoseStack(), event.getMultiBufferSource(),
                    event.getPackedLight(), event.getInterpolatedPitch(), event.getEquipProgress(),
                    event.getSwingProgress(), event.getPartialTick());
            return;
        }

        // 单手侧持模式：仅接管持有星图的那只手
        if (!event.getItemStack().is(ModItems.DREAM_ATLAS.get())) return;
        event.setCanceled(true);
        HumanoidArm arm = (hand == InteractionHand.MAIN_HAND) ? player.getMainArm() : player.getMainArm().getOpposite();
        renderOneHandedAtlas(mc, player, arm, event.getPoseStack(), event.getMultiBufferSource(),
                event.getPackedLight(), event.getEquipProgress(), event.getSwingProgress(), event.getPartialTick());
    }

    /** 复刻原版 ItemInHandRenderer.calculateMapTilt(float pitch)：低头时卷轴自动立向眼前。 */
    private static float calculateMapTilt(float pitch) {
        float f = 1.0F - pitch / 45.0F + 0.1F;
        f = Mth.clamp(f, 0.0F, 1.0F);
        return -Mth.cos(f * (float) Math.PI) * 0.5F + 0.5F;
    }

    private static void renderTwoHandedAtlas(
            Minecraft mc, LocalPlayer player, PoseStack pose, MultiBufferSource buffers,
            int light, float pitch, float equipProgress, float swingProgress, float partialTick
    ) {
        float f = Mth.sqrt(swingProgress);
        float f1 = -0.2F * Mth.sin(swingProgress * (float) Math.PI);
        float f2 = -0.4F * Mth.sin(f * (float) Math.PI);
        pose.translate(0.0F, -f1 / 2.0F, f2);

        float tilt = calculateMapTilt(pitch);
        pose.translate(0.0F, 0.04F + equipProgress * -1.2F + tilt * -0.5F, -0.72F);
        pose.mulPose(Axis.XP.rotationDegrees(tilt * -85.0F));

        if (!player.isInvisible()) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(90.0F));
            renderMapHand(mc, player, pose, buffers, light, HumanoidArm.RIGHT);
            renderMapHand(mc, player, pose, buffers, light, HumanoidArm.LEFT);
            pose.popPose();
        }

        float f3 = Mth.sin(f * (float) Math.PI);
        pose.mulPose(Axis.XP.rotationDegrees(f3 * 20.0F));
        pose.scale(2.0F, 2.0F, 2.0F);

        renderAtlasScrollAndHolo(mc, player, pose, buffers, light, partialTick);
    }

    private static void renderOneHandedAtlas(
            Minecraft mc, LocalPlayer player, HumanoidArm arm, PoseStack pose, MultiBufferSource buffers,
            int light, float equipProgress, float swingProgress, float partialTick
    ) {
        float side = (arm == HumanoidArm.RIGHT) ? 1.0F : -1.0F;
        pose.translate(side * 0.125F, -0.125F, 0.0F);

        if (!player.isInvisible()) {
            pose.pushPose();
            pose.mulPose(Axis.ZP.rotationDegrees(side * 10.0F));
            renderMapHand(mc, player, pose, buffers, light, arm);
            pose.popPose();
        }

        pose.pushPose();
        pose.translate(side * 0.51F, -0.08F + equipProgress * -1.2F, -0.75F);
        float f1 = Mth.sqrt(swingProgress);
        float f2 = Mth.sin(f1 * (float) Math.PI);
        float f3 = -0.5F * f2;
        float f4 = 0.4F * Mth.sin(f1 * ((float) Math.PI * 2.0F));
        float f5 = -0.3F * Mth.sin(swingProgress * (float) Math.PI);
        pose.translate(side * f3, f4 - 0.3F * f2, f5);
        pose.mulPose(Axis.XP.rotationDegrees(f2 * -45.0F));
        pose.mulPose(Axis.YP.rotationDegrees(side * f2 * -30.0F));

        renderAtlasScrollAndHolo(mc, player, pose, buffers, light, partialTick);
        pose.popPose();
    }

    /** 复刻原版 renderMapHand：调用 PlayerRenderer 绘制第一人称手臂（自动适配玩家皮肤与袖子）。 */
    private static void renderMapHand(
            Minecraft mc, LocalPlayer player, PoseStack pose, MultiBufferSource buffers,
            int light, HumanoidArm arm
    ) {
        PlayerRenderer renderer = (PlayerRenderer) mc.getEntityRenderDispatcher().getRenderer(player);
        pose.pushPose();
        float side = (arm == HumanoidArm.RIGHT) ? 1.0F : -1.0F;
        pose.mulPose(Axis.YP.rotationDegrees(92.0F));
        pose.mulPose(Axis.XP.rotationDegrees(45.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(side * -41.0F));
        pose.translate(side * 0.3F, -1.1F, 0.45F);
        if (arm == HumanoidArm.RIGHT) {
            renderer.renderRightHand(pose, buffers, light, player);
        } else {
            renderer.renderLeftHand(pose, buffers, light, player);
        }
        pose.popPose();
    }

    /** 在双臂/单臂之间的画布上渲染星盘卷轴底板、流动梦雾、立体浮起的真 3D 全息投影与底沿状态字。 */
    private static void renderAtlasScrollAndHolo(
            Minecraft mc, LocalPlayer player, PoseStack pose, MultiBufferSource buffers,
            int light, float partialTick
    ) {
        float time = DreamAtlasClientOverlay.getClientTicks() + partialTick;
        boolean inAbyss = player.level().dimension() == ModDimensions.DREAM_ABYSS;
        boolean glitch = player.hasEffect(ModEffects.DREAM_GLITCH.get());
        @Nullable BlockPos targetPos = DreamAtlasClientOverlay.getTargetSanctum();

        double dist = -1.0;
        if (inAbyss && targetPos != null) {
            dist = Math.hypot(player.getX() - targetPos.getX(), player.getZ() - targetPos.getZ());
        }
        boolean showSanctum = inAbyss && (DreamAtlasTerrainSampler.hasAlignedSanctum() || (dist >= 0 && dist <= 150.0));

        pose.pushPose();
        // 对齐到原版地图中心正前方 (+Z 朝向玩家眼睛)，卷轴尺寸约 0.88 x 0.88
        pose.mulPose(Axis.YP.rotationDegrees(180.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(180.0F));
        pose.scale(0.38F, 0.38F, 0.38F);
        pose.translate(-0.5F, -0.5F, 0.0F);
        // 转回以卷轴中心为 (0,0,0)、+Y 向上、+X 向右、+Z 朝向玩家的直觉坐标系
        pose.translate(0.5F, 0.5F, 0.0F);
        pose.mulPose(Axis.ZP.rotationDegrees(180.0F));

        // 1) 卷轴底板 (TEX_BG)
        float hw = 0.52F;
        drawTexturedPlane(pose, buffers, TEX_BG, -hw, -hw, hw, hw, 0.0F, 0.0F, 1.0F, 1.0F, 0.0F,
                255, 255, 255, 240, Math.max(light, 0x00C000C0));

        // 2) 卷轴内流动梦雾 (TEX_MIST)
        float uOff = (time * 0.0014F) % 1.0F;
        float vOff = (time * 0.0008F) % 1.0F;
        float mw = 0.45F;
        int mistAlpha = showSanctum ? 42 : (inAbyss ? 72 : 120);
        drawTexturedPlane(pose, buffers, TEX_MIST, -mw, -mw, mw, mw,
                uOff, vOff, uOff + 1.0F, vOff + 1.0F, 0.004F,
                235, 220, 255, mistAlpha, LightTexture.FULL_BRIGHT);

        // 3) 真 3D 星轨全息投影（直接从卷轴表面立体浮起！）
        if (showSanctum) {
            double[] localPos = null;
            if (DreamAtlasTerrainSampler.hasAlignedSanctum() && DreamAtlasTerrainSampler.getAlignedOrigin() != null) {
                localPos = DreamAtlasTerrainSampler.worldToSanctumLocalD(
                        player.getX(), player.getY(), player.getZ(),
                        DreamAtlasTerrainSampler.getAlignedOrigin(),
                        DreamAtlasTerrainSampler.getAlignedRotation()
                );
            }
            DreamAtlasHoloRenderer.renderFirstPersonSanctum3D(
                    pose, buffers, time, glitch, localPos, player.getYRot());
        } else {
            DreamAtlasHoloRenderer.renderFirstPersonTerrain3D(
                    pose, buffers, time, glitch,
                    player.getX(), player.getY(), player.getZ(),
                    player.getYRot(), targetPos, inAbyss);
        }

        // 4) 凝视者 dream_glitch 猩红污染膜
        if (glitch) {
            int ga = (int) (130 + 48 * Mth.sin(time * 0.7F));
            drawTexturedPlane(pose, buffers, TEX_GLITCH, -hw, -hw, hw, hw, 0.0F, 0.0F, 1.0F, 1.0F, 0.009F,
                    255, 228, 228, ga, LightTexture.FULL_BRIGHT);
        }

        // 5) 底沿距离/状态字 & 顶沿 Shift+右键 展开提示
        drawScrollLabel(mc.font, pose, buffers,
                glitch ? I18n.get(UI + "whisper." + ((DreamAtlasClientOverlay.getClientTicks() / 55) % 4))
                        : I18n.get(UI + "expand_hint"),
                0.0F, 0.455F, 0.012F, 0.0068F, glitch ? 0xFFFF3848 : 0xFFAEEBFF);

        String bottomLabel;
        if (!inAbyss) {
            bottomLabel = I18n.get(UI + "asleep");
        } else if (dist < 0) {
            bottomLabel = I18n.get(UI + "locate");
        } else if (dist < 75.0) {
            bottomLabel = I18n.get(UI + "near", Math.round(dist));
        } else {
            bottomLabel = I18n.get(UI + "distance", Math.round(dist));
        }
        drawScrollLabel(mc.font, pose, buffers, bottomLabel,
                0.0F, -0.455F, 0.012F, 0.0072F, glitch ? 0xFFFF5060 : 0xFFE2F4FF);

        pose.popPose();
    }

    private static void drawTexturedPlane(
            PoseStack pose, MultiBufferSource buffers, ResourceLocation tex,
            float x0, float y0, float x1, float y1,
            float u0, float v0, float u1, float v1, float z,
            int r, int g, int b, int a, int light
    ) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(tex));
        PoseStack.Pose last = pose.last();
        Matrix4f mat = last.pose();
        Matrix3f nmat = last.normal();
        // 正面（朝向玩家眼睛 +Z）
        vc.vertex(mat, x0, y0, z).color(r, g, b, a).uv(u0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nmat, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, x1, y0, z).color(r, g, b, a).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nmat, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, x1, y1, z).color(r, g, b, a).uv(u1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nmat, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, x0, y1, z).color(r, g, b, a).uv(u0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nmat, 0.0F, 0.0F, 1.0F).endVertex();
        // 背面防穿帮
        vc.vertex(mat, x0, y1, z).color(r, g, b, a).uv(u0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nmat, 0.0F, 0.0F, -1.0F).endVertex();
        vc.vertex(mat, x1, y1, z).color(r, g, b, a).uv(u1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nmat, 0.0F, 0.0F, -1.0F).endVertex();
        vc.vertex(mat, x1, y0, z).color(r, g, b, a).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nmat, 0.0F, 0.0F, -1.0F).endVertex();
        vc.vertex(mat, x0, y0, z).color(r, g, b, a).uv(u0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nmat, 0.0F, 0.0F, -1.0F).endVertex();
    }

    private static void drawScrollLabel(
            Font font, PoseStack pose, MultiBufferSource buffers,
            String text, float cx, float cy, float z, float scale, int color
    ) {
        pose.pushPose();
        pose.translate(cx, cy, z);
        // Font 的 Y 轴向下，反转以在画布上正向显示
        pose.scale(scale, -scale, scale);
        float xOff = -font.width(text) * 0.5F;
        font.drawInBatch(text, xOff, -4.0F, color, false, pose.last().pose(), buffers,
                Font.DisplayMode.NORMAL, 0x70100C22, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}
