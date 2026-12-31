package com.goetyarcana.item;

import com.Polarice3.Goety.common.items.magic.MagicFocus;
import com.goetyarcana.spell.OmniforgeEdictSpell;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import java.util.List;

public final class OmniforgeEdictFocus extends MagicFocus {
    public OmniforgeEdictFocus() { super(new OmniforgeEdictSpell()); }

    public static Component label() {
        return Component.translatable("tooltip.goetyarcana.edict.all_types").withStyle(ChatFormatting.GOLD);
    }

    static void filter(List<Component> lines, int at) {
        lines.subList(at, lines.size()).removeIf(line ->
                line.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents text
                        && switch (text.getKey()) {
                            case "info.goety.focus.cost", "info.goety.wand.cost", "info.goety.focus.spellType" -> true;
                            default -> false;
                        });
    }

    public static void describe(List<Component> lines, int at) {
        filter(lines,at);
        lines.add(at, label());
        if (OmniforgeTooltip.expanded()) {
            lines.add(at + 1, Component.translatable("tooltip.goetyarcana.edict.skill1").withStyle(ChatFormatting.GRAY));
            lines.add(at + 2, Component.translatable("tooltip.goetyarcana.edict.skill2").withStyle(ChatFormatting.GRAY));
            lines.add(at + 3, Component.translatable("tooltip.goetyarcana.edict.skill3").withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(at + 1, Component.translatable("tooltip.goetyarcana.edict.lore1")
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC));
            lines.add(at + 2, Component.translatable("tooltip.goetyarcana.edict.lore2")
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC));
            lines.add(at + 3, Component.translatable("tooltip.goetyarcana.hold_shift").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        int at = lines.size();
        super.appendHoverText(stack, level, lines, flag);
        describe(lines, at);
    }
}
