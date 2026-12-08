package com.goetyarcana.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** 恨既是爱：受到的伤害会转化成治疗。 */
public class HateIsLoveEffect extends MobEffect {

    public HateIsLoveEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFF7AA8);
    }
}
