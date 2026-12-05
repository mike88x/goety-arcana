package com.goetyarcana.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * 灵魂溢流：使用群魂汲取后获得 10 秒「灵魂消耗全免」。
 */
public class SoulOverflowEffect extends MobEffect {

    public static final int DURATION = 200;

    public SoulOverflowEffect() {
        super(MobEffectCategory.BENEFICIAL, 0x3CE2F5);
    }
}
