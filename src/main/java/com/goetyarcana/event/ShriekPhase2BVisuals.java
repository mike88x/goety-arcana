package com.goetyarcana.event;

/**
 * 尖啸之夜 Phase 2B（三只专属小怪 + 「魂啸狂暴 / 魂啸侵蚀」双状态）双端共用桥接常量与静态入口。
 *
 * <p>本类严禁引用任何客户端渲染类或底层图形库，
 * 供服务端逻辑与网络层安全调用；客户端渲染器 {@code ShriekPhase2BFX} 在静态初始化阶段绑定全部回调。</p>
 */
public final class ShriekPhase2BVisuals {

    /** 怪物常驻「魂啸狂暴」/「魂啸侵蚀」状态同步扫描与显示半径（格）。 */
    public static final double STATUS_SYNC_RADIUS = 48.0D;

    /** 默认客户端同步续期 TTL（tick），建议服务端每 10~15 ticks 续发一次。 */
    public static final int DEFAULT_STATUS_TTL_TICKS = 30;

    // -----------------------------------------------------------------------
    // 双专属状态位掩码（补足原版不向客户端同步非玩家实体 MobEffect 的问题）
    // -----------------------------------------------------------------------

    /** 无 Phase 2B 状态。 */
    public static final int MASK_NONE = 0;

    /** 实体携带「魂啸狂暴（Shriek Frenzy）」（下一次伤害 +200%，自身受 5% 反噬）。 */
    public static final int MASK_FRENZY = 1;

    /** 实体携带「魂啸侵蚀（Shriek Erosion）」（受伤加深 + 减速 + 治疗抑制）。 */
    public static final int MASK_EROSION = 2;

    // -----------------------------------------------------------------------
    // 瞬间爆发 / 技能事件类型
    // -----------------------------------------------------------------------

    /** 幽鸣怨灵：沿 (dx, dy, dz) 方向射出 3D 幽青尖啸声波脉冲环（dx/dy/dz 传目标点或归一化方向）。 */
    public static final int EVENT_WRAITH_SHRIEK_WAVE = 0;

    /** 提灯招魂俑：爆发回血/群体狂暴/裂隙续命的幽青铜钟脉冲环。 */
    public static final int EVENT_LANTERN_PULSE = 1;

    /** 裂隙潜猎者：一口吞噬残魂回血 + 狂化的漩涡吸扯与低吼。 */
    public static final int EVENT_STALKER_DEVOUR = 2;

    /** 「魂啸狂暴」+200% 蓄力重击命中瞬间爆发（炽紫电环 + 5% 反噬环 + 雷鸣紫电音）。 */
    public static final int EVENT_FRENZY_STRIKE = 3;

    /** 「魂啸侵蚀」挂上瞬间爆发（暗青碎心收缩环 + 寒骨侵蚀音）。 */
    public static final int EVENT_EROSION_APPLY = 4;

    /** 裂隙潜猎者高速扑击瞬间（炽紫/幽青残影冲刺环 + 撕风嘶鸣）。 */
    public static final int EVENT_STALKER_LUNGE = 5;

    /** 幽鸣怨灵受击鬼面碎响（仅播音 + 少量碎光）。 */
    public static final int EVENT_WRAITH_HURT = 6;

    /** 三只专属小怪触发「免一次即死」瞬间（锁 1 血碎光护心爆环 + 警报碎响）。 */
    public static final int EVENT_DEATH_WARD_BREAK = 7;

    // -----------------------------------------------------------------------
    // 3D 实体技能前摇 / 施法动作提示类型（供 EntityModel.setupAnim 读取）
    // -----------------------------------------------------------------------

    /** 无活跃技能动作。 */
    public static final int ACTION_NONE = 0;

    /** 幽鸣怨灵：仰首张臂蓄力并前冲喷发尖啸声波（推荐 18 ticks）。 */
    public static final int ACTION_WRAITH_SHRIEK = 1;

    /** 幽鸣怨灵：双臂前聚祈祷跨空补挂灵魂盾（推荐 16 ticks）。 */
    public static final int ACTION_WRAITH_SHIELD = 2;

    /** 提灯招魂俑：高举提灯并急摇招魂金铃抽吸残魂（推荐 22 ticks）。 */
    public static final int ACTION_LANTERN_DRAIN = 3;

    /** 提灯招魂俑：双臂震开爆发铜钟脉冲（推荐 14 ticks）。 */
    public static final int ACTION_LANTERN_PULSE = 4;

    /** 裂隙潜猎者：伏地深蹲张颌翘尾蓄力准备扑击（推荐 12 ticks）。 */
    public static final int ACTION_STALKER_LUNGE_PREP = 5;

    /** 裂隙潜猎者：俯首连啃吞噬残魂（推荐 18 ticks）。 */
    public static final int ACTION_STALKER_DEVOUR = 6;

    /** 通用：尖啸之夜结束后「魂归幽冥」无敌退场消散演出（推荐 40 ticks，Phase 2B 小怪与 Phase 3 精英怪通用）。 */
    public static final int ACTION_BANISH_DISSOLVE = 7;

    // -----------------------------------------------------------------------
    // 3D 实体间牵引连线类型
    // -----------------------------------------------------------------------

    /** 幽鸣怨灵 -> 友军：跨空补挂灵魂盾魂丝（幽青）。 */
    public static final int BEAM_WRAITH_SHIELD = 0;

    /** 提灯招魂俑 <- 残魂：抽吸残魂能量双螺旋魂丝（亮青）。 */
    public static final int BEAM_LANTERN_DRAIN = 1;

    /** 提灯招魂俑 -> 传送裂隙：为裂隙续命/稳固光束（青紫交织）。 */
    public static final int BEAM_LANTERN_RIFT = 2;

    /** 裂隙潜猎者 -> 残魂：锁定吞噬猎食牵引丝（炽紫）。 */
    public static final int BEAM_STALKER_HUNT = 3;

    @FunctionalInterface
    public interface StatusSyncSink {
        void accept(int entityId, int mask, int ttlTicks);
    }

    @FunctionalInterface
    public interface BurstEventSink {
        void accept(int eventType, double x, double y, double z, double dirX, double dirY, double dirZ);
    }

    @FunctionalInterface
    public interface BeamSink {
        void accept(int beamType, double sx, double sy, double sz, double tx, double ty, double tz, int durationTicks);
    }

    @FunctionalInterface
    public interface ActionSink {
        void accept(int entityId, int actionType, int durationTicks);
    }

    private static volatile StatusSyncSink statusSink = (id, mask, ttl) -> {
    };
    private static volatile BurstEventSink burstSink = (t, x, y, z, dx, dy, dz) -> {
    };
    private static volatile BeamSink beamSink = (t, sx, sy, sz, tx, ty, tz, dur) -> {
    };
    private static volatile ActionSink actionSink = (id, action, dur) -> {
    };

    private ShriekPhase2BVisuals() {
    }

    public static void bindClientSinks(StatusSyncSink sSink, BurstEventSink bSink, BeamSink beamS) {
        if (sSink != null) {
            statusSink = sSink;
        }
        if (bSink != null) {
            burstSink = bSink;
        }
        if (beamS != null) {
            beamSink = beamS;
        }
    }

    public static void bindActionSink(ActionSink sink) {
        if (sink != null) {
            actionSink = sink;
        }
    }

    public static int packMask(boolean hasFrenzy, boolean hasErosion) {
        int mask = MASK_NONE;
        if (hasFrenzy) {
            mask |= MASK_FRENZY;
        }
        if (hasErosion) {
            mask |= MASK_EROSION;
        }
        return mask;
    }

    public static void applyStatusMask(int entityId, int mask, int ttlTicks) {
        statusSink.accept(entityId, mask, ttlTicks);
    }

    public static void triggerBurstEvent(int eventType, double x, double y, double z,
                                         double dirX, double dirY, double dirZ) {
        burstSink.accept(eventType, x, y, z, dirX, dirY, dirZ);
    }

    public static void spawnBeam(int beamType, double sx, double sy, double sz,
                                 double tx, double ty, double tz, int durationTicks) {
        beamSink.accept(beamType, sx, sy, sz, tx, ty, tz, durationTicks);
    }

    public static void triggerMobAction(int entityId, int actionType, int durationTicks) {
        actionSink.accept(entityId, actionType, durationTicks);
    }
}
