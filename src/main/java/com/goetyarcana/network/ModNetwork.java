package com.goetyarcana.network;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.client.ExecutionDeathAnimation;
import com.goetyarcana.combat.ScytheCombat;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/**
 * 极简网络通道。
 *
 * <ul>
 *   <li>C2S：左键空气时把 360° 横扫请求发到服务端；</li>
 *   <li>S2C：被处决致死的怪物，通知附近客户端播放专属死亡动画。</li>
 * </ul>
 */
public final class ModNetwork {

    private static final String PROTOCOL = "5";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "main"),
            () -> PROTOCOL,
            PROTOCOL::equals,
            PROTOCOL::equals);

    public static void register() {
        int id = 0;
        CHANNEL.messageBuilder(ArmorSubSkillCastPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ArmorSubSkillCastPacket::encode)
                .decoder(ArmorSubSkillCastPacket::decode)
                .consumerMainThread(ArmorSubSkillCastPacket::handle)
                .add();
        CHANNEL.messageBuilder(ArmorSubSkillHudPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ArmorSubSkillHudPacket::encode)
                .decoder(ArmorSubSkillHudPacket::decode)
                .consumerMainThread(ArmorSubSkillHudPacket::handle)
                .add();
        CHANNEL.messageBuilder(VoidSoulFxPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(VoidSoulFxPacket::encode)
                .decoder(VoidSoulFxPacket::decode)
                .consumerMainThread(VoidSoulFxPacket::handle)
                .add();

        CHANNEL.messageBuilder(AbyssalCollapseCastPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(AbyssalCollapseCastPacket::encode)
                .decoder(AbyssalCollapseCastPacket::decode)
                .consumerMainThread(AbyssalCollapseCastPacket::handle)
                .add();

        CHANNEL.messageBuilder(SoulSiphonCastPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(SoulSiphonCastPacket::encode).decoder(SoulSiphonCastPacket::decode)
                .consumerMainThread(SoulSiphonCastPacket::handle).add();

        CHANNEL.messageBuilder(SoulWingsTakeoffPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(SoulWingsTakeoffPacket::encode)
                .decoder(SoulWingsTakeoffPacket::decode)
                .consumerMainThread(SoulWingsTakeoffPacket::handle)
                .add();

        CHANNEL.messageBuilder(ScytheSwingPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ScytheSwingPacket::encode)
                .decoder(ScytheSwingPacket::decode)
                .consumerMainThread(ScytheSwingPacket::handle)
                .add();

        CHANNEL.messageBuilder(ExecutionDeathPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ExecutionDeathPacket::encode)
                .decoder(ExecutionDeathPacket::decode)
                .consumerMainThread(ExecutionDeathPacket::handle)
                .add();

        CHANNEL.messageBuilder(SoulPursuitPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SoulPursuitPacket::encode)
                .decoder(SoulPursuitPacket::decode)
                .consumerMainThread(SoulPursuitPacket::handle)
                .add();

        CHANNEL.messageBuilder(ShriekmawCannonImpactPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ShriekmawCannonImpactPacket::encode)
                .decoder(ShriekmawCannonImpactPacket::decode)
                .consumerMainThread(ShriekmawCannonImpactPacket::handle)
                .add();
        CHANNEL.messageBuilder(ShriekmawWhipPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ShriekmawWhipPacket::encode)
                .decoder(ShriekmawWhipPacket::decode)
                .consumerMainThread(ShriekmawWhipPacket::handle)
                .add();
        CHANNEL.messageBuilder(ShriekmawBashPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ShriekmawBashPacket::encode)
                .decoder(ShriekmawBashPacket::decode)
                .consumerMainThread(ShriekmawBashPacket::handle)
                .add();
        CHANNEL.messageBuilder(ShriekPhase2BStatusPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ShriekPhase2BStatusPacket::encode)
                .decoder(ShriekPhase2BStatusPacket::decode)
                .consumerMainThread(ShriekPhase2BStatusPacket::handle)
                .add();
        CHANNEL.messageBuilder(ShriekPhase2BBurstPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ShriekPhase2BBurstPacket::encode)
                .decoder(ShriekPhase2BBurstPacket::decode)
                .consumerMainThread(ShriekPhase2BBurstPacket::handle)
                .add();
        CHANNEL.messageBuilder(ShriekPhase2BBeamPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ShriekPhase2BBeamPacket::encode)
                .decoder(ShriekPhase2BBeamPacket::decode)
                .consumerMainThread(ShriekPhase2BBeamPacket::handle)
                .add();
        CHANNEL.messageBuilder(ShriekPhase2BActionPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ShriekPhase2BActionPacket::encode)
                .decoder(ShriekPhase2BActionPacket::decode)
                .consumerMainThread(ShriekPhase2BActionPacket::handle)
                .add();

        CHANNEL.messageBuilder(ShriekEntityStatePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ShriekEntityStatePacket::encode)
                .decoder(ShriekEntityStatePacket::decode)
                .consumerMainThread(ShriekEntityStatePacket::handle)
                .add();
        CHANNEL.messageBuilder(ShriekEntityBurstPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ShriekEntityBurstPacket::encode)
                .decoder(ShriekEntityBurstPacket::decode)
                .consumerMainThread(ShriekEntityBurstPacket::handle)
                .add();
        CHANNEL.messageBuilder(ShriekRiftSyncPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ShriekRiftSyncPacket::encode)
                .decoder(ShriekRiftSyncPacket::decode)
                .consumerMainThread(ShriekRiftSyncPacket::handle)
                .add();
        CHANNEL.messageBuilder(ShriekRiftEventPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ShriekRiftEventPacket::encode)
                .decoder(ShriekRiftEventPacket::decode)
                .consumerMainThread(ShriekRiftEventPacket::handle)
                .add();

        CHANNEL.messageBuilder(ShriekNightStatePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ShriekNightStatePacket::encode)
                .decoder(ShriekNightStatePacket::decode)
                .consumerMainThread(ShriekNightStatePacket::handle)
                .add();
        CHANNEL.messageBuilder(ShriekAltarRitualPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ShriekAltarRitualPacket::encode)
                .decoder(ShriekAltarRitualPacket::decode)
                .consumerMainThread(ShriekAltarRitualPacket::handle)
                .add();

        CHANNEL.messageBuilder(LoveHateAuraPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(LoveHateAuraPacket::encode)
                .decoder(LoveHateAuraPacket::decode)
                .consumerMainThread(LoveHateAuraPacket::handle)
                .add();

        CHANNEL.messageBuilder(LoveHateBurstPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(LoveHateBurstPacket::encode)
                .decoder(LoveHateBurstPacket::decode)
                .consumerMainThread(LoveHateBurstPacket::handle)
                .add();

        CHANNEL.messageBuilder(AbyssalCooldownPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(AbyssalCooldownPacket::encode)
                .decoder(AbyssalCooldownPacket::decode)
                .consumerMainThread(AbyssalCooldownPacket::handle)
                .add();

        CHANNEL.messageBuilder(AbyssalCollapsePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(AbyssalCollapsePacket::encode)
                .decoder(AbyssalCollapsePacket::decode)
                .consumerMainThread(AbyssalCollapsePacket::handle)
                .add();

        CHANNEL.messageBuilder(VoidMarkSyncPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(VoidMarkSyncPacket::encode)
                .decoder(VoidMarkSyncPacket::decode)
                .consumerMainThread(VoidMarkSyncPacket::handle)
                .add();

        CHANNEL.messageBuilder(InfernalPillarPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(InfernalPillarPacket::encode)
                .decoder(InfernalPillarPacket::decode)
                .consumerMainThread(InfernalPillarPacket::handle)
                .add();

        CHANNEL.messageBuilder(VoidCreeperBlastPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(VoidCreeperBlastPacket::encode)
                .decoder(VoidCreeperBlastPacket::decode)
                .consumerMainThread(VoidCreeperBlastPacket::handle)
                .add();

        CHANNEL.messageBuilder(SoulEnergySyncPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SoulEnergySyncPacket::encode).decoder(SoulEnergySyncPacket::decode)
                .consumerMainThread(SoulEnergySyncPacket::handle).add();

        CHANNEL.messageBuilder(SoulShieldFxPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SoulShieldFxPacket::encode).decoder(SoulShieldFxPacket::decode)
                .consumerMainThread(SoulShieldFxPacket::handle).add();

        CHANNEL.messageBuilder(SoulSiphonCooldownPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SoulSiphonCooldownPacket::encode).decoder(SoulSiphonCooldownPacket::decode)
                .consumerMainThread(SoulSiphonCooldownPacket::handle).add();

        CHANNEL.messageBuilder(SoulSiphonStartPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SoulSiphonStartPacket::encode).decoder(SoulSiphonStartPacket::decode)
                .consumerMainThread(SoulSiphonStartPacket::handle).add();

        CHANNEL.messageBuilder(PhoenixRebirthWorldPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PhoenixRebirthWorldPacket::encode)
                .decoder(PhoenixRebirthWorldPacket::decode)
                .consumerMainThread(PhoenixRebirthWorldPacket::handle)
                .add();

        CHANNEL.messageBuilder(SoulHeartsPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SoulHeartsPacket::encode).decoder(SoulHeartsPacket::decode)
                .consumerMainThread(SoulHeartsPacket::handle).add();
        CHANNEL.messageBuilder(VoidCursePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(VoidCursePacket::encode)
                .decoder(VoidCursePacket::decode)
                .consumerMainThread(VoidCursePacket::handle)
                .add();
        CHANNEL.messageBuilder(DreamAbyssFxPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(DreamAbyssFxPacket::encode).decoder(DreamAbyssFxPacket::decode)
                .consumerMainThread(DreamAbyssFxPacket::handle).add();
        CHANNEL.messageBuilder(DreamArenaStatePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(DreamArenaStatePacket::encode).decoder(DreamArenaStatePacket::decode)
                .consumerMainThread(DreamArenaStatePacket::handle).add();
        CHANNEL.messageBuilder(OmniforgeLootPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(OmniforgeLootPacket::encode).decoder(OmniforgeLootPacket::decode)
                .consumerMainThread(OmniforgeLootPacket::handle).add();
        CHANNEL.messageBuilder(StaffPacket.Action.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(StaffPacket.Action::encode).decoder(StaffPacket.Action::new)
                .consumerMainThread(StaffPacket.Action::handle).add();
        CHANNEL.messageBuilder(StaffPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(StaffPacket::encode).decoder(StaffPacket::new)
                .consumerMainThread(StaffPacket::handle).add();
        CHANNEL.messageBuilder(UsurperTimeSlowPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder((packet, buf) -> {}).decoder(buf -> new UsurperTimeSlowPacket())
                .consumerMainThread(UsurperTimeSlowPacket::handle).add();
        CHANNEL.messageBuilder(VerdictPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(VerdictPacket::encode).decoder(VerdictPacket::new)
                .consumerMainThread(VerdictPacket::handle).add();
    }

    /** 臂炮轰爆特效广播。 */
    public static void sendShriekmawCannonImpact(ServerLevel level, int shooterId,
                                                 double x, double y, double z, boolean charged) {
        CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        x, y, z, 64.0D, level.dimension())),
                new ShriekmawCannonImpactPacket(shooterId, x, y, z, charged));
    }

    public record ShriekmawCannonImpactPacket(int shooterId, double x, double y, double z, boolean charged) {
        public static void encode(ShriekmawCannonImpactPacket p, FriendlyByteBuf b) {
            b.writeVarInt(p.shooterId());
            b.writeDouble(p.x());
            b.writeDouble(p.y());
            b.writeDouble(p.z());
            b.writeBoolean(p.charged());
        }

        public static ShriekmawCannonImpactPacket decode(FriendlyByteBuf b) {
            return new ShriekmawCannonImpactPacket(b.readVarInt(), b.readDouble(), b.readDouble(),
                    b.readDouble(), b.readBoolean());
        }

        public static void handle(ShriekmawCannonImpactPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.event.ShriekPhase3Visuals.triggerShriekmawCannonImpact(
                            p.shooterId(), p.x(), p.y(), p.z(), p.charged())));
            c.setPacketHandled(true);
        }
    }

    /** 客户端左键鞭刃（含空挥）。 */
    public static void sendShriekmawWhip() {
        CHANNEL.sendToServer(new ShriekmawWhipPacket());
    }

    public record ShriekmawWhipPacket() {
        public static void encode(ShriekmawWhipPacket p, FriendlyByteBuf b) {
        }

        public static ShriekmawWhipPacket decode(FriendlyByteBuf b) {
            return new ShriekmawWhipPacket();
        }

        public static void handle(ShriekmawWhipPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> {
                ServerPlayer sender = c.getSender();
                if (sender != null) {
                    com.goetyarcana.event.ShriekPhase3Handler.tryWhip(sender);
                }
            });
            c.setPacketHandled(true);
        }
    }

    /** 客户端举盾左键冲撞。 */
    public static void sendShriekmawBash() {
        CHANNEL.sendToServer(new ShriekmawBashPacket());
    }

    public record ShriekmawBashPacket() {
        public static void encode(ShriekmawBashPacket p, FriendlyByteBuf b) {
        }

        public static ShriekmawBashPacket decode(FriendlyByteBuf b) {
            return new ShriekmawBashPacket();
        }

        public static void handle(ShriekmawBashPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> {
                ServerPlayer sender = c.getSender();
                if (sender != null) {
                    com.goetyarcana.event.ShriekPhase3Handler.tryBash(sender);
                }
            });
            c.setPacketHandled(true);
        }
    }


    // ---------------------------------------------------------------- 虚空/灵魂体系加强

    public static void sendArmorSubSkillCast() {
        CHANNEL.sendToServer(new ArmorSubSkillCastPacket());
    }

    public record ArmorSubSkillCastPacket() {
        public static void encode(ArmorSubSkillCastPacket p, FriendlyByteBuf b) {
        }

        public static ArmorSubSkillCastPacket decode(FriendlyByteBuf b) {
            return new ArmorSubSkillCastPacket();
        }

        public static void handle(ArmorSubSkillCastPacket p, java.util.function.Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> {
                ServerPlayer sender = c.getSender();
                if (sender != null) {
                    com.goetyarcana.event.VoidSoulReworkEvents.onSubSkillKey(sender);
                }
            });
            c.setPacketHandled(true);
        }
    }

    public static void sendArmorSubSkillHud(ServerPlayer player, int charges, int maxCharges,
                                            int remainingTicks, int totalTicks) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new ArmorSubSkillHudPacket(charges, maxCharges, remainingTicks, totalTicks));
    }

    public record ArmorSubSkillHudPacket(int charges, int maxCharges, int remainingTicks, int totalTicks) {
        public static void encode(ArmorSubSkillHudPacket p, FriendlyByteBuf b) {
            b.writeVarInt(p.charges());
            b.writeVarInt(p.maxCharges());
            b.writeVarInt(p.remainingTicks());
            b.writeVarInt(p.totalTicks());
        }

        public static ArmorSubSkillHudPacket decode(FriendlyByteBuf b) {
            return new ArmorSubSkillHudPacket(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt());
        }

        public static void handle(ArmorSubSkillHudPacket p, java.util.function.Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.event.VoidSoulReworkVisuals.syncSubSkillHud(
                            p.charges(), p.maxCharges(), p.remainingTicks(), p.totalTicks())));
            c.setPacketHandled(true);
        }
    }

    /** 通用视觉包（含玩家 id、6 个 double、1 个 boolean、1 个 float）。 */
    public record VoidSoulFxPacket(int kind, int id, double a, double b, double c,
                                   double d, double e, double f, boolean flag, float value) {
        public static void encode(VoidSoulFxPacket p, FriendlyByteBuf buf) {
            buf.writeByte(p.kind());
            buf.writeVarInt(p.id());
            buf.writeDouble(p.a());
            buf.writeDouble(p.b());
            buf.writeDouble(p.c());
            buf.writeDouble(p.d());
            buf.writeDouble(p.e());
            buf.writeDouble(p.f());
            buf.writeBoolean(p.flag());
            buf.writeFloat(p.value());
        }

        public static VoidSoulFxPacket decode(FriendlyByteBuf buf) {
            return new VoidSoulFxPacket(buf.readUnsignedByte(), buf.readVarInt(),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readBoolean(), buf.readFloat());
        }

        public static void handle(VoidSoulFxPacket p, java.util.function.Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> {
                        var v = com.goetyarcana.event.VoidSoulReworkVisuals.class;
                        switch (p.kind()) {
                            case 0 -> com.goetyarcana.event.VoidSoulReworkVisuals.triggerRiftStep(
                                    p.id(), p.a(), p.b(), p.c(), p.d(), p.e(), p.f(), p.flag());
                            case 1 -> com.goetyarcana.event.VoidSoulReworkVisuals.triggerSoulAegis(
                                    p.id(), p.a(), p.b(), p.c());
                            case 2 -> com.goetyarcana.event.VoidSoulReworkVisuals.triggerSoulAerialDash(
                                    p.id(), p.a(), p.b(), p.c(), p.d(), p.e(), p.f());
                            case 3 -> com.goetyarcana.event.VoidSoulReworkVisuals.syncDiveCharge(
                                    p.id(), p.flag(), p.value());
                            case 4 -> com.goetyarcana.event.VoidSoulReworkVisuals.triggerDiveShockwave(
                                    p.a(), p.b(), p.c(), p.value(), p.flag());
                            case 5 -> com.goetyarcana.event.VoidSoulReworkVisuals.triggerSoulArrowSplash(
                                    p.a(), p.b(), p.c(), p.flag());
                            case 6 -> com.goetyarcana.event.VoidSoulReworkVisuals.triggerPhoenixSwoop(
                                    p.a(), p.b(), p.c(), p.value());
                            case 7 -> com.goetyarcana.event.VoidSoulReworkVisuals.triggerSoulFormRebirth(
                                    p.id(), p.a(), p.b(), p.c());
                            case 8 -> com.goetyarcana.event.VoidSoulReworkVisuals.syncVoidPhase(
                                    p.id(), p.flag(), p.value());
                            case 9 -> com.goetyarcana.event.VoidSoulReworkVisuals.triggerSoulWingGuardBlock(
                                    p.id(), p.a(), p.b(), p.c());
                            default -> {
                            }
                        }
                    }));
            c.setPacketHandled(true);
        }
    }

    public static void sendVoidSoulFx(ServerLevel level, double x, double y, double z,
                                      VoidSoulFxPacket packet) {
        CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                x, y, z, 64.0D, level.dimension())), packet);
    }

    // ---------------------------------------------------------------- 尖啸之夜 Phase 2B

    public static void sendShriekPhase2BStatus(net.minecraft.world.entity.Entity entity, int mask, int ttl) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity),
                new ShriekPhase2BStatusPacket(entity.getId(), mask, ttl));
    }

    public record ShriekPhase2BStatusPacket(int entityId, int mask, int ttl) {
        public static void encode(ShriekPhase2BStatusPacket p, FriendlyByteBuf b) {
            b.writeVarInt(p.entityId());
            b.writeVarInt(p.mask());
            b.writeVarInt(p.ttl());
        }

        public static ShriekPhase2BStatusPacket decode(FriendlyByteBuf b) {
            return new ShriekPhase2BStatusPacket(b.readVarInt(), b.readVarInt(), b.readVarInt());
        }

        public static void handle(ShriekPhase2BStatusPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.event.ShriekPhase2BVisuals.applyStatusMask(
                            p.entityId(), p.mask(), p.ttl())));
            c.setPacketHandled(true);
        }
    }

    public static void sendShriekPhase2BBurst(ServerLevel level, int eventType,
                                              double x, double y, double z,
                                              double dx, double dy, double dz) {
        CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        x, y, z, com.goetyarcana.event.ShriekPhase2BVisuals.STATUS_SYNC_RADIUS,
                        level.dimension())),
                new ShriekPhase2BBurstPacket(eventType, x, y, z, dx, dy, dz));
    }

    public record ShriekPhase2BBurstPacket(int eventType, double x, double y, double z,
                                           double dx, double dy, double dz) {
        public static void encode(ShriekPhase2BBurstPacket p, FriendlyByteBuf b) {
            b.writeVarInt(p.eventType());
            b.writeDouble(p.x());
            b.writeDouble(p.y());
            b.writeDouble(p.z());
            b.writeDouble(p.dx());
            b.writeDouble(p.dy());
            b.writeDouble(p.dz());
        }

        public static ShriekPhase2BBurstPacket decode(FriendlyByteBuf b) {
            return new ShriekPhase2BBurstPacket(b.readVarInt(), b.readDouble(), b.readDouble(),
                    b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble());
        }

        public static void handle(ShriekPhase2BBurstPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.event.ShriekPhase2BVisuals.triggerBurstEvent(
                            p.eventType(), p.x(), p.y(), p.z(), p.dx(), p.dy(), p.dz())));
            c.setPacketHandled(true);
        }
    }

    public static void sendShriekPhase2BBeam(ServerLevel level, int beamType,
                                             double sx, double sy, double sz,
                                             double tx, double ty, double tz, int dur) {
        CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        sx, sy, sz, com.goetyarcana.event.ShriekPhase2BVisuals.STATUS_SYNC_RADIUS,
                        level.dimension())),
                new ShriekPhase2BBeamPacket(beamType, sx, sy, sz, tx, ty, tz, dur));
    }

    public record ShriekPhase2BBeamPacket(int beamType, double sx, double sy, double sz,
                                          double tx, double ty, double tz, int dur) {
        public static void encode(ShriekPhase2BBeamPacket p, FriendlyByteBuf b) {
            b.writeVarInt(p.beamType());
            b.writeDouble(p.sx());
            b.writeDouble(p.sy());
            b.writeDouble(p.sz());
            b.writeDouble(p.tx());
            b.writeDouble(p.ty());
            b.writeDouble(p.tz());
            b.writeVarInt(p.dur());
        }

        public static ShriekPhase2BBeamPacket decode(FriendlyByteBuf b) {
            return new ShriekPhase2BBeamPacket(b.readVarInt(), b.readDouble(), b.readDouble(),
                    b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readVarInt());
        }

        public static void handle(ShriekPhase2BBeamPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.event.ShriekPhase2BVisuals.spawnBeam(
                            p.beamType(), p.sx(), p.sy(), p.sz(), p.tx(), p.ty(), p.tz(), p.dur())));
            c.setPacketHandled(true);
        }
    }

    public static void sendShriekPhase2BAction(ServerLevel level, int entityId, int action, int ticks) {
        net.minecraft.world.entity.Entity entity = level.getEntity(entityId);
        if (entity == null) {
            return;
        }
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity),
                new ShriekPhase2BActionPacket(entityId, action, ticks));
    }

    public record ShriekPhase2BActionPacket(int entityId, int actionType, int durationTicks) {
        public static void encode(ShriekPhase2BActionPacket p, FriendlyByteBuf b) {
            b.writeVarInt(p.entityId());
            b.writeVarInt(p.actionType());
            b.writeVarInt(p.durationTicks());
        }

        public static ShriekPhase2BActionPacket decode(FriendlyByteBuf b) {
            return new ShriekPhase2BActionPacket(b.readVarInt(), b.readVarInt(), b.readVarInt());
        }

        public static void handle(ShriekPhase2BActionPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.event.ShriekPhase2BVisuals.triggerMobAction(
                            p.entityId(), p.actionType(), p.durationTicks())));
            c.setPacketHandled(true);
        }
    }

    // ---------------------------------------------------------------- 尖啸之夜 Phase 2A

    public static void sendShriekEntityState(net.minecraft.world.entity.Entity entity, int flags,
                                             float shieldRatio, int ttl) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity),
                new ShriekEntityStatePacket(entity.getId(), flags, shieldRatio, ttl));
    }

    public record ShriekEntityStatePacket(int entityId, int flags, float shieldRatio, int ttl) {
        public static void encode(ShriekEntityStatePacket p, FriendlyByteBuf b) {
            b.writeVarInt(p.entityId());
            b.writeVarInt(p.flags());
            b.writeFloat(p.shieldRatio());
            b.writeVarInt(p.ttl());
        }

        public static ShriekEntityStatePacket decode(FriendlyByteBuf b) {
            return new ShriekEntityStatePacket(b.readVarInt(), b.readVarInt(), b.readFloat(),
                    b.readVarInt());
        }

        public static void handle(ShriekEntityStatePacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.event.ShriekPhase2AVisuals.applyEntityState(
                            p.entityId(), p.flags(), p.shieldRatio(), p.ttl())));
            c.setPacketHandled(true);
        }
    }

    public static void sendShriekEntityBurst(ServerLevel level, int burstType, int entityId,
                                             double x, double y, double z, float width, float height) {
        CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        x, y, z, com.goetyarcana.event.ShriekPhase2AVisuals.SYNC_RADIUS,
                        level.dimension())),
                new ShriekEntityBurstPacket(burstType, entityId, x, y, z, width, height));
    }

    public record ShriekEntityBurstPacket(int burstType, int entityId, double x, double y, double z,
                                          float width, float height) {
        public static void encode(ShriekEntityBurstPacket p, FriendlyByteBuf b) {
            b.writeVarInt(p.burstType());
            b.writeVarInt(p.entityId());
            b.writeDouble(p.x());
            b.writeDouble(p.y());
            b.writeDouble(p.z());
            b.writeFloat(p.width());
            b.writeFloat(p.height());
        }

        public static ShriekEntityBurstPacket decode(FriendlyByteBuf b) {
            return new ShriekEntityBurstPacket(b.readVarInt(), b.readVarInt(), b.readDouble(),
                    b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat());
        }

        public static void handle(ShriekEntityBurstPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.event.ShriekPhase2AVisuals.triggerEntityBurst(
                            p.burstType(), p.entityId(), p.x(), p.y(), p.z(), p.width(), p.height())));
            c.setPacketHandled(true);
        }
    }

    public static void sendShriekRiftSync(ServerLevel level, int riftId, int dimType,
                                          double x, double y, double z, float hpRatio,
                                          float lifeRatio, boolean remove) {
        CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        x, y, z, com.goetyarcana.event.ShriekPhase2AVisuals.RIFT_SYNC_RADIUS,
                        level.dimension())),
                new ShriekRiftSyncPacket(riftId, dimType, x, y, z, hpRatio, lifeRatio, remove));
    }

    public record ShriekRiftSyncPacket(int riftId, int dimType, double x, double y, double z,
                                       float hpRatio, float lifeRatio, boolean remove) {
        public static void encode(ShriekRiftSyncPacket p, FriendlyByteBuf b) {
            b.writeVarInt(p.riftId());
            b.writeVarInt(p.dimType());
            b.writeDouble(p.x());
            b.writeDouble(p.y());
            b.writeDouble(p.z());
            b.writeFloat(p.hpRatio());
            b.writeFloat(p.lifeRatio());
            b.writeBoolean(p.remove());
        }

        public static ShriekRiftSyncPacket decode(FriendlyByteBuf b) {
            return new ShriekRiftSyncPacket(b.readVarInt(), b.readVarInt(), b.readDouble(),
                    b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat(), b.readBoolean());
        }

        public static void handle(ShriekRiftSyncPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.event.ShriekPhase2AVisuals.syncRift(
                            p.riftId(), p.dimType(), p.x(), p.y(), p.z(),
                            p.hpRatio(), p.lifeRatio(), p.remove())));
            c.setPacketHandled(true);
        }
    }

    public static void sendShriekRiftEvent(ServerLevel level, int eventType, int riftId,
                                           int dimType, double x, double y, double z) {
        CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        x, y, z, com.goetyarcana.event.ShriekPhase2AVisuals.RIFT_SYNC_RADIUS,
                        level.dimension())),
                new ShriekRiftEventPacket(eventType, riftId, dimType, x, y, z));
    }

    public record ShriekRiftEventPacket(int eventType, int riftId, int dimType,
                                        double x, double y, double z) {
        public static void encode(ShriekRiftEventPacket p, FriendlyByteBuf b) {
            b.writeVarInt(p.eventType());
            b.writeVarInt(p.riftId());
            b.writeVarInt(p.dimType());
            b.writeDouble(p.x());
            b.writeDouble(p.y());
            b.writeDouble(p.z());
        }

        public static ShriekRiftEventPacket decode(FriendlyByteBuf b) {
            return new ShriekRiftEventPacket(b.readVarInt(), b.readVarInt(), b.readVarInt(),
                    b.readDouble(), b.readDouble(), b.readDouble());
        }

        public static void handle(ShriekRiftEventPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.event.ShriekPhase2AVisuals.triggerRiftEvent(
                            p.eventType(), p.riftId(), p.dimType(), p.x(), p.y(), p.z())));
            c.setPacketHandled(true);
        }
    }

    /** 尖啸之夜状态同步（含祭坛坐标，重连后也能看到常驻棱晶）。 */
    public static void sendShriekNightState(ServerPlayer player, boolean active, float intensity,
                                            boolean hasAltar, double altarX, double altarY, double altarZ) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new ShriekNightStatePacket(active, intensity, hasAltar, altarX, altarY, altarZ));
    }

    public record ShriekNightStatePacket(boolean active, float intensity, boolean hasAltar,
                                         double altarX, double altarY, double altarZ) {
        public static void encode(ShriekNightStatePacket p, FriendlyByteBuf b) {
            b.writeBoolean(p.active());
            b.writeFloat(p.intensity());
            b.writeBoolean(p.hasAltar());
            b.writeDouble(p.altarX());
            b.writeDouble(p.altarY());
            b.writeDouble(p.altarZ());
        }

        public static ShriekNightStatePacket decode(FriendlyByteBuf b) {
            return new ShriekNightStatePacket(b.readBoolean(), b.readFloat(), b.readBoolean(),
                    b.readDouble(), b.readDouble(), b.readDouble());
        }

        public static void handle(ShriekNightStatePacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.event.ShriekNightVisuals.applyNightState(
                            p.active(), p.intensity(), p.hasAltar(),
                            p.altarX(), p.altarY(), p.altarZ())));
            c.setPacketHandled(true);
        }
    }

    /** 祭坛仪式演出（96 格内广播）。 */
    public static void sendShriekAltarRitual(ServerLevel level, double x, double y, double z, int ticks) {
        CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        x, y, z, com.goetyarcana.event.ShriekNightVisuals.RITUAL_SYNC_RANGE,
                        level.dimension())),
                new ShriekAltarRitualPacket(x, y, z, ticks));
    }

    public record ShriekAltarRitualPacket(double x, double y, double z, int ticks) {
        public static void encode(ShriekAltarRitualPacket p, FriendlyByteBuf b) {
            b.writeDouble(p.x());
            b.writeDouble(p.y());
            b.writeDouble(p.z());
            b.writeVarInt(p.ticks());
        }

        public static ShriekAltarRitualPacket decode(FriendlyByteBuf b) {
            return new ShriekAltarRitualPacket(b.readDouble(), b.readDouble(), b.readDouble(),
                    b.readVarInt());
        }

        public static void handle(ShriekAltarRitualPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.event.ShriekNightVisuals.triggerAltarRitual(
                            p.x(), p.y(), p.z(), p.ticks())));
            c.setPacketHandled(true);
        }
    }

    /** 爱恨常驻光环同步（非玩家实体，48 格内广播）。 */
    public static void sendLoveHateAura(ServerLevel level, net.minecraft.world.entity.Entity entity,
                                        int mask, int ttl) {
        CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        entity.getX(), entity.getY(), entity.getZ(),
                        com.goetyarcana.combat.LoveHateEffectVisuals.SYNC_RADIUS, level.dimension())),
                new LoveHateAuraPacket(entity.getId(), mask, ttl));
    }

    public record LoveHateAuraPacket(int entityId, int mask, int ttl) {
        public static void encode(LoveHateAuraPacket p, FriendlyByteBuf b) {
            b.writeVarInt(p.entityId());
            b.writeVarInt(p.mask());
            b.writeVarInt(p.ttl());
        }

        public static LoveHateAuraPacket decode(FriendlyByteBuf b) {
            return new LoveHateAuraPacket(b.readVarInt(), b.readVarInt(), b.readVarInt());
        }

        public static void handle(LoveHateAuraPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.client.fx.LoveHateEffectFX.syncEntityAura(
                            p.entityId(), p.mask(), p.ttl())));
            c.setPacketHandled(true);
        }
    }

    /** 爱恨效果的转化爆发（48 格内广播）。 */
    public static void sendLoveHateBurst(ServerLevel level, double x, double y, double z,
                                         boolean hateToLove, float amount) {
        CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        x, y, z, com.goetyarcana.combat.LoveHateEffectVisuals.SYNC_RADIUS,
                        level.dimension())),
                new LoveHateBurstPacket(hateToLove, x, y, z, amount));
    }

    public record LoveHateBurstPacket(boolean hateToLove, double x, double y, double z, float amount) {
        public static void encode(LoveHateBurstPacket p, FriendlyByteBuf b) {
            b.writeBoolean(p.hateToLove());
            b.writeDouble(p.x());
            b.writeDouble(p.y());
            b.writeDouble(p.z());
            b.writeFloat(p.amount());
        }

        public static LoveHateBurstPacket decode(FriendlyByteBuf b) {
            return new LoveHateBurstPacket(b.readBoolean(), b.readDouble(), b.readDouble(),
                    b.readDouble(), b.readFloat());
        }

        public static void handle(LoveHateBurstPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.client.fx.LoveHateEffectFX.spawnConversionBurst(
                            p.hateToLove(), p.x(), p.y(), p.z(), p.amount())));
            c.setPacketHandled(true);
        }
    }

    /** 星渊坍缩冷却同步（HUD 读条）。 */
    public static void sendAbyssalCooldown(ServerPlayer player, int remaining, int total) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new AbyssalCooldownPacket(remaining, total));
    }

    public record AbyssalCooldownPacket(int remaining, int total) {
        public static void encode(AbyssalCooldownPacket p, FriendlyByteBuf b) {
            b.writeVarInt(p.remaining());
            b.writeVarInt(p.total());
        }

        public static AbyssalCooldownPacket decode(FriendlyByteBuf b) {
            return new AbyssalCooldownPacket(b.readVarInt(), b.readVarInt());
        }

        public static void handle(AbyssalCooldownPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.client.AbyssalHud.setCooldown(p.remaining(), p.total())));
            c.setPacketHandled(true);
        }
    }

    /** 星渊坍缩领域（96 格内广播）。 */
    public static void sendAbyssalCollapse(ServerLevel level, double x, double y, double z,
                                           float radius, int durationTicks) {
        CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        x, y, z, 96.0D, level.dimension())),
                new AbyssalCollapsePacket(x, y, z, radius, durationTicks));
    }

    public record AbyssalCollapsePacket(double x, double y, double z, float radius, int durationTicks) {
        public static void encode(AbyssalCollapsePacket msg, FriendlyByteBuf buf) {
            buf.writeDouble(msg.x());
            buf.writeDouble(msg.y());
            buf.writeDouble(msg.z());
            buf.writeFloat(msg.radius());
            buf.writeVarInt(msg.durationTicks());
        }

        public static AbyssalCollapsePacket decode(FriendlyByteBuf buf) {
            return new AbyssalCollapsePacket(buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readFloat(), buf.readVarInt());
        }

        public static void handle(AbyssalCollapsePacket msg, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.client.fx.AbyssalCollapseFX.spawn(
                            msg.x(), msg.y(), msg.z(), msg.radius(), msg.durationTicks())));
            c.setPacketHandled(true);
        }
    }

    /** 虚空印记层数 / 起爆同步。 */
    public static void sendVoidMark(Entity target, int stacks, boolean burst) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> target),
                new VoidMarkSyncPacket(target.getId(), stacks, burst));
    }

    public record VoidMarkSyncPacket(int entityId, int stacks, boolean burst) {
        public static void encode(VoidMarkSyncPacket p, FriendlyByteBuf b) {
            b.writeVarInt(p.entityId());
            b.writeVarInt(p.stacks());
            b.writeBoolean(p.burst());
        }

        public static VoidMarkSyncPacket decode(FriendlyByteBuf b) {
            return new VoidMarkSyncPacket(b.readVarInt(), b.readVarInt(), b.readBoolean());
        }

        public static void handle(VoidMarkSyncPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                if (p.burst()) {
                    com.goetyarcana.client.fx.VoidMarkFX.burst(p.entityId());
                } else {
                    com.goetyarcana.client.fx.VoidMarkFX.update(p.entityId(), p.stacks());
                }
            }));
            c.setPacketHandled(true);
        }
    }

    /** 硫火暴雨火柱（96 格内广播）。 */
    public static void sendInfernalPillar(ServerLevel level, double x, double y, double z,
                                          int variant, int durationTicks) {
        InfernalPillarPacket packet = new InfernalPillarPacket(x, y, z, variant, durationTicks);
        double range = 96.0D * 96.0D;
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(x, y, z) <= range) {
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
            }
        }
    }

    public record InfernalPillarPacket(double x, double y, double z, int variant, int durationTicks) {
        public static void encode(InfernalPillarPacket p, FriendlyByteBuf b) {
            b.writeDouble(p.x());
            b.writeDouble(p.y());
            b.writeDouble(p.z());
            b.writeVarInt(p.variant());
            b.writeVarInt(p.durationTicks());
        }

        public static InfernalPillarPacket decode(FriendlyByteBuf b) {
            return new InfernalPillarPacket(b.readDouble(), b.readDouble(), b.readDouble(),
                    b.readVarInt(), b.readVarInt());
        }

        public static void handle(InfernalPillarPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.client.fx.InfernalPillarFX.spawn(
                            p.x(), p.y(), p.z(), p.variant(), p.durationTicks())));
            c.setPacketHandled(true);
        }
    }

    /** 虚空苦力怕三兄弟的 3D 爆炸演出（96 格内广播）。 */
    public static void sendVoidCreeperBlast(ServerLevel level, double x, double y, double z, int variant) {
        VoidCreeperBlastPacket packet = new VoidCreeperBlastPacket(x, y, z, variant);
        double range = 96.0D * 96.0D;
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(x, y, z) <= range) {
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
            }
        }
    }

    public record VoidCreeperBlastPacket(double x, double y, double z, int variant) {
        public static void encode(VoidCreeperBlastPacket p, FriendlyByteBuf b) {
            b.writeDouble(p.x());
            b.writeDouble(p.y());
            b.writeDouble(p.z());
            b.writeVarInt(p.variant());
        }

        public static VoidCreeperBlastPacket decode(FriendlyByteBuf b) {
            return new VoidCreeperBlastPacket(b.readDouble(), b.readDouble(), b.readDouble(), b.readVarInt());
        }

        public static void handle(VoidCreeperBlastPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.client.fx.VoidCreeperBlastFX.spawn(
                            p.x(), p.y(), p.z(), p.variant())));
            c.setPacketHandled(true);
        }
    }

    /** 把服务端灵魂能量同步给该玩家（Goety 只在特定时机同步，我们的消耗需要即时显示）。 */
    public static void sendSoulEnergy(ServerPlayer player, int souls) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new SoulEnergySyncPacket(souls));
    }

    public record SoulEnergySyncPacket(int souls) {
        public static void encode(SoulEnergySyncPacket p, FriendlyByteBuf b) {
            b.writeVarInt(p.souls());
        }
        public static SoulEnergySyncPacket decode(FriendlyByteBuf b) {
            return new SoulEnergySyncPacket(b.readVarInt());
        }
        public static void handle(SoulEnergySyncPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.client.SoulEnergyCache.set(p.souls())));
            c.setPacketHandled(true);
        }
    }

    /** 灵魂护盾受击/破盾特效广播。 */
    public static void sendSoulShieldFx(net.minecraft.world.entity.Entity entity, boolean broke) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity),
                new SoulShieldFxPacket(entity.getId(), broke));
    }

    public record SoulShieldFxPacket(int entityId, boolean broke) {
        public static void encode(SoulShieldFxPacket p, FriendlyByteBuf b) {
            b.writeVarInt(p.entityId());
            b.writeBoolean(p.broke());
        }
        public static SoulShieldFxPacket decode(FriendlyByteBuf b) {
            return new SoulShieldFxPacket(b.readVarInt(), b.readBoolean());
        }
        public static void handle(SoulShieldFxPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                var level = net.minecraft.client.Minecraft.getInstance().level;
                if (level == null) return;
                var entity = level.getEntity(p.entityId());
                if (!(entity instanceof net.minecraft.world.entity.LivingEntity living)) return;
                if (p.broke()) {
                    com.goetyarcana.client.renderer.SoulShieldLayer.triggerBreakBurst(
                            level, living, com.goetyarcana.registry.ModParticles.SOUL_SHIELD_SHARD.get());
                } else {
                    com.goetyarcana.client.renderer.SoulShieldLayer.triggerHitFlash(
                            level, living, com.goetyarcana.registry.ModParticles.SOUL_SHIELD_HIT.get());
                }
            }));
            c.setPacketHandled(true);
        }
    }

    /** 客户端请求施放星渊坍缩。 */
    public static void sendAbyssalCollapseCast() {
        CHANNEL.sendToServer(new AbyssalCollapseCastPacket());
    }

    public record AbyssalCollapseCastPacket() {
        public static void encode(AbyssalCollapseCastPacket p, FriendlyByteBuf b) {
        }

        public static AbyssalCollapseCastPacket decode(FriendlyByteBuf b) {
            return new AbyssalCollapseCastPacket();
        }

        public static void handle(AbyssalCollapseCastPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> {
                ServerPlayer sender = c.getSender();
                if (sender != null) {
                    com.goetyarcana.event.AbyssalCollapseHandler.cast(sender);
                }
            });
            c.setPacketHandled(true);
        }
    }

    /** 客户端请求施放群魂汲取。 */
    public static void sendSoulSiphonCast() {
        CHANNEL.sendToServer(new SoulSiphonCastPacket());
    }

    /** 通知附近客户端开始显示法阵。 */
    public static void sendSoulSiphonStart(net.minecraft.world.entity.Entity caster, int duration) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> caster),
                new SoulSiphonStartPacket(caster.getId(), duration));
    }

    public record SoulSiphonCastPacket() {
        public static void encode(SoulSiphonCastPacket p, FriendlyByteBuf b) {}
        public static SoulSiphonCastPacket decode(FriendlyByteBuf b) { return new SoulSiphonCastPacket(); }
        public static void handle(SoulSiphonCastPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> {
                ServerPlayer sender = c.getSender();
                if (sender != null) {
                    com.goetyarcana.event.SoulSiphonHandler.start(sender);
                }
            });
            c.setPacketHandled(true);
        }
    }

    /** 同步群魂汲取冷却到施法者客户端（用于 HUD 图标）。 */
    public static void sendSoulSiphonCooldown(ServerPlayer player, int remaining, int total) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new SoulSiphonCooldownPacket(remaining, total));
    }

    public record SoulSiphonCooldownPacket(int remaining, int total) {
        public static void encode(SoulSiphonCooldownPacket p, FriendlyByteBuf b) {
            b.writeVarInt(p.remaining());
            b.writeVarInt(p.total());
        }
        public static SoulSiphonCooldownPacket decode(FriendlyByteBuf b) {
            return new SoulSiphonCooldownPacket(b.readVarInt(), b.readVarInt());
        }
        public static void handle(SoulSiphonCooldownPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.client.SoulSiphonHud.setCooldown(p.remaining(), p.total())));
            c.setPacketHandled(true);
        }
    }

    public record SoulSiphonStartPacket(int casterId, int duration) {
        public static void encode(SoulSiphonStartPacket p, FriendlyByteBuf b) {
            b.writeVarInt(p.casterId());
            b.writeVarInt(p.duration());
        }
        public static SoulSiphonStartPacket decode(FriendlyByteBuf b) {
            return new SoulSiphonStartPacket(b.readVarInt(), b.readVarInt());
        }
        public static void handle(SoulSiphonStartPacket p, Supplier<NetworkEvent.Context> ctx) {
            NetworkEvent.Context c = ctx.get();
            c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.client.fx.SoulSiphonFX.startCircle(
                            p.casterId(), p.duration(),
                            com.goetyarcana.registry.ModParticles.SOUL_SIPHON_STREAM.get())));
            c.setPacketHandled(true);
        }
    }

    /** 客户端请求：空中二段跳 → 强力起飞。 */
    public static void sendSoulWingsTakeoff() {
        CHANNEL.sendToServer(new SoulWingsTakeoffPacket());
    }

    /** 起飞请求（空包，服务端校验穿齐/灵魂/冷却后执行）。 */
    public record SoulWingsTakeoffPacket() {
        public static void encode(SoulWingsTakeoffPacket packet, FriendlyByteBuf buffer) {
        }

        public static SoulWingsTakeoffPacket decode(FriendlyByteBuf buffer) {
            return new SoulWingsTakeoffPacket();
        }

        public static void handle(SoulWingsTakeoffPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> {
                ServerPlayer sender = context.getSender();
                if (sender != null) {
                    com.goetyarcana.event.SoulWingsEvents.tryTakeoff(sender);
                }
            });
            context.setPacketHandled(true);
        }
    }

    /** 灵魂追击特效：在目标身上播放三合一演出。 */
    public static void sendSoulPursuit(Entity target, Entity attacker) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> target),
                new SoulPursuitPacket(target.getId(), attacker == null ? -1 : attacker.getId()));
    }

    /** 灵魂追击（魂矛 → 魂刃十字 → 魂莲/碎刺）。 */
    public record SoulPursuitPacket(int targetId, int attackerId) {
        public static void encode(SoulPursuitPacket packet, FriendlyByteBuf buffer) {
            buffer.writeVarInt(packet.targetId());
            buffer.writeVarInt(packet.attackerId());
        }

        public static SoulPursuitPacket decode(FriendlyByteBuf buffer) {
            return new SoulPursuitPacket(buffer.readVarInt(), buffer.readVarInt());
        }

        public static void handle(SoulPursuitPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                var level = net.minecraft.client.Minecraft.getInstance().level;
                if (level == null) {
                    return;
                }
                var target = level.getEntity(packet.targetId());
                var attacker = packet.attackerId() >= 0 ? level.getEntity(packet.attackerId()) : null;
                com.goetyarcana.client.fx.SoulPursuitFX.trigger(target, attacker,
                        com.goetyarcana.registry.ModParticles.SOUL_PURSUIT_CROSS.get(),
                        com.goetyarcana.registry.ModParticles.SOUL_PURSUIT_SPEAR.get(),
                        com.goetyarcana.registry.ModParticles.SOUL_PURSUIT_LOTUS.get(),
                        com.goetyarcana.registry.ModParticles.SOUL_PURSUIT_SHARD.get());
            }));
            context.setPacketHandled(true);
        }
    }

    /** 通知追踪该生物的客户端，在它身上播放涅槃世界特效（不贴镜头）。 */
    public static void sendPhoenixRebirthWorld(Entity target) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> target),
                new PhoenixRebirthWorldPacket(target.getId()));
    }

    /** 凤凰涅槃世界特效（在复活生物身上播，替代原先晃眼的 HUD 演出）。 */
    public record PhoenixRebirthWorldPacket(int entityId) {
        public static void encode(PhoenixRebirthWorldPacket packet, FriendlyByteBuf buffer) {
            buffer.writeVarInt(packet.entityId());
        }

        public static PhoenixRebirthWorldPacket decode(FriendlyByteBuf buffer) {
            return new PhoenixRebirthWorldPacket(buffer.readVarInt());
        }

        public static void handle(PhoenixRebirthWorldPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.client.fx.PhoenixRebirthWorldFX.spawnOnEntity(
                            packet.entityId(),
                            com.goetyarcana.registry.ModParticles.PHOENIX_FEATHER.get(),
                            com.goetyarcana.registry.ModParticles.PHOENIX_SPARK.get())));
            context.setPacketHandled(true);
        }
    }

    /** 把「某只生物中了砰砰诅咒」告诉附近客户端（BOSS 上效果会被即时清掉，只能这样同步）。 */
    public static void sendSoulHearts(net.minecraft.server.level.ServerLevel level,
                                      net.minecraft.world.entity.player.Player player, int hearts) {
        boolean hardened = com.goetyarcana.combat.SoulArmor.hardened(player);
        float perHeart = com.goetyarcana.combat.SoulArmor.shieldPerHeart(player);
        CHANNEL.send(net.minecraftforge.network.PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new SoulHeartsPacket(player.getId(), hearts, hardened, perHeart));
    }

    public static void sendVoidCurse(ServerLevel level, Entity target, int durationTicks) {
        VoidCursePacket packet = new VoidCursePacket(target.getId(), durationTicks);
        double range = 96.0D * 96.0D;
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(target) <= range) {
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
            }
        }
    }

    public static void sendScytheSwing(float clientCharge) {
        CHANNEL.sendToServer(new ScytheSwingPacket(clientCharge));
    }

    /**
     * 把「某只怪物被处决致死」告诉看得见它的玩家。
     *
     * <p>只发给 96 格内的玩家，避免全服广播；客户端收到后会给这只怪物套上
     * 20 tick 的虚空湮灭动画（{@link ExecutionDeathAnimation}）。</p>
     */
    public static void sendExecutionDeath(ServerLevel level, Entity target) {
        ExecutionDeathPacket packet = new ExecutionDeathPacket(target.getId());
        double range = 96.0D * 96.0D;
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(target) <= range) {
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
            }
        }
    }

    public record ScytheSwingPacket(float clientCharge) {

        public static void encode(ScytheSwingPacket packet, FriendlyByteBuf buffer) {
            buffer.writeFloat(packet.clientCharge());
        }

        public static ScytheSwingPacket decode(FriendlyByteBuf buffer) {
            return new ScytheSwingPacket(buffer.readFloat());
        }

        public static void handle(ScytheSwingPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> {
                ServerPlayer sender = context.getSender();
                if (sender != null) {
                    ScytheCombat.trySweepFromPacket(sender, packet.clientCharge());
                }
            });
            context.setPacketHandled(true);
        }
    }

    /** 处决死亡动画通知；客户端在 {@link ExecutionDeathAnimation} 里消费。 */
    public record ExecutionDeathPacket(int entityId) {

        public static void encode(ExecutionDeathPacket packet, FriendlyByteBuf buffer) {
            buffer.writeVarInt(packet.entityId());
        }

        public static ExecutionDeathPacket decode(FriendlyByteBuf buffer) {
            return new ExecutionDeathPacket(buffer.readVarInt());
        }

        public static void handle(ExecutionDeathPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> ExecutionDeathAnimation.onPacket(packet.entityId())));
            context.setPacketHandled(true);
        }
    }

    /** 砰砰诅咒的客户端标记。 */
    public record VoidCursePacket(int entityId, int durationTicks) {

        public static void encode(VoidCursePacket packet, FriendlyByteBuf buffer) {
            buffer.writeVarInt(packet.entityId());
            buffer.writeVarInt(packet.durationTicks());
        }

        public static VoidCursePacket decode(FriendlyByteBuf buffer) {
            return new VoidCursePacket(buffer.readVarInt(), buffer.readVarInt());
        }

        public static void handle(VoidCursePacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.goetyarcana.client.VoidCurseCache.accept(
                            packet.entityId(), packet.durationTicks())));
            context.setPacketHandled(true);
        }
    }

    private ModNetwork() {
    }
}
