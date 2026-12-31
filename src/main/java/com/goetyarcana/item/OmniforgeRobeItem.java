package com.goetyarcana.item;

import com.goetyarcana.arena.OmniforgeConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import top.theillusivec4.curios.api.type.capability.ICurioItem;
import java.util.List;

public final class OmniforgeRobeItem extends Item implements ICurioItem {
    public OmniforgeRobeItem() { super(new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.EPIC)); }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        if (!OmniforgeTooltip.expanded()) {
            OmniforgeTooltip.lore(lines, "omniforge_robe");
            OmniforgeTooltip.hint(lines);
            return;
        }
        OmniforgeTooltip.skill(lines, "tooltip.goetyarcana.robe.skill1", "30", "20");
        OmniforgeTooltip.skill(lines, "tooltip.goetyarcana.robe.skill2");
        int cooldown = OmniforgeConfig.ROBE_BOSS_LETHAL_COOLDOWN_TICKS.get();
        Component value = cooldown <= 0
                ? Component.translatable("tooltip.goetyarcana.robe.cooldown_none")
                : Component.translatable("tooltip.goetyarcana.robe.cooldown_seconds", OmniforgeTooltip.seconds(cooldown));
        lines.add(Component.translatable("tooltip.goetyarcana.robe.skill3", value).withStyle(ChatFormatting.GRAY));
    }
}
