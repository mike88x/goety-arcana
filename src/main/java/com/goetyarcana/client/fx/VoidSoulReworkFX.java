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

    private static void bindSinks() {
        VoidSoulReworkVisuals.bindClientSinks(
                (pid, ox, oy, oz, dx, dy, dz, col) -> runOnMainThread(
                        () -> handleRiftStep(ox, oy, oz, dx, dy, dz, col)),
                (pid, x, y, z) -> runOnMainThread(() -> handleSoulAegis(x, y, z)),
                (pid, x, y, z, vx, vy, vz) -> runOnMainThread(
                        () -> handleSoulAerialDash(x, y, z, vx, vy, vz)),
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
            // 灵纱屏障：外扩震退环 + 贴身六角晶盾环
            RING_BURSTS.add(new RingBurstFx(x, y + 0.12D, z, 3.3F, 12,
                    0.35F, 0.90F, 1.0F, 0.88F, 6, true));
            RING_BURSTS.add(new RingBurstFx(x, y + 0.95D, z, 1.45F, 16,
                    0.75F, 0.98F, 1.0F, 0.92F, 6, false));
        }
        playLocalSound(SFX_AEGIS_CAST, SoundEvents.SHIELD_BLOCK, x, y + 0.8D, z, 0.95F, 1.12F);
    }

    private static void handleSoulAerialDash(double x, double y, double z,
                                             double vx, double vy, double vz) {
        Vec3 dir = new Vec3(vx, vy, vz);
        if (dir.lengthSqr() < 1.0E-6D) {
            dir = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            dir = dir.normalize();
        }
        synchronized (AERIAL_DASHES) {
            AERIAL_DASHES.add(new AerialDashFx(x, y, z, dir.x, dir.y, dir.z, 11));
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
            RING_BURSTS.add(new RingBurstFx(x, y + 0.08D, z, wrathEmpowered ? 2.6F : 2.2F, 10,
                    wrathEmpowered ? 0.55F : 0.35F,
                    wrathEmpowered ? 0.95F : 0.86F,
                    1.0F, 0.85F, 12, false));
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
                    RING_BURSTS.add(new RingBurstFx(ent.getX(), ent.getY() + 0.10D, ent.getZ(),
                            1.85F, 10, 0.64F, 0.26F, 1.0F, 0.82F, 12, false));
                }
            }
        }
    }

    private static void handleSoulWingGuardBlock(double x, double y, double z) {
        synchronized (RING_BURSTS) {
            RING_BURSTS.add(new RingBurstFx(x, y + 0.90D, z, 1.65F, 8,
                    0.96F, 0.86F, 0.48F, 0.90F, 6, false));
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

        VertexConsumer lightVc = buffers.getBuffer(ReworkRenderTypes.PURE_LIGHTNING);
        renderRiftSteps(poseStack, lightVc, partial);
        renderRingBursts(poseStack, lightVc, partial);
        renderDiveShockwaves(poseStack, lightVc, partial);
        renderAerialDashes(poseStack, lightVc, partial);
        renderDiveCones(mc.level, poseStack, lightVc, partial);
        renderRebirthPillars(poseStack, lightVc, partial);
        renderPhoenixLotuses(poseStack, lightVc, partial);
        renderVoidPhases(mc.level, poseStack, lightVc, partial);
        renderVoidTrails(poseStack, lightVc, partial);

        poseStack.popPose();
        buffers.endBatch(ReworkRenderTypes.PURE_LIGHTNING);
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

            // 3) 落点地面双层紫曜石星纹扩散波纹
            float radOuter = 0.45F + 2.35F * easeOut(t);
            addGroundRing(mat, vc, fx.dx, fx.dy + 0.06D, fx.dz, radOuter * 0.82F, radOuter,
                    16, r, g, b, alpha * 0.78F);
            addGroundRing(mat, vc, fx.dx, fx.dy + 0.08D, fx.dz, radOuter * 0.42F, radOuter * 0.54F,
                    12, 0.96F, 0.86F, 1.0F, alpha * 0.85F);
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

            // 1) 外层宽幅斜坡立体青蓝环形冲击波
            float outerR = Mth.lerp(ease, 0.65F, fx.radius);
            float innerR = Math.max(0.1F, outerR - 0.85F * (1.0F - 0.3F * t));
            addSlopedShockRing(mat, vc, fx.x, fx.y + 0.08D, fx.z, innerR, outerR, 0.55F * (1.0F - t),
                    24, 0.24F, 0.82F, 1.0F, alpha * 0.88F);

            // 2) 内层高速冰白波峰环
            float crestR = Mth.lerp(ease, 0.35F, fx.radius * 0.68F);
            addGroundRing(mat, vc, fx.x, fx.y + 0.14D, fx.z, Math.max(0.08F, crestR - 0.36F), crestR,
                    20, 0.88F, 0.98F, 1.0F, alpha * 0.92F);

            // 3) 中央垂直半透明灵羽气柱（非浮空撞击时贴地升腾）
            float colH = (fx.airborneHit ? 2.4F : 4.2F) * (0.45F + 0.55F * ease);
            float colR = 0.62F * (1.0F - 0.65F * t);
            addVerticalCylinder(mat, vc, fx.x, fx.y, fx.z, colR, colH, 10,
                    0.55F, 0.95F, 1.0F, alpha * 0.52F);

            // 4) 16 枚放射飞羽碎片
            int shards = 16;
            for (int i = 0; i < shards; i++) {
                double ang = (Math.PI * 2.0D * i) / shards + t * 0.35D;
                double dist = Mth.lerp(ease, 0.5D, fx.radius * 0.92D);
                double sx = fx.x + Math.cos(ang) * dist;
                double sz = fx.z + Math.sin(ang) * dist;
                double sy = fx.y + 0.35D + Math.sin(t * Math.PI) * (0.9D + (i % 3) * 0.35D);
                addVerticalDiamondSlice(mat, vc, sx, sy, sz, 0.14F, 0.34F * (1.0F - t),
                        0.82F, 0.97F, 1.0F, alpha * 0.85F);
            }
        }
    }

    private static void renderAerialDashes(PoseStack ps, VertexConsumer vc, float partial) {
        List<AerialDashFx> snap;
        synchronized (AERIAL_DASHES) {
            if (AERIAL_DASHES.isEmpty()) {
                return;
            }
            snap = new ArrayList<>(AERIAL_DASHES);
        }
        Matrix4f mat = ps.last().pose();
        for (AerialDashFx fx : snap) {
            float t = Mth.clamp((fx.age + partial) / fx.maxAge, 0.0F, 1.0F);
            float alpha = (1.0F - t) * 0.88F;
            float rad = 0.45F + 1.75F * easeOut(t);
            addOrientedRing(mat, vc, fx.x, fx.y, fx.z, fx.dx, fx.dy, fx.dz,
                    rad * 0.72F, rad, 16, 0.52F, 0.95F, 1.0F, alpha);
            // 后方风切拖尾线
            addBeamRibbon(mat, vc,
                    fx.x - fx.dx * 2.6D, fx.y - fx.dy * 2.6D, fx.z - fx.dz * 2.6D,
                    fx.x + fx.dx * 0.6D, fx.y + fx.dy * 0.6D, fx.z + fx.dz * 0.6D,
                    0.18F * (1.0F - t), 0.85F, 0.98F, 1.0F, alpha);
        }
    }

    private static void renderDiveCones(ClientLevel level, PoseStack ps, VertexConsumer vc, float partial) {
        if (DIVE_CHARGES.isEmpty()) {
            return;
        }
        Matrix4f mat = ps.last().pose();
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

            float pulse = 0.85F + 0.15F * Mth.sin((st.age + partial) * 0.8F);
            float alpha = Mth.clamp(0.45F * st.intensity * pulse, 0.25F, 0.78F);

            // 前方 3D 半透明音爆破风锥壳（尖端在前，宽口在玩家周身）
            Vec3 tip = new Vec3(px + dir.x * 1.45D, py + dir.y * 1.45D, pz + dir.z * 1.45D);
            Vec3 base = new Vec3(px - dir.x * 0.75D, py - dir.y * 0.75D, pz - dir.z * 0.75D);
            addShockCone(mat, vc, tip, base, dir, 0.95F * st.intensity, 12,
                    0.78F, 0.97F, 1.0F, alpha);
            // 外侧绕体激波环
            addOrientedRing(mat, vc, base.x, base.y, base.z, dir.x, dir.y, dir.z,
                    0.78F * st.intensity, 1.05F * st.intensity, 14,
                    0.38F, 0.88F, 1.0F, alpha * 0.85F);
            // 冲刺免伤圣光护膜细环（贴于后环外缘，直观标识俯冲免疫状态）
            addOrientedRing(mat, vc, base.x - dir.x * 0.12D, base.y - dir.y * 0.12D, base.z - dir.z * 0.12D,
                    dir.x, dir.y, dir.z,
                    1.08F * st.intensity, 1.22F * st.intensity, 14,
                    1.0F, 0.86F, 0.45F, alpha * 0.62F);
        }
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

            // 青金破茧双层光柱
            addVerticalCylinder(mat, vc, fx.x, fx.y, fx.z, 0.85F * (1.0F - 0.5F * t), 8.5F, 12,
                    0.35F, 0.92F, 1.0F, alpha * 0.52F);
            addVerticalCylinder(mat, vc, fx.x, fx.y, fx.z, 0.42F * (1.0F - 0.4F * t), 9.5F, 10,
                    1.0F, 0.88F, 0.48F, alpha * 0.62F);

            // 地面金青双莲环
            float rad = Mth.lerp(ease, 0.6F, 4.2F);
            addGroundRing(mat, vc, fx.x, fx.y + 0.08D, fx.z, Math.max(0.1F, rad - 0.55F), rad,
                    20, 0.40F, 0.93F, 1.0F, alpha * 0.85F);
            addGroundRing(mat, vc, fx.x, fx.y + 0.12D, fx.z, Math.max(0.1F, rad * 0.65F - 0.35F), rad * 0.65F,
                    16, 1.0F, 0.85F, 0.45F, alpha * 0.90F);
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

            // 1) 贴地细灵青外环（克制亮度，防止白天过曝成白圈）
            addGroundRing(mat, vc, fx.x, fx.y + 0.05D, fx.z,
                    Math.max(0.08F, rad - 0.22F), rad,
                    20, 0.12F, 0.72F, 0.96F, alpha * 0.55F);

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
            // 贴地旋转双层暗紫相位星环（高度压在脚底至腰部，第一人称绝不遮挡准星）
            addGroundRing(mat, vc, px, py + 0.08D, pz, 0.72F, 0.96F, 12,
                    0.56F, 0.18F, 0.94F, alpha * 0.65F);
            addGroundRing(mat, vc, px, py + 0.14D, pz, 0.38F, 0.52F, 8,
                    0.86F, 0.66F, 1.0F, alpha * 0.75F);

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
            float rOuter = 0.48F * (1.0F - 0.45F * t);
            addGroundRing(mat, vc, fx.x, fx.y + 0.06D, fx.z, rOuter * 0.55F, rOuter, 8,
                    0.52F, 0.20F, 0.90F, alpha);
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

        RingBurstFx(double x, double y, double z, float maxRadius, int maxAge,
                    float r, float g, float b, float baseAlpha, int segments, boolean thickWave) {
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
        final double x, y, z, dx, dy, dz;

        AerialDashFx(double x, double y, double z, double dx, double dy, double dz, int maxAge) {
            super(maxAge);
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

    private static final class ReworkRenderTypes extends RenderType {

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
