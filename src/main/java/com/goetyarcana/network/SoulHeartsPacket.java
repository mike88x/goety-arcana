package com.goetyarcana.network;

import com.goetyarcana.client.SoulHeartsCache;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 同步玩家的灵魂心数量（护盾），客户端 HUD 用来画青蓝色的心。
 */
public class SoulHeartsPacket {

    private final int entityId;
    private final int hearts;
    private final boolean hardened;
    private final float shieldPerHeart;

    public SoulHeartsPacket(int entityId, int hearts, boolean hardened, float shieldPerHeart) {
        this.entityId = entityId;
        this.hearts = hearts;
        this.hardened = hardened;
        this.shieldPerHeart = shieldPerHeart;
    }

    public static void encode(SoulHeartsPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.entityId);
        buffer.writeVarInt(packet.hearts);
        buffer.writeBoolean(packet.hardened);
        buffer.writeFloat(packet.shieldPerHeart);
    }

    public static SoulHeartsPacket decode(FriendlyByteBuf buffer) {
        return new SoulHeartsPacket(buffer.readVarInt(), buffer.readVarInt(),
                buffer.readBoolean(), buffer.readFloat());
    }

    public static void handle(SoulHeartsPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> {
                    SoulHeartsCache.set(packet.entityId, packet.hearts);
                    com.goetyarcana.event.VoidSoulReworkVisuals.syncHardenedHearts(
                            packet.entityId, packet.hardened, packet.shieldPerHeart);
                }));
        ctx.setPacketHandled(true);
    }
}
