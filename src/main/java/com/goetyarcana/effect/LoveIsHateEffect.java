package com.goetyarcana.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** 爱既是恨：受到的治疗会转化成伤害。 */
public class LoveIsHateEffect extends MobEffect {

    public LoveIsHateEffect() {
        super(MobEffectCategory.HARMFUL, 0xB03A6E);
    }
}
