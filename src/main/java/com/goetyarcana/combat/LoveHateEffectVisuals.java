package com.goetyarcana.combat;

/**
 * 成对药水效果「爱既是恨 / 恨既是爱」服务端与网络同步共用视觉常量与工具类。
 * <p>零客户端类引用，可安全在公共/服务端事件类中直接调用。</p>
 */
public final class LoveHateEffectVisuals {

    /** 爆发类型：回血转化为自身伤害（爱既是恨）。 */
    public static final int BURST_LOVE_TO_HATE = 0;

    /** 爆发类型：受到伤害转化为自身回血（恨既是爱）。 */
    public static final int BURST_HATE_TO_LOVE = 1;

    /** 常驻环身与触发爆发向附近玩家同步的推荐视野半径（格）。 */
    public static final double SYNC_RADIUS = 48.0D;

    /** 同实体触发 S2C 爆发特效的最小间隔 tick，防止高频生命恢复/岩浆每 tick 刷屏。 */
    public static final int MIN_BURST_INTERVAL_TICKS = 2;

    private LoveHateEffectVisuals() {
    }

    /**
     * 将原始回血或减伤数值收敛为稳定的视觉强度标量，避免个别模组传递 {@code 9999F} 满血数值时
     * 让客户端 3D 特效无限放大。
     */
    public static float clampVisualAmount(float rawAmount) {
        if (!Float.isFinite(rawAmount) || rawAmount <= 0.0F) {
            return 0.5F;
        }
        return Math.max(0.5F, Math.min(200.0F, rawAmount));
    }
}
