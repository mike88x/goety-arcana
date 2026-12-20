package com.goetyarcana.event;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.block.SoulRiftKeystoneBlock;
import com.goetyarcana.network.DreamAbyssFxPacket;
import com.goetyarcana.registry.ModBlocks;
import com.goetyarcana.registry.ModDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID)
public final class DreamAbyssTravel {
    private static final ResourceLocation PLATFORM = new ResourceLocation(GoetyArcanaMod.MOD_ID, "dream_return_platform");
    private static final String MESSAGE = "message.goetyarcana.soul_rift_keystone.";
    private record Transit(BlockPos source, boolean entering, long due) {}
    private static final Map<UUID, Transit> PENDING = new HashMap<>();
    private static final Map<BlockPos, Long> OPENING = new HashMap<>();

    private DreamAbyssTravel() {}

    public static void activate(ServerLevel level, BlockPos core) {
        OPENING.put(core.immutable(), level.getGameTime() + 90);
        var fx = new DreamAbyssFxPacket(0, core, false);
        for (var player : level.players())
            if (player.distanceToSqr(Vec3.atCenterOf(core)) <= 24 * 24) fx.send(player);
    }

    public static void request(ServerPlayer player, BlockPos core) {
        boolean entering = player.level().dimension() == Level.OVERWORLD;
        if (PENDING.containsKey(player.getUUID()) || (entering && OPENING.containsKey(core))) return;
        new DreamAbyssFxPacket(1, core, entering).send(player);
        PENDING.put(player.getUUID(), new Transit(core.immutable(), entering,
                player.serverLevel().getServer().overworld().getGameTime() + 12));
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || (PENDING.isEmpty() && OPENING.isEmpty())) return;
        var server = event.getServer();
        long now = server.overworld().getGameTime();
        OPENING.values().removeIf(end -> end <= now);
        var it = PENDING.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            Transit transit = entry.getValue();
            if (now < transit.due()) continue;
            var player = server.getPlayerList().getPlayer(entry.getKey());
            it.remove();
            if (player == null || !player.isAlive() || player.level().dimension() !=
                    (transit.entering() ? Level.OVERWORLD : ModDimensions.DREAM_ABYSS)
                    || player.distanceToSqr(Vec3.atCenterOf(transit.source())) > 100
                    || !lit(player.serverLevel(), transit.source())) continue;
            if (!travel(player, transit.entering(), transit.source())) unavailable(player);
        }
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent event) {
        PENDING.clear();
        OPENING.clear();
    }

    public static void unavailable(ServerPlayer player) {
        player.displayClientMessage(Component.translatable(MESSAGE + "unavailable"), true);
    }

    public static boolean devEnter(ServerPlayer player) {
        PENDING.remove(player.getUUID());
        new DreamAbyssFxPacket(1, player.blockPosition(), true).send(player);
        return travel(player, true, player.level().dimension() == Level.OVERWORLD ? player.blockPosition() : null);
    }

    private static boolean lit(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.is(ModBlocks.SOUL_RIFT_KEYSTONE.get()) && state.getValue(SoulRiftKeystoneBlock.LIT);
    }

    private static boolean travel(ServerPlayer player, boolean entering, BlockPos source) {
        var server = player.serverLevel().getServer();
        var dest = entering ? server.getLevel(ModDimensions.DREAM_ABYSS) : server.overworld();
        if (dest == null) return false;
        var data = DreamAbyssSavedData.get(dest);
        Vec3 landing;
        if (entering) {
            BlockPos core = platform(dest, data);
            if (core == null) return false;
            landing = safeNear(dest, player, core.north(2), 3);
        } else {
            BlockPos origin = data.origin(player.getUUID());
            landing = origin == null ? null : safeNear(dest, player, origin, 4);
            if (landing == null && player.getRespawnDimension() == Level.OVERWORLD && player.getRespawnPosition() != null)
                landing = safeNear(dest, player, player.getRespawnPosition(), 4);
            if (landing == null) landing = safeNear(dest, player, dest.getSharedSpawnPos(), 8);
        }
        if (landing == null) return false;
        player.stopRiding();
        if (player.isFallFlying()) player.stopFallFlying();
        player.teleportTo(dest, landing.x, landing.y, landing.z, entering ? 0 : player.getYRot(), 0);
        if (player.serverLevel() != dest) return false;
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        if (entering && source != null) data.setOrigin(player.getUUID(), source);
        player.displayClientMessage(Component.translatable(MESSAGE + (entering ? "enter_dream" : "return_overworld")), true);
        return true;
    }

    private static BlockPos platform(ServerLevel level, DreamAbyssSavedData data) {
        if (data.platform() != null) return lit(level, data.platform()) ? data.platform() : null;
        var template = level.getStructureManager().get(PLATFORM).orElse(null);
        if (template == null) return null;
        // Ignore the floating islands above the lower terrain. The deck is template layer 2.
        int y = Math.min(107, 1 + level.getChunk(0, 0).getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0));
        while (y > 63) {
            BlockPos below = new BlockPos(0, y - 1, 0);
            if (level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) break;
            y--;
        }
        BlockPos start = new BlockPos(-4, Math.max(63, y) - 2, -4);
        BlockPos core = start.offset(4, 3, 4);
        if (!level.getWorldBorder().isWithinBounds(start) || !level.getWorldBorder().isWithinBounds(start.offset(8, 0, 8)))
            return null;
        if (!lit(level, core)) {
            for (BlockPos p : BlockPos.betweenClosed(start, start.offset(8, 8, 8))) {
                if (level.getBlockEntity(p) != null || level.getBlockState(p).getDestroySpeed(level, p) < 0) return null;
            }
            var settings = new StructurePlaceSettings().setKeepLiquids(false);
            if (!template.placeInWorld(level, start, start, settings, level.random, Block.UPDATE_CLIENTS)
                    || !lit(level, core)) return null;
        }
        data.setPlatform(core);
        return core;
    }

    private static Vec3 safeNear(ServerLevel level, ServerPlayer player, BlockPos center, int radius) {
        int[] heights = {0, -1, 1, -2, 2, 3};
        for (BlockPos feet : BlockPos.spiralAround(center, radius, Direction.EAST, Direction.SOUTH)) {
            for (int dy : heights) {
                BlockPos pos = feet.above(dy);
                if (!level.getWorldBorder().isWithinBounds(pos) || level.isOutsideBuildHeight(pos.above())) continue;
                BlockPos floor = pos.below();
                var state = level.getBlockState(floor);
                if (!state.isFaceSturdy(level, floor, Direction.UP) || state.is(Blocks.MAGMA_BLOCK)
                        || state.is(Blocks.CACTUS) || state.is(ModBlocks.SOUL_RIFT_KEYSTONE.get())) continue;
                Vec3 point = Vec3.atBottomCenterOf(pos).add(0, 0.05, 0);
                AABB box = player.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(point);
                if (level.noCollision(player, box) && !level.containsAnyLiquid(box)
                        && level.getBlockStates(box).noneMatch(s -> s.is(Blocks.POWDER_SNOW) || s.is(Blocks.FIRE)
                        || s.is(Blocks.SOUL_FIRE) || s.is(Blocks.WITHER_ROSE))) return point;
            }
        }
        return null;
    }

    // Phase 3 calls this from the temple tick with the actual boundary. Free exploration stays unrestricted.
    public static void enforceTempleBoundary(ServerPlayer player, AABB temple) {
        if (player.level().dimension() != ModDimensions.DREAM_ABYSS || player.isCreative() || player.isSpectator()
                || !temple.contains(player.position()) || (!player.isFallFlying() && !player.getAbilities().flying)) return;
        if (player.isFallFlying()) player.stopFallFlying();
        if (player.getAbilities().flying) {
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
        }
        new DreamAbyssFxPacket(2, new BlockPos(40, 0, 0), false).send(player);
    }
}
