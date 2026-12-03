package com.goetyarcana.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * 群魂汲取（Soul Siphon）状态标记：
 *
 * <p>受害者的该效果用于客户端触发「仰天失神」姿态与锁魂印记；
 * 施法者身上的该效果用于计算引导进度（剩余时长 / 总时长）。</p>
 */
public class SoulSiphonEffect extends MobEffect {

    public SoulSiphonEffect() {
        super(MobEffectCategory.HARMFUL, 0x7FD8F0);
    }
}
