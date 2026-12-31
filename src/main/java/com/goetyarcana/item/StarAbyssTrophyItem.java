package com.goetyarcana.item;

import com.goetyarcana.registry.ModBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import java.util.List;

public final class StarAbyssTrophyItem extends BlockItem {
    public StarAbyssTrophyItem() { super(ModBlocks.STAR_ABYSS_TROPHY.get(),new Properties().stacksTo(1).fireResistant().rarity(Rarity.EPIC)); }
    @Override public Component getName(ItemStack stack) {
        return super.getName(stack).copy().withStyle(ChatFormatting.BOLD);
    }
    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        var tag = getBlockEntityData(stack);
        if (tag != null && tag.contains("TrophyMode")) {
            int mode = net.minecraft.util.Mth.clamp(tag.getInt("TrophyMode"),0,2);
            lines.add(Component.translatable("tooltip.goetyarcana.trophy.mode"+mode)
                    .withStyle(mode==2 ? ChatFormatting.DARK_RED : mode==1 ? ChatFormatting.RED : ChatFormatting.AQUA));
            lines.add(Component.translatable("tooltip.goetyarcana.trophy.winner",tag.getString("TrophyWinner")).withStyle(ChatFormatting.GOLD));
            lines.add(Component.literal(tag.getString("TrophyDate")).withStyle(ChatFormatting.GRAY));
        }
        OmniforgeTooltip.lore(lines,"trophy");
    }
}
