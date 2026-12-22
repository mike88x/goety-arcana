package com.goetyarcana.network;

import com.goetyarcana.client.fx.SoulRiftCutsceneFX;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

public record DreamAbyssFxPacket(int mode, BlockPos pos, boolean flag) {
    static void encode(DreamAbyssFxPacket packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.mode);
        buf.writeBlockPos(packet.pos);
        buf.writeBoolean(packet.flag);
    }

    static DreamAbyssFxPacket decode(FriendlyByteBuf buf) {
        return new DreamAbyssFxPacket(buf.readVarInt(), buf.readBlockPos(), buf.readBoolean());
    }

    public void send(ServerPlayer player) {
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), this);
    }

    static void handle(DreamAbyssFxPacket packet, Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            switch (packet.mode) {
                case 0 -> SoulRiftCutsceneFX.triggerActivationCutscene(packet.pos);
                case 1 -> SoulRiftCutsceneFX.triggerTransitFade(packet.flag);
                case 2 -> SoulRiftCutsceneFX.showNoFlyWarning(packet.pos.getX());
                case 3 -> {
                    // Only silent stage 3 uses zero to clear the preceding act.
                    int pct = packet.pos.getX() <= 0 && packet.pos.getY() != 3 ? 100 : packet.pos.getX();
                    com.goetyarcana.client.fx.DreamGazerClientFX.onStareStage(pct / 100F, packet.pos.getY(), packet.flag);
                }
                case 4 -> com.goetyarcana.client.fx.DreamGazerClientFX.onPullView(packet.pos, packet.flag);
            }
        });
        context.get().setPacketHandled(true);
    }
}
