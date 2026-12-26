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

/**
 * 寂梦万法神殿 / 苍月螺旋星塔 V5.1 统一坐标布局。
 * - spiral=false：兼容旧版方形神殿 dream_grand_sanctum（V2/V3）
 * - spiral=true ：适配新版苍月螺旋星塔 dream_spiral_sanctum V5.1（坐标与 NBT 100% 同源）
 */
record DreamSanctumLayout(BlockPos origin, Rotation rotation, boolean spiral) {
    // 兼容旧版 2 参构造（默认旧方形神殿）
    DreamSanctumLayout(BlockPos origin, Rotation rotation) {
        this(origin, rotation, false);
    }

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

    // V5.1 苍月螺旋星塔（相对 base 模板原点 (0,0,0)）
    private static final BlockPos[][] SPIRAL_NODES = {
            {},
            {new BlockPos(8, 7, 28), new BlockPos(32, 7, 28)},
            {new BlockPos(-15, 37, 10), new BlockPos(61, 46, 20)},
            {new BlockPos(-15, 77, 20), new BlockPos(55, 71, 20)}
    };
    private static final BlockPos[][] SPIRAL_BARRIERS = {
            {},
            {new BlockPos(19, 6, 30), new BlockPos(19, 7, 30), new BlockPos(19, 8, 30), new BlockPos(19, 9, 30), new BlockPos(20, 6, 30), new BlockPos(20, 7, 30), new BlockPos(20, 8, 30), new BlockPos(20, 9, 30), new BlockPos(21, 6, 30), new BlockPos(21, 7, 30), new BlockPos(21, 8, 30), new BlockPos(21, 9, 30)},
            {new BlockPos(19, 50, 28), new BlockPos(19, 51, 28), new BlockPos(19, 52, 28), new BlockPos(19, 53, 28), new BlockPos(20, 50, 28), new BlockPos(20, 51, 28), new BlockPos(20, 52, 28), new BlockPos(20, 53, 28), new BlockPos(21, 50, 28), new BlockPos(21, 51, 28), new BlockPos(21, 52, 28), new BlockPos(21, 53, 28)},
            {new BlockPos(13, 76, 19), new BlockPos(13, 76, 20), new BlockPos(13, 76, 21), new BlockPos(13, 77, 19), new BlockPos(13, 77, 20), new BlockPos(13, 77, 21), new BlockPos(13, 78, 19), new BlockPos(13, 78, 20), new BlockPos(13, 78, 21), new BlockPos(13, 79, 19), new BlockPos(13, 79, 20), new BlockPos(13, 79, 21)}
    };

    long key() { return origin.asLong(); }

    // Fixed start heights are 57 in V2 and 64 in V3, with a one-block jigsaw ground offset.
    private boolean legacy() { return !spiral && origin.getY() < 60; }

    BlockPos at(int x, int y, int z) {
        return origin.offset(new BlockPos(x, y, z).rotate(rotation));
    }

    BlockPos node(int tier, int index) {
        BlockPos offset = spiral
                ? SPIRAL_NODES[tier][index]
                : (legacy() ? LEGACY_NODES : NODES)[tier][index];
        return origin.offset(offset.rotate(rotation));
    }

    // V5.2 had the west ritual node one block north of its revised position.
    BlockPos node(ServerLevel level, int tier, int index) {
        BlockPos pos = node(tier, index);
        if (spiral && tier == 2 && index == 0 && level.hasChunkAt(pos)
                && !level.getBlockState(pos).is(ModBlocks.SANCTUM_SEAL_NODE.get())) {
            BlockPos old = at(-15, 37, 9);
            if (level.hasChunkAt(old) && level.getBlockState(old).is(ModBlocks.SANCTUM_SEAL_NODE.get())) return old;
        }
        return pos;
    }

    BlockPos entrance() {
        if (spiral) return at(20, 6, 38);
        return legacy() ? at(12, 7, 48) : at(12, 0, 53);
    }

    AABB boundary() {
        if (spiral) {
            BlockPos a = at(-31, -2, -2);
            BlockPos b = at(69, 114, 67);
            return new AABB(a, b).expandTowards(1, 1, 1);
        }
        BlockPos a = at(-25, legacy() ? -2 : -5, -52);
        BlockPos b = at(49, Math.max(61, 160 - origin.getY()), legacy() ? 57 : 60);
        return new AABB(a, b).expandTowards(1, 1, 1);
    }

    BlockPos crownCore() {
        return spiral ? at(20, 97, 20) : at(12, 25, -39);
    }

    boolean isCrownPortal(BlockPos pos) {
        BlockPos delta = unrotate(pos.subtract(crownCore()));
        if (!spiral) return Math.abs(delta.getX()) <= 3 && Math.abs(delta.getY()) <= 3 && Math.abs(delta.getZ()) <= 3;
        return Math.abs(delta.getX()) <= 4 && delta.getY() >= -4 && delta.getY() <= 6 && Math.abs(delta.getZ()) <= 1;
    }

    private BlockPos unrotate(BlockPos offset) {
        return offset.rotate(switch (rotation) {
            case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
            case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
            default -> rotation;
        });
    }

    int tierAt(BlockPos pos) {
        BlockPos local = unrotate(pos.subtract(origin));
        int x = local.getX(), y = local.getY(), z = local.getZ();
        if (spiral) {
            int distSq = (x - 20) * (x - 20) + (z - 20) * (z - 20);
            if (y >= 84) return 4;
            if (y >= 74 && x >= 14 && distSq <= 36) return 4;
            // 注意：书阁锻厅二楼 (z >= 41) 站立高度可达 y=56..62，仍属 T2！
            if (y >= 56 && z <= 39) return 3;
            if (y >= 48 && z <= 27 && distSq <= 49) return 3;
            if (y <= 15 && (distSq > 110 || z >= 31)) return 1;
            return 2;
        }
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
            BlockPos p = node(level, tier, i);
            if (!level.hasChunkAt(p)) return false;
            var state = level.getBlockState(p);
            if (!state.is(ModBlocks.SANCTUM_SEAL_NODE.get()) || state.getValue(SanctumSealNodeBlock.TIER) != tier)
                return false;
        }
        return true;
    }

    List<BlockPos> barriers(ServerLevel level, int tier) {
        List<BlockPos> result = new ArrayList<>();
        if (spiral) {
            for (BlockPos offset : SPIRAL_BARRIERS[tier]) {
                BlockPos pos = origin.offset(offset.rotate(rotation));
                var state = level.getBlockState(pos);
                if (state.is(ModBlocks.SANCTUM_BARRIER.get()) && state.getValue(SanctumBarrierBlock.TIER) == tier)
                    result.add(pos);
            }
            return result;
        }
        int width = tier == 1 ? 4 : 2;
        int bottom = tier == 1 ? (legacy() ? 7 : 0) : tier == 2 ? (legacy() ? 13 : 11) : 21;
        int z = tier == 1 ? (legacy() ? 37 : 42) : tier == 2 ? 0 : -25;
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
        var spiralLayout = fromSpiralNode(level, pos);
        if (spiralLayout != null) return spiralLayout;
        var current = fromGate(level, pos, NODES[1]);
        return current != null ? current : fromGate(level, pos, LEGACY_NODES[1]);
    }

    private static DreamSanctumLayout fromSpiralNode(ServerLevel level, BlockPos pos) {
        for (int tier = 1; tier <= 3; tier++) {
            for (Rotation rot : Rotation.values()) {
                for (BlockPos offset : SPIRAL_NODES[tier]) {
                    var layout = new DreamSanctumLayout(pos.subtract(offset.rotate(rot)), rot, true);
                    BlockPos sampleBarrier = layout.origin.offset(SPIRAL_BARRIERS[1][0].rotate(rot));
                    if (level.hasChunkAt(sampleBarrier)
                            && level.getBlockState(sampleBarrier).is(ModBlocks.SANCTUM_BARRIER.get())
                            && layout.hasPair(level, 1)
                            && layout.hasPair(level, 2)
                            && layout.hasPair(level, 3)) {
                        return layout;
                    }
                }
            }
        }
        return null;
    }

    private static DreamSanctumLayout fromGate(ServerLevel level, BlockPos pos, BlockPos[] offsets) {
        for (Rotation rot : Rotation.values()) {
            for (BlockPos offset : offsets) {
                var layout = new DreamSanctumLayout(pos.subtract(offset.rotate(rot)), rot, false);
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
