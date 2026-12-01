package com.goetyarcana.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.UUID;

/**
 * 凤凰的恩赐（正面）：移动/攻击速度 +70%，死亡时有 40% 概率复活。
 *
 * <p>只会施加给非玩家生物（玩家不能获得），复活逻辑在 {@code PhoenixEvents}。</p>
 */
public class PhoenixGraceEffect extends MobEffect {

    public static final UUID SPEED_UUID = UUID.fromString("6f1a3c4e-9b2d-4c7a-8e11-2d3f4a5b6c71");
    public static final UUID ATTACK_UUID = UUID.fromString("6f1a3c4e-9b2d-4c7a-8e11-2d3f4a5b6c72");
    public static final double SPEED_BONUS = 0.70D;

    public PhoenixGraceEffect() {
        super(MobEffectCategory.BENEFICIAL, 0x8FD8FF);
        addAttributeModifier(Attributes.MOVEMENT_SPEED, SPEED_UUID.toString(), SPEED_BONUS,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
        addAttributeModifier(Attributes.ATTACK_SPEED, ATTACK_UUID.toString(), SPEED_BONUS,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
    }
}
