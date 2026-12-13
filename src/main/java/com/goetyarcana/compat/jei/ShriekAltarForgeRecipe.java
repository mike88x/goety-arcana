package com.goetyarcana.compat.jei;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * JEI 展示用「尖啸祭坛 · 月下缝合」配方数据模型（方便后续扩展更多祭坛缝合成品）。
 */
public record ShriekAltarForgeRecipe(
        List<ItemStack> organs,
        ItemStack catalyst,
        ItemStack output,
        Component conditionHint
) {
}
