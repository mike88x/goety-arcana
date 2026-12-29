package com.goetyarcana.arena;

import com.goetyarcana.network.DreamArenaStatePacket;
import com.goetyarcana.registry.ModDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public final class DreamArenaManager {
    public static final int TRANSITION_TICKS = 20;
    public static final String TEMPORARY = "goetyarcana.arena_temporary";
    private static final String PROTECTED_UNTIL = "goetyarcana.arena_protected_until";
    private static final TicketType<ChunkPos> WARM = TicketType.create("goetyarcana:arena",
            Comparator.comparingLong(ChunkPos::toLong), 200);

    private DreamArenaManager() {}

    public static ServerLevel arena(ServerPlayer player) {
        return player.serverLevel().getServer().getLevel(ModDimensions.DREAM_ARENA);
    }

    private static boolean valid(ServerLevel level, int index, DreamArenaStageDef stage) {
        if (level == null || level.dimension() != ModDimensions.DREAM_ARENA || stage == null
                || index < 0 || (long) index * DreamArenaStageRegistry.SLOT_STRIDE >= 30_000_000L) return false;
        BlockPos origin = stage.origin(index);
        return level.getWorldBorder().isWithinBounds(origin)
                && level.getWorldBorder().isWithinBounds(origin.offset(stage.sizeX()-1, 0, stage.sizeZ()-1));
    }

    private static void loadChunks(ServerLevel level, BlockPos min, BlockPos max, boolean warm) {
        for (int x = min.getX() >> 4; x <= max.getX() >> 4; x++) {
            for (int z = min.getZ() >> 4; z <= max.getZ() >> 4; z++) {
                ChunkPos pos = new ChunkPos(x, z);
                if (warm) level.getChunkSource().addRegionTicket(WARM, pos, 0, pos);
                level.getChunk(x, z);
            }
        }
    }

    public static boolean prewarmStage(ServerLevel arena, int index, String id) {
        return prepare(arena, index, DreamArenaStageRegistry.get(id), false, true);
    }

    public static boolean resetStage(ServerLevel arena, int index, String id) {
        return prepare(arena, index, DreamArenaStageRegistry.get(id), true, false);
    }

    private static boolean prepare(ServerLevel arena, int index, DreamArenaStageDef stage, boolean reset, boolean warm) {
        if (!valid(arena, index, stage)) return false;
        var data = DreamArenaSession.get(arena);
        var slot = data.instances.computeIfAbsent(index, i -> new DreamArenaSession.Instance());
        BlockPos origin = stage.origin(index);
        BlockPos end = origin.offset(stage.sizeX()-1, stage.sizeY()-1, stage.sizeZ()-1);
        if (!reset && slot.placedStages.contains(stage.id())) {
            if (warm) loadChunks(arena, origin, end, true);
            return true;
        }
        var template = arena.getStructureManager().get(stage.templateId()).orElse(null);
        if (template == null || template.getSize().getX() != stage.sizeX()
                || template.getSize().getY() != stage.sizeY() || template.getSize().getZ() != stage.sizeZ()) return false;
        loadChunks(arena, origin, end, warm);
        if (reset) {
            double radius = stage.safeRadius() + 24;
            Vec3 center = stage.spawn(index);
            AABB area = new AABB(center, center).inflate(radius);
            loadChunks(arena, BlockPos.containing(area.minX, area.minY, area.minZ),
                    BlockPos.containing(area.maxX, area.maxY, area.maxZ), false);
            for (Entity e : arena.getEntities((Entity) null, area, e -> !(e instanceof net.minecraft.world.entity.player.Player)
                    && !slot.bosses.contains(e.getUUID()) && e.distanceToSqr(center) <= radius * radius
                    && (e instanceof ItemEntity || e instanceof Projectile || temporary(e)))) e.discard();
            slot.placedStages.remove(stage.id());
            data.setDirty();
            // Sparse templates omit air. Remove foreign blocks before rebuilding the footprint.
            for (BlockPos pos : BlockPos.betweenClosed(origin, end)) {
                if (!arena.isEmptyBlock(pos)) arena.setBlock(pos, Blocks.AIR.defaultBlockState(),
                        Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        if (!template.placeInWorld(arena, origin, origin, new StructurePlaceSettings().setIgnoreEntities(true),
                arena.random, Block.UPDATE_CLIENTS)) return false;
        slot.placedStages.add(stage.id());
        data.setDirty();
        return true;
    }

    private static boolean temporary(Entity entity) {
        return entity.getPersistentData().getBoolean(TEMPORARY)
                || entity.getPersistentData().getBoolean("goetyarcana.rime_summon")
                || entity.getTags().stream().anyMatch(tag -> tag.equals(TEMPORARY)
                || tag.startsWith("goetyarcana_warden_minion:"));
    }

    public static boolean enterArena(ServerPlayer player, String id, int index) {
        ServerLevel arena = arena(player);
        var stage = DreamArenaStageRegistry.get(id);
        if (!valid(arena, index, stage)) return false;
        var data = DreamArenaSession.get(arena);
        var slot = data.instance(index);
        // One stage per instance. A late join must never strand the rest of the party.
        if (slot != null && !slot.activeStageId.equals(id) && (slot.fighting()
                || data.players.entrySet().stream().anyMatch(member -> member.getValue() == index
                && !member.getKey().equals(player.getUUID())))) return false;
        if (!prepare(arena, index, stage, false, false)) return false;
        slot = data.instance(index);
        Vec3 dest = safe(arena, player, stage.spawn(index));
        if (dest == null) return false;
        var point = player.level() == arena ? null : DreamArenaSession.ReturnPoint.of(player);
        if (!move(player, arena, dest, player.getYRot(), player.getXRot())) return false;
        if (point != null) data.returns.put(player.getUUID(), point);
        data.players.put(player.getUUID(), index);
        if (!slot.activeStageId.equals(id)) slot.transitionUntil = 0;
        slot.activeStageId = id;
        data.setDirty();
        sync(player, slot);
        player.displayClientMessage(Component.translatable("message.goetyarcana.arena.enter", stageName(id)), true);
        if (!slot.fighting()) player.sendSystemMessage(Component.translatable(
                slot.canResume() ? "omniforge.goetyarcana.resume" : "omniforge.goetyarcana.ready",
                slot.checkpointPhase(), slot.checkpointUsesLeft()));
        return true;
    }

    public static Component stageName(String id) {
        return Component.translatableWithFallback("omniforge.goetyarcana.stage." + id, id);
    }

    static float facingYaw(Vec3 from, Vec3 target, float previous) {
        double dx = target.x - from.x, dz = target.z - from.z;
        if (dx * dx + dz * dz < 1.0E-6) return previous;
        // Minecraft yaw zero faces +Z, positive angles turn toward -X.
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    public static List<Entity> participants(ServerLevel arena, int index) {
        var data = DreamArenaSession.get(arena);
        var result = new ArrayList<Entity>();
        for (ServerPlayer p : arena.players()) if (p.isAlive() && data.instanceOf(p.getUUID()) == index) result.add(p);
        var slot = data.instance(index);
        if (slot != null) for (UUID id : slot.bosses) {
            Entity boss = arena.getEntity(id);
            if (boss != null && boss.isAlive()) result.add(boss);
        }
        return result;
    }

    public static boolean switchStage(ServerLevel arena, int index, String id, Collection<? extends Entity> participants) {
        return switchStage(arena, index, id, participants, TRANSITION_TICKS);
    }

    public static boolean switchStage(ServerLevel arena, int index, String id,
                                      Collection<? extends Entity> participants, int ticks) {
        var stage = DreamArenaStageRegistry.get(id);
        if (!valid(arena, index, stage)) return false;
        var data = DreamArenaSession.get(arena);
        var slot = data.instance(index);
        if (slot == null || slot.stage() == null || participants.isEmpty()
                || !prepare(arena, index, stage, false, false)) return false;
        Vec3 from = slot.stage().spawn(index);
        Map<Entity, Vec3> moves = new LinkedHashMap<>();
        for (Entity e : participants) {
            if (e.level() != arena || !e.isAlive()) continue;
            if (e instanceof ServerPlayer && data.instanceOf(e.getUUID()) != index) return false;
            Vec3 dest = safe(arena, e, stage.destination(index, e.position().subtract(from)));
            if (dest == null) dest = safe(arena, e, stage.spawn(index));
            if (dest == null) return false;
            moves.put(e, dest);
        }
        if (moves.isEmpty() || !moves.keySet().containsAll(participants(arena, index))) return false;
        boolean changedStage = !slot.stage().id().equals(id);
        slot.activeStageId = id;
        slot.transitionUntil = arena.getGameTime() + Math.max(0, ticks);
        data.setDirty();
        // Read the planned landing, independent of whether the player or boss teleports first.
        Vec3 bossLanding = moves.entrySet().stream()
                .filter(entry -> entry.getKey() instanceof com.goetyarcana.entity.OmniforgeRevenantEntity)
                .map(Map.Entry::getValue).findFirst().orElse(null);
        moves.forEach((entity, dest) -> {
            entity.getPersistentData().putLong(PROTECTED_UNTIL,
                    Math.max(entity.getPersistentData().getLong(PROTECTED_UNTIL), slot.transitionUntil));
            float yaw = entity instanceof ServerPlayer && bossLanding != null
                    ? facingYaw(dest, bossLanding, entity.getYRot()) : entity.getYRot();
            move(entity, arena, dest, yaw, entity.getXRot());
        });
        // Refresh tracking only after every player has migrated, regardless of participant order.
        for (Entity entity : moves.keySet()) {
            if (entity instanceof com.goetyarcana.entity.OmniforgeRevenantEntity boss) boss.onArenaSwitch(changedStage);
            if (entity instanceof ServerPlayer player) {
                sync(player, slot);
                if (!slot.fighting()) {
                    player.displayClientMessage(Component.translatable("message.goetyarcana.arena.switch", stageName(id)), true);
                }
            }
        }
        return true;
    }

    public static void revived(ServerPlayer player) {
        if (player.level().dimension() != ModDimensions.DREAM_ARENA) return;
        var data = DreamArenaSession.get(player.serverLevel());
        int index = data.instanceOf(player.getUUID());
        var slot = data.instance(index);
        if (slot == null || slot.stage() == null) return;
        var stage = slot.stage();
        player.getPersistentData().putLong(PROTECTED_UNTIL, player.level().getGameTime() + 40);
        if (player.getY() < 48 || player.position().subtract(stage.spawn(index)).horizontalDistance() > stage.safeRadius()) {
            Vec3 dest = safe(player.serverLevel(), player, stage.spawn(index));
            if (dest == null) dest = stage.spawn(index);
            move(player, player.serverLevel(), dest, player.getYRot(), player.getXRot());
        }
    }

    public static boolean protectedNow(Entity entity) {
        return entity.level().dimension() == ModDimensions.DREAM_ARENA
                && entity.getPersistentData().getLong(PROTECTED_UNTIL) > entity.level().getGameTime();
    }

    public static void sync(ServerPlayer player, DreamArenaSession.Instance slot) {
        var stage = slot.stage();
        String theme = stage.skyThemeId();
        for (UUID id : slot.bosses) {
            if (player.serverLevel().getEntity(id) instanceof com.goetyarcana.entity.OmniforgeRevenantEntity boss)
                theme = boss.skyTheme(theme);
        }
        new DreamArenaStatePacket(stage.id(), theme, slot.transitionTicks(player.level().getGameTime())).send(player);
    }

    private static Vec3 safe(ServerLevel level, Entity entity, Vec3 dest) {
        for (int dy = 0; dy <= 8; dy++) {
            Vec3 pos = dest.add(0, dy, 0);
            AABB box = entity.getBoundingBox().move(pos.subtract(entity.position()));
            if (box.minY >= level.getMinBuildHeight() && box.maxY <= level.getMaxBuildHeight()
                    && level.getWorldBorder().isWithinBounds(box) && level.noCollision(entity, box)) return pos;
        }
        return null;
    }

    private static boolean move(Entity entity, ServerLevel level, Vec3 pos, float yaw, float pitch) {
        entity.stopRiding();
        if (entity instanceof ServerPlayer player) {
            boolean local = player.level() == level;
            player.teleportTo(level, pos.x, pos.y, pos.z, yaw, pitch);
            if (player.level() != level) return false;
            if (local) level.getChunkSource().move(player);
        } else {
            if (entity instanceof net.minecraft.world.entity.Mob mob) mob.getNavigation().stop();
            entity.teleportTo(pos.x, pos.y, pos.z);
        }
        entity.fallDistance = 0;
        entity.setDeltaMovement(Vec3.ZERO);
        entity.hurtMarked = true;
        if (entity instanceof ServerPlayer player) player.connection.send(new ClientboundSetEntityMotionPacket(player));
        return true;
    }

    public static void rescue(ServerPlayer player, DreamArenaStageDef stage, int index, boolean penalty) {
        Vec3 dest = safe(player.serverLevel(), player, stage.spawn(index));
        if (dest == null) {
            leaveArena(player);
            return;
        }
        move(player, player.serverLevel(), dest, player.getYRot(), player.getXRot());
        if (penalty) {
            if (!protectedNow(player) && player.getHealth() > 1) player.setHealth(Math.max(1, player.getHealth() - 4));
            player.displayClientMessage(Component.translatable("message.goetyarcana.arena.void_rescue"), true);
        }
    }

    public static boolean leaveArena(ServerPlayer player) {
        ServerLevel arena = arena(player);
        if (arena == null) return false;
        var data = DreamArenaSession.get(arena);
        UUID id = player.getUUID();
        if (player.level() != arena && data.instanceOf(id) < 0) return false;
        var point = data.returns.get(id);
        var server = arena.getServer();
        ServerLevel level = point == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, point.dimension()));
        Vec3 dest = level == null || level == arena ? null : safe(level, player, point.position());
        if (dest == null) {
            level = server.overworld();
            BlockPos spawn = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, level.getSharedSpawnPos());
            dest = safe(level, player, Vec3.atBottomCenterOf(spawn));
        }
        boolean fromArena = player.level() == arena;
        if (dest == null || !move(player, level, dest, point == null ? 0 : point.yaw(), point == null ? 0 : point.pitch()))
            return false;
        // Normal exits also fire PlayerChangedDimensionEvent. Respawns can start outside the arena.
        if (!fromArena || data.instanceOf(id) >= 0) clearPlayer(player, arena);
        player.displayClientMessage(Component.translatable("message.goetyarcana.arena.leave"), true);
        return true;
    }

    public static void clearPlayer(ServerPlayer player, ServerLevel arena) {
        DreamArenaSession.get(arena).forget(player.getUUID());
        player.getPersistentData().remove(PROTECTED_UNTIL);
        DreamArenaStatePacket.EMPTY.send(player);
    }
}
