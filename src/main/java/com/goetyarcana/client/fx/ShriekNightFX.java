package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.sound.ShriekNightMusicInstance;
import com.goetyarcana.event.ShriekNightVisuals;
import com.goetyarcana.registry.ModSounds;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 尖啸之夜（Shriek Night）纯原生 3D 世界、天穹与音频客户端控制器（零 Mixin、零第三方库）：
 * <ul>
 *   <li>{@code AFTER_SKY} 阶段：深寒幽青天穹 + 极光星屑 + 严格对齐原版月道坐标的「幽青灵魂裂月」与脉动外冕，
 *       并在末尾立即 {@code endBatch} 落盘，确保地形与建筑自然遮挡月亮；</li>
 *   <li>{@code ComputeFogColor / RenderFog}：幽青鬼雾调色与温和景深压近，保留战斗清晰视野；</li>
 *   <li>{@code AFTER_PARTICLES} 阶段：5×5×4 祭坛 5 秒点火演出 + 尖啸之夜期间常驻的 3D 悬浮棱晶、双符文环与四柱流动魂丝；</li>
 *   <li>客户端全自动音频：全局降临/退散音、祭坛仪式音效、随机方位远啸氛围音与 64s 无缝循环 BGM 淡入淡出；</li>
 *   <li>全图层显式 {@code COLOR_WRITE}，发光层严格使用 {@code LIGHTNING_TRANSPARENCY}（禁用忽略 Alpha 的纯加权混合）；</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class ShriekNightFX {

    private static final ResourceLocation MOON_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/shriek_moon.png");
    private static final ResourceLocation CORONA_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/shriek_moon_corona.png");
    private static final ResourceLocation BEAM_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/shriek_beam.png");
    private static final ResourceLocation WAVE_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/shriek_wave.png");

    private static final int FULL_LIGHT = 0xF000F0;
    private static final int MAX_ACTIVE_RITUALS = 8;

    private static final List<ActiveRitual> RITUALS = new ArrayList<>();

    private static volatile boolean nightActive = false;
    private static volatile float targetStrength = 0.0F;
    private static float currentStrength = 0.0F;
    private static float prevStrength = 0.0F;
    private static long clientAge = 0L;

    // 当前激活祭坛的常驻 3D 核心坐标（随仪式启动记录，天亮淡出并清除）
    private static volatile boolean hasActiveAltar = false;
    private static volatile double activeAltarX = 0.0D;
    private static volatile double activeAltarY = 0.0D;
    private static volatile double activeAltarZ = 0.0D;

    // 专属 BGM 与氛围音效调度状态
    private static ShriekNightMusicInstance bgmInstance = null;
    private static int nextAmbientDelay = 360;

    static {
        ShriekNightVisuals.bindNightStateSink(ShriekNightFX::setNightState);
        ShriekNightVisuals.bindNightStateWithAltarSink(ShriekNightFX::setNightStateWithAltar);
        ShriekNightVisuals.bindAltarRitualSink(ShriekNightFX::spawnAltarRitual);
    }

    private ShriekNightFX() {
    }

    /** 设置客户端尖啸之夜状态（兼容双参数版本）。 */
    public static void setNightState(boolean active, float intensity) {
        setNightStateWithAltar(active, intensity, false, 0.0D, 0.0D, 0.0D);
    }

    /** 设置客户端尖啸之夜状态，同时可选同步激活祭坛坐标并触发降临/退散全局音效。 */
    public static void setNightStateWithAltar(boolean active, float intensity,
                                              boolean hasAltar, double altarX, double altarY, double altarZ) {
        boolean wasActive = nightActive;
        nightActive = active;
        targetStrength = active ? Mth.clamp(intensity, 0.0F, 1.0F) : 0.0F;

        if (active && hasAltar) {
            hasActiveAltar = true;
            activeAltarX = altarX;
            activeAltarY = altarY;
            activeAltarZ = altarZ;
        } else if (!active) {
            hasActiveAltar = false;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        if (!wasActive && active) {
            nextAmbientDelay = 300 + mc.level.random.nextInt(320);
            mc.getSoundManager().play(
                    SimpleSoundInstance.forUI(ModSounds.SHRIEK_NIGHT_START.get(), 1.0F, 0.85F));
        } else if (wasActive && !active) {
            mc.getSoundManager().play(
                    SimpleSoundInstance.forUI(ModSounds.SHRIEK_NIGHT_END.get(), 1.0F, 0.72F));
            if (bgmInstance != null) {
                bgmInstance.beginFadeOut();
            }
        }
    }

    /** 在悲鸣石碑方块坐标中心 (x, y, z) 触发祭坛激活光柱与四柱能量连线，并播放仪式音效。 */
    public static void spawnAltarRitual(double x, double y, double z, int durationTicks) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        hasActiveAltar = true;
        activeAltarX = x;
        activeAltarY = y;
        activeAltarZ = z;

        int clamped = Math.max(40, Math.min(240, durationTicks));
        synchronized (RITUALS) {
            if (RITUALS.size() >= MAX_ACTIVE_RITUALS) {
                RITUALS.remove(0);
            }
            RITUALS.add(new ActiveRitual(x, y, z, clamped));
        }
        level.playLocalSound(x, y + 1.0D, z, ModSounds.SHRIEK_ALTAR_RITUAL.get(),
                SoundSource.BLOCKS, 1.15F, 1.0F, false);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            nightActive = false;
            targetStrength = 0.0F;
            currentStrength = 0.0F;
            prevStrength = 0.0F;
            clientAge = 0L;
            hasActiveAltar = false;
            stopAndClearBgm();
            synchronized (RITUALS) {
                RITUALS.clear();
            }
            return;
        }
        if (mc.isPaused()) {
            return;
        }

        clientAge++;
        prevStrength = currentStrength;
        float step = 1.0F / 60.0F;
        if (currentStrength < targetStrength) {
            currentStrength = Math.min(targetStrength, currentStrength + step);
        } else if (currentStrength > targetStrength) {
            currentStrength = Math.max(targetStrength, currentStrength - step);
        }

        synchronized (RITUALS) {
            Iterator<ActiveRitual> it = RITUALS.iterator();
            while (it.hasNext()) {
                ActiveRitual r = it.next();
                if (++r.age >= r.durationTicks) {
                    it.remove();
                }
            }
        }

        tickNightAudio(mc, level);
    }

    private static void tickNightAudio(Minecraft mc, ClientLevel level) {
        boolean skyActive = nightActive && level.dimensionType().hasSkyLight();
        if (skyActive) {
            // 压住原版夜晚 BGM，防止串台
            if (clientAge % 40L == 0L) {
                mc.getMusicManager().stopPlaying();
            }
            float bgmTarget = 0.65F + 0.25F * Mth.clamp(targetStrength, 0.0F, 1.0F);
            if (bgmInstance == null || bgmInstance.isStopped()) {
                bgmInstance = new ShriekNightMusicInstance(ModSounds.SHRIEK_NIGHT_BGM.get());
                bgmInstance.setTargetVolume(bgmTarget);
                mc.getSoundManager().play(bgmInstance);
            } else {
                bgmInstance.setTargetVolume(bgmTarget);
            }

            // 每 24~44 秒在玩家周围随机方位播放远啸/寒风环境音
            if (--nextAmbientDelay <= 0) {
                nextAmbientDelay = 480 + level.random.nextInt(400);
                LocalPlayer player = mc.player;
                if (player != null) {
                    double angle = level.random.nextDouble() * Math.PI * 2.0D;
                    double dist = 16.0D + level.random.nextDouble() * 12.0D;
                    double ax = player.getX() + Math.cos(angle) * dist;
                    double ay = player.getY() + 4.0D + level.random.nextDouble() * 8.0D;
                    double az = player.getZ() + Math.sin(angle) * dist;
                    float pitch = 0.90F + level.random.nextFloat() * 0.20F;
                    level.playLocalSound(ax, ay, az, ModSounds.SHRIEK_NIGHT_AMBIENT.get(),
                            SoundSource.AMBIENT, 0.72F, pitch, false);
                }
            }
        } else if (bgmInstance != null) {
            if (!bgmInstance.isFadingOut()) {
                bgmInstance.beginFadeOut();
            }
            if (bgmInstance.isStopped()) {
                bgmInstance = null;
            }
        }
    }

    private static void stopAndClearBgm() {
        if (bgmInstance != null) {
            bgmInstance.stopImmediately();
            bgmInstance = null;
        }
    }

    private static float getDisplayStrength(ClientLevel level, float partialTick) {
        if (!level.dimensionType().hasSkyLight()) {
            return 0.0F;
        }
        return Mth.lerp(partialTick, prevStrength, currentStrength);
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }

        RenderLevelStageEvent.Stage stage = event.getStage();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float partialTick = event.getPartialTick();

        if (stage == RenderLevelStageEvent.Stage.AFTER_SKY) {
            float strength = getDisplayStrength(level, partialTick);
            if (strength > 0.005F) {
                renderShriekSkyAndMoon(poseStack, buffers, level, strength, partialTick);
            }
            return;
        }

        if (stage == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            List<ActiveRitual> snapshot;
            synchronized (RITUALS) {
                snapshot = RITUALS.isEmpty() ? List.of() : new ArrayList<>(RITUALS);
            }
            float nightStrength = getDisplayStrength(level, partialTick);
            boolean renderCore = hasActiveAltar && (nightActive || nightStrength > 0.01F);
            if (snapshot.isEmpty() && !renderCore) {
                return;
            }

            Vec3 camPos = event.getCamera().getPosition();
            for (ActiveRitual ritual : snapshot) {
                renderAltarRitual(poseStack, buffers, camPos, ritual, partialTick);
            }
            if (renderCore) {
                renderPersistentAltarCore(poseStack, buffers, camPos, nightStrength, partialTick);
            }
            buffers.endBatch();
        }
    }

    @SubscribeEvent
    public static void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        float strength = getDisplayStrength(level, (float) event.getPartialTick());
        if (strength <= 0.005F) {
            return;
        }
        float mix = Mth.clamp(strength * 0.80F, 0.0F, 0.84F);
        float targetR = 0.028F;
        float targetG = 0.112F;
        float targetB = 0.148F;
        event.setRed(Mth.lerp(mix, event.getRed(), targetR));
        event.setGreen(Mth.lerp(mix, event.getGreen(), targetG));
        event.setBlue(Mth.lerp(mix, event.getBlue(), targetB));
    }

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        float strength = getDisplayStrength(level, (float) event.getPartialTick());
        if (strength <= 0.02F) {
            return;
        }
        float nearScale = Mth.lerp(strength, 1.0F, 0.55F);
        float farScale = Mth.lerp(strength, 1.0F, 0.68F);
        event.scaleNearPlaneDistance(nearScale);
        event.scaleFarPlaneDistance(farScale);
        event.setCanceled(true);
    }

    // -----------------------------------------------------------------------
    // 1. AFTER_SKY：天穹压暗 + 极光星屑 + 幽青灵魂裂月（替换原版月亮）
    // -----------------------------------------------------------------------

    private static void renderShriekSkyAndMoon(PoseStack poseStack, MultiBufferSource.BufferSource buffers,
                                               ClientLevel level, float strength, float partialTick) {
        float time = clientAge + partialTick;
        final float skyRadius = 48.0F;

        poseStack.pushPose();
        Matrix4f domeMat = poseStack.last().pose();

        // [1] 深寒幽青紫天穹球壳
        VertexConsumer domeVc = buffers.getBuffer(ShriekRenderType.SKY_DOME);
        final int slices = 20;
        final int stacks = 10;
        for (int i = 0; i < stacks; i++) {
            float phi0 = (float) (-Math.PI * 0.5 + i * Math.PI / stacks);
            float phi1 = (float) (-Math.PI * 0.5 + (i + 1) * Math.PI / stacks);
            float cosPhi0 = Mth.cos(phi0);
            float sinPhi0 = Mth.sin(phi0);
            float cosPhi1 = Mth.cos(phi1);
            float sinPhi1 = Mth.sin(phi1);
            for (int j = 0; j < slices; j++) {
                float theta0 = (float) (j * 2.0 * Math.PI / slices);
                float theta1 = (float) ((j + 1) * 2.0 * Math.PI / slices);
                emitSkyVertex(domeVc, domeMat, skyRadius, cosPhi0 * Mth.cos(theta0), sinPhi0, cosPhi0 * Mth.sin(theta0), strength);
                emitSkyVertex(domeVc, domeMat, skyRadius, cosPhi0 * Mth.cos(theta1), sinPhi0, cosPhi0 * Mth.sin(theta1), strength);
                emitSkyVertex(domeVc, domeMat, skyRadius, cosPhi1 * Mth.cos(theta1), sinPhi1, cosPhi1 * Mth.sin(theta1), strength);
                emitSkyVertex(domeVc, domeMat, skyRadius, cosPhi1 * Mth.cos(theta0), sinPhi1, cosPhi1 * Mth.sin(theta0), strength);
            }
        }

        // [2] 高空轻薄幽青极光带与魂星（配合 LIGHTNING_TRANSPARENCY 实现真正边缘零羽化）
        VertexConsumer glowVc = buffers.getBuffer(ShriekRenderType.SKY_GLOW);
        renderAuroraBand(glowVc, domeMat, skyRadius * 0.96F, 0.36F, 0.64F,
                time * 0.011F, 0.14F, 0.85F, 0.94F, 0.095F * strength, time);
        renderAuroraBand(glowVc, domeMat, skyRadius * 0.94F, 0.56F, 0.82F,
                -time * 0.009F + 1.9F, 0.45F, 0.32F, 0.95F, 0.065F * strength, time + 18.0F);
        renderSkyStars(glowVc, domeMat, skyRadius * 0.92F, strength, time);

        poseStack.popPose();

        // [3] 幽青灵魂裂月（像素方月，比例克制，完全盖住原版月面且自然协调）
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-90.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(level.getTimeOfDay(partialTick) * 360.0F));

        Matrix4f moonMat = poseStack.last().pose();
        final float moonY = -44.0F;
        float pulse = 1.0F + 0.025F * Mth.sin(time * 0.06F);
        float moonHalf = 8.0F * pulse;
        float coronaHalf = 14.2F * (1.0F + 0.04F * Mth.sin(time * 0.05F + 1.0F));

        VertexConsumer moonVc = buffers.getBuffer(ShriekRenderType.skyMoonTranslucent(MOON_TEX));
        int mAlpha = toByte(Mth.clamp(strength * 1.05F, 0.0F, 1.0F));
        moonVc.vertex(moonMat, -moonHalf, moonY, -moonHalf).color(235, 252, 255, mAlpha).uv(0.0F, 0.0F).endVertex();
        moonVc.vertex(moonMat, moonHalf, moonY, -moonHalf).color(235, 252, 255, mAlpha).uv(1.0F, 0.0F).endVertex();
        moonVc.vertex(moonMat, moonHalf, moonY, moonHalf).color(235, 252, 255, mAlpha).uv(1.0F, 1.0F).endVertex();
        moonVc.vertex(moonMat, -moonHalf, moonY, moonHalf).color(235, 252, 255, mAlpha).uv(0.0F, 1.0F).endVertex();

        poseStack.pushPose();
        poseStack.translate(0.0F, moonY + 0.25F, 0.0F);
        poseStack.mulPose(Axis.YP.rotation(time * 0.008F));
        Matrix4f corMat = poseStack.last().pose();
        VertexConsumer corVc = buffers.getBuffer(ShriekRenderType.skyMoonAdditive(CORONA_TEX));
        int cAlpha = toByte(Mth.clamp(strength * 0.42F, 0.0F, 0.48F));
        corVc.vertex(corMat, -coronaHalf, 0.0F, -coronaHalf).color(180, 248, 255, cAlpha).uv(0.0F, 0.0F).endVertex();
        corVc.vertex(corMat, coronaHalf, 0.0F, -coronaHalf).color(180, 248, 255, cAlpha).uv(1.0F, 0.0F).endVertex();
        corVc.vertex(corMat, coronaHalf, 0.0F, coronaHalf).color(180, 248, 255, cAlpha).uv(1.0F, 1.0F).endVertex();
        corVc.vertex(corMat, -coronaHalf, 0.0F, coronaHalf).color(180, 248, 255, cAlpha).uv(0.0F, 1.0F).endVertex();
        poseStack.popPose();

        poseStack.popPose();

        // 在 AFTER_SKY 阶段内当场落盘，保证后续地形、山体、建筑自然遮挡天穹与裂月
        buffers.endBatch(ShriekRenderType.SKY_DOME);
        buffers.endBatch(ShriekRenderType.SKY_GLOW);
        buffers.endBatch(ShriekRenderType.skyMoonTranslucent(MOON_TEX));
        buffers.endBatch(ShriekRenderType.skyMoonAdditive(CORONA_TEX));
    }

    private static void emitSkyVertex(VertexConsumer vc, Matrix4f mat, float skyRadius,
                                      float nx, float ny, float nz, float strength) {
        float r;
        float g;
        float b;
        float baseAlpha;
        if (ny < 0.0F) {
            float below = Mth.clamp(-ny, 0.0F, 1.0F);
            r = Mth.lerp(below, 0.032F, 0.015F);
            g = Mth.lerp(below, 0.105F, 0.045F);
            b = Mth.lerp(below, 0.145F, 0.075F);
            baseAlpha = Mth.lerp(below, 0.72F, 0.55F);
        } else if (ny < 0.35F) {
            float k = ny / 0.35F;
            r = Mth.lerp(k, 0.032F, 0.022F);
            g = Mth.lerp(k, 0.105F, 0.055F);
            b = Mth.lerp(k, 0.145F, 0.105F);
            baseAlpha = Mth.lerp(k, 0.72F, 0.78F);
        } else {
            float k = Mth.clamp((ny - 0.35F) / 0.65F, 0.0F, 1.0F);
            r = Mth.lerp(k, 0.022F, 0.012F);
            g = Mth.lerp(k, 0.055F, 0.026F);
            b = Mth.lerp(k, 0.105F, 0.068F);
            baseAlpha = Mth.lerp(k, 0.78F, 0.84F);
        }
        float alpha = Mth.clamp(baseAlpha * strength, 0.0F, 0.88F);
        vc.vertex(mat, nx * skyRadius, ny * skyRadius, nz * skyRadius)
                .color(toByte(r), toByte(g), toByte(b), toByte(alpha))
                .endVertex();
    }

    private static void renderAuroraBand(VertexConsumer vc, Matrix4f mat, float radius,
                                         float phiLow, float phiHigh, float rotOffset,
                                         float r, float g, float b, float maxAlpha, float time) {
        if (maxAlpha <= 0.005F) {
            return;
        }
        final int segs = 24;
        float phiMid = (phiLow + phiHigh) * 0.5F;
        int ri = toByte(r);
        int gi = toByte(g);
        int bi = toByte(b);
        for (int s = 0; s < segs; s++) {
            float a0 = (float) (s * 2.0 * Math.PI / segs) + rotOffset;
            float a1 = (float) ((s + 1) * 2.0 * Math.PI / segs) + rotOffset;
            float w0 = 0.55F + 0.45F * Mth.sin(a0 * 3.0F + time * 0.045F);
            float w1 = 0.55F + 0.45F * Mth.sin(a1 * 3.0F + time * 0.045F);
            int am0 = toByte(maxAlpha * w0);
            int am1 = toByte(maxAlpha * w1);

            float tilt0 = 0.07F * Mth.sin(a0 * 2.0F - rotOffset);
            float tilt1 = 0.07F * Mth.sin(a1 * 2.0F - rotOffset);

            float pL0 = phiLow + tilt0;
            float pL1 = phiLow + tilt1;
            float pM0 = phiMid + tilt0;
            float pM1 = phiMid + tilt1;
            float pH0 = phiHigh + tilt0;
            float pH1 = phiHigh + tilt1;

            vc.vertex(mat, Mth.cos(pL0) * Mth.cos(a0) * radius, Mth.sin(pL0) * radius, Mth.cos(pL0) * Mth.sin(a0) * radius)
                    .color(ri, gi, bi, 0).endVertex();
            vc.vertex(mat, Mth.cos(pL1) * Mth.cos(a1) * radius, Mth.sin(pL1) * radius, Mth.cos(pL1) * Mth.sin(a1) * radius)
                    .color(ri, gi, bi, 0).endVertex();
            vc.vertex(mat, Mth.cos(pM1) * Mth.cos(a1) * radius, Mth.sin(pM1) * radius, Mth.cos(pM1) * Mth.sin(a1) * radius)
                    .color(ri, gi, bi, am1).endVertex();
            vc.vertex(mat, Mth.cos(pM0) * Mth.cos(a0) * radius, Mth.sin(pM0) * radius, Mth.cos(pM0) * Mth.sin(a0) * radius)
                    .color(ri, gi, bi, am0).endVertex();

            vc.vertex(mat, Mth.cos(pM0) * Mth.cos(a0) * radius, Mth.sin(pM0) * radius, Mth.cos(pM0) * Mth.sin(a0) * radius)
                    .color(ri, gi, bi, am0).endVertex();
            vc.vertex(mat, Mth.cos(pM1) * Mth.cos(a1) * radius, Mth.sin(pM1) * radius, Mth.cos(pM1) * Mth.sin(a1) * radius)
                    .color(ri, gi, bi, am1).endVertex();
            vc.vertex(mat, Mth.cos(pH1) * Mth.cos(a1) * radius, Mth.sin(pH1) * radius, Mth.cos(pH1) * Mth.sin(a1) * radius)
                    .color(ri, gi, bi, 0).endVertex();
            vc.vertex(mat, Mth.cos(pH0) * Mth.cos(a0) * radius, Mth.sin(pH0) * radius, Mth.cos(pH0) * Mth.sin(a0) * radius)
                    .color(ri, gi, bi, 0).endVertex();
        }
    }

    private static void renderSkyStars(VertexConsumer vc, Matrix4f mat, float radius, float strength, float time) {
        final int starCount = 42;
        for (int i = 0; i < starCount; i++) {
            float h1 = fractSin((i + 1) * 14.371F);
            float h2 = fractSin((i + 1) * 71.913F);
            float h3 = fractSin((i + 1) * 33.619F);
            float theta = h1 * (float) (Math.PI * 2.0);
            float phi = 0.20F + h2 * 1.22F;
            float dx = Mth.cos(phi) * Mth.cos(theta);
            float dy = Mth.sin(phi);
            float dz = Mth.cos(phi) * Mth.sin(theta);

            float refX = Math.abs(dy) > 0.95F ? 1.0F : 0.0F;
            float refY = Math.abs(dy) > 0.95F ? 0.0F : 1.0F;
            float rx = refY * dz;
            float ry = -refX * dz;
            float rz = refX * dy - refY * dx;
            float rLen = Mth.sqrt(rx * rx + ry * ry + rz * rz);
            if (rLen < 0.001F) {
                continue;
            }
            rx /= rLen;
            ry /= rLen;
            rz /= rLen;
            float ux = dy * rz - dz * ry;
            float uy = dz * rx - dx * rz;
            float uz = dx * ry - dy * rx;

            float twinkle = 0.45F + 0.55F * Mth.sin(time * (0.08F + 0.05F * h3) + i * 2.1F);
            float size = 0.20F + 0.22F * h3;
            float cx = dx * radius;
            float cy = dy * radius;
            float cz = dz * radius;
            float starAlpha = Mth.clamp((0.30F + 0.36F * twinkle) * strength, 0.0F, 0.85F);
            int ri = toByte(h3 > 0.65F ? 0.45F : 0.65F);
            int gi = toByte(h3 > 0.65F ? 0.95F : 0.72F);
            int bi = toByte(1.00F);
            int ai = toByte(starAlpha);

            vc.vertex(mat, cx + ux * size, cy + uy * size, cz + uz * size).color(ri, gi, bi, ai).endVertex();
            vc.vertex(mat, cx + rx * size, cy + ry * size, cz + rz * size).color(ri, gi, bi, ai).endVertex();
            vc.vertex(mat, cx - ux * size, cy - uy * size, cz - uz * size).color(ri, gi, bi, ai).endVertex();
            vc.vertex(mat, cx - rx * size, cy - ry * size, cz - rz * size).color(ri, gi, bi, ai).endVertex();
        }
    }

    // -----------------------------------------------------------------------
    // 2. AFTER_PARTICLES：5×5×4 尖啸祭坛点火能量汇流 + 常驻 3D 棱晶核心
    // -----------------------------------------------------------------------

    private static void renderAltarRitual(PoseStack poseStack, MultiBufferSource buffers,
                                          Vec3 camPos, ActiveRitual r, float partialTick) {
        float ageF = r.age + partialTick;
        float progress = Mth.clamp(ageF / r.durationTicks, 0.0F, 1.0F);
        float fadeOut = progress > 0.78F ? Mth.clamp((1.0F - progress) / 0.22F, 0.0F, 1.0F) : 1.0F;
        float fadeIn = Mth.clamp(progress / 0.14F, 0.0F, 1.0F);
        float alpha = fadeIn * fadeOut;
        if (alpha <= 0.01F) {
            return;
        }

        poseStack.pushPose();
        poseStack.translate(r.x - camPos.x, r.y - camPos.y, r.z - camPos.z);

        // [1] 四角火盆 -> 悲鸣石碑顶的 4 条双层贴图流动魂丝
        VertexConsumer beamVc = buffers.getBuffer(ShriekRenderType.worldBeamAdditive(BEAM_TEX));
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();
        float[][] corners = {{-2.0F, -2.0F}, {2.0F, -2.0F}, {-2.0F, 2.0F}, {2.0F, 2.0F}};
        for (int c = 0; c < corners.length; c++) {
            float sx = corners[c][0];
            float sz = corners[c][1];
            renderEnergyArc(beamVc, mat, norm, sx, 2.75F, sz, 0.0F, 1.05F, 0.0F, ageF, c * 1.57F, alpha, 1.0F);
        }

        // [2] 石碑顶部双层流动尖啸光柱
        float beamHeight = Mth.lerp(Mth.clamp(progress / 0.35F, 0.0F, 1.0F), 2.5F, 34.0F);
        float coreRadius = 0.16F + 0.05F * Mth.sin(ageF * 0.24F);
        renderSkywardBeam(beamVc, mat, norm, 0.95F, beamHeight, coreRadius, ageF, alpha);

        // [3] 蓄力中后段释放 3 道扩散尖啸音波环
        VertexConsumer waveVc = buffers.getBuffer(ShriekRenderType.worldWaveAdditive(WAVE_TEX));
        for (int w = 0; w < 3; w++) {
            float triggerP = 0.32F + w * 0.16F;
            if (progress >= triggerP) {
                float wt = Mth.clamp((progress - triggerP) / 0.38F, 0.0F, 1.0F);
                float ease = 1.0F - (1.0F - wt) * (1.0F - wt);
                float waveR = Mth.lerp(ease, 0.8F, 7.5F);
                float waveY = 1.15F + wt * 2.2F;
                float waveA = (1.0F - wt) * alpha * 0.72F;
                renderHorizontalWave(poseStack, waveVc, waveY, waveR, ageF * (0.04F + w * 0.015F), waveA);
            }
        }

        poseStack.popPose();
    }

    /**
     * 激活祭坛在整场尖啸之夜期间的常驻 3D 表现：
     * <ul>
     *   <li>石碑上方自转浮沉的 3D 幽青像素八面体棱晶（深青实面 + 亮青加光外棱）；</li>
     *   <li>棱晶外围两道克制尺寸的交错旋转符文环；</li>
     *   <li>四角火盆汇往核心棱晶的 4 条极细流动幽青魂丝（全用 LIGHTNING_TRANSPARENCY）。</li>
     * </ul>
     */
    private static void renderPersistentAltarCore(PoseStack poseStack, MultiBufferSource buffers,
                                                  Vec3 camPos, float strength, float partialTick) {
        double dx = activeAltarX - camPos.x;
        double dy = activeAltarY - camPos.y;
        double dz = activeAltarZ - camPos.z;
        // 超出 144 格时跳过绘制以节省客户端开销
        if (dx * dx + dy * dy + dz * dz > 144.0D * 144.0D) {
            return;
        }

        float time = clientAge + partialTick;
        float coreAlpha = Mth.clamp(Math.max(0.35F, strength), 0.0F, 1.0F);
        float bobY = 1.65F + 0.11F * Mth.sin(time * 0.075F);

        poseStack.pushPose();
        poseStack.translate(dx, dy, dz);

        // [1] 四角火盆 -> 悬浮棱晶的 4 条极细常驻魂丝（克制柔光，不与 5 秒爆发光柱打架）
        VertexConsumer beamVc = buffers.getBuffer(ShriekRenderType.worldBeamAdditive(BEAM_TEX));
        Matrix4f baseMat = poseStack.last().pose();
        Matrix3f baseNorm = poseStack.last().normal();
        float[][] corners = {{-2.0F, -2.0F}, {2.0F, -2.0F}, {-2.0F, 2.0F}, {2.0F, 2.0F}};
        for (int c = 0; c < corners.length; c++) {
            renderEnergyArc(beamVc, baseMat, baseNorm,
                    corners[c][0], 2.65F, corners[c][1],
                    0.0F, bobY, 0.0F,
                    time, c * 1.57F, coreAlpha * 0.56F, 0.52F);
        }

        // [2] 棱晶外围 2 道交错慢旋幽青符文环
        VertexConsumer waveVc = buffers.getBuffer(ShriekRenderType.worldWaveAdditive(WAVE_TEX));
        renderTiltedHaloRing(poseStack, waveVc, bobY, 0.62F, 0.24F, time * 0.032F, coreAlpha * 0.58F);
        renderTiltedHaloRing(poseStack, waveVc, bobY, 0.84F, -0.32F, -time * 0.022F + 1.1F, coreAlpha * 0.36F);

        // [3] 中心自转 3D 幽青像素棱晶八面体
        poseStack.pushPose();
        poseStack.translate(0.0F, bobY, 0.0F);
        poseStack.mulPose(Axis.YP.rotation(time * 0.045F));
        poseStack.mulPose(Axis.XP.rotation(0.22F * Mth.sin(time * 0.035F)));
        Matrix4f crystalMat = poseStack.last().pose();

        VertexConsumer faceVc = buffers.getBuffer(ShriekRenderType.WORLD_CRYSTAL_TRANS);
        emitOctahedronFaces(faceVc, crystalMat, 0.24F, 0.36F, 24, 152, 182, toByte(coreAlpha * 0.72F));

        VertexConsumer edgeVc = buffers.getBuffer(ShriekRenderType.WORLD_CRYSTAL_ADD);
        float glowPulse = 0.75F + 0.25F * Mth.sin(time * 0.14F);
        emitOctahedronFaces(edgeVc, crystalMat, 0.29F, 0.43F, 120, 246, 255, toByte(coreAlpha * 0.44F * glowPulse));

        poseStack.popPose();
        poseStack.popPose();
    }

    private static void renderTiltedHaloRing(PoseStack poseStack, VertexConsumer vc,
                                             float yOffset, float radius, float tiltX,
                                             float spinY, float alpha) {
        if (alpha <= 0.01F) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.0F, yOffset, 0.0F);
        poseStack.mulPose(Axis.XP.rotation(tiltX));
        poseStack.mulPose(Axis.YP.rotation(spinY));
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();
        int ai = toByte(alpha);

        vc.vertex(mat, -radius, 0.0F, -radius).color(145, 242, 255, ai).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, -radius, 0.0F, radius).color(145, 242, 255, ai).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, radius, 0.0F, radius).color(145, 242, 255, ai).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, radius, 0.0F, -radius).color(145, 242, 255, ai).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        poseStack.popPose();
    }

    private static void emitOctahedronFaces(VertexConsumer vc, Matrix4f mat,
                                            float r, float h,
                                            int cr, int cg, int cb, int ca) {
        // 8 个标准三角面组成尖锐水晶八面体
        float[][] eq = {{r, 0.0F, 0.0F}, {0.0F, 0.0F, r}, {-r, 0.0F, 0.0F}, {0.0F, 0.0F, -r}};
        for (int i = 0; i < 4; i++) {
            float[] a = eq[i];
            float[] b = eq[(i + 1) & 3];
            // 上半球（略提亮顶部渐变）
            vc.vertex(mat, 0.0F, h, 0.0F).color(Math.min(255, cr + 35), Math.min(255, cg + 25), Math.min(255, cb), ca).endVertex();
            vc.vertex(mat, a[0], a[1], a[2]).color(cr, cg, cb, ca).endVertex();
            vc.vertex(mat, b[0], b[1], b[2]).color(cr, cg, cb, ca).endVertex();

            // 下半球（略压暗底部保留体块层次）
            vc.vertex(mat, 0.0F, -h, 0.0F).color(cr / 2, cg * 3 / 4, cb, ca).endVertex();
            vc.vertex(mat, b[0], b[1], b[2]).color(cr, cg, cb, ca).endVertex();
            vc.vertex(mat, a[0], a[1], a[2]).color(cr, cg, cb, ca).endVertex();
        }
    }

    private static void renderEnergyArc(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                        float sx, float sy, float sz,
                                        float ex, float ey, float ez,
                                        float time, float phase, float alpha, float widthScale) {
        final int steps = 16;
        float[] widths = {0.13F * widthScale, 0.055F * widthScale};
        float[] alphaMul = {0.42F, 0.82F};
        int[][] tint = {{135, 195, 255}, {205, 252, 255}};

        for (int layer = 0; layer < 2; layer++) {
            float baseW = widths[layer];
            float mul = alphaMul[layer];
            int rr = tint[layer][0];
            int gg = tint[layer][1];
            int bb = tint[layer][2];

            for (int i = 0; i < steps; i++) {
                float f0 = (float) i / steps;
                float f1 = (float) (i + 1) / steps;
                float x0 = Mth.lerp(f0, sx, ex);
                float z0 = Mth.lerp(f0, sz, ez);
                float y0 = Mth.lerp(f0, sy, ey) + Mth.sin(f0 * Mth.PI) * 0.62F;
                float x1 = Mth.lerp(f1, sx, ex);
                float z1 = Mth.lerp(f1, sz, ez);
                float y1 = Mth.lerp(f1, sy, ey) + Mth.sin(f1 * Mth.PI) * 0.62F;

                float env0 = Mth.sin(f0 * Mth.PI);
                float env1 = Mth.sin(f1 * Mth.PI);
                float halfW0 = baseW * (0.35F + 0.65F * env0);
                float halfW1 = baseW * (0.35F + 0.65F * env1);

                int a0 = (i == 0) ? 0 : toByte(alpha * mul * env0);
                int a1 = (i + 1 == steps) ? 0 : toByte(alpha * mul * env1);

                float v0 = f0 * 2.2F - time * (0.12F + layer * 0.05F) + phase;
                float v1 = f1 * 2.2F - time * (0.12F + layer * 0.05F) + phase;

                vc.vertex(mat, x0, y0 - halfW0, z0).color(rr, gg, bb, a0).uv(0.0F, v0)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
                vc.vertex(mat, x0, y0 + halfW0, z0).color(rr, gg, bb, a0).uv(1.0F, v0)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
                vc.vertex(mat, x1, y1 + halfW1, z1).color(rr, gg, bb, a1).uv(1.0F, v1)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
                vc.vertex(mat, x1, y1 - halfW1, z1).color(rr, gg, bb, a1).uv(0.0F, v1)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();

                vc.vertex(mat, x0 - halfW0, y0, z0 + halfW0).color(rr, gg, bb, a0).uv(0.0F, v0)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
                vc.vertex(mat, x0 + halfW0, y0, z0 - halfW0).color(rr, gg, bb, a0).uv(1.0F, v0)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
                vc.vertex(mat, x1 + halfW1, y1, z1 - halfW1).color(rr, gg, bb, a1).uv(1.0F, v1)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
                vc.vertex(mat, x1 - halfW1, y1, z1 + halfW1).color(rr, gg, bb, a1).uv(0.0F, v1)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
            }
        }
    }

    private static void renderSkywardBeam(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                          float startY, float height, float baseRadius,
                                          float time, float alpha) {
        final int sides = 10;
        final int rings = 8;
        float[] radScale = {2.15F, 1.00F};
        float[] alphaMul = {0.26F, 0.56F};
        float[] spinSpeed = {-0.032F, 0.055F};
        float[] uvSpeed = {-0.075F, -0.145F};
        int[][] tint = {{145, 130, 255}, {170, 248, 255}};

        for (int layer = 0; layer < 2; layer++) {
            float spin = time * spinSpeed[layer];
            float uvScroll = time * uvSpeed[layer];
            float mul = alphaMul[layer];
            float rBase = baseRadius * radScale[layer];
            int rr = tint[layer][0];
            int gg = tint[layer][1];
            int bb = tint[layer][2];

            for (int s = 0; s < sides; s++) {
                float a0 = (float) (s * 2.0 * Math.PI / sides) + spin;
                float a1 = (float) ((s + 1) * 2.0 * Math.PI / sides) + spin;
                float u0 = (float) s / sides * 2.0F;
                float u1 = (float) (s + 1) / sides * 2.0F;

                for (int k = 0; k < rings; k++) {
                    float f0 = (float) k / rings;
                    float f1 = (float) (k + 1) / rings;
                    float y0 = startY + height * f0;
                    float y1 = startY + height * f1;
                    float r0 = rBase * (1.0F + f0 * 0.65F);
                    float r1 = rBase * (1.0F + f1 * 0.65F);

                    int al0 = (k == 0) ? 0 : toByte(alpha * mul * (1.0F - f0 * 0.72F));
                    int al1 = (k + 1 == rings) ? 0 : toByte(alpha * mul * (1.0F - f1 * 0.72F));

                    float v0 = f0 * 4.5F + uvScroll;
                    float v1 = f1 * 4.5F + uvScroll;

                    vc.vertex(mat, Mth.cos(a0) * r0, y0, Mth.sin(a0) * r0).color(rr, gg, bb, al0).uv(u0, v0)
                            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
                    vc.vertex(mat, Mth.cos(a1) * r0, y0, Mth.sin(a1) * r0).color(rr, gg, bb, al0).uv(u1, v0)
                            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
                    vc.vertex(mat, Mth.cos(a1) * r1, y1, Mth.sin(a1) * r1).color(rr, gg, bb, al1).uv(u1, v1)
                            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
                    vc.vertex(mat, Mth.cos(a0) * r1, y1, Mth.sin(a0) * r1).color(rr, gg, bb, al1).uv(u0, v1)
                            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
                }
            }
        }
    }

    private static void renderHorizontalWave(PoseStack poseStack, VertexConsumer vc,
                                             float yOffset, float radius, float spinRad, float alpha) {
        if (alpha <= 0.01F || radius <= 0.1F) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.0F, yOffset, 0.0F);
        poseStack.mulPose(Axis.YP.rotation(spinRad));
        Matrix4f mat = poseStack.last().pose();
        Matrix3f norm = poseStack.last().normal();
        int ai = toByte(alpha);

        vc.vertex(mat, -radius, 0.0F, -radius).color(160, 245, 255, ai).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, -radius, 0.0F, radius).color(160, 245, 255, ai).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, radius, 0.0F, radius).color(160, 245, 255, ai).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, radius, 0.0F, -radius).color(160, 245, 255, ai).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        poseStack.popPose();
    }

    private static float fractSin(float seed) {
        double v = Math.sin(seed) * 43758.5453123D;
        return (float) (v - Math.floor(v));
    }

    private static int toByte(float v) {
        return Mth.clamp(Math.round(v * 255.0F), 0, 255);
    }

    // -----------------------------------------------------------------------
    // 3. 专用 RenderType（显式 COLOR_WRITE，天空层 NO_DEPTH_TEST，世界层 LEQUAL_DEPTH_TEST）
    // -----------------------------------------------------------------------

    private static final class ShriekRenderType extends RenderType {

        private static final Map<ResourceLocation, RenderType> SKY_MOON_TRANS_CACHE = new ConcurrentHashMap<>();
        private static final Map<ResourceLocation, RenderType> SKY_MOON_ADD_CACHE = new ConcurrentHashMap<>();
        private static final Map<ResourceLocation, RenderType> WORLD_BEAM_ADD_CACHE = new ConcurrentHashMap<>();
        private static final Map<ResourceLocation, RenderType> WORLD_WAVE_ADD_CACHE = new ConcurrentHashMap<>();

        private static final RenderType SKY_DOME = RenderType.create(
                "goetyarcana_shriek_sky_dome",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                256,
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

        private static final RenderType SKY_GLOW = RenderType.create(
                "goetyarcana_shriek_sky_glow",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                256,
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

        private static final RenderType WORLD_CRYSTAL_TRANS = RenderType.create(
                "goetyarcana_shriek_crystal_trans",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.TRIANGLES,
                256,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false)
        );

        private static final RenderType WORLD_CRYSTAL_ADD = RenderType.create(
                "goetyarcana_shriek_crystal_add",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.TRIANGLES,
                256,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false)
        );

        private ShriekRenderType(String name, VertexFormat format, VertexFormat.Mode mode,
                                 int bufferSize, boolean affectsCrumbling, boolean sortOnUpload,
                                 Runnable setupState, Runnable clearState) {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
        }

        private static RenderType skyMoonTranslucent(ResourceLocation tex) {
            return SKY_MOON_TRANS_CACHE.computeIfAbsent(tex, t -> RenderType.create(
                    "goetyarcana_shriek_moon_trans_" + t.getPath(),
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

        private static RenderType skyMoonAdditive(ResourceLocation tex) {
            return SKY_MOON_ADD_CACHE.computeIfAbsent(tex, t -> RenderType.create(
                    "goetyarcana_shriek_moon_add_" + t.getPath(),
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

        private static RenderType worldBeamAdditive(ResourceLocation tex) {
            return WORLD_BEAM_ADD_CACHE.computeIfAbsent(tex, t -> RenderType.create(
                    "goetyarcana_shriek_beam_add_" + t.getPath(),
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                            .setTextureState(new TextureStateShard(t, false, false))
                            .setTransparencyState(LIGHTNING_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            ));
        }

        private static RenderType worldWaveAdditive(ResourceLocation tex) {
            return WORLD_WAVE_ADD_CACHE.computeIfAbsent(tex, t -> RenderType.create(
                    "goetyarcana_shriek_wave_add_" + t.getPath(),
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                            .setTextureState(new TextureStateShard(t, false, false))
                            .setTransparencyState(LIGHTNING_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false)
            ));
        }
    }

    private static final class ActiveRitual {
        final double x;
        final double y;
        final double z;
        final int durationTicks;
        int age;

        private ActiveRitual(double x, double y, double z, int durationTicks) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.durationTicks = durationTicks;
        }
    }
}
