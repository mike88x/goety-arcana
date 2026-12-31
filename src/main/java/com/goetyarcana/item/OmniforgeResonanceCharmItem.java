package com.goetyarcana.item;

import com.goetyarcana.arena.OmniforgeConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import top.theillusivec4.curios.api.type.capability.ICurioItem;
import java.util.List;

public final class OmniforgeResonanceCharmItem extends Item implements ICurioItem {
    public OmniforgeResonanceCharmItem() { super(new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.EPIC)); }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        boolean expanded = OmniforgeTooltip.expanded();
        if (expanded) {
            OmniforgeTooltip.skill(lines, "tooltip.goetyarcana.charm.skill1",
                    OmniforgeTooltip.pct(OmniforgeConfig.CHARM_DAMAGE_REDUCTION.get()),
                    OmniforgeTooltip.pct(OmniforgeConfig.CHARM_MAX_HIT_RATIO.get()));
            OmniforgeTooltip.skill(lines, "tooltip.goetyarcana.charm.skill2");
            OmniforgeTooltip.skill(lines, "tooltip.goetyarcana.charm.skill3",
                    OmniforgeTooltip.pct(OmniforgeConfig.CHARM_HALVE_CHANCE.get()));
            OmniforgeTooltip.skill(lines, "tooltip.goetyarcana.charm.skill4",
                    OmniforgeTooltip.pct(1.0D - OmniforgeConfig.CHARM_ENV_CAST_TIME_SCALE.get()),
                    OmniforgeTooltip.pct(OmniforgeConfig.CHARM_ENV_DAMAGE_BONUS.get()));
            OmniforgeTooltip.skill(lines, "tooltip.goetyarcana.charm.skill5");
        } else {
            OmniforgeTooltip.lore(lines, "omniforge_resonance_charm");
        }
        lines.add(Component.translatable("tooltip.goetyarcana.charm.guide")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
        if (!expanded) OmniforgeTooltip.hint(lines);
    }
}
