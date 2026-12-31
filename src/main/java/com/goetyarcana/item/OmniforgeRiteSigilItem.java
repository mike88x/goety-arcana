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

public final class OmniforgeRiteSigilItem extends Item {
    public OmniforgeRiteSigilItem() {
        super(new Properties().stacksTo(16).fireResistant().rarity(Rarity.EPIC));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        boolean expanded = OmniforgeTooltip.expanded();
        if (expanded) {
            OmniforgeTooltip.skill(lines, "tooltip.goetyarcana.omniforge_rite_sigil.skill1");
            OmniforgeTooltip.skill(lines, "tooltip.goetyarcana.omniforge_rite_sigil.skill2");
        } else {
            OmniforgeTooltip.lore(lines, "omniforge_rite_sigil");
        }
        OmniforgeTooltip.always(lines, "tooltip.goetyarcana.omniforge_rite_sigil.use", ChatFormatting.AQUA);
        if (!expanded) OmniforgeTooltip.hint(lines);
    }
}
