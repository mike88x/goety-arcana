package com.goetyarcana.combat;

import com.goetyarcana.network.ModNetwork;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * 下界聚晶（Infernal Focus）服务端特效与音效调度器：
 * <ul>
 *   <li>严格保持独立服务端安全，绝不 {@code import} 任何客户端类；</li>
 *   <li>支持常态火焰（{@link #VARIANT_NORMAL}）与不洁使徒强化态（{@link #VARIANT_UNHOLY}）；</li>
 *   <li>彻底避开大灰烟 {@code EXPLOSION}，改用克制火星与 S2C 3D 立体火柱渲染包。</li>
 * </ul>
 */
public final class InfernalVisuals {

    public static final int VARIANT_NORMAL = 0;
    public static final int VARIANT_UNHOLY = 1;
    public static final int DEFAULT_PILLAR_TICKS = 60;

    private InfernalVisuals() {
    }

    /**
     * 火焰弹落地后生成 3D 火柱：向 96 格内玩家广播渲染包并播发克制火星粒子与音效。
     */
    public static void spawnPillar(ServerLevel level, double x, double y, double z,
                                   boolean unholy, int durationTicks) {
        int variant = unholy ? VARIANT_UNHOLY : VARIANT_NORMAL;
        int clampedTicks = Math.max(20, Math.min(200, durationTicks));

        ModNetwork.sendInfernalPillar(level, x, y, z, variant, clampedTicks);

        if (unholy) {
            level.sendParticles(ParticleTypes.CRIMSON_SPORE,
                    x, y + 0.6D, z, 18, 0.45D, 0.90D, 0.45D, 0.04D);
            level.sendParticles(ParticleTypes.SMOKE,
                    x, y + 0.5D, z, 10, 0.35D, 0.70D, 0.35D, 0.03D);
            level.sendParticles(ParticleTypes.FLAME,
                    x, y + 0.3D, z, 12, 0.38D, 0.55D, 0.38D, 0.05D);
            level.playSound(null, x, y, z, SoundEvents.BLAZE_SHOOT,
                    SoundSource.PLAYERS, 0.75F, 0.65F);
        } else {
            level.sendParticles(ParticleTypes.FLAME,
                    x, y + 0.4D, z, 16, 0.40D, 0.75D, 0.40D, 0.06D);
            level.sendParticles(ParticleTypes.LAVA,
                    x, y + 0.25D, z, 5, 0.30D, 0.25D, 0.30D, 0.02D);
            level.playSound(null, x, y, z, SoundEvents.FIRECHARGE_USE,
                    SoundSource.PLAYERS, 0.65F, 0.95F);
        }
    }

    /**
     * 火焰弹直接命中生物体时触发的灼烧火花与清脆击中音效（不会阻挡目标视野）。
     */
    public static void onHitLiving(ServerLevel level, double x, double y, double z, boolean unholy) {
        if (unholy) {
            level.sendParticles(ParticleTypes.CRIMSON_SPORE,
                    x, y, z, 14, 0.30D, 0.40D, 0.30D, 0.06D);
            level.sendParticles(ParticleTypes.FLAME,
                    x, y, z, 10, 0.25D, 0.35D, 0.25D, 0.08D);
            level.playSound(null, x, y, z, SoundEvents.FIRECHARGE_USE,
                    SoundSource.PLAYERS, 0.60F, 0.72F);
        } else {
            level.sendParticles(ParticleTypes.FLAME,
                    x, y, z, 14, 0.28D, 0.35D, 0.28D, 0.08D);
            level.sendParticles(ParticleTypes.LAVA,
                    x, y, z, 4, 0.20D, 0.20D, 0.20D, 0.03D);
            level.playSound(null, x, y, z, SoundEvents.FIRECHARGE_USE,
                    SoundSource.PLAYERS, 0.50F, 1.15F);
        }
    }
}
