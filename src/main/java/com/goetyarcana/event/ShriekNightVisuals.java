package com.goetyarcana.event;

/**
 * 尖啸之夜（Shriek Night）双端桥接接口。
 *
 * <p>本类严禁引用任何客户端类或渲染包，供服务端逻辑与网络收包层安全依赖。
 * 客户端渲染器 {@code ShriekNightFX} 在客户端启动阶段注册自身回调。
 */
public final class ShriekNightVisuals {

    /** 祭坛点火仪式默认持续时长（5 秒 = 100 ticks）。 */
    public static final int DEFAULT_ALTAR_RITUAL_TICKS = 100;

    /** 祭坛点火视觉演出向周围玩家同步的最大半径（格）。 */
    public static final double RITUAL_SYNC_RANGE = 96.0D;

    /** 尖啸之夜状态同步接口（仅由客户端渲染器注册实现）。 */
    @FunctionalInterface
    public interface NightStateSink {
        void accept(boolean active, float intensity);
    }

    /** 祭坛召唤光柱/连线/音波环同步接口（仅由客户端渲染器注册实现）。 */
    @FunctionalInterface
    public interface AltarRitualSink {
        void spawn(double x, double y, double z, int durationTicks);
    }

    private static volatile NightStateSink nightStateSink;
    private static volatile AltarRitualSink altarRitualSink;

    private ShriekNightVisuals() {
    }

    /** 客户端渲染器注册状态接收回调。 */
    public static void bindNightStateSink(NightStateSink sink) {
        nightStateSink = sink;
    }

    /** 客户端渲染器注册祭坛仪式特效回调。 */
    public static void bindAltarRitualSink(AltarRitualSink sink) {
        altarRitualSink = sink;
    }

    /**
     * 在客户端收包线程（{@code enqueueWork}）内调用，平滑切换尖啸之夜夜空、幽青灵魂裂月与鬼雾。
     */
    public static void applyNightState(boolean active, float intensity) {
        NightStateSink sink = nightStateSink;
        if (sink != null) {
            sink.accept(active, intensity);
        }
    }

    /**
     * 在客户端收包线程（{@code enqueueWork}）内调用，在悲鸣石碑坐标 (x, y, z) 触发 5×5×4 祭坛能量汇流演出。
     */
    public static void triggerAltarRitual(double x, double y, double z, int durationTicks) {
        AltarRitualSink sink = altarRitualSink;
        if (sink != null) {
            sink.spawn(x, y, z, durationTicks);
        }
    }
}
