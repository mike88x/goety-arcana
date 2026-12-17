package com.goetyarcana.event;

/**
 * 寒冷群系精英怪「凛冬霜巫（Rimecaster Lich）」与暴风雪天气双端共用桥接入口。
 *
 * <p>严禁导入任何客户端渲染包或底层图形库，
 * 供服务端状态机、实体 AI、物品技能与网络包安全调用；客户端由
 * {@code BlizzardWeatherFX} 与 {@code FrostEliteFX} 在静态初始化期绑定回调。</p>
 */
public final class FrostEliteVisuals {

    // -----------------------------------------------------------------------
    // 凛冬霜巫动作状态 ID
    // -----------------------------------------------------------------------

    /** 无特殊施法/演出动作（悬浮待机）。 */
    public static final int ACTION_NONE = 0;

    /** 破冰现身 + 冰盾逐片扣合开场演出（推荐 60 ticks / 3 秒，期间无敌）。 */
    public static final int ACTION_INTRO = 10;

    /** 技能 1：高空持续天降冰锥抬手引导。 */
    public static final int ACTION_CAST_ICICLE = 11;

    /** 技能 2：远距寒冰封路（顿杖在玩家退路/四周竖起临时玄冰壁柱）。 */
    public static final int ACTION_CAST_ICE_WALL = 12;

    /** 技能 3：极寒雪球三连/巨型滚雪球。 */
    public static final int ACTION_CAST_FROST_ORB = 13;

    /** 技能 4：追踪地面冰刺突袭。 */
    public static final int ACTION_CAST_GLACIER_SPIKE = 14;

    /** 技能 5：暴雪唤灵（召唤 Goety 冰霜系仆从）。 */
    public static final int ACTION_CAST_SUMMON = 15;

    /** 冰盾被击破后的大硬直易伤窗口（推荐 40 ticks / 2 秒）。 */
    public static final int ACTION_SHIELD_STAGGER = 16;

    /** 专属死亡临别冰锥暴雨绝唱演出（推荐 200 ticks / 10 秒后执行正式死亡掉落与 discard）。 */
    public static final int ACTION_DYING = 17;

    /** 半血二阶段飞升展环觉醒演出（推荐 70 ticks / 3.5 秒，期间无敌）。 */
    public static final int ACTION_PHASE2_ASCEND = 18;

    /** 近身法杖肘击/横扫强制击退（推荐 14 ticks / 0.7 秒）。 */
    public static final int ACTION_STAFF_SHOVE = 19;

    // -----------------------------------------------------------------------
    // 双端 Sink 接口定义
    // -----------------------------------------------------------------------

    @FunctionalInterface
    public interface BlizzardStateSink {
        void accept(boolean active, float intensity, boolean bossLocked);
    }

    @FunctionalInterface
    public interface LichStateSink {
        void accept(int entityId, int actionId, int actionTick, int actionDuration,
                    float hpRatio, float shieldRatio, boolean shieldActive, boolean phase2, int ttl);
    }

    @FunctionalInterface
    public interface PointSink {
        void accept(double x, double y, double z);
    }

    @FunctionalInterface
    public interface EntityPointSink {
        void accept(int entityId, double x, double y, double z);
    }

    @FunctionalInterface
    public interface TelegraphSink {
        void accept(double x, double y, double z, float radius, int delayTicks);
    }

    @FunctionalInterface
    public interface IceWallSink {
        void accept(double x, double y, double z, float yawDeg, int lifeTicks);
    }

    private static volatile BlizzardStateSink blizzardStateSink;
    private static volatile LichStateSink lichStateSink;
    private static volatile PointSink rimeCallerSink;
    private static volatile EntityPointSink introBurstSink;
    private static volatile EntityPointSink shieldDeflectSink;
    private static volatile EntityPointSink shieldBreakSink;
    private static volatile TelegraphSink icicleTelegraphSink;
    private static volatile PointSink icicleImpactSink;
    private static volatile IceWallSink iceWallRiseSink;
    private static volatile PointSink glacierSpikeEruptSink;
    private static volatile TelegraphSink summonCircleSink;
    private static volatile EntityPointSink deathShatterSink;

    private FrostEliteVisuals() {
    }

    public static void bindBlizzardSink(BlizzardStateSink sink) {
        blizzardStateSink = sink;
    }

    public static void bindFrostEliteSinks(
            LichStateSink lichSync,
            PointSink rimeCaller,
            EntityPointSink introBurst,
            EntityPointSink shieldDeflect,
            EntityPointSink shieldBreak,
            TelegraphSink icicleTelegraph,
            PointSink icicleImpact,
            IceWallSink iceWallRise,
            PointSink glacierSpikeErupt,
            TelegraphSink summonCircle,
            EntityPointSink deathShatter
    ) {
        lichStateSink = lichSync;
        rimeCallerSink = rimeCaller;
        introBurstSink = introBurst;
        shieldDeflectSink = shieldDeflect;
        shieldBreakSink = shieldBreak;
        icicleTelegraphSink = icicleTelegraph;
        icicleImpactSink = icicleImpact;
        iceWallRiseSink = iceWallRise;
        glacierSpikeEruptSink = glacierSpikeErupt;
        summonCircleSink = summonCircle;
        deathShatterSink = deathShatter;
    }

    public static void syncBlizzardState(boolean active, float intensity, boolean bossLocked) {
        BlizzardStateSink sink = blizzardStateSink;
        if (sink != null) {
            sink.accept(active, intensity, bossLocked);
        }
    }

    public static void syncLichState(int entityId, int actionId, int actionTick, int actionDuration,
                                     float hpRatio, float shieldRatio, boolean shieldActive,
                                     boolean phase2, int ttl) {
        LichStateSink sink = lichStateSink;
        if (sink != null) {
            sink.accept(entityId, actionId, actionTick, actionDuration,
                    hpRatio, shieldRatio, shieldActive, phase2, ttl);
        }
    }

    public static void onRimeCallerActivate(double x, double y, double z) {
        PointSink sink = rimeCallerSink;
        if (sink != null) {
            sink.accept(x, y, z);
        }
    }

    public static void onIntroBurst(int entityId, double x, double y, double z) {
        EntityPointSink sink = introBurstSink;
        if (sink != null) {
            sink.accept(entityId, x, y, z);
        }
    }

    public static void onShieldDeflect(int entityId, double hitX, double hitY, double hitZ) {
        EntityPointSink sink = shieldDeflectSink;
        if (sink != null) {
            sink.accept(entityId, hitX, hitY, hitZ);
        }
    }

    public static void onShieldBreak(int entityId, double x, double y, double z) {
        EntityPointSink sink = shieldBreakSink;
        if (sink != null) {
            sink.accept(entityId, x, y, z);
        }
    }

    public static void onIcicleTelegraph(double x, double y, double z, float radius, int delayTicks) {
        TelegraphSink sink = icicleTelegraphSink;
        if (sink != null) {
            sink.accept(x, y, z, radius, delayTicks);
        }
    }

    public static void onIcicleImpact(double x, double y, double z) {
        PointSink sink = icicleImpactSink;
        if (sink != null) {
            sink.accept(x, y, z);
        }
    }

    public static void onIceWallRise(double x, double y, double z, float yawDeg, int lifeTicks) {
        IceWallSink sink = iceWallRiseSink;
        if (sink != null) {
            sink.accept(x, y, z, yawDeg, lifeTicks);
        }
    }

    public static void onGlacierSpikeErupt(double x, double y, double z) {
        PointSink sink = glacierSpikeEruptSink;
        if (sink != null) {
            sink.accept(x, y, z);
        }
    }

    public static void onSummonCircle(double x, double y, double z, float radius, int durationTicks) {
        TelegraphSink sink = summonCircleSink;
        if (sink != null) {
            sink.accept(x, y, z, radius, durationTicks);
        }
    }

    public static void onDeathShatter(int entityId, double x, double y, double z) {
        EntityPointSink sink = deathShatterSink;
        if (sink != null) {
            sink.accept(entityId, x, y, z);
        }
    }
}
