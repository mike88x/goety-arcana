package com.goetyarcana.client.renderer;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * V5.5 万法仪式（100 秒四幕）纯原生 3D 祭坛渲染器（零 Mixin · 零黑名单 API）。
 *
 * <p>四幕节奏：
 * 0s       ：失律残环浮现于黑暗祭坛上方；
 * 10~88s   ：随 absorbedMask 逐位点亮 11 枚派系符文节点，并从外环拉出派系光弧；
 * 90~99s   ：三环逆向加速旋转，星尘与律法光丝向中心坍缩；
 * 100s     ：冲天十一色暗金星柱 + 扩散终局法阵。</p>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class OmniforgeRitualFX {

    private static final ResourceLocation HALO_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/omniforge_advent_halo.png");
    private static final int FULL_BRIGHT = 0xF000F0;

    static final float[][] SCHOOL_RGB = {
            {0.60F, 0.92F, 1.00F}, {0.40F, 0.91F, 0.64F}, {1.00F, 0.46F, 0.21F},
            {0.72F, 0.48F, 0.88F}, {0.48F, 0.83F, 1.00F}, {0.84F, 0.60F, 1.00F},
            {0.80F, 0.96F, 0.93F}, {0.46F, 0.87F, 1.00F}, {0.24F, 0.62F, 0.85F},
            {0.47F, 0.88F, 0.38F}, {0.69F, 0.32F, 0.95F}
    };

    private static final Map<BlockPos, RitualState> RITUALS = new HashMap<>();

    private static final class RitualState {
        float progress;
        int durationSec;
        int absorbedMask;
        int finishAge = -1;
        int age;
        int staleTicks;
    }

    private OmniforgeRitualFX() {}

    @SubscribeEvent public static void unload(net.minecraftforge.event.level.LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) RITUALS.clear();
    }

    public static void updateRitualProgress(BlockPos altarPos, int progressSec, int durationSec, int absorbedMask) {
        if (altarPos == null) return;
        RitualState st = RITUALS.computeIfAbsent(altarPos.immutable(), k -> new RitualState());
        st.durationSec = Math.max(1, durationSec);
        st.progress = Mth.clamp(progressSec / (float) st.durationSec, 0.0F, 1.0F);
        st.absorbedMask = absorbedMask;
        st.staleTicks = 0;
    }

    public static void triggerRitualFinish(BlockPos altarPos) {
        if (altarPos == null) return;
        RitualState st = RITUALS.computeIfAbsent(altarPos.immutable(), k -> new RitualState());
        st.progress = 1.0F;
        st.absorbedMask = 0x7FF;
        st.finishAge = 0;
        st.staleTicks = 0;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Iterator<Map.Entry<BlockPos, RitualState>> it = RITUALS.entrySet().iterator();
        while (it.hasNext()) {
            RitualState st = it.next().getValue();
            st.age++;
            st.staleTicks++;
            if (st.finishAge >= 0) {
                st.finishAge++;
                if (st.finishAge > 60) it.remove();
            } else if (st.staleTicks > 100) {
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || RITUALS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Camera cam = event.getCamera();
        Vec3 camPos = cam.getPosition();
        float pt = event.getPartialTick();
        PoseStack ps = event.getPoseStack();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucent(HALO_TEX));

        for (Map.Entry<BlockPos, RitualState> e : RITUALS.entrySet()) {
            BlockPos pos = e.getKey();
            RitualState st = e.getValue();
            double cx = pos.getX() + 0.5 - camPos.x;
            double cy = pos.getY() + 2.2 - camPos.y;
            double cz = pos.getZ() + 0.5 - camPos.z;
            float t = st.age + pt;
            float finale = st.progress >= 0.90F ? Mth.clamp((st.progress - 0.90F) / 0.10F, 0.0F, 1.0F) : 0.0F;
            float spinSpeed = 1.2F + finale * 6.5F;

            ps.pushPose();
            ps.translate(cx, cy, cz);

            // 地面水平展开神环
            ps.pushPose();
            ps.translate(0.0, -1.65, 0.0);
            ps.mulPose(Axis.XP.rotationDegrees(90.0F));
            ps.mulPose(Axis.ZP.rotationDegrees(t * spinSpeed * 0.7F));
            float groundRad = 2.6F + st.progress * 1.1F + (st.finishAge >= 0 ? (st.finishAge + pt) * 0.08F : 0.0F);
            float gAlpha = st.finishAge >= 0 ? Mth.clamp(1.0F - (st.finishAge + pt) / 60.0F, 0.0F, 1.0F) : 0.65F;
            drawQuad(ps, vc, groundRad, 0.96F, 0.80F, 0.44F, gAlpha);
            ps.popPose();

            // 悬浮三重神环
            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(t * spinSpeed));
            ps.mulPose(Axis.ZP.rotationDegrees(t * spinSpeed * 1.15F));
            drawQuad(ps, vc, 1.35F + st.progress * 0.35F, 0.98F, 0.84F, 0.48F, 0.78F * gAlpha);
            ps.popPose();

            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(-t * spinSpeed * 1.35F));
            ps.mulPose(Axis.XP.rotationDegrees(52.0F));
            drawQuad(ps, vc, 1.05F + finale * 0.25F, 0.56F, 0.88F, 1.00F, 0.68F * gAlpha);
            ps.popPose();

            // 11 派系吸收光点环
            for (int i = 0; i < 11; i++) {
                boolean lit = (st.absorbedMask & (1 << i)) != 0;
                if (!lit) continue;
                double ang = -Math.PI / 2.0 + i * (Math.PI * 2.0 / 11.0) + t * 0.02F;
                double rad = 2.9 - finale * 1.8;
                float[] rgb = SCHOOL_RGB[i];
                ps.pushPose();
                ps.translate(Math.cos(ang) * rad, -0.4 + Math.sin(t * 0.08 + i) * 0.25, Math.sin(ang) * rad);
                ps.mulPose(cam.rotation());
                drawQuad(ps, vc, 0.28F + finale * 0.14F, rgb[0], rgb[1], rgb[2], 0.92F * gAlpha);
                ps.popPose();
            }

            // 100s 冲天十一色暗金星柱
            if (st.finishAge >= 0) {
                float fa = Mth.clamp(1.0F - (st.finishAge + pt) / 48.0F, 0.0F, 1.0F);
                float bw = 0.55F + fa * 0.85F;
                for (int r = 0; r < 2; r++) {
                    ps.pushPose();
                    ps.translate(0.0, 12.0, 0.0);
                    ps.mulPose(Axis.YP.rotationDegrees(r * 90.0F + t * 3.0F));
                    drawBeamQuad(ps, vc, bw, 14.0F, 1.00F, 0.88F, 0.58F, fa * 0.82F);
                    ps.popPose();
                }
            }

            ps.popPose();
        }
    }

    private static void drawQuad(PoseStack ps, VertexConsumer vc, float half,
                                 float r, float g, float b, float a) {
        Matrix4f m = ps.last().pose();
        vc.vertex(m, -half, -half, 0.0F).color(r, g, b, a).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(m, half, -half, 0.0F).color(r, g, b, a).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(m, half, half, 0.0F).color(r, g, b, a).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(m, -half, half, 0.0F).color(r, g, b, a).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
    }

    private static void drawBeamQuad(PoseStack ps, VertexConsumer vc, float halfW, float halfH,
                                     float r, float g, float b, float a) {
        Matrix4f m = ps.last().pose();
        vc.vertex(m, -halfW, -halfH, 0.0F).color(r, g, b, a).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(m, halfW, -halfH, 0.0F).color(r, g, b, a).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(m, halfW, halfH, 0.0F).color(r, g, b, a * 0.25F).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
        vc.vertex(m, -halfW, halfH, 0.0F).color(r, g, b, a * 0.25F).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_BRIGHT).normal(0, 0, 1).endVertex();
    }
}
