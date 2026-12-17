package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.event.ShriekPhase2BVisuals;
import com.goetyarcana.registry.ModSounds;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 尖啸之夜 Phase 2B 纯原生 3D 特效与音效总控：
 * <ul>
 *   <li>「魂啸狂暴（Shriek Frenzy）」常驻头顶炽紫双角光环 + 脚底高频紫焰，以及 +200% 必杀命中瞬间 3D 紫红电环爆发；</li>
 *   <li>「魂啸侵蚀（Shriek Erosion）」常驻周身暗青下沉侵蚀碎环（第一人称隐藏，第三人称清晰可见）；</li>
 *   <li>幽鸣怨灵 3D 尖啸声波推进环、提灯招魂俑回血/续命双螺旋吸魂光束、裂隙潜猎者扑击/吞魂漩涡；</li>
 *   <li>全图层显式 {@code COLOR_WRITE + LEQUAL_DEPTH_TEST}，全部加法发光层均用 {@code LIGHTNING_TRANSPARENCY}。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class ShriekPhase2BFX {

    private static final ResourceLocation SONIC_WAVE_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/shriek_sonic_wave.png");
    private static final ResourceLocation FRENZY_SIGIL_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/shriek_frenzy_sigil.png");
    private static final ResourceLocation RIFT_CORE_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/shriek_rift_core.png");

    private static final int FULL_LIGHT = 0xF000F0;
    private static final int MAX_CONCURRENT = 64;

    private static final Map<Integer, SyncedStatus> SYNCED_STATUS = new ConcurrentHashMap<>();
    private static final Map<Integer, MobActionState> MOB_ACTIONS = new ConcurrentHashMap<>();
    private static final List<BurstFx> BURSTS = new ArrayList<>();
    private static final List<BeamFx> BEAMS = new ArrayList<>();

    private static volatile Supplier<MobEffect> frenzySupplier = () -> null;
    private static volatile Supplier<MobEffect> erosionSupplier = () -> null;
    private static long clientAge = 0L;

    static {
        ShriekPhase2BVisuals.bindClientSinks(
                ShriekPhase2BFX::syncStatus,
                ShriekPhase2BFX::spawnBurstEvent,
                ShriekPhase2BFX::spawnBeam
        );
        ShriekPhase2BVisuals.bindActionSink(ShriekPhase2BFX::triggerMobAction);
    }

    private ShriekPhase2BFX() {
    }

    /** 在 ClientSetup 中绑定新增的两个自定义 MobEffect，以便本机玩家也直接显示常驻特效。 */
    public static void bindEffects(Supplier<MobEffect> shriekFrenzy, Supplier<MobEffect> shriekErosion) {
        frenzySupplier = shriekFrenzy != null ? shriekFrenzy : () -> null;
        erosionSupplier = shriekErosion != null ? shriekErosion : () -> null;
    }

    public static void syncStatus(int entityId, int mask, int ttlTicks) {
        int clean = mask & (ShriekPhase2BVisuals.MASK_FRENZY | ShriekPhase2BVisuals.MASK_EROSION);
        if (clean == ShriekPhase2BVisuals.MASK_NONE || ttlTicks <= 0) {
            SYNCED_STATUS.remove(entityId);
            return;
        }
        SYNCED_STATUS.put(entityId, new SyncedStatus(clean, Math.min(200, ttlTicks)));
    }

    public static void triggerMobAction(int entityId, int actionType, int durationTicks) {
        if (actionType <= ShriekPhase2BVisuals.ACTION_NONE || durationTicks <= 0) {
            MOB_ACTIONS.remove(entityId);
            return;
        }
        MobActionState prev = MOB_ACTIONS.get(entityId);
        boolean newlyBanishing = (actionType == ShriekPhase2BVisuals.ACTION_BANISH_DISSOLVE)
                && (prev == null || prev.actionType != ShriekPhase2BVisuals.ACTION_BANISH_DISSOLVE);
        MOB_ACTIONS.put(entityId, new MobActionState(actionType, Mth.clamp(durationTicks, 4, 120)));
        if (newlyBanishing) {
            ClientLevel level = Minecraft.getInstance().level;
            if (level != null) {
                var ent = level.getEntity(entityId);
                if (ent != null) {
                    level.playLocalSound(ent.getX(), ent.getY() + ent.getBbHeight() * 0.5D, ent.getZ(),
                            ModSounds.SHRIEK_LANTERN_CHANT.get(), SoundSource.HOSTILE,
                            0.72F, 0.62F + level.random.nextFloat() * 0.06F, false);
                }
            }
        }
    }

    public static int getMobActionType(int entityId) {
        MobActionState st = MOB_ACTIONS.get(entityId);
        return st != null ? st.actionType : ShriekPhase2BVisuals.ACTION_NONE;
    }

    public static float getMobActionProgress(int entityId) {
        MobActionState st = MOB_ACTIONS.get(entityId);
        if (st == null || st.duration <= 0) {
            return 0.0F;
        }
        float pt = Minecraft.getInstance().getFrameTime();
        return Mth.clamp((st.age + pt) / st.duration, 0.0F, 1.0F);
    }

    /** 若实体处于魂归幽冥退场消散中，返回平滑 0..1 进度；否则返回 -1.0F。 */
    public static float getBanishDissolveProgress(int entityId) {
        MobActionState st = MOB_ACTIONS.get(entityId);
        if (st == null || st.actionType != ShriekPhase2BVisuals.ACTION_BANISH_DISSOLVE || st.duration <= 0) {
            return -1.0F;
        }
        float pt = Minecraft.getInstance().getFrameTime();
        return Mth.clamp((st.age + pt) / st.duration, 0.0F, 1.0F);
    }

    public static void spawnBurstEvent(int eventType, double x, double y, double z,
                                       double dirX, double dirY, double dirZ) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        int maxAge = switch (eventType) {
            case ShriekPhase2BVisuals.EVENT_WRAITH_SHRIEK_WAVE -> 16;
            case ShriekPhase2BVisuals.EVENT_LANTERN_PULSE -> 20;
            case ShriekPhase2BVisuals.EVENT_STALKER_DEVOUR -> 20;
            case ShriekPhase2BVisuals.EVENT_FRENZY_STRIKE -> 18;
            case ShriekPhase2BVisuals.EVENT_EROSION_APPLY -> 15;
            case ShriekPhase2BVisuals.EVENT_STALKER_LUNGE -> 14;
            case ShriekPhase2BVisuals.EVENT_DEATH_WARD_BREAK -> 16;
            default -> 0;
        };

        if (maxAge > 0) {
            Vec3 dir = new Vec3(dirX, dirY, dirZ);
            if (dir.lengthSqr() < 1.0E-6D) {
                dir = new Vec3(0.0D, 0.0D, 1.0D);
            } else {
                dir = dir.normalize();
            }
            synchronized (BURSTS) {
                if (BURSTS.size() >= MAX_CONCURRENT) {
                    BURSTS.remove(0);
                }
                BURSTS.add(new BurstFx(eventType, x, y, z, dir.x, dir.y, dir.z, maxAge));
            }
        }

        switch (eventType) {
            case ShriekPhase2BVisuals.EVENT_WRAITH_SHRIEK_WAVE -> level.playLocalSound(x, y, z,
                    ModSounds.SHRIEK_WRAITH_SHRIEK.get(), SoundSource.HOSTILE,
                    0.96F, 0.95F + level.random.nextFloat() * 0.12F, false);
            case ShriekPhase2BVisuals.EVENT_WRAITH_HURT -> level.playLocalSound(x, y, z,
                    ModSounds.SHRIEK_WRAITH_HURT.get(), SoundSource.HOSTILE,
                    0.85F, 0.92F + level.random.nextFloat() * 0.16F, false);
            case ShriekPhase2BVisuals.EVENT_LANTERN_PULSE -> level.playLocalSound(x, y, z,
                    ModSounds.SHRIEK_LANTERN_PULSE.get(), SoundSource.HOSTILE,
                    0.95F, 0.96F + level.random.nextFloat() * 0.08F, false);
            case ShriekPhase2BVisuals.EVENT_STALKER_DEVOUR -> level.playLocalSound(x, y, z,
                    ModSounds.SHRIEK_STALKER_DEVOUR.get(), SoundSource.HOSTILE,
                    1.02F, 0.94F + level.random.nextFloat() * 0.10F, false);
            case ShriekPhase2BVisuals.EVENT_FRENZY_STRIKE -> level.playLocalSound(x, y, z,
                    ModSounds.SHRIEK_FRENZY_STRIKE.get(), SoundSource.HOSTILE,
                    1.05F, 0.95F + level.random.nextFloat() * 0.10F, false);
            case ShriekPhase2BVisuals.EVENT_EROSION_APPLY -> level.playLocalSound(x, y, z,
                    ModSounds.SHRIEK_EROSION_APPLY.get(), SoundSource.HOSTILE,
                    0.90F, 0.95F + level.random.nextFloat() * 0.10F, false);
            case ShriekPhase2BVisuals.EVENT_STALKER_LUNGE -> level.playLocalSound(x, y, z,
                    ModSounds.SHRIEK_STALKER_LUNGE.get(), SoundSource.HOSTILE,
                    0.92F, 0.96F + level.random.nextFloat() * 0.12F, false);
            case ShriekPhase2BVisuals.EVENT_DEATH_WARD_BREAK -> level.playLocalSound(x, y, z,
                    ModSounds.SHRIEK_WRAITH_HURT.get(), SoundSource.HOSTILE,
                    1.00F, 1.24F + level.random.nextFloat() * 0.08F, false);
            default -> {
            }
        }
    }

    public static void spawnBeam(int beamType, double sx, double sy, double sz,
                                 double tx, double ty, double tz, int durationTicks) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        int dur = Mth.clamp(durationTicks, 6, 40);
        synchronized (BEAMS) {
            if (BEAMS.size() >= MAX_CONCURRENT) {
                BEAMS.remove(0);
            }
            BEAMS.add(new BeamFx(beamType, sx, sy, sz, tx, ty, tz, dur));
        }
        if (beamType == ShriekPhase2BVisuals.BEAM_LANTERN_DRAIN
                || beamType == ShriekPhase2BVisuals.BEAM_LANTERN_RIFT) {
            level.playLocalSound(sx, sy, sz, ModSounds.SHRIEK_LANTERN_CHANT.get(),
                    SoundSource.HOSTILE, 0.78F, 0.95F + level.random.nextFloat() * 0.10F, false);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) {
            return;
        }
        clientAge++;

        if (!SYNCED_STATUS.isEmpty()) {
            Iterator<Map.Entry<Integer, SyncedStatus>> it = SYNCED_STATUS.entrySet().iterator();
            while (it.hasNext()) {
                SyncedStatus s = it.next().getValue();
                if (--s.remainingTicks <= 0) {
                    it.remove();
                }
            }
        }

        if (!MOB_ACTIONS.isEmpty()) {
            Iterator<Map.Entry<Integer, MobActionState>> it = MOB_ACTIONS.entrySet().iterator();
            while (it.hasNext()) {
                MobActionState st = it.next().getValue();
                if (++st.age >= st.duration) {
                    it.remove();
                }
            }
        }

        synchronized (BURSTS) {
            Iterator<BurstFx> it = BURSTS.iterator();
            while (it.hasNext()) {
                BurstFx b = it.next();
                if (++b.age >= b.maxAge) {
                    it.remove();
                }
            }
        }

        synchronized (BEAMS) {
            Iterator<BeamFx> it = BEAMS.iterator();
            while (it.hasNext()) {
                BeamFx b = it.next();
                if (++b.age >= b.maxAge) {
                    it.remove();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        SYNCED_STATUS.clear();
        MOB_ACTIONS.clear();
        synchronized (BURSTS) {
            BURSTS.clear();
        }
        synchronized (BEAMS) {
            BEAMS.clear();
        }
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

        List<BurstFx> burstSnap;
        synchronized (BURSTS) {
            burstSnap = BURSTS.isEmpty() ? List.of() : new ArrayList<>(BURSTS);
        }
        List<BeamFx> beamSnap;
        synchronized (BEAMS) {
            beamSnap = BEAMS.isEmpty() ? List.of() : new ArrayList<>(BEAMS);
        }

        MobEffect frenzyEff = frenzySupplier.get();
        MobEffect erosionEff = erosionSupplier.get();
        boolean scanEntities = !SYNCED_STATUS.isEmpty() || !MOB_ACTIONS.isEmpty() || frenzyEff != null || erosionEff != null;
        if (!scanEntities && burstSnap.isEmpty() && beamSnap.isEmpty()) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Vec3 camPos = event.getCamera().getPosition();
        Quaternionf camRot = event.getCamera().rotation();
        float partialTick = event.getPartialTick();
        float time = (clientAge & 0xFFFFFL) + partialTick;
        boolean renderedAnything = false;

        if (scanEntities) {
            double r = ShriekPhase2BVisuals.STATUS_SYNC_RADIUS;
            AABB box = new AABB(camPos.x - r, camPos.y - r, camPos.z - r,
                    camPos.x + r, camPos.y + r, camPos.z + r);
            List<LivingEntity> entities = level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> e.isAlive() && !e.isSpectator() && e.distanceToSqr(camPos) <= r * r);
            for (LivingEntity entity : entities) {
                float banishP = getBanishDissolveProgress(entity.getId());
                SyncedStatus synced = SYNCED_STATUS.get(entity.getId());
                int mask = synced != null ? synced.mask : 0;
                if (frenzyEff != null && entity.hasEffect(frenzyEff)) {
                    mask |= ShriekPhase2BVisuals.MASK_FRENZY;
                }
                if (erosionEff != null && entity.hasEffect(erosionEff)) {
                    mask |= ShriekPhase2BVisuals.MASK_EROSION;
                }
                if (banishP < 0.0F && mask == 0) {
                    continue;
                }
                boolean isFirstPersonSelf = (entity == mc.player) && mc.options.getCameraType().isFirstPerson();
                if (isFirstPersonSelf) {
                    continue;
                }
                double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
                double ey = Mth.lerp(partialTick, entity.yo, entity.getY());
                double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());

                if (banishP >= 0.0F) {
                    renderBanishDissolveAura(poseStack, buffers, camPos, camRot, entity, ex, ey, ez, banishP, time);
                    renderedAnything = true;
                } else {
                    if ((mask & ShriekPhase2BVisuals.MASK_FRENZY) != 0) {
                        renderFrenzyAura(level, poseStack, buffers, camPos, camRot, entity, ex, ey, ez, time);
                        renderedAnything = true;
                    }
                    if ((mask & ShriekPhase2BVisuals.MASK_EROSION) != 0) {
                        renderErosionAura(poseStack, buffers, camPos, entity, ex, ey, ez, time);
                        renderedAnything = true;
                    }
                }
            }
        }

        for (BeamFx beam : beamSnap) {
            renderBeam(poseStack, buffers, camPos, beam, partialTick, time);
            renderedAnything = true;
        }
        for (BurstFx burst : burstSnap) {
            renderBurst(poseStack, buffers, camPos, camRot, burst, partialTick);
            renderedAnything = true;
        }

        if (renderedAnything) {
            buffers.endBatch();
        }
    }

    // -----------------------------------------------------------------------
    // 1. 「魂啸狂暴」常驻光环：炽紫双角角环 + 脚底高频紫焰丝（明显区别于幽青盾）
    // -----------------------------------------------------------------------

    private static void renderFrenzyAura(ClientLevel level, PoseStack poseStack, MultiBufferSource buffers, Vec3 camPos,
                                         Quaternionf camRot, LivingEntity entity,
                                         double ex, double ey, double ez, float time) {
        float w = Math.max(0.55F, entity.getBbWidth());
        float h = Math.max(0.85F, entity.getBbHeight());
        float pulse = 0.88F + 0.12F * Mth.sin(time * 0.34F);

        // 脚底急躁旋转炽紫狂焰圈（在未平移 poseStack 上逐点贴地采样，越过薄雪与台阶）
        VertexConsumer ringVc = buffers.getBuffer(Phase2BRenderType.PURE_COLOR_LIGHTNING);
        float r1 = w * 0.78F * pulse;
        GroundSigilRenderHelper.emitTerrainFittedColorRing(level, poseStack, camPos, ringVc,
                ex, ey, ez, Math.max(0.05F, r1 - 0.0475F), r1 + 0.0475F, 24, 1.0F, -time * 0.11F, 0.055D,
                0.86F, 0.28F, 1.00F, 0.72F);
        float r2 = w * 0.56F;
        GroundSigilRenderHelper.emitTerrainFittedColorRing(level, poseStack, camPos, ringVc,
                ex, ey, ez, Math.max(0.05F, r2 - 0.0325F), r2 + 0.0325F, 20, 0.72F, -time * 0.11F, 0.075D,
                1.00F, 0.54F, 0.90F, 0.86F);

        poseStack.pushPose();
        poseStack.translate(ex - camPos.x, ey - camPos.y, ez - camPos.z);

        // 头顶悬浮斜转狂暴紫焰印记环
        poseStack.pushPose();
        poseStack.translate(0.0F, h + 0.28F + 0.06F * Mth.sin(time * 0.22F), 0.0F);
        poseStack.mulPose(camRot);
        poseStack.mulPose(Axis.ZP.rotation(time * 0.085F));
        VertexConsumer sigilVc = buffers.getBuffer(Phase2BRenderType.lightning(FRENZY_SIGIL_TEX));
        emitBillboardQuad(sigilVc, poseStack.last().pose(), poseStack.last().normal(),
                (0.32F + w * 0.16F) * pulse, 0.92F, 0.34F, 1.00F, 0.78F);
        poseStack.popPose();

        ringVc = buffers.getBuffer(Phase2BRenderType.PURE_COLOR_LIGHTNING);
        Matrix4f mat = poseStack.last().pose();
        for (int i = 0; i < 4; i++) {
            float u = (time * 0.065F + i * 0.25F) % 1.0F;
            float ang = time * 0.16F + i * ((float) Math.PI * 0.5F);
            float rx = Mth.cos(ang) * w * 0.62F;
            float rz = Mth.sin(ang) * w * 0.62F;
            float ry = u * h * 0.95F;
            float alpha = Mth.sin(u * (float) Math.PI) * 0.85F;
            emitDiamondSprite(ringVc, mat, rx, ry, rz, 0.085F, 0.96F, 0.36F, 1.00F, alpha);
        }

        poseStack.popPose();
    }

    // -----------------------------------------------------------------------
    // 2. 「魂啸侵蚀」常驻光环：周身缓慢下沉收缩的暗青裂魂碎环
    // -----------------------------------------------------------------------

    private static void renderErosionAura(PoseStack poseStack, MultiBufferSource buffers, Vec3 camPos,
                                          LivingEntity entity, double ex, double ey, double ez, float time) {
        float w = Math.max(0.55F, entity.getBbWidth());
        float h = Math.max(0.95F, entity.getBbHeight());

        poseStack.pushPose();
        poseStack.translate(ex - camPos.x, ey - camPos.y, ez - camPos.z);
        VertexConsumer vc = buffers.getBuffer(Phase2BRenderType.PURE_COLOR_LIGHTNING);

        for (int i = 0; i < 2; i++) {
            float phase = (time * 0.025F + i * 0.5F) % 1.0F;
            float ry = (1.0F - phase) * h * 0.88F + 0.10F;
            float rr = Mth.lerp(phase, w * 0.82F, w * 0.44F);
            float alpha = Mth.sin(phase * (float) Math.PI) * 0.64F;
            poseStack.pushPose();
            poseStack.translate(0.0F, ry, 0.0F);
            poseStack.mulPose(Axis.YP.rotation(time * 0.04F + i * 1.5F));
            poseStack.mulPose(Axis.XP.rotation(0.18F * (i == 0 ? 1.0F : -1.0F)));
            emitProgressRing(vc, poseStack.last().pose(), rr, 0.06F, 0.68F,
                    0.34F, 0.88F, 0.98F, alpha);
            poseStack.popPose();
        }

        poseStack.popPose();
    }

    // -----------------------------------------------------------------------
    // 2.5 「魂归幽冥」无敌退场消散演出：收拢归冥环 + 双魂带掠升 + 螺旋魂火碎粒
    // -----------------------------------------------------------------------

    private static void renderBanishDissolveAura(PoseStack poseStack, MultiBufferSource buffers, Vec3 camPos,
                                                 Quaternionf camRot, LivingEntity entity,
                                                 double ex, double ey, double ez,
                                                 float banishP, float time) {
        float w = Math.max(0.60F, entity.getBbWidth());
        float h = Math.max(1.00F, entity.getBbHeight());
        float ease = 1.0F - (1.0F - banishP) * (1.0F - banishP);
        float fade = Mth.clamp(banishP < 0.14F ? banishP / 0.14F : 1.0F - (banishP - 0.14F) / 0.86F, 0.0F, 1.0F);

        poseStack.pushPose();
        poseStack.translate(ex - camPos.x, ey - camPos.y, ez - camPos.z);

        VertexConsumer ringVc = buffers.getBuffer(Phase2BRenderType.PURE_COLOR_LIGHTNING);

        // 脚底收拢并缓缓抬升的幽青归冥环
        poseStack.pushPose();
        poseStack.translate(0.0F, Mth.lerp(ease, 0.08F, 0.85F), 0.0F);
        poseStack.mulPose(Axis.YP.rotation(-time * 0.14F));
        emitProgressRing(ringVc, poseStack.last().pose(), Mth.lerp(ease, w * 1.15F, 0.16F),
                0.09F * (0.4F + 0.6F * fade), 1.0F, 0.34F, 0.94F, 1.00F, 0.88F * fade);
        poseStack.popPose();

        // 2 道反向旋转沿躯体高度上浮掠过的青紫交织魂带环
        for (int i = 0; i < 2; i++) {
            float bandT = Mth.clamp((banishP * 1.25F - i * 0.18F), 0.0F, 1.0F);
            float ry = 0.12F + bandT * (h * 1.08F);
            float rr = Mth.lerp(bandT, w * 0.88F, w * 0.32F);
            float bandAlpha = Mth.sin(bandT * (float) Math.PI) * 0.78F;
            poseStack.pushPose();
            poseStack.translate(0.0F, ry, 0.0F);
            poseStack.mulPose(Axis.YP.rotation((i == 0 ? 1.0F : -1.0F) * time * 0.16F));
            poseStack.mulPose(Axis.XP.rotation(0.24F * (i == 0 ? 1.0F : -1.0F)));
            if (i == 0) {
                emitProgressRing(ringVc, poseStack.last().pose(), rr, 0.075F, 0.82F,
                        0.42F, 0.96F, 1.00F, bandAlpha);
            } else {
                emitProgressRing(ringVc, poseStack.last().pose(), rr * 0.92F, 0.065F, 0.76F,
                        0.76F, 0.44F, 1.00F, bandAlpha);
            }
            poseStack.popPose();
        }

        // 8 枚绕轴螺旋加速上升并向中心汇拢的幽青/浅白菱形魂火碎粒
        Matrix4f mat = poseStack.last().pose();
        for (int i = 0; i < 8; i++) {
            float u = (banishP * 1.35F + i * 0.125F) % 1.0F;
            float ang = time * 0.20F + banishP * 7.5F + i * ((float) Math.PI * 0.25F);
            float radius = Mth.lerp(ease, w * 0.85F, 0.10F) * (0.75F + 0.25F * Mth.sin(u * (float) Math.PI));
            float rx = Mth.cos(ang) * radius;
            float rz = Mth.sin(ang) * radius;
            float ry = 0.10F + u * (h * 1.25F) + ease * 0.45F;
            float sa = Mth.sin(u * (float) Math.PI) * fade * 0.92F;
            boolean whiteSoul = (i & 1) == 0;
            emitDiamondSprite(ringVc, mat, rx, ry, rz, 0.075F * (1.0F - 0.35F * ease),
                    whiteSoul ? 0.86F : 0.34F, whiteSoul ? 1.00F : 0.94F, 1.00F, sa);
        }

        // 末段体心幽青归冥收束微芒
        if (banishP > 0.68F) {
            float tailT = Mth.clamp((banishP - 0.68F) / 0.32F, 0.0F, 1.0F);
            float tailAlpha = (1.0F - tailT) * 0.92F;
            float coreRad = Mth.lerp(tailT, w * 0.95F, 0.08F);
            poseStack.pushPose();
            poseStack.translate(0.0F, h * 0.55F + ease * 0.40F, 0.0F);
            poseStack.mulPose(camRot);
            poseStack.mulPose(Axis.ZP.rotation(time * 0.22F));
            VertexConsumer waveVc = buffers.getBuffer(Phase2BRenderType.lightning(SONIC_WAVE_TEX));
            emitBillboardQuad(waveVc, poseStack.last().pose(), poseStack.last().normal(),
                    coreRad, 0.52F, 0.96F, 1.00F, tailAlpha);
            poseStack.popPose();
        }

        poseStack.popPose();
    }

    // -----------------------------------------------------------------------
    // 3. 3D 牵引连线（补盾魂丝 / 提灯吸魂双螺旋 / 裂隙续命 / 潜猎锁定）
    // -----------------------------------------------------------------------

    private static void renderBeam(PoseStack poseStack, MultiBufferSource buffers, Vec3 camPos,
                                   BeamFx beam, float partialTick, float time) {
        float t = Mth.clamp((beam.age + partialTick) / beam.maxAge, 0.0F, 1.0F);
        if (t >= 1.0F) {
            return;
        }
        float alpha = Mth.clamp(Mth.sin(t * (float) Math.PI) * 1.35F, 0.0F, 0.95F);

        float r1, g1, b1, r2, g2, b2;
        switch (beam.beamType) {
            case ShriekPhase2BVisuals.BEAM_LANTERN_DRAIN -> {
                r1 = 0.24F; g1 = 0.96F; b1 = 1.00F;
                r2 = 0.88F; g2 = 1.00F; b2 = 1.00F;
            }
            case ShriekPhase2BVisuals.BEAM_LANTERN_RIFT -> {
                r1 = 0.36F; g1 = 0.92F; b1 = 1.00F;
                r2 = 0.72F; g2 = 0.44F; b2 = 1.00F;
            }
            case ShriekPhase2BVisuals.BEAM_STALKER_HUNT -> {
                r1 = 0.88F; g1 = 0.32F; b1 = 1.00F;
                r2 = 0.40F; g2 = 0.94F; b2 = 1.00F;
            }
            default -> {
                r1 = 0.38F; g1 = 0.90F; b1 = 1.00F;
                r2 = 0.64F; g2 = 0.48F; b2 = 1.00F;
            }
        }

        double sx = beam.sx - camPos.x;
        double sy = beam.sy - camPos.y;
        double sz = beam.sz - camPos.z;
        double dx = (beam.tx - camPos.x) - sx;
        double dy = (beam.ty - camPos.y) - sy;
        double dz = (beam.tz - camPos.z) - sz;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 0.05D) {
            return;
        }

        Vec3 dir = new Vec3(dx / len, dy / len, dz / len);
        Vec3 upRef = Math.abs(dir.y) > 0.9D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 right = dir.cross(upRef).normalize();
        Vec3 up = right.cross(dir).normalize();

        VertexConsumer vc = buffers.getBuffer(Phase2BRenderType.PURE_COLOR_LIGHTNING);
        Matrix4f mat = poseStack.last().pose();
        int steps = 16;
        for (int i = 0; i <= steps; i++) {
            float u = i / (float) steps;
            float arch = Mth.sin(u * (float) Math.PI) * 0.24F;
            float twist = u * 9.5F - time * 0.38F;
            float amp = Mth.sin(u * (float) Math.PI) * 0.16F;

            float bx = (float) (sx + dx * u + up.x * arch);
            float by = (float) (sy + dy * u + up.y * arch + 0.10F * Mth.sin(u * (float) Math.PI));
            float bz = (float) (sz + dz * u + up.z * arch);

            // 主光丝 + 双股螺旋粒子
            emitDiamondSprite(vc, mat, bx, by, bz, 0.055F, r1, g1, b1, alpha * 0.78F);
            float ox = (float) (right.x * Math.cos(twist) + up.x * Math.sin(twist)) * amp;
            float oy = (float) (right.y * Math.cos(twist) + up.y * Math.sin(twist)) * amp;
            float oz = (float) (right.z * Math.cos(twist) + up.z * Math.sin(twist)) * amp;
            emitDiamondSprite(vc, mat, bx + ox, by + oy, bz + oz, 0.048F, r2, g2, b2, alpha);
            emitDiamondSprite(vc, mat, bx - ox, by - oy, bz - oz, 0.042F, r1, g1, b1, alpha * 0.9F);
        }
    }

    // -----------------------------------------------------------------------
    // 4. 3D 瞬间爆发（声波推进环 / 提灯脉冲 / 吞魂漩涡 / +200% 狂暴必杀紫电环）
    // -----------------------------------------------------------------------

    private static void renderBurst(PoseStack poseStack, MultiBufferSource buffers, Vec3 camPos,
                                    Quaternionf camRot, BurstFx b, float partialTick) {
        float t = Mth.clamp((b.age + partialTick) / b.maxAge, 0.0F, 1.0F);
        if (t >= 1.0F) {
            return;
        }
        float ease = 1.0F - (1.0F - t) * (1.0F - t);
        float alpha = Mth.clamp((t < 0.16F ? t / 0.16F : 1.0F - (t - 0.16F) / 0.84F), 0.0F, 1.0F);

        poseStack.pushPose();
        poseStack.translate(b.x - camPos.x, b.y - camPos.y, b.z - camPos.z);

        VertexConsumer ringVc = buffers.getBuffer(Phase2BRenderType.PURE_COLOR_LIGHTNING);
        switch (b.eventType) {
            case ShriekPhase2BVisuals.EVENT_WRAITH_SHRIEK_WAVE -> {
                // 3 道沿声波朝向急速推出的锯齿幽青声波环
                Vec3 dir = new Vec3(b.dirX, b.dirY, b.dirZ);
                float yaw = (float) Math.atan2(dir.x, dir.z);
                float horiz = (float) Math.sqrt(dir.x * dir.x + dir.z * dir.z);
                float pitch = (float) -Math.atan2(dir.y, Math.max(1.0E-4D, horiz));
                VertexConsumer waveVc = buffers.getBuffer(Phase2BRenderType.lightning(SONIC_WAVE_TEX));
                for (int w = 0; w < 3; w++) {
                    float wt = Mth.clamp((t - w * 0.12F) / (1.0F - w * 0.12F), 0.0F, 1.0F);
                    if (wt <= 0.01F || wt >= 0.99F) {
                        continue;
                    }
                    float wa = (1.0F - wt) * alpha;
                    float dist = 0.65F + wt * 6.2F;
                    float rad = 0.42F + wt * 1.15F;
                    poseStack.pushPose();
                    poseStack.translate(dir.x * dist, dir.y * dist, dir.z * dist);
                    poseStack.mulPose(Axis.YP.rotation(yaw));
                    poseStack.mulPose(Axis.XP.rotation(pitch));
                    emitBillboardQuad(waveVc, poseStack.last().pose(), poseStack.last().normal(),
                            rad, 0.48F, 0.96F, 1.00F, 0.88F * wa);
                    poseStack.popPose();
                }
            }
            case ShriekPhase2BVisuals.EVENT_LANTERN_PULSE -> {
                // 提灯招魂俑回血/群体狂暴铜钟脉冲：幽青内环 + 炽紫狂暴提示外环
                emitProgressRing(ringVc, poseStack.last().pose(), Mth.lerp(ease, 0.45F, 4.40F),
                        0.16F * alpha, 1.0F, 0.36F, 0.95F, 1.00F, 0.90F * alpha);
                emitProgressRing(ringVc, poseStack.last().pose(), Mth.lerp(ease, 0.30F, 3.10F),
                        0.11F * alpha, 1.0F, 0.78F, 0.42F, 1.00F, 0.78F * alpha);
            }
            case ShriekPhase2BVisuals.EVENT_STALKER_DEVOUR -> {
                // 裂隙潜猎者吞噬残魂：先内吸漩涡 -> 紫青狂化爆开
                poseStack.pushPose();
                poseStack.mulPose(camRot);
                poseStack.mulPose(Axis.ZP.rotation(t * 5.0F));
                VertexConsumer coreVc = buffers.getBuffer(Phase2BRenderType.lightning(RIFT_CORE_TEX));
                emitBillboardQuad(coreVc, poseStack.last().pose(), poseStack.last().normal(),
                        Mth.lerp(ease, 1.35F, 0.32F), 0.78F, 0.38F, 1.00F, 0.86F * alpha);
                poseStack.popPose();
                emitProgressRing(ringVc, poseStack.last().pose(), Mth.lerp(ease, 1.85F, 0.25F),
                        0.12F * alpha, 1.0F, 0.42F, 0.95F, 1.00F, 0.85F * alpha);
            }
            case ShriekPhase2BVisuals.EVENT_FRENZY_STRIKE -> {
                // 「魂啸狂暴」+200% 必杀命中：面向镜头的炽紫爆裂印记 + 双斜向电击波环
                poseStack.pushPose();
                poseStack.mulPose(camRot);
                poseStack.mulPose(Axis.ZP.rotation(t * 2.2F));
                VertexConsumer sigilVc = buffers.getBuffer(Phase2BRenderType.lightning(FRENZY_SIGIL_TEX));
                emitBillboardQuad(sigilVc, poseStack.last().pose(), poseStack.last().normal(),
                        Mth.lerp(ease, 0.45F, 1.85F), 1.00F, 0.45F, 0.98F, 0.94F * alpha);
                poseStack.popPose();

                poseStack.pushPose();
                poseStack.mulPose(Axis.XP.rotation(0.55F));
                emitProgressRing(ringVc, poseStack.last().pose(), Mth.lerp(ease, 0.35F, 2.95F),
                        0.18F * alpha, 1.0F, 0.96F, 0.32F, 1.00F, 0.95F * alpha);
                poseStack.popPose();

                poseStack.pushPose();
                poseStack.mulPose(Axis.ZP.rotation(-0.60F));
                emitProgressRing(ringVc, poseStack.last().pose(), Mth.lerp(ease, 0.30F, 2.35F),
                        0.13F * alpha, 1.0F, 1.00F, 0.78F, 0.98F, 0.88F * alpha);
                poseStack.popPose();
            }
            case ShriekPhase2BVisuals.EVENT_EROSION_APPLY -> {
                // 「魂啸侵蚀」挂上瞬间：两道斜向收缩侵蚀环
                poseStack.pushPose();
                poseStack.mulPose(Axis.XP.rotation(0.32F));
                emitProgressRing(ringVc, poseStack.last().pose(), Mth.lerp(ease, 1.45F, 0.42F),
                        0.11F * alpha, 1.0F, 0.38F, 0.90F, 1.00F, 0.90F * alpha);
                poseStack.popPose();
            }
            case ShriekPhase2BVisuals.EVENT_STALKER_LUNGE -> {
                // 裂隙潜猎者扑击残影环
                Vec3 dir = new Vec3(b.dirX, b.dirY, b.dirZ);
                float yaw = (float) Math.atan2(dir.x, dir.z);
                poseStack.pushPose();
                poseStack.mulPose(Axis.YP.rotation(yaw));
                poseStack.mulPose(Axis.XP.rotation((float) (Math.PI * 0.5D)));
                emitProgressRing(ringVc, poseStack.last().pose(), Mth.lerp(ease, 0.45F, 1.35F),
                        0.10F * alpha, 1.0F, 0.82F, 0.36F, 1.00F, 0.85F * alpha);
                poseStack.popPose();
            }
            case ShriekPhase2BVisuals.EVENT_DEATH_WARD_BREAK -> {
                // 三只小怪「免一次即死」触发瞬间：护心锁血碎光爆环
                poseStack.pushPose();
                poseStack.mulPose(camRot);
                poseStack.mulPose(Axis.ZP.rotation(-t * 2.4F));
                VertexConsumer waveVc = buffers.getBuffer(Phase2BRenderType.lightning(SONIC_WAVE_TEX));
                emitBillboardQuad(waveVc, poseStack.last().pose(), poseStack.last().normal(),
                        Mth.lerp(ease, 0.42F, 1.55F), 0.72F, 0.96F, 1.00F, 0.92F * alpha);
                poseStack.popPose();

                emitProgressRing(ringVc, poseStack.last().pose(), Mth.lerp(ease, 0.30F, 1.85F),
                        0.12F * alpha, 1.0F, 0.96F, 0.62F, 1.00F, 0.88F * alpha);
            }
            default -> {
            }
        }

        poseStack.popPose();
    }

    // -----------------------------------------------------------------------
    // 5. 几何图元助手 & 规范 RenderType（全部显式 COLOR_WRITE + LEQUAL + LIGHTNING）
    // -----------------------------------------------------------------------

    private static void emitBillboardQuad(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                          float halfSize, float r, float g, float b, float a) {
        int ir = toByte(r), ig = toByte(g), ib = toByte(b), ia = toByte(a);
        vc.vertex(mat, -halfSize, -halfSize, 0.0F).color(ir, ig, ib, ia).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, halfSize, -halfSize, 0.0F).color(ir, ig, ib, ia).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, halfSize, halfSize, 0.0F).color(ir, ig, ib, ia).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, -halfSize, halfSize, 0.0F).color(ir, ig, ib, ia).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(FULL_LIGHT).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
    }

    private static void emitProgressRing(VertexConsumer vc, Matrix4f mat, float radius, float width,
                                         float frac, float r, float g, float b, float a) {
        int totalSegs = 32;
        int drawSegs = Math.max(1, Math.round(totalSegs * Mth.clamp(frac, 0.0F, 1.0F)));
        float innerR = Math.max(0.05F, radius - width * 0.5F);
        float outerR = radius + width * 0.5F;
        int ir = toByte(r), ig = toByte(g), ib = toByte(b), ia = toByte(a);

        for (int i = 0; i < drawSegs; i++) {
            float a0 = (i / (float) totalSegs) * ((float) Math.PI * 2.0F);
            float a1 = ((i + 1) / (float) totalSegs) * ((float) Math.PI * 2.0F);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.vertex(mat, c0 * innerR, 0.0F, s0 * innerR).color(ir, ig, ib, ia).endVertex();
            vc.vertex(mat, c0 * outerR, 0.0F, s0 * outerR).color(ir, ig, ib, ia).endVertex();
            vc.vertex(mat, c1 * outerR, 0.0F, s1 * outerR).color(ir, ig, ib, ia).endVertex();
            vc.vertex(mat, c1 * innerR, 0.0F, s1 * innerR).color(ir, ig, ib, ia).endVertex();
        }
    }

    private static void emitDiamondSprite(VertexConsumer vc, Matrix4f mat,
                                          float x, float y, float z, float rSize,
                                          float r, float g, float b, float a) {
        int ir = toByte(r), ig = toByte(g), ib = toByte(b), ia = toByte(a);
        vc.vertex(mat, x - rSize, y, z).color(ir, ig, ib, ia).endVertex();
        vc.vertex(mat, x, y + rSize * 1.45F, z).color(ir, ig, ib, ia).endVertex();
        vc.vertex(mat, x + rSize, y, z).color(ir, ig, ib, ia).endVertex();
        vc.vertex(mat, x, y - rSize * 1.45F, z).color(ir, ig, ib, ia).endVertex();

        vc.vertex(mat, x, y, z - rSize).color(ir, ig, ib, ia).endVertex();
        vc.vertex(mat, x, y + rSize * 1.45F, z).color(ir, ig, ib, ia).endVertex();
        vc.vertex(mat, x, y, z + rSize).color(ir, ig, ib, ia).endVertex();
        vc.vertex(mat, x, y - rSize * 1.45F, z).color(ir, ig, ib, ia).endVertex();
    }

    private static int toByte(float f) {
        return Mth.clamp(Math.round(f * 255.0F), 0, 255);
    }

    private static final class SyncedStatus {
        final int mask;
        int remainingTicks;

        SyncedStatus(int mask, int ttl) {
            this.mask = mask;
            this.remainingTicks = ttl;
        }
    }

    private static final class MobActionState {
        final int actionType;
        final int duration;
        int age;

        MobActionState(int actionType, int duration) {
            this.actionType = actionType;
            this.duration = duration;
        }
    }

    private static final class BurstFx {
        final int eventType;
        final double x, y, z, dirX, dirY, dirZ;
        final int maxAge;
        int age;

        BurstFx(int eventType, double x, double y, double z,
                double dirX, double dirY, double dirZ, int maxAge) {
            this.eventType = eventType;
            this.x = x;
            this.y = y;
            this.z = z;
            this.dirX = dirX;
            this.dirY = dirY;
            this.dirZ = dirZ;
            this.maxAge = maxAge;
        }
    }

    private static final class BeamFx {
        final int beamType;
        final double sx, sy, sz, tx, ty, tz;
        final int maxAge;
        int age;

        BeamFx(int beamType, double sx, double sy, double sz,
               double tx, double ty, double tz, int maxAge) {
            this.beamType = beamType;
            this.sx = sx;
            this.sy = sy;
            this.sz = sz;
            this.tx = tx;
            this.ty = ty;
            this.tz = tz;
            this.maxAge = maxAge;
        }
    }

    private static final class Phase2BRenderType extends RenderType {

        private static final Map<ResourceLocation, RenderType> LIGHTNING_CACHE = new ConcurrentHashMap<>();

        private static final RenderType PURE_COLOR_LIGHTNING = create(
                "goetyarcana_p2b_pure_lightning",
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

        private Phase2BRenderType(String name, VertexFormat fmt, VertexFormat.Mode mode, int bufSize,
                                  boolean affectsCrumbling, boolean sortOnUpload, Runnable setup, Runnable clear) {
            super(name, fmt, mode, bufSize, affectsCrumbling, sortOnUpload, setup, clear);
        }

        private static RenderType lightning(ResourceLocation tex) {
            return LIGHTNING_CACHE.computeIfAbsent(tex, t -> create(
                    "goetyarcana_p2b_tex_lightning_" + t.getPath(),
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                            .setTextureState(new RenderStateShard.TextureStateShard(t, false, false))
                            .setTransparencyState(LIGHTNING_TRANSPARENCY)
                            .setWriteMaskState(COLOR_WRITE)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setCullState(NO_CULL)
                            .setOverlayState(OVERLAY)
                            .setLightmapState(LIGHTMAP)
                            .createCompositeState(false)
            ));
        }
    }
}
