package com.goetyarcana.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import java.util.List;
import java.util.Locale;

public final class OmniforgeTooltip {
    private OmniforgeTooltip() {}

    public static boolean expanded() {
        Boolean value = DistExecutor.unsafeCallWhenOn(Dist.CLIENT,
                () -> () -> com.goetyarcana.client.OmniforgeTooltipClient.shiftDown());
        return value != null && value;
    }

    public static String timeSlowKey() {
        String value = DistExecutor.unsafeCallWhenOn(Dist.CLIENT,
                () -> () -> com.goetyarcana.client.OmniforgeTooltipClient.timeSlowKey());
        return value == null ? "V" : value;
    }

    public static void lore(List<Component> lines, String item) {
        lines.add(Component.translatable("tooltip.goetyarcana." + item + ".lore1")
                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC));
        lines.add(Component.translatable("tooltip.goetyarcana." + item + ".lore2")
                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC));
    }

    public static void hint(List<Component> lines) {
        lines.add(Component.translatable("tooltip.goetyarcana.hold_shift").withStyle(ChatFormatting.DARK_GRAY));
    }

    public static void skill(List<Component> lines, String key, Object... args) {
        lines.add(Component.translatable(key, args).withStyle(ChatFormatting.GRAY));
    }

    public static void always(List<Component> lines, String key, ChatFormatting color, Object... args) {
        lines.add(Component.translatable(key, args).withStyle(color));
    }

    public static String pct(double ratio) {
        return Long.toString(Math.round(ratio * 100.0D));
    }

    public static String num(double value) {
        if (value == Math.rint(value)) return Long.toString((long) value);
        String text = String.format(Locale.ROOT, "%.2f", value);
        while (text.endsWith("0")) text = text.substring(0, text.length() - 1);
        if (text.endsWith(".")) text = text.substring(0, text.length() - 1);
        return text;
    }

    public static String seconds(int ticks) {
        return num(ticks / 20.0D);
    }
}
