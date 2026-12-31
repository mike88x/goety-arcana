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
                                  boolean usurper, long timeSlowUntil, boolean coronation, boolean invulnerable,
                                  int finalCharge, int law, double tx, double ty, double tz) {
    public static final String CROWN = "goetyarcana.coronation_active", WARD = "goetyarcana.coronation_invuln",
            FINAL_CHARGE = "goetyarcana.final_edict_charge";
    public static final int RETAINER = 8, ERASE = 9, PULSE = 10;
    public static final int ASCENSION = 4, BANISH = 5;
    public static final String SEAL = "goetyarcana.usurper_active", SLOW = "goetyarcana.time_slow_until";
    public static final int STATE = 0, BURST = 1, ECHO = 2, SHIELD = 3;
    public static OmniforgeLootPacket snapshot(ServerPlayer p, int fx, float radius, boolean full) {
        var tag = p.getPersistentData();
        return new OmniforgeLootPacket(p.getId(), tag.getBoolean("goetyarcana.robe_active"),
                tag.getInt("goetyarcana.robe_echo_mask"), tag.getInt("goetyarcana.edict_charge"),
                tag.getInt("goetyarcana.last_spell_type"), tag.getLong("goetyarcana.last_spell_until"),
                fx, p.getX(), p.getY(), p.getZ(), radius, full, tag.getBoolean(SEAL), tag.getLong(SLOW),
                tag.getBoolean(CROWN), tag.getBoolean(WARD), tag.getInt(FINAL_CHARGE), 0, 0, 0, 0);
    }

    public static void banish(ServerPlayer p, net.minecraft.world.entity.Entity target) {
        visual(p, BANISH, target.position(), 0, target.position(), false);
    }

    public static void visual(ServerPlayer p, int fx, net.minecraft.world.phys.Vec3 pos, int law,
                              net.minecraft.world.phys.Vec3 end, boolean intercept) {
        var s = snapshot(p, fx, 0, intercept);
        var packet = new OmniforgeLootPacket(s.id, s.robe, s.mask, s.charge, s.school, s.until, fx,
                pos.x,pos.y,pos.z,0,intercept,s.usurper,s.timeSlowUntil,s.coronation,s.invulnerable,s.finalCharge,
                law,end.x,end.y,end.z);
        ModNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                pos.x,pos.y,pos.z,80,p.level().dimension())), packet);
    }

    public static void send(ServerPlayer p, int fx, float radius, boolean full) {
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), snapshot(p, fx, radius, full));
    }

    public void encode(FriendlyByteBuf b) {
        b.writeVarInt(id).writeBoolean(robe);
        b.writeVarInt(mask).writeByte(charge).writeByte(school).writeLong(until).writeByte(effect)
                .writeDouble(x).writeDouble(y).writeDouble(z).writeFloat(radius).writeBoolean(full)
                .writeBoolean(usurper).writeLong(timeSlowUntil).writeBoolean(coronation).writeBoolean(invulnerable);
        b.writeVarInt(finalCharge).writeByte(law).writeDouble(tx).writeDouble(ty).writeDouble(tz);
    }

    public static OmniforgeLootPacket decode(FriendlyByteBuf b) {
        return new OmniforgeLootPacket(b.readVarInt(), b.readBoolean(), b.readVarInt(), b.readByte(), b.readByte(),
                b.readLong(), b.readByte(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readBoolean(),
                b.readBoolean(), b.readLong(), b.readBoolean(), b.readBoolean(), b.readVarInt(), b.readByte(),
                b.readDouble(), b.readDouble(), b.readDouble());
    }

    public static void handle(OmniforgeLootPacket packet, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.goetyarcana.client.OmniforgeLootClient.apply(packet));
        ctx.get().setPacketHandled(true);
    }
}
