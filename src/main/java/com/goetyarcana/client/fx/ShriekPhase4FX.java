package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.event.ShriekPhase4Visuals;
import com.goetyarcana.registry.ModSounds;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 尖啸之夜 Phase 4 纯原生 3D 特效渲染器：
 * <ul>
 *   <li>「尖啸祭坛 · 月下缝合」裂月紫青光柱、四角魂核螺旋聚拢、双层哥特符文阵与成器爆波；</li>
 *   <li>死灵派系「蚀鸣共振聚晶」穿墙八角音爆锥波、实体跟踪蚀鸣印记双环、二次回声锯齿电弧。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class ShriekPhase4FX {

    private static final List<MoonForgeFx> MOON_FORGES = new ArrayList<>();
    private static final List<ResonantWaveFx> WAVE_FX = new ArrayList<>();
    private static final List<EchoChainFx> CHAIN_FX = new ArrayList<>();
    private static final Map<Integer, EchoMarkState> ECHO_MARKS = new ConcurrentHashMap<>();
    private static final Map<Integer, ResonantBeamState> ACTIVE_BEAMS = new ConcurrentHashMap<>();

    static {
        // 所有回调统一丢回客户端渲染主线程，杜绝单机整合服线程并发崩溃
        ShriekPhase4Visuals.bindClientSinks(
                (x, y, z, dur) -> runOnClientThread(() -> handleMoonForge(x, y, z, dur)),
                (cid, ox, oy, oz, dx, dy, dz, range, emp) -> runOnClientThread(
                        () -> handleResonantWave(cid, ox, oy, oz, dx, dy, dz, range, emp)),
                (eid, dur) -> runOnClientThread(() -> handleEchoMark(eid, dur)),
                (sx, sy, sz, tx, ty, tz, det) -> runOnClientThread(
                        () -> handleEchoChain(sx, sy, sz, tx, ty, tz, det))
        );
        ShriekPhase4Visuals.bindBeamSink(
                (cid, ox, oy, oz, ex, ey, ez, night, ttl) -> runOnClientThread(
                        () -> handleResonantBeam(cid, ox, oy, oz, ex, ey, ez, night, ttl))
        );
    }

    private ShriekPhase4FX() {
    }

    private static void runOnClientThread(Runnable task) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        if (mc.isSameThread()) {
            task.run();
        } else {
            mc.execute(task);
        }
    }

    private static void handleMoonForge(double x, double y, double z, int durationTicks) {
        synchronized (MOON_FORGES) {
            MOON_FORGES.removeIf(f -> Math.abs(f.x - x) < 1.0D && Math.abs(f.z - z) < 1.0D);
            MOON_FORGES.add(new MoonForgeFx(x, y, z, Math.min(200, Math.max(30, durationTicks))));
        }
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            level.playLocalSound(x, y + 1.0D, z, ModSounds.SHRIEK_ALTAR_RITUAL.get(),
                    SoundSource.BLOCKS, 1.10F, 1.04F, false);
        }
    }

    private static void handleResonantWave(int casterId, double ox, double oy, double oz,
                                           double dx, double dy, double dz,
                                           double range, boolean empowered) {
        Vec3 dir = new Vec3(dx, dy, dz);
        if (dir.lengthSqr() < 1.0E-6D) {
            dir = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            dir = dir.normalize();
        }
        synchronized (WAVE_FX) {
            WAVE_FX.add(new ResonantWaveFx(ox, oy, oz, dir.x, dir.y, dir.z,
                    Mth.clamp((float) range, 6.0F, 26.0F), empowered, 16));
        }
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            level.playLocalSound(ox, oy, oz, ModSounds.RESONANT_SHRIEK_CAST.get(),
                    SoundSource.PLAYERS, 0.95F, empowered ? 1.08F : 0.98F, false);
        }
    }

    private static void handleEchoMark(int entityId, int durationTicks) {
        if (durationTicks <= 0) {
            ECHO_MARKS.remove(entityId);
            return;
        }
        ECHO_MARKS.put(entityId, new EchoMarkState(Math.min(400, durationTicks)));
    }

    private static void handleEchoChain(double sx, double sy, double sz,
                                        double tx, double ty, double tz, boolean detonation) {
        synchronized (CHAIN_FX) {
            CHAIN_FX.add(new EchoChainFx(sx, sy, sz, tx, ty, tz, detonation, 14));
        }
        if (detonation) {
            ClientLevel level = Minecraft.getInstance().level;
            if (level != null) {
                level.playLocalSound(sx, sy, sz, ModSounds.RESONANT_SHRIEK_CHAIN.get(),
                        SoundSource.PLAYERS, 0.95F, 1.02F, false);
            }
        }
    }

    private static void handleResonantBeam(int casterId, double ox, double oy, double oz,
                                           double ex, double ey, double ez,
                                           boolean shriekNight, int ttlTicks) {
        if (ttlTicks <= 0) {
            ResonantBeamState st = ACTIVE_BEAMS.get(casterId);
            if (st != null) {
                st.ttl = 0;
            }
            return;
        }
        int clampedTtl = Math.min(20, Math.max(2, ttlTicks));
        ResonantBeamState existing = ACTIVE_BEAMS.get(casterId);
        if (existing == null) {
            ResonantBeamState created = new ResonantBeamState(ox, oy, oz, ex, ey, ez, shriekNight, clampedTtl);
            ACTIVE_BEAMS.put(casterId, created);
            ClientLevel level = Minecraft.getInstance().level;
            if (level != null) {
                level.playLocalSound(ox, oy, oz, ModSounds.RESONANT_SHRIEK_BEAM.get(),
                        SoundSource.PLAYERS, 0.72F, shriekNight ? 1.08F : 1.0F, false);
            }
        } else {
            existing.refresh(ox, oy, oz, ex, ey, ez, shriekNight, clampedTtl);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        synchronized (MOON_FORGES) {
            Iterator<MoonForgeFx> it = MOON_FORGES.iterator();
            while (it.hasNext()) {
                MoonForgeFx fx = it.next();
                fx.age++;
                if (fx.age == Math.round(fx.maxAge * 0.84F)) {
                    level.playLocalSound(fx.x, fx.y + 2.0D, fx.z, ModSounds.SHRIEKMAW_SHIELD_OPEN.get(),
                            SoundSource.BLOCKS, 1.15F, 1.12F, false);
                    level.playLocalSound(fx.x, fx.y + 2.0D, fx.z, SoundEvents.AMETHYST_BLOCK_CHIME,
                            SoundSource.BLOCKS, 1.20F, 0.88F, false);
                }
                if (fx.age >= fx.maxAge) {
                    it.remove();
                }
            }
        }
        synchronized (WAVE_FX) {
            Iterator<ResonantWaveFx> it = WAVE_FX.iterator();
            while (it.hasNext()) {
                ResonantWaveFx fx = it.next();
                if (++fx.age >= fx.maxAge) {
                    it.remove();
                }
            }
        }
        synchronized (CHAIN_FX) {
            Iterator<EchoChainFx> it = CHAIN_FX.iterator();
            while (it.hasNext()) {
                EchoChainFx fx = it.next();
                if (++fx.age >= fx.maxAge) {
                    it.remove();
                }
            }
        }
        Iterator<Map.Entry<Integer, EchoMarkState>> mit = ECHO_MARKS.entrySet().iterator();
        while (mit.hasNext()) {
            Map.Entry<Integer, EchoMarkState> entry = mit.next();
            EchoMarkState st = entry.getValue();
            st.age++;
            Entity ent = level.getEntity(entry.getKey());
            if (st.age >= st.maxAge || ent == null || !ent.isAlive()) {
                mit.remove();
            }
        }
        Iterator<Map.Entry<Integer, ResonantBeamState>> bit = ACTIVE_BEAMS.entrySet().iterator();
        while (bit.hasNext()) {
            Map.Entry<Integer, ResonantBeamState> entry = bit.next();
            ResonantBeamState st = entry.getValue();
            st.age++;
            st.prevOx = st.ox;
            st.prevOy = st.oy;
            st.prevOz = st.oz;
            st.prevEx = st.ex;
            st.prevEy = st.ey;
            st.prevEz = st.ez;
            if (st.ttl > 0) {
                st.ttl--;
                if (st.age > 0 && st.age % 8 == 0) {
                    level.playLocalSound(st.ox, st.oy, st.oz, ModSounds.RESONANT_SHRIEK_BEAM.get(),
                            SoundSource.PLAYERS, 0.56F, st.shriekNight ? 1.06F : 0.98F, false);
                }
            } else {
                st.fadeOut++;
            }
            Entity caster = level.getEntity(entry.getKey());
            if (st.fadeOut >= 4 || caster == null || !caster.isAlive()) {
                bit.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        synchronized (MOON_FORGES) {
            MOON_FORGES.clear();
        }
        synchronized (WAVE_FX) {
            WAVE_FX.clear();
        }
        synchronized (CHAIN_FX) {
            CHAIN_FX.clear();
        }
        ECHO_MARKS.clear();
        ACTIVE_BEAMS.clear();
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
        List<MoonForgeFx> forgeSnap;
        synchronized (MOON_FORGES) {
            forgeSnap = MOON_FORGES.isEmpty() ? List.of() : new ArrayList<>(MOON_FORGES);
        }
        List<ResonantWaveFx> waveSnap;
        synchronized (WAVE_FX) {
            waveSnap = WAVE_FX.isEmpty() ? List.of() : new ArrayList<>(WAVE_FX);
        }
        List<EchoChainFx> chainSnap;
        synchronized (CHAIN_FX) {
            chainSnap = CHAIN_FX.isEmpty() ? List.of() : new ArrayList<>(CHAIN_FX);
        }
        if (forgeSnap.isEmpty() && waveSnap.isEmpty() && chainSnap.isEmpty()
                && ECHO_MARKS.isEmpty() && ACTIVE_BEAMS.isEmpty()) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Vec3 camPos = event.getCamera().getPosition();
        float pt = event.getPartialTick();

        poseStack.pushPose();
        poseStack.translate(-camPos.x, -camPos.y, -camPos.z);

        for (MoonForgeFx fx : forgeSnap) {
            renderMoonForge(fx, pt, poseStack, buffers);
        }
        for (ResonantWaveFx fx : waveSnap) {
            renderResonantWave(fx, pt, poseStack, buffers);
        }
        for (EchoChainFx fx : chainSnap) {
            renderEchoChain(fx, pt, poseStack, buffers);
        }
        renderEchoMarks(level, pt, poseStack, buffers);
        renderResonantBeams(mc, level, pt, poseStack, buffers);

        poseStack.popPose();
        buffers.endBatch(Phase4RenderType.PURE_COLOR_SOLID_BLADE);
        buffers.endBatch(Phase4RenderType.PURE_COLOR_LIGHTNING);
    }

    // -----------------------------------------------------------------------
    // 1. 尖啸祭坛 · 月下缝合铸造「骸啸裂颚」演出
    // -----------------------------------------------------------------------

    private static void renderMoonForge(MoonForgeFx fx, float pt,
                                        PoseStack poseStack, MultiBufferSource.BufferSource buffers) {
        float p = Mth.clamp((fx.age + pt) / (float) fx.maxAge, 0.0F, 1.0F);
        float fade = p < 0.08F ? (p / 0.08F) : (p > 0.92F ? (1.0F - (p - 0.92F) / 0.08F) : 1.0F);
        Vec3 coreCenter = new Vec3(fx.x, fx.y + 2.40D, fx.z);
        VertexConsumer pureVc = buffers.getBuffer(Phase4RenderType.PURE_COLOR_LIGHTNING);
        VertexConsumer solidVc = buffers.getBuffer(Phase4RenderType.PURE_COLOR_SOLID_BLADE);

        // 0..0.86 裂月垂落双层紫青光柱 + 碑顶双层旋转哥特符文阵
        if (p < 0.86F) {
            float beamA = fade * (p > 0.72F ? (1.0F - (p - 0.72F) / 0.14F) : 1.0F);
            Vec3 top = new Vec3(fx.x, fx.y + 28.0D, fx.z);
            Vec3 bot = new Vec3(fx.x, fx.y + 0.45D, fx.z);
            Vec3 s1 = new Vec3(1.0D, 0.0D, 0.0D);
            Vec3 s2 = new Vec3(0.0D, 0.0D, 1.0D);
            Matrix4f mat = poseStack.last().pose();
            emitCrossStrip(solidVc, mat, bot, top, s1, s2, 0.62F, 0.95F, 118, 48, 198, toByte(0.32F * beamA));
            emitCrossStrip(pureVc, mat, bot, top, s1, s2, 0.22F, 0.36F, 112, 238, 255, toByte(0.68F * beamA));

            float shrink = p < 0.25F ? (p / 0.25F) : (1.0F - (p - 0.25F) / 0.61F * 0.42F);
            float spin = (fx.age + pt) * (6.0F + p * 14.0F);
            poseStack.pushPose();
            poseStack.translate(coreCenter.x, coreCenter.y, coreCenter.z);
            poseStack.mulPose(Axis.YP.rotationDegrees(spin));
            emitRing(pureVc, poseStack.last().pose(), 2.25F * shrink, 0.14F, 0.34F, 0.94F, 1.0F, 0.88F * beamA);
            poseStack.mulPose(Axis.YP.rotationDegrees(-spin * 2.2F));
            emitRing(pureVc, poseStack.last().pose(), 1.55F * shrink, 0.12F, 0.82F, 0.44F, 1.0F, 0.86F * beamA);
            emitRing(pureVc, poseStack.last().pose(), 0.92F * shrink, 0.09F, 0.96F, 0.84F, 0.46F, 0.82F * beamA);
            poseStack.popPose();
        }

        // 0..0.46 四角火盆器官魂核螺旋汇入中心 + 青紫魂锁丝线
        if (p < 0.46F) {
            float hp = p / 0.46F;
            float ease = hp * hp * (3.0F - 2.0F * hp);
            double[][] offsets = {{-2.0D, -2.0D}, {2.0D, -2.0D}, {2.0D, 2.0D}, {-2.0D, 2.0D}};
            int[][] colors = {{82, 236, 255}, {235, 194, 96}, {198, 108, 255}, {180, 252, 255}};
            Vec3 s1 = new Vec3(1.0D, 0.0D, 0.0D);
            Vec3 s2 = new Vec3(0.0D, 0.0D, 1.0D);
            Matrix4f mat = poseStack.last().pose();
            int lineA = toByte(0.86F * (1.0F - hp * 0.35F));
            for (int k = 0; k < 4; k++) {
                double sx = fx.x + offsets[k][0];
                double sy = fx.y + 2.65D;
                double sz = fx.z + offsets[k][1];
                double spiral = (1.0D - ease) * 1.15D;
                double ang = k * 1.5707963D + ease * 3.8D;
                Vec3 pos = new Vec3(
                        Mth.lerp(ease, sx, coreCenter.x) + Math.cos(ang) * spiral * 0.45D,
                        Mth.lerp(ease, sy, coreCenter.y) + Math.sin(ease * Math.PI) * 0.65D,
                        Mth.lerp(ease, sz, coreCenter.z) + Math.sin(ang) * spiral * 0.45D
                );
                emitCrossStrip(pureVc, mat, pos, coreCenter, s1, s2, 0.045F, 0.025F,
                        colors[k][0], colors[k][1], colors[k][2], lineA);
                poseStack.pushPose();
                poseStack.translate(pos.x, pos.y, pos.z);
                poseStack.mulPose(Axis.YP.rotationDegrees((fx.age + pt) * 16.0F + k * 45.0F));
                emitSolidColorBox(pureVc, poseStack.last().pose(), 0.14F, 0.14F, 0.14F,
                        colors[k][0], colors[k][1], colors[k][2], toByte(0.95F));
                poseStack.popPose();
            }
        }

        // 0.38..0.86 中心凝聚成型的闭合裂颚魂胎棱晶
        if (p >= 0.38F && p < 0.86F) {
            float fp = (p - 0.38F) / 0.48F;
            float pulse = 0.72F + 0.28F * Mth.sin((fx.age + pt) * 1.4F);
            poseStack.pushPose();
            poseStack.translate(coreCenter.x, coreCenter.y, coreCenter.z);
            poseStack.mulPose(Axis.YP.rotationDegrees((fx.age + pt) * 12.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(45.0F));
            emitSolidColorBox(solidVc, poseStack.last().pose(), 0.16F + fp * 0.12F, 0.48F, 0.16F + fp * 0.12F,
                    38, 22, 64, toByte(0.92F));
            emitSolidColorBox(pureVc, poseStack.last().pose(), 0.11F, 0.34F, 0.11F,
                    118, 246, 255, toByte(0.95F * pulse));
            poseStack.popPose();
        }

        // 0.82..1.00 成器瞬间：暗金+幽青三重冲击波与 12 枚魂晶碎块
        if (p >= 0.82F) {
            float bp = (p - 0.82F) / 0.18F;
            float ease = 1.0F - (1.0F - bp) * (1.0F - bp);
            float bAlpha = 1.0F - bp;
            poseStack.pushPose();
            poseStack.translate(coreCenter.x, coreCenter.y, coreCenter.z);
            emitRing(pureVc, poseStack.last().pose(), 0.45F + ease * 4.40F, 0.28F, 0.98F, 0.86F, 0.46F, bAlpha * 0.96F);
            poseStack.mulPose(Axis.XP.rotationDegrees(34.0F));
            emitRing(pureVc, poseStack.last().pose(), 0.35F + ease * 3.50F, 0.22F, 0.38F, 0.94F, 1.0F, bAlpha * 0.92F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(52.0F));
            emitRing(pureVc, poseStack.last().pose(), 0.30F + ease * 2.60F, 0.18F, 0.84F, 0.44F, 1.0F, bAlpha * 0.88F);
            poseStack.popPose();

            for (int k = 0; k < 12; k++) {
                float az = k * 0.5235988F;
                double rad = 0.40D + ease * (2.6D + (k % 2) * 1.1D);
                double py = coreCenter.y + ((k % 3) - 1) * ease * 1.15D;
                float boxH = 0.08F * (1.0F - bp * 0.6F);
                poseStack.pushPose();
                poseStack.translate(coreCenter.x + Math.cos(az) * rad, py, coreCenter.z + Math.sin(az) * rad);
                poseStack.mulPose(Axis.YP.rotationDegrees((fx.age + pt) * 24.0F + k * 20.0F));
                boolean gold = (k % 3) == 0;
                emitSolidColorBox(pureVc, poseStack.last().pose(), boxH, boxH, boxH,
                        gold ? 245 : 92, gold ? 210 : 238, gold ? 102 : 255, toByte(bAlpha * 0.95F));
                poseStack.popPose();
            }
        }
    }

    // -----------------------------------------------------------------------
    // 2. 蚀鸣共振聚晶：穿墙幽青音爆锥波
    // -----------------------------------------------------------------------

    private static void renderResonantWave(ResonantWaveFx fx, float pt,
                                           PoseStack poseStack, MultiBufferSource.BufferSource buffers) {
        float p = Mth.clamp((fx.age + pt) / (float) fx.maxAge, 0.0F, 1.0F);
        float alpha = p < 0.15F ? (p / 0.15F) : (1.0F - (p - 0.15F) / 0.85F);
        Vec3 origin = new Vec3(fx.ox, fx.oy, fx.oz);
        Vec3 dir = new Vec3(fx.dx, fx.dy, fx.dz).normalize();
        Vec3 worldUp = Math.abs(dir.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 right = dir.cross(worldUp).normalize();
        Vec3 up = right.cross(dir).normalize();
        Quaternionf align = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                (float) dir.x, (float) dir.y, (float) dir.z);

        VertexConsumer solidVc = buffers.getBuffer(Phase4RenderType.PURE_COLOR_SOLID_BLADE);
        VertexConsumer pureVc = buffers.getBuffer(Phase4RenderType.PURE_COLOR_LIGHTNING);
        float headProg = Mth.clamp(p / 0.55F, 0.0F, 1.0F);
        Vec3 coneEnd = origin.add(dir.scale(fx.range * headProg));
        Matrix4f mat = poseStack.last().pose();
        emitCrossStrip(solidVc, mat, origin, coneEnd, right, up,
                0.08F, fx.empowered ? 0.52F : 0.40F, 34, 152, 186, toByte(alpha * 0.28F));
        emitCrossStrip(pureVc, mat, origin, coneEnd, right, up,
                0.04F, 0.12F, 168, 250, 255, toByte(alpha * 0.72F));

        float empScale = fx.empowered ? 1.24F : 1.0F;
        for (int k = 0; k < 6; k++) {
            float rp = Mth.clamp((p * 1.45F) - k * 0.11F, 0.0F, 1.0F);
            if (rp <= 0.01F) {
                continue;
            }
            float dist = (0.8F + rp * (fx.range - 0.8F));
            Vec3 center = origin.add(dir.scale(dist));
            float rad = (0.42F + rp * 1.95F) * empScale;
            float ringA = alpha * (1.0F - rp * 0.35F);

            poseStack.pushPose();
            poseStack.translate(center.x, center.y, center.z);
            poseStack.mulPose(align);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            emitOctagonRing(pureVc, poseStack.last().pose(), rad + 0.10F, 0.10F,
                    0.78F, 0.42F, 1.0F, ringA * 0.78F);
            emitOctagonRing(pureVc, poseStack.last().pose(), rad, 0.11F,
                    0.34F, 0.94F, 1.0F, ringA * 0.95F);
            if (fx.empowered) {
                emitOctagonRing(pureVc, poseStack.last().pose(), rad * 0.72F, 0.07F,
                        0.96F, 0.84F, 0.48F, ringA * 0.72F);
            }
            poseStack.popPose();
        }
    }

    // -----------------------------------------------------------------------
    // 3. 蚀鸣印记（实体实时跟踪双回声环 + 头顶菱形回声核）
    // -----------------------------------------------------------------------

    private static void renderEchoMarks(ClientLevel level, float pt,
                                        PoseStack poseStack, MultiBufferSource.BufferSource buffers) {
        if (ECHO_MARKS.isEmpty()) {
            return;
        }
        VertexConsumer pureVc = buffers.getBuffer(Phase4RenderType.PURE_COLOR_LIGHTNING);
        for (Map.Entry<Integer, EchoMarkState> entry : ECHO_MARKS.entrySet()) {
            Entity ent = level.getEntity(entry.getKey());
            if (ent == null || !ent.isAlive()) {
                continue;
            }
            EchoMarkState st = entry.getValue();
            int rem = st.maxAge - st.age;
            float fade = rem < 14 ? Mth.clamp(rem / 14.0F, 0.0F, 1.0F) : 1.0F;
            float t = st.age + pt;
            float pulse = 0.72F + 0.28F * Mth.sin(t * 0.45F);
            Vec3 pos = ent.getPosition(pt);
            float r = Math.max(0.68F, ent.getBbWidth() * 0.82F);
            double midY = ent.getBbHeight() * 0.56D;

            poseStack.pushPose();
            poseStack.translate(pos.x, pos.y, pos.z);

            poseStack.pushPose();
            poseStack.translate(0.0D, midY, 0.0D);
            poseStack.mulPose(Axis.YP.rotationDegrees(t * 9.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(26.0F));
            emitRing(pureVc, poseStack.last().pose(), r, 0.09F, 0.34F, 0.95F, 1.0F, 0.88F * fade * pulse);
            poseStack.popPose();

            poseStack.pushPose();
            poseStack.translate(0.0D, midY, 0.0D);
            poseStack.mulPose(Axis.YP.rotationDegrees(-t * 11.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(28.0F));
            emitRing(pureVc, poseStack.last().pose(), r * 0.88F, 0.08F, 0.82F, 0.42F, 1.0F, 0.82F * fade * pulse);
            poseStack.popPose();

            poseStack.pushPose();
            poseStack.translate(0.0D, ent.getBbHeight() + 0.45D + Mth.sin(t * 0.22F) * 0.08F, 0.0D);
            poseStack.mulPose(Axis.YP.rotationDegrees(t * 14.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(45.0F));
            emitSolidColorBox(pureVc, poseStack.last().pose(), 0.12F, 0.12F, 0.12F,
                    120, 246, 255, toByte(0.92F * fade * pulse));
            poseStack.popPose();

            poseStack.popPose();
        }
    }

    // -----------------------------------------------------------------------
    // 4. 二次回声连锁震荡（中心引爆波 + 锯齿亮青回声电弧）
    // -----------------------------------------------------------------------

    private static void renderEchoChain(EchoChainFx fx, float pt,
                                        PoseStack poseStack, MultiBufferSource.BufferSource buffers) {
        float p = Mth.clamp((fx.age + pt) / (float) fx.maxAge, 0.0F, 1.0F);
        float alpha = 1.0F - p * p;
        float ease = 1.0F - (1.0F - p) * (1.0F - p);
        VertexConsumer pureVc = buffers.getBuffer(Phase4RenderType.PURE_COLOR_LIGHTNING);

        if (fx.detonation) {
            poseStack.pushPose();
            poseStack.translate(fx.sx, fx.sy, fx.sz);
            emitRing(pureVc, poseStack.last().pose(), 0.40F + ease * 4.40F, 0.26F, 0.34F, 0.95F, 1.0F, alpha * 0.95F);
            poseStack.mulPose(Axis.XP.rotationDegrees(32.0F));
            emitRing(pureVc, poseStack.last().pose(), 0.35F + ease * 3.40F, 0.20F, 0.84F, 0.44F, 1.0F, alpha * 0.88F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(48.0F));
            emitRing(pureVc, poseStack.last().pose(), 0.30F + ease * 2.40F, 0.15F, 0.98F, 0.86F, 0.48F, alpha * 0.86F);
            poseStack.popPose();
        }

        Vec3 src = new Vec3(fx.sx, fx.sy, fx.sz);
        Vec3 dst = new Vec3(fx.tx, fx.ty, fx.tz);
        Vec3 delta = dst.subtract(src);
        double dist = delta.length();
        if (dist > 0.25D) {
            Vec3 dir = delta.scale(1.0D / dist);
            Vec3 worldUp = Math.abs(dir.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 right = dir.cross(worldUp).normalize();
            Vec3 up = right.cross(dir).normalize();

            Matrix4f mat = poseStack.last().pose();
            int segs = 6;
            Vec3 prev = src;
            int outerA = toByte(alpha * 0.90F);
            int coreA = toByte(alpha * 0.96F);
            for (int k = 1; k <= segs; k++) {
                float u = k / (float) segs;
                Vec3 cur = src.lerp(dst, u);
                if (k < segs) {
                    double jitter = Math.sin(u * Math.PI) * 0.32D;
                    double j1 = Math.sin((k * 2.7D + fx.sx + fx.tz) + (fx.age + pt) * 0.9D) * jitter;
                    double j2 = Math.cos((k * 3.3D + fx.sz - fx.tx) + (fx.age + pt) * 1.1D) * jitter * 0.7D;
                    cur = cur.add(right.scale(j1)).add(up.scale(j2));
                }
                emitCrossStrip(pureVc, mat, prev, cur, right, up, 0.075F, 0.075F, 72, 232, 255, outerA);
                emitCrossStrip(pureVc, mat, prev, cur, right, up, 0.032F, 0.032F, 224, 255, 255, coreA);
                prev = cur;
            }

            poseStack.pushPose();
            poseStack.translate(dst.x, dst.y, dst.z);
            emitRing(pureVc, poseStack.last().pose(), 0.28F + ease * 1.35F, 0.14F, 0.42F, 0.96F, 1.0F, alpha * 0.90F);
            poseStack.popPose();
        }
    }

    // -----------------------------------------------------------------------
    // 5. 死灵法杖强化：持续引导「蚀鸣死光」六层特效
    // -----------------------------------------------------------------------

    private static void renderResonantBeams(Minecraft mc, ClientLevel level, float pt,
                                            PoseStack poseStack, MultiBufferSource.BufferSource buffers) {
        if (ACTIVE_BEAMS.isEmpty()) {
            return;
        }
        VertexConsumer solidVc = buffers.getBuffer(Phase4RenderType.PURE_COLOR_SOLID_BLADE);
        VertexConsumer pureVc = buffers.getBuffer(Phase4RenderType.PURE_COLOR_LIGHTNING);
        boolean isFirstPerson = mc.options.getCameraType().isFirstPerson();

        for (Map.Entry<Integer, ResonantBeamState> entry : ACTIVE_BEAMS.entrySet()) {
            ResonantBeamState st = entry.getValue();
            Entity caster = level.getEntity(entry.getKey());
            if (caster == null || !caster.isAlive()) {
                continue;
            }
            float t = st.age + pt;
            float fadeIn = Mth.clamp(t / 3.0F, 0.0F, 1.0F);
            float fadeOut = st.fadeOut > 0 ? Mth.clamp(1.0F - (st.fadeOut + pt) / 4.0F, 0.0F, 1.0F) : 1.0F;
            float alpha = fadeIn * fadeOut;
            if (alpha <= 0.02F) {
                continue;
            }

            // 起点：优先按施法者当前眼位+持杖侧偏置平滑定位，第一人称防糊脸
            Vec3 eye = caster.getEyePosition(pt);
            Vec3 look = caster.getViewVector(pt).normalize();
            Vec3 worldUp = Math.abs(look.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 lookRight = look.cross(worldUp).normalize();
            Vec3 lookUp = lookRight.cross(look).normalize();
            boolean selfFp = isFirstPerson && caster == mc.player;
            Vec3 start = selfFp
                    ? eye.add(look.scale(0.55D)).add(lookRight.scale(0.28D)).add(lookUp.scale(-0.22D))
                    : eye.add(look.scale(0.50D)).add(lookRight.scale(0.24D)).add(lookUp.scale(-0.26D));

            Vec3 end = new Vec3(
                    Mth.lerp(pt, st.prevEx, st.ex),
                    Mth.lerp(pt, st.prevEy, st.ey),
                    Mth.lerp(pt, st.prevEz, st.ez)
            );
            Vec3 delta = end.subtract(start);
            double dist = delta.length();
            if (dist < 0.35D) {
                continue;
            }
            Vec3 dir = delta.scale(1.0D / dist);
            Vec3 beamUpRef = Math.abs(dir.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 right = dir.cross(beamUpRef).normalize();
            Vec3 up = right.cross(dir).normalize();
            Quaternionf align = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                    (float) dir.x, (float) dir.y, (float) dir.z);

            float pulse = 0.86F + 0.14F * Mth.sin(t * 1.65F);
            float shrink = fadeOut;

            // 层 1 & 层 2：幽青外雾柱 + 高频脉动极亮幽青白细芯
            Matrix4f mat = poseStack.last().pose();
            emitCrossStrip(solidVc, mat, start, end, right, up,
                    0.20F * shrink, 0.28F * shrink, 24, 134, 174, toByte(0.32F * alpha));
            emitCrossStrip(pureVc, mat, start, end, right, up,
                    0.075F * pulse * shrink, 0.095F * pulse * shrink, 182, 252, 255, toByte(0.95F * alpha));

            // 层 3：杖尖双层反向旋转八角聚焦环
            poseStack.pushPose();
            poseStack.translate(start.x, start.y, start.z);
            poseStack.mulPose(align);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(t * 16.0F));
            emitOctagonRing(pureVc, poseStack.last().pose(), 0.30F * shrink, 0.07F,
                    0.34F, 0.94F, 1.0F, 0.90F * alpha);
            poseStack.mulPose(Axis.YP.rotationDegrees(-t * 32.0F));
            emitOctagonRing(pureVc, poseStack.last().pose(), 0.21F * shrink, 0.055F,
                    0.82F, 0.44F, 1.0F, 0.85F * alpha);
            poseStack.popPose();

            // 层 4：双螺旋高速缠绕流光带（幽青 + 暗紫，180 度相位差）
            int helixSegs = Mth.clamp((int) Math.ceil(dist * 2.4D), 8, 44);
            double swirlRad = (st.shriekNight ? 0.27D : 0.22D) * shrink;
            for (int arm = 0; arm < 2; arm++) {
                double phase = arm * Math.PI - t * 0.58D;
                int cr = arm == 0 ? 82 : 196;
                int cg = arm == 0 ? 236 : 108;
                int cb = arm == 0 ? 255 : 255;
                int hAlpha = toByte((arm == 0 ? 0.86F : 0.78F) * alpha);
                Vec3 prevPt = start;
                for (int k = 1; k <= helixSegs; k++) {
                    double u = k / (double) helixSegs;
                    double dAlong = u * dist;
                    double theta = phase + dAlong * 1.45D;
                    double envRad = swirlRad * Math.sin(Math.min(1.0D, u * 4.0D) * Math.PI * 0.5D);
                    Vec3 curPt = start.add(dir.scale(dAlong))
                            .add(right.scale(Math.cos(theta) * envRad))
                            .add(up.scale(Math.sin(theta) * envRad));
                    if (k > 1) {
                        emitCrossStrip(pureVc, mat, prevPt, curPt, right, up,
                                0.036F * shrink, 0.036F * shrink, cr, cg, cb, hAlpha);
                    }
                    prevPt = curPt;
                }
            }

            // 层 5：沿光束每 2.6 格高速前冲的八角回声套环（尖啸之夜追加暗金内环）
            double ringSpacing = 2.6D;
            double scroll = (t * 0.55D) % ringSpacing;
            for (double d = 0.6D + scroll; d < dist - 0.35D; d += ringSpacing) {
                Vec3 rc = start.add(dir.scale(d));
                float uDist = (float) (d / dist);
                float rScale = (0.30F + 0.14F * Mth.sin(uDist * 8.0F - t * 0.6F)) * shrink;
                poseStack.pushPose();
                poseStack.translate(rc.x, rc.y, rc.z);
                poseStack.mulPose(align);
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                emitOctagonRing(pureVc, poseStack.last().pose(), rScale, 0.065F,
                        0.36F, 0.94F, 1.0F, 0.84F * alpha);
                if (st.shriekNight) {
                    emitOctagonRing(pureVc, poseStack.last().pose(), rScale * 0.72F, 0.045F,
                            0.96F, 0.84F, 0.46F, 0.72F * alpha);
                }
                poseStack.popPose();
            }

            // 层 6：命中墙体/目标末端的蚀鸣爆裂星芒 + 旋转菱晶
            poseStack.pushPose();
            poseStack.translate(end.x, end.y, end.z);
            float burst = (0.48F + 0.16F * Mth.sin(t * 1.4F)) * shrink;
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(t * 20.0F));
            emitOctagonRing(pureVc, poseStack.last().pose(), burst, 0.10F,
                    0.34F, 0.95F, 1.0F, 0.92F * alpha);
            poseStack.mulPose(Axis.XP.rotationDegrees(58.0F));
            emitOctagonRing(pureVc, poseStack.last().pose(), burst * 0.85F, 0.085F,
                    0.82F, 0.44F, 1.0F, 0.86F * alpha);
            poseStack.mulPose(Axis.ZP.rotationDegrees(62.0F));
            emitOctagonRing(pureVc, poseStack.last().pose(), burst * 0.72F, 0.07F,
                    0.98F, 0.86F, 0.48F, (st.shriekNight ? 0.82F : 0.54F) * alpha);
            poseStack.popPose();

            poseStack.mulPose(Axis.YP.rotationDegrees(-t * 18.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(45.0F));
            emitSolidColorBox(pureVc, poseStack.last().pose(),
                    0.13F * shrink, 0.13F * shrink, 0.13F * shrink,
                    196, 254, 255, toByte(0.95F * alpha));
            poseStack.popPose();
        }
    }

    // -----------------------------------------------------------------------
    // 原生几何绘制工具
    // -----------------------------------------------------------------------

    private static void emitRing(VertexConsumer vc, Matrix4f mat,
                                 float radius, float width,
                                 float r, float g, float b, float alpha) {
        emitNgonRing(vc, mat, radius, width, 24, r, g, b, alpha);
    }

    private static void emitOctagonRing(VertexConsumer vc, Matrix4f mat,
                                        float radius, float width,
                                        float r, float g, float b, float alpha) {
        emitNgonRing(vc, mat, radius, width, 8, r, g, b, alpha);
    }

    private static void emitNgonRing(VertexConsumer vc, Matrix4f mat,
                                     float radius, float width, int segs,
                                     float r, float g, float b, float alpha) {
        int a = toByte(alpha);
        if (a <= 1) {
            return;
        }
        int cr = toByte(r);
        int cg = toByte(g);
        int cb = toByte(b);
        float rIn = Math.max(0.02F, radius - width * 0.5F);
        float rOut = radius + width * 0.5F;
        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * Math.PI * 2.0D / segs);
            float a1 = (float) ((i + 1) * Math.PI * 2.0D / segs);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.vertex(mat, c0 * rIn, 0.0F, s0 * rIn).color(cr, cg, cb, a).endVertex();
            vc.vertex(mat, c0 * rOut, 0.0F, s0 * rOut).color(cr, cg, cb, a).endVertex();
            vc.vertex(mat, c1 * rOut, 0.0F, s1 * rOut).color(cr, cg, cb, a).endVertex();
            vc.vertex(mat, c1 * rIn, 0.0F, s1 * rIn).color(cr, cg, cb, a).endVertex();
        }
    }

    private static void emitCrossStrip(VertexConsumer vc, Matrix4f mat, Vec3 a, Vec3 b,
                                       Vec3 s1, Vec3 s2, float hw0, float hw1,
                                       int r, int g, int bCol, int alpha) {
        vc.vertex(mat, (float) (a.x - s1.x * hw0), (float) (a.y - s1.y * hw0), (float) (a.z - s1.z * hw0)).color(r, g, bCol, alpha).endVertex();
        vc.vertex(mat, (float) (a.x + s1.x * hw0), (float) (a.y + s1.y * hw0), (float) (a.z + s1.z * hw0)).color(r, g, bCol, alpha).endVertex();
        vc.vertex(mat, (float) (b.x + s1.x * hw1), (float) (b.y + s1.y * hw1), (float) (b.z + s1.z * hw1)).color(r, g, bCol, alpha).endVertex();
        vc.vertex(mat, (float) (b.x - s1.x * hw1), (float) (b.y - s1.y * hw1), (float) (b.z - s1.z * hw1)).color(r, g, bCol, alpha).endVertex();

        vc.vertex(mat, (float) (a.x - s2.x * hw0), (float) (a.y - s2.y * hw0), (float) (a.z - s2.z * hw0)).color(r, g, bCol, alpha).endVertex();
        vc.vertex(mat, (float) (a.x + s2.x * hw0), (float) (a.y + s2.y * hw0), (float) (a.z + s2.z * hw0)).color(r, g, bCol, alpha).endVertex();
        vc.vertex(mat, (float) (b.x + s2.x * hw1), (float) (b.y + s2.y * hw1), (float) (b.z + s2.z * hw1)).color(r, g, bCol, alpha).endVertex();
        vc.vertex(mat, (float) (b.x - s2.x * hw1), (float) (b.y - s2.y * hw1), (float) (b.z - s2.z * hw1)).color(r, g, bCol, alpha).endVertex();
    }

    private static void emitSolidColorBox(VertexConsumer vc, Matrix4f mat,
                                          float hx, float hy, float hz,
                                          int r, int g, int b, int a) {
        vc.vertex(mat, -hx, -hy, hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, hx, -hy, hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, hx, hy, hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, -hx, hy, hz).color(r, g, b, a).endVertex();

        vc.vertex(mat, hx, -hy, -hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, -hx, -hy, -hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, -hx, hy, -hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, hx, hy, -hz).color(r, g, b, a).endVertex();

        vc.vertex(mat, hx, -hy, hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, hx, -hy, -hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, hx, hy, -hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, hx, hy, hz).color(r, g, b, a).endVertex();

        vc.vertex(mat, -hx, -hy, -hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, -hx, -hy, hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, -hx, hy, hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, -hx, hy, -hz).color(r, g, b, a).endVertex();

        vc.vertex(mat, -hx, hy, hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, hx, hy, hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, hx, hy, -hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, -hx, hy, -hz).color(r, g, b, a).endVertex();

        vc.vertex(mat, -hx, -hy, -hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, hx, -hy, -hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, hx, -hy, hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, -hx, -hy, hz).color(r, g, b, a).endVertex();
    }

    private static int toByte(float v) {
        return Mth.clamp(Math.round(v * 255.0F), 0, 255);
    }

    // -----------------------------------------------------------------------
    // 状态结构体与自定义 RenderType
    // -----------------------------------------------------------------------

    private static final class MoonForgeFx {
        final double x, y, z;
        final int maxAge;
        int age;

        MoonForgeFx(double x, double y, double z, int maxAge) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.maxAge = maxAge;
        }
    }

    private static final class ResonantWaveFx {
        final double ox, oy, oz, dx, dy, dz;
        final float range;
        final boolean empowered;
        final int maxAge;
        int age;

        ResonantWaveFx(double ox, double oy, double oz, double dx, double dy, double dz,
                       float range, boolean empowered, int maxAge) {
            this.ox = ox;
            this.oy = oy;
            this.oz = oz;
            this.dx = dx;
            this.dy = dy;
            this.dz = dz;
            this.range = range;
            this.empowered = empowered;
            this.maxAge = maxAge;
        }
    }

    private static final class EchoChainFx {
        final double sx, sy, sz, tx, ty, tz;
        final boolean detonation;
        final int maxAge;
        int age;

        EchoChainFx(double sx, double sy, double sz, double tx, double ty, double tz,
                    boolean detonation, int maxAge) {
            this.sx = sx;
            this.sy = sy;
            this.sz = sz;
            this.tx = tx;
            this.ty = ty;
            this.tz = tz;
            this.detonation = detonation;
            this.maxAge = maxAge;
        }
    }

    private static final class EchoMarkState {
        final int maxAge;
        int age;

        EchoMarkState(int maxAge) {
            this.maxAge = maxAge;
        }
    }

    private static final class ResonantBeamState {
        double prevOx, prevOy, prevOz, prevEx, prevEy, prevEz;
        double ox, oy, oz, ex, ey, ez;
        boolean shriekNight;
        int ttl;
        int age;
        int fadeOut;

        ResonantBeamState(double ox, double oy, double oz, double ex, double ey, double ez,
                          boolean shriekNight, int ttl) {
            this.prevOx = this.ox = ox;
            this.prevOy = this.oy = oy;
            this.prevOz = this.oz = oz;
            this.prevEx = this.ex = ex;
            this.prevEy = this.ey = ey;
            this.prevEz = this.ez = ez;
            this.shriekNight = shriekNight;
            this.ttl = ttl;
        }

        void refresh(double ox, double oy, double oz, double ex, double ey, double ez,
                     boolean shriekNight, int ttl) {
            this.ox = ox;
            this.oy = oy;
            this.oz = oz;
            this.ex = ex;
            this.ey = ey;
            this.ez = ez;
            this.shriekNight = shriekNight;
            this.ttl = ttl;
            this.fadeOut = 0;
        }
    }

    private static final class Phase4RenderType extends RenderType {

        private static final RenderType PURE_COLOR_LIGHTNING = create(
                "goetyarcana_p4_pure_lightning",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                256,
                false,
                true,
                CompositeState.builder()
                        .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setCullState(NO_CULL)
                        .createCompositeState(false)
        );

        private static final RenderType PURE_COLOR_SOLID_BLADE = create(
                "goetyarcana_p4_solid_blade",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                256,
                false,
                true,
                CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .setCullState(NO_CULL)
                        .createCompositeState(false)
        );

        private Phase4RenderType(String name, VertexFormat fmt, VertexFormat.Mode mode, int bufSize,
                                 boolean affectsCrumbling, boolean sortOnUpload, Runnable setup, Runnable clear) {
            super(name, fmt, mode, bufSize, affectsCrumbling, sortOnUpload, setup, clear);
        }
    }
}
