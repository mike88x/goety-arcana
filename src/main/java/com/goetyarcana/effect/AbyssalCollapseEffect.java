package com.goetyarcana.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** 星渊坍缩：虚空套主动技的领域状态（施法者身上）。 */
public class AbyssalCollapseEffect extends MobEffect {

    public static final int DURATION = 160;

    public AbyssalCollapseEffect() {
        super(MobEffectCategory.BENEFICIAL, 0x8A4BFF);
    }
}
