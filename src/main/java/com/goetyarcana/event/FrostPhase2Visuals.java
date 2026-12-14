package com.goetyarcana.event;

/**
 * 寒冷群系体系 Phase 2（霜陨聚晶、凛冬寒晶杖「永冬寒域」、永冬霜心坠、凛冬三附魔）双端共用桥。
 *
 * <p>严禁导入任何客户端图形包或底层渲染库；客户端由 {@code FrostPhase2FX} 在静态加载期绑定回调。</p>
 */
public final class FrostPhase2Visuals {

    @FunctionalInterface
    public interface RimefallCastSink {
        void accept(double x, double y, double z, boolean empowered);
    }

    @FunctionalInterface
    public interface RadiusBurstSink {
        void accept(double x, double y, double z, float radius);
    }

    @FunctionalInterface
    public interface DomainStartSink {
        void accept(int domainId, double x, double y, double z, float radius, int durationTicks);
    }

    @FunctionalInterface
    public interface DomainStopSink {
        void accept(int domainId);
    }

    @FunctionalInterface
    public interface WardPopSink {
        void accept(int entityId, double x, double y, double z, float radius);
    }

    @FunctionalInterface
    public interface PointSink {
        void accept(double x, double y, double z);
    }

    private static volatile RimefallCastSink rimefallCastSink;
    private static volatile RadiusBurstSink shatterBurstSink;
    private static volatile DomainStartSink domainStartSink;
    private static volatile DomainStopSink domainStopSink;
    private static volatile WardPopSink wardPopSink;
    private static volatile PointSink frostbrandHitSink;

    private FrostPhase2Visuals() {
    }

    public static void bindSinks(
            RimefallCastSink rimefallCast,
            RadiusBurstSink shatterBurst,
            DomainStartSink domainStart,
            DomainStopSink domainStop,
            WardPopSink wardPop,
            PointSink frostbrandHit
    ) {
        rimefallCastSink = rimefallCast;
        shatterBurstSink = shatterBurst;
        domainStartSink = domainStart;
        domainStopSink = domainStop;
        wardPopSink = wardPop;
        frostbrandHitSink = frostbrandHit;
    }

    public static void onRimefallCast(double x, double y, double z, boolean empowered) {
        RimefallCastSink sink = rimefallCastSink;
        if (sink != null) {
            sink.accept(x, y, z, empowered);
        }
    }

    public static void onShatterBurst(double x, double y, double z, float radius) {
        RadiusBurstSink sink = shatterBurstSink;
        if (sink != null) {
            sink.accept(x, y, z, radius);
        }
    }

    public static void onPermafrostDomainStart(int domainId, double x, double y, double z,
                                                float radius, int durationTicks) {
        DomainStartSink sink = domainStartSink;
        if (sink != null) {
            sink.accept(domainId, x, y, z, radius, durationTicks);
        }
    }

    public static void onPermafrostDomainStop(int domainId) {
        DomainStopSink sink = domainStopSink;
        if (sink != null) {
            sink.accept(domainId);
        }
    }

    public static void onEverwinterWardPop(int entityId, double x, double y, double z, float radius) {
        WardPopSink sink = wardPopSink;
        if (sink != null) {
            sink.accept(entityId, x, y, z, radius);
        }
    }

    public static void onFrostbrandHit(double x, double y, double z) {
        PointSink sink = frostbrandHitSink;
        if (sink != null) {
            sink.accept(x, y, z);
        }
    }
}
