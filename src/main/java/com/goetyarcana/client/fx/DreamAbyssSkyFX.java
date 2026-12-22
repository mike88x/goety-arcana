package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.goetyarcana.registry.ModSounds;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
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
 *   <li>{@code AFTER_SKY} 阶段绘制永暮青紫平滑天穹球壳（48 格半径 + {@code NO_FOG}）、双边淡出极光带、梦核星尘及低仰角双环空心苍月；</li>
 *   <li>末尾当场 {@code endBatch(...)} 落盘，确保浮岛/地形/孤门自然遮挡苍月；</li>
 *   <li>空气雾与水下雾严格分离（仅 {@code FogType.NONE} 接管梦核薄雾）；发光层严格使用 {@code LIGHTNING_TRANSPARENCY}。</li>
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
    private static DreamAbyssMusicInstance bgmInstance = null;
    private static int nextAmbientDelay = 260;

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
        tickDreamAudio(Minecraft.getInstance());
    }

    private static void tickDreamAudio(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null) {
            if (bgmInstance != null) {
                bgmInstance.stopImmediately();
                bgmInstance = null;
            }
            nextAmbientDelay = 260;
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        if (isInDreamAbyss()) {
            // 每 40t 压制原版末地音乐防止串台
            if (clientTick % 40L == 0L) {
                mc.getMusicManager().stopPlaying();
            }
            if (bgmInstance == null || bgmInstance.isStopped()) {
                bgmInstance = new DreamAbyssMusicInstance(ModSounds.DREAM_ABYSS_BGM.get());
                bgmInstance.setTargetVolume(0.58F);
                mc.getSoundManager().play(bgmInstance);
            } else {
                bgmInstance.setTargetVolume(0.58F);
            }
            // 每 22~40 秒在玩家周围随机方位播放空灵梦渊环境音
            if (--nextAmbientDelay <= 0) {
                nextAmbientDelay = 440 + level.random.nextInt(360);
                LocalPlayer player = mc.player;
                if (player != null) {
                    double angle = level.random.nextDouble() * Math.PI * 2.0D;
                    double dist = 16.0D + level.random.nextDouble() * 12.0D;
                    double ax = player.getX() + Math.cos(angle) * dist;
                    double ay = player.getY() + 3.0D + level.random.nextDouble() * 7.0D;
                    double az = player.getZ() + Math.sin(angle) * dist;
                    float distAmt = DreamGazerClientFX.getAudioDistortion();
                    if (!DreamGazerClientFX.isAudioCutout()) {
                        float pitch = (0.94F + level.random.nextFloat() * 0.12F) * (1.0F - 0.38F * distAmt);
                        level.playLocalSound(ax, ay, az, ModSounds.DREAM_ABYSS_AMBIENT.get(),
                                SoundSource.AMBIENT, 0.65F, Math.max(0.50F, pitch), false);
                    }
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

    /** 寂梦魂渊专属无缝循环梦核 BGM 实例（纯原生 SoundSource.MUSIC）。 */
    private static final class DreamAbyssMusicInstance extends AbstractTickableSoundInstance {
        private float targetVolume = 0.58F;
        private boolean fadingOut = false;
        private int dropoutTicks = 0;
        private int audioTick = 0;

        private DreamAbyssMusicInstance(SoundEvent event) {
            super(event, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.delay = 0;
            this.volume = 0.02F;
            this.pitch = 1.0F;
            this.relative = true;
            this.attenuation = Attenuation.NONE;
            this.x = 0.0D;
            this.y = 0.0D;
            this.z = 0.0D;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        private void setTargetVolume(float target) {
            this.targetVolume = Mth.clamp(target, 0.0F, 1.0F);
            if (this.targetVolume > 0.01F) {
                this.fadingOut = false;
            }
        }

        private void beginFadeOut() {
            this.fadingOut = true;
            this.targetVolume = 0.0F;
        }

        private boolean isFadingOut() {
            return fadingOut;
        }

        private void stopImmediately() {
            this.volume = 0.0F;
            this.stop();
        }

        @Override
        public void tick() {
            audioTick++;
            boolean cutout = DreamGazerClientFX.isAudioCutout();
            float d = DreamGazerClientFX.getAudioDistortion();

            if (cutout) {
                this.volume = 0.001F;
                this.pitch = 0.52F;
                this.dropoutTicks = 0;
                return;
            }
            float step = fadingOut ? 0.020F : 0.012F;
            float effectiveTarget = this.targetVolume;
            float targetPitch = 1.0F;
            if (!fadingOut && d > 0.02F) {
                // 半速深渊低鸣 + 双频 Wow & Flutter 磁带走音摇摆
                float wow = Mth.sin(audioTick * 0.10F) * 0.055F * d;
                float flutter = Mth.sin(audioTick * 1.07F) * 0.022F * d;
                targetPitch = Mth.clamp(1.0F - d * 0.48F + wow + flutter, 0.50F, 1.05F);
                // 高恐惧期偶发 3~8 tick 磁带卡带失声抽搐
                if (dropoutTicks > 0) {
                    dropoutTicks--;
                    effectiveTarget = 0.05F;
                    targetPitch = Math.max(0.46F, targetPitch - 0.10F);
                } else if (d >= 0.35F && audioTick % 18 == 0 && this.random.nextFloat() < d * 0.38F) {
                    dropoutTicks = 3 + this.random.nextInt(6);
                }
            }
            if (this.volume < effectiveTarget) {
                this.volume = Math.min(effectiveTarget, this.volume + (dropoutTicks > 0 ? 0.25F : step));
            } else if (this.volume > effectiveTarget) {
                this.volume = Math.max(effectiveTarget, this.volume - (dropoutTicks > 0 ? 0.35F : step));
            }
            this.pitch = Mth.lerp(0.15F, this.pitch, targetPitch);
            if (fadingOut && this.volume <= 0.005F) {
                this.stop();
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) {
            return;
        }
        float alpha = Mth.lerp(event.getPartialTick(), prevAlpha, activeAlpha);
        if (alpha <= 0.01F || !isInDreamAbyss() || event.getCamera().getFluidInCamera() != FogType.NONE) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();
        float time = clientTick + event.getPartialTick();

        // 1.20.1 has no per-RenderType fog shard. Scope the override to these four draws.
        float fogStart = RenderSystem.getShaderFogStart();
        float fogEnd = RenderSystem.getShaderFogEnd();
        pose.pushPose();
        try {
            RenderSystem.setShaderFogStart(512.0F);
            RenderSystem.setShaderFogEnd(1024.0F);
            renderDreamSkyDome(pose, buffers, alpha);
            renderDreamAurora(pose, buffers, time, alpha);
            renderHollowTwinMoon(pose, buffers, time, alpha);
            // 在 AFTER_SKY 内立刻落盘，确保后续浮岛、树木、孤门自然遮挡天穹与苍月
            buffers.endBatch(DreamSkyRenderType.SKY_DOME);
            buffers.endBatch(DreamSkyRenderType.SKY_AURORA);
            buffers.endBatch(DreamSkyRenderType.skyMoonTranslucent(MOON_TEX));
            buffers.endBatch(DreamSkyRenderType.skyMoonGlow(CORONA_TEX));
        } finally {
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
            pose.popPose();
        }
    }

    private static void renderDreamSkyDome(PoseStack pose, MultiBufferSource buffers, float alpha) {
        VertexConsumer vc = buffers.getBuffer(DreamSkyRenderType.SKY_DOME);
        Matrix4f mat = pose.last().pose();
        final float radius = 48.0F;
        final int stacks = 18;
        final int slices = 36;

        for (int s = 0; s < stacks; s++) {
            float phi0 = (float) (-Math.PI * 0.5 + s * Math.PI / stacks);
            float phi1 = (float) (-Math.PI * 0.5 + (s + 1) * Math.PI / stacks);
            float sin0 = Mth.sin(phi0);
            float cos0 = Mth.cos(phi0);
            float sin1 = Mth.sin(phi1);
            float cos1 = Mth.cos(phi1);
            for (int i = 0; i < slices; i++) {
                float th0 = (float) (i * 2.0 * Math.PI / slices);
                float th1 = (float) ((i + 1) * 2.0 * Math.PI / slices);
                emitDreamSkyVertex(vc, mat, radius, cos0 * Mth.cos(th0), sin0, cos0 * Mth.sin(th0), alpha);
                emitDreamSkyVertex(vc, mat, radius, cos0 * Mth.cos(th1), sin0, cos0 * Mth.sin(th1), alpha);
                emitDreamSkyVertex(vc, mat, radius, cos1 * Mth.cos(th1), sin1, cos1 * Mth.sin(th1), alpha);
                emitDreamSkyVertex(vc, mat, radius, cos1 * Mth.cos(th0), sin1, cos1 * Mth.sin(th0), alpha);
            }
        }
    }

    private static void emitDreamSkyVertex(VertexConsumer vc, Matrix4f mat, float radius,
                                           float nx, float ny, float nz, float alpha) {
        // 方案 A：永暮薰衣草雾梦（地平线 #8A7EA8 与 onComputeFogColor 严格一致）
        float r;
        float g;
        float b;
        if (ny < 0.0F) {
            float below = Mth.clamp(-ny, 0.0F, 1.0F);
            r = Mth.lerp(below, 0.541F, 0.212F);
            g = Mth.lerp(below, 0.494F, 0.220F);
            b = Mth.lerp(below, 0.659F, 0.345F);
        } else if (ny < 0.12F) {
            float k = ny / 0.12F;
            r = Mth.lerp(k, 0.541F, 0.596F);
            g = Mth.lerp(k, 0.494F, 0.533F);
            b = Mth.lerp(k, 0.659F, 0.706F);
        } else if (ny < 0.42F) {
            float k = (ny - 0.12F) / 0.30F;
            r = Mth.lerp(k, 0.596F, 0.345F);
            g = Mth.lerp(k, 0.533F, 0.322F);
            b = Mth.lerp(k, 0.706F, 0.549F);
        } else {
            float k = Mth.clamp((ny - 0.42F) / 0.58F, 0.0F, 1.0F);
            r = Mth.lerp(k, 0.345F, 0.157F);
            g = Mth.lerp(k, 0.322F, 0.141F);
            b = Mth.lerp(k, 0.549F, 0.322F);
        }
        int a = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        vc.vertex(mat, nx * radius, ny * radius, nz * radius)
                .color(Mth.clamp((int) (r * 255.0F), 0, 255),
                        Mth.clamp((int) (g * 255.0F), 0, 255),
                        Mth.clamp((int) (b * 255.0F), 0, 255), a)
                .endVertex();
    }

    private static void renderDreamAurora(PoseStack pose, MultiBufferSource buffers, float time, float alpha) {
        VertexConsumer vc = buffers.getBuffer(DreamSkyRenderType.SKY_AURORA);
        Matrix4f mat = pose.last().pose();
        // 梦核粉紫薄纱 + 月银淡蓝双边归零极光带，低仰角平视抬头即可见柔和流光
        renderAuroraBand(vc, mat, 45.5F, 0.16F, 0.48F, time * 0.004F,
                0.847F, 0.620F, 0.910F, 0.180F * alpha, time);
        renderAuroraBand(vc, mat, 45.0F, 0.32F, 0.66F, -time * 0.0032F + 1.8F,
                0.659F, 0.784F, 0.965F, 0.150F * alpha, time + 22.0F);
        renderDreamStars(vc, mat, 44.5F, alpha, time);
    }

    private static void renderAuroraBand(VertexConsumer vc, Matrix4f mat, float radius,
                                         float phiLow, float phiHigh, float rotOffset,
                                         float r, float g, float b, float maxAlpha, float time) {
        if (maxAlpha <= 0.004F) {
            return;
        }
        final int segs = 36;
        float phiMid = (phiLow + phiHigh) * 0.5F;
        int ri = Mth.clamp((int) (r * 255.0F), 0, 255);
        int gi = Mth.clamp((int) (g * 255.0F), 0, 255);
        int bi = Mth.clamp((int) (b * 255.0F), 0, 255);
        for (int s = 0; s < segs; s++) {
            float a0 = (float) (s * 2.0 * Math.PI / segs) + rotOffset;
            float a1 = (float) ((s + 1) * 2.0 * Math.PI / segs) + rotOffset;
            float w0 = 0.52F + 0.48F * Mth.sin(a0 * 3.0F + time * 0.018F);
            float w1 = 0.52F + 0.48F * Mth.sin(a1 * 3.0F + time * 0.018F);
            int am0 = Mth.clamp((int) (maxAlpha * w0 * 255.0F), 0, 255);
            int am1 = Mth.clamp((int) (maxAlpha * w1 * 255.0F), 0, 255);

            float tilt0 = 0.055F * Mth.sin(a0 * 2.0F - rotOffset);
            float tilt1 = 0.055F * Mth.sin(a1 * 2.0F - rotOffset);
            float pL0 = phiLow + tilt0;
            float pL1 = phiLow + tilt1;
            float pM0 = phiMid + tilt0;
            float pM1 = phiMid + tilt1;
            float pH0 = phiHigh + tilt0;
            float pH1 = phiHigh + tilt1;

            // 下半带：下缘 alpha=0 -> 中腰峰值
            emitAuroraVert(vc, mat, radius, pL0, a0, ri, gi, bi, 0);
            emitAuroraVert(vc, mat, radius, pL1, a1, ri, gi, bi, 0);
            emitAuroraVert(vc, mat, radius, pM1, a1, ri, gi, bi, am1);
            emitAuroraVert(vc, mat, radius, pM0, a0, ri, gi, bi, am0);

            // 上半带：中腰峰值 -> 上缘 alpha=0
            emitAuroraVert(vc, mat, radius, pM0, a0, ri, gi, bi, am0);
            emitAuroraVert(vc, mat, radius, pM1, a1, ri, gi, bi, am1);
            emitAuroraVert(vc, mat, radius, pH1, a1, ri, gi, bi, 0);
            emitAuroraVert(vc, mat, radius, pH0, a0, ri, gi, bi, 0);
        }
    }

    private static void emitAuroraVert(VertexConsumer vc, Matrix4f mat, float radius, float phi, float theta,
                                       int r, int g, int b, int a) {
        float cp = Mth.cos(phi);
        vc.vertex(mat, cp * Mth.cos(theta) * radius, Mth.sin(phi) * radius, cp * Mth.sin(theta) * radius)
                .color(r, g, b, a)
                .endVertex();
    }

    private static void renderDreamStars(VertexConsumer vc, Matrix4f mat, float radius, float alpha, float time) {
        final int starCount = 64;
        for (int i = 0; i < starCount; i++) {
            float seed = i * 1.6180339F;
            float theta = (float) ((seed * 2.399963F) % (Math.PI * 2.0));
            float phi = 0.14F + 1.15F * ((i * 0.7548776F) % 1.0F);
            float cp = Mth.cos(phi);
            float sx = cp * Mth.cos(theta) * radius;
            float sy = Mth.sin(phi) * radius;
            float sz = cp * Mth.sin(theta) * radius;
            float twinkle = 0.55F + 0.45F * Mth.sin(time * 0.045F + seed * 7.1F);
            int sa = Mth.clamp((int) (alpha * twinkle * (i % 3 == 0 ? 195.0F : 135.0F)), 0, 255);
            // 暖珍珠白与淡薰衣草星尘
            boolean warm = (i % 2 == 0);
            int r = warm ? 255 : 226;
            int g = warm ? 246 : 206;
            int b = 255;
            float half = (i % 5 == 0) ? 0.36F : 0.24F;
            // 简洁面向原点的十字小星片
            float tx = -Mth.sin(theta) * half;
            float tz = Mth.cos(theta) * half;
            float ux = -Mth.sin(phi) * Mth.cos(theta) * half;
            float uy = Mth.cos(phi) * half;
            float uz = -Mth.sin(phi) * Mth.sin(theta) * half;
            vc.vertex(mat, sx - tx - ux, sy - uy, sz - tz - uz).color(r, g, b, sa).endVertex();
            vc.vertex(mat, sx + tx - ux, sy - uy, sz + tz - uz).color(r, g, b, sa).endVertex();
            vc.vertex(mat, sx + tx + ux, sy + uy, sz + tz + uz).color(r, g, b, sa).endVertex();
            vc.vertex(mat, sx - tx + ux, sy + uy, sz - tz + uz).color(r, g, b, sa).endVertex();
        }
    }

    private static void renderHollowTwinMoon(PoseStack pose, MultiBufferSource buffers, float time, float alpha) {
        pose.pushPose();
        // 永恒静止于偏南天仰角 28°，平视略抬头即可清晰看见双环空心苍月
        pose.mulPose(Axis.YP.rotationDegrees(25.0F));
        pose.mulPose(Axis.XP.rotationDegrees(-28.0F));

        float pulse = 0.90F + 0.10F * Mth.sin(time * 0.032F);
        float moonDist = 42.0F;
        float moonSize = 9.2F;
        float coronaSize = 15.5F * (0.96F + 0.06F * Mth.sin(time * 0.025F));

        int mA = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        int cA = Mth.clamp((int) (alpha * 185.0F * pulse), 0, 255);

        pose.pushPose();
        pose.translate(0.0F, 0.0F, moonDist + 0.6F);
        pose.mulPose(Axis.ZP.rotation(time * 0.006F));
        VertexConsumer coronaVc = buffers.getBuffer(DreamSkyRenderType.skyMoonGlow(CORONA_TEX));
        drawTexturedQuad(coronaVc, pose.last().pose(), coronaSize, 0.0F, 242, 224, 255, cA);
        pose.popPose();

        VertexConsumer moonVc = buffers.getBuffer(DreamSkyRenderType.skyMoonTranslucent(MOON_TEX));
        drawTexturedQuad(moonVc, pose.last().pose(), moonSize, moonDist, 255, 248, 255, mA);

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
        // 水下/熔岩等液体内交回群系原生深青水雾，避免亮紫空气雾造成硬切割断层
        if (event.getCamera().getFluidInCamera() != FogType.NONE) {
            return;
        }
        float t = activeAlpha;
        // 方案 A：温柔乳雾薰衣草（#8A7EA8，与天穹地平线完全一致）
        event.setRed(Mth.lerp(t, event.getRed(), 0.541F));
        event.setGreen(Mth.lerp(t, event.getGreen(), 0.494F));
        event.setBlue(Mth.lerp(t, event.getBlue(), 0.659F));
    }

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        if (!isInDreamAbyss() || activeAlpha <= 0.01F) {
            return;
        }
        if (event.getCamera().getFluidInCamera() != FogType.NONE
                || event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) {
            return;
        }
        float far = event.getFarPlaneDistance();
        float targetStart = Math.min(far * 0.28F, 52.0F);
        float targetEnd = Math.min(far * 0.94F, 195.0F);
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
