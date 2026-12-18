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
import net.minecraft.client.Camera;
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
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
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
import org.joml.Vector3f;
import org.joml.Vector4f;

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
    private static final ResourceLocation AMALGAM_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/shriek_amalgam.png");
    private static final ResourceLocation AMALGAM_GLOW_TEX =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/entity/shriek_amalgam_glow.png");

    private static final int FULL_LIGHT = 0xF000F0;
    private static final int MAX_CONCURRENT = 48;

    private static final Map<Integer, AmalgamActionState> AMALGAM_ACTIONS = new ConcurrentHashMap<>();
    private static final Map<Integer, Boolean> AMALGAM_CORE_EXPOSED = new ConcurrentHashMap<>();
    private static final Map<Integer, WeaponAnimState> WEAPON_ANIMS = new ConcurrentHashMap<>();
    private static final Map<Integer, Boolean> BOLT_CHARGED_CACHE = new ConcurrentHashMap<>();
    private static final List<RecentShot> RECENT_CANNON_SHOTS = new ArrayList<>();
    private static final List<IntroAssembleFx> INTRO_FX = new ArrayList<>();
    private static final List<WorldBurstFx> BURST_FX = new ArrayList<>();
    private static final Map<Integer, FirstPersonMouth> FP_MOUTHS = new ConcurrentHashMap<>();
    private static final Map<Integer, ThirdPersonMouth> TP_MOUTHS = new ConcurrentHashMap<>();

    private static long clientAge = 0L;

    static {
        ShriekPhase3Visuals.bindClientSinksEx(
                ShriekPhase3FX::handleAmalgamIntro,
                ShriekPhase3FX::handleAmalgamAction,
                ShriekPhase3FX::handleBannerCompat,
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

    /** 实时记录第一人称武器裂颚紫黑喉口相对屏幕中心的光线偏移比（由 ShriekmawItemRenderer 上报）。 */
    public static void recordFirstPersonMouth(int entityId, float tanX, float tanY) {
        if (Math.abs(tanX) < 2.2F && Math.abs(tanY) < 2.2F) {
            FP_MOUTHS.put(entityId, new FirstPersonMouth(tanX, tanY, clientAge));
        }
    }

    /** 实时记录第三人称武器裂颚喉口与吐出方向的世界渲染空间坐标（由 ShriekmawItemRenderer 上报）。 */
    public static void recordThirdPersonMouth(int entityId,
                                              float x0, float y0, float z0,
                                              float x1, float y1, float z1) {
        TP_MOUTHS.put(entityId, new ThirdPersonMouth(x0, y0, z0, x1, y1, z1, clientAge));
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

    public static boolean isAmalgamDeathTranslucent(int entityId) {
        AmalgamActionState st = AMALGAM_ACTIONS.get(entityId);
        if (st == null || st.actionType != ShriekPhase3Visuals.ACTION_AMALGAM_DEATH || st.duration <= 0) {
            return false;
        }
        float p = (st.age + Minecraft.getInstance().getFrameTime()) / st.duration;
        return p >= 0.65F;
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

    private static void handleBannerCompat(int entityId, float hpRatio, float shieldRatio,
                                           boolean showIntroBanner, int ttlTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        if (!mc.isSameThread()) {
            mc.execute(() -> handleBannerCompat(entityId, hpRatio, shieldRatio, showIntroBanner, ttlTicks));
            return;
        }
        ShriekBossBannerHud.updateBanner(entityId, hpRatio, shieldRatio, showIntroBanner, ttlTicks);
    }

    private static void handleBannerEx(int entityId, float hpRatio, float shieldRatio,
                                       int lineage, boolean coreExposed, boolean coreCharging,
                                       boolean showIntroBanner, int ttlTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        if (!mc.isSameThread()) {
            mc.execute(() -> handleBannerEx(entityId, hpRatio, shieldRatio,
                    lineage, coreExposed, coreCharging, showIntroBanner, ttlTicks));
            return;
        }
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
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        if (!mc.isSameThread()) {
            mc.execute(() -> handleAmalgamIntro(entityId, ex, ey, ez, durationTicks,
                    s1x, s1y, s1z, hasS1, s2x, s2y, s2z, hasS2, s3x, s3y, s3z, hasS3));
            return;
        }
        int dur = Mth.clamp(durationTicks <= 0 ? 60 : durationTicks, 24, 120);
        AMALGAM_ACTIONS.put(entityId, new AmalgamActionState(ShriekPhase3Visuals.ACTION_AMALGAM_INTRO_ASSEMBLE, dur));
        ShriekBossBannerHud.notifyIntroAssemble(entityId, dur);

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
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        if (!mc.isSameThread()) {
            mc.execute(() -> handleAmalgamAction(entityId, actionType, durationTicks));
            return;
        }
        if (actionType <= ShriekPhase3Visuals.ACTION_AMALGAM_NONE || durationTicks <= 0) {
            AMALGAM_ACTIONS.remove(entityId);
            return;
        }
        int dur = Mth.clamp(durationTicks, 6, 200);
        if (actionType == ShriekPhase3Visuals.ACTION_AMALGAM_CLAW_GRAB) {
            dur = Math.max(26, dur);
        }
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
            synchronized (BURST_FX) {
                BURST_FX.removeIf(b -> b.ownerEntityId == entityId
                        && (b.kind == WorldBurstFx.KIND_AMALGAM_CORE_CHARGE
                        || b.kind == WorldBurstFx.KIND_AMALGAM_CORE_BURST));
            }
            int chargeDur = Math.max(8, Math.round(dur * 0.65F));
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_CORE_CHARGE,
                    ent.getX(), ent.getY() + 1.45D, ent.getZ(),
                    look.x, look.y, look.z, false, chargeDur, 0, entityId, 1));
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_CORE_BURST,
                    ent.getX(), ent.getY() + 1.35D, ent.getZ(),
                    0.0D, 1.0D, 0.0D, true, 16, chargeDur, entityId, 1));
        } else if (actionType == ShriekPhase3Visuals.ACTION_AMALGAM_VOID_SCREAM) {
            Vec3 worldUp = Math.abs(look.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 right = look.cross(worldUp).normalize();
            Vec3 mouth = ent.position().add(0.0D, 1.95D, 0.0D).add(right.scale(0.55D)).add(look.scale(0.35D));
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_VOID_SCREAM,
                    mouth.x, mouth.y, mouth.z,
                    look.x, look.y, look.z, false, 18, 4, entityId, 1));
        } else if (actionType == ShriekPhase3Visuals.ACTION_AMALGAM_CORE_STAGGER) {
            // 破核打断后立即撤销预埋延迟核爆、聚能环与激光，防止穿帮空炸/空射
            synchronized (BURST_FX) {
                BURST_FX.removeIf(b -> b.ownerEntityId == entityId
                        && (b.kind == WorldBurstFx.KIND_AMALGAM_CORE_CHARGE
                        || b.kind == WorldBurstFx.KIND_AMALGAM_CORE_BURST
                        || b.kind == WorldBurstFx.KIND_AMALGAM_CORE_LASER));
            }
            ShriekBossBannerHud.notifyCoreStagger(entityId, dur);
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_CORE_BREAK,
                    ent.getX(), ent.getY() + 1.45D, ent.getZ(),
                    0.0D, 1.0D, 0.0D, true, 18, 0, entityId, 1));
        } else if (actionType == ShriekPhase3Visuals.ACTION_AMALGAM_CLAW_GRAB) {
            synchronized (BURST_FX) {
                BURST_FX.removeIf(b -> b.ownerEntityId == entityId
                        && b.kind == WorldBurstFx.KIND_AMALGAM_CLAW_GRAB);
            }
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_CLAW_GRAB,
                    ent.getX(), ent.getY() + 1.45D, ent.getZ(),
                    look.x, look.y, look.z, false, Math.max(26, dur), 0, entityId, 1));
        } else if (actionType == ShriekPhase3Visuals.ACTION_AMALGAM_LANTERN_SUMMON) {
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_LANTERN_SUMMON,
                    ent.getX(), ent.getY() + 0.06D, ent.getZ(),
                    look.x, look.y, look.z, false, Math.max(26, dur), 0, entityId, 1));
            level.playLocalSound(ent.getX(), ent.getY(), ent.getZ(), ModSounds.SHRIEK_AMALGAM_SLAM.get(),
                    SoundSource.HOSTILE, 0.95F, 1.28F, false);
        } else if (actionType == ShriekPhase3Visuals.ACTION_AMALGAM_CORE_LASER) {
            synchronized (BURST_FX) {
                BURST_FX.removeIf(b -> b.ownerEntityId == entityId
                        && (b.kind == WorldBurstFx.KIND_AMALGAM_CORE_CHARGE
                        || b.kind == WorldBurstFx.KIND_AMALGAM_CORE_BURST
                        || b.kind == WorldBurstFx.KIND_AMALGAM_CORE_LASER));
            }
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_CORE_LASER,
                    ent.getX(), ent.getY() + 1.45D, ent.getZ(),
                    look.x, look.y, look.z, true, Math.max(80, dur), 0, entityId, 1));
        } else if (actionType == ShriekPhase3Visuals.ACTION_AMALGAM_PHASE_LOCK) {
            synchronized (BURST_FX) {
                BURST_FX.removeIf(b -> b.ownerEntityId == entityId
                        && b.kind == WorldBurstFx.KIND_AMALGAM_PHASE_SHIELD);
            }
            ShriekBossBannerHud.notifyPhaseLock(entityId, dur);
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_PHASE_SHIELD,
                    ent.getX(), ent.getY() + 0.06D, ent.getZ(),
                    look.x, look.y, look.z, true, Math.max(140, dur), 0, entityId, 1));
            level.playLocalSound(ent.getX(), ent.getY(), ent.getZ(), ModSounds.SHRIEKMAW_SHIELD_OPEN.get(),
                    SoundSource.HOSTILE, 1.15F, 0.72F, false);
        } else if (actionType == ShriekPhase3Visuals.ACTION_AMALGAM_DEATH) {
            synchronized (BURST_FX) {
                BURST_FX.removeIf(b -> b.ownerEntityId == entityId
                        && (b.kind == WorldBurstFx.KIND_AMALGAM_CORE_CHARGE
                        || b.kind == WorldBurstFx.KIND_AMALGAM_CORE_BURST
                        || b.kind == WorldBurstFx.KIND_AMALGAM_CORE_LASER
                        || b.kind == WorldBurstFx.KIND_AMALGAM_PHASE_SHIELD));
            }
            int deathDur = Math.max(55, dur);
            ShriekBossBannerHud.notifyDeathStart(entityId, deathDur);
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_DEATH_COLLAPSE,
                    ent.getX(), ent.getY() + 0.08D, ent.getZ(),
                    0.0D, 1.0D, 0.0D, true, deathDur, 0, entityId, 1));
            level.playLocalSound(ent.getX(), ent.getY() + 1.2D, ent.getZ(), ModSounds.SHRIEK_AMALGAM_DEATH.get(),
                    SoundSource.HOSTILE, 1.2F, 0.88F, false);
        } else if (actionType == ShriekPhase3Visuals.ACTION_AMALGAM_EVADE
                || actionType == ShriekPhase3Visuals.ACTION_AMALGAM_AMBUSH) {
            boolean isAmbush = (actionType == ShriekPhase3Visuals.ACTION_AMALGAM_AMBUSH);
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_EVADE_DASH,
                    ent.getX(), ent.getY() + 1.10D, ent.getZ(),
                    look.x, look.y, look.z, isAmbush, 14, 0, entityId, 1));
        }
    }

    private static void handleAmalgamWorldFx(int entityId, int fxKind,
                                            double x, double y, double z,
                                            double dx, double dy, double dz) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        if (!mc.isSameThread()) {
            mc.execute(() -> handleAmalgamWorldFx(entityId, fxKind, x, y, z, dx, dy, dz));
            return;
        }
        if (fxKind == ShriekPhase3Visuals.AMALGAM_FX_LANTERN_SLAM) {
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_SLAM, x, y + 0.12D, z, 0, 1, 0, false, 18, 0));
        } else if (fxKind == ShriekPhase3Visuals.AMALGAM_FX_CORE_CHARGE) {
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_CORE_CHARGE, x, y + 1.45D, z, dx, dy, dz, false, 20, 0));
        } else if (fxKind == ShriekPhase3Visuals.AMALGAM_FX_CORE_BURST) {
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_CORE_BURST, x, y + 1.35D, z, 0, 1, 0, true, 16, 0));
        } else if (fxKind == ShriekPhase3Visuals.AMALGAM_FX_CORE_BREAK || fxKind == ShriekPhase3Visuals.AMALGAM_FX_RIVET_SNAP) {
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_CORE_BREAK, x, y + 1.45D, z, 0, 1, 0, true, 18, 0));
        } else if (fxKind == ShriekPhase3Visuals.AMALGAM_FX_VOID_SCREAM) {
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_VOID_SCREAM, x, y + 2.0D, z, dx, dy, dz, false, 18, 0));
        } else if (fxKind == ShriekPhase3Visuals.AMALGAM_FX_CLAW_GRAB) {
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_CLAW_GRAB, x, y + 1.45D, z, dx, dy, dz, false, 26, 0, entityId, 1));
        } else if (fxKind == ShriekPhase3Visuals.AMALGAM_FX_LANTERN_SUMMON) {
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_LANTERN_SUMMON, x, y + 0.06D, z, 0, 1, 0, false, 26, 0, entityId, 1));
        } else if (fxKind == ShriekPhase3Visuals.AMALGAM_FX_CORE_LASER) {
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_CORE_LASER, x, y + 1.45D, z, dx, dy, dz, true, 86, 0, entityId, 1));
        } else if (fxKind == ShriekPhase3Visuals.AMALGAM_FX_PHASE_SHIELD) {
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_PHASE_SHIELD, x, y + 0.06D, z, 0, 1, 0, true, 140, 0, entityId, 1));
        } else if (fxKind == ShriekPhase3Visuals.AMALGAM_FX_EVADE_DASH) {
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_EVADE_DASH, x, y + 1.10D, z, dx, dy, dz, false, 14, 0, entityId, 1));
        } else if (fxKind == ShriekPhase3Visuals.AMALGAM_FX_DEATH_COLLAPSE) {
            addBurst(new WorldBurstFx(WorldBurstFx.KIND_AMALGAM_DEATH_COLLAPSE, x, y + 0.08D, z, 0, 1, 0, true, 55, 0, entityId, 1));
        }
    }

    private static void handleWeaponTrigger(int playerEntityId, int weaponState,
                                            double ox, double oy, double oz,
                                            double dx, double dy, double dz,
                                            boolean parryCharged, int durationTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        if (!mc.isSameThread()) {
            mc.execute(() -> handleWeaponTrigger(playerEntityId, weaponState,
                    ox, oy, oz, dx, dy, dz, parryCharged, durationTicks));
            return;
        }
        WeaponAnimState st = WEAPON_ANIMS.computeIfAbsent(playerEntityId, id -> new WeaponAnimState());
        st.parryCharged = parryCharged;

        ClientLevel level = mc.level;
        Vec3 dir = new Vec3(dx, dy, dz);
        if (dir.lengthSqr() < 1.0E-6D) {
            dir = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            dir = dir.normalize();
        }

        if (weaponState == ShriekPhase3Visuals.WEAPON_STATE_WHIP) {
            st.whipCombo = -st.whipCombo;
            int targetId = level != null ? findVisualWhipTarget(level, playerEntityId, new Vec3(ox, oy, oz), dir) : -1;
            int whipDur = targetId >= 0 ? 22 : 14;
            st.whipAge = 0;
            st.whipDuration = whipDur;
            st.whipActive = true;
            st.whipHoldTicks = whipDur;
            st.cannonHoldTicks = 0;
            st.cannon = 0.0F;
            st.prevCannon = 0.0F;
            st.recoil = 0.0F;
            st.prevRecoil = 0.0F;
            st.shieldHoldTicks = 0;
            st.shield = 0.0F;
            st.prevShield = 0.0F;
            st.bashHoldTicks = 0;
            st.bash = 0.0F;
            st.prevBash = 0.0F;
            if (level != null) {
                if (playerEntityId >= 0) {
                    synchronized (BURST_FX) {
                        BURST_FX.removeIf(b -> b.kind == WorldBurstFx.KIND_WHIP_SLASH && b.ownerEntityId == playerEntityId);
                    }
                }
                addBurst(new WorldBurstFx(WorldBurstFx.KIND_WHIP_SLASH, ox, oy, oz, dir.x, dir.y, dir.z,
                        parryCharged, whipDur, 0, playerEntityId, st.whipCombo, targetId));
                level.playLocalSound(ox, oy, oz, ModSounds.SHRIEKMAW_WHIP.get(),
                        SoundSource.PLAYERS, 0.95F, 0.94F + level.random.nextFloat() * 0.12F, false);
            }
        } else if (weaponState == ShriekPhase3Visuals.WEAPON_STATE_CANNON) {
            if (playerEntityId >= 0) {
                synchronized (BURST_FX) {
                    BURST_FX.removeIf(b -> b.kind == WorldBurstFx.KIND_WHIP_SLASH && b.ownerEntityId == playerEntityId);
                }
            }
            st.cannonHoldTicks = Math.max(st.cannonHoldTicks, Mth.clamp(Math.min(durationTicks, 12), 8, 14));
            st.recoil = 1.0F;
            st.whipActive = false;
            st.whipHoldTicks = 0;
            st.whip = 0.0F;
            st.prevWhip = 0.0F;
            st.shieldHoldTicks = 0;
            st.shield = 0.0F;
            st.prevShield = 0.0F;
            st.bashHoldTicks = 0;
            st.bash = 0.0F;
            st.prevBash = 0.0F;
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
            if (playerEntityId >= 0) {
                synchronized (BURST_FX) {
                    BURST_FX.removeIf(b -> b.kind == WorldBurstFx.KIND_WHIP_SLASH && b.ownerEntityId == playerEntityId);
                }
            }
            int bashDur = Mth.clamp(durationTicks, 8, 24);
            int bashFxDur = Math.max(16, bashDur);
            st.bashHoldTicks = Math.max(st.bashHoldTicks, bashDur);
            st.shieldHoldTicks = Math.max(st.shieldHoldTicks, st.bashHoldTicks + 4);
            st.whipActive = false;
            st.whipHoldTicks = 0;
            st.whip = 0.0F;
            st.prevWhip = 0.0F;
            st.cannonHoldTicks = 0;
            st.cannon = 0.0F;
            st.prevCannon = 0.0F;
            st.recoil = 0.0F;
            st.prevRecoil = 0.0F;
            if (level != null) {
                addBurst(new WorldBurstFx(WorldBurstFx.KIND_SHIELD_BASH, ox, oy, oz, dir.x, dir.y, dir.z,
                        parryCharged, bashFxDur, 0, playerEntityId, 1));
                level.playLocalSound(ox, oy, oz, ModSounds.SHRIEKMAW_SHIELD_BASH.get(),
                        SoundSource.PLAYERS, 1.08F, 0.98F, false);
            }
        } else if (weaponState == ShriekPhase3Visuals.WEAPON_STATE_SHIELD) {
            if (playerEntityId >= 0) {
                synchronized (BURST_FX) {
                    BURST_FX.removeIf(b -> b.kind == WorldBurstFx.KIND_WHIP_SLASH && b.ownerEntityId == playerEntityId);
                }
            }
            st.shieldHoldTicks = Math.max(st.shieldHoldTicks, Mth.clamp(durationTicks, 4, 40));
            st.whipActive = false;
            st.whipHoldTicks = 0;
            st.whip = 0.0F;
            st.prevWhip = 0.0F;
            st.cannonHoldTicks = 0;
            st.cannon = 0.0F;
            st.prevCannon = 0.0F;
            st.recoil = 0.0F;
            st.prevRecoil = 0.0F;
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

    private static boolean isHoldingShriekmaw(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        ItemStack main = living.getMainHandItem();
        if (!main.isEmpty() && main.getItem().getClass().getSimpleName().contains("Shriekmaw")) {
            return true;
        }
        ItemStack off = living.getOffhandItem();
        return !off.isEmpty() && off.getItem().getClass().getSimpleName().contains("Shriekmaw");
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
                int keepLimit = st.actionType == ShriekPhase3Visuals.ACTION_AMALGAM_DEATH
                        ? st.duration + 40
                        : st.duration;
                if (++st.age >= keepLimit) {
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
                    st.whipActive = false;
                    st.whipHoldTicks = 0;
                    st.whip = 0.0F;
                    st.prevWhip = 0.0F;
                    st.cannonHoldTicks = 0;
                    st.cannon = 0.0F;
                    st.prevCannon = 0.0F;
                    st.recoil = 0.0F;
                    st.prevRecoil = 0.0F;
                } else {
                    WeaponAnimState st = WEAPON_ANIMS.get(p.getId());
                    if (st != null) {
                        st.wasUsingShield = false;
                        // 热切武器后立刻清零鞭击残留动画状态
                        if (!isHoldingShriekmaw(p)) {
                            st.whipActive = false;
                            st.whipHoldTicks = 0;
                            st.whip = 0.0F;
                            st.prevWhip = 0.0F;
                        }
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
                if (fx.kind == WorldBurstFx.KIND_WHIP_SLASH && fx.ownerEntityId >= 0 && level != null) {
                    Entity owner = level.getEntity(fx.ownerEntityId);
                    if (owner == null || !isHoldingShriekmaw(owner)) {
                        it.remove();
                        continue;
                    }
                }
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
        FP_MOUTHS.clear();
        TP_MOUTHS.clear();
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
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        Quaternionf camRot = camera.rotation();
        Matrix4f invLevelBase = new Matrix4f(poseStack.last().pose()).invert();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);

        for (IntroAssembleFx fx : introSnap) {
            renderIntroAssembleFx(fx, pt, poseStack, buffers, camRot);
        }
        for (WorldBurstFx fx : burstSnap) {
            if (fx.delayTicks <= 0) {
                renderWorldBurstFx(level, fx, pt, poseStack, buffers, camera, invLevelBase);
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

        // 0.72~1.00：砸地重震冲击波环（暗紫底雾 + 青粉电弧 + 炽白核心 + 贴地旋纹）
        if (p >= 0.70F) {
            float rp = Mth.clamp((p - 0.70F) / 0.30F, 0.0F, 1.0F);
            float ease = 1.0F - (1.0F - rp) * (1.0F - rp);
            float alpha = 1.0F - rp * rp;

            poseStack.pushPose();
            poseStack.translate(fx.ex, fx.ey + 0.09D, fx.ez);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees((fx.age + pt) * 7.5F));
            VertexConsumer texVc = buffers.getBuffer(Phase3RenderType.lightning(RIFT_CORE_TEX));
            emitBillboardQuad(texVc, poseStack.last().pose(), poseStack.last().normal(),
                    0.85F + ease * 2.15F, 0.52F, 0.90F, 1.0F, alpha * 0.68F);
            poseStack.popPose();

            poseStack.pushPose();
            poseStack.translate(fx.ex, fx.ey + 0.14D, fx.ez);
            VertexConsumer smokeVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_SOLID_BLADE);
            emitRing(smokeVc, poseStack.last().pose(), 0.62F + ease * 4.55F, 0.48F, 0.18F, 0.08F, 0.30F, alpha * 0.52F);
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            emitRing(pureVc, poseStack.last().pose(), 0.55F + ease * 4.20F, 0.28F, 0.32F, 0.94F, 1.0F, alpha * 0.90F);
            emitRing(pureVc, poseStack.last().pose(), 0.35F + ease * 2.80F, 0.22F, 0.78F, 0.42F, 1.0F, alpha * 0.82F);
            emitRing(pureVc, poseStack.last().pose(), 0.24F + ease * 2.10F, 0.11F, 0.88F, 0.98F, 1.0F, alpha * 0.86F);
            poseStack.popPose();
        }
    }

    private static void renderWorldBurstFx(ClientLevel level, WorldBurstFx fx, float pt,
                                           PoseStack poseStack, MultiBufferSource.BufferSource buffers,
                                           Camera camera, Matrix4f invLevelBase) {
        float p = Mth.clamp((fx.age + pt) / Math.max(1, fx.maxAge), 0.0F, 1.0F);
        float alpha = 1.0F - p * p;

        if (fx.kind == WorldBurstFx.KIND_WHIP_SLASH) {
            // V15 实时矩阵捕获武器紫黑喉口 + 三次贝塞尔直吐软鞭 + 防贴脸裁剪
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
            if (owner != null && !isHoldingShriekmaw(owner)) {
                return;
            }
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

            float swingSin = 0.0F;
            if (owner instanceof LivingEntity living) {
                float sw = living.getAttackAnim(pt);
                swingSin = Mth.sin(Mth.sqrt(sw) * (float) Math.PI);
            }

            Vec3 camPos = camera.getPosition();
            Vector3f lookF = camera.getLookVector();
            Vector3f upF = camera.getUpVector();
            Vec3 camFwd = new Vec3(lookF.x(), lookF.y(), lookF.z()).normalize();
            Vec3 camUp = new Vec3(upF.x(), upF.y(), upF.z()).normalize();
            Vec3 camRight = camFwd.cross(camUp).normalize();

            boolean firstPersonSelf = (owner != null && owner == mcWhip.player
                    && mcWhip.options.getCameraType().isFirstPerson());
            Vec3 exitDir = handFwd;
            Vec3 origin = null;

            if (owner != null && !firstPersonSelf) {
                ThirdPersonMouth tp = TP_MOUTHS.get(owner.getId());
                if (tp != null && clientAge - tp.tick() <= 5L) {
                    Vector4f w0 = new Vector4f(tp.x0(), tp.y0(), tp.z0(), 1.0F);
                    Vector4f w1 = new Vector4f(tp.x1(), tp.y1(), tp.z1(), 1.0F);
                    invLevelBase.transform(w0);
                    invLevelBase.transform(w1);
                    Vec3 cand = camPos.add(w0.x(), w0.y(), w0.z());
                    if (cand.distanceToSqr(owner.getEyePosition(pt)) < 9.0D) {
                        origin = cand;
                        Vec3 candOut = camPos.add(w1.x(), w1.y(), w1.z()).subtract(cand);
                        if (candOut.lengthSqr() > 1.0E-5D) {
                            exitDir = candOut.normalize();
                        }
                    }
                }
                if (origin == null) {
                    double armSide = (owner instanceof Player pl && pl.getMainArm() == HumanoidArm.LEFT) ? -1.0D : 1.0D;
                    Vec3 bodyRight = handRight;
                    if (owner instanceof LivingEntity living) {
                        float bodyYawRad = Mth.rotLerp(pt, living.yBodyRotO, living.yBodyRot) * Mth.DEG_TO_RAD;
                        Vec3 bodyFwd = new Vec3(-Mth.sin(bodyYawRad), 0.0D, Mth.cos(bodyYawRad));
                        bodyRight = bodyFwd.cross(new Vec3(0.0D, 1.0D, 0.0D)).normalize();
                    }
                    double armLift = p < 0.20F ? (0.14D * (p / 0.20F))
                            : (p < 0.48F ? Mth.lerp((p - 0.20F) / 0.28F, 0.14D, -0.04D)
                            : Mth.lerp((p - 0.48F) / 0.52F, -0.04D, -0.22D));
                    origin = owner.getPosition(pt)
                            .add(0.0D, owner.getEyeHeight() - 0.24D, 0.0D)
                            .add(bodyRight.scale(0.35D * armSide))
                            .add(handFwd.scale(1.06D))
                            .add(handUp.scale(armLift));
                }
            } else {
                FirstPersonMouth fp = (owner != null && firstPersonSelf) ? FP_MOUTHS.get(owner.getId()) : null;
                if (fp != null && clientAge - fp.tick() <= 5L) {
                    double worldFov = Mth.clamp(mcWhip.options.fov().get(), 30, 110);
                    double fovScale = Math.tan(Math.toRadians(worldFov * 0.5D)) / Math.tan(Math.toRadians(35.0D));
                    double depth = 0.65D;
                    origin = camPos
                            .add(camFwd.scale(depth))
                            .add(camRight.scale(depth * fp.tanX() * fovScale))
                            .add(camUp.scale(depth * fp.tanY() * fovScale));
                    exitDir = camFwd;
                } else {
                    origin = eyeBase
                            .add(handFwd.scale(0.62D))
                            .add(handRight.scale(0.44D - 0.03D * swingSin))
                            .add(handUp.scale(-0.32D - 0.03D * swingSin));
                }
            }

            // V19.5b 视觉锁敌终点与 6.0 格碰撞箱边缘严格 1:1 统一（未锁定空挥止于眼正前方 5.45+0.55=6.00 格）
            Vec3 targetPos = eyeBase.add(forward.scale(5.45D));
            boolean latched = fx.targetEntityId >= 0 && fx.maxAge >= 20;
            if (fx.targetEntityId >= 0) {
                Entity tEnt = level.getEntity(fx.targetEntityId);
                if (tEnt != null && tEnt.isAlive()) {
                    Vec3 aimPt = tEnt.getPosition(pt).add(0.0D, tEnt.getBbHeight() * 0.55D, 0.0D);
                    double surfaceDist = Math.max(0.0D, aimPt.subtract(eyeBase).length() - tEnt.getBbWidth() * 0.55D);
                    if (surfaceDist <= 6.05D) {
                        targetPos = aimPt;
                    } else {
                        latched = false;
                    }
                } else {
                    latched = false;
                }
            }

            // 三次贝塞尔直吐软鞭曲线（前段沿裂颚口直吐，咬住期间高频绷颤啮噬，结束后弹性卷回）
            float ext = computeTendonExtension(p, latched);
            float whipCrack;
            if (latched && p >= 0.18F && p <= 0.82F) {
                whipCrack = (float) Math.sin((fx.age + pt) * 1.9D) * 0.085F;
            } else if (p < 0.28F) {
                float u = p / 0.28F;
                whipCrack = Mth.sin(u * (float) Math.PI) * 1.15F;
            } else if (p < 0.52F) {
                float u = (p - 0.28F) / 0.24F;
                whipCrack = -0.22F * Mth.sin(u * (float) Math.PI * 1.5F) * (1.0F - 0.5F * u);
            } else {
                float u = (p - 0.52F) / 0.48F;
                whipCrack = -0.42F * Mth.sin(u * (float) Math.PI);
            }

            Vec3 p0 = origin;
            Vec3 p3 = origin.lerp(targetPos, ext);
            if (latched && p >= 0.18F && p <= 0.82F) {
                double jitter = Math.sin((fx.age + pt) * 1.9D) * 0.045D;
                p3 = p3.add(right.scale(jitter * dirSign)).add(up.scale(Math.cos((fx.age + pt) * 2.4D) * 0.032D));
            }
            double distNow = Math.max(0.25D, p3.subtract(p0).length());
            Vec3 toTarget = p3.subtract(p0).normalize();
            Vec3 launchDir = exitDir.scale(0.68D).add(toTarget.scale(0.32D)).normalize();
            Vec3 c1 = p0.add(launchDir.scale(Math.min(0.88D, distNow * 0.30D)));
            Vec3 c2 = p0.lerp(p3, 0.64D)
                    .add(right.scale(dirSign * distNow * 0.28D * whipCrack))
                    .add(up.scale(distNow * (p < 0.30F ? 0.12D * Math.max(0.0F, whipCrack) : (-0.09D - 0.10D * Math.abs(whipCrack)))));

            int segs = 24;
            Vec3[] pts = new Vec3[segs + 1];
            for (int i = 0; i <= segs; i++) {
                float t = i / (float) segs;
                pts[i] = sampleCubicTendonCurve(p0, c1, c2, p3, right, up, t, p, dirSign);
            }

            float fade = Mth.clamp(Mth.sin(Mth.clamp(p, 0.0F, 1.0F) * (float) Math.PI) * 1.45F, 0.0F, 1.0F);
            int worldLight = LevelRenderer.getLightColor(level, BlockPos.containing(origin));

            // 层 1：全长连贯的暗黑十字筋腱索（全部走 PURE_COLOR_SOLID_BLADE 标准 Alpha；前视 F5 防贴脸安全裁剪）
            double minStripSq = firstPersonSelf ? 0.12D : 0.72D;
            double minBoneSq = firstPersonSelf ? 0.15D : 0.72D;
            double fadeBoneSq = firstPersonSelf ? 0.25D : 1.96D;
            double minFrontDot = firstPersonSelf ? 0.04D : 0.35D;
            if (fade > 0.06F) {
                VertexConsumer smokeVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_SOLID_BLADE);
                poseStack.pushPose();
                Matrix4f mat = poseStack.last().pose();

                int outR = fx.charged ? 68 : 34;
                int outG = fx.charged ? 20 : 14;
                int outB = fx.charged ? 98 : 54;
                int outA = toByte(fade * 0.94F);
                int inR = fx.charged ? 186 : 48;
                int inG = fx.charged ? 108 : 162;
                int inB = fx.charged ? 236 : 186;
                int inA = toByte(fade * 0.90F);

                for (int i = 0; i < segs; i++) {
                    Vec3 a = pts[i];
                    Vec3 b = pts[i + 1];
                    if (a.distanceToSqr(camPos) < minStripSq || b.distanceToSqr(camPos) < minStripSq
                            || (!firstPersonSelf && (a.subtract(camPos).dot(camFwd) <= 0.25D
                            || b.subtract(camPos).dot(camFwd) <= 0.25D))) {
                        continue;
                    }
                    float t0 = i / (float) segs;
                    float t1 = (i + 1) / (float) segs;
                    Vec3 tan = b.subtract(a);
                    if (tan.lengthSqr() < 1.0E-6D) tan = forward;
                    else tan = tan.normalize();
                    Vec3 s1 = tan.cross(up);
                    if (s1.lengthSqr() < 1.0E-6D) s1 = right;
                    else s1 = s1.normalize();
                    Vec3 s2 = s1.cross(tan).normalize();

                    float rRamp0 = t0 < 0.10F ? Mth.clamp(t0 / 0.10F, 0.45F, 1.0F) : 1.0F;
                    float rRamp1 = t1 < 0.10F ? Mth.clamp(t1 / 0.10F, 0.45F, 1.0F) : 1.0F;
                    float wOut0 = Mth.lerp(t0, 0.044F, 0.024F) * rRamp0 * fade;
                    float wOut1 = Mth.lerp(t1, 0.044F, 0.024F) * rRamp1 * fade;
                    float wIn0 = Mth.lerp(t0, 0.020F, 0.011F) * rRamp0 * fade;
                    float wIn1 = Mth.lerp(t1, 0.020F, 0.011F) * rRamp1 * fade;

                    emitCrossStrip(smokeVc, mat, a, b, s1, s2, wOut0, wOut1, outR, outG, outB, outA);
                    emitCrossStrip(smokeVc, mat, a, b, s1, s2, wIn0, wIn1, inR, inG, inB, inA);
                }
                poseStack.popPose();

                // 层 2：18 节平滑线性插值脊椎骨节链 + 末梢裂颚双牙骨钩（含前视 F5 防贴脸裁剪与近镜渐缩）
                VertexConsumer texVc = buffers.getBuffer(RenderType.entityCutoutNoCull(SHRIEKMAW_3D_TEX));
                emitTendonBoneChain(texVc, poseStack, pts, forward, camPos, camFwd,
                        minBoneSq, fadeBoneSq, minFrontDot, dirSign, fade, worldLight, false);

                VertexConsumer glowVc = buffers.getBuffer(RenderType.eyes(SHRIEKMAW_3D_GLOW_TEX));
                emitTendonBoneChain(glowVc, poseStack, pts, forward, camPos, camFwd,
                        minBoneSq, fadeBoneSq, minFrontDot, dirSign, fade * 1.01F, FULL_LIGHT, true);
            }

            // 层 3：命中瞬间 2.4 格范围扫伤横向裂弧 + 咬住期间 3 次持续啮噬咬痕星芒（贴脸安全裁剪）
            float sweepStart = latched ? 0.16F : 0.24F;
            float sweepEnd = latched ? 0.46F : 0.62F;
            if (p > sweepStart && p < sweepEnd) {
                float slashT = (p - sweepStart) / (sweepEnd - sweepStart);
                float slashAlpha = Mth.sin(slashT * (float) Math.PI) * 0.90F;
                Vec3 tipHit = pts[segs];
                boolean tipSafe = tipHit.distanceToSqr(camPos) >= minBoneSq
                        && (firstPersonSelf || tipHit.subtract(camPos).dot(camFwd) > minFrontDot);

                if (tipSafe) {
                    poseStack.pushPose();
                    poseStack.translate(tipHit.x, tipHit.y, tipHit.z);
                    float yaw = (float) Math.atan2(forward.x, forward.z);
                    poseStack.mulPose(Axis.YP.rotation(yaw));
                    poseStack.mulPose(Axis.XP.rotationDegrees(64.0F));
                    poseStack.mulPose(Axis.ZP.rotationDegrees((float) (dirSign * (-28.0D + slashT * 56.0D))));
                    float half = latched ? (1.45F + slashT * 0.95F) : (0.72F + slashT * 0.28F);
                    VertexConsumer arcVc = buffers.getBuffer(RenderType.entityTranslucent(WHIP_SLASH_TEX));
                    emitBillboardQuad(arcVc, poseStack.last().pose(), poseStack.last().normal(), half,
                            fx.charged ? 0.84F : 0.44F, fx.charged ? 0.54F : 0.72F, fx.charged ? 0.96F : 0.86F,
                            latched ? slashAlpha : slashAlpha * 0.62F);
                    poseStack.popPose();

                    if (latched) {
                        // 仅在真实命中目标时展开 2.4 格范围扫伤外沿细弧环，空挥绝不套大圈误导
                        poseStack.pushPose();
                        poseStack.translate(tipHit.x, tipHit.y, tipHit.z);
                        VertexConsumer ringVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
                        emitRing(ringVc, poseStack.last().pose(), 0.65F + slashT * 1.75F, 0.12F,
                                fx.charged ? 0.82F : 0.44F, fx.charged ? 0.52F : 0.86F, 1.0F, slashAlpha * 0.72F);
                        poseStack.popPose();
                    }
                }

                VertexConsumer sparkVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_SOLID_BLADE);
                int sa = toByte(slashAlpha * 0.92F);
                for (int k = 0; k < 6; k++) {
                    float az = k * 1.0471976F + (float) dirSign * 0.45F;
                    float spread = 0.30F + slashT * 1.55F;
                    Vec3 sp = tipHit
                            .add(right.scale(Math.cos(az) * spread))
                            .add(up.scale(Math.sin(az) * spread * 0.70D - slashT * 0.28D));
                    if (sp.distanceToSqr(camPos) < minStripSq) {
                        continue;
                    }
                    float boxH = 0.048F * (1.0F - slashT * 0.55F);
                    poseStack.pushPose();
                    poseStack.translate(sp.x, sp.y, sp.z);
                    poseStack.mulPose(Axis.XP.rotationDegrees((fx.age + pt) * (24.0F + k * 5.0F)));
                    poseStack.mulPose(Axis.ZP.rotationDegrees((fx.age + pt) * 18.0F));
                    emitSolidColorBox(sparkVc, poseStack.last().pose(), boxH, boxH, boxH * 1.35F,
                            fx.charged ? 216 : 72, fx.charged ? 156 : 198, fx.charged ? 244 : 224, sa);
                    poseStack.popPose();
                }
            }

            // 咬住滞留期（0.20..0.80）：3 个啮噬节拍中心（0.24 / 0.48 / 0.72）在目标处炸出交叉咬痕星芒 + 小骨星
            if (latched && p >= 0.20F && p <= 0.80F) {
                Vec3 tipHit = pts[segs];
                boolean tipSafe = tipHit.distanceToSqr(camPos) >= minBoneSq
                        && (firstPersonSelf || tipHit.subtract(camPos).dot(camFwd) > minFrontDot);
                float[] biteBeats = {0.24F, 0.48F, 0.72F};
                for (int bIdx = 0; bIdx < biteBeats.length; bIdx++) {
                    float dBeat = Math.abs(p - biteBeats[bIdx]);
                    if (dBeat > 0.09F) {
                        continue;
                    }
                    float bt = 1.0F - dBeat / 0.09F;
                    if (tipSafe) {
                        VertexConsumer biteVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
                        Matrix4f bMat = poseStack.last().pose();
                        Vec3 slash1A = tipHit.add(right.scale(-0.34D)).add(up.scale(0.30D));
                        Vec3 slash1B = tipHit.add(right.scale(0.34D)).add(up.scale(-0.30D));
                        Vec3 slash2A = tipHit.add(right.scale(-0.34D)).add(up.scale(-0.30D));
                        Vec3 slash2B = tipHit.add(right.scale(0.34D)).add(up.scale(0.30D));
                        int ba = toByte(bt * 0.90F);
                        emitCrossStrip(biteVc, bMat, slash1A, slash1B, up, forward, 0.024F, 0.024F, 128, 246, 255, ba);
                        emitCrossStrip(biteVc, bMat, slash2A, slash2B, up, forward, 0.024F, 0.024F, 212, 134, 255, ba);

                        VertexConsumer sparkVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_SOLID_BLADE);
                        for (int k = 0; k < 4; k++) {
                            double ang = k * 1.5707963D + bIdx * 0.65D;
                            double rOut = 0.16D + (1.0F - bt) * 0.42D;
                            Vec3 sp = tipHit.add(right.scale(Math.cos(ang) * rOut)).add(up.scale(Math.sin(ang) * rOut));
                            if (sp.distanceToSqr(camPos) < minStripSq) {
                                continue;
                            }
                            poseStack.pushPose();
                            poseStack.translate(sp.x, sp.y, sp.z);
                            emitSolidColorBox(sparkVc, poseStack.last().pose(), 0.036F * bt, 0.036F * bt, 0.036F * bt,
                                    218, 246, 255, ba);
                            poseStack.popPose();
                        }
                    }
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
            for (int k = 0; k < 4; k++) {
                float rp = Mth.clamp(p * 1.24F - k * 0.11F, 0.0F, 1.0F);
                if (rp <= 0.01F) {
                    continue;
                }
                double dist = 0.75D + rp * 8.6D;
                poseStack.pushPose();
                poseStack.translate(fx.x + forward.x * dist, fx.y + forward.y * dist, fx.z + forward.z * dist);
                poseStack.mulPose(align);
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                boolean cyanRing = (k & 1) == 1;
                float r = cyanRing ? 0.45F : 0.86F;
                float g = cyanRing ? 0.96F : 0.40F;
                emitRing(pureVc, poseStack.last().pose(),
                        0.30F + rp * (1.12F + k * 0.22F),
                        0.15F, r, g, 1.0F, (1.0F - rp * rp) * 0.94F);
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
            // V14 《我的世界：地下城 2》铜巨兽风「抛物面冲压破风穹罩 + 螺旋破风亮脊 + 飞溅方块火花 + 防穿模高亮震波环」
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
            double groundY = (owner != null ? owner.getPosition(pt).y : (by - 1.00D)) + 0.18D;

            Minecraft mcBash = Minecraft.getInstance();
            boolean firstPersonSelf = (owner != null && owner == mcBash.player
                    && mcBash.options.getCameraType().isFirstPerson());
            VertexConsumer smokeVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_SOLID_BLADE);
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            float ease = 1.0F - (1.0F - p) * (1.0F - p);
            float domeFade = Mth.clamp(Mth.sin(Mth.clamp(p, 0.0F, 1.0F) * (float) Math.PI) * 1.35F, 0.0F, 1.0F);

            // 1. 完整轻透「铜巨兽抛物面冲压破风穹罩」（标准 Alpha 零泛白，不挖中心黑孔，整体前推防遮视野）
            if (domeFade > 0.04F) {
                double domeFwd = firstPersonSelf ? (1.65D + ease * 1.15D) : (0.55D + ease * 0.45D);
                poseStack.pushPose();
                poseStack.translate(bx + forward.x * domeFwd, by + forward.y * domeFwd, bz + forward.z * domeFwd);
                poseStack.mulPose(align);
                Matrix4f domeMat = poseStack.last().pose();

                float noseZ = firstPersonSelf ? 0.78F : 1.25F;
                float domeLen = firstPersonSelf ? 0.96F : 1.48F;
                float maxRad = (firstPersonSelf ? 1.18F : 1.32F) + ease * 0.42F;
                int rings = 6;
                int radSegs = 16;
                float timePhase = (fx.age + pt) * 0.75F;
                float alphaBase = firstPersonSelf ? 0.24F : 0.46F;

                for (int r = 0; r < rings; r++) {
                    float u0 = r / (float) rings;
                    float u1 = (r + 1) / (float) rings;
                    float z0 = noseZ - domeLen * u0 * u0;
                    float z1 = noseZ - domeLen * u1 * u1;
                    int ia0 = toByte((1.0F - u0 * u0) * alphaBase * domeFade);
                    int ia1 = toByte((1.0F - u1 * u1) * alphaBase * domeFade);

                    int cr0 = fx.charged ? Math.round(Mth.lerp(u0, 220.0F, 54.0F)) : Math.round(Mth.lerp(u0, 86.0F, 14.0F));
                    int cg0 = fx.charged ? Math.round(Mth.lerp(u0, 158.0F, 22.0F)) : Math.round(Mth.lerp(u0, 214.0F, 48.0F));
                    int cb0 = fx.charged ? Math.round(Mth.lerp(u0, 96.0F, 86.0F)) : Math.round(Mth.lerp(u0, 232.0F, 76.0F));
                    int cr1 = fx.charged ? Math.round(Mth.lerp(u1, 220.0F, 54.0F)) : Math.round(Mth.lerp(u1, 86.0F, 14.0F));
                    int cg1 = fx.charged ? Math.round(Mth.lerp(u1, 158.0F, 22.0F)) : Math.round(Mth.lerp(u1, 214.0F, 48.0F));
                    int cb1 = fx.charged ? Math.round(Mth.lerp(u1, 96.0F, 86.0F)) : Math.round(Mth.lerp(u1, 232.0F, 76.0F));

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

                        smokeVc.vertex(domeMat, x00, y00, z0).color(cr0, cg0, cb0, ia0).endVertex();
                        smokeVc.vertex(domeMat, x01, y01, z0).color(cr0, cg0, cb0, ia0).endVertex();
                        smokeVc.vertex(domeMat, x11, y11, z1).color(cr1, cg1, cb1, ia1).endVertex();
                        smokeVc.vertex(domeMat, x10, y10, z1).color(cr1, cg1, cb1, ia1).endVertex();
                    }
                }

                // 2a. 2 道沿穹罩曲面的纬线音障环（勾勒 3D 碗状立体纵深，克制不泛白）
                float[] ringUs = {0.42F, 0.80F};
                for (float ru : ringUs) {
                    float rz = noseZ - domeLen * ru * ru + 0.02F;
                    float rRad = 0.14F + maxRad * Mth.sqrt(ru);
                    float rFade = Mth.sin(ru * (float) Math.PI) * domeFade;
                    poseStack.pushPose();
                    poseStack.translate(0.0F, 0.0F, rz);
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                    emitRing(smokeVc, poseStack.last().pose(), rRad, 0.08F,
                            fx.charged ? 0.86F : 0.28F, fx.charged ? 0.62F : 0.84F, fx.charged ? 0.38F : 0.92F, rFade * 0.56F);
                    emitRing(pureVc, poseStack.last().pose(), rRad, 0.036F,
                            fx.charged ? 0.95F : 0.44F, fx.charged ? 0.74F : 0.92F, fx.charged ? 0.42F : 0.98F, rFade * 0.48F);
                    poseStack.popPose();
                }

                // 2b. 8 道柔和螺旋顺流风纹 + 外沿翻卷气舌
                int ribs = 8;
                int wrSoft = fx.charged ? 216 : 64;
                int wgSoft = fx.charged ? 152 : 208;
                int wbSoft = fx.charged ? 94 : 226;
                int rrCore = fx.charged ? 242 : 110;
                int rgCore = fx.charged ? 188 : 238;
                int rbCore = fx.charged ? 108 : 250;
                for (int k = 0; k < ribs; k++) {
                    float baseAng = (k / (float) ribs) * ((float) Math.PI * 2.0F);
                    for (int r = 0; r < rings; r++) {
                        float u0 = r / (float) rings;
                        float u1 = (r + 1) / (float) rings;
                        float z0 = noseZ - domeLen * u0 * u0 + 0.025F;
                        float z1 = noseZ - domeLen * u1 * u1 + 0.025F;
                        float ang0 = baseAng + u0 * 0.46F + p * 1.15F;
                        float ang1 = baseAng + u1 * 0.46F + p * 1.15F;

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
                        smokeVc.vertex(domeMat, px0 - tx0, py0 - ty0, z0).color(wrSoft, wgSoft, wbSoft, sa0).endVertex();
                        smokeVc.vertex(domeMat, px0 + tx0, py0 + ty0, z0).color(wrSoft, wgSoft, wbSoft, sa0).endVertex();
                        smokeVc.vertex(domeMat, px1 + tx1, py1 + ty1, z1).color(wrSoft, wgSoft, wbSoft, sa1).endVertex();
                        smokeVc.vertex(domeMat, px1 - tx1, py1 - ty1, z1).color(wrSoft, wgSoft, wbSoft, sa1).endVertex();

                        float cw0 = hw0 * 0.50F;
                        float cw1 = hw1 * 0.50F;
                        float ctx0 = -Mth.sin(ang0) * cw0, cty0 = Mth.cos(ang0) * cw0;
                        float ctx1 = -Mth.sin(ang1) * cw1, cty1 = Mth.cos(ang1) * cw1;
                        int ca0 = toByte(Mth.sin(u0 * (float) Math.PI) * 0.42F * domeFade);
                        int ca1 = toByte(Mth.sin(u1 * (float) Math.PI) * 0.42F * domeFade);
                        pureVc.vertex(domeMat, px0 - ctx0, py0 - cty0, z0 + 0.004F).color(rrCore, rgCore, rbCore, ca0).endVertex();
                        pureVc.vertex(domeMat, px0 + ctx0, py0 + cty0, z0 + 0.004F).color(rrCore, rgCore, rbCore, ca0).endVertex();
                        pureVc.vertex(domeMat, px1 + ctx1, py1 + cty1, z1 + 0.004F).color(rrCore, rgCore, rbCore, ca1).endVertex();
                        pureVc.vertex(domeMat, px1 - ctx1, py1 - cty1, z1 + 0.004F).color(rrCore, rgCore, rbCore, ca1).endVertex();
                    }
                }
                poseStack.popPose();
            }

            // 3. 14 枚精致小尺寸标准 Alpha 像素火花（杜绝死白糊脸）+ 10 枚幽青翻滚贴地烟尘 + 8 枚 3D 碎石飞块
            int sparkAlpha = toByte(alpha * 0.90F);
            for (int k = 0; k < 14; k++) {
                float az = k * 0.4487989F + p * 0.95F;
                float rad = 0.85F + (k % 3) * 0.25F + p * 0.42F;
                double fwd = (firstPersonSelf ? 1.55D + (k % 3) * 0.25D : 0.75D) - p * (firstPersonSelf ? 0.55D : 0.85D);
                Vec3 sp = new Vec3(bx, by, bz)
                        .add(forward.scale(fwd))
                        .add(right.scale(Math.cos(az) * rad))
                        .add(up.scale(Math.sin(az) * rad * 0.78D));
                float bs = (0.032F + (k % 3) * 0.010F) * (1.0F - p * 0.42F);
                boolean gold = (k & 1) != 0;
                int sr = fx.charged ? (gold ? 242 : 186) : (gold ? 228 : 96);
                int sg = fx.charged ? (gold ? 194 : 98) : (gold ? 178 : 224);
                int sb = fx.charged ? (gold ? 98 : 240) : (gold ? 92 : 240);
                poseStack.pushPose();
                poseStack.translate(sp.x, sp.y, sp.z);
                poseStack.mulPose(Axis.XP.rotationDegrees((fx.age + pt) * (26.0F + k * 4.0F)));
                poseStack.mulPose(Axis.ZP.rotationDegrees((fx.age + pt) * 20.0F));
                emitSolidColorBox(smokeVc, poseStack.last().pose(), bs, bs, bs, sr, sg, sb, sparkAlpha);
                poseStack.popPose();
            }

            int dustAlpha = toByte(alpha * 0.86F);
            for (int k = 0; k < 10; k++) {
                float side = (k % 2 == 0) ? 1.0F : -1.0F;
                int row = k / 2;
                float fwd = 0.75F + row * 0.28F + p * 0.65F;
                float lat = side * (0.48F + row * 0.14F + p * (0.76F + (k % 3) * 0.20F));
                double rise = 0.08D + p * (0.44D + (k % 3) * 0.16D);
                Vec3 dp = new Vec3(bx, groundY + rise, bz)
                        .add(forward.scale(fwd))
                        .add(right.scale(lat));
                float boxH = (0.17F + (k % 3) * 0.055F) * (1.0F - p * 0.42F);
                boolean even = (k % 2 == 0);
                int dr = fx.charged ? (even ? 106 : 146) : (even ? 42 : 66);
                int dg = fx.charged ? (even ? 54 : 84) : (even ? 108 : 136);
                int db = fx.charged ? (even ? 152 : 192) : (even ? 134 : 162);
                poseStack.pushPose();
                poseStack.translate(dp.x, dp.y, dp.z);
                poseStack.mulPose(Axis.XP.rotationDegrees((fx.age + pt) * (18.0F + k * 3.0F)));
                poseStack.mulPose(Axis.YP.rotationDegrees((fx.age + pt) * (-14.0F + k * 2.5F)));
                emitSolidColorBox(smokeVc, poseStack.last().pose(), boxH, boxH, boxH, dr, dg, db, dustAlpha);
                poseStack.popPose();
            }

            float debrisScale = Mth.clamp((1.0F - p) * 1.25F, 0.0F, 1.0F);
            if (debrisScale > 0.08F) {
                VertexConsumer chipVc = buffers.getBuffer(RenderType.entityCutoutNoCull(SHRIEKMAW_3D_TEX));
                for (int k = 0; k < 8; k++) {
                    float side = (k % 2 == 0 ? 1.0F : -1.0F);
                    float fwd = 0.55F + (k / 2) * 0.36F + p * 0.80F;
                    float lat = side * (0.50F + p * (0.82F + (k % 3) * 0.22F));
                    Vec3 dp = new Vec3(bx, groundY + Math.max(0.02D, 0.85D * p - 1.15D * p * p), bz)
                            .add(forward.scale(fwd))
                            .add(right.scale(lat));
                    poseStack.pushPose();
                    poseStack.translate(dp.x, dp.y, dp.z);
                    poseStack.mulPose(Axis.XP.rotationDegrees((fx.age + pt) * 28.0F + k * 18.0F));
                    poseStack.mulPose(Axis.YP.rotationDegrees((fx.age + pt) * 22.0F));
                    float bs = 0.088F * debrisScale;
                    emitTexturedBox(chipVc, poseStack.last().pose(), poseStack.last().normal(),
                            bs, bs * 0.82F, bs * 1.25F,
                            41.0F / 128.0F, 5.0F / 128.0F, 48.0F / 128.0F, 13.0F / 128.0F, worldLight);
                    poseStack.popPose();
                }
            }

            // 4. 冲刺收尾「前移双层高亮贴地冲击震波环」（第一/第三人称皆清晰可见）
            if (p > 0.55F) {
                float sp = (p - 0.55F) / 0.45F;
                float sease = 1.0F - (1.0F - sp) * (1.0F - sp);
                float salpha = 1.0F - sp * sp;
                poseStack.pushPose();
                poseStack.translate(bx + forward.x * 1.15D, groundY, bz + forward.z * 1.15D);
                emitRing(smokeVc, poseStack.last().pose(), 0.52F + sease * 2.45F, 0.34F,
                        fx.charged ? 0.42F : 0.09F, fx.charged ? 0.16F : 0.46F, fx.charged ? 0.62F : 0.62F, salpha * 0.86F);
                emitRing(pureVc, poseStack.last().pose(), 0.50F + sease * 2.52F, 0.14F,
                        fx.charged ? 0.96F : 0.48F, fx.charged ? 0.76F : 0.92F, fx.charged ? 0.40F : 0.98F, salpha * 0.78F);
                poseStack.popPose();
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
            // 向内收缩的双倾斜聚能环：精确锚定在拼骸胸口菱形核心，提示胸口蓄力可打断
            Entity owner = fx.ownerEntityId >= 0 ? level.getEntity(fx.ownerEntityId) : null;
            Vec3 center = (owner != null && owner.isAlive())
                    ? getAmalgamChestCorePos(owner, pt, false)
                    : new Vec3(fx.x, fx.y, fx.z);
            float shrink = 1.0F - p * 0.78F;
            float pulse = 0.55F + 0.45F * Mth.sin((fx.age + pt) * 0.85F);
            poseStack.pushPose();
            poseStack.translate(center.x, center.y, center.z);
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
            Entity owner = fx.ownerEntityId >= 0 ? level.getEntity(fx.ownerEntityId) : null;
            Vec3 center = (owner != null && owner.isAlive())
                    ? getAmalgamChestCorePos(owner, pt, false)
                    : new Vec3(fx.x, fx.y, fx.z);
            float ease = 1.0F - (1.0F - p) * (1.0F - p);
            poseStack.pushPose();
            poseStack.translate(center.x, center.y, center.z);
            VertexConsumer smokeVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_SOLID_BLADE);
            emitRing(smokeVc, poseStack.last().pose(), 0.55F + ease * 7.60F, 0.48F, 0.14F, 0.06F, 0.24F, alpha * 0.78F);
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            emitRing(pureVc, poseStack.last().pose(), 0.50F + ease * 8.20F, 0.36F, 0.54F, 0.98F, 1.0F, alpha * 0.95F);
            poseStack.mulPose(Axis.XP.rotationDegrees(28.0F));
            emitRing(pureVc, poseStack.last().pose(), 0.40F + ease * 6.80F, 0.28F, 0.84F, 0.46F, 1.0F, alpha * 0.90F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(54.0F));
            emitRing(pureVc, poseStack.last().pose(), 0.35F + ease * 5.40F, 0.22F, 0.88F, 0.96F, 1.0F, alpha * 0.84F);
            poseStack.popPose();

            // 10 枚四散暗紫/幽青魂晶碎块
            for (int k = 0; k < 10; k++) {
                float az = k * 0.6283185F + 0.31F;
                float elev = ((k % 3) - 1) * 0.35F;
                double rad = 0.60D + ease * (4.6D + (k % 2) * 1.8D);
                double px = center.x + Math.cos(az) * rad;
                double py = center.y + Math.sin(az * 2.0F) * 0.45D + elev * ease * 2.2D;
                double pz = center.z + Math.sin(az) * rad;
                float boxH = 0.085F * (1.0F - p * 0.65F);
                poseStack.pushPose();
                poseStack.translate(px, py, pz);
                poseStack.mulPose(Axis.XP.rotationDegrees((fx.age + pt) * 26.0F + k * 24.0F));
                poseStack.mulPose(Axis.YP.rotationDegrees((fx.age + pt) * 22.0F));
                boolean cyan = (k & 1) == 0;
                emitSolidColorBox(smokeVc, poseStack.last().pose(), boxH, boxH, boxH,
                        cyan ? 82 : 196, cyan ? 236 : 104, 255, toByte(alpha * 0.92F));
                poseStack.popPose();
            }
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
        } else if (fx.kind == WorldBurstFx.KIND_AMALGAM_CLAW_GRAB) {
            // V19.4 真·实心 3D 骨铁巨爪：7 节交替黑铁/古骨脊椎臂 + 重甲爪掌 + 3 根两段弯曲实体镰刀爪（26 ticks 三拍节奏）
            Entity owner = fx.ownerEntityId >= 0 ? level.getEntity(fx.ownerEntityId) : null;
            Vec3 forward = (owner != null && owner.isAlive())
                    ? owner.getViewVector(pt)
                    : new Vec3(fx.dx, fx.dy, fx.dz);
            if (forward.lengthSqr() < 1.0E-6D) forward = new Vec3(0.0D, 0.0D, 1.0D);
            else forward = forward.normalize();
            Vec3 worldUp = Math.abs(forward.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 right = forward.cross(worldUp).normalize();
            Vec3 up = right.cross(forward).normalize();
            Vec3 origin;
            if (owner != null && owner.isAlive()) {
                Vec3 bodyFwd = getAmalgamBodyForward(owner, pt);
                Vec3 bodyRight = bodyFwd.cross(new Vec3(0.0D, 1.0D, 0.0D)).normalize();
                origin = owner.getPosition(pt)
                        .add(bodyRight.scale(0.48D))
                        .add(bodyFwd.scale(0.42D))
                        .add(0.0D, 1.50D, 0.0D);
            } else {
                origin = new Vec3(fx.x, fx.y, fx.z);
            }

            // 三拍动势：0.00..0.30 前伸张爪扑脸 -> 0.30..0.46 咔嚓扣合顿帧咬死 -> 0.46..1.00 握拳拖拽回收
            float ext;
            float openAmt;
            if (p < 0.30F) {
                float u = p / 0.30F;
                ext = 1.0F - (1.0F - u) * (1.0F - u);
                openAmt = 0.78F + 0.32F * u;
            } else if (p < 0.46F) {
                ext = 1.0F;
                float grip = Mth.clamp((p - 0.30F) / 0.11F, 0.0F, 1.0F);
                openAmt = Mth.lerp(grip, 1.10F, 0.24F);
            } else {
                float u = (p - 0.46F) / 0.54F;
                ext = 1.0F - u * u;
                openAmt = 0.24F + 0.06F * u;
            }

            // 智能贴脸射程：正对本地玩家且在抓捕区间内时，精准停在眼前约 1.15 格处张爪扣合，防止穿入相机内部
            double maxReach = 8.65D;
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.player != null && mc.player.isAlive()
                    && (owner == null || mc.player.getId() != owner.getId())) {
                Vec3 toPlayer = mc.player.getEyePosition(pt).subtract(origin);
                double pd = toPlayer.length();
                if (pd >= 2.2D && pd <= 12.8D && toPlayer.normalize().dot(forward) > 0.72D) {
                    maxReach = Mth.clamp(pd - 1.15D, 2.0D, 11.2D);
                }
            }
            double reach = 0.85D + ext * maxReach;
            Vec3 tip = origin.add(forward.scale(reach));
            double lateralArc = p < 0.46F
                    ? 0.16D * ext
                    : -0.42D * Mth.sin(((p - 0.46F) / 0.54F) * (float) Math.PI);

            int rawLight = LevelRenderer.getLightColor(level, BlockPos.containing(tip));
            int skyNib = Math.max(8, (rawLight >> 20) & 0xF);
            int blockNib = Math.max(8, (rawLight >> 4) & 0xF);
            int clawLight = (skyNib << 20) | (blockNib << 4);

            Matrix4f mat = poseStack.last().pose();
            Matrix3f norm = poseStack.last().normal();

            // 1. 极克制中心幽青细魂筋 & 扣抓微风丝（先于实心爪绘入，绝无发光紫大条）
            VertexConsumer solidVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_SOLID_BLADE);
            int tendonAlpha = toByte(alpha * 0.76F);
            int segs = 7;
            Vec3 prevCenter = origin;
            for (int k = 0; k < segs; k++) {
                float u1 = (k + 1) / (float) segs;
                float arc1 = Mth.sin(u1 * (float) Math.PI);
                Vec3 curCenter = origin.lerp(tip, u1)
                        .add(up.scale(arc1 * 0.28D * ext))
                        .add(right.scale(arc1 * lateralArc));
                emitCrossStrip(solidVc, mat, prevCenter, curCenter, right, up, 0.032F, 0.032F, 34, 148, 176, tendonAlpha);
                prevCenter = curCenter;
            }
            if (p >= 0.28F && p <= 0.48F) {
                Vec3 slashA = tip.add(right.scale(-0.52D)).add(forward.scale(0.55D));
                Vec3 slashB = tip.add(right.scale(0.52D)).add(forward.scale(0.66D));
                emitCrossStrip(solidVc, mat, slashA, slashB, up, forward, 0.016F, 0.016F, 64, 206, 228, toByte(alpha * 0.57F));
            }

            // 2. 实体本色图层 + 局部微光图层（100% 采样 shriek_amalgam.png & shriek_amalgam_glow.png）
            VertexConsumer baseVc = buffers.getBuffer(RenderType.entityCutoutNoCull(AMALGAM_TEX));
            renderAmalgamSolidClawPass(baseVc, mat, norm, origin, right, up, forward, reach, lateralArc, ext, openAmt, clawLight, false);

            VertexConsumer glowVc = buffers.getBuffer(RenderType.eyes(AMALGAM_GLOW_TEX));
            renderAmalgamSolidClawPass(glowVc, mat, norm, origin, right, up, forward, reach, lateralArc, ext, openAmt, FULL_LIGHT, true);
        } else if (fx.kind == WorldBurstFx.KIND_AMALGAM_LANTERN_SUMMON) {
            // V19 提灯唤灵：旋转哥特法阵 + 扩圈幽青环 + 3 道升腾魂柱
            float ease = 1.0F - (1.0F - p) * (1.0F - p);
            VertexConsumer hexVc = buffers.getBuffer(RenderType.entityTranslucent(HEX_SHIELD_TEX));
            poseStack.pushPose();
            poseStack.translate(fx.x, fx.y, fx.z);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees((fx.age + pt) * 8.0F));
            emitBillboardQuad(hexVc, poseStack.last().pose(), poseStack.last().normal(),
                    1.20F + ease * 2.40F, 0.42F, 0.94F, 1.0F, alpha * 0.86F);
            poseStack.popPose();

            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            poseStack.pushPose();
            poseStack.translate(fx.x, fx.y + 0.08D, fx.z);
            emitRing(pureVc, poseStack.last().pose(), 0.50F + ease * 4.20F, 0.24F, 0.34F, 0.95F, 1.0F, alpha * 0.92F);
            emitRing(pureVc, poseStack.last().pose(), 0.35F + ease * 2.70F, 0.18F, 0.78F, 0.44F, 1.0F, alpha * 0.84F);
            poseStack.popPose();

            Matrix4f mat = poseStack.last().pose();
            int colAlpha = toByte(alpha * 0.78F);
            Vec3 s1 = new Vec3(1.0D, 0.0D, 0.0D);
            Vec3 s2 = new Vec3(0.0D, 0.0D, 1.0D);
            for (int k = 0; k < 3; k++) {
                float az = k * 2.094395F + (fx.age + pt) * 0.14F;
                double rad = 1.40D + ease * 1.85D;
                Vec3 base = new Vec3(fx.x + Math.cos(az) * rad, fx.y, fx.z + Math.sin(az) * rad);
                Vec3 top = base.add(0.0D, 1.40D + ease * 2.60D, 0.0D);
                emitCrossStrip(pureVc, mat, base, top, s1, s2, 0.11F, 0.03F, 92, 240, 255, colAlpha);
            }
        } else if (fx.kind == WorldBurstFx.KIND_AMALGAM_CORE_LASER) {
            // V19.2 33% 胸口持续扫射激光：严格锚定拼骸胸核正中零间隙发射（0..0.25 双层聚能预警瞄准线 -> 0.25..1.00 双层魂能激光束）
            Entity owner = fx.ownerEntityId >= 0 ? level.getEntity(fx.ownerEntityId) : null;
            if (owner == null || !owner.isAlive()) {
                return;
            }
            Vec3 origin = getAmalgamChestCorePos(owner, pt, true);
            Vec3 forward = owner.getViewVector(pt);
            if (forward.lengthSqr() < 1.0E-6D) forward = getAmalgamBodyForward(owner, pt);
            else forward = forward.normalize();
            Vec3 worldUp = Math.abs(forward.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 right = forward.cross(worldUp).normalize();
            Vec3 up = right.cross(forward).normalize();

            Vec3 beamStart = origin;
            Vec3 maxEnd = beamStart.add(forward.scale(22.0D));
            HitResult hit = level.clip(new ClipContext(beamStart, maxEnd,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
            Vec3 beamEnd = (hit != null && hit.getType() != HitResult.Type.MISS) ? hit.getLocation() : maxEnd;

            Quaternionf align = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                    (float) forward.x, (float) forward.y, (float) forward.z);
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            if (p < 0.25F) {
                float cp = p / 0.25F;
                float pulse = 0.55F + 0.45F * Mth.sin((fx.age + pt) * 1.4F);
                poseStack.pushPose();
                poseStack.translate(origin.x, origin.y, origin.z);
                poseStack.pushPose();
                poseStack.mulPose(Axis.YP.rotationDegrees((fx.age + pt) * 16.0F));
                poseStack.mulPose(Axis.XP.rotationDegrees(60.0F));
                emitRing(pureVc, poseStack.last().pose(), 0.30F + (1.0F - cp) * 1.50F, 0.14F, 0.96F, 0.44F, 1.0F, pulse * 0.92F);
                poseStack.popPose();
                poseStack.pushPose();
                poseStack.mulPose(Axis.YP.rotationDegrees(-(fx.age + pt) * 20.0F));
                poseStack.mulPose(Axis.ZP.rotationDegrees(54.0F));
                emitRing(pureVc, poseStack.last().pose(), 0.24F + (1.0F - cp) * 1.10F, 0.11F, 0.46F, 0.96F, 1.0F, pulse * 0.86F);
                poseStack.popPose();
                poseStack.pushPose();
                poseStack.mulPose(align);
                poseStack.mulPose(Axis.ZP.rotationDegrees(45.0F));
                emitSolidColorBox(pureVc, poseStack.last().pose(), 0.14F, 0.14F, 0.14F, 198, 252, 255, toByte(0.95F));
                poseStack.popPose();
                poseStack.popPose();

                Matrix4f mat = poseStack.last().pose();
                emitCrossStrip(pureVc, mat, beamStart, beamEnd, right, up,
                        0.046F, 0.030F, 232, 108, 255, toByte(0.45F + 0.45F * pulse));
                emitCrossStrip(pureVc, mat, beamStart, beamEnd, right, up,
                        0.018F, 0.012F, 215, 250, 255, toByte(0.85F));
                for (int k = 0; k < 3; k++) {
                    float tSight = ((k / 3.0F) + (fx.age + pt) * 0.07F) % 1.0F;
                    Vec3 rp = beamStart.lerp(beamEnd, tSight);
                    poseStack.pushPose();
                    poseStack.translate(rp.x, rp.y, rp.z);
                    poseStack.mulPose(align);
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                    emitRing(pureVc, poseStack.last().pose(), 0.24F, 0.055F, 0.88F, 0.50F, 1.0F, 0.80F * pulse);
                    poseStack.popPose();
                }
            } else {
                float tailFade = p > 0.90F ? (1.0F - (p - 0.90F) / 0.10F) : 1.0F;
                float beamScale = tailFade * (0.92F + 0.08F * Mth.sin((fx.age + pt) * 1.8F));
                VertexConsumer solidVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_SOLID_BLADE);
                Matrix4f mat = poseStack.last().pose();
                emitCrossStrip(solidVc, mat, beamStart, beamEnd, right, up,
                        0.32F * beamScale, 0.28F * beamScale, 152, 68, 255, toByte(0.68F * tailFade));
                emitCrossStrip(pureVc, mat, beamStart, beamEnd, right, up,
                        0.14F * beamScale, 0.12F * beamScale, 168, 250, 255, toByte(0.96F * tailFade));

                for (int k = 0; k < 5; k++) {
                    float tRing = ((k / 5.0F) + (fx.age + pt) * 0.06F) % 1.0F;
                    Vec3 rp = beamStart.lerp(beamEnd, tRing);
                    poseStack.pushPose();
                    poseStack.translate(rp.x, rp.y, rp.z);
                    poseStack.mulPose(align);
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                    emitRing(pureVc, poseStack.last().pose(), 0.42F * beamScale, 0.10F,
                            0.50F, 0.96F, 1.0F, 0.85F * tailFade);
                    poseStack.popPose();
                }

                // 胸口喷口脉冲环与命中末端灼烧环
                poseStack.pushPose();
                poseStack.translate(beamStart.x, beamStart.y, beamStart.z);
                poseStack.mulPose(align);
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
                emitRing(pureVc, poseStack.last().pose(), 0.56F * beamScale, 0.16F, 0.90F, 0.46F, 1.0F, 0.92F * tailFade);
                poseStack.popPose();

                poseStack.pushPose();
                poseStack.translate(beamEnd.x, beamEnd.y, beamEnd.z);
                emitRing(pureVc, poseStack.last().pose(), 0.72F * beamScale, 0.18F, 0.56F, 0.98F, 1.0F, 0.92F * tailFade);
                poseStack.mulPose(Axis.XP.rotationDegrees(62.0F));
                emitRing(pureVc, poseStack.last().pose(), 0.52F * beamScale, 0.14F, 0.94F, 0.50F, 1.0F, 0.88F * tailFade);
                poseStack.popPose();
            }
        } else if (fx.kind == WorldBurstFx.KIND_AMALGAM_PHASE_SHIELD) {
            // V19 66%/33% 破钉锁血 7 秒无敌护盾：破钉闪爆 + 公转暗金/幽青双环 + 脚下护盾法阵
            Entity owner = fx.ownerEntityId >= 0 ? level.getEntity(fx.ownerEntityId) : null;
            if (owner == null || !owner.isAlive()) {
                return;
            }
            double cx = owner.getX();
            double cy = owner.getY();
            double cz = owner.getZ();
            float fadeEdge = p > 0.92F ? (1.0F - (p - 0.92F) / 0.08F) : 1.0F;
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            if (fx.age < 20) {
                float bp = (fx.age + pt) / 20.0F;
                float bease = 1.0F - (1.0F - bp) * (1.0F - bp);
                poseStack.pushPose();
                poseStack.translate(cx, cy + 1.40D, cz);
                emitRing(pureVc, poseStack.last().pose(), 0.50F + bease * 4.50F, 0.28F, 1.00F, 0.86F, 0.45F, (1.0F - bp) * 0.96F);
                poseStack.mulPose(Axis.XP.rotationDegrees(38.0F));
                emitRing(pureVc, poseStack.last().pose(), 0.40F + bease * 3.40F, 0.22F, 0.54F, 0.96F, 1.0F, (1.0F - bp) * 0.90F);
                poseStack.popPose();
            }
            poseStack.pushPose();
            poseStack.translate(cx, cy + 1.35D, cz);
            poseStack.mulPose(Axis.YP.rotationDegrees((fx.age + pt) * 7.5F));
            poseStack.mulPose(Axis.XP.rotationDegrees(26.0F));
            emitRing(pureVc, poseStack.last().pose(), 1.65F, 0.14F, 0.95F, 0.83F, 0.53F, 0.82F * fadeEdge);
            poseStack.popPose();

            poseStack.pushPose();
            poseStack.translate(cx, cy + 1.35D, cz);
            poseStack.mulPose(Axis.YP.rotationDegrees(-(fx.age + pt) * 9.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(32.0F));
            emitRing(pureVc, poseStack.last().pose(), 1.48F, 0.12F, 0.38F, 0.92F, 1.0F, 0.78F * fadeEdge);
            poseStack.popPose();

            VertexConsumer hexVc = buffers.getBuffer(RenderType.entityTranslucent(HEX_SHIELD_TEX));
            poseStack.pushPose();
            poseStack.translate(cx, cy + 0.05D, cz);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees((fx.age + pt) * 3.5F));
            emitBillboardQuad(hexVc, poseStack.last().pose(), poseStack.last().normal(),
                    1.75F, 0.45F, 0.92F, 1.0F, 0.58F * fadeEdge);
            poseStack.popPose();
        } else if (fx.kind == WorldBurstFx.KIND_AMALGAM_EVADE_DASH) {
            // V19 精明 AI 侧滑闪避 / 暗影突袭疾风环与魂雾碎块
            Vec3 forward = new Vec3(fx.dx, fx.dy, fx.dz);
            if (forward.lengthSqr() < 1.0E-6D) forward = new Vec3(0.0D, 0.0D, 1.0D);
            else forward = forward.normalize();
            Quaternionf align = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                    (float) forward.x, (float) forward.y, (float) forward.z);
            float ease = 1.0F - (1.0F - p) * (1.0F - p);
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            poseStack.pushPose();
            poseStack.translate(fx.x, fx.y, fx.z);
            poseStack.mulPose(align);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            emitRing(pureVc, poseStack.last().pose(), 0.45F + ease * 1.95F, 0.18F,
                    fx.charged ? 0.86F : 0.38F, fx.charged ? 0.42F : 0.92F, 1.0F, alpha * 0.92F);
            poseStack.popPose();

            VertexConsumer smokeVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_SOLID_BLADE);
            for (int k = 0; k < 6; k++) {
                float az = k * 1.0471976F + p * 1.8F;
                double rad = 0.45D + ease * 1.35D;
                poseStack.pushPose();
                poseStack.translate(fx.x + Math.cos(az) * rad, fx.y + ((k % 3) - 1) * 0.35D, fx.z + Math.sin(az) * rad);
                poseStack.mulPose(Axis.YP.rotationDegrees((fx.age + pt) * 20.0F));
                float bh = 0.11F * (1.0F - p * 0.7F);
                emitSolidColorBox(smokeVc, poseStack.last().pose(), bh, bh, bh,
                        fx.charged ? 172 : 68, fx.charged ? 76 : 210, 255, toByte(alpha * 0.76F));
                poseStack.popPose();
            }
        } else if (fx.kind == WorldBurstFx.KIND_AMALGAM_DEATH_COLLAPSE) {
            // V20 独立死亡崩塌：过载收缩环 + 18 块 3D 碎骨/暗金铆钉坠地弹跳 + 14 缕魂灰升腾消散
            VertexConsumer pureVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_LIGHTNING);
            if (p < 0.34F) {
                float k = p / 0.34F;
                float rShrink = 2.4F * (1.0F - k) + 0.25F;
                poseStack.pushPose();
                poseStack.translate(fx.x, fx.y + 1.35D, fx.z);
                emitRing(pureVc, poseStack.last().pose(), rShrink, 0.16F, 0.48F, 0.96F, 1.0F, 0.85F * (1.0F - k * 0.4F));
                poseStack.popPose();
            }
            VertexConsumer solidVc = buffers.getBuffer(Phase3RenderType.PURE_COLOR_SOLID_BLADE);
            if (p >= 0.26F && p <= 0.82F) {
                float fk = (p - 0.26F) / 0.56F;
                float fragAlpha = fk < 0.7F ? 1.0F : Mth.clamp((1.0F - fk) / 0.3F, 0.0F, 1.0F);
                for (int i = 0; i < 18; i++) {
                    float ang = i * 2.094395F + (i % 5) * 0.28F;
                    float spd = 1.0F + (i % 4) * 0.42F;
                    double px = fx.x + Math.cos(ang) * spd * fk;
                    double pz = fx.z + Math.sin(ang) * spd * fk;
                    double py = fx.y + Math.max(0.06D, 1.35D * (1.0D - fk * fk) + Math.abs(Math.sin(fk * Math.PI * 2.0F + i)) * 0.22D);
                    poseStack.pushPose();
                    poseStack.translate(px, py, pz);
                    poseStack.mulPose(Axis.YP.rotationDegrees((fx.age + pt) * 18.0F + i * 37.0F));
                    poseStack.mulPose(Axis.XP.rotationDegrees((fx.age + pt) * 14.0F));
                    int mod = i % 3;
                    int cr = mod == 0 ? 215 : (mod == 1 ? 242 : 42);
                    int cg = mod == 0 ? 220 : (mod == 1 ? 212 : 48);
                    int cb = mod == 0 ? 232 : (mod == 1 ? 136 : 64);
                    emitSolidColorBox(solidVc, poseStack.last().pose(), 0.08F, 0.06F, 0.12F, cr, cg, cb, toByte(fragAlpha * 0.92F));
                    poseStack.popPose();
                }
            }
            if (p >= 0.52F) {
                float ak = (p - 0.52F) / 0.48F;
                float ashAlpha = (1.0F - ak) * (ak < 0.25F ? (ak / 0.25F) : 1.0F);
                for (int i = 0; i < 14; i++) {
                    float ang = i * 0.4488F + (fx.age + pt) * 0.09F;
                    double rad = 0.4D + (i % 4) * 0.35D + ak * 0.85D;
                    double py = fx.y + 0.2D + ak * (1.8D + (i % 3) * 0.45D);
                    poseStack.pushPose();
                    poseStack.translate(fx.x + Math.cos(ang) * rad, py, fx.z + Math.sin(ang) * rad);
                    poseStack.mulPose(Axis.YP.rotationDegrees((fx.age + pt) * 12.0F));
                    float bh = 0.12F * (1.0F - ak * 0.5F);
                    boolean cyan = (i & 1) == 0;
                    emitSolidColorBox(solidVc, poseStack.last().pose(), bh, bh, bh,
                            cyan ? 82 : 178, cyan ? 232 : 98, 255, toByte(ashAlpha * 0.82F));
                    poseStack.popPose();
                }
            }
        }
    }

    // -----------------------------------------------------------------------
    // 顶点绘制工具（V12 筋腱骨鞭曲线、交叉筋腱带与高密骨节链）
    // -----------------------------------------------------------------------

    /** 客户端 6.0 格碰撞箱边缘视觉锁敌，与服务端命中口径严格 1:1 对齐。 */
    private static int findVisualWhipTarget(ClientLevel level, int ownerEntityId, Vec3 eyePos, Vec3 lookDir) {
        AABB box = new AABB(eyePos, eyePos.add(lookDir.scale(6.2D))).inflate(2.2D);
        int bestId = -1;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity ent : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.getId() != ownerEntityId && e.isAlive() && !e.isSpectator())) {
            Vec3 center = ent.position().add(0.0D, ent.getBbHeight() * 0.55D, 0.0D);
            Vec3 to = center.subtract(eyePos);
            double dist = to.length();
            double surfaceDist = Math.max(0.0D, dist - ent.getBbWidth() * 0.55D);
            if (dist < 0.6D || surfaceDist > 6.0D) {
                continue;
            }
            double dot = to.scale(1.0D / dist).dot(lookDir);
            if (dot > 0.88D) {
                double score = surfaceDist * (1.30D - dot);
                if (score < bestScore) {
                    bestScore = score;
                    bestId = ent.getId();
                }
            }
        }
        return bestId;
    }

    private static float computeTendonExtension(float p) {
        return computeTendonExtension(p, false);
    }

    private static float computeTendonExtension(float p, boolean latched) {
        if (latched) {
            if (p < 0.18F) {
                float u = Mth.clamp(p / 0.18F, 0.0F, 1.0F);
                float inv = 1.0F - u;
                return 1.0F - inv * inv * inv;
            }
            if (p < 0.82F) {
                return 1.0F;
            }
            float u = Mth.clamp((p - 0.82F) / 0.18F, 0.0F, 1.0F);
            return 1.0F - u * u;
        }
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

    private static Vec3 sampleCubicTendonCurve(Vec3 p0, Vec3 c1, Vec3 c2, Vec3 p3,
                                               Vec3 right, Vec3 up,
                                               float t, float p, double dirSign) {
        float omt = 1.0F - t;
        float omt2 = omt * omt;
        float t2 = t * t;
        Vec3 bez = p0.scale(omt2 * omt)
                .add(c1.scale(3.0F * omt2 * t))
                .add(c2.scale(3.0F * omt * t2))
                .add(p3.scale(t2 * t));
        double waveAmp = (p < 0.34F ? 0.065D : 0.045D) * t * Math.sin(t * Math.PI);
        double wave = Math.sin(t * Math.PI * 2.5D - p * 18.0D) * waveAmp;
        return bez.add(right.scale(wave * dirSign)).add(up.scale(wave * 0.35D));
    }

    private static Vec3 getAmalgamBodyForward(Entity owner, float pt) {
        float bodyYawDeg = owner instanceof LivingEntity living
                ? Mth.rotLerp(pt, living.yBodyRotO, living.yBodyRot)
                : owner.getViewYRot(pt);
        float rad = bodyYawDeg * ((float) Math.PI / 180.0F);
        return new Vec3(-Mth.sin(rad), 0.0D, Mth.cos(rad));
    }

    private static Vec3 getAmalgamChestCorePos(Entity owner, float pt, boolean laserOpen) {
        Vec3 base = owner.getPosition(pt);
        Vec3 bodyFwd = getAmalgamBodyForward(owner, pt);
        double fwdOff = laserOpen ? 0.30D : 0.24D;
        double yOff = laserOpen ? 1.52D : 1.48D;
        return base.add(bodyFwd.x * fwdOff, yOff, bodyFwd.z * fwdOff);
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

    /** 18 节平滑线性插值脊椎骨节 + 末梢裂颚双牙骨钩（含前视 F5 近相机防贴脸裁剪与近镜渐缩）。 */
    private static void emitTendonBoneChain(VertexConsumer vc, PoseStack poseStack,
                                            Vec3[] pts, Vec3 fallbackFwd, Vec3 camPos, Vec3 camFwd,
                                            double minCamDistSq, double fadeCamDistSq, double minFrontDot,
                                            double dirSign, float scaleMul, int packedLight, boolean glowPass) {
        int segs = pts.length - 1;
        int boneCount = 18;
        for (int k = 0; k < boneCount; k++) {
            float u = k / (float) (boneCount - 1);
            float posF = (0.04F + u * 0.90F) * segs;
            int i0 = Mth.clamp((int) posF, 0, segs - 1);
            int i1 = Math.min(segs, i0 + 1);
            float frac = posF - i0;
            Vec3 pos = pts[i0].lerp(pts[i1], frac);
            double distSq = pos.distanceToSqr(camPos);
            if (distSq < minCamDistSq || pos.subtract(camPos).dot(camFwd) <= minFrontDot) {
                continue;
            }
            float camFade = fadeCamDistSq > minCamDistSq
                    ? Mth.clamp((float) ((distSq - minCamDistSq) / (fadeCamDistSq - minCamDistSq)), 0.0F, 1.0F)
                    : 1.0F;
            if (camFade <= 0.08F) {
                continue;
            }
            Vec3 tan = pts[Math.min(segs, i0 + 2)].subtract(pts[Math.max(0, i0 - 1)]);
            if (tan.lengthSqr() < 1.0E-6D) tan = fallbackFwd;
            else tan = tan.normalize();

            if (glowPass && (k & 1) != 0) {
                continue;
            }
            Quaternionf align = new Quaternionf().rotationTo(0.0F, 0.0F, 1.0F,
                    (float) tan.x, (float) tan.y, (float) tan.z);
            float rootRamp = Mth.clamp(u / 0.14F, 0.48F, 1.0F);
            float localScale = scaleMul * camFade;
            float hxy = Mth.lerp(u, 0.052F, 0.036F) * rootRamp * localScale;
            float hz = Mth.lerp(u, 0.088F, 0.068F) * localScale;

            poseStack.pushPose();
            poseStack.translate(pos.x, pos.y, pos.z);
            poseStack.mulPose(align);
            poseStack.mulPose(Axis.ZP.rotationDegrees((k & 1) == 0 ? 0.0F : 45.0F));
            if ((k & 1) == 0) {
                emitTexturedBox(vc, poseStack.last().pose(), poseStack.last().normal(),
                        hxy, hxy, hz,
                        17.0F / 128.0F, 21.0F / 128.0F, 22.0F / 128.0F, 24.0F / 128.0F, packedLight);
            } else {
                emitTexturedBox(vc, poseStack.last().pose(), poseStack.last().normal(),
                        hxy * 0.88F, hxy * 0.88F, hz * 0.65F,
                        41.0F / 128.0F, 5.0F / 128.0F, 48.0F / 128.0F, 13.0F / 128.0F, packedLight);
            }
            poseStack.popPose();
        }

        // 末梢裂颚双牙重骨钩（黑铁颚座 + 上下微张的两枚弯獠牙）
        Vec3 tipPos = pts[segs];
        double tipDistSq = tipPos.distanceToSqr(camPos);
        if (tipDistSq >= minCamDistSq && tipPos.subtract(camPos).dot(camFwd) > minFrontDot) {
            float tipCamFade = fadeCamDistSq > minCamDistSq
                    ? Mth.clamp((float) ((tipDistSq - minCamDistSq) / (fadeCamDistSq - minCamDistSq)), 0.0F, 1.0F)
                    : 1.0F;
            float tipScale = scaleMul * tipCamFade;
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
                    0.078F * tipScale, 0.078F * tipScale, 0.125F * tipScale,
                    41.0F / 128.0F, 5.0F / 128.0F, 48.0F / 128.0F, 13.0F / 128.0F, packedLight);

            for (int fang = -1; fang <= 1; fang += 2) {
                poseStack.pushPose();
                poseStack.translate(0.0F, fang * 0.062F * tipScale, 0.115F * tipScale);
                poseStack.mulPose(Axis.XP.rotationDegrees(-fang * 22.0F));
                emitTexturedBox(vc, poseStack.last().pose(), poseStack.last().normal(),
                        0.038F * tipScale, 0.050F * tipScale, 0.155F * tipScale,
                        17.0F / 128.0F, 21.0F / 128.0F, 22.0F / 128.0F, 24.0F / 128.0F, packedLight);
                poseStack.popPose();
            }
            poseStack.popPose();
        }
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

    /** V19.4 实心实体巨爪通道：100% 按 ShriekAmalgamModel 256×256 UV 组装 7 节骨铁臂 + 重甲掌 + 三指镰刀骨爪。 */
    private static void renderAmalgamSolidClawPass(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                                   Vec3 origin, Vec3 right, Vec3 up, Vec3 forward,
                                                   double reach, double lateralArc, float ext, float openAmt,
                                                   int packedLight, boolean glowPass) {
        float sc = glowPass ? 1.005F : 1.0F;
        int cr = glowPass ? 205 : 255;
        int cg = glowPass ? 205 : 255;
        int cb = glowPass ? 225 : 255;

        Vec3 tip = origin.add(forward.scale(reach));

        // 1. 7 节交替咬合的实心黑铁重甲箍 + 苍白古骨脊椎臂
        int segs = 7;
        for (int k = 0; k < segs; k++) {
            float u0 = k / (float) segs;
            float u1 = (k + 1) / (float) segs;
            float arc0 = Mth.sin(u0 * (float) Math.PI);
            float arc1 = Mth.sin(u1 * (float) Math.PI);
            Vec3 p0 = origin.lerp(tip, u0)
                    .add(up.scale(arc0 * 0.28D * ext))
                    .add(right.scale(arc0 * lateralArc));
            Vec3 p1 = origin.lerp(tip, u1)
                    .add(up.scale(arc1 * 0.28D * ext))
                    .add(right.scale(arc1 * lateralArc));
            Vec3 mid = p0.lerp(p1, 0.5D);
            Vec3 segVec = p1.subtract(p0);
            float segLen = (float) segVec.length() * 0.48F;
            Vec3 sf = segVec.lengthSqr() > 1.0E-8D ? segVec.normalize() : forward;
            Vec3 segWorldUp = Math.abs(sf.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 sr = sf.cross(segWorldUp).normalize();
            Vec3 su = sr.cross(sf).normalize();

            if ((k & 1) == 0) {
                emitAmalgamUvCube(vc, mat, norm, mid, sr, su, sf,
                        0.145F * sc, 0.145F * sc, Math.max(0.14F, segLen * 0.90F) * sc,
                        181, 56, 5, 10, 6, packedLight, cr, cg, cb);
            } else {
                Vec3 srRot = rotateVecAxis(sr, sf, 0.45F);
                Vec3 suRot = rotateVecAxis(su, sf, 0.45F);
                emitAmalgamUvCube(vc, mat, norm, mid, srRot, suRot, sf,
                        0.095F * sc, 0.095F * sc, Math.max(0.16F, segLen * 0.96F) * sc,
                        144, 39, 2, 2, 6, packedLight,
                        glowPass ? 185 : 242, glowPass ? 185 : 242, glowPass ? 195 : 235);
            }
        }

        // 2. 重甲黑铁爪掌（腕部骨箍 + 厚重主掌 + 左右斜展铁翼 + 掌心暗紫嵌核）
        Vec3 wristPos = tip.subtract(forward.scale(0.24D));
        emitAmalgamUvCube(vc, mat, norm, wristPos, right, up, forward,
                0.17F * sc, 0.15F * sc, 0.11F * sc,
                144, 39, 2, 2, 6, packedLight, cr, cg, cb);
        emitAmalgamUvCube(vc, mat, norm, tip, right, up, forward,
                0.24F * sc, 0.17F * sc, 0.28F * sc,
                181, 56, 5, 10, 6, packedLight, cr, cg, cb);
        for (int sideS = -1; sideS <= 1; sideS += 2) {
            Vec3 wingPos = tip.add(right.scale(sideS * 0.25D)).add(up.scale(-0.02D));
            Vec3 wR = rotateVecAxis(right, up, sideS * 0.30F);
            Vec3 wF = rotateVecAxis(forward, up, sideS * 0.30F);
            emitAmalgamUvCube(vc, mat, norm, wingPos, wR, up, wF,
                    0.075F * sc, 0.12F * sc, 0.20F * sc,
                    162, 56, 4, 10, 5, packedLight, cr, cg, cb);
        }
        Vec3 corePos = tip.add(forward.scale(0.22D));
        emitAmalgamUvCube(vc, mat, norm, corePos, right, up, forward,
                0.085F * sc, 0.085F * sc, 0.08F * sc,
                19, 22, 4, 4, 2, packedLight,
                glowPass ? 225 : 217, glowPass ? 195 : 166, 255);

        // 3. 3 根两段式弯曲实体骨铁镰刀爪（openAmt 越大张得越开，合拢时向掌心前内扣死）
        for (int c = -1; c <= 1; c++) {
            boolean isMid = (c == 0);
            Vec3 rootPos = tip
                    .add(right.scale(c * 0.20D))
                    .add(up.scale(isMid ? 0.12D : -0.07D))
                    .add(forward.scale(0.24D));
            float yawOut = -c * (0.20F + 0.38F * openAmt);
            float pitchOut = isMid ? (0.18F + 0.34F * openAmt) : -(0.12F + 0.22F * openAmt);
            Vec3 d1 = rotateVecAxis(forward, up, yawOut);
            d1 = rotateVecAxis(d1, right, pitchOut);
            Vec3 f1 = d1.lengthSqr() > 1.0E-8D ? d1.normalize() : forward;
            Vec3 wu1 = Math.abs(f1.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 r1 = f1.cross(wu1).normalize();
            Vec3 u1 = r1.cross(f1).normalize();

            float len1 = isMid ? 0.56F : 0.48F;
            Vec3 mid1 = rootPos.add(f1.scale(len1 * 0.50D));
            Vec3 joint = rootPos.add(f1.scale(len1));
            emitAmalgamUvCube(vc, mat, norm, mid1, r1, u1, f1,
                    (isMid ? 0.072F : 0.064F) * sc, (isMid ? 0.085F : 0.076F) * sc, len1 * 0.50F * sc,
                    162, 56, 4, 10, 5, packedLight, cr, cg, cb);

            // 关节苍白骨突
            emitAmalgamUvCube(vc, mat, norm, joint, r1, u1, f1,
                    0.078F * sc, 0.080F * sc, 0.072F * sc,
                    144, 39, 2, 2, 6, packedLight, cr, cg, cb);

            float clampFactor = 1.25F - 0.55F * openAmt;
            float inwardYaw = c * 0.42F * clampFactor;
            float inwardPitch = (isMid ? -0.78F : 0.58F) * clampFactor;
            Vec3 d2 = rotateVecAxis(f1, u1, inwardYaw);
            d2 = rotateVecAxis(d2, r1, inwardPitch);
            Vec3 f2 = d2.lengthSqr() > 1.0E-8D ? d2.normalize() : f1;
            Vec3 wu2 = Math.abs(f2.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 r2 = f2.cross(wu2).normalize();
            Vec3 u2 = r2.cross(f2).normalize();

            float len2 = isMid ? 0.62F : 0.54F;
            Vec3 mid2 = joint.add(f2.scale(len2 * 0.45D));
            emitAmalgamUvCube(vc, mat, norm, mid2, r2, u2, f2,
                    0.056F * sc, 0.074F * sc, len2 * 0.47F * sc,
                    isMid ? 211 : 204, 56, 1, isMid ? 8 : 7, 2, packedLight, cr, cg, cb);

            // 苍白骨刺尖
            Vec3 tipMid = joint.add(f2.scale(len2 * 0.96D));
            emitAmalgamUvCube(vc, mat, norm, tipMid, r2, u2, f2,
                    0.032F * sc, 0.042F * sc, 0.16F * sc,
                    144, 39, 2, 2, 6, packedLight, cr, cg, cb);
        }
    }

    /** 罗德里格向量轴旋转（世界基直接运算，避免旋转矩阵手性误差）。 */
    private static Vec3 rotateVecAxis(Vec3 v, Vec3 axis, float angRad) {
        double c = Math.cos(angRad);
        double s = Math.sin(angRad);
        Vec3 k = axis.lengthSqr() > 1.0E-8D ? axis.normalize() : new Vec3(0.0D, 1.0D, 0.0D);
        double kd = k.dot(v);
        Vec3 kv = k.cross(v);
        return new Vec3(
                v.x * c + kv.x * s + k.x * kd * (1.0D - c),
                v.y * c + kv.y * s + k.y * kd * (1.0D - c),
                v.z * c + kv.z * s + k.z * kd * (1.0D - c));
    }

    /** 按 Minecraft 256×256 Entity Cube UV 展开规范绘制任意正交基下的实心贴图方块。 */
    private static void emitAmalgamUvCube(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                          Vec3 center, Vec3 axR, Vec3 axU, Vec3 axF,
                                          float hx, float hy, float hz,
                                          int u0, int v0, int pw, int ph, int pd,
                                          int packedLight, int cr, int cg, int cb) {
        final float tex = 256.0F;
        // 6 个局部角点辅助缩放向量
        Vec3 rx = axR.scale(hx);
        Vec3 uy = axU.scale(hy);
        Vec3 fz = axF.scale(hz);

        Vec3 pMMM = center.subtract(rx).subtract(uy).subtract(fz);
        Vec3 pPMM = center.add(rx).subtract(uy).subtract(fz);
        Vec3 pPPM = center.add(rx).add(uy).subtract(fz);
        Vec3 pMPM = center.subtract(rx).add(uy).subtract(fz);
        Vec3 pMMP = center.subtract(rx).subtract(uy).add(fz);
        Vec3 pPMP = center.add(rx).subtract(uy).add(fz);
        Vec3 pPPP = center.add(rx).add(uy).add(fz);
        Vec3 pMPP = center.subtract(rx).add(uy).add(fz);

        // Front (+F): u0+pd, v0+pd, pw, ph
        emitAmalgamQuad(vc, mat, norm, pMPP, pPPP, pPMP, pMMP,
                (u0 + pd) / tex, (v0 + pd) / tex, (u0 + pd + pw) / tex, (v0 + pd + ph) / tex,
                axF, packedLight, cr, cg, cb);
        // Back (-F): u0+pd+pw+pd, v0+pd, pw, ph
        emitAmalgamQuad(vc, mat, norm, pPPM, pMPM, pMMM, pPMM,
                (u0 + pd + pw + pd) / tex, (v0 + pd) / tex, (u0 + pd + pw + pd + pw) / tex, (v0 + pd + ph) / tex,
                axF.scale(-1.0D), packedLight, cr, cg, cb);
        // Right (+R): u0, v0+pd, pd, ph
        emitAmalgamQuad(vc, mat, norm, pPPP, pPPM, pPMM, pPMP,
                u0 / tex, (v0 + pd) / tex, (u0 + pd) / tex, (v0 + pd + ph) / tex,
                axR, packedLight, cr, cg, cb);
        // Left (-R): u0+pd+pw, v0+pd, pd, ph
        emitAmalgamQuad(vc, mat, norm, pMPM, pMPP, pMMP, pMMM,
                (u0 + pd + pw) / tex, (v0 + pd) / tex, (u0 + pd + pw + pd) / tex, (v0 + pd + ph) / tex,
                axR.scale(-1.0D), packedLight, cr, cg, cb);
        // Top (+U): u0+pd, v0, pw, pd
        emitAmalgamQuad(vc, mat, norm, pMPM, pPPM, pPPP, pMPP,
                (u0 + pd) / tex, v0 / tex, (u0 + pd + pw) / tex, (v0 + pd) / tex,
                axU, packedLight, cr, cg, cb);
        // Bottom (-U): u0+pd+pw, v0, pw, pd
        emitAmalgamQuad(vc, mat, norm, pMMP, pPMP, pPMM, pMMM,
                (u0 + pd + pw) / tex, v0 / tex, (u0 + pd + pw + pw) / tex, (v0 + pd) / tex,
                axU.scale(-1.0D), packedLight, cr, cg, cb);
    }

    private static void emitAmalgamQuad(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                        Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3,
                                        float u0, float v0, float u1, float v1,
                                        Vec3 n, int packedLight, int r, int g, int b) {
        float nx = (float) n.x;
        float ny = (float) n.y;
        float nz = (float) n.z;
        vc.vertex(mat, (float) p0.x, (float) p0.y, (float) p0.z).color(r, g, b, 255).uv(u0, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, nx, ny, nz).endVertex();
        vc.vertex(mat, (float) p1.x, (float) p1.y, (float) p1.z).color(r, g, b, 255).uv(u1, v0)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, nx, ny, nz).endVertex();
        vc.vertex(mat, (float) p2.x, (float) p2.y, (float) p2.z).color(r, g, b, 255).uv(u1, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, nx, ny, nz).endVertex();
        vc.vertex(mat, (float) p3.x, (float) p3.y, (float) p3.z).color(r, g, b, 255).uv(u0, v1)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(norm, nx, ny, nz).endVertex();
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

            whip += (whipTarget - whip) * (whipHoldTicks > 0 ? 0.65F : 0.36F);
            cannon += (cannonTarget - cannon) * (cannonHoldTicks > 0 ? 0.48F : 0.38F);
            shield += (shieldTarget - shield) * (shieldHoldTicks > 0 ? 0.44F : 0.36F);
            bash += (bashTarget - bash) * (bashHoldTicks > 0 ? 0.55F : 0.34F);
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
        static final int KIND_AMALGAM_CLAW_GRAB = 9;
        static final int KIND_AMALGAM_LANTERN_SUMMON = 10;
        static final int KIND_AMALGAM_CORE_LASER = 11;
        static final int KIND_AMALGAM_PHASE_SHIELD = 12;
        static final int KIND_AMALGAM_EVADE_DASH = 13;
        static final int KIND_AMALGAM_DEATH_COLLAPSE = 14;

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

    private record FirstPersonMouth(float tanX, float tanY, long tick) {
    }

    private record ThirdPersonMouth(float x0, float y0, float z0, float x1, float y1, float z1, long tick) {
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
