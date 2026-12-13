package com.goetyarcana.event;

/**
 * 尖啸之夜 Phase 4（月下祭坛缝合铸造「骸啸裂颚」+ 死灵派系「蚀鸣共振聚晶」）双端共用桥接入口。
 *
 * <p>本类严禁引用任何客户端渲染类或底层图形库，供服务端区块事件、实体交互与法术安全调用；
 * 客户端由 {@code ShriekPhase4FX} 在加载阶段绑定全部渲染与音效回调。</p>
 */
public final class ShriekPhase4Visuals {

    /** 尖啸祭坛·月下缝合铸造「骸啸裂颚」标准演出时长（80 ticks = 4 秒）。 */
    public static final int DEFAULT_MOON_FORGE_TICKS = 80;

    /** 蚀鸣共振聚晶「蚀鸣印记」默认持续时长（100 ticks = 5 秒）。 */
    public static final int DEFAULT_ECHO_MARK_TICKS = 100;

    /** 死灵法杖强化「持续蚀鸣死光」默认心跳保活时间（6 ticks）。 */
    public static final int DEFAULT_BEAM_TTL_TICKS = 6;

    /** 止夜阻断剂「静谧镇夜瓶」消音穹波默认演出时长（36 ticks）。 */
    public static final int DEFAULT_NIGHTQUELL_TICKS = 36;

    @FunctionalInterface
    public interface MoonForgeSink {
        void accept(double x, double y, double z, int durationTicks);
    }

    @FunctionalInterface
    public interface ResonantWaveSink {
        void accept(int casterId, double ox, double oy, double oz,
                    double dx, double dy, double dz, double range, boolean empowered);
    }

    @FunctionalInterface
    public interface EchoMarkSink {
        void accept(int entityId, int durationTicks);
    }

    @FunctionalInterface
    public interface EchoChainSink {
        void accept(double sx, double sy, double sz,
                    double tx, double ty, double tz, boolean detonation);
    }

    @FunctionalInterface
    public interface ResonantBeamSink {
        void accept(int casterId, double ox, double oy, double oz,
                    double ex, double ey, double ez, boolean shriekNight, int ttlTicks);
    }

    @FunctionalInterface
    public interface NightquellDomeSink {
        void accept(double x, double y, double z, boolean dispelledNight);
    }

    private static volatile MoonForgeSink moonForgeSink;
    private static volatile ResonantWaveSink resonantWaveSink;
    private static volatile EchoMarkSink echoMarkSink;
    private static volatile EchoChainSink echoChainSink;
    private static volatile ResonantBeamSink resonantBeamSink;
    private static volatile NightquellDomeSink nightquellDomeSink;

    private ShriekPhase4Visuals() {
    }

    public static void bindClientSinks(MoonForgeSink moonForge,
                                       ResonantWaveSink resonantWave,
                                       EchoMarkSink echoMark,
                                       EchoChainSink echoChain) {
        moonForgeSink = moonForge;
        resonantWaveSink = resonantWave;
        echoMarkSink = echoMark;
        echoChainSink = echoChain;
    }

    public static void bindBeamSink(ResonantBeamSink beamSink) {
        resonantBeamSink = beamSink;
    }

    public static void bindNightquellSink(NightquellDomeSink domeSink) {
        nightquellDomeSink = domeSink;
    }

    public static void clearClientSinks() {
        moonForgeSink = null;
        resonantWaveSink = null;
        echoMarkSink = null;
        echoChainSink = null;
        resonantBeamSink = null;
        nightquellDomeSink = null;
    }

    /** 触发悲鸣石碑「尖啸祭坛 · 月下缝合」3D 光柱、魂锁丝线与半空重铸演出。 */
    public static void triggerAltarMoonForge(double x, double y, double z, int durationTicks) {
        MoonForgeSink sink = moonForgeSink;
        if (sink != null) {
            sink.accept(x, y, z, Math.max(20, durationTicks));
        }
    }

    /** 触发「蚀鸣共振聚晶」穿墙幽青音爆锥波特效与音效。 */
    public static void triggerResonantWave(int casterId, double ox, double oy, double oz,
                                           double dx, double dy, double dz,
                                           double range, boolean empowered) {
        ResonantWaveSink sink = resonantWaveSink;
        if (sink != null) {
            sink.accept(casterId, ox, oy, oz, dx, dy, dz, range, empowered);
        }
    }

    /** 同步目标身上的「蚀鸣印记」持续时长（传 0 表示立即清除）。 */
    public static void syncEchoMark(int entityId, int durationTicks) {
        EchoMarkSink sink = echoMarkSink;
        if (sink != null) {
            sink.accept(entityId, Math.max(0, durationTicks));
        }
    }

    /** 触发「二次回声连锁震荡」爆裂冲击波与锯齿电弧。 */
    public static void triggerEchoChain(double sx, double sy, double sz,
                                        double tx, double ty, double tz, boolean detonation) {
        EchoChainSink sink = echoChainSink;
        if (sink != null) {
            sink.accept(sx, sy, sz, tx, ty, tz, detonation);
        }
    }

    /** 刷新死灵法杖强化「持续蚀鸣死光」的心跳位置（ttlTicks <= 0 表示主动提前收束）。 */
    public static void syncResonantBeam(int casterId, double ox, double oy, double oz,
                                        double ex, double ey, double ez,
                                        boolean shriekNight, int ttlTicks) {
        ResonantBeamSink sink = resonantBeamSink;
        if (sink != null) {
            sink.accept(casterId, ox, oy, oz, ex, ey, ez, shriekNight, ttlTicks);
        }
    }

    /** 触发止夜阻断剂「静谧镇夜瓶」柔和消音穹波特效与静谧钟鸣音效。 */
    public static void triggerNightquellDome(double x, double y, double z, boolean dispelledNight) {
        NightquellDomeSink sink = nightquellDomeSink;
        if (sink != null) {
            sink.accept(x, y, z, dispelledNight);
        }
    }
}
