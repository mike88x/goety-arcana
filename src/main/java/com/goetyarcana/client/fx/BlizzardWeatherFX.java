package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.event.FrostEliteVisuals;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 寒冷群系限定独立「暴风雪（Blizzard）」气象渲染与风雪音效控制器（纯原生，零 Mixin）。
 * <ul>
 *   <li>仅当服务端暴风雪窗口开启（或存活凛冬霜巫锁天）且玩家处于寒冷群系时平滑渐入生效；</li>
 *   <li>玩家走出寒冷群系或下到极深封闭地下时平滑退散，不连累非寒带天气；</li>
 *   <li>方案 A 完整气象：阴沉暴雪云穹遮蔽晴日夕阳 + 近远浓冷灰雾降低能见度 + 3 层 45° 斜卷雪幕柱 + 狂风丝带 + 循环风啸。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BlizzardWeatherFX {

    private static final ResourceLocation WHITE_TEX =
            new ResourceLocation("minecraft", "textures/misc/white.png");
    private static final ResourceLocation BLIZZARD_SNOW_TEX =
            new ResourceLocation("goetyarcana", "textures/environment/blizzard_snow.png");
    private static final ResourceLocation WIND_LOOP_ID =
            new ResourceLocation("goetyarcana", "frost.blizzard_wind_loop");

    private static boolean serverBlizzardActive = false;
    private static float serverIntensity = 0.0F;
    private static boolean serverBossLocked = false;

    private static float blizzardAlpha = 0.0F;
    private static float prevAlpha = 0.0F;
    private static float domainBoost = 0.0F;
    private static int domainBoostHoldTicks = 0;
    private static long clientAge = 0L;
    private static int windSoundCooldown = 0;

    static {
        FrostEliteVisuals.bindBlizzardSink((active, intensity, bossLocked) -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                serverBlizzardActive = active || bossLocked;
                serverIntensity = Mth.clamp(bossLocked ? Math.max(intensity, 1.0F) : intensity, 0.0F, 1.0F);
                serverBossLocked = bossLocked;
            });
        });
    }

    private BlizzardWeatherFX() {
    }

    /** 供「永冬寒域」等局域结界触发本地暴风雪冷雾与斜风雪幕联动。 */
    public static void pulseLocalDomainBlizzard(float intensity) {
        domainBoost = Math.max(domainBoost, Mth.clamp(intensity, 0.0F, 1.0F));
        domainBoostHoldTicks = 4;
    }

    public static float getBlizzardAlpha() {
        return blizzardAlpha;
    }

    public static boolean isBossLocked() {
        return serverBossLocked;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null) {
            serverBlizzardActive = false;
            serverIntensity = 0.0F;
            serverBossLocked = false;
            blizzardAlpha = 0.0F;
            prevAlpha = 0.0F;
            domainBoost = 0.0F;
            domainBoostHoldTicks = 0;
            windSoundCooldown = 0;
            return;
        }
        if (mc.isPaused()) {
            return;
        }

        clientAge++;
        prevAlpha = blizzardAlpha;

        if (domainBoostHoldTicks > 0) {
            domainBoostHoldTicks--;
            if (domainBoostHoldTicks <= 0) {
                domainBoost = 0.0F;
            }
        }

        boolean inColdBiome = isColdBiomeAt(level, player.blockPosition());
        boolean effectiveActive = (serverBlizzardActive && inColdBiome) || (serverBossLocked && inColdBiome);
        float biomeTarget = effectiveActive ? Math.max(0.72F, serverIntensity) : 0.0F;

        // 稍微抑制极深地下未见天的群系风雪压迫
        if (effectiveActive && !level.canSeeSky(player.blockPosition()) && player.getY() < level.getSeaLevel() - 10) {
            biomeTarget *= 0.25F;
        }

        float target = Math.max(biomeTarget, domainBoost);

        float step = 1.0F / 30.0F;
        if (blizzardAlpha < target) {
            blizzardAlpha = Math.min(target, blizzardAlpha + step);
        } else if (blizzardAlpha > target) {
            blizzardAlpha = Math.max(target, blizzardAlpha - step);
        }

        if (windSoundCooldown > 0) {
            windSoundCooldown--;
        }
        if (blizzardAlpha > 0.18F && windSoundCooldown <= 0) {
            windSoundCooldown = 92; // ~4.6s 与 5.0s 循环音频平滑衔接
            SoundEvent windSound = BuiltInRegistries.SOUND_EVENT.getOptional(WIND_LOOP_ID)
                    .orElse(SoundEvents.ELYTRA_FLYING);
            float vol = Mth.clamp(0.18F + blizzardAlpha * 0.28F, 0.10F, 0.48F);
            level.playLocalSound(player.getX(), player.getY() + 1.5D, player.getZ(),
                    windSound, SoundSource.WEATHER, vol, 0.94F + level.random.nextFloat() * 0.12F, false);
        }
    }

    private static boolean isColdBiomeAt(ClientLevel level, BlockPos pos) {
        Biome biome = level.getBiome(pos).value();
        return biome.coldEnoughToSnow(pos)
                || biome.getPrecipitationAt(pos) == Biome.Precipitation.SNOW
                || biome.getBaseTemperature() <= 0.15F;
    }

    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        float a = blizzardAlpha;
        if (a <= 0.01F) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        float sun = Mth.clamp(mc.level.getTimeOfDay((float) event.getPartialTick()), 0.0F, 1.0F);
        float dayFactor = Mth.clamp(Mth.cos(sun * Mth.TWO_PI) * 0.5F + 0.5F, 0.0F, 1.0F);
        float targetR = Mth.lerp(dayFactor, 0.09F, 0.60F);
        float targetG = Mth.lerp(dayFactor, 0.16F, 0.72F);
        float targetB = Mth.lerp(dayFactor, 0.28F, 0.84F);

        float blend = Mth.clamp(a * 0.90F, 0.0F, 0.92F);
        event.setRed(Mth.lerp(blend, event.getRed(), targetR));
        event.setGreen(Mth.lerp(blend, event.getGreen(), targetG));
        event.setBlue(Mth.lerp(blend, event.getBlue(), targetB));
    }

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        float a = blizzardAlpha;
        if (a <= 0.02F) {
            return;
        }
        float nearDist = Mth.lerp(a, event.getNearPlaneDistance(), serverBossLocked ? 1.5F : 2.5F);
        float farTarget = serverBossLocked ? 18.0F : (domainBoost > 0.25F ? 22.0F : 24.0F);
        float farDist = Math.min(event.getFarPlaneDistance(), Mth.lerp(a, event.getFarPlaneDistance(), farTarget));
        if (farDist < event.getFarPlaneDistance()) {
            event.setNearPlaneDistance(nearDist);
            event.setFarPlaneDistance(farDist);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        RenderLevelStageEvent.Stage stage = event.getStage();
        if (stage != RenderLevelStageEvent.Stage.AFTER_SKY
                && stage != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        float pt = event.getPartialTick();
        float alpha = Mth.lerp(pt, prevAlpha, blizzardAlpha);
        if (alpha <= 0.02F) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) {
            return;
        }

        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float time = clientAge + pt;

        // 1. AFTER_SKY：阴沉暴雪云穹（双面遮蔽晴空太阳与月亮）
        if (stage == RenderLevelStageEvent.Stage.AFTER_SKY) {
            float sun = Mth.clamp(level.getTimeOfDay(pt), 0.0F, 1.0F);
            float dayFactor = Mth.clamp(Mth.cos(sun * Mth.TWO_PI) * 0.5F + 0.5F, 0.0F, 1.0F);
            int skyR = (int) (Mth.lerp(dayFactor, 18.0F, 134.0F));
            int skyG = (int) (Mth.lerp(dayFactor, 34.0F, 164.0F));
            int skyB = (int) (Mth.lerp(dayFactor, 60.0F, 200.0F));
            int topAlpha = (int) Mth.clamp(alpha * 248.0F, 0.0F, 250.0F);
            int midAlpha = (int) (topAlpha * 0.93F);

            RenderType skyType = RenderType.entityTranslucentEmissive(WHITE_TEX);
            VertexConsumer skyVc = buffers.getBuffer(skyType);
            pose.pushPose();
            renderOvercastSkyDome(pose, skyVc, 36.0F, skyR, skyG, skyB, topAlpha, midAlpha);
            pose.popPose();
            buffers.endBatch(skyType);
            return;
        }

        // 2. AFTER_PARTICLES：多层 3D 45° 斜卷像素雪幕柱 + 高速风雪丝带
        RenderType snowType = RenderType.entityTranslucentEmissive(BLIZZARD_SNOW_TEX);
        VertexConsumer snowVc = buffers.getBuffer(snowType);
        pose.pushPose();
        renderSnowCurtainLayer(pose, snowVc, 4.6F, 10.0F, 2.6F, 1.5F, time * 0.055F, time * 0.018F,
                (int) (alpha * 160.0F), 2.5F, 2.0F);
        renderSnowCurtainLayer(pose, snowVc, 8.4F, 14.0F, 4.2F, 2.4F, time * 0.042F + 0.35F, time * 0.013F,
                (int) (alpha * 190.0F), 4.0F, 2.5F);
        renderSnowCurtainLayer(pose, snowVc, 13.2F, 18.0F, 5.5F, 3.2F, time * 0.030F + 0.70F, time * 0.009F,
                (int) (alpha * 155.0F), 6.0F, 3.0F);
        pose.popPose();
        buffers.endBatch(snowType);

        // 3. 狂风斜掠细丝带（距摄像机 < 4.4 格严格剔除，绝不糊脸）
        RenderType streakType = RenderType.entityTranslucentEmissive(WHITE_TEX);
        VertexConsumer vc = buffers.getBuffer(streakType);
        pose.pushPose();
        int totalStreaks = (int) (48 * alpha);
        for (int i = 0; i < totalStreaks; i++) {
            float seedA = hash(i * 17 + 3);
            float seedB = hash(i * 31 + 11);
            float seedC = hash(i * 47 + 19);

            double radius = 4.6D + seedA * 14.5D;
            double ang = seedB * Math.PI * 2.0D;
            float cycle = (time * (0.055F + seedC * 0.045F) + seedA * 10.0F) % 1.0F;
            double sx = player.getX() + Math.cos(ang) * radius - (cycle - 0.5D) * 16.0D;
            double sz = player.getZ() + Math.sin(ang) * radius - (cycle - 0.5D) * 9.5D;
            double sy = player.getY() + 11.5D - cycle * 18.5D + (seedC - 0.5D) * 4.0D;

            double dxCam = sx - cam.x;
            double dyCam = sy - cam.y;
            double dzCam = sz - cam.z;
            if (dxCam * dxCam + dyCam * dyCam + dzCam * dzCam < 19.36D) {
                continue;
            }

            float len = 0.95F + seedB * 1.15F;
            float thick = 0.028F + seedA * 0.022F;
            float a = Mth.clamp((1.0F - Math.abs(cycle - 0.5F) * 2.0F) * alpha * 0.48F, 0.0F, 0.52F);
            int r = seedC > 0.5F ? 228 : 185;
            int g = seedC > 0.5F ? 248 : 232;
            int b = 255;

            drawStreak(pose, vc,
                    (float) dxCam, (float) dyCam, (float) dzCam,
                    (float) (dxCam + len * 0.88F), (float) (dyCam - len * 0.62F), (float) (dzCam + len * 0.48F),
                    thick, r, g, b, (int) (a * 255.0F));
        }
        pose.popPose();
        buffers.endBatch(streakType);
    }

    private static void renderOvercastSkyDome(PoseStack pose, VertexConsumer vc, float radius,
                                              int r, int g, int b, int topA, int midA) {
        if (topA <= 2) {
            return;
        }
        PoseStack.Pose last = pose.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;
        int segs = 16;

        float yTop = radius * 0.78F;
        float rMid = radius * 0.72F;
        float yMid = radius * 0.38F;
        float yBot = -radius * 0.16F;

        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs;
            float a1 = (i + 1) * Mth.TWO_PI / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

            // 上半穹顶正反双面绘制，彻底封死太阳与月亮
            vc.vertex(m4, 0.0F, yTop, 0.0F).color(r, g, b, topA).uv(0.5F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, c1 * rMid, yMid, s1 * rMid).color(r, g, b, midA).uv(1.0F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, c0 * rMid, yMid, s0 * rMid).color(r, g, b, midA).uv(0.0F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, 0.0F, yTop, 0.0F).color(r, g, b, topA).uv(0.5F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();

            vc.vertex(m4, 0.0F, yTop, 0.0F).color(r, g, b, topA).uv(0.5F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, c0 * rMid, yMid, s0 * rMid).color(r, g, b, midA).uv(0.0F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, c1 * rMid, yMid, s1 * rMid).color(r, g, b, midA).uv(1.0F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, 0.0F, yTop, 0.0F).color(r, g, b, topA).uv(0.5F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();

            // 下半裙边正反双面绘制（自然渐隐衔接冷雾）
            vc.vertex(m4, c0 * rMid, yMid, s0 * rMid).color(r, g, b, midA).uv(0.0F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, c1 * rMid, yMid, s1 * rMid).color(r, g, b, midA).uv(1.0F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, c1 * radius, yBot, s1 * radius).color(r, g, b, 0).uv(1.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, c0 * radius, yBot, s0 * radius).color(r, g, b, 0).uv(0.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();

            vc.vertex(m4, c1 * rMid, yMid, s1 * rMid).color(r, g, b, midA).uv(1.0F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, c0 * rMid, yMid, s0 * rMid).color(r, g, b, midA).uv(0.0F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, c0 * radius, yBot, s0 * radius).color(r, g, b, 0).uv(0.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, c1 * radius, yBot, s1 * radius).color(r, g, b, 0).uv(1.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
        }
    }

    private static void renderSnowCurtainLayer(PoseStack pose, VertexConsumer vc,
                                               float radius, float halfHeight,
                                               float slantX, float slantZ,
                                               float vScroll, float uScroll,
                                               int alpha, float uTile, float vTile) {
        if (alpha <= 2) {
            return;
        }
        PoseStack.Pose last = pose.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;
        int segs = 12;
        int edgeAlpha = (int) (alpha * 0.25F);

        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs;
            float a1 = (i + 1) * Mth.TWO_PI / segs;
            float x0 = Mth.cos(a0) * radius;
            float z0 = Mth.sin(a0) * radius;
            float x1 = Mth.cos(a1) * radius;
            float z1 = Mth.sin(a1) * radius;

            float u0 = (i / (float) segs) * uTile + uScroll;
            float u1 = ((i + 1) / (float) segs) * uTile + uScroll;
            float vTop = -vScroll;
            float vBot = vTile - vScroll;

            // 正反双面绕序绘制，杜绝圆柱内壁被背面剔除
            vc.vertex(m4, x0 + slantX, halfHeight, z0 + slantZ).color(220, 245, 255, edgeAlpha).uv(u0, vTop).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, -Mth.cos(a0), 0, -Mth.sin(a0)).endVertex();
            vc.vertex(m4, x1 + slantX, halfHeight, z1 + slantZ).color(220, 245, 255, edgeAlpha).uv(u1, vTop).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, -Mth.cos(a1), 0, -Mth.sin(a1)).endVertex();
            vc.vertex(m4, x1 - slantX, -halfHeight, z1 - slantZ).color(210, 240, 255, alpha).uv(u1, vBot).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, -Mth.cos(a1), 0, -Mth.sin(a1)).endVertex();
            vc.vertex(m4, x0 - slantX, -halfHeight, z0 - slantZ).color(210, 240, 255, alpha).uv(u0, vBot).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, -Mth.cos(a0), 0, -Mth.sin(a0)).endVertex();

            vc.vertex(m4, x1 + slantX, halfHeight, z1 + slantZ).color(220, 245, 255, edgeAlpha).uv(u1, vTop).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, Mth.cos(a1), 0, Mth.sin(a1)).endVertex();
            vc.vertex(m4, x0 + slantX, halfHeight, z0 + slantZ).color(220, 245, 255, edgeAlpha).uv(u0, vTop).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, Mth.cos(a0), 0, Mth.sin(a0)).endVertex();
            vc.vertex(m4, x0 - slantX, -halfHeight, z0 - slantZ).color(210, 240, 255, alpha).uv(u0, vBot).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, Mth.cos(a0), 0, Mth.sin(a0)).endVertex();
            vc.vertex(m4, x1 - slantX, -halfHeight, z1 - slantZ).color(210, 240, 255, alpha).uv(u1, vBot).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, Mth.cos(a1), 0, Mth.sin(a1)).endVertex();
        }
    }

    private static void drawStreak(PoseStack pose, VertexConsumer vc,
                                   float x0, float y0, float z0,
                                   float x1, float y1, float z1,
                                   float w, int r, int g, int b, int a) {
        PoseStack.Pose last = pose.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;

        float ox = w;
        float oz = -w * 0.6F;
        vc.vertex(m4, x0 - ox, y0, z0 - oz).color(r, g, b, a).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
        vc.vertex(m4, x0 + ox, y0, z0 + oz).color(r, g, b, a).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
        vc.vertex(m4, x1 + ox, y1, z1 + oz).color(r, g, b, a / 2).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
        vc.vertex(m4, x1 - ox, y1, z1 - oz).color(r, g, b, a / 2).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
    }

    private static float hash(int n) {
        int x = (n ^ 61) ^ (n >> 16);
        x = x + (x << 3);
        x = x ^ (x >> 4);
        x = x * 0x27d4eb2d;
        x = x ^ (x >> 15);
        return (x & 0xFFFF) / 65535.0F;
    }
}
