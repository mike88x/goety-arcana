package com.goetyarcana.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * 凤凰的惩戒（负面）：接下来受到的所有伤害都转为灵魂伤害，且无法复活。
 *
 * <p>只施加给非玩家生物（玩家不能获得）；伤害转换与复活禁止在 {@code PhoenixEvents}。</p>
 */
public class PhoenixWrathEffect extends MobEffect {

    public PhoenixWrathEffect() {
        super(MobEffectCategory.HARMFUL, 0xFF5A7A);
    }
}
