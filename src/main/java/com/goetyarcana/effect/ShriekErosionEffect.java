package com.goetyarcana.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/** 魂啸侵蚀：受伤 +20%~，治疗 -40%，移动速度降低。 */
public class ShriekErosionEffect extends MobEffect {

    public ShriekErosionEffect() {
        super(MobEffectCategory.HARMFUL, 0x36D8EC);
        addAttributeModifier(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED,
                "7b2f3e4d-8c9d-4e6f-9a81-223344556677", -0.15D,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
    }
}
