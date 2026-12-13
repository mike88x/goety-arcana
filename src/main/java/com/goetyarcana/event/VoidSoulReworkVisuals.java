package com.goetyarcana.event;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「虚空套 & 灵魂套体系加强」双端零耦合视觉/音效桥接入口。
 *
 * <p>本类严禁引用任何客户端渲染或图形库类（无 {@code net.minecraft.client.*}、无 {@code com.mojang.blaze3d.*}），
 * 供服务端事件、实体及网络收包安全调用；客户端加载阶段由 {@code VoidSoulReworkFX} 与 {@code ArmorSubSkillHud}
 * 自动绑定真实渲染、音效与按键发送回调。</p>
 */
public final class VoidSoulReworkVisuals {

    /** 俯冲蓄势心跳 默认保活时间（tick）。 */
    public static final int DEFAULT_DIVE_CHARGE_TTL_TICKS = 6;
    /** 虚空疾行相位状态心跳 默认保活时间（tick）。 */
    public static final int DEFAULT_VOID_PHASE_TTL_TICKS = 8;

    @FunctionalInterface
    public interface RiftStepSink {
        void accept(int playerId, double ox, double oy, double oz,
                    double dx, double dy, double dz, boolean inCollapse);
    }

    @FunctionalInterface
    public interface SoulAegisSink {
        void accept(int playerId, double x, double y, double z);
    }

    @FunctionalInterface
    public interface SoulAerialDashSink {
        void accept(int playerId, double x, double y, double z,
                    double vx, double vy, double vz);
    }

    @FunctionalInterface
    public interface DiveChargeSink {
        void accept(int playerId, boolean active, float intensity);
    }

    @FunctionalInterface
    public interface DiveShockwaveSink {
        void accept(double x, double y, double z, float radius, boolean airborneHit);
    }

    @FunctionalInterface
    public interface SoulArrowSplashSink {
        void accept(double x, double y, double z, boolean wrathEmpowered);
    }

    @FunctionalInterface
    public interface PhoenixSwoopSink {
        void accept(double x, double y, double z, float radius);
    }

    @FunctionalInterface
    public interface SoulFormRebirthSink {
        void accept(int playerId, double x, double y, double z);
    }

    @FunctionalInterface
    public interface VoidPhaseSink {
        void accept(int playerId, boolean active, float speedRatio);
    }

    @FunctionalInterface
    public interface SoulWingGuardBlockSink {
        void accept(int playerId, double x, double y, double z);
    }

    private static volatile RiftStepSink riftStepSink;
    private static volatile SoulAegisSink soulAegisSink;
    private static volatile SoulAerialDashSink soulAerialDashSink;
    private static volatile DiveChargeSink diveChargeSink;
    private static volatile DiveShockwaveSink diveShockwaveSink;
    private static volatile SoulArrowSplashSink soulArrowSplashSink;
    private static volatile PhoenixSwoopSink phoenixSwoopSink;
    private static volatile SoulFormRebirthSink soulFormRebirthSink;
    private static volatile VoidPhaseSink voidPhaseSink;
    private static volatile SoulWingGuardBlockSink soulWingGuardBlockSink;

    private static volatile Runnable subSkillCastSender;

    // 客户端 HUD 与动态灵魂心缓存（纯基础类型，服务端/客户端共用安全）
    private static volatile int subSkillCharges = 1;
    private static volatile int subSkillMaxCharges = 1;
    private static volatile int subSkillRemainingTicks = 0;
    private static volatile int subSkillTotalTicks = 1;

    private static final Map<Integer, Boolean> HARDENED_HEARTS = new ConcurrentHashMap<>();
    private static final Map<Integer, Float> SHIELD_PER_HEART = new ConcurrentHashMap<>();

    private VoidSoulReworkVisuals() {
    }

    public static void bindClientSinks(
            RiftStepSink riftStep,
            SoulAegisSink soulAegis,
            SoulAerialDashSink soulAerialDash,
            DiveChargeSink diveCharge,
            DiveShockwaveSink diveShockwave,
            SoulArrowSplashSink soulArrowSplash,
            PhoenixSwoopSink phoenixSwoop,
            SoulFormRebirthSink soulFormRebirth) {
        riftStepSink = riftStep;
        soulAegisSink = soulAegis;
        soulAerialDashSink = soulAerialDash;
        diveChargeSink = diveCharge;
        diveShockwaveSink = diveShockwave;
        soulArrowSplashSink = soulArrowSplash;
        phoenixSwoopSink = phoenixSwoop;
        soulFormRebirthSink = soulFormRebirth;
    }

    /** 注册 V1.1 扩展视觉回调（虚空相位遁隐与光翼冲刺免伤护膜）。 */
    public static void bindExtendedSinks(VoidPhaseSink voidPhase, SoulWingGuardBlockSink wingGuardBlock) {
        voidPhaseSink = voidPhase;
        soulWingGuardBlockSink = wingGuardBlock;
    }

    public static void clearClientSinks() {
        riftStepSink = null;
        soulAegisSink = null;
        soulAerialDashSink = null;
        diveChargeSink = null;
        diveShockwaveSink = null;
        soulArrowSplashSink = null;
        phoenixSwoopSink = null;
        soulFormRebirthSink = null;
        voidPhaseSink = null;
        soulWingGuardBlockSink = null;
    }

    /** 客户端初始化时绑定 Left Alt 键副技发包回调（由 ModNetwork 注入）。 */
    public static void bindSubSkillSender(Runnable sender) {
        subSkillCastSender = sender;
    }

    /** 客户端按副技键（默认 Left Alt）时触发：向服务端发送副技施放请求（返回回调是否已就绪）。 */
    public static boolean requestSubSkillCast() {
        Runnable sender = subSkillCastSender;
        if (sender != null) {
            sender.run();
            return true;
        }
        return false;
    }

    /** 同步副技 HUD 状态（充能数、最大充能、当前冷却剩余 tick、单层总冷却 tick）。 */
    public static void syncSubSkillHud(int charges, int maxCharges, int remainingTicks, int totalTicks) {
        subSkillCharges = Math.max(0, charges);
        subSkillMaxCharges = Math.max(1, maxCharges);
        subSkillRemainingTicks = Math.max(0, remainingTicks);
        subSkillTotalTicks = Math.max(1, totalTicks);
    }

    public static int getSubSkillCharges() {
        return subSkillCharges;
    }

    public static int getSubSkillMaxCharges() {
        return subSkillMaxCharges;
    }

    public static int getSubSkillRemainingTicks() {
        return subSkillRemainingTicks;
    }

    public static int getSubSkillTotalTicks() {
        return subSkillTotalTicks;
    }

    /** 同步实体的灵魂心是否处于「凝实高盾」状态及单心抵伤值。 */
    public static void syncHardenedHearts(int entityId, boolean hardened, float shieldPerHeart) {
        HARDENED_HEARTS.put(entityId, hardened);
        SHIELD_PER_HEART.put(entityId, Math.max(1.0F, shieldPerHeart));
    }

    public static boolean isHardenedHearts(int entityId) {
        return Boolean.TRUE.equals(HARDENED_HEARTS.get(entityId));
    }

    public static float getShieldPerHeart(int entityId) {
        return SHIELD_PER_HEART.getOrDefault(entityId, 3.0F);
    }

    public static void clearClientCaches() {
        subSkillCharges = 1;
        subSkillMaxCharges = 1;
        subSkillRemainingTicks = 0;
        subSkillTotalTicks = 1;
        HARDENED_HEARTS.clear();
        SHIELD_PER_HEART.clear();
    }

    // ---------------------------------------------------------------- 特效触发入口

    /** 虚空套「裂界步」起点裂隙、空间折痕与落点星纹特效。 */
    public static void triggerRiftStep(int playerId, double ox, double oy, double oz,
                                       double dx, double dy, double dz, boolean inCollapse) {
        RiftStepSink sink = riftStepSink;
        if (sink != null) {
            sink.accept(playerId, ox, oy, oz, dx, dy, dz, inCollapse);
        }
    }

    /** 灵魂套地面副技「灵纱屏障」护罩与震退波纹特效。 */
    public static void triggerSoulAegis(int playerId, double x, double y, double z) {
        SoulAegisSink sink = soulAegisSink;
        if (sink != null) {
            sink.accept(playerId, x, y, z);
        }
    }

    /** 灵魂套空中副技「振翅闪避」光翼风切特效。 */
    public static void triggerSoulAerialDash(int playerId, double x, double y, double z,
                                             double vx, double vy, double vz) {
        SoulAerialDashSink sink = soulAerialDashSink;
        if (sink != null) {
            sink.accept(playerId, x, y, z, vx, vy, vz);
        }
    }

    /** 同步光翼俯冲音爆破风锥蓄势状态（每 2~3 tick 心跳刷新；取消或落地传 active=false）。 */
    public static void syncDiveCharge(int playerId, boolean active, float intensity) {
        DiveChargeSink sink = diveChargeSink;
        if (sink != null) {
            sink.accept(playerId, active, intensity);
        }
    }

    /** 触发光翼苍穹坠击 / 空中撞击的双层 3D 青蓝环形冲击波与飞羽气柱。 */
    public static void triggerDiveShockwave(double x, double y, double z, float radius, boolean airborneHit) {
        DiveShockwaveSink sink = diveShockwaveSink;
        if (sink != null) {
            sink.accept(x, y, z, radius, airborneHit);
        }
    }

    /** 触发灵魂箭命中 2.2 格青蓝灵波溅射特效。 */
    public static void triggerSoulArrowSplash(double x, double y, double z, boolean wrathEmpowered) {
        SoulArrowSplashSink sink = soulArrowSplashSink;
        if (sink != null) {
            sink.accept(x, y, z, wrathEmpowered);
        }
    }

    /** 触发灵魂凤凰俯冲 3.5 格青金灵魂火莲环特效。 */
    public static void triggerPhoenixSwoop(double x, double y, double z, float radius) {
        PhoenixSwoopSink sink = phoenixSwoopSink;
        if (sink != null) {
            sink.accept(x, y, z, radius);
        }
    }

    /** 触发灵魂形态「逆命涅槃」挣脱消散活命演出。 */
    public static void triggerSoulFormRebirth(int playerId, double x, double y, double z) {
        SoulFormRebirthSink sink = soulFormRebirthSink;
        if (sink != null) {
            sink.accept(playerId, x, y, z);
        }
    }

    /** 同步虚空套「虚空疾行 / 虚空状态」激活心跳与当前叠速比例（0..1）。 */
    public static void syncVoidPhase(int playerId, boolean active, float speedRatio) {
        VoidPhaseSink sink = voidPhaseSink;
        if (sink != null) {
            sink.accept(playerId, active, speedRatio);
        }
    }

    /** 触发灵魂套光翼冲刺/俯冲免疫伤害时的金青护膜格挡波纹。 */
    public static void triggerSoulWingGuardBlock(int playerId, double x, double y, double z) {
        SoulWingGuardBlockSink sink = soulWingGuardBlockSink;
        if (sink != null) {
            sink.accept(playerId, x, y, z);
        }
    }
}
