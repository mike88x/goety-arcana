package com.goetyarcana.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import java.util.function.Supplier;

/** Snapshot plus an optional one-shot effect. Forge persistent data is server-local. */
public record OmniforgeLootPacket(int id, boolean robe, int mask, int charge, int school, long until,
                                  int effect, double x, double y, double z, float radius, boolean full,
                                  boolean usurper, long timeSlowUntil) {
    public static final int ASCENSION = 4, BANISH = 5;
    public static final String SEAL = "goetyarcana.usurper_active", SLOW = "goetyarcana.time_slow_until";
    public static final int STATE = 0, BURST = 1, ECHO = 2, SHIELD = 3;
    public static OmniforgeLootPacket snapshot(ServerPlayer p, int fx, float radius, boolean full) {
        var tag = p.getPersistentData();
        return new OmniforgeLootPacket(p.getId(), tag.getBoolean("goetyarcana.robe_active"),
                tag.getInt("goetyarcana.robe_echo_mask"), tag.getInt("goetyarcana.edict_charge"),
                tag.getInt("goetyarcana.last_spell_type"), tag.getLong("goetyarcana.last_spell_until"),
                fx, p.getX(), p.getY(), p.getZ(), radius, full, tag.getBoolean(SEAL), tag.getLong(SLOW));
    }

    public static void banish(ServerPlayer p, net.minecraft.world.entity.Entity target) {
        var state = snapshot(p, BANISH, 0, false);
        var packet = new OmniforgeLootPacket(state.id, state.robe, state.mask, state.charge, state.school, state.until,
                BANISH, target.getX(), target.getY(), target.getZ(), 0, false, state.usurper, state.timeSlowUntil);
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> target), packet);
    }

    public static void send(ServerPlayer p, int fx, float radius, boolean full) {
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), snapshot(p, fx, radius, full));
    }

    public void encode(FriendlyByteBuf b) {
        b.writeVarInt(id).writeBoolean(robe);
        b.writeVarInt(mask).writeByte(charge).writeByte(school).writeLong(until).writeByte(effect)
                .writeDouble(x).writeDouble(y).writeDouble(z).writeFloat(radius).writeBoolean(full)
                .writeBoolean(usurper).writeLong(timeSlowUntil);
    }

    public static OmniforgeLootPacket decode(FriendlyByteBuf b) {
        return new OmniforgeLootPacket(b.readVarInt(), b.readBoolean(), b.readVarInt(), b.readByte(), b.readByte(),
                b.readLong(), b.readByte(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readBoolean(),
                b.readBoolean(), b.readLong());
    }

    public static void handle(OmniforgeLootPacket packet, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.goetyarcana.client.OmniforgeLootClient.apply(packet));
        ctx.get().setPacketHandled(true);
    }
}
