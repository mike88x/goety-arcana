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

    public static void describe(List<Component> lines, int at) {
        lines.subList(at, lines.size()).removeIf(line ->
                line.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents text
                        && switch (text.getKey()) {
                            case "info.goety.focus.cost", "info.goety.wand.cost", "info.goety.focus.spellType" -> true;
                            default -> false;
                        });
        lines.add(at, label());
        lines.add(at+1, Component.translatable("tooltip.goetyarcana.edict.cost").withStyle(ChatFormatting.AQUA));
    }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        int at = lines.size();
        super.appendHoverText(stack, level, lines, flag);
        describe(lines, at);
        lines.add(at+2, Component.translatable("tooltip.goetyarcana.edict.desc").withStyle(ChatFormatting.AQUA));
    }
}
