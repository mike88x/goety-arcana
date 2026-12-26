package com.goetyarcana.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import java.util.function.Supplier;

public record DreamArenaStatePacket(String stageId, String skyThemeId, int transitionTicks) {
    public static final DreamArenaStatePacket EMPTY = new DreamArenaStatePacket("", "", 0);

    static void encode(DreamArenaStatePacket state, FriendlyByteBuf buf) {
        buf.writeUtf(state.stageId);
        buf.writeUtf(state.skyThemeId);
        buf.writeVarInt(state.transitionTicks);
    }

    static DreamArenaStatePacket decode(FriendlyByteBuf buf) {
        return new DreamArenaStatePacket(buf.readUtf(), buf.readUtf(), buf.readVarInt());
    }

    public void send(ServerPlayer player) {
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), this);
    }

    static void handle(DreamArenaStatePacket state, Supplier<NetworkEvent.Context> context) {
        net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> com.goetyarcana.client.fx.DreamArenaClientState.accept(state));
        context.get().setPacketHandled(true);
    }
}
