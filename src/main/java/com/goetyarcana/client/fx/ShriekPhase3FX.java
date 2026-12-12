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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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

    public static RenderType getPureTranslucentType() {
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
            int whipDur = 14;
            st.whipAge = 0;
            st.whipDuration = whipDur;
            st.whipActive = true;
            st.whipHoldTicks = whipDur;
            st.cannonHoldTicks = 0;
            if (level != null) {
                int targetId = findVisualWhipTarget(level, playerEntityId, new Vec3(ox, oy, oz), dir);
                addBurst(new WorldBurstFx(WorldBurstFx.KIND_WHIP_SLASH, ox, oy, oz, dir.x, dir.y, dir.z,
                        parryCharged, whipDur, 0, playerEntityId, st.whipCombo, targetId));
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
            int bashFxDur = Math.max(16, bashDur);
            st.bashHoldTicks = Math.max(st.bashHoldTicks, bashDur);
            st.shieldHoldTicks = Math.max(st.shieldHoldTicks, st.bashHoldTicks + 4);
            if (level != null) {
                addBurst(new WorldBurstFx(WorldBurstFx.KIND_SHIELD_BASH, ox, oy, oz, dir.x, dir.y, dir.z,
                        parryCharged, bashFxDur, 0, playerEntityId, 1));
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
            // V12 Alex's Mobs 灵魂级「六肋绞合·高密实体筋腱骨鞭」+ 5.5~6.2 格视觉自动锁敌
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

            Minecraft mcWhip = Minecraft.getInstance();
            Entity owner = fx.ownerEntityId >= 0 ? level.getEntity(fx.ownerEntityId) : null;
            Vec3 eyeBase = new Vec3(fx.x, fx.y, fx.z);
            Vec3 handFwd = forward;
            Vec3 handRight = right;
            Vec3 handUp = up;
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

            boolean firstPersonSelf = (owner != null && owner == mcWhip.player
                    && mcWhip.options.getCameraType().isFirstPerson());
            Vec3 origin;
            if (owner != null && !firstPersonSelf) {
                origin = owner.getPosition(pt)
                        .add(0.0D, 1.28D, 0.0D)
                        .add(handRight.scale(0.38D))
                        .add(handFwd.scale(0.55D));
            } else {
                origin = eyeBase
                        .add(handFwd.scale(0.68D))
                        .add(handRight.scale(0.32D))
                        .add(handUp.scale(-0.24D));
            }

            // 视觉自动锁敌终点（未锁定或目标已亡则退回准星前方 5.2 格）
            Vec3 targetPos = eyeBase.add(forward.scale(5.2D));
            if (fx.targetEntityId >= 0) {
                Entity tEnt = level.getEntity(fx.targetEntityId);
                if (tEnt != null && tEnt.isAlive()) {
                    Vec3 aimPt = tEnt.getPosition(pt).add(0.0D, tEnt.getBbHeight() * 0.55D, 0.0D);
                    Vec3 span = aimPt.subtract(origin);
                    double len = span.length();
                    if (len > 0.4D) {
                        targetPos = len > 6.5D ? origin.add(span.scale(6.5D / len)) : aimPt;
                    }
                }
            }

            // 三段软鞭物理曲线（甩出大弧 -> p=0.34 啪地抽直粘附微震 -> 弹性垂坠卷回）
            float ext = computeTendonExtension(p);
            float whipCrack;
            if (p < 0.34F) {
                float u = p / 0.34F;
                whipCrack = Mth.sin(u * (float) Math.PI) * (1.0F - 0.35F * u);
            } else if (p < 0.52F) {
                float u = (p - 0.34F) / 0.18F;
                whipCrack = -0.10F * Mth.sin(u * (float) Math.PI * 2.0F) * (1.0F - u);
            } else {
                float u = (p - 0.52F) / 0.48F;
                whipCrack = -0.35F * Mth.sin(u * (float) Math.PI);
            }

            Vec3 p0 = origin;
            Vec3 p2 = origin.lerp(targetPos, ext);
            double distNow = Math.max(0.2D, p2.subtract(p0).length());
            Vec3 p1 = p0.lerp(p2, 0.48D)
                    .add(right.scale(dirSign * distNow * 0.24D * whipCrack))
                    .add(up.scale(distNow * (p < 0.50F ? 0.14D * Math.max(0.0F, whipCrack) : -0.10D * Math.abs(whipCrack))));

            int segs = 24;
            Vec3[] pts = new Vec3[segs + 1];
            for (int i = 0; i <= segs; i++) {
                float t = i / (float) segs;
                pts[i] = sampleTendonCurve(p0, p1, p2, right, up, t, p, dirSign);
            }

            float fade = Mth.clamp(Mth.sin(Mth.clamp(p, 0.0F, 1.0F) * (float) Math.PI) * 1.45F, 0.0F, 1.0F);
            int worldLight = LevelRenderer.getLightColor(level, BlockPos.containing(origin));

            // 层 1 & 层 2：6 股骨肋绞合根束 + 贯穿全长的粗实双层十字筋腱索
            if (fade > 0.06F) {
                VertexConsumer smokeVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_SOLID_BLADE);
                VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
                poseStack.pushPose();
                Matrix4f mat = poseStack.last().pose();

                int outR = fx.charged ? 76 : 36;
                int outG = fx.charged ? 26 : 16;
                int outB = fx.charged ? 108 : 58;
                int outA = toByte(fade * 0.92F);
                int inR = fx.charged ? 232 : 82;
                int inG = fx.charged ? 182 : 216;
                int inB = fx.charged ? 108 : 238;
                int inA = toByte(fade * 0.94F);

                // 层 1：从武器 6 根骨肋尖端拉出 6 股紧绷魂筋绞合到 pts[4]（t≈0.16）
                Vec3 mergePt = pts[4];
                Vec3 mergeTan = pts[5].subtract(pts[3]);
                Vec3 mergeDir = mergeTan.lengthSqr() < 1.0E-6D ? handFwd : mergeTan.normalize();
                Vec3 mergeRight = mergeDir.cross(handUp);
                if (mergeRight.lengthSqr() < 1.0E-6D) mergeRight = handRight;
                else mergeRight = mergeRight.normalize();
                Vec3 mergeUp = mergeRight.cross(mergeDir).normalize();

                for (int sideIdx = 0; sideIdx < 2; sideIdx++) {
                    float sx = sideIdx == 0 ? -0.14F : 0.14F;
                    for (int row = -1; row <= 1; row++) {
                        float sy = row * 0.10F;
                        Vec3 ribTip = origin.add(handRight.scale(sx)).add(handUp.scale(sy)).add(handFwd.scale(-0.04D));
                        Vec3 midPt = ribTip.lerp(mergePt, 0.50D)
                                .add(handRight.scale(sx * 0.55D))
                                .add(handUp.scale(sy * 0.55D));
                        emitCrossStrip(smokeVc, mat, ribTip, midPt, mergeRight, mergeUp, 0.022F, 0.018F, outR, outG, outB, outA);
                        emitCrossStrip(smokeVc, mat, midPt, mergePt, mergeRight, mergeUp, 0.018F, 0.022F, outR, outG, outB, outA);
                        emitCrossStrip(pureVc, mat, ribTip, midPt, mergeRight, mergeUp, 0.010F, 0.009F, inR, inG, inB, inA);
                        emitCrossStrip(pureVc, mat, midPt, mergePt, mergeRight, mergeUp, 0.009F, 0.011F, inR, inG, inB, inA);
                    }
                }

                // 层 2：t=0.16..1.00 粗实暗紫黑曜石肉筋带 + 高亮幽青/暗金魂脉核心（双垂直面十字带）
                for (int i = 4; i < segs; i++) {
                    float t0 = i / (float) segs;
                    float t1 = (i + 1) / (float) segs;
                    Vec3 a = pts[i];
                    Vec3 b = pts[i + 1];
                    Vec3 tan = b.subtract(a);
                    if (tan.lengthSqr() < 1.0E-6D) tan = forward;
                    else tan = tan.normalize();
                    Vec3 s1 = tan.cross(up);
                    if (s1.lengthSqr() < 1.0E-6D) s1 = right;
                    else s1 = s1.normalize();
                    Vec3 s2 = s1.cross(tan).normalize();

                    float wOut0 = Mth.lerp((t0 - 0.16F) / 0.84F, 0.056F, 0.032F) * fade;
                    float wOut1 = Mth.lerp((t1 - 0.16F) / 0.84F, 0.056F, 0.032F) * fade;
                    float wIn0 = Mth.lerp((t0 - 0.16F) / 0.84F, 0.022F, 0.014F) * fade;
                    float wIn1 = Mth.lerp((t1 - 0.16F) / 0.84F, 0.022F, 0.014F) * fade;

                    emitCrossStrip(smokeVc, mat, a, b, s1, s2, wOut0, wOut1, outR, outG, outB, outA);
                    emitCrossStrip(pureVc, mat, a, b, s1, s2, wIn0, wIn1, inR, inG, inB, inA);
                }
                poseStack.popPose();

                // 层 3：20 节紧密咬合的 3D 实体骨节块 + 末梢裂颚双牙骨钩（真实世界受光 + 极克制魂眼）
                VertexConsumer texVc = buffers.getBuffer(RenderType.entityCutoutNoCull(SHRIEKMAW_3D_TEX));
                emitTendonBoneChain(texVc, poseStack, pts, forward, dirSign, fade, worldLight, false);

                VertexConsumer glowVc = buffers.getBuffer(RenderType.eyes(SHRIEKMAW_3D_GLOW_TEX));
                emitTendonBoneChain(glowVc, poseStack, pts, forward, dirSign, fade * 1.01F, FULL_LIGHT, true);
            }

            // 层 4：抽中瞬间（p=0.24..0.62）在 targetPos 爆出斜向鞭花破空斩弧 + 6 枚四溅火星
            if (p > 0.24F && p < 0.62F) {
                float slashT = (p - 0.24F) / 0.38F;
                float slashAlpha = Mth.sin(slashT * (float) Math.PI) * 0.90F;
                Vec3 tipHit = pts[segs];

                poseStack.pushPose();
                poseStack.translate(tipHit.x, tipHit.y, tipHit.z);
                float yaw = (float) Math.atan2(forward.x, forward.z);
                poseStack.mulPose(Axis.YP.rotation(yaw));
                poseStack.mulPose(Axis.XP.rotationDegrees(64.0F));
                poseStack.mulPose(Axis.ZP.rotationDegrees((float) (dirSign * (-28.0D + slashT * 56.0D))));
                float half = 0.95F + slashT * 0.32F;
                VertexConsumer arcVc = buffers.getBuffer(RenderType.entityTranslucent(WHIP_SLASH_TEX));
                emitBillboardQuad(arcVc, poseStack.last().pose(), poseStack.last().normal(), half,
                        fx.charged ? 0.84F : 0.44F, fx.charged ? 0.54F : 0.72F, fx.charged ? 0.96F : 0.86F, slashAlpha);
                poseStack.popPose();

                VertexConsumer sparkVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_SOLID_BLADE);
                int sa = toByte(slashAlpha * 0.92F);
                for (int k = 0; k < 6; k++) {
                    float az = k * 1.0471976F + (float) dirSign * 0.45F;
                    float spread = 0.24F + slashT * 1.05F;
                    Vec3 sp = tipHit
                            .add(right.scale(Math.cos(az) * spread))
                            .add(up.scale(Math.sin(az) * spread * 0.70D - slashT * 0.28D));
                    float boxH = 0.046F * (1.0F - slashT * 0.55F);
                    poseStack.pushPose();
                    poseStack.translate(sp.x, sp.y, sp.z);
                    poseStack.mulPose(Axis.XP.rotationDegrees((fx.age + pt) * (24.0F + k * 5.0F)));
                    poseStack.mulPose(Axis.ZP.rotationDegrees((fx.age + pt) * 18.0F));
                    emitSolidColorBox(sparkVc, poseStack.last().pose(), boxH, boxH, boxH * 1.35F,
                            fx.charged ? 216 : 72, fx.charged ? 156 : 198, fx.charged ? 244 : 224, sa);
                    poseStack.popPose();
                }
            }
        } else if (fx.kind == WorldBurstFx.KIND_CANNON_BLAST) {
            // V8 暗黑哥特炮口爆发：6 枚翻涌墨黑/暗紫魂烟立方团 + 6 枚 3D 黑铁古铜火星碎块 + 1 圈克制古铜膛压小波环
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
            Vec3 muzzle = base.add(forward.scale(0.96D)).add(right.scale(0.24D)).add(up.scale(-0.18D));
            Quaternionf align = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                    (float) forward.x, (float) forward.y, (float) forward.z);
            float ease = 1.0F - (1.0F - p) * (1.0F - p);
            float scale = fx.charged ? 1.25F : 1.0F;
            int worldLight = LevelRenderer.getLightColor(level, BlockPos.containing(muzzle));

            // 1. 6 枚紧贴炮口向前四周翻涌扩散的 3D 暗黑魂烟立方团（彻底告别白色几何星芒）
            VertexConsumer smokeVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_SOLID_BLADE);
            for (int k = 0; k < 6; k++) {
                float az = k * 1.0471976F + p * 0.8F;
                double rad = (0.08D + 0.36D * ease) * scale;
                double fwd = (0.16D + 0.85D * ease + (k % 2) * 0.14D) * scale;
                Vec3 sp = muzzle
                        .add(forward.scale(fwd))
                        .add(right.scale(Math.cos(az) * rad))
                        .add(up.scale(Math.sin(az) * rad));
                float boxH = (0.13F - 0.06F * p) * scale;
                int r = fx.charged ? 48 : 20;
                int g = fx.charged ? 20 : 18;
                int b = fx.charged ? 74 : 30;
                int sa = toByte(alpha * 0.82F);
                poseStack.pushPose();
                poseStack.translate(sp.x, sp.y, sp.z);
                poseStack.mulPose(Axis.XP.rotationDegrees((fx.age + pt) * (18.0F + k * 4.0F)));
                poseStack.mulPose(Axis.YP.rotationDegrees((fx.age + pt) * (-15.0F + k * 3.0F)));
                emitSolidColorBox(smokeVc, poseStack.last().pose(), boxH, boxH, boxH, r, g, b, sa);
                poseStack.popPose();
            }

            // 2. 6 枚飞溅的 3D 实体暗铁/古铜火星碎块
            float chipScale = Mth.clamp((1.0F - p) * 1.2F, 0.0F, 1.0F) * scale;
            if (chipScale > 0.08F) {
                VertexConsumer chipVc = buffers.getBuffer(RenderType.entityCutoutNoCull(SHRIEKMAW_3D_TEX));
                for (int k = 0; k < 6; k++) {
                    float az = k * 1.0471976F + 0.52F;
                    double rad = (0.14D + 0.52D * ease) * scale;
                    double fwd = (0.28D + 1.15D * ease) * scale;
                    Vec3 cp = muzzle
                            .add(forward.scale(fwd))
                            .add(right.scale(Math.cos(az) * rad))
                            .add(up.scale(Math.sin(az) * rad - 0.18D * p * p));
                    poseStack.pushPose();
                    poseStack.translate(cp.x, cp.y, cp.z);
                    poseStack.mulPose(Axis.XP.rotationDegrees((fx.age + pt) * 30.0F + k * 25.0F));
                    poseStack.mulPose(Axis.ZP.rotationDegrees((fx.age + pt) * 24.0F));
                    float bs = 0.042F * chipScale;
                    emitTexturedBox(chipVc, poseStack.last().pose(), poseStack.last().normal(),
                            bs, bs * 0.8F, bs * 1.4F,
                            41.0F / 128.0F, 5.0F / 128.0F, 48.0F / 128.0F, 13.0F / 128.0F, worldLight);
                    poseStack.popPose();
                }
            }

            // 3. 1 圈极细克制的古铜/幽青膛压小波环（半径仅 0.14..0.42F，绝不糊屏）
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            poseStack.pushPose();
            poseStack.translate(muzzle.x + forward.x * (0.34D * ease),
                    muzzle.y + forward.y * (0.34D * ease),
                    muzzle.z + forward.z * (0.34D * ease));
            poseStack.mulPose(align);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            float ringR = (0.14F + ease * 0.28F) * scale;
            emitRing(pureVc, poseStack.last().pose(), ringR, 0.045F * scale,
                    fx.charged ? 0.84F : 0.68F, fx.charged ? 0.62F : 0.54F, fx.charged ? 0.34F : 0.32F, alpha * 0.72F);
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
            // V8 暗黑哥特轰爆：贴地 Alpha 半透明符文残阵 + 10 枚翻涌墨黑/暗紫魂烟云团 + 紧凑鬼火裂芯 + 14 枚 3D 实体铁骨飞块
            float ease = 1.0F - (1.0F - p) * (1.0F - p);
            float radius = fx.charged ? 4.20F : 2.70F;
            float coreScale = (fx.charged ? 1.20F : 0.85F) * (0.40F + 0.60F * ease);
            int worldLight = LevelRenderer.getLightColor(level, BlockPos.containing(fx.x, fx.y, fx.z));

            poseStack.pushPose();
            poseStack.translate(fx.x, fx.y, fx.z);

            // 1. 贴地标准 Alpha 混合深色哥特符文残阵（绝不加色泛白）
            VertexConsumer hexVc = buffers.getBuffer(RenderType.entityTranslucent(HEX_SHIELD_TEX));
            float wardHalf = 0.58F + ease * radius * 0.82F;
            poseStack.pushPose();
            poseStack.translate(0.0D, 0.06D, 0.0D);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees((fx.age + pt) * 6.0F));
            emitBillboardQuad(hexVc, poseStack.last().pose(), poseStack.last().normal(), wardHalf,
                    fx.charged ? 0.86F : 0.72F, fx.charged ? 0.62F : 0.92F, 1.00F, alpha * 0.86F);
            poseStack.popPose();

            // 2. 10 枚翻涌升腾的 3D 墨黑/深暗紫半透明魂烟云团（彻底取代惨白几何大罩）
            VertexConsumer smokeVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_SOLID_BLADE);
            int smokeAlpha = toByte(alpha * 0.84F);
            for (int k = 0; k < 10; k++) {
                float az = k * 0.6283185F + p * 0.45F;
                float rDist = (0.18F + ease * radius * 0.55F) * (k % 2 == 0 ? 0.72F : 1.05F);
                float sx = Mth.cos(az) * rDist;
                float sz = Mth.sin(az) * rDist;
                float sy = 0.22F + p * (1.25F + (k % 3) * 0.48F);
                float boxH = (0.26F + (k % 3) * 0.11F) * (1.0F - p * 0.45F) * (fx.charged ? 1.25F : 1.0F);
                int sr = fx.charged ? (k % 2 == 0 ? 48 : 26) : (k % 2 == 0 ? 18 : 28);
                int sg = fx.charged ? (k % 2 == 0 ? 18 : 16) : (k % 2 == 0 ? 16 : 34);
                int sb = fx.charged ? (k % 2 == 0 ? 74 : 42) : (k % 2 == 0 ? 28 : 54);
                poseStack.pushPose();
                poseStack.translate(sx, sy, sz);
                poseStack.mulPose(Axis.XP.rotationDegrees((fx.age + pt) * (16.0F + k * 3.0F)));
                poseStack.mulPose(Axis.YP.rotationDegrees((fx.age + pt) * (-12.0F + k * 2.5F)));
                emitSolidColorBox(smokeVc, poseStack.last().pose(), boxH, boxH, boxH, sr, sg, sb, smokeAlpha);
                poseStack.popPose();
            }

            // 贴地暗墨蓝底冲击波环
            poseStack.pushPose();
            poseStack.translate(0.0D, 0.07D, 0.0D);
            emitRing(smokeVc, poseStack.last().pose(), 0.40F + ease * radius * 0.92F, 0.24F,
                    0.06F, 0.14F, 0.24F, alpha * 0.78F);
            poseStack.popPose();

            // 3. 克制紧凑的幽冥鬼火裂芯（仅前 45% 时长闪现）+ 1 道极细幽青/暗金冲击波亮边
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            if (p < 0.45F) {
                float coreAlpha = (1.0F - p / 0.45F) * 0.90F;
                float[][] oct = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
                float cs = coreScale * 0.68F;
                int cr = fx.charged ? 228 : 112;
                int cg = fx.charged ? 178 : 220;
                int cb = fx.charged ? 98 : 236;
                int ca = toByte(coreAlpha);
                poseStack.pushPose();
                poseStack.mulPose(Axis.YP.rotationDegrees((fx.age + pt) * 20.0F));
                Matrix4f coreMat = poseStack.last().pose();
                for (int i = 0; i < 4; i++) {
                    int j = (i + 1) & 3;
                    float x0 = oct[i][0] * cs, z0 = oct[i][1] * cs;
                    float x1 = oct[j][0] * cs, z1 = oct[j][1] * cs;
                    pureVc.vertex(coreMat, 0.0F, cs * 1.25F, 0.0F).color(cr, cg, cb, ca).endVertex();
                    pureVc.vertex(coreMat, x0, 0.0F, z0).color(cr, cg, cb, ca).endVertex();
                    pureVc.vertex(coreMat, x1, 0.0F, z1).color(cr, cg, cb, ca).endVertex();
                    pureVc.vertex(coreMat, x1, 0.0F, z1).color(cr, cg, cb, ca).endVertex();

                    pureVc.vertex(coreMat, 0.0F, -cs * 1.00F, 0.0F).color(cr, cg, cb, ca).endVertex();
                    pureVc.vertex(coreMat, x1, 0.0F, z1).color(cr, cg, cb, ca).endVertex();
                    pureVc.vertex(coreMat, x0, 0.0F, z0).color(cr, cg, cb, ca).endVertex();
                    pureVc.vertex(coreMat, x0, 0.0F, z0).color(cr, cg, cb, ca).endVertex();
                }
                poseStack.popPose();
            }

            poseStack.pushPose();
            poseStack.translate(0.0D, 0.09D, 0.0D);
            emitRing(pureVc, poseStack.last().pose(), 0.42F + ease * radius,
                    fx.charged ? 0.14F : 0.09F,
                    fx.charged ? 0.84F : 0.28F, fx.charged ? 0.64F : 0.78F, fx.charged ? 0.34F : 0.88F, alpha * 0.82F);
            poseStack.popPose();

            // 4. 14 枚真实 6 面体 3D 实体铸铁/古铜/古枯骨飞块沿抛物线翻滚飞散
            float debrisScale = Mth.clamp((1.0F - p) * 1.25F, 0.0F, 1.0F);
            if (debrisScale > 0.08F) {
                VertexConsumer debrisVc = buffers.getBuffer(RenderType.entityCutoutNoCull(SHRIEKMAW_3D_TEX));
                for (int k = 0; k < 14; k++) {
                    float az = k * 0.4487989F + (k % 3) * 0.14F;
                    float spd = (0.72F + (k % 3) * 0.24F) * radius;
                    float dx = Mth.cos(az) * spd * ease;
                    float dz = Mth.sin(az) * spd * ease;
                    float vy = 1.55F + (k % 4) * 0.40F;
                    float dy = Math.max(-0.18F, vy * p - 1.85F * p * p);
                    poseStack.pushPose();
                    poseStack.translate(dx, dy, dz);
                    poseStack.mulPose(Axis.XP.rotationDegrees((fx.age + pt) * (28.0F + k * 5.0F)));
                    poseStack.mulPose(Axis.YP.rotationDegrees((fx.age + pt) * (22.0F - k * 4.0F)));
                    float bs = (0.082F + (k % 2) * 0.030F) * debrisScale;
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
            // V8 盾牌冲刺真·3D 锥形音爆冲击波（彻底删掉糊屏大贴图！）
            Vec3 forward = new Vec3(fx.dx, fx.dy, fx.dz);
            if (forward.lengthSqr() < 1.0E-6D) {
                forward = new Vec3(0.0D, 0.0D, 1.0D);
            } else {
                forward = forward.normalize();
            }
            Vec3 worldUp = Math.abs(forward.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 right = forward.cross(worldUp).normalize();
            Vec3 up = right.cross(forward).normalize();
            double bx = fx.x;
            double by = fx.y;
            double bz = fx.z;
            Entity owner = fx.ownerEntityId >= 0 ? level.getEntity(fx.ownerEntityId) : null;
            if (owner != null) {
                Vec3 pos = owner.getPosition(pt);
                bx = pos.x;
                by = pos.y + 1.00D;
                bz = pos.z;
                Vec3 look = owner.getLookAngle();
                Vec3 horiz = new Vec3(look.x, 0.0D, look.z);
                if (horiz.lengthSqr() > 1.0E-4D) {
                    forward = horiz.normalize();
                    right = forward.cross(new Vec3(0.0D, 1.0D, 0.0D)).normalize();
                    up = right.cross(forward).normalize();
                }
            } else {
                double travel = p * 4.5D;
                bx += forward.x * travel;
                by += forward.y * travel;
                bz += forward.z * travel;
            }
            Quaternionf align = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                    (float) forward.x, (float) forward.y, (float) forward.z);
            int worldLight = LevelRenderer.getLightColor(level, BlockPos.containing(bx, by, bz));

            // V11 盾牌冲刺真·3D 音爆锥冲击波（第一人称隐藏贴脸锥罩并推远波纹环，第三人称完整震撼音爆锥）
            Minecraft mcBash = Minecraft.getInstance();
            boolean firstPersonSelf = (owner != null && owner == mcBash.player
                    && mcBash.options.getCameraType().isFirstPerson());
            VertexConsumer smokeVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_SOLID_BLADE);
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            int fr = fx.charged ? 220 : 88;
            int fg = fx.charged ? 168 : 224;
            int fb = fx.charged ? 255 : 248;
            int cr = fx.charged ? 56 : 16;
            int cg = fx.charged ? 22 : 48;
            int cb = fx.charged ? 92 : 86;

            // 1. 12 面中空立体音爆锥罩（仅第三人称/旁观者渲染，第一人称绝不贴脸切屏遮天）
            if (!firstPersonSelf) {
                poseStack.pushPose();
                poseStack.translate(bx + forward.x * 1.45D, by + forward.y * 1.45D, bz + forward.z * 1.45D);
                poseStack.mulPose(align);
                Matrix4f coneMat = poseStack.last().pose();
                float rFront = 0.58F + p * 0.35F;
                float rBack = 1.45F + p * 0.85F;
                float zFront = 0.70F;
                float zBack = -0.65F;
                int caFront = toByte(alpha * 0.88F);
                int coneSegs = 12;
                for (int i = 0; i < coneSegs; i++) {
                    float a0 = (i / (float) coneSegs) * ((float) Math.PI * 2.0F);
                    float a1 = ((i + 1) / (float) coneSegs) * ((float) Math.PI * 2.0F);
                    float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                    float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                    smokeVc.vertex(coneMat, c0 * rFront, s0 * rFront, zFront).color(fr, fg, fb, caFront).endVertex();
                    smokeVc.vertex(coneMat, c1 * rFront, s1 * rFront, zFront).color(fr, fg, fb, caFront).endVertex();
                    smokeVc.vertex(coneMat, c1 * rBack, s1 * rBack, zBack).color(cr, cg, cb, 0).endVertex();
                    smokeVc.vertex(coneMat, c0 * rBack, s0 * rBack, zBack).color(cr, cg, cb, 0).endVertex();
                }
                // 锥口前缘锐利幽青音爆亮环
                poseStack.pushPose();
                poseStack.translate(0.0F, 0.0F, zFront);
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                emitRing(pureVc, poseStack.last().pose(), rFront, 0.10F,
                        fx.charged ? 0.86F : 0.35F, fx.charged ? 0.66F : 0.88F, fx.charged ? 1.00F : 0.98F, alpha * 0.92F);
                poseStack.popPose();
                poseStack.popPose();
            }

            // 2. 3 道大尺寸错峰前推音爆波纹环（第一人称从镜头前 1.65 格起向外炸出，不糊脸）
            for (int w = 0; w < 3; w++) {
                float wp = Mth.clamp(p * 1.35F - w * 0.20F, 0.0F, 1.0F);
                if (wp <= 0.01F || wp >= 0.99F) {
                    continue;
                }
                float wAlpha = Mth.sin(wp * (float) Math.PI);
                double dist = (firstPersonSelf ? 1.65D : 0.85D) + wp * 1.85D;
                float ringR = 0.92F + wp * (1.55F + w * 0.22F);

                poseStack.pushPose();
                poseStack.translate(bx + forward.x * dist, by + forward.y * dist, bz + forward.z * dist);
                poseStack.mulPose(align);
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                emitRing(smokeVc, poseStack.last().pose(), ringR, 0.34F,
                        fx.charged ? 0.22F : 0.08F, fx.charged ? 0.10F : 0.24F, fx.charged ? 0.36F : 0.40F, wAlpha * 0.85F);
                emitRing(pureVc, poseStack.last().pose(), ringR * 0.94F, 0.12F,
                        fx.charged ? 0.84F : 0.36F, fx.charged ? 0.64F : 0.86F, fx.charged ? 0.36F : 0.96F, wAlpha * 0.95F);
                poseStack.popPose();
            }

            // 3. 贴地左右八字犁地气浪尾迹（加宽至 0.55D，前缘浅幽青高光过渡到暗灰蓝尾翼）
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                Vec3 sideVec = right.scale(sgn);
                Vec3 frontFoot = new Vec3(bx, by - 0.88D, bz).add(forward.scale(1.10D)).add(sideVec.scale(0.32D));
                Vec3 backWing = new Vec3(bx, by - 0.84D, bz).add(forward.scale(-1.25D)).add(sideVec.scale(1.48D + p * 0.48D));
                Matrix4f wakeMat = poseStack.last().pose();
                int wa = toByte(alpha * 0.86F);
                int wfr = fx.charged ? 186 : 68;
                int wfg = fx.charged ? 124 : 196;
                int wfb = fx.charged ? 236 : 224;
                int wbr = fx.charged ? 44 : 16;
                int wbg = fx.charged ? 20 : 44;
                int wbb = fx.charged ? 74 : 72;
                Vec3 wOff = sideVec.scale(0.55D);
                smokeVc.vertex(wakeMat, (float) frontFoot.x, (float) frontFoot.y, (float) frontFoot.z).color(wfr, wfg, wfb, wa).endVertex();
                smokeVc.vertex(wakeMat, (float) (frontFoot.x + wOff.x), (float) frontFoot.y, (float) (frontFoot.z + wOff.z)).color(wfr, wfg, wfb, wa).endVertex();
                smokeVc.vertex(wakeMat, (float) (backWing.x + wOff.x), (float) backWing.y, (float) (backWing.z + wOff.z)).color(wbr, wbg, wbb, 0).endVertex();
                smokeVc.vertex(wakeMat, (float) backWing.x, (float) backWing.y, (float) backWing.z).color(wbr, wbg, wbb, 0).endVertex();
            }

            poseStack.pushPose();
            poseStack.translate(bx + forward.x * 1.05D, by + forward.y * 1.05D, bz + forward.z * 1.05D);
            poseStack.mulPose(align);
            Matrix4f streakMat = poseStack.last().pose();
            int sa = toByte(alpha * 0.92F);
            float streakLen = 1.05F + p * 1.25F;
            for (int k = 0; k < 8; k++) {
                float ang = k * 0.7853982F + p * 0.55F;
                float ca = Mth.cos(ang), saAng = Mth.sin(ang);
                float rr = 1.05F + p * 0.28F;
                float px = ca * rr;
                float py = saAng * rr;
                float tx = -saAng * 0.055F;
                float ty = ca * 0.055F;
                pureVc.vertex(streakMat, px - tx, py - ty, 0.35F).color(82, 212, 236, sa).endVertex();
                pureVc.vertex(streakMat, px + tx, py + ty, 0.35F).color(82, 212, 236, sa).endVertex();
                pureVc.vertex(streakMat, px * 1.18F + tx * 0.3F, py * 1.18F + ty * 0.3F, 0.35F - streakLen)
                        .color(42, 86, 148, 0).endVertex();
                pureVc.vertex(streakMat, px * 1.18F - tx * 0.3F, py * 1.18F - ty * 0.3F, 0.35F - streakLen)
                        .color(42, 86, 148, 0).endVertex();
            }
            poseStack.popPose();

            // 4. 10 枚较大颗粒的 3D 实体暗铁/古骨碎块向左右两侧爆溅飞散
            float debrisScale = Mth.clamp((1.0F - p) * 1.25F, 0.0F, 1.0F);
            if (debrisScale > 0.08F) {
                VertexConsumer chipVc = buffers.getBuffer(RenderType.entityCutoutNoCull(SHRIEKMAW_3D_TEX));
                for (int k = 0; k < 10; k++) {
                    float side = (k % 2 == 0 ? 1.0F : -1.0F);
                    float fwd = 0.45F + (k / 2) * 0.36F + p * 0.85F;
                    float lat = side * (0.52F + p * (0.85F + (k % 3) * 0.24F));
                    Vec3 dp = new Vec3(bx, by - 0.82D, bz)
                            .add(forward.scale(fwd))
                            .add(right.scale(lat))
                            .add(up.scale(Math.max(0.0D, 0.85D * p - 1.15D * p * p)));
                    poseStack.pushPose();
                    poseStack.translate(dp.x, dp.y, dp.z);
                    poseStack.mulPose(Axis.XP.rotationDegrees((fx.age + pt) * 28.0F + k * 18.0F));
                    poseStack.mulPose(Axis.YP.rotationDegrees((fx.age + pt) * 22.0F));
                    float bs = 0.085F * debrisScale;
                    emitTexturedBox(chipVc, poseStack.last().pose(), poseStack.last().normal(),
                            bs, bs * 0.82F, bs * 1.25F,
                            41.0F / 128.0F, 5.0F / 128.0F, 48.0F / 128.0F, 13.0F / 128.0F, worldLight);
                    poseStack.popPose();
                }
            }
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
    // 顶点绘制工具（V12 筋腱骨鞭曲线、交叉筋腱带与高密骨节链）
    // -----------------------------------------------------------------------

    /** 客户端 6.2 格视线圆锥内视觉锁敌，用于让鞭梢精确抽击面前目标胸口。 */
    private static int findVisualWhipTarget(ClientLevel level, int ownerEntityId, Vec3 eyePos, Vec3 lookDir) {
        AABB box = new AABB(eyePos, eyePos.add(lookDir.scale(6.2D))).inflate(2.2D);
        int bestId = -1;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity ent : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.getId() != ownerEntityId && e.isAlive() && !e.isSpectator())) {
            Vec3 center = ent.position().add(0.0D, ent.getBbHeight() * 0.55D, 0.0D);
            Vec3 to = center.subtract(eyePos);
            double dist = to.length();
            if (dist < 0.8D || dist > 6.2D) {
                continue;
            }
            double dot = to.scale(1.0D / dist).dot(lookDir);
            if (dot > 0.88D) {
                double score = dist * (1.25D - dot);
                if (score < bestScore) {
                    bestScore = score;
                    bestId = ent.getId();
                }
            }
        }
        return bestId;
    }

    private static float computeTendonExtension(float p) {
        if (p < 0.28F) {
            float u = Mth.clamp(p / 0.28F, 0.0F, 1.0F);
            float inv = 1.0F - u;
            return 1.0F - inv * inv * inv;
        }
        if (p < 0.50F) {
            return 1.0F;
        }
        float u = Mth.clamp((p - 0.50F) / 0.50F, 0.0F, 1.0F);
        return 1.0F - u * u;
    }

    private static Vec3 sampleTendonCurve(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 right, Vec3 up,
                                          float t, float p, double dirSign) {
        float omt = 1.0F - t;
        Vec3 bez = p0.scale(omt * omt).add(p1.scale(2.0F * omt * t)).add(p2.scale(t * t));
        double waveAmp = 0.04D * Math.sin(t * Math.PI) * (p < 0.34F ? 1.0D : 0.25D);
        double wave = Math.sin(t * Math.PI * 2.0D - p * 12.0D) * waveAmp;
        return bez.add(right.scale(wave * dirSign)).add(up.scale(wave * 0.35D));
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

    /** 20 节紧密咬合 3D 实体骨节 + 末梢裂颚双牙骨钩（共用主切线对齐，零穿模零悬浮）。 */
    private static void emitTendonBoneChain(VertexConsumer vc, PoseStack poseStack,
                                            Vec3[] pts, Vec3 fallbackFwd, double dirSign,
                                            float scaleMul, int packedLight, boolean glowPass) {
        int segs = pts.length - 1;
        int boneCount = 20;
        for (int k = 0; k < boneCount; k++) {
            float u = k / (float) (boneCount - 1);
            float fIdx = 3.4F + u * (segs - 4.4F);
            int idx = Mth.clamp(Math.round(fIdx), 1, segs - 1);
            Vec3 pos = pts[idx];
            Vec3 tan = pts[Math.min(segs, idx + 1)].subtract(pts[Math.max(0, idx - 1)]);
            if (tan.lengthSqr() < 1.0E-6D) tan = fallbackFwd;
            else tan = tan.normalize();

            if (glowPass && (k & 1) != 0) {
                continue;
            }
            Quaternionf align = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                    (float) tan.x, (float) tan.y, (float) tan.z);
            float hxy = Mth.lerp(u, 0.056F, 0.040F) * scaleMul;
            float hz = Mth.lerp(u, 0.125F, 0.105F) * scaleMul;

            poseStack.pushPose();
            poseStack.translate(pos.x, pos.y, pos.z);
            poseStack.mulPose(align);
            poseStack.mulPose(Axis.ZP.rotationDegrees((k & 1) == 0 ? 0.0F : 35.0F));
            if ((k & 1) == 0) {
                emitTexturedBox(vc, poseStack.last().pose(), poseStack.last().normal(),
                        hxy, hxy, hz,
                        17.0F / 128.0F, 21.0F / 128.0F, 22.0F / 128.0F, 24.0F / 128.0F, packedLight);
            } else {
                emitTexturedBox(vc, poseStack.last().pose(), poseStack.last().normal(),
                        hxy * 0.94F, hxy * 0.94F, hz * 0.90F,
                        41.0F / 128.0F, 5.0F / 128.0F, 48.0F / 128.0F, 13.0F / 128.0F, packedLight);
            }
            poseStack.popPose();
        }

        // 末梢裂颚双牙重骨钩（黑铁颚座 + 上下微张的两枚弯獠牙）
        Vec3 tipPos = pts[segs];
        Vec3 tipTan = pts[segs].subtract(pts[segs - 1]);
        if (tipTan.lengthSqr() < 1.0E-6D) tipTan = fallbackFwd;
        else tipTan = tipTan.normalize();
        Quaternionf tipAlign = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                (float) tipTan.x, (float) tipTan.y, (float) tipTan.z);

        poseStack.pushPose();
        poseStack.translate(tipPos.x, tipPos.y, tipPos.z);
        poseStack.mulPose(tipAlign);
        poseStack.mulPose(Axis.ZP.rotationDegrees((float) (dirSign * 16.0D)));
        emitTexturedBox(vc, poseStack.last().pose(), poseStack.last().normal(),
                0.088F * scaleMul, 0.088F * scaleMul, 0.145F * scaleMul,
                41.0F / 128.0F, 5.0F / 128.0F, 48.0F / 128.0F, 13.0F / 128.0F, packedLight);

        for (int fang = -1; fang <= 1; fang += 2) {
            poseStack.pushPose();
            poseStack.translate(0.0F, fang * 0.068F * scaleMul, 0.125F * scaleMul);
            poseStack.mulPose(Axis.XP.rotationDegrees(-fang * 22.0F));
            emitTexturedBox(vc, poseStack.last().pose(), poseStack.last().normal(),
                    0.042F * scaleMul, 0.056F * scaleMul, 0.175F * scaleMul,
                    17.0F / 128.0F, 21.0F / 128.0F, 22.0F / 128.0F, 24.0F / 128.0F, packedLight);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    /** 绘制纯色半透明 6 面立方体（供暗黑魂烟团、破空火星与盾冲尘雾复用，无纹理 UV）。 */
    public static void emitSolidColorBox(VertexConsumer vc, Matrix4f mat,
                                         float hx, float hy, float hz,
                                         int r, int g, int b, int a) {
        // +Z / -Z
        vc.vertex(mat, -hx, -hy, hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, hx, -hy, hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, hx, hy, hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, -hx, hy, hz).color(r, g, b, a).endVertex();

        vc.vertex(mat, hx, -hy, -hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, -hx, -hy, -hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, -hx, hy, -hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, hx, hy, -hz).color(r, g, b, a).endVertex();
        // +X / -X
        vc.vertex(mat, hx, -hy, hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, hx, -hy, -hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, hx, hy, -hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, hx, hy, hz).color(r, g, b, a).endVertex();

        vc.vertex(mat, -hx, -hy, -hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, -hx, -hy, hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, -hx, hy, hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, -hx, hy, -hz).color(r, g, b, a).endVertex();
        // +Y / -Y
        vc.vertex(mat, -hx, hy, hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, hx, hy, hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, hx, hy, -hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, -hx, hy, -hz).color(r, g, b, a).endVertex();

        vc.vertex(mat, -hx, -hy, -hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, hx, -hy, -hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, hx, -hy, hz).color(r, g, b, a).endVertex();
        vc.vertex(mat, -hx, -hy, hz).color(r, g, b, a).endVertex();
    }

    /** 绘制带完整 6 面外法线、UV 贴图与世界受光的标准 3D 实体方块（供重炮弹与飞散碎块复用）。 */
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
        int whipDuration = 14;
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
        final int targetEntityId;
        int delayTicks;
        int age;

        WorldBurstFx(int kind, double x, double y, double z,
                     double dx, double dy, double dz, boolean charged, int maxAge, int delayTicks) {
            this(kind, x, y, z, dx, dy, dz, charged, maxAge, delayTicks, -1, 1, -1);
        }

        WorldBurstFx(int kind, double x, double y, double z,
                     double dx, double dy, double dz, boolean charged,
                     int maxAge, int delayTicks, int ownerEntityId, int comboDir) {
            this(kind, x, y, z, dx, dy, dz, charged, maxAge, delayTicks, ownerEntityId, comboDir, -1);
        }

        WorldBurstFx(int kind, double x, double y, double z,
                     double dx, double dy, double dz, boolean charged,
                     int maxAge, int delayTicks, int ownerEntityId, int comboDir, int targetEntityId) {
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
            this.targetEntityId = targetEntityId;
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
