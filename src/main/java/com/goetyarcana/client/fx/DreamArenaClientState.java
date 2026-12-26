package com.goetyarcana.client.fx;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.network.DreamArenaStatePacket;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT)
public final class DreamArenaClientState {
    private static DreamArenaStatePacket current = DreamArenaStatePacket.EMPTY;
    private static int remaining;

    public static void accept(DreamArenaStatePacket packet) {
        current = packet;
        remaining = packet.transitionTicks();
    }

    public static String stageId() { return current.stageId(); }
    public static String skyThemeId() { return current.skyThemeId(); }
    public static int transitionTicks() { return remaining; }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && remaining > 0 && !Minecraft.getInstance().isPaused()) remaining--;
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        accept(DreamArenaStatePacket.EMPTY);
    }

    private DreamArenaClientState() {}
}
