package com.goetyarcana.network;

import com.goetyarcana.event.UsurperField;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;

public record UsurperTimeSlowPacket() {
    public static void handle(UsurperTimeSlowPacket packet, Supplier<NetworkEvent.Context> ctx) {
        var player = ctx.get().getSender();
        if (player != null) UsurperField.activate(player);
        ctx.get().setPacketHandled(true);
    }
}
