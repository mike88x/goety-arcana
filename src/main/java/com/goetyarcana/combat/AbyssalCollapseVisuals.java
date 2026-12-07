package com.goetyarcana.combat;

import com.goetyarcana.network.ModNetwork;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * 虚空套主动技「星渊坍缩（Abyssal Collapse）」服务端特效与音效调度器：
 * <ul>
 *   <li>严格保持服务端安全，绝不 {@code import} 任何客户端类；</li>
 *   <li>展开时广播 S2C 3D「八角星渊领域 + 悬空黑洞奇点」渲染包，并附带克制星渊粒子；</li>
 *   <li>终结坍缩时触发 {@link #onDetonate} 播发低沉共鸣爆破音效与紫白火星（无灰烟）。</li>
 * </ul>
 */
public final class AbyssalCollapseVisuals {

    public static final float DEFAULT_RADIUS = 8.0F;
    public static final int DEFAULT_DURATION_TICKS = 120;
    public static final float DEFAULT_CORE_HEIGHT = 3.05F;

    /** 星渊坍缩终结清算基础百分比伤害（目标最大生命值 10%）。 */
    public static final float BASE_DETONATE_PERCENT = 0.10F;
    /** 每个负面/中性状态提供的额外最大生命百分比伤害（+1%）。 */
    public static final float PER_HARMFUL_EFFECT_PERCENT = 0.01F;
    /** 每个正面状态燃料提供的额外最大生命百分比伤害（+2%）。 */
    public static final float PER_BENEFICIAL_EFFECT_PERCENT = 0.02F;
    /** 对免疫药水 Boss 的保底「星渊扭曲」等效单层加成（+1.5%）。 */
    public static final float PER_IMMUNE_STACK_PERCENT = 0.015F;
    /** 终结清算最大生命百分比伤害总上限（35%）。 */
    public static final float MAX_DETONATE_PERCENT = 0.35F;
    /** 低血量杂兵保底固定爆发伤害（确保清杂手感稳定）。 */
    public static final float MIN_FLAT_DETONATE_DAMAGE = 12.0F;
    /** 领域内每秒施加随机效果的间隔与状态持续时间（Ticks）。 */
    public static final int CHAOS_EFFECT_INTERVAL_TICKS = 20;
    public static final int CHAOS_EFFECT_DURATION_TICKS = 140;

    private AbyssalCollapseVisuals() {
    }

    /**
     * 在定点坐标 (x, y, z) 展开「星渊坍缩」领域与悬空奇点。
     */
    public static void spawnDomain(ServerLevel level, double x, double y, double z,
                                   float radius, int durationTicks) {
        float clampedRadius = Math.max(3.0F, Math.min(20.0F, radius));
        int clampedTicks = Math.max(40, Math.min(400, durationTicks));

        ModNetwork.sendAbyssalCollapse(level, x, y, z, clampedRadius, clampedTicks);

        // 悬空奇点凝结粒子与空间撕裂低音
        level.sendParticles(ParticleTypes.REVERSE_PORTAL,
                x, y + DEFAULT_CORE_HEIGHT, z, 32, 0.9D, 0.9D, 0.9D, 0.08D);
        level.sendParticles(ParticleTypes.PORTAL,
                x, y + 0.4D, z, 28, clampedRadius * 0.45D, 0.25D, clampedRadius * 0.45D, 0.25D);
        level.playSound(null, x, y, z, SoundEvents.ENDERMAN_TELEPORT,
                SoundSource.PLAYERS, 0.95F, 0.55F);
        level.playSound(null, x, y, z, SoundEvents.BEACON_ACTIVATE,
                SoundSource.PLAYERS, 0.80F, 0.65F);
    }

    /**
     * 终结坍缩引爆全领域印记瞬间的服务端粒子与低沉爆响（绝不刷大灰烟）。
     */
    public static void onDetonate(ServerLevel level, double x, double y, double z,
                                  float radius, int detonatedTargets) {
        float clampedRadius = Math.max(3.0F, Math.min(20.0F, radius));
        int burstCount = Math.min(64, 24 + Math.max(0, detonatedTargets) * 4);

        level.sendParticles(ParticleTypes.PORTAL,
                x, y + DEFAULT_CORE_HEIGHT, z, burstCount, 0.8D, 0.6D, 0.8D, 0.85D);
        level.sendParticles(ParticleTypes.END_ROD,
                x, y + DEFAULT_CORE_HEIGHT, z, 18, clampedRadius * 0.35D, 0.45D, clampedRadius * 0.35D, 0.14D);

        level.playSound(null, x, y, z, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(),
                SoundSource.PLAYERS, 1.0F, 0.62F);
        level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE,
                SoundSource.PLAYERS, 0.72F, 0.78F);
    }

    /**
     * 计算终结坍缩的总百分比系数（基础 10% + 负面/中性各 +1% + 正面各 +2% + 免疫保底各 +1.5%，上限 35%）。
     */
    public static float computeDetonatePercent(int harmfulOrNeutralCount, int beneficialCount, int immuneStacks) {
        float total = BASE_DETONATE_PERCENT
                + Math.max(0, harmfulOrNeutralCount) * PER_HARMFUL_EFFECT_PERCENT
                + Math.max(0, beneficialCount) * PER_BENEFICIAL_EFFECT_PERCENT
                + Math.max(0, immuneStacks) * PER_IMMUNE_STACK_PERCENT;
        return Math.min(MAX_DETONATE_PERCENT, total);
    }

    /**
     * 计算对单个目标造成的终结清算总伤害（按最大生命值百分比与 {@link #MIN_FLAT_DETONATE_DAMAGE} 取较大值）。
     */
    public static float computeDetonateDamage(float maxHealth, int harmfulOrNeutralCount,
                                              int beneficialCount, int immuneStacks) {
        float percent = computeDetonatePercent(harmfulOrNeutralCount, beneficialCount, immuneStacks);
        return Math.max(MIN_FLAT_DETONATE_DAMAGE, Math.max(0.0F, maxHealth) * percent);
    }
}
