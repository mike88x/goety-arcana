package com.goetyarcana.entity;

import com.goetyarcana.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// Local template coordinates: keystone (12,4,16), doors (5/19,3,16), interior 13 x 13.
record SanctumRoom(BlockPos key, boolean doorsAlongX) {
    static SanctumRoom find(ServerLevel level, SanctumGuardianEntity guardian) {
        BlockPos feet = guardian.blockPosition();
        // Four rotations of the original statue offsets. No search through unloaded chunks.
        for (Direction forward : Direction.Plane.HORIZONTAL) {
            Direction side = forward.getClockWise();
            BlockPos key = guardian instanceof SoulBulwarkEntity
                    ? feet.above().relative(forward, 5)
                    : feet.above().relative(forward, -3).relative(side, 3);
            if (!level.hasChunkAt(key)) continue;
            // The matching pair of lintel lights also identifies a chamber with a mined keystone.
            BlockPos a = key.above(2).relative(side, 7);
            BlockPos b = key.above(2).relative(side, -7);
            if (level.getBlockState(key).is(ModBlocks.SOUL_RIFT_KEYSTONE.get())
                    || (level.hasChunkAt(a) && level.hasChunkAt(b)
                    && level.getBlockState(a).is(Blocks.SOUL_LANTERN)
                    && level.getBlockState(b).is(Blocks.SOUL_LANTERN)))
                return new SanctumRoom(key, side.getAxis() == Direction.Axis.X);
        }
        // Dev pairs may stand anywhere inside the chamber.
        for (BlockPos p : BlockPos.betweenClosed(feet.offset(-6, 0, -6), feet.offset(6, 2, 6))) {
            if (!level.hasChunkAt(p) || !level.getBlockState(p).is(ModBlocks.SOUL_RIFT_KEYSTONE.get())) continue;
            if (!level.hasChunksAt(p.offset(-7, 0, -7), p.offset(7, 0, 7))) continue;
            boolean x = level.getBlockState(p.east(7)).isAir() && level.getBlockState(p.west(7)).isAir();
            boolean z = level.getBlockState(p.north(7)).isAir() && level.getBlockState(p.south(7)).isAir();
            if (x != z) return new SanctumRoom(p.immutable(), x);
        }
        return null;
    }

    boolean inside(Player player) {
        AABB box = player.getBoundingBox();
        return box.minX >= key.getX() - 6 && box.maxX <= key.getX() + 7
                && box.minZ >= key.getZ() - 6 && box.maxZ <= key.getZ() + 7
                && box.minY >= key.getY() - 1 && box.minY < key.getY() + 10;
    }

    // Use the entire guardian hitbox, not its origin or the player's doorway tolerance.
    boolean fits(AABB box) {
        return box.minX >= key.getX() - 6 && box.maxX <= key.getX() + 7
                && box.minZ >= key.getZ() - 6 && box.maxZ <= key.getZ() + 7
                && box.minY >= key.getY() - 1 && box.maxY <= key.getY() + 10;
    }

    Vec3 limitMovement(AABB box, Vec3 delta) {
        if (!fits(box)) return delta; // A displaced guardian needs a safe return, not a push through walls.
        double x = Mth.clamp(delta.x, key.getX() - 6 - box.minX, key.getX() + 7 - box.maxX);
        double z = Mth.clamp(delta.z, key.getZ() - 6 - box.minZ, key.getZ() + 7 - box.maxZ);
        return x == delta.x && z == delta.z ? delta : new Vec3(x, delta.y, z);
    }

    void returnToFloor(ServerLevel server, SanctumGuardianEntity guardian) {
        Vec3 best = null;
        double nearest = Double.MAX_VALUE;
        for (BlockPos feet : BlockPos.betweenClosed(key.offset(-6, -1, -6), key.offset(6, -1, 6))) {
            Vec3 spot = Vec3.atBottomCenterOf(feet);
            double distance = guardian.distanceToSqr(spot);
            if (distance >= nearest || !server.hasChunkAt(feet)) continue;
            AABB box = guardian.getBoundingBox().move(spot.subtract(guardian.position()));
            if (!fits(box) || !server.getBlockState(feet.below()).isFaceSturdy(server, feet.below(), Direction.UP)
                    || !server.noCollision(guardian, box) || server.containsAnyLiquid(box)
                    || !server.getEntitiesOfClass(LivingEntity.class, box, e -> e != guardian && e.isAlive()).isEmpty())
                continue;
            nearest = distance;
            best = spot;
        }
        if (best == null) return;
        guardian.getNavigation().stop();
        guardian.setDeltaMovement(Vec3.ZERO);
        guardian.fallDistance = 0;
        guardian.teleportTo(best.x, best.y, best.z);
    }

    // Leave the half-block recess between the inner wall and each seal usable after entry.
    boolean inBattle(Player player) {
        return Math.abs(player.getX() - key.getX() - 0.5) < 7
                && Math.abs(player.getZ() - key.getZ() - 0.5) < 7
                && player.getY() >= key.getY() - 1 && player.getY() < key.getY() + 10;
    }

    boolean occupied(ServerLevel server, boolean entering) {
        for (var player : server.players())
            if (player.isAlive() && !SanctumGuardianEntity.isProtectedPlayer(player)
                    && (entering ? inside(player) : inBattle(player))) return true;
        return false;
    }

    void seal(ServerLevel server, boolean enraged) {
        Vec3 center = Vec3.atBottomCenterOf(key.below());
        Vec3 offset = doorsAlongX ? new Vec3(7, 0, 0) : new Vec3(0, 0, 7);
        SanctumGateEntity.hold(server, center.add(offset), doorsAlongX, enraged);
        SanctumGateEntity.hold(server, center.subtract(offset), doorsAlongX, enraged);
    }
}
