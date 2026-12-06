package com.goetyarcana;

/** 硫火暴雨（brimstone_rain_focus）的数值。 */
public final class BrimstoneRainBalance {

    /** 施法消耗灵魂。 */
    public static final int SOUL_COST = 120;
    /** 吟唱 5 秒（100 tick）。 */
    public static final int CAST_DURATION = 100;
    /** 冷却 20 秒。 */
    public static final int COOLDOWN = 400;

    /** 单发基础伤害；不洁套装（狱火）提升。 */
    public static final float DAMAGE = 7.0F;
    public static final float UNHOLY_DAMAGE = 12.0F;

    /** 常态一次齐射的弹数范围。 */
    public static final int MIN_FIREBALLS = 10;
    public static final int MAX_FIREBALLS = 15;
    /** 不洁套（狱火形态）一次齐射的弹数范围。 */
    public static final int UNHOLY_MIN_FIREBALLS = 15;
    public static final int UNHOLY_MAX_FIREBALLS = 20;

    /** 火柱持续时间与范围（3×3）。 */
    public static final int PILLAR_TICKS = 100;
    public static final float PILLAR_RADIUS = 1.5F;

    private BrimstoneRainBalance() {
    }
}
