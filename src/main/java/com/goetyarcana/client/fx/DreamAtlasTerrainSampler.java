package com.goetyarcana.client.fx;

import com.goetyarcana.block.SanctumBarrierBlock;
import com.goetyarcana.block.SanctumSealNodeBlock;
import com.goetyarcana.registry.ModBlocks;
import com.goetyarcana.registry.ModDimensions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

import javax.annotation.Nullable;

/**
 * 「活体梦渊星图」客户端增量地形采样器 + 神殿 V3 印柱/光幕实时对齐扫描器（Phase 3A V3.1）
 * - 以玩家为中心按步长 2 采样 49x49 网格（覆盖 96x96 格），每 tick 仅扫 3 行，零卡顿
 * - 双层高度检测：区分 EMPTY / SEA / LAND / FLOATING_ISLAND（记录浮岛顶高与底层海/地高）
 * - 进入神殿 160 格内时，直接读取已加载客户端区块里的 SanctumSealNode / SanctumBarrier，零网络包
 * - 严格纯原生客户端逻辑，零 Mixin / 零反射 / 零后台线程
 */
public final class DreamAtlasTerrainSampler {

    public static final int GRID_SIZE = 49;
    public static final int HALF_GRID = GRID_SIZE / 2;
    public static final int STEP = 2;
    private static final int ROWS_PER_TICK = 3;
    private static final int SEA_LEVEL_Y = 62;

    public static final byte KIND_EMPTY = 0;
    public static final byte KIND_SEA = 1;
    public static final byte KIND_LAND = 2;
    public static final byte KIND_FLOATING = 3;

    /** V3 印柱相对 nave 原点 (0,0,0) 的精确偏移（与 grand_sanctum_*.nbt 实测一致）。 */
    public static final BlockPos[][] NODE_OFFSETS = {
            {new BlockPos(4, 1, 47), new BlockPos(20, 1, 47)},     // Tier 1: gate 左/右双塔
            {new BlockPos(-13, 12, 2), new BlockPos(46, 12, 12)},  // Tier 2: rituals / alchemy
            {new BlockPos(-10, 18, -14), new BlockPos(34, 18, -14)} // Tier 3: observatory / reliquary
    };

    /** V3 三道光幕相对 nave 原点的中心偏移。 */
    public static final BlockPos[] BARRIER_CENTERS = {
            new BlockPos(12, 3, 42),   // Tier 1: gate z=17
            new BlockPos(12, 13, 0),   // Tier 2: nave z=0
            new BlockPos(12, 21, -25)  // Tier 3: gallery z=0
    };

    /** V3 顶层苍月终末星门核心（apex 本地 (13,14,13)，origin (-1,11,-52)）相对 nave 原点。 */
    public static final BlockPos APEX_CORE_OFFSET = new BlockPos(12, 25, -39);

    public static final byte[] cellKind = new byte[GRID_SIZE * GRID_SIZE];
    public static final short[] topHeight = new short[GRID_SIZE * GRID_SIZE];
    public static final short[] baseHeight = new short[GRID_SIZE * GRID_SIZE];

    public static final boolean[][] nodeLit = new boolean[3][2];
    public static final boolean[][] nodeSeen = new boolean[3][2];
    public static final boolean[] barrierIntact = {true, true, true};
    public static final boolean[] barrierSeen = new boolean[3];

    private static int centerBlockX = Integer.MIN_VALUE;
    private static int centerBlockZ = Integer.MIN_VALUE;
    private static int scanRow = 0;
    private static boolean hasValidGrid = false;

    @Nullable
    private static BlockPos alignedOrigin = null;
    private static Rotation alignedRotation = Rotation.NONE;
    private static boolean hasAlignedSanctum = false;
    private static int stateScanCooldown = 0;

    private DreamAtlasTerrainSampler() {}

    public static void reset() {
        centerBlockX = Integer.MIN_VALUE;
        centerBlockZ = Integer.MIN_VALUE;
        scanRow = 0;
        hasValidGrid = false;
        alignedOrigin = null;
        alignedRotation = Rotation.NONE;
        hasAlignedSanctum = false;
        stateScanCooldown = 0;
        for (int i = 0; i < cellKind.length; i++) {
            cellKind[i] = KIND_EMPTY;
            topHeight[i] = SEA_LEVEL_Y;
            baseHeight[i] = SEA_LEVEL_Y;
        }
        resetSanctumState();
    }

    private static void resetSanctumState() {
        for (int t = 0; t < 3; t++) {
            nodeLit[t][0] = false;
            nodeLit[t][1] = false;
            nodeSeen[t][0] = false;
            nodeSeen[t][1] = false;
            barrierIntact[t] = true;
            barrierSeen[t] = false;
        }
    }

    public static boolean hasValidGrid() {
        return hasValidGrid;
    }

    public static int getCenterBlockX() {
        return centerBlockX;
    }

    public static int getCenterBlockZ() {
        return centerBlockZ;
    }

    public static boolean hasAlignedSanctum() {
        return hasAlignedSanctum && alignedOrigin != null;
    }

    @Nullable
    public static BlockPos getAlignedOrigin() {
        return alignedOrigin;
    }

    public static Rotation getAlignedRotation() {
        return alignedRotation;
    }

    public static int getLitCount(int tierIndex) {
        if (tierIndex < 0 || tierIndex >= 3) return 0;
        return (nodeLit[tierIndex][0] ? 1 : 0) + (nodeLit[tierIndex][1] ? 1 : 0);
    }

    /** 将世界坐标反变换为神殿 nave 相对局部坐标（支持任意 90° 旋转）。 */
    public static BlockPos worldToSanctumLocal(BlockPos worldPos, BlockPos origin, Rotation rot) {
        BlockPos diff = worldPos.subtract(origin);
        return diff.rotate(inverseRotation(rot));
    }

    public static double[] worldToSanctumLocalD(double wx, double wy, double wz, BlockPos origin, Rotation rot) {
        double dx = wx - origin.getX() - 0.5;
        double dy = wy - origin.getY();
        double dz = wz - origin.getZ() - 0.5;
        return switch (rot) {
            case CLOCKWISE_90 -> new double[]{dz, dy, -dx};
            case CLOCKWISE_180 -> new double[]{-dx, dy, -dz};
            case COUNTERCLOCKWISE_90 -> new double[]{-dz, dy, dx};
            default -> new double[]{dx, dy, dz};
        };
    }

    public static BlockPos sanctumLocalToWorld(BlockPos local, BlockPos origin, Rotation rot) {
        return origin.offset(local.rotate(rot));
    }

    public static Rotation inverseRotation(Rotation rot) {
        return switch (rot) {
            case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
            case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
            default -> rot;
        };
    }

    public static void setFallbackAlignment(@Nullable BlockPos targetPos, int rotSteps) {
        hasAlignedSanctum = false;
        resetSanctumState();
        stateScanCooldown = 0;
        if (targetPos == null) {
            alignedOrigin = null;
            alignedRotation = Rotation.NONE;
            return;
        }
        alignedOrigin = targetPos.immutable();
        alignedRotation = Rotation.values()[Math.floorMod(rotSteps, 4)];
    }

    public static void tick(Minecraft mc, @Nullable BlockPos targetSanctumPos, int targetRotSteps, boolean needTerrain) {
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) {
            reset();
            return;
        }

        if (needTerrain) {
            tickTerrainGrid(level, player);
        }

        if (--stateScanCooldown <= 0) {
            stateScanCooldown = 12;
            scanSanctumSeals(level, player, targetSanctumPos, targetRotSteps);
        }
    }

    private static void tickTerrainGrid(ClientLevel level, LocalPlayer player) {
        int px = player.getBlockX();
        int pz = player.getBlockZ();
        int snapX = Math.floorDiv(px, STEP) * STEP;
        int snapZ = Math.floorDiv(pz, STEP) * STEP;

        // 玩家移动超过 4 格时平移重扫，避免整图闪空
        if (!hasValidGrid || Math.abs(snapX - centerBlockX) >= STEP * 3 || Math.abs(snapZ - centerBlockZ) >= STEP * 3) {
            if (hasValidGrid && centerBlockX != Integer.MIN_VALUE) {
                int shiftX = (snapX - centerBlockX) / STEP;
                int shiftZ = (snapZ - centerBlockZ) / STEP;
                shiftGrid(shiftX, shiftZ);
            }
            centerBlockX = snapX;
            centerBlockZ = snapZ;
            scanRow = 0;
            hasValidGrid = true;
        }

        int minY = Math.max(level.getMinBuildHeight(), 28);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, 148);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        for (int r = 0; r < ROWS_PER_TICK; r++) {
            int gz = scanRow;
            scanRow = (scanRow + 1) % GRID_SIZE;
            int wz = centerBlockZ + (gz - HALF_GRID) * STEP;
            int rowOff = gz * GRID_SIZE;

            for (int gx = 0; gx < GRID_SIZE; gx++) {
                int wx = centerBlockX + (gx - HALF_GRID) * STEP;
                if (!level.hasChunk(SectionPos.blockToSectionCoord(wx), SectionPos.blockToSectionCoord(wz))) {
                    cellKind[rowOff + gx] = KIND_EMPTY;
                    continue;
                }
                sampleColumn(level, wx, wz, minY, maxY, cursor, rowOff + gx);
            }
        }
    }

    private static void shiftGrid(int shiftX, int shiftZ) {
        if (Math.abs(shiftX) >= GRID_SIZE || Math.abs(shiftZ) >= GRID_SIZE) {
            for (int i = 0; i < cellKind.length; i++) cellKind[i] = KIND_EMPTY;
            return;
        }
        byte[] nk = new byte[GRID_SIZE * GRID_SIZE];
        short[] nt = new short[GRID_SIZE * GRID_SIZE];
        short[] nb = new short[GRID_SIZE * GRID_SIZE];
        for (int gz = 0; gz < GRID_SIZE; gz++) {
            int sz = gz + shiftZ;
            if (sz < 0 || sz >= GRID_SIZE) continue;
            for (int gx = 0; gx < GRID_SIZE; gx++) {
                int sx = gx + shiftX;
                if (sx < 0 || sx >= GRID_SIZE) continue;
                int src = sz * GRID_SIZE + sx;
                int dst = gz * GRID_SIZE + gx;
                nk[dst] = cellKind[src];
                nt[dst] = topHeight[src];
                nb[dst] = baseHeight[src];
            }
        }
        System.arraycopy(nk, 0, cellKind, 0, nk.length);
        System.arraycopy(nt, 0, topHeight, 0, nt.length);
        System.arraycopy(nb, 0, baseHeight, 0, nb.length);
    }

    private static void sampleColumn(ClientLevel level, int wx, int wz, int minY, int maxY,
                                     BlockPos.MutableBlockPos cursor, int idx) {
        int foundTop = Integer.MIN_VALUE;
        boolean topIsWater = false;

        for (int y = maxY; y >= minY; y--) {
            cursor.set(wx, y, wz);
            BlockState st = level.getBlockState(cursor);
            if (st.isAir()) continue;
            if (!st.getFluidState().isEmpty() && st.getFluidState().is(Fluids.WATER)) {
                foundTop = y;
                topIsWater = true;
                break;
            }
            if (st.is(BlockTags.LEAVES)) continue;
            if (st.blocksMotion() || st.isSolid()) {
                foundTop = y;
                break;
            }
        }

        if (foundTop == Integer.MIN_VALUE) {
            cellKind[idx] = KIND_EMPTY;
            topHeight[idx] = SEA_LEVEL_Y;
            baseHeight[idx] = SEA_LEVEL_Y;
            return;
        }

        if (topIsWater && foundTop <= SEA_LEVEL_Y + 1) {
            cellKind[idx] = KIND_SEA;
            topHeight[idx] = (short) foundTop;
            baseHeight[idx] = (short) foundTop;
            return;
        }

        // 若高度 > 68，往下检查是否存在 >= 3 格连续空气层判定悬空浮岛
        if (foundTop > SEA_LEVEL_Y + 6) {
            int airStreak = 0;
            int foundBase = SEA_LEVEL_Y;
            boolean isFloating = false;
            for (int y = foundTop - 1; y >= minY; y--) {
                cursor.set(wx, y, wz);
                BlockState st = level.getBlockState(cursor);
                if (st.isAir()) {
                    airStreak++;
                } else if (!st.getFluidState().isEmpty() && st.getFluidState().is(Fluids.WATER)) {
                    if (airStreak >= 3) {
                        isFloating = true;
                        foundBase = y;
                    }
                    break;
                } else if (st.blocksMotion() || st.isSolid()) {
                    if (airStreak >= 3) {
                        isFloating = true;
                        foundBase = y;
                    }
                    break;
                } else {
                    airStreak = 0;
                }
            }
            if (isFloating) {
                cellKind[idx] = KIND_FLOATING;
                topHeight[idx] = (short) foundTop;
                baseHeight[idx] = (short) foundBase;
                return;
            }
        }

        cellKind[idx] = KIND_LAND;
        topHeight[idx] = (short) foundTop;
        baseHeight[idx] = (short) foundTop;
    }

    private static void scanSanctumSeals(ClientLevel level, LocalPlayer player,
                                         @Nullable BlockPos targetSanctumPos, int targetRotSteps) {
        if (level.dimension() != ModDimensions.DREAM_ABYSS) {
            hasAlignedSanctum = false;
            alignedOrigin = null;
            return;
        }

        boolean nearTarget = targetSanctumPos != null
                && Math.hypot(player.getX() - targetSanctumPos.getX(), player.getZ() - targetSanctumPos.getZ()) <= 170.0;

        // 1) 若已有精确对齐原点，直接验证并刷新 6 印柱与 3 光幕
        if (hasAlignedSanctum && alignedOrigin != null) {
            if (tryRefreshFromOrigin(level, alignedOrigin, alignedRotation)) {
                return;
            }
            hasAlignedSanctum = false;
            resetSanctumState();
        }

        // 2) 若 NBT 传入了旋转提示，优先探测 targetSanctumPos 附近
        if (targetSanctumPos != null && nearTarget) {
            Rotation hintRot = switch (Math.floorMod(targetRotSteps, 4)) {
                case 1 -> Rotation.CLOCKWISE_90;
                case 2 -> Rotation.CLOCKWISE_180;
                case 3 -> Rotation.COUNTERCLOCKWISE_90;
                default -> Rotation.NONE;
            };
            if (tryAlignAround(level, targetSanctumPos, hintRot)) {
                return;
            }
        }

        // 3) 玩家附近轻扫（每 12 tick 仅当未对齐或靠近目标时执行一次，寻找任一印柱反推原点与旋转）
        BlockPos ppos = player.blockPosition();
        if (!nearTarget && targetSanctumPos != null) {
            return;
        }
        int baseX = ppos.getX();
        int baseZ = ppos.getZ();
        BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();

        // A raised temple has no fixed node Y. Skip sections whose palette contains no nodes.
        var node = ModBlocks.SANCTUM_SEAL_NODE.get();
        for (int cx = (baseX - 36) >> 4; cx <= (baseX + 36) >> 4; cx++) {
            for (int cz = (baseZ - 36) >> 4; cz <= (baseZ + 36) >> 4; cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                var chunk = level.getChunk(cx, cz);
                for (int sy = 64; sy <= 111; sy += 16) {
                    var section = chunk.getSection(chunk.getSectionIndex(sy));
                    if (section.hasOnlyAir() || !section.maybeHas(s -> s.is(node))) continue;
                    if (scanSection(level, cx, sy, cz, mpos)) return;
                }
            }
        }
    }

    private static boolean scanSection(ClientLevel level, int cx, int sy, int cz, BlockPos.MutableBlockPos mpos) {
        for (int wx = cx * 16; wx < cx * 16 + 16; wx++) {
            for (int wz = cz * 16; wz < cz * 16 + 16; wz++) {
                for (int y = sy; y < sy + 16; y++) {
                    mpos.set(wx, y, wz);
                    BlockState st = level.getBlockState(mpos);
                    if (st.is(ModBlocks.SANCTUM_SEAL_NODE.get())) {
                        if (tryAlignFromNode(level, mpos.immutable(), st.getValue(SanctumSealNodeBlock.TIER))) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private static boolean tryAlignAround(ClientLevel level, BlockPos targetPos, Rotation hintRot) {
        // 先试 targetPos 本身（若 targetPos 就是 nave 原点），再试以 Y=64 修正
        int[] ys = {targetPos.getY(), 64, 63, 65};
        Rotation[] rots = {hintRot, Rotation.NONE, Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90};
        for (int y : ys) {
            BlockPos cand = new BlockPos(targetPos.getX(), y, targetPos.getZ());
            for (Rotation r : rots) {
                if (tryRefreshFromOrigin(level, cand, r)) {
                    alignedOrigin = cand;
                    alignedRotation = r;
                    hasAlignedSanctum = true;
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean tryAlignFromNode(ClientLevel level, BlockPos nodePos, int tier) {
        int ti = tier - 1;
        if (ti < 0 || ti >= 3) return false;
        for (Rotation rot : Rotation.values()) {
            for (int idx = 0; idx < 2; idx++) {
                BlockPos candOrigin = nodePos.subtract(NODE_OFFSETS[ti][idx].rotate(rot));
                // The sampled node always matches its own inferred origin, even for a wrong rotation.
                // Verify another tier before accepting an alignment without atlas coordinates.
                if (matchesOtherTier(level, candOrigin, rot, ti) && tryRefreshFromOrigin(level, candOrigin, rot)) {
                    alignedOrigin = candOrigin;
                    alignedRotation = rot;
                    hasAlignedSanctum = true;
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matchesOtherTier(ClientLevel level, BlockPos origin, Rotation rot, int sampledTier) {
        for (int t = 0; t < NODE_OFFSETS.length; t++) {
            if (t == sampledTier) continue;
            for (BlockPos offset : NODE_OFFSETS[t]) {
                BlockPos pos = sanctumLocalToWorld(offset, origin, rot);
                if (!level.hasChunkAt(pos)) continue;
                BlockState state = level.getBlockState(pos);
                if (state.is(ModBlocks.SANCTUM_SEAL_NODE.get())
                        && state.getValue(SanctumSealNodeBlock.TIER) == t + 1) return true;
            }
        }
        return false;
    }

    private static boolean tryRefreshFromOrigin(ClientLevel level, BlockPos origin, Rotation rot) {
        int matchedNodes = 0;
        for (int t = 0; t < 3; t++) {
            for (int i = 0; i < 2; i++) {
                BlockPos np = sanctumLocalToWorld(NODE_OFFSETS[t][i], origin, rot);
                if (!level.hasChunk(SectionPos.blockToSectionCoord(np.getX()), SectionPos.blockToSectionCoord(np.getZ()))) {
                    continue;
                }
                BlockState st = level.getBlockState(np);
                if (st.is(ModBlocks.SANCTUM_SEAL_NODE.get()) && st.getValue(SanctumSealNodeBlock.TIER) == t + 1) {
                    nodeSeen[t][i] = true;
                    nodeLit[t][i] = st.getValue(SanctumSealNodeBlock.LIT);
                    matchedNodes++;
                }
            }
        }
        if (matchedNodes == 0) {
            return false;
        }
        // 同步 3 道光幕是否存在（扫描中心上下 2 格与左右 2 格，任意存在即未破除）
        for (int t = 0; t < 3; t++) {
            BlockPos bc = sanctumLocalToWorld(BARRIER_CENTERS[t], origin, rot);
            if (!level.hasChunk(SectionPos.blockToSectionCoord(bc.getX()), SectionPos.blockToSectionCoord(bc.getZ()))) {
                continue;
            }
            boolean found = false;
            outer:
            for (int dy = -2; dy <= 2; dy++) {
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        BlockState st = level.getBlockState(bc.offset(dx, dy, dz));
                        if (st.is(ModBlocks.SANCTUM_BARRIER.get()) && st.getValue(SanctumBarrierBlock.TIER) == t + 1) {
                            found = true;
                            break outer;
                        }
                    }
                }
            }
            barrierSeen[t] = true;
            barrierIntact[t] = found;
        }
        return true;
    }

    /** 根据神殿局部坐标判断玩家当前所在的房间索引（对应 DreamAtlasHoloRenderer.MODULES）。 */
    public static int detectPlayerModule(double[] localPos) {
        if (localPos == null) return -1;
        double lx = localPos[0];
        double ly = localPos[1];
        double lz = localPos[2];
        if (lx >= -1 && lx <= 25 && lz >= -52 && lz <= -26 && ly >= 11) return 9; // apex
        if (lx >= -13 && lx <= 5 && lz >= -23 && lz <= -5 && ly >= 10) return 7; // observatory
        if (lx >= 19 && lx <= 37 && lz >= -23 && lz <= -5 && ly >= 10) return 8; // reliquary
        if (lx >= 6 && lx <= 18 && lz >= -25 && lz <= -1 && ly >= 8) return 6;   // gallery
        if (lx >= -25 && lx <= -1 && lz >= 0 && lz <= 24) return 2;              // rituals
        if (lx >= 25 && lx <= 49 && lz >= 0 && lz <= 24) return 4;               // alchemy
        if (lx >= -23 && lx <= -3 && lz >= 25 && lz <= 43) return 3;             // library
        if (lx >= 27 && lx <= 47 && lz >= 25 && lz <= 43) return 5;              // armory
        if (lx >= 0 && lx <= 24 && lz >= 0 && lz <= 24) return 0;                // nave
        if (lx >= 0 && lx <= 24 && lz >= 25 && lz <= 60) return 1;               // gate
        return -1;
    }
}
