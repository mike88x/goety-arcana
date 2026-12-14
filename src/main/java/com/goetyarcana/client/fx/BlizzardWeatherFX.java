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
 * 寒冷群系限定「暴风雪（Blizzard）」客户端环境渲染与风雪音效控制器（纯原生，零 Mixin）。
 * <ul>
 *   <li>仅当服务端暴风雪窗口开启（或存活凛冬霜巫锁天）且玩家处于寒冷群系时渐入生效；</li>
 *   <li>玩家走出寒冷群系或下到极深封闭地下时平滑退散，绝不生硬闪烁；</li>
 *   <li>3 层景深斜向风雪丝带 + 冷灰冰蓝雾效 + 循环呼啸风声。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BlizzardWeatherFX {

    private static final ResourceLocation WHITE_TEX =
            new ResourceLocation("minecraft", "textures/misc/white.png");
    private static final ResourceLocation WIND_LOOP_ID =
            new ResourceLocation("goetyarcana", "frost.blizzard_wind_loop");

    private static boolean serverBlizzardActive = false;
    private static float serverIntensity = 0.0F;
    private static boolean serverBossLocked = false;

    private static float blizzardAlpha = 0.0F;
    private static float prevAlpha = 0.0F;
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
            windSoundCooldown = 0;
            return;
        }
        if (mc.isPaused()) {
            return;
        }

        clientAge++;
        prevAlpha = blizzardAlpha;

        boolean inColdBiome = isColdBiomeAt(level, player.blockPosition());
        boolean effectiveActive = (serverBlizzardActive && inColdBiome) || (serverBossLocked && inColdBiome);
        float target = effectiveActive ? Math.max(0.65F, serverIntensity) : 0.0F;

        // 稍微抑制极深地下未见天的风雪压迫
        if (effectiveActive && !level.canSeeSky(player.blockPosition()) && player.getY() < level.getSeaLevel() - 10) {
            target *= 0.25F;
        }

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
            float vol = Mth.clamp(0.16F + blizzardAlpha * 0.26F, 0.08F, 0.45F);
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
        float targetR = Mth.lerp(dayFactor, 0.14F, 0.68F);
        float targetG = Mth.lerp(dayFactor, 0.24F, 0.83F);
        float targetB = Mth.lerp(dayFactor, 0.39F, 0.95F);

        float blend = Mth.clamp(a * 0.72F, 0.0F, 0.78F);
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
        float nearDist = Mth.lerp(a, event.getNearPlaneDistance(), 6.0F);
        float farTarget = serverBossLocked ? 44.0F : 56.0F;
        float farDist = Math.min(event.getFarPlaneDistance(), Mth.lerp(a, event.getFarPlaneDistance(), farTarget));
        if (farDist < event.getFarPlaneDistance()) {
            event.setNearPlaneDistance(nearDist);
            event.setFarPlaneDistance(farDist);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        float pt = event.getPartialTick();
        float alpha = Mth.lerp(pt, prevAlpha, blizzardAlpha);
        if (alpha <= 0.02F) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }

        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
        float time = clientAge + pt;

        pose.pushPose();
        // 绕玩家渲染 3 层斜向飞掠风雪丝带与雪片（近距 < 2.2 格剔除防糊屏）
        int totalStreaks = (int) (72 * alpha);
        for (int i = 0; i < totalStreaks; i++) {
            float seedA = hash(i * 17 + 3);
            float seedB = hash(i * 31 + 11);
            float seedC = hash(i * 47 + 19);

            double radius = 2.4D + seedA * 15.5D;
            double ang = seedB * Math.PI * 2.0D;
            // 统一西南向东北斜风漂移
            float cycle = (time * (0.045F + seedC * 0.04F) + seedA * 10.0F) % 1.0F;
            double sx = player.getX() + Math.cos(ang) * radius - (cycle - 0.5D) * 14.0D;
            double sz = player.getZ() + Math.sin(ang) * radius - (cycle - 0.5D) * 8.0D;
            double sy = player.getY() + 11.0D - cycle * 18.0D + (seedC - 0.5D) * 4.0D;

            double dxCam = sx - cam.x;
            double dyCam = sy - cam.y;
            double dzCam = sz - cam.z;
            if (dxCam * dxCam + dyCam * dyCam + dzCam * dzCam < 4.5D) {
                continue;
            }

            float len = 0.85F + seedB * 0.95F;
            float thick = 0.032F + seedA * 0.024F;
            float a = Mth.clamp((1.0F - Math.abs(cycle - 0.5F) * 2.0F) * alpha * 0.52F, 0.0F, 0.55F);
            int r = seedC > 0.5F ? 225 : 185;
            int g = seedC > 0.5F ? 248 : 230;
            int b = 255;

            drawStreak(pose, vc,
                    (float) dxCam, (float) dyCam, (float) dzCam,
                    (float) (dxCam + len * 0.85F), (float) (dyCam - len * 0.55F), (float) (dzCam + len * 0.45F),
                    thick, r, g, b, (int) (a * 255.0F));
        }
        pose.popPose();
        buffers.endBatch(RenderType.entityTranslucent(WHITE_TEX));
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
