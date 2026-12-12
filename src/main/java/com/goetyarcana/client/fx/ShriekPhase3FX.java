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
 * 尖啸之夜 Phase 3 纯原生 3D 特效、骨骼动画插值与音效总控。
 * <ul>
 *   <li>精英怪「尖啸拼骸」1B 三魂撕裂现场拼装：真实献祭小怪或虚空补位裂隙的三路螺旋吸魂流 + 三拍咬合星爆 + 落地震荡环；</li>
 *   <li>异形武器「骸啸裂颚」60fps 骨骼变形插值与世界 3D 特效：5.5 格断面蛇腹鞭刃斩弧、套臂重炮穿透脉冲、尖锥魂盾冲撞气罩；</li>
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
    private static final Map<Integer, WeaponAnimState> WEAPON_ANIMS = new ConcurrentHashMap<>();
    private static final List<IntroAssembleFx> INTRO_FX = new ArrayList<>();
    private static final List<WorldBurstFx> BURST_FX = new ArrayList<>();

    private static long clientAge = 0L;

    static {
        ShriekPhase3Visuals.bindClientSinks(
                ShriekPhase3FX::handleAmalgamIntro,
                ShriekPhase3FX::handleAmalgamAction,
                ShriekBossBannerHud::updateBanner,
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
    // 精英怪动作状态读取（供 ShriekAmalgamModel / Renderer 调用）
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

    // -----------------------------------------------------------------------
    // 武器动画快照（供 ShriekmawItemRenderer 60fps 驱动骨骼）
    // -----------------------------------------------------------------------

    public static final class WeaponAnimSnapshot {
        public final float whipT;
        public final float cannonT;
        public final float shieldT;
        public final float bashT;
        public final float recoilT;
        public final boolean parryCharged;

        public WeaponAnimSnapshot(float whipT, float cannonT, float shieldT,
                                  float bashT, float recoilT, boolean parryCharged) {
            this.whipT = whipT;
            this.cannonT = cannonT;
            this.shieldT = shieldT;
            this.bashT = bashT;
            this.recoilT = recoilT;
            this.parryCharged = parryCharged;
        }
    }

    public static WeaponAnimSnapshot sampleWeaponAnim(Player player, ItemStack stack, float partialTick) {
        WeaponAnimState st = WEAPON_ANIMS.computeIfAbsent(player.getId(), id -> new WeaponAnimState());
        boolean usingShield = player.isUsingItem() && player.getUseItem() == stack;
        CompoundTag tag = stack.getTag();
        boolean nbtCharged = tag != null && tag.getBoolean("shriekmaw_charged");

        float whip = Mth.clamp(Mth.lerp(partialTick, st.prevWhip, st.whip), 0.0F, 1.0F);
        float cannon = Mth.clamp(Mth.lerp(partialTick, st.prevCannon, st.cannon), 0.0F, 1.0F);
        float shield = Mth.clamp(Math.max(usingShield ? st.shield : 0.0F, Mth.lerp(partialTick, st.prevShield, st.shield)), 0.0F, 1.0F);
        float bash = Mth.clamp(Mth.lerp(partialTick, st.prevBash, st.bash), 0.0F, 1.0F);
        float recoil = Mth.clamp(Mth.lerp(partialTick, st.prevRecoil, st.recoil), 0.0F, 1.0F);
        return new WeaponAnimSnapshot(whip, cannon, shield, bash, recoil, st.parryCharged || nbtCharged);
    }

    // -----------------------------------------------------------------------
    // 回调处理入口
    // -----------------------------------------------------------------------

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
        // 不足 3 个真实献祭位置时，自动沿 120° 方位在高空生成虚空裂隙补位点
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
        AMALGAM_ACTIONS.put(entityId, new AmalgamActionState(actionType, Mth.clamp(durationTicks, 6, 120)));
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && actionType == ShriekPhase3Visuals.ACTION_AMALGAM_LANTERN_SLAM) {
            var ent = level.getEntity(entityId);
            if (ent != null) {
                level.playLocalSound(ent.getX(), ent.getY(), ent.getZ(), ModSounds.SHRIEK_AMALGAM_SLAM.get(),
                        SoundSource.HOSTILE, 1.05F, 0.96F, false);
            }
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
            st.whipHoldTicks = Math.max(st.whipHoldTicks, Mth.clamp(durationTicks, 6, 16));
            st.cannonHoldTicks = 0;
            if (level != null) {
                addBurst(new WorldBurstFx(WorldBurstFx.KIND_WHIP_SLASH, ox, oy, oz, dir.x, dir.y, dir.z, parryCharged, 10));
                level.playLocalSound(ox, oy, oz, ModSounds.SHRIEKMAW_WHIP.get(),
                        SoundSource.PLAYERS, 0.95F, 0.96F + level.random.nextFloat() * 0.10F, false);
            }
        } else if (weaponState == ShriekPhase3Visuals.WEAPON_STATE_CANNON) {
            st.cannonHoldTicks = Math.max(st.cannonHoldTicks, Mth.clamp(durationTicks, 12, 36));
            st.recoil = 1.0F;
            st.whipHoldTicks = 0;
            if (level != null) {
                addBurst(new WorldBurstFx(WorldBurstFx.KIND_CANNON_BLAST, ox, oy, oz, dir.x, dir.y, dir.z, parryCharged, 14));
                level.playLocalSound(ox, oy, oz, ModSounds.SHRIEKMAW_CANNON.get(),
                        SoundSource.PLAYERS, 1.05F, parryCharged ? 0.86F : 1.00F, false);
            }
        } else if (weaponState == ShriekPhase3Visuals.WEAPON_STATE_BASH) {
            st.bashHoldTicks = Math.max(st.bashHoldTicks, Mth.clamp(durationTicks, 8, 24));
            st.shieldHoldTicks = Math.max(st.shieldHoldTicks, st.bashHoldTicks + 4);
            if (level != null) {
                addBurst(new WorldBurstFx(WorldBurstFx.KIND_SHIELD_BASH, ox, oy, oz, dir.x, dir.y, dir.z, parryCharged, st.bashHoldTicks));
                level.playLocalSound(ox, oy, oz, ModSounds.SHRIEKMAW_SHIELD_BASH.get(),
                        SoundSource.PLAYERS, 1.08F, 0.98F, false);
            }
        } else if (weaponState == ShriekPhase3Visuals.WEAPON_STATE_SHIELD) {
            st.shieldHoldTicks = Math.max(st.shieldHoldTicks, Mth.clamp(durationTicks, 4, 40));
        } else {
            st.cannonHoldTicks = 0;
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

        // 实时检测持盾玩家并平滑推进骨骼变形权重
        ClientLevel level = mc.level;
        if (level != null) {
            for (Player p : level.players()) {
                ItemStack active = p.getUseItem();
                if (p.isUsingItem() && active.getItem().getClass().getSimpleName().contains("Shriekmaw")) {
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
                if (++fx.age >= fx.maxAge) {
                    it.remove();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        AMALGAM_ACTIONS.clear();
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
            renderWorldBurstFx(fx, pt, poseStack, buffers);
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

                // 若该位由虚空裂隙补位，在源点渲染撕裂涡旋核心
                if (!fx.realSacrifice[i]) {
                    poseStack.pushPose();
                    poseStack.translate(fx.sx[i], fx.sy[i], fx.sz[i]);
                    poseStack.mulPose(camRot);
                    poseStack.mulPose(Axis.ZP.rotationDegrees((fx.age + pt) * (i == 2 ? -9.0F : 8.0F)));
                    float rSize = 0.72F * Mth.sin(Math.min(1.0F, p / 0.70F) * (float) Math.PI);
                    emitBillboardQuad(texVc, poseStack.last().pose(), poseStack.last().normal(), rSize, r, g, b, beamAlpha * 0.92F);
                    poseStack.popPose();
                }

                // 螺旋流向核心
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

    private static void renderWorldBurstFx(WorldBurstFx fx, float pt, PoseStack poseStack,
                                           MultiBufferSource.BufferSource buffers) {
        float p = Mth.clamp((fx.age + pt) / Math.max(1, fx.maxAge), 0.0F, 1.0F);
        float alpha = 1.0F - p * p;

        if (fx.kind == WorldBurstFx.KIND_WHIP_SLASH) {
            // 5.5 格长距弯曲骨青/炽紫裂颚斩弧
            poseStack.pushPose();
            poseStack.translate(fx.x + fx.dx * (1.4D + p * 2.4D), fx.y + fx.dy * (1.4D + p * 2.4D), fx.z + fx.dz * (1.4D + p * 2.4D));
            float yaw = (float) Math.atan2(fx.dx, fx.dz);
            poseStack.mulPose(Axis.YP.rotation(yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(72.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(-25.0F + p * 55.0F));
            float half = 2.60F + p * 0.85F;
            VertexConsumer vc = buffers.getBuffer(Phase3RenderType.lightning(WHIP_SLASH_TEX));
            float r = fx.charged ? 0.88F : 0.45F;
            float g = fx.charged ? 0.55F : 0.95F;
            emitBillboardQuad(vc, poseStack.last().pose(), poseStack.last().normal(), half, r, g, 1.0F, alpha * 0.95F);
            poseStack.popPose();
        } else if (fx.kind == WorldBurstFx.KIND_CANNON_BLAST) {
            // 套臂声波炮推进环（前冲 3 个连续穿透环）
            Vec3 forward = new Vec3(fx.dx, fx.dy, fx.dz).normalize();
            Quaternionf align = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                    (float) forward.x, (float) forward.y, (float) forward.z);
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            for (int k = 0; k < 3; k++) {
                float rp = Mth.clamp(p * 1.15F - k * 0.14F, 0.0F, 1.0F);
                if (rp <= 0.01F) {
                    continue;
                }
                double dist = 0.8D + rp * 5.2D;
                poseStack.pushPose();
                poseStack.translate(fx.x + forward.x * dist, fx.y + forward.y * dist, fx.z + forward.z * dist);
                poseStack.mulPose(align);
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                float r = (k == 1 || fx.charged) ? 0.82F : 0.34F;
                float g = (k == 1 || fx.charged) ? 0.45F : 0.94F;
                emitRing(pureVc, poseStack.last().pose(), 0.25F + rp * (0.85F + k * 0.18F), 0.12F, r, g, 1.0F, (1.0F - rp) * 0.90F);
                poseStack.popPose();
            }
        } else if (fx.kind == WorldBurstFx.KIND_SHIELD_BASH) {
            // 举盾冲撞跟随尖锥气罩 + 冲击环
            Vec3 forward = new Vec3(fx.dx, fx.dy, fx.dz).normalize();
            Quaternionf align = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                    (float) forward.x, (float) forward.y, (float) forward.z);
            double travel = p * 4.5D;
            poseStack.pushPose();
            poseStack.translate(fx.x + forward.x * (1.2D + travel), fx.y + forward.y * (1.2D + travel), fx.z + forward.z * (1.2D + travel));
            poseStack.mulPose(align);
            VertexConsumer hexVc = buffers.getBuffer(Phase3RenderType.lightning(HEX_SHIELD_TEX));
            emitBillboardQuad(hexVc, poseStack.last().pose(), poseStack.last().normal(), 1.15F, 0.48F, 0.96F, 1.0F, alpha * 0.88F);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            emitRing(pureVc, poseStack.last().pose(), 0.90F + p * 1.40F, 0.18F, 0.78F, 0.46F, 1.0F, alpha * 0.80F);
            poseStack.popPose();
        }
    }

    // -----------------------------------------------------------------------
    // 顶点绘制工具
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

            whip += (whipTarget - whip) * (whipHoldTicks > 0 ? 0.55F : 0.28F);
            cannon += (cannonTarget - cannon) * (cannonHoldTicks > 0 ? 0.45F : 0.22F);
            shield += (shieldTarget - shield) * (shieldHoldTicks > 0 ? 0.42F : 0.26F);
            bash += (bashTarget - bash) * (bashHoldTicks > 0 ? 0.55F : 0.30F);
            recoil *= 0.65F;

            if (whipHoldTicks > 0) whipHoldTicks--;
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

        final int kind;
        final double x, y, z, dx, dy, dz;
        final boolean charged;
        final int maxAge;
        int age;

        WorldBurstFx(int kind, double x, double y, double z,
                     double dx, double dy, double dz, boolean charged, int maxAge) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.z = z;
            this.dx = dx;
            this.dy = dy;
            this.dz = dz;
            this.charged = charged;
            this.maxAge = maxAge;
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
