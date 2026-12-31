package com.goetyarcana.client;

import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public final class OmniforgeTooltipClient {
    private OmniforgeTooltipClient() {}

    public static boolean shiftDown() {
        return Screen.hasShiftDown();
    }

    public static String timeSlowKey() {
        return SoulSiphonClient.timeSlowKeyName();
    }
}
