package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.ShriekBossBannerHud;
import com.goetyarcana.event.ShriekPhase3Visuals;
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
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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

/**
 * 尖啸之夜 Phase 3 V2 纯原生 3D 特效、骨骼动画插值与音效总控。
 * <ul>
 *   <li>精英怪「尖啸拼骸」1B 三魂撕裂现场拼装 + V2 砸地冲击波 / 胸口核心蓄力聚能与破核碎爆 / 副颅虚空尖啸音爆；</li>
 *   <li>异形武器「骸啸裂颚」60fps 骨骼变形插值与世界 3D 特效（含短按臂炮防 IDLE 误清与 5-tick 展盾防误闪修复）；</li>
 *   <li>全自定义 RenderType 显式声明 {@code COLOR_WRITE + LEQUAL_DEPTH_TEST + LIGHTNING_TRANSPARENCY}，严格成对使用 {@code pushPose/popPose}。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class ShriekPhase3FX {

    private static final ResourceLocation WHIP_SLASH_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/shriekmaw_whip_slash.png");
    private static final ResourceLocation HEX_SHIELD_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/shriekmaw_hex_shield.png");
    private static final ResourceLocation RIFT_CORE_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/effect/shriek_rift_core.png");

    private static final int FULL_LIGHT = 0xF000F0;
    private static final int MAX_CONCURRENT = 48;

    private static final Map<Integer, AmalgamActionState> AMALGAM_ACTIONS = new ConcurrentHashMap<>();
    private static final Map<Integer, Boolean> AMALGAM_CORE_EXPOSED = new ConcurrentHashMap<>();
    private static final Map<Integer, WeaponAnimState> WEAPON_ANIMS = new ConcurrentHashMap<>();
    private static final List<IntroAssembleFx> INTRO_FX = new ArrayList<>();
    private static final List<WorldBurstFx> BURST_FX = new ArrayList<>();

    private static long clientAge = 0L;

    static {
        ShriekPhase3Visuals.bindClientSinksEx(
                ShriekPhase3FX::handleAmalgamIntro,
                ShriekPhase3FX::handleAmalgamAction,
                ShriekBossBannerHud::updateBanner,
                ShriekPhase3FX::handleBannerEx,
                ShriekPhase3FX::handleAmalgamWorldFx,
                ShriekPhase3FX::handleWeaponTrigger
        );
    }

    private ShriekPhase3FX() {
    }

    public static RenderType getPureLightningType() {
        return Phase3RenderType.PURE_COLOR_LIGHTNING;
    }

    public static RenderType getLightningTexType(ResourceLocation tex) {
        return Phase3RenderType.lightning(tex);
    }

    // -----------------------------------------------------------------------
    // 精英怪动作与破笼态读取（供 ShriekAmalgamModel / Renderer 调用）
    // -----------------------------------------------------------------------

    public static int getAmalgamActionType(int entityId) {
        AmalgamActionState st = AMALGAM_ACTIONS.get(entityId);
        return st != null ? st.actionType : ShriekPhase3Visuals.ACTION_AMALGAM_NONE;
    }

    public static float getAmalgamActionProgress(int entityId) {
        AmalgamActionState st = AMALGAM_ACTIONS.get(entityId);
        if (st == null || st.duration <= 0) {
            return 0.0F;
        }
        float pt = Minecraft.getInstance().getFrameTime();
        return Mth.clamp((st.age + pt) / st.duration, 0.0F, 1.0F);
    }

    public static boolean isAmalgamIntroTranslucent(int entityId) {
        AmalgamActionState st = AMALGAM_ACTIONS.get(entityId);
        if (st == null || st.actionType != ShriekPhase3Visuals.ACTION_AMALGAM_INTRO_ASSEMBLE || st.duration <= 0) {
            return false;
        }
        float p = (st.age + Minecraft.getInstance().getFrameTime()) / st.duration;
        return p < 0.72F;
    }

    public static boolean isAmalgamCoreExposed(int entityId) {
        return Boolean.TRUE.equals(AMALGAM_CORE_EXPOSED.get(entityId));
    }

    // -----------------------------------------------------------------------
    // 武器动画快照（供 ShriekmawItemRenderer 60fps 驱动骨骼）
    // -----------------------------------------------------------------------

    public static final class WeaponAnimSnapshot {
        public final float whipT;
        public final float whipPhase;
        public final int whipCombo;
        public final float cannonT;
        public final float shieldT;
        public final float bashT;
        public final float recoilT;
        public final boolean parryCharged;

        public WeaponAnimSnapshot(float whipT, float cannonT, float shieldT,
                                  float bashT, float recoilT, boolean parryCharged) {
            this(whipT, whipT, 1, cannonT, shieldT, bashT, recoilT, parryCharged);
        }

        public WeaponAnimSnapshot(float whipT, float whipPhase, int whipCombo,
                                  float cannonT, float shieldT, float bashT,
                                  float recoilT, boolean parryCharged) {
            this.whipT = whipT;
            this.whipPhase = whipPhase;
            this.whipCombo = whipCombo;
            this.cannonT = cannonT;
            this.shieldT = shieldT;
            this.bashT = bashT;
            this.recoilT = recoilT;
            this.parryCharged = parryCharged;
        }
    }

    public static WeaponAnimSnapshot sampleWeaponAnim(Player player, ItemStack stack, float partialTick) {
        WeaponAnimState st = WEAPON_ANIMS.computeIfAbsent(player.getId(), id -> new WeaponAnimState());
        boolean usingShield = player.isUsingItem()
                && player.getUseItem() == stack
                && player.getTicksUsingItem() >= 5;
        CompoundTag tag = stack.getTag();
        boolean nbtCharged = tag != null && tag.getBoolean("shriekmaw_charged");

        float whip = Mth.clamp(Mth.lerp(partialTick, st.prevWhip, st.whip), 0.0F, 1.0F);
        float whipPhase = st.whipDuration > 0
                ? Mth.clamp((st.whipAge + partialTick) / st.whipDuration, 0.0F, 1.0F)
                : 0.0F;
        float cannon = Mth.clamp(Mth.lerp(partialTick, st.prevCannon, st.cannon), 0.0F, 1.0F);
        float shield = Mth.clamp(Math.max(usingShield ? st.shield : 0.0F, Mth.lerp(partialTick, st.prevShield, st.shield)), 0.0F, 1.0F);
        float bash = Mth.clamp(Mth.lerp(partialTick, st.prevBash, st.bash), 0.0F, 1.0F);
        float recoil = Mth.clamp(Mth.lerp(partialTick, st.prevRecoil, st.recoil), 0.0F, 1.0F);
        return new WeaponAnimSnapshot(whip, whipPhase, st.whipCombo, cannon, shield, bash, recoil, st.parryCharged || nbtCharged);
    }

    // -----------------------------------------------------------------------
    // 回调处理入口
    // -----------------------------------------------------------------------

    private static void handleBannerEx(int entityId, float hpRatio, float shieldRatio,
                                       int lineage, boolean coreExposed, boolean coreCharging,
                                       boolean showIntroBanner, int ttlTicks) {
        if (ttlTicks <= 0) {
            AMALGAM_CORE_EXPOSED.remove(entityId);
        } else {
            AMALGAM_CORE_EXPOSED.put(entityId, coreExposed || hpRatio <= 0.33F);
        }
        ShriekBossBannerHud.updateBannerEx(entityId, hpRatio, shieldRatio,
                lineage, coreExposed, coreCharging, showIntroBanner, ttlTicks);
    }

    private static void handleAmalgamIntro(int entityId, double ex, double ey, double ez, int durationTicks,
                                           double s1x, double s1y, double s1z, boolean hasS1,
                                           double s2x, double s2y, double s2z, boolean hasS2,
                                           double s3x, double s3y, double s3z, boolean hasS3) {
        int dur = Mth.clamp(durationTicks <= 0 ? 60 : durationTicks, 24, 120);
        AMALGAM_ACTIONS.put(entityId, new AmalgamActionState(ShriekPhase3Visuals.ACTION_AMALGAM_INTRO_ASSEMBLE, dur));

        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        double[] sx = new double[3];
        double[] sy = new double[3];
        double[] sz = new double[3];
        boolean[] realSacrifice = new boolean[]{hasS1, hasS2, hasS3};
        double[] inX = new double[]{s1x, s2x, s3x};
        double[] inY = new double[]{s1y, s2y, s3y};
        double[] inZ = new double[]{s1z, s2z, s3z};
        for (int i = 0; i < 3; i++) {
            if (realSacrifice[i]) {
                sx[i] = inX[i];
                sy[i] = inY[i];
                sz[i] = inZ[i];
            } else {
                double ang = Math.toRadians(i * 120.0D + 25.0D);
                sx[i] = ex + Math.cos(ang) * 4.4D;
                sy[i] = ey + 3.0D + (i % 2) * 0.6D;
                sz[i] = ez + Math.sin(ang) * 4.4D;
            }
        }
        synchronized (INTRO_FX) {
            if (INTRO_FX.size() >= MAX_CONCURRENT) {
                INTRO_FX.remove(0);
            }
            INTRO_FX.add(new IntroAssembleFx(entityId, ex, ey, ez, dur, sx, sy, sz, realSacrifice));
        }
        level.playLocalSound(ex, ey + 1.4D, ez, ModSounds.SHRIEK_AMALGAM_INTRO.get(),
                SoundSource.HOSTILE, 1.15F, 0.98F, false);
    }

    private static void handleAmalgamAction(int entityId, int actionType, int durationTicks) {
        if (actionType <= ShriekPhase3Visuals.ACTION_AMALGAM_NONE || durationTicks <= 0) {
            AMALGAM_ACTIONS.remove(entityId);
            return;
        }
        int dur = Mth.clamp(durationTicks, 6, 120);
        AMALGAM_ACTIONS.put(entityId, new AmalgamActionState(actionType, dur));

        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        Entity ent = level.getEntity(entityId);
        if (ent == null) {
            return;
        }
        Vec3 look = ent.getLookAngle();
        if (actionType == ShriekPhase3Visuals.ACTION_AMALGAM_LANTERN_SLAM) {
            int delay = Math.max(0, Math.round(dur * 0.45F));
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_SLAM,
                    ent.getX(), ent.getY() + 0.12D, ent.getZ(),
                    0.0D, 1.0D, 0.0D, false, 18, delay));
            level.playLocalSound(ent.getX(), ent.getY(), ent.getZ(), ModSounds.SHRIEK_AMALGAM_SLAM.get(),
                    SoundSource.HOSTILE, 1.05F, 0.96F, false);
        } else if (actionType == ShriekPhase3Visuals.ACTION_AMALGAM_CORE_BURST) {
            int chargeDur = Math.max(8, Math.round(dur * 0.65F));
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_CORE_CHARGE,
                    ent.getX(), ent.getY() + 1.45D, ent.getZ(),
                    look.x, look.y, look.z, false, chargeDur, 0));
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_CORE_BURST,
                    ent.getX(), ent.getY() + 1.35D, ent.getZ(),
                    0.0D, 1.0D, 0.0D, true, 16, chargeDur));
        } else if (actionType == ShriekPhase3Visuals.ACTION_AMALGAM_VOID_SCREAM) {
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_VOID_SCREAM,
                    ent.getX(), ent.getY() + 2.0D, ent.getZ(),
                    look.x, look.y, look.z, false, 16, 4));
        } else if (actionType == ShriekPhase3Visuals.ACTION_AMALGAM_CORE_STAGGER) {
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_CORE_BREAK,
                    ent.getX(), ent.getY() + 1.45D, ent.getZ(),
                    0.0D, 1.0D, 0.0D, true, 18, 0));
        }
    }

    private static void handleAmalgamWorldFx(int entityId, int fxKind,
                                            double x, double y, double z,
                                            double dx, double dy, double dz) {
        if (fxKind == ShriekPhase3Visuals.AMALGAM_FX_LANTERN_SLAM) {
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_SLAM, x, y + 0.12D, z, 0, 1, 0, false, 18, 0));
        } else if (fxKind == ShriekPhase3Visuals.AMALGAM_FX_CORE_CHARGE) {
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_CORE_CHARGE, x, y + 1.45D, z, dx, dy, dz, false, 20, 0));
        } else if (fxKind == ShriekPhase3Visuals.AMALGAM_FX_CORE_BURST) {
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_CORE_BURST, x, y + 1.35D, z, 0, 1, 0, true, 16, 0));
        } else if (fxKind == ShriekPhase3Visuals.AMALGAM_FX_CORE_BREAK || fxKind == ShriekPhase3Visuals.AMALGAM_FX_RIVET_SNAP) {
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_CORE_BREAK, x, y + 1.45D, z, 0, 1, 0, true, 18, 0));
        } else if (fxKind == ShriekPhase3Visuals.AMALGAM_FX_VOID_SCREAM) {
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_VOID_SCREAM, x, y + 2.0D, z, dx, dy, dz, false, 16, 0));
        }
    }

    private static void handleWeaponTrigger(int playerEntityId, int weaponState,
                                            double ox, double oy, double oz,
                                            double dx, double dy, double dz,
                                            boolean parryCharged, int durationTicks) {
        WeaponAnimState st = WEAPON_ANIMS.computeIfAbsent(playerEntityId, id -> new WeaponAnimState());
        st.parryCharged = parryCharged;

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Vec3 dir = new Vec3(dx, dy, dz);
        if (dir.lengthSqr() < 1.0E-6D) {
            dir = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            dir = dir.normalize();
        }

        if (weaponState == ShriekPhase3Visuals.WEAPON_STATE_WHIP) {
            st.whipCombo = -st.whipCombo;
            int whipDur = 11;
            st.whipAge = 0;
            st.whipDuration = whipDur;
            st.whipHoldTicks = Math.max(st.whipHoldTicks, Mth.clamp(durationTicks, 9, 16));
            st.cannonHoldTicks = 0;
            if (level != null) {
                addBurst(new WorldBurstFx(WorldBurstFx.KIND_WHIP_SLASH, ox, oy, oz, dir.x, dir.y, dir.z,
                        parryCharged, 11, 0, playerEntityId, st.whipCombo));
                level.playLocalSound(ox, oy, oz, ModSounds.SHRIEKMAW_WHIP.get(),
                        SoundSource.PLAYERS, 0.95F, 0.94F + level.random.nextFloat() * 0.12F, false);
            }
        } else if (weaponState == ShriekPhase3Visuals.WEAPON_STATE_CANNON) {
            st.cannonHoldTicks = Math.max(st.cannonHoldTicks, Mth.clamp(durationTicks, 12, 36));
            st.recoil = 1.0F;
            st.whipHoldTicks = 0;
            st.shieldHoldTicks = 0;
            if (level != null) {
                addBurst(new WorldBurstFx(WorldBurstFx.KIND_CANNON_BLAST, ox, oy, oz, dir.x, dir.y, dir.z,
                        parryCharged, 14, 0, playerEntityId, 1));
                level.playLocalSound(ox, oy, oz, ModSounds.SHRIEKMAW_CANNON.get(),
                        SoundSource.PLAYERS, 1.05F, parryCharged ? 0.86F : 1.00F, false);
            }
        } else if (weaponState == ShriekPhase3Visuals.WEAPON_STATE_BASH) {
            int bashDur = Mth.clamp(durationTicks, 8, 24);
            st.bashHoldTicks = Math.max(st.bashHoldTicks, bashDur);
            st.shieldHoldTicks = Math.max(st.shieldHoldTicks, st.bashHoldTicks + 4);
            if (level != null) {
                addBurst(new WorldBurstFx(WorldBurstFx.KIND_SHIELD_BASH, ox, oy, oz, dir.x, dir.y, dir.z,
                        parryCharged, bashDur, 0, playerEntityId, 1));
                level.playLocalSound(ox, oy, oz, ModSounds.SHRIEKMAW_SHIELD_BASH.get(),
                        SoundSource.PLAYERS, 1.08F, 0.98F, false);
            }
        } else if (weaponState == ShriekPhase3Visuals.WEAPON_STATE_SHIELD) {
            st.shieldHoldTicks = Math.max(st.shieldHoldTicks, Mth.clamp(durationTicks, 4, 40));
        } else {
            // 若玩家刚在同一次松手释放了短按臂炮（cannonHoldTicks > 10），保留套臂重炮姿态不被瞬间清零
            if (st.cannonHoldTicks <= 10) {
                st.cannonHoldTicks = 0;
            }
            st.shieldHoldTicks = 0;
            st.bashHoldTicks = 0;
        }
    }

    private static void addBurst(WorldBurstFx fx) {
        synchronized (BURST_FX) {
            if (BURST_FX.size() >= MAX_CONCURRENT) {
                BURST_FX.remove(0);
            }
            BURST_FX.add(fx);
        }
    }

    // -----------------------------------------------------------------------
    // Tick 推进与登出清理
    // -----------------------------------------------------------------------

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
        ShriekBossBannerHud.tickClient();

        if (!AMALGAM_ACTIONS.isEmpty()) {
            Iterator<Map.Entry<Integer, AmalgamActionState>> it = AMALGAM_ACTIONS.entrySet().iterator();
            while (it.hasNext()) {
                AmalgamActionState st = it.next().getValue();
                if (++st.age >= st.duration) {
                    it.remove();
                }
            }
        }

        // 实时检测持盾玩家（至少按住 >= 5 ticks 才展盾，防止短按臂炮瞬间闪盾误播音效）
        ClientLevel level = mc.level;
        if (level != null) {
            for (Player p : level.players()) {
                ItemStack active = p.getUseItem();
                if (p.isUsingItem()
                        && p.getTicksUsingItem() >= 5
                        && active.getItem().getClass().getSimpleName().contains("Shriekmaw")) {
                    WeaponAnimState st = WEAPON_ANIMS.computeIfAbsent(p.getId(), id -> new WeaponAnimState());
                    if (!st.wasUsingShield) {
                        level.playLocalSound(p.getX(), p.getY() + 1.0D, p.getZ(),
                                ModSounds.SHRIEKMAW_SHIELD_OPEN.get(), SoundSource.PLAYERS, 0.85F, 1.0F, false);
                    }
                    st.wasUsingShield = true;
                    st.shieldHoldTicks = Math.max(st.shieldHoldTicks, 2);
                } else {
                    WeaponAnimState st = WEAPON_ANIMS.get(p.getId());
                    if (st != null) {
                        st.wasUsingShield = false;
                    }
                }
            }
        }

        if (!WEAPON_ANIMS.isEmpty()) {
            Iterator<Map.Entry<Integer, WeaponAnimState>> it = WEAPON_ANIMS.entrySet().iterator();
            while (it.hasNext()) {
                WeaponAnimState st = it.next().getValue();
                st.step();
                if (st.isIdle()) {
                    it.remove();
                }
            }
        }

        synchronized (INTRO_FX) {
            Iterator<IntroAssembleFx> it = INTRO_FX.iterator();
            while (it.hasNext()) {
                IntroAssembleFx fx = it.next();
                if (++fx.age >= fx.duration) {
                    it.remove();
                }
            }
        }

        synchronized (BURST_FX) {
            Iterator<WorldBurstFx> it = BURST_FX.iterator();
            while (it.hasNext()) {
                WorldBurstFx fx = it.next();
                if (fx.delayTicks > 0) {
                    fx.delayTicks--;
                    continue;
                }
                if (++fx.age >= fx.maxAge) {
                    it.remove();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        AMALGAM_ACTIONS.clear();
        AMALGAM_CORE_EXPOSED.clear();
        WEAPON_ANIMS.clear();
        ShriekBossBannerHud.clear();
        synchronized (INTRO_FX) {
            INTRO_FX.clear();
        }
        synchronized (BURST_FX) {
            BURST_FX.clear();
        }
    }

    // -----------------------------------------------------------------------
    // 世界 3D 渲染管线（AFTER_PARTICLES）
    // -----------------------------------------------------------------------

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

        List<IntroAssembleFx> introSnap;
        synchronized (INTRO_FX) {
            introSnap = INTRO_FX.isEmpty() ? List.of() : new ArrayList<>(INTRO_FX);
        }
        List<WorldBurstFx> burstSnap;
        synchronized (BURST_FX) {
            burstSnap = BURST_FX.isEmpty() ? List.of() : new ArrayList<>(BURST_FX);
        }
        if (introSnap.isEmpty() && burstSnap.isEmpty()) {
            return;
        }

        float pt = event.getPartialTick();
        PoseStack poseStack = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        Quaternionf camRot = event.getCamera().rotation();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);

        for (IntroAssembleFx fx : introSnap) {
            renderIntroAssembleFx(fx, pt, poseStack, buffers, camRot);
        }
        for (WorldBurstFx fx : burstSnap) {
            if (fx.delayTicks <= 0) {
                renderWorldBurstFx(level, fx, pt, poseStack, buffers);
            }
        }

        poseStack.popPose();
        buffers.endBatch();
    }

    private static void renderIntroAssembleFx(IntroAssembleFx fx, float pt, PoseStack poseStack,
                                              MultiBufferSource.BufferSource buffers, Quaternionf camRot) {
        float p = Mth.clamp((fx.age + pt) / Math.max(1, fx.duration), 0.0F, 1.0F);
        double tx = fx.ex;
        double ty = fx.ey + 1.35D;
        double tz = fx.ez;

        // 0~0.72：三路吸魂光束 + 虚空补位裂隙核心
        if (p < 0.76F) {
            float beamAlpha = Mth.clamp(1.0F - Math.max(0.0F, p - 0.56F) / 0.20F, 0.0F, 1.0F);
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            VertexConsumer texVc = buffers.getBuffer(Phase3RenderType.lightning(RIFT_CORE_TEX));

            for (int i = 0; i < 3; i++) {
                float r = (i == 0) ? 0.32F : (i == 1 ? 0.20F : 0.78F);
                float g = (i == 0) ? 0.94F : (i == 1 ? 0.88F : 0.42F);
                float b = 1.00F;

                if (!fx.realSacrifice[i]) {
                    poseStack.pushPose();
                    poseStack.translate(fx.sx[i], fx.sy[i], fx.sz[i]);
                    poseStack.mulPose(camRot);
                    poseStack.mulPose(Axis.ZP.rotationDegrees((fx.age + pt) * (i == 2 ? -9.0F : 8.0F)));
                    float rSize = 0.72F * Mth.sin(Math.min(1.0F, p / 0.70F) * (float) Math.PI);
                    emitBillboardQuad(texVc, poseStack.last().pose(), poseStack.last().normal(), rSize, r, g, b, beamAlpha * 0.92F);
                    poseStack.popPose();
                }

                poseStack.pushPose();
                Matrix4f mat = poseStack.last().pose();
                int segs = 12;
                double ddx = tx - fx.sx[i];
                double ddy = ty - fx.sy[i];
                double ddz = tz - fx.sz[i];
                Vec3 dir = new Vec3(ddx, ddy, ddz);
                Vec3 up = Math.abs(dir.y) > 0.92D ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
                Vec3 side = dir.cross(up).normalize();
                Vec3 binorm = side.cross(dir).normalize();

                for (int s = 0; s < segs; s++) {
                    float t0 = s / (float) segs;
                    float t1 = (s + 1) / (float) segs;
                    float w0 = Mth.sin(t0 * (float) Math.PI) * 0.28F;
                    float w1 = Mth.sin(t1 * (float) Math.PI) * 0.28F;
                    float ph0 = t0 * 8.0F - (fx.age + pt) * 0.45F + i * 2.1F;
                    float ph1 = t1 * 8.0F - (fx.age + pt) * 0.45F + i * 2.1F;

                    double p0x = fx.sx[i] + ddx * t0 + (side.x * Mth.cos(ph0) + binorm.x * Mth.sin(ph0)) * w0;
                    double p0y = fx.sy[i] + ddy * t0 + (side.y * Mth.cos(ph0) + binorm.y * Mth.sin(ph0)) * w0;
                    double p0z = fx.sz[i] + ddz * t0 + (side.z * Mth.cos(ph0) + binorm.z * Mth.sin(ph0)) * w0;

                    double p1x = fx.sx[i] + ddx * t1 + (side.x * Mth.cos(ph1) + binorm.x * Mth.sin(ph1)) * w1;
                    double p1y = fx.sy[i] + ddy * t1 + (side.y * Mth.cos(ph1) + binorm.y * Mth.sin(ph1)) * w1;
                    double p1z = fx.sz[i] + ddz * t1 + (side.z * Mth.cos(ph1) + binorm.z * Mth.sin(ph1)) * w1;

                    float hw = 0.08F;
                    int ir = toByte(r), ig = toByte(g), ib = toByte(b), ia = toByte(beamAlpha * 0.82F);
                    pureVc.vertex(mat, (float) (p0x - side.x * hw), (float) (p0y - side.y * hw), (float) (p0z - side.z * hw)).color(ir, ig, ib, ia).endVertex();
                    pureVc.vertex(mat, (float) (p0x + side.x * hw), (float) (p0y + side.y * hw), (float) (p0z + side.z * hw)).color(ir, ig, ib, ia).endVertex();
                    pureVc.vertex(mat, (float) (p1x + side.x * hw), (float) (p1y + side.y * hw), (float) (p1z + side.z * hw)).color(ir, ig, ib, ia).endVertex();
                    pureVc.vertex(mat, (float) (p1x - side.x * hw), (float) (p1y - side.y * hw), (float) (p1z - side.z * hw)).color(ir, ig, ib, ia).endVertex();
                }
                poseStack.popPose();
            }
        }

        // 0.72~1.00：砸地重震冲击波环 + 核心爆发碎芒
        if (p >= 0.70F) {
            float rp = Mth.clamp((p - 0.70F) / 0.30F, 0.0F, 1.0F);
            float ease = 1.0F - (1.0F - rp) * (1.0F - rp);
            float alpha = 1.0F - rp * rp;
            poseStack.pushPose();
            poseStack.translate(fx.ex, fx.ey + 0.14D, fx.ez);
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            emitRing(pureVc, poseStack.last().pose(), 0.55F + ease * 4.20F, 0.28F, 0.32F, 0.94F, 1.0F, alpha * 0.90F);
            emitRing(pureVc, poseStack.last().pose(), 0.35F + ease * 2.80F, 0.22F, 0.78F, 0.42F, 1.0F, alpha * 0.82F);
            poseStack.popPose();
        }
    }

    private static void renderWorldBurstFx(ClientLevel level, WorldBurstFx fx, float pt,
                                           PoseStack poseStack, MultiBufferSource.BufferSource buffers) {
        float p = Mth.clamp((fx.age + pt) / Math.max(1, fx.maxAge), 0.0F, 1.0F);
        float alpha = 1.0F - p * p;

        if (fx.kind == WorldBurstFx.KIND_WHIP_SLASH) {
            // 5.5 格实感断面长鞭 3D 轨：右手起鞭 -> 弯曲高压魂筋链（14 段）-> 5 枚骨刃节块 -> 5.5 格尽头斩弧
            Vec3 forward = new Vec3(fx.dx, fx.dy, fx.dz);
            if (forward.lengthSqr() < 1.0E-6D) {
                forward = new Vec3(0.0D, 0.0D, 1.0D);
            } else {
                forward = forward.normalize();
            }
            Vec3 worldUp = Math.abs(forward.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 right = forward.cross(worldUp).normalize();
            Vec3 up = right.cross(forward).normalize();
            double dirSign = fx.comboDir >= 0 ? 1.0D : -1.0D;

            Vec3 origin = new Vec3(fx.x, fx.y, fx.z).add(right.scale(0.32D)).add(up.scale(-0.14D));
            Entity owner = fx.ownerEntityId >= 0 ? level.getEntity(fx.ownerEntityId) : null;
            if (owner != null) {
                origin = owner.getEyePosition(pt).add(right.scale(0.32D)).add(up.scale(-0.20D));
            }

            float reachEnv = Mth.sin(Mth.clamp(p * 1.12F, 0.0F, 1.0F) * (float) Math.PI);
            double maxDist = 5.5D * (0.35D + 0.65D * reachEnv);
            double sweepAngle = (-0.95D + p * 1.90D) * dirSign;

            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            poseStack.pushPose();
            Matrix4f mat = poseStack.last().pose();
            int segs = 14;
            float rCore = fx.charged ? 0.90F : 0.42F;
            float gCore = fx.charged ? 0.50F : 0.95F;
            for (int s = 0; s < segs; s++) {
                float t0 = s / (float) segs;
                float t1 = (s + 1) / (float) segs;
                Vec3 pt0 = sampleWhipPoint(origin, forward, right, up, maxDist, t0, sweepAngle, dirSign, p);
                Vec3 pt1 = sampleWhipPoint(origin, forward, right, up, maxDist, t1, sweepAngle, dirSign, p);
                float hw = (0.045F + 0.035F * (1.0F - t0)) * (0.4F + 0.6F * alpha);
                Vec3 side = right.scale(hw * 0.72D).add(up.scale(hw * 0.72D * dirSign));
                int ir = toByte(t0 > 0.55F || fx.charged ? 0.85F : rCore);
                int ig = toByte(t0 > 0.55F || fx.charged ? 0.46F : gCore);
                int ib = 255;
                int ia = toByte(alpha * (0.72F + 0.25F * t0));
                pureVc.vertex(mat, (float) (pt0.x - side.x), (float) (pt0.y - side.y), (float) (pt0.z - side.z)).color(ir, ig, ib, ia).endVertex();
                pureVc.vertex(mat, (float) (pt0.x + side.x), (float) (pt0.y + side.y), (float) (pt0.z + side.z)).color(ir, ig, ib, ia).endVertex();
                pureVc.vertex(mat, (float) (pt1.x + side.x), (float) (pt1.y + side.y), (float) (pt1.z + side.z)).color(ir, ig, ib, ia).endVertex();
                pureVc.vertex(mat, (float) (pt1.x - side.x), (float) (pt1.y - side.y), (float) (pt1.z - side.z)).color(ir, ig, ib, ia).endVertex();

                // 5 枚断面骨刃飞散节块
                if (s == 3 || s == 5 || s == 8 || s == 10 || s == 13) {
                    float nodeW = 0.14F * alpha;
                    Vec3 nodeSide = right.scale(nodeW).add(up.scale(-nodeW * 0.55D * dirSign));
                    Vec3 nodeFwd = forward.scale(0.18D);
                    int na = toByte(alpha * 0.95F);
                    pureVc.vertex(mat, (float) (pt1.x - nodeSide.x), (float) (pt1.y - nodeSide.y), (float) (pt1.z - nodeSide.z)).color(218, 250, 255, na).endVertex();
                    pureVc.vertex(mat, (float) (pt1.x + nodeSide.x), (float) (pt1.y + nodeSide.y), (float) (pt1.z + nodeSide.z)).color(218, 250, 255, na).endVertex();
                    pureVc.vertex(mat, (float) (pt1.x + nodeFwd.x + nodeSide.x * 0.4D), (float) (pt1.y + nodeFwd.y + nodeSide.y * 0.4D), (float) (pt1.z + nodeFwd.z + nodeSide.z * 0.4D)).color(140, 244, 255, na).endVertex();
                    pureVc.vertex(mat, (float) (pt1.x + nodeFwd.x - nodeSide.x * 0.4D), (float) (pt1.y + nodeFwd.y - nodeSide.y * 0.4D), (float) (pt1.z + nodeFwd.z - nodeSide.z * 0.4D)).color(140, 244, 255, na).endVertex();
                }
            }
            poseStack.popPose();

            // 4.0~5.5 格末端扫开的破空裂颚斩弧
            Vec3 tipPos = origin.add(forward.scale(Math.max(2.6D, maxDist * 0.88D)));
            poseStack.pushPose();
            poseStack.translate(tipPos.x, tipPos.y, tipPos.z);
            float yaw = (float) Math.atan2(forward.x, forward.z);
            poseStack.mulPose(Axis.YP.rotation(yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(68.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees((float) (dirSign * (-28.0D + p * 60.0D))));
            float half = 2.40F + p * 0.90F;
            VertexConsumer vc = buffers.getBuffer(Phase3RenderType.lightning(WHIP_SLASH_TEX));
            float r = fx.charged ? 0.88F : 0.45F;
            float g = fx.charged ? 0.55F : 0.95F;
            emitBillboardQuad(vc, poseStack.last().pose(), poseStack.last().normal(), half, r, g, 1.0F, alpha * 0.92F);
            poseStack.popPose();
        } else if (fx.kind == WorldBurstFx.KIND_CANNON_BLAST || fx.kind == WorldBurstFx.KIND_AMALGAM_VOID_SCREAM) {
            boolean isScream = (fx.kind == WorldBurstFx.KIND_AMALGAM_VOID_SCREAM);
            Vec3 forward = new Vec3(fx.dx, fx.dy, fx.dz);
            if (forward.lengthSqr() < 1.0E-6D) {
                forward = new Vec3(0.0D, 0.0D, 1.0D);
            } else {
                forward = forward.normalize();
            }
            Quaternionf align = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                    (float) forward.x, (float) forward.y, (float) forward.z);
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            for (int k = 0; k < 3; k++) {
                float rp = Mth.clamp(p * 1.15F - k * 0.14F, 0.0F, 1.0F);
                if (rp <= 0.01F) {
                    continue;
                }
                double dist = 0.8D + rp * (isScream ? 7.8D : 5.2D);
                poseStack.pushPose();
                poseStack.translate(fx.x + forward.x * dist, fx.y + forward.y * dist, fx.z + forward.z * dist);
                poseStack.mulPose(align);
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                float r = isScream ? (k == 1 ? 0.48F : 0.82F) : ((k == 1 || fx.charged) ? 0.82F : 0.34F);
                float g = isScream ? (k == 1 ? 0.95F : 0.38F) : ((k == 1 || fx.charged) ? 0.45F : 0.94F);
                emitRing(pureVc, poseStack.last().pose(),
                        0.28F + rp * ((isScream ? 1.05F : 0.85F) + k * 0.18F),
                        isScream ? 0.14F : 0.12F, r, g, 1.0F, (1.0F - rp) * 0.92F);
                poseStack.popPose();
            }
        } else if (fx.kind == WorldBurstFx.KIND_SHIELD_BASH) {
            // 举盾冲撞跟随尖锥气罩：紧贴玩家实体当前位置前方 1.15 格突进
            Vec3 forward = new Vec3(fx.dx, fx.dy, fx.dz);
            if (forward.lengthSqr() < 1.0E-6D) {
                forward = new Vec3(0.0D, 0.0D, 1.0D);
            } else {
                forward = forward.normalize();
            }
            double bx = fx.x;
            double by = fx.y;
            double bz = fx.z;
            Entity owner = fx.ownerEntityId >= 0 ? level.getEntity(fx.ownerEntityId) : null;
            if (owner != null) {
                Vec3 pos = owner.getPosition(pt);
                bx = pos.x;
                by = pos.y + 1.05D;
                bz = pos.z;
                Vec3 look = owner.getLookAngle();
                Vec3 horiz = new Vec3(look.x, 0.0D, look.z);
                if (horiz.lengthSqr() > 1.0E-4D) {
                    forward = horiz.normalize();
                }
            } else {
                double travel = p * 4.5D;
                bx += forward.x * travel;
                by += forward.y * travel;
                bz += forward.z * travel;
            }
            Quaternionf align = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                    (float) forward.x, (float) forward.y, (float) forward.z);
            poseStack.pushPose();
            poseStack.translate(bx + forward.x * 1.15D, by + forward.y * 1.15D, bz + forward.z * 1.15D);
            poseStack.mulPose(align);
            VertexConsumer hexVc = buffers.getBuffer(Phase3RenderType.lightning(HEX_SHIELD_TEX));
            emitBillboardQuad(hexVc, poseStack.last().pose(), poseStack.last().normal(), 1.18F, 0.48F, 0.96F, 1.0F, alpha * 0.92F);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            emitRing(pureVc, poseStack.last().pose(), 0.92F + p * 1.15F, 0.20F, 0.78F, 0.46F, 1.0F, alpha * 0.86F);
            poseStack.popPose();
        } else if (fx.kind == WorldBurstFx.KIND_AMALGAM_SLAM) {
            float ease = 1.0F - (1.0F - p) * (1.0F - p);
            poseStack.pushPose();
            poseStack.translate(fx.x, fx.y, fx.z);
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            emitRing(pureVc, poseStack.last().pose(), 0.55F + ease * 5.20F, 0.34F, 0.30F, 0.94F, 1.0F, alpha * 0.92F);
            emitRing(pureVc, poseStack.last().pose(), 0.35F + ease * 3.60F, 0.24F, 0.76F, 0.42F, 1.0F, alpha * 0.85F);
            poseStack.popPose();
        } else if (fx.kind == WorldBurstFx.KIND_AMALGAM_CORE_CHARGE) {
            // 向内收缩的双倾斜聚能环：提示玩家胸口核心正在蓄力可打断
            float shrink = 1.0F - p * 0.78F;
            float pulse = 0.55F + 0.45F * Mth.sin((fx.age + pt) * 0.85F);
            poseStack.pushPose();
            poseStack.translate(fx.x, fx.y, fx.z);
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees((fx.age + pt) * 14.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(62.0F));
            emitRing(pureVc, poseStack.last().pose(), 0.35F + shrink * 1.65F, 0.16F, 0.42F, 0.95F, 1.0F, pulse * 0.90F);
            poseStack.popPose();
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(-(fx.age + pt) * 18.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(58.0F));
            emitRing(pureVc, poseStack.last().pose(), 0.25F + shrink * 1.25F, 0.14F, 0.84F, 0.44F, 1.0F, pulse * 0.86F);
            poseStack.popPose();
            poseStack.popPose();
        } else if (fx.kind == WorldBurstFx.KIND_AMALGAM_CORE_BURST) {
            float ease = 1.0F - (1.0F - p) * (1.0F - p);
            poseStack.pushPose();
            poseStack.translate(fx.x, fx.y, fx.z);
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            emitRing(pureVc, poseStack.last().pose(), 0.50F + ease * 7.80F, 0.36F, 0.54F, 0.98F, 1.0F, alpha * 0.94F);
            poseStack.mulPose(Axis.XP.rotationDegrees(28.0F));
            emitRing(pureVc, poseStack.last().pose(), 0.40F + ease * 6.40F, 0.26F, 0.84F, 0.46F, 1.0F, alpha * 0.88F);
            poseStack.popPose();
        } else if (fx.kind == WorldBurstFx.KIND_AMALGAM_CORE_BREAK) {
            // 破核打断成功：暗金 + 白青爆裂环
            float ease = 1.0F - (1.0F - p) * (1.0F - p);
            poseStack.pushPose();
            poseStack.translate(fx.x, fx.y, fx.z);
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            emitRing(pureVc, poseStack.last().pose(), 0.45F + ease * 3.80F, 0.28F, 1.00F, 0.86F, 0.45F, alpha * 0.96F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(54.0F));
            emitRing(pureVc, poseStack.last().pose(), 0.35F + ease * 2.90F, 0.22F, 0.65F, 0.98F, 1.0F, alpha * 0.90F);
            poseStack.popPose();
        }
    }

    // -----------------------------------------------------------------------
    // 顶点绘制工具
    // -----------------------------------------------------------------------

    private static Vec3 sampleWhipPoint(Vec3 origin, Vec3 forward, Vec3 right, Vec3 up,
                                        double maxDist, float t, double sweepAngle, double dirSign, float p) {
        double dist = maxDist * t;
        double bend = Math.sin(t * Math.PI) * (0.55D + 0.35D * (1.0D - p)) * dirSign;
        double lat = Math.sin(sweepAngle * t) * dist * 0.38D + bend * 0.55D;
        double vert = Math.sin(t * Math.PI * 1.35D) * 0.35D * dirSign - (1.0D - t) * 0.10D;
        return origin.add(forward.scale(dist)).add(right.scale(lat)).add(up.scale(vert));
    }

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

    private static void emitRing(VertexConsumer vc, Matrix4f mat, float radius, float width,
                                 float r, float g, float b, float a) {
        int segs = 28;
        float innerR = Math.max(0.05F, radius - width * 0.5F);
        float outerR = radius + width * 0.5F;
        int ir = toByte(r), ig = toByte(g), ib = toByte(b), ia = toByte(a);
        for (int i = 0; i < segs; i++) {
            float a0 = (i / (float) segs) * ((float) Math.PI * 2.0F);
            float a1 = ((i + 1) / (float) segs) * ((float) Math.PI * 2.0F);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.vertex(mat, c0 * innerR, 0.0F, s0 * innerR).color(ir, ig, ib, ia).endVertex();
            vc.vertex(mat, c0 * outerR, 0.0F, s0 * outerR).color(ir, ig, ib, ia).endVertex();
            vc.vertex(mat, c1 * outerR, 0.0F, s1 * outerR).color(ir, ig, ib, ia).endVertex();
            vc.vertex(mat, c1 * innerR, 0.0F, s1 * innerR).color(ir, ig, ib, ia).endVertex();
        }
    }

    private static int toByte(float f) {
        return Mth.clamp(Math.round(f * 255.0F), 0, 255);
    }

    // -----------------------------------------------------------------------
    // 内部状态数据结构与 RenderType 定义
    // -----------------------------------------------------------------------

    private static final class AmalgamActionState {
        final int actionType;
        final int duration;
        int age;

        AmalgamActionState(int actionType, int duration) {
            this.actionType = actionType;
            this.duration = duration;
        }
    }

    private static final class WeaponAnimState {
        float whip, prevWhip;
        float cannon, prevCannon;
        float shield, prevShield;
        float bash, prevBash;
        float recoil, prevRecoil;
        int whipHoldTicks;
        int whipAge;
        int whipDuration = 11;
        int whipCombo = 1;
        int cannonHoldTicks;
        int shieldHoldTicks;
        int bashHoldTicks;
        boolean parryCharged;
        boolean wasUsingShield;

        void step() {
            prevWhip = whip;
            prevCannon = cannon;
            prevShield = shield;
            prevBash = bash;
            prevRecoil = recoil;

            float whipTarget = whipHoldTicks > 0 ? 1.0F : 0.0F;
            float cannonTarget = cannonHoldTicks > 0 ? 1.0F : 0.0F;
            float shieldTarget = shieldHoldTicks > 0 ? 1.0F : 0.0F;
            float bashTarget = bashHoldTicks > 0 ? 1.0F : 0.0F;

            whip += (whipTarget - whip) * (whipHoldTicks > 0 ? 0.65F : 0.30F);
            cannon += (cannonTarget - cannon) * (cannonHoldTicks > 0 ? 0.45F : 0.22F);
            shield += (shieldTarget - shield) * (shieldHoldTicks > 0 ? 0.42F : 0.26F);
            bash += (bashTarget - bash) * (bashHoldTicks > 0 ? 0.55F : 0.30F);
            recoil *= 0.65F;

            if (whipHoldTicks > 0) {
                whipHoldTicks--;
                if (whipAge < whipDuration) {
                    whipAge++;
                }
            }
            if (cannonHoldTicks > 0) cannonHoldTicks--;
            if (shieldHoldTicks > 0) shieldHoldTicks--;
            if (bashHoldTicks > 0) bashHoldTicks--;
        }

        boolean isIdle() {
            return whipHoldTicks <= 0 && cannonHoldTicks <= 0 && shieldHoldTicks <= 0 && bashHoldTicks <= 0
                    && whip < 0.01F && cannon < 0.01F && shield < 0.01F && bash < 0.01F && recoil < 0.01F
                    && !parryCharged && !wasUsingShield;
        }
    }

    private static final class IntroAssembleFx {
        final int entityId;
        final double ex, ey, ez;
        final int duration;
        final double[] sx, sy, sz;
        final boolean[] realSacrifice;
        int age;

        IntroAssembleFx(int entityId, double ex, double ey, double ez, int duration,
                        double[] sx, double[] sy, double[] sz, boolean[] realSacrifice) {
            this.entityId = entityId;
            this.ex = ex;
            this.ey = ey;
            this.ez = ez;
            this.duration = duration;
            this.sx = sx;
            this.sy = sy;
            this.sz = sz;
            this.realSacrifice = realSacrifice;
        }
    }

    private static final class WorldBurstFx {
        static final int KIND_WHIP_SLASH = 0;
        static final int KIND_CANNON_BLAST = 1;
        static final int KIND_SHIELD_BASH = 2;
        static final int KIND_AMALGAM_SLAM = 3;
        static final int KIND_AMALGAM_CORE_CHARGE = 4;
        static final int KIND_AMALGAM_CORE_BURST = 5;
        static final int KIND_AMALGAM_CORE_BREAK = 6;
        static final int KIND_AMALGAM_VOID_SCREAM = 7;

        final int kind;
        final double x, y, z, dx, dy, dz;
        final boolean charged;
        final int maxAge;
        final int ownerEntityId;
        final int comboDir;
        int delayTicks;
        int age;

        WorldBurstFx(int kind, double x, double y, double z,
                     double dx, double dy, double dz, boolean charged, int maxAge, int delayTicks) {
            this(kind, x, y, z, dx, dy, dz, charged, maxAge, delayTicks, -1, 1);
        }

        WorldBurstFx(int kind, double x, double y, double z,
                     double dx, double dy, double dz, boolean charged,
                     int maxAge, int delayTicks, int ownerEntityId, int comboDir) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.z = z;
            this.dx = dx;
            this.dy = dy;
            this.dz = dz;
            this.charged = charged;
            this.maxAge = maxAge;
            this.delayTicks = delayTicks;
            this.ownerEntityId = ownerEntityId;
            this.comboDir = comboDir;
        }
    }

    private static final class Phase3RenderType extends RenderType {

        private static final Map<ResourceLocation, RenderType> LIGHTNING_CACHE = new ConcurrentHashMap<>();

        private static final RenderType PURE_COLOR_LIGHTNING = create(
                "goetyarcana_p3_pure_lightning",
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

        private Phase3RenderType(String name, VertexFormat fmt, VertexFormat.Mode mode, int bufSize,
                                 boolean affectsCrumbling, boolean sortOnUpload, Runnable setup, Runnable clear) {
            super(name, fmt, mode, bufSize, affectsCrumbling, sortOnUpload, setup, clear);
        }

        private static RenderType lightning(ResourceLocation tex) {
            return LIGHTNING_CACHE.computeIfAbsent(tex, t -> create(
                    "goetyarcana_p3_tex_lightning_" + t.getPath(),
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
