package com.goetyarcana.event;

import com.goetyarcana.block.SanctumBarrierBlock;
import com.goetyarcana.block.SanctumSealNodeBlock;
import com.goetyarcana.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/** Coordinates relative to the rigid grand_sanctum_nave jigsaw origin, before rotation. */
record DreamSanctumLayout(BlockPos origin, Rotation rotation) {
    private static final BlockPos[][] NODES = {
            {},
            {new BlockPos(4, 1, 47), new BlockPos(20, 1, 47)},
            {new BlockPos(-13, 12, 2), new BlockPos(46, 12, 12)},
            {new BlockPos(-10, 18, -14), new BlockPos(34, 18, -14)}
    };
    private static final BlockPos[][] LEGACY_NODES = {
            {},
            {new BlockPos(4, 8, 42), new BlockPos(20, 8, 42)},
            {new BlockPos(-13, 14, 21), new BlockPos(46, 14, 12)},
            {new BlockPos(5, 18, -13), new BlockPos(19, 18, -13)}
    };

    long key() { return origin.asLong(); }

    // Fixed start heights are 57 in V2 and 64 in V3, with a one-block jigsaw ground offset.
    private boolean legacy() { return origin.getY() < 60; }

    BlockPos at(int x, int y, int z) {
        return origin.offset(new BlockPos(x, y, z).rotate(rotation));
    }

    BlockPos node(int tier, int index) {
        return origin.offset((legacy() ? LEGACY_NODES : NODES)[tier][index].rotate(rotation));
    }

    BlockPos entrance() { return legacy() ? at(12, 7, 48) : at(12, 0, 53); }

    AABB boundary() {
        BlockPos a = at(-25, legacy() ? -2 : -5, -52);
        BlockPos b = at(49, Math.max(61, 160 - origin.getY()), legacy() ? 57 : 60);
        return new AABB(a, b).expandTowards(1, 1, 1);
    }

    int tierAt(BlockPos pos) {
        BlockPos local = pos.subtract(origin).rotate(switch (rotation) {
            case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
            case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
            default -> rotation;
        });
        int x = local.getX(), z = local.getZ();
        if (z < -25 && x >= -1 && x <= 25) return 4;
        if (z >= -25 && z < 0 && x >= (legacy() ? 3 : 6) && x <= (legacy() ? 21 : 18)) return 3;
        if (!legacy() && z >= -23 && z <= -5 && x >= -13 && x <= 37) return 3;
        if (z >= 0 && z <= 24) return 2;
        if (z >= 25 && z < (legacy() ? 37 : 42) && x >= 0 && x <= 24) return 2;
        if (!legacy() && z >= 25 && z <= 43 && ((x >= -23 && x <= -3) || (x >= 27 && x <= 47))) return 2;
        return 1;
    }

    boolean hasPair(ServerLevel level, int tier) {
        for (int i = 0; i < 2; i++) {
            var state = level.getBlockState(node(tier, i));
            if (!state.is(ModBlocks.SANCTUM_SEAL_NODE.get()) || state.getValue(SanctumSealNodeBlock.TIER) != tier)
                return false;
        }
        return true;
    }

    List<BlockPos> barriers(ServerLevel level, int tier) {
        int width = tier == 1 ? 4 : 2;
        int bottom = tier == 1 ? (legacy() ? 7 : 0) : tier == 2 ? (legacy() ? 13 : 11) : 21;
        int z = tier == 1 ? (legacy() ? 37 : 42) : tier == 2 ? 0 : -25;
        List<BlockPos> result = new ArrayList<>();
        for (int x = 12 - width; x <= 12 + width; x++) {
            for (int y = bottom; y < bottom + 7; y++) {
                BlockPos pos = at(x, y, z);
                var state = level.getBlockState(pos);
                if (state.is(ModBlocks.SANCTUM_BARRIER.get()) && state.getValue(SanctumBarrierBlock.TIER) == tier)
                    result.add(pos);
            }
        }
        return result;
    }

    // /place structure writes blocks without registering a StructureStart.
    static DreamSanctumLayout fromGate(ServerLevel level, BlockPos pos) {
        var current = fromGate(level, pos, NODES[1]);
        return current != null ? current : fromGate(level, pos, LEGACY_NODES[1]);
    }

    private static DreamSanctumLayout fromGate(ServerLevel level, BlockPos pos, BlockPos[] offsets) {
        for (Rotation rot : Rotation.values()) {
            for (BlockPos offset : offsets) {
                var layout = new DreamSanctumLayout(pos.subtract(offset.rotate(rot)), rot);
                BlockPos barrier = layout.legacy() ? layout.at(12, 7, 37) : layout.at(12, 0, 42);
                if (level.hasChunkAt(layout.node(1, 0)) && level.hasChunkAt(layout.node(1, 1))
                        && layout.hasPair(level, 1) && level.hasChunkAt(barrier)
                        && level.getBlockState(barrier).is(ModBlocks.SANCTUM_BARRIER.get())
                        && layout.hasPair(level, 2) && layout.hasPair(level, 3)) return layout;
            }
        }
        return null;
    }
}
