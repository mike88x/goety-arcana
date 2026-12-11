package com.goetyarcana.event;

/**
 * 尖啸之夜 Phase 2A（灵魂盾 / 半血残魂 / 可击碎跨维度传送裂隙）双端共用桥接与常量定义。
 *
 * <p>本类严禁引用任何客户端类或渲染包，供服务端逻辑与网络层安全调用。
 * 客户端渲染器 {@code ShriekPhase2AFX} 在静态初始化阶段绑定全部回调。</p>
 */
public final class ShriekPhase2AVisuals {

    /** 实体灵魂盾 / 残魂向周围玩家同步与绘制的最大半径（格）。 */
    public static final double SYNC_RADIUS = 48.0D;

    /** 跨维度传送裂隙向周围玩家同步与绘制的最大半径（格）。 */
    public static final double RIFT_SYNC_RADIUS = 80.0D;

    /** 实体状态（护盾/残魂）客户端默认 TTL（tick），建议服务端每 10~15 ticks 续期同步。 */
    public static final int DEFAULT_ENTITY_TTL_TICKS = 30;

    /** 传送裂隙客户端默认 TTL（tick），建议服务端每 15~20 ticks 同步一次血量与残余寿命。 */
    public static final int DEFAULT_RIFT_TTL_TICKS = 40;

    /** 裂隙刷怪前向两侧撕宽张开的前摇时长（0.8 秒 = 16 ticks）。 */
    public static final int RIFT_SPAWN_PREPARE_TICKS = 16;

    /** 悬空裂隙相对地表的建议抬高偏移（格），中心位于离地约 2.35 格低空，近战可挥砍封口。 */
    public static final double RIFT_HOVER_OFFSET_Y = 1.1D;

    // -----------------------------------------------------------------------
    // 实体状态位掩码
    // -----------------------------------------------------------------------

    /** 无 Phase 2A 实体状态。 */
    public static final int FLAG_NONE = 0;

    /** 实体携带「尖啸灵魂盾」。 */
    public static final int FLAG_SOUL_SHIELD = 1;

    /** 实体为死亡复生的「半血残魂（Shriek Echo）」。 */
    public static final int FLAG_SHRIEK_ECHO = 2;

    // -----------------------------------------------------------------------
    // 跨维度传送裂隙维度配色枚举
    // -----------------------------------------------------------------------

    /** 裂隙维度：下界侵蚀（焰橙暗红）。 */
    public static final int RIFT_DIM_NETHER = 0;

    /** 裂隙维度：末地裂隙（虚空锐紫）。 */
    public static final int RIFT_DIM_END = 1;

    /** 裂隙维度：幽渊入侵（深寒幽青）。 */
    public static final int RIFT_DIM_ABYSS = 2;

    // -----------------------------------------------------------------------
    // 瞬间爆发事件类型
    // -----------------------------------------------------------------------

    /** 实体爆发：灵魂盾受击震荡（播挡伤音 + 晶盾闪耀扩环）。 */
    public static final int BURST_SHIELD_HIT = 0;

    /** 实体爆发：灵魂盾击碎崩解（播破盾音 + 碎晶四散）。 */
    public static final int BURST_SHIELD_BREAK = 1;

    /** 实体爆发：半血残魂原地凝结诞生（播凝魂音 + 幽青聚魂柱）。 */
    public static final int BURST_ECHO_SPAWN = 2;

    /** 裂隙事件：撕开现身。 */
    public static final int RIFT_EVENT_OPEN = 0;

    /** 裂隙事件：钻出召唤一名异界入侵怪物。 */
    public static final int RIFT_EVENT_SPAWN_MOB = 1;

    /** 裂隙事件：被玩家攻击受击震颤。 */
    public static final int RIFT_EVENT_HIT = 2;

    /** 裂隙事件：被玩家主动打爆提前封口（强奖励爆发特效）。 */
    public static final int RIFT_EVENT_DESTROYED = 3;

    /** 裂隙事件：自然耗尽坍缩闭合。 */
    public static final int RIFT_EVENT_EXPIRED = 4;

    /** 裂隙事件：刷怪前 0.8s 震颤蓄力并从细缝向两侧撕宽。 */
    public static final int RIFT_EVENT_PREPARE_SPAWN = 5;

    // -----------------------------------------------------------------------
    // 客户端接收回调接口
    // -----------------------------------------------------------------------

    @FunctionalInterface
    public interface EntityStateSink {
        void accept(int entityId, int flags, float shieldRatio, int ttlTicks);
    }

    @FunctionalInterface
    public interface EntityBurstSink {
        void spawn(int burstType, int entityId, double x, double y, double z, float width, float height);
    }

    @FunctionalInterface
    public interface RiftSyncSink {
        void accept(int riftId, int dimType, double x, double y, double z, float hpRatio, float lifeRatio, boolean remove);
    }

    @FunctionalInterface
    public interface RiftEventSink {
        void spawn(int eventType, int riftId, int dimType, double x, double y, double z);
    }

    private static volatile EntityStateSink entityStateSink;
    private static volatile EntityBurstSink entityBurstSink;
    private static volatile RiftSyncSink riftSyncSink;
    private static volatile RiftEventSink riftEventSink;

    private ShriekPhase2AVisuals() {
    }

    public static void bindEntityStateSink(EntityStateSink sink) {
        entityStateSink = sink;
    }

    public static void bindEntityBurstSink(EntityBurstSink sink) {
        entityBurstSink = sink;
    }

    public static void bindRiftSyncSink(RiftSyncSink sink) {
        riftSyncSink = sink;
    }

    public static void bindRiftEventSink(RiftEventSink sink) {
        riftEventSink = sink;
    }

    /** 将两个实体布尔状态打包为同步位掩码。 */
    public static int packFlags(boolean hasSoulShield, boolean isShriekEcho) {
        int flags = FLAG_NONE;
        if (hasSoulShield) {
            flags |= FLAG_SOUL_SHIELD;
        }
        if (isShriekEcho) {
            flags |= FLAG_SHRIEK_ECHO;
        }
        return flags;
    }

    /** 将 [0, 1] 比例安全钳位（屏蔽 NaN/Inf）。 */
    public static float clampRatio(float ratio) {
        if (!Float.isFinite(ratio)) {
            return 0.0F;
        }
        return Math.max(0.0F, Math.min(1.0F, ratio));
    }

    /** 规范化裂隙维度类型到 [0, 2]。 */
    public static int normalizeRiftDim(int dimType) {
        if (dimType == RIFT_DIM_NETHER || dimType == RIFT_DIM_END || dimType == RIFT_DIM_ABYSS) {
            return dimType;
        }
        return RIFT_DIM_ABYSS;
    }

    /** 在客户端 {@code enqueueWork} 中调用：更新实体灵魂盾 / 残魂渲染状态。 */
    public static void applyEntityState(int entityId, int flags, float shieldRatio, int ttlTicks) {
        EntityStateSink sink = entityStateSink;
        if (sink != null) {
            sink.accept(entityId, flags, clampRatio(shieldRatio), ttlTicks);
        }
    }

    /** 在客户端 {@code enqueueWork} 中调用：触发受击、破盾或残魂诞生的瞬间特效与音效。 */
    public static void triggerEntityBurst(int burstType, int entityId, double x, double y, double z,
                                          float width, float height) {
        EntityBurstSink sink = entityBurstSink;
        if (sink != null) {
            sink.spawn(burstType, entityId, x, y, z, width, height);
        }
    }

    /** 在客户端 {@code enqueueWork} 中调用：同步或移除跨维度传送裂隙。 */
    public static void syncRift(int riftId, int dimType, double x, double y, double z,
                                float hpRatio, float lifeRatio, boolean remove) {
        RiftSyncSink sink = riftSyncSink;
        if (sink != null) {
            sink.accept(riftId, normalizeRiftDim(dimType), x, y, z,
                    clampRatio(hpRatio), clampRatio(lifeRatio), remove);
        }
    }

    /** 在客户端 {@code enqueueWork} 中调用：触发裂隙撕开、出怪、受击、打爆封口或自然闭合演出。 */
    public static void triggerRiftEvent(int eventType, int riftId, int dimType, double x, double y, double z) {
        RiftEventSink sink = riftEventSink;
        if (sink != null) {
            sink.spawn(eventType, riftId, normalizeRiftDim(dimType), x, y, z);
        }
    }
}
