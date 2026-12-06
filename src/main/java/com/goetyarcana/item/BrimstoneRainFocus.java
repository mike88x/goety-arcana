package com.goetyarcana.item;

import com.Polarice3.Goety.common.items.magic.MagicFocus;
import com.goetyarcana.spell.BrimstoneRainSpell;
import net.minecraft.world.level.Level;

/** 硫火暴雨聚晶：吟唱 5 秒后抛射 10–20 枚带重力的狱火陨弹。 */
public class BrimstoneRainFocus extends MagicFocus {

    public BrimstoneRainFocus() {
        super(new BrimstoneRainSpell());
    }

    @Override
    public void appendHoverText(net.minecraft.world.item.ItemStack stack, Level level,
                                java.util.List<net.minecraft.network.chat.Component> tooltip,
                                net.minecraft.world.item.TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(net.minecraft.network.chat.Component
                .translatable("item.goetyarcana.brimstone_rain_focus.lore.1")
                .withStyle(net.minecraft.ChatFormatting.GRAY, net.minecraft.ChatFormatting.ITALIC));
        tooltip.add(net.minecraft.network.chat.Component
                .translatable("item.goetyarcana.brimstone_rain_focus.lore.2")
                .withStyle(net.minecraft.ChatFormatting.DARK_GRAY, net.minecraft.ChatFormatting.ITALIC));
    }
}
