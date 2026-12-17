package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.event.VoidSoulReworkVisuals;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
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
import com.mojang.math.Axis;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「虚空套 & 灵魂套体系加强」纯原生 3D 特效与原创音效渲染器（MC 1.20.1 / Forge）。
 *
 * <p>包含：裂界步空间裂隙与折痕、灵纱屏障六角灵盾、振翅闪避风切环、
 * 光翼俯冲 3D 音爆破风锥、苍穹坠击双层环形冲击波与飞羽气柱、灵魂箭溅射波、
 * 灵魂凤凰俯冲火莲环与逆命涅槃破茧光柱。</p>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class VoidSoulReworkFX {

    private static final List<RiftStepFx> RIFT_STEPS = new ArrayList<>();
    private static final List<RingBurstFx> RING_BURSTS = new ArrayList<>();
    private static final List<DiveShockwaveFx> DIVE_SHOCKWAVES = new ArrayList<>();
    private static final List<AerialDashFx> AERIAL_DASHES = new ArrayList<>();
    private static final List<RebirthPillarFx> REBIRTH_PILLARS = new ArrayList<>();
    private static final List<PhoenixLotusFx> PHOENIX_LOTUSES = new ArrayList<>();
    private static final List<VoidTrailFx> VOID_TRAILS = new ArrayList<>();
    private static final Map<Integer, DiveChargeState> DIVE_CHARGES = new ConcurrentHashMap<>();
    private static final Map<Integer, VoidPhaseState> VOID_PHASES = new ConcurrentHashMap<>();
    private static final Map<Integer, AerialDashState> AERIAL_DASH_STATES = new ConcurrentHashMap<>();

    private static final SoundEvent SFX_RIFT_STEP = SoundEvent.createVariableRangeEvent(
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "void_rift_step"));
    private static final SoundEvent SFX_VOID_PHASE = SoundEvent.createVariableRangeEvent(
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "void_phase_shift"));
    private static final SoundEvent SFX_AEGIS_CAST = SoundEvent.createVariableRangeEvent(
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "soul_aegis_cast"));
    private static final SoundEvent SFX_AERIAL_DASH = SoundEvent.createVariableRangeEvent(
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "soul_aerial_dash"));
    private static final SoundEvent SFX_DIVE_WHOOSH = SoundEvent.createVariableRangeEvent(
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "soul_dive_whoosh"));
    private static final SoundEvent SFX_DIVE_IMPACT = SoundEvent.createVariableRangeEvent(
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "soul_dive_impact"));
    private static final SoundEvent SFX_PHOENIX_CRY = SoundEvent.createVariableRangeEvent(
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "soul_phoenix_cry"));

    static {
        bindSinks();
    }

    private VoidSoulReworkFX() {
    }

    /** 显式初始化入口，确保 FMLClientSetupEvent 时回调绑定就绪。 */
    public static void init() {
        bindSinks();
    }

    public static boolean isVoidPhasing(int playerId) {
        return VOID_PHASES.containsKey(playerId);
    }

    public static float getVoidPhaseSpeedRatio(int playerId) {
        VoidPhaseState st = VOID_PHASES.get(playerId);
        return st != null ? st.speedRatio : 0.0F;
    }

    public static int getVoidPhaseAge(int playerId) {
        VoidPhaseState st = VOID_PHASES.get(playerId);
        return st != null ? st.age : 0;
    }

    public static boolean isSoulDiving(int playerId) {
        return DIVE_CHARGES.containsKey(playerId);
    }

    public static float getSoulDiveIntensity(int playerId) {
        DiveChargeState st = DIVE_CHARGES.get(playerId);
        return st != null ? st.intensity : 0.0F;
    }

    public static boolean isSoulAerialDashing(int playerId) {
        return AERIAL_DASH_STATES.containsKey(playerId);
    }

    public static float getSoulAerialDashProgress(int playerId) {
        AerialDashState st = AERIAL_DASH_STATES.get(playerId);
        if (st == null || st.maxAge <= 0) {
            return -1.0F;
        }
        return Mth.clamp(st.age / (float) st.maxAge, 0.0F, 1.0F);
    }

    private static void bindSinks() {
        VoidSoulReworkVisuals.bindClientSinks(
                (pid, ox, oy, oz, dx, dy, dz, col) -> runOnMainThread(
                        () -> handleRiftStep(ox, oy, oz, dx, dy, dz, col)),
                (pid, x, y, z) -> runOnMainThread(() -> handleSoulAegis(x, y, z)),
                (pid, x, y, z, vx, vy, vz) -> runOnMainThread(
                        () -> handleSoulAerialDash(pid, x, y, z, vx, vy, vz)),
                (pid, active, intensity) -> runOnMainThread(
                        () -> handleDiveCharge(pid, active, intensity)),
                (x, y, z, rad, air) -> runOnMainThread(
                        () -> handleDiveShockwave(x, y, z, rad, air)),
                (x, y, z, wrath) -> runOnMainThread(
                        () -> handleSoulArrowSplash(x, y, z, wrath)),
                (x, y, z, rad) -> runOnMainThread(
                        () -> handlePhoenixSwoop(x, y, z, rad)),
                (pid, x, y, z) -> runOnMainThread(
                        () -> handleSoulFormRebirth(x, y, z))
        );
        VoidSoulReworkVisuals.bindExtendedSinks(
                (pid, active, speedRatio) -> runOnMainThread(
                        () -> handleVoidPhase(pid, active, speedRatio)),
                (pid, x, y, z) -> runOnMainThread(
                        () -> handleSoulWingGuardBlock(x, y, z))
        );
    }

    private static void runOnMainThread(Runnable task) {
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

    private static void playLocalSound(SoundEvent customEvent, SoundEvent fallback,
                                       double x, double y, double z, float vol, float pitch) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        try {
            level.playLocalSound(x, y, z, customEvent, SoundSource.PLAYERS, vol, pitch, false);
        } catch (Throwable ignored) {
            level.playLocalSound(x, y, z, fallback, SoundSource.PLAYERS, vol, pitch, false);
        }
    }

    // ---------------------------------------------------------------- Sinks 回调处理

    private static void handleRiftStep(double ox, double oy, double oz,
                                       double dx, double dy, double dz, boolean inCollapse) {
        synchronized (RIFT_STEPS) {
            RIFT_STEPS.add(new RiftStepFx(ox, oy, oz, dx, dy, dz, inCollapse, 12));
        }
        playLocalSound(SFX_RIFT_STEP, SoundEvents.ENDERMAN_TELEPORT,
                dx, dy + 0.8D, dz, 0.95F, inCollapse ? 1.18F : 1.02F);
    }

    private static void handleSoulAegis(double x, double y, double z) {
        synchronized (RING_BURSTS) {
            // 灵纱屏障：外扩贴地震退环 + 贴身六角晶盾环
            RING_BURSTS.add(new RingBurstFx(x, y, z, 3.3F, 12,
                    0.35F, 0.90F, 1.0F, 0.88F, 6, true, true));
            RING_BURSTS.add(new RingBurstFx(x, y + 0.95D, z, 1.45F, 16,
                    0.75F, 0.98F, 1.0F, 0.92F, 6, false, false));
        }
        playLocalSound(SFX_AEGIS_CAST, SoundEvents.SHIELD_BLOCK, x, y + 0.8D, z, 0.95F, 1.12F);
    }

    private static void handleSoulAerialDash(int playerId, double x, double y, double z,
                                             double vx, double vy, double vz) {
        Vec3 dir = new Vec3(vx, vy, vz);
        if (dir.lengthSqr() < 1.0E-6D) {
            dir = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            dir = dir.normalize();
        }
        synchronized (AERIAL_DASHES) {
            AERIAL_DASHES.add(new AerialDashFx(playerId, x, y, z, dir.x, dir.y, dir.z, 16));
        }
        if (playerId >= 0) {
            AERIAL_DASH_STATES.put(playerId, new AerialDashState(16));
        }
        playLocalSound(SFX_AERIAL_DASH, SoundEvents.PHANTOM_FLAP, x, y, z, 0.90F, 1.24F);
    }

    private static void handleDiveCharge(int playerId, boolean active, float intensity) {
        if (!active) {
            DIVE_CHARGES.remove(playerId);
            return;
        }
        boolean isNew = !DIVE_CHARGES.containsKey(playerId);
        DIVE_CHARGES.put(playerId, new DiveChargeState(
                Mth.clamp(intensity, 0.2F, 1.5F),
                VoidSoulReworkVisuals.DEFAULT_DIVE_CHARGE_TTL_TICKS));
        if (isNew) {
            ClientLevel level = Minecraft.getInstance().level;
            Entity ent = level != null ? level.getEntity(playerId) : null;
            if (ent != null) {
                playLocalSound(SFX_DIVE_WHOOSH, SoundEvents.ELYTRA_FLYING,
                        ent.getX(), ent.getY(), ent.getZ(), 0.72F, 1.08F);
            }
        }
    }

    private static void handleDiveShockwave(double x, double y, double z, float radius, boolean airborneHit) {
        float safeRad = Mth.clamp(radius, 3.0F, 8.5F);
        synchronized (DIVE_SHOCKWAVES) {
            DIVE_SHOCKWAVES.add(new DiveShockwaveFx(x, y, z, safeRad, airborneHit, 18));
        }
        playLocalSound(SFX_DIVE_IMPACT, SoundEvents.GENERIC_EXPLODE,
                x, y, z, 1.05F, airborneHit ? 1.25F : 0.95F);
    }

    private static void handleSoulArrowSplash(double x, double y, double z, boolean wrathEmpowered) {
        synchronized (RING_BURSTS) {
            RING_BURSTS.add(new RingBurstFx(x, y, z, wrathEmpowered ? 2.6F : 2.2F, 10,
                    wrathEmpowered ? 0.55F : 0.35F,
                    wrathEmpowered ? 0.95F : 0.86F,
                    1.0F, 0.85F, 12, false, true));
        }
    }

    private static void handlePhoenixSwoop(double x, double y, double z, float radius) {
        float safeRad = Mth.clamp(radius, 2.2F, 5.5F);
        synchronized (PHOENIX_LOTUSES) {
            PHOENIX_LOTUSES.add(new PhoenixLotusFx(x, y, z, safeRad, 22));
        }
        playLocalSound(SFX_PHOENIX_CRY, SoundEvents.BLAZE_SHOOT, x, y + 0.6D, z, 0.85F, 1.15F);
    }

    private static void handleSoulFormRebirth(double x, double y, double z) {
        synchronized (REBIRTH_PILLARS) {
            REBIRTH_PILLARS.add(new RebirthPillarFx(x, y, z, 28));
        }
        playLocalSound(SFX_PHOENIX_CRY, SoundEvents.TOTEM_USE, x, y + 1.0D, z, 1.05F, 0.98F);
    }

    private static void handleVoidPhase(int playerId, boolean active, float speedRatio) {
        if (!active) {
            VOID_PHASES.remove(playerId);
            return;
        }
        boolean isNew = !VOID_PHASES.containsKey(playerId);
        VOID_PHASES.put(playerId, new VoidPhaseState(
                Mth.clamp(speedRatio, 0.25F, 1.2F),
                VoidSoulReworkVisuals.DEFAULT_VOID_PHASE_TTL_TICKS));
        if (isNew) {
            ClientLevel level = Minecraft.getInstance().level;
            Entity ent = level != null ? level.getEntity(playerId) : null;
            if (ent != null) {
                playLocalSound(SFX_VOID_PHASE, SoundEvents.ENDERMAN_TELEPORT,
                        ent.getX(), ent.getY() + 0.4D, ent.getZ(), 0.78F, 0.78F);
                synchronized (RING_BURSTS) {
                    RING_BURSTS.add(new RingBurstFx(ent.getX(), ent.getY(), ent.getZ(),
                            1.85F, 10, 0.64F, 0.26F, 1.0F, 0.82F, 12, false, true));
                }
            }
        }
    }

    private static void handleSoulWingGuardBlock(double x, double y, double z) {
        synchronized (RING_BURSTS) {
            RING_BURSTS.add(new RingBurstFx(x, y + 0.90D, z, 1.65F, 8,
                    0.96F, 0.86F, 0.48F, 0.90F, 6, false, false));
        }
        playLocalSound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundEvents.AMETHYST_BLOCK_CHIME,
                x, y + 0.9D, z, 0.65F, 1.45F);
    }

    // ---------------------------------------------------------------- Tick 更新与清理

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        synchronized (RIFT_STEPS) {
            tickList(RIFT_STEPS);
        }
        synchronized (RING_BURSTS) {
            tickList(RING_BURSTS);
        }
        synchronized (DIVE_SHOCKWAVES) {
            tickList(DIVE_SHOCKWAVES);
        }
        synchronized (AERIAL_DASHES) {
            tickList(AERIAL_DASHES);
        }
        synchronized (REBIRTH_PILLARS) {
            tickList(REBIRTH_PILLARS);
        }
        synchronized (PHOENIX_LOTUSES) {
            tickList(PHOENIX_LOTUSES);
        }
        synchronized (VOID_TRAILS) {
            tickList(VOID_TRAILS);
        }
        Iterator<Map.Entry<Integer, DiveChargeState>> it = DIVE_CHARGES.entrySet().iterator();
        while (it.hasNext()) {
            DiveChargeState st = it.next().getValue();
            st.ttl--;
            st.age++;
            if (st.ttl <= 0) {
                it.remove();
            }
        }
        Iterator<Map.Entry<Integer, AerialDashState>> dashIt = AERIAL_DASH_STATES.entrySet().iterator();
        while (dashIt.hasNext()) {
            AerialDashState st = dashIt.next().getValue();
            st.age++;
            if (st.age >= st.maxAge) {
                dashIt.remove();
            }
        }
        ClientLevel level = Minecraft.getInstance().level;
        Iterator<Map.Entry<Integer, VoidPhaseState>> vpIt = VOID_PHASES.entrySet().iterator();
        while (vpIt.hasNext()) {
            Map.Entry<Integer, VoidPhaseState> entry = vpIt.next();
            VoidPhaseState st = entry.getValue();
            st.ttl--;
            st.age++;
            if (st.ttl <= 0) {
                vpIt.remove();
                continue;
            }
            if (level != null && st.age % 2 == 0) {
                Entity ent = level.getEntity(entry.getKey());
                if (ent != null && ent.isAlive()) {
                    synchronized (VOID_TRAILS) {
                        VOID_TRAILS.add(new VoidTrailFx(ent.getX(), ent.getY(), ent.getZ(), 10));
                    }
                }
            }
        }
    }

    private static <T extends AgedFx> void tickList(List<T> list) {
        Iterator<T> it = list.iterator();
        while (it.hasNext()) {
            T item = it.next();
            item.age++;
            if (item.age >= item.maxAge) {
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clearAll();
        VoidSoulReworkVisuals.clearClientCaches();
    }

    public static void clearAll() {
        synchronized (RIFT_STEPS) {
            RIFT_STEPS.clear();
        }
        synchronized (RING_BURSTS) {
            RING_BURSTS.clear();
        }
        synchronized (DIVE_SHOCKWAVES) {
            DIVE_SHOCKWAVES.clear();
        }
        synchronized (AERIAL_DASHES) {
            AERIAL_DASHES.clear();
        }
        synchronized (REBIRTH_PILLARS) {
            REBIRTH_PILLARS.clear();
        }
        synchronized (PHOENIX_LOTUSES) {
            PHOENIX_LOTUSES.clear();
        }
        synchronized (VOID_TRAILS) {
            VOID_TRAILS.clear();
        }
        DIVE_CHARGES.clear();
        VOID_PHASES.clear();
        AERIAL_DASH_STATES.clear();
    }

    // ---------------------------------------------------------------- 世界空间 3D 渲染

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        PoseStack poseStack = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        float partial = event.getPartialTick();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);

        VertexConsumer solidVc = buffers.getBuffer(ReworkRenderTypes.PURE_TRANSLUCENT);
        VertexConsumer lightVc = buffers.getBuffer(ReworkRenderTypes.PURE_LIGHTNING);
        renderRiftSteps(poseStack, lightVc, partial);
        renderRingBursts(poseStack, lightVc, partial);
        renderDiveShockwaves(poseStack, lightVc, partial);
        renderAerialDashes(mc, poseStack, solidVc, lightVc, partial);
        renderDiveCones(mc, poseStack, solidVc, lightVc, partial);
        renderRebirthPillars(poseStack, lightVc, partial);
        renderPhoenixLotuses(poseStack, lightVc, partial);
        renderVoidPhases(mc.level, poseStack, lightVc, partial);
        renderVoidTrails(poseStack, lightVc, partial);

        poseStack.popPose();

        // 在未平移 poseStack 上统一绘制所有贴地环形法阵（防止双重偏移与薄雪截断）
        renderAllGroundRings(mc.level, poseStack, cam, lightVc, partial);

        buffers.endBatch(ReworkRenderTypes.PURE_TRANSLUCENT);
        buffers.endBatch(ReworkRenderTypes.PURE_LIGHTNING);
    }

    private static void renderAllGroundRings(ClientLevel level, PoseStack poseStack, Vec3 cam,
                                             VertexConsumer lightVc, float partial) {
        List<RiftStepFx> riftSnap;
        synchronized (RIFT_STEPS) {
            riftSnap = RIFT_STEPS.isEmpty() ? List.of() : new ArrayList<>(RIFT_STEPS);
        }
        for (RiftStepFx fx : riftSnap) {
            float t = Mth.clamp((fx.age + partial) / fx.maxAge, 0.0F, 1.0F);
            float alpha = (1.0F - t) * (1.0F - t);
            float r = fx.inCollapse ? 0.85F : 0.65F;
            float g = fx.inCollapse ? 0.50F : 0.28F;
            float b = 1.0F;
            float radOuter = 0.45F + 2.35F * easeOut(t);
            GroundSigilRenderHelper.emitTerrainFittedColorRing(level, poseStack, cam, lightVc,
                    fx.dx, fx.dy, fx.dz, radOuter * 0.82F, radOuter, 16, 1.0F, 0.0F, 0.055D,
                    r, g, b, alpha * 0.78F);
            GroundSigilRenderHelper.emitTerrainFittedColorRing(level, poseStack, cam, lightVc,
                    fx.dx, fx.dy, fx.dz, radOuter * 0.42F, radOuter * 0.54F, 12, 1.0F, 0.0F, 0.075D,
                    0.96F, 0.86F, 1.0F, alpha * 0.85F);
        }

        List<RingBurstFx> burstSnap;
        synchronized (RING_BURSTS) {
            burstSnap = RING_BURSTS.isEmpty() ? List.of() : new ArrayList<>(RING_BURSTS);
        }
        for (RingBurstFx fx : burstSnap) {
            if (!fx.groundFitted) {
                continue;
            }
            float t = Mth.clamp((fx.age + partial) / fx.maxAge, 0.0F, 1.0F);
            float ease = easeOut(t);
            float alpha = fx.baseAlpha * (1.0F - t);
            float rOuter = Mth.lerp(ease, 0.35F, fx.maxRadius);
            float rInner = Math.max(0.05F, rOuter - (fx.thickWave ? 0.55F : 0.30F) * (1.0F - 0.35F * t));
            GroundSigilRenderHelper.emitTerrainFittedColorRing(level, poseStack, cam, lightVc,
                    fx.x, fx.y, fx.z, rInner, rOuter, fx.segments, 1.0F, 0.0F, 0.06D,
                    fx.r, fx.g, fx.b, alpha);
        }

        List<DiveShockwaveFx> diveSnap;
        synchronized (DIVE_SHOCKWAVES) {
            diveSnap = DIVE_SHOCKWAVES.isEmpty() ? List.of() : new ArrayList<>(DIVE_SHOCKWAVES);
        }
        for (DiveShockwaveFx fx : diveSnap) {
            if (fx.airborneHit) {
                continue;
            }
            float t = Mth.clamp((fx.age + partial) / fx.maxAge, 0.0F, 1.0F);
            float ease = easeOut(t);
            float alpha = (1.0F - t) * (1.0F - 0.4F * t);
            float outerR = Mth.lerp(ease, 0.65F, fx.radius);
            float innerR = Math.max(0.1F, outerR - 0.85F * (1.0F - 0.3F * t));
            GroundSigilRenderHelper.emitTerrainFittedSlopedRing(level, poseStack, cam, lightVc,
                    fx.x, fx.y, fx.z, innerR, outerR, 0.55F * (1.0F - t), 24, 0.055D,
                    0.24F, 0.82F, 1.0F, alpha * 0.88F);
            float crestR = Mth.lerp(ease, 0.35F, fx.radius * 0.68F);
            GroundSigilRenderHelper.emitTerrainFittedColorRing(level, poseStack, cam, lightVc,
                    fx.x, fx.y, fx.z, Math.max(0.08F, crestR - 0.34F), crestR, 24, 1.0F, 0.0F, 0.085D,
                    1.00F, 0.88F, 0.42F, alpha * 0.88F);
        }

        List<RebirthPillarFx> rebirthSnap;
        synchronized (REBIRTH_PILLARS) {
            rebirthSnap = REBIRTH_PILLARS.isEmpty() ? List.of() : new ArrayList<>(REBIRTH_PILLARS);
        }
        for (RebirthPillarFx fx : rebirthSnap) {
            float t = Mth.clamp((fx.age + partial) / fx.maxAge, 0.0F, 1.0F);
            float alpha = (1.0F - t) * (1.0F - 0.35F * t);
            float ease = easeOut(t);
            float rad = Mth.lerp(ease, 0.6F, 4.2F);
            GroundSigilRenderHelper.emitTerrainFittedColorRing(level, poseStack, cam, lightVc,
                    fx.x, fx.y, fx.z, Math.max(0.1F, rad - 0.55F), rad, 20, 1.0F, 0.0F, 0.06D,
                    0.40F, 0.93F, 1.0F, alpha * 0.85F);
            GroundSigilRenderHelper.emitTerrainFittedColorRing(level, poseStack, cam, lightVc,
                    fx.x, fx.y, fx.z, Math.max(0.1F, rad * 0.65F - 0.35F), rad * 0.65F, 16, 1.0F, 0.0F, 0.085D,
                    1.0F, 0.85F, 0.45F, alpha * 0.90F);
        }

        List<PhoenixLotusFx> lotusSnap;
        synchronized (PHOENIX_LOTUSES) {
            lotusSnap = PHOENIX_LOTUSES.isEmpty() ? List.of() : new ArrayList<>(PHOENIX_LOTUSES);
        }
        for (PhoenixLotusFx fx : lotusSnap) {
            float t = Mth.clamp((fx.age + partial) / fx.maxAge, 0.0F, 1.0F);
            float ease = easeOut(t);
            float alpha = (1.0F - t) * (1.0F - 0.25F * t);
            float rad = Mth.lerp(ease, 0.55F, fx.radius);
            GroundSigilRenderHelper.emitTerrainFittedColorRing(level, poseStack, cam, lightVc,
                    fx.x, fx.y, fx.z, Math.max(0.08F, rad - 0.22F), rad, 20, 1.0F, 0.0F, 0.055D,
                    0.12F, 0.72F, 0.96F, alpha * 0.55F);
        }

        for (Map.Entry<Integer, VoidPhaseState> entry : VOID_PHASES.entrySet()) {
            Entity ent = level.getEntity(entry.getKey());
            if (ent == null || !ent.isAlive()) {
                continue;
            }
            VoidPhaseState st = entry.getValue();
            double px = Mth.lerp(partial, ent.xo, ent.getX());
            double py = Mth.lerp(partial, ent.yo, ent.getY());
            double pz = Mth.lerp(partial, ent.zo, ent.getZ());
            float alpha = Mth.clamp(0.42F + 0.28F * st.speedRatio, 0.35F, 0.72F);
            GroundSigilRenderHelper.emitTerrainFittedColorRing(level, poseStack, cam, lightVc,
                    px, py, pz, 0.72F, 0.96F, 12, 1.0F, 0.0F, 0.06D,
                    0.56F, 0.18F, 0.94F, alpha * 0.65F);
            GroundSigilRenderHelper.emitTerrainFittedColorRing(level, poseStack, cam, lightVc,
                    px, py, pz, 0.38F, 0.52F, 8, 1.0F, 0.0F, 0.095D,
                    0.86F, 0.66F, 1.0F, alpha * 0.75F);
        }

        List<VoidTrailFx> trailSnap;
        synchronized (VOID_TRAILS) {
            trailSnap = VOID_TRAILS.isEmpty() ? List.of() : new ArrayList<>(VOID_TRAILS);
        }
        for (VoidTrailFx fx : trailSnap) {
            float t = Mth.clamp((fx.age + partial) / fx.maxAge, 0.0F, 1.0F);
            float alpha = (1.0F - t) * 0.52F;
            float rOuter = 0.48F * (1.0F - 0.45F * t);
            GroundSigilRenderHelper.emitTerrainFittedColorRing(level, poseStack, cam, lightVc,
                    fx.x, fx.y, fx.z, rOuter * 0.55F, rOuter, 8, 1.0F, 0.0F, 0.055D,
                    0.52F, 0.20F, 0.90F, alpha);
        }
    }

    private static void renderRiftSteps(PoseStack ps, VertexConsumer vc, float partial) {
        List<RiftStepFx> snap;
        synchronized (RIFT_STEPS) {
            if (RIFT_STEPS.isEmpty()) {
                return;
            }
            snap = new ArrayList<>(RIFT_STEPS);
        }
        Matrix4f mat = ps.last().pose();
        for (RiftStepFx fx : snap) {
            float t = Mth.clamp((fx.age + partial) / fx.maxAge, 0.0F, 1.0F);
            float alpha = (1.0F - t) * (1.0F - t);
            float r = fx.inCollapse ? 0.85F : 0.65F;
            float g = fx.inCollapse ? 0.50F : 0.28F;
            float b = 1.0F;

            // 1) 起点立体菱形裂隙 + 虚影竖片
            float riftH = 1.85F * (1.0F - 0.6F * t);
            float riftW = 0.42F * (1.0F - t);
            addVerticalDiamondSlice(mat, vc, fx.ox, fx.oy + 1.0D, fx.oz, riftW, riftH,
                    0.96F, 0.85F, 1.0F, alpha * 0.85F);
            addVerticalDiamondSlice(mat, vc, fx.ox, fx.oy + 1.0D, fx.oz, riftW * 1.45F, riftH * 1.05F,
                    r, g, b, alpha * 0.45F);

            // 2) 起点到终点的空间折痕流带（两条正交斜切带）
            addBeamRibbon(mat, vc,
                    fx.ox, fx.oy + 0.95D, fx.oz,
                    fx.dx, fx.dy + 0.95D, fx.dz,
                    0.22F * (1.0F - t), r, g, b, alpha * 0.72F);
            addBeamRibbon(mat, vc,
                    fx.ox, fx.oy + 0.95D, fx.oz,
                    fx.dx, fx.dy + 0.95D, fx.dz,
                    0.09F * (1.0F - t), 0.98F, 0.92F, 1.0F, alpha * 0.92F);

            // 3) 落点地面双层紫曜石星纹扩散波纹已移至 renderAllGroundRings 贴地绘制
        }
    }

    private static void renderRingBursts(PoseStack ps, VertexConsumer vc, float partial) {
        List<RingBurstFx> snap;
        synchronized (RING_BURSTS) {
            if (RING_BURSTS.isEmpty()) {
                return;
            }
            snap = new ArrayList<>(RING_BURSTS);
        }
        Matrix4f mat = ps.last().pose();
        for (RingBurstFx fx : snap) {
            if (fx.groundFitted) {
                continue;
            }
            float t = Mth.clamp((fx.age + partial) / fx.maxAge, 0.0F, 1.0F);
            float ease = easeOut(t);
            float alpha = fx.baseAlpha * (1.0F - t);
            float rOuter = Mth.lerp(ease, 0.35F, fx.maxRadius);
            float rInner = Math.max(0.05F, rOuter - (fx.thickWave ? 0.55F : 0.30F) * (1.0F - 0.35F * t));
            addGroundRing(mat, vc, fx.x, fx.y, fx.z, rInner, rOuter, fx.segments,
                    fx.r, fx.g, fx.b, alpha);
        }
    }

    private static void renderDiveShockwaves(PoseStack ps, VertexConsumer vc, float partial) {
        List<DiveShockwaveFx> snap;
        synchronized (DIVE_SHOCKWAVES) {
            if (DIVE_SHOCKWAVES.isEmpty()) {
                return;
            }
            snap = new ArrayList<>(DIVE_SHOCKWAVES);
        }
        Matrix4f mat = ps.last().pose();
        for (DiveShockwaveFx fx : snap) {
            float t = Mth.clamp((fx.age + partial) / fx.maxAge, 0.0F, 1.0F);
            float ease = easeOut(t);
            float alpha = (1.0F - t) * (1.0F - 0.4F * t);

            // 非浮空命中时，地面双层冲击环已移至 renderAllGroundRings 自适应贴地；仅空中命中保留空中圆环
            if (fx.airborneHit) {
                float outerR = Mth.lerp(ease, 0.65F, fx.radius);
                float innerR = Math.max(0.1F, outerR - 0.85F * (1.0F - 0.3F * t));
                addSlopedShockRing(mat, vc, fx.x, fx.y + 0.08D, fx.z, innerR, outerR, 0.55F * (1.0F - t),
                        24, 0.24F, 0.82F, 1.0F, alpha * 0.88F);

                float crestR = Mth.lerp(ease, 0.35F, fx.radius * 0.68F);
                addGroundRing(mat, vc, fx.x, fx.y + 0.14D, fx.z, Math.max(0.08F, crestR - 0.34F), crestR,
                        24, 1.00F, 0.88F, 0.42F, alpha * 0.88F);
            }

            // 3) 中央垂直半透明灵羽气柱（非浮空撞击时贴地升腾）
            float colH = (fx.airborneHit ? 2.4F : 4.2F) * (0.45F + 0.55F * ease);
            float colR = 0.62F * (1.0F - 0.65F * t);
            addVerticalCylinder(mat, vc, fx.x, fx.y, fx.z, colR, colH, 10,
                    0.48F, 0.94F, 1.0F, alpha * 0.52F);

            // 4) 16 枚青金交替放射飞羽碎片
            int shards = 16;
            for (int i = 0; i < shards; i++) {
                double ang = (Math.PI * 2.0D * i) / shards + t * 0.35D;
                double dist = Mth.lerp(ease, 0.5D, fx.radius * 0.92D);
                double sx = fx.x + Math.cos(ang) * dist;
                double sz = fx.z + Math.sin(ang) * dist;
                double sy = fx.y + 0.35D + Math.sin(t * Math.PI) * (0.9D + (i % 3) * 0.35D);
                boolean gold = (i % 3 == 0);
                addVerticalDiamondSlice(mat, vc, sx, sy, sz, 0.13F, 0.32F * (1.0F - t),
                        gold ? 1.00F : 0.38F,
                        gold ? 0.86F : 0.93F,
                        gold ? 0.38F : 1.00F,
                        alpha * 0.86F);
            }
        }
    }

    private static void renderAerialDashes(Minecraft mc, PoseStack ps,
                                           VertexConsumer solidVc, VertexConsumer lightVc, float partial) {
        List<AerialDashFx> snap;
        synchronized (AERIAL_DASHES) {
            if (AERIAL_DASHES.isEmpty()) {
                return;
            }
            snap = new ArrayList<>(AERIAL_DASHES);
        }
        for (AerialDashFx fx : snap) {
            float t = Mth.clamp((fx.age + partial) / fx.maxAge, 0.0F, 1.0F);
            float ease = easeOut(t);
            float alpha = (1.0F - t) * (1.0F - 0.25F * t);
            Vec3 dir = new Vec3(fx.dx, fx.dy, fx.dz);
            if (dir.lengthSqr() < 1.0E-6D) {
                dir = new Vec3(0.0D, 0.0D, 1.0D);
            } else {
                dir = dir.normalize();
            }
            boolean firstPersonSelf = (mc.player != null && fx.playerId == mc.player.getId()
                    && mc.options.getCameraType().isFirstPerson());
            float fpMul = firstPersonSelf ? 0.52F : 1.0F;

            // 1) 起点双层定向扩散风切环：外层灵青快扩风环 + 内层锐利圣金免疫护环
            double ox = fx.x;
            double oy = fx.y + 0.95D;
            double oz = fx.z;
            float outerR = 0.45F + 2.15F * ease;
            float innerR = 0.30F + 1.45F * ease;
            Matrix4f worldMat = ps.last().pose();
            addOrientedRing(worldMat, lightVc, ox, oy, oz, dir.x, dir.y, dir.z,
                    Math.max(0.1F, outerR - 0.24F), outerR, 18,
                    0.34F, 0.92F, 1.0F, alpha * 0.85F * fpMul);
            addOrientedRing(worldMat, lightVc, ox + dir.x * 0.22D, oy + dir.y * 0.22D, oz + dir.z * 0.22D,
                    dir.x, dir.y, dir.z,
                    Math.max(0.08F, innerR - 0.16F), innerR, 16,
                    1.0F, 0.86F, 0.38F, alpha * 0.82F * fpMul);

            // 2) 实时跟随玩家本体绘制：随身免疫风切环 + 加长加宽左右对称 V 字双翼风刃切带 + 12 枚螺旋飞羽菱片
            Entity ent = mc.level != null ? mc.level.getEntity(fx.playerId) : null;
            double px = ox;
            double py = oy;
            double pz = oz;
            Vec3 curDir = dir;
            if (ent != null && ent.isAlive()) {
                px = Mth.lerp(partial, ent.xo, ent.getX());
                py = Mth.lerp(partial, ent.yo, ent.getY()) + ent.getBbHeight() * 0.52D;
                pz = Mth.lerp(partial, ent.zo, ent.getZ());
                Vec3 vel = ent.getDeltaMovement();
                if (vel.lengthSqr() > 0.02D) {
                    curDir = vel.normalize();
                } else {
                    Vec3 look = ent.getLookAngle();
                    if (look.lengthSqr() > 1.0E-5D) {
                        curDir = look.normalize();
                    }
                }
            }

            // 随身轻盈冰青/圣金免疫风切环（环绕腰胸不遮视野）
            float bodyRingR = 1.05F + 0.20F * ease;
            double bodyRingFwd = firstPersonSelf ? 1.45D : 0.28D;
            float ringAlphaMul = firstPersonSelf ? 0.36F : 0.82F;
            addOrientedRing(worldMat, lightVc,
                    px + curDir.x * bodyRingFwd, py + curDir.y * bodyRingFwd, pz + curDir.z * bodyRingFwd,
                    curDir.x, curDir.y, curDir.z,
                    bodyRingR - 0.10F, bodyRingR, 20,
                    0.52F, 0.96F, 1.0F, alpha * ringAlphaMul);
            addOrientedRing(worldMat, lightVc,
                    px + curDir.x * (bodyRingFwd + 0.14D), py + curDir.y * (bodyRingFwd + 0.14D), pz + curDir.z * (bodyRingFwd + 0.14D),
                    curDir.x, curDir.y, curDir.z,
                    bodyRingR - 0.16F, bodyRingR - 0.08F, 18,
                    1.00F, 0.88F, 0.42F, alpha * ringAlphaMul * 0.90F);

            Quaternionf align = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                    (float) curDir.x, (float) curDir.y, (float) curDir.z);
            ps.pushPose();
            double anchorFwd = firstPersonSelf ? 1.45D : 0.18D;
            ps.translate(px + curDir.x * anchorFwd, py + curDir.y * anchorFwd, pz + curDir.z * anchorFwd);
            ps.mulPose(align);
            Matrix4f mat = ps.last().pose();

            // 2 对加长加宽左右对称后掠 V 字双翼风刃（上下主副翼面，冰青底刃 + 圣金亮芯）
            float bladeAlphaScale = firstPersonSelf ? 0.36F : 0.82F;
            int bladeAlpha = toByte(alpha * bladeAlphaScale);
            int coreAlpha = toByte(alpha * Math.min(1.0F, bladeAlphaScale + 0.12F));
            for (int side = -1; side <= 1; side += 2) {
                for (int pair = 0; pair < 2; pair++) {
                    float yOff = pair == 0 ? 0.24F : -0.22F;
                    float wingSpan = (pair == 0 ? 1.85F : 1.45F) * (0.72F + 0.28F * ease);
                    float tailZ = -(2.10F + 0.85F * ease);
                    float noseZ = 0.55F;

                    // 冰青宽刃
                    float bx0 = side * 0.30F, by0 = yOff;
                    float bx1 = side * wingSpan, by1 = yOff + (pair == 0 ? 0.44F : -0.34F);
                    float w0 = 0.085F, w1 = 0.19F;
                    solidVc.vertex(mat, bx0, by0 - w0, noseZ).color(72, 226, 255, bladeAlpha).endVertex();
                    solidVc.vertex(mat, bx0, by0 + w0, noseZ).color(72, 226, 255, bladeAlpha).endVertex();
                    solidVc.vertex(mat, bx1, by1 + w1, tailZ).color(24, 155, 225, 0).endVertex();
                    solidVc.vertex(mat, bx1, by1 - w1, tailZ).color(24, 155, 225, 0).endVertex();

                    // 圣金中脊亮线
                    float cw0 = 0.036F, cw1 = 0.082F;
                    lightVc.vertex(mat, bx0, by0 - cw0, noseZ).color(255, 224, 118, coreAlpha).endVertex();
                    lightVc.vertex(mat, bx0, by0 + cw0, noseZ).color(255, 224, 118, coreAlpha).endVertex();
                    lightVc.vertex(mat, bx1, by1 + cw1, tailZ * 0.90F).color(255, 198, 72, 0).endVertex();
                    lightVc.vertex(mat, bx1, by1 - cw1, tailZ * 0.90F).color(255, 198, 72, 0).endVertex();
                }
            }

            // 12 枚沿冲刺航迹螺旋飞散的轻盈青金飞羽菱片
            int featherAlpha = toByte(alpha * (firstPersonSelf ? 0.42F : 0.90F));
            for (int i = 0; i < 12; i++) {
                float ang = i * 0.5235988F + t * 2.8F;
                float r = 0.55F + (i % 3) * 0.34F + ease * 0.65F;
                float fxPos = Mth.cos(ang) * r;
                float fyPos = Mth.sin(ang) * r;
                float fzPos = 0.45F - ease * 2.35F - (i % 4) * 0.30F;
                boolean gold = (i % 3 == 0);
                int fr = gold ? 255 : 92;
                int fg = gold ? 222 : 238;
                int fb = gold ? 105 : 255;
                float fw = 0.056F * (1.0F - 0.30F * t);
                float fl = 0.20F * (1.0F - 0.20F * t);
                lightVc.vertex(mat, fxPos, fyPos, fzPos + fl).color(fr, fg, fb, featherAlpha).endVertex();
                lightVc.vertex(mat, fxPos + fw, fyPos + fw * 0.5F, fzPos).color(fr, fg, fb, featherAlpha).endVertex();
                lightVc.vertex(mat, fxPos, fyPos, fzPos - fl).color(fr, fg, fb, 0).endVertex();
                lightVc.vertex(mat, fxPos - fw, fyPos - fw * 0.5F, fzPos).color(fr, fg, fb, featherAlpha).endVertex();
            }
            ps.popPose();
        }
    }

    private static void renderDiveCones(Minecraft mc, PoseStack ps,
                                        VertexConsumer solidVc, VertexConsumer lightVc, float partial) {
        if (DIVE_CHARGES.isEmpty() || mc.level == null) {
            return;
        }
        ClientLevel level = mc.level;
        for (Map.Entry<Integer, DiveChargeState> entry : DIVE_CHARGES.entrySet()) {
            Entity ent = level.getEntity(entry.getKey());
            if (ent == null || !ent.isAlive()) {
                continue;
            }
            DiveChargeState st = entry.getValue();
            double px = Mth.lerp(partial, ent.xo, ent.getX());
            double py = Mth.lerp(partial, ent.yo, ent.getY()) + ent.getBbHeight() * 0.55D;
            double pz = Mth.lerp(partial, ent.zo, ent.getZ());

            Vec3 vel = ent.getDeltaMovement();
            Vec3 dir = vel.lengthSqr() > 0.02D ? vel.normalize() : ent.getLookAngle().normalize();

            float pulse = 0.88F + 0.12F * Mth.sin((st.age + partial) * 0.75F);
            float fade = Mth.clamp((0.65F + 0.35F * st.intensity) * pulse, 0.35F, 1.0F);
            float ease = Mth.clamp(st.intensity, 0.25F, 1.0F);
            boolean firstPersonSelf = (ent == mc.player && mc.options.getCameraType().isFirstPerson());
            renderSonicRamDome(ps, solidVc, lightVc, px, py, pz, dir,
                    fade, ease, st.age + partial, firstPersonSelf, 0.92F + 0.14F * st.intensity);
        }
    }

    /**
     * 灵魂套光翼冲刺 / 俯冲「骸啸裂颚同款」灵青圣金抛物面冲压破风穹罩（第一人称前推防糊脸）。
     */
    private static void renderSonicRamDome(PoseStack ps, VertexConsumer solidVc, VertexConsumer lightVc,
                                           double cx, double cy, double cz, Vec3 dirInput,
                                           float domeFade, float ease, float ageT,
                                           boolean firstPersonSelf, float scale) {
        if (domeFade <= 0.03F) {
            return;
        }
        Vec3 forward = dirInput.lengthSqr() < 1.0E-6D ? new Vec3(0.0D, 0.0D, 1.0D) : dirInput.normalize();
        Quaternionf align = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                (float) forward.x, (float) forward.y, (float) forward.z);
        double domeFwd = firstPersonSelf ? (1.60D + ease * 0.85D) : (1.02D + ease * 0.35D);

        ps.pushPose();
        ps.translate(cx + forward.x * domeFwd, cy + forward.y * domeFwd, cz + forward.z * domeFwd);
        ps.mulPose(align);
        Matrix4f domeMat = ps.last().pose();

        float noseZ = (firstPersonSelf ? 0.78F : 1.22F) * scale;
        float domeLen = (firstPersonSelf ? 0.96F : 1.46F) * scale;
        float maxRad = ((firstPersonSelf ? 1.15F : 1.28F) + ease * 0.38F) * scale;
        int rings = 6;
        int radSegs = 16;
        float timePhase = ageT * 0.75F;
        float alphaBase = firstPersonSelf ? 0.22F : 0.46F;

        // 1) 6 环 × 16 段灵青抛物面破风穹罩主体（零泛白纯透，前端冰青白 -> 罩裙深灵青）
        for (int r = 0; r < rings; r++) {
            float u0 = r / (float) rings;
            float u1 = (r + 1) / (float) rings;
            float z0 = noseZ - domeLen * u0 * u0;
            float z1 = noseZ - domeLen * u1 * u1;
            int ia0 = toByte((1.0F - u0 * u0) * alphaBase * domeFade);
            int ia1 = toByte((1.0F - u1 * u1) * alphaBase * domeFade);

            int cr0 = Math.round(Mth.lerp(u0, 120.0F, 18.0F));
            int cg0 = Math.round(Mth.lerp(u0, 240.0F, 128.0F));
            int cb0 = Math.round(Mth.lerp(u0, 255.0F, 210.0F));
            int cr1 = Math.round(Mth.lerp(u1, 120.0F, 18.0F));
            int cg1 = Math.round(Mth.lerp(u1, 240.0F, 128.0F));
            int cb1 = Math.round(Mth.lerp(u1, 255.0F, 210.0F));

            for (int i = 0; i < radSegs; i++) {
                float ang0 = (i / (float) radSegs) * ((float) Math.PI * 2.0F);
                float ang1 = ((i + 1) / (float) radSegs) * ((float) Math.PI * 2.0F);

                float w00 = 1.0F + 0.06F * u0 * Mth.sin(ang0 * 4.0F - timePhase);
                float w01 = 1.0F + 0.06F * u0 * Mth.sin(ang1 * 4.0F - timePhase);
                float w10 = 1.0F + 0.06F * u1 * Mth.sin(ang0 * 4.0F - timePhase);
                float w11 = 1.0F + 0.06F * u1 * Mth.sin(ang1 * 4.0F - timePhase);

                float rad00 = (0.14F + maxRad * Mth.sqrt(u0)) * w00;
                float rad01 = (0.14F + maxRad * Mth.sqrt(u0)) * w01;
                float rad10 = (0.14F + maxRad * Mth.sqrt(u1)) * w10;
                float rad11 = (0.14F + maxRad * Mth.sqrt(u1)) * w11;

                float x00 = Mth.cos(ang0) * rad00, y00 = Mth.sin(ang0) * rad00;
                float x01 = Mth.cos(ang1) * rad01, y01 = Mth.sin(ang1) * rad01;
                float x11 = Mth.cos(ang1) * rad11, y11 = Mth.sin(ang1) * rad11;
                float x10 = Mth.cos(ang0) * rad10, y10 = Mth.sin(ang0) * rad10;

                solidVc.vertex(domeMat, x00, y00, z0).color(cr0, cg0, cb0, ia0).endVertex();
                solidVc.vertex(domeMat, x01, y01, z0).color(cr0, cg0, cb0, ia0).endVertex();
                solidVc.vertex(domeMat, x11, y11, z1).color(cr1, cg1, cb1, ia1).endVertex();
                solidVc.vertex(domeMat, x10, y10, z1).color(cr1, cg1, cb1, ia1).endVertex();
            }
        }

        // 2) 2 道沿穹罩曲面的圣金免疫纬线音障环（标志冲刺伤害免疫）
        float[] ringUs = {0.42F, 0.80F};
        for (float ru : ringUs) {
            float rz = noseZ - domeLen * ru * ru + 0.02F;
            float rRad = 0.14F + maxRad * Mth.sqrt(ru);
            float rFade = Mth.sin(ru * (float) Math.PI) * domeFade;
            ps.pushPose();
            ps.translate(0.0F, 0.0F, rz);
            ps.mulPose(Axis.XP.rotationDegrees(90.0F));
            Matrix4f ringMat = ps.last().pose();
            addGroundRing(ringMat, solidVc, 0.0D, 0.0D, 0.0D, Math.max(0.05F, rRad - 0.08F), rRad,
                    20, 0.96F, 0.78F, 0.28F, rFade * 0.56F);
            addGroundRing(ringMat, lightVc, 0.0D, 0.0D, 0.0D, Math.max(0.05F, rRad - 0.036F), rRad,
                    20, 1.0F, 0.88F, 0.42F, rFade * 0.52F);
            ps.popPose();
        }

        // 3) 8 道螺旋顺流风纹 + 外沿翻卷气舌（灵青与圣金交替）
        int ribs = 8;
        for (int k = 0; k < ribs; k++) {
            boolean goldRib = (k & 1) == 1;
            int wr = goldRib ? 242 : 72;
            int wg = goldRib ? 196 : 216;
            int wb = goldRib ? 88 : 242;
            int cr = goldRib ? 255 : 135;
            int cg = goldRib ? 225 : 244;
            int cb = goldRib ? 120 : 255;

            float baseAng = (k / (float) ribs) * ((float) Math.PI * 2.0F);
            for (int r = 0; r < rings; r++) {
                float u0 = r / (float) rings;
                float u1 = (r + 1) / (float) rings;
                float z0 = noseZ - domeLen * u0 * u0 + 0.025F;
                float z1 = noseZ - domeLen * u1 * u1 + 0.025F;
                float ang0 = baseAng + u0 * 0.46F + timePhase * 0.06F;
                float ang1 = baseAng + u1 * 0.46F + timePhase * 0.06F;

                float flare1 = (r == rings - 1 && (k & 1) == 0) ? 1.12F : 1.0F;
                float rad0 = 0.14F + maxRad * Mth.sqrt(u0);
                float rad1 = (0.14F + maxRad * Mth.sqrt(u1)) * flare1;

                float px0 = Mth.cos(ang0) * rad0, py0 = Mth.sin(ang0) * rad0;
                float px1 = Mth.cos(ang1) * rad1, py1 = Mth.sin(ang1) * rad1;
                float hw0 = 0.024F;
                float hw1 = (r == rings - 1 && (k & 1) == 0) ? 0.032F : 0.024F;
                float tx0 = -Mth.sin(ang0) * hw0, ty0 = Mth.cos(ang0) * hw0;
                float tx1 = -Mth.sin(ang1) * hw1, ty1 = Mth.cos(ang1) * hw1;

                int sa0 = toByte(Mth.sin(u0 * (float) Math.PI) * 0.50F * domeFade);
                int sa1 = toByte(Mth.sin(u1 * (float) Math.PI) * 0.50F * domeFade);
                solidVc.vertex(domeMat, px0 - tx0, py0 - ty0, z0).color(wr, wg, wb, sa0).endVertex();
                solidVc.vertex(domeMat, px0 + tx0, py0 + ty0, z0).color(wr, wg, wb, sa0).endVertex();
                solidVc.vertex(domeMat, px1 + tx1, py1 + ty1, z1).color(wr, wg, wb, sa1).endVertex();
                solidVc.vertex(domeMat, px1 - tx1, py1 - ty1, z1).color(wr, wg, wb, sa1).endVertex();

                float cw0 = hw0 * 0.50F;
                float cw1 = hw1 * 0.50F;
                float ctx0 = -Mth.sin(ang0) * cw0, cty0 = Mth.cos(ang0) * cw0;
                float ctx1 = -Mth.sin(ang1) * cw1, cty1 = Mth.cos(ang1) * cw1;
                int ca0 = toByte(Mth.sin(u0 * (float) Math.PI) * 0.42F * domeFade);
                int ca1 = toByte(Mth.sin(u1 * (float) Math.PI) * 0.42F * domeFade);
                lightVc.vertex(domeMat, px0 - ctx0, py0 - cty0, z0 + 0.004F).color(cr, cg, cb, ca0).endVertex();
                lightVc.vertex(domeMat, px0 + ctx0, py0 + cty0, z0 + 0.004F).color(cr, cg, cb, ca0).endVertex();
                lightVc.vertex(domeMat, px1 + ctx1, py1 + cty1, z1 + 0.004F).color(cr, cg, cb, ca1).endVertex();
                lightVc.vertex(domeMat, px1 - ctx1, py1 - cty1, z1 + 0.004F).color(cr, cg, cb, ca1).endVertex();
            }
        }

        // 4) 12 枚围绕罩裙向后掠过的精致小尺寸青/金流光火花
        int sparkAlpha = toByte(domeFade * (firstPersonSelf ? 0.48F : 0.85F));
        for (int k = 0; k < 12; k++) {
            float az = k * 0.5235988F + timePhase * 0.14F;
            float rad = maxRad * (0.82F + (k % 3) * 0.10F);
            float sx = Mth.cos(az) * rad;
            float sy = Mth.sin(az) * rad;
            float sz = noseZ - domeLen * (0.55F + ((k * 0.27F + timePhase * 0.12F) % 0.65F));
            boolean gold = (k % 3 == 0);
            int sr = gold ? 255 : 105;
            int sg = gold ? 220 : 236;
            int sb = gold ? 105 : 255;
            float sw = 0.030F;
            float sl = 0.14F;
            solidVc.vertex(domeMat, sx - sw, sy, sz + sl).color(sr, sg, sb, sparkAlpha).endVertex();
            solidVc.vertex(domeMat, sx + sw, sy, sz + sl).color(sr, sg, sb, sparkAlpha).endVertex();
            solidVc.vertex(domeMat, sx + sw * 0.4F, sy, sz - sl).color(sr, sg, sb, 0).endVertex();
            solidVc.vertex(domeMat, sx - sw * 0.4F, sy, sz - sl).color(sr, sg, sb, 0).endVertex();
        }

        // 5) 俯冲专属 · 左右双翼翼尖流光羽轨（灵魂青宽带 + 圣金亮芯，拉出“陨星翼冲”独有剪影）
        float wingTrailMul = firstPersonSelf ? 0.36F : 0.72F;
        int wBaseA = toByte(domeFade * wingTrailMul);
        int wCoreA = toByte(domeFade * (wingTrailMul + 0.14F));
        float wingX = maxRad * 0.96F;
        float wingY = 0.08F * scale;
        float zFront = noseZ - domeLen * 0.42F;
        float zTail = zFront - 2.40F * scale;
        for (int side = -1; side <= 1; side += 2) {
            float wx = side * wingX;
            float wxOut = side * (wingX + 0.34F * scale);
            // 灵青宽带
            solidVc.vertex(domeMat, wx, wingY - 0.10F, zFront).color(56, 218, 255, wBaseA).endVertex();
            solidVc.vertex(domeMat, wx, wingY + 0.10F, zFront).color(56, 218, 255, wBaseA).endVertex();
            solidVc.vertex(domeMat, wxOut, wingY + 0.22F, zTail).color(18, 128, 210, 0).endVertex();
            solidVc.vertex(domeMat, wxOut, wingY + 0.02F, zTail).color(18, 128, 210, 0).endVertex();
            // 圣金亮芯
            lightVc.vertex(domeMat, wx, wingY - 0.04F, zFront).color(255, 220, 108, wCoreA).endVertex();
            lightVc.vertex(domeMat, wx, wingY + 0.04F, zFront).color(255, 220, 108, wCoreA).endVertex();
            lightVc.vertex(domeMat, wxOut, wingY + 0.14F, zTail * 0.92F).color(255, 188, 64, 0).endVertex();
            lightVc.vertex(domeMat, wxOut, wingY + 0.08F, zTail * 0.92F).color(255, 188, 64, 0).endVertex();
        }

        // 6) 俯冲专属 · 8 枚立体青金飞羽菱片绕罩裙向后飘飞
        int featherA = toByte(domeFade * (firstPersonSelf ? 0.45F : 0.85F));
        for (int k = 0; k < 8; k++) {
            float az = k * 0.7853982F + timePhase * 0.18F;
            float rad = maxRad * (0.94F + (k % 2) * 0.18F);
            float fx = Mth.cos(az) * rad;
            float fy = Mth.sin(az) * rad;
            float cycle = (k * 0.21F + timePhase * 0.15F) % 1.0F;
            float fz = noseZ - domeLen * (0.45F + cycle * 1.45F);
            boolean gold = (k & 1) == 1;
            int fr = gold ? 255 : 90;
            int fg = gold ? 222 : 238;
            int fb = gold ? 105 : 255;
            float fw = 0.055F * scale;
            float fl = 0.20F * scale;
            lightVc.vertex(domeMat, fx, fy, fz + fl).color(fr, fg, fb, featherA).endVertex();
            lightVc.vertex(domeMat, fx + fw, fy + fw * 0.4F, fz).color(fr, fg, fb, featherA).endVertex();
            lightVc.vertex(domeMat, fx, fy, fz - fl).color(fr, fg, fb, 0).endVertex();
            lightVc.vertex(domeMat, fx - fw, fy - fw * 0.4F, fz).color(fr, fg, fb, featherA).endVertex();
        }
        ps.popPose();
    }

    private static int toByte(float v) {
        return Mth.clamp(Math.round(v * 255.0F), 0, 255);
    }

    private static void renderRebirthPillars(PoseStack ps, VertexConsumer vc, float partial) {
        List<RebirthPillarFx> snap;
        synchronized (REBIRTH_PILLARS) {
            if (REBIRTH_PILLARS.isEmpty()) {
                return;
            }
            snap = new ArrayList<>(REBIRTH_PILLARS);
        }
        Matrix4f mat = ps.last().pose();
        for (RebirthPillarFx fx : snap) {
            float t = Mth.clamp((fx.age + partial) / fx.maxAge, 0.0F, 1.0F);
            float alpha = (1.0F - t) * (1.0F - 0.35F * t);
            float ease = easeOut(t);

            // 青金破茧双层光柱（地面金青双莲环已移至 renderAllGroundRings 贴地绘制）
            addVerticalCylinder(mat, vc, fx.x, fx.y, fx.z, 0.85F * (1.0F - 0.5F * t), 8.5F, 12,
                    0.35F, 0.92F, 1.0F, alpha * 0.52F);
            addVerticalCylinder(mat, vc, fx.x, fx.y, fx.z, 0.42F * (1.0F - 0.4F * t), 9.5F, 10,
                    1.0F, 0.88F, 0.48F, alpha * 0.62F);
        }
    }

    private static void renderPhoenixLotuses(PoseStack ps, VertexConsumer vc, float partial) {
        List<PhoenixLotusFx> snap;
        synchronized (PHOENIX_LOTUSES) {
            if (PHOENIX_LOTUSES.isEmpty()) {
                return;
            }
            snap = new ArrayList<>(PHOENIX_LOTUSES);
        }
        Matrix4f mat = ps.last().pose();
        for (PhoenixLotusFx fx : snap) {
            float t = Mth.clamp((fx.age + partial) / fx.maxAge, 0.0F, 1.0F);
            float ease = easeOut(t);
            float alpha = (1.0F - t) * (1.0F - 0.25F * t);
            float rad = Mth.lerp(ease, 0.55F, fx.radius);

            // 1) 贴地细灵青外环已移至 renderAllGroundRings 自适应贴地绘制

            // 2) 外层 8 瓣立体上翘深灵青莲瓣
            int petals = 8;
            float spin = t * 0.25F;
            for (int i = 0; i < petals; i++) {
                double ang = (Math.PI * 2.0D * i) / petals + spin;
                double dx = Math.cos(ang), dz = Math.sin(ang);
                double px = -dz, pz = dx;
                float rBase = rad * 0.20F;
                float rMid = rad * 0.66F;
                float rTip = rad * 1.02F;
                float halfW = rad * 0.22F * (1.0F - 0.25F * t);
                float hMid = (0.35F + 0.45F * ease) * (1.0F - 0.2F * t);
                float hTip = (0.90F + 0.85F * ease) * (1.0F - 0.15F * t);
                addQuad(mat, vc,
                        fx.x + dx * rBase, fx.y + 0.06D, fx.z + dz * rBase,
                        fx.x + dx * rMid - px * halfW, fx.y + hMid, fx.z + dz * rMid - pz * halfW,
                        fx.x + dx * rTip, fx.y + hTip, fx.z + dz * rTip,
                        fx.x + dx * rMid + px * halfW, fx.y + hMid, fx.z + dz * rMid + pz * halfW,
                        0.04F, 0.52F, 0.95F, alpha * 0.64F);
            }

            // 3) 内层 8 瓣交错炽焰金橘莲瓣（偏转 PI/8，瓣尖更挺拔）
            for (int i = 0; i < petals; i++) {
                double ang = (Math.PI * 2.0D * i) / petals + Math.PI / petals + spin * 1.2F;
                double dx = Math.cos(ang), dz = Math.sin(ang);
                double px = -dz, pz = dx;
                float rBase = rad * 0.12F;
                float rMid = rad * 0.44F;
                float rTip = rad * 0.68F;
                float halfW = rad * 0.15F * (1.0F - 0.25F * t);
                float hMid = (0.48F + 0.55F * ease) * (1.0F - 0.2F * t);
                float hTip = (1.15F + 1.05F * ease) * (1.0F - 0.15F * t);
                addQuad(mat, vc,
                        fx.x + dx * rBase, fx.y + 0.08D, fx.z + dz * rBase,
                        fx.x + dx * rMid - px * halfW, fx.y + hMid, fx.z + dz * rMid - pz * halfW,
                        fx.x + dx * rTip, fx.y + hTip, fx.z + dz * rTip,
                        fx.x + dx * rMid + px * halfW, fx.y + hMid, fx.z + dz * rMid + pz * halfW,
                        0.95F, 0.50F, 0.08F, alpha * 0.60F);
            }

            // 4) 8 枚螺旋升腾青金火羽菱片
            for (int i = 0; i < petals; i++) {
                double ang = (Math.PI * 2.0D * i) / petals + t * 1.4D;
                double dist = rad * (0.28D + 0.56D * ease);
                double fy = fx.y + 0.35D + ease * (1.55D + (i % 2) * 0.45D);
                boolean gold = (i % 2 == 1);
                addVerticalDiamondSlice(mat, vc,
                        fx.x + Math.cos(ang) * dist, fy, fx.z + Math.sin(ang) * dist,
                        0.11F, 0.28F * (1.0F - 0.35F * t),
                        gold ? 0.96F : 0.10F,
                        gold ? 0.62F : 0.76F,
                        gold ? 0.14F : 0.98F,
                        alpha * 0.62F);
            }
        }
    }

    private static void renderVoidPhases(ClientLevel level, PoseStack ps, VertexConsumer vc, float partial) {
        if (VOID_PHASES.isEmpty()) {
            return;
        }
        Matrix4f mat = ps.last().pose();
        for (Map.Entry<Integer, VoidPhaseState> entry : VOID_PHASES.entrySet()) {
            Entity ent = level.getEntity(entry.getKey());
            if (ent == null || !ent.isAlive()) {
                continue;
            }
            VoidPhaseState st = entry.getValue();
            double px = Mth.lerp(partial, ent.xo, ent.getX());
            double py = Mth.lerp(partial, ent.yo, ent.getY());
            double pz = Mth.lerp(partial, ent.zo, ent.getZ());

            float t = st.age + partial;
            float alpha = Mth.clamp(0.42F + 0.28F * st.speedRatio, 0.35F, 0.72F);
            // 贴地旋转双层暗紫相位星环已移至 renderAllGroundRings 自适应贴地绘制

            // 周身低矮紫黑虚空气旋菱片（仅围绕腿腰高度 0.25..0.95）
            for (int i = 0; i < 4; i++) {
                double ang = t * 0.22D + (Math.PI * 0.5D * i);
                double rad = 0.68D + 0.12D * st.speedRatio;
                double sx = px + Math.cos(ang) * rad;
                double sz = pz + Math.sin(ang) * rad;
                double sy = py + 0.35D + 0.35D * Math.sin(t * 0.3D + i);
                addVerticalDiamondSlice(mat, vc, sx, sy, sz, 0.08F, 0.22F,
                        0.72F, 0.36F, 1.0F, alpha * 0.68F);
            }
        }
    }

    private static void renderVoidTrails(PoseStack ps, VertexConsumer vc, float partial) {
        List<VoidTrailFx> snap;
        synchronized (VOID_TRAILS) {
            if (VOID_TRAILS.isEmpty()) {
                return;
            }
            snap = new ArrayList<>(VOID_TRAILS);
        }
        Matrix4f mat = ps.last().pose();
        for (VoidTrailFx fx : snap) {
            float t = Mth.clamp((fx.age + partial) / fx.maxAge, 0.0F, 1.0F);
            float alpha = (1.0F - t) * 0.52F;
            addVerticalDiamondSlice(mat, vc, fx.x, fx.y + 0.42D, fx.z,
                    0.10F * (1.0F - t), 0.30F * (1.0F - t),
                    0.66F, 0.32F, 0.98F, alpha * 0.85F);
        }
    }

    // ---------------------------------------------------------------- 纯 3D 几何原语

    private static float easeOut(float t) {
        float inv = 1.0F - t;
        return 1.0F - inv * inv * inv;
    }

    private static void addQuad(Matrix4f mat, VertexConsumer vc,
                                double x1, double y1, double z1,
                                double x2, double y2, double z2,
                                double x3, double y3, double z3,
                                double x4, double y4, double z4,
                                float r, float g, float b, float a) {
        if (a <= 0.005F) {
            return;
        }
        vc.vertex(mat, (float) x1, (float) y1, (float) z1).color(r, g, b, a).endVertex();
        vc.vertex(mat, (float) x2, (float) y2, (float) z2).color(r, g, b, a).endVertex();
        vc.vertex(mat, (float) x3, (float) y3, (float) z3).color(r, g, b, a).endVertex();
        vc.vertex(mat, (float) x4, (float) y4, (float) z4).color(r, g, b, a).endVertex();
    }

    private static void addGroundRing(Matrix4f mat, VertexConsumer vc,
                                      double cx, double cy, double cz,
                                      float rInner, float rOuter, int segs,
                                      float r, float g, float b, float a) {
        for (int i = 0; i < segs; i++) {
            double a0 = (Math.PI * 2.0D * i) / segs;
            double a1 = (Math.PI * 2.0D * (i + 1)) / segs;
            double c0 = Math.cos(a0), s0 = Math.sin(a0);
            double c1 = Math.cos(a1), s1 = Math.sin(a1);
            addQuad(mat, vc,
                    cx + c0 * rInner, cy, cz + s0 * rInner,
                    cx + c0 * rOuter, cy, cz + s0 * rOuter,
                    cx + c1 * rOuter, cy, cz + s1 * rOuter,
                    cx + c1 * rInner, cy, cz + s1 * rInner,
                    r, g, b, a);
        }
    }

    private static void addSlopedShockRing(Matrix4f mat, VertexConsumer vc,
                                           double cx, double cy, double cz,
                                           float rInner, float rOuter, float height, int segs,
                                           float r, float g, float b, float a) {
        for (int i = 0; i < segs; i++) {
            double a0 = (Math.PI * 2.0D * i) / segs;
            double a1 = (Math.PI * 2.0D * (i + 1)) / segs;
            double c0 = Math.cos(a0), s0 = Math.sin(a0);
            double c1 = Math.cos(a1), s1 = Math.sin(a1);
            addQuad(mat, vc,
                    cx + c0 * rInner, cy + height, cz + s0 * rInner,
                    cx + c0 * rOuter, cy, cz + s0 * rOuter,
                    cx + c1 * rOuter, cy, cz + s1 * rOuter,
                    cx + c1 * rInner, cy + height, cz + s1 * rInner,
                    r, g, b, a);
        }
    }

    private static void addVerticalCylinder(Matrix4f mat, VertexConsumer vc,
                                            double cx, double cy, double cz,
                                            float rad, float height, int segs,
                                            float r, float g, float b, float a) {
        for (int i = 0; i < segs; i++) {
            double a0 = (Math.PI * 2.0D * i) / segs;
            double a1 = (Math.PI * 2.0D * (i + 1)) / segs;
            double x0 = cx + Math.cos(a0) * rad, z0 = cz + Math.sin(a0) * rad;
            double x1 = cx + Math.cos(a1) * rad, z1 = cz + Math.sin(a1) * rad;
            vc.vertex(mat, (float) x0, (float) cy, (float) z0).color(r, g, b, a).endVertex();
            vc.vertex(mat, (float) x1, (float) cy, (float) z1).color(r, g, b, a).endVertex();
            vc.vertex(mat, (float) x1, (float) (cy + height), (float) z1).color(r, g, b, 0.0F).endVertex();
            vc.vertex(mat, (float) x0, (float) (cy + height), (float) z0).color(r, g, b, 0.0F).endVertex();
        }
    }

    private static void addVerticalDiamondSlice(Matrix4f mat, VertexConsumer vc,
                                                double cx, double cy, double cz,
                                                float halfW, float halfH,
                                                float r, float g, float b, float a) {
        // 两个正交平面组成立体菱形裂隙
        addQuad(mat, vc,
                cx, cy + halfH, cz,
                cx + halfW, cy, cz,
                cx, cy - halfH, cz,
                cx - halfW, cy, cz,
                r, g, b, a);
        addQuad(mat, vc,
                cx, cy + halfH, cz,
                cx, cy, cz + halfW,
                cx, cy - halfH, cz,
                cx, cy, cz - halfW,
                r, g, b, a);
    }

    private static void addBeamRibbon(Matrix4f mat, VertexConsumer vc,
                                      double x0, double y0, double z0,
                                      double x1, double y1, double z1,
                                      float halfW, float r, float g, float b, float a) {
        Vec3 dir = new Vec3(x1 - x0, y1 - y0, z1 - z0);
        if (dir.lengthSqr() < 1.0E-5D) {
            return;
        }
        Vec3 norm = dir.normalize();
        Vec3 up = Math.abs(norm.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 side = norm.cross(up).normalize().scale(halfW);
        Vec3 ortho = norm.cross(side).normalize().scale(halfW);

        addQuad(mat, vc,
                x0 - side.x, y0 - side.y, z0 - side.z,
                x0 + side.x, y0 + side.y, z0 + side.z,
                x1 + side.x, y1 + side.y, z1 + side.z,
                x1 - side.x, y1 - side.y, z1 - side.z,
                r, g, b, a);
        addQuad(mat, vc,
                x0 - ortho.x, y0 - ortho.y, z0 - ortho.z,
                x0 + ortho.x, y0 + ortho.y, z0 + ortho.z,
                x1 + ortho.x, y1 + ortho.y, z1 + ortho.z,
                x1 - ortho.x, y1 - ortho.y, z1 - ortho.z,
                r, g, b, a);
    }

    private static void addOrientedRing(Matrix4f mat, VertexConsumer vc,
                                        double cx, double cy, double cz,
                                        double dx, double dy, double dz,
                                        float rInner, float rOuter, int segs,
                                        float r, float g, float b, float a) {
        Vec3 fwd = new Vec3(dx, dy, dz).normalize();
        Vec3 up = Math.abs(fwd.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 right = fwd.cross(up).normalize();
        Vec3 realUp = right.cross(fwd).normalize();

        for (int i = 0; i < segs; i++) {
            double a0 = (Math.PI * 2.0D * i) / segs;
            double a1 = (Math.PI * 2.0D * (i + 1)) / segs;
            Vec3 d0 = right.scale(Math.cos(a0)).add(realUp.scale(Math.sin(a0)));
            Vec3 d1 = right.scale(Math.cos(a1)).add(realUp.scale(Math.sin(a1)));
            addQuad(mat, vc,
                    cx + d0.x * rInner, cy + d0.y * rInner, cz + d0.z * rInner,
                    cx + d0.x * rOuter, cy + d0.y * rOuter, cz + d0.z * rOuter,
                    cx + d1.x * rOuter, cy + d1.y * rOuter, cz + d1.z * rOuter,
                    cx + d1.x * rInner, cy + d1.y * rInner, cz + d1.z * rInner,
                    r, g, b, a);
        }
    }

    private static void addShockCone(Matrix4f mat, VertexConsumer vc,
                                     Vec3 tip, Vec3 base, Vec3 dir,
                                     float baseRadius, int segs,
                                     float r, float g, float b, float a) {
        Vec3 up = Math.abs(dir.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 right = dir.cross(up).normalize();
        Vec3 realUp = right.cross(dir).normalize();

        for (int i = 0; i < segs; i++) {
            double a0 = (Math.PI * 2.0D * i) / segs;
            double a1 = (Math.PI * 2.0D * (i + 1)) / segs;
            Vec3 p0 = base.add(right.scale(Math.cos(a0) * baseRadius)).add(realUp.scale(Math.sin(a0) * baseRadius));
            Vec3 p1 = base.add(right.scale(Math.cos(a1) * baseRadius)).add(realUp.scale(Math.sin(a1) * baseRadius));
            // 使用退化 QUAD 表现锥面（尖端高亮 -> 尾缘淡出）
            vc.vertex(mat, (float) tip.x, (float) tip.y, (float) tip.z).color(0.95F, 0.99F, 1.0F, a).endVertex();
            vc.vertex(mat, (float) p0.x, (float) p0.y, (float) p0.z).color(r, g, b, 0.0F).endVertex();
            vc.vertex(mat, (float) p1.x, (float) p1.y, (float) p1.z).color(r, g, b, 0.0F).endVertex();
            vc.vertex(mat, (float) tip.x, (float) tip.y, (float) tip.z).color(0.95F, 0.99F, 1.0F, a).endVertex();
        }
    }

    // ---------------------------------------------------------------- 数据结构与 RenderType

    private static class AgedFx {
        final int maxAge;
        int age;

        AgedFx(int maxAge) {
            this.maxAge = maxAge;
        }
    }

    private static final class RiftStepFx extends AgedFx {
        final double ox, oy, oz, dx, dy, dz;
        final boolean inCollapse;

        RiftStepFx(double ox, double oy, double oz, double dx, double dy, double dz,
                   boolean inCollapse, int maxAge) {
            super(maxAge);
            this.ox = ox;
            this.oy = oy;
            this.oz = oz;
            this.dx = dx;
            this.dy = dy;
            this.dz = dz;
            this.inCollapse = inCollapse;
        }
    }

    private static final class RingBurstFx extends AgedFx {
        final double x, y, z;
        final float maxRadius;
        final float r, g, b, baseAlpha;
        final int segments;
        final boolean thickWave;
        final boolean groundFitted;

        RingBurstFx(double x, double y, double z, float maxRadius, int maxAge,
                    float r, float g, float b, float baseAlpha, int segments, boolean thickWave, boolean groundFitted) {
            super(maxAge);
            this.x = x;
            this.y = y;
            this.z = z;
            this.maxRadius = maxRadius;
            this.r = r;
            this.g = g;
            this.b = b;
            this.baseAlpha = baseAlpha;
            this.segments = segments;
            this.thickWave = thickWave;
            this.groundFitted = groundFitted;
        }
    }

    private static final class DiveShockwaveFx extends AgedFx {
        final double x, y, z;
        final float radius;
        final boolean airborneHit;

        DiveShockwaveFx(double x, double y, double z, float radius, boolean airborneHit, int maxAge) {
            super(maxAge);
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = radius;
            this.airborneHit = airborneHit;
        }
    }

    private static final class AerialDashFx extends AgedFx {
        final int playerId;
        final double x, y, z, dx, dy, dz;

        AerialDashFx(int playerId, double x, double y, double z, double dx, double dy, double dz, int maxAge) {
            super(maxAge);
            this.playerId = playerId;
            this.x = x;
            this.y = y;
            this.z = z;
            this.dx = dx;
            this.dy = dy;
            this.dz = dz;
        }
    }

    private static final class RebirthPillarFx extends AgedFx {
        final double x, y, z;

        RebirthPillarFx(double x, double y, double z, int maxAge) {
            super(maxAge);
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private static final class PhoenixLotusFx extends AgedFx {
        final double x, y, z;
        final float radius;

        PhoenixLotusFx(double x, double y, double z, float radius, int maxAge) {
            super(maxAge);
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = radius;
        }
    }

    private static final class DiveChargeState {
        final float intensity;
        int ttl;
        int age;

        DiveChargeState(float intensity, int ttl) {
            this.intensity = intensity;
            this.ttl = ttl;
        }
    }

    private static final class VoidTrailFx extends AgedFx {
        final double x, y, z;

        VoidTrailFx(double x, double y, double z, int maxAge) {
            super(maxAge);
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private static final class VoidPhaseState {
        final float speedRatio;
        int ttl;
        int age;

        VoidPhaseState(float speedRatio, int ttl) {
            this.speedRatio = speedRatio;
            this.ttl = ttl;
        }
    }

    private static final class AerialDashState {
        final int maxAge;
        int age;

        AerialDashState(int maxAge) {
            this.maxAge = maxAge;
        }
    }

    private static final class ReworkRenderTypes extends RenderType {

        private static final RenderType PURE_TRANSLUCENT = create(
                "goetyarcana_vs_rework_translucent",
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
                        .setLightmapState(NO_LIGHTMAP)
                        .setCullState(NO_CULL)
                        .createCompositeState(false)
        );

        private static final RenderType PURE_LIGHTNING = create(
                "goetyarcana_vs_rework_lightning",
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
                        .setLightmapState(NO_LIGHTMAP)
                        .setCullState(NO_CULL)
                        .createCompositeState(false)
        );

        private ReworkRenderTypes(String name, VertexFormat fmt, VertexFormat.Mode mode, int bufSize,
                                  boolean affectsCrumbling, boolean sortOnUpload, Runnable setup, Runnable clear) {
            super(name, fmt, mode, bufSize, affectsCrumbling, sortOnUpload, setup, clear);
        }
    }
}
