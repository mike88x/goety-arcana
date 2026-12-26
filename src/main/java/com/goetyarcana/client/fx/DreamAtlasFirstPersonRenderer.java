package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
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
 * 「活体梦渊星图」原版地图风格第一人称手持渲染器（V3.3 根治镜像+背穿 Bug！）
 * - 修复要点：
 *   1) 移除旧版多余的 Y 轴 180° 翻转与双 Z 轴 180° 旋转，让 +Z 正对玩家眼睛、+X 向右、+Y 向上，
 *      文字正向可读，3D 双螺旋星塔直接从卷轴正面朝玩家立体浮起！
 *   2) 卷轴底板/梦雾/失真膜全部切换为 COLOR_WRITE 的 HoloTranslucentRenderType，彻底杜绝半透明互吞。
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

        if (!event.getItemStack().is(ModItems.DREAM_ATLAS.get())) return;
        event.setCanceled(true);
        HumanoidArm arm = (hand == InteractionHand.MAIN_HAND) ? player.getMainArm() : player.getMainArm().getOpposite();
        renderOneHandedAtlas(mc, player, arm, event.getPoseStack(), event.getMultiBufferSource(),
                event.getPackedLight(), event.getEquipProgress(), event.getSwingProgress(), event.getPartialTick());
    }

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
        // The terrain hologram tilts forward 58 degrees. Letting the scroll tilt back
        // by 85 degrees flips the route when flying level and hides the distance label.
        boolean navigating = DreamAtlasTerrainSampler.isAtlasActiveDimension(player.clientLevel)
                && DreamAtlasClientOverlay.hasTarget() && !DreamAtlasClientOverlay.insideTower(player);
        pose.translate(0.0F, 0.04F - equipProgress * 1.2F - tilt * (navigating ? 0.25F : 0.5F),
                navigating ? -1.0F : -0.72F);
        pose.mulPose(Axis.XP.rotationDegrees(tilt * (navigating ? -12.0F : -85.0F)));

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
        pose.translate(side * (-0.5F * f2), 0.4F * Mth.sin(f1 * ((float) Math.PI * 2.0F)) - 0.3F * f2,
                -0.3F * Mth.sin(swingProgress * (float) Math.PI));
        pose.mulPose(Axis.XP.rotationDegrees(f2 * -45.0F));
        pose.mulPose(Axis.YP.rotationDegrees(side * f2 * -30.0F));

        renderAtlasScrollAndHolo(mc, player, pose, buffers, light, partialTick);
        pose.popPose();
    }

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

    /** 直接使用原生右手系：+X 向右、+Y 向上、+Z 朝向玩家眼睛（彻底消除镜像与穿背！）。 */
    private static void renderAtlasScrollAndHolo(
            Minecraft mc, LocalPlayer player, PoseStack pose, MultiBufferSource buffers,
            int light, float partialTick
    ) {
        float time = DreamAtlasClientOverlay.getClientTicks() + partialTick;
        boolean inAbyss = DreamAtlasTerrainSampler.isAtlasActiveDimension(player.clientLevel);
        boolean glitch = player.hasEffect(ModEffects.DREAM_GLITCH.get());
        @Nullable BlockPos targetPos = DreamAtlasClientOverlay.getTargetSanctum();

        double dist = -1.0;
        if (inAbyss && targetPos != null) {
            dist = Math.hypot(player.getX() - targetPos.getX() - 0.5, player.getZ() - targetPos.getZ() - 0.5);
        }
        boolean showSanctum = inAbyss && DreamAtlasClientOverlay.insideTower(player);

        pose.pushPose();
        pose.scale(0.38F, 0.38F, 0.38F);

        float hw = 0.50F;
        // 1) 卷轴底板（z=0，正向面向玩家眼睛 +Z）
        drawPlane(pose, buffers, TEX_BG, -hw, -hw, hw, hw, 0.0F, 0.0F, 1.0F, 1.0F, 0.0F,
                255, 255, 255, 235, Math.max(light, 0x00C000C0));

        // 2) 流动梦雾（z=+0.008）
        float uOff = (time * 0.0014F) % 1.0F, vOff = (time * 0.0008F) % 1.0F;
        float mw = 0.44F;
        drawPlane(pose, buffers, TEX_MIST, -mw, -mw, mw, mw,
                uOff, vOff, uOff + 1.0F, vOff + 1.0F, 0.008F,
                235, 220, 255, showSanctum ? 42 : (inAbyss ? 70 : 115), LightTexture.FULL_BRIGHT);

        // 3) 真 3D 全息投影（从卷轴正面 +Z 立体浮起，COLOR_WRITE 通透无互吞！）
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

        // 4) 凝视者失真层（z=+0.015）
        if (glitch) {
            int ga = (int) (125 + 45 * Mth.sin(time * 0.7F));
            drawPlane(pose, buffers, TEX_GLITCH, -hw, -hw, hw, hw, 0.0F, 0.0F, 1.0F, 1.0F, 0.015F,
                    255, 228, 228, ga, LightTexture.FULL_BRIGHT);
        }

        // 5) 顶沿与底沿正向文字
        drawLabel(mc.font, pose, buffers,
                glitch ? I18n.get(UI + "whisper." + ((DreamAtlasClientOverlay.getClientTicks() / 55) % 4))
                        : I18n.get(UI + "expand_hint"),
                0.0F, 0.445F, 0.022F, 0.0068F, glitch ? 0xFFFF3848 : 0xFFAEEBFF);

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
        if (inAbyss && !showSanctum && targetPos != null) {
            bottomLabel += DreamAtlasClientOverlay.bearing(player, targetPos);
        }
        float labelScale = Math.min(0.0072F, 0.93F / Math.max(1, mc.font.width(bottomLabel)));
        drawLabel(mc.font, pose, buffers, bottomLabel,
                0.0F, -0.445F, 0.022F, labelScale, glitch ? 0xFFFF5060 : 0xFFE2F4FF);

        pose.popPose();
    }

    private static void drawPlane(
            PoseStack pose, MultiBufferSource buffers, ResourceLocation tex,
            float x0, float y0, float x1, float y1,
            float u0, float v0, float u1, float v1, float z,
            int r, int g, int b, int a, int light
    ) {
        VertexConsumer vc = buffers.getBuffer(DreamAtlasHoloRenderer.HoloTranslucentRenderType.create(tex));
        PoseStack.Pose last = pose.last();
        Matrix4f mat = last.pose();
        Matrix3f nmat = last.normal();
        vc.vertex(mat, x0, y0, z).color(r, g, b, a).uv(u0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nmat, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, x1, y0, z).color(r, g, b, a).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nmat, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, x1, y1, z).color(r, g, b, a).uv(u1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nmat, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, x0, y1, z).color(r, g, b, a).uv(u0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(nmat, 0.0F, 0.0F, 1.0F).endVertex();
    }

    private static void drawLabel(
            Font font, PoseStack pose, MultiBufferSource buffers,
            String text, float cx, float cy, float z, float scale, int color
    ) {
        pose.pushPose();
        pose.translate(cx, cy, z);
        pose.scale(scale, -scale, scale);
        font.drawInBatch(text, -font.width(text) * 0.5F, -4.0F, color, false, pose.last().pose(), buffers,
                Font.DisplayMode.NORMAL, 0x78100C22, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}
