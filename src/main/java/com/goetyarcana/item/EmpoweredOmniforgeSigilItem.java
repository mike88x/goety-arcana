package com.goetyarcana.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

public final class EmpoweredOmniforgeSigilItem extends Item {
    public EmpoweredOmniforgeSigilItem() {
        super(new Properties().stacksTo(1).fireResistant().rarity(Rarity.EPIC));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.goetyarcana.empowered_omniforge_sigil.1").withStyle(ChatFormatting.LIGHT_PURPLE));
        lines.add(Component.translatable("tooltip.goetyarcana.empowered_omniforge_sigil.2", com.goetyarcana.arena.OmniforgeConfig.EMPOWERED_SOUL_COST.get()).withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("tooltip.goetyarcana.empowered_omniforge_sigil.3").withStyle(ChatFormatting.GRAY));
    }
}
