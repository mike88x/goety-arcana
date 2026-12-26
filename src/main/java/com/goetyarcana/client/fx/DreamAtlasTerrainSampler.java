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
 * 「活体梦渊星图」客户端增量地形采样器 + 双螺旋通天星塔 V5.2.1 印柱/光幕实时对齐扫描器（V3.3）
 * - 以玩家为中心按步长 2 采样 49x49 网格（覆盖 96x96 格），每 tick 仅扫 3 行，零卡顿
 * - 自动兼容寂梦魂渊 & Dev 试炼维度（goetyarcana:dev_sandbox）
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

    /** V5.2.1 苍月双螺旋通天星塔 6 根印柱相对 base 原点 (0,0,0) 的精确偏移（与 DreamSanctumLayout.SPIRAL_NODES 严格一致）。 */
    public static final BlockPos[][] NODE_OFFSETS = {
            {new BlockPos(8, 7, 28), new BlockPos(32, 7, 28)},       // Tier 1: base 双海门尖塔 (V5.2.1)
            {new BlockPos(-15, 37, 10), new BlockPos(61, 46, 20)},   // Tier 2: rituals / alchemy (V5.2.1)
            {new BlockPos(-15, 77, 20), new BlockPos(55, 71, 20)}    // Tier 3: observatory / reliquary (V5.2.1)
    };
    private static final BlockPos LEGACY_T2_WEST_NODE = new BlockPos(-15, 37, 9);

    /** V5.2.1 三道光幕相对 base 原点的中心偏移（与 DreamSanctumLayout.SPIRAL_BARRIERS 严格一致）。 */
    public static final BlockPos[] BARRIER_CENTERS = {
            new BlockPos(20, 7, 30),   // Tier 1: base 螺旋入口 (19..21, 6..9, 30)
            new BlockPos(20, 51, 28),  // Tier 2: mid1 上段弧门 (19..21, 50..53, 28)
            new BlockPos(13, 77, 20)   // Tier 3: mid2 顶端星冠门 (13, 76..79, 19..21)
    };

    /** V4 塔巅苍月终末星门核心（crown 本地 (16,13,16)，origin (4,72,4)）相对 base 原点。 */
    public static final BlockPos APEX_CORE_OFFSET = new BlockPos(20, 85, 20);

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

    public static boolean isAtlasActiveDimension(ClientLevel level) {
        return level.dimension() == ModDimensions.DREAM_ABYSS
                || level.dimension().location().toString().equals("goetyarcana:dev_sandbox");
    }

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

    public static boolean hasValidGrid() { return hasValidGrid; }
    public static int getCenterBlockX() { return centerBlockX; }
    public static int getCenterBlockZ() { return centerBlockZ; }
    public static boolean hasAlignedSanctum() { return hasAlignedSanctum && alignedOrigin != null; }
    @Nullable public static BlockPos getAlignedOrigin() { return alignedOrigin; }
    public static Rotation getAlignedRotation() { return alignedRotation; }

    public static int getLitCount(int tierIndex) {
        if (tierIndex < 0 || tierIndex >= 3) return 0;
        return (nodeLit[tierIndex][0] ? 1 : 0) + (nodeLit[tierIndex][1] ? 1 : 0);
    }

    public static double[] worldToSanctumLocalD(double wx, double wy, double wz, BlockPos origin, Rotation rot) {
        double dx = wx - origin.getX();
        double dy = wy - origin.getY();
        double dz = wz - origin.getZ();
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

    public static void setFallbackAlignment(@Nullable BlockPos targetPos, int rotSteps) {
        if (targetPos == null) {
            hasAlignedSanctum = false;
            alignedOrigin = null;
            alignedRotation = Rotation.NONE;
            resetSanctumState();
            return;
        }
        if (!hasAlignedSanctum) {
            alignedOrigin = targetPos.immutable();
            alignedRotation = switch (Math.floorMod(rotSteps, 4)) {
                case 1 -> Rotation.CLOCKWISE_90;
                case 2 -> Rotation.CLOCKWISE_180;
                case 3 -> Rotation.COUNTERCLOCKWISE_90;
                default -> Rotation.NONE;
            };
        }
    }

    public static void tick(Minecraft mc, @Nullable BlockPos targetSanctumPos, int targetRotSteps, boolean needTerrain) {
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) {
            reset();
            return;
        }
        if (needTerrain) tickTerrainGrid(level, player);
        if (--stateScanCooldown <= 0) {
            stateScanCooldown = 14;
            scanSanctumSeals(level, player, targetSanctumPos, targetRotSteps);
        }
    }

    private static void tickTerrainGrid(ClientLevel level, LocalPlayer player) {
        int snapX = Math.floorDiv(player.getBlockX(), STEP) * STEP;
        int snapZ = Math.floorDiv(player.getBlockZ(), STEP) * STEP;
        if (!hasValidGrid || Math.abs(snapX - centerBlockX) >= STEP * 3 || Math.abs(snapZ - centerBlockZ) >= STEP * 3) {
            if (hasValidGrid && centerBlockX != Integer.MIN_VALUE) {
                shiftGrid((snapX - centerBlockX) / STEP, (snapZ - centerBlockZ) / STEP);
            }
            centerBlockX = snapX;
            centerBlockZ = snapZ;
            scanRow = 0;
            hasValidGrid = true;
        }
        int minY = Math.max(level.getMinBuildHeight(), 28);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, 176);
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
                    if (airStreak >= 3) { isFloating = true; foundBase = y; }
                    break;
                } else if (st.blocksMotion() || st.isSolid()) {
                    if (airStreak >= 3) { isFloating = true; foundBase = y; }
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
        if (!isAtlasActiveDimension(level)) {
            hasAlignedSanctum = false;
            alignedOrigin = null;
            return;
        }
        if (hasAlignedSanctum && alignedOrigin != null) {
            if (tryRefreshFromOrigin(level, alignedOrigin, alignedRotation)) return;
        }
        if (targetSanctumPos != null && Math.hypot(player.getX() - targetSanctumPos.getX(), player.getZ() - targetSanctumPos.getZ()) <= 180.0) {
            Rotation hintRot = switch (Math.floorMod(targetRotSteps, 4)) {
                case 1 -> Rotation.CLOCKWISE_90;
                case 2 -> Rotation.CLOCKWISE_180;
                case 3 -> Rotation.COUNTERCLOCKWISE_90;
                default -> Rotation.NONE;
            };
            Rotation[] rots = {hintRot, Rotation.NONE, Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90};
            for (int y : new int[]{targetSanctumPos.getY(), 62, 63, 64}) {
                BlockPos cand = new BlockPos(targetSanctumPos.getX(), y, targetSanctumPos.getZ());
                for (Rotation r : rots) {
                    if (tryRefreshFromOrigin(level, cand, r)) {
                        alignedOrigin = cand;
                        alignedRotation = r;
                        hasAlignedSanctum = true;
                        return;
                    }
                }
            }
        }
        // 步长 1 扫描玩家周围寻找任意螺旋印柱（修复原步长 2 导致 75% 奇偶漏扫，支持 /place structure 自动对齐）
        BlockPos ppos = player.blockPosition();
        int minY = Math.max(58, ppos.getY() - 18);
        int maxY = Math.min(165, ppos.getY() + 18);
        BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
        for (int dx = -20; dx <= 20; dx++) {
            for (int dz = -20; dz <= 20; dz++) {
                int wx = ppos.getX() + dx;
                int wz = ppos.getZ() + dz;
                if (!level.hasChunk(SectionPos.blockToSectionCoord(wx), SectionPos.blockToSectionCoord(wz))) continue;
                for (int y = minY; y <= maxY; y++) {
                    mpos.set(wx, y, wz);
                    BlockState st = level.getBlockState(mpos);
                    if (st.is(ModBlocks.SANCTUM_SEAL_NODE.get())) {
                        int ti = st.getValue(SanctumSealNodeBlock.TIER) - 1;
                        if (ti < 0 || ti >= 3) continue;
                        for (Rotation rot : Rotation.values()) {
                            for (int idx = 0; idx < 2; idx++) {
                                BlockPos candOrigin = mpos.subtract(NODE_OFFSETS[ti][idx].rotate(rot));
                                if (tryRefreshFromOrigin(level, candOrigin, rot)) {
                                    alignedOrigin = candOrigin;
                                    alignedRotation = rot;
                                    hasAlignedSanctum = true;
                                    return;
                                }
                            }
                            if (ti == 1) {
                                BlockPos candLegacy = mpos.subtract(LEGACY_T2_WEST_NODE.rotate(rot));
                                if (tryRefreshFromOrigin(level, candLegacy, rot)) {
                                    alignedOrigin = candLegacy;
                                    alignedRotation = rot;
                                    hasAlignedSanctum = true;
                                    return;
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private static boolean tryRefreshFromOrigin(ClientLevel level, BlockPos origin, Rotation rot) {
        int matched = 0;
        for (int t = 0; t < 3; t++) {
            for (int i = 0; i < 2; i++) {
                BlockPos np = sanctumLocalToWorld(NODE_OFFSETS[t][i], origin, rot);
                if (!level.hasChunk(SectionPos.blockToSectionCoord(np.getX()), SectionPos.blockToSectionCoord(np.getZ()))) continue;
                BlockState st = level.getBlockState(np);
                if (st.is(ModBlocks.SANCTUM_SEAL_NODE.get()) && st.getValue(SanctumSealNodeBlock.TIER) == t + 1) {
                    nodeSeen[t][i] = true;
                    nodeLit[t][i] = st.getValue(SanctumSealNodeBlock.LIT);
                    matched++;
                } else if (t == 1 && i == 0) {
                    BlockPos legacyNp = sanctumLocalToWorld(LEGACY_T2_WEST_NODE, origin, rot);
                    if (level.hasChunk(SectionPos.blockToSectionCoord(legacyNp.getX()), SectionPos.blockToSectionCoord(legacyNp.getZ()))) {
                        BlockState legacySt = level.getBlockState(legacyNp);
                        if (legacySt.is(ModBlocks.SANCTUM_SEAL_NODE.get()) && legacySt.getValue(SanctumSealNodeBlock.TIER) == 2) {
                            nodeSeen[t][i] = true;
                            nodeLit[t][i] = legacySt.getValue(SanctumSealNodeBlock.LIT);
                            matched++;
                        }
                    }
                }
            }
        }
        if (matched == 0) return false;
        for (int t = 0; t < 3; t++) {
            BlockPos bc = sanctumLocalToWorld(BARRIER_CENTERS[t], origin, rot);
            if (!level.hasChunk(SectionPos.blockToSectionCoord(bc.getX()), SectionPos.blockToSectionCoord(bc.getZ()))) continue;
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
}
