package com.goetyarcana.network;

import com.goetyarcana.staff.OmniforgeStaff;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

public record StaffPacket(int effect, BlockPos pos, int entity, int value, int mask, int duration) {
    public static final int START = 0, VOLLEY = 1, END = 2, RITUAL = 3, FINISH = 4;

    public enum Op { SELECT, TOGGLE, CLEAR, OPEN, ADVENT }

    public record Action(Op op, int slot) {
        Action(FriendlyByteBuf b) { this(b.readEnum(Op.class), b.readByte()); }
        void encode(FriendlyByteBuf b) { b.writeEnum(op).writeByte(slot); }
        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer p = context.get().getSender();
            if (p != null) OmniforgeStaff.action(p, op, slot);
        }
    }

    StaffPacket(FriendlyByteBuf b) {
        this(b.readByte(), b.readBlockPos(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt());
    }

    void encode(FriendlyByteBuf b) {
        b.writeByte(effect);
        b.writeBlockPos(pos);
        b.writeVarInt(entity).writeVarInt(value).writeVarInt(mask).writeVarInt(duration);
    }

    void handle(Supplier<NetworkEvent.Context> context) {
        com.goetyarcana.client.StaffClient.apply(this);
    }

    public static void advent(ServerPlayer p, int effect, int value, int mask, int duration) {
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p),
                new StaffPacket(effect, p.blockPosition(), p.getId(), value, mask, duration));
    }

    public static void ritual(ServerLevel level, BlockPos pos, int effect, int seconds, int mask, int duration) {
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_CHUNK.with(() -> level.getChunkAt(pos)),
                new StaffPacket(effect, pos, 0, seconds, mask, duration));
    }
}
