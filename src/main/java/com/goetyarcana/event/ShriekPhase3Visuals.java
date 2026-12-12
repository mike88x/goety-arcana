package com.goetyarcana.event;

/**
 * 尖啸之夜 Phase 3（限定精英怪「尖啸拼骸」+ 异形活体武器「骸啸裂颚」）双端共用桥接常量与静态入口。
 *
 * <p>本类严禁引用任何客户端渲染类或底层图形库，
 * 供服务端实体 AI、物品技能与网络同步包安全调用；客户端由 {@code ShriekPhase3FX} 在静态初始化阶段绑定回调。</p>
 */
public final class ShriekPhase3Visuals {

    // -----------------------------------------------------------------------
    // 精英怪「尖啸拼骸（Shriek Amalgam）」动作状态 ID
    // -----------------------------------------------------------------------

    /** 无活跃 Phase 3 动作。 */
    public static final int ACTION_AMALGAM_NONE = 0;

    /** 1B 三怪撕裂现场拼接开场动画（推荐 60 ticks / 3 秒，期间无敌定身）。 */
    public static final int ACTION_AMALGAM_INTRO_ASSEMBLE = 10;

    /** 预留技能槽 1：右虚空重甲三爪巨刃蓄力横劈。 */
    public static final int ACTION_AMALGAM_CLAW_CLEAVE = 11;

    /** 预留技能槽 2：左巨型幽青魂火提灯重砸震地。 */
    public static final int ACTION_AMALGAM_LANTERN_SLAM = 12;

    /** 预留技能槽 3：胸口 6 根暗铁肋笼撑开露出内嵌核心蓄力爆发。 */
    public static final int ACTION_AMALGAM_CORE_BURST = 13;

    /** 预留技能槽 4：右肩潜猎三眼副颅前探张颌撕咬。 */
    public static final int ACTION_AMALGAM_SUBHEAD_BITE = 14;

    // -----------------------------------------------------------------------
    // 异形武器「骸啸裂颚（Shriekmaw）」形态状态 ID（供 NBT / 同步包使用）
    // -----------------------------------------------------------------------

    /** 常态收束骨刃（待机活体呼吸）。 */
    public static final int WEAPON_STATE_IDLE = 0;

    /** 左键：断面蛇腹鞭刃（5.5 格长距伸展抽击）。 */
    public static final int WEAPON_STATE_WHIP = 1;

    /** 短按右键：反折骸骨臂炮（套紧前臂发射声波弹/反噬炮）。 */
    public static final int WEAPON_STATE_CANNON = 2;

    /** 长按右键：可移动肋骨魂盾（6 肋展开 + 六角魂膜）。 */
    public static final int WEAPON_STATE_SHIELD = 3;

    /** 举盾点左键：尖锥魂盾冲撞（前凸撞角高速突进）。 */
    public static final int WEAPON_STATE_BASH = 4;

    @FunctionalInterface
    public interface AmalgamIntroSink {
        /**
         * 触发精英怪 1B 拼装开场演出（最多 3 个献祭源点，未传或不足 3 个的位置自动转为虚空裂隙补位）。
         */
        void accept(int entityId, double ex, double ey, double ez,
                    int durationTicks,
                    double s1x, double s1y, double s1z, boolean hasS1,
                    double s2x, double s2y, double s2z, boolean hasS2,
                    double s3x, double s3y, double s3z, boolean hasS3);
    }

    @FunctionalInterface
    public interface AmalgamActionSink {
        void accept(int entityId, int actionType, int durationTicks);
    }

    @FunctionalInterface
    public interface BossBannerSink {
        void accept(int entityId, float hpRatio, float shieldRatio, boolean showIntroBanner, int ttlTicks);
    }

    @FunctionalInterface
    public interface WeaponTriggerSink {
        void accept(int playerEntityId, int weaponState,
                    double ox, double oy, double oz,
                    double dx, double dy, double dz,
                    boolean parryCharged, int durationTicks);
    }

    private static volatile AmalgamIntroSink amalgamIntroSink =
            (id, ex, ey, ez, dur, s1x, s1y, s1z, h1, s2x, s2y, s2z, h2, s3x, s3y, s3z, h3) -> {
            };
    private static volatile AmalgamActionSink amalgamActionSink = (id, act, dur) -> {
    };
    private static volatile BossBannerSink bossBannerSink = (id, hp, sh, intro, ttl) -> {
    };
    private static volatile WeaponTriggerSink weaponTriggerSink = (pid, st, ox, oy, oz, dx, dy, dz, chg, dur) -> {
    };

    private ShriekPhase3Visuals() {
    }

    public static void bindClientSinks(AmalgamIntroSink introSink,
                                       AmalgamActionSink actionSink,
                                       BossBannerSink bannerSink,
                                       WeaponTriggerSink weaponSink) {
        if (introSink != null) {
            amalgamIntroSink = introSink;
        }
        if (actionSink != null) {
            amalgamActionSink = actionSink;
        }
        if (bannerSink != null) {
            bossBannerSink = bannerSink;
        }
        if (weaponSink != null) {
            weaponTriggerSink = weaponSink;
        }
    }

    /**
     * 触发精英怪 1B 开场拼装动画（纯虚空 3 裂隙补位简版）。
     */
    public static void triggerAmalgamIntro(int entityId, double ex, double ey, double ez, int durationTicks) {
        amalgamIntroSink.accept(entityId, ex, ey, ez, durationTicks,
                0.0D, 0.0D, 0.0D, false,
                0.0D, 0.0D, 0.0D, false,
                0.0D, 0.0D, 0.0D, false);
    }

    /**
     * 触发精英怪 1B 开场拼装动画（支持传入最多 3 只被献祭真实小怪的世界坐标）。
     */
    public static void triggerAmalgamIntroSacrifice(int entityId, double ex, double ey, double ez, int durationTicks,
                                                    double s1x, double s1y, double s1z, boolean hasS1,
                                                    double s2x, double s2y, double s2z, boolean hasS2,
                                                    double s3x, double s3y, double s3z, boolean hasS3) {
        amalgamIntroSink.accept(entityId, ex, ey, ez, durationTicks,
                s1x, s1y, s1z, hasS1,
                s2x, s2y, s2z, hasS2,
                s3x, s3y, s3z, hasS3);
    }

    /** 触发精英怪常规技能前摇/演出动作。 */
    public static void triggerAmalgamAction(int entityId, int actionType, int durationTicks) {
        amalgamActionSink.accept(entityId, actionType, durationTicks);
    }

    /** 更新顶部方案 B 电影横幅 Boss/精英血条（ttlTicks <= 0 时关闭）。 */
    public static void updateBossBanner(int entityId, float hpRatio, float shieldRatio,
                                        boolean showIntroBanner, int ttlTicks) {
        bossBannerSink.accept(entityId, hpRatio, shieldRatio, showIntroBanner, ttlTicks);
    }

    /** 立即隐藏顶部电影横幅 HUD。 */
    public static void clearBossBanner(int entityId) {
        bossBannerSink.accept(entityId, 0.0F, 0.0F, false, 0);
    }

    /** 触发「骸啸裂颚」左键断面蛇腹鞭刃伸展与 5.5 格破空斩弧。 */
    public static void triggerShriekmawWhip(int playerEntityId,
                                            double ox, double oy, double oz,
                                            double dirX, double dirY, double dirZ,
                                            boolean parryCharged) {
        weaponTriggerSink.accept(playerEntityId, WEAPON_STATE_WHIP, ox, oy, oz, dirX, dirY, dirZ, parryCharged, 8);
    }

    /** 触发「骸啸裂颚」短按右键反折骸骨臂炮开火并维持套臂姿态（24 ticks）。 */
    public static void triggerShriekmawCannon(int playerEntityId,
                                              double ox, double oy, double oz,
                                              double dirX, double dirY, double dirZ,
                                              boolean parryCharged) {
        weaponTriggerSink.accept(playerEntityId, WEAPON_STATE_CANNON, ox, oy, oz, dirX, dirY, dirZ, parryCharged, 24);
    }

    /** 触发「骸啸裂颚」举盾左键尖锥魂盾冲撞。 */
    public static void triggerShriekmawBash(int playerEntityId,
                                            double ox, double oy, double oz,
                                            double dirX, double dirY, double dirZ,
                                            boolean parryCharged, int bashTicks) {
        weaponTriggerSink.accept(playerEntityId, WEAPON_STATE_BASH, ox, oy, oz, dirX, dirY, dirZ, parryCharged, bashTicks);
    }

    /** 同步持续持盾/充能状态。 */
    public static void syncShriekmawState(int playerEntityId, int weaponState, boolean parryCharged, int durationTicks) {
        weaponTriggerSink.accept(playerEntityId, weaponState, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 1.0D, parryCharged, durationTicks);
    }
}
