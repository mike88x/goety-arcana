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

    /** 技能槽 1：右虚空重甲三爪巨刃蓄力横劈。 */
    public static final int ACTION_AMALGAM_CLAW_CLEAVE = 11;

    /** 技能槽 2：左巨型幽青魂火提灯重砸震地。 */
    public static final int ACTION_AMALGAM_LANTERN_SLAM = 12;

    /** 技能槽 3：胸口 6 根暗铁肋笼撑开露出内嵌核心蓄力爆发。 */
    public static final int ACTION_AMALGAM_CORE_BURST = 13;

    /** 技能槽 4：右肩潜猎三眼副颅前探张颌撕咬。 */
    public static final int ACTION_AMALGAM_SUBHEAD_BITE = 14;

    /** 技能槽 5（V2 新增）：右肩三眼副颅昂首张颌发射远程虚空尖啸音爆。 */
    public static final int ACTION_AMALGAM_VOID_SCREAM = 15;

    /** 技能槽 6（V2 新增）：胸口核心蓄力被打断后的破核硬直跪颤态。 */
    public static final int ACTION_AMALGAM_CORE_STAGGER = 16;

    /** 技能槽 7（V19 新增）：伸展巨爪·钩拉横斩（中近距抓取拉人+横劈）。 */
    public static final int ACTION_AMALGAM_CLAW_GRAB = 17;

    /** 技能槽 8（V19 新增）：左臂高举提灯唤灵·召 6 秒无敌幻影小怪。 */
    public static final int ACTION_AMALGAM_LANTERN_SUMMON = 18;

    /** 技能槽 9（V19 新增）：33% 破笼裸核持续扫射激光（可破核打断）。 */
    public static final int ACTION_AMALGAM_CORE_LASER = 19;

    /** 技能槽 10（V19 新增）：66%/33% 破钉锁血 7 秒无敌转阶段。 */
    public static final int ACTION_AMALGAM_PHASE_LOCK = 20;

    /** 技能槽 11（V19 新增）：精明 AI 侧滑幽步闪避。 */
    public static final int ACTION_AMALGAM_EVADE = 21;

    /** 技能槽 12（V19 新增）：精明 AI 低伏蓄势暗影突袭。 */
    public static final int ACTION_AMALGAM_AMBUSH = 22;

    /** 技能槽 13（V20 新增）：55 ticks 独立死亡崩塌演出（骨架崩解 + 核心熄灭 + 魂灰消散）。 */
    public static final int ACTION_AMALGAM_DEATH = 23;

    // -----------------------------------------------------------------------
    // 精英怪 1B 献祭血统 ID（V2 新增，用于血条徽章与 AI 偏科视觉化）
    // -----------------------------------------------------------------------

    /** 未定性 / 纯虚空补位。 */
    public static final int LINEAGE_NONE = 0;

    /** 幽鸣血统（献祭幽鸣怨灵偏多）。 */
    public static final int LINEAGE_WRAITH = 1;

    /** 镇魂血统（献祭提灯招魂俑偏多）。 */
    public static final int LINEAGE_LANTERN = 2;

    /** 噬裂血统（献祭裂隙潜猎者偏多）。 */
    public static final int LINEAGE_STALKER = 3;

    /** 三渊畸变（三种 2B 专属小怪各献祭一只，完美融合）。 */
    public static final int LINEAGE_TRINITY = 4;

    // -----------------------------------------------------------------------
    // 精英怪世界 3D 特效类型 ID（V2 新增）
    // -----------------------------------------------------------------------

    public static final int AMALGAM_FX_LANTERN_SLAM = 1;
    public static final int AMALGAM_FX_CORE_CHARGE = 2;
    public static final int AMALGAM_FX_CORE_BURST = 3;
    public static final int AMALGAM_FX_CORE_BREAK = 4;
    public static final int AMALGAM_FX_VOID_SCREAM = 5;
    public static final int AMALGAM_FX_RIVET_SNAP = 6;
    public static final int AMALGAM_FX_CLAW_GRAB = 7;
    public static final int AMALGAM_FX_LANTERN_SUMMON = 8;
    public static final int AMALGAM_FX_CORE_LASER = 9;
    public static final int AMALGAM_FX_PHASE_SHIELD = 10;
    public static final int AMALGAM_FX_EVADE_DASH = 11;
    public static final int AMALGAM_FX_DEATH_COLLAPSE = 12;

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

    /** 重炮弹命中目标或撞墙时的轰爆 3D 冲击波（V5 新增）。 */
    public static final int WEAPON_STATE_CANNON_IMPACT = 5;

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
    public interface BossBannerExSink {
        void accept(int entityId, float hpRatio, float shieldRatio,
                    int lineage, boolean coreExposed, boolean coreCharging,
                    boolean showIntroBanner, int ttlTicks);
    }

    @FunctionalInterface
    public interface AmalgamWorldFxSink {
        void accept(int entityId, int fxKind,
                    double x, double y, double z,
                    double dx, double dy, double dz);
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
    private static volatile BossBannerExSink bossBannerExSink = null;
    private static volatile AmalgamWorldFxSink amalgamWorldFxSink =
            (id, kind, x, y, z, dx, dy, dz) -> {
            };
    private static volatile WeaponTriggerSink weaponTriggerSink =
            (pid, st, ox, oy, oz, dx, dy, dz, chg, dur) -> {
            };

    private ShriekPhase3Visuals() {
    }

    /** 兼容 V1 的 4 参数客户端回调绑定。 */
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

    /** V2 增强版 6 参数客户端回调绑定（同时保留 V1 兼容通道）。 */
    public static void bindClientSinksEx(AmalgamIntroSink introSink,
                                         AmalgamActionSink actionSink,
                                         BossBannerSink bannerSink,
                                         BossBannerExSink bannerExSink,
                                         AmalgamWorldFxSink worldFxSink,
                                         WeaponTriggerSink weaponSink) {
        bindClientSinks(introSink, actionSink, bannerSink, weaponSink);
        if (bannerExSink != null) {
            bossBannerExSink = bannerExSink;
        }
        if (worldFxSink != null) {
            amalgamWorldFxSink = worldFxSink;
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

    /** V2 新增：触发精英怪技能世界 3D 特效（砸地波/蓄力聚能/爆核波/破核星爆/尖啸音爆）。 */
    public static void triggerAmalgamWorldFx(int entityId, int fxKind,
                                             double x, double y, double z,
                                             double dx, double dy, double dz) {
        amalgamWorldFxSink.accept(entityId, fxKind, x, y, z, dx, dy, dz);
    }

    /**
     * 更新顶部方案 B 电影横幅 Boss/精英血条（V1 兼容入口：自动按 {@code hpRatio <= 0.33F} 开启裸核态）。
     */
    public static void updateBossBanner(int entityId, float hpRatio, float shieldRatio,
                                        boolean showIntroBanner, int ttlTicks) {
        BossBannerExSink exSink = bossBannerExSink;
        if (exSink != null) {
            exSink.accept(entityId, hpRatio, shieldRatio, LINEAGE_NONE,
                    hpRatio <= 0.33F, false, showIntroBanner, ttlTicks);
        } else {
            bossBannerSink.accept(entityId, hpRatio, shieldRatio, showIntroBanner, ttlTicks);
        }
    }

    /**
     * V2 增强版顶部三段暗金铆钉「缝合器官血条」更新入口，支持献祭血统徽章、33% 破笼裸核与破核蓄力提示。
     */
    public static void updateBossBannerEx(int entityId, float hpRatio, float shieldRatio,
                                          int lineage, boolean coreExposed, boolean coreCharging,
                                          boolean showIntroBanner, int ttlTicks) {
        BossBannerExSink exSink = bossBannerExSink;
        if (exSink != null) {
            exSink.accept(entityId, hpRatio, shieldRatio, lineage, coreExposed, coreCharging, showIntroBanner, ttlTicks);
        } else {
            bossBannerSink.accept(entityId, hpRatio, shieldRatio, showIntroBanner, ttlTicks);
        }
    }

    /** 立即隐藏顶部电影横幅 HUD。 */
    public static void clearBossBanner(int entityId) {
        BossBannerExSink exSink = bossBannerExSink;
        if (exSink != null) {
            exSink.accept(entityId, 0.0F, 0.0F, LINEAGE_NONE, false, false, false, 0);
        }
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

    /** 触发「骸啸裂颚」重炮弹命中目标或撞墙时的轰爆 3D 冲击波与低频爆炸音效（V5 新增）。 */
    public static void triggerShriekmawCannonImpact(int shooterEntityId,
                                                    double x, double y, double z,
                                                    boolean parryCharged) {
        weaponTriggerSink.accept(shooterEntityId, WEAPON_STATE_CANNON_IMPACT, x, y, z,
                0.0D, 1.0D, 0.0D, parryCharged, parryCharged ? 20 : 15);
    }
}
