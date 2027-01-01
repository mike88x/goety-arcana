package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.entity.OmniforgeRevenantEntity;
import com.goetyarcana.registry.ModDimensions;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.List;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 寂梦星渊斗场（goetyarcana:dream_arena）多主题动态天空盒与换场裂光过渡控制器。
 *
 * <p>严格沿用 {@link DreamAbyssSkyFX} 纯原生渲染范式：
 * <ul>
 *   <li>零字节码注入、零自定义着色器、零第三方依赖；</li>
 *   <li>仅在玩家身处 {@code goetyarcana:dream_arena} 时激活，绝不污染其他维度；</li>
 *   <li>监听 {@link DreamArenaClientState} 同步的 {@code skyThemeId} 与 {@code transitionTicks}，
 *       实现多主题天穹平滑插值、双极撕裂天幕、中央紫金天裂与转场裂光脉冲。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class DreamArenaSkyFX {

    public static final ResourceLocation DREAM_ARENA_ID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "dream_arena");

    private static final ResourceLocation MOON_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/dream_abyss_moon.png");
    private static final ResourceLocation CORONA_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/dream_abyss_moon_corona.png");

    private static final int CELESTIAL_MOON = 0;
    private static final int CELESTIAL_RIFT = 1;
    private static final int CELESTIAL_ECLIPSE = 2;

    /** 可扩展主题定义：后续新增斗场舞台只需向 THEMES 追加一项即可生效。 */
    private record SkyTheme(
            String id,
            boolean bipolar,
            int celestialMode,
            float[] horizonRgb, float[] midRgb, float[] zenithRgb, float[] nadirRgb, float[] fogRgb,
            float[] eastHorizonRgb, float[] eastMidRgb, float[] eastZenithRgb,
            float[] auroraARgb, float[] auroraBRgb,
            float[] starRgb, float[] flashRgb
    ) {}

    private static final Map<String, SkyTheme> THEMES = new LinkedHashMap<>();

    static {
        // 1. 苍月万法星环（默认回退主题）
        register(new SkyTheme(
                "PALE_MOON", false, CELESTIAL_MOON,
                rgb(0x46416E), rgb(0x322D58), rgb(0x16142C), rgb(0x101022), rgb(0x443F6A),
                rgb(0x46416E), rgb(0x322D58), rgb(0x16142C),
                rgb(0x88E2F6), rgb(0xCA9DF2),
                rgb(0xE8F2FF), rgb(0x86EAFF)
        ));
        // 2. 裂渊霜火双极台（西寒霜靛蓝 / 东焦狱黑紫红 / 天顶中央紫金星渊天裂）
        register(new SkyTheme(
                "FROST_INFERNO", true, CELESTIAL_RIFT,
                rgb(0x2F5E8E), rgb(0x1C3A64), rgb(0x0D1934), rgb(0x120E1E), rgb(0x382848),
                rgb(0x742838), rgb(0x42162A), rgb(0x1C0A18),
                rgb(0x7CE0FF), rgb(0xFF8C42),
                rgb(0xE6ECFF), rgb(0xE292FF)
        ));
        // 3. 预置：虚空奇点
        register(new SkyTheme(
                "VOID_SINGULARITY", false, CELESTIAL_ECLIPSE,
                rgb(0x2B1946), rgb(0x1B0E32), rgb(0x0B0616), rgb(0x06030C), rgb(0x221238),
                rgb(0x2B1946), rgb(0x1B0E32), rgb(0x0B0616),
                rgb(0xA462FF), rgb(0x5AE2E8),
                rgb(0xDEC8FF), rgb(0xB466FF)
        ));
        // 4. 预置：血月苍穹
        register(new SkyTheme(
                "BLOOD_ECLIPSE", false, CELESTIAL_ECLIPSE,
                rgb(0x5E1B28), rgb(0x3C0E1B), rgb(0x18050C), rgb(0x0E0306), rgb(0x4E1622),
                rgb(0x5E1B28), rgb(0x3C0E1B), rgb(0x18050C),
                rgb(0xFF4C5E), rgb(0xFF9C66),
                rgb(0xFFD8D6), rgb(0xFF3E52)
        ));
        register(new SkyTheme(
                "BANISHING", true, CELESTIAL_RIFT,
                rgb(0x643779), rgb(0x382055), rgb(0x150932), rgb(0x0C081E), rgb(0x553865),
                rgb(0x9F693F), rgb(0x5C3459), rgb(0x241437),
                rgb(0xD790FF), rgb(0xFFD886), rgb(0xFFF6CB), rgb(0xFFC474)
        ));
        // 5. 预置：雷暴星海
        register(new SkyTheme(
                "STORM_ABYSS", false, CELESTIAL_RIFT,
                rgb(0x325264), rgb(0x1E3446), rgb(0x0B1622), rgb(0x070E16), rgb(0x2E4A5C),
                rgb(0x325264), rgb(0x1E3446), rgb(0x0B1622),
                rgb(0x64F2FF), rgb(0x9CB2FF),
                rgb(0xDDF8FF), rgb(0x78F4FF)
        ));
        // 6. V4.1 冥骨圣陵台（P2：幽绿冥雾 + 苍白骨月）
        register(new SkyTheme(
                "NECRO_CRYPT", false, CELESTIAL_MOON,
                rgb(0x1D3B38), rgb(0x122628), rgb(0x081418), rgb(0x050C0E), rgb(0x183430),
                rgb(0x1D3B38), rgb(0x122628), rgb(0x081418),
                rgb(0x5CF2A6), rgb(0xA8E8DA),
                rgb(0xDCFFF0), rgb(0x68F4AE)
        ));
        // 7. V4.1 盘根星占古坛（P4：古林靛紫 + 毒翠紫晶极光）
        register(new SkyTheme(
                "WILD_ORACLE", false, CELESTIAL_MOON,
                rgb(0x2A3E36), rgb(0x1D2234), rgb(0x100B22), rgb(0x080612), rgb(0x243430),
                rgb(0x2A3E36), rgb(0x1D2234), rgb(0x100B22),
                rgb(0x78EC6E), rgb(0xCC86FF),
                rgb(0xE6FFDC), rgb(0xB878FF)
        ));
        // 8. V4.1 万法终末圣穹（P8：双极终末苍穹 + 鎏金星紫天裂）
        register(new SkyTheme(
                "APOTHEOSIS_ECLIPSE", true, CELESTIAL_RIFT,
                rgb(0x2B4678), rgb(0x1A2852), rgb(0x0C1028), rgb(0x080614), rgb(0x362C58),
                rgb(0x7A3C66), rgb(0x4A2248), rgb(0x1C0C24),
                rgb(0xFFD678), rgb(0xC87EFF),
                rgb(0xFFF6D6), rgb(0xFFE088)
        ));
    }

    private static final SkyTheme DEFAULT_THEME = THEMES.get("PALE_MOON");

    // 实时插值状态
    private static float activeAlpha = 0.0F;
    private static float prevAlpha = 0.0F;
    private static long clientTick = 0L;
    private static int maxSeenTransition = 20;

    private static float bipolarWeight = 0.0F;
    private static float[] curHorizon = DEFAULT_THEME.horizonRgb.clone();
    private static float[] curMid = DEFAULT_THEME.midRgb.clone();
    private static float[] curZenith = DEFAULT_THEME.zenithRgb.clone();
    private static float[] curNadir = DEFAULT_THEME.nadirRgb.clone();
    private static float[] curFog = DEFAULT_THEME.fogRgb.clone();
    private static float[] curEastHorizon = DEFAULT_THEME.eastHorizonRgb.clone();
    private static float[] curEastMid = DEFAULT_THEME.eastMidRgb.clone();
    private static float[] curEastZenith = DEFAULT_THEME.eastZenithRgb.clone();
    private static float[] curAuroraA = DEFAULT_THEME.auroraARgb.clone();
    private static float[] curAuroraB = DEFAULT_THEME.auroraBRgb.clone();
    private static float[] curStar = DEFAULT_THEME.starRgb.clone();
    private static float[] curFlash = DEFAULT_THEME.flashRgb.clone();

    private static float moonWeight = 1.0F;
    private static float riftWeight = 0.0F;
    private static float eclipseWeight = 0.0F;
    private static ArenaBossMusicInstance arenaBgm = null;
    private static String arenaBgmKey = "";

    private DreamArenaSkyFX() {}

    private static float[] rgb(int hex) {
        return new float[]{
                ((hex >> 16) & 0xFF) / 255.0F,
                ((hex >> 8) & 0xFF) / 255.0F,
                (hex & 0xFF) / 255.0F
        };
    }

    private static void register(SkyTheme theme) {
        THEMES.put(theme.id, theme);
    }

    public static boolean isInDreamArena() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && (mc.level.dimension() == ModDimensions.DREAM_ARENA
                || mc.level.dimension().location().equals(DREAM_ARENA_ID));
    }

    private static SkyTheme resolveTheme() {
        String id = DreamArenaClientState.skyThemeId();
        if (id == null || id.isEmpty()) return DEFAULT_THEME;
        SkyTheme found = THEMES.get(id);
        return found != null ? found : DEFAULT_THEME;
    }

    private static void lerpRgb(float[] cur, float[] target, float rate) {
        cur[0] = Mth.lerp(rate, cur[0], target[0]);
        cur[1] = Mth.lerp(rate, cur[1], target[1]);
        cur[2] = Mth.lerp(rate, cur[2], target[2]);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        clientTick++;
        prevAlpha = activeAlpha;
        boolean inArena = isInDreamArena();
        float targetAlpha = inArena ? 1.0F : 0.0F;
        activeAlpha = Mth.lerp(0.14F, activeAlpha, targetAlpha);
        if (Math.abs(activeAlpha - targetAlpha) < 0.005F) activeAlpha = targetAlpha;

        tickArenaBgm(Minecraft.getInstance(), inArena);
        if (!inArena) {
            maxSeenTransition = 20;
            return;
        }
        int tt = DreamArenaClientState.transitionTicks();
        if (tt > maxSeenTransition) maxSeenTransition = tt;
        if (tt <= 0) maxSeenTransition = 20;

        SkyTheme theme = resolveTheme();
        // 换场过渡期间加快色盘切换速度，使睁眼瞬间天空已完成大部分切换
        float rate = tt > 0 ? 0.22F : 0.08F;
        lerpRgb(curHorizon, theme.horizonRgb, rate);
        lerpRgb(curMid, theme.midRgb, rate);
        lerpRgb(curZenith, theme.zenithRgb, rate);
        lerpRgb(curNadir, theme.nadirRgb, rate);
        lerpRgb(curFog, theme.fogRgb, rate);
        lerpRgb(curEastHorizon, theme.eastHorizonRgb, rate);
        lerpRgb(curEastMid, theme.eastMidRgb, rate);
        lerpRgb(curEastZenith, theme.eastZenithRgb, rate);
        lerpRgb(curAuroraA, theme.auroraARgb, rate);
        lerpRgb(curAuroraB, theme.auroraBRgb, rate);
        lerpRgb(curStar, theme.starRgb, rate);
        lerpRgb(curFlash, theme.flashRgb, rate);

        bipolarWeight = Mth.lerp(rate, bipolarWeight, theme.bipolar ? 1.0F : 0.0F);
        moonWeight = Mth.lerp(rate, moonWeight, theme.celestialMode == CELESTIAL_MOON ? 1.0F : 0.0F);
        riftWeight = Mth.lerp(rate, riftWeight, theme.celestialMode == CELESTIAL_RIFT ? 1.0F : 0.0F);
        eclipseWeight = Mth.lerp(rate, eclipseWeight, theme.celestialMode == CELESTIAL_ECLIPSE ? 1.0F : 0.0F);
    }

    // ==========================================================================
    //  AFTER_SKY 天穹球壳 / 双极极光 / 星尘 / 天体与紫金天裂
    // ==========================================================================
    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        float alpha = Mth.lerp(event.getPartialTick(), prevAlpha, activeAlpha);
        if (alpha <= 0.01F || !isInDreamArena() || event.getCamera().getFluidInCamera() != FogType.NONE) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();
        float time = clientTick + event.getPartialTick();
        boolean stormPulse = "STORM_ABYSS".equals(DreamArenaClientState.skyThemeId());

        float fogStart = RenderSystem.getShaderFogStart();
        float fogEnd = RenderSystem.getShaderFogEnd();
        pose.pushPose();
        try {
            RenderSystem.setShaderFogStart(512.0F);
            RenderSystem.setShaderFogEnd(1024.0F);
            renderArenaSkyDome(pose, buffers, alpha);
            renderArenaAuroraAndStars(pose, buffers, time, alpha, stormPulse);
            if (moonWeight > 0.02F) {
                renderPaleMoon(pose, buffers, time, alpha * moonWeight);
            }
            if (riftWeight > 0.02F) {
                renderCentralSkyRift(pose, buffers, time, alpha * riftWeight);
            }
            if (eclipseWeight > 0.02F) {
                renderEclipseRing(pose, buffers, time, alpha * eclipseWeight);
            }
            // 在 AFTER_SKY 内立刻落盘，确保斗兽场建筑自然遮挡天空与天体
            buffers.endBatch(ArenaSkyRenderType.SKY_DOME);
            buffers.endBatch(ArenaSkyRenderType.SKY_AURORA);
            buffers.endBatch(ArenaSkyRenderType.skyTranslucent(MOON_TEX));
            buffers.endBatch(ArenaSkyRenderType.skyGlow(CORONA_TEX));
        } finally {
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
            pose.popPose();
        }
    }

    private static void renderArenaSkyDome(PoseStack pose, MultiBufferSource buffers, float alpha) {
        VertexConsumer vc = buffers.getBuffer(ArenaSkyRenderType.SKY_DOME);
        Matrix4f mat = pose.last().pose();
        final float radius = 48.0F;
        final int stacks = 18;
        final int slices = 36;
        for (int s = 0; s < stacks; s++) {
            float phi0 = (float) (-Math.PI * 0.5 + s * Math.PI / stacks);
            float phi1 = (float) (-Math.PI * 0.5 + (s + 1) * Math.PI / stacks);
            float sin0 = Mth.sin(phi0), cos0 = Mth.cos(phi0);
            float sin1 = Mth.sin(phi1), cos1 = Mth.cos(phi1);
            for (int i = 0; i < slices; i++) {
                float th0 = (float) (i * 2.0 * Math.PI / slices);
                float th1 = (float) ((i + 1) * 2.0 * Math.PI / slices);
                emitDomeVertex(vc, mat, radius, cos0 * Mth.cos(th0), sin0, cos0 * Mth.sin(th0), alpha);
                emitDomeVertex(vc, mat, radius, cos0 * Mth.cos(th1), sin0, cos0 * Mth.sin(th1), alpha);
                emitDomeVertex(vc, mat, radius, cos1 * Mth.cos(th1), sin1, cos1 * Mth.sin(th1), alpha);
                emitDomeVertex(vc, mat, radius, cos1 * Mth.cos(th0), sin1, cos1 * Mth.sin(th0), alpha);
            }
        }
    }

    private static void emitDomeVertex(VertexConsumer vc, Matrix4f mat, float radius,
                                       float nx, float ny, float nz, float alpha) {
        // 双极权重：按顶点 nx 平滑过渡（西 nx<0 寒霜靛蓝，东 nx>0 焦狱暗红紫）
        float eastMix = bipolarWeight * Mth.clamp((nx + 0.28F) / 0.56F, 0.0F, 1.0F);
        float hr = Mth.lerp(eastMix, curHorizon[0], curEastHorizon[0]);
        float hg = Mth.lerp(eastMix, curHorizon[1], curEastHorizon[1]);
        float hb = Mth.lerp(eastMix, curHorizon[2], curEastHorizon[2]);
        float mr = Mth.lerp(eastMix, curMid[0], curEastMid[0]);
        float mg = Mth.lerp(eastMix, curMid[1], curEastMid[1]);
        float mb = Mth.lerp(eastMix, curMid[2], curEastMid[2]);
        float zr = Mth.lerp(eastMix, curZenith[0], curEastZenith[0]);
        float zg = Mth.lerp(eastMix, curZenith[1], curEastZenith[1]);
        float zb = Mth.lerp(eastMix, curZenith[2], curEastZenith[2]);

        float r, g, b;
        if (ny < 0.0F) {
            float below = Mth.clamp(-ny, 0.0F, 1.0F);
            r = Mth.lerp(below, hr, curNadir[0]);
            g = Mth.lerp(below, hg, curNadir[1]);
            b = Mth.lerp(below, hb, curNadir[2]);
        } else if (ny < 0.36F) {
            float k = ny / 0.36F;
            r = Mth.lerp(k, hr, mr);
            g = Mth.lerp(k, hg, mg);
            b = Mth.lerp(k, hb, mb);
        } else {
            float k = Mth.clamp((ny - 0.36F) / 0.64F, 0.0F, 1.0F);
            r = Mth.lerp(k, mr, zr);
            g = Mth.lerp(k, mg, zg);
            b = Mth.lerp(k, mb, zb);
        }
        int a = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        vc.vertex(mat, nx * radius, ny * radius, nz * radius)
                .color(Mth.clamp((int) (r * 255.0F), 0, 255),
                        Mth.clamp((int) (g * 255.0F), 0, 255),
                        Mth.clamp((int) (b * 255.0F), 0, 255), a)
                .endVertex();
    }

    private static void renderArenaAuroraAndStars(PoseStack pose, MultiBufferSource buffers,
                                                  float time, float alpha, boolean stormPulse) {
        VertexConsumer vc = buffers.getBuffer(ArenaSkyRenderType.SKY_AURORA);
        Matrix4f mat = pose.last().pose();
        float pulseScale = stormPulse ? (0.85F + 0.35F * Math.max(0.0F, Mth.sin(time * 0.22F))) : 1.0F;
        renderAuroraBand(vc, mat, 45.5F, 0.14F, 0.46F, time * 0.0042F,
                curAuroraA[0], curAuroraA[1], curAuroraA[2], 0.21F * alpha * pulseScale, time, bipolarWeight > 0.2F, false);
        renderAuroraBand(vc, mat, 45.0F, 0.30F, 0.64F, -time * 0.0035F + 1.6F,
                curAuroraB[0], curAuroraB[1], curAuroraB[2], 0.18F * alpha * pulseScale, time + 19.0F, bipolarWeight > 0.2F, true);
        renderStars(vc, mat, 44.5F, alpha, time);
    }

    private static void renderAuroraBand(VertexConsumer vc, Matrix4f mat, float radius,
                                         float phiLow, float phiHigh, float rotOffset,
                                         float r, float g, float b, float maxAlpha, float time,
                                         boolean clampHemisphere, boolean eastSide) {
        if (maxAlpha <= 0.004F) return;
        final int segs = 36;
        float phiMid = (phiLow + phiHigh) * 0.5F;
        int ri = Mth.clamp((int) (r * 255.0F), 0, 255);
        int gi = Mth.clamp((int) (g * 255.0F), 0, 255);
        int bi = Mth.clamp((int) (b * 255.0F), 0, 255);
        for (int s = 0; s < segs; s++) {
            float a0 = (float) (s * 2.0 * Math.PI / segs) + rotOffset;
            float a1 = (float) ((s + 1) * 2.0 * Math.PI / segs) + rotOffset;
            float w0 = 0.50F + 0.50F * Mth.sin(a0 * 3.0F + time * 0.020F);
            float w1 = 0.50F + 0.50F * Mth.sin(a1 * 3.0F + time * 0.020F);
            if (clampHemisphere) {
                float x0 = Mth.cos(a0);
                float x1 = Mth.cos(a1);
                float side0 = eastSide ? Mth.clamp((x0 + 0.1F) * 2.0F, 0.0F, 1.0F) : Mth.clamp((-x0 + 0.1F) * 2.0F, 0.0F, 1.0F);
                float side1 = eastSide ? Mth.clamp((x1 + 0.1F) * 2.0F, 0.0F, 1.0F) : Mth.clamp((-x1 + 0.1F) * 2.0F, 0.0F, 1.0F);
                w0 *= side0;
                w1 *= side1;
            }
            int am0 = Mth.clamp((int) (maxAlpha * w0 * 255.0F), 0, 255);
            int am1 = Mth.clamp((int) (maxAlpha * w1 * 255.0F), 0, 255);
            if (am0 == 0 && am1 == 0) continue;

            float tilt0 = 0.055F * Mth.sin(a0 * 2.0F - rotOffset);
            float tilt1 = 0.055F * Mth.sin(a1 * 2.0F - rotOffset);
            emitVert(vc, mat, radius, phiLow + tilt0, a0, ri, gi, bi, 0);
            emitVert(vc, mat, radius, phiLow + tilt1, a1, ri, gi, bi, 0);
            emitVert(vc, mat, radius, phiMid + tilt1, a1, ri, gi, bi, am1);
            emitVert(vc, mat, radius, phiMid + tilt0, a0, ri, gi, bi, am0);

            emitVert(vc, mat, radius, phiMid + tilt0, a0, ri, gi, bi, am0);
            emitVert(vc, mat, radius, phiMid + tilt1, a1, ri, gi, bi, am1);
            emitVert(vc, mat, radius, phiHigh + tilt1, a1, ri, gi, bi, 0);
            emitVert(vc, mat, radius, phiHigh + tilt0, a0, ri, gi, bi, 0);
        }
    }

    private static void emitVert(VertexConsumer vc, Matrix4f mat, float radius, float phi, float theta,
                                 int r, int g, int b, int a) {
        float cp = Mth.cos(phi);
        vc.vertex(mat, cp * Mth.cos(theta) * radius, Mth.sin(phi) * radius, cp * Mth.sin(theta) * radius)
                .color(r, g, b, a)
                .endVertex();
    }

    private static void renderStars(VertexConsumer vc, Matrix4f mat, float radius, float alpha, float time) {
        int ri = Mth.clamp((int) (curStar[0] * 255.0F), 0, 255);
        int gi = Mth.clamp((int) (curStar[1] * 255.0F), 0, 255);
        int bi = Mth.clamp((int) (curStar[2] * 255.0F), 0, 255);
        for (int i = 0; i < 72; i++) {
            float seed = i * 1.6180339F;
            float theta = (float) ((seed * 2.399963F) % (Math.PI * 2.0));
            float phi = 0.14F + 1.18F * ((i * 0.7548776F) % 1.0F);
            float cp = Mth.cos(phi);
            float sx = cp * Mth.cos(theta) * radius;
            float sy = Mth.sin(phi) * radius;
            float sz = cp * Mth.sin(theta) * radius;
            float twinkle = 0.50F + 0.50F * Mth.sin(time * 0.05F + seed * 7.1F);
            int sa = Mth.clamp((int) (alpha * twinkle * (i % 3 == 0 ? 210.0F : 140.0F)), 0, 255);
            float half = (i % 5 == 0) ? 0.36F : 0.24F;
            float tx = -Mth.sin(theta) * half;
            float tz = Mth.cos(theta) * half;
            float ux = -Mth.sin(phi) * Mth.cos(theta) * half;
            float uy = Mth.cos(phi) * half;
            float uz = -Mth.sin(phi) * Mth.sin(theta) * half;
            vc.vertex(mat, sx - tx - ux, sy - uy, sz - tz - uz).color(ri, gi, bi, sa).endVertex();
            vc.vertex(mat, sx + tx - ux, sy - uy, sz + tz - uz).color(ri, gi, bi, sa).endVertex();
            vc.vertex(mat, sx + tx + ux, sy + uy, sz + tz + uz).color(ri, gi, bi, sa).endVertex();
            vc.vertex(mat, sx - tx + ux, sy + uy, sz - tz + uz).color(ri, gi, bi, sa).endVertex();
        }
    }

    /** 天体 1：双环空心苍月（复用梦渊已有贴图） */
    private static void renderPaleMoon(PoseStack pose, MultiBufferSource buffers, float time, float alpha) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(22.0F));
        pose.mulPose(Axis.XP.rotationDegrees(-20.0F));
        float pulse = 0.90F + 0.10F * Mth.sin(time * 0.032F);
        float moonDist = 42.0F;
        int mA = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        int cA = Mth.clamp((int) (alpha * 205.0F * pulse), 0, 255);

        pose.pushPose();
        pose.translate(0.0F, 0.0F, moonDist + 0.6F);
        pose.mulPose(Axis.ZP.rotation(time * 0.006F));
        drawTexturedQuad(buffers.getBuffer(ArenaSkyRenderType.skyGlow(CORONA_TEX)),
                pose.last().pose(), 19.2F, 0.0F, 224, 232, 255, cA);
        pose.popPose();

        drawTexturedQuad(buffers.getBuffer(ArenaSkyRenderType.skyTranslucent(MOON_TEX)),
                pose.last().pose(), 11.4F, moonDist, 250, 248, 255, mA);
        pose.popPose();
    }

    /** 天体 2：贯穿南北子午线的紫金「星渊天裂」（用于霜火双极台与雷暴星海） */
    private static void renderCentralSkyRift(PoseStack pose, MultiBufferSource buffers, float time, float alpha) {
        VertexConsumer vc = buffers.getBuffer(ArenaSkyRenderType.SKY_AURORA);
        Matrix4f mat = pose.last().pose();
        final float radius = 43.5F;
        final int segs = 28;
        float pulse = 0.84F + 0.16F * Mth.sin(time * 0.075F);
        int coreA = Mth.clamp((int) (235.0F * alpha * pulse), 0, 255);
        int haloA = Mth.clamp((int) (130.0F * alpha * pulse), 0, 255);
        for (int i = 0; i < segs; i++) {
            float t0 = -1.38F + (2.76F * i / segs);
            float t1 = -1.38F + (2.76F * (i + 1) / segs);
            float end0 = Math.max(0.0F, 1.0F - Math.abs(t0) / 1.38F);
            float end1 = Math.max(0.0F, 1.0F - Math.abs(t1) / 1.38F);
            float jag0 = 0.048F * Mth.sin(t0 * 9.0F + time * 0.04F);
            float jag1 = 0.048F * Mth.sin(t1 * 9.0F + time * 0.04F);
            float wCore0 = 0.036F * (0.42F + 0.92F * end0);
            float wCore1 = 0.036F * (0.42F + 0.92F * end1);
            float wHalo0 = 0.175F * (0.38F + 0.88F * end0);
            float wHalo1 = 0.175F * (0.38F + 0.88F * end1);

            // 外层紫金柔晕
            emitRiftQuad(vc, mat, radius, t0, t1, jag0 - wHalo0, jag0, jag1, jag1 - wHalo1, 186, 102, 255, 0, (int) (haloA * end0));
            emitRiftQuad(vc, mat, radius, t0, t1, jag0, jag0 + wHalo0, jag1 + wHalo1, jag1, 255, 198, 108, (int) (haloA * end0), 0);
            // 内层亮核裂口
            emitRiftQuad(vc, mat, radius - 0.3F, t0, t1, jag0 - wCore0, jag0 + wCore0, jag1 + wCore1, jag1 - wCore1,
                    255, 240, 210, (int) (coreA * end0), (int) (coreA * end1));
        }
    }

    private static void emitRiftQuad(VertexConsumer vc, Matrix4f mat, float r, float a0, float a1,
                                     float xL0, float xR0, float xR1, float xL1,
                                     int cr, int cg, int cb, int alphaL, int alphaR) {
        float y0 = Mth.cos(a0) * r, z0 = Mth.sin(a0) * r;
        float y1 = Mth.cos(a1) * r, z1 = Mth.sin(a1) * r;
        vc.vertex(mat, xL0 * r, y0, z0).color(cr, cg, cb, alphaL).endVertex();
        vc.vertex(mat, xR0 * r, y0, z0).color(cr, cg, cb, alphaR).endVertex();
        vc.vertex(mat, xR1 * r, y1, z1).color(cr, cg, cb, alphaR).endVertex();
        vc.vertex(mat, xL1 * r, y1, z1).color(cr, cg, cb, alphaL).endVertex();
    }

    /** 天体 3：旋转日蚀光环（预置给虚空奇点 / 血月苍穹） */
    private static void renderEclipseRing(PoseStack pose, MultiBufferSource buffers, float time, float alpha) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-18.0F));
        pose.mulPose(Axis.XP.rotationDegrees(-19.0F));
        pose.translate(0.0F, 0.0F, 41.5F);
        int r = Mth.clamp((int) (curAuroraA[0] * 255.0F), 0, 255);
        int g = Mth.clamp((int) (curAuroraA[1] * 255.0F), 0, 255);
        int b = Mth.clamp((int) (curAuroraA[2] * 255.0F), 0, 255);
        int cA = Mth.clamp((int) (alpha * 235.0F), 0, 255);
        int secA = Mth.clamp((int) (alpha * 122.0F), 0, 255);
        // 反向慢旋外层暗绯红/暗紫次级日冕
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotation(-time * 0.008F));
        drawTexturedQuad(buffers.getBuffer(ArenaSkyRenderType.skyGlow(CORONA_TEX)),
                pose.last().pose(), 26.5F, 0.45F,
                Mth.clamp((int) (curAuroraB[0] * 255.0F), 0, 255),
                Mth.clamp((int) (curAuroraB[1] * 255.0F), 0, 255),
                Mth.clamp((int) (curAuroraB[2] * 255.0F), 0, 255), secA);
        pose.popPose();
        pose.mulPose(Axis.ZP.rotation(time * 0.014F));
        drawTexturedQuad(buffers.getBuffer(ArenaSkyRenderType.skyGlow(CORONA_TEX)),
                pose.last().pose(), 22.0F, 0.0F, r, g, b, cA);
        // 内圈高亮猩红日食边 + 黑日核
        drawTexturedQuad(buffers.getBuffer(ArenaSkyRenderType.skyGlow(CORONA_TEX)),
                pose.last().pose(), 13.6F, -0.25F, 255, 86, 102, Mth.clamp((int) (alpha * 215.0F), 0, 255));
        drawTexturedQuad(buffers.getBuffer(ArenaSkyRenderType.skyTranslucent(MOON_TEX)),
                pose.last().pose(), 11.8F, -0.45F, 18, 8, 22, Mth.clamp((int) (alpha * 250.0F), 0, 255));
        pose.popPose();
    }

    private static void drawTexturedQuad(VertexConsumer vc, Matrix4f mat, float half, float z,
                                         int r, int g, int b, int a) {
        vc.vertex(mat, -half, -half, z).color(r, g, b, a).uv(0.0F, 1.0F).endVertex();
        vc.vertex(mat, half, -half, z).color(r, g, b, a).uv(1.0F, 1.0F).endVertex();
        vc.vertex(mat, half, half, z).color(r, g, b, a).uv(1.0F, 0.0F).endVertex();
        vc.vertex(mat, -half, half, z).color(r, g, b, a).uv(0.0F, 0.0F).endVertex();
    }

    // ==========================================================================
    //  雾效平滑接管（仅空气雾）
    // ==========================================================================
    @SubscribeEvent
    public static void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        if (!isInDreamArena() || activeAlpha <= 0.01F || event.getCamera().getFluidInCamera() != FogType.NONE) {
            return;
        }
        float t = activeAlpha;
        event.setRed(Mth.lerp(t, event.getRed(), curFog[0]));
        event.setGreen(Mth.lerp(t, event.getGreen(), curFog[1]));
        event.setBlue(Mth.lerp(t, event.getBlue(), curFog[2]));
    }

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        if (!isInDreamArena() || activeAlpha <= 0.01F
                || event.getCamera().getFluidInCamera() != FogType.NONE
                || event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) {
            return;
        }
        int tt = DreamArenaClientState.transitionTicks();
        float transBoost = tt > 0 ? Mth.clamp(tt / (float) Math.max(1, maxSeenTransition), 0.0F, 1.0F) : 0.0F;
        float far = event.getFarPlaneDistance();
        float targetStart = Mth.lerp(transBoost, Math.min(far * 0.34F, 64.0F), 14.0F);
        float targetEnd = Mth.lerp(transBoost, Math.min(far * 0.96F, 210.0F), 62.0F);
        event.setNearPlaneDistance(Mth.lerp(activeAlpha, event.getNearPlaneDistance(), targetStart));
        event.setFarPlaneDistance(Mth.lerp(activeAlpha, far, targetEnd));
        event.setCanceled(true);
    }

    // ==========================================================================
    //  换场裂光 HUD 过渡（transitionTicks > 0 时触发，峰值 alpha <= 0.84）
    // ==========================================================================
    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.VIGNETTE.id())) return;
        if (!isInDreamArena()) return;
        int tt = DreamArenaClientState.transitionTicks();
        if (tt <= 0) return;

        float denom = Math.max(1.0F, (float) maxSeenTransition);
        float progress = 1.0F - Mth.clamp((tt - event.getPartialTick()) / denom, 0.0F, 1.0F);
        // 快速亮起至峰值后丝滑淡出，营造时空撕裂瞬移手感
        float envelope = progress < 0.18F ? (progress / 0.18F) : (1.0F - (progress - 0.18F) / 0.82F);
        envelope = envelope * (0.65F + 0.35F * envelope);
        float veilA = Mth.clamp(envelope * 0.72F, 0.0F, 0.72F);
        if (veilA <= 0.01F) return;

        GuiGraphics g = event.getGuiGraphics();
        int sw = event.getWindow().getGuiScaledWidth();
        int sh = event.getWindow().getGuiScaledHeight();

        // 1. 轻透空间折跃柔雾底幕（严禁厚黑屏遮挡舞台波纹与破茧变身！）
        int bgAlpha = Mth.clamp((int) (veilA * 72.0F), 0, 72);
        g.fill(0, 0, sw, sh, (bgAlpha << 24) | 0x0B0618);

        // 2. 上下 16 级电影宽屏柔边暗角
        int vigDepth = Math.max(12, (int) (sh * 0.30F));
        for (int i = 0; i < 16; i++) {
            float t = 1.0F - (i / 16.0F);
            int va = Mth.clamp((int) (t * t * veilA * 145.0F), 0, 145);
            if (va <= 1) continue;
            int y0 = (i * vigDepth) / 16;
            int y1 = ((i + 1) * vigDepth) / 16;
            g.fill(0, y0, sw, y1, (va << 24) | 0x05020C);
            g.fill(0, sh - y1, sw, sh - y0, (va << 24) | 0x05020C);
        }

        // 3. 14 级高斯近似羽化水平裂光晕（轻透不遮视线）
        int fr = Mth.clamp((int) (curFlash[0] * 255.0F), 0, 255);
        int fg = Mth.clamp((int) (curFlash[1] * 255.0F), 0, 255);
        int fb = Mth.clamp((int) (curFlash[2] * 255.0F), 0, 255);
        int flashRgb = (fr << 16) | (fg << 8) | fb;
        int midY = sh / 2;
        int haloMaxHalf = Math.max(6, (int) (sh * 0.16F * envelope));
        for (int i = 14; i >= 1; i--) {
            float f = i / 14.0F;
            int h = Math.max(1, Math.round(haloMaxHalf * f));
            float gauss = (float) Math.exp(-f * f * 3.1F);
            int ha = Mth.clamp((int) (gauss * veilA * 34.0F), 0, 44);
            if (ha > 0) {
                g.fill(0, midY - h, sw, midY + h, (ha << 24) | flashRgb);
            }
        }

        // 4. 5 段错位锯齿状时空裂隙亮核
        int segW = Math.max(1, (sw + 4) / 5);
        int coreBaseA = Mth.clamp((int) (veilA * 175.0F), 0, 175);
        int softCoreA = Mth.clamp((int) (veilA * 92.0F), 0, 92);
        float drift = (clientTick + event.getPartialTick()) * 0.45F;
        for (int s = 0; s < 5; s++) {
            int x0 = s * segW;
            int x1 = Math.min(sw, x0 + segW + 2);
            float jag = Mth.sin(s * 2.15F + drift) * (5.0F * envelope);
            int cy = midY + Math.round(jag);
            int thk = Math.max(1, Math.round((s == 2 ? 2.5F : 1.5F) * envelope));
            g.fill(x0, cy - thk - 2, x1, cy + thk + 2, (softCoreA << 24) | flashRgb);
            g.fill(x0, cy - thk, x1, cy + thk, (coreBaseA << 24) | 0xFCF8FF);
        }
    }


    private static void tickArenaBgm(Minecraft mc, boolean inArena) {
        if (mc.level == null || mc.player == null) {
            if (arenaBgm != null) { arenaBgm.stopImmediately(); arenaBgm = null; arenaBgmKey = ""; }
            return;
        }
        if (mc.isPaused()) return;
        String desired = "";
        boolean oneShot = false;
        float desiredVol = 0.92F;
        if (inArena) {
            if (clientTick % 40L == 0L) mc.getMusicManager().stopPlaying();
            AABB box = mc.player.getBoundingBox().inflate(96.0D);
            List<OmniforgeRevenantEntity> list = mc.level.getEntitiesOfClass(
                    OmniforgeRevenantEntity.class, box, e -> e.isAlive() && !e.isRemoved());
            if (!list.isEmpty()) {
                OmniforgeRevenantEntity boss = list.get(0);
                int st = boss.state();
                if (st == OmniforgeRevenantEntity.BANISHING) {
                    desired = "omniforge_bgm_banish";
                    oneShot = true;
                    desiredVol = 0.90F;
                } else {
                    int p = boss.phase();
                    if (p >= 8) {
                        boolean hasAct4 = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation(GoetyArcanaMod.MOD_ID, "omniforge_bgm_act4")) != null;
                        desired = hasAct4 ? "omniforge_bgm_act4" : "omniforge_bgm_act3";
                        desiredVol = 1.00F;
                    } else if (p >= 6) {
                        desired = "omniforge_bgm_act3";
                        desiredVol = 0.98F;
                    } else if (p >= 4) {
                        desired = "omniforge_bgm_act2";
                        desiredVol = 0.96F;
                    } else {
                        desired = "omniforge_bgm_act1";
                        desiredVol = 0.92F;
                    }
                }
            }
        }
        if (desired.isEmpty()) {
            if (inArena && "omniforge_bgm_banish".equals(arenaBgmKey) && arenaBgm != null) {
                boolean stillPlaying = !arenaBgm.isStopped()
                        && arenaBgm.aliveTicks < 600
                        && (arenaBgm.aliveTicks < 40 || mc.getSoundManager().isActive(arenaBgm));
                if (stillPlaying) {
                    arenaBgm.setTargetVolume(0.92F);
                    return;
                }
                arenaBgm = null;
                arenaBgmKey = "";
                return;
            }
            if (arenaBgm != null) { arenaBgm.setTargetVolume(0.0F); if (arenaBgm.isStopped()) { arenaBgm = null; arenaBgmKey = ""; } }
            return;
        }
        if (oneShot && desired.equals(arenaBgmKey)) {
            if (arenaBgm != null && !arenaBgm.isStopped()) arenaBgm.setTargetVolume(desiredVol);
            return;
        }
        if (!desired.equals(arenaBgmKey) || arenaBgm == null || arenaBgm.isStopped()) {
            if (arenaBgm != null) arenaBgm.setTargetVolume(0.0F);
            SoundEvent se = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation(GoetyArcanaMod.MOD_ID, desired));
            if (se == null) { arenaBgmKey = oneShot ? desired : ""; return; }
            arenaBgmKey = desired;
            arenaBgm = new ArenaBossMusicInstance(se, !oneShot);
            arenaBgm.setTargetVolume(desiredVol);
            mc.getSoundManager().play(arenaBgm);
        } else {
            arenaBgm.setTargetVolume(desiredVol);
        }
    }

    private static final class ArenaBossMusicInstance extends AbstractTickableSoundInstance {
        private float targetVolume = 0.0F;
        int aliveTicks = 0;
        ArenaBossMusicInstance(SoundEvent event, boolean loop) {
            super(event, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            this.looping = loop;
            this.delay = 0;
            this.volume = loop ? 0.62F : 0.82F;
            this.pitch = 1.0F;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
        }
        void setTargetVolume(float v) { this.targetVolume = v; }
        void stopImmediately() { this.stop(); }
        @Override public void tick() {
            this.aliveTicks++;
            float rate = this.targetVolume > this.volume ? 0.24F : 0.06F;
            this.volume = Mth.lerp(rate, this.volume, this.targetVolume);
            if (this.targetVolume <= 0.001F && this.volume < 0.015F) this.stop();
        }
    }

    @SubscribeEvent
    public static void onPlaySound(PlaySoundEvent event) {
        if (!isInDreamArena()) return;
        SoundInstance sound = event.getSound();
        if (sound == null || sound instanceof ArenaBossMusicInstance) return;
        ResourceLocation loc = sound.getLocation();
        if (loc == null) return;
        String ns = loc.getNamespace();
        String path = loc.getPath();
        if (GoetyArcanaMod.MOD_ID.equals(ns) && path.startsWith("omniforge_bgm")) return;
        boolean isMusicChannel = sound.getSource() == SoundSource.MUSIC || sound.getSource() == SoundSource.RECORDS;
        boolean isGoetyBossTheme = "goety".equals(ns) && (path.contains("theme") || path.contains("music") || path.contains("ost") || path.contains("boss_post") || path.contains("music_disc"));
        boolean isOtherModBgm = GoetyArcanaMod.MOD_ID.equals(ns) && (path.contains("bgm") || path.contains("music") || path.contains("theme"));
        if (isMusicChannel || isGoetyBossTheme || isOtherModBgm) {
            event.setSound(null);
        }
    }

    // ==========================================================================
    //  开场/无缝转场/放逐期间极度克制的低频微震屏（严格限幅 <= 1.4 度，零晕眩）
    // ==========================================================================
    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!isInDreamArena()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        AABB box = mc.player.getBoundingBox().inflate(96.0D);
        List<OmniforgeRevenantEntity> list = mc.level.getEntitiesOfClass(
                OmniforgeRevenantEntity.class, box, e -> e.isAlive() && !e.isRemoved());
        if (list.isEmpty()) return;
        OmniforgeRevenantEntity boss = list.get(0);
        int st = boss.state();
        float t = boss.actionTick() + (float) event.getPartialTick();
        float amp = 0.0F;
        if (st == OmniforgeRevenantEntity.INTRO) {
            if (t <= 20.0F) amp = (1.0F - t / 20.0F) * 0.72F;
            else if (t >= 116.0F && t <= 144.0F) amp = Mth.sin((t - 116.0F) / 28.0F * (float) Math.PI) * 1.0F;
            else if (t >= 48.0F && t <= 60.0F) amp = Mth.sin((t - 48.0F) / 12.0F * (float) Math.PI) * 0.55F;
        } else if (st == OmniforgeRevenantEntity.TRANSITION) {
            if (t < 42.0F) {
                amp = 0.14F + 0.42F * (t / 42.0F);
            } else if (t <= 54.0F) {
                amp = 0.55F + 0.65F * Mth.sin(((t - 42.0F) / 12.0F) * (float) Math.PI);
            } else {
                amp = 0.52F * Mth.clamp(1.0F - (t - 54.0F) / 36.0F, 0.0F, 1.0F);
            }
        } else if (st == OmniforgeRevenantEntity.BANISHING) {
            if (t >= 118.0F) amp = Mth.clamp((t - 118.0F) / 16.0F, 0.0F, 1.0F) * 0.96F;
            else amp = 0.26F + 0.14F * Mth.sin(t * 0.35F);
        }
        if (amp <= 0.01F) return;
        float time = clientTick + (float) event.getPartialTick();
        float yawOff = Mth.clamp(Mth.sin(time * 2.1F) * amp * 0.85F, -1.2F, 1.2F);
        float pitchOff = Mth.clamp(Mth.cos(time * 2.7F) * amp * 0.95F, -1.35F, 1.35F);
        float rollOff = Mth.clamp(Mth.sin(time * 1.8F + 1.1F) * amp * 1.05F, -1.4F, 1.4F);
        event.setYaw(event.getYaw() + yawOff);
        event.setPitch(event.getPitch() + pitchOff);
        event.setRoll(event.getRoll() + rollOff);
    }

    // ==========================================================================
    //  专用 RenderType（独立 goetyarcana_arena_sky_* 命名空间，零冲突）
    // ==========================================================================
    private static final class ArenaSkyRenderType extends RenderType {
        private static final Map<ResourceLocation, RenderType> TRANS_CACHE = new ConcurrentHashMap<>();
        private static final Map<ResourceLocation, RenderType> GLOW_CACHE = new ConcurrentHashMap<>();

        private static final RenderType SKY_DOME = RenderType.create(
                "goetyarcana_arena_sky_dome",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                512, false, true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(NO_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false)
        );

        private static final RenderType SKY_AURORA = RenderType.create(
                "goetyarcana_arena_sky_aurora",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                512, false, true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(NO_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false)
        );

        private ArenaSkyRenderType(String name, VertexFormat fmt, VertexFormat.Mode mode, int buf,
                                   boolean crumble, boolean sort, Runnable on, Runnable off) {
            super(name, fmt, mode, buf, crumble, sort, on, off);
        }

        private static RenderType skyTranslucent(ResourceLocation tex) {
            return TRANS_CACHE.computeIfAbsent(tex, t -> RenderType.create(
                    "goetyarcana_arena_sky_trans_" + t.getPath(),
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    VertexFormat.Mode.QUADS,
                    256, false, true,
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

        private static RenderType skyGlow(ResourceLocation tex) {
            return GLOW_CACHE.computeIfAbsent(tex, t -> RenderType.create(
                    "goetyarcana_arena_sky_glow_" + t.getPath(),
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    VertexFormat.Mode.QUADS,
                    256, false, true,
                    RenderType.CompositeState.builder()
                            .setShaderState(POSITION_COLOR_TEX_SHADER)
                            .setTextureState(new TextureStateShard(t, true, false))
                            .setTransparencyState(LIGHTNING_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setDepthTestState(NO_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            ));
        }
    }
}
