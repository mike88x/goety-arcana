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
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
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
    private static final ResourceLocation SHRIEKMAW_3D_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/item/shriekmaw_3d.png");
    private static final ResourceLocation SHRIEKMAW_3D_GLOW_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/item/shriekmaw_3d_glow.png");

    private static final int FULL_LIGHT = 0xF000F0;
    private static final int MAX_CONCURRENT = 48;

    private static final Map<Integer, AmalgamActionState> AMALGAM_ACTIONS = new ConcurrentHashMap<>();
    private static final Map<Integer, Boolean> AMALGAM_CORE_EXPOSED = new ConcurrentHashMap<>();
    private static final Map<Integer, WeaponAnimState> WEAPON_ANIMS = new ConcurrentHashMap<>();
    private static final Map<Integer, Boolean> BOLT_CHARGED_CACHE = new ConcurrentHashMap<>();
    private static final List<RecentShot> RECENT_CANNON_SHOTS = new ArrayList<>();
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

    public static RenderType getSolidBladeType() {
        return Phase3RenderType.PURE_COLOR_SOLID_BLADE;
    }

    public static RenderType getLightningTexType(ResourceLocation tex) {
        return Phase3RenderType.lightning(tex);
    }

    /** 根据最近炮口开火记录推断新生成炮弹是否处于反噬充能状态（供炮弹渲染器兜底使用）。 */
    public static boolean inferBoltCharged(Entity entity) {
        if (entity == null) {
            return false;
        }
        Boolean cached = BOLT_CHARGED_CACHE.get(entity.getId());
        if (cached != null) {
            return cached;
        }
        if (entity.tickCount > 8) {
            return false;
        }
        boolean hitCharged = false;
        synchronized (RECENT_CANNON_SHOTS) {
            for (int i = RECENT_CANNON_SHOTS.size() - 1; i >= 0; i--) {
                RecentShot rs = RECENT_CANNON_SHOTS.get(i);
                if (clientAge - rs.clientTick() > 10L) {
                    continue;
                }
                double ddx = entity.getX() - rs.x();
                double ddy = entity.getY() - rs.y();
                double ddz = entity.getZ() - rs.z();
                if (ddx * ddx + ddy * ddy + ddz * ddz < 16.0D) {
                    hitCharged = rs.charged();
                    break;
                }
            }
        }
        if (hitCharged) {
            if (BOLT_CHARGED_CACHE.size() > 256) {
                BOLT_CHARGED_CACHE.clear();
            }
            BOLT_CHARGED_CACHE.put(entity.getId(), Boolean.TRUE);
        }
        return hitCharged;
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

        float whipPhase = (st.whipActive && st.whipDuration > 0)
                ? Mth.clamp((st.whipAge + partialTick) / st.whipDuration, 0.0F, 1.0F)
                : 0.0F;
        float phaseEnv = st.whipActive ? Mth.sin(whipPhase * (float) Math.PI) : 0.0F;
        float whip = Mth.clamp(Math.max(phaseEnv, Mth.lerp(partialTick, st.prevWhip, st.whip)), 0.0F, 1.0F);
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
            int whipDur = 12;
            st.whipAge = 0;
            st.whipDuration = whipDur;
            st.whipActive = true;
            st.whipHoldTicks = whipDur;
            st.cannonHoldTicks = 0;
            if (level != null) {
                addBurst(new WorldBurstFx(WorldBurstFx.KIND_WHIP_SLASH, ox, oy, oz, dir.x, dir.y, dir.z,
                        parryCharged, whipDur, 0, playerEntityId, st.whipCombo));
                level.playLocalSound(ox, oy, oz, ModSounds.SHRIEKMAW_WHIP.get(),
                        SoundSource.PLAYERS, 0.95F, 0.94F + level.random.nextFloat() * 0.12F, false);
            }
        } else if (weaponState == ShriekPhase3Visuals.WEAPON_STATE_CANNON) {
            st.cannonHoldTicks = Math.max(st.cannonHoldTicks, Mth.clamp(durationTicks, 12, 36));
            st.recoil = 1.0F;
            st.whipHoldTicks = 0;
            st.shieldHoldTicks = 0;
            synchronized (RECENT_CANNON_SHOTS) {
                if (RECENT_CANNON_SHOTS.size() >= 8) {
                    RECENT_CANNON_SHOTS.remove(0);
                }
                RECENT_CANNON_SHOTS.add(new RecentShot(ox, oy, oz, parryCharged, clientAge));
            }
            if (level != null) {
                addBurst(new WorldBurstFx(WorldBurstFx.KIND_CANNON_BLAST, ox, oy, oz, dir.x, dir.y, dir.z,
                        parryCharged, 9, 0, playerEntityId, 1));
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
        } else if (weaponState == ShriekPhase3Visuals.WEAPON_STATE_CANNON_IMPACT) {
            int impactDur = Mth.clamp(durationTicks, 12, 24);
            if (level != null) {
                addBurst(new WorldBurstFx(WorldBurstFx.KIND_CANNON_IMPACT, ox, oy, oz,
                        0.0D, 1.0D, 0.0D, parryCharged, impactDur, 0, playerEntityId, 1));
                level.playLocalSound(ox, oy, oz, ModSounds.SHRIEKMAW_CANNON_IMPACT.get(),
                        SoundSource.PLAYERS, parryCharged ? 1.25F : 1.05F,
                        parryCharged ? 0.84F : 1.00F, false);
            }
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

        synchronized (RECENT_CANNON_SHOTS) {
            RECENT_CANNON_SHOTS.removeIf(rs -> clientAge - rs.clientTick() > 10L);
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        AMALGAM_ACTIONS.clear();
        AMALGAM_CORE_EXPOSED.clear();
        WEAPON_ANIMS.clear();
        BOLT_CHARGED_CACHE.clear();
        synchronized (RECENT_CANNON_SHOTS) {
            RECENT_CANNON_SHOTS.clear();
        }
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
            // V7 真·3D 实体方块链骨鞭：10 节实体贴图骨刃块 + 实心铸铁链节 + 左右 2 股实心 3D 骨爪链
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

            Vec3 eyeBase = new Vec3(fx.x, fx.y, fx.z);
            Vec3 handFwd = forward;
            Vec3 handRight = right;
            Vec3 handUp = up;
            Entity owner = fx.ownerEntityId >= 0 ? level.getEntity(fx.ownerEntityId) : null;
            if (owner != null) {
                eyeBase = owner.getEyePosition(pt);
                Vec3 view = owner.getViewVector(pt);
                if (view.lengthSqr() > 1.0E-6D) {
                    handFwd = view.normalize();
                    Vec3 hWorldUp = Math.abs(handFwd.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
                    handRight = handFwd.cross(hWorldUp).normalize();
                    handUp = handRight.cross(handFwd).normalize();
                }
            }
            // 始终牢牢锚定在右手武器前端（绝不再乘 dirSign 跑去左手）
            Vec3 origin = eyeBase
                    .add(handFwd.scale(0.56D))
                    .add(handRight.scale(0.34D))
                    .add(handUp.scale(-0.26D));

            float ext = computeWhipExtension(p);
            double maxDist = 0.65D + 4.85D * ext;
            Vec3 targetBase = eyeBase.add(forward.scale(0.56D + maxDist));
            float fade = Mth.clamp(Mth.sin(Mth.clamp(p, 0.0F, 1.0F) * (float) Math.PI) * 1.25F, 0.0F, 1.0F);
            float segScale = Mth.clamp(fade * 1.15F, 0.0F, 1.0F);
            int worldLight = LevelRenderer.getLightColor(level, BlockPos.containing(origin));

            // 1. 实心 3D 贴图方块层：10 节主骨刃块 + 古铜棘齿脊 + 9 节铸铁链块 + 左右 2 股实心 3D 骨爪链
            if (segScale > 0.08F) {
                VertexConsumer texVc = buffers.getBuffer(RenderType.entityCutoutNoCull(SHRIEKMAW_3D_TEX));
                emitSolidWhipChain(texVc, poseStack, origin, targetBase, forward, right, up,
                        maxDist, dirSign, p, segScale, worldLight, false);
                renderSolidSideBoneChains(texVc, poseStack, origin, forward, right, up,
                        maxDist, dirSign, p, segScale, worldLight);

                // 2. 极克制鬼火发光缝层（仅勾勒骨刃缝与末梢钩尖）
                VertexConsumer glowVc = buffers.getBuffer(RenderType.eyes(SHRIEKMAW_3D_GLOW_TEX));
                emitSolidWhipChain(glowVc, poseStack, origin, targetBase, forward, right, up,
                        maxDist, dirSign, p, segScale * 1.01F, FULL_LIGHT, true);
            }

            // 3. 克制暗紫/幽青魂索内丝 + 深黑紫渊雾刀风尾迹（不抢实体骨块主体质感）
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            poseStack.pushPose();
            Matrix4f mat = poseStack.last().pose();

            if (p > 0.14F && p < 0.82F) {
                float pPrev = Math.max(0.0F, p - 0.10F);
                double prevMaxDist = 0.65D + 4.85D * computeWhipExtension(pPrev);
                Vec3 prevTargetBase = eyeBase.add(forward.scale(0.56D + prevMaxDist));
                int ribbonSegs = 12;
                int cr = fx.charged ? 204 : 78;
                int cg = fx.charged ? 148 : 38;
                int cb = fx.charged ? 72 : 126;
                int edgeBr = fx.charged ? 170 : 62;
                int edgeBg = fx.charged ? 88 : 178;
                int edgeBb = fx.charged ? 220 : 206;
                for (int s = 0; s < ribbonSegs; s++) {
                    float t0 = 0.32F + 0.68F * (s / (float) ribbonSegs);
                    float t1 = 0.32F + 0.68F * ((s + 1) / (float) ribbonSegs);
                    Vec3 c0 = sampleWhipPoint(origin, targetBase, right, up, maxDist, t0, dirSign, p);
                    Vec3 c1 = sampleWhipPoint(origin, targetBase, right, up, maxDist, t1, dirSign, p);
                    Vec3 prev0 = sampleWhipPoint(origin, prevTargetBase, right, up, prevMaxDist, t0, dirSign, pPrev);
                    Vec3 prev1 = sampleWhipPoint(origin, prevTargetBase, right, up, prevMaxDist, t1, dirSign, pPrev);
                    int a0 = toByte(fade * 0.28F * (0.35F + 0.65F * t0));
                    int a1 = toByte(fade * 0.28F * (0.35F + 0.65F * t1));
                    pureVc.vertex(mat, (float) c0.x, (float) c0.y, (float) c0.z).color(edgeBr, edgeBg, edgeBb, a0).endVertex();
                    pureVc.vertex(mat, (float) c1.x, (float) c1.y, (float) c1.z).color(cr, cg, cb, a1).endVertex();
                    pureVc.vertex(mat, (float) prev1.x, (float) prev1.y, (float) prev1.z).color(cr, cg, cb, 0).endVertex();
                    pureVc.vertex(mat, (float) prev0.x, (float) prev0.y, (float) prev0.z).color(edgeBr, edgeBg, edgeBb, 0).endVertex();
                }
            }

            int sinewSegs = 16;
            int outR = fx.charged ? 182 : 96;
            int outG = fx.charged ? 86 : 46;
            int outB = fx.charged ? 212 : 148;
            int inR = fx.charged ? 220 : 94;
            int inG = fx.charged ? 176 : 210;
            int inB = fx.charged ? 98 : 228;
            for (int s = 0; s < sinewSegs; s++) {
                float t0 = s / (float) sinewSegs;
                float t1 = (s + 1) / (float) sinewSegs;
                Vec3 pt0 = sampleWhipPoint(origin, targetBase, right, up, maxDist, t0, dirSign, p);
                Vec3 pt1 = sampleWhipPoint(origin, targetBase, right, up, maxDist, t1, dirSign, p);
                Vec3 tan = pt1.subtract(pt0);
                if (tan.lengthSqr() < 1.0E-6D) {
                    tan = forward;
                } else {
                    tan = tan.normalize();
                }
                Vec3 sideDir = tan.cross(up);
                if (sideDir.lengthSqr() < 1.0E-6D) {
                    sideDir = right;
                } else {
                    sideDir = sideDir.normalize();
                }
                float hw = 0.015F * (1.0F - 0.30F * t0) * fade;
                int iaOut = toByte(fade * 0.56F);
                int iaIn = toByte(fade * 0.78F);
                pureVc.vertex(mat, (float) (pt0.x - sideDir.x * hw), (float) (pt0.y - sideDir.y * hw), (float) (pt0.z - sideDir.z * hw)).color(outR, outG, outB, iaOut).endVertex();
                pureVc.vertex(mat, (float) (pt0.x + sideDir.x * hw), (float) (pt0.y + sideDir.y * hw), (float) (pt0.z + sideDir.z * hw)).color(outR, outG, outB, iaOut).endVertex();
                pureVc.vertex(mat, (float) (pt1.x + sideDir.x * hw), (float) (pt1.y + sideDir.y * hw), (float) (pt1.z + sideDir.z * hw)).color(inR, inG, inB, iaIn).endVertex();
                pureVc.vertex(mat, (float) (pt1.x - sideDir.x * hw), (float) (pt1.y - sideDir.y * hw), (float) (pt1.z - sideDir.z * hw)).color(inR, inG, inB, iaIn).endVertex();
            }
            poseStack.popPose();

            // 4. 紧凑贴梢破空斩弧
            if (p > 0.22F && p < 0.70F) {
                float slashT = (p - 0.22F) / 0.48F;
                float slashAlpha = Mth.sin(slashT * (float) Math.PI) * 0.72F;
                Vec3 tipPos = sampleWhipPoint(origin, targetBase, right, up, maxDist, 0.96F, dirSign, p);
                poseStack.pushPose();
                poseStack.translate(tipPos.x, tipPos.y, tipPos.z);
                float yaw = (float) Math.atan2(forward.x, forward.z);
                poseStack.mulPose(Axis.YP.rotation(yaw));
                poseStack.mulPose(Axis.XP.rotationDegrees(68.0F));
                poseStack.mulPose(Axis.ZP.rotationDegrees((float) (dirSign * (-22.0D + slashT * 44.0D))));
                float half = 1.05F + slashT * 0.35F;
                VertexConsumer vc = buffers.getBuffer(Phase3RenderType.lightning(WHIP_SLASH_TEX));
                float r = fx.charged ? 0.84F : 0.46F;
                float g = fx.charged ? 0.48F : 0.76F;
                float b = fx.charged ? 0.92F : 0.86F;
                emitBillboardQuad(vc, poseStack.last().pose(), poseStack.last().normal(), half, r, g, b, slashAlpha);
                poseStack.popPose();
            }
        } else if (fx.kind == WorldBurstFx.KIND_CANNON_BLAST) {
            // 重炮炮口爆闪：紧贴炮口短促高压膛压气浪环 + 6 道星芒膛口焰刺
            Vec3 forward = new Vec3(fx.dx, fx.dy, fx.dz);
            if (forward.lengthSqr() < 1.0E-6D) {
                forward = new Vec3(0.0D, 0.0D, 1.0D);
            } else {
                forward = forward.normalize();
            }
            Vec3 worldUp = Math.abs(forward.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 right = forward.cross(worldUp).normalize();
            Vec3 up = right.cross(forward).normalize();
            Vec3 base = new Vec3(fx.x, fx.y, fx.z);
            Entity owner = fx.ownerEntityId >= 0 ? level.getEntity(fx.ownerEntityId) : null;
            if (owner != null) {
                base = owner.getEyePosition(pt);
            }
            Vec3 muzzle = base.add(forward.scale(0.92D)).add(right.scale(0.24D)).add(up.scale(-0.18D));
            Quaternionf align = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                    (float) forward.x, (float) forward.y, (float) forward.z);
            float ease = 1.0F - (1.0F - p) * (1.0F - p);
            float scale = fx.charged ? 1.35F : 1.0F;
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);

            // 短促膛压鬼火气浪环（Goety 幽青鬼火 / 充能暗紫暗金）
            poseStack.pushPose();
            poseStack.translate(muzzle.x + forward.x * (0.45D * ease),
                    muzzle.y + forward.y * (0.45D * ease),
                    muzzle.z + forward.z * (0.45D * ease));
            poseStack.mulPose(align);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            float ringR = (0.18F + ease * 0.50F) * scale;
            emitRing(pureVc, poseStack.last().pose(), ringR, 0.11F * scale,
                    fx.charged ? 0.72F : 0.28F, fx.charged ? 0.36F : 0.78F, fx.charged ? 0.88F : 0.88F, alpha * 0.92F);
            poseStack.popPose();

            // 6 道放射状幽冥鬼火膛口焰刺
            poseStack.pushPose();
            poseStack.translate(muzzle.x, muzzle.y, muzzle.z);
            poseStack.mulPose(align);
            Matrix4f mat = poseStack.last().pose();
            float spikeLen = (0.45F + ease * 0.65F) * scale;
            float spikeFwd = (0.28F + ease * 0.42F) * scale;
            int sr = fx.charged ? 216 : 146;
            int sg = fx.charged ? 170 : 224;
            int sb = fx.charged ? 86 : 236;
            int sa = toByte(alpha * 0.92F);
            for (int k = 0; k < 6; k++) {
                float ang = (k / 6.0F) * ((float) Math.PI * 2.0F) + (fx.charged ? 0.25F : 0.0F);
                float ca = Mth.cos(ang), saAng = Mth.sin(ang);
                float tx = -saAng * 0.055F * scale;
                float ty = ca * 0.055F * scale;
                pureVc.vertex(mat, -tx, -ty, 0.0F).color(sr, sg, sb, sa).endVertex();
                pureVc.vertex(mat, tx, ty, 0.0F).color(sr, sg, sb, sa).endVertex();
                pureVc.vertex(mat, ca * spikeLen + tx * 0.2F, saAng * spikeLen + ty * 0.2F, spikeFwd)
                        .color(fx.charged ? 186 : 72, fx.charged ? 96 : 198, fx.charged ? 232 : 224, 0).endVertex();
                pureVc.vertex(mat, ca * spikeLen - tx * 0.2F, saAng * spikeLen - ty * 0.2F, spikeFwd)
                        .color(fx.charged ? 186 : 72, fx.charged ? 96 : 198, fx.charged ? 232 : 224, 0).endVertex();
            }
            poseStack.popPose();
        } else if (fx.kind == WorldBurstFx.KIND_AMALGAM_VOID_SCREAM) {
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
                double dist = 0.8D + rp * 7.8D;
                poseStack.pushPose();
                poseStack.translate(fx.x + forward.x * dist, fx.y + forward.y * dist, fx.z + forward.z * dist);
                poseStack.mulPose(align);
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                float r = k == 1 ? 0.48F : 0.82F;
                float g = k == 1 ? 0.95F : 0.38F;
                emitRing(pureVc, poseStack.last().pose(),
                        0.28F + rp * (1.05F + k * 0.18F),
                        0.14F, r, g, 1.0F, (1.0F - rp) * 0.92F);
                poseStack.popPose();
            }
        } else if (fx.kind == WorldBurstFx.KIND_CANNON_IMPACT) {
            // V7 Goety 哥特法阵鬼火轰爆：双层旋转符文扩张大阵 + 立体双层鬼火爆核 + 8 道鬼火烈焰柱 + 12 枚 3D 实体铸铁古骨飞块
            float ease = 1.0F - (1.0F - p) * (1.0F - p);
            float radius = fx.charged ? 4.40F : 2.80F;
            float coreScale = (fx.charged ? 1.55F : 1.00F) * (0.35F + 0.65F * ease);
            int worldLight = LevelRenderer.getLightColor(level, BlockPos.containing(fx.x, fx.y, fx.z));

            poseStack.pushPose();
            poseStack.translate(fx.x, fx.y, fx.z);

            // 1. 贴地顺转 + 迎面 45 度逆转双层哥特邪典符文法阵
            VertexConsumer hexVc = buffers.getBuffer(Phase3RenderType.lightning(HEX_SHIELD_TEX));
            float wardHalf = (0.65F + ease * radius * 0.88F);
            poseStack.pushPose();
            poseStack.translate(0.0D, 0.08D, 0.0D);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees((fx.age + pt) * 16.0F));
            emitBillboardQuad(hexVc, poseStack.last().pose(), poseStack.last().normal(), wardHalf,
                    fx.charged ? 0.78F : 0.30F, fx.charged ? 0.42F : 0.80F, fx.charged ? 0.94F : 0.90F, alpha * 0.92F);
            poseStack.popPose();

            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(35.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(45.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(-(fx.age + pt) * 20.0F));
            emitBillboardQuad(hexVc, poseStack.last().pose(), poseStack.last().normal(), wardHalf * 0.82F,
                    fx.charged ? 0.86F : 0.56F, fx.charged ? 0.68F : 0.32F, fx.charged ? 0.34F : 0.82F, alpha * 0.85F);
            poseStack.popPose();

            // 2. 立体双层鬼火爆核 + 8 道冲天烈焰柱
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            if (p < 0.76F) {
                float coreAlpha = (1.0F - p / 0.76F) * 0.95F;
                float[][] oct = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
                // 内芯与外焰反向旋转双八面体
                for (int layer = 0; layer < 2; layer++) {
                    float sMul = layer == 0 ? 0.68F : 1.15F;
                    float cs = coreScale * sMul;
                    int cr = layer == 0 ? (fx.charged ? 236 : 168) : (fx.charged ? 186 : 68);
                    int cg = layer == 0 ? (fx.charged ? 196 : 238) : (fx.charged ? 92 : 190);
                    int cb = layer == 0 ? (fx.charged ? 120 : 246) : (fx.charged ? 232 : 218);
                    int ca = toByte(coreAlpha * (layer == 0 ? 0.98F : 0.72F));
                    poseStack.pushPose();
                    poseStack.mulPose(Axis.YP.rotationDegrees((fx.age + pt) * (layer == 0 ? 22.0F : -16.0F)));
                    Matrix4f coreMat = poseStack.last().pose();
                    for (int i = 0; i < 4; i++) {
                        int j = (i + 1) & 3;
                        float x0 = oct[i][0] * cs, z0 = oct[i][1] * cs;
                        float x1 = oct[j][0] * cs, z1 = oct[j][1] * cs;
                        pureVc.vertex(coreMat, 0.0F, cs * 1.35F, 0.0F).color(cr, cg, cb, ca).endVertex();
                        pureVc.vertex(coreMat, x0, 0.0F, z0).color(cr, cg, cb, ca).endVertex();
                        pureVc.vertex(coreMat, x1, 0.0F, z1).color(cr, cg, cb, ca).endVertex();
                        pureVc.vertex(coreMat, x1, 0.0F, z1).color(cr, cg, cb, ca).endVertex();

                        pureVc.vertex(coreMat, 0.0F, -cs * 1.10F, 0.0F).color(cr, cg, cb, ca).endVertex();
                        pureVc.vertex(coreMat, x1, 0.0F, z1).color(cr, cg, cb, ca).endVertex();
                        pureVc.vertex(coreMat, x0, 0.0F, z0).color(cr, cg, cb, ca).endVertex();
                        pureVc.vertex(coreMat, x0, 0.0F, z0).color(cr, cg, cb, ca).endVertex();
                    }
                    poseStack.popPose();
                }
            }

            // 8 道宽厚鬼火烈焰柱 + 1 道外圈底阵冲击环
            emitRing(pureVc, poseStack.last().pose(), 0.45F + ease * radius,
                    fx.charged ? 0.36F : 0.25F,
                    fx.charged ? 0.74F : 0.28F, fx.charged ? 0.38F : 0.78F, fx.charged ? 0.90F : 0.88F, alpha * 0.90F);
            Matrix4f burstMat = poseStack.last().pose();
            int pillarAlpha = toByte(alpha * 0.88F);
            int pBaseR = fx.charged ? 216 : 74;
            int pBaseG = fx.charged ? 170 : 196;
            int pBaseB = fx.charged ? 86 : 224;
            for (int k = 0; k < 8; k++) {
                float az = k * 0.7853982F + p * 0.45F;
                float rDist = 0.28F + ease * radius * 0.58F;
                float px = Mth.cos(az) * rDist;
                float pz = Mth.sin(az) * rDist;
                float sx = -Mth.sin(az) * 0.16F * (1.0F - p * 0.4F);
                float sz = Mth.cos(az) * 0.16F * (1.0F - p * 0.4F);
                float hTop = (fx.charged ? 2.45F : 1.65F) * Mth.sin(Mth.clamp(p * 1.15F, 0.0F, 1.0F) * (float) Math.PI);
                pureVc.vertex(burstMat, px - sx, 0.0F, pz - sz).color(pBaseR, pBaseG, pBaseB, pillarAlpha).endVertex();
                pureVc.vertex(burstMat, px + sx, 0.0F, pz + sz).color(pBaseR, pBaseG, pBaseB, pillarAlpha).endVertex();
                pureVc.vertex(burstMat, px * 1.25F + sx * 0.3F, hTop, pz * 1.25F + sz * 0.3F).color(126, 60, 178, 0).endVertex();
                pureVc.vertex(burstMat, px * 1.25F - sx * 0.3F, hTop, pz * 1.25F - sz * 0.3F).color(126, 60, 178, 0).endVertex();
            }

            // 3. 12 枚真实 6 面体 3D 实体铸铁/古铜/古枯骨飞块沿抛物线翻滚飞散
            float debrisScale = Mth.clamp((1.0F - p) * 1.25F, 0.0F, 1.0F);
            if (debrisScale > 0.08F) {
                VertexConsumer debrisVc = buffers.getBuffer(RenderType.entityCutoutNoCull(SHRIEKMAW_3D_TEX));
                for (int k = 0; k < 12; k++) {
                    float az = k * 0.5235988F + (k % 3) * 0.17F;
                    float spd = (0.72F + (k % 3) * 0.22F) * radius;
                    float dx = Mth.cos(az) * spd * ease;
                    float dz = Mth.sin(az) * spd * ease;
                    float vy = 1.45F + (k % 4) * 0.38F;
                    float dy = Math.max(-0.2F, vy * p - 1.85F * p * p);
                    poseStack.pushPose();
                    poseStack.translate(dx, dy, dz);
                    poseStack.mulPose(Axis.XP.rotationDegrees((fx.age + pt) * (28.0F + k * 5.0F)));
                    poseStack.mulPose(Axis.YP.rotationDegrees((fx.age + pt) * (22.0F - k * 4.0F)));
                    float bs = (0.075F + (k % 2) * 0.028F) * debrisScale;
                    if (k % 3 == 0) {
                        emitTexturedBox(debrisVc, poseStack.last().pose(), poseStack.last().normal(),
                                bs, bs * 0.85F, bs * 1.35F,
                                17.0F / 128.0F, 21.0F / 128.0F, 22.0F / 128.0F, 24.0F / 128.0F, worldLight);
                    } else {
                        emitTexturedBox(debrisVc, poseStack.last().pose(), poseStack.last().normal(),
                                bs * 1.15F, bs * 0.75F, bs,
                                41.0F / 128.0F, 5.0F / 128.0F, 48.0F / 128.0F, 13.0F / 128.0F, worldLight);
                    }
                    poseStack.popPose();
                }
            }

            poseStack.popPose();
        } else if (fx.kind == WorldBurstFx.KIND_SHIELD_BASH) {
            // 举盾冲撞跟随旋转大法阵气罩：紧贴玩家实体当前位置前方 1.25 格突进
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
            poseStack.translate(bx + forward.x * 1.25D, by + forward.y * 1.25D, bz + forward.z * 1.25D);
            poseStack.mulPose(align);
            poseStack.pushPose();
            poseStack.mulPose(Axis.ZP.rotationDegrees((fx.age + pt) * 14.0F));
            VertexConsumer hexVc = buffers.getBuffer(Phase3RenderType.lightning(HEX_SHIELD_TEX));
            emitBillboardQuad(hexVc, poseStack.last().pose(), poseStack.last().normal(), 1.68F, 0.34F, 0.78F, 0.88F, alpha * 0.90F);
            poseStack.popPose();
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            emitRing(pureVc, poseStack.last().pose(), 1.25F + p * 1.45F, 0.24F, 0.49F, 0.26F, 0.72F, alpha * 0.86F);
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

    private static float computeWhipExtension(float p) {
        if (p < 0.28F) {
            float u = Mth.clamp(p / 0.28F, 0.0F, 1.0F);
            float inv = 1.0F - u;
            return 1.0F - inv * inv * inv;
        }
        if (p < 0.62F) {
            return 1.0F;
        }
        float u = Mth.clamp((p - 0.62F) / 0.38F, 0.0F, 1.0F);
        return 1.0F - u * u;
    }

    private static Vec3 sampleWhipPoint(Vec3 origin, Vec3 targetBase, Vec3 right, Vec3 up,
                                        double maxDist, float t, double dirSign, float p) {
        Vec3 spine = origin.lerp(targetBase, t);
        double pEase = 1.0D - Math.pow(1.0D - Mth.clamp(p, 0.0F, 1.0F), 2.0D);
        double sweep = (-0.64D + pEase * 1.28D) * dirSign;
        double swingWeight = t * t;
        double wave = Math.sin(t * Math.PI * 1.65D - p * 9.5D)
                * Math.sin(t * Math.PI)
                * (0.24D * (1.0D - p * 0.45D)) * dirSign;
        double lat = Math.sin(sweep) * maxDist * 0.26D * swingWeight + wave;
        double vert = t * (-0.18D + 0.36D * t) * Math.sin(sweep) * 0.65D;
        return spine.add(right.scale(lat)).add(up.scale(vert));
    }

    /** 10 节真·3D 实体方块骨刃主链 + 9 节铸铁锁链方柱（直接使用 shriekmaw_3d 贴图与世界受光）。 */
    private static void emitSolidWhipChain(VertexConsumer vc, PoseStack poseStack,
                                           Vec3 origin, Vec3 targetBase, Vec3 forward, Vec3 right, Vec3 up,
                                           double maxDist, double dirSign, float p, float scaleMul,
                                           int packedLight, boolean glowPass) {
        int segCount = 10;
        float[] segTs = new float[segCount];
        Vec3[] pts = new Vec3[segCount];
        Vec3[] tans = new Vec3[segCount];
        for (int i = 0; i < segCount; i++) {
            float nt = 0.08F + (i / (float) (segCount - 1)) * 0.90F;
            segTs[i] = nt;
            pts[i] = sampleWhipPoint(origin, targetBase, right, up, maxDist, nt, dirSign, p);
            Vec3 ahead = sampleWhipPoint(origin, targetBase, right, up, maxDist, Math.min(1.0F, nt + 0.03F), dirSign, p);
            Vec3 behind = sampleWhipPoint(origin, targetBase, right, up, maxDist, Math.max(0.0F, nt - 0.03F), dirSign, p);
            Vec3 tan = ahead.subtract(behind);
            tans[i] = tan.lengthSqr() < 1.0E-6D ? forward : tan.normalize();
        }

        // 1) 10 节实心骨刃方块与背部铸铁古铜棘齿
        for (int i = 0; i < segCount; i++) {
            float tipScale = (i == segCount - 1) ? 1.50F : (1.06F - i * 0.035F);
            float sc = scaleMul * tipScale;
            Quaternionf align = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                    (float) tans[i].x, (float) tans[i].y, (float) tans[i].z);
            poseStack.pushPose();
            poseStack.translate(pts[i].x, pts[i].y, pts[i].z);
            poseStack.mulPose(align);
            poseStack.mulPose(Axis.ZP.rotationDegrees((float) (dirSign * 22.0D)));

            // 主枯骨锯齿刃方块
            emitTexturedBox(vc, poseStack.last().pose(), poseStack.last().normal(),
                    0.072F * sc, 0.095F * sc, 0.185F * sc,
                    17.0F / 128.0F, 21.0F / 128.0F, 22.0F / 128.0F, 24.0F / 128.0F, packedLight);

            // 背部古铜/黑铁棘齿块
            if (!glowPass || i == segCount - 1) {
                poseStack.pushPose();
                poseStack.translate(0.0F, 0.085F * sc, 0.0F);
                emitTexturedBox(vc, poseStack.last().pose(), poseStack.last().normal(),
                        0.042F * sc, 0.055F * sc, 0.120F * sc,
                        41.0F / 128.0F, 5.0F / 128.0F, 48.0F / 128.0F, 13.0F / 128.0F, packedLight);
                poseStack.popPose();
            }
            poseStack.popPose();
        }

        // 2) 节间 9 节交替横竖 90 度扣连的实心铸铁锁链方柱
        if (!glowPass) {
            for (int i = 0; i < segCount - 1; i++) {
                Vec3 mid = pts[i].lerp(pts[i + 1], 0.5D);
                Vec3 tan = pts[i + 1].subtract(pts[i]);
                if (tan.lengthSqr() < 1.0E-6D) {
                    tan = tans[i];
                } else {
                    tan = tan.normalize();
                }
                Quaternionf align = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                        (float) tan.x, (float) tan.y, (float) tan.z);
                poseStack.pushPose();
                poseStack.translate(mid.x, mid.y, mid.z);
                poseStack.mulPose(align);
                poseStack.mulPose(Axis.ZP.rotationDegrees((i & 1) == 0 ? 0.0F : 90.0F));
                emitTexturedBox(vc, poseStack.last().pose(), poseStack.last().normal(),
                        0.032F * scaleMul, 0.032F * scaleMul, 0.145F * scaleMul,
                        41.0F / 128.0F, 5.0F / 128.0F, 48.0F / 128.0F, 13.0F / 128.0F, packedLight);
                poseStack.popPose();
            }
        }
    }

    /** 左右 2 股实心 3D 实体辅骨爪链（每侧 4 节实心骨肋块 + 节间铁链，取代细折线）。 */
    private static void renderSolidSideBoneChains(VertexConsumer vc, PoseStack poseStack,
                                                  Vec3 origin, Vec3 forward, Vec3 right, Vec3 up,
                                                  double maxDist, double dirSign, float p,
                                                  float scaleMul, int packedLight) {
        float[] sideSgn = {-1.0F, 1.0F};
        for (int r = 0; r < 2; r++) {
            float sx = sideSgn[r];
            float reach = 0.58F;
            Vec3 root = origin.add(right.scale(sx * 0.16D)).add(up.scale(-0.04D));
            Vec3 endTarget = origin.add(forward.scale(maxDist * reach)).add(right.scale(sx * 0.42D));
            Vec3 prevPt = null;
            for (int seg = 0; seg < 4; seg++) {
                float nt = 0.22F + seg * 0.24F;
                Vec3 pt = sampleWhipPoint(root, endTarget, right, up, maxDist * reach, nt, dirSign, p)
                        .add(right.scale(sx * 0.22D * Math.sin(nt * Math.PI)));
                Vec3 ahead = sampleWhipPoint(root, endTarget, right, up, maxDist * reach, Math.min(1.0F, nt + 0.05F), dirSign, p)
                        .add(right.scale(sx * 0.22D * Math.sin(Math.min(1.0F, nt + 0.05F) * Math.PI)));
                Vec3 tan = ahead.subtract(pt);
                if (tan.lengthSqr() < 1.0E-6D) {
                    tan = forward;
                } else {
                    tan = tan.normalize();
                }
                Quaternionf align = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                        (float) tan.x, (float) tan.y, (float) tan.z);
                float sc = scaleMul * (seg == 3 ? 1.15F : 0.90F);
                poseStack.pushPose();
                poseStack.translate(pt.x, pt.y, pt.z);
                poseStack.mulPose(align);
                emitTexturedBox(vc, poseStack.last().pose(), poseStack.last().normal(),
                        0.045F * sc, 0.055F * sc, 0.145F * sc,
                        26.0F / 128.0F, 33.0F / 128.0F, 34.0F / 128.0F, 35.0F / 128.0F, packedLight);
                poseStack.popPose();

                if (prevPt != null) {
                    Vec3 mid = prevPt.lerp(pt, 0.5D);
                    Vec3 linkTan = pt.subtract(prevPt);
                    if (linkTan.lengthSqr() >= 1.0E-6D) {
                        linkTan = linkTan.normalize();
                        Quaternionf linkAlign = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                                (float) linkTan.x, (float) linkTan.y, (float) linkTan.z);
                        poseStack.pushPose();
                        poseStack.translate(mid.x, mid.y, mid.z);
                        poseStack.mulPose(linkAlign);
                        emitTexturedBox(vc, poseStack.last().pose(), poseStack.last().normal(),
                                0.022F * scaleMul, 0.022F * scaleMul, 0.105F * scaleMul,
                                41.0F / 128.0F, 5.0F / 128.0F, 48.0F / 128.0F, 13.0F / 128.0F, packedLight);
                        poseStack.popPose();
                    }
                }
                prevPt = pt;
            }
        }
    }

    /** 绘制带完整 6 面外法线、UV 贴图与世界受光的标准 3D 实体方块（供骨鞭与重炮弹复用）。 */
    public static void emitTexturedBox(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                       float hx, float hy, float hz,
                                       float u0, float v0, float u1, float v1, int packedLight) {
        // +Z Front
        vc.vertex(mat, -hx, -hy, hz).color(255, 255, 255, 255).uv(u0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, hx, -hy, hz).color(255, 255, 255, 255).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, hx, hy, hz).color(255, 255, 255, 255).uv(u1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, -hx, hy, hz).color(255, 255, 255, 255).uv(u0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, 0.0F, 0.0F, 1.0F).endVertex();
        // -Z Back
        vc.vertex(mat, hx, -hy, -hz).color(255, 255, 255, 255).uv(u0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, 0.0F, 0.0F, -1.0F).endVertex();
        vc.vertex(mat, -hx, -hy, -hz).color(255, 255, 255, 255).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, 0.0F, 0.0F, -1.0F).endVertex();
        vc.vertex(mat, -hx, hy, -hz).color(255, 255, 255, 255).uv(u1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, 0.0F, 0.0F, -1.0F).endVertex();
        vc.vertex(mat, hx, hy, -hz).color(255, 255, 255, 255).uv(u0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, 0.0F, 0.0F, -1.0F).endVertex();
        // +X Right
        vc.vertex(mat, hx, -hy, hz).color(255, 255, 255, 255).uv(u0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, 1.0F, 0.0F, 0.0F).endVertex();
        vc.vertex(mat, hx, -hy, -hz).color(255, 255, 255, 255).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, 1.0F, 0.0F, 0.0F).endVertex();
        vc.vertex(mat, hx, hy, -hz).color(255, 255, 255, 255).uv(u1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, 1.0F, 0.0F, 0.0F).endVertex();
        vc.vertex(mat, hx, hy, hz).color(255, 255, 255, 255).uv(u0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, 1.0F, 0.0F, 0.0F).endVertex();
        // -X Left
        vc.vertex(mat, -hx, -hy, -hz).color(255, 255, 255, 255).uv(u0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, -1.0F, 0.0F, 0.0F).endVertex();
        vc.vertex(mat, -hx, -hy, hz).color(255, 255, 255, 255).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, -1.0F, 0.0F, 0.0F).endVertex();
        vc.vertex(mat, -hx, hy, hz).color(255, 255, 255, 255).uv(u1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, -1.0F, 0.0F, 0.0F).endVertex();
        vc.vertex(mat, -hx, hy, -hz).color(255, 255, 255, 255).uv(u0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, -1.0F, 0.0F, 0.0F).endVertex();
        // +Y Top
        vc.vertex(mat, -hx, hy, hz).color(255, 255, 255, 255).uv(u0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, hx, hy, hz).color(255, 255, 255, 255).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, hx, hy, -hz).color(255, 255, 255, 255).uv(u1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        vc.vertex(mat, -hx, hy, -hz).color(255, 255, 255, 255).uv(u0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, 0.0F, 1.0F, 0.0F).endVertex();
        // -Y Bottom
        vc.vertex(mat, -hx, -hy, -hz).color(255, 255, 255, 255).uv(u0, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, 0.0F, -1.0F, 0.0F).endVertex();
        vc.vertex(mat, hx, -hy, -hz).color(255, 255, 255, 255).uv(u1, v1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, 0.0F, -1.0F, 0.0F).endVertex();
        vc.vertex(mat, hx, -hy, hz).color(255, 255, 255, 255).uv(u1, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, 0.0F, -1.0F, 0.0F).endVertex();
        vc.vertex(mat, -hx, -hy, hz).color(255, 255, 255, 255).uv(u0, v0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, 0.0F, -1.0F, 0.0F).endVertex();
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
        int whipDuration = 12;
        int whipCombo = 1;
        boolean whipActive;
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

            if (whipActive) {
                if (++whipAge >= whipDuration) {
                    whipAge = whipDuration;
                    whipActive = false;
                }
            }
            if (whipHoldTicks > 0) whipHoldTicks--;
            if (cannonHoldTicks > 0) cannonHoldTicks--;
            if (shieldHoldTicks > 0) shieldHoldTicks--;
            if (bashHoldTicks > 0) bashHoldTicks--;
        }

        boolean isIdle() {
            return !whipActive && whipHoldTicks <= 0 && cannonHoldTicks <= 0 && shieldHoldTicks <= 0 && bashHoldTicks <= 0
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
        static final int KIND_CANNON_IMPACT = 8;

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

    private record RecentShot(double x, double y, double z, boolean charged, long clientTick) {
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

        private static final RenderType PURE_COLOR_SOLID_BLADE = create(
                "goetyarcana_p3_solid_blade",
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
