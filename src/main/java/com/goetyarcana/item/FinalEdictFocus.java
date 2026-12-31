package com.goetyarcana.item;

import com.Polarice3.Goety.common.items.magic.MagicFocus;
import com.goetyarcana.spell.FinalEdictSpell;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import java.util.*;
import static com.goetyarcana.arena.OmniforgeConfig.*;
import static com.goetyarcana.item.OmniforgeTooltip.*;

public final class FinalEdictFocus extends MagicFocus {
    public FinalEdictFocus() { super(new FinalEdictSpell()); }

    public static void describe(List<Component> lines, int at) {
        OmniforgeEdictFocus.filter(lines,at);
        List<Component> info = new ArrayList<>();
        info.add(OmniforgeEdictFocus.label());
        if (expanded()) {
            String key = "tooltip.goetyarcana.final_edict.skill";
            skill(info,key+"1");
            skill(info,key+"2",seconds(FINAL_EDICT_CHANNEL_TICKS.get()));
            skill(info,key+"3");
            skill(info,key+"4",pct(FINAL_EDICT_ERASE_CHANCE.get()));
        } else {
            lore(info,"final_edict");
            hint(info);
        }
        lines.addAll(at,info);
    }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        int at = lines.size();
        super.appendHoverText(stack,level,lines,flag);
        describe(lines,at);
    }
}
