package com.goetyarcana.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/** 魂啸狂暴：下一次攻击造成 3 倍伤害，然后消耗并反噬 5% 最大生命。 */
public class ShriekFrenzyEffect extends MobEffect {

    public ShriekFrenzyEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xD44EFF);
        addAttributeModifier(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED,
                "6a1f2d3e-9b8c-4d5e-8f70-112233445566", 0.15D,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
    }
}
