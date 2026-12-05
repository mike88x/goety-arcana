package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 虚空镰刀 3D 弧形刀光渲染器（零第三方库、零 Mixin）：
 *
 * <ul>
 *   <li>平 A 回旋斩：24 段双面 3D 弯曲弧带，随连击方向 ±14° 交错斜扫；</li>
 *   <li>蓄力松手斜劈：沿视线前方斜劈宽幅 3D 裂空电弧巨弧（随蓄力强度放大）。</li>
 * </ul>
 *
 * <p>采用「entityTranslucent 漆黑吞光内带 + eyes 纯黑底炽白亮紫加法锋芒」双 Pass 渲染。</p>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ScytheSlashRender {

    private static final ResourceLocation TEX_SLASH_CORE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/void_slash_core.png");
    private static final ResourceLocation TEX_SLASH_GLOW =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/void_slash_glow.png");
    private static final ResourceLocation TEX_SLASH_RELEASE_GLOW =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/void_slash_release_glow.png");

    private static final int ARC_SEGMENTS = 24;

    private ScytheSlashRender() {
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }

        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float partialTick = event.getPartialTick();
        boolean any = false;

        for (Player player : level.players()) {
            ScytheAnimationState.PlayerAnimData data = ScytheAnimationState.get(player);
            if (data.spinning) {
                any |= drawSpinArc(poseStack, buffers, camPos, player, data, partialTick);
            }
            if (data.releasing) {
                any |= drawReleaseArc(poseStack, buffers, camPos, player, data, partialTick);
            }
        }

        if (any) {
            buffers.endBatch();
        }
    }

    /** 平 A 回旋连击：225° 3D 弯曲暗月双 Pass 弧带 */
    private static boolean drawSpinArc(PoseStack poseStack, MultiBufferSource buffers, Vec3 camPos,
                                       Player player, ScytheAnimationState.PlayerAnimData data, float partialTick) {
        float t = data.getSpinProgress(partialTick);
        if (t <= 0.02F || t >= 0.98F) {
            return false;
        }
        float alpha = Mth.sin(t * Mth.PI);
        if (alpha <= 0.02F) {
            return false;
        }

        float dir = data.comboDir >= 0.0F ? 1.0F : -1.0F;
        float eased = ScytheAnimationState.easeOutCubic(t);
        float playerYaw = Mth.lerp(partialTick, player.yRotO, player.getYRot());
        float headAngleDeg = (90.0F + 300.0F * eased) * dir;
        float sweepDeg = 225.0F * dir;

        double px = Mth.lerp(partialTick, player.xo, player.getX()) - camPos.x;
        double py = Mth.lerp(partialTick, player.yo, player.getY()) - camPos.y + player.getBbHeight() * 0.62D;
        double pz = Mth.lerp(partialTick, player.zo, player.getZ()) - camPos.z;

        float outerR = 1.92F + 0.48F * Mth.sin(t * Mth.PI);
        float innerR = 0.82F;
        float yLift = 0.09F * dir;

        poseStack.pushPose();
        poseStack.translate(px, py, pz);
        poseStack.mulPose(Axis.YP.rotationDegrees(-playerYaw));
        poseStack.mulPose(Axis.ZP.rotationDegrees(14.0F * dir));
        poseStack.mulPose(Axis.XP.rotationDegrees(6.0F * dir));

        float startDeg = headAngleDeg - sweepDeg;
        float endDeg = headAngleDeg;

        // Pass 1：漆黑虚空吞光撕裂内带
        drawCurvedArcRibbon(
                poseStack, buffers.getBuffer(RenderType.entityTranslucent(TEX_SLASH_CORE)),
                innerR, outerR, startDeg, endDeg, yLift,
                255, 255, 255, Mth.clamp((int) (alpha * 235.0F), 0, 255)
        );
        // Pass 2：炽白亮紫外锋 + 暗紫星屑拉丝
        drawCurvedArcRibbon(
                poseStack, buffers.getBuffer(RenderType.eyes(TEX_SLASH_GLOW)),
                innerR, outerR * 1.03F, startDeg, endDeg, yLift,
                255, 255, 255, Mth.clamp((int) (alpha * 245.0F), 0, 255)
        );

        poseStack.popPose();
        return true;
    }

    /** 蓄力松手斜劈：从斜上方向前下方劈出的宽幅 3D 裂空电弧巨弧 */
    private static boolean drawReleaseArc(PoseStack poseStack, MultiBufferSource buffers, Vec3 camPos,
                                          Player player, ScytheAnimationState.PlayerAnimData data, float partialTick) {
        float t = data.getReleaseProgress(partialTick);
        if (t <= 0.02F || t >= 0.98F) {
            return false;
        }
        float alpha = Mth.sin(t * Mth.PI);
        if (alpha <= 0.02F) {
            return false;
        }

        float power = Mth.clamp(data.releasePower, 0.35F, 1.0F);
        float progress = ScytheAnimationState.easeOutExpo(Math.min(1.0F, t / 0.65F));
        float playerYaw = Mth.lerp(partialTick, player.yRotO, player.getYRot());
        float playerPitch = Mth.lerp(partialTick, player.xRotO, player.getXRot());

        double px = Mth.lerp(partialTick, player.xo, player.getX()) - camPos.x;
        double py = Mth.lerp(partialTick, player.yo, player.getY()) - camPos.y + player.getBbHeight() * 0.76D;
        double pz = Mth.lerp(partialTick, player.zo, player.getZ()) - camPos.z;

        float outerR = 2.15F + 0.68F * power;
        float innerR = 1.08F;
        // 在水平面（XZ）内从左后斜上方扫向右前方，再绕 Z/X 轴旋转到 38° 斜劈面
        float sweep = 175.0F;
        float headDeg = -65.0F + 150.0F * progress;
        float startDeg = headDeg - sweep;

        poseStack.pushPose();
        poseStack.translate(px, py, pz);
        poseStack.mulPose(Axis.YP.rotationDegrees(-playerYaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(playerPitch * 0.55F));
        // 斜劈面倾角 38° 并沿视线前推 0.72 格，第一人称完整展示巨弧且避免切近裁面
        poseStack.translate(0.0F, 0.04F, 0.72F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(-38.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(16.0F));

        // Pass 1：漆黑虚空吞光撕裂内带
        drawCurvedArcRibbon(
                poseStack, buffers.getBuffer(RenderType.entityTranslucent(TEX_SLASH_CORE)),
                innerR, outerR, startDeg, headDeg, 0.14F,
                255, 255, 255, Mth.clamp((int) (alpha * 245.0F), 0, 255)
        );
        // Pass 2：宽幅炽白亮紫外锋 + 中轴跳动紫白电弧核
        drawCurvedArcRibbon(
                poseStack, buffers.getBuffer(RenderType.eyes(TEX_SLASH_RELEASE_GLOW)),
                innerR, outerR * 1.05F, startDeg, headDeg, 0.14F,
                255, 255, 255, Mth.clamp((int) (alpha * 255.0F), 0, 255)
        );

        // 满蓄（power >= 0.85）额外叠一道极亮外锋脉冲，突出蓄力爆发感
        if (power >= 0.85F) {
            drawCurvedArcRibbon(
                    poseStack, buffers.getBuffer(RenderType.eyes(TEX_SLASH_RELEASE_GLOW)),
                    innerR * 1.06F, outerR * 1.11F, startDeg + 15.0F, headDeg, 0.18F,
                    236, 200, 255, Mth.clamp((int) (alpha * 175.0F), 0, 255)
            );
        }

        poseStack.popPose();
        return true;
    }

    /**
     * 构建 24 段双面 3D 弯曲刀光弧带（绕 Y 轴在 XZ 平面展开，带轻微 Y 轴立体波浪起伏）。
     * UV 约定：u=0 尾端 → u=1 锋尖；v=0 外刃前锋 → v=1 内缘尾迹。
     */
    private static void drawCurvedArcRibbon(PoseStack poseStack, VertexConsumer vc,
                                            float rInner, float rOuter,
                                            float startDeg, float endDeg, float yLift,
                                            int r, int g, int b, int a) {
        if (a <= 3) {
            return;
        }
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();
        float startRad = startDeg * Mth.DEG_TO_RAD;
        float endRad = endDeg * Mth.DEG_TO_RAD;

        for (int i = 0; i < ARC_SEGMENTS; i++) {
            float u0 = i / (float) ARC_SEGMENTS;
            float u1 = (i + 1) / (float) ARC_SEGMENTS;
            float a0 = Mth.lerp(u0, startRad, endRad);
            float a1 = Mth.lerp(u1, startRad, endRad);

            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            // 局部微弧起伏，令侧视/平视都具有立体曲面感
            float y0Out = Mth.sin(u0 * Mth.PI) * yLift;
            float y1Out = Mth.sin(u1 * Mth.PI) * yLift;
            float y0In = y0Out * 0.35F;
            float y1In = y1Out * 0.35F;

            float x0Out = s0 * rOuter, z0Out = c0 * rOuter;
            float x1Out = s1 * rOuter, z1Out = c1 * rOuter;
            float x0In = s0 * rInner, z0In = c0 * rInner;
            float x1In = s1 * rInner, z1In = c1 * rInner;

            // 正面（朝上/外）
            emitVertex(vc, mat, norm, x0Out, y0Out, z0Out, r, g, b, a, u0, 0.0F, 0.0F, 1.0F, 0.0F);
            emitVertex(vc, mat, norm, x1Out, y1Out, z1Out, r, g, b, a, u1, 0.0F, 0.0F, 1.0F, 0.0F);
            emitVertex(vc, mat, norm, x1In, y1In, z1In, r, g, b, a, u1, 1.0F, 0.0F, 1.0F, 0.0F);
            emitVertex(vc, mat, norm, x0In, y0In, z0In, r, g, b, a, u0, 1.0F, 0.0F, 1.0F, 0.0F);

            // 背面（防 entityTranslucent 背面剔除导致仰视消失）
            emitVertex(vc, mat, norm, x0In, y0In, z0In, r, g, b, a, u0, 1.0F, 0.0F, -1.0F, 0.0F);
            emitVertex(vc, mat, norm, x1In, y1In, z1In, r, g, b, a, u1, 1.0F, 0.0F, -1.0F, 0.0F);
            emitVertex(vc, mat, norm, x1Out, y1Out, z1Out, r, g, b, a, u1, 0.0F, 0.0F, -1.0F, 0.0F);
            emitVertex(vc, mat, norm, x0Out, y0Out, z0Out, r, g, b, a, u0, 0.0F, 0.0F, -1.0F, 0.0F);
        }
    }

    private static void emitVertex(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                   float x, float y, float z,
                                   int r, int g, int b, int a,
                                   float u, float v,
                                   float nx, float ny, float nz) {
        vc.vertex(mat, x, y, z)
                .color(r, g, b, a)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(LightTexture.FULL_BRIGHT)
                .normal(norm, nx, ny, nz)
                .endVertex();
    }
}
