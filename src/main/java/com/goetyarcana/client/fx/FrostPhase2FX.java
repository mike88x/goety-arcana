package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.event.FrostPhase2Visuals;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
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
 * 寒冷体系 Phase 2 纯原生 3D 特效控制器（零 Mixin）。
 * <ul>
 *   <li><b>永冬寒域（Permafrost Domain）</b>：非寒冰群系也能展开的临时暴风雪结界（双层旋转六角霜纹法阵 +
 *   极光边缘壁幕 + 内部局域斜风雪丝带 + 阵心悬浮菱形极冰信标）；</li>
 *   <li><b>霜陨聚晶 / 碎冰附魔 / 霜心护膜 / 霜刃</b>：多棱爆裂碎晶、冻气扩张环与风雪星屑。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class FrostPhase2FX {

    private static final ResourceLocation WHITE_TEX =
            new ResourceLocation("minecraft", "textures/misc/white.png");

    private static final class PermafrostDomainFx {
        final int domainId;
        final double x, y, z;
        final float radius;
        final int duration;
        int age = 0;

        PermafrostDomainFx(int domainId, double x, double y, double z, float radius, int duration) {
            this.domainId = domainId;
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = Math.max(4.0F, radius);
            this.duration = Math.max(40, duration);
        }
    }

    private static final class BurstRing {
        final double x, y, z;
        final float maxRadius;
        final int duration;
        final int r, g, b;
        int age = 0;

        BurstRing(double x, double y, double z, float maxRadius, int duration, int r, int g, int b) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.maxRadius = maxRadius;
            this.duration = Math.max(1, duration);
            this.r = r;
            this.g = g;
            this.b = b;
        }
    }

    private static final class CrystalShard {
        double x, y, z, vx, vy, vz;
        float size, rot, rotSpd;
        int age = 0;
        final int maxAge;

        CrystalShard(double x, double y, double z, double vx, double vy, double vz, float size, int maxAge) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.size = size;
            this.maxAge = maxAge;
            this.rot = (float) ((x * 9.0 + z * 5.0) % 6.28);
            this.rotSpd = 0.24F;
        }
    }

    private static final Map<Integer, PermafrostDomainFx> DOMAINS = new ConcurrentHashMap<>();
    private static final List<BurstRing> RINGS = new ArrayList<>();
    private static final List<CrystalShard> SHARDS = new ArrayList<>();
    private static long clientAge = 0L;
    private static int domainLoopCooldown = 0;

    static {
        FrostPhase2Visuals.bindSinks(
                (x, y, z, empowered) -> Minecraft.getInstance().execute(() -> {
                    synchronized (RINGS) {
                        RINGS.add(new BurstRing(x, y + 0.08D, z, empowered ? 5.0F : 3.6F, 24, 110, 232, 255));
                    }
                    playSound(x, y, z, "frost.rimefall_cast", SoundEvents.SNOW_BREAK, 1.0F, empowered ? 0.92F : 1.08F);
                    spawnSnow(x, y + 0.5D, z, empowered ? 28 : 16, 0.22D);
                }),
                (x, y, z, radius) -> Minecraft.getInstance().execute(() -> {
                    synchronized (RINGS) {
                        RINGS.add(new BurstRing(x, y + 0.25D, z, Math.max(2.2F, radius), 18, 195, 250, 255));
                    }
                    spawnShards(x, y + 0.7D, z, 28, 0.34D, 0.16F, 26);
                    playSound(x, y, z, "frost.shatter_burst", SoundEvents.GLASS_BREAK, 1.05F, 1.12F);
                    spawnSnow(x, y + 0.6D, z, 24, 0.28D);
                }),
                (domainId, x, y, z, radius, durationTicks) -> Minecraft.getInstance().execute(() -> {
                    DOMAINS.put(domainId, new PermafrostDomainFx(domainId, x, y, z, radius, durationTicks));
                    synchronized (RINGS) {
                        RINGS.add(new BurstRing(x, y + 0.15D, z, radius, 28, 92, 224, 255));
                    }
                    spawnShards(x, y + 0.6D, z, 32, 0.38D, 0.18F, 30);
                    playSound(x, y, z, "frost.permafrost_domain_open", SoundEvents.BEACON_ACTIVATE, 1.25F, 1.28F);
                    spawnSnow(x, y + 1.0D, z, 40, 0.35D);
                }),
                domainId -> Minecraft.getInstance().execute(() -> DOMAINS.remove(domainId)),
                (entityId, x, y, z, radius) -> Minecraft.getInstance().execute(() -> {
                    synchronized (RINGS) {
                        RINGS.add(new BurstRing(x, y + 0.35D, z, Math.max(2.6F, radius), 20, 155, 245, 255));
                    }
                    spawnShards(x, y + 0.9D, z, 16, 0.26D, 0.13F, 20);
                    playSound(x, y, z, "frost.everwinter_ward_break", SoundEvents.GLASS_BREAK, 0.95F, 1.32F);
                    spawnSnow(x, y + 0.9D, z, 18, 0.25D);
                }),
                (x, y, z) -> Minecraft.getInstance().execute(() -> {
                    spawnShards(x, y + 0.5D, z, 6, 0.14D, 0.08F, 14);
                    spawnSnow(x, y + 0.5D, z, 8, 0.16D);
                })
        );
    }

    private FrostPhase2FX() {
    }

    /** 供客户端查询玩家是否正处于任意活跃「永冬寒域」半径内。 */
    public static boolean isInsideAnyDomain(double px, double py, double pz) {
        for (PermafrostDomainFx d : DOMAINS.values()) {
            double dx = px - d.x;
            double dz = pz - d.z;
            if (dx * dx + dz * dz <= d.radius * d.radius && Math.abs(py - d.y) <= 8.0D) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            DOMAINS.clear();
            synchronized (RINGS) {
                RINGS.clear();
            }
            synchronized (SHARDS) {
                SHARDS.clear();
            }
            domainLoopCooldown = 0;
            return;
        }
        if (mc.isPaused()) {
            return;
        }

        clientAge++;
        Iterator<Map.Entry<Integer, PermafrostDomainFx>> dit = DOMAINS.entrySet().iterator();
        while (dit.hasNext()) {
            PermafrostDomainFx d = dit.next().getValue();
            if (++d.age >= d.duration) {
                dit.remove();
            }
        }

        if (domainLoopCooldown > 0) {
            domainLoopCooldown--;
        }
        LocalPlayer player = mc.player;
        if (player != null && !DOMAINS.isEmpty() && domainLoopCooldown <= 0
                && isInsideAnyDomain(player.getX(), player.getY(), player.getZ())) {
            domainLoopCooldown = 76;
            playSound(player.getX(), player.getY() + 1.0D, player.getZ(),
                    "frost.permafrost_domain_loop", SoundEvents.ELYTRA_FLYING, 0.25F, 1.05F);
        }

        synchronized (RINGS) {
            Iterator<BurstRing> rit = RINGS.iterator();
            while (rit.hasNext()) {
                BurstRing r = rit.next();
                if (++r.age >= r.duration) {
                    rit.remove();
                }
            }
        }

        synchronized (SHARDS) {
            Iterator<CrystalShard> sit = SHARDS.iterator();
            while (sit.hasNext()) {
                CrystalShard s = sit.next();
                s.x += s.vx;
                s.y += s.vy;
                s.z += s.vz;
                s.vx *= 0.92D;
                s.vz *= 0.92D;
                s.vy = s.vy * 0.92D - 0.011D;
                s.rot += s.rotSpd;
                if (++s.age >= s.maxAge) {
                    sit.remove();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
        float pt = event.getPartialTick();
        float time = clientAge + pt;

        pose.pushPose();
        for (PermafrostDomainFx d : DOMAINS.values()) {
            renderPermafrostDomain(pose, vc, cam, d, time, pt);
        }

        synchronized (RINGS) {
            for (BurstRing ring : RINGS) {
                float p = Mth.clamp((ring.age + pt) / ring.duration, 0.0F, 1.0F);
                renderFlatRing(pose, vc,
                        ring.x - cam.x, ring.y - cam.y, ring.z - cam.z,
                        0.4F + ring.maxRadius * p, 0.32F, 1.0F - p, ring.r, ring.g, ring.b);
            }
        }

        synchronized (SHARDS) {
            for (CrystalShard s : SHARDS) {
                float p = Mth.clamp((s.age + pt) / s.maxAge, 0.0F, 1.0F);
                int a = (int) ((1.0F - p) * 230.0F);
                pose.pushPose();
                pose.translate(s.x - cam.x, s.y - cam.y, s.z - cam.z);
                pose.mulPose(Axis.YP.rotation(s.rot + pt * s.rotSpd));
                pose.mulPose(Axis.XP.rotation(s.rot * 0.65F));
                drawDiamond(pose, vc, s.size, 155, 242, 255, a);
                pose.popPose();
            }
        }
        pose.popPose();
        buffers.endBatch(RenderType.entityTranslucent(WHITE_TEX));
    }

    private static void renderPermafrostDomain(PoseStack pose, VertexConsumer vc, Vec3 cam,
                                               PermafrostDomainFx d, float time, float pt) {
        float lifeP = Mth.clamp((d.age + pt) / d.duration, 0.0F, 1.0F);
        float appear = Mth.clamp((d.age + pt) / 14.0F, 0.0F, 1.0F);
        float vanish = lifeP > 0.88F ? Mth.clamp((1.0F - lifeP) / 0.12F, 0.0F, 1.0F) : 1.0F;
        float alpha = appear * vanish;
        if (alpha <= 0.02F) {
            return;
        }

        double rx = d.x - cam.x;
        double ry = d.y - cam.y + 0.06D;
        double rz = d.z - cam.z;
        float curR = d.radius * (0.25F + 0.75F * easeOut(appear));

        // 1. 外缘冰蓝结界环与结界极光薄幕壁
        renderFlatRing(pose, vc, rx, ry, rz, curR, 0.28F, alpha * 0.85F, 92, 224, 255);
        renderBoundaryCurtain(pose, vc, rx, ry, rz, curR, alpha * 0.32F, time);

        // 2. 双层逆旋六芒星霜纹法阵线
        renderHexagram(pose, vc, rx, ry + 0.02D, rz, curR * 0.82F, time * 0.012F, alpha * 0.65F, 185, 246, 255);
        renderHexagram(pose, vc, rx, ry + 0.03D, rz, curR * 0.50F, -time * 0.018F, alpha * 0.55F, 98, 220, 255);

        // 3. 阵心悬浮自转极冰信标
        pose.pushPose();
        pose.translate(rx, ry + 2.4D + Mth.sin(time * 0.08F) * 0.25D, rz);
        pose.mulPose(Axis.YP.rotation(time * 0.06F));
        drawDiamond(pose, vc, 0.42F * alpha, 220, 252, 255, (int) (alpha * 220.0F));
        pose.popPose();

        // 4. 结界内部局域斜掠暴雪风丝（近距 < 2.0 格跳过）
        int streaks = (int) (46 * alpha);
        for (int i = 0; i < streaks; i++) {
            float sa = hash(i * 19 + d.domainId);
            float sb = hash(i * 37 + 7);
            float sc = hash(i * 53 + 13);
            float cycle = (time * (0.048F + sc * 0.035F) + sa * 8.0F) % 1.0F;
            double rr = Math.sqrt(sa) * (curR - 0.8F);
            double ang = sb * Math.PI * 2.0D + time * 0.015D;
            double sx = rx + Math.cos(ang) * rr - (cycle - 0.5D) * 3.5D;
            double sz = rz + Math.sin(ang) * rr - (cycle - 0.5D) * 2.0D;
            double sy = ry + 6.5D - cycle * 6.5D;
            if (sx * sx + sy * sy + sz * sz < 4.0D) {
                continue;
            }
            int saAlpha = (int) (Math.sin(cycle * Math.PI) * alpha * 145.0F);
            drawQuadStreak(pose, vc, (float) sx, (float) sy, (float) sz,
                    (float) sx + 0.72F, (float) sy - 0.45F, (float) sz + 0.40F,
                    0.028F, 210, 248, 255, saAlpha);
        }
    }

    private static void renderBoundaryCurtain(PoseStack pose, VertexConsumer vc,
                                              double rx, double ry, double rz,
                                              float r, float alphaF, float time) {
        int a = (int) (Mth.clamp(alphaF, 0.0F, 1.0F) * 255.0F);
        if (a <= 2) {
            return;
        }
        PoseStack.Pose last = pose.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;
        int segs = 32;
        float h = 3.2F;
        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs + time * 0.008F;
            float a1 = (i + 1) * Mth.TWO_PI / segs + time * 0.008F;
            float x0 = (float) rx + Mth.cos(a0) * r;
            float z0 = (float) rz + Mth.sin(a0) * r;
            float x1 = (float) rx + Mth.cos(a1) * r;
            float z1 = (float) rz + Mth.sin(a1) * r;
            vc.vertex(m4, x0, (float) ry, z0).color(95, 224, 255, a).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, x1, (float) ry, z1).color(95, 224, 255, a).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, x1, (float) ry + h, z1).color(205, 250, 255, 0).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, x0, (float) ry + h, z0).color(205, 250, 255, 0).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
        }
    }

    private static void renderHexagram(PoseStack pose, VertexConsumer vc,
                                       double rx, double ry, double rz,
                                       float radius, float rot, float alphaF, int r, int g, int b) {
        int a = (int) (Mth.clamp(alphaF, 0.0F, 1.0F) * 255.0F);
        if (a <= 2) {
            return;
        }
        for (int tri = 0; tri < 2; tri++) {
            float offset = rot + tri * (Mth.PI / 3.0F);
            for (int i = 0; i < 3; i++) {
                float a0 = offset + i * Mth.TWO_PI / 3.0F;
                float a1 = offset + ((i + 1) % 3) * Mth.TWO_PI / 3.0F;
                drawGroundBeam(pose, vc,
                        (float) rx + Mth.cos(a0) * radius, (float) ry, (float) rz + Mth.sin(a0) * radius,
                        (float) rx + Mth.cos(a1) * radius, (float) ry, (float) rz + Mth.sin(a1) * radius,
                        0.09F, r, g, b, a);
            }
        }
    }

    private static void drawGroundBeam(PoseStack pose, VertexConsumer vc,
                                       float x0, float y0, float z0,
                                       float x1, float y1, float z1,
                                       float hw, int r, int g, int b, int a) {
        float dx = x1 - x0;
        float dz = z1 - z0;
        float len = Math.max(0.001F, Mth.sqrt(dx * dx + dz * dz));
        float nx = -dz / len * hw;
        float nz = dx / len * hw;
        PoseStack.Pose last = pose.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;
        vc.vertex(m4, x0 - nx, y0, z0 - nz).color(r, g, b, a).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
        vc.vertex(m4, x0 + nx, y0, z0 + nz).color(r, g, b, a).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
        vc.vertex(m4, x1 + nx, y1, z1 + nz).color(r, g, b, a).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
        vc.vertex(m4, x1 - nx, y1, z1 - nz).color(r, g, b, a).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
    }

    private static void renderFlatRing(PoseStack pose, VertexConsumer vc,
                                       double rx, double ry, double rz,
                                       float radius, float width, float alphaF, int r, int g, int b) {
        int a = (int) (Mth.clamp(alphaF, 0.0F, 1.0F) * 255.0F);
        if (a <= 2) {
            return;
        }
        PoseStack.Pose last = pose.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;
        int segs = 28;
        float rIn = Math.max(0.05F, radius - width * 0.5F);
        float rOut = radius + width * 0.5F;
        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs;
            float a1 = (i + 1) * Mth.TWO_PI / segs;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.vertex(m4, (float) rx + c0 * rIn, (float) ry, (float) rz + s0 * rIn).color(r, g, b, a).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, (float) rx + c1 * rIn, (float) ry, (float) rz + s1 * rIn).color(r, g, b, a).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, (float) rx + c1 * rOut, (float) ry, (float) rz + s1 * rOut).color(r, g, b, 0).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, (float) rx + c0 * rOut, (float) ry, (float) rz + s0 * rOut).color(r, g, b, 0).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
        }
    }

    private static void drawQuadStreak(PoseStack pose, VertexConsumer vc,
                                       float x0, float y0, float z0,
                                       float x1, float y1, float z1,
                                       float w, int r, int g, int b, int a) {
        PoseStack.Pose last = pose.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;
        vc.vertex(m4, x0 - w, y0, z0 + w).color(r, g, b, a).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
        vc.vertex(m4, x0 + w, y0, z0 - w).color(r, g, b, a).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
        vc.vertex(m4, x1 + w, y1, z1 - w).color(r, g, b, a / 2).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
        vc.vertex(m4, x1 - w, y1, z1 + w).color(r, g, b, a / 2).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
    }

    private static void drawDiamond(PoseStack pose, VertexConsumer vc, float s, int r, int g, int b, int a) {
        PoseStack.Pose last = pose.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;
        vc.vertex(m4, 0, s * 1.4F, 0).color(235, 255, 255, a).uv(0.5F, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
        vc.vertex(m4, -s * 0.65F, 0, s * 0.65F).color(r, g, b, a).uv(0, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, 1).endVertex();
        vc.vertex(m4, 0, -s * 1.4F, 0).color(45, 155, 225, a).uv(0.5F, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
        vc.vertex(m4, s * 0.65F, 0, -s * 0.65F).color(r, g, b, a).uv(1, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 0, -1).endVertex();
    }

    private static void spawnShards(double x, double y, double z, int count, double speed, float size, int life) {
        synchronized (SHARDS) {
            for (int i = 0; i < count; i++) {
                double ang = i * 2.39996D + clientAge * 0.1D;
                double sp = speed * (0.55D + (i % 4) * 0.16D);
                SHARDS.add(new CrystalShard(x, y, z, Math.cos(ang) * sp, 0.14D + (i % 5) * 0.05D, Math.sin(ang) * sp, size, life + (i % 6)));
            }
        }
    }

    private static void spawnSnow(double x, double y, double z, int count, double spread) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        for (int i = 0; i < count; i++) {
            double ang = i * 2.39996D;
            level.addParticle(ParticleTypes.SNOWFLAKE, x, y, z,
                    Math.cos(ang) * spread * level.random.nextDouble(),
                    level.random.nextDouble() * spread,
                    Math.sin(ang) * spread * level.random.nextDouble());
        }
    }

    private static void playSound(double x, double y, double z, String path,
                                  SoundEvent fallback, float vol, float pitch) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        SoundEvent se = BuiltInRegistries.SOUND_EVENT.getOptional(new ResourceLocation("goetyarcana", path))
                .orElse(fallback);
        level.playLocalSound(x, y, z, se, SoundSource.PLAYERS, vol, pitch, false);
    }

    private static float easeOut(float t) {
        float inv = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - inv * inv * inv;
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
