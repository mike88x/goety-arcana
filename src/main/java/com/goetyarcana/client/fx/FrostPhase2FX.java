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
 * 寒冷体系 Phase 2 V1.1 纯原生 3D 特效控制器（零 Mixin）。
 * <ul>
 *   <li><b>全自发光渲染</b>：全面采用 {@code entityTranslucentEmissive}，消除夜色灰暗与夕阳发黄；</li>
 *   <li><b>永冬寒域（Permafrost Domain）</b>：触发 {@link BlizzardWeatherFX#pulseLocalDomainBlizzard(float)}
 *   联动局域暴风雪冷雾与全屏雪幕；基准法阵抬高至 {@code y+0.16} 避开 1 层薄雪截断并叠加 {@code y+2.85} 高空悬浮双环；
 *   外缘加高双面极光波浪壁幕 + 内部双面斜风雪幕柱 + 3D 立体八面体冰晶信标与双倾斜自转环；</li>
 *   <li><b>霜陨聚晶</b>：落点六芒星蓄力旋涡 + 14 格垂直渐隐牵引光柱 + 双色 3D 碎冰迸发；</li>
 *   <li><b>近距防糊屏</b>：全部碎冰、风雪丝带严格裁切近距摄像机范围。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class FrostPhase2FX {

    private static final ResourceLocation WHITE_TEX =
            new ResourceLocation("minecraft", "textures/misc/white.png");
    private static final ResourceLocation BLIZZARD_SNOW_TEX =
            new ResourceLocation("goetyarcana", "textures/environment/blizzard_snow.png");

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

    private static final class RimefallCastFx {
        final double x, y, z;
        final float radius;
        final int duration;
        int age = 0;

        RimefallCastFx(double x, double y, double z, float radius, int duration) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = radius;
            this.duration = Math.max(8, duration);
        }
    }

    private static final class BurstRing {
        final double x, y, z;
        final float maxRadius;
        final int duration;
        final int r, g, b;
        final boolean groundFitted;
        int age = 0;

        BurstRing(double x, double y, double z, float maxRadius, int duration, int r, int g, int b, boolean groundFitted) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.maxRadius = maxRadius;
            this.duration = Math.max(1, duration);
            this.r = r;
            this.g = g;
            this.b = b;
            this.groundFitted = groundFitted;
        }
    }

    private static final class CrystalShard {
        double x, y, z, vx, vy, vz;
        float size, rot, rotSpd;
        int age = 0;
        final int maxAge;
        final boolean pale;

        CrystalShard(double x, double y, double z, double vx, double vy, double vz,
                     float size, int maxAge, boolean pale) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.size = size;
            this.maxAge = maxAge;
            this.pale = pale;
            this.rot = (float) ((x * 9.0 + z * 5.0) % 6.28);
            this.rotSpd = 0.24F;
        }
    }

    private static final Map<Integer, PermafrostDomainFx> DOMAINS = new ConcurrentHashMap<>();
    private static final List<RimefallCastFx> RIMEFALL_CASTS = new ArrayList<>();
    private static final List<BurstRing> RINGS = new ArrayList<>();
    private static final List<CrystalShard> SHARDS = new ArrayList<>();
    private static long clientAge = 0L;
    private static int domainLoopCooldown = 0;

    static {
        FrostPhase2Visuals.bindSinks(
                (x, y, z, empowered) -> Minecraft.getInstance().execute(() -> {
                    synchronized (RIMEFALL_CASTS) {
                        RIMEFALL_CASTS.add(new RimefallCastFx(x, y, z, empowered ? 4.8F : 3.4F, 28));
                    }
                    synchronized (RINGS) {
                        RINGS.add(new BurstRing(x, y, z, empowered ? 5.2F : 3.8F, 22, 120, 238, 255, true));
                    }
                    spawnShards(x, y + 0.45D, z, empowered ? 28 : 18, 0.30D, 0.15F, 24);
                    playSound(x, y, z, "frost.rimefall_cast", SoundEvents.SNOW_BREAK, 1.0F, empowered ? 0.92F : 1.08F);
                    spawnSnow(x, y + 0.5D, z, empowered ? 30 : 18, 0.24D);
                }),
                (x, y, z, radius) -> Minecraft.getInstance().execute(() -> {
                    float r = Math.max(2.4F, radius);
                    synchronized (RINGS) {
                        RINGS.add(new BurstRing(x, y + 0.28D, z, r, 18, 220, 254, 255, false));
                        RINGS.add(new BurstRing(x, y + 0.22D, z, r * 0.82F, 22, 92, 224, 255, false));
                    }
                    spawnShards(x, y + 0.7D, z, 32, 0.36D, 0.17F, 28);
                    playSound(x, y, z, "frost.shatter_burst", SoundEvents.GLASS_BREAK, 1.05F, 1.12F);
                    spawnSnow(x, y + 0.6D, z, 26, 0.28D);
                }),
                (domainId, x, y, z, radius, durationTicks) -> Minecraft.getInstance().execute(() -> {
                    DOMAINS.put(domainId, new PermafrostDomainFx(domainId, x, y, z, radius, durationTicks));
                    synchronized (RINGS) {
                        RINGS.add(new BurstRing(x, y, z, radius, 28, 120, 238, 255, true));
                        RINGS.add(new BurstRing(x, y, z, radius * 0.75F, 22, 225, 255, 255, true));
                    }
                    spawnShards(x, y + 0.6D, z, 34, 0.40D, 0.18F, 30);
                    playSound(x, y, z, "frost.permafrost_domain_open", SoundEvents.BEACON_ACTIVATE, 1.25F, 1.28F);
                    spawnSnow(x, y + 1.0D, z, 42, 0.35D);
                }),
                domainId -> Minecraft.getInstance().execute(() -> DOMAINS.remove(domainId)),
                (entityId, x, y, z, radius) -> Minecraft.getInstance().execute(() -> {
                    float r = Math.max(2.6F, radius);
                    synchronized (RINGS) {
                        RINGS.add(new BurstRing(x, y + 0.36D, z, r, 18, 225, 255, 255, false));
                        RINGS.add(new BurstRing(x, y + 0.30D, z, r * 0.85F, 22, 110, 232, 255, false));
                    }
                    spawnShards(x, y + 0.9D, z, 18, 0.28D, 0.14F, 22);
                    playSound(x, y, z, "frost.everwinter_ward_break", SoundEvents.GLASS_BREAK, 0.95F, 1.32F);
                    spawnSnow(x, y + 0.9D, z, 20, 0.25D);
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
            synchronized (RIMEFALL_CASTS) {
                RIMEFALL_CASTS.clear();
            }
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
        if (player != null && !DOMAINS.isEmpty()
                && isInsideAnyDomain(player.getX(), player.getY(), player.getZ())) {
            // 联动 BlizzardWeatherFX，在非寒冷群系内也涌起局域暴风雪冷雾与全屏斜雪幕
            BlizzardWeatherFX.pulseLocalDomainBlizzard(0.88F);
            if (domainLoopCooldown <= 0) {
                domainLoopCooldown = 76;
                playSound(player.getX(), player.getY() + 1.0D, player.getZ(),
                        "frost.permafrost_domain_loop", SoundEvents.ELYTRA_FLYING, 0.25F, 1.05F);
            }
        }

        synchronized (RIMEFALL_CASTS) {
            Iterator<RimefallCastFx> cit = RIMEFALL_CASTS.iterator();
            while (cit.hasNext()) {
                RimefallCastFx c = cit.next();
                if (++c.age >= c.duration) {
                    cit.remove();
                }
            }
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

        ClientLevel level = mc.level;
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float pt = event.getPartialTick();
        float time = clientAge + pt;

        // 批 1：纯几何自发光特效（法阵、壁幕、八面体信标、霜陨蓄力、爆裂环、3D 碎冰、风雪丝带）
        RenderType whiteType = RenderType.entityTranslucentEmissive(WHITE_TEX);
        VertexConsumer vc = buffers.getBuffer(whiteType);
        pose.pushPose();
        for (PermafrostDomainFx d : DOMAINS.values()) {
            renderPermafrostDomain(level, pose, vc, cam, d, time, pt);
        }

        synchronized (RIMEFALL_CASTS) {
            for (RimefallCastFx cast : RIMEFALL_CASTS) {
                float p = Mth.clamp((cast.age + pt) / cast.duration, 0.0F, 1.0F);
                renderRimefallCast(level, pose, vc, cam, cast, p, time);
            }
        }

        synchronized (RINGS) {
            for (BurstRing ring : RINGS) {
                float p = Mth.clamp((ring.age + pt) / ring.duration, 0.0F, 1.0F);
                if (ring.groundFitted) {
                    GroundSigilRenderHelper.emitTerrainFittedTexturedRing(level, pose, cam, vc,
                            ring.x, ring.y, ring.z,
                            0.45F + ring.maxRadius * p, 0.34F, 36, 0.065D, 1.0F - p, ring.r, ring.g, ring.b);
                } else {
                    renderFlatRing(pose, vc,
                            ring.x - cam.x, ring.y - cam.y, ring.z - cam.z,
                            0.45F + ring.maxRadius * p, 0.34F, 1.0F - p, ring.r, ring.g, ring.b);
                }
            }
        }

        synchronized (SHARDS) {
            for (CrystalShard s : SHARDS) {
                double dx = s.x - cam.x;
                double dy = s.y - cam.y;
                double dz = s.z - cam.z;
                // 严格裁切距相机 < 2.0 格的碎晶，杜绝贴脸大块矩形遮挡
                if (dx * dx + dy * dy + dz * dz < 4.0D) {
                    continue;
                }
                float p = Mth.clamp((s.age + pt) / s.maxAge, 0.0F, 1.0F);
                int a = (int) ((1.0F - p) * 235.0F);
                pose.pushPose();
                pose.translate(dx, dy, dz);
                pose.mulPose(Axis.YP.rotation(s.rot + pt * s.rotSpd));
                pose.mulPose(Axis.XP.rotation(s.rot * 0.65F));
                if (s.pale) {
                    drawOctahedron3D(pose, vc, s.size, 232, 253, 255, a);
                } else {
                    drawOctahedron3D(pose, vc, s.size, 118, 232, 255, a);
                }
                pose.popPose();
            }
        }
        pose.popPose();
        buffers.endBatch(whiteType);

        // 批 2：永冬寒域内部 45° 双面像素暴雪幕柱（与主暴风雪同源斜雪纹理）
        if (!DOMAINS.isEmpty()) {
            RenderType snowType = RenderType.entityTranslucentEmissive(BLIZZARD_SNOW_TEX);
            VertexConsumer snowVc = buffers.getBuffer(snowType);
            pose.pushPose();
            for (PermafrostDomainFx d : DOMAINS.values()) {
                float lifeP = Mth.clamp((d.age + pt) / d.duration, 0.0F, 1.0F);
                float appear = Mth.clamp((d.age + pt) / 14.0F, 0.0F, 1.0F);
                float vanish = lifeP > 0.88F ? Mth.clamp((1.0F - lifeP) / 0.12F, 0.0F, 1.0F) : 1.0F;
                float alpha = appear * vanish;
                if (alpha <= 0.02F) {
                    continue;
                }
                float curR = d.radius * (0.25F + 0.75F * easeOut(appear));
                double baseGroundY = GroundSigilRenderHelper.sampleGroundY(level, d.x, d.z, d.y, 0.04D);
                renderDomainSnowCylinder(pose, snowVc,
                        d.x - cam.x, baseGroundY - cam.y, d.z - cam.z,
                        curR * 0.85F, 6.2F, time * 0.048F, time * 0.015F, (int) (alpha * 155.0F));
            }
            pose.popPose();
            buffers.endBatch(snowType);
        }
    }

    private static void renderPermafrostDomain(ClientLevel level, PoseStack pose, VertexConsumer vc, Vec3 cam,
                                               PermafrostDomainFx d, float time, float pt) {
        float lifeP = Mth.clamp((d.age + pt) / d.duration, 0.0F, 1.0F);
        float appear = Mth.clamp((d.age + pt) / 14.0F, 0.0F, 1.0F);
        float vanish = lifeP > 0.88F ? Mth.clamp((1.0F - lifeP) / 0.12F, 0.0F, 1.0F) : 1.0F;
        float alpha = appear * vanish;
        if (alpha <= 0.02F) {
            return;
        }

        double centerGroundY = GroundSigilRenderHelper.sampleGroundY(level, d.x, d.z, d.y, 0.04D);
        double rx = d.x - cam.x;
        double ry = centerGroundY - cam.y;
        double rz = d.z - cam.z;
        float curR = d.radius * (0.25F + 0.75F * easeOut(appear));

        // 1. 地面 36 段逐点贴地冰蓝结界环 + 离地 2.85 格高空悬浮副环 + 双层极光波浪幕壁
        GroundSigilRenderHelper.emitTerrainFittedTexturedRing(level, pose, cam, vc,
                d.x, d.y, d.z, curR, 0.34F, 36, 0.055D, alpha * 0.90F, 98, 228, 255);
        renderFlatRing(pose, vc, rx, ry + 2.85D, rz, curR * 0.94F, 0.22F, alpha * 0.42F, 185, 248, 255);
        renderBoundaryCurtain(pose, vc, rx, ry, rz, curR, 5.8F, alpha * 0.68F, time, 1.0F);
        renderBoundaryCurtain(pose, vc, rx, ry, rz, curR * 0.56F, 3.4F, alpha * 0.34F, -time * 1.25F, 0.65F);

        // 2. 双层逆旋贴地六芒星霜纹法阵线 + 悬浮高空细六芒星
        GroundSigilRenderHelper.emitTerrainFittedTexturedHexagram(level, pose, cam, vc,
                d.x, d.y, d.z, curR * 0.84F, 0.095F, time * 0.012F, 0.072D, alpha * 0.78F, 195, 250, 255);
        GroundSigilRenderHelper.emitTerrainFittedTexturedHexagram(level, pose, cam, vc,
                d.x, d.y, d.z, curR * 0.52F, 0.095F, -time * 0.018F, 0.088D, alpha * 0.65F, 98, 224, 255);
        renderHexagram(pose, vc, rx, ry + 2.85D, rz, curR * 0.56F, time * 0.010F, alpha * 0.28F, 215, 252, 255);

        // 3. 阵心 3D 立体八面体冰晶信标 + 双倾斜正交自转光环（360° 绝不隐形）
        double beaconY = ry + 2.55D + Mth.sin(time * 0.08F) * 0.25D;
        pose.pushPose();
        pose.translate(rx, beaconY, rz);
        pose.mulPose(Axis.YP.rotation(time * 0.06F));
        drawOctahedron3D(pose, vc, 0.55F * alpha, 210, 252, 255, (int) (alpha * 235.0F));
        pose.popPose();

        for (int k = 0; k < 2; k++) {
            pose.pushPose();
            pose.translate(rx, beaconY, rz);
            pose.mulPose(Axis.ZP.rotation(k == 0 ? 0.61F : -0.61F));
            pose.mulPose(Axis.YP.rotation(time * (k == 0 ? 0.05F : -0.055F)));
            renderFlatRing(pose, vc, 0.0D, 0.0D, 0.0D, 1.15F + k * 0.22F, 0.13F, alpha * 0.72F,
                    k == 0 ? 225 : 105, 246, 255);
            pose.popPose();
        }

        // 4. 结界内部局域斜掠暴雪风丝（距相机 < 3.0 格严格剔除）
        int streaks = (int) (54 * alpha);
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
            if (sx * sx + sy * sy + sz * sz < 9.0D) {
                continue;
            }
            int saAlpha = (int) (Math.sin(cycle * Math.PI) * alpha * 165.0F);
            drawQuadStreak(pose, vc, (float) sx, (float) sy, (float) sz,
                    (float) sx + 0.78F, (float) sy - 0.48F, (float) sz + 0.42F,
                    0.028F, 215, 249, 255, saAlpha);
        }
    }

    private static void renderRimefallCast(ClientLevel level, PoseStack pose, VertexConsumer vc, Vec3 cam,
                                         RimefallCastFx cast, float p, float time) {
        double centerGroundY = GroundSigilRenderHelper.sampleGroundY(level, cast.x, cast.z, cast.y, 0.05D);
        double rx = cast.x - cam.x;
        double ry = centerGroundY - cam.y;
        double rz = cast.z - cam.z;
        float fade = (1.0F - p) * 0.95F;
        // 落点贴地警戒外环 + 急速内缩聚能环 + 贴地旋转六芒星 + 14 格渐隐冰蓝牵引光柱
        GroundSigilRenderHelper.emitTerrainFittedTexturedRing(level, pose, cam, vc,
                cast.x, cast.y, cast.z, cast.radius, 0.16F, 36, 0.055D, fade, 85, 218, 255);
        GroundSigilRenderHelper.emitTerrainFittedTexturedRing(level, pose, cam, vc,
                cast.x, cast.y, cast.z, cast.radius * Math.max(0.10F, 1.0F - p), 0.18F, 32, 0.070D, fade, 232, 255, 255);
        GroundSigilRenderHelper.emitTerrainFittedTexturedHexagram(level, pose, cam, vc,
                cast.x, cast.y, cast.z, cast.radius * 0.76F, 0.095F, time * 0.045F + p * 1.4F, 0.085D, fade * 0.88F, 175, 248, 255);
        renderVerticalPillar(pose, vc, rx, ry, rz, 0.78F, 14.0F, time * 0.05F, 120, 236, 255, (int) (fade * 140.0F));
    }

    private static void renderVerticalPillar(PoseStack pose, VertexConsumer vc,
                                             double rx, double ry, double rz,
                                             float baseR, float height, float twist,
                                             int r, int g, int b, int peakAlpha) {
        if (peakAlpha <= 2) {
            return;
        }
        PoseStack.Pose last = pose.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;
        int segs = 12;
        int stacks = 5;
        for (int s = 0; s < stacks; s++) {
            float t0 = s / (float) stacks;
            float t1 = (s + 1) / (float) stacks;
            float y0 = (float) ry + t0 * height;
            float y1 = (float) ry + t1 * height;
            float rad0 = baseR * (1.0F + t0 * 0.35F);
            float rad1 = baseR * (1.0F + t1 * 0.35F);
            int a0 = (int) (peakAlpha * Mth.clamp(t0 / 0.18F, 0.0F, 1.0F) * (1.0F - t0));
            int a1 = (int) (peakAlpha * Mth.clamp(t1 / 0.18F, 0.0F, 1.0F) * (1.0F - t1));
            for (int i = 0; i < segs; i++) {
                float ag0 = i * Mth.TWO_PI / segs + twist + t0;
                float ag1 = (i + 1) * Mth.TWO_PI / segs + twist + t0;
                float x00 = (float) rx + Mth.cos(ag0) * rad0;
                float z00 = (float) rz + Mth.sin(ag0) * rad0;
                float x10 = (float) rx + Mth.cos(ag1) * rad0;
                float z10 = (float) rz + Mth.sin(ag1) * rad0;
                float x01 = (float) rx + Mth.cos(ag0 + 0.2F) * rad1;
                float z01 = (float) rz + Mth.sin(ag0 + 0.2F) * rad1;
                float x11 = (float) rx + Mth.cos(ag1 + 0.2F) * rad1;
                float z11 = (float) rz + Mth.sin(ag1 + 0.2F) * rad1;

                vc.vertex(m4, x00, y0, z00).color(r, g, b, a0).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
                vc.vertex(m4, x10, y0, z10).color(r, g, b, a0).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
                vc.vertex(m4, x11, y1, z11).color(220, 252, 255, a1).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
                vc.vertex(m4, x01, y1, z01).color(220, 252, 255, a1).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();

                vc.vertex(m4, x10, y0, z10).color(r, g, b, a0).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
                vc.vertex(m4, x00, y0, z00).color(r, g, b, a0).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
                vc.vertex(m4, x01, y1, z01).color(220, 252, 255, a1).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
                vc.vertex(m4, x11, y1, z11).color(220, 252, 255, a1).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            }
        }
    }

    private static void renderBoundaryCurtain(PoseStack pose, VertexConsumer vc,
                                              double rx, double ry, double rz,
                                              float r, float baseH, float alphaF, float time, float waveAmp) {
        int aBot = (int) (Mth.clamp(alphaF, 0.0F, 1.0F) * 255.0F);
        if (aBot <= 2) {
            return;
        }
        int aMid = (int) (aBot * 0.48F);
        PoseStack.Pose last = pose.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;
        int segs = 36;
        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs + time * 0.008F;
            float a1 = (i + 1) * Mth.TWO_PI / segs + time * 0.008F;
            float h0 = baseH + Mth.sin(a0 * 4.0F + time * 0.06F) * 0.85F * waveAmp;
            float h1 = baseH + Mth.sin(a1 * 4.0F + time * 0.06F) * 0.85F * waveAmp;
            float x0 = (float) rx + Mth.cos(a0) * r;
            float z0 = (float) rz + Mth.sin(a0) * r;
            float x1 = (float) rx + Mth.cos(a1) * r;
            float z1 = (float) rz + Mth.sin(a1) * r;
            float y0 = (float) ry;
            float ym0 = y0 + h0 * 0.46F;
            float ym1 = y0 + h1 * 0.46F;
            float yt0 = y0 + h0;
            float yt1 = y0 + h1;

            // 下段（底冰蓝 -> 中极光青）正反双面
            vc.vertex(m4, x0, y0, z0).color(82, 218, 255, aBot).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, x1, y0, z1).color(82, 218, 255, aBot).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, x1, ym1, z1).color(160, 244, 255, aMid).uv(1, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, x0, ym0, z0).color(160, 244, 255, aMid).uv(0, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();

            vc.vertex(m4, x1, y0, z1).color(82, 218, 255, aBot).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, x0, y0, z0).color(82, 218, 255, aBot).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, x0, ym0, z0).color(160, 244, 255, aMid).uv(0, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, x1, ym1, z1).color(160, 244, 255, aMid).uv(1, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();

            // 上段（中极光青 -> 顶青白渐隐）正反双面
            vc.vertex(m4, x0, ym0, z0).color(160, 244, 255, aMid).uv(0, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, x1, ym1, z1).color(160, 244, 255, aMid).uv(1, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, x1, yt1, z1).color(225, 253, 255, 0).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, x0, yt0, z0).color(225, 253, 255, 0).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();

            vc.vertex(m4, x1, ym1, z1).color(160, 244, 255, aMid).uv(1, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, x0, ym0, z0).color(160, 244, 255, aMid).uv(0, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, x0, yt0, z0).color(225, 253, 255, 0).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, x1, yt1, z1).color(225, 253, 255, 0).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
        }
    }

    private static void renderDomainSnowCylinder(PoseStack pose, VertexConsumer vc,
                                                 double rx, double ry, double rz,
                                                 float radius, float height,
                                                 float vScroll, float uScroll, int alpha) {
        if (alpha <= 2) {
            return;
        }
        PoseStack.Pose last = pose.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;
        int segs = 16;
        float slantX = 1.6F;
        float slantZ = 0.9F;
        int edgeA = (int) (alpha * 0.25F);
        float yBot = (float) ry;
        float yTop = yBot + height;

        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs;
            float a1 = (i + 1) * Mth.TWO_PI / segs;
            float x0 = (float) rx + Mth.cos(a0) * radius;
            float z0 = (float) rz + Mth.sin(a0) * radius;
            float x1 = (float) rx + Mth.cos(a1) * radius;
            float z1 = (float) rz + Mth.sin(a1) * radius;
            float u0 = (i / (float) segs) * 4.5F + uScroll;
            float u1 = ((i + 1) / (float) segs) * 4.5F + uScroll;
            float v0 = -vScroll;
            float v1 = 2.0F - vScroll;

            // 正反双面绕序绘制，领域内外观赏均可见
            vc.vertex(m4, x0 + slantX, yTop, z0 + slantZ).color(220, 248, 255, edgeA).uv(u0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, x1 + slantX, yTop, z1 + slantZ).color(220, 248, 255, edgeA).uv(u1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, x1 - slantX, yBot, z1 - slantZ).color(210, 242, 255, alpha).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, x0 - slantX, yBot, z0 - slantZ).color(210, 242, 255, alpha).uv(u0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();

            vc.vertex(m4, x1 + slantX, yTop, z1 + slantZ).color(220, 248, 255, edgeA).uv(u1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, x0 + slantX, yTop, z0 + slantZ).color(220, 248, 255, edgeA).uv(u0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, x0 - slantX, yBot, z0 - slantZ).color(210, 242, 255, alpha).uv(u0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, x1 - slantX, yBot, z1 - slantZ).color(210, 242, 255, alpha).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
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
                        0.095F, r, g, b, a);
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
        int segs = 36;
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

            vc.vertex(m4, (float) rx + c1 * rIn, (float) ry, (float) rz + s1 * rIn).color(r, g, b, a).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, (float) rx + c0 * rIn, (float) ry, (float) rz + s0 * rIn).color(r, g, b, a).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, (float) rx + c0 * rOut, (float) ry, (float) rz + s0 * rOut).color(r, g, b, 0).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, (float) rx + c1 * rOut, (float) ry, (float) rz + s1 * rOut).color(r, g, b, 0).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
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

    /** 绘制纯外表面 8 面透亮 3D 八面体冰晶（消除双面重叠暗块穿插）。 */
    private static void drawOctahedron3D(PoseStack pose, VertexConsumer vc, float s, int r, int g, int b, int a) {
        if (s <= 0.01F || a <= 2) {
            return;
        }
        PoseStack.Pose last = pose.last();
        Matrix4f m4 = last.pose();
        Matrix3f m3 = last.normal();
        int light = 0x00F000F0;
        float w = s * 0.72F;
        float h = s * 1.45F;

        int waistR = Math.min(255, (r + 148) / 2);
        int waistG = Math.min(255, (g + 244) / 2);
        int waistB = Math.min(255, (b + 255) / 2);

        float[] px = {w, 0.0F, -w, 0.0F};
        float[] pz = {0.0F, w, 0.0F, -w};
        for (int i = 0; i < 4; i++) {
            int n = (i + 1) & 3;
            // 上半四锥面（纯外向逆时针绕序）
            vc.vertex(m4, 0, h, 0).color(246, 255, 255, a).uv(0.5F, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, px[n], 0, pz[n]).color(waistR, waistG, waistB, a).uv(1, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, px[i], 0, pz[i]).color(waistR, waistG, waistB, a).uv(0, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();
            vc.vertex(m4, 0, h, 0).color(246, 255, 255, a).uv(0.5F, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, 1, 0).endVertex();

            // 下半四锥面（纯外向逆时针绕序）
            vc.vertex(m4, 0, -h, 0).color(68, 192, 248, a).uv(0.5F, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, px[i], 0, pz[i]).color(waistR, waistG, waistB, a).uv(0, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, px[n], 0, pz[n]).color(waistR, waistG, waistB, a).uv(1, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
            vc.vertex(m4, 0, -h, 0).color(68, 192, 248, a).uv(0.5F, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(m3, 0, -1, 0).endVertex();
        }
    }

    private static void spawnShards(double x, double y, double z, int count, double speed, float size, int life) {
        synchronized (SHARDS) {
            for (int i = 0; i < count; i++) {
                double ang = i * 2.39996D + clientAge * 0.1D;
                double sp = speed * (0.55D + (i % 4) * 0.16D);
                SHARDS.add(new CrystalShard(x, y, z, Math.cos(ang) * sp, 0.14D + (i % 5) * 0.05D, Math.sin(ang) * sp, size, life + (i % 6), i % 3 == 0));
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
