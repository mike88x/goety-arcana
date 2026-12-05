package com.goetyarcana.combat;

import com.goetyarcana.network.ModNetwork;
import com.goetyarcana.registry.ModParticles;
import com.goetyarcana.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * 统一的「虚空苦力怕爆炸」服务端广播与粒子表现（严格服务端安全，不直接引用客户端渲染类）：
 * <ul>
 *   <li>彻底清除原版大灰球 {@code EXPLOSION} 与监守者灰青音爆 {@code SONIC_BOOM}；</li>
 *   <li>按品阶发包触发客户端 {@code VoidCreeperBlastFX} 纯原生 3D 立体爆炸动画；</li>
 *   <li>音效保持现有虚空爆炸音与末影传送点缀不变。</li>
 * </ul>
 */
public final class VoidBlastVisuals {

    public static final int VARIANT_NORMAL = 0;
    public static final int VARIANT_WILD = 1;
    public static final int VARIANT_ENCHANTED = 2;

    private VoidBlastVisuals() {
    }

    /** 兼容旧 4 参调用，默认走普通仆从（星渊奇点爆）。 */
    public static void explode(ServerLevel server, double x, double y, double z) {
        explode(server, x, y, z, VARIANT_NORMAL);
    }

    /**
     * 触发对应品阶的 3D 虚空爆炸演出：
     * {@link #VARIANT_NORMAL} = 普通仆从，{@link #VARIANT_WILD} = 野生，{@link #VARIANT_ENCHANTED} = 附魔。
     */
    public static void explode(ServerLevel server, double x, double y, double z, int variant) {
        // 1) 向 96 格内玩家广播客户端 3D 立体爆炸渲染
        ModNetwork.sendVoidCreeperBlast(server, x, y, z, variant);

        // 2) 分流虚空粒子（零原版大灰球、零音爆圈；普通/野生零青色灵魂火）
        if (variant == VARIANT_ENCHANTED) {
            server.sendParticles(ModParticles.VOID_FLAME.get(),
                    x, y, z, 48, 1.15D, 0.85D, 1.15D, 0.07D);
            server.sendParticles(ParticleTypes.REVERSE_PORTAL,
                    x, y, z, 64, 1.25D, 0.95D, 1.25D, 0.15D);
            // 仅附魔版保留少量灵魂火呼应冰青符文与雷霆落爆
            server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                    x, y, z, 22, 0.85D, 0.60D, 0.85D, 0.06D);
        } else if (variant == VARIANT_WILD) {
            server.sendParticles(ModParticles.VOID_FLAME.get(),
                    x, y, z, 56, 1.25D, 0.90D, 1.25D, 0.07D);
            server.sendParticles(ParticleTypes.REVERSE_PORTAL,
                    x, y, z, 72, 1.35D, 1.00D, 1.35D, 0.16D);
        } else {
            server.sendParticles(ModParticles.VOID_FLAME.get(),
                    x, y, z, 42, 1.05D, 0.75D, 1.05D, 0.06D);
            server.sendParticles(ParticleTypes.REVERSE_PORTAL,
                    x, y, z, 56, 1.15D, 0.85D, 1.15D, 0.14D);
        }

        // 3) 保持现有虚空爆炸音效不变
        server.playSound(null, x, y, z, ModSounds.VOID_EXPLOSION.get(),
                SoundSource.HOSTILE, 1.6F, 1.0F);
        server.playSound(null, x, y, z, SoundEvents.ENDERMAN_TELEPORT,
                SoundSource.HOSTILE, 0.7F, 0.5F);
    }
}
