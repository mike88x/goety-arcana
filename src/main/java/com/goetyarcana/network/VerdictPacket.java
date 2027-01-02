package com.goetyarcana.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/** Private HUD state. PersistentData is not automatically replicated to the local player. */
public record VerdictPacket(int stacks, int age) {
    VerdictPacket(FriendlyByteBuf buf) { this(buf.readUnsignedByte(), buf.readVarInt()); }
    void encode(FriendlyByteBuf buf) { buf.writeByte(stacks); buf.writeVarInt(age); }

    public static void send(ServerPlayer player, int stacks, int age) {
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new VerdictPacket(stacks, age));
    }

    void handle(Supplier<NetworkEvent.Context> context) {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player != null) {
            var data = player.getPersistentData();
            data.putInt("goetyarcana.verdict_stacks", stacks);
            data.putInt("goetyarcana.verdict_exec_ticks", age);
        }
        context.get().setPacketHandled(true);
    }
}
