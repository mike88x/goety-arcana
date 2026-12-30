package com.goetyarcana.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import top.theillusivec4.curios.api.type.capability.ICurioItem;
import java.util.List;

public final class OmniforgeRobeItem extends Item implements ICurioItem {
    public OmniforgeRobeItem() { super(new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.EPIC)); }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.goetyarcana.robe.desc1").withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("tooltip.goetyarcana.robe.desc2").withStyle(ChatFormatting.GOLD));
    }
}
