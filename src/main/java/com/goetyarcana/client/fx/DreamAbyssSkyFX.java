package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 寂梦魂渊（goetyarcana:dream_abyss）纯原生天穹与梦核雾效控制器（零 Mixin、零第三方依赖）。
 *
 * <p>严格沿用 {@link ShriekNightFX} 已实机验证的渲染范式：
 * <ul>
 *   <li>仅在玩家身处 {@code goetyarcana:dream_abyss} 时激活，绝不污染主世界/下界/末地；</li>
 *   <li>{@code AFTER_SKY} 阶段绘制永暮青紫渐变天穹、星尘极光带、静止南天 42° 的双环空心苍月与脉动外冕；</li>
 *   <li>末尾当场 {@code endBatch(...)} 落盘，确保浮岛/地形/孤门自然遮挡苍月；</li>
 *   <li>全图层显式 {@code COLOR_WRITE}，发光层严格使用 {@code LIGHTNING_TRANSPARENCY}。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class DreamAbyssSkyFX {

    public static final ResourceLocation DREAM_ABYSS_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "dream_abyss");

    private static final ResourceLocation MOON_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/dream_abyss_moon.png");
    private static final ResourceLocation CORONA_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/dream_abyss_moon_corona.png");

    private static float activeAlpha = 0.0F;
    private static float prevAlpha = 0.0F;
    private static long clientTick = 0L;

    private DreamAbyssSkyFX() {
    }

    public static boolean isInDreamAbyss() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.dimension().location().equals(DREAM_ABYSS_ID);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        clientTick++;
        prevAlpha = activeAlpha;
        float target = isInDreamAbyss() ? 1.0F : 0.0F;
        activeAlpha = Mth.lerp(0.12F, activeAlpha, target);
        if (Math.abs(activeAlpha - target) < 0.005F) {
            activeAlpha = target;
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) {
            return;
        }
        float alpha = Mth.lerp(event.getPartialTick(), prevAlpha, activeAlpha);
        if (alpha <= 0.01F || !isInDreamAbyss()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();
        float time = clientTick + event.getPartialTick();

        pose.pushPose();
        renderDreamSkyDome(pose, buffers, alpha);
        renderDreamAurora(pose, buffers, time, alpha);
        renderHollowTwinMoon(pose, buffers, time, alpha);
        pose.popPose();

        // 在 AFTER_SKY 内立刻落盘，确保后续浮岛、树木、孤门自然遮挡天穹与苍月
        buffers.endBatch(DreamSkyRenderType.SKY_DOME);
        buffers.endBatch(DreamSkyRenderType.SKY_AURORA);
        buffers.endBatch(DreamSkyRenderType.skyMoonTranslucent(MOON_TEX));
        buffers.endBatch(DreamSkyRenderType.skyMoonGlow(CORONA_TEX));
    }

    private static void renderDreamSkyDome(PoseStack pose, MultiBufferSource buffers, float alpha) {
        VertexConsumer vc = buffers.getBuffer(DreamSkyRenderType.SKY_DOME);
        Matrix4f mat = pose.last().pose();
        final float radius = 140.0F;
        final int segs = 24;
        // 顶空冷靛蓝 #161B38，中空藕荷靛 #2E3058，地平线苍紫雾光 #4A4E74，天底深渊青 #141E30
        int[] topRgb = {0x16, 0x1B, 0x38};
        int[] midRgb = {0x2E, 0x30, 0x58};
        int[] horRgb = {0x4A, 0x4E, 0x74};
        int[] botRgb = {0x14, 0x1E, 0x30};
        int a = Mth.clamp((int) (alpha * 255.0F), 0, 255);

        float[] el = {-1.0F, -0.18F, 0.02F, 0.42F, 1.0F};
        int[][] cols = {botRgb, botRgb, horRgb, midRgb, topRgb};

        for (int band = 0; band < el.length - 1; band++) {
            float sin0 = el[band];
            float sin1 = el[band + 1];
            float cos0 = Mth.sqrt(Math.max(0.0F, 1.0F - sin0 * sin0));
            float cos1 = Mth.sqrt(Math.max(0.0F, 1.0F - sin1 * sin1));
            int[] c0 = cols[band];
            int[] c1 = cols[band + 1];

            for (int i = 0; i < segs; i++) {
                float a0 = (i / (float) segs) * Mth.TWO_PI;
                float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
                float x00 = Mth.cos(a0) * cos0 * radius;
                float z00 = Mth.sin(a0) * cos0 * radius;
                float x10 = Mth.cos(a1) * cos0 * radius;
                float z10 = Mth.sin(a1) * cos0 * radius;
                float x11 = Mth.cos(a1) * cos1 * radius;
                float z11 = Mth.sin(a1) * cos1 * radius;
                float x01 = Mth.cos(a0) * cos1 * radius;
                float z01 = Mth.sin(a0) * cos1 * radius;
                float y0 = sin0 * radius;
                float y1 = sin1 * radius;

                vc.vertex(mat, x00, y0, z00).color(c0[0], c0[1], c0[2], a).endVertex();
                vc.vertex(mat, x10, y0, z10).color(c0[0], c0[1], c0[2], a).endVertex();
                vc.vertex(mat, x11, y1, z11).color(c1[0], c1[1], c1[2], a).endVertex();
                vc.vertex(mat, x01, y1, z01).color(c1[0], c1[1], c1[2], a).endVertex();
            }
        }
    }

    private static void renderDreamAurora(PoseStack pose, MultiBufferSource buffers, float time, float alpha) {
        VertexConsumer vc = buffers.getBuffer(DreamSkyRenderType.SKY_AURORA);
        Matrix4f mat = pose.last().pose();
        final float radius = 128.0F;
        final int segs = 32;
        float drift = time * 0.004F;

        for (int i = 0; i < segs; i++) {
            float t0 = i / (float) segs;
            float t1 = (i + 1) / (float) segs;
            float a0 = t0 * Mth.TWO_PI;
            float a1 = t1 * Mth.TWO_PI;
            float w0 = 0.5F + 0.5F * Mth.sin(a0 * 3.0F + drift);
            float w1 = 0.5F + 0.5F * Mth.sin(a1 * 3.0F + drift);

            float yLow0 = 32.0F + 10.0F * Mth.sin(a0 * 2.0F - drift * 0.7F);
            float yLow1 = 32.0F + 10.0F * Mth.sin(a1 * 2.0F - drift * 0.7F);
            float yHigh0 = yLow0 + 26.0F;
            float yHigh1 = yLow1 + 26.0F;

            float x0 = Mth.cos(a0) * radius;
            float z0 = Mth.sin(a0) * radius;
            float x1 = Mth.cos(a1) * radius;
            float z1 = Mth.sin(a1) * radius;

            int r0 = (int) Mth.lerp(w0, 0x8C, 0x62);
            int g0 = (int) Mth.lerp(w0, 0x72, 0xDC);
            int b0 = (int) Mth.lerp(w0, 0xD8, 0xEA);
            int r1 = (int) Mth.lerp(w1, 0x8C, 0x62);
            int g1 = (int) Mth.lerp(w1, 0x72, 0xDC);
            int b1 = (int) Mth.lerp(w1, 0xD8, 0xEA);

            int aLow0 = Mth.clamp((int) (alpha * 42.0F * w0), 0, 255);
            int aLow1 = Mth.clamp((int) (alpha * 42.0F * w1), 0, 255);

            vc.vertex(mat, x0, yLow0, z0).color(r0, g0, b0, aLow0).endVertex();
            vc.vertex(mat, x1, yLow1, z1).color(r1, g1, b1, aLow1).endVertex();
            vc.vertex(mat, x1, yHigh1, z1).color(r1, g1, b1, 0).endVertex();
            vc.vertex(mat, x0, yHigh0, z0).color(r0, g0, b0, 0).endVertex();
        }
    }

    private static void renderHollowTwinMoon(PoseStack pose, MultiBufferSource buffers, float time, float alpha) {
        pose.pushPose();
        // 永恒静止于南天仰角 42°，宛如梦醒前凝固的时间
        pose.mulPose(Axis.YP.rotationDegrees(18.0F));
        pose.mulPose(Axis.XP.rotationDegrees(-42.0F));

        float pulse = 0.90F + 0.10F * Mth.sin(time * 0.032F);
        float moonDist = 112.0F;
        float moonSize = 23.0F;
        float coronaSize = 36.0F * (0.96F + 0.06F * Mth.sin(time * 0.025F));

        Matrix4f mat = pose.last().pose();
        int mA = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        int cA = Mth.clamp((int) (alpha * 195.0F * pulse), 0, 255);

        VertexConsumer coronaVc = buffers.getBuffer(DreamSkyRenderType.skyMoonGlow(CORONA_TEX));
        drawTexturedQuad(coronaVc, mat, coronaSize, moonDist + 1.0F, 220, 240, 255, cA);

        VertexConsumer moonVc = buffers.getBuffer(DreamSkyRenderType.skyMoonTranslucent(MOON_TEX));
        drawTexturedQuad(moonVc, mat, moonSize, moonDist, 255, 255, 255, mA);

        pose.popPose();
    }

    private static void drawTexturedQuad(VertexConsumer vc, Matrix4f mat, float half, float z,
                                         int r, int g, int b, int a) {
        vc.vertex(mat, -half, -half, z).color(r, g, b, a).uv(0.0F, 1.0F).endVertex();
        vc.vertex(mat, half, -half, z).color(r, g, b, a).uv(1.0F, 1.0F).endVertex();
        vc.vertex(mat, half, half, z).color(r, g, b, a).uv(1.0F, 0.0F).endVertex();
        vc.vertex(mat, -half, half, z).color(r, g, b, a).uv(0.0F, 0.0F).endVertex();
    }

    @SubscribeEvent
    public static void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        if (!isInDreamAbyss() || activeAlpha <= 0.01F) {
            return;
        }
        float t = activeAlpha;
        // 梦核冷青紫柔雾（#48476A 偏亮，远景浮岛与水中孤门呈温柔剪影）
        event.setRed(Mth.lerp(t, event.getRed(), 0.285F));
        event.setGreen(Mth.lerp(t, event.getGreen(), 0.280F));
        event.setBlue(Mth.lerp(t, event.getBlue(), 0.425F));
    }

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        if (!isInDreamAbyss() || activeAlpha <= 0.01F) {
            return;
        }
        float far = event.getFarPlaneDistance();
        float targetStart = Math.min(far * 0.26F, 48.0F);
        float targetEnd = Math.min(far * 0.92F, 185.0F);
        event.setNearPlaneDistance(Mth.lerp(activeAlpha, event.getNearPlaneDistance(), targetStart));
        event.setFarPlaneDistance(Mth.lerp(activeAlpha, far, targetEnd));
        event.setCanceled(true);
    }

    private static final class DreamSkyRenderType extends RenderType {
        private static final Map<ResourceLocation, RenderType> TRANS_CACHE = new ConcurrentHashMap<>();
        private static final Map<ResourceLocation, RenderType> GLOW_CACHE = new ConcurrentHashMap<>();

        private static final RenderType SKY_DOME = RenderType.create(
                "goetyarcana_dream_sky_dome",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                512,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(NO_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false)
        );

        private static final RenderType SKY_AURORA = RenderType.create(
                "goetyarcana_dream_sky_aurora",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                512,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(NO_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false)
        );

        private DreamSkyRenderType(String name, VertexFormat fmt, VertexFormat.Mode mode, int buf,
                                   boolean crumble, boolean sort, Runnable on, Runnable off) {
            super(name, fmt, mode, buf, crumble, sort, on, off);
        }

        private static RenderType skyMoonTranslucent(ResourceLocation tex) {
            return TRANS_CACHE.computeIfAbsent(tex, t -> RenderType.create(
                    "goetyarcana_dream_moon_trans_" + t.getPath(),
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(POSITION_COLOR_TEX_SHADER)
                            .setTextureState(new TextureStateShard(t, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setDepthTestState(NO_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            ));
        }

        private static RenderType skyMoonGlow(ResourceLocation tex) {
            return GLOW_CACHE.computeIfAbsent(tex, t -> RenderType.create(
                    "goetyarcana_dream_moon_glow_" + t.getPath(),
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(POSITION_COLOR_TEX_SHADER)
                            .setTextureState(new TextureStateShard(t, false, false))
                            .setTransparencyState(LIGHTNING_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setDepthTestState(NO_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            ));
        }
    }
}
