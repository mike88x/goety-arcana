package com.goetyarcana.item;

import com.goetyarcana.arena.OmniforgeConfig;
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
        boolean expanded = OmniforgeTooltip.expanded();
        if (expanded) {
            OmniforgeTooltip.skill(lines, "tooltip.goetyarcana.empowered_omniforge_sigil.skill1");
            OmniforgeTooltip.skill(lines, "tooltip.goetyarcana.empowered_omniforge_sigil.skill2",
                    OmniforgeTooltip.num(OmniforgeConfig.EMPOWERED_MAX_HEALTH.get()));
        } else {
            OmniforgeTooltip.lore(lines, "empowered_omniforge_sigil");
        }
        lines.add(Component.translatable("tooltip.goetyarcana.empowered_omniforge_sigil.use",
                OmniforgeConfig.EMPOWERED_SOUL_COST.get()).withStyle(ChatFormatting.AQUA));
        boolean checkpoints = OmniforgeConfig.EMPOWERED_CHECKPOINTS.get();
        lines.add(Component.translatable(checkpoints
                ? "tooltip.goetyarcana.empowered_omniforge_sigil.warning_checkpoints"
                : "tooltip.goetyarcana.empowered_omniforge_sigil.warning_none")
                .withStyle(checkpoints ? ChatFormatting.GOLD : ChatFormatting.RED));
        if (!expanded) OmniforgeTooltip.hint(lines);
    }
}
